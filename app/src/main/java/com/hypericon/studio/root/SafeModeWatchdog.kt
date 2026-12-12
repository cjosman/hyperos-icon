package com.hypericon.studio.root

import com.hypericon.studio.data.StylePreferences
import com.hypericon.studio.model.SafeModeStatus
import kotlinx.coroutines.delay

fun interface LauncherPidProvider {
    suspend fun getLauncherPid(): String?
}

interface WatchdogClock {
    fun nowMs(): Long
    suspend fun delayMs(ms: Long)
}

object SystemWatchdogClock : WatchdogClock {
    override fun nowMs(): Long = System.currentTimeMillis()
    override suspend fun delayMs(ms: Long) = delay(ms)
}

class RootLauncherPidProvider(
    private val rootShell: RootCommandExecutor
) : LauncherPidProvider {
    override suspend fun getLauncherPid(): String? {
        return rootShell.exec("pidof com.miui.home").out
            .firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }
}

/**
 * Lightweight post-injection Safe-Mode watchdog (~25s window).
 * Waits 2s for launcher restart, then polls `pidof com.miui.home` every 2s.
 * Automatically triggers [onRestoreOriginal] on 3+ PID changes or 3 consecutive empty PIDs.
 */
class SafeModeWatchdog(
    private val pidProvider: LauncherPidProvider,
    private val clock: WatchdogClock = SystemWatchdogClock,
    private val stylePreferences: StylePreferences? = null
) {

    companion object {
        const val INITIAL_SETTLE_DELAY_MS = 2_000L
        const val POLL_INTERVAL_MS = 2_000L
        const val TOTAL_SAMPLES = 13 // 2s settle + 12 intervals (24s) ~= 25s window
        const val MAX_PID_CHANGES = 3
        const val MAX_CONSECUTIVE_EMPTY = 3
    }

    suspend fun monitorAfterInjection(
        onRestoreOriginal: suspend () -> Unit
    ): SafeModeStatus {
        clock.delayMs(INITIAL_SETTLE_DELAY_MS)

        var lastValidPid: String? = null
        var pidChangeCount = 0
        var consecutiveEmptyCount = 0

        for (sample in 0 until TOTAL_SAMPLES) {
            val pid = pidProvider.getLauncherPid()?.trim()?.takeIf { it.isNotBlank() }

            if (pid == null) {
                consecutiveEmptyCount++
                if (consecutiveEmptyCount >= MAX_CONSECUTIVE_EMPTY) {
                    val reason = "Başlatıcı art arda $consecutiveEmptyCount kontrolde (6 sn) yanıt vermedi."
                    return triggerRecovery(reason, onRestoreOriginal)
                }
            } else {
                consecutiveEmptyCount = 0
                if (lastValidPid != null && pid != lastValidPid) {
                    pidChangeCount++
                    if (pidChangeCount >= MAX_PID_CHANGES) {
                        val reason = "Başlatıcı 25 sn içinde $pidChangeCount kez yeniden başladı (çökme döngüsü)."
                        return triggerRecovery(reason, onRestoreOriginal)
                    }
                }
                lastValidPid = pid
            }

            if (sample < TOTAL_SAMPLES - 1) {
                clock.delayMs(POLL_INTERVAL_MS)
            }
        }

        val now = clock.nowMs()
        val passedStatus = SafeModeStatus(
            lastCheckEpochMs = now,
            lastCheckPassed = true,
            triggeredRecovery = false
        )
        stylePreferences?.saveSafeModeStatus(passedStatus)
        return passedStatus
    }

    private suspend fun triggerRecovery(
        reason: String,
        onRestoreOriginal: suspend () -> Unit
    ): SafeModeStatus {
        runCatching { onRestoreOriginal() }

        val now = clock.nowMs()
        val status = SafeModeStatus(
            lastCheckEpochMs = now,
            lastCheckPassed = false,
            triggeredRecovery = true,
            recoveryReason = reason,
            recoveryEpochMs = now
        )
        stylePreferences?.saveSafeModeStatus(status)
        return status
    }
}
