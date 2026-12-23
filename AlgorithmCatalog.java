import java.awt.Color;
import java.util.List;

/**
 * Projedeki tüm algoritmaların tek bir yerde tutulan özet bilgileri (arayüz ve rapor bu listeyi kullanır).
 */
public final class AlgorithmCatalog {

    public static final class Info {
        public final String name;
        public final Color color;
        public final String problem;
        public final String approach;
        public final String time;
        public final String memory;
        public final String optimality;
        public final String summary;
        public final String sourceFile;

        Info(String name, Color color, String problem, String approach, String time, String memory,
             String optimality, String summary, String sourceFile) {
            this.name = name;
            this.color = color;
            this.problem = problem;
            this.approach = approach;
            this.time = time;
            this.memory = memory;
            this.optimality = optimality;
            this.summary = summary;
            this.sourceFile = sourceFile;
        }
    }

    public static final Info DIJKSTRA = new Info(
            "Dijkstra", UiTheme.C_DIJKSTRA, "Rota bulma", "Açgözlü (Greedy)",
            "O((V+E) log V)", "O(V+E)", "Optimal",
            "Her adımda en düşük enerjili düğümü kesinleştirir. Negatif olmayan ağırlıklarda optimaldir.",
            "DijkstraRouter.java");
    public static final Info ASTAR = new Info(
            "A*", UiTheme.C_ASTAR, "Rota bulma", "Sezgisel arama",
            "O((V+E) log V)", "O(V+E)", "Optimal (h kabul edilebilir)",
            "f(n) = g(n) + h(n). Hedefe olan tahmini enerjiyle aramayı yönlendirir, daha az düğüm tarar.",
            "AStarRouter.java");
    public static final Info BELLMAN = new Info(
            "Bellman-Ford", UiTheme.C_BELLMAN, "Rota bulma", "Dinamik programlama",
            "O(V·E)", "O(V+E)", "Optimal (negatif kenarda da)",
            "d<sub>k</sub>(v) = min( d<sub>k−1</sub>(v), d<sub>k−1</sub>(u) + w(u,v) ). Tablo sabitlenince durur.",
            "BellmanFordRouter.java");
    public static final Info GREEDY = new Info(
            "Greedy", UiTheme.C_GREEDY, "Şarj planlama", "Açgözlü (Greedy)",
            "O(K)", "O(K)", "Yaklaşık (garanti yok)",
            "Sadece bir sonraki istasyonun fiyatına bakar: ucuzsa doldurur, pahalıysa yetecek kadar alır.",
            "GreedyChargingPlanner.java");
    public static final Info DP = new Info(
            "Dinamik Programlama", UiTheme.C_DP, "Şarj planlama", "Dinamik programlama",
            "O(K·B)", "O(K·B)", "Optimal",
            "dp[i][b] = i. duraktan b kWh ile ayrılmanın en düşük maliyeti. Tüm rotayı birlikte optimize eder.",
            "DPChargingOptimizer.java");
    public static final Info BACKTRACK = new Info(
            "Backtracking", UiTheme.C_BACKTRACK, "Şarj planlama (doğrulama)", "Geri izleme + dal-sınır",
            "O(B^K)", "O(K)", "Optimal (yalnız küçük K)",
            "Tüm şarj kombinasyonlarını dener. DP'nin optimal olduğunu test eder; üstel büyümeyi gösterir.",
            "BacktrackingChargingPlanner.java");

    public static final List<Info> ALL = List.of(DIJKSTRA, ASTAR, BELLMAN, GREEDY, DP, BACKTRACK);

    private AlgorithmCatalog() {
    }
}
