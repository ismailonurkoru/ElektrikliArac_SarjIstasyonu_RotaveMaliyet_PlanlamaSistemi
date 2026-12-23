import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Algoritma 5: Dinamik Programlama (DP) ile Küresel Şarj Maliyeti Optimizasyonu.
 * Tasarım yaklaşımı: DİNAMİK PROGRAMLAMA (tabulation / aşağıdan-yukarı tablo doldurma).
 *
 * Problem: A* ile bulunan rota üzerindeki K durakta, her durakta ne kadar şarj alınacağına karar ver;
 *          batarya hiçbir yolda 0'ın altına düşmesin, kapasiteyi (B) aşmasın, toplam ücret (TL) minimum olsun.
 *
 * Durum       : dp[i][b] = i. duraktan b kWh batarya ile AYRILMANIN minimum toplam maliyeti (TL)
 * Başlangıç   : dp[0][başlangıçŞarjı] = 0, diğer tüm durumlar = +∞
 * Geçiş 1     : (şarj — yalnızca şarj ünitesi olan durakta)
 *               dp[i][b] = min( dp[i][b],  dp[i][b-1] + fiyat(i) )        -> 1 kWh daha almak
 * Geçiş 2     : (sürüş — i'den i+1'e e(i) kWh harcanır)
 *               dp[i+1][b - e(i)] = min( dp[i+1][b - e(i)],  dp[i][b] )    (b >= e(i))
 * Cevap       : min_b dp[K-1][b]
 * Geri izleme : chargedAtState / prevDepartureBattery tabloları ile her duraktaki şarj miktarı çıkarılır.
 *
 * Optimal alt yapı: i. duraktan b kWh ile ayrılmanın en ucuz yolu, (i-1). duraktan bir b' ile ayrılmanın
 * en ucuz yolunu içerir. Örtüşen alt problemler: aynı (i, b) durumuna çok farklı şarj geçmişinden
 * ulaşılabilir; DP her durumu bir kez hesaplar. (Üstel kaba kuvvet aramasıyla karşılaştırma için
 * bkz. BacktrackingChargingPlanner.)
 *
 * Zaman karmaşıklığı : O(K · B)   (B = batarya kapasitesi, 1 kWh adım)
 * Bellek karmaşıklığı: O(K · B)   (dp + iki geri izleme tablosu)
 */
public class DPChargingOptimizer {

    public static final String NAME = "Dinamik Programlama";

    public ChargingPlanResult optimizeCharging(
            RouteResult route,
            double maxBatteryKwh,
            double initialBatteryKwh) {
        if (route == null || !route.isFound() || route.getPath().isEmpty()) {
            throw new IllegalArgumentException("Geçerli bir rota sağlanmalıdır.");
        }

        long memBefore = MemoryMeter.allocatedBytes();
        long startTime = System.nanoTime();

        List<StationNode> path = route.getPath();
        List<RoadEdge> edges = route.getEdges();
        int n = path.size();

        int maxCap = (int) Math.floor(maxBatteryKwh);
        int initCap = Math.min(maxCap, Math.max(0, (int) Math.floor(initialBatteryKwh)));

        int[] reqEnergy = new int[edges.size()];
        for (int i = 0; i < edges.size(); i++) {
            reqEnergy[i] = (int) Math.ceil(edges.get(i).getEnergyCostKwh() - 1e-9);
        }

        // dp[i][b]: i. istasyondan b kWh batarya ile ayrılırken ulaşılan minimum kümülatif maliyet (TL)
        double[][] dp = new double[n][maxCap + 1];
        // chargedAtState[i][b]: i. istasyonda b seviyesine ulaşmak için satın alınan kWh miktarı
        int[][] chargedAtState = new int[n][maxCap + 1];
        // prevDepartureBattery[i][b]: i. istasyona varış bataryasını oluşturan (i-1). istasyon çıkış bataryası
        int[][] prevDepartureBattery = new int[n][maxCap + 1];

        for (int i = 0; i < n; i++) {
            Arrays.fill(dp[i], Double.POSITIVE_INFINITY);
            Arrays.fill(prevDepartureBattery[i], -1);
        }

        dp[0][initCap] = 0.0;

        for (int i = 0; i < n; i++) {
            StationNode station = path.get(i);

            // 1. Aşama: İstasyonda şarj ünitesi varsa (+1 kWh adım geçişleriyle) şarj miktarını optimize et
            if (station.hasCharger() && i < n - 1) {
                double price = station.getUnitPrice();
                for (int b = 1; b <= maxCap; b++) {
                    if (!Double.isInfinite(dp[i][b - 1])) {
                        double candidateCost = dp[i][b - 1] + price;
                        if (candidateCost < dp[i][b]) {
                            dp[i][b] = candidateCost;
                            chargedAtState[i][b] = chargedAtState[i][b - 1] + 1;
                        }
                    }
                }
            }

            // 2. Aşama: Bir sonraki istasyona sürüş geçişi (reqEnergy[i] tüketimi)
            if (i < n - 1) {
                int req = reqEnergy[i];
                for (int b = req; b <= maxCap; b++) {
                    if (!Double.isInfinite(dp[i][b])) {
                        int nextArrivalBattery = b - req;
                        if (dp[i][b] < dp[i + 1][nextArrivalBattery]) {
                            dp[i + 1][nextArrivalBattery] = dp[i][b];
                            chargedAtState[i + 1][nextArrivalBattery] = 0;
                            prevDepartureBattery[i + 1][nextArrivalBattery] = b;
                        }
                    }
                }
            }
        }

        // Varış istasyonunda en düşük toplam maliyeti veren son batarya seviyesini seç
        int bestFinalBattery = -1;
        double minTotalCost = Double.POSITIVE_INFINITY;
        for (int b = 0; b <= maxCap; b++) {
            if (dp[n - 1][b] < minTotalCost) {
                minTotalCost = dp[n - 1][b];
                bestFinalBattery = b;
            }
        }

        if (bestFinalBattery == -1 || Double.isInfinite(minTotalCost)) {
            long endTime = System.nanoTime();
            long memAfter = MemoryMeter.allocatedBytes();
            return new ChargingPlanResult(
                    NAME,
                    false,
                    Collections.emptyList(),
                    Double.POSITIVE_INFINITY,
                    0.0,
                    0.0,
                    endTime - startTime,
                    memAfter - memBefore
            );
        }

        // Geriye iz sürme (Backtracking) ile her istasyondaki kesin şarj kararını çıkar
        List<ChargingPlanResult.ChargingStop> stops = new ArrayList<>(n);
        int currDepartureBattery = bestFinalBattery;
        double totalChargedKwh = 0.0;

        for (int i = n - 1; i >= 0; i--) {
            StationNode station = path.get(i);
            int chargedHere = chargedAtState[i][currDepartureBattery];
            int arrivalBattery = currDepartureBattery - chargedHere;
            double stopCost = chargedHere * station.getUnitPrice();
            totalChargedKwh += chargedHere;

            stops.add(new ChargingPlanResult.ChargingStop(
                    station.getId(),
                    station.getName(),
                    station.hasCharger(),
                    station.getUnitPrice(),
                    arrivalBattery,
                    chargedHere,
                    currDepartureBattery,
                    stopCost
            ));

            if (i > 0) {
                currDepartureBattery = prevDepartureBattery[i][arrivalBattery];
            }
        }
        Collections.reverse(stops);

        long endTime = System.nanoTime();
        long memAfter = MemoryMeter.allocatedBytes();

        return new ChargingPlanResult(
                NAME,
                true,
                stops,
                minTotalCost,
                totalChargedKwh,
                bestFinalBattery,
                endTime - startTime,
                memAfter - memBefore,
                dp
        );
    }
}