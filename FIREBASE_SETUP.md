# PusulAkademi Firebase kurulumu

1. Firebase Console'da bir proje oluşturun.
2. Android uygulaması ekleyin. Paket adı: `com.harun.universite_degerlendirme`
3. İndirilen `google-services.json` dosyasını `app/google-services.json` konumuna koyun.
4. Authentication > Sign-in method bölümünden Email/Password sağlayıcısını etkinleştirin.
5. Firestore Database oluşturun.
6. Firebase CLI'ı kurun ve oturum açın:
   `npm install -g firebase-tools`
   `firebase login`
7. Firestore güvenlik kurallarını yükleyin:
   `firebase deploy --only firestore:rules`
8. Firebase Console > App Check bölümünde Android uygulamasını Play Integrity ile kaydedin.
9. Geliştirme telefonunda debug APK'yı çalıştırın. Android Studio Logcat'te
    `DebugAppCheckProvider` aratıp yazdırılan debug token'ını kopyalayın.
10. Firebase Console > App Check > Android uygulaması > Debug token'larını yönet
    bölümüne bu token'ı ekleyin. Kayıt yapılmadan debug uygulama belge gönderemez.
11. Firebase Console > App Check > API'ler bölümünde Cloud Firestore için
    zorlamayı etkinleştirin.
12. Android Studio'da Gradle Sync yapıp uygulamayı yeniden çalıştırın.

`google-services.json` eklendiğinde Google Services Gradle eklentisi otomatik etkinleşir.
Öğrenci barkodunun açık değeri Firestore'a yazılmaz; yalnızca SHA-256 özeti saklanır.
Spark planda Cloud Storage ve Cloud Functions kullanılmaz. Transkript, e-posta adresinin
SHA-256 özetiyle belirlenen `courseCorrectionRequests/{emailSha256}` Firestore belgesinde
Base64 olarak saklanır. Kullanıcıdan yüklemeden
önce T.C. kimlik numarası, öğrenci numarası, notlar ve gereksiz kişisel alanları
belgede kapatması istenir. Güvenlik kuralları yalnızca belge sahibinin kaydı okumasına
izin verir; yönetici Firebase Console üzerinden inceleyebilir.

## Transkript kötüye kullanım korumaları

- Dosya sınırı 250 KB'dır; yalnızca gerçek içeriği PDF, JPG veya PNG olan dosyalar kabul edilir.
- Yükleme sadece e-postası doğrulanmış kullanıcıdan ve geçerli App Check token'ıyla alınır.
- Aynı e-posta adresi hesap silinip yeniden açılsa bile 30 günde yalnızca bir belge gönderebilir.
- Her e-posta için Firestore'da yalnızca tek güncel transkript tutulur.
- Varsayılan aylık toplam limit 2.000 yüklemedir.
- Talep, 30 günlük koruma kaydı ve aylık sayaç tek atomik işlemde güncellenir.
- Base64 verisi dahil belge boyutu Firestore'un 1 MiB belge sınırının altında kalır.

### Acil durumda yüklemeleri kapatma

Firestore Console'da `systemConfig/transcriptUploads` belgesini oluşturun ve
`enabled` alanını Boolean `false` yapın. Tekrar açmak için `true` yapın.

Aynı belgede `monthlyLimit` alanını Number olarak `1` ile `2000` arasında
ayarlayabilirsiniz. Alan yoksa güvenli varsayılan olan `2000` kullanılır.

## FCM bildirim kurulumu

Uygulama, oturum açan kullanıcının FCM cihaz anahtarını yalnızca kendisinin
yazabildiği `notificationTokens/{uid}` belgesinde saklar. Öğrenci belgesi
onaylandığında ve yeni değerlendirme yayımlandığında `functions/index.js`
içindeki tetikleyiciler ilgili kullanıcıya bildirim gönderir.

1. Firebase projesini Blaze planına yükseltin. Cloud Functions dağıtımı için bu gereklidir.
2. Proje kökünde `npm --prefix functions install` komutunu çalıştırın.
3. Önce güvenlik kurallarını yayınlayın:
   `firebase deploy --only firestore:rules`
4. Ardından bildirim fonksiyonlarını yayınlayın:
   `firebase deploy --only functions`
5. Android 13 ve üzerinde uygulama ilk açılışta bildirim izni ister. İzin verilmezse
   uygulama çalışmaya devam eder ancak sistem bildirimi gösterilmez.

Fonksiyonlar dağıtılmadan istatistik ve gelişmiş arama çalışır; yalnızca uzaktan
bildirim gönderimi devreye girmez. FCM anahtarı veya servis hesabı uygulama koduna
eklenmez ve Git'e yüklenmez.
