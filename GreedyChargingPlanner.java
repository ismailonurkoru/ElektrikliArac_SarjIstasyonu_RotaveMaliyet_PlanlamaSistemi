import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Algoritma 4: Açgözlü (Greedy) Şarj Planlayıcı.
 * Tasarım yaklaşımı: AÇGÖZLÜ — her istasyonda yalnızca YEREL bilgiye (bir sonraki şarj istasyonunun
 * fiyatına) bakarak karar verir, geri dönüp kararını düzeltmez.
 *
 * Kural (her şarjlı istasyon i için):
 *   - i, bir sonraki şarjlı istasyondan UCUZSA  -> depoyu doldur (ama varışa kalan enerjiden fazla alma).
 *   - i daha PAHALIYSA                          -> sadece bir sonraki şarjlı istasyona yetecek kadar al.
 *
 * Optimal sonucu GARANTİ ETMEZ: yalnızca bir sonraki istasyona baktığı için iki-üç istasyon ilerideki
 * çok daha ucuz bir fırsatı göremez. DP ile karşılaştırma bu farkı (çözüm kalitesi) ölçer.
 *
 * Ön hesaplama: önek toplamları (prefix sum) ve "bir sonraki şarjlı istasyon" dizisi O(K) sürede
 * hazırlanır; böylece her karar O(1) olur.
 *
 * Zaman karmaşıklığı : O(K)   (K = rota üzerindeki durak sayısı)
 * Bellek karmaşıklığı: O(K)
 */
public class GreedyChargingPlanner {

    public static final String NAME = "Greedy";

    public ChargingPlanResult planCharging(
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
        int currentBattery = Math.min(maxCap, Math.max(0, (int) Math.floor(initialBatteryKwh)));

        // Her yol segmenti için ayrıklaştırılmış (1 kWh adım) enerji tüketimi — DP ile aynı model
        int[] reqEnergy = new int[Math.max(0, n - 1)];
        for (int i = 0; i < n - 1; i++) {
            reqEnergy[i] = (int) Math.ceil(edges.get(i).getEnergyCostKwh() - 1e-9);
        }

        // prefix[i] = 0..i-1 segmentlerinin toplam tüketimi  -> enerji(i -> j) = prefix[j] - prefix[i]
        int[] prefix = new int[n];
        for (int i = 1; i < n; i++) {
            prefix[i] = prefix[i - 1] + reqEnergy[i - 1];
        }
        // nextCharger[i] = i'den sonraki ilk şarjlı istasyon (yoksa varış noktası n-1)
        int[] nextCharger = new int[n];
        int nc = n - 1;
        for (int i = n - 1; i >= 0; i--) {
            nextCharger[i] = nc;
            if (i < n - 1 && path.get(i).hasCharger()) {
                nc = i;
            }
        }

        List<ChargingPlanResult.ChargingStop> stops = new ArrayList<>();
        double totalCostTl = 0.0;
        double totalChargedKwh = 0.0;
        boolean feasible = true;

        for (int i = 0; i < n; i++) {
            StationNode currentStation = path.get(i);
            int arrivalBattery = currentBattery;
            int chargedHere = 0;

            if (i < n - 1) {
                int next = nextCharger[i];
                int energyToNextCharger = prefix[next] - prefix[i];
                int energyToDestination = prefix[n - 1] - prefix[i];

                // Bir sonraki şarj noktasına olan menzil tek depoyu aşıyorsa rota fiziksel olarak imkânsızdır
                if (energyToNextCharger > maxCap) {
                    feasible = false;
                    break;
                }

                if (currentStation.hasCharger()) {
                    boolean nextIsDestination = (next == n - 1);
                    boolean cheaperThanNext = currentStation.getUnitPrice() < path.get(next).getUnitPrice();

                    int targetBattery;
                    if (!nextIsDestination && cheaperThanNext) {
                        // Yerel olarak ucuz: doldur, ama varışa kalan enerjiden fazlasını alma
                        targetBattery = Math.min(maxCap, energyToDestination);
                    } else {
                        // Bir sonraki istasyon daha ucuz (veya sıradaki nokta varış): sadece yetecek kadar al
                        targetBattery = energyToNextCharger;
                    }
                    targetBattery = Math.max(currentBattery, targetBattery);

                    chargedHere = targetBattery - currentBattery;
                    currentBattery = targetBattery;
                    totalCostTl += chargedHere * currentStation.getUnitPrice();
                    totalChargedKwh += chargedHere;
                } else if (currentBattery < energyToNextCharger) {
                    feasible = false;
                    break;
                }
            }

            stops.add(new ChargingPlanResult.ChargingStop(
                    currentStation.getId(),
                    currentStation.getName(),
                    currentStation.hasCharger(),
                    currentStation.getUnitPrice(),
                    arrivalBattery,
                    chargedHere,
                    currentBattery,
                    chargedHere * currentStation.getUnitPrice()
            ));

            if (i < n - 1) {
                if (currentBattery < reqEnergy[i]) {
                    feasible = false;
                    break;
                }
                currentBattery -= reqEnergy[i];
            }
        }

        long endTime = System.nanoTime();
        long memAfter = MemoryMeter.allocatedBytes();

        if (!feasible) {
            return new ChargingPlanResult(NAME, false, Collections.emptyList(), Double.POSITIVE_INFINITY,
                    0.0, 0.0, endTime - startTime, memAfter - memBefore);
        }
        return new ChargingPlanResult(NAME, true, stops, totalCostTl, totalChargedKwh, currentBattery,
                endTime - startTime, memAfter - memBefore);
    }
}
