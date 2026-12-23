import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.border.EmptyBorder;

/**
 * "Dinamik Programlama" sayfası: DP şarj optimizasyonunun tablosunu (dp[i][b]) ısı haritası olarak
 * gösterir ve yinelemeyi sade bir dille açıklar. Optimal karar yolu tablo üzerinde işaretlenir.
 */
public class DpTablePage extends JPanel {

    private final DpHeatmap heatmap = new DpHeatmap();
    private final JLabel statsLabel = UiTheme.label(" ", UiTheme.FONT_SMALL, UiTheme.TEXT_2);
    private final JLabel heatTitle = UiTheme.label("DP tablosu", UiTheme.FONT_H2, UiTheme.TEXT);
    private final UiTheme.StatTile tK = new UiTheme.StatTile("Durak sayısı (K)", UiTheme.C_DP);
    private final UiTheme.StatTile tB = new UiTheme.StatTile("Batarya adımı (B+1)", UiTheme.C_DP);
    private final UiTheme.StatTile tCells = new UiTheme.StatTile("Doldurulan hücre (K×(B+1))", UiTheme.C_DP);
    private final UiTheme.StatTile tTime = new UiTheme.StatTile("DP süresi", UiTheme.C_DP);

    public DpTablePage() {
        super(new BorderLayout(14, 0));
        setBackground(UiTheme.BG_APP);
        setBorder(new EmptyBorder(14, 14, 14, 14));

        // Sol: açıklama
        String html = ""
                + "<div style='font-size:10px;color:#5B6576'>PROBLEM</div>"
                + "Rota üzerindeki her durakta <b>kaç kWh şarj alınmalı</b> ki batarya hiç bitmesin ve toplam ücret en az olsun?"
                + "<br><br><div style='font-size:10px;color:#5B6576'>DURUM (ALT PROBLEM)</div>"
                + "<b>dp[i][b]</b> = <i>i</i>. duraktan <i>b</i> kWh bataryayla ayrılmanın en düşük toplam maliyeti (TL)."
                + "<br><br><div style='font-size:10px;color:#5B6576'>GEÇİŞLER</div>"
                + "<b>Şarj</b> (istasyonda ünite varsa):<br>&nbsp;&nbsp;dp[i][b] = min( dp[i][b], dp[i][b−1] + fiyat<sub>i</sub> )"
                + "<br><b>Sürüş</b> (i → i+1, e<sub>i</sub> kWh harcanır):<br>&nbsp;&nbsp;dp[i+1][b−e<sub>i</sub>] = min( …, dp[i][b] )"
                + "<br><br><div style='font-size:10px;color:#5B6576'>BAŞLANGIÇ VE CEVAP</div>"
                + "dp[0][başlangıç şarjı] = 0, diğerleri ∞.<br>Cevap = min<sub>b</sub> dp[K−1][b]. Kararlar geri izleme (backtracking) tablosundan okunur."
                + "<br><br><div style='font-size:10px;color:#5B6576'>NEDEN DP?</div>"
                + "Aynı (durak, batarya) durumuna çok farklı şarj geçmişinden ulaşılabilir. Kaba kuvvet bu durumları tekrar tekrar "
                + "hesaplar ve <b>O(B<sup>K</sup>)</b> sürer; DP her durumu <b>bir kez</b> hesaplar: <b>O(K·B)</b>. "
                + "Greedy ise sadece bir sonraki istasyona baktığı için optimal sonucu garanti etmez."
                + "<br><br><div style='font-size:10px;color:#5B6576'>PROJEDEKİ DİĞER DP</div>"
                + "<b>Bellman-Ford</b> da bir DP'dir: d<sub>k</sub>(v) = min( d<sub>k−1</sub>(v), d<sub>k−1</sub>(u) + w(u,v) ) — "
                + "en fazla k kenarla v'ye ulaşmanın en düşük enerjisi.";
        JLabel explain = UiTheme.wrapLabel(html, 242, UiTheme.FONT_SMALL, UiTheme.TEXT);
        JPanel explainBox = new JPanel(new BorderLayout());
        explainBox.setOpaque(false);
        explainBox.add(explain, BorderLayout.NORTH);
        UiTheme.CardPanel left = UiTheme.section("Dinamik Programlama nasıl çalışıyor?", "Şarj maliyeti optimizasyonu", explainBox);
        UiTheme.Page leftPage = new UiTheme.Page();
        leftPage.setBorder(new EmptyBorder(0, 0, 0, 0));
        leftPage.addRow(left, 0);
        leftPage.finish();
        JScrollPane leftScroll = UiTheme.pageScroll(leftPage);
        leftScroll.setPreferredSize(new Dimension(345, 0));
        add(leftScroll, BorderLayout.WEST);

        // Sağ: tablo
        UiTheme.CardPanel right = new UiTheme.CardPanel();
        right.setLayout(new BorderLayout(0, 10));
        right.setBorder(new EmptyBorder(14, 16, 14, 16));
        JPanel topBox = UiTheme.stack(4, heatTitle, statsLabel);
        JPanel tiles = UiTheme.columns(10, tK, tB, tCells, tTime);
        JPanel north = new JPanel(new BorderLayout(0, 10));
        north.setOpaque(false);
        north.add(topBox, BorderLayout.NORTH);
        north.add(tiles, BorderLayout.CENTER);
        north.add(new HeatLegend(), BorderLayout.SOUTH);
        right.add(north, BorderLayout.NORTH);
        JScrollPane hs = new JScrollPane(heatmap);
        hs.setBorder(null);
        hs.getViewport().setBackground(UiTheme.BG_CARD);
        hs.getVerticalScrollBar().setUnitIncrement(16);
        right.add(hs, BorderLayout.CENTER);
        add(right, BorderLayout.CENTER);
    }

    public void update(PlanSnapshot s) {
        if (s == null || s.dp == null || !s.dp.isFeasible() || s.dp.getDpTable() == null) {
            heatTitle.setText("DP tablosu");
            statsLabel.setText("Bu rota için geçerli bir DP planı yok (rota yok veya batarya yetersiz).");
            heatmap.setData(null, null, null);
            tK.set("–", "", "");
            tB.set("–", "", "");
            tCells.set("–", "", "");
            tTime.set("–", "", "");
            return;
        }
        double[][] t = s.dp.getDpTable();
        List<String> names = new ArrayList<>();
        for (StationNode n : s.aStar.getPath()) {
            names.add(Charts.shortName(n.getName()));
        }
        int k = t.length;
        int cols = t[0].length;
        int reachable = 0;
        for (double[] row : t) {
            for (double v : row) {
                if (!Double.isInfinite(v)) {
                    reachable++;
                }
            }
        }
        heatTitle.setText("DP tablosu: " + s.startName() + " → " + s.targetName());
        statsLabel.setText("<html><body style='width:740px'>Her satır bir durak, her sütun duraktan ayrılırken bataryadaki kWh. Renk, o durakta o batarya seviyesine "
                + "ulaşmanın satırdaki diğer seviyelere göre ne kadar pahalı olduğunu gösterir (değer için hücrenin üzerine gelin). "
                + "Çerçeveli hücreler DP'nin seçtiği optimal kararlardır.</html>");
        tK.set(String.valueOf(k), "durak", "rotadaki istasyon");
        tB.set(String.valueOf(cols), "seviye", "0.." + (cols - 1) + " kWh, 1 kWh adım");
        tCells.set(UiTheme.fmtInt((long) k * cols), "hücre", UiTheme.fmtInt(reachable) + " tanesi ulaşılabilir");
        tTime.set(UiTheme.fmtMs(s.dp.getExecutionTimeMs()), "", "Greedy: " + UiTheme.fmtMs(s.greedy.getExecutionTimeMs()));

        int[] chosen = new int[k];
        List<ChargingPlanResult.ChargingStop> stops = s.dp.getStops();
        for (int i = 0; i < k; i++) {
            chosen[i] = (int) Math.round(stops.get(i).getDepartureBatteryKwh());
        }
        heatmap.setData(t, names, chosen);
    }

    // ======================================================================== ısı haritası

    static final Color HEAT_LOW = new Color(0xE8F5EA);
    static final Color HEAT_HIGH = new Color(0x0B5D1E);
    static final Color HEAT_NONE = new Color(0xF4F5F8);

    static Color heatColor(double frac) {
        // Tek tonlu (yeşil) sıralı skala: açık = ucuz, koyu = pahalı
        return UiTheme.mix(HEAT_LOW, HEAT_HIGH, Math.pow(frac, 0.8));
    }

    static class HeatLegend extends JComponent {
        HeatLegend() {
            setPreferredSize(new Dimension(400, 22));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UiTheme.hq(g);
            g2.setFont(UiTheme.FONT_TINY);
            int x = 0;
            int y = 4;
            g2.setColor(UiTheme.TEXT_2);
            g2.drawString("satırda en ucuz", x, y + 10);
            x += 92;
            g2.setPaint(new GradientPaint(x, 0, HEAT_LOW, x + 120, 0, HEAT_HIGH));
            g2.fillRoundRect(x, y, 120, 12, 6, 6);
            x += 126;
            g2.setColor(UiTheme.TEXT_2);
            g2.drawString("en pahalı", x, y + 10);
            x += 70;
            g2.setColor(HEAT_NONE);
            g2.fillRect(x, y, 12, 12);
            g2.setColor(UiTheme.BORDER);
            g2.drawRect(x, y, 12, 12);
            g2.setColor(UiTheme.TEXT_2);
            g2.drawString("ulaşılamaz durum (∞)", x + 18, y + 10);
            x += 150;
            g2.setColor(UiTheme.TEXT);
            g2.setStroke(new BasicStroke(2f));
            g2.drawRect(x, y, 12, 12);
            g2.setColor(UiTheme.TEXT_2);
            g2.drawString("optimal karar (ayrılış bataryası)", x + 18, y + 10);
            g2.dispose();
        }
    }

    static class DpHeatmap extends JComponent {
        private double[][] table;
        private List<String> names;
        private int[] chosen;
        private int hoverRow = -1;
        private int hoverCol = -1;
        private final Rectangle grid = new Rectangle();
        private int cellH = 18;

        DpHeatmap() {
            setOpaque(false);
            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int r = -1;
                    int c = -1;
                    if (table != null && grid.contains(e.getPoint())) {
                        r = (e.getY() - grid.y) / cellH;
                        c = (int) ((e.getX() - grid.x) / (grid.width / (double) table[0].length));
                        r = Math.min(r, table.length - 1);
                        c = Math.min(c, table[0].length - 1);
                    }
                    if (r != hoverRow || c != hoverCol) {
                        hoverRow = r;
                        hoverCol = c;
                        repaint();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hoverRow = -1;
                    hoverCol = -1;
                    repaint();
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        void setData(double[][] table, List<String> names, int[] chosen) {
            this.table = table;
            this.names = names;
            this.chosen = chosen;
            recomputeCellHeight();
            revalidate();
            repaint();
        }

        /** Hücre yüksekliğini görünür alana sığacak şekilde (6–40 px) ayarlar. */
        private void recomputeCellHeight() {
            if (table == null) {
                return;
            }
            int avail = 420;
            if (getParent() instanceof javax.swing.JViewport vp && vp.getHeight() > 100) {
                avail = vp.getHeight() - 40;
            }
            cellH = Math.max(6, Math.min(40, avail / table.length));
        }

        @Override
        public void doLayout() {
            int old = cellH;
            recomputeCellHeight();
            if (old != cellH) {
                revalidate();
                repaint();
            }
            super.doLayout();
        }

        @Override
        public void setBounds(int x, int y, int w, int h) {
            super.setBounds(x, y, w, h);
            int old = cellH;
            recomputeCellHeight();
            if (old != cellH) {
                javax.swing.SwingUtilities.invokeLater(() -> {
                    revalidate();
                    repaint();
                });
            }
        }

        @Override
        public Dimension getPreferredSize() {
            if (table == null) {
                return new Dimension(400, 200);
            }
            return new Dimension(400, 22 + table.length * cellH + 8);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = UiTheme.hq(g);
            if (table == null) {
                Charts.drawEmpty(g2, getWidth(), 120, "Tablo yok");
                g2.dispose();
                return;
            }
            int n = table.length;
            int cols = table[0].length;
            double maxCost = 0;
            for (double[] row : table) {
                for (double v : row) {
                    if (!Double.isInfinite(v)) {
                        maxCost = Math.max(maxCost, v);
                    }
                }
            }
            g2.setFont(UiTheme.FONT_TINY);
            FontMetrics fm = g2.getFontMetrics();
            int labelW = 0;
            boolean showAllNames = cellH >= 14;
            for (String s : names) {
                labelW = Math.max(labelW, fm.stringWidth(s));
            }
            labelW = Math.min(labelW, 120) + 26;
            grid.setBounds(labelW, 22, Math.max(50, getWidth() - labelW - 8), n * cellH);
            double cw = grid.width / (double) cols;

            // Sütun başlıkları (kWh)
            int stepCols = cols <= 40 ? 5 : cols <= 100 ? 10 : 20;
            g2.setColor(UiTheme.TEXT_3);
            g2.drawString("batarya (kWh) →", grid.x, 10);
            for (int c = 0; c < cols; c += stepCols) {
                String s = String.valueOf(c);
                int x = (int) (grid.x + c * cw + cw / 2 - fm.stringWidth(s) / 2.0);
                g2.drawString(s, x, grid.y - 3);
            }

            for (int r = 0; r < n; r++) {
                int y = grid.y + r * cellH;
                double rowMin = Double.POSITIVE_INFINITY;
                double rowMax = 0;
                for (double v : table[r]) {
                    if (!Double.isInfinite(v)) {
                        rowMin = Math.min(rowMin, v);
                        rowMax = Math.max(rowMax, v);
                    }
                }
                double span = rowMax - rowMin;
                for (int c = 0; c < cols; c++) {
                    double v = table[r][c];
                    int x0 = (int) Math.round(grid.x + c * cw);
                    int x1 = (int) Math.round(grid.x + (c + 1) * cw);
                    if (Double.isInfinite(v)) {
                        g2.setColor(HEAT_NONE);
                    } else {
                        g2.setColor(heatColor(span > 1e-9 ? (v - rowMin) / span : 0));
                    }
                    g2.fillRect(x0, y, Math.max(1, x1 - x0 - (cw > 4 ? 1 : 0)), cellH - (cellH > 8 ? 1 : 0));
                }
                // Satır etiketi
                if (showAllNames || r == 0 || r == n - 1 || r % Math.max(1, 14 / cellH * 2) == 0) {
                    String lab = (r + 1) + ". " + names.get(r);
                    if (fm.stringWidth(lab) > labelW - 6) {
                        while (lab.length() > 3 && fm.stringWidth(lab + "…") > labelW - 6) {
                            lab = lab.substring(0, lab.length() - 1);
                        }
                        lab += "…";
                    }
                    g2.setColor(r == hoverRow ? UiTheme.TEXT : UiTheme.TEXT_2);
                    g2.drawString(lab, 0, y + cellH / 2 + 4);
                }
            }

            // Optimal karar yolu
            if (chosen != null) {
                Path2D path = new Path2D.Double();
                for (int r = 0; r < n; r++) {
                    double cx = grid.x + chosen[r] * cw + cw / 2;
                    double cy = grid.y + r * cellH + cellH / 2.0;
                    if (r == 0) {
                        path.moveTo(cx, cy);
                    } else {
                        path.lineTo(cx, cy);
                    }
                }
                g2.setColor(UiTheme.alpha(Color.WHITE, 200));
                g2.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(path);
                g2.setColor(UiTheme.TEXT);
                g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(path);
                g2.setStroke(new BasicStroke(cellH >= 10 ? 2f : 1.2f));
                for (int r = 0; r < n; r++) {
                    int x0 = (int) Math.round(grid.x + chosen[r] * cw);
                    int w = Math.max(3, (int) Math.round(cw) - 1);
                    g2.setColor(UiTheme.TEXT);
                    g2.drawRect(x0, grid.y + r * cellH, w, cellH - 1);
                }
            }

            if (hoverRow >= 0 && hoverCol >= 0) {
                int x0 = (int) Math.round(grid.x + hoverCol * cw);
                g2.setColor(UiTheme.PRIMARY);
                g2.setStroke(new BasicStroke(2f));
                g2.drawRect(x0, grid.y + hoverRow * cellH, Math.max(3, (int) Math.round(cw) - 1), cellH - 1);
                double v = table[hoverRow][hoverCol];
                List<String> lines = new ArrayList<>();
                lines.add("Ayrılış bataryası: " + hoverCol + " kWh");
                lines.add(Double.isInfinite(v) ? "Bu duruma ulaşılamaz (∞)" : "En düşük maliyet: " + UiTheme.fmt(v, 2) + " TL");
                if (chosen != null && chosen[hoverRow] == hoverCol) {
                    lines.add("DP bu kararı seçti");
                }
                Charts.drawTooltip(g2, x0 + (int) cw, grid.y + hoverRow * cellH + cellH / 2,
                        (hoverRow + 1) + ". durak: " + names.get(hoverRow), lines, null,
                        new Rectangle(0, 0, getWidth(), getHeight()));
            }
            g2.dispose();
        }
    }
}
