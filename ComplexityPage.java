import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * "Karmaşıklık" sekmesi: tüm algoritmaların Big-O tablosu,
 * değişkenlerin anlamı, karmaşıklıkların gerekçesi ve hazır fonksiyonların gerekçesi.
 */
public class ComplexityPage extends JPanel {

    public ComplexityPage() {
        super(new BorderLayout());
        setOpaque(false);
        add(UiTheme.stack(12,
                buildAlgorithmTable(),
                UiTheme.columns(12, buildVariables(), buildWhy()),
                buildLibraryJustification()), BorderLayout.CENTER);
    }

    private JComponent buildAlgorithmTable() {
        DefaultTableModel m = new DefaultTableModel(new String[]{
                "Algoritma", "Alt problem", "Tasarım yaklaşımı", "Zaman", "Bellek", "Sonuç kalitesi", "Kaynak dosya"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        for (AlgorithmCatalog.Info i : AlgorithmCatalog.ALL) {
            m.addRow(new Object[]{i.name, i.problem, i.approach, i.time, i.memory, i.optimality, i.sourceFile});
        }
        m.addRow(new Object[]{"MinHeap (yardımcı)", "Öncelik kuyruğu", "Veri yapısı (ikili yığın)", "O(log n)", "O(n)", "–", "MinHeap.java"});
        m.addRow(new Object[]{"Union-Find (yardımcı)", "Graf bağlantılılığı", "Veri yapısı", "≈O(α(n))", "O(n)", "–", "GraphGenerator.java"});

        JTable t = new JTable(m);
        UiTheme.styleTable(t);
        t.setRowHeight(34);
        DefaultTableCellRenderer r = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tb, Object v, boolean s, boolean f, int row, int col) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(tb, v, s, false, row, col);
                l.setBackground(UiTheme.BG_CARD);
                l.setForeground(UiTheme.TEXT);
                l.setHorizontalAlignment(SwingConstants.LEFT);
                l.setFont(col == 0 || col == 3 || col == 4 ? UiTheme.FONT_SMALL_BOLD : UiTheme.FONT_SMALL);
                l.setIcon(null);
                l.setBorder(new EmptyBorder(0, 10, 0, 10));
                if (col == 0 && row < AlgorithmCatalog.ALL.size()) {
                    final java.awt.Color c = AlgorithmCatalog.ALL.get(row).color;
                    l.setIcon(new javax.swing.Icon() {
                        public void paintIcon(Component cc, Graphics g, int x, int y) {
                            Graphics2D g2 = UiTheme.hq(g);
                            g2.setColor(c);
                            g2.fillOval(x, y + 1, 10, 10);
                            g2.dispose();
                        }

                        public int getIconWidth() {
                            return 10;
                        }

                        public int getIconHeight() {
                            return 12;
                        }
                    });
                    l.setIconTextGap(8);
                }
                if (col == 5) {
                    String sv = String.valueOf(v);
                    l.setForeground(sv.startsWith("Optimal") ? UiTheme.SUCCESS : sv.startsWith("Yaklaşık") ? UiTheme.WARNING : UiTheme.TEXT_2);
                }
                if (col == 6) {
                    l.setFont(UiTheme.FONT_MONO);
                    l.setForeground(UiTheme.TEXT_2);
                }
                return l;
            }
        };
        for (int i = 0; i < m.getColumnCount(); i++) {
            t.getColumnModel().getColumn(i).setCellRenderer(r);
        }
        UiTheme.leftAlignHeader(t);
        t.getColumnModel().getColumn(0).setPreferredWidth(190);
        t.getColumnModel().getColumn(1).setPreferredWidth(195);
        t.getColumnModel().getColumn(2).setPreferredWidth(190);
        t.getColumnModel().getColumn(5).setPreferredWidth(210);
        t.getColumnModel().getColumn(6).setPreferredWidth(290);
        t.getColumnModel().getColumn(3).setPreferredWidth(145);
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(t.getTableHeader(), BorderLayout.NORTH);
        holder.add(t, BorderLayout.CENTER);
        return UiTheme.section("Big-O tablosu",
                "Projede kodlanan tüm algoritmalar. Her sınıfın başında yinelemesi ve karmaşıklık gerekçesi ayrıca açıklanmıştır.", holder);
    }

    private JComponent buildVariables() {
        String html = "<table cellpadding='3'>"
                + "<tr><td><b>V</b></td><td>Graftaki düğüm (istasyon/kavşak) sayısı — 57 (Türkiye) ile 50.150 (sentetik) arası</td></tr>"
                + "<tr><td><b>E</b></td><td>Yönlü kenar (yol) sayısı — ortalama ≈ 4,8 × V</td></tr>"
                + "<tr><td><b>K</b></td><td>Bulunan rotadaki durak sayısı (K ≤ V)</td></tr>"
                + "<tr><td><b>B</b></td><td>Batarya kapasitesi (kWh, 1 kWh adım) — DP tablosunun genişliği</td></tr>"
                + "</table>";
        return UiTheme.section("Değişkenler", "Big-O ifadelerindeki semboller", UiTheme.wrapLabel(html, 390, UiTheme.FONT_SMALL, UiTheme.TEXT));
    }

    private JComponent buildWhy() {
        String html = "<b>Dijkstra / A*:</b> her düğüm heap'ten en fazla bir kez kesinleşir, her kenar bir kez gevşetilir; "
                + "heap işlemleri O(log V) → O((V+E) log V). A* aynı sınırı paylaşır ama sezgisel h(n) sayesinde pratikte daha az düğüm açar."
                + "<br><b>Bellman-Ford:</b> en fazla V−1 tur × her turda E kenar → O(V·E); tablo erken sabitlenirse k tur × E."
                + "<br><b>Greedy:</b> önek toplamı + 'sonraki şarj istasyonu' dizisi bir kez O(K) hesaplanır, her durak O(1)."
                + "<br><b>DP:</b> K × (B+1) hücre, her hücre O(1) geçişle dolar → O(K·B) zaman ve bellek."
                + "<br><b>Backtracking:</b> her durakta B+1 seçenek → O(B<sup>K</sup>); budama sabiti düşürür, üstelliği değil.";
        return UiTheme.section("Karmaşıklıkların gerekçesi", null, UiTheme.wrapLabel(html, 390, UiTheme.FONT_SMALL, UiTheme.TEXT));
    }

    private JComponent buildLibraryJustification() {
        String html = "<table cellpadding='3'>"
                + "<tr><td valign='top'><b>HashMap / HashSet</b></td><td>Dijkstra ve A*'da düğüm id → mesafe/ebeveyn eşlemesi. CSV'den yüklenen graflarda "
                + "id'ler ardışık olmayabileceği için dizi yerine ortalama O(1) erişimli hash tablosu seçildi. Algoritmanın mantığını değiştirmez.</td></tr>"
                + "<tr><td valign='top'><b>ArrayList, Collections.reverse</b></td><td>Komşuluk listesi ve yolun ebeveyn zincirinden geriye kurulup "
                + "ters çevrilmesi — O(K) yardımcı işlemler.</td></tr>"
                + "<tr><td valign='top'><b>Arrays.fill / Arrays.sort</b></td><td>DP tablosunu ∞ ile doldurma; benchmark'ta medyan bulmak ve testlerde "
                + "beklenen sırayı üretmek için. Algoritmaların karar mantığında sıralama kullanılmaz.</td></tr>"
                + "<tr><td valign='top'><b>List.sort (GraphGenerator)</b></td><td>Sentetik graf üretirken aday komşuları mesafeye göre sıralamak — "
                + "test verisi üretimidir, ölçülen algoritmalara dahil değildir.</td></tr>"
                + "<tr><td valign='top'><b>System.nanoTime, ThreadMXBean</b></td><td>Süre ve bellek ölçümü (MemoryMeter).</td></tr>"
                + "<tr><td valign='top'><b>Swing, Java2D, HttpClient, ImageIO</b></td><td>Yalnızca arayüz, grafik çizimi ve harita karolarının indirilmesi. "
                + "Grafikler dahil hiçbir harici kütüphane kullanılmadı.</td></tr>"
                + "<tr><td valign='top'><b>Kullanılmayanlar</b></td><td>java.util.PriorityQueue yerine kendi MinHeap sınıfımız; hazır en kısa yol / "
                + "DP / graf kütüphanesi yoktur.</td></tr>"
                + "</table>";
        return UiTheme.section("Hazır fonksiyonların gerekçesi", "Yönerge: 'Algoritmaların temel mantığı öğrenciler tarafından kodlanmalı; hazır fonksiyonlar gerekçelendirilmeli.'",
                UiTheme.wrapLabel(html, 860, UiTheme.FONT_SMALL, UiTheme.TEXT));
    }
}
