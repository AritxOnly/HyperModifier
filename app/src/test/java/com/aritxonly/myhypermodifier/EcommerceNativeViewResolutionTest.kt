package com.aritxonly.myhypermodifier

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.TabHost
import android.widget.TabWidget
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
class EcommerceNativeViewResolutionTest {
    private class TestTabHost(context: Context) : TabHost(context)
    private class TestCainiaoNavigation(context: Context) : FrameLayout(context) {
        fun getTabSize(): Int = childCount
        fun getTabView(index: Int): View = getChildAt(index)
    }

    @Test
    fun taobaoResolvesTheTabWidgetInsteadOfTheFullScreenTabHost() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val host = TestTabHost(activity)
        root.addView(
            host,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        activity.setContentView(root)
        host.addView(TabWidget(activity).apply { id = android.R.id.tabs })
        host.addView(FrameLayout(activity).apply { id = android.R.id.tabcontent })
        host.setup()
        repeat(3) { index ->
            host.tabWidget.addView(View(activity).apply { contentDescription = "tab-$index" })
        }
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)

        assertEquals(3, host.tabWidget.tabCount)
        val resolved = root.findTaobaoTabWidget(setOf(TestTabHost::class.java.name))

        assertNotNull(resolved)
        assertSame(host.tabWidget, resolved)
        assertSame(host, resolved?.findTabHostAncestor())
    }

    @Test
    fun cainiaoUsesStableTabMethodsBeforeLayout() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val navigation = TestCainiaoNavigation(activity)
        repeat(5) { index ->
            navigation.addView(View(activity).apply { contentDescription = "tab-$index" })
        }
        root.addView(navigation)
        activity.setContentView(root)

        val resolved = root.findCainiaoNavigation(
            setOf(TestCainiaoNavigation::class.java.name),
        )
        val tabs = navigation.directTabViews("getTabSize", "getTabView", 10)

        assertSame(navigation, resolved)
        assertEquals(5, tabs.size)
        assertSame(navigation.getChildAt(0), tabs.first())
        assertSame(navigation.getChildAt(4), tabs.last())
    }

    @Test
    fun qqFallsBackToTheHostTabWidgetWhenTheConcreteClassIsRenamed() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val host = TestTabHost(activity)
        root.addView(
            host,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        activity.setContentView(root)
        host.addView(TabWidget(activity).apply { id = android.R.id.tabs })
        host.addView(FrameLayout(activity).apply { id = android.R.id.tabcontent })
        host.setup()
        repeat(4) { index ->
            host.tabWidget.addView(View(activity).apply { contentDescription = "tab-$index" })
        }

        assertSame(host.tabWidget, findQQTabWidget(root))
    }

    @Test
    fun xianyuNeverRunsHomeNavigationDiscoveryOnProductDetails() {
        assertFalse(
            EcommerceNavigationTargets.specFor("com.taobao.idlefish")
                ?.allowSecondaryActivities ?: true,
        )
    }

    @Test
    fun taobaoAllowsDynamicHomeContainerActivities() {
        assertTrue(
            EcommerceNavigationTargets.specFor("com.taobao.taobao")
                ?.allowSecondaryActivities ?: false,
        )
    }

    @Test
    fun otherEcommerceHomeNavigationOnlyRunsOnMainActivities() {
        listOf(
            "com.xunmeng.pinduoduo",
            "com.jingdong.app.mall",
            "com.taobao.idlefish",
            "com.ss.android.ugc.livelite",
            "com.cainiao.wireless",
        ).forEach { packageName ->
            assertFalse(
                EcommerceNavigationTargets.specFor(packageName)
                    ?.allowSecondaryActivities ?: true,
            )
        }
    }

    @Test
    fun taobaoProductDetailActionLabelsAreRejectedEvenWhenOneIsSelected() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val labels = listOf("现在下单 承诺", "店铺", "限时补贴44元", "商品评价")
        repeat(4) { index ->
            root.addView(
                View(activity).apply {
                    isClickable = true
                    isSelected = index == 0
                    contentDescription = labels[index]
                },
            )
        }
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)
        repeat(4) { index ->
            root.getChildAt(index).layout(index * 270, 2200, index * 270 + 240, 2380)
        }

        assertNull(
            root.findBestBottomBar(
                exactClassNames = emptySet(),
                labels = listOf("首页", "视频", "逛逛", "消息", "购物车", "我的"),
            ),
        )
    }

    @Test
    fun taobaoHomeNavigationFallsBackToASelectedBottomRow() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        repeat(5) { index ->
            root.addView(
                View(activity).apply {
                    isClickable = true
                    isSelected = index == 0
                    contentDescription = "home-tab-$index"
                },
            )
        }
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)
        repeat(5) { index ->
            root.getChildAt(index).layout(index * 210, 2200, index * 210 + 190, 2380)
        }

        assertNotNull(
            root.findBestBottomBar(
                exactClassNames = emptySet(),
                labels = listOf("首页", "视频", "逛逛", "消息", "购物车", "我的"),
            ),
        )
    }

    @Test
    fun compactChromeShellsStayLocalAndSkipTheFullScreenHost() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val pageHost = FrameLayout(activity)
        val chrome = FrameLayout(activity)
        val bar = View(activity)
        chrome.addView(bar, FrameLayout.LayoutParams(1080, 180))
        pageHost.addView(chrome, FrameLayout.LayoutParams(1080, 180))
        pageHost.addView(
            View(activity),
            FrameLayout.LayoutParams(1080, 180).apply { topMargin = 2200 },
        )
        root.addView(pageHost, FrameLayout.LayoutParams(1080, 2400))
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)
        pageHost.layout(0, 0, 1080, 2400)
        chrome.layout(0, 2200, 1080, 2380)
        bar.layout(0, 0, 1080, 180)

        val shells = compactNativeChromeShells(bar)

        assertSame(chrome, shells.first())
        assertFalse(shells.contains(pageHost))
    }

    @Test
    fun jingdongRoundedDockBackdropIsHiddenWithNavigationGroup() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.resources.displayMetrics.density = 3f
        val root = FrameLayout(activity)
        val bottomHost = FrameLayout(activity)
        val chrome = FrameLayout(activity)
        val backdrop = View(activity)
        val bar = View(activity)
        chrome.addView(backdrop, FrameLayout.LayoutParams(1080, 210).apply { topMargin = 45 })
        chrome.addView(bar, FrameLayout.LayoutParams(1080, 195))
        bottomHost.addView(chrome, FrameLayout.LayoutParams(1080, 255))
        root.addView(bottomHost, FrameLayout.LayoutParams(1080, 255).apply { topMargin = 2181 })
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2436, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2436)
        bottomHost.layout(0, 2181, 1080, 2436)
        chrome.layout(0, 0, 1080, 255)
        backdrop.layout(0, 45, 1080, 255)
        bar.layout(0, 0, 1080, 195)

        val shells = compactNativeChromeShells(bar)

        assertTrue(shells.contains(chrome))
        assertTrue(shells.contains(bottomHost))
        assertFalse(shells.contains(root))
    }

    @Test
    fun taobaoCompactTabHostIsHiddenWithItsNavigationBackground() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val host = TestTabHost(activity)
        val bar = View(activity)
        host.addView(bar)
        activity.setContentView(host)
        host.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(182, View.MeasureSpec.EXACTLY),
        )
        host.layout(0, 0, 1080, 182)
        bar.layout(0, 26, 1080, 182)

        val shells = findTaobaoChromeShells(bar)

        assertTrue(shells.contains(host))
    }

    @Test
    fun taobaoReservesBottomNavigationInsetAboveGestureBar() {
        val spec = EcommerceNavigationTargets.specFor("com.taobao.taobao")!!
        val target = EcommerceNavigationTargets.createTarget(spec)
        assertTrue(target.stableNavigationInset)
        assertFalse(target.ignoreBottomNavigationInset)
        assertTrue(target.retainReplacementDuringCover)
        assertNotNull(target.resolveContentHost)
    }

    @Test
    fun taobaoResolvesRealContentHostSiblingInsteadOfDummyInsideTabHost() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val tbTabFragmentId = 0x7f0a1504
        val mainFragment = FrameLayout(activity)
        val realContent = FrameLayout(activity).apply { id = tbTabFragmentId }
        val host = TestTabHost(activity).apply { id = android.R.id.tabhost }
        val innerLinear = android.widget.LinearLayout(activity)
        val dummyContent = FrameLayout(activity).apply { id = tbTabFragmentId }
        val tabWidget = TabWidget(activity).apply { id = android.R.id.tabs }
        innerLinear.addView(FrameLayout(activity).apply { id = android.R.id.tabcontent })
        innerLinear.addView(dummyContent, android.widget.LinearLayout.LayoutParams(1080, 0))
        innerLinear.addView(tabWidget)
        host.addView(innerLinear)
        mainFragment.addView(
            realContent,
            FrameLayout.LayoutParams(1080, 2400).apply { bottomMargin = 144 },
        )
        mainFragment.addView(host, FrameLayout.LayoutParams(1080, 168))
        activity.setContentView(mainFragment)

        val resolved = findTaobaoContentHost(tabWidget, tbTabFragmentId)

        assertSame(realContent, resolved)
    }

    @Test
    fun scrollableBottomPaddingSkipsTopHeaderScrollViewAndPadsBottomFeed() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val contentHost = FrameLayout(activity)
        val topTicker = android.widget.ScrollView(activity)
        val mainFeed = android.widget.ScrollView(activity)
        contentHost.addView(topTicker)
        contentHost.addView(mainFeed)
        activity.setContentView(contentHost)
        contentHost.layout(0, 0, 1080, 2436)
        topTicker.layout(180, 280, 600, 396)
        mainFeed.layout(0, 415, 1080, 2436)

        val padding = InjectedScrollableContentBottomPadding(contentHost)
        assertTrue(padding.apply(276))
        assertEquals(0, topTicker.paddingBottom)
        assertTrue(topTicker.clipToPadding)
        assertEquals(276, mainFeed.paddingBottom)
        assertFalse(mainFeed.clipToPadding)

        padding.dispose()
        assertEquals(0, mainFeed.paddingBottom)
        assertTrue(mainFeed.clipToPadding)
    }

    @Test
    fun taobaoVideoTabDisablesScrollableBottomPaddingAndDetectsDarkMode() {
        val spec = EcommerceNavigationTargets.specFor("com.taobao.taobao")!!
        val target = EcommerceNavigationTargets.createTarget(spec)
        assertTrue(isTaobaoVideoTabLabel("视频"))
        assertTrue(isTaobaoVideoTabLabel("DISCOVER"))
        assertTrue(isTaobaoVideoTabLabel("逛逛"))
        assertFalse(isTaobaoVideoTabLabel("首页"))
        assertFalse(isTaobaoVideoTabLabel("购物车"))
        assertTrue(isTaobaoCartTabLabel("购物车"))
        assertTrue(target.useHardwareBackdrop)

        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val tabs = listOf("首页", "视频", "消息", "购物车", "我的淘宝").map { label ->
            android.widget.TextView(activity).apply { text = label }
        }
        assertTrue(target.shouldApplyContentBottomPadding(tabs, 0))
        assertFalse(target.shouldApplyContentBottomPadding(tabs, 1))
        assertFalse(target.shouldApplyContentBottomPadding(tabs, 3))

        assertTrue(isDarkColor(android.graphics.Color.BLACK))
        assertFalse(isDarkColor(android.graphics.Color.WHITE))
        assertFalse(isDarkColor(android.graphics.Color.TRANSPARENT))
    }

    @Test
    fun taobaoContentMarginControllerExtendsHomeAndVideoClearsCartAndRestores() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val contentHost = FrameLayout(activity)
        val bar = View(activity)
        root.addView(contentHost, FrameLayout.LayoutParams(1120, 2436).apply { bottomMargin = 144 })
        root.addView(bar, FrameLayout.LayoutParams(1120, 168))
        activity.setContentView(root)
        root.layout(0, 0, 1120, 2436)
        bar.layout(0, 2268, 1120, 2436)

        val controller = TaobaoContentMarginController().apply {
            bind(bar, contentHost)
            dockClearancePx = 252
            replacing = true
        }

        // Home tab: content extends to the bottom of the screen.
        controller.onCartTab = false
        controller.apply(activity.window.decorView)
        assertEquals(0, (contentHost.layoutParams as FrameLayout.LayoutParams).bottomMargin)

        // Cart tab: content reserves exact floating-dock clearance so Weex checkout bar clears dock.
        controller.onCartTab = true
        controller.apply(activity.window.decorView)
        assertEquals(252, (contentHost.layoutParams as FrameLayout.LayoutParams).bottomMargin)

        // Full-screen video hiding the native tab bar: never restore 48dp margin while replacing.
        bar.visibility = View.INVISIBLE
        controller.apply(activity.window.decorView)
        assertEquals(0, (contentHost.layoutParams as FrameLayout.LayoutParams).bottomMargin)

        // Disabling or disposing restores original 48dp (144px) margin.
        controller.restore()
        assertEquals(144, (contentHost.layoutParams as FrameLayout.LayoutParams).bottomMargin)
    }

    @Test
    fun taobaoDarkModePaintsParentSurfaceBehindCartMarginAndRestoresOriginalBackground() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val originalBg = android.graphics.drawable.ColorDrawable(android.graphics.Color.WHITE)
        val mainFragment = FrameLayout(activity).apply { background = originalBg }
        val contentHost = FrameLayout(activity)
        val bar = View(activity)
        mainFragment.addView(contentHost, FrameLayout.LayoutParams(1120, 2436).apply { bottomMargin = 144 })
        mainFragment.addView(bar, FrameLayout.LayoutParams(1120, 168))
        activity.setContentView(mainFragment)
        mainFragment.layout(0, 0, 1120, 2436)
        bar.layout(0, 2268, 1120, 2436)

        val darkSurface = 0xFF141414.toInt()
        val controller = TaobaoContentMarginController().apply {
            bind(bar, contentHost)
            dockClearancePx = 252
            replacing = true
            onCartTab = true
            darkMode = true
            darkSurfaceColor = darkSurface
        }

        controller.apply(activity.window.decorView)
        assertEquals(252, (contentHost.layoutParams as FrameLayout.LayoutParams).bottomMargin)
        assertEquals(darkSurface, extractSolidColor(mainFragment.background))

        // Switching back to light mode restores the original parent background.
        controller.darkMode = false
        controller.apply(activity.window.decorView)
        assertSame(originalBg, mainFragment.background)

        // Re-entering dark mode and then disposing restores both margin and background.
        controller.darkMode = true
        controller.apply(activity.window.decorView)
        assertEquals(darkSurface, extractSolidColor(mainFragment.background))
        controller.restore()
        assertSame(originalBg, mainFragment.background)
        assertEquals(144, (contentHost.layoutParams as FrameLayout.LayoutParams).bottomMargin)
    }

    @Test
    fun taobaoExtractsSolidColorFromWrappedAndGradientDrawables() {
        val dark = 0xFF121212.toInt()
        val gradient = android.graphics.drawable.GradientDrawable().apply { setColor(dark) }
        val inset = android.graphics.drawable.InsetDrawable(gradient, 0)
        assertEquals(dark, extractSolidColor(gradient))
        assertEquals(dark, extractSolidColor(inset))
    }
}
