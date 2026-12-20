package com.aritxonly.myhypermodifier

import android.app.Activity
import android.content.res.Resources
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.All
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Messages
import java.lang.reflect.Method
import java.util.WeakHashMap

/** Xiaohongshu 9.59.3: TabBarView owns four TabViews plus the centre publish entry. */
internal object XhsFloatingNavigation {
    internal const val TAB_BAR_CLASS = "com.xingin.xhs.homepage.tabbar.TabBarView"
    internal const val TAB_VIEW_CLASS = "com.xingin.xhs.homepage.tabbar.TabView"
    private const val PAGER_CLASS = "com.xingin.redview.viewpage.ExploreScrollableViewPager"
    private val LABELS = listOf("首页", "市集", "发布", "消息", "我")
    private val activities = WeakHashMap<Activity, Boolean>()
    // Class metadata only: no Activity/View/Context retained by reflection caches.
    private val accessors = HashMap<Class<*>, TabBarAccess>()
    private val delegate = NativeViewBottomBarNavigation(
        NativeViewBottomBarTarget(
            logName = "Xiaohongshu",
            testedVersion = "9.59.3",
            bottomEdgeMask = false,
            showNavigationShadowInLight = true,
            bottomBarClassNames = setOf(TAB_BAR_CLASS),
            resolveBottomBar = ::findXhsBottomBar,
            tabClassNames = setOf(TAB_VIEW_CLASS),
            resolveContentHost = ::findXhsContentHost,
            removeContentHostBottomMargin = true,
            fallbackLabels = LABELS,
            enabled = {
                ModuleSettings.moduleHooksEnabled &&
                    ModuleSettings.xhsFloatingNavigationEnabled
            },
            useMiuixIcons = { true },
            useMonochromeIcons = { true },
            showBadges = { true },
            fallbackIcon = { label, _ -> xhsFallbackIcon(label) },
            resolveTabViews = ::resolveXhsTabs,
            resolveTabLabel = { tab, index -> xhsTabLabel(tab) ?: LABELS.getOrNull(index) },
            resolveSelectedIndex = { _, tabs ->
                tabs.indexOfFirst(::isXhsTabSelected).takeIf { it >= 0 }
            },
            isDetachedAction = { tab, _ -> tab.javaClass.name != TAB_VIEW_CLASS },
            onNativeTabClick = { tab -> tab.performClick() },
            resolveDarkTheme = { _, _, _, _ ->
                HostThemePolicy.darkFromUiMode(Resources.getSystem().configuration.uiMode)
            },
            nativeBarVisible = { bar -> bar.isShown && bar.height > 0 },
            nativeRefreshIntervalMs = 160L,
            useWindowGpuBackdrop = true,
            useHardwareBackdrop = true,
            allowSoftwareBackdrop = false,
            // Follow real draws (scroll, animation, touch bursts) at up to 60 fps instead of
            // polling at 5 fps: OnDraw frame commits + the 240/1000 ms touch bursts drive samples,
            // while a static page stops capturing entirely.
            minimumCaptureIntervalMs = 16L,
            sampleBackdropOnSourceFrame = true,
            continuousBackdropSampling = false,
            glassTintAlpha = 0.58f,
            stableNavigationInset = true,
            lateAttachWindowMs = 30_000L,
            overlayAllowed = { activity ->
                !activity.isFinishing && !activity.isDestroyed && activity.hasWindowFocus()
            },
            retainNativeSuppressionDuringCover = true,
            detachedActionContainerColor = Color(0xFFFF2442),
            onAttachDiagnostic = { detail ->
                if (detail == "floating navigation attached") {
                    HookDiagnostics.available(ModuleScopePackage.XHS, "小红书柔光底栏")
                } else {
                    HookDiagnostics.observed(ModuleScopePackage.XHS, "小红书柔光底栏", detail)
                }
            },
        ),
    )

    init {
        ModuleSettings.onChanged {
            val lift = ModuleSettings.hyperGlassifyHiddenNavigationLift
            activities.keys.toList().forEach { activity ->
                val enabled = ModuleSettings.moduleHooksEnabled &&
                    ModuleSettings.xhsFloatingNavigationEnabled
                if (enabled) {
                    delegate.attach(activity)
                    delegate.refresh(activity)
                } else {
                    delegate.dispose(activity)
                }
                if (lift >= 0f) delegate.refresh(activity)
            }
        }
    }

    @JvmStatic fun prepare(activity: Activity) {
        ModuleSettings.markLoaded(activity)
        activities[activity] = true
        delegate.prepare(activity)
    }
    @JvmStatic fun attach(activity: Activity) {
        prepare(activity)
        delegate.attach(activity)
        delegate.setForeground(activity, true)
    }
    @JvmStatic fun setForeground(activity: Activity, foreground: Boolean) =
        delegate.setForeground(activity, foreground)
    @JvmStatic fun refresh(activity: Activity) = delegate.refresh(activity)
    @JvmStatic fun onTouchEvent(activity: Activity, event: MotionEvent) =
        delegate.onTouchEvent(activity, event)
    @JvmStatic fun dispose(activity: Activity) {
        delegate.dispose(activity)
        activities.remove(activity)
    }

    /**
     * The main page pager keeps a fixed layout_marginBottom equal to the native tab bar height.
     * Dropping that margin lets the real content extend behind the floating dock; the shared host
     * adds matching bottom padding to vertical scroll containers so the last item still clears it.
     */
    private fun findXhsContentHost(bar: View): View? {
        fun visit(view: View): View? {
            if (view.javaClass.name == PAGER_CLASS) return view
            if (view is ViewGroup) {
                repeat(view.childCount) { index ->
                    visit(view.getChildAt(index))?.let { return it }
                }
            }
            return null
        }
        return visit(bar.rootView)
    }

    private fun findXhsBottomBar(root: View): View? {
        if (root.javaClass.name == TAB_BAR_CLASS) return root
        if (root is ViewGroup) {
            repeat(root.childCount) { index ->
                findXhsBottomBar(root.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun access(type: Class<*>): TabBarAccess = accessors.getOrPut(type) {
        TabBarAccess(
            declared(type, "getIndexHome"),
            declared(type, "getIndexStore"),
            declared(type, "getIndexMessage"),
            declared(type, "getIndexMe"),
            declared(type, "getIndexPost"),
        )
    }

    private fun declared(type: Class<*>, name: String): Method? =
        runCatching { type.getDeclaredMethod(name).apply { isAccessible = true } }.getOrNull()

    private fun read(method: Method?, target: View): View? = try {
        method?.invoke(target) as? View
    } catch (_: Throwable) {
        null
    }

    /** Visual order: home, store, publish action, message, me. */
    private fun resolveXhsTabs(bar: View): List<View> {
        val target = access(bar.javaClass)
        val normal = listOfNotNull(
            read(target.home, bar),
            read(target.store, bar),
            read(target.message, bar),
            read(target.me, bar),
        )
        val action = read(target.post, bar)
        if (normal.size >= 2) {
            return if (action == null) normal else normal.take(2) + action + normal.drop(2)
        }
        // Fallback: class-name scan if the lazy getters are unavailable.
        val collected = ArrayList<View>(5)
        fun visit(view: View) {
            if (view !== bar && view.javaClass.name == TAB_VIEW_CLASS) {
                collected.add(view)
                return
            }
            (view as? ViewGroup)?.let { group ->
                repeat(group.childCount) { visit(group.getChildAt(it)) }
            }
        }
        visit(bar)
        return collected.sortedBy { it.left }
    }

    private fun xhsTabLabel(tab: View): String? {
        if (tab.javaClass.name != TAB_VIEW_CLASS) return "发布"
        fun search(view: View): String? {
            if (view is TextView && view.visibility == View.VISIBLE) {
                val text = view.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) return text
            }
            if (view is ViewGroup) {
                repeat(view.childCount) { index ->
                    search(view.getChildAt(index))?.let { return it }
                }
            }
            return null
        }
        return search(tab)
    }

    private fun isXhsTabSelected(tab: View): Boolean {
        if (tab.javaClass.name != TAB_VIEW_CLASS) return false
        if (tab.isSelected) return true
        if (tab is ViewGroup) {
            repeat(tab.childCount) { index ->
                if (tab.getChildAt(index).isSelected) return true
            }
        }
        return false
    }
}

private class TabBarAccess(
    val home: Method?,
    val store: Method?,
    val message: Method?,
    val me: Method?,
    val post: Method?,
)

private fun xhsFallbackIcon(label: String): ImageVector = when {
    label.contains("发布") -> MiuixIcons.Add
    label.contains("消息") -> MiuixIcons.Messages
    label.contains("我") -> MiuixIcons.ContactsCircle
    label.contains("市集") || label.contains("购物") || label.contains("商城") -> MiuixIcons.All
    else -> MiuixIcons.Home
}
