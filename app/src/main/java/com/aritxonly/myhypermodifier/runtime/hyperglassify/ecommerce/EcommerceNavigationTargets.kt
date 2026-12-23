package com.aritxonly.myhypermodifier

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TabHost
import android.widget.TabWidget
import android.widget.TextView
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.view.WindowCompat
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.WeakHashMap
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Carrier
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.SearchDevice

internal data class EcommerceNavigationSpec(
    val packageName: String,
    val logName: String,
    val testedVersion: String,
    val activityClassNames: List<String>,
    val allowSecondaryActivities: Boolean = false,
)

private val largeScreenDevice = LargeScreenDevicePolicy.isLargeScreenDevice()

internal object EcommerceNavigationTargets {
    private val specs = listOf(
        EcommerceNavigationSpec(
            packageName = "com.xunmeng.pinduoduo",
            logName = "拼多多",
            testedVersion = "8.23.0",
            activityClassNames = listOf(
                "com.xunmeng.pinduoduo.ui.activity.MainFrameActivity",
                "com.xunmeng.pinduoduo.ui.activity.HomeActivity",
            ),
        ),
        EcommerceNavigationSpec(
            packageName = "com.taobao.taobao",
            logName = "淘宝",
            testedVersion = "10.65.10",
            activityClassNames = listOf("com.taobao.tao.TBMainActivity"),
            // Taobao hosts the real home container behind several dynamic Activity wrappers.
            // Dynamic hosts are allowed, but product-page action rows are rejected below.
            allowSecondaryActivities = true,
        ),
        EcommerceNavigationSpec(
            packageName = "com.jingdong.app.mall",
            logName = "京东",
            testedVersion = "15.7.50",
            activityClassNames = listOf("com.jingdong.app.mall.MainFrameActivity"),
        ),
        EcommerceNavigationSpec(
            packageName = "com.taobao.idlefish",
            logName = "闲鱼",
            testedVersion = "7.28.10",
            activityClassNames = listOf("com.taobao.idlefish.maincontainer.activity.MainActivity"),
            // Product details are a second Activity in the same task. It has no app tab bar and
            // must never run the semantic/geometric home-bar fallback on its touch stream.
            allowSecondaryActivities = false,
        ),
        EcommerceNavigationSpec(
            packageName = "com.ss.android.ugc.livelite",
            logName = "抖音商城",
            testedVersion = "40.1.0",
            activityClassNames = listOf("com.ss.android.ugc.aweme.main.MainActivity"),
        ),
        EcommerceNavigationSpec(
            packageName = "com.cainiao.wireless",
            logName = "菜鸟",
            testedVersion = "8.11.508",
            activityClassNames = listOf("com.cainiao.wireless.homepage.view.activity.HomePageActivity"),
        ),
    )
    private val delegates = HashMap<String, EcommerceNavigationDelegate>()

    fun specFor(packageName: String): EcommerceNavigationSpec? =
        specs.firstOrNull { it.packageName == packageName }

    fun delegateFor(packageName: String): EcommerceNavigationDelegate? {
        val spec = specFor(packageName) ?: return null
        return synchronized(delegates) {
            delegates.getOrPut(packageName) {
                EcommerceNavigationDelegate(createTarget(spec))
            }
        }
    }

    fun enabledFor(packageName: String): Boolean = when (packageName) {
        "com.xunmeng.pinduoduo" -> ModuleSettings.pinduoduoFloatingNavigationEnabled
        "com.taobao.taobao" -> ModuleSettings.taobaoFloatingNavigationEnabled
        "com.jingdong.app.mall" -> ModuleSettings.jingdongFloatingNavigationEnabled
        "com.taobao.idlefish" -> ModuleSettings.xianyuFloatingNavigationEnabled
        "com.ss.android.ugc.livelite" -> ModuleSettings.douyinMallFloatingNavigationEnabled
        "com.cainiao.wireless" -> ModuleSettings.cainiaoFloatingNavigationEnabled
        else -> false
    }

    internal fun createTarget(spec: EcommerceNavigationSpec): NativeViewBottomBarTarget {
        val classNames = when (spec.packageName) {
            "com.xunmeng.pinduoduo" ->
                setOf("com.xunmeng.pinduoduo.ui_home_activity.widget.tab.PddTabView")
            "com.taobao.taobao" ->
                setOf("com.taobao.tao.navigation.TBFragmentTabHost")
            "com.jingdong.app.mall" ->
                setOf("com.jingdong.common.unification.navigationbar.newbar.NavigationGroup")
            "com.taobao.idlefish" ->
                setOf("com.taobao.idlefish.maincontainer.MainNavigateTabIndicator")
            "com.ss.android.ugc.livelite" ->
                setOf(
                    "com.ss.android.ugc.aweme.homepage.tab.bottom.ui.tabbar.container.MainBottomTabContainer",
                )
            "com.cainiao.wireless" ->
                setOf("com.cainiao.commonlibrary.navigation.NavigationView")
            else -> emptySet()
        }
        val fallbackLabels = when (spec.packageName) {
            "com.xunmeng.pinduoduo" ->
                listOf("首页", "推荐", "聊天", "我的", "个人中心")
            "com.taobao.taobao" ->
                listOf("首页", "视频", "逛逛", "消息", "购物车", "我的")
            "com.jingdong.app.mall" ->
                listOf("首页", "秒杀", "逛", "发现", "新品", "购物车", "我的")
            "com.taobao.idlefish" ->
                listOf("首页", "附近", "发布", "消息", "我的")
            "com.ss.android.ugc.livelite" ->
                listOf("首页", "商城", "分类", "购物车", "订单", "消息", "我的")
            else ->
                listOf(
                    "首页", "发现", "裹裹权益", "驿站生活", "学生专享", "超值购",
                    "全部快递", "积分", "消息", "我的",
                )
        }
        return NativeViewBottomBarTarget(
            logName = spec.logName,
            testedVersion = spec.testedVersion,
            // Taobao already supplies a page-colored native surface. The shared gradient becomes
            // a visible full-width rectangle behind the floating capsule in both themes.
            bottomEdgeMask = spec.packageName != "com.taobao.taobao",
            showNavigationShadowInLight = spec.packageName != "com.taobao.taobao",
            bottomBarClassNames = classNames,
            resolveBottomBar = { root ->
                when (spec.packageName) {
                    "com.taobao.taobao" ->
                        root.findTaobaoTabWidget(classNames)
                            ?: root.findBestBottomBar(emptySet(), fallbackLabels)
                    "com.cainiao.wireless" ->
                        root.findCainiaoNavigation(classNames)
                            ?: root.findBestBottomBar(classNames, fallbackLabels)
                    else -> root.findBestBottomBar(classNames, fallbackLabels)
                }
            },
            resolveNativeChromeShells = { bar ->
                when (spec.packageName) {
                    "com.taobao.taobao" -> findTaobaoChromeShells(bar)
                    // JD paints its rounded dock backdrop in a sibling BottomCropImage under
                    // the bottom container. Hiding only NavigationGroup leaves that backdrop
                    // behind the injected dock, so suppress the compact container as well.
                    "com.jingdong.app.mall" -> compactNativeChromeShells(bar)
                    else -> emptyList()
                }
            },
            tabClassNames = emptySet(),
            fallbackLabels = fallbackLabels,
            enabled = {
                ModuleSettings.moduleHooksEnabled && enabledFor(spec.packageName)
            },
            useMiuixIcons = { true },
            useMonochromeIcons = { false },
            showBadges = { spec.packageName != "com.ss.android.ugc.livelite" },
            fallbackIcon = { label, _ -> ecommerceFallbackIcon(label) },
            resolveTabViews = { bar ->
                when (spec.packageName) {
                    "com.taobao.taobao" ->
                        (bar as? TabWidget)?.let { widget ->
                            buildList {
                                repeat(widget.tabCount) { index ->
                                    widget.getChildTabViewAt(index)
                                        ?.takeIf { it.visibility != View.GONE }
                                        ?.let(::add)
                                }
                            }
                        }?.takeIf { it.size > 1 }
                            ?: bar.matchingTabViews(fallbackLabels, fallbackLabels.size)
                    "com.taobao.idlefish" ->
                        bar.matchingTabViews(fallbackLabels, fallbackLabels.size)
                            .takeIf { it.size > 1 }
                            ?: bar.invokeViewGroup("getLayout")?.let(::visibleChildren)
                            ?: bar.geometricTabViews(fallbackLabels.size)
                    "com.ss.android.ugc.livelite" ->
                        bar.classTabViews(DOUYIN_BOTTOM_TAB_CLASSES, 8)
                            .takeIf { it.size > 1 }
                            ?: bar.matchingTabViews(fallbackLabels, fallbackLabels.size)
                                .takeIf { it.size > 1 }
                            ?: bar.geometricTabViews(fallbackLabels.size)
                    "com.cainiao.wireless" ->
                        bar.directTabViews("getTabSize", "getTabView", 10)
                            .takeIf { it.size > 1 }
                            ?: bar.classTabViews(CAINIAO_TAB_CLASSES, 10, requireShown = false)
                            .takeIf { it.size > 1 }
                            ?: bar.matchingTabViews(fallbackLabels, fallbackLabels.size)
                                .takeIf { it.size > 1 }
                            ?: bar.geometricTabViews(fallbackLabels.size)
                    else ->
                        bar.matchingTabViews(fallbackLabels, fallbackLabels.size)
                            .takeIf { it.size > 1 }
                            ?: bar.genericInteractiveChildren()
                            ?: bar.geometricTabViews(fallbackLabels.size)
                }
            },
            resolveSelectedIndex = { bar, tabs ->
                when (spec.packageName) {
                    "com.taobao.taobao" ->
                        bar.findTabHostAncestor()?.currentTab?.takeIf { it in tabs.indices }
                    "com.jingdong.app.mall" -> bar.invokeInt("getCheckId")?.let { navigationId ->
                        tabs.indexOfFirst { it.id == navigationId }.takeIf { it >= 0 }
                    }
                    "com.taobao.idlefish" ->
                        bar.invokeInt("getCurrentIndex")?.takeIf { it in tabs.indices }
                    else -> null
                } ?: tabs.indexOfFirst(::isTabSelected).takeIf { it >= 0 }
                    ?: tabs.indexOfFirst { it.invokeBoolean("getStatus") }.takeIf { it >= 0 }
            },
            resolveTabLabel = { tab, index ->
                tab.findAllTextViews()
                    .mapNotNull { it.text?.toString()?.trim()?.takeIf { value -> value.isNotEmpty() } }
                    .firstOrNull()
                    ?: fallbackLabels.getOrNull(index)
            },
            resolveDarkTheme = { activity, bar, tabs, index ->
                val baseDark = HostThemeResolver.resolve(
                    activity,
                    appSettingDark = if (spec.packageName == "com.cainiao.wireless") {
                        CainiaoThemeAccess.isDarkMode(activity)
                    } else {
                        null
                    },
                )
                if (spec.packageName == "com.taobao.taobao") {
                    val label = taobaoTabLabel(tabs, index)
                    val dark = baseDark == true || isTaobaoDarkTab(activity, bar, tabs, index)
                    taobaoContentMarginState(activity).apply {
                        recordBar(bar)
                        onCartTab = isTaobaoCartTabLabel(label)
                        darkMode = dark
                        darkSurfaceColor = resolveTaobaoDarkSurfaceColor(bar)
                    }
                    dark
                } else {
                    baseDark
                }
            },
            nativeBarVisible = { bar ->
                // The shared host intentionally lowers native alpha after attaching.
                bar.isShown && bar.height > 0 &&
                    if (spec.packageName == "com.taobao.idlefish") {
                        bar.translationY < bar.height * 0.5f
                    } else {
                        true
                    }
            },
            nativeRefreshIntervalMs =
                when (spec.packageName) {
                    "com.ss.android.ugc.livelite" -> 240L
                    "com.taobao.idlefish" -> 200L
                    else -> 160L
                },
            minimumCaptureIntervalMs =
                when (spec.packageName) {
                    "com.ss.android.ugc.livelite" -> 100L
                    "com.taobao.idlefish" -> 120L
                    "com.jingdong.app.mall" -> 16L
                    else -> 48L
                },
            allowSoftwareBackdrop = spec.packageName != "com.ss.android.ugc.livelite" &&
                spec.packageName != "com.taobao.idlefish" &&
                spec.packageName != "com.jingdong.app.mall",
            sampleBackdropOnSourceFrame = true,
            sampleBackdropForTabs = { _, _ -> true },
            useHardwareBackdrop = spec.packageName == "com.ss.android.ugc.livelite" ||
                spec.packageName == "com.taobao.idlefish" ||
                spec.packageName == "com.jingdong.app.mall" ||
                spec.packageName == "com.taobao.taobao",
            useWindowGpuBackdrop = spec.packageName == "com.jingdong.app.mall",
            // JD's AI navigation variant insets and shifts its native tab strip. Keep the
            // injected dock centered on the full window instead of inheriting that offset.
            fitOverlayToTabStrip = spec.packageName != "com.jingdong.app.mall",
            pixelCopyRetryDelayMs =
                when (spec.packageName) {
                    "com.ss.android.ugc.livelite" -> 1_000L
                    "com.taobao.idlefish" -> 800L
                    else -> 700L
                },
            resolveContentHost = if (spec.packageName == "com.taobao.taobao") {
                { bar ->
                    findTaobaoContentHost(bar)?.also { host ->
                        bar.context.findHostActivity()?.let { activity ->
                            taobaoContentMarginState(activity).bind(bar, host)
                        }
                    }
                }
            } else {
                null
            },
            shouldApplyContentBottomPadding = if (spec.packageName == "com.taobao.taobao") {
                { tabs, index ->
                    val label = taobaoTabLabel(tabs, index)
                    taobaoContentMarginStateForTabs(tabs, label)
                    !isTaobaoVideoTabLabel(label) && !isTaobaoCartTabLabel(label)
                }
            } else {
                { _, _ -> true }
            },
            onNavigationBoundsChanged = if (spec.packageName == "com.taobao.taobao") {
                ::onTaobaoNavigationBoundsChanged
            } else {
                { _, _ -> }
            },
            onChromeReplacement = if (spec.packageName == "com.taobao.taobao") {
                ::onTaobaoChromeReplacement
            } else {
                { _, _ -> }
            },
            contentHostResourceName =
                if (spec.packageName == "com.taobao.idlefish") "id_pager" else null,
            removeContentHostBottomMargin = false,
            resolveContentBottomReservations =
                if (spec.packageName == "com.taobao.idlefish") {
                    ::findIdlefishContentBottomReservations
                } else {
                    null
                },
            stableNavigationInset = true,
            lateAttachWindowMs = 30_000L,
            manageWindowImmersion = spec.packageName != "com.ss.android.ugc.livelite" &&
                spec.packageName != "com.taobao.idlefish",
            retainReplacementDuringCover = spec.packageName == "com.taobao.taobao",
            overlayAllowed = { activity ->
                spec.packageName != "com.ss.android.ugc.livelite" || activity.hasWindowFocus()
            },
            onAttachDiagnostic = { detail ->
                if (detail == "floating navigation attached") {
                    HookDiagnostics.available(spec.packageName, spec.logName + "悬浮底栏")
                } else {
                    HookDiagnostics.observed(
                        spec.packageName,
                        spec.logName + "悬浮底栏",
                        detail,
                    )
                }
            },
            onNativeTabClick = { tab ->
                val route = if (spec.packageName == "com.ss.android.ugc.livelite") {
                    tab.invokeView("getView") ?: tab
                } else {
                    tab
                }
                if (!performNativeNavigationClick(route) && route !== tab) {
                    performNativeNavigationClick(tab)
                }
            },
        )
    }

    private val DOUYIN_BOTTOM_TAB_CLASSES = setOf(
        "com.ss.android.ugc.aweme.homepage.tab.ui.bottom.BottomTab",
    )
    private val CAINIAO_TAB_CLASSES = setOf(
        "com.cainiao.commonlibrary.navigation.NavigationTabView",
    )
}

internal fun findTaobaoChromeShells(bar: View): List<View> = buildList {
    val root = bar.rootView
    val density = bar.resources.displayMetrics.density
    val maximumHeight = bar.height + (32f * density).toInt()
    val backgroundId = bar.resources.getIdentifier(
        "uik_navigation_tab_background",
        "id",
        "com.taobao.taobao",
    )
    if (backgroundId != View.NO_ID) {
        root.findViewById<View>(backgroundId)?.let(::add)
    }
    val divideId = bar.resources.getIdentifier(
        "uik_navigation_tab_divide",
        "id",
        "com.taobao.taobao",
    )
    if (divideId != View.NO_ID) {
        root.findViewById<View>(divideId)?.let(::add)
    }
    (bar.findTabHostAncestor() as? ViewGroup)?.let { tabHost ->
        if (tabHost.width >= bar.width * 0.82f &&
            tabHost.height in 1..maximumHeight
        ) {
            add(tabHost)
        }
        repeat(tabHost.childCount) { index ->
            val child = tabHost.getChildAt(index)
            if (child.id != View.NO_ID &&
                runCatching { child.resources.getResourceEntryName(child.id) }
                    .getOrNull()
                    ?.startsWith("uik_navigation_tab_") == true
            ) {
                add(child)
            }
        }
    }
    if (!largeScreenDevice) {
        val contentHostId = bar.resources.getIdentifier(
            "tb_main_fragment",
            "id",
            "com.taobao.taobao",
        )
        if (contentHostId != View.NO_ID) {
            root.findViewById<ViewGroup>(contentHostId)?.let { contentHost ->
                val location = IntArray(2)
                repeat(contentHost.childCount) { index ->
                    val child = contentHost.getChildAt(index)
                    if (child.id != View.NO_ID || !child.isShown) return@repeat
                    child.getLocationOnScreen(location)
                    if (location[1] + child.height >= root.height - 200 &&
                        child.width in 1..root.width
                    ) {
                        add(child)
                    }
                }
            }
        }
    }
    addAll(compactNativeChromeShells(bar))
}.distinct()

internal class EcommerceNavigationDelegate(
    target: NativeViewBottomBarTarget,
) {
    private val navigation = NativeViewBottomBarNavigation(target)
    fun prepare(activity: Activity) = navigation.prepare(activity)
    fun attach(activity: Activity) = navigation.attach(activity)
    fun dispose(activity: Activity) = navigation.dispose(activity)
    fun setForeground(activity: Activity, foreground: Boolean) =
        navigation.setForeground(activity, foreground)
    fun refresh(activity: Activity) = navigation.refresh(activity)
    fun onTouchEvent(activity: Activity, event: android.view.MotionEvent) =
        navigation.onTouchEvent(activity, event)
    fun hasHost(activity: Activity) = navigation.hasHost(activity)
    fun hasNavigationTarget(activity: Activity) = navigation.hasNavigationTarget(activity)
}

internal fun View.findBestBottomBar(
    exactClassNames: Set<String>,
    labels: List<String>,
    allowGeometricFallback: Boolean = true,
): View? {
    val exact = ArrayList<View>()
    this.collectMatchingDescendants(exactClassNames, exact)
    exact.maxByOrNull { view ->
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        location[1] + view.height
    }?.let { return it }

    val screenHeight = height.coerceAtLeast(rootView?.height ?: 0)
    val screenWidth = width.coerceAtLeast(rootView?.width ?: 0)
    val density = resources.displayMetrics.density
    val minimum = when {
        labels.size >= 5 -> 3
        else -> 2
    }
    val semantic = ArrayList<Pair<View, EcommerceTabCandidate>>()
    this.collectLabelCandidates(labels, semantic)
    val semanticRow = EcommerceNavigationPolicy.resolve(
        semantic.map { it.second },
        screenHeight,
        density,
        minimum,
    )
    if (semanticRow != null) {
        commonTabAncestor(semanticRow.tabs.mapNotNull { selected ->
            semantic.firstOrNull { it.second === selected }?.first
        })?.let { return it }
    }
    if (!allowGeometricFallback) return null

    val geometric = ArrayList<Pair<View, EcommerceTabCandidate>>()
    this.collectClickableCandidates(0, geometric)
    val geometricRow = EcommerceNavigationPolicy.resolveGeometry(
        geometric.map { it.second },
        screenWidth,
        screenHeight,
        density,
        minimum,
        requireSelection = false,
    ) ?: return null
    if (geometricRow.tabs.count { isProductActionLabel(it.label) } >= 2) return null
    if (geometricRow.tabs.none { it.selected || EcommerceNavigationPolicy.labelsMatch(it.label, labels) }) {
        return null
    }
    return commonTabAncestor(geometricRow.tabs.mapNotNull { selected ->
        geometric.firstOrNull { it.second === selected }?.first
    })
}

private fun isProductActionLabel(label: String): Boolean {
    val normalized = EcommerceNavigationPolicy.normalize(label)
    if (normalized.isBlank() || normalized.startsWith("tab-")) return false
    return PRODUCT_ACTION_LABEL_HINTS.any(normalized::contains) ||
        normalized == "评价"
}

private val idlefishReservationIdCache = HashMap<String, Int>()
private val idlefishReservationDimenCache = HashMap<String, Int>()

private fun idlefishResourceId(resources: android.content.res.Resources, name: String): Int =
    synchronized(idlefishReservationIdCache) {
        idlefishReservationIdCache.getOrPut(name) {
            resources.getIdentifier(name, "id", "com.taobao.idlefish")
        }
    }

private fun idlefishDimensionPx(resources: android.content.res.Resources, name: String): Int =
    synchronized(idlefishReservationDimenCache) {
        idlefishReservationDimenCache.getOrPut(name) {
            val id = resources.getIdentifier(name, "dimen", "com.taobao.idlefish")
            if (id == 0) 0 else resources.getDimensionPixelSize(id)
        }
    }

/**
 * Idlefish reserves the native tab bar height on each root tab page: a bottom margin on the home
 * container and city swipe container, and bottom padding on the personal root. Only the direct
 * children of MainNavigateTabViewPager are inspected, keeping discovery O(tab count).
 */
internal fun findIdlefishContentBottomReservations(root: View): List<View> {
    val resources = root.resources
    return findIdlefishContentBottomReservations(
        root = root,
        pagerId = idlefishResourceId(resources, "id_pager"),
        homeContainerId = idlefishResourceId(resources, "home_container"),
        homeSwipeRefreshId = idlefishResourceId(resources, "home_swipe_refresh"),
        reservationPx = idlefishDimensionPx(resources, "main_indicator_height"),
    )
}

internal fun findIdlefishContentBottomReservations(
    root: View,
    pagerId: Int,
    homeContainerId: Int,
    homeSwipeRefreshId: Int,
    reservationPx: Int,
): List<View> {
    val pager = (if (pagerId != 0) root.findViewById<ViewGroup>(pagerId) else null)
        ?: return emptyList()
    val result = ArrayList<View>(4)
    repeat(pager.childCount) { index ->
        val tabRoot = pager.getChildAt(index)
        if (reservationPx > 0 && tabRoot.paddingBottom == reservationPx) result += tabRoot
        if (tabRoot is ViewGroup) {
            repeat(tabRoot.childCount) { childIndex ->
                val child = tabRoot.getChildAt(childIndex)
                if (child.id == homeContainerId || child.id == homeSwipeRefreshId) result += child
            }
        }
    }
    return result.distinct()
}

private val PRODUCT_ACTION_LABEL_HINTS = listOf(
    "下单", "购买", "拼单", "加入购物车", "领券", "补贴", "商品评价", "店铺", "客服",
)

internal fun View.findCainiaoNavigation(classNames: Set<String>): View? {
    val resourceContext = context ?: return null
    val resourcePackage = resourceContext.packageName
    val navigationId = synchronized(cainiaoNavigationIdCache) {
        cainiaoNavigationIdCache.getOrPut(resourcePackage) {
            resources.getIdentifier("navigation_tab_view", "id", resourcePackage)
        }
    }
    if (navigationId != View.NO_ID) {
        findViewById<View>(navigationId)?.let { candidate ->
            return candidate.takeIf { it.matchesClassHierarchy(classNames) }
                ?: candidate.findDescendantByClassHierarchy(classNames)
        }
    }
    val matches = ArrayList<View>()
    collectMatchingDescendants(classNames, matches, requireShown = false)
    return matches.minByOrNull { view ->
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        location[1]
    }
}

private val cainiaoNavigationIdCache = HashMap<String, Int>()

private object CainiaoThemeAccess {
    @Volatile
    private var cached: Access? = null

    fun isDarkMode(context: Context): Boolean? = runCatching {
        val classLoader = context.javaClass.classLoader ?: return null
        val access = cached?.takeIf { it.classLoader === classLoader }
            ?: synchronized(this) {
                cached?.takeIf { it.classLoader === classLoader }
                    ?: runCatching {
                        val type = Class.forName(
                            "com.cainiao.wireless.dpl.utils.e",
                            false,
                            classLoader,
                        )
                        val helper = type.getField("duI").get(null)
                        Access(
                            classLoader = classLoader,
                            helper = helper,
                            method = type.getMethod("isDarkMode", Context::class.java),
                        )
                    }.getOrNull()?.also { cached = it }
            } ?: return null
        access.method.invoke(access.helper, context) as? Boolean
    }.getOrNull()

    private data class Access(
        val classLoader: ClassLoader,
        val helper: Any,
        val method: Method,
    )
}

private fun View.findDescendantByClassHierarchy(classNames: Set<String>): View? {
    if (matchesClassHierarchy(classNames)) return this
    if (this !is ViewGroup) return null
    repeat(childCount) { index ->
        getChildAt(index).findDescendantByClassHierarchy(classNames)?.let { return it }
    }
    return null
}

private fun View.collectMatchingDescendants(
    classes: Set<String>,
    target: MutableList<View>,
    requireShown: Boolean = true,
) {
    if (classes.isEmpty()) return
    if (matchesClassHierarchy(classes) && (!requireShown || isShown)) target += this
    if (this is ViewGroup) {
        repeat(childCount) {
            getChildAt(it).collectMatchingDescendants(classes, target, requireShown)
        }
    }
}

private fun View.collectLabelCandidates(
    expectedLabels: List<String>,
    target: MutableList<Pair<View, EcommerceTabCandidate>>,
) {
    if (!isShown || alpha <= 0f) return
    val text = (this as? TextView)?.text?.toString()?.trim()
    val description = contentDescription?.toString()?.trim()
    val viewLabel = (text?.takeIf { it.isNotEmpty() } ?: description)
        ?.takeIf { EcommerceNavigationPolicy.labelsMatch(it, expectedLabels) }
    if (viewLabel != null) {
        val clickable = this.nearestClickable()
        if (clickable != null) {
            val clickLocation = IntArray(2)
            clickable.getLocationOnScreen(clickLocation)
            target += clickable to EcommerceTabCandidate(
                label = viewLabel,
                left = clickLocation[0],
                top = clickLocation[1],
                right = clickLocation[0] + clickable.width,
                bottom = clickLocation[1] + clickable.height,
                clickable = true,
                selected = isTabSelected(clickable),
            )
        }
    }
    if (this is ViewGroup) {
        repeat(childCount) {
            getChildAt(it).collectLabelCandidates(expectedLabels, target)
        }
    }
}

private fun View.collectClickableCandidates(
    traversalIndex: Int,
    target: MutableList<Pair<View, EcommerceTabCandidate>>,
) : Int {
    if (!isShown || alpha <= 0f) return traversalIndex
    var next = traversalIndex
    if (isClickable && width > 0 && height > 0) {
        val location = IntArray(2)
        getLocationOnScreen(location)
        target += this to EcommerceTabCandidate(
            label = contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: findAllTextViews()
                    .asSequence()
                    .filter { it.visibility == View.VISIBLE }
                    .mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotEmpty) }
                    .firstOrNull()
                ?: "tab-$next",
            location[0],
            location[1],
            location[0] + width,
            location[1] + height,
            true,
            isTabSelected(this),
        )
        next++
    }
    if (this is ViewGroup) {
        repeat(childCount) {
            next = getChildAt(it).collectClickableCandidates(next, target)
        }
    }
    return next
}

private fun commonTabAncestor(views: List<View>): View? {
    if (views.size < 2) return null
    var ancestor = views.first().parent as? ViewGroup
    while (ancestor != null) {
        if (views.all { it.isDescendantOf(ancestor!!) }) return ancestor
        ancestor = ancestor.parent as? ViewGroup
    }
    return views.first()
}

private fun View.nearestClickable(): View? {
    var current: View? = this
    repeat(6) {
        val view = current ?: return null
        if (view.isClickable) return view
        current = view.parent as? View
    }
    return null
}

private fun View.isDescendantOf(ancestor: ViewGroup): Boolean {
    var current: View? = this
    while (current != null) {
        if (current === ancestor) return true
        current = current.parent as? View
    }
    return false
}

private fun isTabSelected(view: View): Boolean {
    if (view.isSelected) return true
    if (view is ViewGroup) {
        if (view.findAllTextViews().any { it.isSelected }) return true
        repeat(view.childCount) {
            if (isTabSelected(view.getChildAt(it))) return true
        }
    }
    val selectedMethod = runCatching {
        view.javaClass.getMethod("isClicked").invoke(view) as? Boolean
    }.getOrNull()
    return selectedMethod == true
}

internal fun visibleChildren(group: ViewGroup): List<View> =
    buildList {
        repeat(group.childCount) { index ->
            group.getChildAt(index).takeIf {
                it.visibility == View.VISIBLE && it.width > 0 && it.height > 0
            }?.let(::add)
        }
    }

internal fun View.matchingTabViews(labels: List<String>, limit: Int): List<View> {
    val matches = ArrayList<Pair<View, EcommerceTabCandidate>>()
    collectLabelCandidates(labels, matches)
    return matches.map { it.first }
        .distinct()
        .sortedBy { it.screenCenterX() }
        .take(limit.coerceAtLeast(1))
}

private fun View.classTabViews(
    classNames: Set<String>,
    limit: Int,
    requireShown: Boolean = true,
): List<View> {
    val matches = ArrayList<View>()
    fun collect(view: View) {
        if (view !== this && (!requireShown || view.isShown) &&
            view.matchesClassHierarchy(classNames)
        ) {
            matches += view
            return
        }
        (view as? ViewGroup)?.let { group ->
            repeat(group.childCount) { collect(group.getChildAt(it)) }
        }
    }
    (this as? ViewGroup)?.let { group ->
        repeat(group.childCount) { collect(group.getChildAt(it)) }
    }
    return matches.distinct().sortedBy(View::screenCenterX).take(limit.coerceAtLeast(1))
}

internal fun View.directTabViews(
    countMethod: String,
    viewMethod: String,
    limit: Int,
): List<View> {
    val count = invokeInt(countMethod) ?: return emptyList()
    return buildList {
        repeat(count.coerceIn(0, limit)) { index ->
            invokeView(viewMethod, index)
                ?.takeIf { it.visibility != View.GONE }
                ?.let(::add)
        }
    }.distinct()
}

private fun View.matchesClassHierarchy(classNames: Set<String>): Boolean =
    generateSequence(javaClass as Class<*>?) { it.superclass }.any { it.name in classNames }

private val taobaoResourceIdCache = HashMap<String, Int>()
private val taobaoContentMarginStates = WeakHashMap<Activity, TaobaoContentMarginController>()
private val TAOBAO_FALLBACK_LABELS = listOf("首页", "视频", "逛逛", "消息", "购物车", "我的")

private fun taobaoResourceId(view: View, name: String): Int {
    val pkg = view.context?.packageName?.takeIf { it.isNotEmpty() } ?: "com.taobao.taobao"
    val key = "$pkg:$name"
    return synchronized(taobaoResourceIdCache) {
        taobaoResourceIdCache.getOrPut(key) {
            view.resources.getIdentifier(name, "id", pkg)
        }
    }
}

internal fun taobaoTabLabel(tabs: List<View>, index: Int): String? {
    val tab = tabs.getOrNull(index) ?: return TAOBAO_FALLBACK_LABELS.getOrNull(index)
    return tab.findAllTextViews()
        .mapNotNull { it.text?.toString()?.trim()?.takeIf { value -> value.isNotEmpty() } }
        .firstOrNull()
        ?: tab.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        ?: TAOBAO_FALLBACK_LABELS.getOrNull(index)
}

internal fun isTaobaoVideoTabLabel(label: String?): Boolean {
    if (label.isNullOrBlank()) return false
    val normalized = label.trim().lowercase()
    return normalized.contains("视频") ||
        normalized.contains("逛逛") ||
        normalized.contains("discover") ||
        normalized.contains("直播")
}

internal fun isTaobaoCartTabLabel(label: String?): Boolean {
    if (label.isNullOrBlank()) return false
    val normalized = label.trim().lowercase()
    return normalized.contains("购物") || normalized.contains("cart")
}

internal fun isDarkColor(color: Int): Boolean {
    if (Color.alpha(color) < 128) return false
    val luma = (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color))
    return luma < 128f
}

private const val TAOBAO_DARK_SURFACE_FALLBACK = 0xFF111111.toInt()

internal fun extractSolidColor(drawable: Drawable?, depth: Int = 0): Int? {
    if (drawable == null || depth > 4) return null
    return when (drawable) {
        is ColorDrawable -> drawable.color
        is GradientDrawable -> drawable.color?.defaultColor
        is DrawableWrapper -> extractSolidColor(drawable.drawable, depth + 1)
        is LayerDrawable -> {
            for (index in drawable.numberOfLayers - 1 downTo 0) {
                val color = extractSolidColor(drawable.getDrawable(index), depth + 1)
                if (color != null && Color.alpha(color) >= 128) return color
            }
            null
        }
        else -> null
    }
}

internal fun resolveTaobaoNativeBarBackgroundColor(bar: View): Int? {
    val tabHost = bar.findTabHostAncestor()
    val backgroundId = taobaoResourceId(bar, "uik_navigation_tab_background")
    if (backgroundId != 0 && backgroundId != View.NO_ID) {
        val bgView: View? = tabHost?.findViewById<View>(backgroundId)
            ?: bar.rootView.findViewById(backgroundId)
        extractSolidColor(bgView?.background)?.let { return it }
    }
    extractSolidColor(bar.background)?.let { return it }
    return extractSolidColor(tabHost?.background)
}

internal fun resolveTaobaoDarkSurfaceColor(bar: View): Int =
    resolveTaobaoNativeBarBackgroundColor(bar)?.takeIf(::isDarkColor)
        ?: TAOBAO_DARK_SURFACE_FALLBACK

internal fun isTaobaoDarkTab(
    activity: Activity,
    bar: View,
    tabs: List<View>,
    index: Int,
): Boolean {
    val barColor = resolveTaobaoNativeBarBackgroundColor(bar)
    if (barColor != null) {
        if (isDarkColor(barColor)) return true
    } else if (hasLightUnselectedTabText(tabs, index)) {
        return true
    }
    if (isTaobaoVideoTabLabel(taobaoTabLabel(tabs, index))) {
        val lightStatus = runCatching {
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .isAppearanceLightStatusBars
        }.getOrDefault(true)
        if (!lightStatus) return true
    }
    return false
}

private fun hasLightUnselectedTabText(tabs: List<View>, selectedIndex: Int): Boolean {
    var sampled = 0
    var light = 0
    for (i in tabs.indices) {
        if (i == selectedIndex) continue
        val textView = tabs[i].findAllTextViews()
            .firstOrNull { it.visibility == View.VISIBLE && !it.text.isNullOrBlank() }
            ?: continue
        val color = textView.currentTextColor
        if (Color.alpha(color) < 128) continue
        sampled++
        val luma = 0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)
        if (luma >= 160f) light++
    }
    return sampled > 0 && light * 2 >= sampled
}

private tailrec fun Context?.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

private fun taobaoContentMarginState(activity: Activity): TaobaoContentMarginController =
    taobaoContentMarginStates.getOrPut(activity) { TaobaoContentMarginController() }

private fun taobaoContentMarginStateForTabs(tabs: List<View>, label: String?) {
    val activity = tabs.firstOrNull()?.context.findHostActivity() ?: return
    taobaoContentMarginState(activity).onCartTab = isTaobaoCartTabLabel(label)
}

private fun onTaobaoNavigationBoundsChanged(activity: Activity, screenBounds: ViewBackdropBounds) {
    if (screenBounds.height <= 0) return
    val decor = activity.window.decorView
    if (decor.height <= 0) return
    val state = taobaoContentMarginState(activity)
    state.dockClearancePx = state.computeClearancePx(decor, screenBounds)
    if (state.replacing) state.apply(decor)
}

private fun onTaobaoChromeReplacement(activity: Activity, replacing: Boolean) {
    val state = taobaoContentMarginState(activity)
    state.replacing = replacing
    if (replacing) {
        state.apply(activity.window.decorView)
    } else {
        state.restore()
    }
}

/**
 * Single owner of Taobao's `tbTabFragment` bottom margin across all tabs:
 * - Home / Video / Messages / Mine & full-screen hidden-bar Video: `0` so content reaches the bottom.
 * - Cart (Weex checkout bar rendered inside `tbTabFragment`): reserves exact floating-dock clearance
 *   so the checkout bar sits unobstructed above the capsule.
 * - Module disabled or host disposed: restores the original `48dp` bottom margin.
 */
internal class TaobaoContentMarginController {
    private val decorLocation = IntArray(2)
    private var barRef: WeakReference<View>? = null
    private var contentHostRef: WeakReference<View>? = null
    private var originalBottomMargin: Int? = null
    private var surfaceHostRef: WeakReference<View>? = null
    private var originalSurfaceBackground: Drawable? = null
    private var surfaceBackgroundSaved: Boolean = false
    private var appliedSurfaceColor: Int? = null
    var onCartTab: Boolean = false
    var replacing: Boolean = false
    var darkMode: Boolean = false
    var darkSurfaceColor: Int = TAOBAO_DARK_SURFACE_FALLBACK
    var dockClearancePx: Int = 0

    fun bind(bar: View, contentHost: View) {
        barRef = WeakReference(bar)
        if (contentHostRef?.get() !== contentHost) {
            contentHostRef = WeakReference(contentHost)
            originalBottomMargin = (contentHost.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin
        }
    }

    fun recordBar(bar: View) {
        if (barRef?.get() !== bar) barRef = WeakReference(bar)
    }

    fun computeClearancePx(decor: View, screenBounds: ViewBackdropBounds): Int {
        decor.getLocationOnScreen(decorLocation)
        val decorBottom = decorLocation[1] + decor.height
        val gapPx = (4f * decor.resources.displayMetrics.density).roundToInt()
        val maxClearance = (decor.height / 3).coerceAtLeast(0)
        return (decorBottom - screenBounds.top + gapPx).coerceIn(0, maxClearance)
    }

    fun desiredBottomMarginPx(dockVisible: Boolean): Int {
        if (!dockVisible || !onCartTab) return 0
        if (dockClearancePx > 0) return dockClearancePx
        return originalBottomMargin ?: 0
    }

    fun apply(decor: View) {
        val host = resolveContentHost(decor) ?: return
        val params = host.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (originalBottomMargin == null) originalBottomMargin = params.bottomMargin
        val bar = barRef?.get()
        val dockVisible = bar == null || (bar.isAttachedToWindow && bar.isShown && bar.height > 0)
        val desired = desiredBottomMarginPx(dockVisible)
        if (params.bottomMargin != desired) {
            params.bottomMargin = desired
            host.layoutParams = params
        }
        syncSurfaceBackground(host, replacing && darkMode)
    }

    fun restore() {
        restoreSurfaceBackground()
        val host = contentHostRef?.get()
        val original = originalBottomMargin
        if (host != null && original != null) {
            val params = host.layoutParams as? ViewGroup.MarginLayoutParams
            if (params != null && params.bottomMargin != original) {
                params.bottomMargin = original
                host.layoutParams = params
            }
        }
        originalBottomMargin = null
        contentHostRef = null
        barRef = null
    }

    private fun syncSurfaceBackground(contentHost: View, useDarkSurface: Boolean) {
        val surfaceHost = contentHost.parent as? View ?: return
        if (!useDarkSurface) {
            restoreSurfaceBackground()
            return
        }
        if (surfaceHostRef?.get() !== surfaceHost) {
            restoreSurfaceBackground()
            surfaceHostRef = WeakReference(surfaceHost)
            originalSurfaceBackground = surfaceHost.background
            surfaceBackgroundSaved = true
            appliedSurfaceColor = null
        }
        val color = darkSurfaceColor
        if (appliedSurfaceColor != color) {
            surfaceHost.setBackgroundColor(color)
            appliedSurfaceColor = color
        }
    }

    private fun restoreSurfaceBackground() {
        if (surfaceBackgroundSaved) {
            surfaceHostRef?.get()?.background = originalSurfaceBackground
        }
        surfaceBackgroundSaved = false
        originalSurfaceBackground = null
        appliedSurfaceColor = null
        surfaceHostRef = null
    }

    private fun resolveContentHost(decor: View): View? {
        contentHostRef?.get()?.takeIf { it.isAttachedToWindow && it.rootView === decor }
            ?.let { return it }
        val bar = barRef?.get()?.takeIf { it.isAttachedToWindow && it.rootView === decor }
        val found = bar?.let(::findTaobaoContentHost)
            ?: taobaoResourceId(decor, "tbTabFragment")
                .takeIf { it != 0 && it != View.NO_ID }
                ?.let { id -> decor.findViewById<View>(id)?.takeIf { it.height > 0 } }
        if (found != null) {
            contentHostRef = WeakReference(found)
            originalBottomMargin = (found.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin
        }
        return found
    }
}

/**
 * Taobao's `tb_main_fragment` places the real `tbTabFragment` content container (with a 48dp
 * bottom margin) as a sibling of `TBFragmentTabHost`, while `TBFragmentTabHost` also contains a
 * zero-height dummy `FrameLayout` sharing the same `tbTabFragment` ID. Search outside `TabHost`
 * so the real content container is always resolved.
 */
internal fun findTaobaoContentHost(bar: View): View? =
    findTaobaoContentHost(bar, taobaoResourceId(bar, "tbTabFragment"))

internal fun findTaobaoContentHost(bar: View, contentId: Int): View? {
    if (contentId == 0 || contentId == View.NO_ID) return null
    val tabHost = bar.findTabHostAncestor()
    (tabHost?.parent as? ViewGroup)?.let { mainContainer ->
        repeat(mainContainer.childCount) { index ->
            val child = mainContainer.getChildAt(index)
            if (child !== tabHost && child.id == contentId) return child
        }
    }
    fun findOutsideTabHost(view: View): View? {
        if (view === tabHost) return null
        if (view.id == contentId) return view
        if (view is ViewGroup) {
            repeat(view.childCount) { index ->
                findOutsideTabHost(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }
    return findOutsideTabHost(bar.rootView)
}

internal fun View.findTaobaoTabWidget(hostClassNames: Set<String>): View? {
    val hosts = ArrayList<View>()
    fun collect(view: View) {
        if (view.javaClass.name in hostClassNames) hosts += view
        (view as? ViewGroup)?.let { group ->
            repeat(group.childCount) { collect(group.getChildAt(it)) }
        }
    }
    collect(this)
    return hosts.asSequence()
        .mapNotNull { (it as? TabHost)?.tabWidget }
        .firstOrNull { it.tabCount > 1 }
}

internal fun View.findTabHostAncestor(): TabHost? {
    var current: View? = this
    repeat(8) {
        val host = current as? TabHost
        if (host != null) return host
        current = current?.parent as? View
    }
    return null
}

private fun View.genericInteractiveChildren(): List<View>? {
    val group = this as? ViewGroup ?: return null
    val children = visibleChildren(group)
    val clickable = children.filter { child ->
        child.isClickable || child.hasClickableDescendant()
    }
    return clickable.takeIf { it.size in 2..8 }
}

internal fun View.geometricTabViews(limit: Int, requireSelection: Boolean = true): List<View> {
    val matches = ArrayList<Pair<View, EcommerceTabCandidate>>()
    collectClickableCandidates(0, matches)
    val rootHeight = height.coerceAtLeast(rootView?.height ?: 0)
    val rootWidth = width.coerceAtLeast(rootView?.width ?: 0)
    val row = EcommerceNavigationPolicy.resolveGeometry(
        matches.map { it.second },
        rootWidth,
        rootHeight,
        resources.displayMetrics.density,
        2,
        requireSelection = requireSelection,
    ) ?: return emptyList()
    return row.tabs.mapNotNull { selected ->
        matches.firstOrNull { it.second === selected }?.first
    }.take(limit)
}

private fun View.screenCenterX(): Int {
    val location = IntArray(2)
    getLocationOnScreen(location)
    return location[0] + width / 2
}

private fun View.hasClickableDescendant(): Boolean {
    if (isClickable) return true
    if (this !is ViewGroup) return false
    repeat(childCount) {
        if (getChildAt(it).hasClickableDescendant()) return true
    }
    return false
}

internal fun View.findAllTextViews(): List<TextView> = buildList {
    if (this@findAllTextViews is TextView) add(this@findAllTextViews)
    if (this@findAllTextViews is ViewGroup) {
        fun visit(view: View) {
            if (view is TextView) add(view)
            if (view is ViewGroup) repeat(view.childCount) { visit(view.getChildAt(it)) }
        }
        repeat(childCount) { visit(getChildAt(it)) }
    }
}

internal fun performNativeNavigationClick(tab: View): Boolean {
    val candidates = buildList {
        if (tab.isClickable) add(tab)
        tab.findFirstClickableDescendant()?.let(::add)
        tab.nearestClickable()?.let(::add)
        add(tab)
    }.distinct()
    return candidates.any(View::performClick)
}

private fun View.findFirstClickableDescendant(): View? {
    if (isClickable) return this
    if (this !is ViewGroup) return null
    repeat(childCount) {
        getChildAt(it).findFirstClickableDescendant()?.let { return it }
    }
    return null
}

private fun View.invokeBoolean(methodName: String): Boolean = runCatching {
    javaClass.getMethod(methodName).invoke(this) as? Boolean
}.getOrNull() == true

private fun View.invokeDeclaredBoolean(methodName: String): Boolean? {
    var type: Class<*>? = javaClass
    while (type != null) {
        try {
            val method = type.getDeclaredMethod(methodName).apply { isAccessible = true }
            return method.invoke(this) as? Boolean
        } catch (_: NoSuchMethodException) {
            type = type.superclass
        } catch (_: Throwable) {
            return null
        }
    }
    return null
}

private fun View.invokeInt(methodName: String): Int? = runCatching {
    javaClass.getMethod(methodName).invoke(this) as? Int
}.getOrNull()

private fun View.invokeView(methodName: String): View? = runCatching {
    javaClass.getMethod(methodName).invoke(this) as? View
}.getOrNull()

private fun View.invokeView(methodName: String, index: Int): View? = runCatching {
    javaClass.getMethod(methodName, Int::class.javaPrimitiveType!!).invoke(this, index) as? View
}.getOrNull()

private fun View.invokeViewGroup(methodName: String): ViewGroup? = runCatching {
    javaClass.getMethod(methodName).invoke(this) as? ViewGroup
}.getOrNull()

private fun ecommerceFallbackIcon(label: String): ImageVector {
    val normalized = EcommerceNavigationPolicy.normalize(label)
    return when {
        normalized.contains("消息") || normalized.contains("聊天") -> MiuixIcons.Messages
        normalized.contains("发布") || normalized.contains("加号") -> MiuixIcons.Add
        normalized.contains("购物") || normalized.contains("订单") -> MiuixIcons.Carrier
        normalized.contains("搜索") || normalized.contains("发现") ||
            normalized.contains("逛") || normalized.contains("分类") -> MiuixIcons.SearchDevice
        normalized.contains("我的") || normalized.contains("个人") -> MiuixIcons.ContactsCircle
        else -> MiuixIcons.Home
    }
}
