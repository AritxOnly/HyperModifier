package com.aritxonly.myhypermodifier

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE, application = android.app.Application::class)
class MeituanNavigationPolicyTest {
    @Test
    fun resolvesHomeAndKnownSecondaryActivitiesWhileIgnoringProductAndLoginPages() {
        assertEquals(
            MeituanPageKind.HOME,
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf(MeituanNavigationPolicy.HOME_ACTIVITY, "android.app.Activity"),
            ),
        )
        assertEquals(
            MeituanPageKind.TAKEOUT,
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf(MeituanNavigationPolicy.TAKEOUT_ACTIVITY, "android.app.Activity"),
            ),
        )
        assertEquals(
            MeituanPageKind.TUANGOU,
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf(MeituanNavigationPolicy.TUANGOU_ACTIVITY),
            ),
        )
        assertEquals(
            MeituanPageKind.MSC,
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf(
                    "com.meituan.retail.c.android.msc.MallMSCActivity",
                    MeituanNavigationPolicy.MSC_ACTIVITY,
                ),
            ),
        )
        assertNull(
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf("com.sankuai.waimai.business.restaurant.goodsdetail.GoodDetailActivity"),
            ),
        )
        assertNull(
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf("com.meituan.passport.LoginActivity"),
            ),
        )
    }

    @Test
    fun secondaryToggleControlsOnlySubPages() {
        assertTrue(
            MeituanNavigationPolicy.isPageEnabled(
                page = MeituanPageKind.HOME,
                moduleHooksEnabled = true,
                meituanEnabled = true,
                secondaryEnabled = false,
            ),
        )
        assertFalse(
            MeituanNavigationPolicy.isPageEnabled(
                page = MeituanPageKind.TAKEOUT,
                moduleHooksEnabled = true,
                meituanEnabled = true,
                secondaryEnabled = false,
            ),
        )
        assertTrue(
            MeituanNavigationPolicy.isPageEnabled(
                page = MeituanPageKind.TAKEOUT,
                moduleHooksEnabled = true,
                meituanEnabled = true,
                secondaryEnabled = true,
            ),
        )
        assertFalse(
            MeituanNavigationPolicy.isPageEnabled(
                page = MeituanPageKind.HOME,
                moduleHooksEnabled = true,
                meituanEnabled = false,
                secondaryEnabled = true,
            ),
        )
    }

    @Test
    fun normalizesDynamicHomeAndSecondaryTabLabels() {
        assertEquals(
            "首页",
            MeituanNavigationPolicy.resolveTabLabel(MeituanPageKind.HOME, "回顶部", 0),
        )
        assertEquals(
            "推荐",
            MeituanNavigationPolicy.resolveTabLabel(MeituanPageKind.HOME, "推荐，已选中", 0),
        )
        assertEquals(
            "外卖",
            MeituanNavigationPolicy.resolveTabLabel(MeituanPageKind.TAKEOUT, "外卖首页", 0),
        )
        assertEquals(
            "团购",
            MeituanNavigationPolicy.resolveTabLabel(MeituanPageKind.TUANGOU, "", 0),
        )
        assertEquals(
            "酒店旅行",
            MeituanNavigationPolicy.resolveTabLabel(MeituanPageKind.HOTEL_TRAVEL, null, 0),
        )
        assertEquals(
            "收藏",
            MeituanNavigationPolicy.resolveTabLabel(MeituanPageKind.HOTEL_TRAVEL, "收藏/浏览", 1),
        )
        assertEquals(
            "行程",
            MeituanNavigationPolicy.resolveTabLabel(MeituanPageKind.HOTEL_TRAVEL, "行程/订单", 2),
        )
    }

    @Test
    fun detectsHomeVideoTabAndRejectsProductActionRows() {
        assertTrue(MeituanNavigationPolicy.isHomeVideoTab("video", "推荐"))
        assertTrue(MeituanNavigationPolicy.isHomeVideoTab(null, "视频"))
        assertFalse(MeituanNavigationPolicy.isHomeVideoTab("homepage", "推荐"))

        assertTrue(
            MeituanNavigationPolicy.looksLikeProductActionBar(
                listOf("店铺", "客服", "立即抢购"),
            ),
        )
        assertFalse(
            MeituanNavigationPolicy.looksLikeProductActionBar(
                listOf("酒店旅行", "收藏/浏览", "行程/订单", "我的"),
            ),
        )
    }

    @Test
    fun bottomAnchoredCheckRejectsTopMscTabBar() {
        assertFalse(
            MeituanNavigationPolicy.isBottomAnchoredBar(
                top = 140,
                bottom = 260,
                width = 1120,
                rootWidth = 1120,
                rootHeight = 2436,
                density = 3f,
            ),
        )
        assertTrue(
            MeituanNavigationPolicy.isBottomAnchoredBar(
                top = 2226,
                bottom = 2376,
                width = 1120,
                rootWidth = 1120,
                rootHeight = 2436,
                density = 3f,
            ),
        )
    }

    @Test
    fun homeSlotIgnoresGoneDuplicateTabsWhenReadingTitleAndSelection() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val slot0 = FrameLayout(activity).apply {
            addView(View(activity).apply {
                visibility = View.GONE
                isSelected = true
                contentDescription = "旧标签"
            })
            addView(View(activity).apply {
                visibility = View.VISIBLE
                isSelected = false
                contentDescription = "推荐"
            })
        }
        val slot1 = View(activity).apply {
            visibility = View.VISIBLE
            isSelected = true
            contentDescription = "视频"
        }
        val bar = FrameLayout(activity)
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(slot0)
            addView(slot1)
        }
        bar.addView(row)
        activity.setContentView(bar)
        bar.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(180, View.MeasureSpec.EXACTLY),
        )
        bar.layout(0, 0, 1080, 180)
        row.layout(0, 0, 1080, 180)
        slot0.layout(0, 0, 540, 180)
        slot1.layout(540, 0, 1080, 180)

        val tabs = MeituanFloatingNavigation.resolveMeituanTabViews(bar, MeituanPageKind.HOME)
        assertEquals(2, tabs.size)
        assertEquals("推荐", MeituanFloatingNavigation.resolveMeituanTabLabel(tabs[0], 0, MeituanPageKind.HOME))
        assertEquals("视频", MeituanFloatingNavigation.resolveMeituanTabLabel(tabs[1], 1, MeituanPageKind.HOME))
        assertEquals(1, MeituanFloatingNavigation.resolveMeituanSelectedIndex(bar, tabs, MeituanPageKind.HOME))
    }

    @Test
    fun contentExtensionRemovesAndRestoresLinearLayoutAndRelativeLayoutReservations() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()

        // 1. Vertical LinearLayout (Tuangou pattern)
        val linearRoot = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val linearContent = FrameLayout(activity)
        val linearBar = FrameLayout(activity)
        linearRoot.addView(linearContent, LinearLayout.LayoutParams(1080, 0, 1f))
        linearRoot.addView(linearBar, LinearLayout.LayoutParams(1080, 168))
        activity.setContentView(linearRoot)
        linearRoot.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        linearRoot.layout(0, 0, 1080, 2400)

        val linearController = MeituanContentExtensionController()
        linearController.bind(MeituanPageKind.TUANGOU, linearBar, linearContent)
        linearController.apply()
        assertEquals(-168, (linearBar.layoutParams as ViewGroup.MarginLayoutParams).topMargin)
        linearController.restore()
        assertEquals(0, (linearBar.layoutParams as ViewGroup.MarginLayoutParams).topMargin)

        // 2. RelativeLayout with ABOVE + bottomMargin (Takeout / Home pattern)
        val relRoot = RelativeLayout(activity)
        val relBar = FrameLayout(activity).apply { id = View.generateViewId() }
        val relContent = FrameLayout(activity)
        val barLp = RelativeLayout.LayoutParams(1080, 180).apply {
            addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
        }
        val contentLp = RelativeLayout.LayoutParams(1080, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            addRule(RelativeLayout.ABOVE, relBar.id)
            bottomMargin = 24
        }
        relRoot.addView(relBar, barLp)
        relRoot.addView(relContent, contentLp)
        activity.setContentView(relRoot)
        relRoot.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        relRoot.layout(0, 0, 1080, 2400)

        val relController = MeituanContentExtensionController()
        relController.bind(MeituanPageKind.TAKEOUT, relBar, relContent)
        relController.apply()
        val appliedLp = relContent.layoutParams as RelativeLayout.LayoutParams
        assertEquals(0, appliedLp.getRule(RelativeLayout.ABOVE))
        assertEquals(0, appliedLp.bottomMargin)

        relController.restore()
        val restoredLp = relContent.layoutParams as RelativeLayout.LayoutParams
        assertEquals(relBar.id, restoredLp.getRule(RelativeLayout.ABOVE))
        assertEquals(24, restoredLp.bottomMargin)
    }

    @Test
    fun moduleDefaultsAndScopeIncludeMeituan() {
        val module = ModifierSettingsPresets.moduleDefault()
        assertTrue(module.meituanFloatingNavigationEnabled)
        assertTrue(module.meituanSecondaryNavigationEnabled)

        val system = ModifierSettingsPresets.systemDefault()
        assertFalse(system.meituanFloatingNavigationEnabled)
        assertFalse(system.meituanSecondaryNavigationEnabled)

        assertTrue(ModuleScopePackage.PACKAGES.contains(MeituanNavigationPolicy.PACKAGE_NAME))
    }

    @Test
    fun hotelTravelResolvesIconOnlySelectedTab() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val tab0 = FrameLayout(activity).apply {
            isClickable = true
            addView(ImageView(activity))
        }
        val tab1 = FrameLayout(activity).apply {
            isClickable = true
            addView(TextView(activity).apply { text = "收藏/浏览" })
        }
        val tab2 = FrameLayout(activity).apply {
            isClickable = true
            addView(TextView(activity).apply { text = "行程/订单" })
        }
        val tab3 = FrameLayout(activity).apply {
            isClickable = true
            addView(TextView(activity).apply { text = "我的" })
        }
        val bar = FrameLayout(activity)
        listOf(tab0, tab1, tab2, tab3).forEach(bar::addView)
        activity.setContentView(bar)
        bar.measure(
            View.MeasureSpec.makeMeasureSpec(1120, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(150, View.MeasureSpec.EXACTLY),
        )
        bar.layout(0, 0, 1120, 150)
        listOf(tab0, tab1, tab2, tab3).forEachIndexed { idx, v ->
            v.layout(idx * 280, 0, (idx + 1) * 280, 150)
        }

        val tabs = MeituanFloatingNavigation.resolveMeituanTabViews(bar, MeituanPageKind.HOTEL_TRAVEL)
        assertEquals(4, tabs.size)
        assertSame(tab0, tabs[0])
        assertEquals(
            0,
            MeituanFloatingNavigation.resolveMeituanSelectedIndex(
                bar,
                tabs,
                MeituanPageKind.HOTEL_TRAVEL,
            ),
        )
    }

    @Test
    fun distinctIconCategoriesForTuangouAndMovieTabs() {
        val tuangouIcons = listOf("团购", "神券", "订单").mapIndexed { idx, label ->
            MeituanNavigationPolicy.iconCategoryForLabel(label, MeituanPageKind.TUANGOU, idx)
        }
        assertEquals(
            listOf(
                MeituanIconCategory.HOME,
                MeituanIconCategory.DISCOVER_OR_COUPON,
                MeituanIconCategory.CART_OR_ORDER,
            ),
            tuangouIcons,
        )

        val movieIcons = listOf("电影", "电影/影院", "演出", "商城", "我的").mapIndexed { idx, label ->
            MeituanNavigationPolicy.iconCategoryForLabel(label, MeituanPageKind.MOVIE, idx)
        }
        assertEquals(
            listOf(
                MeituanIconCategory.HOME,
                MeituanIconCategory.VIDEO,
                MeituanIconCategory.DISCOVER_OR_COUPON,
                MeituanIconCategory.CART_OR_ORDER,
                MeituanIconCategory.MINE,
            ),
            movieIcons,
        )
    }

    @Test
    fun windowImmersionSkipsOnlyTakeoutAndEnablesLightNavigationBars() {
        val home = MeituanFloatingNavigation.createTarget(MeituanPageKind.HOME)
        val tuangou = MeituanFloatingNavigation.createTarget(MeituanPageKind.TUANGOU)
        val takeout = MeituanFloatingNavigation.createTarget(MeituanPageKind.TAKEOUT)
        val hotel = MeituanFloatingNavigation.createTarget(MeituanPageKind.HOTEL_TRAVEL)
        val mrn = MeituanFloatingNavigation.createTarget(MeituanPageKind.MRN_CHANNEL)

        assertTrue(home.manageWindowImmersion)
        assertTrue(tuangou.manageWindowImmersion)
        assertFalse(takeout.manageWindowImmersion)
        assertTrue(hotel.manageWindowImmersion)
        assertTrue(mrn.manageWindowImmersion)

        assertEquals(true, home.lightNavigationBars)
        assertEquals(true, takeout.lightNavigationBars)
        assertEquals(true, hotel.lightNavigationBars)
        assertEquals(true, mrn.lightNavigationBars)
    }

    @Test
    fun darkThemeStaysLightAcrossMeituanExceptHomeVideoTab() {
        assertFalse(MeituanNavigationPolicy.resolveDarkTheme(MeituanPageKind.HOME, "homepage", "首页"))
        assertFalse(MeituanNavigationPolicy.resolveDarkTheme(MeituanPageKind.HOME, "cart", "购物车"))
        assertTrue(MeituanNavigationPolicy.resolveDarkTheme(MeituanPageKind.HOME, "video", "推荐"))
        assertTrue(MeituanNavigationPolicy.resolveDarkTheme(MeituanPageKind.HOME, null, "视频"))
        assertFalse(MeituanNavigationPolicy.resolveDarkTheme(MeituanPageKind.TAKEOUT, null, "外卖"))
        assertFalse(MeituanNavigationPolicy.resolveDarkTheme(MeituanPageKind.SHANGOU, null, "闪购"))
        assertFalse(MeituanNavigationPolicy.resolveDarkTheme(MeituanPageKind.HOTEL_TRAVEL, null, "酒店旅行"))
        assertFalse(MeituanNavigationPolicy.resolveDarkTheme(MeituanPageKind.MRN_CHANNEL, null, "美食"))
        assertFalse(MeituanNavigationPolicy.resolveDarkTheme(MeituanPageKind.MSC, null, "首页"))
    }

    @Test
    fun foodAndMrnChannelRoutingAcceptsFoodHomeAndRejectsDetailRoutes() {
        assertEquals(
            MeituanPageKind.MRN_CHANNEL,
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf(MeituanNavigationPolicy.MRN_BASE_ACTIVITY),
            ),
        )
        assertEquals(
            MeituanPageKind.MRN_CHANNEL,
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf(MeituanNavigationPolicy.MRNX_STANDARD_ACTIVITY),
            ),
        )
        assertEquals(
            MeituanPageKind.MRN_CHANNEL,
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf(MeituanNavigationPolicy.FOOD_MRN_ACTIVITY, MeituanNavigationPolicy.MRN_BASE_ACTIVITY),
            ),
        )
        assertTrue(MeituanNavigationPolicy.isFoodMrnIntent("meishi", "food-home", "MeishiHome"))
        assertTrue(MeituanNavigationPolicy.shouldInspectMrnIntent("meishi", "food-home", "MeishiHome"))
        assertFalse(MeituanNavigationPolicy.shouldInspectMrnIntent("meishi", "poi-detail", "PoiDetail"))
        assertFalse(MeituanNavigationPolicy.shouldInspectMrnIntent("hotel", "order-checkout", "Checkout"))
        assertTrue(MeituanNavigationPolicy.looksLikeChannelTabBar(listOf("美食", "必吃榜", "订单", "我的")))
        assertFalse(MeituanNavigationPolicy.looksLikeChannelTabBar(listOf("取消", "重置", "确认")))
    }

    @Test
    fun shangouConstraintLayoutExtensionClearsAndRestoresBottomToTop() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FakeConstraintLayout(activity)
        val bar = FrameLayout(activity).apply { id = View.generateViewId() }
        val content = FrameLayout(activity)
        val fakeParams = FakeConstraintLayout.LayoutParams(1080, 0).apply {
            bottomToTop = bar.id
            bottomToBottom = -1
        }
        root.addView(content, fakeParams)
        root.addView(bar, FakeConstraintLayout.LayoutParams(1080, 156))
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2436, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2436)
        bar.layout(0, 2280, 1080, 2436)

        val controller = MeituanContentExtensionController()
        controller.bind(MeituanPageKind.SHANGOU, bar, content)
        controller.apply()
        assertEquals(-1, fakeParams.bottomToTop)
        assertEquals(0, fakeParams.bottomToBottom)

        controller.restore()
        assertEquals(bar.id, fakeParams.bottomToTop)
        assertEquals(-1, fakeParams.bottomToBottom)
    }

    @Test
    fun takeoutMarginSuppressionBlocksNativeRewriteWhileAppliedAndRestoresAfter() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = RelativeLayout(activity)
        val bar = FrameLayout(activity).apply { id = View.generateViewId() }
        val content = FrameLayout(activity)
        root.addView(
            content,
            RelativeLayout.LayoutParams(1080, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                bottomMargin = 216
            },
        )
        root.addView(
            bar,
            RelativeLayout.LayoutParams(1080, 270).apply { addRule(RelativeLayout.ALIGN_PARENT_BOTTOM) },
        )
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2436, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2436)

        val controller = MeituanContentExtensionController()
        controller.bind(MeituanPageKind.TAKEOUT, bar, content)
        assertNull(MeituanFloatingNavigation.getActiveTakeoutContent())

        controller.apply()
        assertSame(content, MeituanFloatingNavigation.getActiveTakeoutContent())
        assertEquals(0, (content.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin)

        // Simulate TakeoutActivity.A6() rewriting bottomMargin = 220 on any Meituan version:
        val rewrittenLp = RelativeLayout.LayoutParams(1080, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            bottomMargin = 220
        }
        assertTrue(MeituanFloatingNavigation.interceptTakeoutContentLayoutParams(content, rewrittenLp))
        assertEquals(0, rewrittenLp.bottomMargin)

        controller.restore()
        assertNull(MeituanFloatingNavigation.getActiveTakeoutContent())
        assertEquals(220, (content.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin)
    }

    @Test
    fun srFabricBridgeDetectsFlattenedMeishiBottomBarSuppressesAndDispatchesTap() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val container = FrameLayout(activity)
        val receivedEvents = ArrayList<Pair<Int, Pair<Float, Float>>>()
        val surface = object : FrameLayout(activity) {
            override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
                receivedEvents += ev.actionMasked to (ev.x to ev.y)
                return super.dispatchTouchEvent(ev)
            }
        }
        val tab0View = View(activity)
        val tab1View = View(activity)
        val tab2View = View(activity)

        val bgNode = FakeSrNode(left = 0, top = 2226, width = 1120, height = 150)
        val tab0Node = FakeSrNode(left = 151, top = 2246, width = 72, height = 72, view = tab0View).apply {
            mChildren += FakeSrNode(left = 0, top = 0, width = 114, height = 114)
        }
        val tab1Node = FakeSrNode(left = 524, top = 2246, width = 72, height = 114, view = tab1View).apply {
            mChildren += FakeSrNode(left = 0, top = 80, width = 72, height = 34, textValue = "榜单")
        }
        val tab2Node = FakeSrNode(left = 874, top = 2246, width = 120, height = 114, view = tab2View).apply {
            mChildren += FakeSrNode(left = 0, top = 80, width = 120, height = 34, textValue = "我的")
        }
        val rootSr = FakeSrNode(left = 0, top = 0, width = 1120, height = 2376).apply {
            mChildren += bgNode
            mChildren += tab0Node
            mChildren += tab1Node
            mChildren += tab2Node
        }
        val srHost = FakeSelfRenderHost(activity, rootSr)
        surface.addView(srHost, FrameLayout.LayoutParams(1120, 2376))
        container.addView(surface, FrameLayout.LayoutParams(1120, 2376))
        activity.setContentView(container)
        container.measure(
            View.MeasureSpec.makeMeasureSpec(1120, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2376, View.MeasureSpec.EXACTLY),
        )
        container.layout(0, 0, 1120, 2376)

        val proxy = MeituanSrFabricBridge.findOrSyncProxyBar(container, strictChannelLabels = false)
        assertNotNull(proxy)
        val tabs = proxy!!.tabProxies()
        assertEquals(3, tabs.size)
        assertEquals("首页", MeituanFloatingNavigation.resolveMeituanTabLabel(tabs[0], 0, MeituanPageKind.MRN_CHANNEL))
        assertEquals("榜单", MeituanFloatingNavigation.resolveMeituanTabLabel(tabs[1], 1, MeituanPageKind.MRN_CHANNEL))
        assertEquals("我的", MeituanFloatingNavigation.resolveMeituanTabLabel(tabs[2], 2, MeituanPageKind.MRN_CHANNEL))
        assertEquals(0, MeituanSrFabricBridge.resolveSelectedIndex(tabs))

        // Suppress hides background SR node + tab SR nodes + materialized Views
        MeituanSrFabricBridge.setSuppressed(container, true)
        assertEquals(0f, bgNode.getAlpha(), 0.001f)
        assertEquals(0f, bgNode.mInheritedAlpha, 0.001f)
        assertEquals(0f, tab0View.alpha, 0.001f)
        assertEquals(0f, tab1View.alpha, 0.001f)
        assertTrue(bgNode.invalidatedCount > 0)

        // Clicking tab 1 synthesizes DOWN + UP at tab 1 center into surfaceView
        tabs[1].dispatchFabricTap()
        assertEquals(2, receivedEvents.size)
        assertEquals(android.view.MotionEvent.ACTION_DOWN, receivedEvents[0].first)
        assertEquals(android.view.MotionEvent.ACTION_UP, receivedEvents[1].first)
        assertEquals(560f, receivedEvents[0].second.first, 2f)

        // Dispose restores all alphas cleanly and detaches proxy
        MeituanSrFabricBridge.dispose(container)
        assertEquals(1f, bgNode.getAlpha(), 0.001f)
        assertEquals(1f, tab0View.alpha, 0.001f)
        assertNull(proxy.parent)
    }

    @Test
    fun rnContentExtensionExpandsTabEndingAtBarTopAndRestores() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val parent = FrameLayout(activity)
        val tabContent = FrameLayout(activity)
        val bar = FrameLayout(activity)
        parent.addView(tabContent, ViewGroup.LayoutParams(1120, 2226))
        parent.addView(bar, ViewGroup.LayoutParams(1120, 150))
        activity.setContentView(parent)
        parent.measure(
            View.MeasureSpec.makeMeasureSpec(1120, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2376, View.MeasureSpec.EXACTLY),
        )
        parent.layout(0, 0, 1120, 2376)
        tabContent.layout(0, 0, 1120, 2226)
        bar.layout(0, 2226, 1120, 2376)

        val controller = MeituanContentExtensionController()
        controller.bind(MeituanPageKind.HOTEL_TRAVEL, bar, parent)
        controller.apply()
        assertEquals(2376, tabContent.bottom)
        assertEquals(2376, tabContent.height)

        controller.restore()
        assertEquals(2226, tabContent.bottom)
        assertEquals(2226, tabContent.height)
    }

    @Test
    fun shangouFiveTabsReceiveDistinctIcons() {
        val icons = listOf("闪购", "商家", "领优惠", "快闪", "订单").mapIndexed { idx, label ->
            MeituanNavigationPolicy.iconCategoryForLabel(label, MeituanPageKind.SHANGOU, idx)
        }
        assertEquals(
            listOf(
                MeituanIconCategory.HOME,
                MeituanIconCategory.FAVORITE_OR_SEARCH,
                MeituanIconCategory.DISCOVER_OR_COUPON,
                MeituanIconCategory.SCHEDULE_OR_DELIVERY,
                MeituanIconCategory.CART_OR_ORDER,
            ),
            icons,
        )
    }

    @Test
    fun shangouObfuscatedConstraintLayoutExtensionClearsAndRestoresFields() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = ObfuscatedConstraintLayout(activity)
        val bar = FrameLayout(activity).apply { id = View.generateViewId() }
        val content = FrameLayout(activity)
        val contentLp = ObfuscatedConstraintLayout.a(1080, 0).apply {
            h = 0 // topToTop = parent
            j = bar.id // bottomToTop = bar
            k = -1 // bottomToBottom = unset
        }
        val barLp = ObfuscatedConstraintLayout.a(1080, 156).apply {
            h = -1
            j = -1
            k = 0 // bottomToBottom = parent
        }
        root.addView(content, contentLp)
        root.addView(bar, barLp)
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2436, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2436)
        bar.layout(0, 2280, 1080, 2436)

        val controller = MeituanContentExtensionController()
        controller.bind(MeituanPageKind.SHANGOU, bar, content)
        controller.apply()
        assertEquals(-1, contentLp.j)
        assertEquals(0, contentLp.k)

        controller.restore()
        assertEquals(bar.id, contentLp.j)
        assertEquals(-1, contentLp.k)
    }

    private class FakeConstraintLayout(context: android.content.Context) : FrameLayout(context) {
        override fun checkLayoutParams(p: ViewGroup.LayoutParams?): Boolean = p is LayoutParams

        class LayoutParams(width: Int, height: Int) : FrameLayout.LayoutParams(width, height) {
            @JvmField var bottomToTop: Int = -1
            @JvmField var bottomToBottom: Int = -1
        }
    }

    private class ObfuscatedConstraintLayout(context: android.content.Context) : FrameLayout(context) {
        override fun checkLayoutParams(p: ViewGroup.LayoutParams?): Boolean = p is a

        class a(width: Int, height: Int) : FrameLayout.LayoutParams(width, height) {
            @JvmField var h: Int = -1
            @JvmField var j: Int = -1
            @JvmField var k: Int = -1
        }
    }

    private class FakeSelfRenderHost(
        context: android.content.Context,
        @JvmField val mDrawChildHook: FakeSrNode,
    ) : FrameLayout(context)

    @Suppress("unused")
    private class FakeSrNode(
        private val left: Int,
        private val top: Int,
        private val width: Int,
        private val height: Int,
        private val textValue: String = "",
        view: View? = null,
        private val contentDescValue: String? = null,
    ) {
        @JvmField val mChildren = ArrayList<FakeSrNode>()
        @JvmField var mAlpha: Float = 1f
        @JvmField var mInheritedAlpha: Float = 1f
        @JvmField var mView: View? = view
        @JvmField var accessibilityStateSelected: Boolean = false
        var invalidatedCount: Int = 0

        fun getLeft(): Int = left
        fun getTop(): Int = top
        fun getWidth(): Int = width
        fun getHeight(): Int = height
        fun getVisibility(): Int = View.VISIBLE
        fun getText(): CharSequence = textValue
        fun getContentDescription(): CharSequence? = contentDescValue
        fun getAlpha(): Float = mAlpha
        fun setAlpha(alpha: Float) { mAlpha = alpha }
        fun setInheritedAlpha(alpha: Float) { mInheritedAlpha = alpha }
        fun invalidate() { invalidatedCount++ }
        fun requestHostRedraw() { invalidatedCount++ }
    }

    @Test
    fun tuangouSelectionFollowsVisibleSelectedIconEvenWhenTab0KeepsStaleIsSelected() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        fun makeTuangouTab(label: String, staleIsSelected: Boolean, active: Boolean): View {
            return LinearLayout(activity).apply {
                isSelected = staleIsSelected
                addView(ImageView(activity).apply {
                    visibility = if (active) View.GONE else View.VISIBLE
                })
                addView(ImageView(activity).apply {
                    visibility = if (active) View.VISIBLE else View.GONE
                })
                addView(TextView(activity).apply {
                    text = label
                    visibility = if (active && label == "首页") View.GONE else View.VISIBLE
                })
            }
        }
        val bar = FrameLayout(activity)
        val tab0 = makeTuangouTab("首页", staleIsSelected = true, active = false)
        val tab1 = makeTuangouTab("神券", staleIsSelected = false, active = false)
        val tab2 = makeTuangouTab("订单", staleIsSelected = false, active = true)
        val tabs = listOf(tab0, tab1, tab2)
        tabs.forEach(bar::addView)

        assertEquals(
            2,
            MeituanFloatingNavigation.resolveMeituanSelectedIndex(bar, tabs, MeituanPageKind.TUANGOU),
        )
    }

    @Test
    fun isVisibleWithinSubtreeRejectsVisibleChildUnderGoneContainer() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val tabRoot = FrameLayout(activity)
        val hiddenContainer = FrameLayout(activity).apply { visibility = View.GONE }
        val childInsideHidden = ImageView(activity).apply { visibility = View.VISIBLE }
        hiddenContainer.addView(childInsideHidden)
        tabRoot.addView(hiddenContainer)

        assertFalse(MeituanFloatingNavigation.isVisibleWithinSubtree(tabRoot, childInsideHidden))

        hiddenContainer.visibility = View.VISIBLE
        assertTrue(MeituanFloatingNavigation.isVisibleWithinSubtree(tabRoot, childInsideHidden))
    }

    @Test
    fun homeCartClearanceLiftsMainContainerAndRestoresOnOtherTabs() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val main = FrameLayout(activity)
        val bar = FrameLayout(activity)
        root.addView(main, FrameLayout.LayoutParams(1080, 2400).apply { bottomMargin = 144 })
        root.addView(bar, FrameLayout.LayoutParams(1080, 180))
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)
        bar.layout(0, 2220, 1080, 2400)

        val controller = MeituanContentExtensionController()
        controller.bind(MeituanPageKind.HOME, bar, main)
        controller.dockClearancePx = 250

        // Home tab: bottom margin cleared to 0
        controller.reserveContentBottomClearance = false
        controller.apply()
        assertEquals(0, (main.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin)

        // Cart tab: bottom margin reserves exact dock clearance for sticky checkout bar
        controller.reserveContentBottomClearance = true
        controller.apply()
        assertEquals(250, (main.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin)

        // Switch back to Home tab: margin cleared again
        controller.reserveContentBottomClearance = false
        controller.apply()
        assertEquals(0, (main.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin)

        // Restore: returns original 144px host reservation
        controller.restore()
        assertEquals(144, (main.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin)
    }

    @Test
    fun mscRelativeLayoutRemovesAboveBottomLayoutAndRespectsCartClearance() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val g0 = RelativeLayout(activity)
        val bottomLayout = LinearLayout(activity).apply { id = View.generateViewId() }
        val tabBar = RelativeLayout(activity).apply { id = View.generateViewId() }
        val webLayout = FrameLayout(activity)
        bottomLayout.addView(tabBar, LinearLayout.LayoutParams(1080, 150))
        g0.addView(
            bottomLayout,
            RelativeLayout.LayoutParams(1080, 150).apply { addRule(RelativeLayout.ALIGN_PARENT_BOTTOM) },
        )
        g0.addView(
            webLayout,
            RelativeLayout.LayoutParams(1080, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                addRule(RelativeLayout.ABOVE, bottomLayout.id)
            },
        )
        activity.setContentView(g0)
        g0.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        g0.layout(0, 0, 1080, 2400)

        val controller = MeituanContentExtensionController()
        controller.bind(MeituanPageKind.MSC, tabBar, webLayout)
        controller.dockClearancePx = 240
        controller.apply()

        val appliedLp = webLayout.layoutParams as RelativeLayout.LayoutParams
        assertEquals(0, appliedLp.getRule(RelativeLayout.ABOVE))
        assertEquals(0, appliedLp.bottomMargin)

        // Switch to Supermarket Cart tab: keeps checkout bar above floating capsule
        controller.reserveContentBottomClearance = true
        controller.apply()
        assertEquals(240, (webLayout.layoutParams as RelativeLayout.LayoutParams).bottomMargin)

        controller.restore()
        val restoredLp = webLayout.layoutParams as RelativeLayout.LayoutParams
        assertEquals(bottomLayout.id, restoredLp.getRule(RelativeLayout.ABOVE))
        assertEquals(0, restoredLp.bottomMargin)
    }

    @Test
    fun mscLabelSkipsBadgeTextViewAndReadsUnreadCount() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val tab = RelativeLayout(activity).apply {
            addView(TextView(activity).apply {
                text = "购物车"
                visibility = View.INVISIBLE
                background = null
            })
            addView(TextView(activity).apply {
                text = "12"
                visibility = View.VISIBLE
                setBackgroundColor(0xFFFF0000.toInt())
            })
        }

        assertEquals("购物车", MeituanFloatingNavigation.resolveMscTabRawLabel(tab))
        assertEquals("12", MeituanFloatingNavigation.resolveMeituanUnreadLabel(tab, MeituanPageKind.MSC))
        assertTrue(MeituanNavigationPolicy.isMscCartTab("pages/shopcart/index", "购物车"))
        assertEquals("分类", MeituanNavigationPolicy.inferMscLabelFromPagePath("pages/category/index", 1))
        assertEquals("会员", MeituanNavigationPolicy.inferMscLabelFromPagePath("pages/vip/index", 2))
        assertEquals("会员", MeituanNavigationPolicy.inferMscLabelFromPagePath("pages/promo/index", 2))
    }

    @Test
    fun srTextExtractionPrefersChildTextOverInternalContentDescriptionId() {
        val iconNode = FakeSrNode(
            left = 0, top = 0, width = 72, height = 72,
            contentDescValue = "tabitem-icon-discover",
        )
        val textNode = FakeSrNode(
            left = 0, top = 74, width = 72, height = 36,
            textValue = "发现",
        )
        val tabNode = FakeSrNode(
            left = 280, top = 2280, width = 280, height = 156,
            contentDescValue = "tabitem-icon-discover",
        ).apply {
            mChildren.add(iconNode)
            mChildren.add(textNode)
        }
        assertEquals("发现", MeituanSrFabricBridge.extractSrText(tabNode))

        val idOnlyNode = FakeSrNode(
            left = 0, top = 0, width = 72, height = 72,
            contentDescValue = "tabitem-icon-only",
        )
        assertNull(MeituanSrFabricBridge.extractSrText(idOnlyNode))
    }

    @Test
    fun rnContentExtensionReachesDeepNestedSubTabContainersAndRestores() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val bar = FrameLayout(activity)
        var current: ViewGroup = root
        val chain = ArrayList<FrameLayout>()
        // Simulate 16 nested MRN/Shield wrapper containers stopping at y=2280 (barTop)
        repeat(16) {
            val layer = FrameLayout(activity)
            current.addView(layer, FrameLayout.LayoutParams(1120, 2280))
            chain += layer
            current = layer
        }
        root.addView(bar, FrameLayout.LayoutParams(1120, 156))
        activity.setContentView(root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1120, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2436, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1120, 2436)
        chain.forEach { it.layout(0, 0, 1120, 2280) }
        bar.layout(0, 2280, 1120, 2436)

        val controller = MeituanContentExtensionController()
        controller.bind(MeituanPageKind.MRN_CHANNEL, bar, root)
        controller.apply()
        assertEquals(2436, chain.last().bottom)

        controller.restore()
        assertEquals(2280, chain.last().bottom)
    }

    @Test
    fun distinctIconsForMeishiShangouHotelAndDrugTabsAndLegworkRouting() {
        assertEquals(
            MeituanPageKind.LEGWORK,
            MeituanNavigationPolicy.resolvePageKind(
                sequenceOf(MeituanNavigationPolicy.LEGWORK_SEND_ONE_MORE_ACTIVITY),
            ),
        )
        val meishiIcons = listOf("美食", "发现", "优惠", "我的订单").mapIndexed { idx, label ->
            MeituanNavigationPolicy.iconCategoryForLabel(label, MeituanPageKind.MRN_CHANNEL, idx)
        }
        assertEquals(4, meishiIcons.toSet().size)

        val hotelIcons = listOf("酒店旅行", "收藏", "旅行助手", "行程", "我的").mapIndexed { idx, label ->
            MeituanNavigationPolicy.iconCategoryForLabel(label, MeituanPageKind.HOTEL_TRAVEL, idx)
        }
        assertEquals(5, hotelIcons.toSet().size)

        val drugIcons = listOf("首页", "健康档案", "健康管家", "订单", "我的").mapIndexed { idx, label ->
            MeituanNavigationPolicy.iconCategoryForLabel(label, MeituanPageKind.DRUG, idx)
        }
        assertEquals(5, drugIcons.toSet().size)
        assertEquals("健康管家", MeituanNavigationPolicy.resolveTabLabel(MeituanPageKind.DRUG, "小团健康管家", 2))

        // Dynamic promo tabs on Shangou never repeat HOME icon
        assertTrue(
            MeituanNavigationPolicy.iconCategoryForLabel("满29减3元", MeituanPageKind.SHANGOU, 1) !=
                MeituanIconCategory.HOME,
        )
        assertTrue(
            MeituanNavigationPolicy.iconCategoryForLabel("车厘子自由", MeituanPageKind.SHANGOU, 3) !=
                MeituanIconCategory.HOME,
        )
    }
}
