package com.novadrive.launcher.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import com.novadrive.launcher.data.Sky

/** Ícono animado: sol que gira (calor), nube (templado), gotas (lluvia), copo (frío). */
@Composable
fun WeatherIcon(sky: Sky, size: Dp) {
    val t = rememberInfiniteTransition(label = "clima")
    val rot by t.animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "giro")
    val pulse by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "brillo")
    val fall by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "gotas")
    val drift by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(2000), RepeatMode.Reverse), label = "nube")

    Canvas(Modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val c = center
        when (sky) {
            Sky.HOT -> {
                rotate(rot, c) {
                    for (k in 0 until 8) rotate(k * 45f, c) {
                        drawLine(C.Sun, Offset(c.x, c.y - 10.5f * u), Offset(c.x, c.y - 8f * u), 1.6f * u, StrokeCap.Round)
                    }
                }
                drawCircle(C.Sun.copy(alpha = pulse), 4.5f * u, c)
            }
            Sky.MILD -> {
                drawCircle(C.Sun.copy(alpha = pulse), 3.6f * u, Offset(c.x - 3f * u, c.y - 3.5f * u))
                cloud(Offset(c.x + drift * 0.8f * u, c.y + 2f * u), u, C.Text2)
            }
            Sky.RAIN -> {
                cloud(Offset(c.x + drift * 0.5f * u, c.y - 3f * u), u, C.Text2)
                for (i in 0 until 3) {
                    val phase = (fall + i / 3f) % 1f
                    val x = c.x + (i - 1) * 4f * u
                    val y = c.y + 3f * u + phase * 6f * u
                    drawLine(C.Ice.copy(alpha = 1f - phase), Offset(x, y), Offset(x - 0.6f * u, y + 2f * u), 1.5f * u, StrokeCap.Round)
                }
            }
            Sky.COLD -> {
                rotate(rot * 1.5f, c) {
                    for (k in 0 until 3) rotate(k * 60f, c) {
                        drawLine(C.Ice, Offset(c.x, c.y - 10f * u), Offset(c.x, c.y + 10f * u), 1.5f * u, StrokeCap.Round)
                        for (sgn in listOf(-1f, 1f)) {
                            val b = Offset(c.x, c.y + sgn * 7f * u)
                            drawLine(C.Ice, b, Offset(c.x - 2.5f * u, c.y + sgn * 9.5f * u), 1.3f * u, StrokeCap.Round)
                            drawLine(C.Ice, b, Offset(c.x + 2.5f * u, c.y + sgn * 9.5f * u), 1.3f * u, StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.cloud(c: Offset, u: Float, color: Color) {
    drawRoundRect(color, Offset(c.x - 8f * u, c.y - 1f * u), Size(16f * u, 6f * u), CornerRadius(3f * u, 3f * u))
    drawCircle(color, 4f * u, Offset(c.x - 2.5f * u, c.y - 1.5f * u))
    drawCircle(color, 3f * u, Offset(c.x + 3f * u, c.y))
}
