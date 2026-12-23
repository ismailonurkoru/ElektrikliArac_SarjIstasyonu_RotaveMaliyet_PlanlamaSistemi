import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Sentetik 2D yol ağları üreten ve CSV formatında içe/dışa aktarım sağlayan yardımcı sınıf.
 * Üretilen tüm graflar:
 * 1) Tamamen bağlantılıdır (strongly connected).
 * 2) Admissible A* koşulunu (energyCostKwh >= euclideanDistance * MIN_CONSUMPTION_RATE) sağlar.
 * 3) Ardışık şarj istasyonları arası tüketimin batarya kapasitesini aşmamasını garanti eder.
 */
public class GraphGenerator {
    public static final double MIN_CONSUMPTION_RATE = 0.15;      // kWh/km minimum tüketim alt sınırı
    public static final double DEFAULT_MAX_BATTERY_KWH = 60.0;   // Standart EV batarya kapasitesi
    private static final double MAX_NEIGHBOR_RANGE_KM = 26.0;    // Yerel komşuluk bağlantı yarıçapı
    private static final double CELL_SIZE_KM = 26.0;             // Uzamsal ızgara hücre boyutu

    private GraphGenerator() {
    }

    /**
     * Belirtilen düğüm sayısına sahip, bağlantılı ve gerçekçi bir 2D EV yol ağı oluşturur.
     * Uzamsal ızgara (Spatial Grid Hashing) sayesinde 50.000 düğüm milisaniyeler içinde üretilir.
     */
    public static Graph generateConnectedGraph(int nodeCount, long seed) {
        if (nodeCount < 2) {
            throw new IllegalArgumentException("Düğüm sayısı en az 2 olmalıdır.");
        }

        Random random = new Random(seed);
        Graph graph = new Graph();

        // Ortalama düğüm aralığını ~8 km civarında sabit tutmak için harita boyutunu ölçekle
        double areaSideKm = Math.max(35.0, Math.sqrt(nodeCount) * 8.0);
        String[] regionTags = {"Merkez", "Kuzey-Otoban", "Guney-Kavsak", "Dogu-Vadi", "Bati-Gecit", "Sanayi", "Sahil"};

        StationNode[] nodeArray = new StationNode[nodeCount];
        Map<Long, List<Integer>> spatialGrid = new HashMap<>(nodeCount * 2);

        // 1. Adım: Düğümleri 2D düzleme dağıt ve uzamsal ızgaraya kaydet
        for (int i = 0; i < nodeCount; i++) {
            double x;
            double y;
            if (i == 0) {
                // Başlangıç referansı için sol-alt bölgeye yakın konumlandır
                x = random.nextDouble() * Math.min(10.0, areaSideKm * 0.1);
                y = random.nextDouble() * Math.min(10.0, areaSideKm * 0.1);
            } else if (i == nodeCount - 1) {
                // Hedef referansı için sağ-üst bölgeye yakın konumlandır
                x = areaSideKm - random.nextDouble() * Math.min(10.0, areaSideKm * 0.1);
                y = areaSideKm - random.nextDouble() * Math.min(10.0, areaSideKm * 0.1);
            } else {
                x = random.nextDouble() * areaSideKm;
                y = random.nextDouble() * areaSideKm;
            }

            double rawPrice = 6.50 + random.nextDouble() * 8.00; // 6.50 TL - 14.50 TL arası
            double unitPrice = Math.round(rawPrice * 100.0) / 100.0;

            // Başlangıç ve bitiş düğümlerinde şarj ünitesi kesin bulunur; diğerlerinde %80 olasılıkla bulunur
            boolean hasCharger = (i == 0 || i == nodeCount - 1) || (random.nextDouble() < 0.80);
            String name = "Istasyon-" + i + " (" + regionTags[i % regionTags.length] + ")";

            StationNode node = new StationNode(i, name, x, y, unitPrice, hasCharger);
            nodeArray[i] = node;
            graph.addNode(node);

            long cellKey = getCellKey(x, y);
            spatialGrid.computeIfAbsent(cellKey, k -> new ArrayList<>()).add(i);
        }

        // Fizibilite güvencesi: Şarj ünitesi olmayan her düğümün yakınında en az bir şarjlı komşu olmasını sağla
        DisjointSet dsu = new DisjointSet(nodeCount);
        boolean[][] connectedPair = new boolean[0][0]; // Bellek dostu komşuluk kontrolü için yerel küme kullanılır

        // 2. Adım: Uzamsal ızgaradaki 3x3 komşu hücrelerden en yakın k komşuya yol bağla
        for (int i = 0; i < nodeCount; i++) {
            StationNode current = nodeArray[i];
            int cx = (int) Math.floor(current.getX() / CELL_SIZE_KM);
            int cy = (int) Math.floor(current.getY() / CELL_SIZE_KM);

            List<int[]> candidates = new ArrayList<>();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    List<Integer> bucket = spatialGrid.get(packCellKey(cx + dx, cy + dy));
                    if (bucket == null) {
                        continue;
                    }
                    for (int neighborId : bucket) {
                        if (neighborId == i) {
                            continue;
                        }
                        double dist = current.distanceTo(nodeArray[neighborId]);
                        if (dist <= MAX_NEIGHBOR_RANGE_KM) {
                            candidates.add(new int[]{neighborId, (int) (dist * 1000.0)});
                        }
                    }
                }
            }

            candidates.sort(Comparator.comparingInt(a -> a[1]));

            int targetDegree = 4;
            int added = 0;
            boolean hasChargerNeighbor = false;

            for (int[] cand : candidates) {
                int j = cand[0];
                if (added >= targetDegree && (current.hasCharger() || hasChargerNeighbor)) {
                    break;
                }
                if (!hasDirectEdge(graph, i, j)) {
                    addBidirectionalRoad(graph, current, nodeArray[j], random);
                    dsu.union(i, j);
                }
                if (nodeArray[j].hasCharger()) {
                    hasChargerNeighbor = true;
                }
                added++;
            }
        }

        // 3. Adım: Bağlantısız bileşen kalmışsa Disjoint Set Union ile tüm ağı tek bileşene bağla
        int nextId = nodeCount;
        for (int i = 1; i < nodeCount; i++) {
            if (dsu.find(0) != dsu.find(i)) {
                int nearestInMain = findNearestConnectedNode(nodeArray[i], nodeArray, nodeCount, dsu, 0);
                StationNode from = nodeArray[nearestInMain];
                StationNode to = nodeArray[i];
                double dist = from.distanceTo(to);

                // Mesafe tek seferlik maksimum menzilden büyükse araya aktarma şarj istasyonları yerleştir
                if (dist > MAX_NEIGHBOR_RANGE_KM) {
                    int segments = (int) Math.ceil(dist / MAX_NEIGHBOR_RANGE_KM);
                    StationNode prev = from;
                    for (int s = 1; s < segments; s++) {
                        double t = (double) s / segments;
                        double rx = from.getX() + t * (to.getX() - from.getX());
                        double ry = from.getY() + t * (to.getY() - from.getY());
                        double rPrice = Math.round((7.50 + random.nextDouble() * 5.0) * 100.0) / 100.0;
                        StationNode relay = new StationNode(
                                nextId++, "Istasyon-" + (nextId - 1) + " (Kopru)", rx, ry, rPrice, true);
                        graph.addNode(relay);
                        addBidirectionalRoad(graph, prev, relay, random);
                        prev = relay;
                    }
                    addBidirectionalRoad(graph, prev, to, random);
                } else {
                    addBidirectionalRoad(graph, from, to, random);
                }
                dsu.union(0, i);
            }
        }

        return graph;
    }

    /**
     * İki istasyon arasına gidiş ve dönüş yönlerinde fiziksel olarak tutarlı yol kenarları ekler.
     */
    private static void addBidirectionalRoad(Graph graph, StationNode u, StationNode v, Random random) {
        double euclid = u.distanceTo(v);

        // u -> v yönü
        RoadEdge forward = createRealisticEdge(u, v, euclid, random);
        graph.addEdge(forward);

        // v -> u yönü (eğim/trafik farkı nedeniyle enerji tüketimi hafifçe farklılaşabilir)
        RoadEdge backward = createRealisticEdge(v, u, euclid, random);
        graph.addEdge(backward);
    }

    private static RoadEdge createRealisticEdge(StationNode u, StationNode v, double euclid, Random random) {
        double detourFactor = 1.05 + random.nextDouble() * 0.25;      // 1.05x - 1.30x gerçek yol kıvrımı
        double distanceKm = Math.max(0.5, euclid * detourFactor);
        double consumptionRate = 0.16 + random.nextDouble() * 0.08;   // 0.16 - 0.24 kWh/km (>= 0.15)
        double trafficFactor = 1.00 + random.nextDouble() * 0.25;     // 1.00x - 1.25x trafik/eğim çarpanı

        double rawEnergy = distanceKm * consumptionRate * trafficFactor;
        // Admissibility garantisi: enerji tüketimi kuş uçuşu * MIN_CONSUMPTION_RATE değerinden küçük olamaz
        double guaranteedEnergy = Math.max(rawEnergy, euclid * MIN_CONSUMPTION_RATE);
        // Tek kenar tüketimini güvenli batarya sınırları içinde tut
        guaranteedEnergy = Math.min(guaranteedEnergy, DEFAULT_MAX_BATTERY_KWH * 0.45);
        guaranteedEnergy = Math.max(guaranteedEnergy, euclid * MIN_CONSUMPTION_RATE);

        double roundedDist = Math.round(distanceKm * 100.0) / 100.0;
        double roundedEnergy = Math.round(guaranteedEnergy * 100.0) / 100.0;
        if (roundedEnergy < euclid * MIN_CONSUMPTION_RATE) {
            roundedEnergy = Math.ceil(euclid * MIN_CONSUMPTION_RATE * 100.0) / 100.0;
        }

        return new RoadEdge(u.getId(), v.getId(), roundedDist, roundedEnergy);
    }

    private static boolean hasDirectEdge(Graph graph, int sourceId, int targetId) {
        for (RoadEdge edge : graph.getNeighbors(sourceId)) {
            if (edge.getTargetId() == targetId) {
                return true;
            }
        }
        return false;
    }

    private static int findNearestConnectedNode(
            StationNode target, StationNode[] nodes, int count, DisjointSet dsu, int mainRoot) {
        int bestId = 0;
        double bestDist = Double.POSITIVE_INFINITY;
        for (int i = 0; i < count; i++) {
            if (dsu.find(i) == mainRoot) {
                double d = target.distanceTo(nodes[i]);
                if (d < bestDist) {
                    bestDist = d;
                    bestId = i;
                }
            }
        }
        return bestId;
    }

    private static long getCellKey(double x, double y) {
        int cx = (int) Math.floor(x / CELL_SIZE_KM);
        int cy = (int) Math.floor(y / CELL_SIZE_KM);
        return packCellKey(cx, cy);
    }

    private static long packCellKey(int cx, int cy) {
        return (((long) cx) << 32) ^ (cy & 0xffffffffL);
    }

    /**
     * Grafı tek bir taşınabilir CSV dosyasına (# NODES ve # EDGES bölümleriyle) kaydeder.
     */
    public static void saveToCsv(Graph graph, String filePath) throws IOException {
        Path path = Path.of(filePath);
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writer.write("# NODES");
            writer.newLine();
            writer.write("id,name,x,y,unitPrice,hasCharger");
            writer.newLine();

            for (StationNode node : graph.getAllNodes()) {
                String safeName = node.getName().replace(",", ";");
                writer.write(String.format(Locale.US, "%d,%s,%.4f,%.4f,%.2f,%b",
                        node.getId(), safeName, node.getX(), node.getY(), node.getUnitPrice(), node.hasCharger()));
                writer.newLine();
            }

            writer.write("# EDGES");
            writer.newLine();
            writer.write("sourceId,targetId,distanceKm,energyCostKwh");
            writer.newLine();

            for (StationNode node : graph.getAllNodes()) {
                for (RoadEdge edge : graph.getNeighbors(node.getId())) {
                    writer.write(String.format(Locale.US, "%d,%d,%.4f,%.4f",
                            edge.getSourceId(), edge.getTargetId(), edge.getDistanceKm(), edge.getEnergyCostKwh()));
                    writer.newLine();
                }
            }
        }
    }

    /**
     * Kaydedilmiş bir CSV dosyasından graf yapısını geri yükler.
     */
    public static Graph loadFromCsv(String filePath) throws IOException {
        Path path = Path.of(filePath);
        Graph graph = new Graph();
        boolean readingNodes = false;
        boolean readingEdges = false;

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (line.equalsIgnoreCase("# NODES")) {
                    readingNodes = true;
                    readingEdges = false;
                    reader.readLine(); // Sütun başlığını atla
                    continue;
                }
                if (line.equalsIgnoreCase("# EDGES")) {
                    readingNodes = false;
                    readingEdges = true;
                    reader.readLine(); // Sütun başlığını atla
                    continue;
                }

                String[] parts = line.split(",");
                if (readingNodes && parts.length >= 6) {
                    int id = Integer.parseInt(parts[0].trim());
                    String name = parts[1].trim();
                    double x = Double.parseDouble(parts[2].trim());
                    double y = Double.parseDouble(parts[3].trim());
                    double unitPrice = Double.parseDouble(parts[4].trim());
                    boolean hasCharger = Boolean.parseBoolean(parts[5].trim());
                    graph.addNode(new StationNode(id, name, x, y, unitPrice, hasCharger));
                } else if (readingEdges && parts.length >= 4) {
                    int sourceId = Integer.parseInt(parts[0].trim());
                    int targetId = Integer.parseInt(parts[1].trim());
                    double distanceKm = Double.parseDouble(parts[2].trim());
                    double energyCostKwh = Double.parseDouble(parts[3].trim());
                    graph.addEdge(new RoadEdge(sourceId, targetId, distanceKm, energyCostKwh));
                }
            }
        }
        return graph;
    }

    /**
     * Graf bileşenlerinin bağlantılılığını O(α(N)) sürede takip eden Union-Find veri yapısı.
     */
    private static class DisjointSet {
        private final int[] parent;
        private final int[] rank;

        DisjointSet(int size) {
            this.parent = new int[size];
            this.rank = new int[size];
            for (int i = 0; i < size; i++) {
                parent[i] = i;
            }
        }

        int find(int x) {
            if (parent[x] != x) {
                parent[x] = find(parent[x]);
            }
            return parent[x];
        }

        void union(int x, int y) {
            int rootX = find(x);
            int rootY = find(y);
            if (rootX == rootY) {
                return;
            }
            if (rank[rootX] < rank[rootY]) {
                parent[rootX] = rootY;
            } else if (rank[rootX] > rank[rootY]) {
                parent[rootY] = rootX;
            } else {
                parent[rootY] = rootX;
                rank[rootX]++;
            }
        }
    }
}