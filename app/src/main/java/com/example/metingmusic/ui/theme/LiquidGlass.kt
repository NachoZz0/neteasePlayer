package com.example.metingmusic.ui.theme

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toAndroidTileMode
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * iOS 26 Liquid Glass 底栏材质，按 Kyant0/AndroidLiquidGlass 的 catalog demo 重写：
 * - 外层容器 = 实时 backdrop + vibrancy + 8dp blur + 24dp 边缘折射；
 * - 选中胶囊 = 屏幕 backdrop + 强调色标签层组合而成的第二层 backdrop，
 *   并在按压/拖动时叠加 10dp/14dp 色散折射、高光、阴影与内阴影；
 * - 所有 RenderEffect 都按尺寸与参数缓存，避免动画帧重复编译 AGSL。
 *
 * 着色器与核心合成思路来自
 * https://github.com/Kyant0/AndroidLiquidGlass （Apache-2.0），
 * 已适配本项目的 Compose 1.7 / Kotlin 2.0 构建环境。
 */

internal val LiquidGlassCapsuleShape = RoundedCornerShape(percent = 50)

/** 外层液态玻璃容器（导航胶囊 / 迷你播放胶囊）。 */
@Composable
internal fun LiquidGlassPanel(
    modifier: Modifier,
    backdropLayer: GraphicsLayer?,
    blurRadiusDp: Float,
    glassSupported: Boolean,
    refractionHeightDp: Dp = 35.dp,
    refractionAmountDp: Dp = 30.dp,
    elevation: Dp = 12.dp,
    shape: Shape = LiquidGlassCapsuleShape,
    cornerRadiusDp: Dp? = null,
    highlightOverlayModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val dark = MaterialTheme.colorScheme.onBackground.luminance() > 0.5f
    val shadowColor = Color.Black.copy(alpha = if (dark) 0.34f else 0.16f)
    val hasEffect = glassSupported &&
        backdropLayer != null &&
        (blurRadiusDp > 0f ||
            (refractionHeightDp > 0.dp && refractionAmountDp > 0.dp))

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
    ) {
        LiquidGlassBackdropSurface(
            layer = backdropLayer.takeIf { hasEffect },
            blurRadiusDp = blurRadiusDp,
            glassSupported = glassSupported,
            refractionHeightDp = refractionHeightDp,
            refractionAmountDp = refractionAmountDp,
            dark = dark,
            shape = shape,
            cornerRadiusDp = cornerRadiusDp,
            modifier = Modifier.matchParentSize()
        )
        LiquidGlassMaterial(
            dark = dark,
            hasRealBackdrop = hasEffect,
            cornerRadiusDp = cornerRadiusDp,
            modifier = Modifier.matchParentSize()
        )
        // 交互高光位于玻璃表面之上、文字图标之下。
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(highlightOverlayModifier)
        )
        content()
    }
}

@Composable
private fun LiquidGlassBackdropSurface(
    layer: GraphicsLayer?,
    blurRadiusDp: Float,
    glassSupported: Boolean,
    refractionHeightDp: Dp,
    refractionAmountDp: Dp,
    dark: Boolean,
    shape: Shape,
    cornerRadiusDp: Dp?,
    modifier: Modifier
) {
    if (!glassSupported || layer == null) {
        Box(
            modifier = modifier.background(
                if (dark) Color(0xFF11151C).copy(alpha = 0.76f)
                else Color(0xFFF5F8FC).copy(alpha = 0.76f)
            )
        )
        return
    }

    var origin by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val blurPx = with(density) { blurRadiusDp.dp.toPx() }
    val refractionHeightPx = with(density) { refractionHeightDp.toPx() }
    val refractionAmountPx = with(density) { refractionAmountDp.toPx() }
    val effectCache = remember { LiquidGlassEffectCache() }

    Box(
        modifier = modifier
            .onGloballyPositioned { origin = it.positionInRoot() }
            .graphicsLayer {
                this.shape = shape
                clip = true
                compositingStrategy = CompositingStrategy.Offscreen
                val resolvedCornerRadius = cornerRadiusDp?.toPx()
                    ?: (min(size.width, size.height) / 2f)
                renderEffect = effectCache.effectFor(
                    size = size,
                    blurPx = blurPx,
                    refractionHeightPx = refractionHeightPx,
                    refractionAmountPx = refractionAmountPx,
                    vibrancySaturation = 1.5f,
                    chromaticAberration = false,
                    cornerRadiusPx = resolvedCornerRadius
                )?.asComposeRenderEffect()
            }
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    translate(left = -origin.x, top = -origin.y) {
                        drawLayer(layer)
                    }
                }
        )
    }
}

/**
 * 选中胶囊的组合 backdrop。
 *
 * 与 demo 的 `rememberCombinedBackdrop(backdrop, tabsBackdrop)` 等价：
 * 先把屏幕真实内容画到胶囊坐标，再把带强调色的标签层按当前滑动位置叠上去，
 * 再给选中胶囊本身保留一层轻微模糊，并在按压/拖动时叠加色散折射。
 */
@Composable
internal fun LiquidGlassSelectionBackdrop(
    modifier: Modifier,
    mainBackdropLayer: GraphicsLayer?,
    tabsBackdropLayer: GraphicsLayer,
    glassSupported: Boolean,
    panelOrigin: Offset,
    indicatorPosition: () -> Float,
    panelOffsetPx: () -> Float,
    tabWidthPx: Float,
    tabsContentWidthPx: Float,
    panelWidthPx: Float,
    paddingPx: Float,
    isLtr: Boolean,
    pressProgress: () -> Float,
    dark: Boolean
) {
    if (!glassSupported || mainBackdropLayer == null) {
        Box(
            modifier = modifier.background(
                if (dark) Color.White.copy(alpha = 0.10f)
                else Color.Black.copy(alpha = 0.06f)
            )
        )
        return
    }

    val density = LocalDensity.current
    val selectionBlurPx = with(density) { 2.dp.toPx() }
    val pressRefractionHeightPx = with(density) { 10.dp.toPx() }
    val pressRefractionAmountPx = with(density) { 14.dp.toPx() }
    val effectCache = remember { LiquidGlassEffectCache() }

    Box(modifier = modifier) {
        // 只对屏幕 backdrop 做轻微模糊/按压折射，保证强调色图标和文字保持清晰。
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    shape = LiquidGlassCapsuleShape
                    clip = true
                    compositingStrategy = CompositingStrategy.Offscreen
                    val press = pressProgress().coerceIn(0f, 1.2f)
                    renderEffect = effectCache.effectFor(
                        size = size,
                        blurPx = selectionBlurPx,
                        refractionHeightPx = pressRefractionHeightPx * press,
                        refractionAmountPx = pressRefractionAmountPx * press,
                        vibrancySaturation = 1f,
                        chromaticAberration = true
                    )?.asComposeRenderEffect()
                }
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val position = indicatorPosition()
                        val xInPanel = if (isLtr) {
                            paddingPx + position * tabWidthPx + panelOffsetPx()
                        } else {
                            panelWidthPx - paddingPx - (position + 1f) * tabWidthPx + panelOffsetPx()
                        }
                        val x = panelOrigin.x + xInPanel
                        val y = panelOrigin.y + paddingPx
                        translate(left = -x, top = -y) {
                            drawLayer(mainBackdropLayer)
                        }
                    }
            )
        }

        // 强调色标签层不参与模糊，选中态文字和图标始终锐利。
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val position = indicatorPosition()
                    val tabSampleX = if (isLtr) {
                        -position * tabWidthPx
                    } else {
                        -(tabsContentWidthPx - (position + 1f) * tabWidthPx)
                    }
                    translate(left = tabSampleX) {
                        drawLayer(tabsBackdropLayer)
                    }
                }
        )
    }
}

/** 选中胶囊表面层：静止时的轻微压暗与按压时的内阴影/高光反馈。 */
@Composable
internal fun LiquidGlassSelectionMaterial(
    modifier: Modifier,
    dark: Boolean,
    pressProgress: () -> Float
) {
    Box(
        modifier = modifier.drawBehind {
            val press = pressProgress().coerceIn(0f, 1.2f)
            val rest = (1f - press).coerceIn(0f, 1f)
            val radius = CornerRadius(size.height / 2f)

            // demo 的 onDrawSurface：静止时黑/白 10%，按压时叠 3% 暗面。
            drawRoundRect(
                color = if (dark) {
                    Color.White.copy(alpha = 0.10f * rest)
                } else {
                    Color.Black.copy(alpha = 0.10f * rest)
                },
                cornerRadius = radius
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.03f * press),
                cornerRadius = radius
            )

            val stroke = 1.dp.toPx()
            val inset = stroke / 2f
            val innerRadius = CornerRadius(((size.height - stroke) / 2f).coerceAtLeast(0f))

            // 默认高光描边：静止即存在，按压时进一步增强。
            drawRoundRect(
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = if (dark) 0.46f + 0.24f * press else 0.70f + 0.20f * press),
                        0.35f to Color.White.copy(alpha = 0.12f + 0.15f * press),
                        0.68f to Color.White.copy(alpha = 0.02f),
                        1f to Color.Black.copy(alpha = if (dark) 0.18f + 0.18f * press else 0.08f + 0.14f * press)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                ),
                topLeft = Offset(inset, inset),
                size = Size(
                    (size.width - stroke).coerceAtLeast(0f),
                    (size.height - stroke).coerceAtLeast(0f)
                ),
                cornerRadius = innerRadius,
                style = Stroke(width = stroke)
            )

            // InnerShadow：按压时下缘出现柔和内阴影，让胶囊像被手指压下。
            if (press > 0.01f) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.02f * press),
                            1f to Color.Black.copy(alpha = 0.22f * press)
                        )
                    ),
                    topLeft = Offset(inset, inset),
                    size = Size(
                        (size.width - stroke).coerceAtLeast(0f),
                        (size.height - stroke).coerceAtLeast(0f)
                    ),
                    cornerRadius = innerRadius,
                    style = Stroke(width = 2.2.dp.toPx())
                )
            }
        }
    )
}

@Composable
private fun LiquidGlassMaterial(
    dark: Boolean,
    hasRealBackdrop: Boolean,
    cornerRadiusDp: Dp?,
    modifier: Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier.drawBehind {
            val baseRadius = cornerRadiusDp?.toPx() ?: (size.height / 2f)
            val surfaceRadius = CornerRadius(baseRadius)
            val stroke = 1.dp.toPx()
            val inset = 2.dp.toPx()

            if (hasRealBackdrop) {
                // 原 demo 的 containerColor：浅色 #FAFAFA 40%，深色 #121212 40%。
                drawRoundRect(
                    color = if (dark) Color(0xFF121212).copy(alpha = 0.40f)
                    else Color(0xFFFAFAFA).copy(alpha = 0.40f),
                    cornerRadius = surfaceRadius
                )
                // 很轻的一层顶部环境光，不遮蔽 backdrop 的饱和色彩。
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to Color.White.copy(alpha = if (dark) 0.10f else 0.16f),
                            0.5f to Color.White.copy(alpha = 0.025f),
                            1f to Color.Transparent
                        ),
                        center = Offset(size.width * 0.16f, -size.height * 0.08f),
                        radius = size.width * 0.72f
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.72f to Color.Transparent,
                        1f to accent.copy(alpha = if (dark) 0.055f else 0.035f)
                    )
                )
            } else {
                // 设备不支持 / 效果关闭：保留更实的玻璃底，确保文字可读。
                val top = if (dark) Color(0xFF91A7C2).copy(alpha = 0.26f)
                else Color.White.copy(alpha = 0.62f)
                val middle = if (dark) Color(0xFF18212D).copy(alpha = 0.25f)
                else Color(0xFFF8FBFF).copy(alpha = 0.24f)
                val bottom = if (dark) Color(0xFF03060A).copy(alpha = 0.48f)
                else Color(0xFFD8E5F3).copy(alpha = 0.38f)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0f to top,
                        0.46f to middle,
                        1f to bottom
                    ),
                    cornerRadius = surfaceRadius
                )
            }

            // 顶部/斜角高光描边，对应 demo 的 Highlight.Default。
            drawRoundRect(
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to Color.White.copy(alpha = if (dark) 0.66f else 0.92f),
                        0.22f to Color.White.copy(alpha = if (dark) 0.28f else 0.50f),
                        0.48f to Color.White.copy(alpha = 0.06f),
                        0.78f to Color.Black.copy(alpha = if (dark) 0.20f else 0.07f),
                        1f to Color.Black.copy(alpha = if (dark) 0.44f else 0.19f)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                ),
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size(
                    (size.width - stroke).coerceAtLeast(0f),
                    (size.height - stroke).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius((baseRadius - stroke / 2f).coerceAtLeast(0f)),
                style = Stroke(width = stroke)
            )

            // 顶部内发光。
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (dark) 0.36f else 0.60f),
                    0.38f to Color.White.copy(alpha = 0.025f),
                    1f to Color.Transparent
                ),
                topLeft = Offset(inset, inset),
                size = Size(
                    (size.width - inset * 2f).coerceAtLeast(0f),
                    (size.height - inset * 2f).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius((baseRadius - inset).coerceAtLeast(0f)),
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
    )
}

private data class LiquidGlassEffectKey(
    val width: Float,
    val height: Float,
    val blurPx: Float,
    val refractionHeightPx: Float,
    val refractionAmountPx: Float,
    val vibrancySaturation: Float,
    val chromaticAberration: Boolean,
    val cornerRadiusPx: Float,
    val brightness: Float,
    val contrast: Float,
    val depthEffect: Boolean
)

/** 只在尺寸 / 效果参数变化时重建 effect，动画帧不会反复编译着色器。 */
internal class LiquidGlassEffectCache {
    private var key: LiquidGlassEffectKey? = null
    private var cached: RenderEffect? = null

    fun effectFor(
        size: Size,
        blurPx: Float,
        refractionHeightPx: Float,
        refractionAmountPx: Float,
        vibrancySaturation: Float,
        chromaticAberration: Boolean,
        cornerRadiusPx: Float = -1f,
        brightness: Float = 0f,
        contrast: Float = 1f,
        depthEffect: Boolean = false
    ): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        if (size.width <= 0f || size.height <= 0f) return null

        val maxCorner = min(size.width, size.height) / 2f
        val resolvedCorner = if (cornerRadiusPx < 0f) maxCorner else cornerRadiusPx.coerceIn(0f, maxCorner)
        val newKey = LiquidGlassEffectKey(
            width = size.width,
            height = size.height,
            blurPx = blurPx,
            refractionHeightPx = refractionHeightPx,
            refractionAmountPx = refractionAmountPx,
            vibrancySaturation = vibrancySaturation,
            chromaticAberration = chromaticAberration,
            cornerRadiusPx = resolvedCorner,
            brightness = brightness,
            contrast = contrast,
            depthEffect = depthEffect
        )
        if (newKey == key) return cached

        cached = createLiquidGlassEffect(
            size = size,
            blurPx = blurPx,
            refractionHeightPx = refractionHeightPx,
            refractionAmountPx = refractionAmountPx,
            vibrancySaturation = vibrancySaturation,
            chromaticAberration = chromaticAberration,
            cornerRadiusPx = resolvedCorner,
            brightness = brightness,
            contrast = contrast,
            depthEffect = depthEffect
        )
        key = newKey
        return cached
    }
}

private fun createLiquidGlassEffect(
    size: Size,
    blurPx: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    vibrancySaturation: Float,
    chromaticAberration: Boolean,
    cornerRadiusPx: Float = -1f,
    brightness: Float = 0f,
    contrast: Float = 1f,
    depthEffect: Boolean = false
): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    var effect: RenderEffect? = null

    // AndroidLiquidGlass 的 vibrancy / adaptive colorControls：
    // 普通玻璃 saturation = 1.5；自适应玻璃再按亮度调整 brightness 与 contrast。
    if (vibrancySaturation != 1f || brightness != 0f || contrast != 1f) {
        effect = RenderEffect.createColorFilterEffect(
            ColorMatrixColorFilter(
                colorControlsMatrix(
                    brightness = brightness,
                    contrast = contrast,
                    saturation = vibrancySaturation
                )
            )
        )
    }

    if (blurPx > 0f) {
        val blur = RenderEffect.createBlurEffect(
            blurPx,
            blurPx,
            TileMode.Clamp.toAndroidTileMode()
        )
        effect = if (effect != null) {
            RenderEffect.createChainEffect(blur, effect)
        } else {
            blur
        }
    }

    // API 33 起使用 AGSL 做胶囊边缘折射；31/32 保留 vibrancy + blur。
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val maxRefraction = min(size.width, size.height) / 2f
        val height = refractionHeightPx.coerceIn(0.1f, maxRefraction)
        val amount = refractionAmountPx.coerceIn(0f, maxRefraction)
        if (refractionHeightPx > 0f && amount > 0f) {
            val radius = if (cornerRadiusPx < 0f) {
                maxRefraction
            } else {
                cornerRadiusPx.coerceIn(0f, maxRefraction)
            }
            val shader = RuntimeShader(
                if (chromaticAberration) {
                    LIQUID_REFRACTION_DISPERSION_SHADER
                } else {
                    LIQUID_REFRACTION_SHADER
                }
            )
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("offset", 0f, 0f)
            shader.setFloatUniform("cornerRadii", floatArrayOf(radius, radius, radius, radius))
            shader.setFloatUniform("refractionHeight", height)
            // 负值对应 demo 的 lens()：边缘向内弯折。
            shader.setFloatUniform("refractionAmount", -amount)
            shader.setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
            if (chromaticAberration) {
                shader.setFloatUniform("chromaticAberration", 1f)
            }
            val lens = RenderEffect.createRuntimeShaderEffect(shader, "content")
            effect = if (effect != null) {
                RenderEffect.createChainEffect(lens, effect)
            } else {
                lens
            }
        }
    }

    return effect
}

/** 与 AndroidLiquidGlass `colorControls` 相同的 4×5 色彩矩阵。 */
private fun colorControlsMatrix(
    brightness: Float,
    contrast: Float,
    saturation: Float
): ColorMatrix {
    val invSat = 1f - saturation
    val r = 0.213f * invSat
    val g = 0.715f * invSat
    val b = 0.072f * invSat
    val t = (0.5f - contrast * 0.5f + brightness) * 255f
    val cr = contrast * r
    val cg = contrast * g
    val cb = contrast * b
    val cs = contrast * saturation
    return ColorMatrix(
        floatArrayOf(
            cr + cs, cg, cb, 0f, t,
            cr, cg + cs, cb, 0f, t,
            cr, cg, cb + cs, 0f, t,
            0f, 0f, 0f, 1f, 0f
        )
    )
}

/**
 * AGSL 圆角矩形边缘折射，来自 AndroidLiquidGlass 的
 * RoundedRectRefractionShaderString（Apache-2.0）。
 */
private val LIQUID_REFRACTION_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, float2(0.0))) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x > 0.0 || cornerCoord.y > 0.0) {
        return sign(coord) * normalize(max(cornerCoord, float2(0.001)));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(
        gradSdRoundedRect(centeredCoord, halfSize, gradRadius) +
            depthEffect * normalize(centeredCoord)
    );

    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}
"""

/** 按压选中胶囊时使用的色散折射版本。 */
private val LIQUID_REFRACTION_DISPERSION_SHADER = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;

float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, float2(0.0))) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x > 0.0 || cornerCoord.y > 0.0) {
        return sign(coord) * normalize(max(cornerCoord, float2(0.001)));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(
        gradSdRoundedRect(centeredCoord, halfSize, gradRadius) +
            depthEffect * normalize(centeredCoord)
    );

    float2 refractedCoord = coord + d * grad;
    float dispersionIntensity =
        chromaticAberration * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));
    float2 dispersedCoord = d * grad * dispersionIntensity;

    half4 color = half4(0.0);

    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;

    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;

    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;

    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;

    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;

    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;

    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;

    return color;
}
"""
