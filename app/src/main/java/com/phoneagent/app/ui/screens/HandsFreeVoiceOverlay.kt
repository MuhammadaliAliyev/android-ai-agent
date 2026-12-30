package com.phoneagent.app.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Car-friendly, large-target fullscreen Hands-Free Voice Conversation overlay (v4.7).
 * Runs seamlessly on top of the existing Live Voice loop (Cloud/Android STT + any LLM + Cloud/Android TTS)
 * with zero extra network protocols or provider lock-in.
 */
@Composable
internal fun HandsFreeVoiceOverlay(
    isUz: Boolean,
    isListening: Boolean,
    isTranscribing: Boolean,
    isRunning: Boolean,
    isSpeaking: Boolean,
    audioLevel: Float,
    partialSpeech: String,
    latestAssistantText: String,
    statusMessage: String,
    onInterruptAndSpeak: () -> Unit,
    onFinishListening: () -> Unit,
    onStopCurrentTurn: () -> Unit,
    onTriggerBriefing: () -> Unit,
    onMinimizeToChat: () -> Unit,
    onEndVoiceMode: () -> Unit
) {
    val orbExtraDp by animateDpAsState(
        targetValue = if (isListening) (audioLevel.coerceIn(0f, 1f) * 32f).dp else 0.dp,
        animationSpec = tween(durationMillis = 120),
        label = "voice_orb_pulse"
    )

    val orbColors = when {
        isListening -> listOf(Color(0xFF10B981), Color(0xFF059669), Color(0xFF0D9488))
        isSpeaking -> listOf(Color(0xFF06B6D4), Color(0xFF2563EB), Color(0xFF4F46E5))
        isRunning || isTranscribing -> listOf(Color(0xFF7C3AED), Color(0xFF4F46E5), Color(0xFFEC4899))
        else -> listOf(Color(0xFF4F46E5), Color(0xFF6366F1), Color(0xFF06B6D4))
    }

    val stateHeadline = when {
        isTranscribing -> if (isUz) "Ovoz matnga aylantirilmoqda..." else "Transcribing speech..."
        isListening -> if (isUz) "Gapiring, eshityapman..." else "Listening..."
        isSpeaking -> if (isUz) "Javob o'qilmoqda..." else "Speaking..."
        isRunning -> statusMessage.ifBlank { if (isUz) "O'ylayapman..." else "Thinking..." }
        else -> if (isUz) "Hands-Free tayyor" else "Hands-Free Ready"
    }

    Dialog(
        onDismissRequest = onMinimizeToChat,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .testTag("hands_free_voice_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top action bar: Title + Briefing + Minimize to Chat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Ovozli suhbat" else "Hands-Free Voice",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = onTriggerBriefing,
                        enabled = !isRunning,
                        modifier = Modifier.testTag("hands_free_briefing_button")
                    ) {
                        Text(if (isUz) "☀️ Xulosa" else "☀️ Brief")
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onMinimizeToChat,
                        modifier = Modifier.testTag("hands_free_minimize_button")
                    ) {
                        Text(if (isUz) "Chat" else "Chat")
                    }
                }

                Spacer(Modifier.height(28.dp))

                // Pulsing large status orb
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(188.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(144.dp + orbExtraDp)
                            .clip(CircleShape)
                            .background(Brush.radialGradient(orbColors.map { it.copy(alpha = 0.25f) }))
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(116.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(orbColors))
                    ) {
                        val icon = when {
                            isListening -> Icons.Default.Mic
                            isSpeaking -> Icons.AutoMirrored.Filled.VolumeUp
                            isRunning || isTranscribing -> Icons.Default.AutoAwesome
                            else -> Icons.Default.GraphicEq
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = stateHeadline,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(16.dp))

                // Large readable live transcript / reply box
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val displayText = when {
                            partialSpeech.isNotBlank() -> "\"$partialSpeech\""
                            latestAssistantText.isNotBlank() -> latestAssistantText
                            else -> if (isUz) {
                                "Savol bering yoki buyruq ayting. Javob tugashi bilan ilova avtomatik yana tinglashga o'tadi."
                            } else {
                                "Ask anything or speak a command. After replying, listening resumes automatically."
                            }
                        }
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Huge car-friendly primary button
                when {
                    isListening -> {
                        Button(
                            onClick = onFinishListening,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("hands_free_done_listening")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isUz) "Tayyor (Yuborish)" else "Done (Send)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                    isRunning && !isSpeaking -> {
                        Button(
                            onClick = onStopCurrentTurn,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isUz) "To'xtatish" else "Stop",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                    else -> {
                        Button(
                            onClick = onInterruptAndSpeak,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("hands_free_speak_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isSpeaking) {
                                    if (isUz) "Bo'lib gapirish" else "Interrupt & Speak"
                                } else {
                                    if (isUz) "Gapirish" else "Speak Now"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Big End Voice Mode button
                Button(
                    onClick = onEndVoiceMode,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("hands_free_end_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Ovozli suhbatni tugatish" else "End Voice Mode",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}
