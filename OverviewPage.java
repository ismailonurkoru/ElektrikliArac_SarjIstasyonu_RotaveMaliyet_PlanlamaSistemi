import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * "Genel Bakış" sayfası:
 *  1) Problem
 *  2) Hangi alt problemi hangi algoritmalarla çözdüğümüz (yaklaşım + Big-O)
 *  3) Yönerge 5. maddedeki zorunlu şartların karşılandığı yerler
 */
public class OverviewPage extends JPanel {

    public OverviewPage() {
        super(new BorderLayout());
        setBackground(UiTheme.BG_APP);

        UiTheme.Page page = new UiTheme.Page();
        page.addRow(buildHero(), 12);
        page.addRow(UiTheme.columns(12,
                buildAlgorithmGroup("Alt problem 1 · Rota bulma",
                        "Grafta kalkıştan varışa en az kWh harcayan yol. Üç yöntem aynı cevabı bulmalı.",
                        AlgorithmCatalog.DIJKSTRA, AlgorithmCatalog.ASTAR, AlgorithmCatalog.BELLMAN),
                buildAlgorithmGroup("Alt problem 2 · Şarj planlama",
                        "Bulunan rotada hangi istasyonda kaç kWh alınmalı ki toplam ücret en az olsun?",
                        AlgorithmCatalog.GREEDY, AlgorithmCatalog.DP, AlgorithmCatalog.BACKTRACK)), 12);
        page.addRow(buildRequirements(), 0);
        add(UiTheme.pageScroll(page), BorderLayout.CENTER);
    }

    // ===================================================================== 1) problem + akış

    private JComponent buildHero() {
        UiTheme.CardPanel card = new UiTheme.CardPanel();
        card.setLayout(new BorderLayout(0, 14));
        card.setBorder(new EmptyBorder(18, 20, 18, 20));

        card.add(UiTheme.stack(6,
                UiTheme.label("Elektrikli araçla en az enerjili rota, o rotada en ucuz şarj planı",
                        UiTheme.font(java.awt.Font.BOLD, 20), UiTheme.TEXT),
                UiTheme.wrapLabel("<b>Hangi yoldan gitmeli?</b> ve <b>nerede, ne kadar şarj etmeli?</b> Bu iki alt problemi farklı "
                        + "algoritmalarla çözüp sonuçları karşılaştırıyoruz.<br>Veri: 57 noktalı Türkiye ağı ve 100–50.000 düğümlük test ağları.",
                        850, UiTheme.FONT_BODY, UiTheme.TEXT_2)), BorderLayout.CENTER);
        return card;
    }

    // ===================================================================== 2) algoritma grupları

    private JComponent buildAlgorithmGroup(String title, String subtitle, AlgorithmCatalog.Info... infos) {
        JComponent[] rows = new JComponent[infos.length];
        for (int i = 0; i < infos.length; i++) {
            rows[i] = algorithmRow(infos[i]);
        }
        return UiTheme.section(title, subtitle, UiTheme.stack(8, rows));
    }

    private JComponent algorithmRow(AlgorithmCatalog.Info info) {
        UiTheme.CardPanel row = new UiTheme.CardPanel(10, UiTheme.BG_SOFT, null) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = UiTheme.hq(g);
                g2.setColor(info.color);
                g2.fillRoundRect(0, 0, 5, getHeight(), 5, 5);
                g2.dispose();
            }
        };
        row.setLayout(new BorderLayout(0, 4));
        row.setBorder(new EmptyBorder(10, 16, 10, 12));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        top.setOpaque(false);
        top.add(UiTheme.label(info.name, UiTheme.FONT_BODY_BOLD, UiTheme.TEXT));
        top.add(Box.createHorizontalStrut(8));
        top.add(new UiTheme.Chip(info.approach, UiTheme.mix(info.color, Color.BLACK, 0.25), UiTheme.mix(info.color, Color.WHITE, 0.86)));

        String verdict = info.optimality.startsWith("Optimal") ? "OPTİMAL" : "YAKLAŞIK";
        if (info == AlgorithmCatalog.BACKTRACK) {
            verdict = "DOĞRULAMA";
        }
        JLabel v = UiTheme.label(verdict, UiTheme.FONT_TINY, info == AlgorithmCatalog.BACKTRACK ? UiTheme.C_BACKTRACK
                : verdict.equals("OPTİMAL") ? UiTheme.SUCCESS : UiTheme.WARNING);
        v.setFont(UiTheme.font(java.awt.Font.BOLD, 11));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(top, BorderLayout.WEST);
        head.add(v, BorderLayout.EAST);
        row.add(head, BorderLayout.NORTH);
        row.add(UiTheme.label("Zaman " + info.time + "   ·   Bellek " + info.memory, UiTheme.FONT_SMALL, UiTheme.TEXT_2),
                BorderLayout.CENTER);
        return row;
    }

    // ===================================================================== 3) şartlar

    private JComponent buildRequirements() {
        String[][] req = {
                {"Gerçek yaşam problemi", "EV ile şehirlerarası rota + şarj maliyeti"},
                {"En az 3 algoritma, 2 yaklaşım", "6 algoritma, 4 yaklaşım"},
                {"Aynı alt problem, 2+ yöntem", "Rota ve şarj için 3'er yöntem"},
                {"Big-O zaman ve bellek", "Karmaşıklık sekmesi, rapor"},
                {"Doğruluk, süre, kalite, ölçek", "8 test, 4 deney (Sonuçlar)"},
                {"Kendi kodumuz, hazırlar gerekçeli", "Kendi MinHeap'imiz (Karmaşıklık)"},
                {"Test verisi, deney koşulları, rapor", "CSV, deney koşulları, rapor"}
        };
        JPanel grid = new JPanel(new java.awt.GridLayout(0, 2, 24, 6));
        grid.setOpaque(false);
        for (String[] r : req) {
            grid.add(checkRow(r[0], r[1]));
        }
        return UiTheme.section("Zorunlu proje şartları (yönerge, 5. madde)", "Her şartın karşılandığı yer", grid);
    }

    private JComponent checkRow(String title, String where) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        JComponent icon = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UiTheme.hq(g);
                g2.setColor(UiTheme.SUCCESS);
                g2.fillOval(0, 1, 18, 18);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                UiTheme.drawCheck(g2, 9, 10, 9);
                g2.dispose();
            }
        };
        icon.setPreferredSize(new Dimension(18, 20));
        row.add(icon, BorderLayout.WEST);
        JPanel text = new JPanel(new BorderLayout(10, 0));
        text.setOpaque(false);
        JLabel t = UiTheme.label(title, UiTheme.FONT_SMALL_BOLD, UiTheme.TEXT);
        t.setPreferredSize(new Dimension(235, 20));
        JPanel tBox = new JPanel(new BorderLayout());
        tBox.setOpaque(false);
        tBox.add(t, BorderLayout.NORTH);
        text.add(tBox, BorderLayout.WEST);
        JLabel w = UiTheme.wrapLabel(where, 205, UiTheme.FONT_SMALL, UiTheme.TEXT_2);
        w.setBorder(new EmptyBorder(2, 0, 0, 0));
        text.add(w, BorderLayout.CENTER);
        row.add(text, BorderLayout.CENTER);
        return row;
    }
}
