# Film English 5.0 — Doğrulama raporu

## Derleme ve regresyon

Üç V4.1 güncellemesindeki MainActivity.kt dosyaları karşılaştırıldı. V4.1 PortraitLayout Fix temel alındı. Android projesinin diğer kaynakları, cihazda kullanılan altyazı kodu, ikonlar ve GitHub iş akışı bir araya getirildi. Güncelleyici V4.1 WordTranslation AutoHide, PortraitPlay ve PortraitLayout Fix kaynaklarıyla ayrı ayrı sınandı.

| Denetim | Sonuç |
| --- | --- |
| Temiz klasöre çıkarılan kaynaklarla Gradle 8.9 ve JDK 17 | 55 görev tamamlandı. Debug APK üretildi. |
| Paket bilgisi | com.filmenglish.player, 5.0, sürüm kodu 500, arm64-v8a |
| APK | Yerel debug derlemesi 26.536.248 bayt. apksigner doğrulaması ve zipalign denetimi geçti. |
| Yerel kitaplıklar | Whisper ve ML Kit çeviri kitaplıklarının tüm ELF LOAD bölümleri 16 KB hizalı. |
| Android Lint | 0 hata, 42 uyarı. 30 metin yerelleştirme, 5 ikon biçimi, 3 dokunma erişilebilirliği ve 4 diğer uyumluluk uyarısı. |
| StudyTest | 24 geçti. Kalıp ve bağlam seçimi, dikte, gecikme, ses kanalı, sessizlik, iş parçacığı sınırı, kayıt devamı, zamanlama ve 2.800 satırlık SRT dönüşümü. |
| PipelineTest | 7 geçti. Model ve ses kimliği, satır eşleştirme, artımlı önizleme, iptal ve devam, çeviri önbelleği, otomatik model seçimi ve bozuk model reddi. |
| PlayerTest | 7 geçti. Dikey ve yatay yerleşim, taşıma düğmeleri, kilit, duraklatma, döngü, menüler ve iki altyazının zaman sınırları. |
| Toplam | 38 test, 0 başarısız, 0 atlandı. Android ekran testleri Robolectric API 34 ile gerçekleştirildi. |
| Güncelleme | Üç ayrı yerel V4.1 Git deposunda sonuç kaynaklarla karşılaştırıldı. Tekrar uygulama, kaydedilmemiş değişikliği ve özel sürümü koruma denendi. |

Çeviri akışı testleri gerçek dosya kaydı ve arka plan işleyicisiyle, tekrarlanabilir yerel çeviri işlevi kullanılarak çalıştırıldı. Bu testler ML Kit’in gerçek Türkçe çeviri kalitesini ölçmez. APK ayrı bir test anahtarıyla yerelde derlendi. GitHub’a gönderim ve fiziksel telefona yükleme yapılmadı.

## Altyazı üretimi

İngilizce konuşma tanıma 30 saniyelik bloklar ve 2 saniye örtüşmeyle çalışır. Tamamlanan satırlar ekrana aktarılır. Türkçe çeviri ayrı bir iş parçacığında hazır İngilizce satırlarla başlayabilir. Bekleyen taslak sayısı sınırlıdır. Son adım, en son İngilizce metni kullanır. Satır sınırları bozulursa grup çevirisi yerine satırlar tek tek çevrilir. Modelin veya ses kanalının değişmesi, eski İngilizce ara kaydının karışmasını önler. Son kayıt ve yarım dosyalar ayrıdır. Ses işlenirken en çok dört Whisper iş parçacığı kullanılır. Film oynarken veya cihaz ısınırken sayı düşürülür.

**Ölçüm sınırı** — Aşağıdaki süreler Linux x86-64 bilgisayarda, uygulamanın JNI köprüsü ve whisper.cpp 1.7.6 ile ölçüldü. Deneme kaynağı 11 saniyelik jfk.wav konuşması, 16 kHz tek kanal, dört iş parçacığı. Her model bir kez açıldı. Model yüklemesi, filmden ses çıkarma, çeviri ve dosya yazımı süreye dahil edilmedi. Standart, hızlı, hızlı, standart sırası izlendi. Her çağrıda zaman damgası ve örnek konuşmaya ait kontrol sözcüğü bulundu. Bu değerler 12 kısa çalıştırmanın ham ölçümleridir. Sistem yükü ve ısınma aynı tutulmadı.

| Model | Standart mod, ms | Tek geçiş, ms |
| --- | --- | --- |
| Tiny.en | 823 ve 754 | 593 ve 611 |
| Base.en | 2.026 ve 1.510 | 1.694 ve 1.460 |
| Small.en | 12.391 ve 5.452 | 6.457 ve 5.273 |

Uygulamada Small.en standart, Base.en ve Tiny.en tek geçişli olarak kullanılır. Model dosyaları için indirilen baytların SHA-256 özetleri koddaki değerlerle eşleşti. Android cihaz üzerindeki toplam kazanç bilinmiyor. Yukarıdaki tablo V4.1 ile V5.0 arasında hız karşılaştırması olarak kullanılmamalıdır.

## Telefonda doğrulanacaklar

- [ ] Mevcut uygulamanın üzerine yükleme, kayıtlı model, önceki filmin konumu ve altyazı tercihleri.
- [ ] Gerçek MP4’te çift ses, aynı dilde birden çok altyazı, kelime seçimi, yavaş telaffuz ve Shadowing.
- [ ] Dikeyde 3 saniye sonra menülerin kapanması, sabit düğmeler, duraklatma ve dokunmayla geri gelme. Yatay tam ekran ve çift dokunmayla sarma.
- [ ] Uçak modunda yeni bir filmden çift altyazı üretimi. İlk satırları bitişten önce oynatıp sesle karşılaştırma.
- [ ] Ekran kapalıyken çalışma, düşük pil ve ısınma davranışı, bildirimden durdurma, aynı filmde devam etme.
- [ ] Türkçenin doğallığı ve özellikle düşük sesli konuşmalar. Kaydedilen SRT’leri tekrar açıp başlangıç, orta ve son sahnelerde zamanlama.
- [ ] Aynı 25 dakikalık filmi, aynı İngilizce kanal ve aynı modelle karşılaştırma. Filmde önceden tamamlanmış altyazılar varsa başka bir dosya kopyası kullanın. Yeni üretim süresini ilk taslak süresinden ayrı kaydedin. Model indirirken geçen süreyi ölçüme katmayın. Karşılaştırma için eski kullanıcı ölçümü 35 dakikadır.
