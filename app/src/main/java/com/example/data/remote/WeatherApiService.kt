package com.example.data.remote

import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

interface WeatherApiService {
    @GET("weather")
    suspend fun getCurrentWeather(
        @Query("q") cityName: String,
        @Query("appid") apiKey: String,
        @Query("units") units: String = "metric"
    ): OwmCurrentWeather

    @GET("forecast")
    suspend fun getForecast(
        @Query("q") cityName: String,
        @Query("appid") apiKey: String,
        @Query("units") units: String = "metric"
    ): OwmForecastResponse
}

@JsonClass(generateAdapter = true)
data class OwmCurrentWeather(
    val name: String,
    val dt: Long,
    val sys: OwmSys,
    val weather: List<OwmWeatherItem>,
    val main: OwmMain,
    val wind: OwmWind,
    val clouds: OwmClouds,
    val visibility: Int?
)

@JsonClass(generateAdapter = true)
data class OwmForecastResponse(
    val list: List<OwmForecastItem>,
    val city: OwmCity
)

@JsonClass(generateAdapter = true)
data class OwmForecastItem(
    val dt: Long,
    val main: OwmMain,
    val weather: List<OwmWeatherItem>,
    val wind: OwmWind,
    val pop: Double?,
    val dt_txt: String
)

@JsonClass(generateAdapter = true)
data class OwmSys(
    val country: String?,
    val sunrise: Long?,
    val sunset: Long?
)

@JsonClass(generateAdapter = true)
data class OwmWeatherItem(
    val main: String,
    val description: String,
    val icon: String
)

@JsonClass(generateAdapter = true)
data class OwmMain(
    val temp: Double,
    val feels_like: Double,
    val temp_min: Double,
    val temp_max: Double,
    val pressure: Int,
    val humidity: Int
)

@JsonClass(generateAdapter = true)
data class OwmWind(
    val speed: Double,
    val deg: Double?
)

@JsonClass(generateAdapter = true)
data class OwmClouds(
    val all: Int
)

@JsonClass(generateAdapter = true)
data class OwmCity(
    val name: String,
    val country: String,
    val sunrise: Long?,
    val sunset: Long?
)
