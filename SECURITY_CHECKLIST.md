# PusulAkademi Güvenlik Kontrolü

## Uygulanan kontroller

- [x] Girdi uzunlukları, zorunlu alanlar, puan aralıkları ve kontrol karakterleri doğrulanır.
- [x] Firebase Authentication oturumu, e-posta doğrulaması ve genel hata mesajları kullanılır.
- [x] Firestore kuralları kullanıcı, doğrulanmış öğrenci ve yönetici yetkilerini ayırır.
- [x] Tüm uygulama ağ trafiğinde açık HTTP kapatılmıştır; yalnızca HTTPS uçları kabul edilir.
- [x] Firebase aktarım sırasında TLS, depolamada Google Cloud yönetimli şifreleme kullanır.
- [x] Transkript 250 KB ile sınırlıdır; MIME, uzantı ve dosya imzası birlikte doğrulanır.
- [x] Firestore belge boyutu/türü ve sahipliği sunucu kurallarında tekrar doğrulanır.
- [x] İnceleme ve düzeltme kayıtları deterministik kimlik ve bekleme kayıtlarıyla sınırlandırılır.
- [x] Başarısız girişlerde cihaz üzerinde geçici bekleme uygulanır; Firebase Auth sunucu koruması kullanılır.
- [x] Keystore, Firebase istemci yapılandırması ve yerel ortam dosyaları Git dışında tutulur.
- [x] Release günlüklerinde hata ayrıntıları yazdırılmaz; yönetici belge ekranı ekran görüntüsüne kapalıdır.
- [x] Hassas uygulama verileri Android bulut yedeği ve cihaz aktarımından çıkarılmıştır.
- [x] Temel güvenlik doğrulayıcıları için birim testleri eklenmiştir.
- [x] AndroidX Core ve MapLibre güncellenmiştir; Android Gradle Plugin ve Gradle wrapper kurulu Android Studio ile uyumlu güvenli sürümde sabitlenmiştir.
      Firebase BOM 35.2.0 Kotlin metadata 2.4 istediği için uyumlu 34.18.0 sürümünde sabitlenmiştir.

## Konsol/altyapı üzerinde tamamlanacaklar

- [ ] Firebase App Check zorunluluğunu, Play Integrity imzası iç testte doğrulandıktan sonra yeniden etkinleştir.
- [ ] Firebase Authentication e-posta numaralandırma korumasını ve sunucu tarafı kötüye kullanım kotalarını etkinleştir.
- [ ] Bütçe uyarıları ile Authentication/Firestore kullanım alarmlarını etkinleştir.
- [ ] Gizlilik politikası ayrı bir web sunucusunda yayımlanıyorsa CSP, HSTS, X-Content-Type-Options,
      Referrer-Policy ve frame-ancestors başlıklarını barındırma katmanında tanımla.
- [ ] Üretim öncesinde bağımlılık/CVE taramasını CI üzerinde çalıştır ve periyodik güncelleme süreci kur.
- [ ] Transkriptler üretime açılmadan önce sunucu tarafı zararlı dosya taraması veya yalnızca güvenli önizleme ekle.

## Kapsam notu

Android yerel uygulaması tarayıcı CORS politikasına tabi değildir. CORS yalnızca ileride özel bir web API
eklenirse o API üzerinde, izin verilen origin listesiyle yapılandırılmalıdır.
