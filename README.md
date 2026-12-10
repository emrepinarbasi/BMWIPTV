# BMWIPTV

Canlı IPTV, film, dizi ve YouTube için Android uygulaması. Kullanıcının IPTV 1.0.1 arayüzü temel alınarak ayrı paket ve imzayla hazırlanmıştır.

**APK:** [Son sürümü indir](https://github.com/emrepinarbasi/BMWIPTV/releases/latest). Paket: `tr.emre.bmwiptv`, sürüm: **1.0.0**, Android 8+ (ARM64). Kare ve IPTV uygulamalarının yanında kurulabilir. Kaynak hesabını bu uygulamada ayrıca bağlaman gerekir.

## KingInstaller ile kurulum

**Android Auto kullanımı için BMWIPTV APK’sını KingInstaller üzerinden yükleyin.**

- [KingInstaller indir — geliştiricinin GitHub Releases sayfası](https://github.com/fcaronte/KingInstaller/releases/latest)
- [KingInstaller kaynak kodu ve kurulum rehberi](https://github.com/fcaronte/KingInstaller)
- [BMWIPTV APK indir](https://github.com/emrepinarbasi/BMWIPTV/releases/download/v1.0.0/BMW-IPTV-v1.0.0.apk)

1. KingInstaller’ı yukarıdaki geliştirici sayfasının **Assets** bölümündeki APK’dan kurun.
2. BMWIPTV APK’sını indirin; KingInstaller içinden bu dosyayı seçip yükleyin. Telefonunuza uygun kurulum yöntemi için KingInstaller’ın kendi rehberini izleyin.
3. Android Auto geliştirici ayarlarında **Bilinmeyen kaynaklar** seçeneğini açın, bağlantıyı yeniden kurun ve başlatıcıdan **BMW IPTV**’yi seçin.

KingInstaller, Google’ın resmî bir ürünü değildir; yukarıdaki bağlantı KingInstaller geliştiricisinin dağıtım sayfasıdır. Kurulumun Android Auto’da görünürlük sağlaması telefon ve Android Auto sürümüne bağlıdır; tüm cihazlarda çalışma garantisi yoktur.

## Telefondan seç, Android Auto’da oynat

1. BMW IPTV’yi yukarıdaki KingInstaller adımlarıyla telefona kur, IPTV kaynağına bağlan.
2. Android Auto başlatıcısından **BMW IPTV** ekranını aç.
3. Telefonda BMW IPTV’den bir kanal, film veya dizi bölümü seç. Uygulama, görüntü ve sesi açık olan Android Auto ekranındaki oynatıcıya aktarır. Telefon seçim ve kumanda ekranına dönüşür.
4. Telefonda önceki/sonraki içerik, duraklatma ve devam ettirme kontrollerini kullanabilirsin. Telefondaki oynatıcıdan geri dönmek, araçtaki yayını durdurmaz.
5. Telefonda BMW IPTV’nin YouTube bölümünde video ara ve seç. Seçilen video bağlantısı Android Auto’daki YouTube görünümüne gönderilir. Resmî YouTube uygulamasındaki **Paylaş → BMW IPTV** yoluyla da video bağlantısı gönderebilirsin.

Android Auto’da BMW IPTV açık değilse seçimler telefonda oynar. Uygulama araç ekranını kendiliğinden açmaz. Android Auto ekranından çıkıldığında araçtaki oynatma sonlanır. Araçta görüntüyü yalnız park halinde kullan.

## Android Auto kurulumu ve sınırlar

Bu proje, özel/eski projection SDK’sını kullanır; Google Play tarafından onaylanmış resmî bir Android Auto video uygulaması değildir. Android Auto’nun uygulama kabulü telefon, sürüm ve kurulum kaynağına bağlıdır. Geliştirici ayarlarındaki **Bilinmeyen kaynaklar** seçeneği tek başına görünürlüğü garanti etmez. BMWIPTV’nin Android Auto kurulumu için yukarıdaki KingInstaller adımlarını izleyin.

Kanalın yalnız sesi yerine görüntü ve sesi birlikte oynatan Media3/TextureView yolu korunur. Bununla birlikte bu sürüm **gerçek Android Auto alıcısında veya araçta henüz doğrulanmadı**. Emülatör testleri Android Auto’nun uygulamayı kabul ettiğini kanıtlamaz.

## YouTube ve Premium

YouTube, ayrı bir WebView içinde resmî `youtube.com` sayfalarını açar. Bu sayfalara yerel IPTV/cihaz köprüsü verilmez. Google giriş sayfaları için `accounts.google.com` ve `consent.google.com` alanlarına izin verilir. Telefon ve araç görünümü aynı uygulamanın çerez deposunu kullanır; çerezler uygulamanın özel alanında tutulur.

Resmî YouTube uygulamasındaki hesap oturumu BMW IPTV’ye otomatik taşınmaz. Google’ın gömülü tarayıcı giriş kısıtlamaları ve YouTube’un oynatma politikaları geçerlidir. **Premium girişi ve Premium özellikleri gerçek hesapla test edilmedi; çalışacakları garanti edilmez.** Reklam/DRM atlatma veya YouTube akış adresi çıkarma yoktur. YouTube bazı videolarda ek dokunuş isteyebilir. Otomatik oynatma sessiz başlayabilir; görüntü üzerindeki “Tap to unmute / Sesi aç” alanına dokunmak gerekir.

## Derleme

Gerekenler: Node.js 24, JDK 21, Android SDK platform 36 ve build-tools 36.0.0. `ANDROID_HOME` tanımla veya `android/local.properties` içine kendi `sdk.dir` yolunu yaz.

```sh
npm ci
npm run apk:debug
```

Üretim APK’sı için kendi imza anahtarını kullan:

```sh
export BMW_KEYSTORE=/absolute/path/release.jks
export BMW_KEY_ALIAS=your-alias
# BMW_KEYSTORE_PASSWORD ve gerekirse BMW_KEY_PASSWORD değerlerini
# kendi güvenli yerel ortamında tanımla; repoya yazma.
npm run apk
```

Çıktılar `release/` altına yazılır. Yayımlanan APK ayrı, yerelde saklanan BMW IPTV anahtarıyla imzalanmıştır. **Özel anahtar ve parolası depoda veya kaynak ZIP’inde bulunmaz.** Kendi anahtarınla oluşturduğun APK, yayımlanan APK’nın üzerine güncelleme olarak kurulamaz.

## Test

```sh
npx playwright install chromium
npm run test:ui
```

Son yerel sonuç: **3 arayüz testi geçti**. API 35 emülatöründe telefon → projection görünümü arasında kanal, film, dizi bölümü, kumanda, 854×480 Media3 görüntüsü ve YouTube bağlantı aktarımı/oynatma geçti. Premium oturumu ve gerçek Android Auto alıcısı test edilmedi. Ayrıntı: [validation/handoff.json](validation/handoff.json).

`tests/handoff.spec.ts`: telefon/dikey ve yatay arayüz, oynatma metadatasının aktarılması, araç ekranında bekleyen seçimin tüketilmesi ve YouTube’a geçerken eski oynatıcının durdurulması.

`scripts/audit-handoff.mjs`: Android API 35 debug projection harness ile iki WebView arasındaki gerçek yerel köprüyü, Media3 görüntüsünü, ilerleyen oynatmayı, kanal/film/bölüm değişimini ve uzaktan kumandayı sınar. Yapay IPTV kaynağı kullanır. Test için `emulator-5570`, `adb`, `/tmp/bmw-test-video.mp4` altında W3C Sintel fragmanı gerekir. Fixture hesabı gerçek hesap değildir. `ProjectionHarnessActivity` üretim APK’sına eklenmez. Test, gerçek araç/Android Auto sunucusu yerine geçmez.

Kaynak düzeni: `src/iptv/` React arayüz; `android/src/tr/emre/bmwiptv/` telefon ve projection ekranları, ortak yerel sunucu, oynatma aktarımı ve YouTube görünümü; `android/lib/` eski projection SDK bağımlılığı.

IPTV/YouTube içerikleri, kullanıcı hesapları veya hazır kanal aboneliği paketlenmez. Proje BMW, Google veya YouTube tarafından sağlanan/onaylanan bir ürün değildir. Üçüncü taraf bileşenler için [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
