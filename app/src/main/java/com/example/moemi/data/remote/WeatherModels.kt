package com.example.moemi.data.remote

import kotlinx.serialization.Serializable

// ── 홈 날씨 카드 (/api/weather) ──

/** 서버 WeatherCondition 과 이름이 같다. */
@Serializable
enum class WeatherCondition { CLEAR, PARTLY_CLOUDY, CLOUDY, RAIN, SLEET, SNOW, SHOWER }

@Serializable
enum class WeatherStatus { OK, STALE, FAILED }

/** status 가 FAILED 면 current 는 null, hourly 는 비어 있다. */
@Serializable
data class WeatherResponse(
    val regionCode: String,
    val regionName: String,
    val status: WeatherStatus,
    val fetchedAt: String? = null,
    val current: CurrentWeather? = null,
    val todayMin: Double? = null,
    val todayMax: Double? = null,
    val hourly: List<HourlyWeather> = emptyList(),
)

@Serializable
data class CurrentWeather(
    val temperature: Double? = null,
    val condition: WeatherCondition? = null,
    val conditionLabel: String? = null,
    val humidity: Int? = null,
    val windSpeed: Double? = null,
    val precipitationProbability: Int? = null,
)

/** time 은 yyyy-MM-ddTHH:mm:ss (한국 시간) */
@Serializable
data class HourlyWeather(
    val time: String,
    val temperature: Double? = null,
    val condition: WeatherCondition? = null,
    val conditionLabel: String? = null,
    val precipitationProbability: Int? = null,
)
