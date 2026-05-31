package com.example.ui.viewmodel

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.FavoriteCity
import com.example.data.local.RecentSearch
import com.example.data.model.WeatherNowReport
import com.example.data.repository.WeatherRepository
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.*
import kotlin.math.abs

sealed interface WeatherUiState {
    object Loading : WeatherUiState
    data class Success(val report: WeatherNowReport) : WeatherUiState
    data class Error(val message: String) : WeatherUiState
}

enum class ThemeMode { LIGHT, DARK, SYSTEM }
enum class TempUnit { CELSIUS, FAHRENHEIT }
enum class WindUnit { KM_H, MPH }

class WeatherViewModel(private val repository: WeatherRepository) : ViewModel() {

    private val _uiState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _tempUnit = MutableStateFlow(TempUnit.CELSIUS)
    val tempUnit: StateFlow<TempUnit> = _tempUnit.asStateFlow()

    private val _windUnit = MutableStateFlow(WindUnit.KM_H)
    val windUnit: StateFlow<WindUnit> = _windUnit.asStateFlow()

    private val _isCurrentFavorited = MutableStateFlow(false)
    val isCurrentFavorited: StateFlow<Boolean> = _isCurrentFavorited.asStateFlow()

    val favoriteCities: StateFlow<List<FavoriteCity>> = repository.favoriteCities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSearches: StateFlow<List<RecentSearch>> = repository.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        loadSettings()
        // Automatically fetch weather for default city initially or last searched
        fetchWeather("London")
    }

    private fun loadSettings() {
        viewModelScope.launch {
            val themeStr = repository.getPreference("theme_mode", ThemeMode.SYSTEM.name)
            _themeMode.value = ThemeMode.valueOf(themeStr)

            val tempStr = repository.getPreference("temp_unit", TempUnit.CELSIUS.name)
            _tempUnit.value = TempUnit.valueOf(tempStr)

            val windStr = repository.getPreference("wind_unit", WindUnit.KM_H.name)
            _windUnit.value = WindUnit.valueOf(windStr)
        }
    }

    fun fetchWeather(cityName: String, forceRefresh: Boolean = false) {
        if (cityName.trim().isEmpty()) {
            _uiState.value = WeatherUiState.Error("Please enter a valid city name.")
            return
        }
        
        viewModelScope.launch {
            _uiState.value = WeatherUiState.Loading
            try {
                val report = repository.getWeatherReport(cityName, forceRefresh)
                _uiState.value = WeatherUiState.Success(report)
                _searchQuery.value = "" // Clear search input bar on success
                repository.addRecentSearch(report.cityName)
                checkIfCurrentIsFavorited(report.cityName)
            } catch (e: Exception) {
                Log.e("WeatherViewModel", "Failed fetching weather", e)
                _uiState.value = WeatherUiState.Error(e.localizedMessage ?: "City not found or network connection issues.")
            }
        }
    }

    fun toggleTheme() {
        val nextTheme = when (_themeMode.value) {
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.SYSTEM -> ThemeMode.DARK
        }
        _themeMode.value = nextTheme
        viewModelScope.launch {
            repository.savePreference("theme_mode", nextTheme.name)
        }
    }

    fun toggleTempUnit() {
        val nextUnit = if (_tempUnit.value == TempUnit.CELSIUS) TempUnit.FAHRENHEIT else TempUnit.CELSIUS
        _tempUnit.value = nextUnit
        viewModelScope.launch {
            repository.savePreference("temp_unit", nextUnit.name)
        }
    }

    fun toggleWindUnit() {
        val nextUnit = if (_windUnit.value == WindUnit.KM_H) WindUnit.MPH else WindUnit.KM_H
        _windUnit.value = nextUnit
        viewModelScope.launch {
            repository.savePreference("wind_unit", nextUnit.name)
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun deleteRecent(query: String) {
        viewModelScope.launch {
            repository.deleteRecentSearch(query)
        }
    }

    fun clearAllRecent() {
        viewModelScope.launch {
            repository.clearRecentSearches()
        }
    }

    fun toggleFavoriteCurrent() {
        val currentState = _uiState.value
        if (currentState is WeatherUiState.Success) {
            val report = currentState.report
            viewModelScope.launch {
                repository.toggleFavorite(report.cityName, report.country)
                checkIfCurrentIsFavorited(report.cityName)
            }
        }
    }

    private suspend fun checkIfCurrentIsFavorited(cityName: String) {
        _isCurrentFavorited.value = repository.isFavorite(cityName)
    }

    @SuppressLint("MissingPermission")
    fun fetchWeatherForCurrentLocation(context: Context, onPermissionRequired: () -> Unit) {
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        
        // Basic check for permissions (ui layer manages requesting if not granted)
        val hasCoarse = context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasFine = context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        
        if (!hasCoarse && !hasFine) {
            onPermissionRequired()
            return
        }

        _uiState.value = WeatherUiState.Loading

        fusedLocationClient.lastLocation
            .addOnSuccessListener { location ->
                if (location != null) {
                    val lat = location.latitude
                    val lon = location.longitude
                    
                    // Call Geocoder in background thread (Kotlin Coroutines)
                    viewModelScope.launch {
                        try {
                            val cityName = reverseGeocode(context, lat, lon)
                            if (cityName != null) {
                                fetchWeather(cityName)
                            } else {
                                // Fallback if geocoder fails
                                fetchWeather("Mountain View")
                            }
                        } catch (e: Exception) {
                            Log.e("WeatherViewModel", "Geocoding failed, falling back to Mountain View", e)
                            fetchWeather("Mountain View")
                        }
                    }
                } else {
                    // Fallback if lastLocation was null (common in emulators initialized freshly)
                    fetchWeather("Mountain View")
                }
            }
            .addOnFailureListener { exception ->
                Log.e("WeatherViewModel", "Fused Location failed", exception)
                _uiState.value = WeatherUiState.Error("Failed to obtain current GPS coordinates. Falling back to default.")
            }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocode(context: Context, lat: Double, lon: Double): String? {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                // Adjust if near Googleplex to keep experience cohesive
                if (abs(lat - 37.422) < 0.05 && abs(lon - -122.084) < 0.05) {
                    return@withContext "Mountain View"
                }

                val geocoder = Geocoder(context, Locale.getDefault())
                val addresses = geocoder.getFromLocation(lat, lon, 1)
                if (!addresses.isNullOrEmpty()) {
                    val address = addresses[0]
                    // Return locality (city name) or subAdminArea or adminArea
                    return@withContext address.locality ?: address.subAdminArea ?: address.adminArea
                }
            } catch (e: IOException) {
                Log.e("WeatherViewModel", "Network error in geocoding", e)
            }
            return@withContext null
        }
    }
}

// ViewModelFactory
class WeatherViewModelFactory(private val repository: WeatherRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(WeatherViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return WeatherViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
