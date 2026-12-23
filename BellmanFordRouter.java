import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Algoritma 3: Bellman-Ford en kısa yol algoritması.
 * Tasarım yaklaşımı: DİNAMİK PROGRAMLAMA.
 *
 * Alt problem : d_k(v) = başlangıçtan v'ye EN FAZLA k kenar kullanarak ulaşmanın minimum enerji maliyeti.
 * Yineleme    : d_k(v) = min( d_{k-1}(v),  min_{(u,v) ∈ E} d_{k-1}(u) + w(u,v) )
 * Başlangıç   : d_0(s) = 0,  d_0(v) = +∞ (v ≠ s)
 * Cevap       : d_{V-1}(hedef)  (basit bir yol en fazla V-1 kenar içerir)
 *
 * Uygulamada tablo tek boyutlu diziye indirgenir (yerinde güncelleme). Bir turda hiçbir değer
 * değişmezse tablo sabitlenmiş demektir ve döngü erken sonlandırılır (early termination).
 *
 * Dijkstra/A*'dan farkı: negatif ağırlıklı kenarlarla da doğru çalışır. EV'lerde yokuş aşağı
 * rejeneratif frenleme negatif enerji (batarya şarjı) üretebilir; bu senaryoda Dijkstra hatalı
 * sonuç verirken Bellman-Ford doğru kalır. Bu projedeki veri setinde ağırlıklar negatif değildir;
 * bu yüzden üç algoritmanın da aynı enerjiyi bulması bir doğruluk testi olarak kullanılır.
 *
 * Zaman karmaşıklığı : O(V · E) en kötü durum; erken sonlandırma ile O(k · E), k = gereken tur sayısı.
 * Bellek karmaşıklığı: O(V + E)  (mesafe + ebeveyn dizileri + kenar listesi)
 */
public class BellmanFordRouter {

    public static final String NAME = "Bellman-Ford";

    private int lastPassCount;
    private boolean recordPasses = false;
    private Map<Integer, int[]> lastNodePasses = Collections.emptyMap();

    /** Açılırsa her düğümün değerinin ilk ve son değiştiği tur kaydedilir — yalnızca arayüzdeki animasyon için. */
    public void setRecordPasses(boolean record) {
        this.recordPasses = record;
    }

    /** Düğüm id -> {ilk ulaşıldığı tur, değerinin son değiştiği tur} (recordPasses açıksa). */
    public Map<Integer, int[]> getLastNodePasses() {
        return lastNodePasses;
    }

    public RouteResult findMinimumEnergyRoute(Graph graph, int startId, int targetId) {
        if (!graph.containsNode(startId) || !graph.containsNode(targetId)) {
            throw new IllegalArgumentException("Başlangıç veya hedef düğüm ID'si grafta bulunamadı.");
        }

        long memBefore = MemoryMeter.allocatedBytes();
        long startTime = System.nanoTime();

        // 1) Düğüm id'lerini 0..V-1 aralığına eşle ve kenar listesini düz dizilere çıkar: O(V + E)
        int vCount = graph.getNodeCount();
        Map<Integer, Integer> indexOf = new HashMap<>(vCount * 2);
        int idx = 0;
        for (StationNode n : graph.getAllNodes()) {
            indexOf.put(n.getId(), idx++);
        }
        int eCount = graph.getEdgeCount();
        int[] eu = new int[eCount];
        int[] ev = new int[eCount];
        double[] ew = new double[eCount];
        RoadEdge[] edgeObj = new RoadEdge[eCount];
        int k = 0;
        for (StationNode n : graph.getAllNodes()) {
            int ui = indexOf.get(n.getId());
            for (RoadEdge e : graph.getNeighbors(n.getId())) {
                eu[k] = ui;
                ev[k] = indexOf.get(e.getTargetId());
                ew[k] = e.getEnergyCostKwh();
                edgeObj[k] = e;
                k++;
            }
        }

        // 2) DP tablosu: dist[v] = d_k(v)
        double[] dist = new double[vCount];
        int[] parent = new int[vCount]; // v'ye en iyi değeri veren kenarın indeksi
        java.util.Arrays.fill(dist, Double.POSITIVE_INFINITY);
        java.util.Arrays.fill(parent, -1);
        int s = indexOf.get(startId);
        int t = indexOf.get(targetId);
        dist[s] = 0.0;

        long relaxations = 0;
        int passes = 0;
        double[] before = recordPasses ? dist.clone() : null;
        int[] firstPass = recordPasses ? new int[vCount] : null;
        int[] finalPass = recordPasses ? new int[vCount] : null;
        for (int pass = 1; pass <= vCount - 1; pass++) {
            boolean changed = false;
            for (int e = 0; e < k; e++) {
                double du = dist[eu[e]];
                if (du == Double.POSITIVE_INFINITY) {
                    continue;
                }
                relaxations++;
                double cand = du + ew[e];
                if (cand < dist[ev[e]]) {
                    dist[ev[e]] = cand;
                    parent[ev[e]] = e;
                    changed = true;
                }
            }
            passes++;
            if (recordPasses) {
                for (int v = 0; v < vCount; v++) {
                    if (dist[v] != before[v]) {
                        if (firstPass[v] == 0) {
                            firstPass[v] = pass;
                        }
                        finalPass[v] = pass;
                        before[v] = dist[v];
                    }
                }
            }
            if (!changed) {
                break; // Tablo sabitlendi: erken sonlandırma
            }
        }

        // 3) Negatif döngü kontrolü (V-1 turdan sonra hâlâ iyileşme varsa)
        if (passes == vCount - 1) {
            for (int e = 0; e < k; e++) {
                if (dist[eu[e]] != Double.POSITIVE_INFINITY && dist[eu[e]] + ew[e] < dist[ev[e]] - 1e-9) {
                    throw new IllegalStateException("Grafta negatif enerji döngüsü var; en kısa yol tanımsız.");
                }
            }
        }
        lastPassCount = passes;
        if (recordPasses) {
            Map<Integer, int[]> rec = new HashMap<>(vCount * 2);
            for (Map.Entry<Integer, Integer> en : indexOf.entrySet()) {
                int v = en.getValue();
                if (dist[v] != Double.POSITIVE_INFINITY) {
                    rec.put(en.getKey(), new int[]{firstPass[v], finalPass[v]});
                }
            }
            lastNodePasses = rec;
        }

        boolean found = dist[t] != Double.POSITIVE_INFINITY;
        RouteResult.PathData pd = found
                ? RouteResult.reconstruct(graph, id -> edgeObj[parent[indexOf.get(id)]], startId, targetId)
                : new RouteResult.PathData(Collections.emptyList(), Collections.emptyList(), 0, 0);

        long endTime = System.nanoTime();
        long memAfter = MemoryMeter.allocatedBytes();

        // "Taranan düğüm" = her turda tüm düğümler gözden geçirildiği için tur sayısı x V
        int scanned = (int) Math.min(Integer.MAX_VALUE, (long) passes * vCount);
        return new RouteResult(NAME, found, pd.path, pd.edges, pd.distanceKm, pd.energyKwh,
                scanned, relaxations, endTime - startTime, memAfter - memBefore);
    }

    /** Son çalıştırmada DP tablosunun sabitlenmesi için gereken tur sayısı. */
    public int getLastPassCount() {
        return lastPassCount;
    }
}
