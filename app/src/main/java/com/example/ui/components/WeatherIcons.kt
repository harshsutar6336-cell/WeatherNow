package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WeatherConditionIcon(
    condition: String,
    isNight: Boolean,
    modifier: Modifier = Modifier
) {
    val condLower = condition.lowercase()
    when {
        isNight && (condLower.contains("clear") || condLower.contains("sunny")) -> {
            NightMoonIcon(modifier)
        }
        condLower.contains("clear") || condLower.contains("sunny") -> {
            SunnyRotatingIcon(modifier)
        }
        condLower.contains("thunder") -> {
            ThunderstormLightningIcon(modifier)
        }
        condLower.contains("rain") || condLower.contains("drizzle") -> {
            RainyCloudIcon(modifier)
        }
        condLower.contains("snow") -> {
            SnowyCloudIcon(modifier)
        }
        condLower.contains("cloud") -> {
            CloudyFloatingIcon(modifier)
        }
        condLower.contains("mist") || condLower.contains("fog") || condLower.contains("haze") -> {
            MistSwayingIcon(modifier)
        }
        else -> {
            CloudyFloatingIcon(modifier)
        }
    }
}

@Composable
fun SunnyRotatingIcon(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "sun_spin")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(20000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "angle"
    )

    val breathingScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = EaseInOutCirc),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    Canvas(modifier = modifier.size(64.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = (size.width / 4) * breathingScale

        // Draw radial rays
        rotate(angle, pivot = center) {
            val rayCount = 8
            val rayLength = radius * 0.6f
            val rayWidth = 4.dp.toPx()
            for (i in 0 until rayCount) {
                val rayAngle = i * (360f / rayCount) * (Math.PI / 180f)
                val startX = center.x + (radius + 6.dp.toPx()) * cos(rayAngle).toFloat()
                val startY = center.y + (radius + 6.dp.toPx()) * sin(rayAngle).toFloat()
                val endX = startX + rayLength * cos(rayAngle).toFloat()
                val endY = startY + rayLength * sin(rayAngle).toFloat()
                drawLine(
                    color = Color(0xFFFFCC00),
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = rayWidth
                )
            }
        }

        // Draw Sun Core
        drawCircle(
            color = Color(0xFFFFD54F),
            radius = radius
        )
        // Soft outer sun halo
        drawCircle(
            color = Color(0xFFFFEE58).copy(alpha = 0.4f),
            radius = radius + 6.dp.toPx(),
            style = Stroke(width = 3.dp.toPx())
        )
    }
}

@Composable
fun CloudyFloatingIcon(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "cloud_float")
    val offsetY by infiniteTransition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "offsetY"
    )

    Canvas(modifier = modifier.size(64.dp)) {
        val center = Offset(size.width / 2, size.height / 2 + offsetY.dp.toPx())
        
        // Draw rear cloud segment
        drawCircle(
            color = Color(0xFFB0BEC5),
            radius = size.width / 5,
            center = Offset(center.x - size.width / 6, center.y - size.height / 12)
        )
        
        // Draw front main cloud segments
        drawCircle(
            color = Color.White,
            radius = size.width / 4,
            center = Offset(center.x + size.width / 12, center.y + size.height / 10)
        )
        drawCircle(
            color = Color.White,
            radius = size.width / 5,
            center = Offset(center.x - size.width / 5, center.y + size.height / 8)
        )
        drawCircle(
            color = Color.White,
            radius = size.width / 6,
            center = Offset(center.x + size.width / 4, center.y + size.height / 6)
        )
    }
}

@Composable
fun RainyCloudIcon(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "rain_fall")
    val dropTranslation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 20f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rain"
    )

    Canvas(modifier = modifier.size(64.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        
        // Cloud backing
        drawCircle(
            color = Color(0xFF90A4AE),
            radius = size.width / 4,
            center = Offset(center.x - 8.dp.toPx(), center.y - 6.dp.toPx())
        )
        drawCircle(
            color = Color(0xFFB0BEC5),
            radius = size.width / 5,
            center = Offset(center.x + 12.dp.toPx(), center.y)
        )
        
        // Falling raindrops
        val rainColor = Color(0xFF4FC3F7)
        val dropRadius = 2.dp.toPx()
        val dropHeight = 8.dp.toPx()
        
        // 3 drops falling vertically
        val baseDropsY = center.y + 12.dp.toPx() + dropTranslation.dp.toPx()
        
        drawLine(
            color = rainColor,
            start = Offset(center.x - 12.dp.toPx(), baseDropsY),
            end = Offset(center.x - 15.dp.toPx(), baseDropsY + dropHeight),
            strokeWidth = dropRadius
        )
        drawLine(
            color = rainColor,
            start = Offset(center.x, baseDropsY - 4.dp.toPx()),
            end = Offset(center.x - 3.dp.toPx(), baseDropsY + dropHeight - 4.dp.toPx()),
            strokeWidth = dropRadius
        )
        drawLine(
            color = rainColor,
            start = Offset(center.x + 12.dp.toPx(), baseDropsY + 4.dp.toPx()),
            end = Offset(center.x + 9.dp.toPx(), baseDropsY + dropHeight + 4.dp.toPx()),
            strokeWidth = dropRadius
        )
    }
}

@Composable
fun SnowyCloudIcon(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "snow_flutter")
    val flakeAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flakeAngle"
    )

    val flakeTranslation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Restart
        ),
        label = "flake_y"
    )

    Canvas(modifier = modifier.size(64.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        
        // Soft White cloud backing
        drawCircle(
            color = Color(0xFFCFD8DC),
            radius = size.width / 4,
            center = Offset(center.x - 6.dp.toPx(), center.y - 4.dp.toPx())
        )
        drawCircle(
            color = Color.White,
            radius = size.width / 5,
            center = Offset(center.x + 10.dp.toPx(), center.y - 2.dp.toPx())
        )

        // Draw animated fluttering snowflakes (tiny dots/crosses)
        val flakeColor = Color(0xFFE0F7FA)
        val startY = center.y + 12.dp.toPx() + flakeTranslation.dp.toPx()

        rotate(flakeAngle, pivot = Offset(center.x - 10.dp.toPx(), startY)) {
            drawCircle(color = flakeColor, radius = 3.dp.toPx(), center = Offset(center.x - 10.dp.toPx(), startY))
        }
        rotate(-flakeAngle, pivot = Offset(center.x + 10.dp.toPx(), startY - 6.dp.toPx())) {
            drawCircle(color = flakeColor, radius = 2.5f.dp.toPx(), center = Offset(center.x + 10.dp.toPx(), startY - 6.dp.toPx()))
        }
        drawCircle(color = flakeColor, radius = 2f.dp.toPx(), center = Offset(center.x, startY + 4.dp.toPx()))
    }
}

@Composable
fun ThunderstormLightningIcon(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "lightning_flash")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1500
                0f at 0
                0f at 800
                1f at 850
                0.2f at 900
                1f at 950
                0f at 1000
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "flash"
    )

    Canvas(modifier = modifier.size(64.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        
        // Deep storm purple-gray cloud
        drawCircle(
            color = Color(0xFF455A64),
            radius = size.width / 4,
            center = Offset(center.x - 6.dp.toPx(), center.y - 6.dp.toPx())
        )
        drawCircle(
            color = Color(0xFF455A64),
            radius = size.width / 5,
            center = Offset(center.x + 10.dp.toPx(), center.y - 3.dp.toPx())
        )

        // Lightning bolt path
        val path = Path().apply {
            moveTo(center.x - 2.dp.toPx(), center.y + 8.dp.toPx())
            lineTo(center.x + 8.dp.toPx(), center.y + 8.dp.toPx())
            lineTo(center.x, center.y + 22.dp.toPx())
            lineTo(center.x + 12.dp.toPx(), center.y + 22.dp.toPx())
            lineTo(center.x - 6.dp.toPx(), center.y + 36.dp.toPx())
            lineTo(center.x - 2.dp.toPx(), center.y + 22.dp.toPx())
            lineTo(center.x - 10.dp.toPx(), center.y + 22.dp.toPx())
            close()
        }

        drawPath(
            path = path,
            color = Color(0xFFFFEB3B).copy(alpha = alpha)
        )
    }
}

@Composable
fun MistSwayingIcon(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "mist_sway")
    val swayX by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sway"
    )

    Canvas(modifier = modifier.size(64.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        
        val mistColor = Color(0xFFE0E0E0).copy(alpha = 0.8f)
        val strokePx = 4.dp.toPx()

        // Three horizontal swaying wave segments
        drawLine(
            color = mistColor,
            start = Offset(center.x - 20.dp.toPx() + swayX.dp.toPx(), center.y - 8.dp.toPx()),
            end = Offset(center.x + 20.dp.toPx() + swayX.dp.toPx(), center.y - 8.dp.toPx()),
            strokeWidth = strokePx
        )
        drawLine(
            color = mistColor,
            start = Offset(center.x - 12.dp.toPx() - swayX.dp.toPx(), center.y),
            end = Offset(center.x + 16.dp.toPx() - swayX.dp.toPx(), center.y),
            strokeWidth = strokePx
        )
        drawLine(
            color = mistColor,
            start = Offset(center.x - 16.dp.toPx() + swayX.dp.toPx() * 0.5f, center.y + 8.dp.toPx()),
            end = Offset(center.x + 12.dp.toPx() + swayX.dp.toPx() * 0.5f, center.y + 8.dp.toPx()),
            strokeWidth = strokePx
        )
    }
}

@Composable
fun NightMoonIcon(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "stars_blink")
    val starAlpha by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = EaseInOutCirc),
            repeatMode = RepeatMode.Reverse
        ),
        label = "stars"
    )

    Canvas(modifier = modifier.size(64.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.width / 3.5f

        // Draw Moon crescent shape using standard vector bezier curves
        val path = Path().apply {
            val startX = center.x - radius * 0.4f
            val startY = center.y - radius
            moveTo(startX, startY)
            cubicTo(
                center.x + radius * 1.2f, center.y - radius * 0.8f,
                center.x + radius * 1.2f, center.y + radius * 0.8f,
                startX, center.y + radius
            )
            cubicTo(
                center.x + radius * 0.3f, center.y + radius * 0.5f,
                center.x + radius * 0.3f, center.y - radius * 0.5f,
                startX, startY
            )
        }
        
        // Draw moon crescent
        drawPath(
            path = path,
            color = Color(0xFFFFF9C4)
        )

        // Draw soft glow
        drawCircle(
            color = Color(0xFFFFFDE7).copy(alpha = 0.15f),
            radius = radius + 6.dp.toPx(),
            center = center
        )

        // Sparkling little stars
        drawCircle(
            color = Color.White.copy(alpha = starAlpha),
            radius = 1.5f.dp.toPx(),
            center = Offset(center.x - 16.dp.toPx(), center.y - 12.dp.toPx())
        )
        drawCircle(
            color = Color.White.copy(alpha = 1.0f - starAlpha),
            radius = 2.dp.toPx(),
            center = Offset(center.x + 18.dp.toPx(), center.y + 12.dp.toPx())
        )
        drawCircle(
            color = Color.White.copy(alpha = starAlpha),
            radius = 1f.dp.toPx(),
            center = Offset(center.x - 8.dp.toPx(), center.y + 18.dp.toPx())
        )
    }
}
