import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * "Şarj planı nasıl kuruluyor?" animasyonu: Greedy ile DP aynı rota üzerinde yan yana ilerler.
 * Greedy her durakta tek bir karar verir ve geri dönmez. DP her durak için tüm batarya seviyelerinin
 * maliyetini doldurur, tablo bitince en ucuz planı sondan başa doğru izleyerek çıkarır.
 * Yatay eksen durak, dikey eksen bataryadır (kWh).
 */
public class ChargeAnimationPanel extends JPanel {

    /** DP'nin geriye izleme aşamasının süresi (tablo doldurma süresine oranla). */
    private static final double TRACE_SHARE = 0.4;

    private final ChargeCanvas greedy = new ChargeCanvas("Greedy", UiTheme.C_GREEDY, false);
    private final ChargeCanvas dp = new ChargeCanvas("Dinamik Programlama", UiTheme.C_DP, true);
    private final UiTheme.ActionButton playButton = new UiTheme.ActionButton("Animasyonu oynat", UiTheme.ButtonKind.PRIMARY);
    private final Timer timer;
    private double progress = 1.0;
    private int frames = 200;

    public ChargeAnimationPanel() {
        super(new BorderLayout(0, 10));
        setOpaque(false);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        controls.setOpaque(false);
        controls.add(playButton);
        JLabel info = UiTheme.label("Yatay eksen durak, dikey eksen batarya (kWh). Greedy her durakta bir karar verir; "
                + "DP bütün seviyeleri hesaplar, sonra geriye izler.", UiTheme.FONT_SMALL, UiTheme.TEXT_2);
        controls.add(info);
        add(controls, BorderLayout.NORTH);

        JPanel canvases = new JPanel(new GridLayout(1, 2, 12, 0));
        canvases.setOpaque(false);
        canvases.add(greedy);
        canvases.add(dp);
        canvases.setPreferredSize(new Dimension(600, 300));
        add(canvases, BorderLayout.CENTER);

        timer = new Timer(30, e -> {
            progress = Math.min(1.0, progress + 1.0 / frames);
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
        boolean ok = s != null && s.routeFound() && s.bothPlansFeasible() && s.dp.getDpTable() != null;
        playButton.setEnabled(ok);
        greedy.setData(ok ? s.greedy.getStops() : null, ok ? s.dp.getDpTable() : null);
        dp.setData(ok ? s.dp.getStops() : null, ok ? s.dp.getDpTable() : null);
        frames = ok ? Math.max(150, Math.min(360, s.dp.getStops().size() * 20)) : 200;
        push();
    }

    private void push() {
        greedy.setProgress(progress);
        dp.setProgress(progress);
    }

    // ===================================================================== tuval

    static class ChargeCanvas extends JComponent {
        private final String name;
        private final Color color;
        private final boolean table; // true: DP tablosunu doldur, false: Greedy kararları
        private List<ChargingPlanResult.ChargingStop> stops;
        private double[][] cost;
        private double progress = 1.0;

        ChargeCanvas(String name, Color color, boolean table) {
            this.name = name;
            this.color = color;
            this.table = table;
            setOpaque(false);
        }

        void setData(List<ChargingPlanResult.ChargingStop> stops, double[][] cost) {
            this.stops = stops;
            this.cost = cost;
            repaint();
        }

        void setProgress(double p) {
            this.progress = p;
            repaint();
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
            g2.setColor(color);
            g2.fillOval(12, 11, 10, 10);
            g2.setFont(UiTheme.FONT_BODY_BOLD);
            g2.setColor(UiTheme.TEXT);
            g2.drawString(name, 28, 21);
            if (stops == null || cost == null) {
                Charts.drawEmpty(g2, w, h, "Geçerli bir şarj planı yok");
                g2.dispose();
                return;
            }

            int n = stops.size();
            int cap = cost[0].length - 1;
            double t = progress * n * (1 + TRACE_SHARE);
            int filled = (int) Math.min(n, Math.floor(t + 1e-9));                 // işlenen durak sayısı
            int traced = filled < n ? 0 : (int) Math.min(n, Math.round((t - n) / TRACE_SHARE)); // geri izlenen durak

            Rectangle2D plot = new Rectangle2D.Double(38, 36, w - 50, h - 36 - 58);
            double cw = plot.getWidth() / n;
            double unit = plot.getHeight() / (cap + 1);

            // Dikey eksen
            g2.setFont(UiTheme.FONT_TINY);
            FontMetrics fm = g2.getFontMetrics();
            for (int v : new int[]{0, cap / 2, cap}) {
                double y = plot.getMaxY() - (v + 0.5) * unit;
                g2.setColor(UiTheme.GRID);
                g2.drawLine((int) plot.getX(), (int) y, (int) plot.getMaxX(), (int) y);
                g2.setColor(UiTheme.TEXT_2);
                g2.drawString(String.valueOf(v), (int) plot.getX() - 6 - fm.stringWidth(String.valueOf(v)), (int) y + 4);
            }

            String status;
            String message;
            if (table) {
                paintTable(g2, plot, cw, unit, filled);
                if (traced > 0) {
                    paintTrace(g2, plot, cw, unit, traced);
                }
                boolean done = traced >= n;
                status = done ? "toplam: " + UiTheme.fmt(totalCost(n), 2) + " TL"
                        : UiTheme.fmtInt((long) filled * (cap + 1)) + " / " + UiTheme.fmtInt((long) n * (cap + 1)) + " hücre";
                message = done ? "Bitti: çizgi, tablodan okunan en ucuz plan."
                        : filled == 0 ? "Tablo boş, kalkıştan başlanıyor."
                        : filled < n ? label(filled - 1) + ": tüm batarya seviyelerinin en düşük ücreti hesaplandı."
                        : "Tablo doldu, en ucuz sonuçtan geriye izleniyor.";
            } else {
                paintGreedy(g2, plot, cw, unit, filled);
                status = (filled >= n ? "toplam: " : "şu ana kadar: ") + UiTheme.fmt(totalCost(filled), 2) + " TL";
                message = filled == 0 ? "Kalkıştan başlanıyor."
                        : filled >= n && progress >= 1.0 ? "Bitti: verilen kararlar sonradan değiştirilmedi."
                        : label(filled - 1) + ": " + reason(filled - 1);
            }

            // Durak adları (sığdığı kadar)
            g2.setFont(UiTheme.FONT_TINY);
            fm = g2.getFontMetrics();
            double nextFree = 0;
            int lastW = fm.stringWidth(shortLabel(n - 1));
            for (int i = 0; i < n; i++) {
                String s = shortLabel(i);
                int sw = fm.stringWidth(s);
                double x = Math.max(plot.getX(), Math.min(plot.getMaxX() - sw, plot.getX() + (i + 0.5) * cw - sw / 2.0));
                boolean last = i == n - 1;
                if (last || (x >= nextFree && x + sw + 10 < plot.getMaxX() - lastW)) {
                    g2.setColor(i < filled ? UiTheme.TEXT : UiTheme.TEXT_3);
                    g2.drawString(s, (int) x, (int) plot.getMaxY() + 15);
                    nextFree = x + sw + 10;
                }
            }

            g2.setFont(UiTheme.FONT_SMALL);
            fm = g2.getFontMetrics();
            g2.setColor(UiTheme.TEXT);
            g2.drawString(status, w - fm.stringWidth(status) - 12, 21);
            g2.setColor(UiTheme.TEXT_2);
            while (message.length() > 4 && fm.stringWidth(message) > w - 24) {
                message = message.substring(0, message.length() - 2) + "…";
            }
            g2.drawString(message, 12, h - 14);
            g2.dispose();
        }

        /** Greedy: gri = durağa varış bataryası, kırmızı = o durakta alınan enerji. */
        private void paintGreedy(Graphics2D g2, Rectangle2D plot, double cw, double unit, int filled) {
            double bw = Math.max(1, cw * 0.62);
            for (int i = 0; i < filled; i++) {
                ChargingPlanResult.ChargingStop st = stops.get(i);
                double x = plot.getX() + i * cw + (cw - bw) / 2;
                double arr = (st.getArrivalBatteryKwh() + 0.5) * unit;
                double add = st.getChargedKwh() * unit;
                g2.setColor(new Color(0xA9B4C6));
                g2.fill(new Rectangle2D.Double(x, plot.getMaxY() - arr, bw, arr));
                if (add > 0) {
                    g2.setColor(color);
                    g2.fill(new Rectangle2D.Double(x, plot.getMaxY() - arr - add, bw, add));
                }
            }
        }

        /** DP: her sütun bir durak, her hücre bir batarya seviyesi; koyu = o durakta daha pahalı. */
        private void paintTable(Graphics2D g2, Rectangle2D plot, double cw, double unit, int filled) {
            for (int i = 0; i < filled; i++) {
                double min = Double.POSITIVE_INFINITY;
                double max = 0;
                for (double v : cost[i]) {
                    if (!Double.isInfinite(v)) {
                        min = Math.min(min, v);
                        max = Math.max(max, v);
                    }
                }
                for (int b = 0; b < cost[i].length; b++) {
                    double v = cost[i][b];
                    g2.setColor(Double.isInfinite(v) ? DpTablePage.HEAT_NONE
                            : DpTablePage.heatColor(max - min > 1e-9 ? (v - min) / (max - min) : 0));
                    int x0 = (int) Math.round(plot.getX() + i * cw);
                    int x1 = (int) Math.round(plot.getX() + (i + 1) * cw);
                    int y0 = (int) Math.round(plot.getMaxY() - (b + 1) * unit);
                    int y1 = (int) Math.round(plot.getMaxY() - b * unit);
                    g2.fillRect(x0, y0, Math.max(1, x1 - x0 - (cw > 5 ? 1 : 0)), Math.max(1, y1 - y0));
                }
            }
        }

        /** Seçilen plan: son duraktan başa doğru, her durağın ayrılış bataryası. */
        private void paintTrace(Graphics2D g2, Rectangle2D plot, double cw, double unit, int traced) {
            int n = stops.size();
            Path2D p = new Path2D.Double();
            for (int k = 0; k < traced; k++) {
                int i = n - 1 - k;
                double x = plot.getX() + (i + 0.5) * cw;
                double y = plot.getMaxY() - (stops.get(i).getDepartureBatteryKwh() + 0.5) * unit;
                if (k == 0) {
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

        private double totalCost(int count) {
            double sum = 0;
            for (int i = 0; i < count; i++) {
                sum += stops.get(i).getStopCostTl();
            }
            return sum;
        }

        /** Greedy kuralının bu durakta verdiği karar (GreedyChargingPlanner ile aynı kural). */
        private String reason(int i) {
            int n = stops.size();
            ChargingPlanResult.ChargingStop st = stops.get(i);
            if (i == n - 1) {
                return "varış.";
            }
            if (!st.hasCharger()) {
                return "şarj ünitesi yok, geçildi.";
            }
            int next = i + 1;
            while (next < n - 1 && !stops.get(next).hasCharger()) {
                next++;
            }
            String amount = st.getChargedKwh() > 0 ? "+" + UiTheme.fmt(st.getChargedKwh(), 0) + " kWh" : "şarj gerekmedi";
            if (next == n - 1) {
                return "sıradaki nokta varış, yetecek kadar (" + amount + ").";
            }
            String here = UiTheme.fmt(st.getUnitPrice(), 2);
            String there = UiTheme.fmt(stops.get(next).getUnitPrice(), 2);
            return st.getUnitPrice() < stops.get(next).getUnitPrice()
                    ? here + " TL, sonraki " + there + " TL. Burası ucuz, doldur (" + amount + ")."
                    : here + " TL, sonraki " + there + " TL. Yetecek kadar al (" + amount + ").";
        }

        private String label(int i) {
            return (i + 1) + ". " + Charts.shortName(stops.get(i).getStationName());
        }

        private String shortLabel(int i) {
            return Charts.shortName(stops.get(i).getStationName());
        }
    }
}
