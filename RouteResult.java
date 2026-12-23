import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Aşama 1 (En Az Enerji Harcayan Rota Bulma) algoritmalarının ürettiği sonuç ve performans metrikleri.
 * Dijkstra, A* ve Bellman-Ford aynı sonuç sınıfını kullanır; böylece birebir karşılaştırılabilirler.
 */
public class RouteResult {
    private final String algorithmName;
    private final boolean found;
    private final List<StationNode> path;
    private final List<RoadEdge> edges;
    private final double totalDistanceKm;
    private final double totalEnergyKwh;
    private final int expandedNodes;     // Kuyruktan çıkarılıp işlenen düğüm sayısı (BF: tur x V)
    private final long relaxedEdges;     // Kenar gevşetme (relaxation) denemesi sayısı
    private final long executionTimeNanos;
    private final long memoryUsedBytes;

    public RouteResult(
            String algorithmName,
            boolean found,
            List<StationNode> path,
            List<RoadEdge> edges,
            double totalDistanceKm,
            double totalEnergyKwh,
            int expandedNodes,
            long relaxedEdges,
            long executionTimeNanos,
            long memoryUsedBytes) {
        this.algorithmName = algorithmName;
        this.found = found;
        this.path = path != null ? Collections.unmodifiableList(path) : Collections.emptyList();
        this.edges = edges != null ? Collections.unmodifiableList(edges) : Collections.emptyList();
        this.totalDistanceKm = totalDistanceKm;
        this.totalEnergyKwh = totalEnergyKwh;
        this.expandedNodes = expandedNodes;
        this.relaxedEdges = relaxedEdges;
        this.executionTimeNanos = executionTimeNanos;
        this.memoryUsedBytes = Math.max(0L, memoryUsedBytes);
    }

    public String getAlgorithmName() {
        return algorithmName;
    }

    public boolean isFound() {
        return found;
    }

    public List<StationNode> getPath() {
        return path;
    }

    public List<RoadEdge> getEdges() {
        return edges;
    }

    public double getTotalDistanceKm() {
        return totalDistanceKm;
    }

    public double getTotalEnergyKwh() {
        return totalEnergyKwh;
    }

    public int getExpandedNodes() {
        return expandedNodes;
    }

    public long getRelaxedEdges() {
        return relaxedEdges;
    }

    public long getExecutionTimeNanos() {
        return executionTimeNanos;
    }

    public double getExecutionTimeMs() {
        return executionTimeNanos / 1_000_000.0;
    }

    public long getMemoryUsedBytes() {
        return memoryUsedBytes;
    }

    public double getMemoryUsedKb() {
        return memoryUsedBytes / 1024.0;
    }

    /** Hedefe giden yolu, ebeveyn kenar zincirini geriye doğru izleyerek kurar (ortak yardımcı). */
    static PathData reconstruct(Graph graph, java.util.function.IntFunction<RoadEdge> parentEdgeOf,
                                int startId, int targetId) {
        List<StationNode> path = new java.util.ArrayList<>();
        List<RoadEdge> routeEdges = new java.util.ArrayList<>();
        double dist = 0.0;
        double energy = 0.0;
        int curr = targetId;
        while (curr != startId) {
            path.add(graph.getNode(curr));
            RoadEdge edge = parentEdgeOf.apply(curr);
            routeEdges.add(edge);
            dist += edge.getDistanceKm();
            energy += edge.getEnergyCostKwh();
            curr = edge.getSourceId();
        }
        path.add(graph.getNode(startId));
        Collections.reverse(path);
        Collections.reverse(routeEdges);
        return new PathData(path, routeEdges, dist, energy);
    }

    static final class PathData {
        final List<StationNode> path;
        final List<RoadEdge> edges;
        final double distanceKm;
        final double energyKwh;

        PathData(List<StationNode> path, List<RoadEdge> edges, double distanceKm, double energyKwh) {
            this.path = path;
            this.edges = edges;
            this.distanceKm = distanceKm;
            this.energyKwh = energyKwh;
        }
    }

    @Override
    public String toString() {
        return String.format(Locale.US,
                "[%s] Rota Bulundu: %s | Durak Sayısı: %d | Mesafe: %.2f km | Enerji: %.2f kWh | Taranan Düğüm: %d | Gevşetme: %d | Süre: %.3f ms | Bellek: %.2f KB",
                algorithmName, found ? "EVET" : "HAYIR", path.size(), totalDistanceKm,
                totalEnergyKwh, expandedNodes, relaxedEdges, getExecutionTimeMs(), getMemoryUsedKb());
    }
}
