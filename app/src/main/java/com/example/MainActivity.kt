package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import com.example.data.local.AppDatabase
import com.example.data.remote.WeatherApiService
import com.example.data.repository.WeatherRepository
import com.example.ui.WeatherScreen
import com.example.ui.viewmodel.WeatherViewModel
import com.example.ui.viewmodel.WeatherViewModelFactory
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 1. Enable full edge-to-edge content drawing
        enableEdgeToEdge()
        
        // 2. Initialize local Room database
        val database = AppDatabase.getDatabase(applicationContext)
        val weatherDao = database.weatherDao()
        
        // 3. Configure Retrofit API Service
        val retrofit = Retrofit.Builder()
            .baseUrl("https://api.openweathermap.org/data/2.5/")
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
        val apiService = retrofit.create(WeatherApiService::class.java)
        
        // 4. Create repository block
        val repository = WeatherRepository(
            context = applicationContext,
            weatherDao = weatherDao,
            apiService = apiService
        )
        
        // 5. Instantiate ViewModel
        val factory = WeatherViewModelFactory(repository)
        val viewModel = ViewModelProvider(this, factory)[WeatherViewModel::class.java]
        
        setContent {
            WeatherScreen(
                viewModel = viewModel,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
