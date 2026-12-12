# ProGuard / R8 rules for HyperIcon Studio

# libsu (topjohnwu superuser)
-keep class com.topjohnwu.superuser.** { *; }
-dontwarn com.topjohnwu.superuser.**

# Domain models & enums
-keep class com.hypericon.studio.model.** { *; }

# Manifest components
-keep class com.hypericon.studio.HyperIconApp { *; }
-keep class com.hypericon.studio.MainActivity { *; }
-keep class com.hypericon.studio.ui.customize.CustomizeActivity { *; }
-keep class com.hypericon.studio.tile.CustomizeTileService { *; }
-keep class com.hypericon.studio.packager.PackageChangeReceiver { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Jetpack Compose & Lifecycle
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(android.app.Application);
}
