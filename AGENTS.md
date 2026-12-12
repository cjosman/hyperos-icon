# AGENTS.md — Root Odaklı Proje Kuralları ve Mimari Kısıtlar

## Proje Özeti
Rootlu HyperOS 4 (Android 17+) cihazlarda iOS benzeri simge özelleştirme (Açık, Koyu, Renkli/Tinted, Otomatik, Küçük/Büyük) sunan, `libsu` tabanlı Jetpack Compose uygulaması ve sistem tema enjektörü.

## Mimari İlkeler (Kesin Kurallar)
1. **Root-First Mimari:**
   - Uygulama yalnızca rootlu cihazlar içindir (APatch, KernelSU, Magisk). Rootsuz fallback/workaround için gereksiz karmaşıklık yazma; root yoksa kullanıcıya net bir root erişim hatası göster.
   - Tüm root komutları `com.github.topjohnwu.libsu` üzerinden yürütülür (`Runtime.getRuntime().exec("su")` kullanma).
2. **Klasik Launcher3 / Java Xposed Hook YASAĞI:**
   - `com.android.launcher3`, `BubbleTextView`, `IconCache`, `ShortcutIcon` veya tahminî `com.miui.home` Java sınıf/metot adları YAZMA.
   - Simge değişikliği Kotlin `IconEngine` + root sistem teması enjeksiyonu ile yapılır.
3. **Faz Disiplini:**
   - Yalnızca aktif faz kapsamındaki dosyaları uygula. Faz 1'de `/data/system/theme/` altına yazma veya `com.miui.home` öldürme işlemi YAPMA (Faz 1 yalnızca root okuma, sistem analizi, yedekleme ve simge önizlemesi yapar).
   - Her faz bitiminde `docs/PLAN.md` ilerleme kutularını güncelle.
4. **Doğrulama Olmadan Sistem Yolu Varsayma:**
   - HyperOS tema arşiv yapısı, izinler, SELinux bağlamı ve `Settings` anahtarları cihazdan `RootThemeInspector` ile doğrulanıp `docs/theme_spec.md` içine kaydedilir. Yazma işlemlerinde (Faz 2+) yalnızca doğrulanmış değerler kullanılır.
5. **Güvenlik ve Geri Alınabilirlik:**
   - Sistem tema dosyasına yazmadan önce (Faz 2+) SHA-256 doğrulamalı orijinal yedek zorunludur.
   - Her zaman tek tıkla çalışan "Orijinali Geri Yükle" yolu bulunmalıdır.

## Teknoloji ve Kod Standartları
- **Dil:** Kotlin (Coroutines + StateFlow).
- **UI:** Jetpack Compose + Material 3 (XML layout kullanma).
- **Root Kütüphanesi:** `com.github.topjohnwu.libsu:core` (gerekirse `io`).
- **SDK:** `minSdk = 34`, `compileSdk` / `targetSdk` ortamda kurulu en yüksek kararlı Android SDK.
- **Dayanıklılık:** `IconEngine` her simgeyi `runCatching` ile işlemeli; bozuk/vektörel/legacy simgelerde orijinal rasterize simgeye düşmelidir.
- **UI Dili:** Türkçe. Kod, sınıf adları ve teknik yorumlar İngilizce.

## Teslimat Kuralı
Her faz sonunda raporla:
1. Oluşturulan/değiştirilen dosyalar.
2. `./gradlew testDebugUnitTest assembleDebug` sonucu.
3. Cihaz üzerinde doğrulama adımları.