package com.hypericon.studio.root

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypericon.studio.data.StylePreferences
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SafeModeWatchdogTest {

    private class FakeClock(private var currentMs: Long = 1_000_000L) : WatchdogClock {
        override fun nowMs(): Long = currentMs
        override suspend fun delayMs(ms: Long) {
            currentMs += ms
        }
    }

    @Test
    fun monitorAfterInjection_stablePid_passesWithoutRecovery() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = StylePreferences(context.getSharedPreferences("wd_stable_p5", Context.MODE_PRIVATE))

        var restoreCount = 0
        val watchdog = SafeModeWatchdog(
            pidProvider = { "4242" },
            clock = FakeClock(),
            stylePreferences = prefs
        )

        val status = watchdog.monitorAfterInjection { restoreCount++ }

        assertEquals(0, restoreCount)
        assertEquals(true, status.lastCheckPassed)
        assertFalse(status.triggeredRecovery)
        assertEquals(true, prefs.loadSafeModeStatus().lastCheckPassed)
    }

    @Test
    fun monitorAfterInjection_threePidChanges_triggersRecovery() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = StylePreferences(context.getSharedPreferences("wd_crashloop_p5", Context.MODE_PRIVATE))

        val pidSequence = ArrayDeque(listOf("100", "101", "102", "103", "104"))
        var restoreCount = 0
        val watchdog = SafeModeWatchdog(
            pidProvider = { pidSequence.removeFirstOrNull() ?: "104" },
            clock = FakeClock(),
            stylePreferences = prefs
        )

        val status = watchdog.monitorAfterInjection { restoreCount++ }

        assertEquals(1, restoreCount)
        assertEquals(false, status.lastCheckPassed)
        assertTrue(status.triggeredRecovery)
        assertTrue(prefs.loadSafeModeStatus().triggeredRecovery)
    }

    @Test
    fun monitorAfterInjection_threeConsecutiveEmptyPids_triggersRecovery() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = StylePreferences(context.getSharedPreferences("wd_empty_p5", Context.MODE_PRIVATE))

        val pidSequence = ArrayDeque<String?>(listOf("500", null, "", "   "))
        var restoreCount = 0
        val watchdog = SafeModeWatchdog(
            pidProvider = { pidSequence.removeFirstOrNull() },
            clock = FakeClock(),
            stylePreferences = prefs
        )

        val status = watchdog.monitorAfterInjection { restoreCount++ }

        assertEquals(1, restoreCount)
        assertTrue(status.triggeredRecovery)
        assertEquals(false, status.lastCheckPassed)
    }
}
