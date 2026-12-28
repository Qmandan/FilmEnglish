# Film English 5.2 — Doğrulama raporu

ARM64, Android API 35, JDK 17, Gradle 8.9. Debug APK oluşturuldu. Sürüm kodu 520. apksigner ve zipalign denetimleri geçti. İki yerel kitaplıkta ELF LOAD hizalaması 16 KB.

## Otomatik testler

| Sınıf | Geçen test |
| --- | --- |
| LessonTest | 7 |
| PipelineTest | 7 |
| PlayerTest | 10 |
| SpeechTest | 6 |
| StudyTest | 24 |
| Toplam | 54 |

Başarısız veya atlanan test yok. Son Lint sonucu *0 errors, 59 warnings*. Derlemede eski Android API kullanımlarına ilişkin uyarılar da var.

- Android arayüz testleri Robolectric API 34 üzerinde çalıştı. Çalışma penceresini açıp kapatma, rol sırası, duraklatma, önceki ses ve hız ayarlarını geri yükleme sınandı.
- Cümle listesi için filmler arası ayrım, aynı repliğin tekrar eklenmesini önleme ve hedefe ulaşınca kaldırma denendi.
- Kademeli gizleme, tur ve tekrar sınırı, otomatik geçiş, süre oranı, sessiz aralık ve konuşma hızı için örnek girdiler sınandı.
- 11 saniyelik jfk.wav konuşması, Linux x86-64 üzerinde yerel JNI ve Tiny.en ile işlendi. Başlangıç ve bitiş sessizliği çıkarılınca 10,88 saniye, 121 kelime/dk ve örnek süresine göre %99 süre uyumu ölçüldü. Kontrol metniyle kelime eşleşmesi %100 oldu. Bu tek kayıt cihaz performansını veya genel tanıma doğruluğunu göstermez.
- Güncelleyici V4.1’in üç farklı kaynak kopyası, V5.0 ve V5.1 üzerinde yerel Git ile sınandı. GitHub’a gönderim yapılmadı.

## Gerçek telefonda kontrol edilecekler

1. Uçak modunda İngilizce kanal, seçilen altyazı ve kurulu modelle çalışma başlatın.
2. Dublajda sessiz sahneyi izleyin. Kendi sesinizin görüntüye göre zamanını, baştaki sessizlik kırpmasını ve kapanışta film sesini kontrol edin.
3. Diyalogda art arda iki kendi repliğinizi ve iki karşı rol repliğini seçin. Sıra ve geçişleri kontrol edin.
4. Kademeli altyazıda dört turu, kesintisiz modda üç replikten sonra duraklatmayı deneyin.
5. Hedef altında kalan repliği aynı dosyayı açtıktan sonra zor cümlelerde bulun. Hedefi geçince listeden çıkmasını kontrol edin.
6. Mikrofon izni reddi, uygulamadan ayrılma, farklı gürültü ve kulaklık koşulları ile ekran yönünü sınayın.

Telefonda mikrofon, ses ve görüntü zamanlaması, imza uyumu ve uzun oturumlar doğrulanmadı. Cihazdaki gecikmeler ve gürültü ölçümleri etkileyebilir. Akıcılık göstergeleri fonetik puan veya bilimsel dil seviyesi ölçümü değildir.
