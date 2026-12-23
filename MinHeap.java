/**
 * Öğrenciler tarafından kodlanmış ikili (binary) min-heap öncelik kuyruğu.
 *
 * Dijkstra ve A* algoritmalarında Java'nın hazır {@code java.util.PriorityQueue} sınıfı yerine
 * kullanılır. Her eleman bir (düğüm id, anahtar) çiftidir; anahtar Dijkstra için g(n),
 * A* için f(n) = g(n) + h(n) değeridir.
 *
 * "Lazy deletion" (tembel silme) yöntemi kullanılır: bir düğümün anahtarı azaldığında eski kayıt
 * silinmez, yeni kayıt eklenir; kuyruktan çıkan eski kayıtlar algoritma tarafından
 * "kapalı küme" kontrolüyle atlanır. Bu, decrease-key işlemine gerek bırakmaz.
 *
 * Karmaşıklık:
 *   push    : O(log M)   (M = kuyruktaki kayıt sayısı, en fazla E + 1)
 *   popMin  : O(log M)
 *   peek    : O(1)
 *   Bellek  : O(M)
 */
public class MinHeap {
    private int[] ids;
    private double[] keys;
    private int size;

    public MinHeap() {
        this(64);
    }

    public MinHeap(int initialCapacity) {
        int cap = Math.max(4, initialCapacity);
        ids = new int[cap];
        keys = new double[cap];
        size = 0;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }

    /** Yeni (id, anahtar) çiftini ekler ve yukarı doğru eleyerek (sift-up) heap özelliğini korur. */
    public void push(int id, double key) {
        if (size == ids.length) {
            grow();
        }
        int i = size++;
        ids[i] = id;
        keys[i] = key;
        siftUp(i);
    }

    /** En küçük anahtarlı kaydın anahtarını döndürür (kuyruktan çıkarmadan). */
    public double peekKey() {
        if (size == 0) {
            throw new IllegalStateException("Heap boş.");
        }
        return keys[0];
    }

    /** En küçük anahtarlı kaydın düğüm id'sini kuyruktan çıkarır. */
    public int popMin() {
        if (size == 0) {
            throw new IllegalStateException("Heap boş.");
        }
        int minId = ids[0];
        size--;
        if (size > 0) {
            ids[0] = ids[size];
            keys[0] = keys[size];
            siftDown(0);
        }
        return minId;
    }

    private void siftUp(int i) {
        int id = ids[i];
        double key = keys[i];
        while (i > 0) {
            int parent = (i - 1) >>> 1;
            if (keys[parent] <= key) {
                break;
            }
            ids[i] = ids[parent];
            keys[i] = keys[parent];
            i = parent;
        }
        ids[i] = id;
        keys[i] = key;
    }

    private void siftDown(int i) {
        int id = ids[i];
        double key = keys[i];
        int half = size >>> 1;
        while (i < half) {
            int child = 2 * i + 1;
            int right = child + 1;
            if (right < size && keys[right] < keys[child]) {
                child = right;
            }
            if (key <= keys[child]) {
                break;
            }
            ids[i] = ids[child];
            keys[i] = keys[child];
            i = child;
        }
        ids[i] = id;
        keys[i] = key;
    }

    private void grow() {
        int newCap = ids.length * 2;
        int[] newIds = new int[newCap];
        double[] newKeys = new double[newCap];
        System.arraycopy(ids, 0, newIds, 0, size);
        System.arraycopy(keys, 0, newKeys, 0, size);
        ids = newIds;
        keys = newKeys;
    }
}
