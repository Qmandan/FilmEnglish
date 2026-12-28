# Film English 5.3 — Doğrulama raporu

JDK 17, Gradle 8.9, Android API 35 ve ARM64. Debug APK oluşturuldu. Sürüm kodu 530. Android Lint sonucu *0 errors, 64 warnings*.

| Sınıf | Geçen test |
| --- | --- |
| ContextTest | 16 |
| LessonTest | 7 |
| PipelineTest | 7 |
| PlayerTest | 11 |
| SpeechTest | 6 |
| StudyTest | 24 |
| Toplam | 71 |

Başarısız veya atlanan test yok. Yeni kelime kartı için 16 dil mantığı testi ve 1 Android arayüz testi eklendi. Önceki 54 test korundu.

## Örnek sahne

Robolectric API 34 ortamında “Just like that?” ve “Bu kadar mı?” satırları kullanıldı. Test, like sözcüğü için kartı açar. Oynatmanın durmasını, edat etiketini, “gibi, bu şekilde” anlamını ve kalıp karşılığını denetler. “Sevmek” yalnızca sözlük satırı açıldıktan sonra görünür. Kalıp ve tek kelime arasında geçiş ile kart kapandığında oynatmanın sürmesi kontrol edilir. Bu test fiziksel dokunma koordinatından sonraki kart açılışını sınar.

## Kapsam

Benzerlik, beğenme, kibar istek, his ve istek bildiren kalıplar, karşılaştırma, farklı cümleler, noktalama, farklı yazım biçimleri, aynı cümledeki iki like ve İngilizce–Türkçe çiftinin korunması sınandı. Yakın repliklerin zaman sınırı ve çelişen ipuçları ayrıca kontrol edildi. Yerel anlam mevcut olduğunda daha geç gelen otomatik çeviri ana sonucu değiştiremez.

Güncelleme betiği ayrı yerel Git kopyalarında üç V4.1 kaynağı ve V5.0, V5.1, V5.2 ile denendi. GitHub’a gönderim yapılmadı.

## Telefon kontrolü

- Aynı filmde 00:56:34 civarında like üzerine dokunun. Sözcük, kalıp ve filmdeki Türkçe altyazı ayrı görünmeli.
- Kalıp ve Tek kelime düğmelerini, normal ve yavaş dinlemeyi deneyin. Kartı kapatınca önceden duraklatılmış film duraklatılmış kalmalı.
- Uçak modunda hem yerel kalıpları hem de cihazdaki ML Kit modeliyle genel çeviriyi deneyin.
- Ekranı çevirince uzun kartı kaydırarak alt düğmelere erişimi kontrol edin.

Telefon, Türkçe ses/çeviri modeli ve büyük film arşivlerinde genel doğruluk bu ortamda ölçülmedi. Bağlam çözümlemesi kurallara dayalıdır. Sözlükte olmayan bir sözcük, anlamı belirsiz bir replik veya hatalı zamanlama yanlış bir öneriyle sonuçlanabilir.
