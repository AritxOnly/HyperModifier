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

/** Xiaohongshu 9.59.3–9.60.1+: TabBarView owns four TabViews plus the centre publish entry. */
internal object XhsFloatingNavigation {
    internal const val TAB_BAR_CLASS = "com.xingin.xhs.homepage.tabbar.TabBarView"
    internal const val TAB_VIEW_CLASS = "com.xingin.xhs.homepage.tabbar.TabView"
    private const val PAGER_CLASS = "com.xingin.redview.viewpage.ExploreScrollableViewPager"
    private val LABELS = listOf("首页", "市集", "发布", "消息", "我")
    private val SEMANTIC_LABELS = listOf("首页", "市集", "购物", "消息", "我", "Home", "Shop", "Messages", "Me")
    private val activities = WeakHashMap<Activity, Boolean>()
    // Class metadata only: no Activity/View/Context retained by reflection caches.
    private val accessors = HashMap<Class<*>, TabBarAccess>()
    private val delegate = NativeViewBottomBarNavigation(
        NativeViewBottomBarTarget(
            logName = "Xiaohongshu",
            testedVersion = "9.60.1",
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
            resolveUnreadLabel = ::xhsUnreadLabel,
            resolveSelectedIndex = { _, tabs ->
                tabs.indexOfFirst(::isXhsTabSelected).takeIf { it >= 0 }
            },
            isDetachedAction = { tab, _ -> isXhsPublishAction(tab) },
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
    @JvmStatic fun hasHost(activity: Activity): Boolean = delegate.hasHost(activity)
    @JvmStatic fun isCandidateActivity(activity: Activity): Boolean {
        val name = activity.javaClass.name
        return name.startsWith("com.xingin.xhs.") &&
            (name.contains("IndexActivity") || name.contains("MainActivity"))
    }
    @JvmStatic fun dispose(activity: Activity) {
        delegate.dispose(activity)
        activities.remove(activity)
    }

    /**
     * The main page pager keeps a fixed layout_marginBottom equal to the native tab bar height.
     * Dropping that margin lets the real content extend behind the floating dock; the shared host
     * adds matching bottom padding to vertical scroll containers so the last item still clears it.
     */
    internal fun findXhsContentHost(bar: View): View? {
        fun visitExact(view: View): View? {
            if (view.hasClassNamed(PAGER_CLASS)) return view
            if (view is ViewGroup) {
                repeat(view.childCount) { index ->
                    visitExact(view.getChildAt(index))?.let { return it }
                }
            }
            return null
        }
        val root = bar.rootView
        visitExact(root)?.let { return it }
        // Fallback for renamed pager classes: check siblings of bar for a ViewPager/margin host.
        val parent = bar.parent as? ViewGroup ?: return null
        var marginFallback: View? = null
        repeat(parent.childCount) { index ->
            val sibling = parent.getChildAt(index)
            if (sibling === bar || sibling.visibility != View.VISIBLE) return@repeat
            if (sibling.isPagerLike()) return sibling
            val margin = (sibling.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
            if (margin > 0 && marginFallback == null) marginFallback = sibling
        }
        return marginFallback
    }

    internal fun findXhsBottomBar(root: View): View? {
        fun visitExact(view: View): View? {
            if (view.hasClassNamed(TAB_BAR_CLASS)) return view
            if (view is ViewGroup) {
                repeat(view.childCount) { index ->
                    visitExact(view.getChildAt(index))?.let { return it }
                }
            }
            return null
        }
        visitExact(root)?.let { return it }

        val candidates = ArrayList<View>(2)
        fun visitNamed(view: View) {
            if (view.isXinginTabBarType()) {
                candidates += view
                return
            }
            if (view is ViewGroup) {
                repeat(view.childCount) { index -> visitNamed(view.getChildAt(index)) }
            }
        }
        visitNamed(root)
        candidates.maxByOrNull { candidate ->
            val location = IntArray(2)
            candidate.getLocationOnScreen(location)
            location[1] + candidate.height
        }?.let { return it }

        // Semantic fallback if Xiaohongshu renames or replaces TabBarView in a future release.
        return root.findBestBottomBar(
            exactClassNames = emptySet(),
            labels = SEMANTIC_LABELS,
            allowGeometricFallback = false,
        )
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

    private fun declared(type: Class<*>, name: String): Method? {
        var current: Class<*>? = type
        while (current != null && current != Any::class.java) {
            val found = runCatching {
                current.getDeclaredMethod(name).apply { isAccessible = true }
            }.getOrNull()
            if (found != null) return found
            current = current.superclass
        }
        return null
    }

    private fun read(method: Method?, target: View): View? = try {
        method?.invoke(target) as? View
    } catch (_: Throwable) {
        null
    }

    /** Visual order: home, store, publish action, message, me. */
    internal fun resolveXhsTabs(bar: View): List<View> {
        val target = access(bar.javaClass)
        val normal = listOfNotNull(
            read(target.home, bar),
            read(target.store, bar),
            read(target.message, bar),
            read(target.me, bar),
        ).filter { it.visibility != View.GONE }
        val action = read(target.post, bar)?.takeIf { it.visibility != View.GONE }
        if (normal.size >= 2) {
            return if (action == null) normal else normal.take(2) + action + normal.drop(2)
        }

        // Fallback 1: TabView hierarchy/simple-name scan + untitled center publish button.
        val tabViews = ArrayList<View>(5)
        fun visitTabViews(view: View) {
            if (view !== bar && view.visibility != View.GONE && view.isXhsTabView()) {
                tabViews.add(view)
                return
            }
            (view as? ViewGroup)?.let { group ->
                repeat(group.childCount) { visitTabViews(group.getChildAt(it)) }
            }
        }
        visitTabViews(bar)
        val resolvedTabs = if (tabViews.size >= 2) {
            tabViews.sortedBy { it.left }
        } else {
            // Fallback 2: semantic/clickable direct children when TabView itself is renamed.
            bar.matchingTabViews(SEMANTIC_LABELS, 5).takeIf { it.size >= 2 }
                ?: (bar as? ViewGroup)?.let { group ->
                    buildList {
                        repeat(group.childCount) { index ->
                            val child = group.getChildAt(index)
                            if (child.visibility == View.VISIBLE &&
                                (child.isClickable || nativeTitle(child) != null)
                            ) {
                                add(child)
                            }
                        }
                    }.sortedBy { it.left }
                }.orEmpty()
        }
        if (resolvedTabs.size < 2) return resolvedTabs
        if (resolvedTabs.any(::isXhsPublishAction)) return resolvedTabs
        val publishCandidate = findCenterPublishCandidate(bar, resolvedTabs) ?: return resolvedTabs
        val insertAt = resolvedTabs.indexOfFirst { it.left > publishCandidate.left }
            .takeIf { it >= 0 } ?: (resolvedTabs.size / 2)
        return buildList(resolvedTabs.size + 1) {
            addAll(resolvedTabs.subList(0, insertAt))
            add(publishCandidate)
            addAll(resolvedTabs.subList(insertAt, resolvedTabs.size))
        }
    }

    private fun findCenterPublishCandidate(bar: View, tabs: List<View>): View? {
        val group = bar as? ViewGroup ?: return null
        val minLeft = tabs.first().left
        val maxRight = tabs.last().right
        var best: View? = null
        var bestDistance = Int.MAX_VALUE
        val barCenter = (minLeft + maxRight) / 2
        repeat(group.childCount) { index ->
            val child = group.getChildAt(index)
            if (child.visibility != View.VISIBLE || tabs.any { it === child }) return@repeat
            if (child.isXhsTabView() || nativeTitle(child) != null) return@repeat
            if (child.width <= 0 || child.height <= 0) return@repeat
            val center = (child.left + child.right) / 2
            if (center <= minLeft || center >= maxRight) return@repeat
            val distance = kotlin.math.abs(center - barCenter)
            if (distance < bestDistance) {
                bestDistance = distance
                best = child
            }
        }
        return best
    }

    internal fun isXhsPublishAction(tab: View): Boolean {
        if (tab.isXhsTabView()) return false
        return nativeTitle(tab) == null
    }

    private fun xhsTabLabel(tab: View): String? {
        if (isXhsPublishAction(tab)) return "发布"
        return nativeTitle(tab)
    }

    internal fun nativeTitle(tab: View): String? {
        fun search(view: View): String? {
            if (view.visibility != View.VISIBLE) return null
            if (view is TextView) {
                val text = view.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty() && text != "•" && !isCount(text)) return text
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

    private fun isCount(text: String): Boolean {
        val end = if (text.endsWith('+')) text.length - 1 else text.length
        return end > 0 && (0 until end).all { text[it] in '0'..'9' }
    }

    private const val BADGE_TEXT_CLASS = "com.xingin.xhstheme.view.texttoken.view.TextTokenCustomView"

    internal fun xhsUnreadLabel(tab: View, label: String): String? {
        if (label != "消息" && label != "Messages") return null
        // 9.59.3–9.60.1: TabView writes the count into TextTokenCustomView and hides only its
        // parent on clear. Prefer TextTokenCustomView, then fall back to any visible numeric badge
        // TextView if the badge widget class is renamed in a future release.
        fun find(view: View, exactClassOnly: Boolean): String? {
            if (view.visibility != View.VISIBLE || view.alpha <= 0f) return null
            if (view is TextView && (!exactClassOnly || view.javaClass.name == BADGE_TEXT_CLASS)) {
                val text = view.text?.toString()?.trim().orEmpty()
                if (isCount(text) && text.first() != '0') return text
            }
            if (view is ViewGroup) {
                repeat(view.childCount) {
                    find(view.getChildAt(it), exactClassOnly)?.let { count -> return count }
                }
            }
            return null
        }
        return find(tab, exactClassOnly = true) ?: find(tab, exactClassOnly = false)
    }

    private fun isXhsTabSelected(tab: View): Boolean {
        if (isXhsPublishAction(tab)) return false
        if (tab.isSelected) return true
        if (tab is ViewGroup) {
            repeat(tab.childCount) { index ->
                if (tab.getChildAt(index).isSelected) return true
            }
        }
        return false
    }

    private fun View.hasClassNamed(expected: String): Boolean =
        generateSequence(javaClass as Class<*>?) { it.superclass }.any { it.name == expected }

    private fun View.isXinginTabBarType(): Boolean =
        generateSequence(javaClass as Class<*>?) { it.superclass }.any {
            it.name.startsWith("com.xingin.") && it.simpleName.endsWith("TabBarView")
        }

    private fun View.isXhsTabView(): Boolean =
        generateSequence(javaClass as Class<*>?) { it.superclass }.any {
            it.name == TAB_VIEW_CLASS ||
                (it.name.startsWith("com.xingin.") && it.simpleName == "TabView")
        }

    private fun View.isPagerLike(): Boolean =
        generateSequence(javaClass as Class<*>?) { it.superclass }.any {
            it.name.endsWith("ViewPager") || it.name.endsWith("ViewPager2")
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
    label.contains("消息") || label == "Messages" -> MiuixIcons.Messages
    label.contains("我") -> MiuixIcons.ContactsCircle
    label.contains("市集") || label.contains("购物") || label.contains("商城") -> MiuixIcons.All
    else -> MiuixIcons.Home
}
