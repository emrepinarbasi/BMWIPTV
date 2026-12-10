# BMW IPTV — Üçüncü taraf bileşenler

- AndroidX Media3 1.11.1 — Apache-2.0. https://github.com/androidx/media/tree/1.11.1
- Nextlib Media3 extension 1.11.1-0.16.0 — GPL-3.0; FFmpeg tabanlı ses/video çözücüleri. https://github.com/anilbeesetti/nextlib (kaynak, derleme betikleri ve FFmpeg kaynak referansları burada bulunur).
- FFmpeg — kullanılan Nextlib derlemesinin GPL yapılandırması ve tam kaynak/derleme bilgileri Nextlib deposundadır. https://ffmpeg.org/legal.html
- NanoHTTPD 2.3.1 — BSD-3-Clause. https://github.com/NanoHttpd/nanohttpd/tree/nanohttpd-project-2.3.1
- React / React DOM 19 — MIT. https://github.com/facebook/react
- Lucide React 0.468 — ISC. https://github.com/lucide-icons/lucide
- HLS.js 1.6.x — Apache-2.0. https://github.com/video-dev/hls.js
- mpegts.js 1.8.x — Apache-2.0. https://github.com/xqq/mpegts.js
- Vite, TypeScript, Playwright ve Prettier yalnızca derleme/test araçlarıdır; ilgili lisanslar kilitli bağımlılık paketlerinde bulunur.

IPTV simgesi bu proje için hazırlanmış görseldir. IPTV kanalları, film/dizi afişleri ve sağlayıcı içerikleri APK'ya dahil edilmez; kullanıcının bağlandığı kaynaktan yüklenir. Örnek videolar Blender Foundation/W3C internet örnekleridir; video dosyaları APK'ya eklenmez.

- `android/lib/aauto.aar`: Fermata deposunda kullanılan eski özel Android Auto SDK binary’si. Kaynak: https://github.com/AndreyPavlenko/Fermata/blob/master/fermata/lib/auto/aauto.aar . Özgün SDK projesi: https://github.com/martoreto/aauto-sdk . Resmî desteklenen Google SDK’sı değildir; bu proje üçüncü taraf binary için yeni bir lisans iddiasında bulunmaz.
