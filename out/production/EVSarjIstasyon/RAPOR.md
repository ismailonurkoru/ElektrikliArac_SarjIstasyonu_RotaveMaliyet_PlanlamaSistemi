# BMT317 Algoritmalar Dönem Projesi — Proje Raporu

## Elektrikli Araç (EV) Rota ve Şarj Maliyeti Planlayıcı

> **Not:** Bölüm 8'deki sayısal sonuçlar geliştirme ortamında (Linux, 2 çekirdek, OpenJDK 21) alınmıştır.
> Teslimden önce uygulamadaki **Sonuçlar → "Performans testini çalıştır"** butonuyla (veya
> `java BenchmarkRunner`) kendi bilgisayarınızda yeniden ölçüp tabloları `benchmark_*.csv` ve
> `benchmark_conditions.txt` dosyalarındaki değerlerle güncelleyin. Mutlak süreler donanıma göre değişir;
> algoritmalar arasındaki oranlar ve büyüme eğilimleri aynı kalır.

---

## 1. Problem Tanımı ve Amaç

Elektrikli araçla şehirlerarası yolculuk yapan bir sürücü iki soruyla karşılaşır:

1. **Hangi yoldan gitmeliyim?** — Toplam enerji tüketimi (kWh) en az olan rota.
2. **Nerede, ne kadar şarj etmeliyim?** — Batarya hiçbir yolda bitmeden, kapasiteyi aşmadan,
   istasyonların farklı birim fiyatları (TL/kWh) altında **toplam şarj ücretini en aza indiren** plan.

Bu iki alt problem gerçek hayatta bir arada çözülmesi gereken lojistik/enerji optimizasyonu problemleridir
(filo yönetimi, kargo elektrikli araçları, navigasyon uygulamaları).

**Amaç:** Her alt problemi farklı algoritma tasarım yaklaşımlarıyla çözmek, sonuçları doğruluk, çalışma süresi,
bellek, çözüm kalitesi ve ölçeklenebilirlik açısından karşılaştırmak ve bunu anlaşılır bir arayüzle sunmak.

**Programlama dili:** Java 21+ (Swing arayüz). Harici kütüphane kullanılmamıştır.

---

## 2. Veri Modeli

| Kavram | Açıklama | Sınıf |
|---|---|---|
| Düğüm | Şarj istasyonu veya kavşak: konum (x, y km), birim fiyat (TL/kWh), şarj ünitesi var/yok | `StationNode` |
| Kenar | Yönlü yol: mesafe (km), enerji tüketimi (kWh) | `RoadEdge` |
| Graf | Komşuluk listesi; A* sezgiseli için min(enerji / öklid mesafe) oranını tutar | `Graph` |

### 2.1 Test verileri

* **Gerçek Türkiye ağı (`TurkeyMapData`)** — 57 il/otoyol istasyonu, gerçek enlem/boylam, 73 çift yönlü karayolu
  bağlantısı. Yol mesafesi = kuş uçuşu × 1,14 (karayolu kıvrım katsayısı), tüketim 0,18 kWh/km.
  Bilecik ve Burdur bilerek "şarj ünitesi yok" olarak tanımlanmıştır (fizibilite senaryosu).
* **Sentetik ağlar (`GraphGenerator`)** — 100 ile 50.000 düğüm arası, **tohum (seed) değerli** dolayısıyla
  tekrarlanabilir. Düğümler 2B düzleme dağıtılır, uzamsal ızgara (spatial hashing) ile en yakın komşulara
  bağlanır, Union-Find ile tek bileşen haline getirilir. Kenar enerjisi:
  `mesafe × (0,16–0,24 kWh/km) × (1,00–1,25 trafik/eğim)`, fiyatlar 6,50–14,50 TL/kWh, düğümlerin %80'inde
  şarj ünitesi vardır.
* **CSV içe/dışa aktarım** — Her ağ `# NODES` / `# EDGES` bölümlü tek bir CSV dosyasına kaydedilip yüklenebilir.

### 2.2 Batarya modeli

Batarya 1 kWh adımlarla ayrıklaştırılır; her yol segmentinin tüketimi yukarı yuvarlanır (`ceil`).
Greedy, DP ve Backtracking **aynı modeli** kullanır, böylece maliyetleri birebir karşılaştırılabilir.

---

## 3. Kullanılan Algoritmalar

| # | Algoritma | Alt problem | Tasarım yaklaşımı | Dosya |
|---|---|---|---|---|
| 1 | Dijkstra | Rota bulma | Açgözlü (Greedy) | `DijkstraRouter.java` |
| 2 | A* | Rota bulma | Sezgisel (bilgili) arama | `AStarRouter.java` |
| 3 | Bellman-Ford | Rota bulma | **Dinamik programlama** | `BellmanFordRouter.java` |
| 4 | Greedy şarj planlayıcı | Şarj planlama | Açgözlü (Greedy) | `GreedyChargingPlanner.java` |
| 5 | DP şarj optimizasyonu | Şarj planlama | **Dinamik programlama** | `DPChargingOptimizer.java` |
| 6 | Backtracking (dal-sınır) | Şarj planlama (doğrulama) | Geri izleme | `BacktrackingChargingPlanner.java` |
| – | MinHeap | Öncelik kuyruğu | Veri yapısı (ikili yığın) | `MinHeap.java` |
| – | Union-Find | Graf bağlantılılığı | Veri yapısı | `GraphGenerator.java` |

**Toplam:** 6 algoritma, 4 farklı tasarım yaklaşımı. **Aynı alt problem birden fazla yöntemle** çözülmüştür:
rota bulma 3 yöntemle, şarj planlama 3 yöntemle.

### 3.1 Dijkstra (Açgözlü)

Başlangıçtan itibaren, kuyruktaki en düşük toplam enerjiye sahip düğüm her adımda **kesinleştirilir**;
komşularının mesafeleri "gevşetilir" (relaxation). Kenar ağırlıkları negatif olmadığı için kesinleşen bir
düğümün mesafesi bir daha azalamaz — açgözlü seçim global optimumu verir.
Öncelik kuyruğu olarak kendi yazdığımız `MinHeap` kullanılır (tembel silme / lazy deletion).

### 3.2 A* (Sezgisel arama)

Kuyruk anahtarı `f(n) = g(n) + h(n)`'dir. Sezgisel fonksiyon:
`h(n) = öklidMesafe(n, hedef) × min_e (enerji_e / öklid_e)`.
Graf her kenar eklenirken bu en küçük oranı günceller; dolayısıyla her kenar için
`enerji ≥ öklid × oran` olur ve üçgen eşitsizliğinden `h` hem **kabul edilebilir** (gerçek kalan maliyeti asla
aşmaz) hem **tutarlıdır**. Bu sayede A* Dijkstra ile aynı optimal enerjiyi bulur, ama aramayı hedefe yönlendirdiği
için daha az düğüm açar.

### 3.3 Bellman-Ford (Dinamik programlama)

* **Alt problem:** `d_k(v)` = başlangıçtan `v`'ye **en fazla k kenar** kullanarak ulaşmanın minimum enerjisi.
* **Yineleme:** `d_k(v) = min( d_{k-1}(v), min_{(u,v)∈E} d_{k-1}(u) + w(u,v) )`
* **Başlangıç:** `d_0(s) = 0`, diğerleri `∞`. **Cevap:** `d_{V-1}(hedef)`.
* Tablo tek boyutlu diziye indirgenir; bir turda hiçbir değer değişmezse erken durulur.
* V-1 turdan sonra hâlâ iyileşme varsa negatif döngü bildirilir.
* Dijkstra'dan farkı: **negatif ağırlıklarla da doğru çalışır.** Gerçek EV'lerde yokuş aşağı rejeneratif frenleme
  negatif enerji (bataryaya geri kazanım) üretebilir; o senaryoda yalnızca Bellman-Ford doğru kalır.

### 3.4 Greedy şarj planlayıcı (Açgözlü)

Her şarjlı istasyonda yalnızca **bir sonraki şarjlı istasyonun fiyatına** bakılır:

* Buradaki fiyat bir sonrakinden **ucuzsa** → bataryayı doldur (ama varışa kalan enerjiden fazla alma).
* **Pahalıysa** veya sıradaki nokta varışsa → yalnızca bir sonraki şarj noktasına yetecek kadar al.

Önek toplamları ve "sonraki şarjlı istasyon" dizisi bir kez O(K)'de hesaplandığı için her karar O(1)'dir.
Yerel karar verdiği için iki-üç istasyon ilerideki çok daha ucuz fırsatları göremez: **optimal sonuç garanti değildir.**

> İlk sürümdeki bir hata düzeltildi: Greedy, varıştan hemen önce bile "bir sonraki istasyondan ucuzum" diyerek
> depoyu tamamen dolduruyor ve varışta kullanılmayan enerjiye para ödüyordu. Artık doldurma miktarı
> `min(kapasite, varışa kalan enerji)` ile sınırlıdır.

### 3.5 DP şarj optimizasyonu (Dinamik programlama)

* **Durum:** `dp[i][b]` = i. duraktan **b kWh** bataryayla **ayrılmanın** minimum toplam maliyeti (TL).
* **Başlangıç:** `dp[0][başlangıç şarjı] = 0`, diğerleri `∞`.
* **Geçiş 1 – şarj** (ünite varsa): `dp[i][b] = min(dp[i][b], dp[i][b-1] + fiyat_i)`
* **Geçiş 2 – sürüş** (`e_i` kWh harcanır): `dp[i+1][b - e_i] = min(dp[i+1][b - e_i], dp[i][b])`, `b ≥ e_i`
* **Cevap:** `min_b dp[K-1][b]`; her duraktaki şarj miktarı geri izleme tablolarından (`chargedAtState`,
  `prevDepartureBattery`) çıkarılır.
* **Optimal alt yapı:** i. duraktan b ile ayrılmanın en ucuz yolu, (i-1). duraktan bir b' ile ayrılmanın en ucuz
  yolunu içerir. **Örtüşen alt problemler:** aynı (i, b) durumuna çok farklı şarj geçmişlerinden ulaşılır; DP her
  durumu bir kez hesaplar.

Arayüzdeki **"Dinamik Programlama"** sekmesi bu tabloyu ısı haritası olarak gösterir ve seçilen optimal kararları
tablo üzerinde işaretler.

### 3.6 Backtracking (Geri izleme + dal-sınır)

Her şarjlı durakta ayrılış bataryasının tüm olası değerlerini özyinelemeli olarak dener. O ana kadarki en iyi
maliyetten pahalı dallar budanır (bound); varışa kalan enerjiden fazla şarj denenmez. Sonuç kesin optimaldir, ancak
süre üsteldir. Projede iki amaçla kullanılır:

1. **Doğruluk kanıtı:** küçük örneklerde DP'nin maliyeti Backtracking ile birebir aynı mı? (Test T6)
2. **DP'nin gerekliliği:** durak sayısı arttıkça üstel büyümeyi deneysel olarak göstermek (Deney 3).

---

## 4. Karmaşıklık Analizi

Semboller: **V** düğüm, **E** kenar (≈ 4,8·V), **K** rotadaki durak sayısı, **B** batarya kapasitesi (kWh).

| Algoritma | Zaman | Bellek | Gerekçe |
|---|---|---|---|
| Dijkstra | O((V+E) log V) | O(V+E) | Her düğüm bir kez kesinleşir, her kenar bir kez gevşetilir; heap işlemi O(log V). Heap'te en fazla E+1 kayıt. |
| A* | O((V+E) log V) | O(V+E) | En kötü durumda Dijkstra ile aynı; pratikte daha az düğüm açar. h(n) O(1). |
| Bellman-Ford | O(V·E) (erken durmayla O(k·E)) | O(V+E) | En fazla V−1 tur, her turda E kenar. k = tablonun sabitlendiği tur sayısı. |
| Greedy şarj | O(K) | O(K) | Önek toplamı + sonraki şarj istasyonu dizisi O(K); her durak O(1). |
| DP şarj | O(K·B) | O(K·B) | K × (B+1) hücre, her hücre O(1) geçişle doldurulur; 3 tablo. |
| Backtracking | O(B^K) | O(K) | Her durakta en fazla B+1 seçenek; özyineleme derinliği K. |
| MinHeap | O(log n) ekle/çıkar | O(n) | İkili yığında sift-up / sift-down ağaç yüksekliği kadar. |
| Union-Find | ≈ O(α(n)) | O(n) | Yol sıkıştırma + rütbeye göre birleştirme. |

Deneysel doğrulama: DP belleği 173 durak ve B = 60 için **188,7 KB**; teorik hesap
`173 × 61 × (8 + 4 + 4) bayt ≈ 169 KB` + nesne/dizi başlıkları ile örtüşür. B arttıkça DP süresi ve belleği
**doğrusal** büyür (Deney 4).

---

## 5. Doğruluk Testleri (`AlgorithmTests.java`)

Harici kütüphane gerektirmez: `java AlgorithmTests` veya arayüzde **Sonuçlar → Doğruluk testleri**.

| Kod | Test | Sonuç |
|---|---|---|
| T1 | MinHeap 50 rastgele dizide her zaman en küçüğü veriyor | Geçti |
| T2 | Elle hesaplanmış 5 düğümlü grafta 3 algoritma beklenen yolu (0→1→2→3→4, 7 kWh) buluyor | Geçti |
| T3 | 120 rastgele sorguda Dijkstra = A* = Bellman-Ford | Geçti |
| T4 | Türkiye ağında **3.192 şehir çiftinin tamamında** 3 algoritma aynı enerjiyi buluyor | Geçti |
| T5 | Elle hesaplanmış şarj örneği: DP = 200 TL (optimal), Greedy = 220 TL | Geçti |
| T6 | 300+ rastgele rotada DP maliyeti = Backtracking (kaba kuvvet) maliyeti → **DP optimaldir** | Geçti |
| T7 | Üretilen tüm planlar simülasyonda geçerli (batarya < 0 veya > kapasite yok, şarjsız durakta şarj yok) | Geçti |
| T8 | Segment > kapasite olduğunda tüm algoritmalar "geçersiz" diyor | Geçti |

Ayrıca `BenchmarkRunner` her ölçekte üç rota algoritmasının aynı enerjiyi bulduğunu ve DP'nin Greedy'den asla
pahalı olmadığını kontrol eder; ihlal olursa deney hata vererek durur.

---

## 6. Kullanıcı Arayüzü

| Sekme | İçerik |
|---|---|
| 1 · Genel Bakış | Problem ve 3 adımlı çözüm akışı; iki alt problem ve algoritmaları (yaklaşım + Big-O); yönerge şartları kontrol listesi; tıklanabilir sunum rehberi; ayrıntılı karmaşıklık analizi ve hazır fonksiyon gerekçeleri |
| 2 · Rota Planla | Kalkış/varış ve batarya seçimi; tek tıkla hazır senaryolar; harita üzerinde rota ve şarj durakları; özet kutuları; durak durak plan |
| 3 · Algoritma Karşılaştırması | Dijkstra / A* / Bellman-Ford kartları; Dijkstra ve A*'ın düğümleri işleme sırasını gösteren arama animasyonu; taranan düğüm, gevşetme, süre, bellek çubukları; Greedy / DP kartları ve batarya grafiği; sade Türkçe yorum |
| 4 · Dinamik Programlama | DP tablosunun ısı haritası, optimal karar yolu, yinelemenin açıklaması |
| 5 · Sonuçlar | **Özet:** büyük rakamlarla 4 ana bulgu ve iki "algoritma karnesi" (en iyi değer yeşil, tek cümlelik öneri); **Grafikler:** her grafiğin altında "Ne görüyoruz?" cümlesi; tablolar, doğruluk testleri, deney koşulları |

Her algoritmanın tüm uygulamada tek bir rengi vardır (Dijkstra turuncu, A* mavi, Bellman-Ford camgöbeği,
Greedy kırmızı, DP yeşil, Backtracking mor). Renkler renk körlüğü ayrımı açısından doğrulanmış bir paletten seçildi.

---

## 7. Deney Tasarımı ve Koşulları

| Parametre | Değer |
|---|---|
| Graf boyutları | 100, 1.000, 5.000, 10.000, 50.000 düğüm (bağlantı için eklenen köprü istasyonlarıyla 10.052 ve 50.150) |
| Graf tohumu | `42 + n` (her ölçek tekrarlanabilir) |
| Ana sorgu | Düğüm 0 (sol-alt köşe) → düğüm n−1 (sağ-üst köşe) — en uzun rotalardan biri |
| Kalite sorguları | Her ölçekte 10 rastgele (başlangıç, hedef) çifti, tohum `7 × n` |
| Batarya | Kapasite 60 kWh, başlangıç 25 kWh, 1 kWh ayrıklaştırma |
| Isınma | 2.000 düğümlü grafta 40 tekrar (JIT derlemesi) |
| Süre ölçümü | `System.nanoTime()`, 5–41 tekrar, **medyan** raporlanır |
| Bellek ölçümü | `ThreadMXBean.getCurrentThreadAllocatedBytes()` — algoritmanın çalıştığı süre boyunca heap'te ayırdığı bayt (GC'den etkilenmez) |
| Deney 3 | K = 3…40 durak, B = 30 kWh, segment 3–9 kWh, tohum 2026; Backtracking 40 milyon düğüm limiti |
| Deney 4 | 10.000 düğümlü grafta aynı rota, B = 40…300 kWh |
| Ortam (bu rapordaki sayılar) | Linux, 2 çekirdek, OpenJDK 21 — kendi ortamınız `benchmark_conditions.txt`'ye otomatik yazılır |

> Önceki sürümde bellek `Runtime.totalMemory() − freeMemory()` ile ölçülüyordu; ölçüm sırasında çöp toplayıcı
> çalıştığında **0,00 KB** gibi anlamsız değerler çıkıyordu. Yeni `MemoryMeter` sınıfı bu sorunu giderir.

---

## 8. Deneysel Sonuçlar

### 8.1 Deney 1 — Rota algoritmalarının ölçeklenebilirliği

| Düğüm | Kenar | Rota durağı | Enerji (kWh, 3'ü de aynı) | Dijkstra | A* | Bellman-Ford | B-F tur |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 502 | 15 | 30,25 | 0,047 ms | 0,050 ms | 0,172 ms | 9 |
| 1.000 | 4.792 | 55 | 101,14 | 0,71 ms | 0,69 ms | 2,05 ms | 31 |
| 5.000 | 24.196 | 120 | 233,01 | 5,3 ms | 4,6 ms | 16,3 ms | 63 |
| 10.052 | 48.554 | 173 | 330,48 | 6,3 ms | 11,8 ms | 33,0 ms | 88 |
| 50.150 | 242.948 | 383 | 738,60 | 61,5 ms | 65,7 ms | 168,8 ms | 188 |

| Düğüm | Dijkstra gevşetme | A* gevşetme | B-F gevşetme | Dijkstra bellek | A* bellek | B-F bellek |
|---:|---:|---:|---:|---:|---:|---:|
| 100 | 251 | 223 | 3.299 | 33 KB | 30 KB | 24 KB |
| 1.000 | 2.395 | 2.097 | 95.807 | 487 KB | 453 KB | 346 KB |
| 5.000 | 12.098 | 11.356 | 996.096 | 2,1 MB | 2,4 MB | 1,8 MB |
| 10.052 | 24.276 | 23.122 | 2.815.708 | 4,9 MB | 4,3 MB | 3,6 MB |
| 50.150 | 121.471 | 112.477 | 29.563.043 | 21,9 MB | 20,3 MB | 17,8 MB |

**Yorum:**

* Üç algoritma **her ölçekte aynı optimal enerjiyi** buldu (doğruluk).
* **Bellman-Ford** 50.150 düğümde Dijkstra'nın ~243 katı kenar gevşetmesi yapıyor (29,6 milyon vs 121 bin):
  O(V·E) ile O((V+E) log V) arasındaki fark. Erken durma sayesinde V−1 = 50.149 yerine yalnızca **188 turda**
  sabitlendi; bu yüzden gerçek süre farkı ~3 kat ile sınırlı kaldı (bellek erişimi düz dizilerde, döngü çok basit).
* **A*** köşeden köşeye sorguda Dijkstra'dan yalnızca %5–18 daha az düğüm açtı: hedef grafın en uzak ucunda
  olduğunda Dijkstra zaten neredeyse tüm grafı taramak zorunda. **Rastgele sorgularda** ise A* ortalama
  **%53–60 daha az düğüm** taradı (Deney 2'deki 10 sorgu). Sezgisel tahminin hesaplama maliyeti nedeniyle süre
  kazancı düğüm kazancından küçüktür.
* Dijkstra/A*'ın belleği HashMap kutulama (`Integer`, `Double`) nedeniyle Bellman-Ford'un düz dizilerinden biraz
  fazladır; üçü de O(V+E) ile doğrusal büyür.

### 8.2 Deney 2 — Şarj planlama: çözüm kalitesi

| Düğüm | Durak | Greedy (TL) | DP (TL) | Sapma | Ort. sapma (10 sorgu) | Maks. sapma | Greedy'nin optimal olduğu sorgu oranı | Greedy süre | DP süre |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 15 | 83,27 | 72,42 | +%15,0 | +%0,0 | +%0,0 | %100 | 0,010 ms | 0,020 ms |
| 1.000 | 55 | 933,67 | 702,72 | +%32,9 | +%15,9 | +%43,7 | %30 | 0,036 ms | 0,070 ms |
| 5.000 | 120 | 2.401,82 | 1.811,26 | +%32,6 | +%26,7 | +%66,7 | %10 | 0,012 ms | 0,287 ms |
| 10.052 | 173 | 3.496,55 | 2.727,32 | +%28,2 | +%20,5 | +%35,2 | %10 | 0,013 ms | 0,238 ms |
| 50.150 | 383 | 8.117,77 | 6.158,35 | +%31,8 | +%26,5 | +%42,1 | %0 | 0,027 ms | 0,272 ms |

**Yorum:**

* DP **her durumda** en düşük maliyeti buldu; Greedy uzun rotalarda ortalama **%20–27 daha pahalı**.
* Rota uzadıkça Greedy'nin optimumu bulma olasılığı düşüyor (%100 → %0): fiyat farkı fırsatlarının sayısı
  durak sayısıyla artıyor ve "sadece bir sonraki istasyona bakma" stratejisi bunları kaçırıyor.
* Bedeli süre: DP, Greedy'den 2–23 kat yavaş — ama mutlak olarak **1 ms'nin altında**. Bu problem boyutunda
  optimal çözümün maliyeti ihmal edilebilir.
* Gerçek Türkiye ağında fiyatlar (7,60–12,40 TL) birbirine yakın olduğu için fark küçüktür: örn. Rize → Edirne
  rotasında DP 2.283,40 TL, Greedy 2.336,40 TL (53 TL, %2,3 tasarruf); 3.185 geçerli şehir çiftinin 1.628'inde DP
  daha ucuz, kalanında Greedy de optimal.

### 8.3 Deney 3 — Üstel vs polinom: DP neden gerekli?

| Durak (K) | DP süre | Backtracking süre | Backtracking aranan düğüm |
|---:|---:|---:|---:|
| 3 | 0,001 ms | 0,06 ms | 9 |
| 5 | 0,001 ms | 0,18 ms | 484 |
| 6 | 0,001 ms | 2,4 ms | 9.440 |
| 7 | 0,002 ms | 2,9 ms | 169.558 |
| 8 | 0,005 ms | 32,8 ms | 1.172.420 |
| 9 | 0,005 ms | 402,7 ms | 31.403.139 |
| 10 | 0,006 ms | limit aşıldı | > 40.000.000 |
| 40 | 0,010 ms | — | — |

**Yorum:** Aranan düğüm sayısı her ek durakta ~4–27 kat artıyor (O(B^K)). Backtracking dal-sınır budamasına
rağmen **10 durakta** pratik olarak çözülemez hale gelirken DP 40 durakta bile 0,01 ms'de bitiyor. Çözülebilen
tüm K değerlerinde iki yöntem **aynı maliyeti** buldu. Bu, dinamik programlamanın örtüşen alt problemleri bir kez
çözmesinin somut faydasıdır.

### 8.4 Deney 4 — Batarya kapasitesinin etkisi (DP'nin O(K·B) olduğunun doğrulanması)

| B (kWh) | DP süre | DP bellek | Greedy süre | DP (TL) | Greedy (TL) |
|---:|---:|---:|---:|---:|---:|
| 40 | 0,050 ms | 135 KB | 0,013 ms | 2.815,61 | 3.528,67 |
| 60 | 0,071 ms | 189 KB | 0,010 ms | 2.727,32 | 3.496,55 |
| 100 | 0,104 ms | 297 KB | 0,012 ms | 2.679,16 | 3.419,49 |
| 200 | 0,189 ms | 567 KB | 0,012 ms | 2.643,93 | 3.278,51 |
| 300 | 0,275 ms | 837 KB | 0,012 ms | 2.622,03 | 3.058,86 |

**Yorum:** K sabitken (173 durak) DP'nin süresi ve belleği B ile **doğrusal** artıyor (B 7,5 kat → bellek 6,2 kat,
süre 5,5 kat; sabit ek maliyetler nedeniyle tam 7,5 değil). Greedy'nin süresi B'den bağımsız (O(K)). Büyük batarya
DP'ye daha fazla esneklik verdiği için optimal maliyet düşüyor.

---

## 9. Hazır Fonksiyonların Gerekçesi

Yönerge gereği tüm algoritmaların temel mantığı tarafımızdan kodlanmıştır. Önceki sürümde kullanılan
`java.util.PriorityQueue` yerine kendi `MinHeap` sınıfımız yazılmıştır.

| Hazır yapı | Nerede | Gerekçe |
|---|---|---|
| `HashMap`, `HashSet` | Dijkstra, A* | Düğüm id → mesafe/ebeveyn eşlemesi. CSV'den yüklenen graflarda id'ler ardışık olmayabileceği için dizi yerine ortalama O(1) erişimli hash tablosu. Algoritmanın karar mantığını değiştirmez. |
| `ArrayList`, `Collections.reverse` | Graf, yol kurma | Komşuluk listesi; yolun ebeveyn zincirinden geriye kurulup O(K)'de ters çevrilmesi. |
| `Arrays.fill`, `Arrays.sort` | DP, benchmark, testler | DP tablosunu ∞ ile doldurma; medyan süre hesabı ve test beklentileri. Algoritmaların karar mantığında sıralama kullanılmaz. |
| `List.sort` | `GraphGenerator` | Test verisi üretirken aday komşuları mesafeye göre sıralama — ölçülen algoritmalara dahil değil. |
| `System.nanoTime`, `ThreadMXBean` | Ölçüm | Süre ve bellek ölçümü. |
| Swing, Java2D, `HttpClient`, `ImageIO` | Arayüz | Yalnızca arayüz, grafiklerin çizimi ve harita karolarının indirilmesi. Grafikler dahil hiçbir harici kütüphane yok. |

---

## 10. Yönerge 5. Madde — Zorunlu Şartların Karşılanması

| Şart | Karşılandığı yer |
|---|---|
| Gerçek yaşam / endüstriyel problem | EV şehirlerarası rota + şarj maliyeti; gerçek Türkiye ağı (Bölüm 1–2) |
| En az 3 algoritma, en az 2 tasarım yaklaşımı | 6 algoritma, 4 yaklaşım: Açgözlü, Sezgisel arama, Dinamik programlama, Geri izleme (Bölüm 3) |
| Aynı alt problem en az 2 yöntemle | Rota: Dijkstra / A* / Bellman-Ford. Şarj: Greedy / DP / Backtracking (Bölüm 3, 8) |
| Big-O zaman ve uygun durumlarda bellek | Bölüm 4, her sınıfın başındaki açıklama, arayüzde 5. sekme |
| Doğruluk, süre, çözüm kalitesi, ölçeklenebilirlik | Bölüm 5 (8 test), Bölüm 8 (4 deney, 100–50.000 düğüm) |
| Temel mantık öğrencilerce kodlandı; hazırlar gerekçeli | Bölüm 9 |
| Test verisi ve deney koşulları belgeli; uygulama + kod + rapor | Bölüm 2.1, 7; `benchmark_*.csv`, `benchmark_conditions.txt`; bu rapor |

---

## 11. Sınırlamalar ve Geliştirme Önerileri

* Türkiye ağındaki yol mesafeleri kuş uçuşu × 1,14 ile yaklaşık hesaplanmıştır; istasyon fiyatları temsilidir.
* Enerji modeli sabit tüketim oranı kullanır; hız, sıcaklık ve yükseklik etkileri modellenmemiştir.
  Yükseklik eklendiğinde negatif ağırlıklı kenarlar oluşabilir — bu durumda Bellman-Ford doğrudan kullanılabilir.
* Batarya 1 kWh adımla ayrıklaştırılmıştır; daha ince adım DP'nin doğruluğunu artırır, maliyeti O(K·B)'ye göre büyür.
* Rota ve şarj planı iki aşamada çözülür (önce en az enerjili rota, sonra o rotada en ucuz şarj). Durum uzayını
  (düğüm, batarya) olarak genişleten tek aşamalı bir DP/Dijkstra, daha uzun ama daha ucuz istasyonlardan geçen
  rotaları da değerlendirebilir.

---

## 12. Çalıştırma

```text
# IntelliJ IDEA: Main.java -> Run
# Komut satırı (proje klasöründe):
javac -encoding UTF-8 -d out *.java
java -cp out Main              # Arayüz
java -cp out AlgorithmTests    # Doğruluk testleri
java -cp out BenchmarkRunner   # Deneyleri çalıştırıp CSV dosyalarını üretir
```
