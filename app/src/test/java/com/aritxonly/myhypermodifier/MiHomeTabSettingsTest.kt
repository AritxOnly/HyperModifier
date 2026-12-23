package com.aritxonly.myhypermodifier

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class MiHomeTabSettingsTest {
    @Test fun selectionSurfaceCanBeDisabledWithoutChangingNavigation() {
        val context = RuntimeEnvironment.getApplication()
        val store = ModifierSettingsStore
        val initial = store.load(context)
        assertEquals(true, initial.miHomeFloatingSelectionEnabled)
        val changed = initial.copy(
            miHomeNavigation = initial.miHomeNavigation.copy(floatingSelectionEnabled = false),
        )
        store.save(context, changed)
        assertEquals(false, store.load(context).miHomeFloatingSelectionEnabled)
        assertEquals(initial.miHomeFloatingNavigationEnabled, store.load(context).miHomeFloatingNavigationEnabled)
        assertEquals(false, store.toBundle(changed).getBoolean(MiHomeNavigationPolicy.FLOATING_SELECTION_KEY, true))
        val backup = store.backupValues(context)
        store.save(context, initial)
        store.restoreBackup(context, backup)
        assertEquals(false, store.load(context).miHomeFloatingSelectionEnabled)
    }

    @Test fun hiddenTabsSurviveSaveExportAndRestore() {
        val context = RuntimeEnvironment.getApplication()
        val store = ModifierSettingsStore
        val initial = store.load(context)
        assertEquals(0, initial.miHomeHiddenTabs)
        val hidden = MiHomeTab.PRODUCT.bit or MiHomeTab.SHOP.bit
        val chosen = initial.copy(miHomeNavigation = initial.miHomeNavigation.copy(hiddenTabs = hidden))
        store.save(context, chosen)
        assertEquals(hidden, store.load(context).miHomeHiddenTabs)
        assertEquals(hidden, store.toBundle(chosen).getInt(MiHomeNavigationPolicy.HIDDEN_TABS_KEY))
        val backup = store.backupValues(context)
        store.save(context, initial)
        store.restoreBackup(context, backup)
        assertEquals(hidden, store.load(context).miHomeHiddenTabs)
    }
}
