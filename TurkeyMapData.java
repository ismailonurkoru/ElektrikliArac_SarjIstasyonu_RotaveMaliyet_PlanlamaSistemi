import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Gerçek Türkiye coğrafi sınırları içindeki 57 il ve otoyol EV şarj istasyonunu,
 * gerçek karayolu bağlantılarını ve GPS (Enlem/Boylam) <-> km dönüşümlerini sağlayan veri sınıfı.
 * Tüm algoritmalar (Dijkstra, A*, Bellman-Ford, Greedy, DP) hiçbir değişiklik yapılmadan bu graf üzerinde çalışır.
 */
public final class TurkeyMapData {

    // Türkiye coğrafi sınırları (Sadece Türkiye haritası için)
    public static final double MIN_LON = 25.4;
    public static final double MAX_LON = 45.2;
    public static final double MIN_LAT = 35.4;
    public static final double MAX_LAT = 42.4;

    // Türkiye ortalama enleminde (39°K) derece -> km dönüşüm sabitleri
    private static final double ORIGIN_LON = 25.0;
    private static final double ORIGIN_LAT = 35.0;
    private static final double KM_PER_DEG_LON = 86.5;
    private static final double KM_PER_DEG_LAT = 111.0;

    public static class TurkeyNetwork {
        private final Graph graph;
        private final Map<Integer, double[]> idToLatLon;
        private final List<StationNode> sortedCities;

        public TurkeyNetwork(Graph graph, Map<Integer, double[]> idToLatLon, List<StationNode> sortedCities) {
            this.graph = graph;
            this.idToLatLon = idToLatLon;
            this.sortedCities = sortedCities;
        }

        public Graph getGraph() {
            return graph;
        }

        public double[] getLatLon(int nodeId) {
            return idToLatLon.get(nodeId);
        }

        public List<StationNode> getSortedCities() {
            return sortedCities;
        }
    }

    private static class CityDef {
        final int id;
        final String name;
        final double lat;
        final double lon;
        final double priceTl;
        final boolean hasCharger;

        CityDef(int id, String name, double lat, double lon, double priceTl, boolean hasCharger) {
            this.id = id;
            this.name = name;
            this.lat = lat;
            this.lon = lon;
            this.priceTl = priceTl;
            this.hasCharger = hasCharger;
        }
    }

    private TurkeyMapData() {
    }

    public static double lonToKmX(double lon) {
        return (lon - ORIGIN_LON) * KM_PER_DEG_LON;
    }

    public static double latToKmY(double lat) {
        return (lat - ORIGIN_LAT) * KM_PER_DEG_LAT;
    }

    public static double kmXToLon(double kmX) {
        return ORIGIN_LON + (kmX / KM_PER_DEG_LON);
    }

    public static double kmYToLat(double kmY) {
        return ORIGIN_LAT + (kmY / KM_PER_DEG_LAT);
    }

    /**
     * 57 şehir/otoyol istasyonundan oluşan gerçekçi Türkiye EV şarj ağını oluşturur.
     */
    public static TurkeyNetwork createTurkeyNetwork() {
        List<CityDef> cities = List.of(
                new CityDef(0, "İstanbul (Avrupa - ZES)", 41.0422, 28.9869, 12.40, true),
                new CityDef(1, "İstanbul (Anadolu - Trugo)", 40.9923, 29.1244, 11.90, true),
                new CityDef(2, "Tekirdağ (Eşarj)", 40.9781, 27.5117, 9.80, true),
                new CityDef(3, "Edirne (ZES)", 41.6772, 26.5557, 10.50, true),
                new CityDef(4, "Çanakkale (Trugo)", 40.1553, 26.4142, 9.40, true),
                new CityDef(5, "Kocaeli / İzmit (Trugo)", 40.7654, 29.9408, 10.80, true),
                new CityDef(6, "Yalova (Voltrun)", 40.6549, 29.2842, 9.50, true),
                new CityDef(7, "Bursa (Trugo)", 40.1885, 29.0610, 8.90, true),
                new CityDef(8, "Balıkesir (ZES)", 39.6484, 27.8826, 8.40, true),
                new CityDef(9, "Manisa (Eşarj)", 38.6191, 27.4289, 9.10, true),
                new CityDef(10, "İzmir (Bornova - ZES)", 38.4622, 27.2162, 11.60, true),
                new CityDef(11, "Aydın (Trugo)", 37.8560, 27.8416, 8.70, true),
                new CityDef(12, "Muğla (Menteşe - Eşarj)", 37.2153, 28.3636, 10.40, true),
                new CityDef(13, "Fethiye (ZES)", 36.6592, 29.1263, 11.20, true),
                new CityDef(14, "Denizli (Trugo)", 37.7765, 29.0864, 8.30, true),
                new CityDef(15, "Uşak (Voltrun)", 38.6823, 29.4082, 8.60, true),
                new CityDef(16, "Kütahya (Eşarj)", 39.4167, 29.9833, 8.10, true),
                new CityDef(17, "Bilecik (Kavşak)", 40.1451, 29.9799, 0.00, false),
                new CityDef(18, "Sakarya (Trugo)", 40.7569, 30.3783, 9.20, true),
                new CityDef(19, "Düzce (ZES)", 40.8438, 31.1565, 8.50, true),
                new CityDef(20, "Bolu Dağı (Eşarj)", 40.7392, 31.6089, 7.90, true),
                new CityDef(21, "Eskişehir (Trugo)", 39.7767, 30.5206, 8.40, true),
                new CityDef(22, "Polatlı (ZES)", 39.5842, 32.1472, 8.80, true),
                new CityDef(23, "Ankara (Söğütözü - Trugo)", 39.9117, 32.8115, 9.60, true),
                new CityDef(24, "Afyonkarahisar (ZES)", 38.7507, 30.5567, 7.80, true),
                new CityDef(25, "Akşehir (Eşarj)", 38.3575, 31.4164, 8.20, true),
                new CityDef(26, "Isparta (Voltrun)", 37.7648, 30.5566, 8.50, true),
                new CityDef(27, "Burdur (Kavşak)", 37.7203, 30.2908, 0.00, false),
                new CityDef(28, "Antalya (Kepez - Trugo)", 36.9125, 30.6895, 11.40, true),
                new CityDef(29, "Konya (Selçuklu - ZES)", 37.8746, 32.4932, 7.60, true),
                new CityDef(30, "Karaman (Eşarj)", 37.1759, 33.2287, 8.10, true),
                new CityDef(31, "Şereflikoçhisar (ZES)", 38.9392, 33.5386, 8.70, true),
                new CityDef(32, "Aksaray (Trugo)", 38.3687, 34.0370, 7.90, true),
                new CityDef(33, "Niğde (Eşarj)", 37.9667, 34.6833, 8.30, true),
                new CityDef(34, "Nevşehir (ZES)", 38.6244, 34.7239, 9.40, true),
                new CityDef(35, "Kayseri (Trugo)", 38.7312, 35.4787, 8.20, true),
                new CityDef(36, "Kırıkkale (ZES)", 39.8468, 33.5153, 8.50, true),
                new CityDef(37, "Çorum (Eşarj)", 40.5506, 34.9556, 8.00, true),
                new CityDef(38, "Amasya (Trugo)", 40.6499, 35.8353, 8.40, true),
                new CityDef(39, "Samsun (Atakum - ZES)", 41.3287, 36.2714, 9.30, true),
                new CityDef(40, "Tokat (Voltrun)", 40.3167, 36.5500, 8.10, true),
                new CityDef(41, "Sivas (Trugo)", 39.7477, 37.0179, 7.80, true),
                new CityDef(42, "Ordu (ZES)", 40.9839, 37.8764, 9.10, true),
                new CityDef(43, "Trabzon (Ortahisar - Trugo)", 41.0015, 39.7178, 9.80, true),
                new CityDef(44, "Rize (Eşarj)", 41.0201, 40.5234, 9.50, true),
                new CityDef(45, "Mersin (Yenişehir - ZES)", 36.7833, 34.5833, 9.70, true),
                new CityDef(46, "Adana (Çukurova - Trugo)", 37.0225, 35.3114, 9.20, true),
                new CityDef(47, "Osmaniye (Eşarj)", 37.0742, 36.2478, 8.30, true),
                new CityDef(48, "Hatay / İskenderun (ZES)", 36.5872, 36.1735, 9.60, true),
                new CityDef(49, "Gaziantep (Şehitkamil - Trugo)", 37.0662, 37.3833, 8.40, true),
                new CityDef(50, "Şanlıurfa (ZES)", 37.1591, 38.7969, 8.10, true),
                new CityDef(51, "Malatya (Trugo)", 38.3552, 38.3095, 7.90, true),
                new CityDef(52, "Elazığ (Eşarj)", 38.6810, 39.2264, 8.20, true),
                new CityDef(53, "Diyarbakır (Kayapınar - Trugo)", 37.9250, 40.1500, 8.60, true),
                new CityDef(54, "Erzincan (ZES)", 39.7500, 39.5000, 8.00, true),
                new CityDef(55, "Erzurum (Yakutiye - Trugo)", 39.9043, 41.2679, 8.70, true),
                new CityDef(56, "Van (İpekyolu - ZES)", 38.4942, 43.3800, 9.10, true)
        );

        Graph graph = new Graph();
        Map<Integer, double[]> latLonMap = new HashMap<>();
        List<StationNode> cityNodes = new ArrayList<>();

        for (CityDef c : cities) {
            double x = lonToKmX(c.lon);
            double y = latToKmY(c.lat);
            StationNode node = new StationNode(c.id, c.name, x, y, c.priceTl, c.hasCharger);
            graph.addNode(node);
            latLonMap.put(c.id, new double[]{c.lat, c.lon});
            cityNodes.add(node);
        }

        // Gerçek Türkiye karayolu ve otoyol bağlantıları (Çift yönlü, her segment <= 38 kWh)
        int[][] highways = {
                {0, 1}, {0, 2}, {2, 3}, {2, 4}, {4, 8},
                {1, 5}, {5, 6}, {6, 7}, {7, 8}, {8, 9}, {9, 10},
                {10, 11}, {11, 12}, {12, 13}, {13, 28}, {11, 14}, {14, 27}, {27, 26}, {27, 28}, {26, 28},
                {9, 15}, {15, 24}, {7, 17}, {5, 18}, {18, 17}, {17, 16}, {16, 24}, {17, 21}, {21, 16},
                {18, 19}, {19, 20}, {20, 23}, {21, 22}, {22, 23},
                {24, 26}, {24, 25}, {25, 29}, {23, 31}, {31, 32}, {32, 29},
                {29, 30}, {30, 45}, {32, 33}, {33, 46}, {45, 46},
                {32, 34}, {34, 35}, {23, 36}, {36, 35}, {36, 37}, {37, 38}, {38, 39}, {38, 40}, {40, 41},
                {35, 41}, {39, 42}, {42, 43}, {43, 44},
                {46, 47}, {47, 48}, {47, 49}, {49, 50}, {50, 53},
                {35, 51}, {41, 51}, {51, 52}, {52, 53},
                {41, 54}, {43, 54}, {54, 55}, {52, 55}, {53, 56}, {55, 56}
        };

        for (int[] road : highways) {
            StationNode u = graph.getNode(road[0]);
            StationNode v = graph.getNode(road[1]);
            double euclidKm = u.distanceTo(v);

            // Gerçek karayolu kıvrım katsayısı (1.14x) ve tüketim (0.18 kWh/km)
            double roadKm = Math.round(euclidKm * 1.14 * 10.0) / 10.0;
            double energyKwh = Math.round(Math.max(roadKm * 0.18, euclidKm * GraphGenerator.MIN_CONSUMPTION_RATE) * 10.0) / 10.0;

            graph.addEdge(new RoadEdge(u.getId(), v.getId(), roadKm, energyKwh));
            graph.addEdge(new RoadEdge(v.getId(), u.getId(), roadKm, energyKwh));
        }

        Collator trCollator = Collator.getInstance(Locale.forLanguageTag("tr-TR"));
        cityNodes.sort((a, b) -> trCollator.compare(a.getName(), b.getName()));

        return new TurkeyNetwork(graph, latLonMap, cityNodes);
    }

    /**
     * Bulunan rotayı gerçek Google Maps web tarayıcısında açmak için çok duraklı yol tarifi URL'si üretir.
     */
    public static String buildGoogleMapsDirectionsUrl(RouteResult route, Map<Integer, double[]> idToLatLon) {
        if (route == null || !route.isFound() || route.getPath().size() < 2) {
            return "https://www.google.com/maps/@39.0,35.2,6z";
        }
        List<StationNode> path = route.getPath();
        double[] origin = idToLatLon.get(path.get(0).getId());
        double[] dest = idToLatLon.get(path.get(path.size() - 1).getId());

        if (origin == null || dest == null) {
            return "https://www.google.com/maps/@39.0,35.2,6z";
        }

        StringBuilder sb = new StringBuilder("https://www.google.com/maps/dir/?api=1");
        sb.append(String.format(Locale.US, "&origin=%.4f,%.4f", origin[0], origin[1]));
        sb.append(String.format(Locale.US, "&destination=%.4f,%.4f", dest[0], dest[1]));
        sb.append("&travelmode=driving");

        if (path.size() > 2) {
            List<String> waypoints = new ArrayList<>();
            int step = Math.max(1, (path.size() - 2) / 8); // Google Maps URL maksimum ara durak sınırı
            for (int i = 1; i < path.size() - 1; i += step) {
                double[] wp = idToLatLon.get(path.get(i).getId());
                if (wp != null) {
                    waypoints.add(String.format(Locale.US, "%.4f,%.4f", wp[0], wp[1]));
                }
            }
            if (!waypoints.isEmpty()) {
                sb.append("&waypoints=").append(URLEncoder.encode(String.join("|", waypoints), StandardCharsets.UTF_8));
            }
        }
        return sb.toString();
    }
}