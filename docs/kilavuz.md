# Yapı Atölyesi kullanım kılavuzu

[Kurulum ve MCP bağlantısı](../README.md)


B tuşu artık Rehber, Malzemeler, Şablonlar ve Ayarlar sekmelerini açar. Rehber ekranı etkin yapının izometrik blok önizlemesini ve ilerlemesini gösterir. Malzemeler eski adım ve eksik blok ekranını korur.

- Şablonlar: etkin planı isim ve etiketle kaydet, ara, favorile, düzenle, çoğalt, yükle ve çift onayla sil. Favoriler başta, diğerleri son kullanım sırasındadır. Geçmiş sekmesi profilin eski MCP planlarını salt okunur gösterir; Kopyala ile kişisel şablona alınabilir.
- JSON içe aktarmak için plan dosyasını Şablonlar ekranına bırak. Dışa aktar düğmesi dosyayı `~/.yapi-rehberi/exports` klasörüne yazar.
- Şablonlar bütün profillerde ortak olan `~/.yapi-rehberi/templates` klasöründedir. Şablon yüklemek önceki etkin planı geçmişe ekler; V ile yeni başlangıç seçilmelidir.
- N ile yapının bir köşesine, sonra karşı köşesine bakıp tekrar N'ye bas. En fazla 64 blokluk kenarlar ve 131072 hücre seçilebilir; alan yüklenmiş olmalıdır. Hava, sıvılar, modlu bloklar, blok varlıkları, yataklar, kapılar ve çift slab atlanır. Merdiven yönü, yarım blok ve uygun kütük ekseni korunur; diğer özel blok durumları ve varlık verileri kopyalanmaz. Dünya değiştirilmez.
- Ayarlar: akıllı veya klasik sıra, minimal veya ayrıntılı HUD ve hologram yoğunluğu (1/12/40/80/160). Akıllı sıra bakış, mesafe, erişim, destek, envanter ve yakın katmanları hesaba katar; blokları kendiliğinden yerleştirmez.

### 0.9.0 arayüz yenilemesi

Grafit panel, sol menü, sıralanabilir şablon tablosu ve sağ detay alanı. Arama, favoriler, yapı türü filtresi ve geçmiş korunur. Önizlemeler gerçek plan verisinden üretilir; hazır planlarla eşleşen mevcut yüksek çözünürlüklü renderlar da kullanılabilir. İçe aktar ekranında dosya yolu girilebilir veya JSON bırakılabilir. İlerleme ekranı mevcut hedefleri ve tamamlanan blokları gösterir. Küçük pencere ve yüksek GUI ölçeğinde menü daha kompakt hale gelir.

### 0.9.1 — Vulkan ve saydam hologramlar

Yapı Atölyesi'nin özel yazı ve simgeleri doğrusal filtreleme ile çizilir; oyunun diğer yazı tipleri ve dokuları değişmez. Normal hologramlar yarı saydam renkli blok biçimleridir, yalnızca etkin hedef ve yanlış bloklar ince kenarla belirtilir. Ayarlar menüsünde opaklık (%6–45), görünür blok sayısı (1/12/24/40/80/160) ve adaptif performans bulunur. Varsayılan 40 blok ve %18 opaklıktır. FPS düşerken adaptif mod görünür blok bütçesini azaltır. Geometri önbelleğe alınır, büyük planların ilk taraması kademelidir ve hedef sıralamasında ilk 256 aday önceliklendirilir. Minecraft'ın yerleşik grafik API'si kullanılır; doğrudan OpenGL çağrısı yapılmaz.

## Kullanım

| Tuş | İşlev |
| --- | --- |
| B | Rehberi açar ve en son gönderilen planı okur. |
| V | Baktığın zemin bloğunun üstünü başlangıç noktası yapar. Yeniden basınca başlangıcı taşır ve yönü sıfırlar. |
| R | Başlangıç noktası etrafında saat yönünde 90 derece döndürür. |
| J | Otomatik blok seçimini açar veya kapatır. |
| K | Hızlı kurulum, alan taraması ve son işlemi geri alma. |
| H | Önizlemeyi ve ilerleme panelini gizler veya gösterir. |
| Y | Etkin planı şablon olarak kaydetme ekranını açar. |
| N | Dünyadaki yapının iki köşesini seçip şablona dönüştürür. Shift+N seçimi iptal eder. |

İlk deneme için 7 × 5 boş bir alanın kuzeybatı köşesindeki zemine bakıp V’ye bas. Çardak başlangıçta doğu ve güneye uzanır. Altın çerçevenin gösterdiği konuma panelde gösterilen bloğu koy. Akıllı mod ulaşılabilir, destekli, yakın hedefleri ve eldeki malzemeyi önceliklendirir; ayarlardan klasik sıra seçilebilir. Renkler adım listesindeki malzemelerle eşleşir. Altın halka sıradaki hedefi gösterir. Kırmızı yanlış malzeme, turuncu yanlış yön veya yarım blok konumu demektir. Doğru yerleşimde kısa bir yeşil halka yükselir. Yanlış blok sıradaki hedefse kırmızı kalır. Hologram tek başına dünyada blok değiştirmez.

**B → Malzemeler** ile çantandaki miktarı ve daha yerleştirmen gereken sayıyı karşılaştır. “Eksikler” çantandaki malzemelerle tamamlayamayacağın satırları gösterir. Satıra gelerek toplam ve eksik sayıları gör. “Adıma git” ilk tamamlanmamış adımı açar. Haritada koyu yeşil kareler tamamlanan, gri kareler yüklenmeyen yerlerdir. Bir karenin üzerine gelerek konumunu öğren. Döndürme sonrası haritanın üst yönünü başlıktan takip et. Yazılı tariflerdeki yönler ilk yerleşime göredir.

### Otomatik blok seçimi

V ile bir yapı işaretlediğinde, açık olan hologram sıradaki boş hedefin malzemesini ana eline seçer. Bu özellik her oyun başlangıcında açıktır. J ile o oturum için kapatabilirsin. Tekrar açarsan mevcut hedef yeniden değerlendirilir.

- Elinde doğru blok varsa seçim korunur. Aksi halde önce hızlı çubuk, sonra çanta, en son diğer el aranır.
- Hızlı çubukta boş yuva varsa orası kullanılır. Doluysa seçili eşya, gerekli bloğun geldiği yuvaya takasla taşınır. Diğer elden gelen blok da bu kurala uyar.
- Başka bir yuvayı elle seçersen rehber aynı hedefte seçimini geri çevirmez. Hedef değişince otomatik seçim devam eder.
- Menü veya sandık açıkken, eşya kullanırken, blok kırarken ya da hologram gizliyken otomatik seçim çalışmaz. Yanlış yerleşim düzeltilene kadar aletini değiştirmez.
- Malzeme yoksa panelde “Çantada yok” görünür. Otomatik seçim yeni malzeme üretmez. İhtiyaç halinde B → Malzemeler menüsündeki “Eksikleri al” seçeneğini ayrıca kullanabilirsin.

### Tek seferde kurulum

1. LAN’a kapalı tek oyunculu bir dünyada yaratıcı modda veya komut yetkisiyle çalışır. Yaratıcı kurulum envanterden malzeme harcamaz.
2. V ile yapı köşesinin altındaki zemini seç. Gerekirse R ile döndür. Alanın dışına çıkıp K’ye bas veya B menüsündeki **Hızlı kur** düğmesini kullan. Alan taranırken oyun devam eder.
3. Tarama iki köşeyi, yerleşim sayısını, engelleri, iç alandaki diğer blokları ve su miktarını gösterir. Yerleşim sayısına su dahildir. Alan boşsa **Tümünü kur** ile onayla. Yalnızca iç boşluklarda blok varsa **Silmeden kur** onları korur.
4. **Alanı temizle** seçeneği ikinci onay ister. **Temizle ve kur** seçilen tabandan çatıya kadar dikdörtgen hacimde plan dışı bütün blokları kaldırır ve hedeflerdeki engelleri değiştirir. Eşya düşmez. Seçtiğin zemin ve alanın dışı düzenlenmez. Mevcut bir yapının içindeysen bu seçenek duvar ve dekorları da silebilir. Sandık, tabela gibi veri saklayan bloklar, kırılmaz bloklar, TNT ve bazı değerli bloklar tespit edilirse işlem durur. Bunları elle taşı veya başka bir konum seç.
5. **K → Son işlemi geri al** son kurulumun değiştirdiği konumları geri yükler. Bu hak aynı dünya ve boyutta, oturum açıkken ve değiştirilen hücreler aynı kaldığı sürece geçerlidir. Otomatik eklenen havuz suyunun yerinde normal buz varsa, elle yerleştirilmiş olsa bile geri alınır. Diğer değişikliklerde işlem durur. Yeni kurulum eski geri alma kaydının üzerine yazar. Dünya yedeği yerine geçmez.

Hızlı kurulumda Villa Mavi’nin 11×4 havuzu otomatik dolar. Havuz dışındaki sıvılar, bitişik bloklara bağlı eşyalar ve otomatik köşe şekilleri gibi özel durumlarda sonucu kontrol et. Büyük alanlar kısa süreli takılma yapabilir.

### Merdivenleri yerleştir

Villa Mavi için havuzu da kapsayan 20×20 boş alan seç. V ile köşeyi ayarla. R bütün planı saat yönünde çevirir. Önceden yerleştirdiğin bloklar yerinde kalır. Basamak üzerindeki küçük okun gösterdiği yöne bak. Panelde “Bakış doğru” yazınca alt merdiven için alttaki bloğun üst yüzüne, ters merdiven için üstteki bloğun alt yüzüne tıkla. Kütüklerde halkalar kesik uçları gösterir.

### Eksikleri al

1. Kısmen kurulmuş bir yapı için önce V ile başlangıcı seç. Rehber doğru yerleştirilmiş blokları ihtiyaçtan düşer.
2. B ile aç, gerekiyorsa “Malzemeler” sayfasına dön. “Eksikleri al” tüm planın karşılanmamış miktarını ister.
3. Yaratıcı modda mod önce hızlı çubukta, ardından ana çantada boş yuva arar. Dolu yuvaları değiştirmez. Yer kalmazsa boş yer açıp tekrar dene.
4. Hayatta kalma modunda bu işlem yalnızca oyun yöneticisi yetkisiyle çalışır. Mod her malzeme türü için kendi oyuncuna bir /give isteği iletir. Sunucu yanıtı gelmeden sonraki türe geçmez. Bu sırada oyun duraklatılmaz. Ekranı kapatırsan kalan istekler iptal olur. Yetki yoksa malzemeleri kendin toplamalısın.

### Takip sınırları

- Takip aynı dünyada ve boyutta geçerlidir. Dünya veya plan değiştiğinde V ile tekrar konumlandır. Bir bloğu kırınca ilerleme yeniden hesaplanır.
- Önizleme 48 blok mesafe içinde ayarlardan seçilen 1–160 hedefle sınırlıdır (varsayılan 40). Yüklenmeyen alanlar tamamlanmış sayılmaz. Yüklenmeyen bloklar malzeme hesabında kalan miktara dahil edilir.
- Yön belirtilen planlarda merdiven çıkış yönü ve yarısı, yarım blok konumu ve kütük ekseni kontrol edilir. Merdivenlerin birleşince aldığı köşe şekli ve su durumu kontrol edilmez. Eski planlarda belirtilmeyen özellikler serbesttir. Bir kare bir eşya sayılır. Çift bloklu kapılar ve yataklar desteklenmez. Geçici destekler toplama dahil değildir.

