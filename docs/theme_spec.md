# HyperOS Tema Yapısı Spesifikasyonu (Cihaz Çıktısı)

> Doğrulanmış Cihaz Raporu Zamanı: `2026-12-12T12:34:03.287768Z`

## Cihaz ve Root Bilgisi
- **Model (`ro.product.model`):** `2602EPTC0G`
- **Android Sürümü (`ro.build.version.release`):** `17`
- **HyperOS Sürümü (`ro.mi.os.version.name`):** `OS4.0`
- **Root Sağlayıcı (`su -v`):** `11307:APatch`

## Tema Dosya Yolları ve İzinler (`/data/system/theme/`)
- **Hedef Simge Arşivi Yolu:** `/data/system/theme/icons` (stok temada başlangıçta yok — `ORIGINAL_ABSENT` durumu normaldir)
- **Doğrulanmış Sahip / Grup:** `system_theme:system_theme`
- **Doğrulanmış Dosya İzni:** `664` (`-rw-rw-r--`)
- **Doğrulanmış SELinux Bağlamı:** `u:object_r:theme_data_file:s0`
- **Dizin İçeriği (`ls -laZ /data/system/theme/`):**
```text
drwxrwxrwx  6 system_theme system_theme u:object_r:theme_data_file:s0             3452 2026-12-11 20:10 .
drwx------  2 system_theme system_theme u:object_r:theme_data_file:s0:c512,c768   3452 2026-11-29 21:42 .runtime
drwxrwxr-x  2 system_theme system_theme u:object_r:theme_data_file:s0:c512,c768   3452 2026-12-11 16:02 compatibility-v12
drwxrwxr-x  2 system_theme system_theme u:object_r:theme_data_file:s0:c512,c768   3452 2026-11-29 21:42 fonts
drwxrwxr-x  2 system_theme system_theme u:object_r:theme_data_file:s0:c512,c768   3452 2026-12-11 16:02 rights
```

## `com.miui.home` ve Sistem Önbellek Yolları
- `/data/system/theme_magic` (`drwxrwxrwx system_theme:system_theme u:object_r:theme_data_file:s0`) — `customized_icons` ve `customized_icons_1` alt dizinleri temizlenir
- `/data/user/0/com.miui.home/cache` (`drwxrws--x u0_a172:u0_a172_cache u:object_r:app_data_file:s0:c512,c768`)
- `/data/user/0/com.miui.home/files` (`drwxrwx--x u0_a172:u0_a172 u:object_r:app_data_file:s0:c512,c768`)
- `/data/system/package_cache` (`drwx------ system:system u:object_r:system_data_file:s0`)

## Arşiv İçi Yapı (Stok / Hedef Şema)
- **Stok Arama Yolları:** `/system/media/theme/default/icons`, `/product/media/theme/default/icons`, `/mi_ext/product/media/theme/default/icons`, `/system_ext/media/theme/default/icons`
- **Varsayılan Dizin Şeması (Fallback):** `res/drawable-xxhdpi/<packageName>.png`
- **Sıkıştırma Biçimi:** `ZipEntry.STORED` (sıkıştırmasız, ön-hesaplı CRC32 + boyut)
- **Meta Dosyalar:** Varsa stok arşivdeki `theme_values.xml` / `config.xml` / `transform_config.xml` korunur

## Başlatıcı Sistem Ayar Anahtarları
- **Global:** `is_default_icon` (rapor anında `0`; özel tema enjeksiyonunda `0`, stok geri yüklemede önceki değer veya `1`)
- **System (Faz 4 için):** `miui_home_no_word_model=1`, `miui_home_only_widget_no_word_model=0`, `miui_home_animation_rate=1`
