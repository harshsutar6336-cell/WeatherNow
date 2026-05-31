package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.FavoriteCity
import com.example.data.local.RecentSearch
import com.example.data.local.WeatherCache
import com.example.data.local.WeatherDao
import com.example.data.model.*
import com.example.data.remote.WeatherApiService
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt

class WeatherRepository(
    private val context: Context,
    private val weatherDao: WeatherDao,
    private val apiService: WeatherApiService
) {
    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
    
    private val reportAdapter = moshi.adapter(WeatherNowReport::class.java)

    // Favorites
    val favoriteCities: Flow<List<FavoriteCity>> = weatherDao.getFavoriteCities()

    suspend fun isFavorite(cityName: String): Boolean = withContext(Dispatchers.IO) {
        weatherDao.getFavorite(cityName.trim().lowercase()) != null
    }

    suspend fun toggleFavorite(cityName: String, country: String) = withContext(Dispatchers.IO) {
        val trimmed = cityName.trim()
        val key = trimmed.lowercase()
        val existing = weatherDao.getFavorite(key)
        if (existing != null) {
            weatherDao.deleteFavorite(key)
        } else {
            weatherDao.insertFavorite(FavoriteCity(cityName = key, country = country))
        }
    }

    // Recent Searches
    val recentSearches: Flow<List<RecentSearch>> = weatherDao.getRecentSearches()

    suspend fun addRecentSearch(query: String) = withContext(Dispatchers.IO) {
        if (query.trim().isNotEmpty()) {
            weatherDao.insertRecentSearch(RecentSearch(query = query.trim()))
        }
    }

    suspend fun deleteRecentSearch(query: String) = withContext(Dispatchers.IO) {
        weatherDao.deleteRecentSearch(query)
    }

    suspend fun clearRecentSearches() = withContext(Dispatchers.IO) {
        weatherDao.clearRecentSearches()
    }

    // Settings / User Preferences
    fun getPreferenceFlow(key: String): Flow<com.example.data.local.PreferenceItem?> = weatherDao.getPreferenceFlow(key)

    suspend fun savePreference(key: String, value: String) = withContext(Dispatchers.IO) {
        weatherDao.insertPreference(com.example.data.local.PreferenceItem(key, value))
    }

    suspend fun getPreference(key: String, defaultValue: String): String = withContext(Dispatchers.IO) {
        weatherDao.getPreference(key)?.value ?: defaultValue
    }

    // Core Weather Retrieval
    suspend fun getWeatherReport(cityName: String, forceRefresh: Boolean = false): WeatherNowReport = withContext(Dispatchers.IO) {
        val normalizedCity = cityName.trim()
        val cacheKey = normalizedCity.lowercase()

        // 1. Try to read from Room database if not in forceRefresh (Offline support)
        if (!forceRefresh) {
            try {
                val cached = weatherDao.getWeatherCache(cacheKey)
                if (cached != null) {
                    // Cache expiry 15 mins (900_000 ms)
                    val isCacheValid = (System.currentTimeMillis() - cached.timestamp) < 900_000
                    if (isCacheValid) {
                        val report = reportAdapter.fromJson(cached.jsonContent)
                        if (report != null) {
                            Log.d("WeatherRepository", "Serving from local database cache: $normalizedCity")
                            return@withContext report
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("WeatherRepository", "Failed to decode cached data", e)
            }
        }

        // 2. Identify if OWM API Key is defined and real
        val apiKey = BuildConfig.OPENWEATHER_API_KEY
        val hasApiKey = apiKey.isNotEmpty() && 
                apiKey != "OPENWEATHER_API_KEY" && 
                !apiKey.contains("PLACEHOLDER", ignoreCase = true)

        var finalReport: WeatherNowReport? = null
        var networkErrorOccurred = false

        if (hasApiKey) {
            try {
                Log.d("WeatherRepository", "Fetching using OpenWeatherMap API for $normalizedCity")
                val current = apiService.getCurrentWeather(normalizedCity, apiKey)
                val forecast = apiService.getForecast(normalizedCity, apiKey)
                
                finalReport = mapOwmToReport(current, forecast)
            } catch (e: Exception) {
                Log.e("WeatherRepository", "OpenWeatherMap API request failed, falling back to cached or generated", e)
                networkErrorOccurred = true
            }
        }

        // 3. Dual fallback: If no API key, or API call failed, but cache is present (even if stale), serve stale cache!
        if (finalReport == null) {
            try {
                val staleCached = weatherDao.getWeatherCache(cacheKey)
                if (staleCached != null) {
                    val report = reportAdapter.fromJson(staleCached.jsonContent)
                    if (report != null) {
                        Log.d("WeatherRepository", "Serving expired local cache since network call was unavailable")
                        return@withContext report
                    }
                }
            } catch (e: Exception) {
                Log.e("WeatherRepository", "Stale cache read failed", e)
            }
        }

        // 4. Fallback to highly detailed dynamic forecasting simulation if no other option
        if (finalReport == null) {
            if (hasApiKey && networkErrorOccurred) {
                // Throws actual connection issue to show beautiful error card if user wanted API but it failed
                throw Exception("Could not connect to Weather Network. Please check your internet connection or API Key.")
            }
            
            Log.d("WeatherRepository", "Standard execution: Generating rich simulated data for $normalizedCity")
            finalReport = generateSimulatedReport(normalizedCity)
        }

        // Cache the newly fetched or generated report
        try {
            val jsonText = reportAdapter.toJson(finalReport)
            weatherDao.insertWeatherCache(
                WeatherCache(
                    cityName = cacheKey,
                    jsonContent = jsonText,
                    timestamp = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            Log.e("WeatherRepository", "Error saving weather block in database cache", e)
        }

        return@withContext finalReport!!
    }

    // Map OpenWeatherMap API details to our local Report model
    private fun mapOwmToReport(
        current: com.example.data.remote.OwmCurrentWeather,
        forecast: com.example.data.remote.OwmForecastResponse
    ): WeatherNowReport {
        val simpleDateFormat = SimpleDateFormat("EEE, d MMM hh:mm a", Locale.getDefault())
        val dateString = simpleDateFormat.format(Date(current.dt * 1000))

        val weatherItem = current.weather.firstOrNull() ?: com.example.data.remote.OwmWeatherItem("Clear", "clear sky", "01d")
        
        // Convert wind speed from m/s to km/h (multiply by 3.6)
        val windSpeedKmH = current.wind.speed * 3.6

        // UV Index (Simulated appropriately since normal free API requires separate call)
        val hashValue = current.name.hashCode()
        val uv = abs(hashValue % 11).toDouble()

        // Convert OpenWeatherMap forecast points to 24-hour and 7-day items
        val hourlyList = mutableListOf<HourlyForecast>()
        val dailyList = mutableListOf<DailyForecast>()

        // Limit hourly to upcoming 8 slots (next 24 hours of 3h slots)
        forecast.list.take(8).forEach { item ->
            val hourFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
            val timeStr = hourFormat.format(Date(item.dt * 1000))
            val hourCondition = item.weather.firstOrNull() ?: current.weather.first()
            
            hourlyList.add(
                HourlyForecast(
                    time = timeStr,
                    temp = item.main.temp,
                    feelsLike = item.main.feels_like,
                    condition = WeatherCondition(
                        main = mapOwmCondition(hourCondition.main),
                        description = hourCondition.description,
                        icon = hourCondition.icon
                    ),
                    precipitationProbability = ((item.pop ?: 0.0) * 100).roundToInt()
                )
            )
        }

        // Build 7-day averages from 5-day / 3hr response
        val dayGroups = forecast.list.groupBy {
            val dayFormat = SimpleDateFormat("EEEE", Locale.getDefault())
            dayFormat.format(Date(it.dt * 1000))
        }

        val dateFormat = SimpleDateFormat("MMM d", Locale.getDefault())
        var daysAdded = 0
        dayGroups.forEach { (dayName, readings) ->
            if (daysAdded < 7) {
                val maxTemp = readings.maxOfOrNull { it.main.temp_max } ?: current.main.temp_max
                val minTemp = readings.minOfOrNull { it.main.temp_min } ?: current.main.temp_min
                val leadReading = readings.firstOrNull() ?: forecast.list.first()
                val leadCondition = leadReading.weather.firstOrNull() ?: current.weather.first()
                val dateLabel = dateFormat.format(Date(leadReading.dt * 1000))

                dailyList.add(
                    DailyForecast(
                        dayName = dayName,
                        dateLabel = dateLabel,
                        tempMax = maxTemp,
                        tempMin = minTemp,
                        condition = WeatherCondition(
                            main = mapOwmCondition(leadCondition.main),
                            description = leadCondition.description,
                            icon = leadCondition.icon
                        )
                    )
                )
                daysAdded++
            }
        }

        // Set Sunrise & Sunset formats
        val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
        val sunriseStr = current.sys.sunrise?.let { timeFormat.format(Date(it * 1000)) } ?: "06:00 AM"
        val sunsetStr = current.sys.sunset?.let { timeFormat.format(Date(it * 1000)) } ?: "06:30 PM"

        // Build simulated Air Quality (not provided directly in baseline API)
        val aqiIndex = abs((hashValue % 5)) + 1 // 1 to 5
        val airQuality = AirQuality(
            aqi = aqiIndex,
            pm25 = abs((hashValue % 45)).toDouble() + 5,
            pm10 = abs((hashValue % 70)).toDouble() + 10,
            no2 = abs((hashValue % 40)).toDouble() + 4,
            o3 = abs((hashValue % 90)).toDouble() + 12
        )

        val alerts = mutableListOf<WeatherAlert>()
        // If UV is severe or rain is very heavy, trigger smart alert
        if (uv >= 8.0) {
            alerts.add(
                WeatherAlert(
                    title = "High UV Exposure Risk",
                    sender = "National Climate Watch",
                    description = "Take extra care during midday hours. Minimize sun exposure from 11 AM to 4 PM.",
                    severity = "Moderate",
                    start = "11:00 AM",
                    end = "04:00 PM"
                )
            )
        }
        if (weatherItem.main.lowercase() == "thunderstorm") {
            alerts.add(
                WeatherAlert(
                    title = "Severe Thunderstorm Warning",
                    sender = "National Meterological Center",
                    description = "Heavy convective showers are active locally. Seek shelter immediately.",
                    severity = "Severe",
                    start = "Now",
                    end = "08:00 PM"
                )
            )
        }

        return WeatherNowReport(
            cityName = current.name,
            country = current.sys.country ?: "UN",
            temp = current.main.temp,
            feelsLike = current.main.feels_like,
            condition = WeatherCondition(
                main = mapOwmCondition(weatherItem.main),
                description = weatherItem.description,
                icon = weatherItem.icon
            ),
            dateTime = dateString,
            details = WeatherDetails(
                humidity = current.main.humidity,
                windSpeed = windSpeedKmH,
                windDirection = getWindDirection(current.wind.deg ?: 0.0),
                pressure = current.main.pressure,
                visibility = (current.visibility ?: 10000) / 1000.0,
                uvIndex = uv,
                cloudCoverage = current.clouds.all,
                sunrise = sunriseStr,
                sunset = sunsetStr,
                airQuality = airQuality
            ),
            hourly = hourlyList,
            daily = dailyList,
            alerts = alerts
        )
    }

    private fun mapOwmCondition(owmMain: String): String {
        return when (owmMain.lowercase()) {
            "clear" -> "Clear"
            "clouds" -> "Cloudy"
            "rain" -> "Rain"
            "drizzle" -> "Drizzle"
            "thunderstorm" -> "Thunderstorm"
            "snow" -> "Snow"
            "mist" -> "Mist"
            "fog" -> "Fog"
            "haze" -> "Haze"
            else -> "Cloudy"
        }
    }

    private fun getWindDirection(deg: Double): String {
        val directions = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = ((deg + 22.5) / 45).toInt() % 8
        return directions[index]
    }

    // Dynamic consistent local predictive simulator
    private fun generateSimulatedReport(cityName: String): WeatherNowReport {
        val trimmed = cityName.trim()
        val lowerCity = trimmed.lowercase()
        val hash = abs(trimmed.hashCode())

        // 1. Establish weather type based on city name matching
        val (conditionType, desc, iconMain) = when {
            lowerCity.contains("london") || lowerCity.contains("paris") || lowerCity.contains("berlin") || 
            lowerCity.contains("seattle") || lowerCity.contains("dublin") || lowerCity.contains("vancouver") -> 
                Triple("Drizzle", "light drizzle rainfall", "09d")

            lowerCity.contains("cairo") || lowerCity.contains("dubai") || lowerCity.contains("sahara") || 
            lowerCity.contains("mumbai") || lowerCity.contains("vegas") || lowerCity.contains("phoenix") ||
            lowerCity.contains("delhi") -> 
                Triple("Clear", "clear blue sky", "01d")

            lowerCity.contains("singapore") || lowerCity.contains("jakarta") || lowerCity.contains("manila") || 
            lowerCity.contains("bangkok") || lowerCity.contains("mumbai") || lowerCity.contains("miami") -> 
                Triple("Thunderstorm", "severe thunderstorms with lightning", "11d")

            lowerCity.contains("moscow") || lowerCity.contains("oslo") || lowerCity.contains("reykjavik") || 
            lowerCity.contains("alaska") || lowerCity.contains("toronto") || lowerCity.contains("helsinki") ||
            lowerCity.contains("snow") -> 
                Triple("Snow", "moderate fluffy snowfall", "13d")

            lowerCity.contains("san francisco") || lowerCity.contains("vancouver") || lowerCity.contains("fog") || 
            lowerCity.contains("mist") || lowerCity.contains("mumbai") -> 
                Triple("Fog", "dense mist and low visibility", "50d")

            else -> {
                // Algorithmic assignment based on name hash for all other locations
                when (hash % 6) {
                    0 -> Triple("Clear", "clear sunny sky", "01d")
                    1 -> Triple("Cloudy", "scattered clouds", "03d")
                    2 -> Triple("Rain", "moderate rain showers", "10d")
                    3 -> Triple("Snow", "light powdery snow", "13d")
                    4 -> Triple("Thunderstorm", "thunderstorm with overhead cloud", "11d")
                    else -> Triple("Cloudy", "overcast clouds", "04d")
                }
            }
        }

        // 2. Establish sensible temperatures
        val baseTemp = when (conditionType) {
            "Clear" -> 30.0 + (hash % 10) // Hot sunny
            "Thunderstorm" -> 25.0 + (hash % 6) // Warm tropical storm
            "Rain", "Drizzle" -> 14.0 + (hash % 8) // Mild rainy
            "Cloudy" -> 18.0 + (hash % 8) // Average temperature
            "Snow" -> -5.0 + (hash % 8) // Below freezing
            "Fog", "Mist", "Haze" -> 8.0 + (hash % 7) // Cool fog
            else -> 22.0
        }

        val feelsLikeDelta = when (conditionType) {
            "Clear" -> 2.0
            "Rain", "Drizzle" -> -1.5
            "Snow" -> -3.0
            "Thunderstorm" -> 4.5 // humid feel
            else -> 0.0
        }

        // 3. Build details
        val humidity = when (conditionType) {
            "Clear", "Snow" -> 20 + (hash % 30)
            "Thunderstorm" -> 85 + (hash % 15)
            "Rain", "Drizzle" -> 75 + (hash % 20)
            "Fog", "Mist", "Haze" -> 90 + (hash % 10)
            else -> 50 + (hash % 20)
        }

        val windSpeed = 5.0 + (hash % 30).toDouble()
        val windDirs = arrayOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
        val windDirection = windDirs[hash % windDirs.size]

        val visibility = when (conditionType) {
            "Fog", "Mist", "Haze" -> 1.0 + (hash % 30).toDouble() / 15.0
            "Rain", "Thunderstorm" -> 4.0 + (hash % 40).toDouble() / 10.0
            else -> 10.0
        }

        val uvIndex = when (conditionType) {
            "Clear" -> 8.0 + (hash % 4).toDouble()
            "Cloudy", "Fog" -> 2.0 + (hash % 3).toDouble()
            "Snow" -> 1.0
            "Thunderstorm", "Rain" -> 3.0
            else -> 5.0
        }

        val cloudCoverage = when (conditionType) {
            "Clear" -> hash % 10
            "Cloudy" -> 70 + (hash % 30)
            "Rain", "Drizzle" -> 80 + (hash % 20)
            "Thunderstorm" -> 90 + (hash % 10)
            "Snow" -> 60 + (hash % 40)
            else -> 50
        }

        val countryCodes = arrayOf("US", "GB", "JP", "IN", "DE", "FR", "AU", "CA", "BR", "ZA", "EG", "SG")
        val country = countryCodes[hash % countryCodes.size]

        // 4. Hourly Predictions
        val hourlyForecasts = mutableListOf<HourlyForecast>()
        val calendar = Calendar.getInstance()
        val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())

        for (i in 0 until 8) {
            calendar.add(Calendar.HOUR_OF_DAY, 3)
            val forecastTimeString = timeFormat.format(calendar.time)
            
            // Adjust temperature based on time of day (colder in mornings/nights)
            val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
            val timeOffset = when (currentHour) {
                in 12..16 -> 3.5
                in 0..5 -> -4.0
                in 18..23 -> -2.5
                else -> 1.0
            }
            val hourlyTemp = baseTemp + timeOffset + (i * 0.2)

            hourlyForecasts.add(
                HourlyForecast(
                    time = forecastTimeString,
                    temp = (hourlyTemp * 10).roundToInt() / 10.0,
                    feelsLike = (hourlyTemp + feelsLikeDelta * 10).roundToInt() / 10.0,
                    condition = WeatherCondition(
                        main = conditionType,
                        description = desc,
                        icon = iconMain
                    ),
                    precipitationProbability = when (conditionType) {
                        "Rain", "Drizzle" -> 60 + (i * 5) % 40
                        "Thunderstorm" -> 80 + (i * 2) % 20
                        "Snow" -> 40 + (i * 4) % 35
                        else -> 5
                    }
                )
            )
        }

        // 5. 7-Day Predictions
        val dailyForecasts = mutableListOf<DailyForecast>()
        val dayOfWeekFormat = SimpleDateFormat("EEEE", Locale.getDefault())
        val dateLabelFormat = SimpleDateFormat("MMM d", Locale.getDefault())
        val calDaily = Calendar.getInstance()

        for (i in 0 until 7) {
            val dayName = if (i == 0) "Today" else dayOfWeekFormat.format(calDaily.time)
            val dateLabel = dateLabelFormat.format(calDaily.time)
            
            val tempOffset = (hash % 10).toDouble() / 2.0 - 2.5 + (i % 3)
            val dayMax = baseTemp + tempOffset + 3.0
            val dayMin = baseTemp + tempOffset - 4.0

            // Rotate condition types through the week for interesting, realistic variety
            val dayConditionType = when ((hash + i) % 5) {
                0 -> "Clear"
                1 -> "Cloudy"
                2 -> "Rain"
                3, 4 -> conditionType
                else -> "Cloudy"
            }
            val dayConditionDesc = when (dayConditionType) {
                "Clear" -> "clear sunny sky"
                "Cloudy" -> "partly cloudy"
                "Rain" -> "showers"
                else -> desc
            }
            val dayIcon = when (dayConditionType) {
                "Clear" -> "01d"
                "Cloudy" -> "03d"
                "Rain" -> "10d"
                "Thunderstorm" -> "11d"
                "Snow" -> "13d"
                else -> "50d"
            }

            dailyForecasts.add(
                DailyForecast(
                    dayName = dayName,
                    dateLabel = dateLabel,
                    tempMax = (dayMax * 10).roundToInt() / 10.0,
                    tempMin = (dayMin * 10).roundToInt() / 10.0,
                    condition = WeatherCondition(
                        main = dayConditionType,
                        description = dayConditionDesc,
                        icon = dayIcon
                    )
                )
            )
            calDaily.add(Calendar.DAY_OF_YEAR, 1)
        }

        // 6. Air Quality Index
        val aqiVal = (hash % 5) + 1
        val airQualityObj = AirQuality(
            aqi = aqiVal,
            pm25 = (hash % 50).toDouble() + 5,
            pm10 = (hash % 80).toDouble() + 10,
            no2 = (hash % 30).toDouble() + 2,
            o3 = (hash % 95).toDouble() + 8
        )

        // 7. Dynamic Alert Creation
        val alerts = mutableListOf<WeatherAlert>()
        if (uvIndex >= 9.0) {
            alerts.add(
                WeatherAlert(
                    title = "Severe Heat & UV Warning",
                    sender = "WeatherNow Alert Hub",
                    description = "UV Index is extremely high. Stay hydrated, wear protective sunscreen, and limit direct outdoor exposure.",
                    severity = "Severe",
                    start = "10:30 AM",
                    end = "05:00 PM"
                )
            )
        } else if (conditionType == "Thunderstorm") {
            alerts.add(
                WeatherAlert(
                    title = "Flash Flood Precaution",
                    sender = "Local Safety Services",
                    description = "Heavy rains may trigger urban flooding in low-lying segments. Avoid water-clogged tunnels.",
                    severity = "Moderate",
                    start = "Now",
                    end = "10:00 PM"
                )
            )
        } else if (conditionType == "Snow" && baseTemp < -2.0) {
            alerts.add(
                WeatherAlert(
                    title = "Frost & Ice Advisory",
                    sender = "Winter Road Patrol",
                    description = "Streets and overpasses may develop black ice. Reduce vehicular velocity.",
                    severity = "Moderate",
                    start = "Tonight",
                    end = "Tomorrow 09:00 AM"
                )
            )
        }

        val formatter = SimpleDateFormat("EEE, d MMM hh:mm a", Locale.getDefault())
        val currentTimeString = formatter.format(Date())

        return WeatherNowReport(
            cityName = trimmed.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() },
            country = country,
            temp = (baseTemp * 10).roundToInt() / 10.0,
            feelsLike = ((baseTemp + feelsLikeDelta) * 10).roundToInt() / 10.0,
            condition = WeatherCondition(
                main = conditionType,
                description = desc,
                icon = iconMain
            ),
            dateTime = currentTimeString,
            details = WeatherDetails(
                humidity = humidity,
                windSpeed = windSpeed,
                windDirection = windDirection,
                pressure = 1008 + (hash % 16),
                visibility = visibility,
                uvIndex = uvIndex,
                cloudCoverage = cloudCoverage,
                sunrise = "06:05 AM",
                sunset = "07:18 PM",
                airQuality = airQualityObj
            ),
            hourly = hourlyForecasts,
            daily = dailyForecasts,
            alerts = alerts
        )
    }
}
