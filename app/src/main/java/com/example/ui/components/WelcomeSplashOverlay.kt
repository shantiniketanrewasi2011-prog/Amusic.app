package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.SyneFontFamily
import kotlinx.coroutines.delay

@Composable
fun WelcomeSplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    var entered by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        entered = true
        delay(1900L)
        onFinished()
    }

    val logoScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.72f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 220f),
        label = "splash_logo_scale"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "splash_alpha"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "splash_glow")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0618),
                        Color(0xFF05040B),
                        Color(0xFF070D1D)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .padding(24.dp)
            .testTag("welcome_splash_overlay"),
        contentAlignment = Alignment.Center
    ) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 500.dp

        // Ambient Neon Aura behind the Arythm Logo
        Box(
            modifier = Modifier
                .size(if (isLandscape) 210.dp else 260.dp)
                .scale(glowPulse)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0x66D946EF),
                            Color(0x4422D3EE),
                            Color.Transparent
                        )
                    )
                )
        )

        if (isLandscape) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .alpha(contentAlpha)
                    .scale(logoScale)
            ) {
                SplashLogoBadge(size = 136.dp)
                Spacer(modifier = Modifier.width(28.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    SplashTextAndTagline(alignment = TextAlign.Start, horizontalAlign = Alignment.Start, compact = true)
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .alpha(contentAlpha)
                    .scale(logoScale)
            ) {
                SplashLogoBadge(size = 164.dp)
                Spacer(modifier = Modifier.height(26.dp))
                SplashTextAndTagline(alignment = TextAlign.Center, horizontalAlign = Alignment.CenterHorizontally, compact = false)
            }
        }
    }
}

@Composable
private fun SplashLogoBadge(size: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(36.dp))
            .background(Color(0xFF05030E))
            .border(
                width = 2.dp,
                brush = Brush.linearGradient(
                    listOf(Color(0xFFE879F9), Color(0xFF22D3EE))
                ),
                shape = RoundedCornerShape(36.dp)
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.arythm_logo),
            contentDescription = "Arythm App Logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun SplashTextAndTagline(
    alignment: TextAlign,
    horizontalAlign: Alignment.Horizontal,
    compact: Boolean
) {
    Column(horizontalAlignment = horizontalAlign) {
        Text(
            text = "WELCOME TO",
            style = TextStyle(
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (compact) 12.sp else 14.sp,
                letterSpacing = 6.sp
            ),
            color = Color(0xFF93E5FA),
            textAlign = alignment
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Arythm",
            style = TextStyle(
                fontFamily = SyneFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 38.sp else 46.sp,
                letterSpacing = (-0.5).sp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFF0ABFC),
                        Color.White,
                        Color(0xFF38BDF8)
                    )
                )
            ),
            textAlign = alignment,
            modifier = Modifier.testTag("welcome_arythm_title")
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "PLAY  •  DISCOVER  •  ENJOY",
            style = TextStyle(
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = if (compact) 11.sp else 12.sp,
                letterSpacing = 3.sp
            ),
            color = Color.White.copy(alpha = 0.72f),
            textAlign = alignment
        )

        Spacer(modifier = Modifier.height(if (compact) 14.dp else 22.dp))

        EqualizerBars(
            isPlaying = true,
            color = Color(0xFF38BDF8),
            modifier = Modifier.size(width = 48.dp, height = 22.dp)
        )

        Spacer(modifier = Modifier.height(if (compact) 12.dp else 20.dp))

        Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.08f)
        ) {
            Text(
                text = "FULL HD STUDIO · BY AYUSH RAJ",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE9D5FF),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }
}
