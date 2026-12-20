package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.AiLanguage
import com.example.ui.VoicePhase
import com.example.ui.VoiceTurnPreview
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.RoyalPurple

@Composable
fun VoiceModeScreen(
    phase: VoicePhase,
    partialText: String,
    amplitude: Float,
    lastTurn: VoiceTurnPreview,
    voiceError: String?,
    selectedLanguage: AiLanguage,
    onSelectLanguage: (AiLanguage) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var permissionDenied by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDenied = false
            onStartVoice()
        } else {
            permissionDenied = true
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "voice_orb")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    VoicePhase.LISTENING -> 900
                    VoicePhase.THINKING -> 650
                    VoicePhase.SPEAKING -> 750
                    VoicePhase.IDLE -> 2200
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val haloPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF070B14),
                        Color(0xFF0D1429),
                        Color(0xFF130F2A)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Go back",
                        tint = Color.White
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Voice AI",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = "ADIYAM Live Conversation",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }
                Spacer(modifier = Modifier.size(48.dp))
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Language Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AiLanguage.entries.forEach { lang ->
                    val selected = lang == selectedLanguage
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) Color(0x333B82F6) else Color(0xFF131C31),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clip(RoundedCornerShape(50))
                            .border(
                                width = 1.dp,
                                color = if (selected) CyanSpark else Color(0xFF283552),
                                shape = RoundedCornerShape(50)
                            )
                            .clickable { onSelectLanguage(lang) }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = lang.nativeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }

            // Center Animated Voice Orb
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(280.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseRadius = size.minDimension * 0.28f
                    val dynamicBoost = if (phase == VoicePhase.LISTENING) amplitude * 34f else 0f
                    val orbRadius = baseRadius * pulse + dynamicBoost

                    // Outer soft radial glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ElectricBlue.copy(alpha = 0.40f),
                                RoyalPurple.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = orbRadius * (1.7f + 0.2f * haloPhase)
                        ),
                        radius = orbRadius * 1.9f,
                        center = center
                    )

                    // Second pulsing ring
                    drawCircle(
                        color = CyanSpark.copy(alpha = if (phase == VoicePhase.IDLE) 0.14f else 0.34f),
                        radius = orbRadius * (1.22f + 0.08f * haloPhase),
                        center = center
                    )

                    // Core Luminous Orb
                    val coreColors = when (phase) {
                        VoicePhase.IDLE -> listOf(Color(0xFF38BDF8), Color(0xFF3B82F6), Color(0xFF6D28D9))
                        VoicePhase.LISTENING -> listOf(Color(0xFF67E8F9), Color(0xFF3B82F6), Color(0xFF7C3AED))
                        VoicePhase.THINKING -> listOf(Color(0xFFA78BFA), Color(0xFF6366F1), Color(0xFF3B82F6))
                        VoicePhase.SPEAKING -> listOf(Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFF7C3AED))
                    }
                    drawCircle(
                        brush = Brush.linearGradient(
                            colors = coreColors,
                            start = Offset(center.x - orbRadius, center.y - orbRadius),
                            end = Offset(center.x + orbRadius, center.y + orbRadius)
                        ),
                        radius = orbRadius,
                        center = center
                    )

                    // Glossy highlight inside orb
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.42f), Color.Transparent),
                            center = Offset(center.x - orbRadius * 0.28f, center.y - orbRadius * 0.28f),
                            radius = orbRadius * 0.65f
                        ),
                        radius = orbRadius * 0.65f,
                        center = Offset(center.x - orbRadius * 0.28f, center.y - orbRadius * 0.28f)
                    )
                }
            }

            // Phase Label & Live Transcript
            Text(
                text = when (phase) {
                    VoicePhase.IDLE -> "Tap the mic to talk"
                    VoicePhase.LISTENING -> "Listening…"
                    VoicePhase.THINKING -> "Thinking…"
                    VoicePhase.SPEAKING -> "ADIYAM is speaking…"
                },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )

            Spacer(modifier = Modifier.height(10.dp))

            val transcriptText = when {
                phase == VoicePhase.LISTENING && partialText.isNotBlank() -> partialText
                lastTurn.assistantText.isNotBlank() -> lastTurn.assistantText
                lastTurn.userText.isNotBlank() -> "“${lastTurn.userText}”"
                else -> "Speak naturally in English, Hindi, or Marathi."
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF131B2E),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .border(1.dp, Color(0xFF25324E), RoundedCornerShape(18.dp))
            ) {
                Text(
                    text = transcriptText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFE2E8F0),
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(16.dp)
                )
            }

            if (!voiceError.isNullOrBlank() || permissionDenied) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (permissionDenied) "Microphone permission is required for Voice AI."
                    else voiceError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFCA5A5),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Start / Stop Controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val active = phase != VoicePhase.IDLE
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) Brush.linearGradient(listOf(Color(0xFFEF4444), Color(0xFFDC2626)))
                            else Brush.linearGradient(listOf(ElectricBlue, RoyalPurple))
                        )
                        .clickable {
                            if (active) {
                                onStopVoice()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) onStartVoice()
                                else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        .testTag("voice_toggle_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (active) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (active) "Stop voice conversation" else "Start voice conversation",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1F2937))
                        .clickable(onClick = onBack)
                        .testTag("voice_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit voice mode",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
