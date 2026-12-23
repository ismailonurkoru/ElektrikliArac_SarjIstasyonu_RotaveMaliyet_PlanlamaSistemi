import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Algoritma 6: Geri İzleme (Backtracking) ile Kesin Şarj Planı — Dal ve Sınır (Branch and Bound) budamalı.
 * Tasarım yaklaşımı: GERİ İZLEME / KABA KUVVET ARAMA.
 *
 * Her şarjlı durakta "kaç kWh ile ayrılayım?" sorusunun TÜM olası cevaplarını özyinelemeli olarak dener.
 * Bulunan en iyi maliyetten daha pahalıya giden dallar budanır (bound). Sonuç kesin optimaldir.
 *
 * Projedeki rolü:
 *   1) DOĞRULUK TESTİ: Küçük örneklerde DP'nin bulduğu maliyetin gerçekten optimal olduğunu kanıtlar
 *      (AlgorithmTests).
 *   2) DP'NİN NEDEN GEREKLİ OLDUĞUNU GÖSTERİR: Aynı alt problemleri tekrar tekrar çözdüğü için
 *      durak sayısı arttıkça süre üstel büyür; DP ise O(K·B)'de kalır (BenchmarkRunner deney 3).
 *
 * Zaman karmaşıklığı : O(B^K) en kötü durum (her durakta B+1 seçenek). Budama pratikte azaltır ama üstel kalır.
 * Bellek karmaşıklığı: O(K)  (özyineleme yığını + mevcut/en iyi karar dizileri)
 */
public class BacktrackingChargingPlanner {

    public static final String NAME = "Backtracking";

    private final long nodeLimit;
    private long exploredNodes;
    private boolean aborted;

    // Arama sırasında kullanılan alanlar
    private List<StationNode> path;
    private int[] req;
    private int[] remainingToDest;
    private int maxCap;
    private int[] currentDeparture;
    private int[] bestDeparture;
    private double bestCost;

    /** @param nodeLimit aranacak en fazla düğüm sayısı (aşılırsa arama durdurulur, sonuç "aborted"). */
    public BacktrackingChargingPlanner(long nodeLimit) {
        this.nodeLimit = nodeLimit;
    }

    public BacktrackingChargingPlanner() {
        this(Long.MAX_VALUE);
    }

    public ChargingPlanResult planCharging(RouteResult route, double maxBatteryKwh, double initialBatteryKwh) {
        if (route == null || !route.isFound() || route.getPath().isEmpty()) {
            throw new IllegalArgumentException("Geçerli bir rota sağlanmalıdır.");
        }
        long memBefore = MemoryMeter.allocatedBytes();
        long startTime = System.nanoTime();

        path = route.getPath();
        List<RoadEdge> edges = route.getEdges();
        int n = path.size();
        maxCap = (int) Math.floor(maxBatteryKwh);
        int initCap = Math.min(maxCap, Math.max(0, (int) Math.floor(initialBatteryKwh)));

        req = new int[Math.max(0, n - 1)];
        for (int i = 0; i < n - 1; i++) {
            req[i] = (int) Math.ceil(edges.get(i).getEnergyCostKwh() - 1e-9);
        }
        remainingToDest = new int[n];
        for (int i = n - 2; i >= 0; i--) {
            remainingToDest[i] = remainingToDest[i + 1] + req[i];
        }

        currentDeparture = new int[n];
        bestDeparture = null;
        bestCost = Double.POSITIVE_INFINITY;
        exploredNodes = 0;
        aborted = false;

        search(0, initCap, 0.0);

        List<ChargingPlanResult.ChargingStop> stops = new ArrayList<>();
        double totalCharged = 0.0;
        int finalBattery = 0;
        boolean feasible = bestDeparture != null;
        if (feasible) {
            int arrival = initCap;
            for (int i = 0; i < n; i++) {
                StationNode st = path.get(i);
                int depart = (i < n - 1) ? bestDeparture[i] : arrival;
                int charged = depart - arrival;
                totalCharged += charged;
                stops.add(new ChargingPlanResult.ChargingStop(st.getId(), st.getName(), st.hasCharger(),
                        st.getUnitPrice(), arrival, charged, depart, charged * st.getUnitPrice()));
                if (i < n - 1) {
                    arrival = depart - req[i];
                } else {
                    finalBattery = depart;
                }
            }
        }

        long endTime = System.nanoTime();
        long memAfter = MemoryMeter.allocatedBytes();
        return new ChargingPlanResult(NAME, feasible,
                feasible ? stops : Collections.emptyList(),
                feasible ? bestCost : Double.POSITIVE_INFINITY,
                totalCharged, finalBattery, endTime - startTime, memAfter - memBefore);
    }

    /**
     * @param i        şu anki durak indeksi
     * @param arrival  bu durağa varış bataryası (kWh)
     * @param cost     şimdiye kadarki toplam maliyet (TL)
     */
    private void search(int i, int arrival, double cost) {
        if (aborted) {
            return;
        }
        if (++exploredNodes > nodeLimit) {
            aborted = true;
            return;
        }
        int n = path.size();
        if (i == n - 1) {
            if (cost < bestCost) {
                bestCost = cost;
                bestDeparture = currentDeparture.clone();
            }
            return;
        }
        StationNode st = path.get(i);
        int minDepart = Math.max(arrival, req[i]);
        // Varışa kalan enerjiden fazlasını almak asla daha ucuz olamaz (fiyatlar >= 0) -> üst sınır
        int maxDepart = st.hasCharger() && i < n - 1 ? Math.min(maxCap, Math.max(arrival, remainingToDest[i])) : arrival;
        if (minDepart > maxDepart) {
            return; // Bu daldan bir sonraki durağa ulaşılamaz: geri dön (backtrack)
        }
        for (int depart = minDepart; depart <= maxDepart; depart++) {
            double newCost = cost + (depart - arrival) * st.getUnitPrice();
            if (newCost >= bestCost) {
                break; // Sınır (bound): daha fazla şarj daha da pahalı, kalan dalları buda
            }
            currentDeparture[i] = depart;
            search(i + 1, depart - req[i], newCost);
        }
    }

    public long getExploredNodes() {
        return exploredNodes;
    }

    public boolean wasAborted() {
        return aborted;
    }
}
