# Geliştirme Planı ve İlerleme Takibi (Root Odaklı)

## Faz 1: Root Çekirdeği, Sistem Analizörü ve `IconEngine`
- [x] Gradle (Kotlin DSL + Version Catalog) + `libsu` bağımlılığı
- [x] `RootShellManager`: APatch/KernelSU/Magisk root doğrulama ve güvenli komut çalıştırıcı
- [x] `RootThemeInspector`: `/data/system/theme` dosya yolları, `ls -lZ`, ZIP yapısı ve `com.miui.home` önbellek tarayıcı + rapor dışa aktarımı
- [x] `BackupManager`: İlk `/data/system/theme/icons` yedeği + SHA-256 doğrulama
- [x] `RootWallpaperProvider`: Sistem duvar kağıdını root/WallpaperManager ile okuma ve baskın palet çıkarımı
- [x] `AppRepository`: Başlatılabilir uygulamaların taranması
- [x] `IconEngine`: 4 iOS modu (`DEFAULT`, `DARK`, `TINTED`, `AUTO`), adaptive + legacy işleme, LRU önbellek
- [x] `PreviewScreen` + `RootDiagnosticsSheet`: Root durumu, sistem raporu kopyalama/kaydetme, 4 modlu canlı önizleme
- [x] `IconEngine` ve `RootThemeInspector` ayrıştırıcı birim testleri

## Faz 2: `ThemePackager` ve Canlı Root Enjeksiyonu
- [x] Faz 1 raporundan `docs/theme_spec.md` dolduruldu
- [x] `ThemePackager`: Doğrulanmış şemaya göre HyperOS `icons` arşivi oluşturucu
- [x] `RootThemeInjector`: Atomik yazma, `chown`/`chmod`/`chcon` koruma, önbellek temizleme, başlatıcı yenileme
- [x] "Uygula" ve "Orijinali Geri Yükle" akışı

## Faz 3: iOS Alt Panel Arayüzü (`CustomizeSheet`)
- [x] Şeffaf + `FLAG_SHOW_WALLPAPER` + buzlu cam alt panel `CustomizeActivity`
- [x] Gerçek duvar kağıdı bitmap'i üzerinde çalışan renk damlalığı
- [x] Duvar kağıdı karartma, 4 mod kartı, Hue/Yoğunluk kaydırıcıları (Küçük/Büyük anahtarı kapsam dışı bırakıldı)
- [x] Hızlı Ayarlar Karesi (`TileService`) ve kısayol entegrasyonu

## Faz 4: Safe-Mode Koruması (Büyük Simge ve Otomatik Senkron Kaldırıldı)
- [~] ~~HyperOS büyük/metinsiz simge sistem anahtarlarının root ile uygulanması~~ *(Kapsam Dışı / Kaldırıldı)*
- [~] ~~Karanlık mod / duvar kağıdı değişiminde otomatik yeniden paketleme~~ *(Kapsam Dışı / Kaldırıldı)*
- [x] Başlatıcı çökme algılayıcı (hafif Safe-Mode otomatik geri yükleme — 25 sn)

## Faz 5: Performans, Artımlı Yama ve Yayın Akışı
- [x] `versionCode` + `lastUpdateTime` tabanlı paralel disk önbelleği
- [x] Yeni kurulan uygulamalar için otomatik artımlı tema güncellemesi
- [x] GitHub Actions derleme iş akışı

## Yayın Durumu (`v1.0.0`)
- [x] `versionCode = 1`, `versionName = "1.0.0"`, R8/ProGuard (`isMinifyEnabled = true`, `isShrinkResources = true`) ve opsiyonel release imzalama
- [x] `LICENSE` (GPL-3.0), `CHANGELOG.md`, `README.md`, `.github/ISSUE_TEMPLATE/bug_report.md`
- [x] `./gradlew testDebugUnitTest assembleDebug assembleRelease` doğrulandı (`HyperIconStudio-v1.0.0-debug.apk` & `HyperIconStudio-v1.0.0-release.apk`)