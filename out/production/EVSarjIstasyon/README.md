# EV Rota & Şarj Planlayıcı — BMT317 Algoritmalar Dönem Projesi

Elektrikli araçla şehirlerarası yolculukta **en az enerji harcayan rotayı** ve o rotada **en ucuz şarj planını**
bulan, algoritmaları karşılaştıran Java (Swing) uygulaması. Ayrıntılı açıklama, karmaşıklık analizi ve deney
sonuçları için **[RAPOR.md](RAPOR.md)** dosyasına bakın.

## Çalıştırma

* **IntelliJ IDEA:** `Main.java` → Run
* **Komut satırı:**
  ```text
  javac -encoding UTF-8 -d out *.java
  java -cp out Main              # Arayüz
  java -cp out AlgorithmTests    # 8 doğruluk testi
  java -cp out BenchmarkRunner   # 4 deney -> benchmark_*.csv + benchmark_conditions.txt
  ```

## Algoritmalar

| Alt problem | Algoritma | Yaklaşım | Zaman |
|---|---|---|---|
| Rota bulma | Dijkstra | Açgözlü | O((V+E) log V) |
| Rota bulma | A* | Sezgisel arama | O((V+E) log V) |
| Rota bulma | Bellman-Ford | Dinamik programlama | O(V·E) |
| Şarj planlama | Greedy | Açgözlü | O(K) |
| Şarj planlama | Dinamik Programlama | Dinamik programlama | O(K·B) |
| Şarj planlama (doğrulama) | Backtracking | Geri izleme + dal-sınır | O(B^K) |

## Dosyalar

| Dosya | Görev |
|---|---|
| `StationNode`, `RoadEdge`, `Graph` | Veri modeli (komşuluk listesi) |
| `MinHeap` | Kendi yazdığımız öncelik kuyruğu (Dijkstra / A*) |
| `DijkstraRouter`, `AStarRouter`, `BellmanFordRouter` | Rota algoritmaları → `RouteResult` |
| `GreedyChargingPlanner`, `DPChargingOptimizer`, `BacktrackingChargingPlanner` | Şarj algoritmaları → `ChargingPlanResult` |
| `GraphGenerator`, `TurkeyMapData` | Sentetik (tohumlu) ve gerçek Türkiye test verisi, CSV içe/dışa aktarım |
| `MemoryMeter` | Algoritma başına ayrılan bellek ölçümü |
| `AlgorithmTests` | Doğruluk testleri |
| `BenchmarkRunner` | Deneyler ve CSV çıktıları |
| `AlgorithmCatalog` | Algoritmaların özet bilgileri (arayüz için) |
| `EvPlannerGUI`, `OverviewPage`, `ComparePage`, `DpTablePage`, `BenchmarkPanel` | Arayüz sekmeleri |
| `ComplexityPage`, `SearchAnimationPanel` | Karmaşıklık sekmesi, üç rota algoritmasının arama animasyonu |
| `ChargeAnimationPanel` | Greedy ve DP şarj planı animasyonu |
| `TurkeyMapPanel`, `Charts`, `UiTheme`, `PlanSnapshot` | Harita, grafikler, tema, hesaplama sonucu |
