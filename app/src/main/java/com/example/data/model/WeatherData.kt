package com.example.data.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class WeatherCondition(
    val main: String, // "Clear", "Clouds", "Rain", "Snow", "Thunderstorm", "Mist", "Fog", "Drizzle", "Haze"
    val description: String,
    val icon: String
)

@JsonClass(generateAdapter = true)
data class HourlyForecast(
    val time: String,
    val temp: Double,
    val feelsLike: Double,
    val condition: WeatherCondition,
    val precipitationProbability: Int
)

@JsonClass(generateAdapter = true)
data class DailyForecast(
    val dayName: String,
    val dateLabel: String,
    val tempMax: Double,
    val tempMin: Double,
    val condition: WeatherCondition
)

@JsonClass(generateAdapter = true)
data class WeatherAlert(
    val title: String,
    val sender: String,
    val description: String,
    val severity: String, // "Minor", "Moderate", "Severe"
    val start: String,
    val end: String
)

@JsonClass(generateAdapter = true)
data class AirQuality(
    val aqi: Int, // 1 to 5 (Good, Fair, Moderate, Poor, Very Poor)
    val pm25: Double,
    val pm10: Double,
    val no2: Double,
    val o3: Double
) {
    val levelLabel: String
        get() = when (aqi) {
            1 -> "Good"
            2 -> "Fair"
            3 -> "Moderate"
            4 -> "Poor"
            5 -> "Very Poor"
            else -> "Moderate"
        }
}

@JsonClass(generateAdapter = true)
data class WeatherDetails(
    val humidity: Int,
    val windSpeed: Double,
    val windDirection: String,
    val pressure: Int,
    val visibility: Double,
    val uvIndex: Double,
    val cloudCoverage: Int,
    val sunrise: String,
    val sunset: String,
    val airQuality: AirQuality
)

@JsonClass(generateAdapter = true)
data class WeatherNowReport(
    val cityName: String,
    val country: String,
    val temp: Double,
    val feelsLike: Double,
    val condition: WeatherCondition,
    val dateTime: String,
    val details: WeatherDetails,
    val hourly: List<HourlyForecast>,
    val daily: List<DailyForecast>,
    val alerts: List<WeatherAlert> = emptyList()
)
