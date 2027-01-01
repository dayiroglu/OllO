# OllO

**Android araç ekranları için açık kaynak launcher: aracınıza dijital kokpit.**

[English](README.md) · Türkçe

[**Son APK’yı indir**](https://github.com/dayiroglu/OllO/releases/latest) · Android 6.0+ · GPL-3.0

![Sahne teması](docs/screenshots/scene.jpg)

## Özellikler

- **Kokpit:** GPS hız göstergesi, analog saat, pusula, yol bilgisayarı, gün doğumu ve batımı
- **Müzik:** müzik uygulamanızı yönetir ya da cihazdaki ve USB’deki şarkıları kendi oynatıcısıyla çalar
- **İnternet radyosu** ve favori istasyonlar
- Kokpit içinde **web tarayıcı**, kısayollar ve yakınlaştırma
- **Harita:** yol tarifli çevrimiçi harita ve çevrimdışı `.map` dosyaları
- **Telefon:** son aramalar, favoriler ve tuş takımı. Araç ekranı kendisi arayamıyorsa numara aracın telefon uygulamasına gönderilir
- **Araç bakımı:** tarihe veya kilometreye göre hatırlatma, yakıt takibi ve menzil
- **Hava durumu:** bulunduğunuz yer veya seçtiğiniz şehir
- **Sesli komut:** soru sorma, arama, yol tarifi, müzik ve ses, gece modu, uygulama açma
- **Direksiyon tuşları** atanabilir
- **OBD (deneysel):** ELM327 adaptörle (Bluetooth veya Wi-Fi) motor devri, su sıcaklığı, akü voltajı ve arıza kodları; demo modu var
- **Size göre ayar:** uygulama çubuğunun yeri ve düğmeleri, kartlar, renkler, açık ve koyu mod, yedekleme
- **Uygulama içi güncelleme** (GitHub sürümlerinden)

Diller: Türkçe, English, Español, Français, Deutsch, Italiano, Русский, العربية, हिन्दी

## Temalar

| Tema | | Ücret |
|---|---|---|
| Klasik | Tüm kokpit kartları | Ücretsiz |
| Renkli | Renkli 3D görünüm, trip ve pusula | Bağışla açılır |
| Sahne | Yolu, aracı, rengi, zamanı ve plakayı siz seçin | Bağışla açılır |

Renkli ve Sahne yatay ekran içindir.

## Sahne teması

- **7 yol:** bozkır, bozkır 2, şehir, şehir 2, doğa, köy, orman; her biri gündüz, gün batımı ve gece
- **15 araç** (hatchback, sedan, SUV), **8 renk** ve kendi plakanız
- **Hava efektleri:** yağmur, kar, sis ve kapalı hava; hava durumuna göre otomatik ya da elle seçilir
- Yol, hızınıza göre akar
- Saatin yanındaki tuş Sahne temasını açar (**<**) ve Renkli temaya döner (**>**)

## Ekran görüntüleri

| | |
|---|---|
| ![Sahne teması](docs/screenshots/scene.jpg) | ![Sahne teması, yağmur](docs/screenshots/scene-rain.jpg) |
| ![Sahne teması, radyo](docs/screenshots/scene-radio.jpg) | ![Renkli tema](docs/screenshots/colorful.jpg) |
| ![Klasik tema](docs/screenshots/classic.jpg) | ![Tema ayarları](docs/screenshots/themes.jpg) |
| ![Radyo](docs/screenshots/radio.jpg) | ![Radyo, açık mod](docs/screenshots/radio-light.jpg) |
| ![Müzik](docs/screenshots/music.jpg) | ![Bakımlar](docs/screenshots/maintenance.jpg) |
| ![Uygulama çubuğu ayarı](docs/screenshots/app-bar.jpg) | ![Sahne temasında tarayıcı](docs/screenshots/scene-browser.jpg) |

## Kurulum

1. APK’yı [Releases](https://github.com/dayiroglu/OllO/releases/latest) sayfasından indirin.
2. Araç ekranında açın ve o kaynaktan kuruluma izin verin.
3. OllO’yu açıp **Ayarlar**’dan varsayılan ana ekran yapın.

İzinler yalnız ilgili özellik için kullanılır: konum (hız, yol, harita), mikrofon (sesli komut), rehber ve telefon (arama), Bluetooth (OBD), bildirim erişimi (şarkı bilgisi).

Lütfen ayarları araç park halindeyken yapın.

## Derleme

Her gönderim GitHub Actions ile derlenir (`.github/workflows/build.yml`).

## Veri kaynakları

Open-Meteo, OpenStreetMap, OpenFreeMap, OSRM, radio-browser.info, iTunes (kapak resmi).

## Lisans

[GPL-3.0](LICENSE). Hata veya fikir için [issue açın](https://github.com/dayiroglu/OllO/issues).
