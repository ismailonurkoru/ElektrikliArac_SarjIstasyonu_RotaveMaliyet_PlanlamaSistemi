import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * Ana pencere: Türkiye haritası tabanlı EV Rota & Şarj Planlayıcı.
 *
 * Sekmeler:
 *   1 Genel Bakış          — problem, algoritmalar, zorunlu şartlar
 *   2 Rota Planla          — kalkış/varış/batarya seç, haritada rotayı ve şarj duraklarını gör
 *   3 Karşılaştırma        — aynı problemi çözen algoritmalar yan yana (Rota / Şarj görünümü)
 *   4 Dinamik Programlama  — DP tablosunun görselleştirilmesi
 *   5 Sonuçlar             — özet, grafik ve tablolar, testler ve deney koşulları
 *   6 Karmaşıklık          — Big-O tablosu, gerekçeler, hazır fonksiyon gerekçeleri
 */
public class EvPlannerGUI extends JFrame {

    private static class CityOption {
        final int id;
        final String displayName;

        CityOption(StationNode node) {
            this.id = node.getId();
            this.displayName = node.hasCharger()
                    ? String.format(Locale.US, "%s  ·  %.2f TL", node.getName(), node.getUnitPrice())
                    : node.getName() + "  ·  şarj yok";
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    private static final int DEFAULT_START = 44; // Rize
    private static final int DEFAULT_TARGET = 3; // Edirne

    private Graph activeGraph;
    private Map<Integer, double[]> activeLatLonMap = new HashMap<>();
    private PlanSnapshot snapshot;
    private String networkLabel = "Türkiye ağı";

    // Form
    private JComboBox<CityOption> startCityCombo;
    private JComboBox<CityOption> targetCityCombo;
    private JSpinner maxBatterySpinner;
    private JSpinner initialBatterySpinner;
    private JLabel batteryHint;
    private boolean updatingCombos = false;
    private String googleApiKey = "";
    private UiTheme.ActionButton dataButton;
    private boolean suppressRecompute = false;

    // Harita ve sonuç paneli
    private TurkeyMapPanel turkeyMapPanel;
    private JLabel mapTitle;
    private final UiTheme.StatTile tDistance = new UiTheme.StatTile("Toplam mesafe", UiTheme.PRIMARY);
    private final UiTheme.StatTile tEnergy = new UiTheme.StatTile("Harcanacak enerji", UiTheme.C_ASTAR);
    private final UiTheme.StatTile tCost = new UiTheme.StatTile("Şarj ücreti (DP)", UiTheme.C_DP);
    private final UiTheme.StatTile tStops = new UiTheme.StatTile("Şarj durağı", UiTheme.C_DP);
    private final UiTheme.Banner resultBanner = new UiTheme.Banner();
    private DefaultTableModel stopsModel;
    private JLabel resultSubtitle;
    private final javax.swing.JCheckBox showAllStops = new javax.swing.JCheckBox("Tüm durakları göster");

    // Sayfalar
    private final CardLayout pages = new CardLayout();
    private final JPanel pageHost = new JPanel(pages);
    private final List<UiTheme.NavTab> navTabs = new ArrayList<>();
    private ComparePage comparePage;
    private DpTablePage dpPage;
    private BenchmarkPanel benchmarkPanel;

    public EvPlannerGUI() {
        super("EV Rota ve Şarj Planlayıcı — BMT317 Algoritmalar");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1460, 900);
        setMinimumSize(new Dimension(1220, 760));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiTheme.BG_APP);
        setContentPane(root);

        root.add(buildTopBar(), BorderLayout.NORTH);

        pageHost.setOpaque(false);
        comparePage = new ComparePage();
        dpPage = new DpTablePage();
        benchmarkPanel = new BenchmarkPanel();
        pageHost.add(new OverviewPage(), "1");
        pageHost.add(buildPlannerPage(), "2");
        pageHost.add(comparePage, "3");
        pageHost.add(dpPage, "4");
        pageHost.add(benchmarkPanel, "5");
        UiTheme.Page complexity = new UiTheme.Page();
        complexity.addRow(new ComplexityPage(), 0);
        pageHost.add(UiTheme.pageScroll(complexity), "6");
        root.add(pageHost, BorderLayout.CENTER);
        showPage("1");

        // Açılış: gerçek Türkiye ağı, Rize -> Edirne (Karadeniz'den Trakya'ya, DP'nin farkının görüldüğü uzun rota)
        loadRealTurkeyNetwork(DEFAULT_START, DEFAULT_TARGET);
    }

    // ======================================================================== üst çubuk

    private JComponent buildTopBar() {
        JPanel bar = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(UiTheme.BG_BAR);
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        bar.setBorder(new EmptyBorder(10, 16, 10, 16));

        // Logo + başlık
        JPanel brand = new JPanel(new BorderLayout(10, 0));
        brand.setOpaque(false);
        JComponent logo = new JComponent() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = UiTheme.hq(g);
                g2.setColor(UiTheme.PRIMARY);
                g2.fillRoundRect(0, 0, 36, 36, 11, 11);
                UiTheme.drawBolt(g2, 11, 6, 24, Color.WHITE);
                g2.dispose();
            }
        };
        logo.setPreferredSize(new Dimension(36, 36));
        brand.add(logo, BorderLayout.WEST);
        brand.add(UiTheme.stack(1,
                UiTheme.label("EV Rota & Şarj Planlayıcı", UiTheme.FONT_H1, Color.WHITE),
                UiTheme.label("En az enerjili rota + o rotada en ucuz şarj planı · BMT317 Algoritmalar Dönem Projesi", UiTheme.FONT_SMALL, UiTheme.ON_BAR)),
                BorderLayout.CENTER);

        // Gezinme
        JPanel nav = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        nav.setOpaque(false);
        String[][] items = {{"1", "Genel Bakış"}, {"2", "Rota Planla"}, {"3", "Karşılaştırma"},
                {"4", "Dinamik Programlama"}, {"5", "Sonuçlar"}, {"6", "Karmaşıklık"}};
        for (String[] it : items) {
            UiTheme.NavTab t = new UiTheme.NavTab(it[0], it[1]).onBar();
            t.addActionListener(e -> showPage(it[0]));
            navTabs.add(t);
            nav.add(t);
        }

        // Veri kaynağı: tek bir açılır menü (sade üst çubuk)
        JPanel data = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        data.setOpaque(false);
        dataButton = new UiTheme.ActionButton("Veri: Türkiye ağı  ▼", UiTheme.ButtonKind.SECONDARY);
        dataButton.setFont(UiTheme.FONT_SMALL_BOLD);
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
        menu.add(menuItem("Türkiye ağı (57 gerçek istasyon)", () -> loadRealTurkeyNetwork(DEFAULT_START, DEFAULT_TARGET)));
        menu.add(menuItem("Sentetik test ağı üret…", this::handleGenerateSyntheticMap));
        menu.addSeparator();
        menu.add(menuItem("Ağı CSV dosyasından yükle…", this::handleLoadCsv));
        menu.add(menuItem("Ağı CSV dosyasına kaydet…", this::handleSaveCsv));
        menu.addSeparator();
        menu.add(menuItem("Rotayı Google Maps'te aç", this::openRouteInBrowserGoogleMaps));
        menu.add(menuItem("Harita katmanı (Google API anahtarı)…", this::askApiKey));
        dataButton.addActionListener(e -> menu.show(dataButton, 0, dataButton.getHeight() + 4));
        data.add(dataButton);

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(brand, BorderLayout.WEST);
        top.add(data, BorderLayout.EAST);

        JPanel navRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        navRow.setOpaque(false);
        navRow.setBorder(new EmptyBorder(10, 0, 0, 0));
        nav.setLayout(new FlowLayout(FlowLayout.LEFT, 4, 0));
        navRow.add(nav);

        bar.add(top, BorderLayout.NORTH);
        bar.add(navRow, BorderLayout.SOUTH);
        return bar;
    }

    private javax.swing.JMenuItem menuItem(String text, Runnable action) {
        javax.swing.JMenuItem it = new javax.swing.JMenuItem(text);
        it.setFont(UiTheme.FONT_BODY);
        it.setBorder(new EmptyBorder(6, 10, 6, 16));
        it.addActionListener(e -> action.run());
        return it;
    }

    private void setDataLabel(String text) {
        if (dataButton != null) {
            dataButton.setText("Veri: " + text + "  ▼");
        }
    }

    private void showPage(String key) {
        pages.show(pageHost, key);
        for (int i = 0; i < navTabs.size(); i++) {
            navTabs.get(i).setSelectedTab(String.valueOf(i + 1).equals(key));
        }
        if ("5".equals(key)) {
            benchmarkPanel.runTestsOnce();
        }
    }

    // ======================================================================== 1. sayfa: Rota Planla

    private JComponent buildPlannerPage() {
        JPanel page = new JPanel(new BorderLayout(14, 0));
        page.setBackground(UiTheme.BG_APP);
        page.setBorder(new EmptyBorder(14, 14, 14, 14));
        page.add(buildForm(), BorderLayout.WEST);
        page.add(buildMapCard(), BorderLayout.CENTER);
        page.add(buildResultCard(), BorderLayout.EAST);
        return page;
    }

    private JComponent buildForm() {
        UiTheme.CardPanel card = new UiTheme.CardPanel();
        card.setPreferredSize(new Dimension(312, 0));
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(16, 16, 16, 16));

        card.add(UiTheme.label("Yolculuk", UiTheme.FONT_H2, UiTheme.TEXT));
        card.add(Box.createVerticalStrut(10));
        card.add(fieldLabel("Nereden"));
        startCityCombo = new JComboBox<>();
        prepCombo(startCityCombo);
        card.add(startCityCombo);
        card.add(Box.createVerticalStrut(8));

        JPanel toRow = new JPanel(new BorderLayout());
        toRow.setOpaque(false);
        toRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        toRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        toRow.add(fieldLabel("Nereye"), BorderLayout.WEST);
        UiTheme.ActionButton swap = new UiTheme.ActionButton("↑↓ Yer değiştir", UiTheme.ButtonKind.GHOST);
        swap.setBorder(new EmptyBorder(2, 8, 2, 8));
        swap.addActionListener(e -> swapCities());
        toRow.add(swap, BorderLayout.EAST);
        card.add(toRow);
        targetCityCombo = new JComboBox<>();
        prepCombo(targetCityCombo);
        card.add(targetCityCombo);
        card.add(Box.createVerticalStrut(16));

        card.add(UiTheme.label("Araç", UiTheme.FONT_H2, UiTheme.TEXT));
        card.add(Box.createVerticalStrut(10));
        JPanel spinners = new JPanel(new java.awt.GridLayout(2, 2, 10, 4));
        spinners.setOpaque(false);
        spinners.setAlignmentX(Component.LEFT_ALIGNMENT);
        spinners.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));
        maxBatterySpinner = new JSpinner(new SpinnerNumberModel(60.0, 20.0, 150.0, 5.0));
        prepSpinner(maxBatterySpinner);
        initialBatterySpinner = new JSpinner(new SpinnerNumberModel(20.0, 0.0, 150.0, 5.0));
        prepSpinner(initialBatterySpinner);
        spinners.add(fieldLabel("Kapasite (kWh)"));
        spinners.add(fieldLabel("Başlangıç (kWh)"));
        spinners.add(maxBatterySpinner);
        spinners.add(initialBatterySpinner);
        card.add(spinners);
        card.add(Box.createVerticalStrut(4));
        batteryHint = UiTheme.label(" ", UiTheme.FONT_TINY, UiTheme.TEXT_3);
        card.add(batteryHint);
        card.add(Box.createVerticalStrut(12));

        UiTheme.ActionButton plan = new UiTheme.ActionButton("Planı hesapla", UiTheme.ButtonKind.PRIMARY);
        plan.setAlignmentX(Component.LEFT_ALIGNMENT);
        plan.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        plan.addActionListener(e -> recompute());
        card.add(plan);
        card.add(Box.createVerticalStrut(20));

        card.add(UiTheme.label("Hazır senaryolar", UiTheme.FONT_H2, UiTheme.TEXT));
        card.add(Box.createVerticalStrut(2));
        card.add(UiTheme.label("Sunumda tek tıkla göstermek için", UiTheme.FONT_SMALL, UiTheme.TEXT_2));
        card.add(Box.createVerticalStrut(8));
        JPanel scen = new JPanel(new java.awt.GridLayout(2, 2, 8, 8));
        scen.setOpaque(false);
        scen.setAlignmentX(Component.LEFT_ALIGNMENT);
        scen.setMaximumSize(new Dimension(Integer.MAX_VALUE, 124));
        scen.add(scenarioTile("Uzun rota", "Rize → Edirne", UiTheme.C_DP,
                () -> applyTurkeyScenario(44, 3, 60, 20)));
        scen.add(scenarioTile("Kısa rota", "İst. → Antalya", UiTheme.C_ASTAR,
                () -> applyTurkeyScenario(1, 28, 60, 20)));
        scen.add(scenarioTile("Batarya yetersiz", "20 kWh batarya", UiTheme.WARNING,
                () -> applyTurkeyScenario(1, 44, 20, 20)));
        scen.add(scenarioTile("Büyük test ağı", "1.000 düğüm", UiTheme.C_BACKTRACK,
                () -> loadSynthetic(1000)));
        card.add(scen);

        card.add(Box.createVerticalGlue());

        maxBatterySpinner.addChangeListener(e -> recompute());
        initialBatterySpinner.addChangeListener(e -> recompute());
        return card;
    }

    /** Hazır senaryo kutucuğu: tıklanınca ilgili ağı ve ayarları yükler. */
    private JComponent scenarioTile(String title, String sub, Color accent, Runnable action) {
        UiTheme.CardPanel tile = new UiTheme.CardPanel(10, UiTheme.BG_SOFT, UiTheme.BORDER) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = UiTheme.hq(g);
                g2.setColor(accent);
                g2.fillOval(10, 13, 8, 8);
                g2.dispose();
            }
        };
        tile.setLayout(new BoxLayout(tile, BoxLayout.Y_AXIS));
        tile.setBorder(new EmptyBorder(8, 24, 8, 6));
        tile.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        tile.add(UiTheme.label(title, UiTheme.FONT_SMALL_BOLD, UiTheme.TEXT));
        tile.add(Box.createVerticalStrut(2));
        tile.add(UiTheme.label(sub, UiTheme.FONT_TINY, UiTheme.TEXT_2));
        tile.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                action.run();
            }

            @Override
            public void mouseEntered(java.awt.event.MouseEvent e) {
                tile.setColors(UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY);
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent e) {
                tile.setColors(UiTheme.BG_SOFT, UiTheme.BORDER);
            }
        });
        return tile;
    }

    private void applyTurkeyScenario(int startId, int targetId, double capacity, double initial) {
        suppressRecompute = true;
        try {
            if (activeGraph == null || activeGraph.getNodeCount() != 57 || !networkLabel.startsWith("Türkiye")) {
                loadRealTurkeyNetwork(startId, targetId);
            }
            maxBatterySpinner.setValue(capacity);
            initialBatterySpinner.setValue(Math.min(initial, capacity));
            selectComboById(startCityCombo, startId);
            selectComboById(targetCityCombo, targetId);
        } finally {
            suppressRecompute = false;
        }
        turkeyMapPanel.resetTurkeyView();
        recompute();
    }

    private JLabel fieldLabel(String t) {
        JLabel l = UiTheme.label(t, UiTheme.FONT_SMALL_BOLD, UiTheme.TEXT_2);
        l.setBorder(new EmptyBorder(0, 0, 4, 0));
        return l;
    }

    private void prepCombo(JComboBox<CityOption> c) {
        UiTheme.styleComboBox(c);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        c.setPreferredSize(new Dimension(250, 34));
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.addActionListener(e -> {
            if (!updatingCombos) {
                recompute();
            }
        });
    }

    private void prepSpinner(JSpinner s) {
        UiTheme.styleSpinner(s);
        s.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        s.setAlignmentX(Component.LEFT_ALIGNMENT);
    }

    private JComponent buildMapCard() {
        UiTheme.CardPanel card = new UiTheme.CardPanel();
        card.setLayout(new BorderLayout(0, 8));
        card.setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(new EmptyBorder(0, 4, 0, 0));
        mapTitle = UiTheme.label("Türkiye haritası", UiTheme.FONT_H2, UiTheme.TEXT);
        top.add(mapTitle, BorderLayout.CENTER);
        UiTheme.ActionButton center = new UiTheme.ActionButton("Görünümü ortala", UiTheme.ButtonKind.GHOST);
        center.addActionListener(e -> turkeyMapPanel.resetTurkeyView());
        top.add(center, BorderLayout.EAST);

        turkeyMapPanel = new TurkeyMapPanel();
        turkeyMapPanel.setOnCitiesClicked((s, t) -> {
            selectComboById(startCityCombo, s);
            selectComboById(targetCityCombo, t);
            recompute();
        });

        card.add(top, BorderLayout.NORTH);
        card.add(turkeyMapPanel, BorderLayout.CENTER);
        return card;
    }

    private JComponent buildResultCard() {
        UiTheme.CardPanel card = new UiTheme.CardPanel();
        card.setPreferredSize(new Dimension(415, 0));
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(16, 16, 16, 16));

        resultSubtitle = UiTheme.label(" ", UiTheme.FONT_SMALL, UiTheme.TEXT_2);
        JPanel head = UiTheme.stack(2, UiTheme.label("Önerilen plan", UiTheme.FONT_H2, UiTheme.TEXT), resultSubtitle);

        JPanel tiles = new JPanel(new GridLayout(2, 2, 8, 8));
        tiles.setOpaque(false);
        tiles.add(tDistance);
        tiles.add(tEnergy);
        tiles.add(tCost);
        tiles.add(tStops);

        JPanel north = UiTheme.stack(10, head, tiles, resultBanner);

        stopsModel = new DefaultTableModel(new String[]{"Durak", "Ne yapılacak", "Batarya", "Ücret"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(stopsModel);
        UiTheme.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(120);
        table.getColumnModel().getColumn(1).setPreferredWidth(110);
        table.getColumnModel().getColumn(2).setPreferredWidth(80);
        table.getColumnModel().getColumn(3).setPreferredWidth(60);
        DefaultTableCellRenderer r = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int row, int col) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, s, false, row, col);
                l.setBorder(new EmptyBorder(0, 8, 0, 8));
                String action = String.valueOf(t.getValueAt(row, 1));
                boolean charge = action.startsWith("Şarj");
                l.setBackground(s ? UiTheme.PRIMARY_SOFT : (charge ? UiTheme.SUCCESS_SOFT : UiTheme.BG_CARD));
                l.setForeground(col == 1 && charge ? UiTheme.SUCCESS : (col == 1 ? UiTheme.TEXT_2 : UiTheme.TEXT));
                l.setFont(col == 0 || (col == 1 && charge) ? UiTheme.FONT_SMALL_BOLD : UiTheme.FONT_SMALL);
                l.setHorizontalAlignment(col >= 2 ? SwingConstants.RIGHT : SwingConstants.LEFT);
                return l;
            }
        };
        for (int i = 0; i < 4; i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(r);
        }

        JPanel tableBox = new JPanel(new BorderLayout(0, 6));
        tableBox.setOpaque(false);
        JPanel tableHead = new JPanel(new BorderLayout());
        tableHead.setOpaque(false);
        tableHead.add(UiTheme.label("Şarj planı (DP)", UiTheme.FONT_SMALL_BOLD, UiTheme.TEXT), BorderLayout.WEST);
        showAllStops.setOpaque(false);
        showAllStops.setFocusPainted(false);
        showAllStops.setFont(UiTheme.FONT_SMALL);
        showAllStops.setForeground(UiTheme.TEXT_2);
        showAllStops.addActionListener(e -> fillStopsTable());
        tableHead.add(showAllStops, BorderLayout.EAST);
        tableBox.add(tableHead, BorderLayout.NORTH);
        tableBox.add(UiTheme.wrapScroll(table), BorderLayout.CENTER);

        card.add(north, BorderLayout.NORTH);
        card.add(tableBox, BorderLayout.CENTER);
        return card;
    }

    // ======================================================================== hesaplama

    private void recompute() {
        if (suppressRecompute || activeGraph == null || startCityCombo == null || maxBatterySpinner == null) {
            return;
        }
        CityOption so = (CityOption) startCityCombo.getSelectedItem();
        CityOption to = (CityOption) targetCityCombo.getSelectedItem();
        if (so == null || to == null) {
            return;
        }
        double maxBat = ((Number) maxBatterySpinner.getValue()).doubleValue();
        double initBat = ((Number) initialBatterySpinner.getValue()).doubleValue();
        batteryHint.setText(String.format("Başlangıç doluluk: %%%s", UiTheme.fmt(Math.min(100, 100 * initBat / maxBat), 0)));

        if (initBat > maxBat) {
            showInvalidInput(so.id, to.id, "<b>Başlangıç şarjı (" + UiTheme.fmt(initBat, 0) + " kWh) kapasiteden ("
                    + UiTheme.fmt(maxBat, 0) + " kWh) büyük olamaz.</b>");
            return;
        }
        if (so.id == to.id) {
            showInvalidInput(so.id, to.id, "<b>Kalkış ve varış aynı.</b> Farklı bir varış noktası seçin.");
            return;
        }

        snapshot = PlanSnapshot.compute(activeGraph, so.id, to.id, maxBat, initBat);
        updatePlannerView(snapshot);
        comparePage.update(snapshot);
        dpPage.update(snapshot);
        turkeyMapPanel.setRouteAndPlan(so.id, to.id, snapshot.aStar, snapshot.dp);
    }

    /** Geçersiz girişte uyarıyı gösterir ve önceki rotanın sonuçlarını tüm sekmelerden temizler. */
    private void showInvalidInput(int startId, int targetId, String html) {
        snapshot = null;
        resultSubtitle.setText("Hesaplanmış plan yok  ·  " + networkLabel);
        for (UiTheme.StatTile t : new UiTheme.StatTile[]{tDistance, tEnergy, tCost, tStops}) {
            t.set("–", "", "");
        }
        stopsModel.setRowCount(0);
        resultBanner.show(html, UiTheme.WARNING_SOFT, UiTheme.WARNING);
        comparePage.clear("Hesaplanmış rota yok", html, UiTheme.WARNING_SOFT, UiTheme.WARNING);
        dpPage.update((PlanSnapshot) null);
        turkeyMapPanel.setRouteAndPlan(startId, targetId, null, null);
    }

    private void updatePlannerView(PlanSnapshot s) {
        stopsModel.setRowCount(0);
        resultSubtitle.setText(s.startName() + " → " + s.targetName() + "  ·  " + networkLabel);
        if (!s.routeFound()) {
            tDistance.set("–", "", "");
            tEnergy.set("–", "", "");
            tCost.set("–", "", "");
            tStops.set("–", "", "");
            resultBanner.show("<b>Rota bulunamadı.</b> Bu iki nokta arasında yol bağlantısı yok.", UiTheme.DANGER_SOFT, UiTheme.DANGER);
            return;
        }
        RouteResult a = s.aStar;
        tDistance.set(UiTheme.fmt(a.getTotalDistanceKm(), 0), "km", a.getPath().size() + " durak (rota üzerinde)");
        tEnergy.set(UiTheme.fmt(a.getTotalEnergyKwh(), 1), "kWh", "A* ile en az enerjili yol");

        if (!s.bothPlansFeasible()) {
            tCost.set("–", "", "plan yok");
            tStops.set("–", "", "");
            resultBanner.show("<b>Bu rotada yolculuk tamamlanamıyor.</b> Kapasite veya başlangıç şarjı bir sonraki "
                    + "istasyona yetmiyor. Yalnızca en az enerjili rota denendi; değerleri artırmayı deneyin.", UiTheme.WARNING_SOFT, UiTheme.WARNING);
            return;
        }
        ChargingPlanResult p = s.dp;
        ChargingPlanResult g = s.greedy;
        int chargeStops = 0;
        for (ChargingPlanResult.ChargingStop st : p.getStops()) {
            if (st.getChargedKwh() > 0) {
                chargeStops++;
            }
        }
        tCost.set(UiTheme.fmt(p.getTotalCostTl(), 2), "TL", UiTheme.fmt(p.getTotalChargedKwh(), 0) + " kWh şarj alınacak");
        tStops.set(String.valueOf(chargeStops), "durak", "varışta " + UiTheme.fmt(p.getFinalBatteryKwh(), 0) + " kWh kalır");

        double saved = g.getTotalCostTl() - p.getTotalCostTl();
        if (saved > 0.005) {
            resultBanner.show("<b>Akıllı plan " + UiTheme.fmt(saved, 2) + " TL tasarruf ettiriyor.</b> Greedy plan "
                    + UiTheme.fmt(g.getTotalCostTl(), 2) + " TL tutuyor (%" + UiTheme.fmt(g.calculateDeviationPercent(p.getTotalCostTl()), 1)
                    + " daha pahalı).", UiTheme.SUCCESS_SOFT, UiTheme.SUCCESS);
        } else {
            resultBanner.show("<b>Bu rotada Greedy de en ucuz planı buldu</b> (" + UiTheme.fmt(g.getTotalCostTl(), 2)
                    + " TL). Fiyatlar rota boyunca birbirine yakın olduğunda yerel karar da optimuma denk gelebilir.", UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY);
        }

        fillStopsTable();
    }

    /** Şarj planı tablosu: varsayılan olarak yalnızca kalkış, şarj durakları ve varış listelenir. */
    private void fillStopsTable() {
        stopsModel.setRowCount(0);
        if (snapshot == null || !snapshot.routeFound() || !snapshot.bothPlansFeasible()) {
            return;
        }
        List<ChargingPlanResult.ChargingStop> stops = snapshot.dp.getStops();
        for (int i = 0; i < stops.size(); i++) {
            ChargingPlanResult.ChargingStop st = stops.get(i);
            boolean endpoint = i == 0 || i == stops.size() - 1;
            if (!showAllStops.isSelected() && !endpoint && st.getChargedKwh() <= 0) {
                continue;
            }
            String action;
            if (st.getChargedKwh() > 0) {
                action = "Şarj +" + UiTheme.fmt(st.getChargedKwh(), 0) + " kWh";
            } else if (i == 0) {
                action = "Kalkış";
            } else if (i == stops.size() - 1) {
                action = "Varış";
            } else {
                action = "Geçiş";
            }
            String batt = (i == stops.size() - 1 || st.getChargedKwh() == 0)
                    ? UiTheme.fmt(st.getArrivalBatteryKwh(), 0) + " kWh"
                    : UiTheme.fmt(st.getArrivalBatteryKwh(), 0) + " → " + UiTheme.fmt(st.getDepartureBatteryKwh(), 0);
            stopsModel.addRow(new Object[]{Charts.shortName(st.getStationName()), action, batt,
                    st.getStopCostTl() > 0 ? UiTheme.fmt(st.getStopCostTl(), 0) + " TL" : "–"});
        }
    }

    // ======================================================================== veri kaynakları

    private void loadRealTurkeyNetwork(int defaultStartId, int defaultTargetId) {
        TurkeyMapData.TurkeyNetwork network = TurkeyMapData.createTurkeyNetwork();
        this.activeGraph = network.getGraph();
        this.activeLatLonMap = new HashMap<>();
        for (StationNode n : activeGraph.getAllNodes()) {
            this.activeLatLonMap.put(n.getId(), network.getLatLon(n.getId()));
        }
        networkLabel = "Türkiye ağı (" + activeGraph.getNodeCount() + " istasyon)";
        setDataLabel("Türkiye ağı");
        mapTitle.setText("Türkiye haritası · " + activeGraph.getNodeCount() + " nokta");
        populateCityCombos(network.getSortedCities(), defaultStartId, defaultTargetId);
        turkeyMapPanel.setNetworkData(activeGraph, activeLatLonMap);
        recompute();
    }

    private void populateCityCombos(List<StationNode> nodes, int selectStartId, int selectTargetId) {
        updatingCombos = true;
        DefaultComboBoxModel<CityOption> startModel = new DefaultComboBoxModel<>();
        DefaultComboBoxModel<CityOption> targetModel = new DefaultComboBoxModel<>();
        CityOption selectedStart = null;
        CityOption selectedTarget = null;
        for (StationNode n : nodes) {
            CityOption o1 = new CityOption(n);
            CityOption o2 = new CityOption(n);
            startModel.addElement(o1);
            targetModel.addElement(o2);
            if (n.getId() == selectStartId) {
                selectedStart = o1;
            }
            if (n.getId() == selectTargetId) {
                selectedTarget = o2;
            }
        }
        startCityCombo.setModel(startModel);
        targetCityCombo.setModel(targetModel);
        if (selectedStart != null) {
            startCityCombo.setSelectedItem(selectedStart);
        }
        if (selectedTarget != null) {
            targetCityCombo.setSelectedItem(selectedTarget);
        }
        updatingCombos = false;
    }

    private void selectComboById(JComboBox<CityOption> combo, int nodeId) {
        updatingCombos = true;
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (combo.getItemAt(i).id == nodeId) {
                combo.setSelectedIndex(i);
                break;
            }
        }
        updatingCombos = false;
    }

    private void swapCities() {
        CityOption s = (CityOption) startCityCombo.getSelectedItem();
        CityOption t = (CityOption) targetCityCombo.getSelectedItem();
        if (s == null || t == null) {
            return;
        }
        selectComboById(startCityCombo, t.id);
        selectComboById(targetCityCombo, s.id);
        recompute();
    }

    private void handleGenerateSyntheticMap() {
        String input = JOptionPane.showInputDialog(this,
                "Üretilecek istasyon sayısı (ör. 250, 1000, 5000):\n(Tohum değeri sabit: aynı sayı her zaman aynı ağı üretir.)",
                "1000");
        if (input == null || input.trim().isEmpty()) {
            return;
        }
        try {
            int count = Integer.parseInt(input.trim().replace(".", ""));
            if (count < 2 || count > 60_000) {
                throw new IllegalArgumentException("2 ile 60.000 arasında olmalı");
            }
            loadSynthetic(count);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Geçersiz istasyon sayısı: " + ex.getMessage());
        }
    }

    /** Tohumlu sentetik ağ üretir ve kalkış = düğüm 0, varış = son düğüm olarak hesaplar. */
    private void loadSynthetic(int count) {
        Graph synGraph = GraphGenerator.generateConnectedGraph(count, 2026L);
        Map<Integer, double[]> mapped = new HashMap<>();
        double maxX = 1.0;
        double maxY = 1.0;
        for (StationNode n : synGraph.getAllNodes()) {
            maxX = Math.max(maxX, n.getX());
            maxY = Math.max(maxY, n.getY());
        }
        // Sentetik düğümleri Türkiye'nin enlem/boylam kutusuna yerleştir (yalnızca görselleştirme)
        for (StationNode n : synGraph.getAllNodes()) {
            double lon = 26.5 + (n.getX() / maxX) * 17.0;
            double lat = 36.5 + (n.getY() / maxY) * 4.8;
            mapped.put(n.getId(), new double[]{lat, lon});
        }
        suppressRecompute = true;
        try {
            this.activeGraph = synGraph;
            this.activeLatLonMap = mapped;
            networkLabel = "Sentetik ağ (" + UiTheme.fmtInt(synGraph.getNodeCount()) + " düğüm)";
            setDataLabel("Sentetik · " + UiTheme.fmtInt(synGraph.getNodeCount()) + " düğüm");
            mapTitle.setText("Sentetik test ağı · " + UiTheme.fmtInt(synGraph.getNodeCount()) + " düğüm, "
                    + UiTheme.fmtInt(synGraph.getEdgeCount()) + " kenar");
            populateCityCombos(List.copyOf(synGraph.getAllNodes()), 0, count - 1);
            maxBatterySpinner.setValue(60.0);
            initialBatterySpinner.setValue(20.0);
        } finally {
            suppressRecompute = false;
        }
        turkeyMapPanel.setNetworkData(activeGraph, activeLatLonMap);
        recompute();
    }

    private void handleSaveCsv() {
        JFileChooser chooser = new JFileChooser(".");
        chooser.setSelectedFile(new File("ev_harita.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Dosyaları (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            String path = chooser.getSelectedFile().getAbsolutePath();
            if (!path.toLowerCase(Locale.ROOT).endsWith(".csv")) {
                path += ".csv";
            }
            try {
                GraphGenerator.saveToCsv(activeGraph, path);
                JOptionPane.showMessageDialog(this, "Harita kaydedildi:\n" + path);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Kaydetme hatası: " + ex.getMessage());
            }
        }
    }

    private void handleLoadCsv() {
        JFileChooser chooser = new JFileChooser(".");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Dosyaları (*.csv)", "csv"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                Graph loaded = GraphGenerator.loadFromCsv(chooser.getSelectedFile().getAbsolutePath());
                if (loaded.getNodeCount() < 2) {
                    throw new IllegalArgumentException("Dosyada en az 2 düğüm olmalı");
                }
                this.activeGraph = loaded;
                this.activeLatLonMap = new HashMap<>();
                for (StationNode n : loaded.getAllNodes()) {
                    this.activeLatLonMap.put(n.getId(), new double[]{
                            TurkeyMapData.kmYToLat(n.getY()), TurkeyMapData.kmXToLon(n.getX())});
                }
                List<StationNode> list = List.copyOf(loaded.getAllNodes());
                networkLabel = chooser.getSelectedFile().getName();
                setDataLabel(chooser.getSelectedFile().getName());
                mapTitle.setText("CSV ağı · " + chooser.getSelectedFile().getName());
                populateCityCombos(list, list.get(0).getId(), list.get(list.size() - 1).getId());
                turkeyMapPanel.setNetworkData(activeGraph, activeLatLonMap);
                recompute();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "CSV okuma hatası: " + ex.getMessage());
            }
        }
    }

    private void askApiKey() {
        String key = (String) JOptionPane.showInputDialog(this,
                "Harita arka planı varsayılan olarak ücretsiz OpenStreetMap/Carto karolarıyla çizilir.\n"
                        + "İsterseniz Google Maps Static API anahtarı girebilirsiniz (boş bırakırsanız varsayılan kullanılır):",
                "Harita katmanı", JOptionPane.PLAIN_MESSAGE, null, null, googleApiKey);
        if (key != null) {
            googleApiKey = key.trim();
            turkeyMapPanel.setGoogleMapsApiKey(googleApiKey);
        }
    }

    private void openRouteInBrowserGoogleMaps() {
        String url = TurkeyMapData.buildGoogleMapsDirectionsUrl(snapshot != null ? snapshot.aStar : null, activeLatLonMap);
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI.create(url));
            } else {
                JOptionPane.showMessageDialog(this, "Google Maps bağlantısı:\n" + url);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Tarayıcı açılamadı. Bağlantı:\n" + url);
        }
    }
}
