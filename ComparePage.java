import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.border.EmptyBorder;

/**
 * "Algoritma Karşılaştırması" sayfası: seçili rota için
 *  (1) aynı rota problemini çözen 3 algoritmayı (Dijkstra, A*, Bellman-Ford) ve
 *  (2) aynı şarj problemini çözen 2 algoritmayı (Greedy, DP)
 * yan yana, sade kartlar ve çubuk grafiklerle karşılaştırır.
 */
public class ComparePage extends JPanel {

    private final JLabel routeTitle = UiTheme.label("–", UiTheme.FONT_H1, UiTheme.TEXT);
    private final JLabel routeSub = UiTheme.label(" ", UiTheme.FONT_SMALL, UiTheme.TEXT_2);

    private final UiTheme.Banner routeBanner = new UiTheme.Banner();
    private final AlgoCard dCard = new AlgoCard(AlgorithmCatalog.DIJKSTRA);
    private final AlgoCard aCard = new AlgoCard(AlgorithmCatalog.ASTAR);
    private final AlgoCard bCard = new AlgoCard(AlgorithmCatalog.BELLMAN);
    private final Charts.MetricBars mNodes = new Charts.MetricBars();
    private final Charts.MetricBars mRelax = new Charts.MetricBars();
    private final Charts.MetricBars mTime = new Charts.MetricBars();
    private final Charts.MetricBars mMem = new Charts.MetricBars();
    private final SearchAnimationPanel animation = new SearchAnimationPanel();

    private final UiTheme.Banner chargeBanner = new UiTheme.Banner();
    private final AlgoCard gCard = new AlgoCard(AlgorithmCatalog.GREEDY);
    private final AlgoCard pCard = new AlgoCard(AlgorithmCatalog.DP);
    private final Charts.MetricBars mCost = new Charts.MetricBars();
    private final Charts.MetricBars mCTime = new Charts.MetricBars();
    private final Charts.MetricBars mCMem = new Charts.MetricBars();
    private final Charts.BatteryProfileChart battery = new Charts.BatteryProfileChart();

    public ComparePage() {
        super(new BorderLayout());
        setBackground(UiTheme.BG_APP);

        UiTheme.Page page = new UiTheme.Page();

        // Başlık kartı
        UiTheme.CardPanel head = new UiTheme.CardPanel();
        head.setLayout(new BorderLayout());
        head.setBorder(new EmptyBorder(14, 18, 14, 18));
        head.add(UiTheme.stack(3, routeTitle, routeSub), BorderLayout.CENTER);
        JPanel legend = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        legend.setOpaque(false);
        legend.add(new UiTheme.Chip("Aynı problem · farklı yöntem", UiTheme.PRIMARY, UiTheme.PRIMARY_SOFT));
        head.add(legend, BorderLayout.EAST);
        page.addRow(head, 12);

        // ---- Bölüm 1: rota
        JPanel routeCards = UiTheme.columns(12, dCard, aCard, bCard);
        JPanel routeMetrics = new JPanel(new GridLayout(2, 2, 28, 14));
        routeMetrics.setOpaque(false);
        routeMetrics.add(mNodes);
        routeMetrics.add(mRelax);
        routeMetrics.add(mTime);
        routeMetrics.add(mMem);
        JPanel animBox = UiTheme.stack(6,
                UiTheme.label("Arama nasıl ilerliyor?", UiTheme.FONT_H3, UiTheme.TEXT),
                UiTheme.label("Renkli noktalar algoritmanın işlediği düğümler. Siyah çizgi bulunan rota.", UiTheme.FONT_SMALL, UiTheme.TEXT_2),
                animation);
        JPanel metricsBox = UiTheme.stack(8,
                UiTheme.label("Sayılarla karşılaştırma", UiTheme.FONT_H3, UiTheme.TEXT), routeMetrics);
        JPanel routeBody = UiTheme.stack(12, routeBanner, routeCards, divider(), animBox, divider(), metricsBox);
        page.addRow(UiTheme.section("1 · En az enerji harcayan rotayı bulma",
                "Alt problem: graf üzerinde kalkıştan varışa minimum toplam kWh. Üç farklı tasarım yaklaşımı.",
                routeBody), 12);

        // ---- Bölüm 2: şarj
        JPanel chargeCards = UiTheme.columns(12, gCard, pCard);
        JPanel chargeMetrics = UiTheme.stack(14, mCost, mCTime, mCMem);
        JPanel batteryBox = new JPanel(new BorderLayout(0, 6));
        batteryBox.setOpaque(false);
        batteryBox.add(UiTheme.label("Rota boyunca batarya seviyesi", UiTheme.FONT_SMALL_BOLD, UiTheme.TEXT), BorderLayout.NORTH);
        battery.setPreferredSize(new Dimension(420, 230));
        batteryBox.add(battery, BorderLayout.CENTER);
        JPanel lower = new JPanel(new BorderLayout(28, 0));
        lower.setOpaque(false);
        chargeMetrics.setPreferredSize(new Dimension(360, 230));
        lower.add(chargeMetrics, BorderLayout.WEST);
        lower.add(batteryBox, BorderLayout.CENTER);
        JPanel chargeBody = UiTheme.stack(12, chargeBanner, chargeCards, divider(),
                UiTheme.label("Sayılarla karşılaştırma ve batarya grafiği", UiTheme.FONT_H3, UiTheme.TEXT), lower);
        page.addRow(UiTheme.section("2 · Şarj duraklarını ve miktarlarını planlama",
                "Alt problem: bulunan rotada hangi istasyonda kaç kWh şarj alınmalı ki toplam ücret en az olsun?",
                chargeBody), 0);
        page.finish();

        JScrollPane sp = UiTheme.pageScroll(page);
        add(sp, BorderLayout.CENTER);
    }

    private static JComponent divider() {
        JPanel d = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(UiTheme.BORDER);
                g.fillRect(0, getHeight() / 2, getWidth(), 1);
            }
        };
        d.setOpaque(false);
        d.setPreferredSize(new Dimension(10, 9));
        d.setMaximumSize(new Dimension(Integer.MAX_VALUE, 9));
        return d;
    }

    public void update(PlanSnapshot s) {
        if (s == null) {
            return;
        }
        routeTitle.setText(s.startName() + "  →  " + s.targetName());
        if (!s.routeFound()) {
            routeSub.setText("Bu iki nokta arasında yol yok.");
            routeBanner.show("<b>Rota bulunamadı.</b> Graf bu iki noktayı birbirine bağlamıyor.", UiTheme.DANGER_SOFT, UiTheme.DANGER);
            return;
        }
        animation.update(s);
        RouteResult d = s.dijkstra;
        RouteResult a = s.aStar;
        RouteResult b = s.bellmanFord;
        routeSub.setText(String.format("%s durak  ·  %s km  ·  %s kWh  ·  Batarya %s kWh, başlangıç %s kWh  ·  Grafta %s düğüm, %s kenar",
                a.getPath().size(), UiTheme.fmt(a.getTotalDistanceKm(), 0), UiTheme.fmt(a.getTotalEnergyKwh(), 1),
                UiTheme.fmt(s.maxBatteryKwh, 0), UiTheme.fmt(s.initialBatteryKwh, 0),
                UiTheme.fmtInt(s.graph.getNodeCount()), UiTheme.fmtInt(s.graph.getEdgeCount())));

        // ---- Rota
        boolean same = Math.abs(d.getTotalEnergyKwh() - a.getTotalEnergyKwh()) < 1e-6
                && Math.abs(d.getTotalEnergyKwh() - b.getTotalEnergyKwh()) < 1e-6;
        double saving = d.getExpandedNodes() > 0 ? 100.0 * (1 - a.getExpandedNodes() / (double) d.getExpandedNodes()) : 0;
        String aStarText = saving > 0.5
                ? "A*, hedef yönünü tahmin ettiği için Dijkstra'dan <b>%" + UiTheme.fmt(saving, 0) + " daha az düğüm</b> taradı"
                : "Bu sorguda A* ile Dijkstra neredeyse aynı sayıda düğüm taradı (hedef grafın uzak ucunda)";
        if (same) {
            routeBanner.show("<b>Üç algoritma da aynı optimal rotayı buldu (" + UiTheme.fmt(a.getTotalEnergyKwh(), 2)
                    + " kWh).</b> " + aStarText + "; Bellman-Ford tabloyu " + s.bellmanFordPasses
                    + " turda sabitledi.", UiTheme.SUCCESS_SOFT, UiTheme.SUCCESS);
        } else {
            routeBanner.show("<b>Dikkat:</b> algoritmalar farklı enerji buldu — veri kontrol edilmeli.", UiTheme.DANGER_SOFT, UiTheme.DANGER);
        }
        dCard.set(UiTheme.fmt(d.getTotalEnergyKwh(), 1), "kWh",
                UiTheme.fmtInt(d.getExpandedNodes()) + " düğüm tarandı", true);
        aCard.set(UiTheme.fmt(a.getTotalEnergyKwh(), 1), "kWh",
                UiTheme.fmtInt(a.getExpandedNodes()) + " düğüm tarandı", true);
        bCard.set(UiTheme.fmt(b.getTotalEnergyKwh(), 1), "kWh",
                s.bellmanFordPasses + " tur × " + UiTheme.fmtInt(s.graph.getNodeCount()) + " düğüm", true);

        String[] names = {"Dijkstra", "A*", "Bellman-Ford"};
        Color[] colors = {UiTheme.C_DIJKSTRA, UiTheme.C_ASTAR, UiTheme.C_BELLMAN};
        mNodes.setData("Taranan düğüm", "az = daha verimli", names, colors,
                new double[]{d.getExpandedNodes(), a.getExpandedNodes(), b.getExpandedNodes()},
                new String[]{UiTheme.fmtInt(d.getExpandedNodes()), UiTheme.fmtInt(a.getExpandedNodes()), UiTheme.fmtInt(b.getExpandedNodes())}, true);
        mRelax.setData("Kenar gevşetme (relaxation)", "yapılan karşılaştırma sayısı", names, colors,
                new double[]{d.getRelaxedEdges(), a.getRelaxedEdges(), b.getRelaxedEdges()},
                new String[]{UiTheme.fmtInt(d.getRelaxedEdges()), UiTheme.fmtInt(a.getRelaxedEdges()), UiTheme.fmtInt(b.getRelaxedEdges())}, true);
        mTime.setData("Çalışma süresi", "tek çalıştırma; kesin ölçüm için Sonuçlar sekmesi", names, colors,
                new double[]{d.getExecutionTimeMs(), a.getExecutionTimeMs(), b.getExecutionTimeMs()},
                new String[]{UiTheme.fmtMs(d.getExecutionTimeMs()), UiTheme.fmtMs(a.getExecutionTimeMs()), UiTheme.fmtMs(b.getExecutionTimeMs())}, true);
        mMem.setData("Ayrılan bellek", "heap", names, colors,
                new double[]{d.getMemoryUsedKb(), a.getMemoryUsedKb(), b.getMemoryUsedKb()},
                new String[]{UiTheme.fmtKb(d.getMemoryUsedKb()), UiTheme.fmtKb(a.getMemoryUsedKb()), UiTheme.fmtKb(b.getMemoryUsedKb())}, true);

        // ---- Şarj
        ChargingPlanResult g = s.greedy;
        ChargingPlanResult p = s.dp;
        if (p == null || !p.isFeasible()) {
            chargeBanner.show("<b>Bu batarya ile rota tamamlanamıyor.</b> İki şarj noktası arasındaki yol, batarya kapasitesinden uzun. "
                    + "Kapasiteyi artırmayı deneyin.", UiTheme.WARNING_SOFT, UiTheme.WARNING);
            gCard.set("–", "", "geçersiz", false);
            pCard.set("–", "", "geçersiz", false);
            battery.setData(List.of(), s.maxBatteryKwh, List.of(), List.of(), List.of());
            mCost.setData("Toplam şarj ücreti", "", new String[0], new Color[0], new double[0], new String[0], true);
            mCTime.setData("Çalışma süresi", "", new String[0], new Color[0], new double[0], new String[0], true);
            mCMem.setData("Ayrılan bellek", "", new String[0], new Color[0], new double[0], new String[0], true);
            return;
        }
        double saved = g.getTotalCostTl() - p.getTotalCostTl();
        double dev = g.calculateDeviationPercent(p.getTotalCostTl());
        if (saved > 0.005) {
            chargeBanner.show("<b>Dinamik Programlama planı " + UiTheme.fmt(saved, 2) + " TL daha ucuz</b> (Greedy %"
                    + UiTheme.fmt(dev, 1) + " pahalı). Greedy yalnızca bir sonraki istasyona baktığı için ilerideki "
                    + "ucuz istasyonları kaçırıyor; DP tüm rotayı birlikte değerlendiriyor.", UiTheme.SUCCESS_SOFT, UiTheme.SUCCESS);
        } else {
            chargeBanner.show("<b>Bu rotada Greedy de optimal sonucu buldu.</b> Fiyatlar rota boyunca düzenli olduğunda "
                    + "yerel karar küresel optimuma denk gelebilir — ama bu garanti değildir.", UiTheme.PRIMARY_SOFT, UiTheme.PRIMARY);
        }
        gCard.set(UiTheme.fmt(g.getTotalCostTl(), 2), "TL", planDetail(g), true);
        pCard.set(UiTheme.fmt(p.getTotalCostTl(), 2), "TL", planDetail(p), true);
        gCard.setOptimal(saved <= 0.005);
        pCard.setOptimal(true);

        String[] cn = {"Greedy", "Dinamik Prog."};
        Color[] cc = {UiTheme.C_GREEDY, UiTheme.C_DP};
        mCost.setData("Toplam şarj ücreti", "az = daha ekonomik", cn, cc,
                new double[]{g.getTotalCostTl(), p.getTotalCostTl()},
                new String[]{UiTheme.fmt(g.getTotalCostTl(), 2) + " TL", UiTheme.fmt(p.getTotalCostTl(), 2) + " TL"}, true);
        mCTime.setData("Çalışma süresi", "Greedy O(K), DP O(K·B)", cn, cc,
                new double[]{g.getExecutionTimeMs(), p.getExecutionTimeMs()},
                new String[]{UiTheme.fmtMs(g.getExecutionTimeMs()), UiTheme.fmtMs(p.getExecutionTimeMs())}, true);
        mCMem.setData("Ayrılan bellek", "DP tablosu K×B hücre", cn, cc,
                new double[]{g.getMemoryUsedKb(), p.getMemoryUsedKb()},
                new String[]{UiTheme.fmtKb(g.getMemoryUsedKb()), UiTheme.fmtKb(p.getMemoryUsedKb())}, true);

        List<String> stopNames = new ArrayList<>();
        for (StationNode n : a.getPath()) {
            stopNames.add(n.getName());
        }
        battery.setData(stopNames, s.maxBatteryKwh, List.of(g, p), List.of("Greedy", "Dinamik Programlama"),
                List.of(UiTheme.C_GREEDY, UiTheme.C_DP));
    }

    private static String planDetail(ChargingPlanResult plan) {
        int stops = 0;
        for (ChargingPlanResult.ChargingStop st : plan.getStops()) {
            if (st.getChargedKwh() > 0) {
                stops++;
            }
        }
        return stops + " şarj durağı · " + UiTheme.fmt(plan.getTotalChargedKwh(), 0) + " kWh alındı · varışta "
                + UiTheme.fmt(plan.getFinalBatteryKwh(), 0) + " kWh";
    }

    // =========================================================================== AlgoCard

    /** Bir algoritmanın kimlik kartı: renk şeridi, ad, yaklaşım, Big-O ve sonuç. */
    static class AlgoCard extends UiTheme.CardPanel {
        private final AlgorithmCatalog.Info info;
        private final JLabel value = UiTheme.label("–", UiTheme.FONT_KPI, UiTheme.TEXT);
        private final JLabel unit = UiTheme.label("", UiTheme.FONT_BODY_BOLD, UiTheme.TEXT_2);
        private final JLabel detail = UiTheme.label(" ", UiTheme.FONT_SMALL, UiTheme.TEXT_2);
        private final JLabel optimal = new JLabel();
        private boolean isOptimal = true;
        private boolean valid = true;

        AlgoCard(AlgorithmCatalog.Info info) {
            super(12, UiTheme.BG_CARD, UiTheme.BORDER);
            this.info = info;
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(new EmptyBorder(16, 16, 12, 14));

            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            top.setAlignmentX(LEFT_ALIGNMENT);
            JLabel name = UiTheme.label(info.name, UiTheme.FONT_H2, UiTheme.TEXT);
            top.add(name, BorderLayout.WEST);
            optimal.setFont(UiTheme.FONT_SMALL_BOLD);
            top.add(optimal, BorderLayout.EAST);

            JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            chips.setOpaque(false);
            chips.setAlignmentX(LEFT_ALIGNMENT);
            chips.add(new UiTheme.Chip(info.approach, UiTheme.mix(info.color, Color.BLACK, 0.25), UiTheme.mix(info.color, Color.WHITE, 0.88)));
            chips.add(Box.createHorizontalStrut(6));
            chips.add(new UiTheme.Chip("Zaman " + info.time, UiTheme.TEXT_2, UiTheme.BG_MUTED));
            chips.add(Box.createHorizontalStrut(6));
            chips.add(new UiTheme.Chip("Bellek " + info.memory, UiTheme.TEXT_2, UiTheme.BG_MUTED));

            JPanel valueRow = new JPanel();
            valueRow.setOpaque(false);
            valueRow.setLayout(new BoxLayout(valueRow, BoxLayout.X_AXIS));
            valueRow.setAlignmentX(LEFT_ALIGNMENT);
            unit.setBorder(new EmptyBorder(7, 5, 0, 0));
            valueRow.add(value);
            valueRow.add(unit);

            add(top);
            add(Box.createVerticalStrut(8));
            add(chips);
            add(Box.createVerticalStrut(10));
            add(valueRow);
            add(Box.createVerticalStrut(2));
            add(detail);
            updateOptimalLabel();
        }

        void set(String v, String u, String d, boolean ok) {
            value.setText(v);
            unit.setText(u);
            detail.setText(d);
            valid = ok;
            updateOptimalLabel();
        }

        void setOptimal(boolean opt) {
            isOptimal = opt;
            updateOptimalLabel();
        }

        private void updateOptimalLabel() {
            if (!valid) {
                optimal.setText("");
            } else if (isOptimal) {
                optimal.setText("OPTİMAL");
                optimal.setForeground(UiTheme.SUCCESS);
            } else {
                optimal.setText("YAKLAŞIK");
                optimal.setForeground(UiTheme.WARNING);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = UiTheme.hq(g);
            g2.clip(new java.awt.geom.RoundRectangle2D.Double(0, 0, getWidth() - 1, getHeight() - 1, 12, 12));
            g2.setColor(info.color);
            g2.fillRect(0, 0, getWidth(), 5);
            g2.dispose();
        }
    }
}
