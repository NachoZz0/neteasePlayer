package com.example.metingmusic.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * AndroidLiquidGlass Catalog 同款 LiquidSlider。
 *
 * 6dp 胶囊轨道 + 40×24dp 白色水滴滑块；按住时滑块以 spring 放大到 1.5 倍，
 * 白色表面渐隐为通透玻璃，左右滑动带速度形变，松手后弹性复位。
 * 原 demo 的 Backdrop 依赖已替换为项目内的 Compose 绘制，视觉与手势保持一致。
 */
@Composable
internal fun LiquidGlassSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    visibilityThreshold: Float = 0.01f
) {
    val dark = MaterialTheme.colorScheme.onBackground.luminance() > 0.5f
    val accent = MaterialTheme.colorScheme.primary
    val trackColor = if (dark) {
        Color(0xFF787880).copy(alpha = 0.36f)
    } else {
        Color(0xFF787878).copy(alpha = 0.20f)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidth = constraints.maxWidth
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        var didDrag by remember { mutableStateOf(false) }

        // 父级重组时会传入新的 value lambda；用 rememberUpdatedState 保持快照监听
        // 和拖动回调始终读取最新值，避免拖动过程中动画目标停留在初始值。
        val currentValue by rememberUpdatedState(value)
        val currentOnValueChange by rememberUpdatedState(onValueChange)
        val currentValueRange by rememberUpdatedState(valueRange)
        val currentTrackWidth by rememberUpdatedState(trackWidth)
        val currentIsLtr by rememberUpdatedState(isLtr)
        val dragAnimationHolder = remember { arrayOfNulls<LiquidDragAnimation>(1) }

        val dragAnimation = remember(animationScope) {
            LiquidDragAnimation(
                animationScope = animationScope,
                initialValue = currentValue().coerceIn(valueRange),
                valueRange = valueRange,
                visibilityThreshold = visibilityThreshold,
                initialScale = 1f,
                pressedScale = 1.5f,
                onDragStarted = { didDrag = false },
                onDragStopped = {
                    if (didDrag) currentOnValueChange(targetValue)
                },
                onDrag = { _, dragAmount ->
                    if (!didDrag) didDrag = abs(dragAmount.x) > 0.1f
                    val range = currentValueRange
                    val span = range.endInclusive - range.start
                    val delta = span * (dragAmount.x / currentTrackWidth.coerceAtLeast(1))
                    val next = if (currentIsLtr) targetValue + delta else targetValue - delta
                    val clamped = next.coerceIn(range)
                    // 立即推进内部动画目标，再同步外部状态，连续触摸事件不会丢位移。
                    dragAnimationHolder[0]?.updateValue(clamped)
                    currentOnValueChange(clamped)
                }
            )
        }.also { dragAnimationHolder[0] = it }

        LaunchedEffect(dragAnimation) {
            snapshotFlow { currentValue() }.collectLatest { latest ->
                if (abs(dragAnimation.targetValue - latest) > visibilityThreshold) {
                    dragAnimation.updateValue(latest)
                }
            }
        }

        // 轨道：透明 24dp 点击区 + 6dp 可见胶囊轨道 + 主题色进度填充。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .then(
                    if (enabled) {
                        Modifier.pointerInput(animationScope, trackWidth, valueRange, isLtr) {
                            detectTapGestures { position ->
                                val span = valueRange.endInclusive - valueRange.start
                                val fraction = (position.x / trackWidth.coerceAtLeast(1))
                                    .fastCoerceIn(0f, 1f)
                                val target = if (isLtr) {
                                    valueRange.start + span * fraction
                                } else {
                                    valueRange.endInclusive - span * fraction
                                }
                                dragAnimation.animateToValue(target)
                                onValueChange(target)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(LiquidGlassCapsuleShape)
                    .background(trackColor)
            ) {
                Box(
                    modifier = Modifier
                        .clip(LiquidGlassCapsuleShape)
                        .background(accent)
                        .height(6.dp)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val width = (constraints.maxWidth *
                                dragAnimation.progress.fastCoerceIn(0f, 1f)).roundToInt()
                            layout(width, placeable.height) {
                                placeable.place(0, 0)
                            }
                        }
                )
            }
        }

        // 滑块：白色胶囊；按压后放大并渐变为半透明玻璃，带速度形变与高光。
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val progress = dragAnimation.progress.fastCoerceIn(0f, 1f)
                    translationX =
                        (-size.width / 2f + trackWidth * progress)
                            .fastCoerceIn(-size.width / 4f, trackWidth - size.width * 3f / 4f) *
                            if (isLtr) 1f else -1f

                    scaleX = dragAnimation.scaleX
                    scaleY = dragAnimation.scaleY
                    val velocity = dragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    shadowElevation = 2.dp.toPx()
                    shape = LiquidGlassCapsuleShape
                }
                .then(if (enabled) dragAnimation.modifier else Modifier)
                .drawBehind {
                    val press = dragAnimation.pressProgress.fastCoerceIn(0f, 1f)
                    val radius = CornerRadius(size.height / 2f)
                    val stroke = 0.8.dp.toPx()
                    val inset = stroke / 2f
                    val innerRadius = CornerRadius(((size.height - stroke) / 2f).coerceAtLeast(0f))

                    // demo 的 onDrawSurface：静止时纯白，按压时渐隐露出玻璃。
                    if (press < 0.999f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 1f - press),
                            cornerRadius = radius
                        )
                    }

                    if (press > 0.001f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.White.copy(alpha = 0.36f * press),
                                    0.48f to Color.White.copy(alpha = 0.10f * press),
                                    1f to Color.White.copy(alpha = 0.22f * press)
                                )
                            ),
                            cornerRadius = radius
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0f to Color.White.copy(alpha = 0.34f * press),
                                    0.5f to Color.White.copy(alpha = 0.08f * press),
                                    1f to Color.Transparent
                                ),
                                center = Offset(size.width * 0.36f, size.height * 0.06f),
                                radius = size.width * 0.62f
                            )
                        )
                    }

                    // 轮廓高光：静止时轻描边，按压时成为明显玻璃边缘。
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to if (press > 0.001f) {
                                    Color.White.copy(alpha = 0.58f + 0.30f * press)
                                } else {
                                    Color.Black.copy(alpha = 0.08f)
                                },
                                0.55f to if (press > 0.001f) {
                                    Color.White.copy(alpha = 0.16f)
                                } else {
                                    Color.Black.copy(alpha = 0.05f)
                                },
                                1f to if (press > 0.001f) {
                                    accent.copy(alpha = 0.24f)
                                } else {
                                    Color.Black.copy(alpha = 0.10f)
                                }
                            )
                        ),
                        topLeft = Offset(inset, inset),
                        size = Size(
                            (size.width - stroke).coerceAtLeast(0f),
                            (size.height - stroke).coerceAtLeast(0f)
                        ),
                        cornerRadius = innerRadius,
                        style = Stroke(width = stroke)
                    )

                    // demo 的 InnerShadow：按压时下缘出现柔和内阴影。
                    if (press > 0.01f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.6f to Color.Black.copy(alpha = 0.02f * press),
                                    1f to Color.Black.copy(alpha = 0.18f * press)
                                )
                            ),
                            topLeft = Offset(inset, inset),
                            size = Size(
                                (size.width - stroke * 2f).coerceAtLeast(0f),
                                (size.height - stroke * 2f).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(
                                ((size.height - stroke * 2f) / 2f).coerceAtLeast(0f)
                            ),
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                    }
                }
                .size(40.dp, 24.dp)
        )
    }
}
