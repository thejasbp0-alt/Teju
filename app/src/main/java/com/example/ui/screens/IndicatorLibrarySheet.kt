package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.IndicatorCategory
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.IndicatorPresetItem
import com.example.domain.model.IndicatorType
import com.example.ui.theme.AskCrimson
import com.example.ui.theme.BidEmerald
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PocGold
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

private val INDICATOR_PALETTE = listOf(
    0xFF38BDF8L,
    0xFFF59E0BL,
    0xFF00E676L,
    0xFFFF3B5CL,
    0xFFA78BFA.toLong(),
    0xFFE879F9L,
    0xFF2DD4BFL,
    0xFFFACC15L
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndicatorLibrarySheet(
    activeIndicators: List<IndicatorConfig>,
    savedPresets: List<IndicatorPresetItem>,
    onToggleIndicatorType: (IndicatorType) -> Unit,
    onAddInstance: (IndicatorType) -> Unit,
    onUpdateIndicator: (IndicatorConfig) -> Unit,
    onRemoveIndicator: (String) -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (IndicatorPresetItem) -> Unit,
    onDeletePreset: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Library, 1 = Active/Edit, 2 = Presets
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<IndicatorCategory?>(null) }
    var presetName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Indicators & Presets", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    Text(
                        "${IndicatorType.entries.size} pro studies • ${activeIndicators.size} active",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close indicators", tint = TextSecondary)
                }
            }

            Spacer(Modifier.height(8.dp))

            // 3-way segmented bar: Library | Active (Edit) | Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    0 to "Library (${IndicatorType.entries.size})",
                    1 to "Active (${activeIndicators.size})",
                    2 to "Presets (${savedPresets.size})"
                ).forEach { (idx, label) ->
                    val active = selectedSection == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) CyanAccent.copy(alpha = 0.18f) else SlatePanel)
                            .border(1.dp, if (active) CyanAccent else SteelBorder, RoundedCornerShape(9.dp))
                            .clickable { selectedSection = idx }
                            .padding(vertical = 9.dp)
                            .testTag("indicator_section_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) CyanAccent else TextSecondary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            when (selectedSection) {
                0 -> {
                    // Searchable Library with Category Filter Chips
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("indicator_search_input"),
                        placeholder = { Text("Search RSI, EMA, Ichimoku, CVD, Fibonacci...", color = TextMuted) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = CyanAccent) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = SteelBorder,
                            focusedContainerColor = SlatePanel,
                            unfocusedContainerColor = SlatePanel,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        CategoryFilterChip("All", selectedCategory == null) { selectedCategory = null }
                        IndicatorCategory.entries.forEach { cat ->
                            CategoryFilterChip(cat.label, selectedCategory == cat) { selectedCategory = cat }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    val filtered = IndicatorType.entries.filter { type ->
                        val catMatch = selectedCategory == null || type.category == selectedCategory
                        val qMatch = query.isBlank() ||
                            type.displayName.contains(query, ignoreCase = true) ||
                            type.shortName.contains(query, ignoreCase = true) ||
                            type.category.label.contains(query, ignoreCase = true)
                        catMatch && qMatch
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.name }) { type ->
                            val activeCount = activeIndicators.count { it.type == type }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (activeCount > 0) SlateElevated else SlatePanel)
                                    .border(
                                        1.dp,
                                        if (activeCount > 0) CyanAccent.copy(alpha = 0.65f) else SteelBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onToggleIndicatorType(type) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(type.defaultColorArgb))
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            text = type.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${type.category.label} • ${if (type.isOverlay) "Price Overlay" else "Oscillator Pane"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (activeCount > 0) {
                                        // Allow adding multiple instances (e.g. EMA 9 + EMA 21 + EMA 200)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(SlatePanel)
                                                .border(1.dp, SteelBorder, RoundedCornerShape(6.dp))
                                                .clickable { onAddInstance(type) }
                                                .padding(horizontal = 7.dp, vertical = 5.dp)
                                        ) {
                                            Text("+1", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (activeCount > 0) BidEmerald.copy(alpha = 0.2f) else SlateElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (activeCount > 0) Icons.Filled.Check else Icons.Filled.Add,
                                            contentDescription = "Toggle ${type.displayName}",
                                            tint = if (activeCount > 0) BidEmerald else TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Active Indicators Parameter & Color Editor
                    if (activeIndicators.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("No active indicators. Add studies from Library.", color = TextMuted)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(activeIndicators, key = { it.id }) { config ->
                                ActiveIndicatorEditorCard(
                                    config = config,
                                    onUpdate = onUpdateIndicator,
                                    onRemove = { onRemoveIndicator(config.id) }
                                )
                            }
                        }
                    }
                }

                2 -> {
                    // Save & Load Presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = presetName,
                            onValueChange = { presetName = it },
                            modifier = Modifier.weight(1f).testTag("preset_name_input"),
                            placeholder = { Text("Preset name (e.g. Scalp Setup)", color = TextMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = SteelBorder,
                                focusedContainerColor = SlatePanel,
                                unfocusedContainerColor = SlatePanel,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                        Button(
                            onClick = {
                                if (presetName.isNotBlank()) {
                                    onSavePreset(presetName)
                                    presetName = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = VoidBlack),
                            modifier = Modifier.testTag("save_preset_button")
                        ) {
                            Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save")
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = SteelBorder)
                    Spacer(Modifier.height(8.dp))

                    if (savedPresets.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("No saved presets yet. Save your active indicator stack above.", color = TextMuted)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(savedPresets, key = { it.id }) { preset ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SlatePanel)
                                        .border(1.dp, SteelBorder, RoundedCornerShape(10.dp))
                                        .clickable {
                                            onApplyPreset(preset)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(preset.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        Text(
                                            preset.configs.joinToString(" • ") { it.labelWithParams() },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                    IconButton(onClick = { onDeletePreset(preset.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete preset", tint = AskCrimson)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) PocGold.copy(alpha = 0.16f) else SlatePanel)
            .border(1.dp, if (selected) PocGold else SteelBorder, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) PocGold else TextSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ActiveIndicatorEditorCard(
    config: IndicatorConfig,
    onUpdate: (IndicatorConfig) -> Unit,
    onRemove: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SlatePanel)
            .border(1.dp, SteelBorder, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = Color(config.colorArgb), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(config.type.displayName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove indicator", tint = AskCrimson, modifier = Modifier.size(18.dp))
            }
        }

        // Editable numeric parameters with +/- steppers
        config.params.forEach { (key, value) ->
            val isFractional = value < 1.0 || key.contains("step", true) || key.contains("mult", true) || key.contains("std", true)
            val step = if (isFractional) (if (key.contains("step", true)) 0.01 else 0.5) else 1.0
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(key.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(SlateElevated)
                            .clickable {
                                val next = (value - step).coerceAtLeast(if (isFractional) 0.01 else 1.0)
                                onUpdate(config.copy(params = config.params + (key to next)))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("-", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Text(
                        text = if (isFractional) String.format("%.2f", value) else value.toInt().toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanAccent
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(SlateElevated)
                            .clickable {
                                val next = (value + step).coerceAtMost(500.0)
                                onUpdate(config.copy(params = config.params + (key to next)))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                }
            }
        }

        // Color selector row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("COLOR", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            INDICATOR_PALETTE.forEach { argb ->
                val selected = config.colorArgb == argb
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(if (selected) 2.dp else 0.dp, Color.White, CircleShape)
                        .clickable { onUpdate(config.copy(colorArgb = argb)) }
                )
            }
        }
    }
}
