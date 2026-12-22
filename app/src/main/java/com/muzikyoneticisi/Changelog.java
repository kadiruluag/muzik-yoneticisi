package com.muzikyoneticisi;

/** Ayarlar > Güncelleme notları. Her sürümde en üste yeni bir bölüm eklenir. */
public final class Changelog {
    private Changelog() {}

    public static final String[][] ENTRIES = {
        {"Sürüm 1.49 — Yüzlerce görselleştirici",
            "Hızlı erişim ve Yer imleri: bir satıra basılı tutunca düzenleme modu açılır; satırlar iPhone gibi sallanır, solda tutamaçla yukarı aşağı sürüklenir, sağdaki kırmızı eksiyle silinir. “Bitti” ya da geri tuşuyla çıkılır; gizlenen hızlı erişimler geri getirilebilir.\n"
          + "Dosya yöneticisi ⋮ menüsünde Ayarlar var. Menüde “Çöp kutusunu boşalt” satırı kalktı; Çöp kutusu satırının sonundaki kırmızı sallanan simgeye basılı tutunca çöp boşalır.\n"
          + "Oynatıcı: geri tuşu pop-up oynatıcıyı arka plana alır, ekolayzır kaydırılınca tuşlar üst üste binmez, vurgu rengi kıpkırmızı, tuşların altında açıklama yazıları, başta Listeler düğmesi (Ayarlar’dan kapatılabilir), ⋮ düğmesi Çalma seçenekleri ve ayarlara götürür, “Akıt Gelsin” düğmesi kaldırıldı.\n"
          + "Paylaşırken dosyanın tam adı görünüyor ve alıcıya aynı adla gidiyor (önceden “f” görünüyordu).\n"
          + "Albüm kapağı titreşimi tamamen kapatılabiliyor (Ayarlar > Görselleştirici ve Çalma seçenekleri). Kapalıyken kapak hareketsiz durur.\n"
          + "X-plore düzeninin görünümü de X-plore gibi: açık turkuaz panel zemini (koyu temada koyu petrol), etkin bölmede turuncu çerçeve, sarı klasör simgeleri, ağaç bağlantı çizgileri, mavi yol (breadcrumb) etiketleri, satır sonunda seçme onay işareti, turkuaz araç çubuğu.\n"
          + "Pop-up oynatıcının arka planı artık tamamen opak: fotoğraf arka planı açıkken arkadaki dosya adları görünmüyor.\n"
          + "Fotoğraf arka planı açıkken durum ve gezinme çubukları saydam: üstte kalan düz renkli bant giderildi (açık temada beyaza yakın görünüyordu).\n"
          + "Yeni (deneme): X-plore düzeni. Ayarlar > Dosyalar > “X-plore düzeni”. Klasörler satırda açılır (▸ ▾), klasör simgesine dokununca içine girersin; iki bölme alt alta (dokunduğun etkin olur, vurgu renginde çerçeve alır); sağda dikey araç çubuğu; mini oynatıcı üst çubuktaki başlığın yerine gömülü. Kapalıyken eski düzen aynen durur.\n"
          + "Tüm açılır pencerelerde arka plan açıldığı anda yumuşakça bulanıklaşıyor (≈9 dp bulanıklık, %30 kararma); uzun basma menüsünde de arka plan bulanır. Android 12 öncesinde gerçek bulanıklık yok, daha koyu perde var.\n"
          + "Açılır menüler yenilendi: ekranın ortasında yüzen, kenarlardan boşluklu kart; arkası bulanık (Android 12+). Çalma seçenekleri içinden bir alt pencere (uyku, hız, söz, çapraz geçiş, bas) kapanınca ya da geri basınca menü yeniden açılır.\n"
          + "Çalma listelerinde her şarkının solunda ≡ tutamacı: basıp yukarı aşağı sürükleyerek sırayı değiştirirsin. Oynatıcıdaki YouTube düğmesinin yanında artık büyüteç var (YouTube’da ara).\n"
          + "Şarkı, kütüphane ve radyo listelerinde sağda kaydırma çubuğu ve hızlı kaydırma tutamacı. Albüm kapağı artık kalıba sıkışmıyor: titreşirken ve büyürken üst katmanlar kırpmıyor. Mini oynatıcı şeridindeki kapak titreşimi kaldırıldı.\n"
          + "Çalma listeleri ekranı yenilendi: Tüm şarkılar, Favoriler, Son eklenen, Son yürütülen, En çok çalınan, Çalınmaz, Çalma listelerin, Yeni Çalma Listesi, Harici çalma listeleri; yeni simgelerle.\n"
          + "Görselleştirici artık pürüzsüz bir konum saatiyle ses kayıtlarına bağlı: şarkı konumu sıçramalarından etkilenmez. Klasöre dokununca başka satırın basılı görünmesi düzeltildi.\n"
          + "Çalma seçenekleri (⋯) içinde “Dosyayı paylaş” ve “Kırparak paylaş”. Ses kes ekranında yeni “Kırp ve hemen paylaş”: kesit geçici hazırlanır, doğrudan paylaşılır, müzik klasörüne dosya eklenmez.\n"
          + "Oynatıcıda Çalma seçenekleri artık liste ile YouTube arasındaki üç nokta (⋯) düğmesinde; Bilgi sayfasından kaldırıldı.\n"
          + "Yeni: Çapraz geçiş (0–12 saniye, Ayarlar > Çalma ya da Çalma seçenekleri). Son çalınanlar ve En çok çalınanlar artık Çalma listeleri ekranının en üstünde.\n"
          + "Radyo çalarken müzik çalar gibi bildirim ve kilit ekranı kontrolü (albüm resmi, önceki/duraklat/sonraki).\n"
          + "Yan menüde Çalma seçenekleri açılınca menü kapanmıyor; Ayarlar'dan geri dönünce menü yeniden açılıyor. Seek çubuğu sürükleme sonrası takılı kalmasın diye emniyet eklendi.\n"
          + "Yan menü eski görünümüne döndü: fotoğraflı başlık kaldırıldı, depolama kartı ve satırlar eskisi gibi.\n"
          + "Yan menü başlığında akan renkler kaldırıldı: renk sabit, fotoğrafın üstüne renk katmanı gelmiyor.\n"
          + "Ayarlar yeniden düzenlendi: Çalma, Görselleştirici ve Müzik kütüphanesi grupları; daha anlaşılır adlar; boşluksuz geçiş ve bas hassasiyeti doğrudan ayarlarda.\n"
          + "Albüm kapağı için yeni bas motoru: şarkı önceden çözümlendiği için vuruşlar önden bulunuyor, her şarkıda aynı hassasiyetle çalışıyor. Bas yükseldikçe kapak sürekli titriyor, vuruşta sert sarsılıp her seferinde başka yöne eğiliyor. Hassasiyet: Çalma seçenekleri.\n"
          + "Yeni: Çalma seçenekleri (yan menü ya da dosya bilgisi): uyku zamanlayıcısı (sona doğru yavaş kısılır), şarkı başına çalma hızı, boşluksuz geçiş, şarkı sözü (.lrc senkron ya da .txt).\n"
          + "Yeni: Son çalınanlar ve En çok çalınanlar otomatik listeleri; çalma listesini M3U olarak dışa ve içe aktarma; üst çubukta tıklanabilir yol göstergesi, 48 dp butonlar; çökme kaydı.\n"
          + "Tam ekran çalardaki favori kalbi, küçük çalardaki gibi sıçrıyor ve etrafında küçük kalpler uçuyor.\n"
          + "Yan menünün tepesi canlandı: sağ üstteki resim düğmesiyle kendi fotoğrafını koyabilirsin (yavaşça yaklaşıp kayar), fotoğraf yoksa renkler akıp değişir. Saate göre selam verir, el sallar, yazılar soldan süzülerek gelir.\n"
          + "Şarkı dünyasına çalar kontrolleri eklendi: ilerleme çubuğu, önceki, oynat/duraklat, sonraki, karıştır ve tekrar. Adı boş görünen şablon satırı düzeltildi.\n"
          + "Geri tuşu artık çaları küçültmüyor: önce klasörlerde geri gider, çalar açık kalır. Kütüphane, radyo ve Şarkı dünyası açılınca da çalar küçülmez.\n"
          + "Albüm resmi yoksa kapak alanını yukarı kaydırınca internetten albüm resimleri bulunur (iTunes, Deezer); sen birini seçip Kaydet dersen dosyaya gömülür. Arama kutusundan aramayı değiştirebilirsin.\n"
          + "Albüm resminin bas animasyonu artık 3 boyutlu: vuruşla resim derinlikte öne eğilip yaklaşıyor, yay gibi hafifçe aşıp oturuyor, gölgesi büyüyor ve üstünde ışık parlaması kayıyor.\n"
          + "Etiket düzenleme simgesi yenilendi: kalem tutan müzik notası.\n"
          + "“Şimdi çalıyor” ekranında alttaki arama düğmesi YouTube simgesi oldu (şarkıyı YouTube’da arar); sağ üst köşeye büyüteç geldi, kütüphanede arama kutusunu açar.\n"
          + "“Şimdi çalıyor” ekranının üstüne Şarkılar, Albümler, Sanatçılar ve Listeler sekmeleri eklendi; dokununca kütüphane o sekmede açılır.\n"
          + "Çalardaki bilgi (i) düğmesi artık dosya bilgisini gösteriyor: ad, etiketler, biçim, boyut, süre, bit hızı, tarih ve konum.\n"
          + "Özgür Müzik kaldırıldı. Görselleştirici şablonuna dokununca artık siyah tam ekran açılmıyor.\n"
          + "Albüm resmi basın şiddetine göre titriyor: küçük çalar, açılır çalar ve “Şimdi çalıyor” ekranında vuruşla hafifçe büyüyüp küçülüyor.\n"
          + "Görselleştirici şablonları müziğe daha duyarlı: spektrum her banda göre ayrı ölçekleniyor, çubuklar hızlı yükselip yumuşak iniyor, bas vuruşunun şiddeti hareketin büyüklüğünü belirliyor.\n"
          + "Şarkı dünyasında şablon seçimi dikey listeye döndü: seçili olan işaretli, ad kısaltılıyor, en altta “Şablon ekle”.\n"
          + "Şarkı dünyası yenilendi: okunaklı beyaz yazılar, cam görünümlü kartlar, renkli simge karoları, ince bölüm başlıkları, daha derli toplu satırlar.\n"
          + "Yan menü (çekmece) yenilendi: yuvarlak köşeli renkli başlık ve logo, kart içinde depolama, ince bölüm başlıkları, yuvarlak seçim satırları.\n"
          + "Tüm alt menüler yenilendi: satırlar tek yuvarlak kartta, renkli simge karoları, ince ayraçlar; uzun klasör adları tek satıra sığar.\n"
          + "“Çalışmayanları tara ve sil” düzeltildi: liste dosyalı yayınları çözer, yavaş yayınlara ikinci şans verir, yanlışlıkla silmez; boş listede ve favorilerde ne olduğunu söyler.\n"
          + "“• Single •” gibi etiketlerdeki bozuk karakterler çalar, liste ve kütüphanede her okuma yolunda düzeltilir.\n"
          + "Şablon değişince adı albüm resminin üstünde alttan yukarı süzülüp kaybolur.\n"
          + "Favoriye alma animasyonu (sıçrayan ve uçuşan kalpler) artık her yerde: çalar, tam ekran çalar, radyo listesi ve radyo çubuğu; menüden favoriye alınca ekranın ortasında kalp belirir.\n"
          + "Sayfa geçişleri ekran kartıyla çiziliyor, daha akıcı; ayarlarda seçim yapınca liste başa dönmüyor.\n"
          + "Şablon gösteriminde (albüm kutusu ve tam ekran) sağa/sola kaydırınca şablonlar arasında gezilir; en başta “Kapalı” da var.\n"
          + "Şablon seçimi artık tek parça bir liste: seçince ekran başa kaymaz, seçili şablon ✓ ile görünür, silerken onay sorar.\n"
          + "Etiketlerde “• Single •” gibi bozuk görünen karakterler (â€¢) düzeltildi. Durdur düğmesi kırmızı çerçeve yerine sade oldu.\n"
          + "Çalardaki albüm resmine dokununca tam ekran “Şimdi çalıyor” penceresi açılır: büyük kapak, ad/sanatçı/albüm, favori, bilgi, kütüphane, YouTube, karışık, tekrar, ilerleme çubuğu ve kontroller. Kapağa tekrar dokunursan fotoğraf büyür, uzun basarsan Şarkı dünyası açılır.\n"
          + "Şablonlar artık ekran kartıyla (OpenGL) çiziliyor: çok daha akıcı. Sorun olursa eski çiziciye kendiliğinden döner; Ayarlar’dan GPU/işlemci seçilebilir. Telefonda denemedim.\n"
          + "Uygulamayla 3 hazır şablon gelir: Meme Cat, Red Frame, Desert Cowgirl Spiral. Ayrıca ekran kartı çizicisi için Avee Open Player (Apache 2.0) incelendi.\n"
          + "Yeni uygulama simgesi: parlayan plak, renkli ekolayzer halkası ve nota (Android 13’te temalı simge de var).\n"
          + "Kendi fotoğrafın arka plandayken yazı ve simgeler fotoğrafa uyar: açık fotoğrafta siyah, koyuda beyaz; okunabilirlik için gerekirse ince örtü (Ayarlar’dan kapatılabilir).\n"
          + "Küçük çalar şeridine Karışık çal ve Tekrar düğmeleri eklendi.\n"
          + "Radyo: açılmayan kanallar listeden otomatik silinir; “Çalışmayanları tara ve sil” ile tüm listeyi toplu deneyip ayıklar.\n"
          + "Ayarlar: Karaliste klasörleri (arama / ses kayıtları gibi klasörlerdeki müzikler çalarda görünmez). Çalarda uzun sanatçı adı kayar, durdur düğmesi oynat düğmesinin altında, “Akıt Gelsin” düğmesi.\n"
          + "Çalma listeleri: renk, simge ve açıklama ile özelleştirme; listeyi çoğaltma, ters çevirme, klasöre göre sıralama, kuyruğu listeye ekleme, eksik dosyaları temizleme.\n"
          + "Çalma listesinde ve kuyrukta şarkıya uzun basıp sürükleyerek sıralama (oklar kaldırıldı).\n"
          + "Şablonlar daha akıcı: görüntü GPU ile çiziliyor, kareler ekran yenilemesiyle eşleşiyor, renk filtreleri hafifletildi.\n"
          + "Radyo: önceki / sonraki kanal, duraklat-başlat, durdur, kayıt (Müzik/Radyo Kayıtları), favoriler, çalan şarkı adı ve internetten albüm resmi (Ayarlar’dan açılıp kapanır); bildirimde de düğmeler.\n"
          + "Radyo: kanal simgeleri (uygulamada önbelleğe alınır), liste önbellekten anında açılır ve tüm sunuculara aynı anda sorulur; çalmayan kanallarda yedek adres, liste dosyası (.pls/.m3u) çözümü ve otomatik sıradaki adrese geçiş. Canlı Radyo menüde Hızlı erişimin üstünde.\n"
          + "Yeni: Müzik kütüphanesi. Çalar açılınca “Kütüphane” düğmesi ve sol menüden açılır: Şarkılar, Albümler, Sanatçılar, Çalma listeleri ve Kuyruk; ada, sanatçıya, albüme, süreye, eklenme tarihine ve boyuta göre sıralama, arama, albüm ya da sanatçıya girip çal / karışık çal, uzun basınca favori ve listeye ekleme.\n"
          + "Yeni: Şarkı dünyası. Albüm resmine uzun basınca açılır: büyük kapak ya da canlı şablon, şablon seçici, hızlı işlemler (YouTube’da ara, favori, listeye ekle, etiket, ses kes, paylaş, kapağı kaydet), şarkı bilgileri ve çalar ayarları.\n"
          + "Yeni: Canlı Radyo. Sol menüden açılır; Türkiye ve dünya radyolarını açık radyo dizininden getirir, arayıp tek dokunuşla çalar. Uygulama arka plandayken de çalmaya devam eder, bildirimden durdurulur. Çalarken müzik duraklar.\n"
          + "Şablonlar hızlandı: GIF kareleri önceden küçültülüp saklanıyor, çizim kalitesi korunuyor (720×405). Bas vuruşu ve çubuklar şarkının sesine göre kendini ayarlıyor (sessiz ve gürültülü parçalarda da hareket eder).\n"
          + "Eski görselleştiriciler kaldırıldı. Yerine Avee Player şablonları (.viz) geldi: Ayarlar > Çalar > Görselleştirici şablonları’ndan ya da dosya yöneticisinde .viz/.zip dosyasına uzun basıp “Görselleştirici şablonu olarak ekle” ile eklenir; çalarda ve albüm resmine dokununca tam ekranda müzikle oynar. Resim, GIF, çubuklar, ayna, bulanıklık, hareket bulanıklığı, RGB kayması ve parçacıklar desteklenir; yazı katmanları çizilmez.\n"
          + "Geçiş animasyonları 5’ten 20’ye çıktı: Kayma, Solma, Yakınlaşma, Esnek, Dönerek, Zıplama, Büyüteç, Çevirme Y, Çevirme X, Kart, Düşme, Yaylanma, Süzülme, Patlama, Spiral, Sallanma, Perde, Açılma, Mıknatıs, Dalga. Önizleme her biri için ayrı oynar.\n"
          + "AMOLED siyah yalnızca Karanlık modda açılabilir.\n"
          + "Bass titreşimi (Ayarlar > Görünüm): bas vurdukça arka plan fotoğrafı sarsılıp yakınlaşır, uygulamadaki simgeler titrer. Şiddet Tema bölümünden ayarlanır.\n"
          + "Görselleştirici motoru baştan yazıldı: 31 ana stil × 16 renk paleti × 4 düzen = 1984 farklı görünüm.\n"
          + "Yeni stiller: üç çeşit Ferrofluid (Halka, Havuz, Küre), Bass Şoku (bas vurdukça sahne titrer, hoparlör şişer, şok halkaları yayılır), Osiloskop, Dağ Sırası, Yıldız Geçidi, Spiral Galaksi, Matrix Yağmuru, Ateş, Güneş Işınları, Lav Lambası, Üçgen Mozaik, LED Matris, Ağ Çizgileri, Nabız Daireleri, Su Dalgaları, Şimşek, Gül, Lissajous, Dağlar, Disko Işıkları, Plak ve Kar Tanesi.\n"
          + "Paletler: Tema, Gökkuşağı, Neon, Ateş, Okyanus, Orman, Gün batımı, Buz, Altın, Lav, Matrix, Mor sis, Şeker, Siber, Gümüş, Kan. Düzenler: Normal, Ayna, Dönen, Dörtlü.\n"
          + "Ayarlar’da canlı önizleme, “Rastgele seç” ve 25 saniyede bir kendiliğinden değişen “Otomatik değiştir” var."},
        {"Sürüm 1.48 — Şık Ayarlar, tür araması",
            "“Beyaz tema” artık Aydınlık / Karanlık mod; “Kendi fotoğrafın” satırı hemen altında. Çekmecedeki Hızlı erişim ve Yer imleri: bir satıra uzun basıp sürükleyerek sırayı değiştir; elini çektikten kısa süre sonra yeni sıra kendiliğinden kaydedilir. Yer imini sürüklemeden bırakırsan yeniden adlandırma/taşıma/silme menüsü açılır.\n"
          + "Çekmecede Dahili depolamanın sağında, telefonda taranan toplam müzik sayısı görünür.\n"
          + "Tema, renk, fotoğraf ve AMOLED değişiklikleri Ayarlar ekranı kapanıp açılmadan olduğu yerde uygulanır; diğer ekranlar Ayarlar’dan çıkarken yenilenir.\n"
          + "Ayarlar yenilendi: büyük başlık, bölüm başlıkları (Genel, Görünüm, Dosyalar, Kişiselleştirme, Çalar, Ses kesme, Hakkında), renk geçişli simge karoları ve ince çerçeveli kartlar.\n"
          + "Tür bulma penceresinde Traxsource ve MusicBrainz “ulaşılamadı” veriyordu: tarayıcı başlıkları, yeniden deneme ve MusicBrainz için doğru kimlik eklendi, özel karakterli şarkı adları artık hata vermiyor. Hâlâ ulaşılamazsa nedeni (HTTP kodu) yanında yazar.\n"
          + "Güncelleme: Android, üzerine kurulumda uygulamayı zorla kapatır. Artık çalan liste ve konum her birkaç saniyede kaydedilir; güncelleme biter bitmez müzik kaldığı yerden otomatik devam eder (duraklattıysan devam etmez)."},
        {"Sürüm 1.46 — Yeni görselleştiriciler, kalp",
            "YouTube albüm videosu özelliği tamamen kaldırıldı. Bir müziğe uzun basınca menüde “YouTube’da ara” var. Çalardaki ⋮ (seçenekler) düğmesinde de “YouTube’da ara” ve “Ayarlar” kısayolu var; görselleştirici ve çalar teması da orada.\n"
          + "Görselleştiriciler baştan tasarlandı: Neon Çubuk, Ayna Dalga, Parçacık, Radar, Gökkuşağı Halka, Kalp Atışı ve Işık Tüneli. Telefon ses verisini vermezse otomatik yedek hareket devreye girer. Seçince efekt yakınlaşarak belirir.\n"
          + "Favori simgesi kalp oldu. Favoriye alınca içi kıpkırmızı dolar, sıçrar ve etrafa küçük kalpler uçar.\n"
          + "Tema ya da renk seçince Ayarlar’daki açık kart kapanmaz, özelleştirmeye kaldığın yerden devam edersin; seçtiğin örnek küçük bir animasyonla büyür.\n"
          + "Tema ayarlarının altında artık ne işe yaradığını anlatan yazı ve kaydırırken canlı değişen örnek kutu var (köşe yuvarlaklığı, yazı boyutu, satır aralığı, fotoğraf görünürlüğü, karartma, bulanıklık, canlılık, panel opaklığı, renk tonu)."},
        {"Sürüm 1.45 — Tema bölümü",
            "Ayarlar > Tema: 40 arka plan stili × 14 vurgu rengi = 560 hazır tema. Kaydırarak seç, birleşimi sen yap. Koyu, AMOLED, krem, nane, lavanta gibi açık ve koyu stiller var.\n"
          + "Özel vurgu rengi kaydırıcısı: 360 tonun hepsi. Köşe yuvarlaklığı, yazı boyutu ve liste satır aralığı ayarlanır. “Temayı sıfırla” hepsini başa alır.\n"
          + "AMOLED siyah anahtarı: koyu temada arka plan tam siyah olur.\n"
          + "Kendi fotoğrafın: telefondan bir resmi uygulamanın arka planı yap. Görünürlük, karartma, bulanıklık, renk canlılığı, siyah-beyaz, renk tonu filtresi ve panel opaklığı ayarlanır. Açıp kapatabilir ya da silebilirsin.\n"
          + "Çalma listeleri, Favoriler ve Ses kes özelliği bu sürümle birlikte gelir (ayrıntı aşağıda)."},
        {"Sürüm 1.44 — Listeler, kesme, video",
            "Çalma listeleri ve Favoriler: bir müziğe uzun basıp “Favorilere ekle” ya da “Çalma listesine ekle” de. Mini player şeridindeki yıldıza dokununca çalan şarkı favoriye girer, uzun basınca bir listeye eklenir.\n"
          + "Listenin içinde ▲▼ ile sırayı değiştirirsin (uzun bas: en üste / en alta), ✕ ile çıkarırsın. Çal ve Karışık çal var. “Müzik ara ve ekle” ile şarkı, sanatçı ya da dosya adıyla arayıp birden çok parça eklersin.\n"
          + "Ses kes: bir müziğe uzun bas > “Ses kes”. Dalga üzerinde başlangıç ve bitişi sürükle, ±0.1 sn ince ayar yap, seçimi dinle. MP3, WAV ve M4A kayıpsız kesilir (yeniden kodlanmaz). Kesince ad otomatik verilir (anahtardan kapatılır) ve tek dokunuşla paylaşırsın.\n"
          + "Uygulamadan çıksan ya da son uygulamalardan kaydırsan bile çalan müzik arka planda devam eder.\n"
          + "Menüde “Dosya adını kopyala”: uzantısız ve ortadaki tire olmadan kopyalar.\n"
          + "Klasörlerin altında, içine girmeden dosya sayısı ve toplam MB görünür.\n"
          + "Yer imleri ayrıntılı: ad, yol, dosya sayısı ve MB. Uzun basınca yeniden adlandır, yukarı taşı, diğer panelde aç, sil.\n"
          + "Çekmece simgeleri yenilendi: renkli karolar, dişli (Ayarlar), çöp kutusu simgeleri."},
        {"Sürüm 1.40–1.43 — Ayarlar yenilendi",
            "Ayarlar telefon ayarları gibi gruplu liste oldu. Satıra dokununca animasyonlu açıklama açılır; anahtar turkuaz renkte, yanında Açık/Kapalı yazar.\n"
          + "Geçiş animasyonları: Kapalı, Kayma, Solma, Yakınlaşma, Esnek, Dönerek + hız (Hızlı, Normal, Yavaş). Seçtiğin her yerde kullanılır.\n"
          + "Görselleştirici seçerken her stilin önizlemesi görünür.\n"
          + "Dil paketi: İngilizce uygulamanın içinde, diğer diller bir kez indirilip cihaza kaydedilir ve sonra internetsiz çalışır.\n"
          + "Çöp kutusu satırında dosya sayısı ve boyut yukarı-aşağı kayarak dönüşümlü gösterilir.\n"
          + "Etiket düzenleyicide Kaydet’e uzun basınca çıkış.\n"
          + "Tema ya da dil değişince Ayarlar açık kalır, ana ekrana atmaz."},
        {"Sürüm 1.35–1.39",
            "Açık/kapalı anahtarlar. Varsayılan klasör Music (uzun bas: kök). Player geçişleri kaydırarak: mini ↔ pop up ↔ tam ekran.\n"
          + "100’ü aşkın dil desteği, gereksiz izinler kaldırıldı, izinler girişte istenir.\n"
          + "Ayarlar sekmesi: her ayarın animasyonlu açıklaması."},
        {"Sürüm 1.22–1.34",
            "Gerçek zamanlı görselleştiriciler: SoundCloud, Hoparlör, Spektrum, Halka, Aurora (dosyadan hesaplanır, mikrofon gerekmez).\n"
          + "Baloncuk menü (uzun bas), klasöre kopyala / taşı seçici, Mini player · Pop up player · Tam ekran player adları.\n"
          + "Etiket düzenleyici: dosya adı satırı, adı kopyala, “Diğer yerlere bak” ile tür bilgisi (Traxsource, Beatport, iTunes, Deezer, MusicBrainz), BPM otomatik.\n"
          + "✨ Yapay zekâ yorumu düğmesi: dosya adını kopyalayıp Claude sohbetini açar.\n"
          + "MusicBrainz kapak hatası düzeltildi. Yeni ileri/geri sarma simgeleri. Üst klasör düğmesi kaldırıldı (geri tuşu).\n"
          + "Sürüm numarası artık her derlemede artar; aynı imzayla üzerine kurulur."},
        {"Temel özellikler",
            "Xplore tarzı çift panelli dosya yöneticisi: kaydırarak panel değiştir, sekmeler, yer imleri, arama, sıralama, çoklu seçim.\n"
          + "Kopyala, taşı, yeniden adlandır, toplu yeniden adlandır, ZIP, paylaş, çöp kutusu, kopya müzik bulucu.\n"
          + "MP3 ve FLAC etiket düzenleme: başlık, sanatçı, albüm, tür, yıl, parça, kapak, söz; internetten bilgi ve kapak bulma; Türkçe karakter onarma.\n"
          + "Yerleşik müzik çalar: pop up / mini / tam ekran, ekolayzır, bas güçlendirme, sistem medya kontrolleri.\n"
          + "Yalnızca müzikleri göster filtresi, gizli dosyalar, beyaz tema."},
    };
}
