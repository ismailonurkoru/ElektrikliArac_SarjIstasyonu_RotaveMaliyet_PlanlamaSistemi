# BMT317 Algoritmalar Dönem Projesi Raporu

## Elektrikli Araç (EV) Rota ve Şarj Maliyeti Planlayıcı

| Hazırlayan | Öğrenci no |
|---|---|
| [Ad Soyad] | [Öğrenci no] |
| [Ad Soyad] | [Öğrenci no] |
| [Ad Soyad] | [Öğrenci no] |

**Dersin öğretim elemanı:** Doç. Dr. Adem Tekerek

---

## 1. Problem Tanımı ve Amaç

Elektrikli araçla şehirlerarası yola çıkan bir sürücünün iki kararı vardır: hangi yoldan gideceği ve nerede, ne kadar
şarj edeceği. İlk kararda toplam enerji tüketimi (kWh) en az olan rotayı arıyoruz. İkincisinde batarya yolda bitmemeli,
kapasite aşılmamalı ve istasyonların farklı birim fiyatlarına (TL/kWh) rağmen toplam şarj ücreti en düşük olmalı.
Elektrikli kargo filoları ve navigasyon uygulamaları da aynı iki problemle uğraşır.

Projede her alt problemi üç ayrı yöntemle çözdük. Yöntemleri doğruluk, çalışma süresi, bellek, çözüm kalitesi ve
ölçeklenebilirlik bakımından karşılaştırdık; sonuçlar masaüstü uygulamasından izlenebiliyor. Uygulama Java 21 ve üzeriyle
çalışır, arayüzü Swing ile yazılmıştır. Harici kütüphane kullanmadık.

---

## 2. Veri Modeli

| Kavram | Açıklama | Sınıf |
|---|---|---|
| Düğüm | Şarj istasyonu veya kavşak. Konum (x, y km), birim fiyat (TL/kWh) ve şarj ünitesi bilgisi taşır | `StationNode` |
| Kenar | Yönlü yol. Mesafe (km) ve enerji tüketimi (kWh) taşır | `RoadEdge` |
| Graf | Komşuluk listesi. A* sezgiseli için en küçük enerji / öklid mesafe oranını da tutar | `Graph` |

### 2.1 Test verileri

Türkiye ağı (`TurkeyMapData`) 57 istasyon ve 73 çift yönlü karayolu bağlantısından oluşur. İstasyonlar il merkezlerinde
ve otoyol üzerindedir, enlem ve boylamları gerçektir. Yol mesafesini kuş uçuşu uzaklığı 1,14 ile çarparak hesapladık;
bu katsayı karayolunun kıvrımlarını yaklaşık olarak karşılar. Tüketim 0,18 kWh/km alındı. Bilecik ve Burdur'da şarj
ünitesi yoktur. Bunu, aracın şarjsız bir noktadan geçmek zorunda kaldığı durumu deneyebilmek için bilerek böyle bıraktık.

Büyük ölçekli deneylerde `GraphGenerator` sınıfının ürettiği 100 ile 50.000 düğüm arasındaki sentetik ağları kullandık.
Üretim tohum (seed) değerine bağlı olduğu için aynı ağ her çalıştırmada yeniden elde edilir. Düğümler iki boyutlu
düzleme dağıtılır, uzamsal ızgara (spatial hashing) yardımıyla en yakın komşularına bağlanır ve Union-Find ile tek
bileşende birleştirilir. Kenar enerjisi mesafe × (0,16 ile 0,24 kWh/km arası) × (1,00 ile 1,25 arası trafik/eğim çarpanı)
formülüyle bulunur. Fiyatlar 6,50 ile 14,50 TL/kWh arasındadır; düğümlerin %80'inde şarj ünitesi vardır.

Her iki ağ türü de `# NODES` ve `# EDGES` bölümleri olan tek bir CSV dosyasına kaydedilip geri yüklenebilir.

### 2.2 Batarya modeli

Batarya seviyesi 1 kWh adımlarla ilerler ve her yol parçasının tüketimi yukarı yuvarlanır (`ceil`). Greedy, DP ve
Backtracking bu modeli ortak kullandığı için buldukları maliyetler doğrudan karşılaştırılabilir.

---

## 3. Kullanılan Algoritmalar

| # | Algoritma | Alt problem | Tasarım yaklaşımı | Dosya |
|---|---|---|---|---|
| 1 | Dijkstra | Rota bulma | Açgözlü (Greedy) | `DijkstraRouter.java` |
| 2 | A* | Rota bulma | Sezgisel (bilgili) arama | `AStarRouter.java` |
| 3 | Bellman-Ford | Rota bulma | Dinamik programlama | `BellmanFordRouter.java` |
| 4 | Greedy şarj planlayıcı | Şarj planlama | Açgözlü (Greedy) | `GreedyChargingPlanner.java` |
| 5 | DP şarj optimizasyonu | Şarj planlama | Dinamik programlama | `DPChargingOptimizer.java` |
| 6 | Backtracking (dal-sınır) | Şarj planlama (doğrulama) | Geri izleme | `BacktrackingChargingPlanner.java` |
|  | MinHeap | Öncelik kuyruğu | Veri yapısı (ikili yığın) | `MinHeap.java` |
|  | Union-Find | Graf bağlantılılığı | Veri yapısı | `GraphGenerator.java` |

Altı algoritma dört tasarım yaklaşımına dağılıyor: açgözlü, sezgisel arama, dinamik programlama ve geri izleme.

### 3.1 Dijkstra (açgözlü)

Algoritma her adımda kuyruktaki en düşük toplam enerjili düğümü kesinleştirir, ardından bu düğümün komşularını gevşetir
(relaxation). Kenar ağırlıkları negatif olmadığından kesinleşmiş bir düğümün mesafesi sonradan azalamaz. Açgözlü seçim
bu yüzden en iyi sonucu verir. Öncelik kuyruğu olarak kendi yazdığımız `MinHeap` sınıfını kullandık. Bir düğümün anahtarı
düştüğünde eski kayıt silinmez, kuyruktan çıktığında atlanır (lazy deletion).

### 3.2 A* (sezgisel arama)

Kuyruk anahtarı `f(n) = g(n) + h(n)` olur. Sezgisel fonksiyon şöyledir:

`h(n) = öklidMesafe(n, hedef) × min_e (enerji_e / öklid_e)`

Graf, her kenar eklendiğinde bu en küçük oranı günceller. Böylece her kenarda `enerji ≥ öklid × oran` sağlanır. Üçgen
eşitsizliği de kullanılınca `h` gerçek kalan maliyeti hiçbir zaman aşmaz (kabul edilebilir) ve tutarlı kalır. A* bu
sayede Dijkstra ile aynı enerjiyi bulur, aramayı hedefe yönelttiği için de daha az düğüm açar.

### 3.3 Bellman-Ford (dinamik programlama)

Alt problem, başlangıçtan `v` düğümüne en fazla `k` kenarla ulaşmanın en düşük enerjisidir ve `d_k(v)` ile gösterilir.

* Yineleme: `d_k(v) = min( d_{k-1}(v), min_{(u,v)∈E} d_{k-1}(u) + w(u,v) )`
* Başlangıç: `d_0(s) = 0`, diğer düğümler `∞`
* Cevap: `d_{V-1}(hedef)`

Kodda tabloyu tek boyutlu bir diziye indirdik. Bir turda hiçbir değer değişmezse döngü erken biter. V-1 turdan sonra
hâlâ iyileşme varsa program negatif döngü bildirir.

Bellman-Ford negatif ağırlıklı kenarlarda da doğru çalışır. Elektrikli araçlar yokuş aşağı giderken bataryaya enerji geri
kazandırabilir ve bu durum negatif kenar üretir. Böyle bir veriyle Dijkstra ve A* uygulamalarımız yanlış sonuç verebilir.

### 3.4 Greedy şarj planlayıcı (açgözlü)

Planlayıcı her şarjlı istasyonda yalnızca bir sonraki şarjlı istasyonun fiyatına bakar. Bulunduğu istasyon daha ucuzsa
bataryayı doldurur, ama varışa kadar gereken enerjiden fazlasını almaz. Daha pahalıysa ya da sıradaki nokta varışsa bir
sonraki noktaya yetecek kadar alır.

Önek toplamları ile "sonraki şarjlı istasyon" dizisi başta O(K) sürede hesaplanır, sonraki her karar O(1) sürer. Yöntem
iki üç istasyon ilerideki ucuz fiyatı göremediği için en ucuz planı garanti etmez.

İlk sürümde Greedy varıştan hemen önce bile bataryayı tamamen dolduruyor, kullanılmayacak enerjiye para ödüyordu.
Doldurma miktarını `min(kapasite, varışa kalan enerji)` ile sınırlayarak bu hatayı giderdik.

### 3.5 DP şarj optimizasyonu (dinamik programlama)

`dp[i][b]`, i. duraktan b kWh bataryayla ayrılmanın en düşük toplam maliyetidir (TL).

* Başlangıç: `dp[0][başlangıç şarjı] = 0`, diğer hücreler `∞`
* Şarj geçişi (durakta ünite varsa): `dp[i][b] = min(dp[i][b], dp[i][b-1] + fiyat_i)`
* Sürüş geçişi (`e_i` kWh harcanır, `b ≥ e_i`): `dp[i+1][b - e_i] = min(dp[i+1][b - e_i], dp[i][b])`
* Cevap: `min_b dp[K-1][b]`

Hangi durakta kaç kWh alındığını `chargedAtState` ve `prevDepartureBattery` tablolarını geriye doğru izleyerek çıkarıyoruz.

Problem dinamik programlamaya iki nedenle uygundur. i. duraktan b kWh ile ayrılmanın en ucuz yolu, bir önceki duraktan
uygun bir seviyeyle ayrılmanın en ucuz yolunu içerir (optimal alt yapı). Aynı (i, b) durumuna birçok farklı şarj
geçmişiyle ulaşılabilir (örtüşen alt problemler) ve DP bu durumların her birini bir kez hesaplar.

Uygulamanın "Dinamik Programlama" sekmesinde tablo ısı haritası olarak çizilir, seçilen kararlar üzerinde işaretlenir.

### 3.6 Backtracking (geri izleme ve dal-sınır)

Her şarjlı durakta ayrılış bataryasının alabileceği bütün değerler özyinelemeyle denenir. O ana kadar bulunan en iyi
maliyeti aşan dallar budanır, varışa kalan enerjiden fazla şarj hiç denenmez. Sonuç kesin olarak optimaldir ama süre
üstel büyür.

Bu algoritmayı gerçek planlama için kullanmıyoruz. Küçük örneklerde DP'nin bulduğu maliyeti denetler (T6 testi) ve durak
sayısı arttıkça kaba kuvvetin nerede tıkandığını gösterir (Deney 3).

---

## 4. Karmaşıklık Analizi

V düğüm sayısını, E kenar sayısını (yaklaşık 4,8·V), K rotadaki durak sayısını, B batarya kapasitesini (kWh) gösterir.

| Algoritma | Zaman | Bellek | Gerekçe |
|---|---|---|---|
| Dijkstra | O((V+E) log V) | O(V+E) | Her düğüm bir kez kesinleşir, her kenar bir kez gevşetilir; heap işlemi O(log V). Heap'te en fazla E+1 kayıt. |
| A* | O((V+E) log V) | O(V+E) | En kötü durumda Dijkstra ile aynı; pratikte daha az düğüm açar. h(n) O(1). |
| Bellman-Ford | O(V·E) (erken durmayla O(k·E)) | O(V+E) | En fazla V−1 tur, her turda E kenar. k = tablonun sabitlendiği tur sayısı. |
| Greedy şarj | O(K) | O(K) | Önek toplamı ve sonraki şarj istasyonu dizisi O(K); her durak O(1). |
| DP şarj | O(K·B) | O(K·B) | K × (B+1) hücre, her hücre O(1) geçişle doldurulur; 3 tablo tutulur. |
| Backtracking | O(B^K) | O(K) | Her durakta en fazla B+1 seçenek; özyineleme derinliği K. |
| MinHeap | O(log n) ekle/çıkar | O(n) | İkili yığında sift-up / sift-down ağaç yüksekliği kadar. |
| Union-Find | ≈ O(α(n)) | O(n) | Yol sıkıştırma ve rütbeye göre birleştirme. |

Bellek hesabını ölçümle de karşılaştırdık. 173 duraklı rotada, B = 60 iken DP 188,7 KB bellek ayırdı. Teorik değer
`173 × 61 × (8 + 4 + 4) bayt ≈ 169 KB`; aradaki fark dizi ve nesne başlıklarından gelir.

---

## 5. Doğruluk Testleri (`AlgorithmTests.java`)

Testler `java AlgorithmTests` komutuyla ya da uygulamadaki Sonuçlar sekmesinden çalıştırılır. Sekizi de geçti.

| Kod | Ne denetleniyor | Sonuç |
|---|---|---|
| T1 | `MinHeap`, 50 rastgele dizide her zaman en küçük anahtarı veriyor | Geçti |
| T2 | Elle hesaplanmış 5 düğümlü grafta üç algoritma da 0-1-2-3-4 yolunu ve 7 kWh değerini buluyor | Geçti |
| T3 | 120 rastgele sorguda Dijkstra, A* ve Bellman-Ford aynı enerjiyi buluyor | Geçti |
| T4 | Türkiye ağındaki 3.192 şehir çiftinin tamamında üç algoritma aynı enerjiyi buluyor | Geçti |
| T5 | Elle hesaplanmış şarj örneğinde DP 200 TL (optimal), Greedy 220 TL buluyor | Geçti |
| T6 | 301 rastgele rotada DP maliyeti Backtracking maliyetine eşit çıkıyor | Geçti |
| T7 | Üretilen planlar adım adım simüle ediliyor; batarya sıfırın altına inmiyor, kapasiteyi aşmıyor, şarjsız durakta şarj alınmıyor | Geçti |
| T8 | Bir yol parçası kapasiteden uzunsa üç şarj algoritması da planı geçersiz sayıyor | Geçti |

Performans deneyleri sırasında da denetim sürer. `BenchmarkRunner`, rota algoritmaları farklı enerji bulursa ya da DP
Greedy'den pahalı çıkarsa hata verip durur.

---

## 6. Kullanıcı Arayüzü

| Sekme | İçerik |
|---|---|
| 1. Genel Bakış | Problem, algoritmaların yaklaşımı ve Big-O değerleri, zorunlu şartların karşılandığı yerler |
| 2. Rota Planla | Kalkış, varış ve batarya seçimi, hazır senaryolar, haritada rota, şarj planı |
| 3. Karşılaştırma | Rota görünümünde Dijkstra, A* ve Bellman-Ford ile arama animasyonu; şarj görünümünde Greedy ve DP ile batarya grafiği |
| 4. Dinamik Programlama | DP tablosunun ısı haritası ve seçilen kararlar |
| 5. Sonuçlar | Özet, grafikler, tablolar, doğruluk testleri, deney koşulları |
| 6. Karmaşıklık | Big-O tablosu, gerekçeler, hazır fonksiyon açıklamaları |

Bir algoritma bütün ekranlarda aynı renkle gösterilir: Dijkstra turuncu, A* mavi, Bellman-Ford camgöbeği, Greedy kırmızı,
DP yeşil, Backtracking mor.

---

## 7. Deney Tasarımı ve Koşulları

| Parametre | Değer |
|---|---|
| Graf boyutları | 100, 1.000, 5.000, 10.000 ve 50.000 düğüm. Bağlantı için eklenen köprü istasyonlarıyla son ikisi 10.052 ve 50.150 olur |
| Graf tohumu | `42 + n` |
| Ana sorgu | Düğüm 0'dan (sol alt köşe) düğüm n-1'e (sağ üst köşe) |
| Kalite sorguları | Her ölçekte 10 rastgele başlangıç ve hedef çifti, tohum `7 × n` |
| Batarya | Kapasite 60 kWh, başlangıç 25 kWh, 1 kWh adım |
| Isınma | 2.000 düğümlü grafta 40 tekrar (JIT derlemesi için) |
| Süre ölçümü | `System.nanoTime()`, 3 ile 41 arasında tekrar, medyan değer. Backtracking tek kez çalıştırılır |
| Bellek ölçümü | `ThreadMXBean.getCurrentThreadAllocatedBytes()`, algoritma çalışırken heap'te ayrılan bayt |
| Deney 3 | K = 3 ile 40 arası durak, B = 30 kWh, yol parçası 3 ile 9 kWh arası, tohum 2026, Backtracking için 40 milyon düğüm sınırı |
| Deney 4 | 10.000 düğümlü grafta aynı rota, B = 40 ile 300 kWh arası |
| Ortam | Windows 11 (amd64), 16 mantıksal çekirdek, OpenJDK 25, en fazla 4.022 MB heap, ölçüm tarihi 11.12.2026 |

Belleği önceleri `Runtime.totalMemory() - freeMemory()` farkıyla ölçüyorduk. Ölçüm sırasında çöp toplayıcı devreye
girdiğinde 0,00 KB gibi anlamsız değerler çıkıyordu. Şimdiki `MemoryMeter` sınıfı ayrılan baytı saydığı için çöp
toplayıcıdan etkilenmiyor. Ortam bilgileri her deneyde `benchmark_conditions.txt` dosyasına yazılır.

---

## 8. Deneysel Sonuçlar

### 8.1 Deney 1: Rota algoritmalarının ölçeklenebilirliği

Enerji sütunu tektir, çünkü üç algoritma her ölçekte aynı değeri buldu.

| Düğüm | Kenar | Rota durağı | Enerji (kWh) | Dijkstra | A* | Bellman-Ford | B-F tur |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 502 | 15 | 30,25 | 0,012 ms | 0,014 ms | 0,012 ms | 9 |
| 1.000 | 4.792 | 55 | 101,14 | 0,242 ms | 0,263 ms | 0,313 ms | 31 |
| 5.000 | 24.196 | 120 | 233,01 | 1,36 ms | 1,60 ms | 3,23 ms | 63 |
| 10.052 | 48.554 | 173 | 330,48 | 3,16 ms | 3,70 ms | 9,40 ms | 88 |
| 50.150 | 242.948 | 383 | 738,60 | 33,9 ms | 33,1 ms | 100,3 ms | 188 |

| Düğüm | Dijkstra gevşetme | A* gevşetme | B-F gevşetme | Dijkstra bellek | A* bellek | B-F bellek |
|---:|---:|---:|---:|---:|---:|---:|
| 100 | 251 | 223 | 3.299 | 26 KB | 23 KB | 16 KB |
| 1.000 | 2.395 | 2.097 | 95.807 | 409 KB | 386 KB | 268 KB |
| 5.000 | 12.098 | 11.356 | 996.096 | 2,1 MB | 2,1 MB | 1,4 MB |
| 10.052 | 24.276 | 23.122 | 2.815.708 | 4,2 MB | 4,2 MB | 2,8 MB |
| 50.150 | 121.471 | 112.477 | 29.563.043 | 21,9 MB | 20,3 MB | 14,0 MB |

50.150 düğümde Bellman-Ford 29,6 milyon, Dijkstra 121 bin kenar gevşetmesi yaptı; oran yaklaşık 243. Süre farkı ise 3 kat
civarında kaldı. Bunda erken durmanın payı var: tablo, en kötü durumdaki 50.149 tur yerine 188 turda sabitlendi. Ayrıca
Bellman-Ford düz diziler üzerinde çok basit bir döngü çalıştırıyor.

A* köşeden köşeye sorguda Dijkstra'dan %5 ile %18 arasında daha az düğüm açtı. Hedef en uzak köşede olunca Dijkstra
grafın neredeyse tamamını dolaşıyor, A* için de kazanılacak yer pek kalmıyor. Rastgele seçilen 10 sorguda ortalama
tasarruf ölçeğe göre %53 ile %60 arasında. Düğüm sayısındaki bu azalma ana sorguda süreye yansımadı. A* 10.052 düğüme
kadar Dijkstra'dan biraz yavaş, 50.150 düğümde onunla yaklaşık aynı hızda çalıştı; sezgisel fonksiyonu hesaplamanın da
bir maliyeti var.

Bellekte sıra değişiyor. Dijkstra ile A* `HashMap` içinde `Integer` ve `Double` nesneleri tuttuğu için düz dizi kullanan
Bellman-Ford'dan fazla yer ayırdı. Üçünün belleği de graf boyutuyla yaklaşık doğru orantılı büyüdü.

### 8.2 Deney 2: Şarj planlamada çözüm kalitesi

Sapma, Greedy maliyetinin DP maliyetini yüzde kaç aştığını gösterir. İlk sapma sütunu ana sorguya, ortalama ve en büyük
sapma 10 rastgele sorguya aittir. "Greedy optimal" sütunu bu 10 sorgunun yüzde kaçında Greedy'nin en ucuz planı bulduğunu verir.

| Düğüm | Durak | Greedy (TL) | DP (TL) | Sapma | Ort. sapma (10 sorgu) | Maks. sapma | Greedy optimal | Greedy süre | DP süre |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 15 | 83,27 | 72,42 | +%15,0 | +%0,0 | +%0,0 | %100 | 0,0037 ms | 0,0029 ms |
| 1.000 | 55 | 933,67 | 702,72 | +%32,9 | +%15,9 | +%43,7 | %30 | 0,0006 ms | 0,011 ms |
| 5.000 | 120 | 2.401,82 | 1.811,26 | +%32,6 | +%26,7 | +%66,7 | %10 | 0,0014 ms | 0,023 ms |
| 10.052 | 173 | 3.496,55 | 2.727,32 | +%28,2 | +%20,5 | +%35,2 | %10 | 0,0029 ms | 0,052 ms |
| 50.150 | 383 | 8.117,77 | 6.158,35 | +%31,8 | +%26,5 | +%42,1 | %0 | 0,0054 ms | 0,086 ms |

1.000 düğüm ve üzerinde Greedy, rastgele sorgularda ortalama %16 ile %27 arasında daha pahalı plan üretti. 100 düğümlük
grafta 10 sorgunun hepsinde en ucuz planı buldu, 50.150 düğümde hiçbirinde bulamadı. Rota uzadıkça ileride daha ucuz bir
istasyon çıkma ihtimali artıyor ve Greedy bunu göremiyor.

DP aynı ölçeklerde Greedy'den 16 ile 19 kat yavaş. Yine de en uzun rotada 0,086 ms sürdüğü için bu fark uygulamada
hissedilmez.

Türkiye ağında fark daha küçük, çünkü fiyatlar birbirine yakın (7,60 ile 12,40 TL arası). Kapasite 60, başlangıç şarjı
20 kWh iken Rize-Edirne rotasında DP 2.283,40 TL, Greedy 2.336,40 TL buldu; Greedy 53 TL (%2,3) pahalı. Aynı ayarlarla plan
üretilebilen 3.185 şehir çiftinin 1.628'inde DP daha ucuz, kalan 1.557 çiftte iki yöntem aynı maliyeti veriyor.

### 8.3 Deney 3: DP neden gerekli?

| Durak (K) | DP süre | Backtracking süre | Backtracking aranan düğüm |
|---:|---:|---:|---:|
| 3 | 0,0006 ms | 0,0018 ms | 9 |
| 4 | 0,0008 ms | 0,0016 ms | 110 |
| 5 | 0,0008 ms | 0,0040 ms | 484 |
| 6 | 0,0010 ms | 0,058 ms | 9.440 |
| 7 | 0,0012 ms | 0,905 ms | 169.558 |
| 8 | 0,0013 ms | 6,89 ms | 1.172.420 |
| 9 | 0,0018 ms | 179,1 ms | 31.403.139 |
| 10 | 0,0019 ms | limit aşıldı | > 40.000.000 |
| 40 | 0,0065 ms | denenmedi | denenmedi |

Aranan düğüm sayısı her yeni durakta 4 ile 27 kat arasında arttı. Backtracking, budamaya rağmen 10 durakta 40 milyon
düğüm sınırına takıldı. Daha uzun rotalarda denemedik. DP 40 duraklı rotayı 0,0065 ms'de çözdü. Backtracking'in
tamamlayabildiği bütün örneklerde iki yöntem aynı maliyeti buldu.

### 8.4 Deney 4: Batarya kapasitesinin etkisi

| B (kWh) | DP süre | DP bellek | Greedy süre | DP (TL) | Greedy (TL) |
|---:|---:|---:|---:|---:|---:|
| 40 | 0,051 ms | 135 KB | 0,0028 ms | 2.815,61 | 3.528,67 |
| 60 | 0,065 ms | 189 KB | 0,0027 ms | 2.727,32 | 3.496,55 |
| 80 | 0,093 ms | 243 KB | 0,0030 ms | 2.691,50 | 3.488,37 |
| 100 | 0,054 ms | 297 KB | 0,0018 ms | 2.679,16 | 3.419,49 |
| 150 | 0,081 ms | 432 KB | 0,0018 ms | 2.656,93 | 3.343,46 |
| 200 | 0,106 ms | 567 KB | 0,0018 ms | 2.643,93 | 3.278,51 |
| 300 | 0,169 ms | 837 KB | 0,0020 ms | 2.622,03 | 3.058,86 |

Rota aynı kaldığı için K = 173 sabittir. B 40'tan 300'e, yani 7,5 katına çıkınca DP'nin belleği 6,2 katına çıktı ve her
adımda kapasiteyle doğrusal arttı. Oranın 7,5'in altında kalması B'den bağımsız sabit maliyetlerden kaynaklanıyor.

Süre 3,3 katına çıktı ama düzenli artmadı: B = 100 ölçümü B = 80'den kısa sürdü. Bütün değerler 0,2 ms'nin altında
olduğundan süre verisi O(K·B) büyümesini tek başına göstermeye yetmiyor. Bu deneyde bellek ölçümü daha güvenilir.

Kapasite büyüdükçe DP ucuz istasyonda daha çok enerji alabildiği için toplam ücret 2.815,61 TL'den 2.622,03 TL'ye indi.

---

## 9. Hazır Fonksiyonların Gerekçesi

Rota ve şarj algoritmalarının temel mantığı proje kapsamında kodlandı. İlk sürümdeki `java.util.PriorityQueue` yerine kendi
`MinHeap` sınıfımız kullanılıyor. Kalan hazır yapılar ve kullanılma nedenleri şunlar:

| Hazır yapı | Nerede | Gerekçe |
|---|---|---|
| `HashMap`, `HashSet` | Rota algoritmaları | Düğüm numarasını mesafeye ve ebeveyne eşler. CSV'den gelen graflarda numaralar ardışık olmayabildiği için dizi yerine ortalama O(1) erişimli tablo seçtik |
| `ArrayList`, `Collections.reverse` | Graf, yol kurma | Komşuluk listesini tutar; hedeften geriye doğru kurulan yolu O(K) sürede ters çevirir |
| `Arrays.fill`, `Arrays.sort` | DP, deneyler, testler | Tabloyu ∞ ile doldurur, medyanı ve testlerde beklenen sırayı bulur. Algoritmaların kararlarında sıralama yoktur |
| `List.sort` | `GraphGenerator` | Test verisi üretirken aday komşuları mesafeye göre sıralar. Ölçülen sürelere girmez |
| `System.nanoTime`, `ThreadMXBean` | Ölçüm | Süreyi ve belleği ölçer |
| Swing, Java2D, `HttpClient`, `ImageIO` | Arayüz | Ekranları ve grafikleri çizer, harita görüntülerini indirir |

---

## 10. Zorunlu Şartların Karşılanması (Yönerge, 5. Madde)

| Şart | Karşılandığı yer |
|---|---|
| Gerçek yaşam veya endüstri problemi | Elektrikli araçla şehirlerarası rota ve şarj maliyeti (Bölüm 1 ve 2) |
| En az 3 algoritma, en az 2 tasarım yaklaşımı | 6 algoritma, 4 yaklaşım (Bölüm 3) |
| Aynı alt problemin en az 2 yöntemle çözülmesi | Rota için Dijkstra, A* ve Bellman-Ford; şarj için Greedy, DP ve Backtracking (Bölüm 3 ve 8) |
| Big-O zaman ve bellek karmaşıklığı | Bölüm 4, sınıf açıklamaları ve uygulamanın Karmaşıklık sekmesi |
| Doğruluk, süre, çözüm kalitesi, ölçeklenebilirlik | 8 test (Bölüm 5) ve 4 deney (Bölüm 8) |
| Temel mantığın kodlanması, hazır fonksiyonların gerekçesi | Bölüm 9 |
| Test verisi, deney koşulları, uygulama, kod ve rapor | Bölüm 2.1 ve 7, `benchmark_*.csv`, `benchmark_conditions.txt`, kaynak kodu ve bu rapor |

---

## 11. Sınırlamalar ve Geliştirme Önerileri

Rota ile şarj planını ayrı ayrı çözüyoruz: önce en az enerjili rota bulunuyor, sonra o rota üzerinde en ucuz şarj planı
hesaplanıyor. DP'nin verdiği en düşük ücret bu yüzden yalnızca seçilen rota için geçerlidir. Bunun etkisini Türkiye ağında
60 kWh kapasite ve 20 kWh başlangıç şarjıyla ölçtük. 3.192 yönlü şehir çiftinin 115'inde başka bir rotanın şarj ücreti daha
düşük çıktı. 7 çiftte ise en az enerjili rota tamamlanamadı, oysa başka bir rotadan gidilebiliyordu. (Düğüm, batarya)
çiftini tek durum sayan ortak bir arama iki sorunu da çözer; bu projede uygulamadık.

Türkiye ağındaki yol mesafeleri yaklaşıktır, istasyon fiyatları da temsilidir. Enerji modeli sabit tüketim oranı kullanır;
hızın, sıcaklığın ve yüksekliğin etkisini hesaba katmaz. Yükseklik eklenirse negatif ağırlıklı kenarlar oluşabilir. Negatif
döngü bulunmadığı sürece rota için Bellman-Ford kullanılabilir.

Bataryayı 1 kWh'den küçük adımlara bölmek yuvarlama hatasını azaltır, DP'nin süresini ve belleğini ise aynı oranda büyütür.

---

## 12. Çalıştırma

IntelliJ IDEA'da `Main.java` dosyasını çalıştırmak yeterlidir. Komut satırından çalıştırmak için proje klasöründe:

```text
javac -encoding UTF-8 -d out *.java
java -cp out Main              # Arayüz
java -cp out AlgorithmTests    # Doğruluk testleri
java -cp out BenchmarkRunner   # Deneyler (CSV dosyalarını yeniden yazar)
```
