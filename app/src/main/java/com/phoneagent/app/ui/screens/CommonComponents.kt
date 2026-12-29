package com.phoneagent.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AiMode

@Composable
internal fun StatusPill(status: String) {
    val bg = when (status.uppercase()) {
        "OK" -> Color(0xFF16A34A)
        "FAILED", "BLOCKED" -> Color(0xFFDC2626)
        "CANCELLED" -> Color(0xFFD97706)
        else -> Color(0xFF4F46E5)
    }
    Surface(
        color = bg.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = status,
            color = bg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTag != null) Modifier.testTag(switchTag) else Modifier
        )
    }
}

@Composable
internal fun PermissionStepCard(
    title: String,
    description: String,
    isGranted: Boolean,
    actions: @Composable () -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = if (isGranted) Color(0xFF16A34A) else Color(0xFFD97706)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            actions()
        }
    }
}

@Composable
internal fun ReadinessBanner(
    isUz: Boolean,
    accessibilityConnected: Boolean,
    overlayGranted: Boolean,
    settings: AgentSettings,
    onGoSetup: () -> Unit,
    onGoSettings: () -> Unit
) {
    val missingApiKey = (settings.aiMode == AiMode.CLOUD_API || settings.aiMode == AiMode.HYBRID_AUTO) &&
        settings.apiKey.isBlank()
    val missingLocalModel = settings.aiMode == AiMode.LOCAL && settings.localModelPath.isBlank()

    when {
        !accessibilityConnected -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Oddiy chat ishlaydi • Telefonni boshqarish uchun Maxsus imkoniyatlarni yoqing."
                        else "Normal chat works • Enable Accessibility Service for screen control.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoSetup) {
                        Text(if (isUz) "Yoqish" else "Enable")
                    }
                }
            }
        }
        missingApiKey -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Cloud AI ishlashi uchun API kalitni (Gemini / OpenRouter) kiriting."
                        else "Enter your Cloud API key (Gemini / OpenRouter) in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoSettings) {
                        Text(if (isUz) "Kiritish" else "Set Key")
                    }
                }
            }
        }
        missingLocalModel -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Local SLM rejimi uchun .task yoki .bin model faylini tanlang."
                        else "Select a .task or .bin local model file in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoSettings) {
                        Text(if (isUz) "Tanlash" else "Select")
                    }
                }
            }
        }
        !overlayGranted && settings.floatingBubbleEnabled -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PictureInPictureAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Fonda yumaloq suzuvchi tugma chiqishi uchun Ustida ko'rsatish ruxsatini bering."
                        else "Grant Overlay permission for the Gemini-style floating background bubble.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoSetup) {
                        Text(if (isUz) "Ruxsat" else "Grant")
                    }
                }
            }
        }
    }
}
