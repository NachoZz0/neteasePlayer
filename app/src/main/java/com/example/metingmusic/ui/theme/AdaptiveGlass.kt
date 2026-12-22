package com.example.metingmusic.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Rect
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Adaptive Luminance Glass（参考 AndroidLiquidGlass Demo → Experiments →
 * Adaptive luminance glass，Apache-2.0）。
 *
 * 根节点在二级菜单打开期间把页面以 50% 分辨率录进 GraphicsLayer；每个玻璃菜单再
 * 截取自身背后的区域缩成 5×5 像素计算平均亮度，并按 Demo 公式驱动：
 * - 明亮背景：提高 brightness、降低 contrast、增强 blur → 深色文字；
 * - 暗背景：不压暗到负值、保留背景透出 → 白色文字。
 * 同一套玻璃因此在亮色背景图、暗色背景图、封面和纯色页面上都能保持可读。
 */

@Stable
internal class AdaptiveGlassHostState(
    val layer: GraphicsLayer,
    val layerScale: Float = 0.5f
) {
    var activeRequests by mutableIntStateOf(0)
        private set
    var rootOriginOnScreen by mutableStateOf(Offset.Zero)
    var layerRevision by mutableIntStateOf(0)
        private set
    var recordingGeneration by mutableIntStateOf(0)
        private set

    fun markLayerRecorded() {
        layerRevision++
    }

    fun acquire() {
        activeRequests++
        // 一个菜单替换另一个菜单时 activeRequests 可能净变化为 0，
        // 但新弹层仍需强制录制一帧，不能复用上一个弹层的采样结果。
        recordingGeneration++
    }

    fun release() {
        activeRequests = (activeRequests - 1).coerceAtLeast(0)
    }
}

internal val LocalAdaptiveGlassHost =
    staticCompositionLocalOf<AdaptiveGlassHostState?> { null }

private class AdaptiveLayerRecordGate {
    var frameCount = 0
    var hasRecorded = false
    var recordedGeneration = -1
}

/** 应用根部的录制宿主；只有二级菜单打开时才录制，关闭时没有额外整屏开销。 */
@Composable
internal fun AdaptiveGlassMenuHost(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val layer = rememberGraphicsLayer()
    val state = remember(layer) { AdaptiveGlassHostState(layer) }
    val gate = remember(enabled) { AdaptiveLayerRecordGate() }
    val active = enabled && state.activeRequests > 0
    val recordingGeneration = state.recordingGeneration

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { state.rootOriginOnScreen = it.positionOnScreen() }
            .drawWithContent {
                if (active) {
                    gate.frameCount++
                    if (
                        !gate.hasRecorded ||
                        gate.recordedGeneration != recordingGeneration ||
                        gate.frameCount >= 30
                    ) {
                        val layerWidth = (size.width * state.layerScale)
                            .roundToInt()
                            .coerceAtLeast(1)
                        val layerHeight = (size.height * state.layerScale)
                            .roundToInt()
                            .coerceAtLeast(1)
                        layer.record(size = IntSize(layerWidth, layerHeight)) {
                            withTransform({
                                scale(
                                    scaleX = state.layerScale,
                                    scaleY = state.layerScale,
                                    pivot = Offset.Zero
                                )
                            }) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        gate.frameCount = 0
                        gate.hasRecorded = true
                        gate.recordedGeneration = recordingGeneration
                        state.markLayerRecorded()
                    }
                } else {
                    gate.frameCount = 0
                    gate.hasRecorded = false
                    gate.recordedGeneration = -1
                }
                drawContent()
            }
    ) {
        CompositionLocalProvider(
            LocalAdaptiveGlassHost provides state.takeIf { enabled },
            content = content
        )
    }
}

@Composable
internal fun AdaptiveLiquidGlassSurface(
    modifier: Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    cornerRadiusDp: Dp = 28.dp,
    elevation: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val host = LocalAdaptiveGlassHost.current
    DisposableEffect(host) {
        host?.acquire()
        onDispose { host?.release() }
    }

    if (host == null) {
        Box(
            modifier = modifier
                .shadow(elevation, shape, clip = false)
                .clip(shape)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.surface)
            )
            content()
        }
        return
    }

    var originOnScreen by remember { mutableStateOf(Offset.Zero) }
    var nodeSize by remember { mutableStateOf(IntSize.Zero) }
    val initialLuminance =
        if (MaterialTheme.colorScheme.onBackground.luminance() > 0.5f) 0.2f else 0.8f
    var averageLuminance by remember { mutableFloatStateOf(initialLuminance) }

    LaunchedEffect(host) {
        var sampledRevision = -1
        var sampledOrigin = Offset.Unspecified
        var sampledSize = IntSize.Zero
        while (isActive) {
            val revision = host.layerRevision
            val origin = originOnScreen
            val size = nodeSize
            val needsSample = revision > 0 && (
                revision != sampledRevision ||
                    origin != sampledOrigin ||
                    size != sampledSize
                )
            if (needsSample) {
                sampleAverageLuminance(host, origin, size)?.let { value ->
                    // 量化到 5% 档位，避免背景细微变化频繁重建 RenderEffect。
                    averageLuminance = (value * 20f).roundToInt() / 20f
                    sampledRevision = revision
                    sampledOrigin = origin
                    sampledSize = size
                }
            }
            delay(260)
        }
    }

    val brightTarget = averageLuminance > 0.5f
    val targetForeground = if (brightTarget) Color.Black else Color.White
    val foreground by animateColorAsState(
        targetValue = targetForeground,
        animationSpec = tween(520),
        label = "adaptive-glass-foreground"
    )
    val animatedLuminance by animateFloatAsState(
        targetValue = averageLuminance,
        animationSpec = tween(560),
        label = "adaptive-glass-luminance"
    )
    val effectLuminance = ((animatedLuminance * 10f).roundToInt() / 10f)
        .coerceIn(0f, 1f)

    val baseScheme = MaterialTheme.colorScheme
    val glassScheme = remember(baseScheme, foreground, brightTarget) {
        // 表单控件会继续用 .copy(alpha = 0.7f) 等方式从这些槽位取值，
        // 因此这里放适合亮/暗玻璃的实色中性表面，而不是半透明前景色。
        val adaptiveSurface =
            if (brightTarget) Color(0xFFFFFFFF) else Color(0xFF151A20)
        val adaptiveSurfaceVariant =
            if (brightTarget) Color(0xFFD9DEE4) else Color(0xFF343C46)
        val adaptiveSurfaceContainer =
            if (brightTarget) Color(0xFFD5DBE1) else Color(0xFF293039)
        val adaptiveSurfaceHigh =
            if (brightTarget) Color(0xFFE1E5EA) else Color(0xFF39414B)
        val adaptiveSurfaceLow =
            if (brightTarget) Color(0xFFE8ECF0) else Color(0xFF20262D)
        val adaptiveSurfaceHighest =
            if (brightTarget) Color(0xFFCCD3DA) else Color(0xFF3E4752)
        baseScheme.copy(
            onSurface = foreground,
            onBackground = foreground,
            onSurfaceVariant = foreground.copy(alpha = 0.68f),
            outline = foreground.copy(alpha = 0.46f),
            outlineVariant = foreground.copy(alpha = 0.20f),
            surface = adaptiveSurface,
            surfaceVariant = adaptiveSurfaceVariant,
            surfaceContainer = adaptiveSurfaceContainer,
            surfaceContainerHigh = adaptiveSurfaceHigh,
            surfaceContainerLow = adaptiveSurfaceLow,
            surfaceContainerHighest = adaptiveSurfaceHighest
        )
    }

    val shadowColor = Color.Black.copy(alpha = 0.34f)
    Box(
        modifier = modifier
            .onGloballyPositioned {
                originOnScreen = it.positionOnScreen()
                nodeSize = it.size
            }
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
    ) {
        AdaptiveGlassBackdrop(
            host = host,
            luminance = effectLuminance,
            nodeOriginOnScreen = originOnScreen,
            shape = shape,
            cornerRadiusDp = cornerRadiusDp,
            modifier = Modifier.matchParentSize()
        )
        AdaptiveGlassMaterial(
            luminance = effectLuminance,
            cornerRadiusDp = cornerRadiusDp,
            modifier = Modifier.matchParentSize()
        )
        CompositionLocalProvider(LocalContentColor provides foreground) {
            MaterialTheme(colorScheme = glassScheme) {
                content()
            }
        }
    }
}

@Composable
private fun AdaptiveGlassBackdrop(
    host: AdaptiveGlassHostState,
    luminance: Float,
    nodeOriginOnScreen: Offset,
    shape: Shape,
    cornerRadiusDp: Dp,
    modifier: Modifier
) {
    val curve = (luminance * 2f - 1f).let { sign(it) * it * it }
    val brightness = if (curve > 0f) {
        lerp(0.1f, 0.5f, curve)
    } else {
        // Demo 在暗部会降到 -0.2，导致深色页面像素被截断成纯黑；
        // 这里只把亮度下限钳到 0，保持原玻璃叠层与背景透出效果。
        lerp(0.1f, 0f, -curve).coerceAtLeast(0f)
    }
    val contrast = if (curve > 0f) lerp(1f, 0f, curve) else 1f
    val blurDp = if (curve > 0f) {
        lerp(8f, 16f, curve)
    } else {
        lerp(8f, 2f, -curve)
    }
    val effectCache = remember { LiquidGlassEffectCache() }

    Box(
        modifier = modifier.graphicsLayer {
            this.shape = shape
            clip = true
            compositingStrategy = CompositingStrategy.Offscreen
            // 与 Demo 的 Dialog/Adaptive glass 同一量级；大尺寸菜单限制到 48dp，
            // 避免大面积 AGSL 位移在低端 GPU 上造成合成压力。
            val lensAmountPx = min(
                min(size.width, size.height) / 2f,
                48.dp.toPx()
            )
            renderEffect = effectCache.effectFor(
                size = size,
                blurPx = blurDp.dp.toPx(),
                refractionHeightPx = 24.dp.toPx(),
                refractionAmountPx = lensAmountPx,
                vibrancySaturation = 1.5f,
                chromaticAberration = false,
                cornerRadiusPx = cornerRadiusDp.toPx(),
                brightness = brightness,
                contrast = contrast,
                depthEffect = true
            )?.asComposeRenderEffect()
        }
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val root = host.rootOriginOnScreen
                    val offsetX = root.x - nodeOriginOnScreen.x
                    val offsetY = root.y - nodeOriginOnScreen.y
                    val invScale = 1f / host.layerScale
                    withTransform({
                        translate(left = offsetX, top = offsetY)
                        scale(scaleX = invScale, scaleY = invScale, pivot = Offset.Zero)
                    }) {
                        drawLayer(host.layer)
                    }
                }
        )
    }
}

@Composable
private fun AdaptiveGlassMaterial(
    luminance: Float,
    cornerRadiusDp: Dp,
    modifier: Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val bright = luminance > 0.5f
    Box(
        modifier = modifier.drawBehind {
            val radius = CornerRadius(cornerRadiusDp.toPx())
            val stroke = 1.dp.toPx()
            val inset = 1.7.dp.toPx()

            // 亮背景加白雾；暗背景仅保留无色透明薄雾，不压黑、不添加有色基底。
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colorStops = if (bright) {
                        arrayOf(
                            0f to Color.White.copy(alpha = 0.34f),
                            0.48f to Color.White.copy(alpha = 0.13f),
                            1f to accent.copy(alpha = 0.045f)
                        )
                    } else {
                        // 保持上一版透明玻璃风格；仅去掉会压成黑块的黑色叠层，
                        // 用无色薄雾保留玻璃边界与背景透出，不引入有色基底。
                        arrayOf(
                            0f to Color.White.copy(alpha = 0.20f),
                            0.52f to Color.White.copy(alpha = 0.14f),
                            1f to Color.White.copy(alpha = 0.12f)
                        )
                    }
                ),
                cornerRadius = radius
            )

            // 顶部斜向环境高光。
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = if (bright) 0.30f else 0.18f),
                        0.45f to Color.White.copy(alpha = 0.05f),
                        1f to Color.Transparent
                    ),
                    center = Offset(size.width * 0.16f, -size.height * 0.05f),
                    radius = size.width * 0.72f
                )
            )

            // Demo 的 Highlight.Plain：明亮干净的一圈折光边。
            drawRoundRect(
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = if (bright) 0.78f else 0.58f),
                        0.35f to Color.White.copy(alpha = 0.22f),
                        0.68f to Color.White.copy(alpha = 0.04f),
                        1f to Color.Black.copy(alpha = if (bright) 0.14f else 0.32f)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                ),
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size(
                    (size.width - stroke).coerceAtLeast(0f),
                    (size.height - stroke).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius((cornerRadiusDp.toPx() - stroke / 2f).coerceAtLeast(0f)),
                style = Stroke(width = stroke)
            )

            drawRoundRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (bright) 0.44f else 0.30f),
                    0.42f to Color.White.copy(alpha = 0.03f),
                    1f to Color.Transparent
                ),
                topLeft = Offset(inset, inset),
                size = Size(
                    (size.width - inset * 2f).coerceAtLeast(0f),
                    (size.height - inset * 2f).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius((cornerRadiusDp.toPx() - inset).coerceAtLeast(0f)),
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
    )
}

private suspend fun sampleAverageLuminance(
    host: AdaptiveGlassHostState,
    nodeOriginOnScreen: Offset,
    nodeSize: IntSize
): Float? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    if (nodeSize.width <= 0 || nodeSize.height <= 0) return null
    if (host.layer.size.width <= 0 || host.layer.size.height <= 0) return null

    val image = runCatching { host.layer.toImageBitmap() }.getOrNull() ?: return null
    val source = image.asAndroidBitmap()
    // GraphicsLayer 快照可能是 HARDWARE Bitmap；先复制为软件 ARGB_8888，
    // 才能安全地用 CPU Canvas 缩成 5×5（同时兼容软件渲染模拟器）。
    val software = runCatching {
        source.copy(Bitmap.Config.ARGB_8888, false)
    }.getOrNull()
    if (software == null) {
        runCatching { source.recycle() }
        return null
    }
    val thumb = Bitmap.createBitmap(5, 5, Bitmap.Config.ARGB_8888)
    return try {
        val scale = host.layerScale
        val root = host.rootOriginOnScreen
        // 弹层刚进入组合时坐标可能仍在屏幕外（例如 y == 屏幕高度）；
        // 此时必须等待 onGloballyPositioned 更新，不能裁到边缘黑行并把亮度缓存为 0。
        val left = floor((nodeOriginOnScreen.x - root.x) * scale).toInt()
        val top = floor((nodeOriginOnScreen.y - root.y) * scale).toInt()
        val right = ceil(
            (nodeOriginOnScreen.x - root.x + nodeSize.width) * scale
        ).toInt()
        val bottom = ceil(
            (nodeOriginOnScreen.y - root.y + nodeSize.height) * scale
        ).toInt()

        val safeLeft = left.coerceIn(0, source.width)
        val safeTop = top.coerceIn(0, source.height)
        val safeRight = right.coerceIn(0, source.width)
        val safeBottom = bottom.coerceIn(0, source.height)
        if (safeRight <= safeLeft || safeBottom <= safeTop) return null

        val canvas = AndroidCanvas(thumb)
        canvas.drawBitmap(
            software,
            Rect(safeLeft, safeTop, safeRight, safeBottom),
            Rect(0, 0, 5, 5),
            AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG)
        )

        val buffer = IntArray(25)
        thumb.getPixels(buffer, 0, 5, 0, 0, 5, 5)
        var total = 0f
        for (argb in buffer) {
            val r = (argb shr 16 and 0xFF) / 255f
            val g = (argb shr 8 and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            total += 0.2126f * r + 0.7152f * g + 0.0722f * b
        }
        total / buffer.size.toFloat()
    } finally {
        runCatching { thumb.recycle() }
        runCatching { software.recycle() }
        runCatching { source.recycle() }
    }
}

/** 二级菜单底部弹层：开启设置时使用自适应亮度液态玻璃；关闭时保持原 Material 样式。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdaptiveGlassModalBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val adaptive = LocalAppearance.current.adaptiveGlassMenus && rememberGlassSupported()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    if (!adaptive) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            content = content
        )
        return
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shape = RectangleShape,
        dragHandle = null,
        scrimColor = Color.Black.copy(alpha = 0.28f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
        ) {
            AdaptiveLiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                cornerRadiusDp = 28.dp,
                elevation = 24.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AdaptiveSheetDragHandle()
                    content()
                }
            }
        }
    }
}

@Composable
private fun AdaptiveSheetDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(32.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(LocalContentColor.current.copy(alpha = 0.34f))
        )
    }
}

/** 二级菜单对话框：自适应亮度液态玻璃容器，保留 Material 对话框的布局与按钮顺序。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdaptiveGlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null
) {
    val adaptive = LocalAppearance.current.adaptiveGlassMenus && rememberGlassSupported()
    if (!adaptive) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text
        )
        return
    }

    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            AdaptiveLiquidGlassSurface(
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 560.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                cornerRadiusDp = 28.dp,
                elevation = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            icon()
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    if (title != null) {
                        ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                            title()
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    if (text != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                        ) {
                            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                text()
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (dismissButton != null) {
                            dismissButton()
                            Spacer(Modifier.width(8.dp))
                        }
                        confirmButton()
                    }
                }
            }
        }
    }
}
