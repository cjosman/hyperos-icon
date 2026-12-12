package com.hypericon.studio.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import com.hypericon.studio.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class AppRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val resolveInfoByComponent = ConcurrentHashMap<String, ResolveInfo>()

    suspend fun loadLauncherApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = packageManager.queryIntentActivities(
            launcherIntent,
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
        )

        val seenComponents = HashSet<String>()
        val collator = Collator.getInstance(Locale.forLanguageTag("tr"))
        resolveInfoByComponent.clear()

        resolveInfos
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                val pkg = activityInfo.packageName ?: return@mapNotNull null
                val rawAct = activityInfo.name.orEmpty()
                val normalizedAct = when {
                    rawAct.startsWith(".") -> "$pkg$rawAct"
                    rawAct.isNotEmpty() && !rawAct.contains('.') -> "$pkg.$rawAct"
                    else -> rawAct
                }
                val componentKey = "$pkg/$normalizedAct"
                if (!seenComponents.add(componentKey)) return@mapNotNull null

                resolveInfoByComponent[componentKey] = info

                val label = runCatching {
                    info.loadLabel(packageManager)?.toString()?.trim()
                }.getOrNull().orEmpty().ifEmpty { pkg }

                val pkgInfo = runCatching {
                    packageManager.getPackageInfo(
                        pkg,
                        PackageManager.PackageInfoFlags.of(0L)
                    )
                }.getOrNull()

                InstalledApp(
                    packageName = pkg,
                    activityName = normalizedAct,
                    label = label,
                    targetActivity = activityInfo.targetActivity,
                    versionCode = pkgInfo?.longVersionCode ?: 0L,
                    lastUpdateTime = pkgInfo?.lastUpdateTime ?: 0L
                )
            }
            .sortedWith { a, b ->
                val labelCmp = collator.compare(a.label, b.label)
                if (labelCmp != 0) labelCmp else a.componentKey.compareTo(b.componentKey)
            }
    }

    suspend fun loadLauncherAppsForPackage(packageName: String): List<InstalledApp> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            `package` = packageName
        }
        val resolveInfos = packageManager.queryIntentActivities(
            launcherIntent,
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
        )
        val seenComponents = HashSet<String>()
        val pkgInfo = runCatching {
            packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0L)
            )
        }.getOrNull()

        resolveInfos.mapNotNull { info ->
            val activityInfo = info.activityInfo ?: return@mapNotNull null
            val pkg = activityInfo.packageName ?: return@mapNotNull null
            val rawAct = activityInfo.name.orEmpty()
            val normalizedAct = when {
                rawAct.startsWith(".") -> "$pkg$rawAct"
                rawAct.isNotEmpty() && !rawAct.contains('.') -> "$pkg.$rawAct"
                else -> rawAct
            }
            val componentKey = "$pkg/$normalizedAct"
            if (!seenComponents.add(componentKey)) return@mapNotNull null

            resolveInfoByComponent[componentKey] = info

            val label = runCatching {
                info.loadLabel(packageManager)?.toString()?.trim()
            }.getOrNull().orEmpty().ifEmpty { pkg }

            InstalledApp(
                packageName = pkg,
                activityName = normalizedAct,
                label = label,
                targetActivity = activityInfo.targetActivity,
                versionCode = pkgInfo?.longVersionCode ?: 0L,
                lastUpdateTime = pkgInfo?.lastUpdateTime ?: 0L
            )
        }
    }

    fun loadAppIcon(app: InstalledApp): Drawable? {
        val cachedResolveInfo = resolveInfoByComponent[app.componentKey]
        if (cachedResolveInfo != null) {
            val fromResolveInfo = runCatching {
                cachedResolveInfo.loadIcon(packageManager)
            }.getOrNull()
            if (fromResolveInfo != null) return fromResolveInfo
        }

        return runCatching {
            val act = app.normalizedActivityName
            if (act.isNotEmpty()) {
                val component = ComponentName(app.packageName, act)
                val queryIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    this.component = component
                }
                val resolved = packageManager.queryIntentActivities(
                    queryIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                ).firstOrNull()
                resolved?.loadIcon(packageManager) ?: packageManager.getActivityIcon(component)
            } else {
                packageManager.getApplicationIcon(app.packageName)
            }
        }.recoverCatching {
            packageManager.getApplicationIcon(app.packageName)
        }.getOrNull()
    }
}
