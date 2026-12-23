import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Yönlü ve ağırlıklı yol ağını komşuluk listesi (Adjacency List) yapısıyla tutan graf sınıfı.
 * A* algoritmasının kabul edilebilirlik (admissibility) şartını korumak için minimum enerji/km oranını izler.
 */
public class Graph {
    private final Map<Integer, StationNode> nodes;
    private final Map<Integer, List<RoadEdge>> adjacencyList;
    private int edgeCount;
    private double minEnergyPerKm;

    public Graph() {
        this.nodes = new LinkedHashMap<>();
        this.adjacencyList = new LinkedHashMap<>();
        this.edgeCount = 0;
        this.minEnergyPerKm = Double.POSITIVE_INFINITY;
    }

    /**
     * Grafa yeni bir istasyon düğümü ekler.
     */
    public void addNode(StationNode node) {
        if (node == null) {
            throw new IllegalArgumentException("Düğüm null olamaz.");
        }
        nodes.put(node.getId(), node);
        adjacencyList.putIfAbsent(node.getId(), new ArrayList<>());
    }

    /**
     * Grafa yönlü bir yol kenarı ekler ve sezgisel alt sınır oranını günceller.
     */
    public void addEdge(RoadEdge edge) {
        if (edge == null) {
            throw new IllegalArgumentException("Kenar null olamaz.");
        }
        StationNode source = nodes.get(edge.getSourceId());
        StationNode target = nodes.get(edge.getTargetId());
        if (source == null || target == null) {
            throw new IllegalArgumentException(
                    "Kenar uç düğümleri grafta bulunamadı: " + edge.getSourceId() + " -> " + edge.getTargetId());
        }

        adjacencyList.get(edge.getSourceId()).add(edge);
        edgeCount++;

        double euclideanDist = source.distanceTo(target);
        if (euclideanDist > 1e-9) {
            double ratio = edge.getEnergyCostKwh() / euclideanDist;
            if (ratio < minEnergyPerKm) {
                minEnergyPerKm = ratio;
            }
        }
    }

    public StationNode getNode(int id) {
        return nodes.get(id);
    }

    public boolean containsNode(int id) {
        return nodes.containsKey(id);
    }

    public List<RoadEdge> getNeighbors(int nodeId) {
        List<RoadEdge> neighbors = adjacencyList.get(nodeId);
        return neighbors != null ? Collections.unmodifiableList(neighbors) : Collections.emptyList();
    }

    public Collection<StationNode> getAllNodes() {
        return Collections.unmodifiableCollection(nodes.values());
    }

    public int getNodeCount() {
        return nodes.size();
    }

    public int getEdgeCount() {
        return edgeCount;
    }

    /**
     * Tüm kenarlar için geçerli olan minimum (kWh / Öklid km) katsayısını döndürür.
     * h(n) = distance(n, goal) * getMinEnergyPerKm() formülü daima h(n) <= h*(n) koşulunu sağlar.
     */
    public double getMinEnergyPerKm() {
        if (Double.isInfinite(minEnergyPerKm)) {
            return GraphGenerator.MIN_CONSUMPTION_RATE;
        }
        return minEnergyPerKm;
    }
}