package com.example.moemi.feature.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.moemi.data.remote.WeatherCondition
import java.time.LocalDateTime

/**
 * 홈 날씨 카드의 그림. 날씨(맑음·구름·비·눈)와 낮/밤에 따라 배경색과 해·달·구름·빗방울이 바뀐다.
 * 이미지 파일 없이 Canvas 로 그려서 어떤 크기에서도 선명하다.
 */

/** 광주 기준 달별 해 뜨는/지는 시각(분). 낮·밤 그림을 고르는 데만 쓰니 대략이면 충분하다. */
private val SUNRISE = intArrayOf(455, 435, 400, 360, 330, 320, 330, 355, 375, 400, 425, 450)
private val SUNSET = intArrayOf(1060, 1090, 1115, 1140, 1165, 1185, 1185, 1155, 1120, 1080, 1050, 1045)

fun isNight(time: LocalDateTime): Boolean {
    val minute = time.hour * 60 + time.minute
    val month = time.monthValue - 1
    return minute < SUNRISE[month] || minute >= SUNSET[month]
}

private enum class Sky { CLEAR, CLOUDY, RAIN, SNOW }

private fun skyOf(condition: WeatherCondition?): Sky = when (condition) {
    null, WeatherCondition.CLEAR -> Sky.CLEAR
    WeatherCondition.PARTLY_CLOUDY, WeatherCondition.CLOUDY -> Sky.CLOUDY
    WeatherCondition.RAIN, WeatherCondition.SHOWER -> Sky.RAIN
    WeatherCondition.SLEET, WeatherCondition.SNOW -> Sky.SNOW
}

/** 카드 배경 그라데이션 (위 → 아래) */
fun skyBrush(condition: WeatherCondition?, night: Boolean): Brush {
    val (top, bottom) = when (skyOf(condition)) {
        Sky.CLEAR -> if (night) 0xFF1F2B5C to 0xFF46549A else 0xFF4E9CFA to 0xFF9FD0FF
        Sky.CLOUDY -> if (night) 0xFF2B3352 to 0xFF535E85 else 0xFF6F93C9 to 0xFFB5CBEA
        Sky.RAIN -> if (night) 0xFF232B40 to 0xFF46506B else 0xFF566C93 to 0xFF94A8C7
        Sky.SNOW -> if (night) 0xFF34405F to 0xFF67779C else 0xFF7FA3D3 to 0xFFCFDEF2
    }
    return Brush.verticalGradient(listOf(Color(top), Color(bottom)))
}

private val SunCore = Color(0xFFFFC93C)
private val SunEdge = Color(0xFFFFA726)
private val MoonColor = Color(0xFFFFE7A0)
private val CloudTop = Color(0xFFFFFFFF)
private val CloudBottom = Color(0xFFDCE6F4)
private val CloudGreyTop = Color(0xFFD9E1EC)
private val CloudGreyBottom = Color(0xFFB3C0D3)
private val RainColor = Color(0xFF8CC4FF)

/**
 * @param detailed 큰 그림이면 true (해의 빛무리, 밤하늘 별). 시간별 예보의 작은 아이콘은 false
 */
@Composable
fun WeatherIllustration(condition: WeatherCondition?, night: Boolean, modifier: Modifier = Modifier, detailed: Boolean = true) {
    Canvas(modifier) {
        val s = size.minDimension
        val c = Offset(size.width / 2, size.height / 2)
        when (condition) {
            null, WeatherCondition.CLEAR -> {
                if (night) {
                    if (detailed) stars(s)
                    moon(c, s * 0.3f)
                } else {
                    sun(c, s * 0.28f, detailed)
                }
            }
            WeatherCondition.PARTLY_CLOUDY -> {
                val behind = c + Offset(-s * 0.14f, -s * 0.14f)
                if (night) moon(behind, s * 0.22f) else sun(behind, s * 0.22f, detailed)
                cloud(c + Offset(s * 0.08f, s * 0.12f), s * 0.68f)
            }
            WeatherCondition.CLOUDY -> {
                cloud(c + Offset(-s * 0.12f, -s * 0.1f), s * 0.5f, grey = true)
                cloud(c + Offset(s * 0.06f, s * 0.1f), s * 0.7f)
            }
            WeatherCondition.RAIN, WeatherCondition.SHOWER -> {
                cloud(c + Offset(0f, -s * 0.1f), s * 0.74f, grey = true)
                drops(c + Offset(0f, s * 0.2f), s, heavy = condition == WeatherCondition.SHOWER)
            }
            WeatherCondition.SLEET -> {
                cloud(c + Offset(0f, -s * 0.1f), s * 0.74f, grey = true)
                drops(c + Offset(-s * 0.1f, s * 0.2f), s * 0.6f, heavy = false)
                flakes(c + Offset(s * 0.12f, s * 0.22f), s * 0.6f)
            }
            WeatherCondition.SNOW -> {
                cloud(c + Offset(0f, -s * 0.1f), s * 0.74f)
                flakes(c + Offset(0f, s * 0.22f), s)
            }
        }
    }
}

private fun DrawScope.sun(center: Offset, r: Float, glow: Boolean) {
    if (glow) {
        drawCircle(SunCore.copy(alpha = 0.18f), r * 1.7f, center)
        drawCircle(SunCore.copy(alpha = 0.28f), r * 1.35f, center)
    }
    drawCircle(
        Brush.radialGradient(listOf(SunCore, SunEdge), center = center - Offset(r * 0.3f, r * 0.3f), radius = r * 1.6f),
        r, center
    )
}

/** 원에서 비껴 놓은 원을 빼서 초승달을 만든다. */
private fun DrawScope.moon(center: Offset, r: Float) {
    val full = Path().apply { addOval(Rect(center, r)) }
    val bite = Path().apply {
        addOval(Rect(center + Offset(r * 0.5f, -r * 0.35f), r * 0.85f))
    }
    val crescent = Path().apply { op(full, bite, PathOperation.Difference) }
    drawCircle(MoonColor.copy(alpha = 0.18f), r * 1.4f, center)
    drawPath(crescent, MoonColor)
}

/** 동그라미 세 개와 둥근 바닥을 합친 구름. [width] 는 구름 전체 폭 */
private fun DrawScope.cloud(center: Offset, width: Float, grey: Boolean = false) {
    val w = width
    val path = Path()
    fun add(other: Path) = path.op(path, other, PathOperation.Union)
    add(Path().apply { addOval(Rect(center + Offset(-w * 0.22f, w * 0.02f), w * 0.2f)) })
    add(Path().apply { addOval(Rect(center + Offset(w * 0.04f, -w * 0.1f), w * 0.27f)) })
    add(Path().apply { addOval(Rect(center + Offset(w * 0.27f, w * 0.05f), w * 0.17f)) })
    add(Path().apply {
        addRoundRect(
            RoundRect(
                left = center.x - w * 0.42f, top = center.y + w * 0.02f,
                right = center.x + w * 0.44f, bottom = center.y + w * 0.22f,
                cornerRadius = CornerRadius(w * 0.1f)
            )
        )
    })
    val (top, bottom) = if (grey) CloudGreyTop to CloudGreyBottom else CloudTop to CloudBottom
    // 아래에 옅은 그림자를 깔아 입체감을 준다.
    translateShadow(path, Offset(0f, w * 0.03f))
    drawPath(path, Brush.verticalGradient(listOf(top, bottom), startY = center.y - w * 0.37f, endY = center.y + w * 0.22f))
}

private fun DrawScope.translateShadow(path: Path, offset: Offset) {
    val shadow = Path().apply { addPath(path, offset) }
    drawPath(shadow, Color(0x22000000))
}

private fun DrawScope.drops(top: Offset, s: Float, heavy: Boolean) {
    val count = if (heavy) 5 else 3
    val spacing = s * 0.16f
    val length = s * (if (heavy) 0.16f else 0.12f)
    repeat(count) { i ->
        val x = top.x + (i - (count - 1) / 2f) * spacing
        val y = top.y + if (i % 2 == 0) 0f else s * 0.06f
        drawLine(RainColor, Offset(x, y), Offset(x - length * 0.35f, y + length), strokeWidth = s * 0.035f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.flakes(top: Offset, s: Float) {
    val r = s * 0.032f
    listOf(-0.16f to 0f, 0f to 0.07f, 0.16f to 0f, -0.08f to 0.15f, 0.08f to 0.15f).forEach { (dx, dy) ->
        drawCircle(Color.White, r, top + Offset(s * dx, s * dy))
    }
}

private fun DrawScope.stars(s: Float) {
    listOf(0.15f to 0.2f, 0.82f to 0.15f, 0.88f to 0.62f, 0.1f to 0.7f, 0.7f to 0.88f).forEach { (x, y) ->
        drawCircle(Color.White.copy(alpha = 0.85f), s * 0.018f, Offset(size.width * x, size.height * y))
    }
}
