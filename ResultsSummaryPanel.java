import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.List;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * Performans testinin "Özet" görünümü: "Hangi algoritma daha iyi?" sorusuna tek ekranda cevap.
 *  - 4 büyük rakam (en önemli bulgular)
 *  - Rota bulma ve şarj planlama için algoritma karneleri (en iyi hücre yeşil)
 *  - Tek cümlelik öneri
 * Tüm değerler benchmark_*.csv dosyalarından okunur; test yeniden çalıştırılınca güncellenir.
 */
public class ResultsSummaryPanel extends JPanel {

    private final BigFact f1 = new BigFact(UiTheme.SUCCESS);
    private final BigFact f2 = new BigFact(UiTheme.C_ASTAR);
    private final BigFact f3 = new BigFact(UiTheme.C_DP);
    private final BigFact f4 = new BigFact(UiTheme.C_BACKTRACK);
    private final ScoreTable routeTable = new ScoreTable();
    private final ScoreTable chargeTable = new ScoreTable();
    private final UiTheme.Banner routeVerdict = new UiTheme.Banner();
    private final UiTheme.Banner chargeVerdict = new UiTheme.Banner();
    private final UiTheme.Banner finalVerdict = new UiTheme.Banner();

    public ResultsSummaryPanel() {
        super(new BorderLayout());
        setOpaque(false);
        UiTheme.Page page = new UiTheme.Page();
        page.setBorder(new EmptyBorder(0, 0, 0, 0));

        page.addRow(UiTheme.stack(3,
                UiTheme.label("Sonuç: hangi algoritma daha iyi?", UiTheme.FONT_H1, UiTheme.TEXT),
                UiTheme.label("Performans testinin sonuçları tek bakışta. Yeşil hücre = o satırda en iyi. "
                        + "Ayrıntılı grafikler ve tablolar diğer sekmelerde.", UiTheme.FONT_SMALL, UiTheme.TEXT_2)), 12);
        page.addRow(UiTheme.columns(12, f1, f2, f3, f4), 12);

        page.addRow(UiTheme.columns(12,
                UiTheme.section("Rota bulma karnesi", "Aynı problem: kalkıştan varışa en az kWh harcayan yol",
                        UiTheme.stack(10, routeTable, routeVerdict)),
                UiTheme.section("Şarj planlama karnesi", "Aynı problem: rotada en düşük toplam ücretli şarj planı",
                        UiTheme.stack(10, chargeTable, chargeVerdict))), 12);
        page.addRow(finalVerdict, 0);
        add(UiTheme.pageScroll(page), BorderLayout.CENTER);
    }

    public void update(List<BenchmarkRunner.BenchmarkRecord> main, List<BenchmarkRunner.ExponentialRecord> exp) {
        if (main.isEmpty()) {
            f1.set("–", "Henüz sonuç yok. Üstteki 'Performans testini çalıştır' butonuna basın.");
            f2.set("–", " ");
            f3.set("–", " ");
            f4.set("–", " ");
            routeTable.setData(null, null, null);
            chargeTable.setData(null, null, null);
            routeVerdict.show(" ", UiTheme.BG_SOFT, UiTheme.PRIMARY);
            chargeVerdict.show(" ", UiTheme.BG_SOFT, UiTheme.PRIMARY);
            finalVerdict.show("Sonuçları görmek için performans testini çalıştırın.", UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY);
            return;
        }
        BenchmarkRunner.BenchmarkRecord big = main.get(main.size() - 1);
        boolean allEqual = true;
        double sumSave = 0;
        double sumDev = 0;
        double maxDev = 0;
        for (BenchmarkRunner.BenchmarkRecord r : main) {
            allEqual &= Math.abs(r.dijkstraEnergy - r.aStarEnergy) < 1e-3 && Math.abs(r.dijkstraEnergy - r.bfEnergy) < 1e-3;
            sumSave += r.avgAStarSavingPct;
            sumDev += r.avgDeviationPct;
            maxDev = Math.max(maxDev, r.maxDeviationPct);
        }
        double save = sumSave / main.size();
        double dev = sumDev / main.size();

        int lastBtK = 0;
        int maxK = 0;
        double dpAtMax = 0;
        for (BenchmarkRunner.ExponentialRecord e : exp) {
            if (!e.btTimedOut) {
                lastBtK = e.stops;
            }
            maxK = e.stops;
            dpAtMax = e.dpMs;
        }

        // ---- Büyük rakamlar
        f1.set(allEqual ? "3 / 3" : "UYUMSUZ", allEqual
                ? "rota algoritması her ölçekte <b>aynı optimal rotayı</b> buldu (100 – " + UiTheme.fmtInt(big.nodeCount) + " düğüm)"
                : "rota algoritmaları farklı sonuç buldu — kontrol edin");
        f2.set("%" + UiTheme.fmt(save, 0), "<b>daha az düğüm</b>: A*, rastgele sorgularda Dijkstra'dan bu kadar az iş yaptı");
        f3.set("%" + UiTheme.fmt(dev, 0), "<b>daha ucuz</b>: DP planı, Greedy planına göre ortalama bu kadar tasarruf etti");
        f4.set(exp.isEmpty() ? "–" : maxK + " durak",
                exp.isEmpty() ? " " : "DP " + UiTheme.fmtMs(dpAtMax) + "'de çözdü; kaba kuvvet (Backtracking) <b>en fazla "
                        + lastBtK + " durak</b> çözebildi");

        // ---- Rota karnesi
        String n = UiTheme.fmtInt(big.nodeCount) + " düğüm";
        routeTable.setData(new String[]{"Dijkstra", "A*", "Bellman-Ford"},
                new Color[]{UiTheme.C_DIJKSTRA, UiTheme.C_ASTAR, UiTheme.C_BELLMAN},
                new Row[]{
                        new Row("Doğru (optimal) rota", cells(check("evet"), check("evet"), check("evet")), -1),
                        new Row("İş miktarı (" + n + ")", values(
                                new double[]{big.dijkstraRelax, big.aStarRelax, big.bfRelax},
                                new String[]{words(big.dijkstraRelax), words(big.aStarRelax), words(big.bfRelax)}),
                                argMin(big.dijkstraRelax, big.aStarRelax, big.bfRelax)),
                        new Row("Süre (" + n + ")", values(
                                new double[]{big.dijkstraMs, big.aStarMs, big.bfMs},
                                new String[]{UiTheme.fmtMs(big.dijkstraMs), UiTheme.fmtMs(big.aStarMs), UiTheme.fmtMs(big.bfMs)}),
                                argMin(big.dijkstraMs, big.aStarMs, big.bfMs)),
                        new Row("Bellek (" + n + ")", values(
                                new double[]{big.dijkstraKb, big.aStarKb, big.bfKb},
                                new String[]{UiTheme.fmtKb(big.dijkstraKb), UiTheme.fmtKb(big.aStarKb), UiTheme.fmtKb(big.bfKb)}),
                                argMin(big.dijkstraKb, big.aStarKb, big.bfKb)),
                        new Row("Negatif kenar desteği", cells(cross("yok"), cross("yok"), check("var")), 2),
                        new Row("Karmaşıklık", cells(text("O((V+E) log V)"), text("O((V+E) log V)"), text("O(V·E)")), -1)
                });
        routeVerdict.show("<b>Önerimiz: A*.</b> Üçü de aynı doğru rotayı buluyor; A* hedefe yöneldiği için en az işi yapıyor "
                + "(rastgele sorgularda %" + UiTheme.fmt(save, 0) + " daha az düğüm). Bellman-Ford yavaş ama negatif enerjili yollar "
                + "olursa doğru kalan tek yöntem.", UiTheme.SUCCESS_SOFT, UiTheme.SUCCESS);

        // ---- Şarj karnesi
        String k = big.routeStops + " duraklı rota";
        chargeTable.setData(new String[]{"Greedy", "Dinamik Prog.", "Backtracking"},
                new Color[]{UiTheme.C_GREEDY, UiTheme.C_DP, UiTheme.C_BACKTRACK},
                new Row[]{
                        new Row("Her zaman en ucuz plan", cells(cross("hayır"), check("evet"), check("evet")), 1, 2),
                        new Row("Ort. fazla maliyet", cells(text("+%" + UiTheme.fmt(dev, 1)), text("%0"), text("%0")), 1, 2),
                        new Row("En kötü fazla maliyet", cells(text("+%" + UiTheme.fmt(maxDev, 1)), text("%0"), text("%0")), 1, 2),
                        new Row("Süre (" + k + ")", cells(text(UiTheme.fmtMs(big.greedyMs)), text(UiTheme.fmtMs(big.dpMs)),
                                cross("çözemez")), 0),
                        new Row("Çözebildiği rota uzunluğu", cells(check("sınırsız"), check("sınırsız"),
                                cross("≈ " + lastBtK + " durak")), 0, 1),
                        new Row("Karmaşıklık", cells(text("O(K)"), text("O(K·B)"), text("O(B^K)")), -1)
                });
        chargeVerdict.show("<b>Önerimiz: Dinamik Programlama.</b> Her zaman en ucuz planı buluyor ve bunun bedeli "
                + "1 ms'nin altında. Greedy hızlı ama ortalama %" + UiTheme.fmt(dev, 0) + " pahalı; Backtracking optimal ama üstel.",
                UiTheme.SUCCESS_SOFT, UiTheme.SUCCESS);

        finalVerdict.show("<b>Sonuç:</b> rota bulmak için <b>A*</b>, şarj planlamak için <b>Dinamik Programlama</b>. "
                + "İkisi birlikte hem en az enerjiyi hem en düşük ücreti, ihmal edilebilir sürede garanti ediyor.",
                UiTheme.SUCCESS_SOFT, UiTheme.SUCCESS);
    }

    private static String words(double v) {
        return Charts.compact(v).replace(" mn", " milyon");
    }

    private static int argMin(double... v) {
        int best = 0;
        for (int i = 1; i < v.length; i++) {
            if (v[i] < v[best]) {
                best = i;
            }
        }
        return best;
    }

    // ===================================================================== hücre modeli

    static final class Cell {
        final String text;
        final int icon; // 1 = onay, -1 = çarpı, 0 = yok

        Cell(String text, int icon) {
            this.text = text;
            this.icon = icon;
        }
    }

    static final class Row {
        final String label;
        final Cell[] cells;
        final int[] best; // en iyi sütun(lar); boş veya -1 = vurgulama yok

        Row(String label, Cell[] cells, int... best) {
            this.label = label;
            this.cells = cells;
            this.best = best;
        }

        boolean isBest(int col) {
            for (int b : best) {
                if (b == col) {
                    return true;
                }
            }
            return false;
        }
    }

    private static Cell check(String t) {
        return new Cell(t, 1);
    }

    private static Cell cross(String t) {
        return new Cell(t, -1);
    }

    private static Cell text(String t) {
        return new Cell(t, 0);
    }

    private static Cell[] cells(Cell... c) {
        return c;
    }

    private static Cell[] values(double[] v, String[] labels) {
        Cell[] c = new Cell[v.length];
        for (int i = 0; i < v.length; i++) {
            c[i] = text(labels[i]);
        }
        return c;
    }

    // ===================================================================== büyük rakam kartı

    static class BigFact extends UiTheme.CardPanel {
        private final JLabel value;
        private final JLabel sentence;

        BigFact(Color accent) {
            super(14, UiTheme.BG_CARD, UiTheme.BORDER);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(new EmptyBorder(14, 16, 14, 14));
            value = UiTheme.label("–", UiTheme.font(Font.BOLD, 30), accent);
            sentence = UiTheme.wrapLabel(" ", 200, UiTheme.FONT_SMALL, UiTheme.TEXT_2);
            add(value);
            add(javax.swing.Box.createVerticalStrut(4));
            add(sentence);
        }

        void set(String v, String html) {
            value.setText(v);
            sentence.setText("<html><body style='width:200px'>" + html + "</body></html>");
        }
    }

    // ===================================================================== karne tablosu

    static class ScoreTable extends JComponent {
        private String[] names;
        private Color[] colors;
        private Row[] rows;
        private static final int HEADER_H = 40;
        private static final int ROW_H = 40;

        ScoreTable() {
            setOpaque(false);
        }

        void setData(String[] names, Color[] colors, Row[] rows) {
            this.names = names;
            this.colors = colors;
            this.rows = rows;
            revalidate();
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            int n = rows == null ? 3 : rows.length;
            return new Dimension(420, HEADER_H + n * ROW_H + 2);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UiTheme.hq(g);
            int w = getWidth();
            if (rows == null) {
                Charts.drawEmpty(g2, w, getHeight(), "Henüz sonuç yok");
                g2.dispose();
                return;
            }
            int labelW = Math.min(200, Math.max(150, (int) (w * 0.34)));
            int cols = names.length;
            double colW = (w - labelW) / (double) cols;

            // Başlık
            g2.setFont(UiTheme.FONT_BODY_BOLD);
            FontMetrics fmH = g2.getFontMetrics();
            for (int c = 0; c < cols; c++) {
                int cx = (int) (labelW + c * colW + colW / 2);
                int tw = fmH.stringWidth(names[c]);
                int x0 = cx - (tw + 14) / 2;
                g2.setColor(colors[c]);
                g2.fillOval(x0, HEADER_H / 2 - 5, 10, 10);
                g2.setColor(UiTheme.TEXT);
                g2.drawString(names[c], x0 + 14, HEADER_H / 2 + 5);
            }
            g2.setColor(UiTheme.BORDER);
            g2.fillRect(0, HEADER_H - 1, w, 1);

            for (int r = 0; r < rows.length; r++) {
                Row row = rows[r];
                int y = HEADER_H + r * ROW_H;
                if (r % 2 == 1) {
                    g2.setColor(UiTheme.BG_SOFT);
                    g2.fillRect(0, y, w, ROW_H);
                }
                g2.setFont(UiTheme.FONT_SMALL_BOLD);
                g2.setColor(UiTheme.TEXT_2);
                g2.drawString(fit(g2, row.label, labelW - 12), 8, y + ROW_H / 2 + 4);
                for (int c = 0; c < cols; c++) {
                    Cell cell = row.cells[c];
                    int x = (int) (labelW + c * colW);
                    boolean best = row.isBest(c);
                    if (best) {
                        g2.setColor(UiTheme.SUCCESS_SOFT);
                        g2.fillRoundRect(x + 4, y + 5, (int) colW - 8, ROW_H - 10, 10, 10);
                    }
                    g2.setFont(best ? UiTheme.FONT_SMALL_BOLD : UiTheme.FONT_SMALL);
                    FontMetrics fm = g2.getFontMetrics();
                    String t = fit(g2, cell.text, (int) colW - (cell.icon != 0 ? 30 : 10));
                    int tw = fm.stringWidth(t) + (cell.icon != 0 ? 20 : 0);
                    int tx = (int) (x + colW / 2 - tw / 2.0);
                    int cy = y + ROW_H / 2;
                    if (cell.icon != 0) {
                        Color ic = cell.icon > 0 ? UiTheme.SUCCESS : UiTheme.DANGER;
                        g2.setColor(ic);
                        g2.fillOval(tx, cy - 7, 14, 14);
                        g2.setColor(Color.WHITE);
                        g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        if (cell.icon > 0) {
                            UiTheme.drawCheck(g2, tx + 7, cy, 7);
                        } else {
                            g2.drawLine(tx + 4, cy - 3, tx + 10, cy + 3);
                            g2.drawLine(tx + 10, cy - 3, tx + 4, cy + 3);
                        }
                        tx += 20;
                    }
                    g2.setColor(best ? UiTheme.SUCCESS : UiTheme.TEXT);
                    g2.drawString(t, tx, cy + 4);
                }
            }
            g2.dispose();
        }

        private static String fit(Graphics2D g2, String s, int maxW) {
            FontMetrics fm = g2.getFontMetrics();
            if (fm.stringWidth(s) <= maxW) {
                return s;
            }
            while (s.length() > 2 && fm.stringWidth(s + "…") > maxW) {
                s = s.substring(0, s.length() - 1);
            }
            return s + "…";
        }
    }
}
