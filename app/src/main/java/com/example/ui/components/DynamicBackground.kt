package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DynamicWeatherBackground(
    condition: String,
    isNight: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val condLower = condition.lowercase()
    
    // Choose gradient based on condition and TOD
    val colors = when {
        isNight -> listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364)) // Mystic Night Slate
        
        condLower.contains("clear") || condLower.contains("sunny") -> 
            listOf(Color(0xFF2196F3), Color(0xFF4FC3F7), Color(0xFFE0F7FA)) // Summer Sky Blue
            
        condLower.contains("thunder") -> 
            listOf(Color(0xFF1F1C2C), Color(0xFF928DAB), Color(0xFF3A3D40)) // Storm Dark Purple
            
        condLower.contains("rain") || condLower.contains("drizzle") -> 
            listOf(Color(0xFF2B5876), Color(0xFF4E4376), Color(0xFF6F89A2)) // Soft Rain Indigo
            
        condLower.contains("snow") -> 
            listOf(Color(0xFF83A4D4), Color(0xFFB6FBFF), Color(0xFFFFFFFF)) // Polar White Soft Ice
            
        condLower.contains("mist") || condLower.contains("fog") || condLower.contains("haze") -> 
            listOf(Color(0xFF757F9A), Color(0xFFD7DDE8)) // Dusty Fog Gray
            
        condLower.contains("cloud") -> 
            listOf(Color(0xFF3E5151), Color(0xFFDECBA4)) // Cloudy Sand Slate
            
        else -> listOf(Color(0xFF1E88E5), Color(0xFF64B5F6), Color(0xFFBBDEFB))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = colors
                )
            )
    ) {
        // Draw matching animated weather particles
        when {
            isNight -> NightStarsBackground()
            condLower.contains("thunder") -> ThunderstormStormBackground()
            condLower.contains("rain") || condLower.contains("drizzle") -> RainBackground()
            condLower.contains("snow") -> SnowBackground()
            condLower.contains("mist") || condLower.contains("fog") || condLower.contains("haze") -> FogBackground()
            condLower.contains("clear") || condLower.contains("sunny") -> SunnySunraysBackground()
        }
        
        // Render child components
        content()
    }
}

@Composable
fun SunnySunraysBackground() {
    val infiniteTransition = rememberInfiniteTransition(label = "halo")
    val multiplier by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.282f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "angle"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width * 0.8f, size.height * 0.15f)
        val radiusRange = size.width / 3f
        
        // Draw soft pulsing rays
        for (i in 0 until 5) {
            val angleOffset = i * (62.82f / 5f)
            val expansion = radiusRange * 0.12f * sin(multiplier + angleOffset)
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = radiusRange + expansion,
                center = center
            )
        }
    }
}

@Composable
fun NightStarsBackground() {
    val infiniteTransition = rememberInfiniteTransition(label = "night_glowing")
    val glowPhase by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    // Remember coordinates of 25 stars to prevent redrawing them at random places on recomposition
    val stars = remember {
        val random = Random(42)
        List(25) {
            Offset(random.nextFloat(), random.nextFloat())
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        stars.forEachIndexed { index, starOffset ->
            val actualX = starOffset.x * size.width
            val actualY = starOffset.y * size.height * 0.6f // Keep in top half
            
            val brightness = if (index % 2 == 0) glowPhase else 1.2f - glowPhase
            drawCircle(
                color = Color.White.copy(alpha = 0.3f * brightness),
                radius = (1.5f + (index % 3)).dp.toPx(),
                center = Offset(actualX, actualY)
            )
        }
    }
}

@Composable
fun RainBackground() {
    val infiniteTransition = rememberInfiniteTransition(label = "rain_drops")
    val translationY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rain_y"
    )

    val drops = remember {
        val random = Random(99)
        List(40) {
            Offset(random.nextFloat(), random.nextFloat())
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val dropLengthPx = 15.dp.toPx()
        val strokeWidthPx = 1.5f.dp.toPx()
        val rainColor = Color(0xFFC2E9FB).copy(alpha = 0.40f)

        drops.forEach { offset ->
            val startX = offset.x * size.width
            val initialY = offset.y * size.height
            val currentY = (initialY + translationY * size.height) % size.height

            drawLine(
                color = rainColor,
                start = Offset(startX, currentY),
                end = Offset(startX - 2.dp.toPx(), currentY + dropLengthPx), // falling slightly diagonally
                strokeWidth = strokeWidthPx
            )
        }
    }
}

@Composable
fun SnowBackground() {
    val infiniteTransition = rememberInfiniteTransition(label = "snowflakes")
    val progressY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_y"
    )

    val driftPhrase by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "snow_drift"
    )

    val flakes = remember {
        val random = Random(55)
        List(30) {
            Offset(random.nextFloat(), random.nextFloat())
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val flakeColor = Color(0xFFECEFF1).copy(alpha = 0.65f)
        
        flakes.forEachIndexed { i, offset ->
            val startX = offset.x * size.width
            val driftAmount = sin(progressY * 3.1415f * 2 + i) * 15.dp.toPx() * driftPhrase
            val currentX = (startX + driftAmount) % size.width
            
            val initialY = offset.y * size.height
            val currentY = (initialY + progressY * size.height) % size.height

            drawCircle(
                color = flakeColor,
                radius = (1.5f + (i % 4) * 0.75f).dp.toPx(),
                center = Offset(currentX, currentY)
            )
        }
    }
}

@Composable
fun ThunderstormStormBackground() {
    val infiniteTransition = rememberInfiniteTransition(label = "lightning")
    
    // Create dual lightning flash triggers
    val flashAlpha by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 4000
                0f at 0
                0f at 2200
                1f at 2240
                0.1f at 2280
                0.8f at 2320
                0f at 2400
                0f at 3500
                0.9f at 3540
                0f at 3600
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "lightning"
    )

    val skyGlow by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 4000
                0.0f at 0
                0.0f at 2180
                0.25f at 2240
                0.05f at 2320
                0.0f at 2450
            },
            repeatMode = RepeatMode.Restart
        )
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        // Overlay sky lightning flash glow
        if (skyGlow > 0f) {
            drawRect(
                color = Color(0xFFAEC4EB).copy(alpha = skyGlow),
                size = size
            )
        }

        // Render lightning paths
        if (flashAlpha > 0f) {
            val startX = size.width * 0.6f
            val startY = size.height * 0.1f
            
            val path = Path().apply {
                moveTo(startX, startY)
                lineTo(startX - 20.dp.toPx(), startY + size.height * 0.12f)
                lineTo(startX + 10.dp.toPx(), startY + size.height * 0.12f)
                lineTo(startX - 30.dp.toPx(), startY + size.height * 0.28f)
                lineTo(startX - 5.dp.toPx(), startY + size.height * 0.26f)
                lineTo(startX - 45.dp.toPx(), startY + size.height * 0.42f)
            }

            drawPath(
                path = path,
                color = Color(0xFFFFF9C4).copy(alpha = flashAlpha),
                style = Stroke(width = 2.5f.dp.toPx())
            )
        }
    }
}

@Composable
fun FogBackground() {
    val infiniteTransition = rememberInfiniteTransition(label = "fogging")
    val driftX by infiniteTransition.animateFloat(
        initialValue = -50f,
        targetValue = 50f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fog_drift"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val fogHeight = size.height * 0.35f
        
        // Draw soft misty bands in background
        val waveColor1 = Color.White.copy(alpha = 0.12f)
        val waveColor2 = Color.White.copy(alpha = 0.08f)

        // Draw multiple horizontal fog waves using Sinusoidals
        val wavePath1 = Path()
        val wavePath2 = Path()

        wavePath1.moveTo(0f, size.height - fogHeight)
        wavePath2.moveTo(0f, size.height - fogHeight * 0.7f)

        val resolution = 30
        for (i in 0..resolution) {
            val x = (i.toFloat() / resolution) * size.width
            val angle = (i.toFloat() / resolution) * 6.28f
            val y1 = size.height - fogHeight + sin(angle + driftX / 10f) * 15.dp.toPx()
            val y2 = size.height - fogHeight * 0.7f + cos(angle - driftX / 15f) * 12.dp.toPx()

            wavePath1.lineTo(x, y1)
            wavePath2.lineTo(x, y2)
        }

        wavePath1.lineTo(size.width, size.height)
        wavePath1.lineTo(0f, size.height)
        wavePath1.close()

        wavePath2.lineTo(size.width, size.height)
        wavePath2.lineTo(0f, size.height)
        wavePath2.close()

        drawPath(path = wavePath1, color = waveColor1)
        drawPath(path = wavePath2, color = waveColor2)
    }
}
