# Film English 5.3

Android telefondaki filmleri çift altyazıyla izlemek ve İngilizce çalışmak için tam kaynak paketi. V4.1 kelime çevirisi, otomatik gizleme ve dikey yerleşim düzeltmeleri bu sürüme dahildir. Önceki ZIP’leri sırayla yüklemeniz gerekmez.

## V5.3 · Kelimeyi cümle içinde öğrenme

İngilizce satırını EN, Türkçe satırını TR alanına seçin. Altyazıdaki sözcüğe dokunun. Çeviri kartı seçiminizi renkli gösterir.

| Replik | like sözcüğünün kullanımı |
| --- | --- |
| Just like that? | Edat · gibi, bu şekilde. Kalıp olarak “Öylece mi? / Bu kadar mı?” |
| I just like that song. | Fiil · sevmek, beğenmek |
| He looks like you. | Edat · gibi. “looks like” benzemek anlamına gelir. |
| I would like some tea. | Kibar istek · istemek |
| I feel like sleeping. | Kalıp · canı … istemek |

- **Kalıp** düğmesi bütün ifadeyi seçer. **Tek kelime** ile ilk seçime dönün. Dinleme düğmeleri seçiminizi seslendirir.
- **Sözlük anlamları** bölümü, başka kullanımlar varsa bunları ayrı gösterir. Filmdeki Türkçe replik özgün haliyle kalır.
- Kurallar öncelikle aynı cümleye bakar. Desteklenen bazı sözcüklerde karşı dildeki eşzamanlı satır ve en çok 2,5 saniye aralıklı komşu replikler de ipucu sağlar. Bu durumda **Olası anlam** etiketi görünür.
- Güvenilir bir yerel eşleşme yoksa **Genel çeviri** altında ML Kit sonucu gösterilir. Sözcük türü ve bağlam çözümlemesi yerel sözlük ve kurallarla sınırlıdır. Tüm kelimeleri kapsamaz. İlk ML Kit dil paketi indirmesi dışında bu güncelleme ek model gerektirmez.

## V5.2 konuşma çalışmaları

Filmi açın, İngilizce ses ile İngilizce altyazıyı seçin. **Öğren → Shadowing · Konuşma çalışmaları** menüsünden bir mod seçin. İlk kullanımda mikrofon izni istenir. Mikrofonla çalışmak için yüklü bir İngilizce Whisper modeli gerekir. Klasik Shadowing ayrı durur.

- **Dublaj** — Orijinal repliği dinledikten sonra sessiz sahnede konuşun. Değerlendirmeden sonra sahne kendi sesinizle oynar. Tekrar izlemek için **Kendi sesimle izle** düğmesine dokunun. Filmin tüm sesi kısılır. Müzik ve efektleri ayırma, otomatik dudak eşleme veya kalıcı video çıktısı yoktur. Sesin başındaki sessizlik kırpılır. Konuşmanız uzun sürerse görüntü repliğin sonunda durabilir.
- **Karşılıklı diyalog** — İlk satırı seçin. Buradan başlayan en fazla 16 uygun satırdan kendi repliklerinizi işaretleyin. Diğer replikleri film oynatır. Sizin sıranızda sahne durur ve mikrofon açılır. Başlangıçta her ikinci satır seçilidir. Seçim otomatik karakter tanımaya dayanmaz.
- **Akıcılık** — Tüm sesli değerlendirmelerde konuşma süresi, dakikadaki tanınan kelime sayısı, en az 0,30 saniyelik iç duraklamaların sayısı ve toplam süresi gösterilir. Süre uyumu, daha kısa sürenin uzun süreye oranıdır. Karşılaştırma, altyazı zaman aralığını temel alır. Oyuncunun sesini ayrı ölçmez. Gürültü, satır zamanlaması ve tanıma hataları değerleri etkileyebilir.
- **Kademeli altyazı** — Aynı replik dört turda çalışılır. Önce tüm metin, ardından az ve çok boşluk, son olarak metinsiz tekrar gelir. Her turda cevap değerlendirilir. Çok kısa repliklerde iki tur benzer görünebilir.
- **Zorlandığım cümleler** — Hedef altındaki cümlelerin metin ve zaman bilgisi cihazda film başına saklanır. Aynı dosya ve altyazıyla tekrar açın. Başarı hedefine ulaştığınızda ilgili kayıt silinir. Sesiniz kaydedilmiş listeye eklenmez.
- **Kesintisiz Shadowing** — Seçilen satırdan itibaren dinleme, konuşma ve değerlendirme döngüsü iki saniyelik sonuç arasıyla sonraki repliğe geçer. Düşük puan akışı durdurmaz. Ses duyulmazsa veya tanıma hata verirse tekrar başlatın. Duraklat düğmesi akışı keser. Baştan, seçili repliği yeniden başlatır.

## Temel konuşma çalışması

1. İngilizce ses ve EN kanalında İngilizce altyazı seçin. Mevcut Tiny.en, Base.en veya Small.en modelini kullanabilirsiniz. Konuşma çalışması sırasında başka bir altyazı üretimi çalışmamalı.
2. **Öğren → Shadowing · Konuşma çalışmaları → Konuş ve değerlendir** seçeneğine dokunun. Mikrofon izni verin ve listeden bir cümle seçin. Arama kutusunu kullanabilirsiniz. Klasik sesli tekrar mikrofon gerektirmez.
3. Sahne bitince **Şimdi konuş** yazısını bekleyin. Yaklaşık bir saniyelik sessizlik kaydı bitirir. Kaydı elle de bitirebilirsiniz. Kayıt en çok 25 saniye sürer. Çalışma için 23 saniyeyi aşmayan satırlar seçilir.
4. Algılanan metin, eksik ve farklı kelimelerle eşleşme puanını inceleyin. Söylenen kelimeler altyazıya göre karşılaştırılır. Konuşma tanıma hatası veya filmden farklı bir altyazı puanı etkileyebilir. Fonetik değerlendirme yapılmaz.
5. **Sesimi dinle**, **Orijinal** ve **Art arda dinle** düğmelerini kullanın. **Yavaş çalış** filmi 0,75× hızda çalar. Hedef düğmesi %70, %80, %90 ve %100 arasında geçiş yapar. Varsayılan %80’dir. Metni gizleme, otomatik ilerleme ve en çok üç otomatik tekrar isteğe bağlıdır. Otomatik geçiş öncesi dört saniye beklenir.
6. Ses bellekte tutulur. Yeni deneme, cümle değiştirme veya ekranı kapatma sonrasında dinlenemez. Uygulama arka plana geçince konuşma çalışması kapanır.

## Telefonda GitHub güncellemesi

1. FilmEnglish-V5.3.zip dosyasını Android’in Download klasörüne indirin. Mevcut uygulamayı silmeyin. Önemli altyazıları önce SRT olarak dışa aktarın.
2. Termux’ta Git ve unzip kurulu olmalı. Gerekirse `pkg install git unzip` çalıştırın. İndirilenler klasörüne erişim yoksa `termux-setup-storage` ile izin verin.
3. Aşağıdaki komutlar paketi geçici klasöre çıkarır. Betik varsayılan olarak `~/FilmEnglish` deposunda çalışır. Bu dizin yoksa Qmandan/FilmEnglish deposunu GitHub’dan klonlar. Yerel dosyalarınızı önce kontrol eder ve değişenleri Git’e ekler.

```bash
ZIP=/sdcard/Download/FilmEnglish-V5.3.zip
D=$(mktemp -d) && unzip -q "$ZIP" -d "$D" && bash "$D/GUNCELLE.sh"
```

4. Listelenen değişiklikleri kontrol edin. Betik başarıyla tamamlanınca GitHub’a göndermek için aşağıdaki komutu çalıştırın.

```bash
cd ~/FilmEnglish && git commit -m "Film English V5.3" && git push origin HEAD
```

Başka bir klasördeki mevcut depo için betiğin sonuna dizin yolunu ekleyin. GitHub’ın kullanıcı doğrulaması gerekebilir. Kaydedilmemiş değişiklik, farklı kaynak veya beklenmeyen dal varsa betik durur. Kendi değişikliklerinizi incelemek için `git status` ve `git diff` kullanın. Kayıtlarınızı silmeyin veya zorla göndermeyin.

5. GitHub’da **Actions → Android APK → son çalışma → Artifacts → FilmEnglish-APK** yolunu izleyin. İnen arşivdeki **app-debug.apk** dosyasını açın.

**Kurulum uyarısı** — Uygulama kimliği `com.filmenglish.player` olarak korundu. Mevcut iş akışı debug APK üretiyor. Android güncelleme için aynı imza anahtarını ister. Yeni GitHub sunucusunda oluşturulan anahtar farklı olabilir. İmza hatasında mevcut uygulamayı kaldırmayın. Eski anahtarı kullanarak derleyin. Uygulamayı silmek yerel modelleri, tercihleri ve dışa aktarılmamış altyazıları silebilir.

### Bilgisayardan ya da boş depoya yükleme

ZIP’i açın. Projenin kökünde `app`, `.github`, `build.gradle`, `settings.gradle` ve `gradle.properties` birlikte bulunmalı. Yeni depoda gizli `.github/workflows/android.yml` dosyasını da ekleyin. Mevcut FilmEnglish deposunda bu iş akışı korunur. Termux betiği kişisel README dosyasını ve GitHub iş akışını değiştirmez. Güncelleyici yalnızca uyumlu V4.1, V5.0, V5.1 ve V5.2 depolarına yöneliktir.

## İlk film

1. **Film seç** ile yerel MP4 açın. Üst satırda müzik işaretinden ses kanalını, EN ve TR düğmelerinden altyazıları seçin. Aynı dilde birden fazla kanal desteklenir.
2. **AI Altyazı → Model seç** ile konuşma modelini seçin. Yüklü Small.en varsayılan olarak korunur. Önce Base.en ile kısa bir karşılaştırma yapabilirsiniz.
3. **Eksikleri tamamla · EN + TR** öğesine dokunun. İngilizce altyazı hazırsa konuşma tanıma atlanır. Türkçesi de hazır olan filmde eldeki altyazılar açılır. Dili belirsiz veya birden çok İngilizce ses varsa doğru İngilizce kanalı seçin.
4. **Oynatıcıya dön** ile filmi başlatabilirsiniz. Hazır satırlar taslak olarak açılır. İşlenen sürenin ötesine sararsanız o bölüm tamamlanana kadar altyazı görünmez. **Durdur** işlendiğinde biten bölümler korunur. Aynı filmi, modeli ve ses kanalını kullanıp **Üretime devam et** seçin.
5. Bittiğinde **AI Altyazı → Son işlem süresi** o filmdeki son başarılı oturumu gösterir. Aynı menüde İngilizce ve Türkçe SRT dosyalarını ayrı ayrı dışa aktarabilirsiniz. Bildirimdeki durdurma isteği, çalışan ses bloğu tamamlanınca uygulanabilir.

| Model | Kullanım |
| --- | --- |
| Small.en | V4.1’deki kalite ayarını ve çözümleme tekrarlarını korur. |
| Base.en | Daha küçük bir konuşma modeli ve tek geçişli çözümleme kullanır. |
| Tiny.en | En küçük seçenektir. Aksanlı veya gürültülü sahnelerde sözcük kaçırabilir. |
| Otomatik | Yüklü modelleri dikkate alır. Normalde Base.en, düşük bellekli telefonda Tiny.en önceliklidir. |

Üç seçenek de İngilizce ses içindir. Dosyalar cihazda ayrı tutulur. Model değiştirmek tamamlanmış altyazıyı silmez. Yarım İngilizce işinde farklı bir model veya ses seçilirse bölümler karışmasın diye İngilizce işlem baştan başlar. Daha önce bitmiş bir filmde yeniden üretmek isterseniz önce SRT’leri yedekleyin. AI menüsündeki silme işlemi o filmin iki AI altyazısını ve ara kayıtlarını siler.

## İzlerken öğrenme

- Dikey ekranda geri, oynat/duraklat ve ileri daima videonun altındadır. Kilitte taşıma düğmeleri de kapanır. Geri tuşuyla kilidi açın. Oynatırken diğer kontroller 3 saniye sonra gizlenir. Ekrana dokunun veya duraklatın. Tam ekranda görüntüye yer açmak için kontroller birlikte gizlenir.
- **Döngü** cümle tekrarını açar ve kapatır. Etkin durumda durum satırı görünür. Uzun basarak A–B aralığını yönetebilirsiniz. **Önceki** ve **Sonraki** cümleler arasında geçer. Sarma sürelerini **⋮ → Video ve ses** altında seçin.
- **Öğren → Dikte** ile cümleyi seçin, dinleyin ve yazın. Normal ve yavaş dinleme, doğru cevap, eksik ve farklı sözcükler bulunur. **Shadowing** için de cümleyi kendiniz seçin.
- **Öğren → Akıllı altyazı** altında çift görünüm, 1,5 saniye gecikmeli Türkçe veya duraklatınca Türkçe seçeneklerinden birini seçin. Gecikmeden kısa satırlarda duraklatarak Türkçeyi görebilirsiniz.
- Bir sözcüğe dokunun. Uygulama eşleşen kalıbı önerir. **Tek kelime** ile yalnızca seçtiğiniz sözcüğe dönün. Oklarla seçimi genişletebilirsiniz. Eşzamanlı karşı satır varsa o satır, yoksa cümlenin cihazdaki çevirisi gösterilir. Bağlam önerileri ve kalıplar yerel kurallara dayanır. Tüm deyimleri tanıması veya her anlamı doğru seçmesi beklenmemelidir.
- İngilizce telaffuz 1× ve 0,7× hızlarda kullanılabilir. Diktedeki 0,75× seçeneği filmin sesini oynatır. Altyazı sırasını ve aralığını **⋮ → Altyazılar → Görünüm ve konum** altında düzenleyin.

## Çevrimdışı kullanım

Bir defa internet bağlantısıyla seçtiğiniz Whisper modelini ve ML Kit Türkçe çeviri modelini indirin. Gerekirse Android ses ayarlarında çevrimdışı İngilizce sesi yükleyin. Uçak moduna geçmeden önce her iki çeviri yönünü ve telaffuzu deneyin. Altyazı üretimi, çeviri ve yerel film oynatma cihazda yapılır. Paket film, APK, imza anahtarı veya model ağırlığı içermez.

Yüksek sıcaklık veya şarja bağlı değilken %15 ve altı pil düzeyi üretimi bekletebilir. Bildirimlere izin verin. Üretim için uygulamayı zorla kapatmayın. Sistemin işlemi sonlandırması halinde aynı filmi yeniden açıp kayıttan devam edin. Zaman tahmini İngilizce aşaması içindir. Yeni bir oturum açmak önceki çalışma süresini son oturuma eklemez.

## Derleme

JDK 17, Gradle 8.9, Android SDK 35, NDK 27.2.12479018 ve CMake 3.22.1. Hedef ARM64, en düşük Android API 23. Proje sistemdeki Gradle’ı veya paketteki GitHub Actions ayarını kullanır. İlk derleme bağımlılıklar ve doğrulanan whisper.cpp 1.7.6 kaynak arşivi için internet gerektirir.

```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Test kapsamını ve cihaz kontrol listesini **V5-TEST.md** dosyasında bulabilirsiniz.
