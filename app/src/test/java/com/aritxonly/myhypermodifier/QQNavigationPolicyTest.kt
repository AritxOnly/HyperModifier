package com.aritxonly.myhypermodifier

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ScrollView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE, application = android.app.Application::class)
class QQNavigationPolicyTest {
    @Test
    fun hidesForSearchOrChatEditors() {
        assertFalse(qqNavigationShouldShow(
            barVisible = true,
            drawerOpen = false,
            editorVisible = true,
        ))
    }

    @Test
    fun hidesWhileTheAccountDrawerIsOpen() {
        assertFalse(qqNavigationShouldShow(
            barVisible = true,
            drawerOpen = true,
            editorVisible = false,
        ))
    }

    @Test
    fun showsOnlyForTheTopLevelNativeBar() {
        assertTrue(qqNavigationShouldShow(
            barVisible = true,
            drawerOpen = false,
            editorVisible = false,
        ))
        assertFalse(qqNavigationShouldShow(
            barVisible = false,
            drawerOpen = false,
            editorVisible = false,
        ))
    }

    @Test
    fun compactsOnlyTheQqDockOnTablets() {
        assertTrue(qqUsesCompactTabletDock(
            LargeScreenDevicePolicy.TABLET,
            SocialNavigationKind.QQ,
        ))
        assertFalse(qqUsesCompactTabletDock(
            LargeScreenDevicePolicy.FOLDABLE,
            SocialNavigationKind.QQ,
        ))
        assertFalse(qqUsesCompactTabletDock(
            LargeScreenDevicePolicy.TABLET,
            SocialNavigationKind.WeChat,
        ))
    }

    @Test
    fun findsQQContentBottomReservationsWithoutStrippingScrollableClearance() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val dragHost = FrameLayout(activity).apply {
            setPadding(0, 0, 0, 60)
        }
        val tabContent = FrameLayout(activity).apply {
            id = android.R.id.tabcontent
            setPadding(0, 0, 0, 162)
        }
        val lebaFrame = FrameLayout(activity).apply {
            setPadding(0, 0, 0, 60)
        }
        val scrollList = ScrollView(activity).apply {
            clipToPadding = false
            setPadding(0, 0, 0, 222)
        }
        val bar = View(activity)
        lebaFrame.addView(scrollList, FrameLayout.LayoutParams(1080, 2400))
        tabContent.addView(lebaFrame, FrameLayout.LayoutParams(1080, 2400))
        dragHost.addView(tabContent, FrameLayout.LayoutParams(1080, 2400))
        dragHost.addView(bar, FrameLayout.LayoutParams(1080, 162))
        root.addView(dragHost, FrameLayout.LayoutParams(1080, 2400))
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)
        dragHost.layout(0, 0, 1080, 2400)
        tabContent.layout(0, 0, 1080, 2400)
        lebaFrame.layout(0, 0, 1080, 2400)
        scrollList.layout(0, 0, 1080, 2400)
        bar.layout(0, 2238, 1080, 2400)

        val phoneReservations = findQQContentBottomReservations(bar, includeAncestors = true)
        assertEquals(listOf(tabContent, lebaFrame, dragHost), phoneReservations)
        assertFalse(phoneReservations.contains(scrollList))

        val foldableReservations = findQQContentBottomReservations(bar, includeAncestors = false)
        assertEquals(listOf(tabContent, lebaFrame), foldableReservations)
    }

    @Test
    fun qqChromeShellsIncludeBottomDividerSibling() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.resources.displayMetrics.density = 3f
        val dragHost = FrameLayout(activity)
        val divider = View(activity)
        val bar = View(activity)
        dragHost.addView(divider, FrameLayout.LayoutParams(1080, 1))
        dragHost.addView(bar, FrameLayout.LayoutParams(1080, 162))
        activity.setContentView(dragHost)
        dragHost.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        dragHost.layout(0, 0, 1080, 2400)
        divider.layout(0, 2237, 1080, 2238)
        bar.layout(0, 2238, 1080, 2400)

        val shells = qqNavigationChromeShells(bar)
        assertTrue(shells.contains(divider))
    }
}
