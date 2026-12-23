package com.aritxonly.myhypermodifier

import android.content.Context
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class NavigationBackdropSettingsTest {
    // Keep the process-wide preference listener and loaded flag isolated from other bootstraps.
    @Config(instrumentedPackages = ["com.aritxonly.myhypermodifier"])
    @Test fun runningTargetReceivesChangesThroughPreferenceListener() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("backdrop", Context.MODE_PRIVATE)
        prefs.edit().putInt(BackdropCaptureCadence.KEY, 15).commit()
        ModuleSettings.setRemotePreferences(prefs)
        assertEquals(15, ModuleSettings.navigationBackdropRefreshRate)
        val changed = CountDownLatch(1)
        ModuleSettings.onChanged {
            if (ModuleSettings.navigationBackdropRefreshRate == 120) changed.countDown()
        }
        prefs.edit().putInt(BackdropCaptureCadence.KEY, 120).commit()
        assertTrue(changed.await(5, TimeUnit.SECONDS))
    }

    @Test fun samplingRateSurvivesBackupAndRejectsUnknownValues() {
        val context = RuntimeEnvironment.getApplication()
        val store = ModifierSettingsStore
        assertEquals(-1, store.load(context).navigationGlass.backdropRefreshRate)
        val chosen = ModifierSettings(navigationGlass = NavigationGlassSettings(
            backdropRefreshRate = -1, parameters = NavigationGlassParameters.Default.encode(), hiddenNavigationLift = 12f,
        ))
        store.save(context, chosen)
        assertEquals(-1, store.load(context).navigationGlass.backdropRefreshRate)
        assertEquals(-1, store.toBundle(chosen).getInt("navigation_backdrop_refresh_rate"))
        val backup = store.backupValues(context)
        store.save(context, chosen.copy(navigationGlass = chosen.navigationGlass.copy(backdropRefreshRate = 144)))
        assertEquals(-1, store.load(context).navigationGlass.backdropRefreshRate)
        store.restoreBackup(context, backup)
        val restored = store.load(context).navigationGlass
        assertEquals(-1, restored.backdropRefreshRate)
        assertEquals(chosen.navigationGlass.parameters, restored.parameters)
        assertEquals(12f, restored.hiddenNavigationLift)
    }
}
