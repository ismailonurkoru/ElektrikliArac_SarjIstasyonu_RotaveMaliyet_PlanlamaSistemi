import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Doğruluk (correctness) test paketi. Harici kütüphane (JUnit) gerektirmez:
 *   - Komut satırından:  java AlgorithmTests
 *   - Arayüzden       :  "Sonuçlar" sekmesindeki "Doğruluk testlerini çalıştır" butonu
 *
 * Test edilenler:
 *   T1  MinHeap her zaman en küçük anahtarı verir (heap sort sonucu sıralı mı?)
 *   T2  Elle hesaplanmış küçük grafta üç rota algoritması beklenen yolu/enerjiyi bulur
 *   T3  Rastgele graflarda Dijkstra = A* = Bellman-Ford (optimal enerji eşitliği)
 *   T4  Gerçek Türkiye ağında TÜM şehir çiftleri için Dijkstra = A* = Bellman-Ford
 *   T5  Elle hesaplanmış şarj örneği: DP optimal maliyeti bulur, Greedy daha pahalı kalır
 *   T6  Rastgele küçük rotalarda DP maliyeti = Backtracking (kaba kuvvet) maliyeti  -> DP optimaldir
 *   T7  Üretilen tüm planlar geçerlidir (batarya < 0 veya > kapasite olmaz, şarjsız durakta şarj yok)
 *   T8  Menzil yetersizse tüm algoritmalar "geçersiz" döner
 */
public final class AlgorithmTests {

    public static final class TestCase {
        public final String id;
        public final String name;
        public final boolean passed;
        public final String detail;

        TestCase(String id, String name, boolean passed, String detail) {
            this.id = id;
            this.name = name;
            this.passed = passed;
            this.detail = detail;
        }
    }

    private static final double EPS = 1e-6;

    private AlgorithmTests() {
    }

    public static void main(String[] args) {
        Locale.setDefault(Locale.US);
        List<TestCase> results = runAll();
        int ok = 0;
        System.out.println("=== EV Rota & Şarj Planlayıcı — Doğruluk Testleri ===");
        for (TestCase t : results) {
            System.out.printf("[%s] %-4s %-62s %s%n", t.passed ? "GEÇTİ" : "KALDI", t.id, t.name, t.detail);
            if (t.passed) {
                ok++;
            }
        }
        System.out.printf("Sonuç: %d / %d test geçti.%n", ok, results.size());
        if (ok != results.size()) {
            System.exit(1);
        }
    }

    public static List<TestCase> runAll() {
        List<TestCase> list = new ArrayList<>();
        list.add(safe("T1", "MinHeap sıralama doğruluğu", AlgorithmTests::testMinHeap));
        list.add(safe("T2", "Elle hesaplanmış grafta beklenen en kısa yol", AlgorithmTests::testHandGraph));
        list.add(safe("T3", "Rastgele graflarda Dijkstra = A* = Bellman-Ford", AlgorithmTests::testRandomGraphs));
        list.add(safe("T4", "Türkiye ağı: tüm şehir çiftlerinde 3 algoritma eşit", AlgorithmTests::testTurkeyAllPairs));
        list.add(safe("T5", "Elle hesaplanmış şarj örneği (DP optimal, Greedy değil)", AlgorithmTests::testHandCharging));
        list.add(safe("T6", "Rastgele rotalarda DP = Backtracking (optimallik kanıtı)", AlgorithmTests::testDpVsBacktracking));
        list.add(safe("T7", "Tüm şarj planları fiziksel olarak geçerli", AlgorithmTests::testPlanValidity));
        list.add(safe("T8", "Menzil yetersizliği doğru tespit ediliyor", AlgorithmTests::testInfeasible));
        return list;
    }

    private interface Check {
        String run() throws Exception; // Başarılıysa açıklama döndürür, değilse AssertionError fırlatır
    }

    private static TestCase safe(String id, String name, Check c) {
        try {
            return new TestCase(id, name, true, c.run());
        } catch (Throwable ex) {
            return new TestCase(id, name, false, ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }

    // ---------------------------------------------------------------- T1
    private static String testMinHeap() {
        Random rnd = new Random(7);
        int trials = 50;
        for (int t = 0; t < trials; t++) {
            int n = 1 + rnd.nextInt(2000);
            double[] keys = new double[n];
            MinHeap h = new MinHeap(4);
            for (int i = 0; i < n; i++) {
                keys[i] = rnd.nextDouble() * 1000;
                h.push(i, keys[i]);
            }
            double[] sorted = keys.clone();
            Arrays.sort(sorted);
            for (int i = 0; i < n; i++) {
                double k = h.peekKey();
                int id = h.popMin();
                check(Math.abs(k - sorted[i]) < 1e-12 && keys[id] == k, "Heap sırası bozuk (deneme " + t + ")");
            }
            check(h.isEmpty(), "Heap boşalmadı");
        }
        return trials + " rastgele dizi doğru sıralandı";
    }

    // ---------------------------------------------------------------- T2
    private static String testHandGraph() {
        // 0 --(2)--> 1 --(3)--> 3 ; 0 --(5)--> 2 --(1)--> 3 ; 1 --(1)--> 2 ; 3 --(3)--> 4
        // En kısa 0->4: 0-1-2-3-4 = 2+1+1+3 = 7 kWh
        Graph g = new Graph();
        double[][] pos = {{0, 0}, {10, 5}, {20, 0}, {30, 0}, {45, 0}};
        for (int i = 0; i < pos.length; i++) {
            g.addNode(new StationNode(i, "N" + i, pos[i][0], pos[i][1], 8.0, true));
        }
        int[][] e = {{0, 1}, {1, 3}, {0, 2}, {2, 3}, {1, 2}, {3, 4}};
        double[] w = {2, 3, 5, 1, 1, 3};
        for (int i = 0; i < e.length; i++) {
            g.addEdge(new RoadEdge(e[i][0], e[i][1], 10, w[i]));
        }
        int[] expected = {0, 1, 2, 3, 4};
        for (RouteResult r : allRoutes(g, 0, 4)) {
            check(r.isFound(), r.getAlgorithmName() + " yol bulamadı");
            check(Math.abs(r.getTotalEnergyKwh() - 7.0) < EPS,
                    r.getAlgorithmName() + " enerji " + r.getTotalEnergyKwh() + " (beklenen 7)");
            int[] got = r.getPath().stream().mapToInt(StationNode::getId).toArray();
            check(Arrays.equals(got, expected), r.getAlgorithmName() + " yolu " + Arrays.toString(got));
        }
        return "0→1→2→3→4, 7.0 kWh (3 algoritma)";
    }

    // ---------------------------------------------------------------- T3
    private static String testRandomGraphs() {
        Random rnd = new Random(2026);
        int[] sizes = {30, 100, 500, 2000};
        int queries = 0;
        for (int size : sizes) {
            for (int seed = 0; seed < 5; seed++) {
                Graph g = GraphGenerator.generateConnectedGraph(size, 1000L * size + seed);
                List<StationNode> nodes = new ArrayList<>(g.getAllNodes());
                for (int q = 0; q < 6; q++) {
                    int s = nodes.get(rnd.nextInt(nodes.size())).getId();
                    int t = nodes.get(rnd.nextInt(nodes.size())).getId();
                    List<RouteResult> rs = allRoutes(g, s, t);
                    double ref = rs.get(0).getTotalEnergyKwh();
                    for (RouteResult r : rs) {
                        check(r.isFound(), "Bağlantılı grafta yol bulunamadı");
                        check(Math.abs(r.getTotalEnergyKwh() - ref) < 1e-6,
                                String.format("n=%d %s=%.4f, Dijkstra=%.4f", size, r.getAlgorithmName(),
                                        r.getTotalEnergyKwh(), ref));
                        check(Math.abs(sumEnergy(r) - r.getTotalEnergyKwh()) < 1e-6, "Yol enerjisi toplamı tutarsız");
                    }
                    queries++;
                }
            }
        }
        return queries + " rastgele sorguda enerjiler birebir aynı";
    }

    // ---------------------------------------------------------------- T4
    private static String testTurkeyAllPairs() {
        Graph g = TurkeyMapData.createTurkeyNetwork().getGraph();
        int pairs = 0;
        for (StationNode a : g.getAllNodes()) {
            for (StationNode b : g.getAllNodes()) {
                if (a.getId() == b.getId()) {
                    continue;
                }
                List<RouteResult> rs = allRoutes(g, a.getId(), b.getId());
                double ref = rs.get(0).getTotalEnergyKwh();
                for (RouteResult r : rs) {
                    check(r.isFound(), a.getName() + " → " + b.getName() + " yol yok");
                    check(Math.abs(r.getTotalEnergyKwh() - ref) < 1e-6,
                            a.getName() + " → " + b.getName() + ": " + r.getAlgorithmName());
                }
                pairs++;
            }
        }
        return pairs + " şehir çifti kontrol edildi";
    }

    // ---------------------------------------------------------------- T5
    private static String testHandCharging() {
        // Durak:   A(10 TL) --8kWh--> B(20 TL) --8kWh--> C(5 TL) --8kWh--> D(varış)
        // Batarya 20 kWh, başlangıç 0.
        // Optimal (DP): A'da 16 al (A->C), C'de 8 al -> 16*10 + 8*5 = 200 TL
        // Greedy: A, B'den ucuz -> min(20, kalan 24) = 20 al (200 TL); C'de 0 al... ama C ucuzdu
        //         -> A'da 20 kWh: C'ye 4 kWh ile varır, C'de 4 al (20 TL) => 220 TL
        RouteResult route = makeRoute(new double[]{10, 20, 5, 9}, new boolean[]{true, true, true, true},
                new double[]{8, 8, 8});
        ChargingPlanResult dp = new DPChargingOptimizer().optimizeCharging(route, 20, 0);
        ChargingPlanResult gr = new GreedyChargingPlanner().planCharging(route, 20, 0);
        ChargingPlanResult bt = new BacktrackingChargingPlanner().planCharging(route, 20, 0);
        check(dp.isFeasible() && Math.abs(dp.getTotalCostTl() - 200.0) < EPS, "DP maliyeti " + dp.getTotalCostTl());
        check(Math.abs(bt.getTotalCostTl() - 200.0) < EPS, "Backtracking maliyeti " + bt.getTotalCostTl());
        check(gr.isFeasible() && Math.abs(gr.getTotalCostTl() - 220.0) < EPS, "Greedy maliyeti " + gr.getTotalCostTl());
        return "DP = 200 TL (optimal), Greedy = 220 TL (+%10)";
    }

    // ---------------------------------------------------------------- T6
    private static String testDpVsBacktracking() {
        Random rnd = new Random(42);
        int cases = 0;
        int greedyWorse = 0;
        for (int t = 0; t < 400; t++) {
            int n = 3 + rnd.nextInt(5);           // 3..7 durak
            int cap = 8 + rnd.nextInt(10);        // 8..17 kWh
            double[] prices = new double[n];
            boolean[] ch = new boolean[n];
            double[] energy = new double[n - 1];
            for (int i = 0; i < n; i++) {
                prices[i] = 5 + rnd.nextInt(10) + rnd.nextInt(100) / 100.0;
                ch[i] = rnd.nextDouble() < 0.8;
            }
            for (int i = 0; i < n - 1; i++) {
                energy[i] = 1 + rnd.nextInt(cap / 2 + 2) + rnd.nextInt(100) / 100.0 * 0.9;
            }
            int init = rnd.nextInt(cap + 1);
            RouteResult route = makeRoute(prices, ch, energy);
            ChargingPlanResult dp = new DPChargingOptimizer().optimizeCharging(route, cap, init);
            ChargingPlanResult bt = new BacktrackingChargingPlanner().planCharging(route, cap, init);
            ChargingPlanResult gr = new GreedyChargingPlanner().planCharging(route, cap, init);
            check(dp.isFeasible() == bt.isFeasible(), "Fizibilite farklı (durum " + t + ")");
            if (dp.isFeasible()) {
                check(Math.abs(dp.getTotalCostTl() - bt.getTotalCostTl()) < 1e-6,
                        String.format("Durum %d: DP=%.2f, Backtracking=%.2f", t, dp.getTotalCostTl(), bt.getTotalCostTl()));
                if (gr.isFeasible()) {
                    check(gr.getTotalCostTl() >= dp.getTotalCostTl() - 1e-6, "Greedy DP'den ucuz çıktı (imkânsız)");
                    if (gr.getTotalCostTl() > dp.getTotalCostTl() + 1e-6) {
                        greedyWorse++;
                    }
                }
                cases++;
            }
        }
        return cases + " geçerli durumda eşit; Greedy " + greedyWorse + " durumda daha pahalı";
    }

    // ---------------------------------------------------------------- T7
    private static String testPlanValidity() {
        int plans = 0;
        int[] sizes = {100, 1000, 5000};
        for (int size : sizes) {
            Graph g = GraphGenerator.generateConnectedGraph(size, 77L + size);
            RouteResult route = new AStarRouter().findMinimumEnergyRoute(g, 0, size - 1);
            for (double cap : new double[]{40, 60, 100}) {
                for (ChargingPlanResult p : new ChargingPlanResult[]{
                        new GreedyChargingPlanner().planCharging(route, cap, 25),
                        new DPChargingOptimizer().optimizeCharging(route, cap, 25)}) {
                    if (!p.isFeasible()) {
                        continue;
                    }
                    validate(route, p, cap, 25);
                    plans++;
                }
            }
        }
        return plans + " plan simüle edildi, ihlal yok";
    }

    // ---------------------------------------------------------------- T8
    private static String testInfeasible() {
        RouteResult route = makeRoute(new double[]{8, 8, 8}, new boolean[]{true, true, true}, new double[]{10, 30});
        ChargingPlanResult dp = new DPChargingOptimizer().optimizeCharging(route, 25, 25);
        ChargingPlanResult gr = new GreedyChargingPlanner().planCharging(route, 25, 25);
        ChargingPlanResult bt = new BacktrackingChargingPlanner().planCharging(route, 25, 25);
        check(!dp.isFeasible() && !gr.isFeasible() && !bt.isFeasible(), "30 kWh segment 25 kWh bataryayla geçilemez");
        return "30 kWh'lik yol, 25 kWh batarya → hepsi 'geçersiz'";
    }

    // ---------------------------------------------------------------- yardımcılar
    private static List<RouteResult> allRoutes(Graph g, int s, int t) {
        return List.of(
                new DijkstraRouter().findMinimumEnergyRoute(g, s, t),
                new AStarRouter().findMinimumEnergyRoute(g, s, t),
                new BellmanFordRouter().findMinimumEnergyRoute(g, s, t));
    }

    private static double sumEnergy(RouteResult r) {
        double s = 0;
        for (RoadEdge e : r.getEdges()) {
            s += e.getEnergyCostKwh();
        }
        return s;
    }

    /** Fiyat/şarj ünitesi/segment enerjileri verilen düz bir rota oluşturur (şarj algoritmalarını test etmek için). */
    static RouteResult makeRoute(double[] prices, boolean[] hasCharger, double[] segEnergy) {
        List<StationNode> path = new ArrayList<>();
        List<RoadEdge> edges = new ArrayList<>();
        for (int i = 0; i < prices.length; i++) {
            path.add(new StationNode(i, "S" + i, i * 10.0, 0, prices[i], hasCharger[i]));
        }
        double total = 0;
        for (int i = 0; i < segEnergy.length; i++) {
            edges.add(new RoadEdge(i, i + 1, 10, segEnergy[i]));
            total += segEnergy[i];
        }
        return new RouteResult("Test", true, path, edges, 10.0 * segEnergy.length, total, 0, 0, 0, 0);
    }

    /** Planı adım adım simüle eder; herhangi bir fiziksel kural ihlalinde AssertionError fırlatır. */
    static void validate(RouteResult route, ChargingPlanResult plan, double cap, double init) {
        int maxCap = (int) Math.floor(cap);
        int battery = Math.min(maxCap, (int) Math.floor(init));
        List<ChargingPlanResult.ChargingStop> stops = plan.getStops();
        check(stops.size() == route.getPath().size(), "Durak sayısı rota ile uyuşmuyor");
        double cost = 0;
        for (int i = 0; i < stops.size(); i++) {
            ChargingPlanResult.ChargingStop s = stops.get(i);
            check(Math.abs(s.getArrivalBatteryKwh() - battery) < EPS, "Varış bataryası tutarsız (durak " + i + ")");
            check(s.getChargedKwh() >= 0, "Negatif şarj");
            check(s.getChargedKwh() == 0 || s.hasCharger(), "Şarj ünitesi olmayan durakta şarj alındı");
            battery += (int) s.getChargedKwh();
            check(battery <= maxCap, "Kapasite aşıldı");
            cost += s.getStopCostTl();
            if (i < stops.size() - 1) {
                battery -= (int) Math.ceil(route.getEdges().get(i).getEnergyCostKwh() - 1e-9);
                check(battery >= 0, "Batarya yolda bitti (segment " + i + ")");
            }
        }
        check(Math.abs(cost - plan.getTotalCostTl()) < 1e-6, "Toplam maliyet durak maliyetleri toplamına eşit değil");
    }
}
