import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Aşama 2 (Şarj Durakları ve Maliyet Optimizasyonu) algoritmalarının sonuç ve maliyet metrikleri.
 */
public class ChargingPlanResult {

    /**
     * Rota üzerindeki tek bir durağa ait batarya ve şarj işlem detayı.
     */
    public static class ChargingStop {
        private final int stationId;
        private final String stationName;
        private final boolean hasCharger;
        private final double unitPrice;
        private final double arrivalBatteryKwh;
        private final double chargedKwh;
        private final double departureBatteryKwh;
        private final double stopCostTl;

        public ChargingStop(
                int stationId,
                String stationName,
                boolean hasCharger,
                double unitPrice,
                double arrivalBatteryKwh,
                double chargedKwh,
                double departureBatteryKwh,
                double stopCostTl) {
            this.stationId = stationId;
            this.stationName = stationName;
            this.hasCharger = hasCharger;
            this.unitPrice = unitPrice;
            this.arrivalBatteryKwh = arrivalBatteryKwh;
            this.chargedKwh = chargedKwh;
            this.departureBatteryKwh = departureBatteryKwh;
            this.stopCostTl = stopCostTl;
        }

        public int getStationId() {
            return stationId;
        }

        public String getStationName() {
            return stationName;
        }

        public boolean hasCharger() {
            return hasCharger;
        }

        public double getUnitPrice() {
            return unitPrice;
        }

        public double getArrivalBatteryKwh() {
            return arrivalBatteryKwh;
        }

        public double getChargedKwh() {
            return chargedKwh;
        }

        public double getDepartureBatteryKwh() {
            return departureBatteryKwh;
        }

        public double getStopCostTl() {
            return stopCostTl;
        }
    }

    private final String algorithmName;
    private final boolean feasible;
    private final List<ChargingStop> stops;
    private final double totalCostTl;
    private final double totalChargedKwh;
    private final double finalBatteryKwh;
    private final long executionTimeNanos;
    private final long memoryUsedBytes;
    private final double[][] dpTable; // Yalnızca DP için: dp[i][b] (görselleştirme amaçlı), diğerlerinde null

    public ChargingPlanResult(
            String algorithmName,
            boolean feasible,
            List<ChargingStop> stops,
            double totalCostTl,
            double totalChargedKwh,
            double finalBatteryKwh,
            long executionTimeNanos,
            long memoryUsedBytes) {
        this(algorithmName, feasible, stops, totalCostTl, totalChargedKwh, finalBatteryKwh,
                executionTimeNanos, memoryUsedBytes, null);
    }

    public ChargingPlanResult(
            String algorithmName,
            boolean feasible,
            List<ChargingStop> stops,
            double totalCostTl,
            double totalChargedKwh,
            double finalBatteryKwh,
            long executionTimeNanos,
            long memoryUsedBytes,
            double[][] dpTable) {
        this.algorithmName = algorithmName;
        this.feasible = feasible;
        this.stops = stops != null ? Collections.unmodifiableList(stops) : Collections.emptyList();
        this.totalCostTl = totalCostTl;
        this.totalChargedKwh = totalChargedKwh;
        this.finalBatteryKwh = finalBatteryKwh;
        this.executionTimeNanos = executionTimeNanos;
        this.memoryUsedBytes = Math.max(0L, memoryUsedBytes);
        this.dpTable = dpTable;
    }

    /** DP tablosu: satır = rota üzerindeki istasyon, sütun = istasyondan ayrılırken batarya (kWh). */
    public double[][] getDpTable() {
        return dpTable;
    }

    public String getAlgorithmName() {
        return algorithmName;
    }

    public boolean isFeasible() {
        return feasible;
    }

    public List<ChargingStop> getStops() {
        return stops;
    }

    public double getTotalCostTl() {
        return totalCostTl;
    }

    public double getTotalChargedKwh() {
        return totalChargedKwh;
    }

    public double getFinalBatteryKwh() {
        return finalBatteryKwh;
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

    /**
     * Optimal DP maliyetine göre bu planın yüzde kaç daha pahalı olduğunu hesaplar.
     */
    public double calculateDeviationPercent(double optimalCostTl) {
        if (!feasible || optimalCostTl <= 1e-9) {
            return 0.0;
        }
        return ((this.totalCostTl - optimalCostTl) / optimalCostTl) * 100.0;
    }

    @Override
    public String toString() {
        return String.format(Locale.US,
                "[%s] Geçerli Plan: %s | Toplam Şarj: %.1f kWh | Toplam Maliyet: %.2f TL | Kalan Batarya: %.1f kWh | Süre: %.3f ms",
                algorithmName, feasible ? "EVET" : "HAYIR", totalChargedKwh, totalCostTl,
                finalBatteryKwh, getExecutionTimeMs());
    }
}