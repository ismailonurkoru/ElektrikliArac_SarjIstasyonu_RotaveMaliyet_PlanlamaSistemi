import java.util.Locale;

/**
 * Harita üzerindeki her bir şarj istasyonunu veya yol kavşağını temsil eden düğüm modeli.
 * 2D düzlem koordinatları (x, y) A* algoritmasının Öklid sezgisel fonksiyonunda kullanılır.
 */
public class StationNode {
    private final int id;
    private final String name;
    private final double x;
    private final double y;
    private final double unitPrice;   // TL/kWh cinsinden birim şarj ücreti
    private final boolean hasCharger; // İstasyonda aktif şarj ünitesi bulunma durumu

    public StationNode(int id, String name, double x, double y, double unitPrice, boolean hasCharger) {
        if (unitPrice < 0.0) {
            throw new IllegalArgumentException("Birim şarj fiyatı negatif olamaz: " + unitPrice);
        }
        this.id = id;
        this.name = name;
        this.x = x;
        this.y = y;
        this.unitPrice = unitPrice;
        this.hasCharger = hasCharger;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getUnitPrice() {
        return unitPrice;
    }

    public boolean hasCharger() {
        return hasCharger;
    }

    /**
     * Bu düğüm ile hedef düğüm arasındaki kuş uçuşu (Öklid) mesafeyi km cinsinden hesaplar.
     */
    public double distanceTo(StationNode other) {
        double dx = this.x - other.x;
        double dy = this.y - other.y;
        return Math.hypot(dx, dy);
    }

    @Override
    public String toString() {
        return String.format(Locale.US,
                "StationNode{id=%d, name='%s', pos=(%.2f, %.2f), price=%.2f TL/kWh, charger=%s}",
                id, name, x, y, unitPrice, hasCharger ? "VAR" : "YOK");
    }
}