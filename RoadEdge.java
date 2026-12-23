import java.util.Locale;

/**
 * İki istasyon düğümü arasındaki yönlü yol segmentini ve enerji tüketim maliyetini temsil eder.
 */
public class RoadEdge {
    private final int sourceId;
    private final int targetId;
    private final double distanceKm;    // Gerçek karayolu mesafesi (km)
    private final double energyCostKwh; // Eğim ve trafik katsayısı dahil enerji tüketimi (kWh)

    public RoadEdge(int sourceId, int targetId, double distanceKm, double energyCostKwh) {
        if (distanceKm < 0.0 || energyCostKwh < 0.0) {
            throw new IllegalArgumentException("Mesafe ve enerji maliyeti negatif olamaz.");
        }
        this.sourceId = sourceId;
        this.targetId = targetId;
        this.distanceKm = distanceKm;
        this.energyCostKwh = energyCostKwh;
    }

    public int getSourceId() {
        return sourceId;
    }

    public int getTargetId() {
        return targetId;
    }

    public double getDistanceKm() {
        return distanceKm;
    }

    public double getEnergyCostKwh() {
        return energyCostKwh;
    }

    @Override
    public String toString() {
        return String.format(Locale.US,
                "RoadEdge{%d -> %d, dist=%.2f km, energy=%.2f kWh}",
                sourceId, targetId, distanceKm, energyCostKwh);
    }
}