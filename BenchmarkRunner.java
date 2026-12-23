import java.io.BufferedWriter;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Deneysel performans analizi. Dört deney yürütür ve sonuçları CSV dosyalarına yazar:
 *
 *  DENEY 1 — Ölçeklenebilirlik (rota):    100, 1.000, 5.000, 10.000, 50.000 düğüm
 *            Dijkstra vs A* vs Bellman-Ford: süre, bellek, taranan düğüm, gevşetme, bulunan enerji
 *            -> benchmark_results.csv
 *  DENEY 2 — Çözüm kalitesi (şarj):       aynı graflarda Greedy vs DP maliyeti, sapma, süre, bellek
 *            + her ölçekte 10 rastgele sorgu üzerinden ortalama sapma ve "Greedy optimal" oranı
 *            -> benchmark_results.csv (aynı dosyadaki sütunlar)
 *  DENEY 3 — Üstel vs polinom:            durak sayısı arttıkça Backtracking (O(B^K)) vs DP (O(K·B))
 *            -> benchmark_exponential.csv
 *  DENEY 4 — Batarya kapasitesinin etkisi: B = 40..300 kWh için DP süresi/belleği (O(K·B) doğrusal mı?)
 *            -> benchmark_battery.csv
 *
 * Deney koşulları (JVM, işletim sistemi, çekirdek sayısı, tohum değerleri, tekrar sayıları)
 * benchmark_conditions.txt dosyasına yazılır.
 *
 * Ölçüm yöntemi:
 *  - Süre  : System.nanoTime(); JIT ısınmasından sonra her ölçüm R kez tekrarlanır, MEDYAN alınır.
 *  - Bellek: MemoryMeter (iş parçacığının algoritma süresince ayırdığı heap baytı).
 */
public class BenchmarkRunner {

    public static final int[] NODE_SIZES = {100, 1_000, 5_000, 10_000, 50_000};
    public static final double MAX_BATTERY_KWH = 60.0;
    public static final double INITIAL_BATTERY_KWH = 25.0;
    public static final long GRAPH_SEED_BASE = 42L;
    public static final int QUALITY_QUERIES = 10;

    public static final String OUTPUT_CSV = "benchmark_results.csv";
    public static final String EXPONENTIAL_CSV = "benchmark_exponential.csv";
    public static final String BATTERY_CSV = "benchmark_battery.csv";
    public static final String CONDITIONS_TXT = "benchmark_conditions.txt";

    public static final String MAIN_HEADER = "NodeCount,EdgeCount,RouteStops,"
            + "DijkstraEnergyKwh,AStarEnergyKwh,BellmanFordEnergyKwh,"
            + "DijkstraExpandedNodes,AStarExpandedNodes,BellmanFordScannedNodes,"
            + "DijkstraRelaxations,AStarRelaxations,BellmanFordRelaxations,BellmanFordPasses,"
            + "DijkstraTimeMs,AStarTimeMs,BellmanFordTimeMs,"
            + "DijkstraMemKb,AStarMemKb,BellmanFordMemKb,"
            + "GreedyCostTl,DpCostTl,GreedyDeviationPercent,"
            + "GreedyTimeMs,DpTimeMs,GreedyMemKb,DpMemKb,"
            + "AvgDeviationPercent,MaxDeviationPercent,GreedyOptimalRatePercent,AvgAStarNodeSavingPercent";

    private final Consumer<String> log;

    public BenchmarkRunner() {
        this(System.out::println);
    }

    public BenchmarkRunner(Consumer<String> log) {
        this.log = log;
    }

    public static void main(String[] args) {
        Locale.setDefault(Locale.US);
        new BenchmarkRunner().runFullBenchmark();
    }

    // ===================================================================== kayıt sınıfları

    public static class BenchmarkRecord {
        public int nodeCount, edgeCount, routeStops;
        public double dijkstraEnergy, aStarEnergy, bfEnergy;
        public long dijkstraExpanded, aStarExpanded, bfScanned;
        public long dijkstraRelax, aStarRelax, bfRelax;
        public int bfPasses;
        public double dijkstraMs, aStarMs, bfMs;
        public double dijkstraKb, aStarKb, bfKb;
        public double greedyCost, dpCost, deviationPct;
        public double greedyMs, dpMs, greedyKb, dpKb;
        public double avgDeviationPct, maxDeviationPct, greedyOptimalRatePct, avgAStarSavingPct;

        public String toCsv() {
            return String.format(Locale.US,
                    "%d,%d,%d,%.4f,%.4f,%.4f,%d,%d,%d,%d,%d,%d,%d,%.4f,%.4f,%.4f,%.2f,%.2f,%.2f,"
                            + "%.2f,%.2f,%.2f,%.4f,%.4f,%.2f,%.2f,%.2f,%.2f,%.1f,%.1f",
                    nodeCount, edgeCount, routeStops, dijkstraEnergy, aStarEnergy, bfEnergy,
                    dijkstraExpanded, aStarExpanded, bfScanned, dijkstraRelax, aStarRelax, bfRelax, bfPasses,
                    dijkstraMs, aStarMs, bfMs, dijkstraKb, aStarKb, bfKb,
                    greedyCost, dpCost, deviationPct, greedyMs, dpMs, greedyKb, dpKb,
                    avgDeviationPct, maxDeviationPct, greedyOptimalRatePct, avgAStarSavingPct);
        }

        public static BenchmarkRecord fromCsv(String[] p) {
            BenchmarkRecord r = new BenchmarkRecord();
            int i = 0;
            r.nodeCount = Integer.parseInt(p[i++].trim());
            r.edgeCount = Integer.parseInt(p[i++].trim());
            r.routeStops = Integer.parseInt(p[i++].trim());
            r.dijkstraEnergy = d(p[i++]);
            r.aStarEnergy = d(p[i++]);
            r.bfEnergy = d(p[i++]);
            r.dijkstraExpanded = Long.parseLong(p[i++].trim());
            r.aStarExpanded = Long.parseLong(p[i++].trim());
            r.bfScanned = Long.parseLong(p[i++].trim());
            r.dijkstraRelax = Long.parseLong(p[i++].trim());
            r.aStarRelax = Long.parseLong(p[i++].trim());
            r.bfRelax = Long.parseLong(p[i++].trim());
            r.bfPasses = Integer.parseInt(p[i++].trim());
            r.dijkstraMs = d(p[i++]);
            r.aStarMs = d(p[i++]);
            r.bfMs = d(p[i++]);
            r.dijkstraKb = d(p[i++]);
            r.aStarKb = d(p[i++]);
            r.bfKb = d(p[i++]);
            r.greedyCost = d(p[i++]);
            r.dpCost = d(p[i++]);
            r.deviationPct = d(p[i++]);
            r.greedyMs = d(p[i++]);
            r.dpMs = d(p[i++]);
            r.greedyKb = d(p[i++]);
            r.dpKb = d(p[i++]);
            r.avgDeviationPct = d(p[i++]);
            r.maxDeviationPct = d(p[i++]);
            r.greedyOptimalRatePct = d(p[i++]);
            r.avgAStarSavingPct = p.length > i ? d(p[i]) : 0;
            return r;
        }

        private static double d(String s) {
            return Double.parseDouble(s.trim());
        }
    }

    public static class ExponentialRecord {
        public int stops;
        public double dpMs, btMs;
        public long btNodes;
        public boolean btTimedOut;
        public double dpCost, btCost;

        public String toCsv() {
            return String.format(Locale.US, "%d,%.4f,%.4f,%d,%b,%.2f,%.2f",
                    stops, dpMs, btMs, btNodes, btTimedOut, dpCost, btCost);
        }

        public static ExponentialRecord fromCsv(String[] p) {
            ExponentialRecord r = new ExponentialRecord();
            r.stops = Integer.parseInt(p[0].trim());
            r.dpMs = Double.parseDouble(p[1].trim());
            r.btMs = Double.parseDouble(p[2].trim());
            r.btNodes = Long.parseLong(p[3].trim());
            r.btTimedOut = Boolean.parseBoolean(p[4].trim());
            r.dpCost = Double.parseDouble(p[5].trim());
            r.btCost = Double.parseDouble(p[6].trim());
            return r;
        }
    }

    public static class BatteryRecord {
        public int capacityKwh;
        public int routeStops;
        public double dpMs, dpKb, greedyMs, dpCost, greedyCost;

        public String toCsv() {
            return String.format(Locale.US, "%d,%d,%.4f,%.2f,%.4f,%.2f,%.2f",
                    capacityKwh, routeStops, dpMs, dpKb, greedyMs, dpCost, greedyCost);
        }

        public static BatteryRecord fromCsv(String[] p) {
            BatteryRecord r = new BatteryRecord();
            r.capacityKwh = Integer.parseInt(p[0].trim());
            r.routeStops = Integer.parseInt(p[1].trim());
            r.dpMs = Double.parseDouble(p[2].trim());
            r.dpKb = Double.parseDouble(p[3].trim());
            r.greedyMs = Double.parseDouble(p[4].trim());
            r.dpCost = Double.parseDouble(p[5].trim());
            r.greedyCost = Double.parseDouble(p[6].trim());
            return r;
        }
    }

    // ===================================================================== ana akış

    public void runFullBenchmark() {
        long t0 = System.currentTimeMillis();
        log.accept("================================================================");
        log.accept(" DENEYSEL PERFORMANS ANALİZİ BAŞLIYOR");
        log.accept("================================================================");
        log.accept("[0/4] JVM JIT ısınması (warm-up) yapılıyor...");
        performJvmWarmup();

        List<BenchmarkRecord> main = runScalabilityAndQuality();
        List<ExponentialRecord> exp = runExponentialExperiment();
        List<BatteryRecord> bat = runBatteryExperiment();

        try {
            writeCsv(OUTPUT_CSV, MAIN_HEADER, main.stream().map(BenchmarkRecord::toCsv).toList());
            writeCsv(EXPONENTIAL_CSV, "RouteStops,DpTimeMs,BacktrackingTimeMs,BacktrackingNodes,BacktrackingTimedOut,DpCostTl,BacktrackingCostTl",
                    exp.stream().map(ExponentialRecord::toCsv).toList());
            writeCsv(BATTERY_CSV, "BatteryCapacityKwh,RouteStops,DpTimeMs,DpMemKb,GreedyTimeMs,DpCostTl,GreedyCostTl",
                    bat.stream().map(BatteryRecord::toCsv).toList());
            writeConditions((System.currentTimeMillis() - t0) / 1000.0);
            log.accept("Sonuçlar yazıldı: " + OUTPUT_CSV + ", " + EXPONENTIAL_CSV + ", " + BATTERY_CSV + ", " + CONDITIONS_TXT);
        } catch (IOException e) {
            log.accept("CSV yazma hatası: " + e.getMessage());
        }
        printConsoleTables(main);
    }

    /** DENEY 1 + DENEY 2 */
    public List<BenchmarkRecord> runScalabilityAndQuality() {
        DijkstraRouter dijkstra = new DijkstraRouter();
        AStarRouter aStar = new AStarRouter();
        BellmanFordRouter bf = new BellmanFordRouter();
        GreedyChargingPlanner greedy = new GreedyChargingPlanner();
        DPChargingOptimizer dp = new DPChargingOptimizer();

        List<BenchmarkRecord> records = new ArrayList<>();
        for (int s = 0; s < NODE_SIZES.length; s++) {
            int size = NODE_SIZES[s];
            log.accept(String.format(Locale.US, "[1-2/4] Ölçek %d/%d: %,d düğümlük graf üretiliyor ve ölçülüyor...",
                    s + 1, NODE_SIZES.length, size));
            Graph graph = GraphGenerator.generateConnectedGraph(size, GRAPH_SEED_BASE + size);
            int startId = 0;
            int targetId = size - 1;
            int repeats = size <= 5_000 ? 11 : (size <= 10_000 ? 7 : 5);
            int bfRepeats = size <= 10_000 ? 5 : 3;

            RouteResult dRes = dijkstra.findMinimumEnergyRoute(graph, startId, targetId);
            RouteResult aRes = aStar.findMinimumEnergyRoute(graph, startId, targetId);
            RouteResult bRes = bf.findMinimumEnergyRoute(graph, startId, targetId);
            int bfPasses = bf.getLastPassCount();

            if (Math.abs(dRes.getTotalEnergyKwh() - aRes.getTotalEnergyKwh()) > 1e-6
                    || Math.abs(dRes.getTotalEnergyKwh() - bRes.getTotalEnergyKwh()) > 1e-6) {
                throw new IllegalStateException("Doğruluk ihlali: Dijkstra=" + dRes.getTotalEnergyKwh()
                        + " A*=" + aRes.getTotalEnergyKwh() + " BF=" + bRes.getTotalEnergyKwh());
            }

            BenchmarkRecord r = new BenchmarkRecord();
            r.nodeCount = graph.getNodeCount();
            r.edgeCount = graph.getEdgeCount();
            r.routeStops = aRes.getPath().size();
            r.dijkstraEnergy = dRes.getTotalEnergyKwh();
            r.aStarEnergy = aRes.getTotalEnergyKwh();
            r.bfEnergy = bRes.getTotalEnergyKwh();
            r.dijkstraExpanded = dRes.getExpandedNodes();
            r.aStarExpanded = aRes.getExpandedNodes();
            r.bfScanned = bRes.getExpandedNodes();
            r.dijkstraRelax = dRes.getRelaxedEdges();
            r.aStarRelax = aRes.getRelaxedEdges();
            r.bfRelax = bRes.getRelaxedEdges();
            r.bfPasses = bfPasses;
            r.dijkstraKb = dRes.getMemoryUsedKb();
            r.aStarKb = aRes.getMemoryUsedKb();
            r.bfKb = bRes.getMemoryUsedKb();

            r.dijkstraMs = median(repeats, () -> dijkstra.findMinimumEnergyRoute(graph, startId, targetId).getExecutionTimeNanos());
            r.aStarMs = median(repeats, () -> aStar.findMinimumEnergyRoute(graph, startId, targetId).getExecutionTimeNanos());
            r.bfMs = median(bfRepeats, () -> bf.findMinimumEnergyRoute(graph, startId, targetId).getExecutionTimeNanos());

            // DENEY 2: Şarj planlama (aynı rota)
            ChargingPlanResult g = greedy.planCharging(aRes, MAX_BATTERY_KWH, INITIAL_BATTERY_KWH);
            ChargingPlanResult p = dp.optimizeCharging(aRes, MAX_BATTERY_KWH, INITIAL_BATTERY_KWH);
            if (g.isFeasible() && p.getTotalCostTl() > g.getTotalCostTl() + 1e-6) {
                throw new IllegalStateException("DP, Greedy'den pahalı çıktı — DP hatalı!");
            }
            r.greedyCost = g.getTotalCostTl();
            r.dpCost = p.getTotalCostTl();
            r.deviationPct = g.calculateDeviationPercent(p.getTotalCostTl());
            r.greedyKb = g.getMemoryUsedKb();
            r.dpKb = p.getMemoryUsedKb();
            int chRepeats = 21;
            r.greedyMs = median(chRepeats, () -> greedy.planCharging(aRes, MAX_BATTERY_KWH, INITIAL_BATTERY_KWH).getExecutionTimeNanos());
            r.dpMs = median(chRepeats, () -> dp.optimizeCharging(aRes, MAX_BATTERY_KWH, INITIAL_BATTERY_KWH).getExecutionTimeNanos());

            // Çözüm kalitesi: rastgele sorgular
            Random rnd = new Random(7L * size);
            List<StationNode> nodes = new ArrayList<>(graph.getAllNodes());
            double sumDev = 0, maxDev = 0, sumSaving = 0;
            int count = 0, optimalCount = 0, attempts = 0;
            while (count < QUALITY_QUERIES && attempts < QUALITY_QUERIES * 10) {
                attempts++;
                int qs = nodes.get(rnd.nextInt(nodes.size())).getId();
                int qt = nodes.get(rnd.nextInt(nodes.size())).getId();
                if (qs == qt) {
                    continue;
                }
                RouteResult qr = aStar.findMinimumEnergyRoute(graph, qs, qt);
                if (!qr.isFound() || qr.getPath().size() < 3) {
                    continue;
                }
                RouteResult qdj = dijkstra.findMinimumEnergyRoute(graph, qs, qt);
                ChargingPlanResult qg = greedy.planCharging(qr, MAX_BATTERY_KWH, INITIAL_BATTERY_KWH);
                ChargingPlanResult qd = dp.optimizeCharging(qr, MAX_BATTERY_KWH, INITIAL_BATTERY_KWH);
                if (!qg.isFeasible() || !qd.isFeasible()) {
                    continue;
                }
                double dev = qg.calculateDeviationPercent(qd.getTotalCostTl());
                sumSaving += 100.0 * (1.0 - (double) qr.getExpandedNodes() / Math.max(1, qdj.getExpandedNodes()));
                sumDev += dev;
                maxDev = Math.max(maxDev, dev);
                if (dev < 1e-9) {
                    optimalCount++;
                }
                count++;
            }
            r.avgDeviationPct = count > 0 ? sumDev / count : 0;
            r.maxDeviationPct = maxDev;
            r.greedyOptimalRatePct = count > 0 ? 100.0 * optimalCount / count : 0;
            r.avgAStarSavingPct = count > 0 ? sumSaving / count : 0;

            records.add(r);
            log.accept(String.format(Locale.US,
                    "      -> Dijkstra %.2f ms | A* %.2f ms | Bellman-Ford %.2f ms | Greedy %.0f TL vs DP %.0f TL (+%.1f%%)",
                    r.dijkstraMs, r.aStarMs, r.bfMs, r.greedyCost, r.dpCost, r.deviationPct));
        }
        return records;
    }

    /** DENEY 3: Durak sayısı arttıkça Backtracking üstel, DP polinom büyür. */
    public List<ExponentialRecord> runExponentialExperiment() {
        log.accept("[3/4] Üstel vs polinom deneyi (Backtracking vs DP) yürütülüyor...");
        final int capacity = 30;
        final long nodeLimit = 40_000_000L;
        Random rnd = new Random(2026);
        int maxStops = 40;
        double[] prices = new double[maxStops];
        double[] energy = new double[maxStops - 1];
        boolean[] ch = new boolean[maxStops];
        for (int i = 0; i < maxStops; i++) {
            prices[i] = 6.5 + rnd.nextInt(800) / 100.0;
            ch[i] = true;
        }
        for (int i = 0; i < maxStops - 1; i++) {
            energy[i] = 3 + rnd.nextInt(600) / 100.0; // 3..9 kWh
        }

        List<ExponentialRecord> list = new ArrayList<>();
        DPChargingOptimizer dp = new DPChargingOptimizer();
        boolean btStopped = false;
        for (int k = 3; k <= maxStops; k += (k < 16 ? 1 : 4)) {
            RouteResult route = AlgorithmTests.makeRoute(Arrays.copyOf(prices, k), Arrays.copyOf(ch, k),
                    Arrays.copyOf(energy, k - 1));
            ExponentialRecord r = new ExponentialRecord();
            r.stops = k;
            ChargingPlanResult d = dp.optimizeCharging(route, capacity, 0);
            r.dpCost = d.getTotalCostTl();
            r.dpMs = median(9, () -> dp.optimizeCharging(route, capacity, 0).getExecutionTimeNanos());
            if (!btStopped) {
                BacktrackingChargingPlanner bt = new BacktrackingChargingPlanner(nodeLimit);
                ChargingPlanResult b = bt.planCharging(route, capacity, 0);
                r.btMs = b.getExecutionTimeMs();
                r.btNodes = bt.getExploredNodes();
                r.btTimedOut = bt.wasAborted();
                r.btCost = bt.wasAborted() ? -1 : b.getTotalCostTl();
                if (!bt.wasAborted() && Math.abs(b.getTotalCostTl() - d.getTotalCostTl()) > 1e-6) {
                    throw new IllegalStateException("DP ve Backtracking farklı maliyet buldu (K=" + k + ")");
                }
                if (bt.wasAborted() || r.btMs > 4000) {
                    btStopped = true; // Bundan sonrası pratik olarak hesaplanamaz
                }
            } else {
                r.btMs = -1;
                r.btNodes = -1;
                r.btTimedOut = true;
                r.btCost = -1;
            }
            list.add(r);
            log.accept(String.format(Locale.US, "      K=%d durak: DP %.4f ms | Backtracking %s",
                    k, r.dpMs, r.btTimedOut ? "hesaplanamadı (limit aşıldı)"
                            : String.format(Locale.US, "%.2f ms, %,d düğüm", r.btMs, r.btNodes)));
        }
        return list;
    }

    /** DENEY 4: Batarya kapasitesi B'nin DP süresine etkisi (O(K·B)). */
    public List<BatteryRecord> runBatteryExperiment() {
        log.accept("[4/4] Batarya kapasitesi (B) deneyi yürütülüyor...");
        Graph graph = GraphGenerator.generateConnectedGraph(10_000, GRAPH_SEED_BASE + 10_000);
        RouteResult route = new AStarRouter().findMinimumEnergyRoute(graph, 0, 9_999);
        DPChargingOptimizer dp = new DPChargingOptimizer();
        GreedyChargingPlanner greedy = new GreedyChargingPlanner();
        List<BatteryRecord> list = new ArrayList<>();
        for (int cap : new int[]{40, 60, 80, 100, 150, 200, 300}) {
            BatteryRecord r = new BatteryRecord();
            r.capacityKwh = cap;
            r.routeStops = route.getPath().size();
            ChargingPlanResult d = dp.optimizeCharging(route, cap, INITIAL_BATTERY_KWH);
            ChargingPlanResult g = greedy.planCharging(route, cap, INITIAL_BATTERY_KWH);
            r.dpKb = d.getMemoryUsedKb();
            r.dpCost = d.getTotalCostTl();
            r.greedyCost = g.getTotalCostTl();
            r.dpMs = median(41, () -> dp.optimizeCharging(route, cap, INITIAL_BATTERY_KWH).getExecutionTimeNanos());
            r.greedyMs = median(41, () -> greedy.planCharging(route, cap, INITIAL_BATTERY_KWH).getExecutionTimeNanos());
            list.add(r);
            log.accept(String.format(Locale.US, "      B=%d kWh: DP %.4f ms, %.1f KB", cap, r.dpMs, r.dpKb));
        }
        return list;
    }

    // ===================================================================== yardımcılar

    private interface NanoTask {
        long run();
    }

    private static double median(int repeats, NanoTask task) {
        long[] t = new long[repeats];
        for (int i = 0; i < repeats; i++) {
            t[i] = task.run();
        }
        Arrays.sort(t);
        return t[repeats / 2] / 1_000_000.0;
    }

    private void performJvmWarmup() {
        Graph warm = GraphGenerator.generateConnectedGraph(2_000, 999L);
        DijkstraRouter d = new DijkstraRouter();
        AStarRouter a = new AStarRouter();
        BellmanFordRouter b = new BellmanFordRouter();
        GreedyChargingPlanner g = new GreedyChargingPlanner();
        DPChargingOptimizer dp = new DPChargingOptimizer();
        for (int i = 0; i < 40; i++) {
            RouteResult r1 = d.findMinimumEnergyRoute(warm, 0, 1_999);
            RouteResult r2 = a.findMinimumEnergyRoute(warm, 0, 1_999);
            if (i % 4 == 0) {
                b.findMinimumEnergyRoute(warm, 0, 1_999);
            }
            g.planCharging(r1, MAX_BATTERY_KWH, INITIAL_BATTERY_KWH);
            dp.optimizeCharging(r2, MAX_BATTERY_KWH, INITIAL_BATTERY_KWH);
        }
    }

    private static void writeCsv(String file, String header, List<String> lines) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(Path.of(file), StandardCharsets.UTF_8)) {
            w.write(header);
            w.newLine();
            for (String l : lines) {
                w.write(l);
                w.newLine();
            }
        }
    }

    private void writeConditions(double totalSeconds) throws IOException {
        Runtime rt = Runtime.getRuntime();
        List<String> lines = new ArrayList<>();
        lines.add("DENEY KOŞULLARI — EV Rota ve Şarj Planlayıcı");
        lines.add("Tarih                : " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        lines.add("İşletim sistemi      : " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")");
        lines.add("Java sürümü          : " + System.getProperty("java.version") + " — " + System.getProperty("java.vm.name"));
        lines.add("İşlemci çekirdeği    : " + rt.availableProcessors());
        lines.add("Maks. heap           : " + (rt.maxMemory() / (1024 * 1024)) + " MB");
        lines.add("JVM                  : " + ManagementFactory.getRuntimeMXBean().getVmVendor() + " "
                + ManagementFactory.getRuntimeMXBean().getVmVersion());
        lines.add("");
        lines.add("Graf üretimi         : GraphGenerator.generateConnectedGraph(n, tohum = " + GRAPH_SEED_BASE + " + n)");
        lines.add("Düğüm sayıları       : " + Arrays.toString(NODE_SIZES) + " (köprü istasyonları eklenebildiği için gerçek sayı biraz fazla olabilir)");
        lines.add("Sorgu                : düğüm 0 (sol-alt köşe) -> düğüm n-1 (sağ-üst köşe)");
        lines.add("Batarya              : kapasite " + MAX_BATTERY_KWH + " kWh, başlangıç " + INITIAL_BATTERY_KWH + " kWh, 1 kWh ayrıklaştırma");
        lines.add("Kenar enerjisi       : mesafe(km) x 0.16-0.24 kWh/km x trafik 1.00-1.25 (>= öklid x 0.15)");
        lines.add("Şarj fiyatı          : 6.50 - 14.50 TL/kWh (düzgün dağılım), şarj ünitesi olasılığı %80");
        lines.add("Isınma (warm-up)     : 2.000 düğümlük grafta 40 tekrar (JIT derlemesi için)");
        lines.add("Süre ölçümü          : System.nanoTime(), tekrar sayısı 5-21, MEDYAN değer raporlanır");
        lines.add("Bellek ölçümü        : " + MemoryMeter.methodDescription());
        lines.add("Çözüm kalitesi       : her ölçekte " + QUALITY_QUERIES + " rastgele (başlangıç, hedef) sorgusu, tohum 7 x n");
        lines.add("                       (Greedy sapması ve A*'ın Dijkstra'ya göre taranan düğüm tasarrufu bu sorgularda ortalanır)");
        lines.add("Deney 3              : K = 3..40 durak, B = 30 kWh, segment 3-9 kWh, tohum 2026, Backtracking düğüm limiti 40.000.000");
        lines.add("Deney 4              : 10.000 düğümlük graf, B = 40..300 kWh");
        lines.add(String.format(Locale.US, "Toplam süre          : %.1f s", totalSeconds));
        Files.write(Path.of(CONDITIONS_TXT), lines, StandardCharsets.UTF_8);
    }

    private void printConsoleTables(List<BenchmarkRecord> records) {
        log.accept("");
        log.accept("--- DENEY 1: ROTA ALGORİTMALARI (süre ms / bellek KB / taranan düğüm) ---");
        log.accept(String.format("%-8s | %-9s | %-21s | %-21s | %-21s", "Düğüm", "Enerji", "Dijkstra", "A*", "Bellman-Ford"));
        for (BenchmarkRecord r : records) {
            log.accept(String.format(Locale.US, "%-8d | %-9.2f | %7.2f %7.0f %6d | %7.2f %7.0f %6d | %7.2f %7.0f %4d tur",
                    r.nodeCount, r.dijkstraEnergy, r.dijkstraMs, r.dijkstraKb, r.dijkstraExpanded,
                    r.aStarMs, r.aStarKb, r.aStarExpanded, r.bfMs, r.bfKb, r.bfPasses));
        }
        log.accept("");
        log.accept("--- DENEY 2: ŞARJ PLANLAMA (Greedy vs DP) ---");
        log.accept(String.format("%-8s | %-6s | %-10s | %-10s | %-8s | %-9s | %-9s | %-9s", "Düğüm", "Durak", "Greedy TL", "DP TL", "Sapma", "Ort.Sapma", "Grd.Opt%", "A*Tasarruf"));
        for (BenchmarkRecord r : records) {
            log.accept(String.format(Locale.US, "%-8d | %-6d | %-10.2f | %-10.2f | %+7.2f%% | %+8.2f%% | %8.0f%% | %8.1f%%",
                    r.nodeCount, r.routeStops, r.greedyCost, r.dpCost, r.deviationPct, r.avgDeviationPct, r.greedyOptimalRatePct, r.avgAStarSavingPct));
        }
    }
}
