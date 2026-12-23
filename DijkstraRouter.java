import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Algoritma 1: Klasik Dijkstra en kısa yol algoritması (enerji tüketimi ağırlıklı).
 * Tasarım yaklaşımı: AÇGÖZLÜ (Greedy) — her adımda kuyruktaki en düşük maliyetli düğümü kesinleştirir.
 * Negatif olmayan kenar ağırlıklarında bu açgözlü seçim global optimumu garanti eder.
 *
 * Zaman karmaşıklığı : O((V + E) log V)   (ikili min-heap ile)
 * Bellek karmaşıklığı: O(V + E)            (mesafe/ebeveyn tabloları + heap kayıtları)
 */
public class DijkstraRouter {

    public static final String NAME = "Dijkstra";

    private boolean recordVisits = false;
    private java.util.List<Integer> lastVisitOrder = java.util.Collections.emptyList();

    /** Açılırsa düğümlerin işlenme (kesinleşme) sırası kaydedilir — yalnızca arayüzdeki arama animasyonu için. */
    public void setRecordVisits(boolean record) {
        this.recordVisits = record;
    }

    /** Son çalıştırmada düğümlerin işlenme sırası (recordVisits açıksa). */
    public java.util.List<Integer> getLastVisitOrder() {
        return lastVisitOrder;
    }

    public RouteResult findMinimumEnergyRoute(Graph graph, int startId, int targetId) {
        if (!graph.containsNode(startId) || !graph.containsNode(targetId)) {
            throw new IllegalArgumentException("Başlangıç veya hedef düğüm ID'si grafta bulunamadı.");
        }

        long memBefore = MemoryMeter.allocatedBytes();
        long startTime = System.nanoTime();

        // HashMap: düğüm id'leri CSV'den yüklenen graflarda ardışık olmayabileceği için seçildi (ortalama O(1)).
        Map<Integer, Double> bestEnergy = new HashMap<>();
        Map<Integer, RoadEdge> parentEdge = new HashMap<>();
        Set<Integer> settled = new HashSet<>();
        MinHeap heap = new MinHeap(); // Kendi yazdığımız ikili min-heap

        bestEnergy.put(startId, 0.0);
        heap.push(startId, 0.0);

        int expandedNodes = 0;
        long relaxations = 0;
        boolean found = false;
        java.util.List<Integer> visits = recordVisits ? new java.util.ArrayList<>() : null;

        while (!heap.isEmpty()) {
            int u = heap.popMin();
            if (!settled.add(u)) {
                continue; // Eski (tembel silinmiş) kayıt
            }
            expandedNodes++;
            if (visits != null) {
                visits.add(u);
            }

            if (u == targetId) {
                found = true;
                break;
            }

            double currentEnergy = bestEnergy.get(u);
            for (RoadEdge edge : graph.getNeighbors(u)) {
                int v = edge.getTargetId();
                if (settled.contains(v)) {
                    continue;
                }
                relaxations++;
                double candidateEnergy = currentEnergy + edge.getEnergyCostKwh();
                if (candidateEnergy < bestEnergy.getOrDefault(v, Double.POSITIVE_INFINITY)) {
                    bestEnergy.put(v, candidateEnergy);
                    parentEdge.put(v, edge);
                    heap.push(v, candidateEnergy);
                }
            }
        }

        RouteResult.PathData pd = found
                ? RouteResult.reconstruct(graph, parentEdge::get, startId, targetId)
                : new RouteResult.PathData(Collections.emptyList(), Collections.emptyList(), 0, 0);

        long endTime = System.nanoTime();
        lastVisitOrder = visits != null ? visits : java.util.Collections.emptyList();
        long memAfter = MemoryMeter.allocatedBytes();

        return new RouteResult(NAME, found, pd.path, pd.edges, pd.distanceKm, pd.energyKwh,
                expandedNodes, relaxations, endTime - startTime, memAfter - memBefore);
    }
}
