package com.aritxonly.myhypermodifier

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView
import androidx.compose.ui.graphics.asAndroidBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE, application = android.app.Application::class)
class NativeTabIconSnapshotterTest {
    @Test
    fun lightModePreservesPureWhiteIconsFromDarkSubPages() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.resources.configuration.uiMode =
            (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                Configuration.UI_MODE_NIGHT_NO
        val source = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            for (x in 4..11) {
                for (y in 4..11) {
                    setPixel(x, y, Color.WHITE)
                }
            }
        }
        val imageView = ImageView(activity).apply {
            setImageDrawable(BitmapDrawable(activity.resources, source))
        }
        val snapshotter = NativeTabIconSnapshotter(activity.resources, activity.theme)

        val pair = snapshotter.snapshot(imageView, imageView, selected = true)

        assertNotNull(pair)
        val mask = pair!!.selectedMonochrome.asAndroidBitmap()
        assertEquals(255, Color.alpha(mask.getPixel(8, 8)))
        assertEquals(0, Color.alpha(mask.getPixel(0, 0)))
    }

    @Test
    fun lightModeStillStripsWhiteInnerCutoutFromDarkIcons() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.resources.configuration.uiMode =
            (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                Configuration.UI_MODE_NIGHT_NO
        val source = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            for (x in 2..13) {
                for (y in 2..13) {
                    setPixel(x, y, Color.rgb(40, 40, 40))
                }
            }
            for (x in 6..9) {
                for (y in 6..9) {
                    setPixel(x, y, Color.WHITE)
                }
            }
        }
        val imageView = ImageView(activity).apply {
            setImageDrawable(BitmapDrawable(activity.resources, source))
        }
        val snapshotter = NativeTabIconSnapshotter(activity.resources, activity.theme)

        val pair = snapshotter.snapshot(imageView, imageView, selected = false)

        assertNotNull(pair)
        val mask = pair!!.unselectedMonochrome.asAndroidBitmap()
        assertTrue(Color.alpha(mask.getPixel(3, 3)) > 200)
        assertEquals(0, Color.alpha(mask.getPixel(7, 7)))
    }

    @Test
    fun darkModePreservesPureDarkIconsFromLightSubPages() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.resources.configuration.uiMode =
            (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                Configuration.UI_MODE_NIGHT_YES
        val pixels = IntArray(4) { Color.BLACK }
        val snapshotter = NativeTabIconSnapshotter(activity.resources, activity.theme)

        assertFalse(snapshotter.shouldStripBackgroundCutout(pixels, dark = true))
    }
}
