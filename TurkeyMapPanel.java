import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import javax.imageio.ImageIO;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Yalnızca Türkiye sınırlarına (25.4°D - 45.2°D, 35.4°K - 42.4°K) kilitli interaktif harita paneli.
 * - Google Maps API Key girilirse Google Maps Static API üzerinden gerçek harita görseli yükler.
 * - API Key yoksa ücretsiz gerçek Türkiye harita karolarını (OpenStreetMap / Carto) arka planda indirir.
 * - Çevrimdışı durumda gömülü Türkiye kıyı/sınır poligonu ile kesintisiz çalışır.
 */
public class TurkeyMapPanel extends JPanel {

    private Graph graph;
    private Map<Integer, double[]> nodeLatLon = new HashMap<>();
    private RouteResult routeResult;
    private ChargingPlanResult dpPlan;

    private int startNodeId = 0;
    private int targetNodeId = 1;
    private StationNode hoveredNode;

    // Web Mercator kamera durumu (Türkiye merkezi: 35.2°D, 39.0°K)
    private double centerLon = 35.2;
    private double centerLat = 39.0;
    private double zoomLevel = 6.1;

    private Point lastDragPoint;
    private boolean dragged = false;
    private BiConsumer<Integer, Integer> onCitiesClicked;

    // Harita karo ve Google Maps Static API önbelleği
    private String googleMapsApiKey = "";
    private BufferedImage googleStaticMapImage;
    private String lastGoogleMapQuery = "";

    private final Map<String, BufferedImage> tileCache = new ConcurrentHashMap<>();
    private final Set<String> inFlightTiles = ConcurrentHashMap.newKeySet();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ExecutorService tileExecutor = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "TurkeyMapTileLoader");
        t.setDaemon(true);
        return t;
    });

    // Çevrimdışı yedek Türkiye kıyı ve sınır koordinatları (Boylam, Enlem)
    private static final double[][] TURKEY_OUTLINE = {
            {26.05, 40.12}, {26.35, 40.62}, {26.65, 41.68}, {27.95, 41.98}, {28.98, 41.25},
            {29.15, 41.05}, {28.05, 41.02}, {27.15, 40.45}, {26.25, 40.05}, {26.65, 39.45},
            {27.05, 38.45}, {26.35, 38.25}, {27.25, 37.65}, {27.55, 37.02}, {28.95, 36.65},
            {30.35, 36.25}, {30.72, 36.88}, {32.35, 36.12}, {33.95, 36.28}, {34.65, 36.78},
            {35.85, 36.55}, {36.15, 35.92}, {36.65, 36.82}, {37.95, 36.72}, {39.85, 36.75},
            {41.85, 37.15}, {43.95, 37.25}, {44.75, 38.35}, {44.35, 39.75}, {43.55, 41.15},
            {41.55, 41.52}, {40.45, 41.02}, {39.65, 41.02}, {37.85, 41.05}, {36.25, 41.35},
            {35.15, 42.02}, {33.45, 41.98}, {31.85, 41.45}, {30.15, 41.18}, {29.18, 41.22}
    };

    private boolean viewInitialized = false;
    private boolean userAdjustedView = false;

    public TurkeyMapPanel() {
        setBackground(new Color(219, 234, 254)); // Deniz mavisi arka plan
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        initMouseControls();
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                // Kullanıcı haritayı elle kaydırmadıysa, pencere boyutu değişince Türkiye'yi yeniden sığdır
                if ((!viewInitialized || !userAdjustedView) && getWidth() > 100) {
                    viewInitialized = true;
                    resetTurkeyView();
                }
            }
        });
    }

    public void setOnCitiesClicked(BiConsumer<Integer, Integer> listener) {
        this.onCitiesClicked = listener;
    }

    public void setGoogleMapsApiKey(String apiKey) {
        this.googleMapsApiKey = apiKey != null ? apiKey.trim() : "";
        this.googleStaticMapImage = null;
        this.lastGoogleMapQuery = "";
        repaint();
    }

    public void setNetworkData(Graph graph, Map<Integer, double[]> latLonMap) {
        this.graph = graph;
        this.nodeLatLon = new HashMap<>();
        if (latLonMap != null) {
            this.nodeLatLon.putAll(latLonMap);
        } else if (graph != null) {
            for (StationNode n : graph.getAllNodes()) {
                this.nodeLatLon.put(n.getId(), new double[]{
                        TurkeyMapData.kmYToLat(n.getY()),
                        TurkeyMapData.kmXToLon(n.getX())
                });
            }
        }
        this.routeResult = null;
        this.dpPlan = null;
        resetTurkeyView();
    }

    public void setRouteAndPlan(int startId, int targetId, RouteResult route, ChargingPlanResult dpPlan) {
        this.startNodeId = startId;
        this.targetNodeId = targetId;
        this.routeResult = route;
        this.dpPlan = dpPlan;
        repaint();
    }

    public void resetTurkeyView() {
        this.userAdjustedView = false;
        this.centerLon = 35.3;
        this.centerLat = 38.9;
        // Türkiye'yi (≈ 26°-45°D, 36°-42°K) panele sığdıracak yakınlaştırma seviyesi
        int w = getWidth() > 0 ? getWidth() : 700;
        int h = getHeight() > 0 ? getHeight() : 600;
        double zx = Math.log((w - 30) * 360.0 / (256.0 * 19.6)) / Math.log(2);
        double latSpan = latToPixelY(36.0, 0) - latToPixelY(42.2, 0);
        double zy = Math.log((h - 150) / latSpan) / Math.log(2);
        this.zoomLevel = Math.max(4.8, Math.min(7.5, Math.min(zx, zy)));
        this.googleStaticMapImage = null;
        this.lastGoogleMapQuery = "";
        repaint();
    }

    // Web Mercator projeksiyon dönüşümleri
    private double lonToPixelX(double lon, double zoom) {
        double worldSize = 256.0 * Math.pow(2.0, zoom);
        return ((lon + 180.0) / 360.0) * worldSize;
    }

    private double latToPixelY(double lat, double zoom) {
        double clampedLat = Math.max(-85.0, Math.min(85.0, lat));
        double rad = Math.toRadians(clampedLat);
        double merc = Math.log(Math.tan(rad) + (1.0 / Math.cos(rad)));
        double worldSize = 256.0 * Math.pow(2.0, zoom);
        return ((1.0 - (merc / Math.PI)) / 2.0) * worldSize;
    }

    private double pixelXToLon(double px, double zoom) {
        double worldSize = 256.0 * Math.pow(2.0, zoom);
        return (px / worldSize) * 360.0 - 180.0;
    }

    private double pixelYToLat(double py, double zoom) {
        double worldSize = 256.0 * Math.pow(2.0, zoom);
        double n = Math.PI - (2.0 * Math.PI * py) / worldSize;
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }

    private double geoToScreenX(double lon) {
        double centerPx = lonToPixelX(centerLon, zoomLevel);
        double targetPx = lonToPixelX(lon, zoomLevel);
        return (getWidth() * 0.5) + (targetPx - centerPx);
    }

    private double geoToScreenY(double lat) {
        double centerPy = latToPixelY(centerLat, zoomLevel);
        double targetPy = latToPixelY(lat, zoomLevel);
        return (getHeight() * 0.5) + (targetPy - centerPy);
    }

    private void clampToTurkeyBounds() {
        centerLon = Math.max(TurkeyMapData.MIN_LON, Math.min(TurkeyMapData.MAX_LON, centerLon));
        centerLat = Math.max(TurkeyMapData.MIN_LAT, Math.min(TurkeyMapData.MAX_LAT, centerLat));
        zoomLevel = Math.max(4.8, Math.min(10.5, zoomLevel));
    }

    private void initMouseControls() {
        MouseAdapter adapter = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                lastDragPoint = e.getPoint();
                dragged = false;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (lastDragPoint == null) {
                    return;
                }
                int dx = e.getX() - lastDragPoint.x;
                int dy = e.getY() - lastDragPoint.y;
                if (Math.abs(dx) > 2 || Math.abs(dy) > 2) {
                    dragged = true;
                }
                double cpx = lonToPixelX(centerLon, zoomLevel) - dx;
                double cpy = latToPixelY(centerLat, zoomLevel) - dy;
                centerLon = pixelXToLon(cpx, zoomLevel);
                centerLat = pixelYToLat(cpy, zoomLevel);
                userAdjustedView = true;
                clampToTurkeyBounds();
                lastDragPoint = e.getPoint();
                repaint();
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                StationNode hit = findCityAt(e.getX(), e.getY(), 13.0);
                if (hit != hoveredNode) {
                    hoveredNode = hit;
                    repaint();
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (dragged || graph == null) {
                    return;
                }
                StationNode clicked = findCityAt(e.getX(), e.getY(), 14.0);
                if (clicked == null) {
                    return;
                }
                if (SwingUtilities.isLeftMouseButton(e)) {
                    startNodeId = clicked.getId();
                } else if (SwingUtilities.isRightMouseButton(e)) {
                    targetNodeId = clicked.getId();
                }
                if (onCitiesClicked != null) {
                    onCitiesClicked.accept(startNodeId, targetNodeId);
                }
                repaint();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                double delta = (e.getWheelRotation() < 0) ? 0.45 : -0.45;
                zoomLevel += delta;
                userAdjustedView = true;
                clampToTurkeyBounds();
                repaint();
            }
        };

        addMouseListener(adapter);
        addMouseMotionListener(adapter);
        addMouseWheelListener(adapter);
    }

    private StationNode findCityAt(int mx, int my, double radiusPx) {
        if (graph == null) {
            return null;
        }
        StationNode best = null;
        double bestDist = radiusPx;
        for (StationNode node : graph.getAllNodes()) {
            double[] ll = nodeLatLon.get(node.getId());
            if (ll == null) {
                continue;
            }
            double sx = geoToScreenX(ll[1]);
            double sy = geoToScreenY(ll[0]);
            double d = Math.hypot(sx - mx, sy - my);
            if (d <= bestDist) {
                bestDist = d;
                best = node;
            }
        }
        return best;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = UiTheme.hq(g);

        // 1. Katman: Türkiye Vektör Kara Parçası (Anında görünür, çevrimdışı da tam çalışır)
        drawTurkeyBasePolygon(g2);

        // 2. Katman: Google Maps Static API veya Gerçek Harita Karoları (Tiles)
        if (!googleMapsApiKey.isEmpty()) {
            drawGoogleStaticMapLayer(g2);
        } else {
            drawMapTilesLayer(g2);
        }

        // 3. Katman: Şehirlerarası Otoyollar, Seçilen Rota ve Şarj Durakları
        if (graph != null && graph.getNodeCount() > 0) {
            drawHighwayNetwork(g2);
            drawSelectedRoute(g2);
            drawCityStations(g2);
        }

        // 4. Katman: Üst Bilgi Şeridi
        drawMapOverlayHud(g2);
        g2.dispose();
    }

    private void drawTurkeyBasePolygon(Graphics2D g2) {
        Path2D turkeyShape = new Path2D.Double();
        for (int i = 0; i < TURKEY_OUTLINE.length; i++) {
            double sx = geoToScreenX(TURKEY_OUTLINE[i][0]);
            double sy = geoToScreenY(TURKEY_OUTLINE[i][1]);
            if (i == 0) {
                turkeyShape.moveTo(sx, sy);
            } else {
                turkeyShape.lineTo(sx, sy);
            }
        }
        turkeyShape.closePath();

        g2.setColor(new Color(248, 250, 252));
        g2.fill(turkeyShape);
        g2.setColor(new Color(148, 163, 184));
        g2.setStroke(new BasicStroke(2.0f));
        g2.draw(turkeyShape);
    }

    private void drawGoogleStaticMapLayer(Graphics2D g2) {
        int reqW = Math.min(640, Math.max(320, getWidth() / 2));
        int reqH = Math.min(640, Math.max(240, getHeight() / 2));
        int z = (int) Math.round(zoomLevel);

        String query = String.format(Locale.US,
                "https://maps.googleapis.com/maps/api/staticmap?center=%.4f,%.4f&zoom=%d&size=%dx%d&scale=2&maptype=roadmap&language=tr&region=TR&key=%s",
                centerLat, centerLon, z, reqW, reqH, googleMapsApiKey);

        if (googleStaticMapImage != null) {
            g2.drawImage(googleStaticMapImage, 0, 0, getWidth(), getHeight(), null);
        }

        if (!query.equals(lastGoogleMapQuery) && inFlightTiles.add("GMAPS_STATIC")) {
            lastGoogleMapQuery = query;
            tileExecutor.submit(() -> {
                try {
                    HttpRequest req = HttpRequest.newBuilder(URI.create(query))
                            .timeout(Duration.ofSeconds(6))
                            .GET()
                            .build();
                    HttpResponse<byte[]> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
                    if (resp.statusCode() == 200) {
                        BufferedImage img = ImageIO.read(new ByteArrayInputStream(resp.body()));
                        if (img != null) {
                            googleStaticMapImage = img;
                            SwingUtilities.invokeLater(this::repaint);
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    inFlightTiles.remove("GMAPS_STATIC");
                }
            });
        }
    }

    private void drawMapTilesLayer(Graphics2D g2) {
        int tileZoom = Math.max(4, Math.min(10, (int) Math.floor(zoomLevel)));
        double scale = Math.pow(2.0, zoomLevel - tileZoom);
        double tileScreenSize = 256.0 * scale;

        double centerWorldPx = lonToPixelX(centerLon, tileZoom);
        double centerWorldPy = latToPixelY(centerLat, tileZoom);

        int minTileX = (int) Math.floor((centerWorldPx - (getWidth() * 0.5) / scale) / 256.0);
        int maxTileX = (int) Math.floor((centerWorldPx + (getWidth() * 0.5) / scale) / 256.0);
        int minTileY = (int) Math.floor((centerWorldPy - (getHeight() * 0.5) / scale) / 256.0);
        int maxTileY = (int) Math.floor((centerWorldPy + (getHeight() * 0.5) / scale) / 256.0);

        int maxIndex = (1 << tileZoom) - 1;
        for (int tx = minTileX; tx <= maxTileX; tx++) {
            for (int ty = minTileY; ty <= maxTileY; ty++) {
                if (tx < 0 || tx > maxIndex || ty < 0 || ty > maxIndex) {
                    continue;
                }
                // Sadece Türkiye koordinat kutusuna denk gelen karoları yükle
                double tileWestLon = pixelXToLon(tx * 256.0, tileZoom);
                double tileEastLon = pixelXToLon((tx + 1) * 256.0, tileZoom);
                double tileNorthLat = pixelYToLat(ty * 256.0, tileZoom);
                double tileSouthLat = pixelYToLat((ty + 1) * 256.0, tileZoom);

                if (tileEastLon < TurkeyMapData.MIN_LON - 1.0 || tileWestLon > TurkeyMapData.MAX_LON + 1.0
                        || tileSouthLat > TurkeyMapData.MAX_LAT + 1.0 || tileNorthLat < TurkeyMapData.MIN_LAT - 1.0) {
                    continue;
                }

                String key = tileZoom + "/" + tx + "/" + ty;
                BufferedImage tileImg = tileCache.get(key);
                double drawX = (getWidth() * 0.5) + (tx * 256.0 - centerWorldPx) * scale;
                double drawY = (getHeight() * 0.5) + (ty * 256.0 - centerWorldPy) * scale;

                if (tileImg != null) {
                    g2.drawImage(tileImg, (int) Math.floor(drawX), (int) Math.floor(drawY),
                            (int) Math.ceil(tileScreenSize), (int) Math.ceil(tileScreenSize), null);
                } else {
                    requestTileAsync(key, tileZoom, tx, ty);
                }
            }
        }
    }

    private void requestTileAsync(String key, int z, int x, int y) {
        if (!inFlightTiles.add(key)) {
            return;
        }
        tileExecutor.submit(() -> {
            try {
                String url = "https://basemaps.cartocdn.com/rastertiles/voyager/" + z + "/" + x + "/" + y + ".png";
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .header("User-Agent", "JavaEvRoutePlannerStudentProject/1.0")
                        .timeout(Duration.ofSeconds(5))
                        .GET()
                        .build();
                HttpResponse<byte[]> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (resp.statusCode() == 200) {
                    BufferedImage img = ImageIO.read(new ByteArrayInputStream(resp.body()));
                    if (img != null) {
                        tileCache.put(key, img);
                        SwingUtilities.invokeLater(this::repaint);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                inFlightTiles.remove(key);
            }
        });
    }

    private void drawHighwayNetwork(Graphics2D g2) {
        int nodeCount = graph.getNodeCount();
        int stride = (nodeCount > 15_000) ? 5 : (nodeCount > 3_000 ? 2 : 1);

        g2.setColor(new Color(100, 116, 139, nodeCount > 1_000 ? 70 : 120));
        g2.setStroke(new BasicStroke(nodeCount > 1_000 ? 1.0f : 1.8f));

        int idx = 0;
        for (StationNode u : graph.getAllNodes()) {
            idx++;
            if (stride > 1 && idx % stride != 0) {
                continue;
            }
            double[] ll1 = nodeLatLon.get(u.getId());
            if (ll1 == null) {
                continue;
            }
            double x1 = geoToScreenX(ll1[1]);
            double y1 = geoToScreenY(ll1[0]);

            for (RoadEdge edge : graph.getNeighbors(u.getId())) {
                if (edge.getSourceId() < edge.getTargetId()) {
                    double[] ll2 = nodeLatLon.get(edge.getTargetId());
                    if (ll2 != null) {
                        g2.draw(new Line2D.Double(x1, y1, geoToScreenX(ll2[1]), geoToScreenY(ll2[0])));
                    }
                }
            }
        }
    }

    private void drawSelectedRoute(Graphics2D g2) {
        if (routeResult == null || !routeResult.isFound() || routeResult.getPath().size() < 2) {
            return;
        }
        List<StationNode> path = routeResult.getPath();

        // Google Maps tarzı kalın dış mavi çerçeve + parlak iç rota çizgisi
        g2.setColor(new Color(255, 255, 255, 220));
        g2.setStroke(new BasicStroke(9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        drawPolyline(g2, path);

        g2.setColor(new Color(31, 64, 175, 200));
        g2.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        drawPolyline(g2, path);

        g2.setColor(new Color(59, 130, 246));
        g2.setStroke(new BasicStroke(4.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        drawPolyline(g2, path);
    }

    private void drawPolyline(Graphics2D g2, List<StationNode> path) {
        for (int i = 0; i < path.size() - 1; i++) {
            double[] ll1 = nodeLatLon.get(path.get(i).getId());
            double[] ll2 = nodeLatLon.get(path.get(i + 1).getId());
            if (ll1 != null && ll2 != null) {
                g2.draw(new Line2D.Double(
                        geoToScreenX(ll1[1]), geoToScreenY(ll1[0]),
                        geoToScreenX(ll2[1]), geoToScreenY(ll2[0])));
            }
        }
    }

    private void drawCityStations(Graphics2D g2) {
        Set<Integer> routeIds = new HashSet<>();
        if (routeResult != null && routeResult.isFound()) {
            for (StationNode n : routeResult.getPath()) {
                routeIds.add(n.getId());
            }
        }

        Map<Integer, ChargingPlanResult.ChargingStop> dpChargeStops = new HashMap<>();
        if (dpPlan != null && dpPlan.isFeasible()) {
            for (ChargingPlanResult.ChargingStop stop : dpPlan.getStops()) {
                if (stop.getChargedKwh() > 0) {
                    dpChargeStops.put(stop.getStationId(), stop);
                }
            }
        }

        boolean isRealTurkeyMode = graph.getNodeCount() <= 100;
        double dotSize = isRealTurkeyMode ? 7.0 : 4.0;
        List<java.awt.Rectangle> placed = new java.util.ArrayList<>();

        // Önce işaretçilerin kendisini engel olarak kaydet (etiketler bunların üstüne gelmesin)
        for (int pinId : new int[]{startNodeId, targetNodeId}) {
            double[] ll = nodeLatLon.get(pinId);
            if (ll != null) {
                int sx = (int) geoToScreenX(ll[1]);
                int sy = (int) geoToScreenY(ll[0]);
                placed.add(new java.awt.Rectangle(sx - 10, sy - 10, 20, 20));
            }
        }

        // 1. Diğer şehir/istasyon noktaları
        List<Object[]> plainLabels = new java.util.ArrayList<>();
        for (StationNode node : graph.getAllNodes()) {
            int id = node.getId();
            if (id == startNodeId || id == targetNodeId || routeIds.contains(id)) {
                continue;
            }
            double[] ll = nodeLatLon.get(id);
            if (ll == null) {
                continue;
            }
            double sx = geoToScreenX(ll[1]);
            double sy = geoToScreenY(ll[0]);
            if (sx < -20 || sx > getWidth() + 20 || sy < -20 || sy > getHeight() + 20) {
                continue;
            }
            g2.setColor(node.hasCharger() ? new Color(51, 65, 85, 200) : new Color(148, 163, 184, 200));
            g2.fill(new Ellipse2D.Double(sx - dotSize * 0.5, sy - dotSize * 0.5, dotSize, dotSize));
            if (isRealTurkeyMode && zoomLevel >= 5.2) {
                plainLabels.add(new Object[]{extractShortCityName(node.getName()), sx, sy});
            }
        }

        // 2. Rota üzerindeki duraklar (işaretçiler)
        List<Object[]> chargeBadges = new java.util.ArrayList<>();
        List<Object[]> transitLabels = new java.util.ArrayList<>();
        if (routeResult != null && routeResult.isFound()) {
            for (StationNode node : routeResult.getPath()) {
                int id = node.getId();
                double[] ll = nodeLatLon.get(id);
                if (ll == null) {
                    continue;
                }
                double sx = geoToScreenX(ll[1]);
                double sy = geoToScreenY(ll[0]);
                ChargingPlanResult.ChargingStop chargeStop = dpChargeStops.get(id);
                if (chargeStop != null) {
                    g2.setColor(UiTheme.alpha(UiTheme.C_DP, 60));
                    g2.fill(new Ellipse2D.Double(sx - 13, sy - 13, 26, 26));
                    g2.setColor(UiTheme.C_DP);
                    g2.fill(new Ellipse2D.Double(sx - 7, sy - 7, 14, 14));
                    g2.setColor(Color.WHITE);
                    g2.setStroke(new BasicStroke(2f));
                    g2.draw(new Ellipse2D.Double(sx - 7, sy - 7, 14, 14));
                    placed.add(new java.awt.Rectangle((int) sx - 8, (int) sy - 8, 16, 16));
                    if (id != startNodeId) {
                        chargeBadges.add(new Object[]{node, chargeStop, sx, sy});
                    }
                } else if (id != startNodeId && id != targetNodeId) {
                    g2.setColor(Color.WHITE);
                    g2.fill(new Ellipse2D.Double(sx - 5, sy - 5, 10, 10));
                    g2.setColor(UiTheme.PRIMARY);
                    g2.setStroke(new BasicStroke(2f));
                    g2.draw(new Ellipse2D.Double(sx - 5, sy - 5, 10, 10));
                    if (isRealTurkeyMode) {
                        transitLabels.add(new Object[]{extractShortCityName(node.getName()), sx, sy});
                    }
                }
            }
        }

        // 3. Başlangıç ve varış işaretçileri
        drawPinDot(g2, startNodeId, UiTheme.MAP_START);
        drawPinDot(g2, targetNodeId, UiTheme.MAP_TARGET);

        // 4. Etiketler — öncelik sırasıyla, çakışmayacak konuma yerleştirilir
        ChargingPlanResult.ChargingStop startCharge = dpChargeStops.get(startNodeId);
        placePin(g2, startNodeId, UiTheme.MAP_START, "Kalkış: ", startCharge, placed);
        placePin(g2, targetNodeId, UiTheme.MAP_TARGET, "Varış: ", null, placed);
        for (Object[] b : chargeBadges) {
            StationNode node = (StationNode) b[0];
            ChargingPlanResult.ChargingStop cs = (ChargingPlanResult.ChargingStop) b[1];
            String city = extractShortCityName(node.getName());
            String full = String.format(Locale.US, "%s  +%.0f kWh", city, cs.getChargedKwh());
            String shortT = String.format(Locale.US, "+%.0f kWh", cs.getChargedKwh());
            placeBadge(g2, new String[]{full, shortT}, (double) b[2], (double) b[3], UiTheme.C_DP, true, placed);
        }
        g2.setFont(UiTheme.FONT_SMALL_BOLD);
        for (Object[] t : transitLabels) {
            placeText(g2, (String) t[0], (double) t[1], (double) t[2], UiTheme.TEXT, placed);
        }
        g2.setFont(UiTheme.FONT_TINY);
        for (Object[] t : plainLabels) {
            placeText(g2, (String) t[0], (double) t[1], (double) t[2], new Color(71, 85, 105), placed);
        }
    }

    private void drawPinDot(Graphics2D g2, int nodeId, Color color) {
        double[] ll = nodeLatLon.get(nodeId);
        if (graph.getNode(nodeId) == null || ll == null) {
            return;
        }
        double sx = geoToScreenX(ll[1]);
        double sy = geoToScreenY(ll[0]);
        g2.setColor(UiTheme.alpha(color, 60));
        g2.fill(new Ellipse2D.Double(sx - 15, sy - 15, 30, 30));
        g2.setColor(color);
        g2.fill(new Ellipse2D.Double(sx - 8, sy - 8, 16, 16));
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(2.2f));
        g2.draw(new Ellipse2D.Double(sx - 8, sy - 8, 16, 16));
    }

    private void placePin(Graphics2D g2, int nodeId, Color color, String prefix,
                          ChargingPlanResult.ChargingStop charge, List<java.awt.Rectangle> placed) {
        StationNode node = graph.getNode(nodeId);
        double[] ll = nodeLatLon.get(nodeId);
        if (node == null || ll == null) {
            return;
        }
        String city = extractShortCityName(node.getName());
        String text = prefix + city + (charge != null ? String.format(Locale.US, "  +%.0f kWh", charge.getChargedKwh()) : "");
        placeBadge(g2, new String[]{text, prefix + city}, geoToScreenX(ll[1]), geoToScreenY(ll[0]), color,
                charge != null, placed);
    }

    /** Rozeti noktanın çevresindeki 8 aday konumdan çakışmayan ilkine yerleştirir. */
    private void placeBadge(Graphics2D g2, String[] variants, double sx, double sy, Color accent, boolean bolt,
                            List<java.awt.Rectangle> placed) {
        g2.setFont(UiTheme.FONT_SMALL_BOLD);
        FontMetrics fm = g2.getFontMetrics();
        int h = 22;
        for (String text : variants) {
            int w = fm.stringWidth(text) + 16 + (bolt ? 14 : 0);
            int[][] cands = {
                    {12, -h + 2}, {12, -2}, {-w - 12, -h + 2}, {-w - 12, -2},
                    {-w / 2, -h - 12}, {-w / 2, 12}, {14, -h - 12}, {-w - 14, 12}, {14, 14}, {-w - 14, -h - 12}};
            for (int[] c : cands) {
                java.awt.Rectangle r = new java.awt.Rectangle((int) sx + c[0], (int) sy + c[1], w, h);
                if (r.x < 4 || r.y < 46 || r.x + r.width > getWidth() - 4 || r.y + r.height > getHeight() - 4) {
                    continue;
                }
                if (collides(r, placed)) {
                    continue;
                }
                placed.add(r);
                // Rozetten noktaya ince bağlantı çizgisi
                g2.setColor(UiTheme.alpha(accent, 140));
                g2.setStroke(new BasicStroke(1.2f));
                double ax = Math.max(r.x, Math.min(sx, r.x + r.width));
                double ay = Math.max(r.y, Math.min(sy, r.y + r.height));
                g2.draw(new Line2D.Double(sx, sy, ax, ay));
                drawMapBadge(g2, text, r.x, r.y + h - 5, accent, bolt);
                return;
            }
        }
    }

    private void placeText(Graphics2D g2, String text, double sx, double sy, Color color, List<java.awt.Rectangle> placed) {
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 2;
        int h = fm.getAscent();
        int[][] cands = {{7, -h / 2}, {-w - 7, -h / 2}, {-w / 2, -h - 6}, {-w / 2, 6}};
        for (int[] c : cands) {
            java.awt.Rectangle r = new java.awt.Rectangle((int) sx + c[0], (int) sy + c[1], w, h);
            if (r.y < 44 || r.x < 2 || r.x + r.width > getWidth() - 2 || collides(r, placed)) {
                continue;
            }
            placed.add(r);
            g2.setColor(new Color(255, 255, 255, 170));
            g2.drawString(text, r.x + 1, r.y + h - 1 + 1);
            g2.setColor(color);
            g2.drawString(text, r.x, r.y + h - 1);
            return;
        }
    }

    private static boolean collides(java.awt.Rectangle r, List<java.awt.Rectangle> placed) {
        java.awt.Rectangle grown = new java.awt.Rectangle(r.x - 2, r.y - 2, r.width + 4, r.height + 4);
        for (java.awt.Rectangle p : placed) {
            if (grown.intersects(p)) {
                return true;
            }
        }
        return false;
    }

    private void drawMapBadge(Graphics2D g2, String text, int x, int y, Color accent, boolean bolt) {
        g2.setFont(UiTheme.FONT_SMALL_BOLD);
        FontMetrics fm = g2.getFontMetrics();
        int iconW = bolt ? 14 : 0;
        int w = fm.stringWidth(text) + 16 + iconW;
        int h = 22;
        int top = y - h + 5;

        g2.setColor(new Color(0, 0, 0, 30));
        g2.fillRoundRect(x + 1, top + 2, w, h, 10, 10);
        g2.setColor(Color.WHITE);
        g2.fillRoundRect(x, top, w, h, 10, 10);
        g2.setColor(accent);
        g2.fillRoundRect(x, top, 4, h, 4, 4);
        if (bolt) {
            UiTheme.drawBolt(g2, x + 9, top + 5, 12, accent);
        }
        g2.setColor(UiTheme.TEXT);
        g2.drawString(text, x + 9 + iconW, y);
    }

    private void drawLegend(Graphics2D g2) {
        String[] labels = {"Kalkış", "Varış", "Şarj alınacak durak (DP)", "Geçilen şehir", "En az enerjili rota"};
        g2.setFont(UiTheme.FONT_SMALL);
        FontMetrics fm = g2.getFontMetrics();
        int rowH = 19;
        int w = 0;
        for (String l : labels) {
            w = Math.max(w, fm.stringWidth(l));
        }
        w += 44;
        int h = labels.length * rowH + 14;
        int x = 12;
        int y = getHeight() - h - 12;
        g2.setColor(new Color(255, 255, 255, 235));
        g2.fillRoundRect(x, y, w, h, 12, 12);
        g2.setColor(UiTheme.BORDER);
        g2.drawRoundRect(x, y, w, h, 12, 12);
        for (int i = 0; i < labels.length; i++) {
            int cy = y + 8 + rowH * i + rowH / 2;
            int cx = x + 18;
            switch (i) {
                case 0 -> dot(g2, cx, cy, 6, UiTheme.MAP_START);
                case 1 -> dot(g2, cx, cy, 6, UiTheme.MAP_TARGET);
                case 2 -> dot(g2, cx, cy, 6, UiTheme.C_DP);
                case 3 -> {
                    g2.setColor(Color.WHITE);
                    g2.fill(new Ellipse2D.Double(cx - 5, cy - 5, 10, 10));
                    g2.setColor(UiTheme.PRIMARY);
                    g2.setStroke(new BasicStroke(2f));
                    g2.draw(new Ellipse2D.Double(cx - 5, cy - 5, 10, 10));
                }
                default -> {
                    g2.setColor(UiTheme.PRIMARY);
                    g2.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(new Line2D.Double(cx - 8, cy, cx + 8, cy));
                }
            }
            g2.setColor(UiTheme.TEXT_2);
            g2.drawString(labels[i], x + 34, cy + 4);
        }
    }

    private void dot(Graphics2D g2, double cx, double cy, double r, Color c) {
        g2.setColor(c);
        g2.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(1.6f));
        g2.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    }

    private void drawMapOverlayHud(Graphics2D g2) {
        String info;
        if (hoveredNode != null) {
            info = hoveredNode.hasCharger()
                    ? String.format(Locale.US, "%s  ·  %.2f TL/kWh", hoveredNode.getName(), hoveredNode.getUnitPrice())
                    : hoveredNode.getName() + "  ·  şarj ünitesi yok";
        } else {
            info = "Sol tık: kalkış  ·  Sağ tık: varış  ·  Tekerlek: yakınlaştır  ·  Sürükle: kaydır";
        }
        g2.setFont(UiTheme.FONT_SMALL);
        FontMetrics fm = g2.getFontMetrics();
        int boxW = Math.min(getWidth() - 24, fm.stringWidth(info) + 24);

        g2.setColor(new Color(255, 255, 255, 235));
        g2.fillRoundRect(12, 12, boxW, 28, 12, 12);
        g2.setColor(UiTheme.BORDER);
        g2.drawRoundRect(12, 12, boxW, 28, 12, 12);
        g2.setColor(hoveredNode != null ? UiTheme.TEXT : UiTheme.TEXT_2);
        g2.drawString(info, 24, 30);

        drawLegend(g2);
    }

    private String extractShortCityName(String fullName) {
        int idx = fullName.indexOf('(');
        return idx > 0 ? fullName.substring(0, idx).trim() : fullName;
    }
}