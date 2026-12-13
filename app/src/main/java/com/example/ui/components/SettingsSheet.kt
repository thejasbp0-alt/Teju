package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppSettings
import com.example.domain.model.ExchangeType
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: AppSettings,
    activeExchange: ExchangeType,
    onSelectExchange: (ExchangeType) -> Unit,
    onSetAutoFallback: (Boolean) -> Unit,
    onSetBatterySaver: (Boolean) -> Unit,
    onSetBackgroundRecording: (Boolean) -> Unit,
    onSetFootprintTickMultiplier: (Int) -> Unit,
    onSetFootprintImbalanceRatio: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Foreground service works even if user declines notification visibility on some OEMs,
        // but requesting POST_NOTIFICATIONS ensures the ongoing status notification shows cleanly.
        onSetBackgroundRecording(true)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Terminal Settings", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    Text(
                        "Direct exchange APIs • No API key • Local Room cache",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close settings", tint = TextSecondary)
                }
            }

            // Exchange selector
            Text("PRIMARY EXCHANGE FEED", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExchangeType.entries.forEach { ex ->
                    val isSelected = settings.preferredExchange == ex
                    val isLive = activeExchange == ex
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) CyanAccent.copy(alpha = 0.16f) else SlatePanel)
                            .border(
                                1.dp,
                                if (isSelected) CyanAccent else SteelBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectExchange(ex) }
                            .padding(vertical = 10.dp, horizontal = 6.dp)
                            .testTag("exchange_${ex.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = ex.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) CyanAccent else TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        if (isLive) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = BidEmerald
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = SteelBorder)

            SettingToggleRow(
                title = "Automatic Exchange Fallback",
                subtitle = "Automatically switch to another live exchange if primary feed drops or rate-limits",
                checked = settings.autoFallback,
                testTag = "toggle_auto_fallback",
                onCheckedChange = onSetAutoFallback
            )

            SettingToggleRow(
                title = "Background Heatmap Recorder",
                subtitle = "Run foreground dataSync service to keep capturing order book liquidity while backgrounded",
                checked = settings.backgroundRecordingEnabled,
                testTag = "toggle_bg_recording",
                onCheckedChange = { enable ->
                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onSetBackgroundRecording(enable)
                    }
                }
            )

            SettingToggleRow(
                title = "Battery Saver Mode",
                subtitle = "Throttle depth snapshots from 100ms to 500ms and lower ticker polling frequency",
                checked = settings.batterySaverMode,
                testTag = "toggle_battery_saver",
                onCheckedChange = onSetBatterySaver
            )

            HorizontalDivider(color = SteelBorder)

            // Footprint tick grouping
            Text("FOOTPRINT TICK GROUPING", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 5, 10).forEach { mult ->
                    val active = settings.footprintTickMultiplier == mult
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) CyanAccent.copy(alpha = 0.16f) else SlatePanel)
                            .border(1.dp, if (active) CyanAccent else SteelBorder, RoundedCornerShape(8.dp))
                            .clickable { onSetFootprintTickMultiplier(mult) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${mult}x Tick",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) CyanAccent else TextSecondary
                        )
                    }
                }
            }

            Text("FOOTPRINT IMBALANCE RATIO", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2.0 to "200%", 3.0 to "300%", 4.0 to "400%").forEach { (ratio, label) ->
                    val active = settings.footprintImbalanceRatio == ratio
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) CyanAccent.copy(alpha = 0.16f) else SlatePanel)
                            .border(1.dp, if (active) CyanAccent else SteelBorder, RoundedCornerShape(8.dp))
                            .clickable { onSetFootprintImbalanceRatio(ratio) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) CyanAccent else TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SlatePanel)
            .border(1.dp, SteelBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianSurface,
                checkedTrackColor = CyanAccent
            )
        )
    }
}
