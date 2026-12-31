package com.example.moemi.feature.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.example.moemi.R
import com.example.moemi.data.remote.WeatherCondition
import java.time.LocalDateTime

/**
 * 홈 날씨 카드의 그림. 날씨(맑음·구름·비·눈)와 낮/밤에 따라 배경색과 그림이 바뀐다.
 * 그림은 벡터 이미지라 어떤 크기에서도 선명하다.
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

/** 날씨와 낮/밤에 맞는 그림 (res/drawable/weather_*.xml). 흐림·비·눈은 낮밤 그림이 같고 배경색만 달라진다. */
@DrawableRes
fun weatherDrawable(condition: WeatherCondition?, night: Boolean): Int = when (condition) {
    null, WeatherCondition.CLEAR -> if (night) R.drawable.weather_clear_night else R.drawable.weather_clear_day
    WeatherCondition.PARTLY_CLOUDY -> if (night) R.drawable.weather_partly_cloudy_night else R.drawable.weather_partly_cloudy_day
    WeatherCondition.CLOUDY -> R.drawable.weather_cloudy
    WeatherCondition.RAIN -> R.drawable.weather_rain
    WeatherCondition.SHOWER -> R.drawable.weather_shower
    WeatherCondition.SLEET -> R.drawable.weather_sleet
    WeatherCondition.SNOW -> R.drawable.weather_snow
}

@Composable
fun WeatherIllustration(condition: WeatherCondition?, night: Boolean, modifier: Modifier = Modifier) {
    Image(painterResource(weatherDrawable(condition, night)), contentDescription = null, modifier = modifier)
}
