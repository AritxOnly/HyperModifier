package com.aritxonly.myhypermodifier

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.IdentityHashMap
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Version-independent bridge for Meituan MRNX New-Architecture (Fabric Self-Render) pages such as
 * Food (`MRNXStandardActivity`, `mrn_biz=meishi&mrn_entry=food-home&mrn_useNewArch=1`).
 *
 * Uses strictly public, unobfuscated `SRBaseUI` / `BaseVirtualNode` / `selfrender.view.f` members
 * (`mDrawChildHook`, `mChildren`, `mView`, `mAlpha`, `mInheritedAlpha`, `accessibilityStateSelected`,
 * `getLeft/Top/Width/Height`, `getText`, `getContentDescription`, `getVisibility`, `setAlpha`,
 * `setInheritedAlpha`, `invalidate`, `requestHostRedraw`) so minor APK updates never break it.
 */
internal object MeituanSrFabricBridge {
    private val proxiesByRoot = WeakHashMap<View, WeakReference<MeituanSrBottomBarProxy>>()
    private val fieldCache = ConcurrentHashMap<String, FieldLookup>()
    private val methodCache = ConcurrentHashMap<String, MethodLookup>()

    private data class FieldLookup(val field: Field?)
    private data class MethodLookup(val method: Method?)

    internal data class ResolvedSrBar(
        val hostView: ViewGroup,
        val surfaceView: View,
        val barRect: Rect,
        val tabs: List<ResolvedSrTab>,
        val suppressionNodes: List<Any>,
    )

    internal data class ResolvedSrTab(
        val srNode: Any,
        val screenRect: Rect,
        val label: String?,
        val selectedHint: Boolean,
        val hasText: Boolean,
        val maxChildHeight: Int,
    )

    fun findOrSyncProxyBar(root: View, strictChannelLabels: Boolean): MeituanSrBottomBarProxy? {
        val resolved = resolveSrBottomBar(root, strictChannelLabels) ?: return null
        val surfaceParent = resolved.surfaceView.parent as? ViewGroup ?: return null
        val existing = synchronized(proxiesByRoot) { proxiesByRoot[root]?.get() }
        val proxy = if (existing != null && existing.parent === surfaceParent && surfaceParent.isShown) {
            existing
        } else {
            existing?.disposeAndDetach()
            MeituanSrBottomBarProxy(root.context, strictChannelLabels).also { created ->
                surfaceParent.addView(
                    created,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                synchronized(proxiesByRoot) {
                    proxiesByRoot[root] = WeakReference(created)
                }
            }
        }
        proxy.sync(resolved, surfaceParent)
        return proxy
    }

    internal fun resyncProxy(proxy: MeituanSrBottomBarProxy, strictChannelLabels: Boolean) {
        val root = proxy.rootView ?: return
        val resolved = resolveSrBottomBar(root, strictChannelLabels) ?: return
        val surfaceParent = resolved.surfaceView.parent as? ViewGroup ?: return
        if (proxy.parent === surfaceParent) {
            proxy.sync(resolved, surfaceParent)
        }
    }

    fun setSuppressed(root: View?, suppressed: Boolean) {
        if (root == null) return
        val proxy = synchronized(proxiesByRoot) { proxiesByRoot[root]?.get() } ?: return
        proxy.setSuppressed(suppressed)
    }

    fun dispose(root: View?) {
        if (root == null) return
        val proxy = synchronized(proxiesByRoot) { proxiesByRoot.remove(root)?.get() } ?: return
        proxy.disposeAndDetach()
    }

    fun resolveSelectedIndex(tabs: List<MeituanSrTabProxy>): Int? {
        if (tabs.isEmpty()) return null
        tabs.indexOfFirst { it.isSrSelectedHint() }.takeIf { it >= 0 }?.let { return it }
        // Selected Home tab on MRNX channels (e.g. MeishiHome) hides its text label and shows an
        // enlarged circular selected badge icon (114x114 vs 72x72) while sibling tabs keep text.
        val iconOnly = tabs.indices.filter { !tabs[it].hasVisibleSrText() }
        if (iconOnly.size == 1) return iconOnly.first()
        val maxChildHeights = tabs.map { it.maxSrChildHeight() }
        val tallest = maxChildHeights.maxOrNull() ?: 0
        val shortest = maxChildHeights.minOrNull() ?: 0
        if (tallest - shortest >= 24) {
            val tallestIndices = tabs.indices.filter { maxChildHeights[it] == tallest }
            if (tallestIndices.size == 1) return tallestIndices.first()
        }
        return null
    }

    internal fun resolveSrBottomBar(root: View, strictChannelLabels: Boolean): ResolvedSrBar? {
        val rootWidth = root.width.takeIf { it > 0 } ?: return null
        val rootHeight = root.height.takeIf { it > 0 } ?: return null
        val density = root.resources.displayMetrics.density
        val rootLoc = IntArray(2)
        root.getLocationOnScreen(rootLoc)

        val srHosts = ArrayList<ViewGroup>(4)
        collectSelfRenderHosts(root, srHosts)
        if (srHosts.isEmpty()) return null

        var best: ResolvedSrBar? = null
        var bestBottom = Int.MIN_VALUE
        for (host in srHosts) {
            val hook = readField(host, "mDrawChildHook") ?: continue
            val hostLoc = IntArray(2)
            host.getLocationOnScreen(hostLoc)
            val surfaceView = resolveSurfaceView(host)

            val candidate = findSrBarInTree(
                rootNode = hook,
                hostView = host,
                surfaceView = surfaceView,
                hostScreenX = hostLoc[0],
                hostScreenY = hostLoc[1],
                rootScreenX = rootLoc[0],
                rootScreenY = rootLoc[1],
                rootWidth = rootWidth,
                rootHeight = rootHeight,
                density = density,
                strictChannelLabels = strictChannelLabels,
            )
            if (candidate != null && candidate.barRect.bottom >= bestBottom) {
                best = candidate
                bestBottom = candidate.barRect.bottom
            }
        }
        return best
    }

    private fun collectSelfRenderHosts(view: View, out: MutableList<ViewGroup>) {
        if (!view.isShown || view.width <= 0 || view.height <= 0) return
        // Skip MRNX pre-render snapshot containers (`com.meituan.android.mrnx.snapshot.*`): they
        // are hidden (`GONE`) once the live Fabric surface mounts, which would hide our proxy too.
        if (view.javaClass.name.contains(".snapshot.")) return
        if (view is ViewGroup) {
            if (findField(view.javaClass, "mDrawChildHook") != null &&
                readField(view, "mDrawChildHook") != null
            ) {
                out += view
            }
            repeat(view.childCount) { collectSelfRenderHosts(view.getChildAt(it), out) }
        }
    }

    private fun resolveSurfaceView(host: ViewGroup): View {
        var current: View = host
        repeat(4) {
            val parent = current.parent as? View ?: return (host.parent as? View) ?: host
            val name = parent.javaClass.name
            if (name.startsWith("com.facebook.newarch.react.runtime.") ||
                name.contains("ReactSurfaceView") ||
                name.contains("ReactRootView")
            ) {
                return parent
            }
            current = parent
        }
        return (host.parent as? View) ?: host
    }

    private fun findSrBarInTree(
        rootNode: Any,
        hostView: ViewGroup,
        surfaceView: View,
        hostScreenX: Int,
        hostScreenY: Int,
        rootScreenX: Int,
        rootScreenY: Int,
        rootWidth: Int,
        rootHeight: Int,
        density: Float,
        strictChannelLabels: Boolean,
    ): ResolvedSrBar? {
        var best: ResolvedSrBar? = null
        var bestBottom = Int.MIN_VALUE

        fun scan(node: Any, parentOriginX: Int, parentOriginY: Int, depth: Int) {
            if (depth > 10 || !isSrVisible(node)) return
            val w = readIntMethod(node, "getWidth")
            val h = readIntMethod(node, "getHeight")
            if (w <= 0 || h <= 0) return
            val absLeft = parentOriginX + readIntMethod(node, "getLeft")
            val absTop = parentOriginY + readIntMethod(node, "getTop")
            val relTop = absTop - rootScreenY
            val relBottom = relTop + h

            // Case 1: Dedicated bottom-anchored SRBaseUI container wrapping 3..5 equally-spaced tabs.
            if (MeituanNavigationPolicy.isBottomAnchoredBar(
                    top = relTop,
                    bottom = relBottom,
                    width = w,
                    rootWidth = rootWidth,
                    rootHeight = rootHeight,
                    density = density,
                )
            ) {
                val tabs = extractSrTabsFromContainer(node, absLeft, absTop, w, h)
                if (tabs.size in 3..5 && acceptsLabels(tabs, strictChannelLabels) &&
                    relBottom >= bestBottom
                ) {
                    best = ResolvedSrBar(
                        hostView = hostView,
                        surfaceView = surfaceView,
                        barRect = Rect(absLeft, absTop, absLeft + w, absTop + h),
                        tabs = tabs,
                        suppressionNodes = listOf(node),
                    )
                    bestBottom = relBottom
                }
            }

            // Case 2: Fabric flattened the bottom-bar container directly into a full-screen parent
            // (as in MRNXStandardActivity `MeishiHome` `#1ba`), leaving 3..5 sibling tab nodes in
            // the bottom band alongside an optional full-width background bar node.
            if (w >= (rootWidth * 0.85f).toInt() && h >= (rootHeight * 0.70f).toInt()) {
                extractFlattenedSrBottomBar(
                    parentNode = node,
                    parentOriginX = absLeft,
                    parentOriginY = absTop,
                    hostView = hostView,
                    surfaceView = surfaceView,
                    rootScreenX = rootScreenX,
                    rootScreenY = rootScreenY,
                    rootWidth = rootWidth,
                    rootHeight = rootHeight,
                    density = density,
                    strictChannelLabels = strictChannelLabels,
                )?.let { flattened ->
                    val flatRelBottom = flattened.barRect.bottom - rootScreenY
                    if (flatRelBottom >= bestBottom) {
                        best = flattened
                        bestBottom = flatRelBottom
                    }
                }
            }

            for (child in readSrChildren(node)) {
                scan(child, absLeft, absTop, depth + 1)
            }
        }

        // Root hook node (`#1ba`) is already anchored at `(hostScreenX, hostScreenY)`.
        val rootLeft = readIntMethod(rootNode, "getLeft")
        val rootTop = readIntMethod(rootNode, "getTop")
        scan(rootNode, hostScreenX - rootLeft, hostScreenY - rootTop, 0)
        return best
    }

    private fun extractSrTabsFromContainer(
        container: Any,
        containerAbsLeft: Int,
        containerAbsTop: Int,
        containerWidth: Int,
        containerHeight: Int,
    ): List<ResolvedSrTab> {
        extractDirectSrTabRow(container, containerAbsLeft, containerAbsTop, containerWidth, containerHeight)
            ?.let { return it }
        for (child in readSrChildren(container)) {
            if (!isSrVisible(child)) continue
            val cw = readIntMethod(child, "getWidth")
            val ch = readIntMethod(child, "getHeight")
            if (cw >= (containerWidth * 0.85f).toInt() && ch >= (containerHeight * 0.50f).toInt()) {
                val cLeft = containerAbsLeft + readIntMethod(child, "getLeft")
                val cTop = containerAbsTop + readIntMethod(child, "getTop")
                extractDirectSrTabRow(child, cLeft, cTop, cw, ch)?.let { return it }
            }
        }
        return emptyList()
    }

    private fun extractDirectSrTabRow(
        row: Any,
        rowAbsLeft: Int,
        rowAbsTop: Int,
        rowWidth: Int,
        rowHeight: Int,
    ): List<ResolvedSrTab>? {
        val children = readSrChildren(row).filter { child ->
            isSrVisible(child) &&
                readIntMethod(child, "getWidth") > 0 &&
                readIntMethod(child, "getHeight") >= (rowHeight * 0.45f).toInt()
        }
        if (children.size !in 3..5) return null
        val bounds = children.map { child ->
            val l = readIntMethod(child, "getLeft")
            l..(l + readIntMethod(child, "getWidth"))
        }
        val evenlySpaced = MeituanNavigationPolicy.areEquallySpacedRow(bounds, rowWidth) ||
            areEquallySpacedSlotCenters(bounds, rowWidth)
        if (!evenlySpaced) return null
        return children.map { child ->
            val l = rowAbsLeft + readIntMethod(child, "getLeft")
            val t = rowAbsTop + readIntMethod(child, "getTop")
            val w = readIntMethod(child, "getWidth")
            val h = readIntMethod(child, "getHeight")
            buildResolvedTab(child, Rect(l, t, l + w, t + h))
        }.sortedBy { it.screenRect.centerX() }
    }

    private fun extractFlattenedSrBottomBar(
        parentNode: Any,
        parentOriginX: Int,
        parentOriginY: Int,
        hostView: ViewGroup,
        surfaceView: View,
        rootScreenX: Int,
        rootScreenY: Int,
        rootWidth: Int,
        rootHeight: Int,
        density: Float,
        strictChannelLabels: Boolean,
    ): ResolvedSrBar? {
        val bandTopLimit = (rootHeight * 0.78f).toInt()
        val maxBarHeight = maxOf((120f * density).toInt(), (rootHeight * 0.12f).toInt())
        val minTabHeight = (20f * density).toInt()
        val tabBottomTolerance = maxOf((64f * density).toInt(), (rootHeight * 0.08f).toInt())
        val children = readSrChildren(parentNode)
        if (children.size < 3) return null

        val bottomBackgrounds = ArrayList<Any>(2)
        val bottomItems = ArrayList<Pair<Any, Rect>>(6)
        for (child in children) {
            if (!isSrVisible(child)) continue
            val w = readIntMethod(child, "getWidth")
            val h = readIntMethod(child, "getHeight")
            if (w <= 0 || h <= 0) continue
            val absLeft = parentOriginX + readIntMethod(child, "getLeft")
            val absTop = parentOriginY + readIntMethod(child, "getTop")
            val relTop = absTop - rootScreenY
            val relBottom = relTop + h
            if (relTop < bandTopLimit || h > maxBarHeight) continue
            if (w >= (rootWidth * 0.85f).toInt()) {
                bottomBackgrounds += child
            } else if (h >= minTabHeight && w < (rootWidth * 0.45f).toInt() &&
                relBottom >= rootHeight - tabBottomTolerance
            ) {
                bottomItems += child to Rect(absLeft, absTop, absLeft + w, absTop + h)
            }
        }
        if (bottomItems.size !in 3..5) return null
        val sorted = bottomItems.sortedBy { it.second.centerX() }
        val localBounds = sorted.map { (_, rect) ->
            (rect.left - rootScreenX)..(rect.right - rootScreenX)
        }
        if (!MeituanNavigationPolicy.areEquallySpacedRow(localBounds, rootWidth) &&
            !areEquallySpacedSlotCenters(localBounds, rootWidth)
        ) {
            return null
        }
        val tabs = sorted.map { (node, rect) -> buildResolvedTab(node, rect) }
        if (!acceptsLabels(tabs, strictChannelLabels)) return null

        val bgRect = bottomBackgrounds.firstOrNull()?.let { bg ->
            val l = parentOriginX + readIntMethod(bg, "getLeft")
            val t = parentOriginY + readIntMethod(bg, "getTop")
            Rect(l, t, l + readIntMethod(bg, "getWidth"), t + readIntMethod(bg, "getHeight"))
        }
        val minTabTop = sorted.minOf { it.second.top }
        val maxTabBottom = sorted.maxOf { it.second.bottom }
        val barRect = bgRect ?: Rect(
            rootScreenX,
            (minTabTop - (8f * density).toInt()).coerceAtLeast(rootScreenY),
            rootScreenX + rootWidth,
            maxOf(maxTabBottom, rootScreenY + rootHeight),
        )
        val suppressionNodes = buildList {
            addAll(bottomBackgrounds)
            sorted.forEach { add(it.first) }
        }
        return ResolvedSrBar(
            hostView = hostView,
            surfaceView = surfaceView,
            barRect = barRect,
            tabs = tabs,
            suppressionNodes = suppressionNodes,
        )
    }

    internal fun areEquallySpacedSlotCenters(bounds: List<IntRange>, containerWidth: Int): Boolean {
        if (bounds.size !in 3..5 || containerWidth <= 0) return false
        val sorted = bounds.sortedBy { (it.first + it.last) / 2 }
        val slotWidth = containerWidth.toFloat() / sorted.size
        val tolerance = slotWidth * 0.22f
        return sorted.indices.all { idx ->
            val center = (sorted[idx].first + sorted[idx].last) / 2f
            val expectedCenter = (idx + 0.5f) * slotWidth
            abs(center - expectedCenter) <= tolerance
        }
    }

    private fun acceptsLabels(tabs: List<ResolvedSrTab>, strictChannelLabels: Boolean): Boolean {
        val labels = tabs.map { it.label.orEmpty() }
        if (MeituanNavigationPolicy.looksLikeProductActionBar(labels)) return false
        if (!strictChannelLabels) return true
        return MeituanNavigationPolicy.looksLikeChannelTabBar(labels)
    }

    private fun buildResolvedTab(srNode: Any, screenRect: Rect): ResolvedSrTab {
        val label = extractSrText(srNode)
        val selected = (readField(srNode, "accessibilityStateSelected") as? Boolean) == true
        val maxChildH = findMaxSrChildHeight(srNode, 0)
        return ResolvedSrTab(
            srNode = srNode,
            screenRect = screenRect,
            label = label,
            selectedHint = selected,
            hasText = !label.isNullOrBlank(),
            maxChildHeight = maxChildH,
        )
    }

    internal fun extractSrText(node: Any): String? {
        extractVisibleTextOnly(node)?.let { return it }
        return extractAccessibleFallbackText(node)
    }

    private fun extractVisibleTextOnly(node: Any): String? {
        if (!isSrVisible(node)) return null
        (invokeNoArg(node, "getText") as? CharSequence)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }?.let { return it }
        for (child in readSrChildren(node)) {
            extractVisibleTextOnly(child)?.let { return it }
        }
        return null
    }

    private fun extractAccessibleFallbackText(node: Any): String? {
        if (!isSrVisible(node)) return null
        (invokeNoArg(node, "getContentDescription") as? CharSequence)?.toString()?.trim()
            ?.takeIf { isHumanReadableSrLabel(it) }?.let { return it }
        (readField(node, "accessibilityLabel") as? CharSequence)?.toString()?.trim()
            ?.takeIf { isHumanReadableSrLabel(it) }?.let { return it }
        for (child in readSrChildren(node)) {
            extractAccessibleFallbackText(child)?.let { return it }
        }
        return null
    }

    private fun isHumanReadableSrLabel(text: String): Boolean {
        if (text.isEmpty()) return false
        // Reject internal Fabric/MRNX accessibility IDs like "tabitem-icon-discover".
        val isAsciiId = text.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' }
        return !(isAsciiId && (text.contains('-') || text.contains('_') || text.length > 10))
    }

    private fun findMaxSrChildHeight(node: Any, depth: Int): Int {
        if (depth > 4 || !isSrVisible(node)) return 0
        var maxH = if (depth > 0) readIntMethod(node, "getHeight") else 0
        for (child in readSrChildren(node)) {
            val childH = findMaxSrChildHeight(child, depth + 1)
            if (childH > maxH) maxH = childH
        }
        return maxH
    }

    internal fun applySrSubtreeAlpha(
        rootNode: Any,
        suppress: Boolean,
        savedNodeAlphas: IdentityHashMap<Any, Pair<Float, Float>>,
        savedViewAlphas: IdentityHashMap<View, Float>,
    ) {
        var mutated = false
        fun visit(node: Any, depth: Int) {
            if (depth > 8) return
            val currentAlpha = (invokeNoArg(node, "getAlpha") as? Float) ?: 1f
            val currentInherited = (readField(node, "mInheritedAlpha") as? Float) ?: currentAlpha
            if (suppress) {
                if (!savedNodeAlphas.containsKey(node)) {
                    savedNodeAlphas[node] = currentAlpha to currentInherited
                }
                if (currentAlpha != 0f) {
                    invokeFloatArg(node, "setAlpha", 0f)
                    mutated = true
                }
                if (currentInherited != 0f) {
                    invokeFloatArg(node, "setInheritedAlpha", 0f)
                    mutated = true
                }
            } else {
                val saved = savedNodeAlphas[node]
                if (saved != null) {
                    if (currentAlpha != saved.first) {
                        invokeFloatArg(node, "setAlpha", saved.first)
                        mutated = true
                    }
                    if (currentInherited != saved.second) {
                        invokeFloatArg(node, "setInheritedAlpha", saved.second)
                        mutated = true
                    }
                }
            }
            val view = readField(node, "mView") as? View
            if (view != null) {
                if (suppress) {
                    if (!savedViewAlphas.containsKey(view)) {
                        savedViewAlphas[view] = view.alpha
                    }
                    if (view.alpha != 0f) {
                        view.alpha = 0f
                        mutated = true
                    }
                } else {
                    savedViewAlphas[view]?.let { orig ->
                        if (view.alpha != orig) {
                            view.alpha = orig
                            mutated = true
                        }
                    }
                }
            }
            for (child in readSrChildren(node)) {
                visit(child, depth + 1)
            }
        }
        visit(rootNode, 0)
        if (mutated) {
            invokeNoArg(rootNode, "invalidate")
            invokeNoArg(rootNode, "requestHostRedraw")
        }
    }

    internal fun isSrVisible(node: Any): Boolean =
        readIntMethod(node, "getVisibility") == View.VISIBLE

    internal fun readSrChildren(node: Any): List<Any> {
        val list = readField(node, "mChildren") as? List<*> ?: return emptyList()
        val result = ArrayList<Any>(list.size)
        for (item in list) {
            if (item != null) result += item
        }
        return result
    }

    private fun readIntMethod(target: Any, methodName: String): Int =
        (invokeNoArg(target, methodName) as? Int) ?: 0

    internal fun readField(target: Any, fieldName: String): Any? {
        val field = findField(target.javaClass, fieldName) ?: return null
        return runCatching { field.get(target) }.getOrNull()
    }

    private fun findField(type: Class<*>, fieldName: String): Field? {
        val key = "${type.name}.$fieldName"
        return fieldCache.getOrPut(key) {
            var current: Class<*>? = type
            var found: Field? = null
            while (current != null && found == null) {
                found = runCatching {
                    current.getDeclaredField(fieldName).apply { isAccessible = true }
                }.getOrNull()
                current = current.superclass
            }
            FieldLookup(found)
        }.field
    }

    private fun invokeNoArg(target: Any, methodName: String): Any? {
        val key = "${target.javaClass.name}#$methodName()"
        val method = methodCache.getOrPut(key) {
            var current: Class<*>? = target.javaClass
            var found: Method? = null
            while (current != null && found == null) {
                found = runCatching {
                    current.getDeclaredMethod(methodName).apply { isAccessible = true }
                }.getOrNull()
                current = current.superclass
            }
            MethodLookup(found)
        }.method ?: return null
        return runCatching { method.invoke(target) }.getOrNull()
    }

    private fun invokeFloatArg(target: Any, methodName: String, value: Float) {
        val key = "${target.javaClass.name}#$methodName(F)"
        val method = methodCache.getOrPut(key) {
            var current: Class<*>? = target.javaClass
            var found: Method? = null
            while (current != null && found == null) {
                found = runCatching {
                    current.getDeclaredMethod(methodName, Float::class.javaPrimitiveType)
                        .apply { isAccessible = true }
                }.getOrNull()
                current = current.superclass
            }
            MethodLookup(found)
        }.method ?: return
        runCatching { method.invoke(target, value) }
    }
}

/**
 * Transparent, non-interactive proxy anchor mirroring an MRNX Self-Render (`SRBaseUI`) bottom bar
 * into Android's View tree so `NativeViewBottomBarNavigation` can measure bounds, suppress the
 * underlying Fabric render nodes cleanly, and dispatch clicks without mutating Fabric's ViewGroup.
 */
internal class MeituanSrBottomBarProxy(
    context: Context,
    private val strictChannelLabels: Boolean = false,
) : FrameLayout(context) {
    private var surfaceRef: WeakReference<View>? = null
    private var suppressionRefs: List<WeakReference<Any>> = emptyList()
    private val savedNodeAlphas = IdentityHashMap<Any, Pair<Float, Float>>()
    private val savedViewAlphas = IdentityHashMap<View, Float>()
    private val proxies = ArrayList<MeituanSrTabProxy>(5)
    private var suppressed = false
    private var lastResyncUptimeMs = 0L

    init {
        isClickable = false
        isFocusable = false
        background = null
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    fun surfaceView(): View? = surfaceRef?.get()

    fun tabProxies(): List<MeituanSrTabProxy> {
        val now = SystemClock.uptimeMillis()
        if (now - lastResyncUptimeMs >= 150L) {
            lastResyncUptimeMs = now
            MeituanSrFabricBridge.resyncProxy(this, strictChannelLabels)
        }
        if (suppressed) {
            applySuppression(true)
        }
        return proxies
    }

    fun sync(resolved: MeituanSrFabricBridge.ResolvedSrBar, surfaceParent: ViewGroup) {
        surfaceRef = WeakReference(resolved.surfaceView)
        suppressionRefs = resolved.suppressionNodes.map(::WeakReference)
        val parentLoc = IntArray(2)
        surfaceParent.getLocationOnScreen(parentLoc)
        val relLeft = resolved.barRect.left - parentLoc[0]
        val relTop = resolved.barRect.top - parentLoc[1]
        val barWidth = resolved.barRect.width().coerceAtLeast(1)
        val barHeight = resolved.barRect.height().coerceAtLeast(1)

        val lp = (layoutParams as? MarginLayoutParams) ?: LayoutParams(barWidth, barHeight)
        if (lp.width != barWidth || lp.height != barHeight ||
            lp.leftMargin != relLeft || lp.topMargin != relTop
        ) {
            lp.width = barWidth
            lp.height = barHeight
            lp.leftMargin = relLeft
            lp.topMargin = relTop
            layoutParams = lp
        }
        measure(
            MeasureSpec.makeMeasureSpec(barWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(barHeight, MeasureSpec.EXACTLY),
        )
        layout(relLeft, relTop, relLeft + barWidth, relTop + barHeight)

        while (proxies.size > resolved.tabs.size) {
            val removed = proxies.removeAt(proxies.lastIndex)
            removeView(removed)
        }
        while (proxies.size < resolved.tabs.size) {
            val created = MeituanSrTabProxy(context)
            proxies += created
            addView(created)
        }
        resolved.tabs.forEachIndexed { idx, tab ->
            proxies[idx].bind(tab, resolved.surfaceView, resolved.barRect.left, resolved.barRect.top)
        }
        if (suppressed) {
            applySuppression(true)
        }
    }

    fun setSuppressed(suppress: Boolean) {
        if (suppressed == suppress) {
            if (suppress) applySuppression(true)
            return
        }
        suppressed = suppress
        applySuppression(suppress)
    }

    fun disposeAndDetach() {
        if (suppressed) {
            suppressed = false
            applySuppression(false)
        }
        (parent as? ViewGroup)?.removeView(this)
        proxies.clear()
        savedNodeAlphas.clear()
        savedViewAlphas.clear()
        suppressionRefs = emptyList()
    }

    private fun applySuppression(suppress: Boolean) {
        for (ref in suppressionRefs) {
            val node = ref.get() ?: continue
            MeituanSrFabricBridge.applySrSubtreeAlpha(
                rootNode = node,
                suppress = suppress,
                savedNodeAlphas = savedNodeAlphas,
                savedViewAlphas = savedViewAlphas,
            )
        }
        if (!suppress) {
            savedNodeAlphas.clear()
            savedViewAlphas.clear()
        }
    }
}

internal class MeituanSrTabProxy(context: Context) : View(context) {
    private var srNodeRef: WeakReference<Any>? = null
    private var surfaceRef: WeakReference<View>? = null
    private var lastScreenRect: Rect = Rect()
    private var cachedLabel: String? = null
    private var cachedSelectedHint: Boolean = false
    private var cachedHasText: Boolean = false
    private var cachedMaxChildHeight: Int = 0

    init {
        isClickable = false
        isFocusable = false
    }

    fun bind(
        tab: MeituanSrFabricBridge.ResolvedSrTab,
        surfaceView: View,
        barScreenLeft: Int,
        barScreenTop: Int,
    ) {
        srNodeRef = WeakReference(tab.srNode)
        surfaceRef = WeakReference(surfaceView)
        lastScreenRect = Rect(tab.screenRect)
        cachedLabel = tab.label
        cachedSelectedHint = tab.selectedHint
        cachedHasText = tab.hasText
        cachedMaxChildHeight = tab.maxChildHeight

        val relLeft = (tab.screenRect.left - barScreenLeft).coerceAtLeast(0)
        val relTop = (tab.screenRect.top - barScreenTop).coerceAtLeast(0)
        val w = tab.screenRect.width().coerceAtLeast(1)
        val h = tab.screenRect.height().coerceAtLeast(1)
        measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY),
        )
        layout(relLeft, relTop, relLeft + w, relTop + h)
    }

    fun resolveLabel(): String? {
        val live = srNodeRef?.get()?.let(MeituanSrFabricBridge::extractSrText)
        if (!live.isNullOrBlank()) {
            cachedLabel = live
            cachedHasText = true
            return live
        }
        return cachedLabel
    }

    fun isSrSelectedHint(): Boolean {
        val node = srNodeRef?.get() ?: return cachedSelectedHint
        return (MeituanSrFabricBridge.readField(node, "accessibilityStateSelected") as? Boolean)
            ?: cachedSelectedHint
    }

    fun hasVisibleSrText(): Boolean {
        val node = srNodeRef?.get() ?: return cachedHasText
        return !MeituanSrFabricBridge.extractSrText(node).isNullOrBlank()
    }

    fun maxSrChildHeight(): Int = cachedMaxChildHeight

    /** Dispatches a synthetic tap at the tab's screen center straight into Fabric's surface view. */
    fun dispatchFabricTap() {
        val surface = surfaceRef?.get()?.takeIf { it.isAttachedToWindow } ?: return
        val surfaceLoc = IntArray(2)
        surface.getLocationOnScreen(surfaceLoc)
        val localX = (lastScreenRect.centerX() - surfaceLoc[0]).toFloat()
        val localY = (lastScreenRect.centerY() - surfaceLoc[1]).toFloat()
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, localX, localY, 0)
        val up = MotionEvent.obtain(now, now + 16L, MotionEvent.ACTION_UP, localX, localY, 0)
        try {
            surface.dispatchTouchEvent(down)
            surface.dispatchTouchEvent(up)
        } finally {
            down.recycle()
            up.recycle()
        }
    }
}
