import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;

/**
 * Algoritmaların bellek kullanımını ölçen yardımcı sınıf.
 *
 * Önceki sürümde kullanılan {@code Runtime.totalMemory() - freeMemory()} farkı, çöp toplayıcı (GC)
 * ölçüm sırasında çalıştığında negatif / sıfır değer veriyordu (CSV'de 0.00 KB görülmesinin nedeni).
 *
 * Bu sınıf HotSpot/OpenJDK'nın {@code com.sun.management.ThreadMXBean#getCurrentThreadAllocatedBytes()}
 * sayacını kullanır: o anki iş parçacığının (thread) heap'te ayırdığı toplam bayt sayısı.
 * Algoritmadan önce ve sonra okunan değerlerin farkı = algoritmanın ayırdığı bellek miktarıdır.
 * GC'den etkilenmez ve tekrarlanabilir sonuç verir.
 *
 * Desteklenmeyen bir JVM'de güvenli yedek olarak Runtime farkı kullanılır.
 */
public final class MemoryMeter {

    private static final com.sun.management.ThreadMXBean BEAN;
    private static final boolean SUPPORTED;

    static {
        com.sun.management.ThreadMXBean bean = null;
        boolean ok = false;
        try {
            ThreadMXBean base = ManagementFactory.getThreadMXBean();
            if (base instanceof com.sun.management.ThreadMXBean sunBean
                    && sunBean.isThreadAllocatedMemorySupported()) {
                if (!sunBean.isThreadAllocatedMemoryEnabled()) {
                    sunBean.setThreadAllocatedMemoryEnabled(true);
                }
                bean = sunBean;
                ok = true;
            }
        } catch (Throwable ignored) {
            ok = false;
        }
        BEAN = bean;
        SUPPORTED = ok;
    }

    private MemoryMeter() {
    }

    /** Bu iş parçacığının şimdiye kadar ayırdığı toplam bayt (veya yedek yöntemle kullanılan heap). */
    public static long allocatedBytes() {
        if (SUPPORTED) {
            return BEAN.getCurrentThreadAllocatedBytes();
        }
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    public static boolean isPrecise() {
        return SUPPORTED;
    }

    public static String methodDescription() {
        return SUPPORTED
                ? "ThreadMXBean.getCurrentThreadAllocatedBytes() (iş parçacığı başına ayrılan heap baytı)"
                : "Runtime.totalMemory() - freeMemory() (yaklaşık)";
    }
}
