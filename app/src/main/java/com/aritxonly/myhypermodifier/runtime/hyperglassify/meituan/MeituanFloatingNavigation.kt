package com.aritxonly.myhypermodifier

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.compose.ui.graphics.vector.ImageVector
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.EnumMap
import java.util.IdentityHashMap
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.All
import top.yukonga.miuix.kmp.icon.extended.AppRecording
import top.yukonga.miuix.kmp.icon.extended.Carrier
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.SearchDevice
import top.yukonga.miuix.kmp.icon.extended.Stopwatch

/**
 * Floating soft-glass bottom navigation adapter for Meituan's main screen and its independent
 * sub-business bottom bars (Takeout, Tuangou, Shangou, Drug, Movie, Legwork, Hotel/Travel, MSC).
 */
internal object MeituanFloatingNavigation {
    private val activityPageCache = ConcurrentHashMap<Class<*>, PageLookupResult>()
    private val navigations = EnumMap<MeituanPageKind, NativeViewBottomBarNavigation>(
        MeituanPageKind::class.java,
    )
    private val contentControllers = WeakHashMap<Activity, MeituanContentExtensionController>()
    private val decorToActivity = WeakHashMap<View, WeakReference<Activity>>()
    @Volatile
    private var activeTakeoutContentRef: WeakReference<View>? = null
    @Volatile
    private var activeTakeoutControllerRef: WeakReference<MeituanContentExtensionController>? = null
    @Volatile
    private var applyingTakeoutLayoutParams = false
    private val resourceIdCache = ConcurrentHashMap<String, Int>()
    private val noArgMethodCache = ConcurrentHashMap<String, MethodLookup>()
    private val fieldCache = ConcurrentHashMap<String, FieldLookup>()

    private data class PageLookupResult(val kind: MeituanPageKind?)
    private data class MethodLookup(val method: Method?)
    private data class FieldLookup(val field: Field?)

    @JvmStatic
    fun resolvePageKind(activity: Activity): MeituanPageKind? {
        if (!MeituanNavigationPolicy.PACKAGE_NAME.equals(activity.packageName)) return null
        val kind = activityPageCache.getOrPut(activity.javaClass) {
            val hierarchy = generateSequence<Class<*>>(activity.javaClass) { it.superclass }
                .map(Class<*>::getName)
            PageLookupResult(MeituanNavigationPolicy.resolvePageKind(hierarchy))
        }.kind ?: return null
        if (kind == MeituanPageKind.MRN_CHANNEL &&
            activity.javaClass.name != MeituanNavigationPolicy.FOOD_MRN_ACTIVITY
        ) {
            val data = activity.intent?.data
            val biz = data?.getQueryParameter("mrn_biz")
            val entry = data?.getQueryParameter("mrn_entry")
            val component = data?.getQueryParameter("mrn_component")
            if (!MeituanNavigationPolicy.shouldInspectMrnIntent(biz, entry, component)) {
                return null
            }
        }
        return kind
    }

    /** Fast-path volatile reference read from `MeituanHooks`'s `View.setLayoutParams` guard. */
    @JvmStatic
    fun getActiveTakeoutContent(): View? = activeTakeoutContentRef?.get()

    /**
     * Version-independent guard called when `TakeoutActivity`'s `OnLayoutChangeListener` tries to
     * rewrite the active Takeout content container's `bottomMargin`. Records the requested margin
     * for exact restoration, zeros `params.bottomMargin`, and skips redundant `setLayoutParams`
     * calls to prevent layout ping-pong.
     */
    @JvmStatic
    fun interceptTakeoutContentLayoutParams(
        view: View,
        params: ViewGroup.MarginLayoutParams,
    ): Boolean {
        if (applyingTakeoutLayoutParams) return false
        val controller = activeTakeoutControllerRef?.get() ?: return false
        if (!controller.isApplied) return false
        if (params.bottomMargin > 0) {
            controller.recordTakeoutNativeRequest(params.bottomMargin, params.bottomMargin)
            params.bottomMargin = 0
            val existing = view.layoutParams as? ViewGroup.MarginLayoutParams
            if (existing != null &&
                existing.bottomMargin == 0 &&
                existing.width == params.width &&
                existing.height == params.height &&
                existing.leftMargin == params.leftMargin &&
                existing.topMargin == params.topMargin &&
                existing.rightMargin == params.rightMargin
            ) {
                return true
            }
        }
        return false
    }

    internal fun applyTakeoutLayoutParamsBypass(view: View, params: ViewGroup.LayoutParams) {
        applyingTakeoutLayoutParams = true
        try {
            view.layoutParams = params
        } finally {
            applyingTakeoutLayoutParams = false
        }
    }

    internal fun registerActiveTakeoutContent(view: View, controller: MeituanContentExtensionController) {
        activeTakeoutContentRef = WeakReference(view)
        activeTakeoutControllerRef = WeakReference(controller)
    }

    internal fun unregisterActiveTakeoutContent(view: View, controller: MeituanContentExtensionController) {
        if (activeTakeoutContentRef?.get() === view && activeTakeoutControllerRef?.get() === controller) {
            activeTakeoutContentRef = null
            activeTakeoutControllerRef = null
        }
    }

    @JvmStatic
    fun prepare(activity: Activity) {
        val page = resolvePageKind(activity) ?: return
        if (!isPageEnabled(page)) return
        registerActivityDecor(activity)
        navigationFor(page).prepare(activity)
    }

    @JvmStatic
    fun attach(activity: Activity) {
        val page = resolvePageKind(activity) ?: return
        if (!isPageEnabled(page)) return
        registerActivityDecor(activity)
        // Allow MSC (e.g., MallMSCActivity / 小象超市) to arm lateAttach even before the async
        // mini-program engine mounts `tab.c`; pages without a bottom-anchored TabBar stay untouched.
        navigationFor(page).attach(activity)
    }

    @JvmStatic
    fun setForeground(activity: Activity, foreground: Boolean) {
        val page = resolvePageKind(activity) ?: return
        registerActivityDecor(activity)
        val nav = existingNavigationFor(page) ?: return
        if (foreground && isPageEnabled(page)) {
            nav.attach(activity)
        }
        nav.setForeground(activity, foreground)
    }

    private fun registerActivityDecor(activity: Activity) {
        val decor = activity.window?.decorView ?: return
        synchronized(decorToActivity) {
            decorToActivity[decor] = WeakReference(activity)
        }
    }

    @JvmStatic
    fun refresh(activity: Activity) {
        val page = resolvePageKind(activity) ?: return
        existingNavigationFor(page)?.refresh(activity)
    }

    @JvmStatic
    fun onTouchEvent(activity: Activity, event: MotionEvent) {
        val page = resolvePageKind(activity) ?: return
        val nav = existingNavigationFor(page) ?: return
        if (nav.hasHost(activity)) {
            nav.onTouchEvent(activity, event)
        } else if (page == MeituanPageKind.MSC &&
            event.actionMasked == MotionEvent.ACTION_UP &&
            isPageEnabled(page) &&
            nav.hasNavigationTarget(activity)
        ) {
            nav.attach(activity)
        }
    }

    @JvmStatic
    fun dispose(activity: Activity) {
        val page = resolvePageKind(activity) ?: return
        existingNavigationFor(page)?.dispose(activity)
        synchronized(contentControllers) {
            contentControllers.remove(activity)?.restore()
        }
        activity.window?.decorView?.let { decor ->
            synchronized(decorToActivity) { decorToActivity.remove(decor) }
        }
        if (page == MeituanPageKind.MRN_CHANNEL || page == MeituanPageKind.HOTEL_TRAVEL) {
            MeituanSrFabricBridge.dispose(activity.window?.decorView)
        }
    }

    private fun isPageEnabled(page: MeituanPageKind): Boolean =
        MeituanNavigationPolicy.isPageEnabled(
            page = page,
            moduleHooksEnabled = ModuleSettings.moduleHooksEnabled,
            meituanEnabled = ModuleSettings.meituanFloatingNavigationEnabled,
            secondaryEnabled = ModuleSettings.meituanSecondaryNavigationEnabled,
        )

    private fun existingNavigationFor(page: MeituanPageKind): NativeViewBottomBarNavigation? =
        synchronized(navigations) { navigations[page] }

    private fun navigationFor(page: MeituanPageKind): NativeViewBottomBarNavigation =
        synchronized(navigations) {
            navigations.getOrPut(page) {
                NativeViewBottomBarNavigation(createTarget(page))
            }
        }

    internal fun createTarget(page: MeituanPageKind): NativeViewBottomBarTarget =
        NativeViewBottomBarTarget(
            logName = page.logName,
            geometryKey = "美团",
            testedVersion = MeituanNavigationPolicy.TESTED_VERSION,
            bottomBarClassNames = bottomBarClassNamesFor(page),
            resolveBottomBar = { root -> findMeituanBottomBar(root, page) },
            resolveNativeChromeShells = { bar -> findMeituanChromeShells(bar, page) },
            tabClassNames = emptySet(),
            fallbackLabels = page.fallbackLabels,
            enabled = { isPageEnabled(page) },
            useMiuixIcons = { true },
            useMonochromeIcons = { false },
            showBadges = { true },
            fallbackIcon = { label, index ->
                meituanIconVector(MeituanNavigationPolicy.iconCategoryForLabel(label, page, index))
            },
            resolveTabViews = { bar -> resolveMeituanTabViews(bar, page) },
            resolveTabLabel = { tab, index -> resolveMeituanTabLabel(tab, index, page) },
            resolveUnreadLabel = { tab, _ -> resolveMeituanUnreadLabel(tab, page) },
            resolveTabBadge = { tab -> hasMeituanTabBadge(tab, page) },
            resolveSelectedIndex = { bar, tabs ->
                val resolved = resolveMeituanSelectedIndex(bar, tabs, page)
                bar.findHostActivity()?.let { activity ->
                    val controller = contentController(activity)
                    if (page == MeituanPageKind.HOME || page == MeituanPageKind.MSC) {
                        val onCart = isCartTabSelected(bar, tabs, resolved, page)
                        if (controller.reserveContentBottomClearance != onCart) {
                            controller.reserveContentBottomClearance = onCart
                            controller.apply()
                        }
                    } else if (page == MeituanPageKind.TAKEOUT && controller.needsTakeoutOverlaySync()) {
                        controller.apply()
                    } else if (page == MeituanPageKind.HOTEL_TRAVEL || page == MeituanPageKind.MRN_CHANNEL) {
                        controller.onRnSelectedTabChanged(resolved)
                    }
                }
                resolved
            },
            resolveContentHost = { bar ->
                resolveMeituanContentHost(bar, page)?.also { host ->
                    bar.findHostActivity()?.let { activity ->
                        contentController(activity).bind(page, bar, host)
                    }
                }
            },
            shouldApplyContentBottomPadding = { tabs, index ->
                when (page) {
                    MeituanPageKind.HOME -> {
                        val label = tabs.getOrNull(index)?.let { resolveMeituanTabLabel(it, index, page) }
                        !MeituanNavigationPolicy.isHomeVideoTab(null, label) &&
                            !MeituanNavigationPolicy.isHomeCartTab(null, label)
                    }
                    MeituanPageKind.MSC -> {
                        val tab = tabs.getOrNull(index)
                        val path = tab?.let(::readMscTabPagePath)
                        val label = tab?.let { resolveMeituanTabLabel(it, index, page) }
                        !MeituanNavigationPolicy.isMscCartTab(path, label)
                    }
                    else -> true
                }
            },
            onNavigationBoundsChanged = { activity, bounds ->
                val controller = contentController(activity)
                val nextClearance = controller.computeClearancePx(activity.window.decorView, bounds)
                if (nextClearance != controller.dockClearancePx) {
                    controller.dockClearancePx = nextClearance
                    controller.apply()
                }
            },
            resolveDarkTheme = { _, bar, tabs, index ->
                val tabName = if (page == MeituanPageKind.HOME) readHomeCurrentTabName(bar) else null
                val label = tabs.getOrNull(index)?.let { resolveMeituanTabLabel(it, index, page) }
                MeituanNavigationPolicy.resolveDarkTheme(page, tabName, label)
            },
            lightNavigationBars = true,
            nativeBarVisible = { bar -> isMeituanBarVisible(bar, page) },
            onNativeTabClick = { tab -> clickMeituanTab(tab, page) },
            onChromeReplacement = { activity, replacing ->
                val controller = contentController(activity)
                if (replacing && !controller.isBound) {
                    val decor = activity.window?.decorView
                    if (decor != null) {
                        findMeituanBottomBar(decor, page)?.let { bar ->
                            resolveMeituanContentHost(bar, page)?.let { host ->
                                controller.bind(page, bar, host)
                            }
                        }
                    }
                }
                if (replacing) controller.apply() else controller.restore()
                if (page == MeituanPageKind.MRN_CHANNEL || page == MeituanPageKind.HOTEL_TRAVEL) {
                    MeituanSrFabricBridge.setSuppressed(activity.window?.decorView, replacing)
                }
            },
            nativeRefreshIntervalMs = 160L,
            minimumCaptureIntervalMs = 16L,
            allowSoftwareBackdrop = false,
            sampleBackdropOnSourceFrame = true,
            useHardwareBackdrop = true,
            useWindowGpuBackdrop = true,
            stableNavigationInset = true,
            // Takeout already manages edge-to-edge layout flags via `util.f.b(this)`.
            // All other pages (including MRN Hotel/Travel & Food now that MeituanHooks attaches
            // in onPostCreate after setTheme) use managed bottom immersion so no 60px nav strip remains.
            manageWindowImmersion = page != MeituanPageKind.TAKEOUT,
            lateAttachWindowMs = 18_000L,
            onAttachDiagnostic = { detail ->
                if (page == MeituanPageKind.HOME) {
                    if (detail == "floating navigation attached") {
                        HookDiagnostics.available(
                            MeituanNavigationPolicy.PACKAGE_NAME,
                            "美团悬浮底栏",
                        )
                    } else {
                        HookDiagnostics.observed(
                            MeituanNavigationPolicy.PACKAGE_NAME,
                            "美团悬浮底栏",
                            detail,
                        )
                    }
                }
            },
        )

    private fun bottomBarClassNamesFor(page: MeituanPageKind): Set<String> = when (page) {
        MeituanPageKind.HOME -> setOf(
            MeituanNavigationPolicy.HOME_TAB_BLOCK_CLASS,
            MeituanNavigationPolicy.HOME_OLDER_TAB_BLOCK_CLASS,
        )
        MeituanPageKind.TUANGOU -> setOf(MeituanNavigationPolicy.TUANGOU_TAB_BAR_CLASS)
        MeituanPageKind.MSC -> setOf(MeituanNavigationPolicy.MSC_TAB_BAR_CLASS)
        else -> emptySet()
    }

    private fun contentController(activity: Activity): MeituanContentExtensionController =
        synchronized(contentControllers) {
            contentControllers.getOrPut(activity) { MeituanContentExtensionController() }
        }

    internal fun findMeituanBottomBar(root: View, page: MeituanPageKind): View? = when (page) {
        MeituanPageKind.HOME -> findHomeBottomBar(root)
        MeituanPageKind.TAKEOUT -> findTakeoutBottomBar(root)
        MeituanPageKind.TUANGOU -> findTuangouBottomBar(root)
        MeituanPageKind.SHANGOU -> findShangouBottomBar(root)
        MeituanPageKind.DRUG -> findDrugBottomBar(root)
        MeituanPageKind.MOVIE -> findMovieBottomBar(root)
        MeituanPageKind.LEGWORK -> findLegworkBottomBar(root)
        MeituanPageKind.HOTEL_TRAVEL -> findMrnBottomBar(root, strictChannelLabels = false)
        MeituanPageKind.MRN_CHANNEL -> findMrnBottomBar(root, strictChannelLabels = !isFoodMrnActivity(root))
        MeituanPageKind.MSC -> findMscBottomBar(root)
    }

    private fun findHomeBottomBar(root: View): View? {
        val byId = findByIdName(root, "bottom_tab_block")
        if (byId != null && byId.isShown && byId.height > 0) return byId
        return root.findFirstDescendant { view ->
            view.isShown && view.height > 0 && (
                view.javaClass.name == MeituanNavigationPolicy.HOME_TAB_BLOCK_CLASS ||
                    view.javaClass.name == MeituanNavigationPolicy.HOME_OLDER_TAB_BLOCK_CLASS
                )
        }
    }

    private fun findTakeoutBottomBar(root: View): View? {
        val byId = findByIdName(root, "bottom_view")
        if (byId is ViewGroup && byId.isShown && byId.height > 0 &&
            resolveTakeoutTabViews(byId).size >= 2
        ) {
            return byId
        }
        return null
    }

    private fun findTuangouBottomBar(root: View): View? {
        val container = findByIdName(root, "bottom_tab_container")
        if (container is ViewGroup && container.isShown && container.height > 0 &&
            resolveTuangouTabViews(container).size >= 2
        ) {
            return container
        }
        return root.findFirstDescendant { view ->
            view.isShown && view.height > 0 &&
                view.javaClass.name == MeituanNavigationPolicy.TUANGOU_TAB_BAR_CLASS
        }
    }

    private fun findShangouBottomBar(root: View): View? {
        val tabContainer = findByIdName(root, "rv_tab_ll_container")
        if (tabContainer is ViewGroup && tabContainer.isShown && tabContainer.height > 0 &&
            resolveShangouTabViews(tabContainer).size >= 2
        ) {
            return tabContainer
        }
        return null
    }

    private fun findDrugBottomBar(root: View): View? {
        val divider = findByIdName(root, "divider_line_arc")
            ?: findByIdName(root, "divider_line_normal")
        var current = divider?.parent as? ViewGroup
        repeat(3) {
            val group = current ?: return@repeat
            if (group.isShown && isBottomAnchoredView(group, root) &&
                resolveDrugTabViews(group).size >= 2
            ) {
                return group
            }
            current = group.parent as? ViewGroup
        }
        return null
    }

    private fun findMovieBottomBar(root: View): View? {
        val container = findByIdName(root, "bottom_tab_layout_container")
        if (container is ViewGroup && container.isShown && container.height > 0 &&
            resolveMovieTabViews(container).size >= 2
        ) {
            return container
        }
        val tabLayout = findByIdName(root, "bottom_tab_layout")
        if (tabLayout is ViewGroup && tabLayout.isShown && tabLayout.height > 0 &&
            resolveMovieTabViews(tabLayout).size >= 2
        ) {
            return tabLayout
        }
        return null
    }

    private fun findLegworkBottomBar(root: View): View? {
        val fakeTab = root.findFirstDescendant { view ->
            view.javaClass.name == MeituanNavigationPolicy.LEGWORK_FAKE_TAB_CLASS &&
                view.isShown && view.height > 0
        }
        val parent = fakeTab?.parent as? ViewGroup
        if (parent != null) {
            repeat(parent.childCount) { index ->
                val sibling = parent.getChildAt(index)
                if (sibling !== fakeTab && sibling.isShown && sibling.height > 0 &&
                    sibling.matchesClassHierarchyName("com.google.android.material.tabs.TabLayout") &&
                    resolveTabLayoutTabs(sibling).size >= 2
                ) {
                    return sibling
                }
            }
        }
        return root.findFirstDescendant { view ->
            view.isShown && isBottomAnchoredView(view, root) &&
                view.matchesClassHierarchyName("com.google.android.material.tabs.TabLayout") &&
                resolveTabLayoutTabs(view).size >= 2
        }
    }

    private fun isFoodMrnActivity(root: View): Boolean {
        val activity = root.findHostActivity() ?: return false
        if (activity.javaClass.name == MeituanNavigationPolicy.FOOD_MRN_ACTIVITY) return true
        val data = activity.intent?.data ?: return false
        return MeituanNavigationPolicy.isFoodMrnIntent(
            biz = data.getQueryParameter("mrn_biz"),
            entry = data.getQueryParameter("mrn_entry"),
            component = data.getQueryParameter("mrn_component"),
        )
    }

    private fun findMrnBottomBar(root: View, strictChannelLabels: Boolean): View? {
        var best: View? = null
        var bestBottom = Int.MIN_VALUE
        val rootHeight = root.height.takeIf { it > 0 } ?: return null
        val rootWidth = root.width.takeIf { it > 0 } ?: return null
        val density = root.resources.displayMetrics.density
        val location = IntArray(2)
        val rootLocation = IntArray(2)
        root.getLocationOnScreen(rootLocation)

        fun scan(view: View) {
            if (!view.isShown || view.width <= 0 || view.height <= 0) return
            if (view is ViewGroup && view.javaClass.name.startsWith("com.facebook.react.views.view.")) {
                view.getLocationOnScreen(location)
                val relTop = location[1] - rootLocation[1]
                val relBottom = relTop + view.height
                if (MeituanNavigationPolicy.isBottomAnchoredBar(
                        top = relTop,
                        bottom = relBottom,
                        width = view.width,
                        rootWidth = rootWidth,
                        rootHeight = rootHeight,
                        density = density,
                    )
                ) {
                    val tabs = resolveMrnTabViews(view)
                    if (tabs.size in 3..5) {
                        val labels = tabs.map { it.firstVisibleText().orEmpty() }
                        val labelsAccepted = !MeituanNavigationPolicy.looksLikeProductActionBar(labels) &&
                            (!strictChannelLabels || MeituanNavigationPolicy.looksLikeChannelTabBar(labels))
                        if (labelsAccepted && relBottom >= bestBottom) {
                            best = view
                            bestBottom = relBottom
                        }
                    }
                }
            }
            if (view is ViewGroup) {
                repeat(view.childCount) { scan(view.getChildAt(it)) }
            }
        }
        scan(root)
        return best ?: MeituanSrFabricBridge.findOrSyncProxyBar(root, strictChannelLabels)
    }

    private fun findMscBottomBar(root: View): View? {
        var best: View? = null
        var bestBottom = Int.MIN_VALUE
        val location = IntArray(2)
        fun scan(view: View) {
            if (!view.isShown || view.width <= 0 || view.height <= 0) return
            if (view.javaClass.name == MeituanNavigationPolicy.MSC_TAB_BAR_CLASS &&
                isBottomAnchoredView(view, root) &&
                resolveMscTabViews(view).size >= 2
            ) {
                view.getLocationOnScreen(location)
                val bottom = location[1] + view.height
                if (bottom >= bestBottom) {
                    best = view
                    bestBottom = bottom
                }
                return
            }
            if (view is ViewGroup) {
                repeat(view.childCount) { scan(view.getChildAt(it)) }
            }
        }
        scan(root)
        return best
    }

    internal fun findMeituanChromeShells(bar: View, page: MeituanPageKind): List<View> = buildList {
        when (page) {
            MeituanPageKind.LEGWORK -> {
                val parent = bar.parent as? ViewGroup
                if (parent != null) {
                    val barLoc = IntArray(2)
                    val sibLoc = IntArray(2)
                    bar.getLocationOnScreen(barLoc)
                    repeat(parent.childCount) { index ->
                        val sibling = parent.getChildAt(index)
                        if (sibling === bar) return@repeat
                        if (sibling.javaClass.name == MeituanNavigationPolicy.LEGWORK_FAKE_TAB_CLASS) {
                            add(sibling)
                        } else if (sibling.width >= (bar.width * 0.85f).toInt() &&
                            sibling.height in 1..6
                        ) {
                            sibling.getLocationOnScreen(sibLoc)
                            if (abs(sibLoc[1] - barLoc[1]) <= 8) {
                                add(sibling)
                            }
                        }
                    }
                }
            }
            MeituanPageKind.SHANGOU -> {
                addAll(compactNativeChromeShells(bar))
                val root = bar.rootView
                if (root != null) {
                    findByIdName(root, "coupon_icon_header_iv")?.let(::add)
                }
            }
            MeituanPageKind.DRUG, MeituanPageKind.MSC -> {
                addAll(compactNativeChromeShells(bar))
            }
            MeituanPageKind.TAKEOUT -> {
                val root = bar.rootView
                if (root != null) {
                    findByIdName(root, "navigation_bar_margin_layout_container")
                        ?.takeIf { it.height > 0 }
                        ?.let(::add)
                }
            }
            MeituanPageKind.MOVIE -> {
                val root = bar.rootView
                if (root != null) {
                    findByIdName(root, "iv_show_default")?.let(::add)
                    findByIdName(root, "iv_show_active")?.let(::add)
                }
            }
            else -> Unit
        }
    }.distinct()

    internal fun resolveMeituanTabViews(bar: View, page: MeituanPageKind): List<View> = when (page) {
        MeituanPageKind.HOME -> resolveHomeTabViews(bar)
        MeituanPageKind.TAKEOUT -> resolveTakeoutTabViews(bar)
        MeituanPageKind.TUANGOU -> resolveTuangouTabViews(bar)
        MeituanPageKind.SHANGOU -> resolveShangouTabViews(bar)
        MeituanPageKind.DRUG -> resolveDrugTabViews(bar)
        MeituanPageKind.MOVIE -> resolveMovieTabViews(bar)
        MeituanPageKind.LEGWORK -> resolveTabLayoutTabs(bar)
        MeituanPageKind.HOTEL_TRAVEL, MeituanPageKind.MRN_CHANNEL -> resolveMrnTabViews(bar)
        MeituanPageKind.MSC -> resolveMscTabViews(bar)
    }

    private fun resolveHomeTabViews(bar: View): List<View> {
        val group = bar as? ViewGroup ?: return emptyList()
        val row = (0 until group.childCount)
            .map(group::getChildAt)
            .filterIsInstance<LinearLayout>()
            .firstOrNull { linear ->
                linear.visibility == View.VISIBLE &&
                    linear.orientation == LinearLayout.HORIZONTAL &&
                    visibleSizedChildren(linear).size >= 2
            } ?: group
        return visibleSizedChildren(row).sortedBy { it.screenCenterX() }
    }

    private fun resolveTakeoutTabViews(bar: View): List<View> {
        val group = bar as? ViewGroup ?: return emptyList()
        val row = (0 until group.childCount)
            .map(group::getChildAt)
            .filterIsInstance<LinearLayout>()
            .firstOrNull { linear ->
                linear.visibility == View.VISIBLE &&
                    linear.orientation == LinearLayout.HORIZONTAL &&
                    visibleSizedChildren(linear).size >= 2
            } ?: return emptyList()
        return visibleSizedChildren(row).sortedBy { it.screenCenterX() }
    }

    private fun resolveTuangouTabViews(bar: View): List<View> {
        val row = if (bar.javaClass.name == MeituanNavigationPolicy.TUANGOU_TAB_BAR_CLASS) {
            bar as? ViewGroup
        } else {
            bar.findFirstDescendant {
                it.javaClass.name == MeituanNavigationPolicy.TUANGOU_TAB_BAR_CLASS
            } as? ViewGroup
        } ?: return emptyList()
        return visibleSizedChildren(row).sortedBy { it.screenCenterX() }
    }

    private fun resolveShangouTabViews(bar: View): List<View> {
        val group = bar as? ViewGroup ?: return emptyList()
        val direct = visibleSizedChildren(group)
            .filter { it.isClickable || it.hasVisibleClickableDescendant() }
        if (direct.size in 2..6) return direct.sortedBy { it.screenCenterX() }
        val innerRow = (0 until group.childCount)
            .map(group::getChildAt)
            .filterIsInstance<LinearLayout>()
            .firstOrNull { it.orientation == LinearLayout.HORIZONTAL && visibleSizedChildren(it).size >= 2 }
        return innerRow?.let(::visibleSizedChildren)?.sortedBy { it.screenCenterX() }.orEmpty()
    }

    private fun resolveDrugTabViews(bar: View): List<View> {
        val group = bar as? ViewGroup ?: return emptyList()
        val row = findHorizontalTabRow(group) ?: group
        return visibleSizedChildren(row)
            .filter { it.isClickable || it.hasVisibleClickableDescendant() }
            .sortedBy { it.screenCenterX() }
    }

    private fun resolveMovieTabViews(bar: View): List<View> {
        val tabLayout = if (bar.matchesClassHierarchyName("com.google.android.material.tabs.TabLayout")) {
            bar
        } else {
            findByIdName(bar, "bottom_tab_layout")
                ?: bar.findFirstDescendant {
                    it.matchesClassHierarchyName("com.google.android.material.tabs.TabLayout")
                }
        } ?: return emptyList()
        return resolveTabLayoutTabs(tabLayout)
    }

    private fun resolveTabLayoutTabs(tabLayout: View): List<View> {
        val group = tabLayout as? ViewGroup ?: return emptyList()
        val indicator = (0 until group.childCount)
            .map(group::getChildAt)
            .filterIsInstance<ViewGroup>()
            .firstOrNull { visibleSizedChildren(it).size >= 2 }
            ?: return emptyList()
        return visibleSizedChildren(indicator).sortedBy { it.screenCenterX() }
    }

    private fun resolveMrnTabViews(bar: View): List<View> {
        if (bar is MeituanSrBottomBarProxy) {
            return bar.tabProxies()
        }
        val group = bar as? ViewGroup ?: return emptyList()
        extractEquallySpacedMrnRow(group)?.let { return it }
        // Some MRN bottom bars wrap a 1px divider line + an inner full-width horizontal row ViewGroup.
        repeat(group.childCount) { idx ->
            val child = group.getChildAt(idx) as? ViewGroup ?: return@repeat
            if (child.visibility == View.VISIBLE &&
                child.width >= (group.width * 0.88f).toInt() &&
                child.height >= (group.height * 0.55f).toInt()
            ) {
                extractEquallySpacedMrnRow(child)?.let { return it }
            }
        }
        return emptyList()
    }

    private fun extractEquallySpacedMrnRow(group: ViewGroup): List<View>? {
        val barWidth = group.width.takeIf { it > 0 } ?: return null
        val candidates = visibleSizedChildren(group).filter { child ->
            (child.isClickable || child.hasVisibleClickableDescendant()) &&
                child.height >= (group.height * 0.55f).toInt()
        }
        val bounds = candidates.map { it.left..it.right }
        if (!MeituanNavigationPolicy.areEquallySpacedRow(bounds, barWidth)) return null
        return candidates.sortedBy { it.screenCenterX() }
    }

    private fun resolveMscTabViews(bar: View): List<View> {
        val group = bar as? ViewGroup ?: return emptyList()
        val items = ArrayList<View>(6)
        fun collect(view: View) {
            if (view.visibility != View.VISIBLE) return
            if (view.javaClass.name == MeituanNavigationPolicy.MSC_TAB_ITEM_CLASS &&
                view.width > 0 && view.height > 0
            ) {
                items += view
                return
            }
            if (view is ViewGroup) {
                repeat(view.childCount) { collect(view.getChildAt(it)) }
            }
        }
        collect(group)
        return items.sortedBy { it.screenCenterX() }
    }

    internal fun resolveMeituanTabLabel(tab: View, index: Int, page: MeituanPageKind): String {
        val raw: String? = when (page) {
            MeituanPageKind.HOME -> resolveHomeTabRawLabel(tab)
            MeituanPageKind.TAKEOUT -> resolveTakeoutTabRawLabel(tab)
            MeituanPageKind.SHANGOU -> resolveShangouTabRawLabel(tab, index)
            MeituanPageKind.DRUG -> resolveDrugTabRawLabel(tab, index)
            MeituanPageKind.LEGWORK -> resolveLegworkTabRawLabel(tab, index)
            MeituanPageKind.MSC -> resolveMscTabRawLabel(tab, index)
            MeituanPageKind.HOTEL_TRAVEL, MeituanPageKind.MRN_CHANNEL -> {
                if (tab is MeituanSrTabProxy) {
                    tab.resolveLabel()
                } else {
                    tab.firstVisibleText() ?: tab.firstVisibleContentDescription()
                }
            }
            else -> tab.firstVisibleText()
                ?: tab.firstVisibleContentDescription()
        }
        return MeituanNavigationPolicy.resolveTabLabel(page, raw, index)
    }

    private fun resolveHomeTabRawLabel(tab: View): String? {
        // TabBlockV2 slot 0 (`r0`) holds multiple `c1` children where inactive ones are GONE.
        // Inspect only visible views so stale hidden titles never leak into the active label.
        fun findVisibleTitle(view: View): String? {
            if (view.visibility != View.VISIBLE) return null
            (invokeCachedNoArg(view, "getTitle") as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { return it }
            view.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { return it }
            if (view is TextView) {
                view.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
            }
            if (view is ViewGroup) {
                repeat(view.childCount) { idx ->
                    findVisibleTitle(view.getChildAt(idx))?.let { return it }
                }
            }
            return null
        }
        return findVisibleTitle(tab)
    }

    private fun resolveTakeoutTabRawLabel(tab: View): String? {
        findByIdName(tab, "tab_title")?.takeIf { it.visibility == View.VISIBLE }?.let { title ->
            (title as? TextView)?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        findByIdName(tab, "img_home_selected")?.takeIf { it.visibility == View.VISIBLE }?.let { icon ->
            icon.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        findByIdName(tab, "img_home_selected_roll_top")?.takeIf { it.visibility == View.VISIBLE }?.let { icon ->
            icon.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        return tab.firstVisibleText() ?: tab.firstVisibleContentDescription()
    }

    /**
     * Shangou tab slots can contain floating promo bubbles ("满29减3元", "车厘子自由") ahead of the
     * real tab label in DFS order. Read strictly from `R.id.tab_text` (even while GONE during big
     * icon or selected-home states) and never fall back to promo TextViews.
     */
    private fun resolveShangouTabRawLabel(tab: View, index: Int): String? {
        val tabText = (findByIdName(tab, "tab_text") as? TextView)
            ?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        if (tabText != null) return tabText
        if (index == 0 || findByIdName(tab, "background_iv") != null) return "闪购"
        val bigIconThresholdPx = (44f * tab.resources.displayMetrics.density).toInt()
        val selectIcon = findByIdName(tab, "select_tab_icon")
        val unselectIcon = findByIdName(tab, "unselect_tab_icon")
        val iconHeight = maxOf(
            selectIcon?.height ?: 0,
            selectIcon?.layoutParams?.height ?: 0,
            unselectIcon?.height ?: 0,
            unselectIcon?.layoutParams?.height ?: 0,
        )
        if (iconHeight >= bigIconThresholdPx) return "领优惠"
        return null
    }

    private fun resolveDrugTabRawLabel(tab: View, index: Int): String? {
        (findByIdName(tab, "tv_tab_unselected_title") as? TextView)
            ?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { return it }
        if (index == 0 && findByIdName(tab, "fl_tab_item_selected") != null) return "首页"
        return tab.firstVisibleText() ?: tab.firstVisibleContentDescription()
    }

    private fun resolveLegworkTabRawLabel(tab: View, index: Int): String? {
        tab.firstVisibleText()?.let { return it }
        var current: View? = tab.parent as? View
        repeat(4) {
            val view = current ?: return@repeat
            if (view.matchesClassHierarchyName("com.google.android.material.tabs.TabLayout")) {
                val parent = view.parent as? ViewGroup
                if (parent != null) {
                    repeat(parent.childCount) { siblingIdx ->
                        val sibling = parent.getChildAt(siblingIdx)
                        if (sibling is ViewGroup &&
                            sibling.javaClass.name == MeituanNavigationPolicy.LEGWORK_FAKE_TAB_CLASS
                        ) {
                            sibling.getChildAt(index)?.firstVisibleText()?.let { return it }
                        }
                    }
                }
                return@repeat
            }
            current = view.parent as? View
        }
        return tab.firstVisibleContentDescription()
    }

    internal fun resolveMscTabRawLabel(tab: View, index: Int = 0): String? {
        // `msc.modules.page.view.tab.e` creates the title TextView (`f84231d`) with no background
        // in its constructor, and lazily adds badge TextView (`f84232e`) with a rounded drawable
        // background. Exclude badge TextViews so icon-only mode (`d.g == true`) never reads badge
        // counts ("3", "满减") as the tab label.
        val allTextViews = tab.findAllTextViews()
        allTextViews.firstOrNull { tv ->
            tv.background == null && !tv.text.isNullOrBlank()
        }?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        MeituanNavigationPolicy.inferMscLabelFromPagePath(readMscTabPagePath(tab), index)
            ?.let { return it }

        return tab.firstVisibleContentDescription()
    }

    private fun readMscTabPagePath(tab: View): String? =
        (invokeCachedNoArg(tab, "getPagePath") as? String)?.trim()?.takeIf { it.isNotEmpty() }

    private fun isCartTabSelected(
        bar: View,
        tabs: List<View>,
        selectedIndex: Int?,
        page: MeituanPageKind,
    ): Boolean {
        val tab = selectedIndex?.let(tabs::getOrNull)
        val label = if (selectedIndex != null && tab != null) {
            resolveMeituanTabLabel(tab, selectedIndex, page)
        } else {
            null
        }
        return when (page) {
            MeituanPageKind.HOME -> MeituanNavigationPolicy.isHomeCartTab(readHomeCurrentTabName(bar), label)
            MeituanPageKind.MSC -> MeituanNavigationPolicy.isMscCartTab(tab?.let(::readMscTabPagePath), label)
            else -> false
        }
    }

    internal fun resolveMeituanUnreadLabel(tab: View, page: MeituanPageKind): String? {
        if (page == MeituanPageKind.MSC) {
            return resolveMscUnreadLabel(tab)
        }
        if (page != MeituanPageKind.HOME) return null
        fun findBadgeText(view: View): String? {
            if (view.visibility != View.VISIBLE) return null
            (invokeCachedNoArg(view, "getBadgeText") as? String)?.trim()
                ?.takeIf { it.isNotEmpty() && it.length <= 4 }
                ?.let { return it }
            if (view is ViewGroup) {
                repeat(view.childCount) { idx ->
                    findBadgeText(view.getChildAt(idx))?.let { return it }
                }
            }
            return null
        }
        return findBadgeText(tab)
    }

    private fun resolveMscUnreadLabel(tab: View): String? {
        // 1. In-tab badge TextView (`e.f84232e`): visible TextView with a badge background drawable.
        tab.findAllTextViews().firstOrNull { tv ->
            tv.visibility == View.VISIBLE && tv.background != null && !tv.text.isNullOrBlank()
        }?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() && it.length <= 4 }?.let { return it }

        // 2. Overlay badge container (`c.f84219b` holding `tab.a` children indexed by tab position).
        val tabIndex = (tab.tag as? Int) ?: return null
        val row = tab.parent as? ViewGroup ?: return null
        val tabBar = row.parent as? ViewGroup ?: return null
        repeat(tabBar.childCount) { i ->
            val child = tabBar.getChildAt(i)
            if (child !== row && child is ViewGroup && child.visibility == View.VISIBLE &&
                tabIndex in 0 until child.childCount
            ) {
                val badgeSlot = child.getChildAt(tabIndex)
                if (badgeSlot.visibility == View.VISIBLE &&
                    badgeSlot.javaClass.name == "com.meituan.msc.modules.page.view.tab.a"
                ) {
                    badgeSlot.firstVisibleText()
                        ?.takeIf { it.length <= 4 }
                        ?.let { return it }
                }
            }
        }
        return null
    }

    private fun hasMeituanTabBadge(tab: View, page: MeituanPageKind): Boolean {
        if (page == MeituanPageKind.HOME) {
            fun hasHomeBadge(view: View): Boolean {
                if (view.visibility != View.VISIBLE) return false
                val badgeText = invokeCachedNoArg(view, "getBadgeText") as? String
                if (!badgeText.isNullOrBlank()) return true
                val badge = invokeCachedNoArg(view, "getBadge") as? Drawable
                if (badge != null) return true
                val badgeIcon = invokeCachedNoArg(view, "getBadgeIcon") as? Drawable
                if (badgeIcon != null) return true
                if (view is ViewGroup) {
                    repeat(view.childCount) { idx ->
                        if (hasHomeBadge(view.getChildAt(idx))) return true
                    }
                }
                return false
            }
            return hasHomeBadge(tab)
        }
        if (page == MeituanPageKind.TAKEOUT) {
            val badge = findByIdName(tab, "tv_tab_badge") as? TextView
            if (badge != null && badge.visibility == View.VISIBLE && !badge.text.isNullOrBlank()) {
                return true
            }
        }
        if (page == MeituanPageKind.MSC) {
            val group = tab as? ViewGroup ?: return false
            val maxDotPx = (16f * tab.resources.displayMetrics.density).toInt().coerceAtLeast(1)
            repeat(group.childCount) { idx ->
                val child = group.getChildAt(idx)
                if (child.visibility == View.VISIBLE &&
                    child !is ImageView &&
                    child !is TextView &&
                    child !is ViewGroup &&
                    child.width in 1..maxDotPx &&
                    child.height in 1..maxDotPx
                ) {
                    return true
                }
            }
        }
        return false
    }

    internal fun resolveMeituanSelectedIndex(
        bar: View,
        tabs: List<View>,
        page: MeituanPageKind,
    ): Int? {
        if (tabs.isEmpty()) return null
        return when (page) {
            MeituanPageKind.HOME -> {
                tabs.indexOfFirst(::isVisibleSelected).takeIf { it >= 0 }
                    ?: resolveHomeSelectedIndexByTabArea(bar, tabs)
            }
            MeituanPageKind.TAKEOUT -> resolveTakeoutSelectedIndex(tabs)
            MeituanPageKind.TUANGOU -> resolveTuangouSelectedIndex(tabs)
            MeituanPageKind.SHANGOU -> resolveShangouSelectedIndex(tabs)
            MeituanPageKind.DRUG -> resolveDrugSelectedIndex(tabs)
            MeituanPageKind.HOTEL_TRAVEL, MeituanPageKind.MRN_CHANNEL -> resolveHotelTravelSelectedIndex(tabs)
            else -> tabs.indexOfFirst(::isVisibleSelected).takeIf { it >= 0 }
        }
    }

    /**
     * `mtgb.business.bottomtab.e` only calls `setSelected()` during initial creation and never
     * updates it on tab clicks. Instead `e.f()` toggles two sibling ImageViews (`f60182b` unselected
     * vs `f60183c` selected) and bolds/hides the label TextView.
     */
    private fun resolveTuangouSelectedIndex(tabs: List<View>): Int? {
        tabs.indexOfFirst { tab ->
            val images = tab.collectImageViews()
            if (images.size >= 2) {
                val unselectedVisible = isVisibleWithinSubtree(tab, images[0])
                val selectedVisible = isVisibleWithinSubtree(tab, images[1])
                selectedVisible && !unselectedVisible
            } else {
                false
            }
        }.takeIf { it >= 0 }?.let { return it }

        val titles = tabs.map { it.firstVisibleTextView() }
        titles.indexOfFirst { tv ->
            tv != null && tv.typeface?.isBold == true
        }.takeIf { it >= 0 }?.let { return it }

        val hiddenLabelIndices = tabs.indices.filter { idx -> titles[idx] == null }
        if (hiddenLabelIndices.size == 1) return hiddenLabelIndices.first()
        return tabs.indexOfFirst(::isVisibleSelected).takeIf { it >= 0 }
    }

    private fun resolveHomeSelectedIndexByTabArea(bar: View, tabs: List<View>): Int? {
        val tabName = readHomeCurrentTabName(bar) ?: return null
        val targetHint = when (tabName.lowercase()) {
            "homepage", "home" -> "首页"
            "video" -> "视频"
            "xiaotuan" -> "小团"
            "cart" -> "购物车"
            "mine" -> "我的"
            else -> return null
        }
        return tabs.indexOfFirst { tab ->
            val label = resolveMeituanTabLabel(tab, 0, MeituanPageKind.HOME)
            label.contains(targetHint) || (targetHint == "首页" && label.contains("推荐"))
        }.takeIf { it >= 0 }
    }

    private fun resolveTakeoutSelectedIndex(tabs: List<View>): Int? {
        tabs.indexOfFirst { tab ->
            val homeSelected = findByIdName(tab, "img_home_selected")
            val homeRollTop = findByIdName(tab, "img_home_selected_roll_top")
            homeSelected?.visibility == View.VISIBLE || homeRollTop?.visibility == View.VISIBLE
        }.takeIf { it >= 0 }?.let { return it }

        tabs.indexOfFirst(::isVisibleSelected).takeIf { it >= 0 }?.let { return it }

        // Takeout non-home tabs switch text typeface/color instead of setting View.isSelected.
        val titles = tabs.map { tab ->
            findByIdName(tab, "tab_title") as? TextView ?: tab.firstVisibleTextView()
        }
        titles.indexOfFirst { tv ->
            tv != null && tv.visibility == View.VISIBLE && tv.typeface?.isBold == true
        }.takeIf { it >= 0 }?.let { return it }

        return indexOfDarkestTextView(titles)
    }

    private fun resolveShangouSelectedIndex(tabs: List<View>): Int? {
        // When Tab 0 is unselected, PoiVerticalityHomeActivity hides container `this.h` rather than
        // its child `background_iv`. Always check ancestor visibility up to the tab root.
        tabs.indexOfFirst { tab ->
            val bg = findByIdName(tab, "background_iv")
            if (bg != null && isVisibleWithinSubtree(tab, bg)) return@indexOfFirst true
            val selectIcon = findByIdName(tab, "select_tab_icon")
            val unselectIcon = findByIdName(tab, "unselect_tab_icon")
            selectIcon != null && isVisibleWithinSubtree(tab, selectIcon) &&
                (unselectIcon == null || !isVisibleWithinSubtree(tab, unselectIcon))
        }.takeIf { it >= 0 }?.let { return it }

        val tabTexts = tabs.map { tab ->
            (findByIdName(tab, "tab_text") as? TextView)?.takeIf { isVisibleWithinSubtree(tab, it) }
        }
        tabTexts.indexOfFirst { tv ->
            tv != null && tv.typeface?.isBold == true
        }.takeIf { it >= 0 }?.let { return it }

        return indexOfDarkestTextView(tabTexts)
            ?: tabs.indexOfFirst(::isVisibleSelected).takeIf { it >= 0 }
    }

    private fun resolveDrugSelectedIndex(tabs: List<View>): Int? {
        // TabItemBlockMain toggles `fl_tab_item_selected` vs `ll_tab_item_unselected`; other Drug
        // tabs switch text color between #111111 (selected) and #555555 (unselected) without setSelected.
        tabs.indexOfFirst { tab ->
            val selectedContainer = findByIdName(tab, "fl_tab_item_selected")
            selectedContainer != null && isVisibleWithinSubtree(tab, selectedContainer)
        }.takeIf { it >= 0 }?.let { return it }

        val titles = tabs.map { tab ->
            (findByIdName(tab, "tv_tab_unselected_title") as? TextView)
                ?.takeIf { isVisibleWithinSubtree(tab, it) }
                ?: tab.firstVisibleTextView()
        }
        return indexOfDarkestTextView(titles)
            ?: tabs.indexOfFirst(::isVisibleSelected).takeIf { it >= 0 }
    }

    private fun resolveHotelTravelSelectedIndex(tabs: List<View>): Int? {
        if (tabs.firstOrNull() is MeituanSrTabProxy) {
            return MeituanSrFabricBridge.resolveSelectedIndex(tabs.filterIsInstance<MeituanSrTabProxy>())
        }
        tabs.indexOfFirst(::isVisibleSelected).takeIf { it >= 0 }?.let { return it }
        // Selected Home tab hides its TextView and shows a circular yellow badge container.
        val iconOnly = tabs.indices.filter { index ->
            tabs[index].firstVisibleTextView() == null
        }
        if (iconOnly.size == 1) return iconOnly.first()
        val titles = tabs.map { it.firstVisibleTextView() }
        titles.indexOfFirst { tv ->
            tv != null && tv.typeface?.isBold == true
        }.takeIf { it >= 0 }?.let { return it }
        return indexOfDarkestTextView(titles)
    }

    private fun indexOfDarkestTextView(views: List<TextView?>): Int? {
        val lumaPairs = views.mapIndexedNotNull { index, tv ->
            if (tv == null || tv.visibility != View.VISIBLE) return@mapIndexedNotNull null
            val color = tv.currentTextColor
            val luma = 0.299f * Color.red(color) + 0.587f * Color.green(color) +
                0.114f * Color.blue(color)
            index to luma
        }
        if (lumaPairs.size < 2) return null
        val darkest = lumaPairs.minBy { it.second }
        val brightest = lumaPairs.maxBy { it.second }
        return if (brightest.second - darkest.second >= 35f) darkest.first else null
    }

    private fun readHomeCurrentTabName(bar: View): String? {
        val tabArea = invokeCachedNoArg(bar, "getCurrentTabArea") ?: return null
        return readCachedField(tabArea, "tabName") as? String
    }

    private fun isMeituanBarVisible(bar: View, page: MeituanPageKind): Boolean {
        if (!bar.isShown || bar.height <= 0) return false
        if (bar.translationY >= bar.height * 0.5f) return false
        return if (page == MeituanPageKind.MSC) {
            isBottomAnchoredView(bar, bar.rootView)
        } else {
            true
        }
    }

    private fun clickMeituanTab(tab: View, page: MeituanPageKind) {
        if (tab is MeituanSrTabProxy) {
            tab.dispatchFabricTap()
            tab.findHostActivity()?.let { contentController(it).onRnTabClicked() }
            return
        }
        val targetView = when (page) {
            MeituanPageKind.HOME -> {
                if (tab.isClickable) tab else findFirstVisibleClickableDescendant(tab) ?: tab
            }
            MeituanPageKind.TAKEOUT -> {
                findByIdName(tab, "ll_normal")?.takeIf { it.visibility == View.VISIBLE }
                    ?: findFirstVisibleClickableDescendant(tab)
                    ?: tab
            }
            else -> {
                if (tab.isClickable) tab else findFirstVisibleClickableDescendant(tab) ?: tab
            }
        }
        if (!targetView.performClick() && targetView !== tab) {
            performNativeNavigationClick(tab)
        }
        if (page == MeituanPageKind.HOTEL_TRAVEL || page == MeituanPageKind.MRN_CHANNEL) {
            tab.findHostActivity()?.let { contentController(it).onRnTabClicked() }
        }
    }

    internal fun resolveMeituanContentHost(bar: View, page: MeituanPageKind): View? {
        if (bar is MeituanSrBottomBarProxy) {
            return bar.surfaceView() ?: (bar.parent as? View)
        }
        val root = bar.rootView ?: return null
        return when (page) {
            MeituanPageKind.HOME -> findByIdName(root, "main") ?: findLargestSibling(bar)
            MeituanPageKind.TAKEOUT -> findTakeoutContentHost(bar)
            MeituanPageKind.TUANGOU -> findByIdName(root, "content")
                ?.takeIf { it !== bar && it.parent === bar.parent }
                ?: findLargestSibling(bar)
            MeituanPageKind.SHANGOU -> findLargestSibling(bar)
            MeituanPageKind.DRUG -> findByIdName(root, "wm_drug_home_fragment_container")
                ?: findLargestSibling(bar)
            MeituanPageKind.MOVIE -> findLargestSibling(bar)
            MeituanPageKind.LEGWORK -> findByIdName(root, "view_pager") ?: findLargestSibling(bar)
            MeituanPageKind.HOTEL_TRAVEL, MeituanPageKind.MRN_CHANNEL ->
                (bar.parent as? View) ?: findLargestSibling(bar)
            MeituanPageKind.MSC -> resolveMscContentHost(bar) ?: findLargestSibling(bar)
        }
    }

    /**
     * Resolves Takeout's main fragment container (`#rootView`'s full-screen FrameLayout sibling
     * of `#bottom_view`) strictly by unobfuscated structure so AndResGuard ID churn never breaks it.
     */
    private fun findTakeoutContentHost(bar: View): View? {
        val parent = bar.parent as? ViewGroup ?: return null
        val pkg = bar.context?.packageName ?: MeituanNavigationPolicy.PACKAGE_NAME
        val webContainerId = resourceIdCache.getOrPut("$pkg:web_view_container") {
            bar.resources.getIdentifier("web_view_container", "id", pkg)
        }
        val maskId = resourceIdCache.getOrPut("$pkg:mask") {
            bar.resources.getIdentifier("mask", "id", pkg)
        }
        var best: View? = null
        var bestArea = 0L
        repeat(parent.childCount) { index ->
            val sibling = parent.getChildAt(index)
            if (sibling === bar || sibling.visibility != View.VISIBLE) return@repeat
            if (sibling.id != View.NO_ID && (sibling.id == webContainerId || sibling.id == maskId)) {
                return@repeat
            }
            val area = sibling.width.toLong() * sibling.height.toLong()
            val preferFrame = sibling is FrameLayout
            val bestIsFrame = best is FrameLayout
            if (best == null || (preferFrame && !bestIsFrame && area > 0) ||
                (preferFrame == bestIsFrame && area > bestArea)
            ) {
                best = sibling
                bestArea = area
            }
        }
        return best
    }

    /**
     * MSC (`com.meituan.msc.modules.page.g0`) inflates `R.layout.msc_page` where `tab.c` lives
     * inside `R.id.bottom_layout`, and `R.id.web_layout` is nested inside an anonymous
     * `<FrameLayout android:layout_above="@+id/bottom_layout">` sibling of `R.id.bottom_layout`
     * under `g0` (`RelativeLayout`). Walk up from `web_layout` to the direct child of `g0` so
     * `MeituanContentExtensionController` sees and clears `RelativeLayout.ABOVE`.
     */
    private fun resolveMscContentHost(bar: View): View? {
        val bottomLayout = bar.parent as? ViewGroup
        val pageContainer = bottomLayout?.parent as? ViewGroup
        if (pageContainer != null) {
            findByIdName(pageContainer, "web_layout")
                ?.takeIf { it !== bar && it !== bottomLayout }
                ?.let { webLayout ->
                    var directChild: View = webLayout
                    while (directChild.parent is View && directChild.parent !== pageContainer) {
                        directChild = directChild.parent as View
                    }
                    if (directChild !== bottomLayout) return directChild
                }
            findLargestSibling(bottomLayout)?.let { return it }
        }
        return findByIdName(bar.rootView ?: return null, "web_layout")
    }

    private fun findLargestSibling(bar: View): View? {
        val parent = bar.parent as? ViewGroup ?: return null
        var best: View? = null
        var bestArea = 0L
        repeat(parent.childCount) { index ->
            val sibling = parent.getChildAt(index)
            if (sibling === bar || sibling.visibility != View.VISIBLE) return@repeat
            val area = sibling.width.toLong() * sibling.height.toLong()
            if (area > bestArea) {
                best = sibling
                bestArea = area
            }
        }
        return best
    }

    private fun findHorizontalTabRow(root: ViewGroup): ViewGroup? {
        var best: ViewGroup? = null
        fun scan(group: ViewGroup) {
            if (group is LinearLayout && group.orientation == LinearLayout.HORIZONTAL) {
                val children = visibleSizedChildren(group)
                if (children.size in 2..6 &&
                    children.count { it.isClickable || it.hasVisibleClickableDescendant() } >= 2
                ) {
                    best = group
                    return
                }
            }
            repeat(group.childCount) { index ->
                val child = group.getChildAt(index)
                if (child is ViewGroup && child.visibility == View.VISIBLE) {
                    scan(child)
                    if (best != null) return
                }
            }
        }
        scan(root)
        return best
    }

    private fun findByIdName(root: View, entryName: String): View? {
        val pkg = root.context?.packageName?.takeIf { it.isNotEmpty() }
            ?: MeituanNavigationPolicy.PACKAGE_NAME
        val id = resourceIdCache.getOrPut("$pkg:$entryName") {
            root.resources.getIdentifier(entryName, "id", pkg)
        }
        return if (id != 0 && id != View.NO_ID) root.findViewById(id) else null
    }

    private fun isBottomAnchoredView(view: View, root: View?): Boolean {
        val decor = root ?: return false
        if (decor.width <= 0 || decor.height <= 0 || view.width <= 0 || view.height <= 0) {
            return false
        }
        val viewLoc = IntArray(2)
        val rootLoc = IntArray(2)
        view.getLocationOnScreen(viewLoc)
        decor.getLocationOnScreen(rootLoc)
        val relTop = viewLoc[1] - rootLoc[1]
        val relBottom = relTop + view.height
        return MeituanNavigationPolicy.isBottomAnchoredBar(
            top = relTop,
            bottom = relBottom,
            width = view.width,
            rootWidth = decor.width,
            rootHeight = decor.height,
            density = view.resources.displayMetrics.density,
        )
    }

    private fun isVisibleSelected(view: View): Boolean {
        if (view.visibility != View.VISIBLE) return false
        if (view.isSelected) return true
        if (view is ViewGroup) {
            repeat(view.childCount) { index ->
                if (isVisibleSelected(view.getChildAt(index))) return true
            }
        }
        return false
    }

    internal fun isVisibleWithinSubtree(root: View, descendant: View): Boolean {
        var current: View? = descendant
        while (current != null) {
            if (current.visibility != View.VISIBLE) return false
            if (current === root) return true
            current = current.parent as? View
        }
        return false
    }

    private fun View.collectImageViews(): List<ImageView> {
        val result = ArrayList<ImageView>(4)
        fun scan(view: View) {
            if (view is ImageView) {
                result += view
            } else if (view is ViewGroup) {
                repeat(view.childCount) { index -> scan(view.getChildAt(index)) }
            }
        }
        scan(this)
        return result
    }

    private fun visibleSizedChildren(group: ViewGroup): List<View> = buildList {
        repeat(group.childCount) { index ->
            val child = group.getChildAt(index)
            if (child.visibility == View.VISIBLE && child.width > 0 && child.height > 0) {
                add(child)
            }
        }
    }

    private fun View.hasVisibleClickableDescendant(): Boolean {
        if (visibility != View.VISIBLE) return false
        if (isClickable) return true
        if (this !is ViewGroup) return false
        repeat(childCount) { index ->
            if (getChildAt(index).hasVisibleClickableDescendant()) return true
        }
        return false
    }

    private fun findFirstVisibleClickableDescendant(view: View): View? {
        if (view.visibility != View.VISIBLE) return null
        if (view.isClickable) return view
        if (view is ViewGroup) {
            repeat(view.childCount) { index ->
                findFirstVisibleClickableDescendant(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun View.firstVisibleTextView(): TextView? {
        if (visibility != View.VISIBLE) return null
        if (this is TextView && !text.isNullOrBlank()) return this
        if (this is ViewGroup) {
            repeat(childCount) { index ->
                getChildAt(index).firstVisibleTextView()?.let { return it }
            }
        }
        return null
    }

    private fun View.firstVisibleText(): String? =
        firstVisibleTextView()?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    private fun View.firstVisibleContentDescription(): String? {
        if (visibility != View.VISIBLE) return null
        contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        if (this is ViewGroup) {
            repeat(childCount) { index ->
                getChildAt(index).firstVisibleContentDescription()?.let { return it }
            }
        }
        return null
    }

    private fun View.findFirstDescendant(predicate: (View) -> Boolean): View? {
        if (predicate(this)) return this
        if (this is ViewGroup) {
            repeat(childCount) { index ->
                getChildAt(index).findFirstDescendant(predicate)?.let { return it }
            }
        }
        return null
    }

    private fun View.matchesClassHierarchyName(targetName: String): Boolean =
        generateSequence<Class<*>>(javaClass) { it.superclass }.any { it.name == targetName }

    private fun View.screenCenterX(): Int {
        val location = IntArray(2)
        getLocationOnScreen(location)
        return location[0] + width / 2
    }

    private fun invokeCachedNoArg(target: Any, methodName: String): Any? {
        val key = "${target.javaClass.name}#$methodName"
        val method = noArgMethodCache.getOrPut(key) {
            var current: Class<*>? = target.javaClass
            var resolved: Method? = null
            while (current != null && resolved == null) {
                resolved = runCatching {
                    current.getDeclaredMethod(methodName).apply { isAccessible = true }
                }.getOrNull()
                current = current.superclass
            }
            MethodLookup(resolved)
        }.method ?: return null
        return runCatching { method.invoke(target) }.getOrNull()
    }

    private fun readCachedField(target: Any, fieldName: String): Any? {
        val key = "${target.javaClass.name}.$fieldName"
        val field = fieldCache.getOrPut(key) {
            var current: Class<*>? = target.javaClass
            var resolved: Field? = null
            while (current != null && resolved == null) {
                resolved = runCatching {
                    current.getDeclaredField(fieldName).apply { isAccessible = true }
                }.getOrNull()
                current = current.superclass
            }
            FieldLookup(resolved)
        }.field ?: return null
        return runCatching { field.get(target) }.getOrNull()
    }

    private fun View.findHostActivity(): Activity? {
        context.findHostActivity()?.let { return it }
        val root = rootView
        root?.context.findHostActivity()?.let { return it }
        if (root != null) {
            synchronized(decorToActivity) {
                decorToActivity[root]?.get()?.let { return it }
            }
        }
        return null
    }

    private tailrec fun android.content.Context?.findHostActivity(): Activity? = when (this) {
        is Activity -> this
        is android.content.ContextWrapper -> baseContext.findHostActivity()
        else -> null
    }

    private fun meituanIconVector(category: MeituanIconCategory): ImageVector = when (category) {
        MeituanIconCategory.HOME -> MiuixIcons.Home
        MeituanIconCategory.VIDEO -> MiuixIcons.AppRecording
        MeituanIconCategory.ASSISTANT -> MiuixIcons.Messages
        MeituanIconCategory.CART_OR_ORDER -> MiuixIcons.Carrier
        MeituanIconCategory.DISCOVER_OR_COUPON -> MiuixIcons.All
        MeituanIconCategory.FAVORITE_OR_SEARCH -> MiuixIcons.SearchDevice
        MeituanIconCategory.SCHEDULE_OR_DELIVERY -> MiuixIcons.Stopwatch
        MeituanIconCategory.MINE -> MiuixIcons.ContactsCircle
    }
}

/**
 * Extends page content behind the floating glass dock and restores the host's exact original
 * LayoutParams / RN bounds whenever replacement pauses or disables:
 * - FrameLayout / RelativeLayout sibling with bottom margin or ABOVE rule (Home, Takeout, Drug,
 *   MSC): clears reservation; for Takeout also suppresses `TakeoutActivity.A6()` margin rewrites.
 * - ConstraintLayout sibling with `bottomToTop` anchored to the bar (Shangou `v72.xml`): clears
 *   `bottomToTop` and anchors `bottomToBottom = PARENT_ID` via cached cross-ClassLoader reflection.
 * - Vertical LinearLayout stacking content above the bar (Tuangou): pulls the suppressed bar up
 *   via negative topMargin so weighted content reaches the screen bottom while staying clickable.
 * - React Native / MRN Yoga containers (Hotel/Travel 收藏/行程, Food MRN): extends full-width
 *   tab containers whose bottom stops at `bar.top` down to `bar.bottom` and guards Yoga relayouts.
 */
internal class MeituanContentExtensionController {
    private data class ConstraintLayoutFields(
        val bottomToTop: Field?,
        val bottomToBottom: Field?,
    )

    private data class RnExtendedEntry(
        var originalBottom: Int,
        val listener: View.OnLayoutChangeListener,
    )

    private val decorLocation = IntArray(2)
    private val barLocation = IntArray(2)
    private val viewLocation = IntArray(2)
    private var page: MeituanPageKind = MeituanPageKind.HOME
    private var barRef: WeakReference<View>? = null
    private var contentRef: WeakReference<View>? = null
    private val liftedOverlays = IdentityHashMap<View, Int>()
    private val extendedRnViews = IdentityHashMap<View, RnExtendedEntry>()
    private var originalContentBottomMargin: Int? = null
    private var originalContentAboveRule: Int? = null
    private var originalConstraintBottomToTop: Int? = null
    private var originalConstraintBottomToBottom: Int? = null
    private var savedConstraintFields: ConstraintLayoutFields? = null
    private var originalBarTopMargin: Int? = null
    private var takeoutOverlayFoundInWmRoot = false
    private var lastRnSelectedIndex: Int? = null
    private var rnScanRetriesRemaining = 0
    private var adjustingRnLayout = false
    private var applied = false
    val isApplied: Boolean get() = applied
    val isBound: Boolean get() = barRef?.get() != null && contentRef?.get() != null
    var dockClearancePx: Int = 0
    var reserveContentBottomClearance: Boolean = false

    fun computeClearancePx(decor: View, screenBounds: ViewBackdropBounds): Int {
        decor.getLocationOnScreen(decorLocation)
        val decorBottom = decorLocation[1] + decor.height
        val gapPx = (4f * decor.resources.displayMetrics.density).roundToInt()
        val maxClearance = (decor.height / 3).coerceAtLeast(0)
        return (decorBottom - screenBounds.top + gapPx).coerceIn(0, maxClearance)
    }

    fun bind(page: MeituanPageKind, bar: View, content: View) {
        if (this.page == page && barRef?.get() === bar && contentRef?.get() === content) return
        if (applied) restore()
        this.page = page
        barRef = WeakReference(bar)
        contentRef = WeakReference(content)
        liftedOverlays.clear()
        extendedRnViews.clear()
        originalContentBottomMargin = null
        originalContentAboveRule = null
        originalConstraintBottomToTop = null
        originalConstraintBottomToBottom = null
        savedConstraintFields = null
        originalBarTopMargin = null
        takeoutOverlayFoundInWmRoot = false
        lastRnSelectedIndex = null
        rnScanRetriesRemaining = if (page == MeituanPageKind.HOTEL_TRAVEL ||
            page == MeituanPageKind.MRN_CHANNEL
        ) {
            15
        } else {
            0
        }
    }

    fun recordTakeoutNativeRequest(requestedBaseMargin: Int, currentBottomMargin: Int) {
        val candidate = maxOf(requestedBaseMargin, currentBottomMargin)
        if (candidate > 0) {
            val existing = originalContentBottomMargin
            if (existing == null || candidate > existing) {
                originalContentBottomMargin = candidate
            }
        }
    }

    fun needsTakeoutOverlaySync(): Boolean =
        applied && page == MeituanPageKind.TAKEOUT && !takeoutOverlayFoundInWmRoot

    fun onRnTabClicked() {
        if (!applied) return
        if (page != MeituanPageKind.HOTEL_TRAVEL && page != MeituanPageKind.MRN_CHANNEL) return
        rnScanRetriesRemaining = 18
        val bar = barRef?.get() ?: return
        bar.post { if (applied) apply() }
        bar.postDelayed({ if (applied) apply() }, 250L)
        bar.postDelayed({ if (applied) apply() }, 700L)
        bar.postDelayed({ if (applied) apply() }, 1400L)
    }

    fun onRnSelectedTabChanged(selectedIndex: Int?) {
        if (!applied) return
        if (page != MeituanPageKind.HOTEL_TRAVEL && page != MeituanPageKind.MRN_CHANNEL) return
        if (selectedIndex != lastRnSelectedIndex) {
            lastRnSelectedIndex = selectedIndex
            rnScanRetriesRemaining = 15
            apply()
            barRef?.get()?.postDelayed({ if (applied) apply() }, 250L)
            barRef?.get()?.postDelayed({ if (applied) apply() }, 700L)
        } else if (rnScanRetriesRemaining > 0) {
            rnScanRetriesRemaining--
            apply()
        }
    }

    fun apply() {
        val bar = barRef?.get()?.takeIf { it.isAttachedToWindow && it.height > 0 } ?: return
        val content = contentRef?.get()?.takeIf { it.isAttachedToWindow } ?: return

        if (page == MeituanPageKind.HOTEL_TRAVEL || page == MeituanPageKind.MRN_CHANNEL) {
            applied = true
            applyRnContentExtension(bar)
            return
        }

        // For MSC, `bar` (`tab.c`) lives inside `R.id.bottom_layout` while `content` (the outer
        // anonymous FrameLayout wrapping `web_layout`) is a sibling of `R.id.bottom_layout`.
        // Anchor layout operations on whichever shares `content.parent`.
        val layoutAnchor: View = if (content.parent === bar.parent) {
            bar
        } else {
            (bar.parent as? View)?.takeIf { it.parent === content.parent } ?: bar
        }
        val parent = layoutAnchor.parent as? ViewGroup
        val preserveBottomClearance =
            (page == MeituanPageKind.HOME || page == MeituanPageKind.MSC) &&
                reserveContentBottomClearance

        if (parent is LinearLayout && parent.orientation == LinearLayout.VERTICAL &&
            content.parent === parent
        ) {
            val anchorParams = layoutAnchor.layoutParams as? ViewGroup.MarginLayoutParams
            if (anchorParams != null) {
                if (originalBarTopMargin == null) originalBarTopMargin = anchorParams.topMargin
                val anchorHeight = layoutAnchor.height.takeIf { it > 0 } ?: bar.height
                val desiredTopMargin = if (preserveBottomClearance && dockClearancePx > 0) {
                    (dockClearancePx - anchorHeight).coerceAtLeast(-anchorHeight)
                } else {
                    -anchorHeight
                }
                if (anchorParams.topMargin != desiredTopMargin) {
                    anchorParams.topMargin = desiredTopMargin
                    layoutAnchor.layoutParams = anchorParams
                }
                applied = true
            }
            return
        }

        val contentParams = content.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        applied = true
        if (page == MeituanPageKind.TAKEOUT) {
            MeituanFloatingNavigation.registerActiveTakeoutContent(content, this)
        }

        var changed = false
        if (contentParams is RelativeLayout.LayoutParams) {
            val aboveTarget = contentParams.getRule(RelativeLayout.ABOVE)
            if (aboveTarget != 0 && (aboveTarget == bar.id || aboveTarget == layoutAnchor.id)) {
                if (originalContentAboveRule == null) originalContentAboveRule = aboveTarget
                contentParams.removeRule(RelativeLayout.ABOVE)
                changed = true
            }
        }
        val constraintFields = resolveConstraintFields(
            parent = parent,
            contentParams = contentParams,
            anchorParams = layoutAnchor.layoutParams,
            barId = bar.id,
            anchorId = layoutAnchor.id,
        )
        if (constraintFields != null &&
            constraintFields.bottomToTop != null &&
            constraintFields.bottomToBottom != null
        ) {
            val currentBottomToTop = runCatching { constraintFields.bottomToTop.getInt(contentParams) }
                .getOrDefault(CONSTRAINT_UNSET)
            val currentBottomToBottom = runCatching { constraintFields.bottomToBottom.getInt(contentParams) }
                .getOrDefault(CONSTRAINT_UNSET)
            if (currentBottomToTop != CONSTRAINT_UNSET &&
                (currentBottomToTop == bar.id || currentBottomToTop == layoutAnchor.id)
            ) {
                if (originalConstraintBottomToTop == null) {
                    originalConstraintBottomToTop = currentBottomToTop
                    originalConstraintBottomToBottom = currentBottomToBottom
                    savedConstraintFields = constraintFields
                }
                runCatching {
                    constraintFields.bottomToTop.setInt(contentParams, CONSTRAINT_UNSET)
                    constraintFields.bottomToBottom.setInt(contentParams, CONSTRAINT_PARENT_ID)
                }
                changed = true
            }
        }
        if (originalContentBottomMargin == null) {
            originalContentBottomMargin = contentParams.bottomMargin
        }
        val desiredBottomMargin = if (preserveBottomClearance) {
            dockClearancePx.takeIf { it > 0 } ?: (originalContentBottomMargin ?: 0)
        } else {
            0
        }
        if (contentParams.bottomMargin != desiredBottomMargin) {
            contentParams.bottomMargin = desiredBottomMargin
            changed = true
        }
        if (changed) {
            if (page == MeituanPageKind.TAKEOUT) {
                MeituanFloatingNavigation.applyTakeoutLayoutParamsBypass(content, contentParams)
            } else {
                content.layoutParams = contentParams
            }
        }
        if (page == MeituanPageKind.TAKEOUT) {
            applyTakeoutOverlayLifts(content, bar)
        } else if (page == MeituanPageKind.SHANGOU) {
            applyShangouOverlayLifts(content, bar)
        }
    }

    fun restore() {
        if (!applied) return
        applied = false
        val bar = barRef?.get()
        val content = contentRef?.get()
        if (content != null && page == MeituanPageKind.TAKEOUT) {
            MeituanFloatingNavigation.unregisterActiveTakeoutContent(content, this)
        }
        restoreRnContentExtension()
        val layoutAnchor: View? = if (bar != null && content != null && content.parent !== bar.parent) {
            (bar.parent as? View)?.takeIf { it.parent === content.parent } ?: bar
        } else {
            bar
        }
        val origBarTop = originalBarTopMargin
        if (layoutAnchor != null && origBarTop != null) {
            val anchorParams = layoutAnchor.layoutParams as? ViewGroup.MarginLayoutParams
            if (anchorParams != null && anchorParams.topMargin != origBarTop) {
                anchorParams.topMargin = origBarTop
                layoutAnchor.layoutParams = anchorParams
            }
        }
        liftedOverlays.forEach { (overlay, origFloatBottom) ->
            val floatParams = overlay.layoutParams as? ViewGroup.MarginLayoutParams
            if (floatParams != null && floatParams.bottomMargin != origFloatBottom) {
                floatParams.bottomMargin = origFloatBottom
                overlay.layoutParams = floatParams
            }
        }
        if (content != null) {
            val contentParams = content.layoutParams as? ViewGroup.MarginLayoutParams
            if (contentParams != null) {
                var changed = false
                val origAbove = originalContentAboveRule
                if (contentParams is RelativeLayout.LayoutParams && origAbove != null &&
                    contentParams.getRule(RelativeLayout.ABOVE) != origAbove
                ) {
                    contentParams.addRule(RelativeLayout.ABOVE, origAbove)
                    changed = true
                }
                val origConstraintTop = originalConstraintBottomToTop
                val origConstraintBottom = originalConstraintBottomToBottom
                val fields = savedConstraintFields
                if (origConstraintTop != null && origConstraintBottom != null && fields != null) {
                    if (fields.bottomToTop != null && fields.bottomToBottom != null) {
                        runCatching {
                            fields.bottomToTop.setInt(contentParams, origConstraintTop)
                            fields.bottomToBottom.setInt(contentParams, origConstraintBottom)
                        }
                        changed = true
                    }
                }
                val origBottom = originalContentBottomMargin
                if (origBottom != null && contentParams.bottomMargin != origBottom) {
                    contentParams.bottomMargin = origBottom
                    changed = true
                }
                if (changed) {
                    if (page == MeituanPageKind.TAKEOUT) {
                        MeituanFloatingNavigation.applyTakeoutLayoutParamsBypass(content, contentParams)
                    } else {
                        content.layoutParams = contentParams
                    }
                }
            }
        }
        liftedOverlays.clear()
        originalContentBottomMargin = null
        originalContentAboveRule = null
        originalConstraintBottomToTop = null
        originalConstraintBottomToBottom = null
        savedConstraintFields = null
        originalBarTopMargin = null
        takeoutOverlayFoundInWmRoot = false
        lastRnSelectedIndex = null
    }

    private fun applyTakeoutOverlayLifts(content: View, bar: View) {
        val liftTarget = dockClearancePx.takeIf { it > 0 } ?: bar.height
        resolveTakeoutFloatingOverlays(content, bar).forEach { overlay ->
            val floatParams = overlay.layoutParams as? ViewGroup.MarginLayoutParams ?: return@forEach
            val original = liftedOverlays.getOrPut(overlay) { floatParams.bottomMargin }
            val desired = if (overlay.parent === bar.parent) {
                val aboveBar = floatParams is RelativeLayout.LayoutParams &&
                    floatParams.getRule(RelativeLayout.ABOVE) == bar.id
                if (aboveBar) {
                    // Already anchored above `#bottom_view` (`bar.height`): only add the excess
                    // needed to clear the floating capsule without double-lifting.
                    maxOf(original, (liftTarget - bar.height).coerceAtLeast(0))
                } else {
                    maxOf(original, liftTarget)
                }
            } else {
                // Bottom overlay child inside `WmHomeRooView`, wrapping `#btn_global_cart` and
                // `#layout_bottom_banner_mach` / `FuTiaoMatrixView` (e.g. "去使用"): sits at screen
                // bottom once the content container margin is 0, so lift by dockClearancePx.
                original + liftTarget
            }
            if (floatParams.bottomMargin != desired) {
                floatParams.bottomMargin = desired
                overlay.layoutParams = floatParams
            }
        }
    }

    private fun applyShangouOverlayLifts(content: View, bar: View) {
        val parent = content.parent as? ViewGroup ?: return
        val pkg = content.context?.packageName ?: MeituanNavigationPolicy.PACKAGE_NAME
        val floatLayerId = resolveId(parent, pkg, "floatlayerContainer") ?: return
        val floatLayer = parent.findViewById<View>(floatLayerId) ?: return
        val floatParams = floatLayer.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val liftTarget = dockClearancePx.takeIf { it > 0 } ?: bar.height
        val original = liftedOverlays.getOrPut(floatLayer) { floatParams.bottomMargin }
        // `floatlayerContainer` keeps `bottomToTop = rv_tab_ll_container`, so lift only the excess.
        val desired = maxOf(original, (liftTarget - bar.height).coerceAtLeast(0))
        if (floatParams.bottomMargin != desired) {
            floatParams.bottomMargin = desired
            floatLayer.layoutParams = floatParams
        }
    }

    private fun applyRnContentExtension(bar: View) {
        val barParent = bar.parent as? ViewGroup ?: return
        if (barParent.height <= 0 || bar.height <= 0 || bar.width <= 0) return
        bar.getLocationOnScreen(barLocation)
        val barTop = barLocation[1]
        val barBottom = barTop + bar.height
        val minWidth = (bar.width * 0.88f).toInt()
        val minHeight = (barParent.height * 0.40f).toInt()
        val edgeTolerancePx = (6f * bar.resources.displayMetrics.density).roundToInt().coerceAtLeast(14)

        // Descend strictly along full-width, tall container spines so deeply nested MRN / Shield
        // sub-tab lists (e.g. Meishi `mrnx_page_view_*` -> `MRNRootView` -> `RVContentView` ->
        // `pagecontainer_recyclerview` at depth 16..24) extend cleanly without scanning card trees.
        fun scan(group: ViewGroup, depth: Int) {
            if (depth > 28) return
            repeat(group.childCount) { index ->
                val child = group.getChildAt(index)
                if (child === bar || child.visibility != View.VISIBLE ||
                    child.width < minWidth || child.height < minHeight
                ) {
                    return@repeat
                }
                child.getLocationOnScreen(viewLocation)
                val childBottom = viewLocation[1] + child.height
                if (abs(childBottom - barTop) <= edgeTolerancePx && childBottom < barBottom) {
                    val extra = barBottom - childBottom
                    extendRnView(child, child.bottom + extra)
                }
                if (child is ViewGroup) {
                    scan(child, depth + 1)
                }
            }
        }
        scan(barParent, 0)
    }

    private fun extendRnView(view: View, targetBottom: Int) {
        val targetHeight = targetBottom - view.top
        if (targetHeight <= view.height) return
        val existing = extendedRnViews[view]
        if (existing == null) {
            val origBottom = view.bottom
            val listener = View.OnLayoutChangeListener { v, _, top, _, bottom, _, _, _, _ ->
                if (!applied || adjustingRnLayout) return@OnLayoutChangeListener
                val currentBar = barRef?.get()?.takeIf { it.isAttachedToWindow && it.height > 0 }
                    ?: return@OnLayoutChangeListener
                currentBar.getLocationOnScreen(barLocation)
                val barTop = barLocation[1]
                val barBottom = barTop + currentBar.height
                v.getLocationOnScreen(viewLocation)
                val vBottom = viewLocation[1] + (bottom - top)
                val tolerance = (6f * v.resources.displayMetrics.density).roundToInt().coerceAtLeast(14)
                if (abs(vBottom - barTop) <= tolerance && vBottom < barBottom) {
                    extendedRnViews[v]?.originalBottom = bottom
                    relayoutRnView(v, bottom + (barBottom - vBottom))
                }
            }
            extendedRnViews[view] = RnExtendedEntry(origBottom, listener)
            view.addOnLayoutChangeListener(listener)
        }
        relayoutRnView(view, targetBottom)
    }

    private fun relayoutRnView(view: View, newBottom: Int) {
        val newHeight = (newBottom - view.top).coerceAtLeast(0)
        if (view.bottom == newBottom && view.height == newHeight) return
        adjustingRnLayout = true
        try {
            val widthSpec = View.MeasureSpec.makeMeasureSpec(view.width, View.MeasureSpec.EXACTLY)
            val heightSpec = View.MeasureSpec.makeMeasureSpec(newHeight, View.MeasureSpec.EXACTLY)
            view.measure(widthSpec, heightSpec)
            view.layout(view.left, view.top, view.right, newBottom)
        } finally {
            adjustingRnLayout = false
        }
    }

    private fun restoreRnContentExtension() {
        if (extendedRnViews.isEmpty()) return
        extendedRnViews.forEach { (view, entry) ->
            view.removeOnLayoutChangeListener(entry.listener)
            if (view.isAttachedToWindow && view.bottom != entry.originalBottom) {
                relayoutRnView(view, entry.originalBottom)
            }
        }
        extendedRnViews.clear()
    }

    /**
     * Resolves Takeout's bottom-anchored floating widget layers strictly via unobfuscated class
     * names, unobfuscated IDs, and layout gravity (zero AndResGuard-obfuscated resource names):
     * 1. Inside `WmHomeRooView`: bottom-gravity FrameLayout child hosting `#btn_global_cart`,
     *    `#layout_bottom_banner_mach`, `#wm_page_home_remind_layer`, `FuTiaoMatrixView`, etc.
     * 2. Direct siblings of `#bottom_view` under `#rootView` (`TakeoutActivity.o0` anchored
     *    `ABOVE` `#bottom_view`, plus inflated bottom toast/banner containers).
     */
    private fun resolveTakeoutFloatingOverlays(content: View, bar: View): List<View> = buildList {
        val group = content as? ViewGroup
        val pkg = content.context?.packageName ?: MeituanNavigationPolicy.PACKAGE_NAME
        if (group != null) {
            val wmRoot = findDescendantByClassSuffix(group, "WmHomeRooView") as? ViewGroup
                ?: (0 until group.childCount).map(group::getChildAt).filterIsInstance<ViewGroup>()
                    .firstOrNull { it.height >= (group.height * 0.8f).toInt() }
                ?: group
            val pullRefreshId = resolveId(wmRoot, pkg, "pull_to_refresh_view")
            val homeInfoId = resolveId(wmRoot, pkg, "home_layout_info")
            val unobfuscatedAnchors = arrayOf(
                "btn_global_cart",
                "layout_bottom_banner_mach",
                "wm_page_home_remind_layer",
                "to_top_img_poiList",
            )
            for (name in unobfuscatedAnchors) {
                val id = resolveId(wmRoot, pkg, name) ?: continue
                var cur = wmRoot.findViewById<View>(id)
                while (cur != null && cur.parent !== wmRoot) {
                    cur = cur.parent as? View
                }
                if (cur != null &&
                    cur.id != pullRefreshId &&
                    cur.id != homeInfoId &&
                    isBottomOverlayChild(cur, wmRoot) &&
                    none { it === cur }
                ) {
                    takeoutOverlayFoundInWmRoot = true
                    add(cur)
                }
            }
            // Also detect any direct bottom-gravity overlay wrapper inside `WmHomeRooView`
            // (e.g. containing `FuTiaoMatrixView` or dynamically added bottom coupon bars).
            val halfRootHeight = (wmRoot.height / 2).coerceAtLeast(1)
            repeat(wmRoot.childCount) { index ->
                val child = wmRoot.getChildAt(index)
                if (child.javaClass.name == "android.view.ViewStub" ||
                    child.id == pullRefreshId ||
                    child.id == homeInfoId ||
                    any { it === child }
                ) {
                    return@repeat
                }
                val flp = child.layoutParams as? FrameLayout.LayoutParams ?: return@repeat
                val isBottomGravity =
                    (flp.gravity and Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM
                if (isBottomGravity && (
                        (child.height in 1..halfRootHeight) ||
                            findDescendantByClassSuffix(child, "FuTiaoMatrixView") != null
                        )
                ) {
                    takeoutOverlayFoundInWmRoot = true
                    add(child)
                }
            }
        }
        val barParent = bar.parent as? ViewGroup
        if (barParent != null) {
            val maskId = resolveId(barParent, pkg, "mask")
            val webContainerId = resolveId(barParent, pkg, "web_view_container")
            val navBarMarginId = resolveId(barParent, pkg, "navigation_bar_margin_layout_container")
            val halfParentHeight = (barParent.height / 2).coerceAtLeast(1)
            repeat(barParent.childCount) { index ->
                val child = barParent.getChildAt(index)
                if (child === bar || child === content ||
                    child !is ViewGroup ||
                    child.javaClass.name == "android.view.ViewStub" ||
                    (child.id != View.NO_ID && (
                        child.id == maskId ||
                            child.id == webContainerId ||
                            child.id == navBarMarginId
                        )) ||
                    any { it === child }
                ) {
                    return@repeat
                }
                val lp = child.layoutParams
                val aboveBar = lp is RelativeLayout.LayoutParams &&
                    lp.getRule(RelativeLayout.ABOVE) == bar.id
                val bottomOverlay = lp is RelativeLayout.LayoutParams &&
                    lp.getRule(RelativeLayout.ALIGN_PARENT_BOTTOM) != 0 &&
                    child.height in 1..halfParentHeight
                if (aboveBar || bottomOverlay) {
                    add(child)
                }
            }
        }
    }

    private fun findDescendantByClassSuffix(root: View, suffix: String): View? {
        if (root.javaClass.name.endsWith(suffix)) return root
        if (root is ViewGroup) {
            repeat(root.childCount) { index ->
                findDescendantByClassSuffix(root.getChildAt(index), suffix)?.let { return it }
            }
        }
        return null
    }

    private fun isBottomOverlayChild(child: View, wmRoot: ViewGroup): Boolean {
        val flp = child.layoutParams as? FrameLayout.LayoutParams
        if (flp != null && (flp.gravity and Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) {
            return true
        }
        val maxHeight = ((wmRoot.height * 2) / 3).coerceAtLeast(1)
        return child.height <= maxHeight
    }

    private fun resolveId(view: View, pkg: String, entryName: String): Int? {
        val id = view.resources.getIdentifier(entryName, "id", pkg)
        return id.takeIf { it != 0 && it != View.NO_ID }
    }

    private companion object {
        const val CONSTRAINT_UNSET = -1
        const val CONSTRAINT_PARENT_ID = 0
        private val constraintFieldCache = ConcurrentHashMap<Class<*>, ConstraintLayoutFields>()

        fun resolveConstraintFields(
            parent: ViewGroup?,
            contentParams: ViewGroup.LayoutParams,
            anchorParams: ViewGroup.LayoutParams?,
            barId: Int,
            anchorId: Int,
        ): ConstraintLayoutFields? {
            val paramsClass = contentParams.javaClass
            constraintFieldCache[paramsClass]?.let { return it }
            val isConstraintParent = parent != null &&
                generateSequence<Class<*>>(parent.javaClass) { it.superclass }
                    .any { it.name.endsWith("ConstraintLayout") }
            val isConstraintParams = generateSequence<Class<*>>(paramsClass) { it.superclass }
                .any { it.name.endsWith("ConstraintLayout\$LayoutParams") }
            if (!isConstraintParent && !isConstraintParams) return null

            val directTop = findIntField(paramsClass, "bottomToTop")
            val directBottom = findIntField(paramsClass, "bottomToBottom")
            if (directTop != null && directBottom != null) {
                return ConstraintLayoutFields(directTop, directBottom).also {
                    constraintFieldCache[paramsClass] = it
                }
            }

            // Obfuscated ConstraintLayout$LayoutParams (e.g., Meituan's `ConstraintLayout$a`
            // where `bottomToTop`/`bottomToBottom` are renamed to short fields `j`/`k`):
            // identify `bottomToTop` by the unique declared int field holding `barId`/`anchorId`,
            // and `bottomToBottom` by the field that is UNSET (-1) on content and PARENT_ID (0)
            // on the bottom-anchored bar (preferring the adjacent field name when multiple match).
            val intFields = collectDeclaredIntFields(paramsClass)
            val bottomToTop = intFields.firstOrNull { field ->
                val value = runCatching { field.getInt(contentParams) }.getOrDefault(CONSTRAINT_UNSET)
                value != CONSTRAINT_UNSET && value != 0 && (value == barId || value == anchorId)
            } ?: return null

            val candidates = if (anchorParams != null && paramsClass.isInstance(anchorParams)) {
                intFields.filter { field ->
                    field !== bottomToTop &&
                        runCatching { field.getInt(contentParams) }.getOrDefault(0) == CONSTRAINT_UNSET &&
                        runCatching { field.getInt(anchorParams) }.getOrDefault(CONSTRAINT_UNSET) == CONSTRAINT_PARENT_ID
                }
            } else {
                emptyList()
            }
            val nextAlphaName = bottomToTop.name.takeIf { it.length == 1 }?.let { (it[0] + 1).toString() }
            val bottomToBottom = when {
                candidates.size == 1 -> candidates.first()
                candidates.isNotEmpty() && nextAlphaName != null ->
                    candidates.firstOrNull { it.name == nextAlphaName } ?: candidates.first()
                nextAlphaName != null ->
                    intFields.firstOrNull { field ->
                        field.name == nextAlphaName &&
                            runCatching { field.getInt(contentParams) }.getOrDefault(0) == CONSTRAINT_UNSET
                    }
                else -> null
            } ?: return null

            return ConstraintLayoutFields(bottomToTop, bottomToBottom).also {
                constraintFieldCache[paramsClass] = it
            }
        }

        private fun collectDeclaredIntFields(type: Class<*>): List<Field> = buildList {
            var current: Class<*>? = type
            while (current != null && current != ViewGroup.MarginLayoutParams::class.java &&
                current != ViewGroup.LayoutParams::class.java
            ) {
                for (field in current.declaredFields) {
                    if (field.type == Int::class.javaPrimitiveType &&
                        !java.lang.reflect.Modifier.isStatic(field.modifiers)
                    ) {
                        runCatching { field.isAccessible = true }
                        add(field)
                    }
                }
                current = current.superclass
            }
        }

        private fun findIntField(type: Class<*>, name: String): Field? {
            var current: Class<*>? = type
            while (current != null) {
                val found = runCatching {
                    current.getDeclaredField(name).apply { isAccessible = true }
                }.getOrNull()
                if (found != null) return found
                current = current.superclass
            }
            return null
        }
    }
}
