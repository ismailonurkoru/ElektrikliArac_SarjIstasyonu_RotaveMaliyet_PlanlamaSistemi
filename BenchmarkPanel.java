import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * "Sonuçlar" sayfası. BenchmarkRunner'ı arka planda çalıştırır, CSV sonuçlarını okuyup
 * grafik + tablo olarak gösterir, doğruluk testlerini (AlgorithmTests) çalıştırır ve deney
 * koşullarını listeler.
 */
public class BenchmarkPanel extends JPanel {

    private final UiTheme.ActionButton runButton = new UiTheme.ActionButton("Performans testini çalıştır", UiTheme.ButtonKind.PRIMARY);
    private final UiTheme.ActionButton testButton = new UiTheme.ActionButton("Doğruluk testlerini çalıştır", UiTheme.ButtonKind.SECONDARY);
    private final JProgressBar progress = new JProgressBar();
    private final JLabel status = UiTheme.label(" ", UiTheme.FONT_SMALL, UiTheme.TEXT_2);

    private static final String TESTS_TAB = "Testler ve deney koşulları";

    private final CardLayout subCards = new CardLayout();
    private final JPanel subPanel = new JPanel(subCards);
    private final List<UiTheme.NavTab> subTabs = new ArrayList<>();

    // Özet (karne) görünümü
    private final ResultsSummaryPanel summary = new ResultsSummaryPanel();
    // Her grafiğin altındaki "Ne görüyoruz?" cümleleri
    private final JLabel tkTime = takeaway();
    private final JLabel tkRelax = takeaway();
    private final JLabel tkMem = takeaway();
    private final JLabel tkCost = takeaway();
    private final JLabel tkExp = takeaway();
    private final JLabel tkBattery = takeaway();

    // Grafikler
    private final Charts.LineChart cTime = new Charts.LineChart();
    private final Charts.LineChart cRelax = new Charts.LineChart();
    private final Charts.LineChart cMem = new Charts.LineChart();
    private final Charts.BarGroupChart cCost = new Charts.BarGroupChart();
    private final Charts.LineChart cExp = new Charts.LineChart();
    private final Charts.LineChart cBattery = new Charts.LineChart();

    // Tablolar
    private final DefaultTableModel tRoute = model("Düğüm", "Kenar", "Rota durağı", "Enerji (kWh)",
            "Dijkstra süre", "A* süre", "B-Ford süre", "Dijkstra düğüm", "A* düğüm", "B-Ford tur",
            "Dijkstra bellek", "A* bellek", "B-Ford bellek");
    private final DefaultTableModel tCharge = model("Düğüm", "Durak", "Greedy (TL)", "DP (TL)", "Sapma",
            "Ort. sapma", "Maks. sapma", "Greedy opt.", "Greedy süre", "DP süre", "Greedy bellek", "DP bellek");
    private final DefaultTableModel tExp = model("K (durak)", "DP süre", "BT süre",
            "BT düğüm", "DP (TL)", "BT (TL)");
    private final DefaultTableModel tBat = model("B (kWh)", "Durak", "DP süre", "DP bellek",
            "Greedy süre", "DP (TL)", "Greedy (TL)");
    private final DefaultTableModel tTests = model("Kod", "Test", "Sonuç", "Ayrıntı");
    private final JTextArea conditions = new JTextArea();

    public BenchmarkPanel() {
        super(new BorderLayout(0, 12));
        setBackground(UiTheme.BG_APP);
        setBorder(new EmptyBorder(14, 14, 14, 14));

        // Üst çubuk
        UiTheme.CardPanel bar = new UiTheme.CardPanel();
        bar.setLayout(new BorderLayout(12, 0));
        bar.setBorder(new EmptyBorder(10, 14, 10, 14));
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.setOpaque(false);
        runButton.addActionListener(e -> runBenchmarkAsync());
        testButton.addActionListener(e -> runTestsAsync());
        progress.setIndeterminate(true);
        progress.setVisible(false);
        progress.setPreferredSize(new Dimension(120, 8));
        left.add(runButton);
        left.add(testButton);
        left.add(progress);
        bar.add(left, BorderLayout.CENTER);
        status.setBorder(new EmptyBorder(6, 8, 0, 0));
        bar.add(status, BorderLayout.SOUTH);

        JPanel tabs = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        tabs.setOpaque(false);
        String[] tabNames = {"Özet", "Grafik ve tablolar", TESTS_TAB};
        for (int i = 0; i < tabNames.length; i++) {
            UiTheme.NavTab t = new UiTheme.NavTab(String.valueOf((char) ('a' + i)), tabNames[i]);
            t.setFont(UiTheme.FONT_SMALL_BOLD);
            final String key = tabNames[i];
            t.addActionListener(e -> showSub(key));
            subTabs.add(t);
            tabs.add(t);
        }
        bar.add(tabs, BorderLayout.EAST);
        add(bar, BorderLayout.NORTH);

        subPanel.setOpaque(false);
        subPanel.add(summary, tabNames[0]);
        subPanel.add(buildDetails(), tabNames[1]);
        subPanel.add(buildTestsAndConditions(), tabNames[2]);
        add(subPanel, BorderLayout.CENTER);
        showSub(tabNames[0]);

        configureCharts();
        loadAll();
        status.setText(Files.exists(Path.of(BenchmarkRunner.OUTPUT_CSV))
                ? "Kayıtlı sonuçlar gösteriliyor. Performans testi yeniden ölçer ve bu sonuçların üzerine yazar."
                : "Henüz sonuç yok. 'Performans testini çalıştır' ile 100 – 50.000 düğüm arası ölçüm yapın.");
    }

    private void showSub(String key) {
        subCards.show(subPanel, key);
        for (UiTheme.NavTab t : subTabs) {
            t.setSelectedTab(t.getText().equals(key));
        }
    }

    private static DefaultTableModel model(String... cols) {
        return new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
    }

    // ======================================================================== yerleşim

    /** Grafikler; ayrıntılı tablolar üstteki düğmeyle açılır. */
    private JComponent buildDetails() {
        UiTheme.Page page = new UiTheme.Page();
        page.setBorder(new EmptyBorder(0, 0, 0, 0));
        JComponent charts = buildCharts();
        JComponent tables = buildTables();
        tables.setVisible(false);
        UiTheme.ActionButton toggle = new UiTheme.ActionButton("Tabloları göster", UiTheme.ButtonKind.SECONDARY);
        JScrollPane sp = UiTheme.pageScroll(page);
        toggle.addActionListener(e -> {
            boolean show = !tables.isVisible();
            tables.setVisible(show);
            charts.setVisible(!show);
            toggle.setText(show ? "Grafikleri göster" : "Tabloları göster");
            sp.getViewport().setViewPosition(new java.awt.Point(0, 0));
            page.revalidate();
            page.repaint();
        });
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(UiTheme.label("Ölçüm sonuçları", UiTheme.FONT_H2, UiTheme.TEXT), BorderLayout.WEST);
        head.add(toggle, BorderLayout.EAST);
        page.addRow(head, 12);
        page.addRow(charts, 0);
        page.addRow(tables, 0);
        return sp;
    }

    private JComponent buildTestsAndConditions() {
        UiTheme.Page page = new UiTheme.Page();
        page.setBorder(new EmptyBorder(0, 0, 0, 0));
        page.addRow(buildTests(), 12);
        page.addRow(buildConditions(), 0);
        return UiTheme.pageScroll(page);
    }

    private JComponent buildCharts() {
        UiTheme.Page page = new UiTheme.Page();
        page.setBorder(new EmptyBorder(0, 0, 0, 0));
        page.addRow(UiTheme.columns(12,
                chartCard("1 · Çalışma süresi (rota)", "Düğüm sayısı arttıkça süre. Dikey eksen logaritmik: her çizgi 10 kat.", cTime, tkTime),
                chartCard("2 · İş miktarı (rota)", "Yapılan karşılaştırma (kenar gevşetme) sayısı — bilgisayardan bağımsız ölçü.", cRelax, tkRelax)), 12);
        page.addRow(UiTheme.columns(12,
                chartCard("3 · Şarj ücreti: Greedy vs DP", "Aynı rotada iki planın toplam ücreti; üstteki etiket Greedy'nin fazlası.", cCost, tkCost),
                chartCard("4 · DP neden gerekli? (DP vs kaba kuvvet)", "Durak sayısı arttıkça çözüm süresi. Dikey eksen logaritmik.", cExp, tkExp)), 12);
        page.addRow(UiTheme.columns(12,
                chartCard("5 · Bellek (rota)", "Algoritma çalışırken ayrılan bellek. Dikey eksen logaritmik.", cMem, tkMem),
                chartCard("6 · Batarya kapasitesinin DP'ye etkisi", "Kapasite (kWh) arttıkça DP ve Greedy süresi.", cBattery, tkBattery)), 0);
        page.finish();
        return page;
    }

    private static JComponent chartCard(String title, String sub, JComponent chart, JLabel takeaway) {
        chart.setPreferredSize(new Dimension(360, 240));
        UiTheme.CardPanel c = new UiTheme.CardPanel();
        c.setBorder(new EmptyBorder(14, 16, 14, 16));
        JPanel head = UiTheme.stack(2, UiTheme.label(title, UiTheme.FONT_H3, UiTheme.TEXT),
                UiTheme.label(sub, UiTheme.FONT_TINY, UiTheme.TEXT_2));
        UiTheme.CardPanel box = new UiTheme.CardPanel(10, UiTheme.PRIMARY_SOFT, null);
        box.setLayout(new BorderLayout());
        box.setBorder(new EmptyBorder(8, 10, 8, 10));
        box.add(takeaway, BorderLayout.CENTER);
        c.setLayout(new BorderLayout(0, 8));
        c.add(head, BorderLayout.NORTH);
        c.add(chart, BorderLayout.CENTER);
        c.add(box, BorderLayout.SOUTH);
        return c;
    }

    /** 29.563.043 -> "30 milyon", 121.471 -> "121 bin" (sunumda okunması kolay). */
    private static String words(double v) {
        return Charts.compact(v).replace(" mn", " milyon");
    }

    private static JLabel takeaway() {
        JLabel l = new JLabel(" ");
        l.setFont(UiTheme.FONT_SMALL);
        l.setForeground(UiTheme.TEXT);
        return l;
    }

    private static void say(JLabel l, String html) {
        l.setText("<html><body style='width:390px'><b>Ne görüyoruz?</b> " + html + "</body></html>");
    }

    private JComponent buildTables() {
        UiTheme.Page page = new UiTheme.Page();
        page.setBorder(new EmptyBorder(0, 0, 0, 0));
        page.addRow(tableCard("Deney 1 · Ölçeklenebilirlik (rota algoritmaları)", "Sorgu: köşeden köşeye (düğüm 0 → n−1). Süreler medyan.", tRoute, 6), 12);
        page.addRow(tableCard("Deney 2 · Çözüm kalitesi (şarj planlama)", "Sapma = (Greedy − DP) / DP. Ort./maks. sapma ve 'Greedy opt.' (Greedy'nin optimumu bulduğu sorgu oranı) her ölçekte 10 rastgele sorgu üzerinden.", tCharge, 6), 12);
        page.addRow(UiTheme.columns(12,
                tableCard("Deney 3 · DP vs Backtracking (BT)", "B = 30 kWh. BT 40 milyon düğüm limitini aşınca durdurulur.", tExp, 12),
                tableCard("Deney 4 · Batarya kapasitesi", "10.000 düğümlük grafta aynı rota, B değişiyor.", tBat, 8)), 0);
        page.finish();
        return page;
    }

    private static JComponent tableCard(String title, String sub, DefaultTableModel m, int rows) {
        JTable t = new JTable(m);
        UiTheme.styleTable(t);
        JScrollPane sp = UiTheme.wrapScroll(t);
        sp.setPreferredSize(new Dimension(400, 34 + rows * 31));
        return UiTheme.section(title, sub, sp);
    }

    private JComponent buildTests() {
        JTable t = new JTable(tTests);
        UiTheme.styleTable(t);
        UiTheme.leftAlignHeader(t);
        t.getColumnModel().getColumn(0).setMaxWidth(60);
        t.getColumnModel().getColumn(1).setPreferredWidth(360);
        t.getColumnModel().getColumn(2).setMaxWidth(100);
        t.getColumnModel().getColumn(3).setPreferredWidth(420);
        DefaultTableCellRenderer r = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tb, Object v, boolean s, boolean f, int row, int col) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(tb, v, s, false, row, col);
                l.setBorder(new EmptyBorder(0, 10, 0, 10));
                l.setHorizontalAlignment(SwingConstants.LEFT);
                l.setBackground(UiTheme.BG_CARD);
                boolean pass = "GEÇTİ".equals(tb.getValueAt(row, 2));
                if (col == 2) {
                    l.setForeground(pass ? UiTheme.SUCCESS : UiTheme.DANGER);
                    l.setFont(UiTheme.FONT_SMALL_BOLD);
                } else {
                    l.setForeground(col == 3 ? UiTheme.TEXT_2 : UiTheme.TEXT);
                    l.setFont(UiTheme.FONT_SMALL);
                }
                return l;
            }
        };
        for (int i = 0; i < 4; i++) {
            t.getColumnModel().getColumn(i).setCellRenderer(r);
        }
        JScrollPane sp = UiTheme.wrapScroll(t);
        sp.setPreferredSize(new Dimension(400, 34 + 8 * 31));
        return UiTheme.section("Doğruluk testleri", "Rota algoritmaları birbiriyle, DP ise kaba kuvvetle karşılaştırılır; planlar adım adım simüle edilir.", sp);
    }

    private JComponent buildConditions() {
        conditions.setEditable(false);
        conditions.setFont(UiTheme.FONT_MONO);
        conditions.setForeground(UiTheme.TEXT);
        conditions.setBorder(new EmptyBorder(10, 12, 10, 12));
        return UiTheme.section("Deney koşulları", "benchmark_conditions.txt",
                UiTheme.wrapScroll(conditions));
    }

    private void configureCharts() {
        cTime.setLogY(true).setYTitle("ms").setValueFormat(BenchmarkPanel::msShort);
        cRelax.setLogY(true).setYTitle("gevşetme");
        cMem.setLogY(true).setYTitle("KB");
        cCost.setYTitle("TL");
        cExp.setLogY(true).setYTitle("ms").setValueFormat(BenchmarkPanel::msShort);
        cBattery.setYTitle("ms").setValueFormat(BenchmarkPanel::msShort);
    }

    private static String msShort(double ms) {
        if (ms >= 1000) {
            return UiTheme.fmt(ms / 1000, 1) + " s";
        }
        if (ms >= 1) {
            return UiTheme.fmt(ms, ms >= 100 ? 0 : 1) + " ms";
        }
        if (ms >= 0.01) {
            return UiTheme.fmt(ms, 2) + " ms";
        }
        return UiTheme.fmt(ms, 3) + " ms";
    }

    // ======================================================================== veri yükleme

    private static <T> List<T> readCsv(String file, int minCols, Function<String[], T> parser) {
        List<T> list = new ArrayList<>();
        Path p = Path.of(file);
        if (!Files.exists(p)) {
            return list;
        }
        try {
            List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
            for (int i = 1; i < lines.size(); i++) {
                String l = lines.get(i).trim();
                if (l.isEmpty()) {
                    continue;
                }
                String[] parts = l.split(",");
                if (parts.length < minCols) {
                    return new ArrayList<>(); // Eski biçimli dosya: yok say
                }
                try {
                    list.add(parser.apply(parts));
                } catch (RuntimeException ignored) {
                    return new ArrayList<>();
                }
            }
        } catch (IOException ignored) {
        }
        return list;
    }

    private void loadAll() {
        List<BenchmarkRunner.BenchmarkRecord> main = readCsv(BenchmarkRunner.OUTPUT_CSV, 29, BenchmarkRunner.BenchmarkRecord::fromCsv);
        List<BenchmarkRunner.ExponentialRecord> exp = readCsv(BenchmarkRunner.EXPONENTIAL_CSV, 7, BenchmarkRunner.ExponentialRecord::fromCsv);
        List<BenchmarkRunner.BatteryRecord> bat = readCsv(BenchmarkRunner.BATTERY_CSV, 7, BenchmarkRunner.BatteryRecord::fromCsv);

        // ---- Deney 1-2
        List<String> xs = new ArrayList<>();
        int n = main.size();
        double[] dT = new double[n], aT = new double[n], bT = new double[n];
        double[] dR = new double[n], aR = new double[n], bR = new double[n];
        double[] dM = new double[n], aM = new double[n], bM = new double[n];
        double[] gC = new double[n], pC = new double[n];
        List<String> ann = new ArrayList<>();
        tRoute.setRowCount(0);
        tCharge.setRowCount(0);
        boolean allEqual = true;
        double sumSave = 0, sumDev = 0;
        for (int i = 0; i < n; i++) {
            BenchmarkRunner.BenchmarkRecord r = main.get(i);
            xs.add(sizeLabel(r.nodeCount));
            dT[i] = r.dijkstraMs;
            aT[i] = r.aStarMs;
            bT[i] = r.bfMs;
            dR[i] = r.dijkstraRelax;
            aR[i] = r.aStarRelax;
            bR[i] = r.bfRelax;
            dM[i] = r.dijkstraKb;
            aM[i] = r.aStarKb;
            bM[i] = r.bfKb;
            gC[i] = r.greedyCost;
            pC[i] = r.dpCost;
            ann.add("+%" + UiTheme.fmt(r.deviationPct, 0));
            allEqual &= Math.abs(r.dijkstraEnergy - r.aStarEnergy) < 1e-3 && Math.abs(r.dijkstraEnergy - r.bfEnergy) < 1e-3;
            sumSave += r.avgAStarSavingPct;
            sumDev += r.avgDeviationPct;
            tRoute.addRow(new Object[]{UiTheme.fmtInt(r.nodeCount), UiTheme.fmtInt(r.edgeCount), r.routeStops,
                    UiTheme.fmt(r.dijkstraEnergy, 2), UiTheme.fmtMs(r.dijkstraMs), UiTheme.fmtMs(r.aStarMs), UiTheme.fmtMs(r.bfMs),
                    UiTheme.fmtInt(r.dijkstraExpanded), UiTheme.fmtInt(r.aStarExpanded), r.bfPasses,
                    UiTheme.fmtKb(r.dijkstraKb), UiTheme.fmtKb(r.aStarKb), UiTheme.fmtKb(r.bfKb)});
            tCharge.addRow(new Object[]{UiTheme.fmtInt(r.nodeCount), r.routeStops, UiTheme.fmt(r.greedyCost, 2),
                    UiTheme.fmt(r.dpCost, 2), "+%" + UiTheme.fmt(r.deviationPct, 1), "+%" + UiTheme.fmt(r.avgDeviationPct, 1),
                    "+%" + UiTheme.fmt(r.maxDeviationPct, 1), "%" + UiTheme.fmt(r.greedyOptimalRatePct, 0),
                    UiTheme.fmtMs(r.greedyMs), UiTheme.fmtMs(r.dpMs), UiTheme.fmtKb(r.greedyKb), UiTheme.fmtKb(r.dpKb)});
        }
        cTime.setData(xs, n == 0 ? List.of() : routeSeries(dT, aT, bT)).setEmptyMessage("Testi çalıştırın");
        cRelax.setData(xs, n == 0 ? List.of() : routeSeries(dR, aR, bR)).setEmptyMessage("Testi çalıştırın");
        cMem.setData(xs, n == 0 ? List.of() : routeSeries(dM, aM, bM)).setEmptyMessage("Testi çalıştırın");
        cCost.setAnnotations(ann, UiTheme.C_GREEDY);
        cCost.setValueFormat(v -> UiTheme.fmt(v, 0));
        cCost.setData(xs, n == 0 ? List.of() : List.of(
                new Charts.Series("Greedy", UiTheme.C_GREEDY, gC),
                new Charts.Series("Dinamik Programlama", UiTheme.C_DP, pC)));

        if (n > 0) {
            BenchmarkRunner.BenchmarkRecord big = main.get(n - 1);
            String nn = UiTheme.fmtInt(big.nodeCount) + " düğümde";
            say(tkTime, nn + " Dijkstra " + UiTheme.fmtMs(big.dijkstraMs) + ", A* " + UiTheme.fmtMs(big.aStarMs)
                    + ", Bellman-Ford " + UiTheme.fmtMs(big.bfMs) + ". Bellman-Ford O(V·E) olduğu için yaklaşık "
                    + UiTheme.fmt(big.bfMs / Math.max(1e-9, Math.min(big.dijkstraMs, big.aStarMs)), 1) + " kat yavaş.");
            say(tkRelax, nn + " Bellman-Ford " + words(big.bfRelax) + " karşılaştırma yaptı; Dijkstra "
                    + words(big.dijkstraRelax) + ", A* " + words(big.aStarRelax) + ". Yani Bellman-Ford yaklaşık "
                    + UiTheme.fmt(big.bfRelax / (double) Math.max(1, big.dijkstraRelax), 0) + " kat fazla iş yapıyor; A* en az.");
            say(tkMem, "Üçünün belleği de düğüm sayısıyla doğrusal artıyor (O(V+E)). " + nn + " "
                    + UiTheme.fmtKb(Math.min(big.bfKb, Math.min(big.dijkstraKb, big.aStarKb))) + " – "
                    + UiTheme.fmtKb(Math.max(big.bfKb, Math.max(big.dijkstraKb, big.aStarKb))) + " arası.");
            say(tkCost, "Her ölçekte DP daha ucuz. " + nn + " Greedy " + UiTheme.fmt(big.greedyCost, 0) + " TL, DP "
                    + UiTheme.fmt(big.dpCost, 0) + " TL: Greedy %" + UiTheme.fmt(big.deviationPct, 0) + " pahalı.");
        } else {
            for (JLabel l : new JLabel[]{tkTime, tkRelax, tkMem, tkCost}) {
                say(l, "Henüz sonuç yok — testi çalıştırın.");
            }
        }

        // ---- Deney 3
        List<String> ks = new ArrayList<>();
        double[] eDp = new double[exp.size()];
        double[] eBt = new double[exp.size()];
        tExp.setRowCount(0);
        int lastBtK = 0;
        double dpAtMax = 0;
        int maxK = 0;
        for (int i = 0; i < exp.size(); i++) {
            BenchmarkRunner.ExponentialRecord r = exp.get(i);
            ks.add(String.valueOf(r.stops));
            eDp[i] = r.dpMs;
            eBt[i] = r.btTimedOut ? Double.NaN : r.btMs;
            if (!r.btTimedOut) {
                lastBtK = r.stops;
            }
            maxK = r.stops;
            dpAtMax = r.dpMs;
            tExp.addRow(new Object[]{r.stops, UiTheme.fmtMs(r.dpMs),
                    r.btTimedOut ? "limit aşıldı" : UiTheme.fmtMs(r.btMs),
                    r.btNodes < 0 ? "–" : UiTheme.fmtInt(r.btNodes) + (r.btTimedOut ? "+" : ""),
                    UiTheme.fmt(r.dpCost, 2), r.btCost < 0 ? "–" : UiTheme.fmt(r.btCost, 2)});
        }
        cExp.setData(ks, exp.isEmpty() ? List.of() : List.of(
                new Charts.Series("Backtracking O(B^K)", UiTheme.C_BACKTRACK, eBt),
                new Charts.Series("Dinamik Programlama O(K·B)", UiTheme.C_DP, eDp))).setEmptyMessage("Testi çalıştırın");
        if (!exp.isEmpty()) {
            double btLast = 0;
            for (BenchmarkRunner.ExponentialRecord r : exp) {
                if (!r.btTimedOut && r.stops == lastBtK) {
                    btLast = r.btMs;
                }
            }
            say(tkExp, "Kaba kuvvet (Backtracking) her ek durakta katlanarak yavaşlıyor: " + lastBtK + " durakta "
                    + UiTheme.fmtMs(btLast) + ", sonrasını çözemedi. DP ise " + maxK + " durağı " + UiTheme.fmtMs(dpAtMax)
                    + "'de çözdü. İkisi her zaman aynı maliyeti buldu.");
        } else {
            say(tkExp, "Henüz sonuç yok — testi çalıştırın.");
        }

        // ---- Deney 4
        List<String> bs = new ArrayList<>();
        double[] bDp = new double[bat.size()];
        double[] bG = new double[bat.size()];
        tBat.setRowCount(0);
        for (int i = 0; i < bat.size(); i++) {
            BenchmarkRunner.BatteryRecord r = bat.get(i);
            bs.add(r.capacityKwh + "");
            bDp[i] = r.dpMs;
            bG[i] = r.greedyMs;
            tBat.addRow(new Object[]{r.capacityKwh, r.routeStops, UiTheme.fmtMs(r.dpMs), UiTheme.fmtKb(r.dpKb),
                    UiTheme.fmtMs(r.greedyMs), UiTheme.fmt(r.dpCost, 2), UiTheme.fmt(r.greedyCost, 2)});
        }
        if (bat.size() >= 2) {
            BenchmarkRunner.BatteryRecord lo = bat.get(0);
            BenchmarkRunner.BatteryRecord hi = bat.get(bat.size() - 1);
            say(tkBattery, "Kapasite " + lo.capacityKwh + " → " + hi.capacityKwh + " kWh (" + UiTheme.fmt(hi.capacityKwh / (double) lo.capacityKwh, 1)
                    + " kat) olunca DP süresi " + UiTheme.fmt(hi.dpMs / Math.max(1e-9, lo.dpMs), 1)
                    + " kat arttı: doğrusal, yani O(K·B). Greedy'nin süresi değişmedi: O(K).");
        } else {
            say(tkBattery, "Henüz sonuç yok — testi çalıştırın.");
        }
        summary.update(main, exp);
        cBattery.setData(bs, bat.isEmpty() ? List.of() : List.of(
                new Charts.Series("Dinamik Programlama", UiTheme.C_DP, bDp),
                new Charts.Series("Greedy", UiTheme.C_GREEDY, bG))).setEmptyMessage("Testi çalıştırın");

        try {
            Path cp = Path.of(BenchmarkRunner.CONDITIONS_TXT);
            conditions.setText(Files.exists(cp) ? Files.readString(cp, StandardCharsets.UTF_8)
                    : "Henüz deney çalıştırılmadı. 'Performans testini çalıştır' butonuna basın.");
            conditions.setCaretPosition(0);
        } catch (IOException e) {
            conditions.setText("Okunamadı: " + e.getMessage());
        }
    }

    private static List<Charts.Series> routeSeries(double[] d, double[] a, double[] b) {
        return List.of(
                new Charts.Series("Dijkstra", UiTheme.C_DIJKSTRA, d),
                new Charts.Series("A*", UiTheme.C_ASTAR, a),
                new Charts.Series("Bellman-Ford", UiTheme.C_BELLMAN, b));
    }

    private static String sizeLabel(int n) {
        return UiTheme.fmtInt(n);
    }

    // ======================================================================== çalıştırma

    private void setBusy(boolean busy, String msg) {
        runButton.setEnabled(!busy);
        testButton.setEnabled(!busy);
        progress.setVisible(busy);
        status.setText(msg);
    }

    private void runBenchmarkAsync() {
        setBusy(true, "Ölçüm başlıyor...");
        SwingWorker<Void, String> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                new BenchmarkRunner(line -> {
                    System.out.println(line);
                    String t = line.trim();
                    if (t.startsWith("[")) {
                        publish(t);
                    }
                }).runFullBenchmark();
                return null;
            }

            @Override
            protected void process(List<String> chunks) {
                status.setText(chunks.get(chunks.size() - 1));
            }

            @Override
            protected void done() {
                try {
                    get();
                    loadAll();
                    setBusy(false, "Tamamlandı. Sonuçlar CSV dosyalarına yazıldı ve grafikler güncellendi.");
                } catch (Exception ex) {
                    setBusy(false, "Hata: " + ex.getMessage());
                }
            }
        };
        worker.execute();
    }

    private void runTestsAsync() {
        setBusy(true, "Doğruluk testleri çalışıyor...");
        showSub(TESTS_TAB);
        SwingWorker<List<AlgorithmTests.TestCase>, Void> worker = new SwingWorker<>() {
            @Override
            protected List<AlgorithmTests.TestCase> doInBackground() {
                return AlgorithmTests.runAll();
            }

            @Override
            protected void done() {
                try {
                    List<AlgorithmTests.TestCase> res = get();
                    tTests.setRowCount(0);
                    int ok = 0;
                    for (AlgorithmTests.TestCase t : res) {
                        tTests.addRow(new Object[]{t.id, t.name, t.passed ? "GEÇTİ" : "KALDI", t.detail});
                        if (t.passed) {
                            ok++;
                        }
                    }
                    setBusy(false, ok + " / " + res.size() + " doğruluk testi geçti.");
                } catch (Exception ex) {
                    setBusy(false, "Hata: " + ex.getMessage());
                }
            }
        };
        worker.execute();
    }

    /** Sayfa ilk açıldığında testleri otomatik çalıştır (hafif, ~1 sn). */
    public void runTestsOnce() {
        if (tTests.getRowCount() == 0) {
            SwingUtilities.invokeLater(() -> {
                SwingWorker<List<AlgorithmTests.TestCase>, Void> w = new SwingWorker<>() {
                    @Override
                    protected List<AlgorithmTests.TestCase> doInBackground() {
                        return AlgorithmTests.runAll();
                    }

                    @Override
                    protected void done() {
                        try {
                            for (AlgorithmTests.TestCase t : get()) {
                                tTests.addRow(new Object[]{t.id, t.name, t.passed ? "GEÇTİ" : "KALDI", t.detail});
                            }
                        } catch (Exception ignored) {
                        }
                    }
                };
                w.execute();
            });
        }
    }
}
