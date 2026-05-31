package com.example.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.viewmodel.*
import com.example.ui.theme.MyApplicationTheme
import com.example.data.local.FavoriteCity
import com.example.data.local.RecentSearch
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeatherScreen(
    viewModel: WeatherViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val tempUnit by viewModel.tempUnit.collectAsStateWithLifecycle()
    val windUnit by viewModel.windUnit.collectAsStateWithLifecycle()
    val favoriteCities by viewModel.favoriteCities.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val isCurrentFavorited by viewModel.isCurrentFavorited.collectAsStateWithLifecycle()

    // Location permission request launcher
    val locationPermissionRequest = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val coarseGranted = permissions[android.Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        val fineGranted = permissions[android.Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        if (coarseGranted || fineGranted) {
            viewModel.fetchWeatherForCurrentLocation(context) {
                Toast.makeText(context, "Location permission requested securely.", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "GPS location permission denied. Displaying cached region instead.", Toast.LENGTH_LONG).show()
        }
    }

    // Determine conditions for background mapping
    val currentCondition = when (val state = uiState) {
        is WeatherUiState.Success -> state.report.condition.main
        else -> "Clear"
    }
    
    // Evaluate if dark mode layout is active
    val systemInDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemInDark
    }

    // Material Theme Override
    MyApplicationTheme(darkTheme = isDark, dynamicColor = false) {
        DynamicWeatherBackground(
            condition = currentCondition,
            isNight = isDark && (currentCondition.lowercase().contains("clear") || currentCondition.lowercase().contains("sunny"))
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                modifier = modifier.fillMaxSize()
            ) { paddingValues ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // 1. Header (Logo, Mode triggers, Title)
                    WeatherHeaderBlock(
                        title = "WeatherNow",
                        isDark = isDark,
                        tempUnit = tempUnit,
                        windUnit = windUnit,
                        onThemeToggle = { viewModel.toggleTheme() },
                        onUnitToggle = { viewModel.toggleTempUnit() },
                        onWindUnitToggle = { viewModel.toggleWindUnit() }
                    )

                    // Scrollable Core container
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        
                        // 2. Search Box
                        WeatherSearchBox(
                            query = searchQuery,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                            onSearch = { query ->
                                viewModel.fetchWeather(query)
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            },
                            onLocationRequested = {
                                locationPermissionRequest.launch(
                                    arrayOf(
                                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                                        android.Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            modifier = Modifier.testTag("search_container")
                        )

                        // 3. Favorites Quick Row
                        if (favoriteCities.isNotEmpty()) {
                            FavoriteCitiesQuickRow(
                                favorites = favoriteCities,
                                onClickCity = { city ->
                                    viewModel.fetchWeather(city)
                                },
                                modifier = Modifier.testTag("favorites_quick_row")
                            )
                        }

                        // 4. Loading, Error or Success content view
                        AnimatedContent(
                            targetState = uiState,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(400)) togetherWith fadeOut(animationSpec = tween(400))
                            },
                            label = "content_switch"
                        ) { state ->
                            when (state) {
                                is WeatherUiState.Loading -> {
                                    WeatherLoadingSkeleton()
                                }
                                is WeatherUiState.Error -> {
                                    WeatherErrorCard(
                                        message = state.message,
                                        onRetry = { viewModel.fetchWeather("London") },
                                        onQuickSelect = { viewModel.fetchWeather(it) }
                                    )
                                }
                                is WeatherUiState.Success -> {
                                    SuccessLayout(
                                        report = state.report,
                                        tempUnit = tempUnit,
                                        windUnit = windUnit,
                                        isFavorited = isCurrentFavorited,
                                        onToggleFavorite = { viewModel.toggleFavoriteCurrent() },
                                        onRefresh = { viewModel.fetchWeather(state.report.cityName, forceRefresh = true) },
                                        recentSearches = recentSearches,
                                        onDeleteRecent = { viewModel.deleteRecent(it) },
                                        onClearRecent = { viewModel.clearAllRecent() },
                                        onSelectRecent = { viewModel.fetchWeather(it) },
                                        isNight = isDark
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

// 1. Header component
@Composable
fun WeatherHeaderBlock(
    title: String,
    isDark: Boolean,
    tempUnit: TempUnit,
    windUnit: WindUnit,
    onThemeToggle: () -> Unit,
    onUnitToggle: () -> Unit,
    onWindUnitToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        color = Color.White.copy(alpha = 0.20f),
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Cloud,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = 0.5.sp
            )
        }

        // Top Control buttons
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Temperature unit toggle
            TextButton(
                onClick = onUnitToggle,
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                interactionSource = remember { MutableInteractionSource() },
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.15f), CircleShape)
                    .size(40.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = if (tempUnit == TempUnit.CELSIUS) "°C" else "°F",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            // Wind unit toggle
            TextButton(
                onClick = onWindUnitToggle,
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                interactionSource = remember { MutableInteractionSource() },
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.15f), CircleShape)
                    .size(40.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = if (windUnit == WindUnit.KM_H) "km/h" else "mph",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }

            // Dark/Light toggle
            IconButton(
                onClick = onThemeToggle,
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.15f), CircleShape)
                    .size(40.dp)
                    .testTag("theme_toggle_button")
            ) {
                Icon(
                    imageVector = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                    contentDescription = "Toggle Theme Selection",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

// 2. Search component with search button & current location trigger
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherSearchBox(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onLocationRequested: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search location...", color = Color.White.copy(alpha = 0.65f)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f)
                )
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Search
            ),
            keyboardActions = KeyboardActions(
                onSearch = { if (query.isNotEmpty()) onSearch(query) }
            ),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White.copy(alpha = 0.18f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.12f),
                focusedBorderColor = Color.White.copy(alpha = 0.40f),
                unfocusedBorderColor = Color.White.copy(alpha = 0.20f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = Color.White
            ),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .weight(1f)
                .height(56.dp)
                .testTag("search_text_input")
        )

        // Location trigger
        IconButton(
            onClick = onLocationRequested,
            modifier = Modifier
                .size(56.dp)
                .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                .testTag("current_location_button")
        ) {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = "Search Current GPS Location",
                tint = Color.White
            )
        }

        // Query submit trigger
        IconButton(
            onClick = { if (query.isNotEmpty()) onSearch(query) },
            enabled = query.isNotEmpty(),
            modifier = Modifier
                .size(56.dp)
                .background(
                    if (query.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.1f),
                    RoundedCornerShape(20.dp)
                )
                .border(
                    1.dp,
                    if (query.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.2f),
                    RoundedCornerShape(20.dp)
                )
                .testTag("search_submit_button")
        ) {
            Icon(
                imageVector = Icons.Default.ArrowForward,
                contentDescription = "Trigger Search",
                tint = if (query.isNotEmpty()) Color.DarkGray else Color.White.copy(alpha = 0.4f)
            )
        }
    }
}

// 3. Favorites quick row
@Composable
fun FavoriteCitiesQuickRow(
    favorites: List<FavoriteCity>,
    onClickCity: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(favorites) { searchEntity ->
            val displayTitle = searchEntity.cityName.replaceFirstChar { it.uppercase() }
            Row(
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.15f), CircleShape)
                    .border(0.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable { onClickCity(searchEntity.cityName) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = Color(0xFFFFD54F),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "$displayTitle, ${searchEntity.country}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

// 4. Loading skeleton loading spinner
@Composable
fun WeatherLoadingSkeleton() {
    val infiniteTransition = rememberInfiniteTransition(label = "skeleton")
    val alphaAnim by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_glow"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
        
        Text("Retrieving climate blocks...", color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
        
        // Large Card Skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .background(Color.White.copy(alpha = alphaAnim * 0.40f), RoundedCornerShape(24.dp))
        )
        // Secondary Grid Skeleton
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(100.dp)
                    .background(Color.White.copy(alpha = alphaAnim * 0.35f), RoundedCornerShape(20.dp))
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(100.dp)
                    .background(Color.White.copy(alpha = alphaAnim * 0.35f), RoundedCornerShape(20.dp))
            )
        }
    }
}

// 5. Error Box Layout
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeatherErrorCard(
    message: String,
    onRetry: () -> Unit,
    onQuickSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = null,
                tint = Color(0xFFFF8A80),
                modifier = Modifier.size(52.dp)
            )

            Text(
                text = "Weather Retrieve Failed",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Text(
                text = message,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.DarkGray)
                ) {
                    Text("Try London (Default)")
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            
            Text("Try searching typical cities instead:", fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))

            // Suggestions chips
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Tokyo", "Cairo", "Oslo", "New York").forEach { name ->
                    Text(
                        text = name,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .background(Color.White.copy(alpha = 0.15f), CircleShape)
                            .border(0.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                            .clickable { onQuickSelect(name) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

// 6. Primary Success content layouts
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SuccessLayout(
    report: WeatherNowReport,
    tempUnit: TempUnit,
    windUnit: WindUnit,
    isFavorited: Boolean,
    onToggleFavorite: () -> Unit,
    onRefresh: () -> Unit,
    recentSearches: List<RecentSearch>,
    onDeleteRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onSelectRecent: (String) -> Unit,
    isNight: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        
        // Dynamic Alert Banner (If alerts are active)
        if (report.alerts.isNotEmpty()) {
            WeatherAlertBanner(alerts = report.alerts)
        }

        // A. General Card (Main Condition)
        CurrentWeatherCard(
            report = report,
            tempUnit = tempUnit,
            isFavorited = isFavorited,
            onToggleFavorite = onToggleFavorite,
            onRefresh = onRefresh,
            isNight = isNight,
            modifier = Modifier.testTag("current_weather_card")
        )

        // B. Hourly section (Scroll)
        HourlyForecastSection(
            hourlyList = report.hourly,
            tempUnit = tempUnit,
            isNight = isNight,
            modifier = Modifier.testTag("hourly_forecast_section")
        )

        // C. Air Quality section
        AirQualitySection(
            airQuality = report.details.airQuality,
            uvIndex = report.details.uvIndex,
            modifier = Modifier.testTag("air_quality_section")
        )

        // D. 7-Day Forecast cards
        SevenDayForecastSection(
            dailyList = report.daily,
            tempUnit = tempUnit,
            isNight = isNight,
            modifier = Modifier.testTag("seven_day_forecast_section")
        )

        // E. Grid stats
        WeatherStatsGridSection(
            details = report.details,
            windUnit = windUnit,
            modifier = Modifier.testTag("weather_stats_grid_section")
        )

        // F. Recent Searches logger
        if (recentSearches.isNotEmpty()) {
            RecentSearchesLog(
                logs = recentSearches,
                onSelectLog = onSelectRecent,
                onDeleteLog = onDeleteRecent,
                onClearAll = onClearRecent,
                modifier = Modifier.testTag("recent_searches_panel")
            )
        }
    }
}

// Alert Banner Component
@Composable
fun WeatherAlertBanner(
    alerts: List<WeatherAlert>,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val leadAlert = alerts.first()
    
    val pulseAlpha = rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.15f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAnim"
    )

    Card(
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFF8A80).copy(alpha = 0.20f)
        ),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, Color(0xFFFF8A80).copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(Color(0xFFD50000).copy(alpha = pulseAlpha.value * 3f), CircleShape)
                        .background(Color(0xFFD50000), CircleShape)
                )
                
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color(0xFFFF8A80),
                    modifier = Modifier.size(16.dp)
                )

                Text(
                    text = leadAlert.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )

                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = "From: ${leadAlert.sender}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.55f)
                    )
                    Text(
                        text = leadAlert.description,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        lineHeight = 18.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Starts: ${leadAlert.start}",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                        Text(
                            text = "Expires: ${leadAlert.end}",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

// A. Current conditions widget card
@Composable
fun CurrentWeatherCard(
    report: WeatherNowReport,
    tempUnit: TempUnit,
    isFavorited: Boolean,
    onToggleFavorite: () -> Unit,
    onRefresh: () -> Unit,
    isNight: Boolean,
    modifier: Modifier = Modifier
) {
    val displayTemp = if (tempUnit == TempUnit.CELSIUS) {
        "${report.temp.roundToInt()}°C"
    } else {
        "${((report.temp * 9 / 5) + 32).roundToInt()}°F"
    }

    val displayFeels = if (tempUnit == TempUnit.CELSIUS) {
        "${report.feelsLike.roundToInt()}°C"
    } else {
        "${((report.feelsLike * 9 / 5) + 32).roundToInt()}°F"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            
            // Layout rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top controls bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Place,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = report.cityName,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = "Country: ${report.country}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }

                    Row {
                        // Quick Sync Reload
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.White.copy(alpha = 0.12f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Manual sync refresh data",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        
                        Spacer(modifier = Modifier.width(8.dp))

                        // Star favorite button
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.White.copy(alpha = 0.12f), CircleShape)
                                .testTag("favorite_toggle_action_button")
                        ) {
                            Icon(
                                imageVector = if (isFavorited) Icons.Default.Star else Icons.Outlined.StarOutline,
                                contentDescription = "Pin Favorite city",
                                tint = if (isFavorited) Color(0xFFFFD54F) else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Core Climate details display
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = displayTemp,
                            fontSize = 62.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            lineHeight = 70.sp
                        )
                        Text(
                            text = "Feels like $displayFeels",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }

                    // Large glowing floating weather icon
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        WeatherConditionIcon(
                            condition = report.condition.main,
                            isNight = isNight,
                            modifier = Modifier.size(80.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = report.condition.main,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = report.condition.description.replaceFirstChar { it.uppercase() },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Light,
                            color = Color.White.copy(alpha = 0.60f)
                        )
                    }
                }

                Divider(color = Color.White.copy(alpha = 0.12f), thickness = 1.dp)

                // Date Time Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Last sync: ${report.dateTime}",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.testTag("report_time_indicator")
                    )
                    
                    // Native share button
                    val contextLocal = LocalContext.current
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                // Trigger standard share intent
                                val sendIntent: android.content.Intent = android.content.Intent().apply {
                                    action = android.content.Intent.ACTION_SEND
                                    putExtra(
                                        android.content.Intent.EXTRA_TEXT,
                                        "WeatherNow update for ${report.cityName}, ${report.country}: Current conditions are ${report.condition.main} with $displayTemp (Feels like $displayFeels). humidity: ${report.details.humidity}%."
                                    )
                                    type = "text/plain"
                                }
                                val shareIntent = android.content.Intent.createChooser(sendIntent, null)
                                contextLocal.startActivity(shareIntent)
                            }
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share Climate", color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

// B. Hourly scrolling section
@Composable
fun HourlyForecastSection(
    hourlyList: List<HourlyForecast>,
    tempUnit: TempUnit,
    isNight: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = Color.White
                )
                Text(
                    text = "Hourly Forecast (24h Window)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(hourlyList) { hour ->
                    val iconText = hour.condition.main
                    val hourlyTemp = if (tempUnit == TempUnit.CELSIUS) {
                        "${hour.temp.roundToInt()}°"
                    } else {
                        "${((hour.temp * 9 / 5) + 32).roundToInt()}°"
                    }

                    Column(
                        modifier = Modifier
                            .background(
                                color = Color.White.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = hour.time,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.70f)
                        )

                        WeatherConditionIcon(
                            condition = iconText,
                            isNight = isNight,
                            modifier = Modifier.size(36.dp)
                        )

                        Text(
                            text = hourlyTemp,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WaterDrop,
                                contentDescription = null,
                                tint = Color(0xFF29B6F6),
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "${hour.precipitationProbability}%",
                                fontSize = 10.sp,
                                color = Color(0xFF29B6F6),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

// C. Air Quality section / UV warning labels
@Composable
fun AirQualitySection(
    airQuality: AirQuality,
    uvIndex: Double,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Air,
                        contentDescription = null,
                        tint = Color.White
                    )
                    Text(
                        text = "Air Quality & UV Safety",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                // Status chip
                val badgeColors = when (airQuality.aqi) {
                    1, 2 -> Pair(Color(0xFF81C784), "Healthy Air")
                    3 -> Pair(Color(0xFFFFD54F), "Moderate Air")
                    else -> Pair(Color(0xFFFF8A80), "Unhealthy Air")
                }
                
                Box(
                    modifier = Modifier
                        .background(badgeColors.first.copy(alpha = 0.25f), CircleShape)
                        .border(1.dp, badgeColors.first, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeColors.second,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // AQI Slider display
                Column(
                    modifier = Modifier
                        .weight(1.0f)
                        .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("AQI Level INDEX", fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "${airQuality.aqi}",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "/ 5 (${airQuality.levelLabel})",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }

                    // ProgressBar showing scale
                    LinearProgressIndicator(
                        progress = airQuality.aqi / 5f,
                        color = when (airQuality.aqi) {
                            1 -> Color(0xFF66BB6A)
                            2 -> Color(0xFF9CCC65)
                            3 -> Color(0xFFFFEE58)
                            4 -> Color(0xFFFFA726)
                            else -> Color(0xFFEF5350)
                        },
                        trackColor = Color.White.copy(alpha = 0.15f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                }

                // UV Warning Block
                Column(
                    modifier = Modifier
                        .weight(1.0f)
                        .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val uvLabel = when {
                        uvIndex < 3.0 -> "Low"
                        uvIndex < 6.0 -> "Moderate"
                        uvIndex < 8.0 -> "High"
                        else -> "Very High"
                    }
                    Text("UV Index level", fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
                    Text(
                        text = "${uvIndex.roundToInt()} ($uvLabel)",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )

                    // Description text if severe
                    Text(
                        text = if (uvIndex >= 6.0) "⚠️ Wear sunscreen guard" else "🟢 Low safety threat",
                        fontSize = 10.sp,
                        color = if (uvIndex >= 6.0) Color(0xFFFFB74D) else Color.White.copy(alpha = 0.7f),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// D. 7-Day extended forecast cards
@Composable
fun SevenDayForecastSection(
    dailyList: List<DailyForecast>,
    tempUnit: TempUnit,
    isNight: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "7-Day Extended Outlook",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dailyList.forEach { daily ->
                    val maxTemp = if (tempUnit == TempUnit.CELSIUS) {
                        "${daily.tempMax.roundToInt()}°"
                    } else {
                        "${((daily.tempMax * 9 / 5) + 32).roundToInt()}°"
                    }

                    val minTemp = if (tempUnit == TempUnit.CELSIUS) {
                        "${daily.tempMin.roundToInt()}°"
                    } else {
                        "${((daily.tempMin * 9 / 5) + 32).roundToInt()}°"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Day details block
                        Column(modifier = Modifier.weight(1.2f)) {
                            Text(
                                text = daily.dayName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = daily.dateLabel,
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.55f)
                            )
                        }

                        // Weather icon
                        Row(
                            modifier = Modifier.weight(1.0f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WeatherConditionIcon(
                                condition = daily.condition.main,
                                isNight = isNight,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = daily.condition.main,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }

                        // Low / High Temperature limits
                        Row(
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1.0f)
                        ) {
                            Text(
                                text = minTemp,
                                fontSize = 13.sp,
                                color = Color.White.copy(alpha = 0.65f),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(32.dp),
                                textAlign = TextAlign.End
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            // Simple temperature slider visually
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(4.dp)
                                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
                                    .background(
                                        brush = Brush.horizontalGradient(
                                            listOf(Color(0xFF4FC3F7), Color(0xFFFFB74D))
                                        ),
                                        shape = CircleShape
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = maxTemp,
                                fontSize = 13.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(32.dp),
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }
    }
}

// E. Secondary grids detail stats
@Composable
fun WeatherStatsGridSection(
    details: WeatherDetails,
    windUnit: WindUnit,
    modifier: Modifier = Modifier
) {
    val displayWind = if (windUnit == WindUnit.KM_H) {
        "${details.windSpeed.roundToInt()} km/h"
    } else {
        "${(details.windSpeed * 0.621371).roundToInt()} mph"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatsGridCard(
                icon = Icons.Default.WaterDrop,
                label = "Humidity",
                value = "${details.humidity}%",
                tint = Color(0xFF64B5F6),
                modifier = Modifier.weight(1.0f)
            )
            StatsGridCard(
                icon = Icons.Default.Air,
                label = "Wind Speed",
                value = "$displayWind (${details.windDirection})",
                tint = Color(0xFF81C784),
                modifier = Modifier.weight(1.0f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatsGridCard(
                icon = Icons.Default.Compress,
                alignment = "Pressure",
                value = "${details.pressure} hPa",
                tint = Color(0xFFFFB74D),
                modifier = Modifier.weight(1.0f)
            )
            StatsGridCard(
                icon = Icons.Default.Visibility,
                label = "Visibility",
                value = "${details.visibility.roundToInt()} km",
                tint = Color(0xFFBA68C8),
                modifier = Modifier.weight(1.0f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatsGridCard(
                icon = Icons.Default.WbTwilight,
                label = "Sunrise",
                value = details.sunrise,
                tint = Color(0xFFFFD54F),
                modifier = Modifier.weight(1.0f)
            )
            StatsGridCard(
                icon = Icons.Default.WbTwilight,
                label = "Sunset",
                value = details.sunset,
                tint = Color(0xFFFF8A65),
                modifier = Modifier.weight(1.0f)
            )
        }
    }
}

// Single card details helper
@Composable
fun StatsGridCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
    label: String = "",
    alignment: String = ""
) {
    val finalLabel = label.ifEmpty { alignment }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(tint.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column {
                Text(
                    text = finalLabel,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.6f),
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = value,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

// F. Recent Searches tracking panel
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecentSearchesLog(
    logs: List<RecentSearch>,
    onSelectLog: (String) -> Unit,
    onDeleteLog: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.08f)),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.15f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Recent Searches",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }

                // Delete all button
                TextButton(
                    onClick = onClearAll,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF8A80))
                ) {
                    Text("Clear All", fontSize = 11.sp)
                }
            }

            // Flex horizontal list of chips for quick toggle
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                logs.take(5).forEach { log ->
                    val queryTitle = log.query.replaceFirstChar { it.uppercase() }
                    Row(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.12f), CircleShape)
                            .border(0.5.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .clickable { onSelectLog(log.query) }
                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = queryTitle,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        IconButton(
                            onClick = { onDeleteLog(log.query) },
                            modifier = Modifier.size(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Delete search record",
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
