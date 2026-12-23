package com.aritxonly.myhypermodifier

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.unit.IntOffset
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.aritxonly.deadliner.ui.material.glass.SoftGlassSurface
import com.aritxonly.deadliner.ui.navigation.floatingNavigationShadow
import com.aritxonly.deadliner.ui.theme.LocalAdvancedMaterialSpec
import com.kyant.shapes.Capsule
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Only decorates the device editor. Mi Home owns the buttons, menu adapter and touch routing. */
internal class MiHomeSelectionBars(
    private val decor: View,
    private val owner: InjectedViewTreeOwner,
) {
    private val density = decor.resources.displayMetrics.density
    private fun id(name: String) = decor.resources.getIdentifier(name, "id", decor.context.packageName)
    private fun px(dp: Int) = (dp * density).roundToInt()
    private val headerId = id("asn")
    private val footerId = id("asc")
    private val actionsId = id("b4h")
    private val emptyHintId = id("bao")
    private var topSurface: SelectionSurface? = null
    private var bottomSurface: SelectionSurface? = null
    private var editor: ViewGroup? = null
    private var overlay: View? = null
    private var sampler: ViewBackdropSampler? = null
    private var geometry by mutableStateOf<SelectionGeometry?>(null)
    private var snapshot by mutableStateOf<ViewBackdropSnapshot?>(null)

    fun update(header: ViewGroup?) {
        if (header != null && header === topSurface?.bar && bottomSurface?.bar?.isShown == true) {
            publishGeometry()
            return
        }
        clear()
        if (header == null || headerId == 0 || header.id != headerId) return
        val editor = header.parent as? ViewGroup ?: return
        val footer = editor.findViewById<View>(footerId) as? ViewGroup ?: return
        val actions = footer.findViewById<View>(actionsId) as? ViewGroup ?: return
        if (footer.parent !== editor || actions.parent !== footer ||
            !header.isShown || !footer.isShown || actions.height <= 0) return
        val backdropSource = findBackdropSource(editor) ?: return
        val dark = decor.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        topSurface = SelectionSurface(header, null, true, dark, px(14), 0)
        bottomSurface = SelectionSurface(footer, actions, false, dark, px(14), emptyHintId)
        this.editor = editor
        publishGeometry()
        if (geometry == null || !attachOverlay(editor, backdropSource)) clear()
    }

    fun clear() {
        sampler?.dispose()
        sampler = null
        snapshot = null
        overlay?.let { view -> (view.parent as? ViewGroup)?.removeView(view) }
        overlay = null
        geometry = null
        topSurface?.restore()
        bottomSurface?.restore()
        topSurface = null
        bottomSurface = null
        editor = null
    }

    private fun findBackdropSource(editor: ViewGroup): View? {
        val parent = editor.parent as? ViewGroup ?: return null
        return (0 until parent.childCount)
            .map(parent::getChildAt)
            .filter { it !== editor && it.isShown && it.width > 0 && it.height > 0 }
            .filter { it.width >= editor.width * 3 / 4 && it.height >= editor.height * 3 / 4 }
            .maxByOrNull { it.width * it.height }
    }

    private fun publishGeometry() {
        val editor = editor ?: return
        if (editor.width <= 0 || editor.height <= 0) return
        val editorLocation = IntArray(2)
        editor.getLocationInWindow(editorLocation)
        val insets = editor.rootWindowInsets ?: decor.rootWindowInsets
        val top = topSurface?.geometry(editorLocation, insets) ?: return
        val bottom = bottomSurface?.geometry(editorLocation, insets) ?: return
        val statusBottom = ((insets?.getInsets(WindowInsets.Type.statusBars())?.top ?: 0) -
            editorLocation[1]).coerceAtLeast(0)
        val next = SelectionGeometry(
            headerHeightPx = topSurface?.bar?.height ?: 0,
            statusBottomPx = statusBottom,
            dark = topSurface?.dark == true,
            top = top,
            bottom = bottom,
        )
        if (next != geometry) {
            geometry = next
            sampler?.requestCaptureBurst(180L)
        }
    }

    private fun attachOverlay(editor: ViewGroup, source: View): Boolean = runCatching {
        val host = SelectionGlassHost(decor.context)
        val view = ComposeView(decor.context)
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeViewModelStoreOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        view.setParentCompositionContext(host.createLifecycleAwareWindowRecomposer(lifecycle = owner.lifecycle))
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        view.setContent {
            SelectionGlassOverlay(geometry = geometry, snapshot = snapshot)
        }
        host.addView(
            view,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        val params = when (editor) {
            is ConstraintLayout -> ConstraintLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ).apply {
                startToStart = ConstraintLayout.LayoutParams.PARENT_ID
                endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
                topToTop = ConstraintLayout.LayoutParams.PARENT_ID
                bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            }
            else -> ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        editor.addView(host, 0, params)
        overlay = host
        val editorLocation = IntArray(2)
        editor.getLocationInWindow(editorLocation)
        val sampler = ViewBackdropSampler(
            source = source,
            minimumCaptureIntervalMs = 48L,
            sampleScale = 0.34f,
        ) { snapshot = it }
        sampler.setNavigationBounds(
            ViewBackdropBounds(
                left = editorLocation[0],
                top = editorLocation[1],
                width = editor.width,
                height = editor.height,
            ),
        )
        this.sampler = sampler
        sampler.requestCaptureBurst(260L)
        true
    }.getOrElse { false }
}

private data class SelectionGeometry(
    val headerHeightPx: Int,
    val statusBottomPx: Int,
    val dark: Boolean,
    val top: SelectionPillGeometry?,
    val bottom: SelectionPillGeometry?,
)

private data class SelectionPillGeometry(
    val leftPx: Int,
    val topPx: Int,
    val widthPx: Int,
    val heightPx: Int,
    val enterOffsetPx: Int,
)

private class SelectionSurface(
    val bar: ViewGroup,
    private val anchor: View?,
    private val header: Boolean,
    val dark: Boolean,
    private val edgePx: Int,
    private val emptyHintId: Int,
) {
    private val density = bar.resources.displayMetrics.density
    private fun px(dp: Int) = (dp * density).roundToInt()
    private val originalBackground: Drawable? = bar.background
    private val divider: View? = (0 until bar.childCount).map(bar::getChildAt)
        .firstOrNull { it.javaClass == View::class.java && it.height in 1..px(1) }
    private val dividerAlpha: Float? = divider?.alpha
    private val originalTranslations = ArrayList<Pair<View, Float>>()
    private val emptyHint: TextView? = if (header || emptyHintId == 0) null else
        bar.findViewById<TextView>(emptyHintId)
    private val emptyHintBackground: Drawable? = emptyHint?.background

    init {
        bar.background = null
        divider?.alpha = 0f
        if (header) {
            for (index in 0 until bar.childCount) {
                val child = bar.getChildAt(index)
                if (child === divider || child !is ImageView || !child.isShown ||
                    child.width <= 0 || child.height <= 0) continue
                val centerX = child.left + child.width / 2
                val shift = when {
                    centerX < bar.width / 2 -> edgePx
                    centerX > bar.width / 2 -> -edgePx
                    else -> 0
                }
                if (shift != 0) {
                    originalTranslations.add(child to child.translationX)
                    child.translationX += shift
                }
            }
        } else {
            emptyHint?.background = null
        }
    }

    fun geometry(editorLocation: IntArray, insets: WindowInsets?): SelectionPillGeometry? {
        if (bar.width <= 0 || bar.height <= 0) return null
        val barLocation = IntArray(2)
        bar.getLocationInWindow(barLocation)
        val barLeft = barLocation[0] - editorLocation[0]
        val barTop = barLocation[1] - editorLocation[1]
        val left = barLeft + edgePx
        val width = (bar.width - edgePx * 2).coerceAtLeast(1)
        if (header) {
            val anchorView = anchor ?: visibleHeaderAnchor()
            val anchorLocation = IntArray(2)
            anchorView.getLocationInWindow(anchorLocation)
            val anchorTop = anchorLocation[1] - editorLocation[1]
            val anchorHeight = anchorView.height.coerceAtLeast(px(24))
            val statusTopWindow = insets?.getInsets(WindowInsets.Type.statusBars())?.top ?: 0
            val statusBottom = (statusTopWindow - editorLocation[1]).coerceAtLeast(0)
            val minTop = maxOf(anchorTop - px(4), statusBottom + px(2), barTop)
            val maxBottom = barTop + bar.height - px(2)
            val rawHeight = anchorHeight + px(8)
            val available = (maxBottom - minTop).coerceAtLeast(0)
            val height = if (available >= px(32)) minOf(rawHeight, available) else rawHeight
            val top = if (available >= px(32)) minTop else minTop.coerceAtMost(maxBottom - height)
            return SelectionPillGeometry(
                leftPx = left,
                topPx = top,
                widthPx = width,
                heightPx = height,
                enterOffsetPx = -px(12),
            )
        }
        val anchorView = anchor ?: return null
        val anchorLocation = IntArray(2)
        anchorView.getLocationInWindow(anchorLocation)
        val actionsTop = anchorLocation[1] - editorLocation[1]
        val height = (anchorView.height - px(16)).coerceAtLeast(px(48))
        return SelectionPillGeometry(
            leftPx = left,
            topPx = actionsTop,
            widthPx = width,
            heightPx = height,
            enterOffsetPx = px(16),
        )
    }

    private fun visibleHeaderAnchor(): View {
        val controls = (0 until bar.childCount).map(bar::getChildAt)
            .filter { it !== divider && it is ImageView && it.isShown && it.width > 0 && it.height > 0 }
        return controls.maxByOrNull { it.left + it.width } ?: bar
    }

    fun restore() {
        if (bar.background == null) bar.background = originalBackground
        if (dividerAlpha != null) divider?.alpha = dividerAlpha
        originalTranslations.forEach { (view, translation) -> view.translationX = translation }
        originalTranslations.clear()
        if (emptyHint != null && emptyHint.background == null) emptyHint.background = emptyHintBackground
    }
}

private class SelectionGlassHost(context: Context) : android.widget.FrameLayout(context) {
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean = false
    override fun onTouchEvent(event: MotionEvent): Boolean = false
}

@Composable
private fun SelectionGlassOverlay(
    geometry: SelectionGeometry?,
    snapshot: ViewBackdropSnapshot?,
) {
    val current = geometry ?: return
    val dark = current.dark
    val materialColors = remember(dark) { MhmPresetColors.material(dark) }
    val miuixColors = remember(dark, materialColors) { MhmPresetColors.miuix(materialColors, dark) }
    val backdrop = rememberLayerBackdrop()
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val enterProgress by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "mihome_selection_glass_enter",
    )
    MaterialTheme(colorScheme = materialColors) {
        MiuixTheme(colors = miuixColors) {
            CompositionLocalProvider(LocalAdvancedMaterialSpec provides navigationGlassMaterial()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    ViewBackdropLayer(snapshot, backdrop)
                    if (current.headerHeightPx > 0) {
                        val density = LocalDensity.current
                        val scrimColor = if (dark) Color.Black.copy(alpha = 0.9f) else
                            Color(0xFFF7F7F7).copy(alpha = 0.94f)
                        val safeFraction = if (current.headerHeightPx > 0) {
                            current.statusBottomPx.toFloat() / current.headerHeightPx.toFloat()
                        } else 0f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(with(density) { current.headerHeightPx.toDp() })
                                .drawBehind {
                                    val safe = safeFraction.coerceIn(0f, 1f)
                                    val stops = if (safe > 0.02f && safe < 0.98f) {
                                        arrayOf(
                                            0f to scrimColor,
                                            safe to scrimColor,
                                            1f to scrimColor.copy(alpha = 0f),
                                        )
                                    } else {
                                        arrayOf(0f to scrimColor, 1f to scrimColor.copy(alpha = 0f))
                                    }
                                    drawRect(brush = Brush.verticalGradient(colorStops = stops))
                                },
                        )
                    }
                    current.top?.let { pill ->
                        SelectionGlassPill(
                            rect = pill,
                            backdrop = snapshot?.let { backdrop },
                            progress = enterProgress,
                            isDark = dark,
                        )
                    }
                    current.bottom?.let { pill ->
                        SelectionGlassPill(
                            rect = pill,
                            backdrop = snapshot?.let { backdrop },
                            progress = enterProgress,
                            isDark = dark,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionGlassPill(
    rect: SelectionPillGeometry,
    backdrop: LayerBackdrop?,
    progress: Float,
    isDark: Boolean,
) {
    val density = LocalDensity.current
    val shape = Capsule()
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    rect.leftPx,
                    rect.topPx + (rect.enterOffsetPx * (1f - progress)).roundToInt(),
                )
            }
            .size(
                width = with(density) { rect.widthPx.toDp() },
                height = with(density) { rect.heightPx.toDp() },
            )
            .graphicsLayer { alpha = progress }
            .floatingNavigationShadow(shape = shape, isDark = isDark),
    ) {
        SoftGlassSurface(
            modifier = Modifier.fillMaxSize(),
            shape = shape,
            backdrop = backdrop,
        ) {}
    }
}
