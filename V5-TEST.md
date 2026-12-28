# Film English 5.1 — Test raporu

Gradle 8.9, JDK 17, Android API 35 ve ARM64. Debug APK oluşturuldu, sürüm kodu 510. APK imzası ve ZIP hizalama kontrolü geçti. Her iki yerel kitaplığın LOAD bölümleri 16 KB hizalı.

- StudyTest 24, PipelineTest 7, PlayerTest 8, SpeechTest 6. Toplam 45 geçti, 0 hata, 0 atlanan test.
- Yeni kontroller sessizlik, tek darbe sesi, cümle içi duraklama, zaman damgalarını ayırma, başarı hedefleri, eksik kelime karşılaştırması ve değerlendirme penceresi kapanınca hızın geri yüklenmesini kapsar.
- Android Lint 0 hata ve 59 uyarı verdi. Bunların 47’si arayüz metinlerini dil dosyalarına taşıma önerisidir.
- Linux x86-64 üzerinde 11 saniyelik jfk.wav örneği, 16 kHz mono PCM olarak ses algılama, Tiny.en Q5_1, JNI, metin ayrıştırma ve eşleşme hesabından geçirildi. Örnekte %100 kelime eşleşmesi elde edildi. Tek örnekten genel tanıma doğruluğu veya telefon hızı çıkarılamaz.
- Güncelleme betiği üç V4.1 kaynağı ve V5.0 üzerinde yerel Git kopyalarında denendi. GitHub’a gönderim yapılmadı.

## Gerçek Android cihazında doğrulanacaklar

1. Mikrofon iznini reddedip klasik Shadowing’i deneyin. İzin verince konuşma çalışmasını yeniden açın.
2. Uçak modunda önceden indirilmiş modelle kısa bir cümle seçin. Konuşurken sesin kesilmediğini ve sessizlikten sonra kaydın durduğunu kontrol edin.
3. Bilerek bir kelime atlayın. Orijinal sesle kendi sesinizi art arda dinleyin.
4. Hedefi ve otomatik tekrar ayarlarını değiştirin. Başarılı ve başarısız denemelerde davranışı kontrol edin.
5. Kayıt sırasında ana ekrana dönün. Mikrofonun kapandığını, geri döndüğünüzde oynatma hızının korunduğunu doğrulayın.

Mikrofonun gerçek donanım davranışı, gürültü ve aksan etkisi, çevrimdışı cihaz deneyimi ve güncelleme imzasının önceki kurulumla uyumu burada doğrulanmadı.
