import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * "Arama nasıl ilerliyor?" animasyonu: üç rota algoritmasını yan yana gösterir.
 * Dijkstra başlangıç etrafında her yöne genişler, A* sezgisel tahmin sayesinde hedefe doğru ilerler ve daha az
 * düğüm işler. Bellman-Ford düğümleri sırayla kesinleştirmez; her turda tüm kenarları gevşetir ve değerler
 * hiç değişmeyene kadar sürer.
 */
public class SearchAnimationPanel extends JPanel {

    private final SearchCanvas left = new SearchCanvas("Dijkstra", UiTheme.C_DIJKSTRA);
    private final SearchCanvas right = new SearchCanvas("A*", UiTheme.C_ASTAR);
    private final SearchCanvas bellman = new SearchCanvas("Bellman-Ford", UiTheme.C_BELLMAN);
    private final UiTheme.ActionButton playButton = new UiTheme.ActionButton("Animasyonu oynat", UiTheme.ButtonKind.PRIMARY);
    private final JLabel info = UiTheme.label(" ", UiTheme.FONT_SMALL, UiTheme.TEXT_2);
    private final Timer timer;
    private double progress = 1.0; // 0 = başlangıç, 1 = arama bitti
    private int maxLen = 1;

    public SearchAnimationPanel() {
        super(new BorderLayout(0, 10));
        setOpaque(false);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        controls.setOpaque(false);
        controls.add(playButton);
        controls.add(info);
        add(controls, BorderLayout.NORTH);

        JPanel canvases = new JPanel(new GridLayout(1, 3, 12, 0));
        canvases.setOpaque(false);
        canvases.add(left);
        canvases.add(right);
        canvases.add(bellman);
        canvases.setPreferredSize(new Dimension(600, 300));
        add(canvases, BorderLayout.CENTER);

        timer = new Timer(30, e -> {
            progress = Math.min(1.0, progress + 1.0 / 130.0);
            push();
            if (progress >= 1.0) {
                ((Timer) e.getSource()).stop();
                playButton.setText("Tekrar oynat");
            }
        });
        playButton.addActionListener(e -> {
            if (timer.isRunning()) {
                timer.stop();
                playButton.setText("Devam et");
            } else {
                if (progress >= 1.0) {
                    progress = 0.0;
                }
                playButton.setText("Duraklat");
                timer.start();
            }
        });
    }

    public void update(PlanSnapshot s) {
        timer.stop();
        progress = 1.0;
        playButton.setText("Animasyonu oynat");
        if (s == null || !s.routeFound()) {
            left.setData(null, null, null, -1, -1);
            right.setData(null, null, null, -1, -1);
            bellman.setData(null, null, null, -1, -1);
            bellman.setPasses(null, 0);
            playButton.setEnabled(false);
            info.setText(" ");
            return;
        }
        left.setData(s.graph, s.dijkstraVisitOrder, s.aStar.getPath(), s.startId, s.targetId);
        right.setData(s.graph, s.aStarVisitOrder, s.aStar.getPath(), s.startId, s.targetId);
        bellman.setData(s.graph, null, s.bellmanFord.getPath(), s.startId, s.targetId);
        bellman.setPasses(s.bellmanFordNodePasses, s.bellmanFordPasses);
        playButton.setEnabled(true);
        maxLen = Math.max(1, Math.max(s.dijkstraVisitOrder.size(), s.aStarVisitOrder.size()));
        int d = s.dijkstraVisitOrder.size();
        int a = s.aStarVisitOrder.size();
        info.setText((d > 0 && a < d ? "A*, Dijkstra'dan %" + UiTheme.fmt(100.0 * (d - a) / d, 0) + " daha az düğüm işler. "
                : "Dijkstra ve A* bu sorguda benzer sayıda düğüm işler. ")
                + "Bellman-Ford tur tur ilerler: koyu = değeri değişebilir, açık = kesinleşti.");
        push();
    }

    private void push() {
        int shown = (int) Math.round(progress * maxLen);
        left.setShown(shown);
        right.setShown(shown);
        bellman.setPassShown((int) Math.round(progress * bellman.passCount));
    }

    // ===================================================================== tuval

    static class SearchCanvas extends JComponent {
        private final String name;
        private final Color color;
        private Graph graph;
        private List<Integer> order = List.of();
        private List<StationNode> path = List.of();
        private int startId = -1;
        private int targetId = -1;
        private int shown;
        private double minX, maxX, minY, maxY;
        private final Map<Integer, Integer> rank = new HashMap<>();
        private Map<Integer, int[]> passes; // Bellman-Ford: düğüm -> {ilk tur, son değiştiği tur}
        private int passCount;
        private int passShown;

        SearchCanvas(String name, Color color) {
            this.name = name;
            this.color = color;
            setOpaque(false);
        }

        void setData(Graph g, List<Integer> order, List<StationNode> path, int s, int t) {
            this.graph = g;
            this.order = order == null ? List.of() : order;
            this.path = path == null ? List.of() : path;
            this.startId = s;
            this.targetId = t;
            rank.clear();
            for (int i = 0; i < this.order.size(); i++) {
                rank.put(this.order.get(i), i);
            }
            if (g != null) {
                minX = minY = Double.POSITIVE_INFINITY;
                maxX = maxY = Double.NEGATIVE_INFINITY;
                for (StationNode n : g.getAllNodes()) {
                    minX = Math.min(minX, n.getX());
                    maxX = Math.max(maxX, n.getX());
                    minY = Math.min(minY, n.getY());
                    maxY = Math.max(maxY, n.getY());
                }
            }
            repaint();
        }

        void setPasses(Map<Integer, int[]> passes, int passCount) {
            this.passes = passes;
            this.passCount = passCount;
            repaint();
        }

        void setPassShown(int pass) {
            this.passShown = pass;
            repaint();
        }

        void setShown(int shown) {
            this.shown = shown;
            repaint();
        }

        private double sx(double x, int w) {
            double scale = scale(w, getHeight());
            double offX = (w - (maxX - minX) * scale) / 2;
            return offX + (x - minX) * scale;
        }

        private double sy(double y, int h) {
            double scale = scale(getWidth(), h);
            double top = 30;
            double offY = top + (h - top - 8 - (maxY - minY) * scale) / 2;
            return offY + (maxY - y) * scale; // kuzey yukarıda
        }

        private double scale(int w, int h) {
            double sw = (w - 20) / Math.max(1e-9, maxX - minX);
            double sh = (h - 30 - 16) / Math.max(1e-9, maxY - minY);
            return Math.min(sw, sh);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UiTheme.hq(g);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(UiTheme.BG_SOFT);
            g2.fillRoundRect(0, 0, w - 1, h - 1, 12, 12);
            g2.setColor(UiTheme.BORDER);
            g2.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);

            int visited = Math.min(shown, order.size());
            boolean byPass = passes != null;
            boolean done = byPass ? passShown >= passCount : shown >= order.size() && !order.isEmpty();

            // Başlık
            g2.setColor(color);
            g2.fillOval(12, 11, 10, 10);
            g2.setFont(UiTheme.FONT_BODY_BOLD);
            g2.setColor(UiTheme.TEXT);
            g2.drawString(name, 28, 21);
            g2.setFont(UiTheme.FONT_SMALL);
            FontMetrics fm = g2.getFontMetrics();
            String cnt = byPass ? "tur: " + passShown + " / " + passCount + (done ? "  ·  bitti" : "")
                    : "işlenen düğüm: " + UiTheme.fmtInt(visited) + (done ? "  ·  bitti" : "");
            g2.setColor(done ? UiTheme.TEXT : UiTheme.TEXT_2);
            g2.drawString(cnt, w - fm.stringWidth(cnt) - 12, 21);

            if (graph == null) {
                Charts.drawEmpty(g2, w, h, "Rota yok");
                g2.dispose();
                return;
            }
            int n = graph.getNodeCount();
            boolean small = n <= 120;
            // Kenarlar (küçük graflarda)
            if (n <= 4000) {
                g2.setColor(new Color(0xDDE2EA));
                g2.setStroke(new BasicStroke(small ? 1.2f : 0.6f));
                for (StationNode a : graph.getAllNodes()) {
                    double ax = sx(a.getX(), w);
                    double ay = sy(a.getY(), h);
                    for (RoadEdge e : graph.getNeighbors(a.getId())) {
                        if (e.getTargetId() < a.getId()) {
                            continue;
                        }
                        StationNode b = graph.getNode(e.getTargetId());
                        g2.drawLine((int) ax, (int) ay, (int) sx(b.getX(), w), (int) sy(b.getY(), h));
                    }
                }
            }
            // Düğümler
            double r = small ? 4.5 : (n <= 2000 ? 2.4 : (n <= 12000 ? 1.4 : 0.9));
            Color fresh = color;
            Color old = UiTheme.mix(color, Color.WHITE, 0.45);
            int frontier = Math.max(3, visited / 12);
            for (StationNode a : graph.getAllNodes()) {
                Integer rk = rank.get(a.getId());
                double x = sx(a.getX(), w);
                double y = sy(a.getY(), h);
                int[] ps = byPass ? passes.get(a.getId()) : null;
                boolean reached = byPass ? ps != null && ps[0] <= passShown : rk != null && rk < visited;
                if (reached) {
                    boolean isFresh = !done && (byPass ? ps[1] >= passShown && ps[1] > 0 : rk >= visited - frontier);
                    g2.setColor(isFresh ? fresh : old);
                    double rr = isFresh ? r * 1.5 : r;
                    g2.fill(new Ellipse2D.Double(x - rr, y - rr, 2 * rr, 2 * rr));
                } else {
                    g2.setColor(new Color(0xC3CAD6));
                    if (r < 1.5) {
                        g2.fillRect((int) x, (int) y, 1, 1);
                    } else {
                        g2.fill(new Ellipse2D.Double(x - r * 0.7, y - r * 0.7, 1.4 * r, 1.4 * r));
                    }
                }
            }
            // Bulunan rota (arama bitince)
            if (done && path.size() > 1) {
                Path2D p = new Path2D.Double();
                for (int i = 0; i < path.size(); i++) {
                    double x = sx(path.get(i).getX(), w);
                    double y = sy(path.get(i).getY(), h);
                    if (i == 0) {
                        p.moveTo(x, y);
                    } else {
                        p.lineTo(x, y);
                    }
                }
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(p);
                g2.setColor(UiTheme.TEXT);
                g2.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(p);
            }
            marker(g2, startId, UiTheme.MAP_START, w, h);
            marker(g2, targetId, UiTheme.MAP_TARGET, w, h);
            g2.dispose();
        }

        private void marker(Graphics2D g2, int id, Color c, int w, int h) {
            StationNode n = graph.getNode(id);
            if (n == null) {
                return;
            }
            double x = sx(n.getX(), w);
            double y = sy(n.getY(), h);
            g2.setColor(Color.WHITE);
            g2.fill(new Ellipse2D.Double(x - 7.5, y - 7.5, 15, 15));
            g2.setColor(c);
            g2.fill(new Ellipse2D.Double(x - 5.5, y - 5.5, 11, 11));
        }
    }
}
