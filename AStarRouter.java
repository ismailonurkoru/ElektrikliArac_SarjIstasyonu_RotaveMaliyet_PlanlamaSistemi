import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Algoritma 2: A* (A-Star) Sezgisel Rota Arama Algoritması.
 * Tasarım yaklaşımı: SEZGİSEL (bilgili / informed) ARAMA — Dijkstra'nın açgözlü seçimine hedefe
 * olan tahmini maliyet h(n) eklenir: f(n) = g(n) + h(n).
 *
 * Sezgisel fonksiyon: h(n) = öklidMesafe(n, hedef) * graph.getMinEnergyPerKm().
 * Her kenar için enerji >= öklid * minOran olduğundan h(n) hem kabul edilebilir (admissible:
 * h(n) <= gerçek kalan maliyet) hem de tutarlıdır (consistent). Bu yüzden A*, Dijkstra ile
 * aynı optimal enerjiyi daha az düğüm tarayarak bulur.
 *
 * Zaman karmaşıklığı : O((V + E) log V) en kötü durum; pratikte taranan düğüm sayısı daha azdır.
 * Bellek karmaşıklığı: O(V + E)
 */
public class AStarRouter {

    public static final String NAME = "A*";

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

        StationNode targetNode = graph.getNode(targetId);
        double minEnergyPerKm = graph.getMinEnergyPerKm();

        Map<Integer, Double> gScore = new HashMap<>();
        Map<Integer, RoadEdge> parentEdge = new HashMap<>();
        Set<Integer> closedSet = new HashSet<>();
        MinHeap openSet = new MinHeap(); // anahtar = f(n)

        gScore.put(startId, 0.0);
        openSet.push(startId, heuristic(graph.getNode(startId), targetNode, minEnergyPerKm));

        int expandedNodes = 0;
        long relaxations = 0;
        boolean found = false;
        java.util.List<Integer> visits = recordVisits ? new java.util.ArrayList<>() : null;

        while (!openSet.isEmpty()) {
            int u = openSet.popMin();
            if (!closedSet.add(u)) {
                continue;
            }
            expandedNodes++;
            if (visits != null) {
                visits.add(u);
            }

            if (u == targetId) {
                found = true;
                break;
            }

            double currentG = gScore.get(u);
            for (RoadEdge edge : graph.getNeighbors(u)) {
                int v = edge.getTargetId();
                if (closedSet.contains(v)) {
                    continue;
                }
                relaxations++;
                double tentativeG = currentG + edge.getEnergyCostKwh();
                if (tentativeG < gScore.getOrDefault(v, Double.POSITIVE_INFINITY)) {
                    gScore.put(v, tentativeG);
                    parentEdge.put(v, edge);
                    double h = heuristic(graph.getNode(v), targetNode, minEnergyPerKm);
                    openSet.push(v, tentativeG + h);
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

    /** Admissible Öklid sezgisel fonksiyonu: h(n) = mesafe(n, hedef) * minEnerjiOranı. */
    private double heuristic(StationNode current, StationNode target, double minEnergyPerKm) {
        return current.distanceTo(target) * minEnergyPerKm;
    }
}
