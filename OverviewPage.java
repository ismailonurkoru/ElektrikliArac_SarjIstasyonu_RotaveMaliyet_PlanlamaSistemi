import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * "Genel Bakış" sayfası — sunumun başlangıç noktası.
 *  1) Problem ve çözümün 3 adımı
 *  2) Hangi alt problemi hangi algoritmalarla çözdüğümüz (yaklaşım + Big-O)
 *  3) Yönerge 5. maddedeki zorunlu şartların karşılanma durumu
 *  4) Sunum rehberi (tıklanınca ilgili sekmeye gider)
 *  5) Ayrıntılı karmaşıklık analizi
 */
public class OverviewPage extends JPanel {

    private final Consumer<String> navigator;

    /** @param navigator sekme numarasını ("2", "3", ...) alıp o sekmeyi açan fonksiyon */
    public OverviewPage(Consumer<String> navigator) {
        super(new BorderLayout());
        this.navigator = navigator;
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
        page.addRow(UiTheme.columns(12, buildRequirements(), buildGuide()), 12);
        JPanel details = UiTheme.stack(10,
                UiTheme.label("Ayrıntılı karmaşıklık analizi", UiTheme.FONT_H1, UiTheme.TEXT),
                new ComplexityPage());
        page.addRow(details, 0);
        add(UiTheme.pageScroll(page), BorderLayout.CENTER);
    }

    // ===================================================================== 1) problem + akış

    private JComponent buildHero() {
        UiTheme.CardPanel card = new UiTheme.CardPanel();
        card.setLayout(new BorderLayout(0, 14));
        card.setBorder(new EmptyBorder(18, 20, 18, 20));

        JPanel text = UiTheme.stack(6,
                chipRow(new UiTheme.Chip("PROBLEM", UiTheme.PRIMARY, UiTheme.PRIMARY_SOFT)),
                UiTheme.label("Elektrikli araçla şehirlerarası yolculukta en az enerji, en düşük şarj ücreti",
                        UiTheme.font(java.awt.Font.BOLD, 20), UiTheme.TEXT),
                UiTheme.wrapLabel("Sürücü iki soruyla karşılaşır: <b>Hangi yoldan gitmeli?</b> ve <b>Nerede, ne kadar şarj etmeli?</b> "
                        + "Batarya hiçbir yolda bitmemeli, kapasite aşılmamalı ve istasyonların farklı fiyatları altında toplam ücret en az "
                        + "olmalı. Projemiz bu iki alt problemi farklı algoritma tasarım yaklaşımlarıyla çözüp karşılaştırıyor. "
                        + "Veri: 57 gerçek Türkiye şarj istasyonu ve 100–50.000 düğümlük sentetik test ağları.",
                        900, UiTheme.FONT_BODY, UiTheme.TEXT_2));
        card.add(text, BorderLayout.NORTH);

        // Adım kartları geniş, aradaki oklar dar
        JPanel flowRow = new JPanel();
        flowRow.setOpaque(false);
        flowRow.setLayout(new BoxLayout(flowRow, BoxLayout.X_AXIS));
        flowRow.add(step("1", "Rotayı bul", "Dijkstra · A* · Bellman-Ford", "en az kWh harcayan yol", UiTheme.C_ASTAR));
        flowRow.add(arrow());
        flowRow.add(step("2", "Şarjı planla", "Greedy · Dinamik Programlama", "en düşük toplam ücret (TL)", UiTheme.C_DP));
        flowRow.add(arrow());
        flowRow.add(step("3", "Karşılaştır", "doğruluk · süre · bellek · kalite", "100 – 50.000 düğümde test", UiTheme.C_BACKTRACK));
        card.add(flowRow, BorderLayout.CENTER);
        return card;
    }

    private static JPanel chipRow(JComponent chip) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        p.setOpaque(false);
        p.add(chip);
        return p;
    }

    private JComponent step(String num, String title, String algos, String goal, Color accent) {
        UiTheme.CardPanel c = new UiTheme.CardPanel(12, UiTheme.BG_SOFT, null) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = UiTheme.hq(g);
                g2.setColor(accent);
                g2.fillOval(14, 14, 26, 26);
                g2.setColor(Color.WHITE);
                g2.setFont(UiTheme.FONT_H3);
                int w = g2.getFontMetrics().stringWidth(num);
                g2.drawString(num, 14 + (26 - w) / 2, 32);
                g2.dispose();
            }
        };
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBorder(new EmptyBorder(14, 50, 14, 12));
        c.add(UiTheme.label(title, UiTheme.FONT_H2, UiTheme.TEXT));
        c.add(Box.createVerticalStrut(3));
        c.add(UiTheme.label(algos, UiTheme.FONT_SMALL_BOLD, UiTheme.mix(accent, Color.BLACK, 0.2)));
        c.add(Box.createVerticalStrut(2));
        c.add(UiTheme.label(goal, UiTheme.FONT_SMALL, UiTheme.TEXT_2));
        c.setPreferredSize(new Dimension(260, 82));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 82));
        return c;
    }

    private JComponent arrow() {
        JComponent a = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UiTheme.hq(g);
                int cy = getHeight() / 2;
                g2.setColor(UiTheme.BORDER_STRONG);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawLine(8, cy, getWidth() - 10, cy);
                g2.drawLine(getWidth() - 16, cy - 6, getWidth() - 10, cy);
                g2.drawLine(getWidth() - 16, cy + 6, getWidth() - 10, cy);
                g2.dispose();
            }
        };
        a.setPreferredSize(new Dimension(40, 82));
        a.setMaximumSize(new Dimension(40, 82));
        a.setMinimumSize(new Dimension(40, 82));
        return a;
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
        row.add(UiTheme.stack(3,
                UiTheme.label("Zaman " + info.time + "   ·   Bellek " + info.memory, UiTheme.FONT_SMALL_BOLD, UiTheme.TEXT),
                UiTheme.wrapLabel(info.summary, 370, UiTheme.FONT_SMALL, UiTheme.TEXT_2)), BorderLayout.CENTER);
        return row;
    }

    // ===================================================================== 3) şartlar

    private JComponent buildRequirements() {
        String[][] req = {
                {"Gerçek yaşam problemi", "EV ile şehirlerarası rota + şarj maliyeti; 57 gerçek istasyon"},
                {"En az 3 algoritma, 2 yaklaşım", "6 algoritma · Açgözlü, Sezgisel, Dinamik prog., Geri izleme"},
                {"Aynı alt problem, 2+ yöntem", "Rota: 3 yöntem · Şarj: 3 yöntem (sekme 3)"},
                {"Big-O zaman ve bellek", "Bu sayfanın altı, her sınıfın başı, RAPOR.md"},
                {"Doğruluk, süre, kalite, ölçek", "8 doğruluk testi + 4 deney, 100–50.000 düğüm (Sonuçlar)"},
                {"Kendi kodumuz, hazırlar gerekçeli", "Kendi MinHeap'imiz; gerekçeler bu sayfanın altında"},
                {"Test verisi, deney koşulları, rapor", "Tohumlu veri, CSV sonuçları, deney koşulları, RAPOR.md"}
        };
        JComponent[] rows = new JComponent[req.length];
        for (int i = 0; i < req.length; i++) {
            rows[i] = checkRow(req[i][0], req[i][1]);
        }
        return UiTheme.section("Yönerge 5. madde · zorunlu şartlar", "Hepsi karşılandı", UiTheme.stack(6, rows));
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
        t.setPreferredSize(new Dimension(200, 20));
        JPanel tBox = new JPanel(new BorderLayout());
        tBox.setOpaque(false);
        tBox.add(t, BorderLayout.NORTH);
        text.add(tBox, BorderLayout.WEST);
        JLabel w = UiTheme.wrapLabel(where, 250, UiTheme.FONT_SMALL, UiTheme.TEXT_2);
        w.setBorder(new EmptyBorder(2, 0, 0, 0));
        text.add(w, BorderLayout.CENTER);
        row.add(text, BorderLayout.CENTER);
        return row;
    }

    // ===================================================================== 4) sunum rehberi

    private JComponent buildGuide() {
        String[][] steps = {
                {"2", "Rota Planla", "Hazır senaryolardan birini seçin; haritada rota ve şarj duraklarını gösterin."},
                {"3", "Algoritma Karşılaştırması", "Animasyonu oynatın: A* hedefe yönelir. Sonra Greedy vs DP maliyetini gösterin."},
                {"4", "Dinamik Programlama", "dp[i][b] tablosunu ve çerçeveli optimal kararları anlatın."},
                {"5", "Sonuçlar", "'Özet' karnesiyle hangisinin neden daha iyi olduğunu söyleyin; gerekirse grafiklere geçin."}
        };
        JComponent[] rows = new JComponent[steps.length];
        for (int i = 0; i < steps.length; i++) {
            rows[i] = guideRow(steps[i][0], steps[i][1], steps[i][2]);
        }
        return UiTheme.section("Sunum rehberi", "Sırayla tıklayın — her satır ilgili sekmeyi açar", UiTheme.stack(8, rows));
    }

    private JComponent guideRow(String tab, String title, String desc) {
        UiTheme.CardPanel row = new UiTheme.CardPanel(10, UiTheme.BG_SOFT, null);
        row.setLayout(new BorderLayout(10, 0));
        row.setBorder(new EmptyBorder(9, 12, 9, 12));
        row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        JComponent badge = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UiTheme.hq(g);
                g2.setColor(UiTheme.PRIMARY);
                g2.fillOval(0, 2, 22, 22);
                g2.setColor(Color.WHITE);
                g2.setFont(UiTheme.FONT_SMALL_BOLD);
                int w = g2.getFontMetrics().stringWidth(tab);
                g2.drawString(tab, (22 - w) / 2, 18);
                g2.dispose();
            }
        };
        badge.setPreferredSize(new Dimension(22, 26));
        JPanel badgeBox = new JPanel(new BorderLayout());
        badgeBox.setOpaque(false);
        badgeBox.add(badge, BorderLayout.NORTH);
        row.add(badgeBox, BorderLayout.WEST);
        row.add(UiTheme.stack(2, UiTheme.label(title, UiTheme.FONT_BODY_BOLD, UiTheme.PRIMARY),
                UiTheme.wrapLabel(desc, 380, UiTheme.FONT_SMALL, UiTheme.TEXT_2)), BorderLayout.CENTER);
        JLabel go = UiTheme.label("Aç  →", UiTheme.FONT_SMALL_BOLD, UiTheme.PRIMARY);
        row.add(go, BorderLayout.EAST);
        MouseAdapter click = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                navigator.accept(tab);
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                row.setColors(UiTheme.PRIMARY_SOFT, null);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                row.setColors(UiTheme.BG_SOFT, null);
            }
        };
        row.addMouseListener(click);
        return row;
    }
}
