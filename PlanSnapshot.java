import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Bir hesaplamanın (kalkış, varış, batarya) tüm algoritma sonuçlarını bir arada tutan değişmez nesne.
 * Arayüzdeki tüm sayfalar aynı nesneyi kullanır; böylece her sekme aynı rotadan bahseder.
 */
public final class PlanSnapshot {
    public final Graph graph;
    public final int startId;
    public final int targetId;
    public final double maxBatteryKwh;
    public final double initialBatteryKwh;

    public final RouteResult dijkstra;
    public final RouteResult aStar;
    public final RouteResult bellmanFord;
    public final int bellmanFordPasses;

    public final ChargingPlanResult greedy;
    public final ChargingPlanResult dp;

    /** Arama animasyonu için düğümlerin işlenme sırası (zaman ölçümünden ayrı bir çalıştırmada kaydedilir). */
    public List<Integer> dijkstraVisitOrder = List.of();
    public List<Integer> aStarVisitOrder = List.of();
    /** Bellman-Ford animasyonu için düğüm id -> {ilk ulaşıldığı tur, değerinin son değiştiği tur}. */
    public java.util.Map<Integer, int[]> bellmanFordNodePasses = java.util.Map.of();

    public PlanSnapshot(Graph graph, int startId, int targetId, double maxBatteryKwh, double initialBatteryKwh,
                        RouteResult dijkstra, RouteResult aStar, RouteResult bellmanFord, int bellmanFordPasses,
                        ChargingPlanResult greedy, ChargingPlanResult dp) {
        this.graph = graph;
        this.startId = startId;
        this.targetId = targetId;
        this.maxBatteryKwh = maxBatteryKwh;
        this.initialBatteryKwh = initialBatteryKwh;
        this.dijkstra = dijkstra;
        this.aStar = aStar;
        this.bellmanFord = bellmanFord;
        this.bellmanFordPasses = bellmanFordPasses;
        this.greedy = greedy;
        this.dp = dp;
    }

    /** Tüm algoritmaları çalıştırıp anlık görüntü üretir. */
    public static PlanSnapshot compute(Graph graph, int startId, int targetId, double maxBat, double initBat) {
        // Küçük graflarda tek ölçüm JIT ısınmasından etkilenir: birkaç kez çalıştırıp medyan süreyi kullan.
        int repeats = graph.getNodeCount() <= 2_000 ? 9 : (graph.getNodeCount() <= 12_000 ? 3 : 1);
        DijkstraRouter dr = new DijkstraRouter();
        AStarRouter ar = new AStarRouter();
        BellmanFordRouter bfRouter = new BellmanFordRouter();
        RouteResult d = medianRun(repeats, () -> dr.findMinimumEnergyRoute(graph, startId, targetId));
        RouteResult a = medianRun(repeats, () -> ar.findMinimumEnergyRoute(graph, startId, targetId));
        RouteResult b = medianRun(repeats, () -> bfRouter.findMinimumEnergyRoute(graph, startId, targetId));
        ChargingPlanResult g = null;
        ChargingPlanResult p = null;
        if (a.isFound() && a.getPath().size() >= 1) {
            GreedyChargingPlanner gp = new GreedyChargingPlanner();
            DPChargingOptimizer dp = new DPChargingOptimizer();
            g = medianRun(repeats, () -> gp.planCharging(a, maxBat, initBat));
            p = medianRun(repeats, () -> dp.optimizeCharging(a, maxBat, initBat));
        }
        PlanSnapshot snap = new PlanSnapshot(graph, startId, targetId, maxBat, initBat, d, a, b, bfRouter.getLastPassCount(), g, p);

        // Ölçümleri etkilememesi için ziyaret sırası ayrı çalıştırmalarla kaydedilir
        DijkstraRouter dRec = new DijkstraRouter();
        dRec.setRecordVisits(true);
        dRec.findMinimumEnergyRoute(graph, startId, targetId);
        AStarRouter aRec = new AStarRouter();
        aRec.setRecordVisits(true);
        aRec.findMinimumEnergyRoute(graph, startId, targetId);
        BellmanFordRouter bRec = new BellmanFordRouter();
        bRec.setRecordPasses(true);
        bRec.findMinimumEnergyRoute(graph, startId, targetId);
        snap.bellmanFordNodePasses = bRec.getLastNodePasses();
        snap.dijkstraVisitOrder = dRec.getLastVisitOrder();
        snap.aStarVisitOrder = aRec.getLastVisitOrder();
        return snap;
    }

    /** Görevi n kez çalıştırır, süresi medyan olan sonucu döndürür (sonuçlar deterministiktir). */
    private static <T> T medianRun(int n, java.util.function.Supplier<T> task) {
        List<T> results = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            results.add(task.get());
        }
        results.sort(Comparator.comparingLong(PlanSnapshot::nanosOf));
        return results.get(n / 2);
    }

    private static long nanosOf(Object o) {
        if (o instanceof RouteResult r) {
            return r.getExecutionTimeNanos();
        }
        return ((ChargingPlanResult) o).getExecutionTimeNanos();
    }

    public boolean routeFound() {
        return aStar != null && aStar.isFound();
    }

    public boolean bothPlansFeasible() {
        return greedy != null && dp != null && greedy.isFeasible() && dp.isFeasible();
    }

    public String startName() {
        return Charts.shortName(graph.getNode(startId).getName());
    }

    public String targetName() {
        return Charts.shortName(graph.getNode(targetId).getName());
    }
}
