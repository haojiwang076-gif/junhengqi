package com.asmr.player.ui.common

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.asmr.player.ui.theme.AsmrTheme

internal val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdrop?> { null }

internal class LiquidGlassBackdrop(val layer: GraphicsLayer) {
    var origin = Offset.Zero
}

@Composable
internal fun rememberLiquidGlassBackdrop(enabled: Boolean): LiquidGlassBackdrop? {
    if (!enabled || Build.VERSION.SDK_INT < 33 || !LocalView.current.isHardwareAccelerated) return null
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdrop(layer) }
}

internal fun Modifier.liquidGlassSource(backdrop: LiquidGlassBackdrop?): Modifier {
    if (backdrop == null) return this
    return onGloballyPositioned { backdrop.origin = it.positionInRoot() }
        .drawWithContent {
            backdrop.layer.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.layer)
        }
}

@Composable
internal fun Modifier.liquidGlass(
    shape: Shape,
    containerColor: Color = Color.Unspecified,
    useBackdrop: Boolean = true
): Modifier {
    val colors = AsmrTheme.colorScheme
    val backdrop = if (useBackdrop) LocalLiquidGlassBackdrop.current else null
    val lens = if (Build.VERSION.SDK_INT >= 33 && backdrop != null) {
        remember { runCatching { GlassLens() }.getOrNull() }
    } else {
        null
    }
    val sample = if (lens != null) rememberGraphicsLayer() else null
    val origin = if (sample != null) remember { mutableStateOf(Offset.Zero) } else null
    val positionModifier = if (origin != null) {
        Modifier.onGloballyPositioned { origin.value = it.positionInRoot() }
    } else {
        Modifier
    }
    val tint = if (containerColor == Color.Unspecified) {
        colors.surface.copy(alpha = if (sample == null) 0.93f else 0.72f)
    } else {
        containerColor
    }
    return then(positionModifier).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = when (outline) {
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
            is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
            is Outline.Generic -> outline.path
        }
        val rim = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (colors.isDark) 0.29f else 0.72f),
            0.48f to Color.White.copy(alpha = 0.08f),
            1f to colors.primaryStrong.copy(alpha = if (colors.isDark) 0.36f else 0.22f),
        )
        val reflection = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (colors.isDark) 0.07f else 0.24f),
            0.48f to Color.Transparent,
            1f to colors.primarySoft.copy(alpha = if (colors.isDark) 0.20f else 0.36f),
        )
        val stroke = Stroke(width = 1.4.dp.toPx())
        val sampleSize = IntSize(size.width.toInt(), size.height.toInt())
        val sampleDensity = Density(density, fontScale)
        val sampleDirection = layoutDirection
        if (Build.VERSION.SDK_INT >= 33 && lens != null && sample != null) {
            val radius = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
            sample.renderEffect = lens.effect(size.width, size.height, 1.dp.toPx(), radius)
        }
        onDrawWithContent {
            clipPath(path) {
                if (sample != null && backdrop != null && origin != null && sampleSize.width > 0 && sampleSize.height > 0) {
                    val offset = backdrop.origin - origin.value
                    sample.record(sampleDensity, sampleDirection, sampleSize) {
                        translate(offset.x, offset.y) { drawLayer(backdrop.layer) }
                    }
                    drawLayer(sample)
                }
                drawPath(path, tint)
                drawPath(path, reflection)
                drawPath(path, rim, style = stroke)
            }
            drawContent()
        }
    }
}

@Composable
internal fun Modifier.glassPressFeedback(interactionSource: InteractionSource): Modifier {
    val pressed = interactionSource.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed.value) 0.93f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "glassPressScale"
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

@RequiresApi(33)
private class GlassLens {
    private val shader = RuntimeShader(
        """
        uniform shader content;
        uniform float2 bounds;
        uniform float density;
        uniform float corner;

        half4 main(float2 point) {
            float radius = min(corner, min(bounds.x, bounds.y) * 0.5);
            float2 centered = point - bounds * 0.5;
            float2 q = abs(centered) - bounds * 0.5 + radius;
            float2 outside = max(q, float2(0.0));
            float distance = length(outside) + min(max(q.x, q.y), 0.0) - radius;
            float edge = smoothstep(-8.0 * density, 0.0, distance);
            float2 axis = q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
            float2 normal = sign(centered) * (length(outside) > 0.001 ? outside / max(length(outside), 0.001) : axis);
            float2 margin = min(float2(1.0), bounds * 0.5);
            float2 uv = clamp(point - normal * edge * 4.0 * density, margin, bounds - margin);
            float2 tap = float2(4.0 * density);
            half4 color = content.eval(uv) * 0.28;
            color += (content.eval(clamp(uv + float2(tap.x, 0.0), margin, bounds - margin)) +
                      content.eval(clamp(uv - float2(tap.x, 0.0), margin, bounds - margin)) +
                      content.eval(clamp(uv + float2(0.0, tap.y), margin, bounds - margin)) +
                      content.eval(clamp(uv - float2(0.0, tap.y), margin, bounds - margin))) * 0.12;
            color += (content.eval(clamp(uv + tap, margin, bounds - margin)) +
                      content.eval(clamp(uv - tap, margin, bounds - margin)) +
                      content.eval(clamp(uv + float2(tap.x, -tap.y), margin, bounds - margin)) +
                      content.eval(clamp(uv + float2(-tap.x, tap.y), margin, bounds - margin))) * 0.06;
            return color;
        }
        """.trimIndent()
    )

    fun effect(width: Float, height: Float, density: Float, radius: Float): androidx.compose.ui.graphics.RenderEffect {
        shader.setFloatUniform("bounds", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
        shader.setFloatUniform("density", density)
        shader.setFloatUniform("corner", radius)
        return RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}
