package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ViewportScale
import com.example.engine.GeckoCompanionManager
import com.example.ui.PrimeWaUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    uiState: PrimeWaUiState,
    onDismiss: () -> Unit,
    onSelectScale: (ViewportScale) -> Unit,
    onToggleSpeakerphone: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onTogglePreferredCamera: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleDarkTheme: () -> Unit,
    onRequestPermissions: () -> Unit,
    onReleaseCallAudio: () -> Unit,
    onRequestResetSession: () -> Unit,
    onConfirmResetSession: () -> Unit,
    onDismissResetConfirmation: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Companion Controls & Diagnostics",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "Screen Zoom & Density",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ViewportScale.entries.forEach { scale ->
                    FilterChip(
                        selected = uiState.preferences.scale == scale,
                        onClick = { onSelectScale(scale) },
                        label = { Text(scale.label) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("scale_option_${scale.name}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            SettingSwitchRow(
                title = "Speakerphone Default",
                subtitle = "Route WhatsApp Web call audio through main speaker",
                checked = uiState.preferences.speakerphoneEnabled,
                onCheckedChange = { onToggleSpeakerphone() },
                testTag = "switch_speakerphone"
            )

            SettingSwitchRow(
                title = "Prefer Front Camera",
                subtitle = if (uiState.engine.preferFrontCamera) "Front selfie camera selected" else "Rear main camera selected",
                checked = uiState.engine.preferFrontCamera,
                onCheckedChange = { onTogglePreferredCamera() },
                testTag = "switch_front_camera"
            )

            SettingSwitchRow(
                title = "Keep Screen Awake",
                subtitle = "Prevent Android from sleeping during calls or QR linking",
                checked = uiState.preferences.keepScreenOn,
                onCheckedChange = { onToggleKeepScreenOn() },
                testTag = "switch_keep_screen_on"
            )

            SettingSwitchRow(
                title = "Desktop Firefox 143 Mode",
                subtitle = "Spoofs Desktop Firefox UA & 980px layout for WhatsApp Web",
                checked = uiState.engine.isDesktopMode,
                onCheckedChange = { onToggleDesktopMode() },
                testTag = "switch_desktop_mode"
            )

            SettingSwitchRow(
                title = "Obsidian Dark Chrome",
                subtitle = "High-contrast dark controls around the web viewport",
                checked = uiState.preferences.darkTheme,
                onCheckedChange = { onToggleDarkTheme() },
                testTag = "switch_dark_theme"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Engine & Device Telemetry",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Android API: ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE}) · ${Build.MODEL}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Mic: ${if (uiState.engine.micGranted) "Granted" else "Denied"} · Cam: ${if (uiState.engine.cameraGranted) "Granted" else "Denied"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "UA: ${GeckoCompanionManager.DESKTOP_FIREFOX_UA}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!uiState.engine.micGranted || !uiState.engine.cameraGranted) {
                Button(
                    onClick = onRequestPermissions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("grant_missing_perms_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Grant Camera & Microphone Permissions")
                }
            }

            if (uiState.engine.activeCallMediaGranted) {
                OutlinedButton(
                    onClick = onReleaseCallAudio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("release_audio_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Reset Call Audio Routing")
                }
            }

            Button(
                onClick = onRequestResetSession,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("reset_session_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Clear Linked Session & Reload QR")
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (uiState.showResetConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissResetConfirmation,
            title = { Text("Unlink WhatsApp Web?") },
            text = {
                Text("This clears cookies and local session storage inside PrimeWA so you can link a new QR code or phone number.")
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmResetSession,
                    modifier = Modifier.testTag("confirm_reset_session_button")
                ) {
                    Text("Clear & Reload", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissResetConfirmation) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { onCheckedChange() },
            modifier = Modifier.testTag(testTag)
        )
    }
}
