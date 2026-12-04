package com.winlator.cmod.ui.settings

import com.winlator.cmod.ui.theme.ThemedDialogActionRow
import com.winlator.cmod.ui.theme.WinZMotion
import com.winlator.cmod.ui.theme.accentCheckboxColors
import com.winlator.cmod.R
import com.winlator.cmod.core.EnvVars
import com.winlator.cmod.core.WineVideoSettings
import com.winlator.cmod.ui.uiStr
import com.winlator.cmod.ui.theme.ThemedDialogScrollBody
import com.winlator.cmod.ui.theme.ThemedDialogTitle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.winlator.cmod.ui.theme.controlAccentColor
import com.winlator.cmod.ui.theme.ThemedDialog
import com.winlator.cmod.ui.theme.WinZShapes
import com.winlator.cmod.ui.theme.hairlineColor

enum class EnvValueKind { CHECKBOX, SELECT, MULTI, TEXT, NUMBER }

data class EnvVariableSpec(
    val name: String,
    val kind: EnvValueKind,
    val options: List<String> = emptyList(),
    val enabledAliases: Set<String> = emptySet()
)

data class EditableEnvVariable(val name: String, val value: String)

val knownEnvironmentVariables = listOf(
    EnvVariableSpec("ZINK_DESCRIPTORS", EnvValueKind.SELECT, listOf("auto", "lazy", "cached", "notemplates")),
    EnvVariableSpec("ZINK_DEBUG", EnvValueKind.MULTI, listOf("nir", "spirv", "tgsi", "validation", "sync", "compact", "noreorder")),
    EnvVariableSpec("MESA_SHADER_CACHE_DISABLE", EnvValueKind.CHECKBOX, listOf("false", "true")),
    EnvVariableSpec("MESA_SHADER_CACHE_MAX_SIZE", EnvValueKind.TEXT),
    EnvVariableSpec("WRAPPER_PIPELINE_CACHE", EnvValueKind.CHECKBOX, listOf("0", "1")),
    EnvVariableSpec("WRAPPER_PIPELINE_CACHE_MAX_SIZE", EnvValueKind.TEXT),
    EnvVariableSpec("FEX_DISKCACHE", EnvValueKind.CHECKBOX, listOf("0", "1")),
    EnvVariableSpec("mesa_glthread", EnvValueKind.CHECKBOX, listOf("false", "true")),
    EnvVariableSpec("WINEESYNC", EnvValueKind.CHECKBOX, listOf("0", "1")),
    EnvVariableSpec("TU_DEBUG", EnvValueKind.MULTI, listOf("forcecb", "nocb", "deck_emu", "startup", "nir", "nobin", "sysmem", "gmem", "forcebin", "layout", "noubwc", "nomultipos", "nolrz", "nolrzfc", "perf", "perfc", "flushall", "syncdraw", "push_consts_per_stage", "rast_order", "unaligned_store", "log_skip_gmem_ops", "dynamic", "bos", "3d_load", "fdm", "noconform", "rd")),
    EnvVariableSpec("DXVK_HUD", EnvValueKind.MULTI, listOf("scale=0.5", "scale=0.7", "opacity=0.5", "opacity=0.7", "devinfo", "fps", "frametimes", "submissions", "drawcalls", "pipelines", "descriptors", "memory", "gpuload", "version", "api", "cs", "compiler", "samplers")),
    EnvVariableSpec("DXVK_DISABLE_TIMELINE_SEMAPHORES", EnvValueKind.CHECKBOX, listOf("0", "1")),
    EnvVariableSpec("MESA_EXTENSION_MAX_YEAR", EnvValueKind.TEXT),
    EnvVariableSpec("VKD3D_SHADER_MODEL", EnvValueKind.TEXT),
    EnvVariableSpec(
        "WRAPPER_BLIT",
        EnvValueKind.CHECKBOX,
        listOf("0", "1"),
        enabledAliases = setOf("y", "yes", "t", "true")
    ),
    EnvVariableSpec("FD_DEV_FEATURES", EnvValueKind.TEXT),
    EnvVariableSpec("IR3_SHADER_DEBUG", EnvValueKind.MULTI, listOf("nouboopt", "nopreamble", "noearlypreamble", "nofp16", "nocache", "spillall", "fullsync", "fullnop", "nodescprefetch", "expandrpt", "noaliastex", "noaliasrt")),
    EnvVariableSpec("WRAPPER_MAX_IMAGE_COUNT", EnvValueKind.TEXT),
    EnvVariableSpec("MESA_GL_VERSION_OVERRIDE", EnvValueKind.TEXT),
    EnvVariableSpec("PULSE_LATENCY_MSEC", EnvValueKind.NUMBER),
    EnvVariableSpec("ALSA_LATENCY_MS", EnvValueKind.NUMBER),
    EnvVariableSpec("ALSA_PERFORMANCE_MODE", EnvValueKind.SELECT, listOf("low_latency", "none", "power_saving")),
    EnvVariableSpec(WineVideoSettings.DXGI_DEVICE_MANAGER_WORKAROUND, EnvValueKind.CHECKBOX, listOf("", "1")),
    EnvVariableSpec("WINE_NEW_MEDIASOURCE", EnvValueKind.CHECKBOX, listOf("0", "1")),
    EnvVariableSpec("GALLIUM_HUD", EnvValueKind.MULTI, listOf("simple", "fps", "frametime")),
    EnvVariableSpec("WINE_LARGE_ADDRESS_AWARE", EnvValueKind.CHECKBOX, listOf("0", "1")),
    EnvVariableSpec("WINEDLLOVERRIDES", EnvValueKind.TEXT)
)

fun parseEnvironmentVariables(raw: String): List<EditableEnvVariable> =
    EnvVars(raw).let { environment -> environment.map { EditableEnvVariable(it, environment.get(it)) } }

fun serializeEnvironmentVariables(rows: List<EditableEnvVariable>): String = EnvVars().apply {
    rows.distinctBy { it.name }.forEach { put(it.name, it.value) }
    WineVideoSettings.apply(this)
}.toString()

private fun specFor(name: String): EnvVariableSpec? = knownEnvironmentVariables.firstOrNull { it.name == name }

private fun defaultValueFor(spec: EnvVariableSpec?): String = when {
    spec?.name == WineVideoSettings.DXGI_DEVICE_MANAGER_WORKAROUND -> "1"
    spec?.kind == EnvValueKind.CHECKBOX || spec?.kind == EnvValueKind.SELECT -> spec?.options?.firstOrNull().orEmpty()
    else -> ""
}

private fun parseCustomInput(nameField: String, valueField: String): List<EditableEnvVariable> {
    if ('\u0000' in nameField) return emptyList()
    if ('=' !in nameField) {
        if (nameField.isBlank() || '\u0000' in valueField) return emptyList()
        return listOf(EditableEnvVariable(nameField, valueField))
    }

    // A pasted list still accepts NAME=value pairs, with optional export prefixes.
    val entries = LinkedHashMap<String, String>()
    nameField.split(Regex("\\s+")).forEach { token ->
        val split = token.indexOf('=')
        if (split <= 0) return@forEach
        var value = token.substring(split + 1)
        if (value.length >= 2 && value.first() in listOf('"', '\'') && value.last() == value.first()) {
            value = value.substring(1, value.length - 1)
        }
        entries[token.substring(0, split)] = value
    }
    return entries.map { (name, value) -> EditableEnvVariable(name, value) }
}

@Composable
fun EnvironmentVariablesEditor(
    value: String,
    onChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = remember(value) {
        mutableStateListOf<EditableEnvVariable>().apply { addAll(parseEnvironmentVariables(value)) }
    }
    var addOpen by remember { mutableStateOf(false) }
    // Names already on screen: only a variable that was just added animates in.
    val seen = remember { mutableSetOf<String>().apply { addAll(rows.map { it.name }) } }

    fun commit() = onChanged(serializeEnvironmentVariables(rows))

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rows.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = WinZShapes.Medium,
                border = BorderStroke(1.dp, hairlineColor()),
                color = MaterialTheme.colorScheme.surface
            ) {
                Text(
                    uiStr(R.string.ui_no_environment_variables_added),
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            SettingsCard {
                rows.forEachIndexed { index, row ->
                    // Keyed by name so text-field state follows its row when another row is removed.
                    key(row.name) {
                        val startVisible = remember { row.name in seen }
                        SideEffect { seen.add(row.name) }
                        val appear = remember { MutableTransitionState(startVisible).apply { targetState = true } }
                        AnimatedVisibility(
                            visibleState = appear,
                            enter = expandVertically(tween(260, easing = FastOutSlowInEasing)) + fadeIn(tween(220, delayMillis = 40))
                        ) {
                        Column {
                        if (index != 0) SettingsDivider()
                        EnvironmentVariableRow(
                            row = row,
                            onValue = { newValue ->
                                val at = rows.indexOfFirst { it.name == row.name }
                                if (at >= 0) {
                                    if (WineVideoSettings.isDisabled(row.name, newValue)) rows.removeAt(at)
                                    else rows[at] = rows[at].copy(value = newValue)
                                    commit()
                                }
                            },
                            onRemove = {
                                val at = rows.indexOfFirst { it.name == row.name }
                                if (at >= 0) {
                                    rows.removeAt(at)
                                    commit()
                                }
                            }
                        )
                        }
                        }
                    }
                }
            }
        }
        Button(
            onClick = { addOpen = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = controlAccentColor(), contentColor = Color.White)
        ) {
            Icon(Icons.Outlined.Add, null)
            Spacer(Modifier.width(7.dp))
            Text(uiStr(R.string.ui_add_variable))
        }
    }

    if (addOpen) {
        AddEnvironmentVariableDialog(
            existing = rows.associate { it.name to it.value },
            onDismiss = { addOpen = false },
            onAdd = { added ->
                added.forEach { entry ->
                    val at = rows.indexOfFirst { it.name == entry.name }
                    if (WineVideoSettings.isDisabled(entry.name, entry.value)) {
                        if (at >= 0) rows.removeAt(at)
                    } else if (at >= 0) rows[at] = entry else rows.add(entry)
                }
                commit()
                addOpen = false
            }
        )
    }
}

@Composable
private fun EnvironmentVariableRow(
    row: EditableEnvVariable,
    onValue: (String) -> Unit,
    onRemove: () -> Unit
) {
    val known = specFor(row.name)
    val spec = known ?: EnvVariableSpec(row.name, EnvValueKind.TEXT)
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Name + tag take all the free space as ONE weighted child, so the delete button is
            // always pinned to the right edge. (Two weighted siblings — the name with fill=false
            // and a weight(1f) Spacer — split the free space in half, and the half the short name
            // doesn't use is never given back, so the button drifted with the name's length.)
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.name,
                    modifier = Modifier.weight(1f, fill = false),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (known == null) {
                    Spacer(Modifier.width(8.dp))
                    CustomTag()
                }
            }
            IconButton(onClick = onRemove) { Icon(Icons.Outlined.DeleteOutline, uiStr(R.string.remove)) }
        }
        EnvValueEditor(spec, row.value, onValue)
    }
}

@Composable
private fun CustomTag() {
    Surface(
        shape = WinZShapes.Small,
        color = controlAccentColor().copy(alpha = 0.16f)
    ) {
        Text(
            uiStr(R.string.ui_custom),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = controlAccentColor()
        )
    }
}

/** Value editor matching the variable's kind; shared by the list rows and the add dialog. */
@Composable
private fun EnvValueEditor(spec: EnvVariableSpec, value: String, onValue: (String) -> Unit) {
    when (spec.kind) {
        EnvValueKind.CHECKBOX -> {
            val off = spec.options.getOrElse(0) { "0" }
            val on = spec.options.getOrElse(1) { "1" }
            val checked = if (spec.name == WineVideoSettings.DXGI_DEVICE_MANAGER_WORKAROUND) {
                !WineVideoSettings.isDisabled(spec.name, value)
            } else {
                value == on || value.lowercase() in spec.enabledAliases
            }
            SettingToggle(
                label = if (checked) uiStr(R.string.ui_enabled) else uiStr(R.string.disabled),
                checked = checked,
                onChanged = { onValue(if (it) on else off) }
            )
        }
        EnvValueKind.SELECT -> SettingChoice(
            label = uiStr(R.string.ui_value),
            selected = value.ifBlank { spec.options.firstOrNull().orEmpty() },
            entries = spec.options
        ) { onValue(it) }
        EnvValueKind.MULTI -> MultiEnvironmentChoice(spec.options, value, onValue)
        EnvValueKind.NUMBER -> SettingText(uiStr(R.string.ui_value), value) { onValue(it.filter(Char::isDigit)) }
        EnvValueKind.TEXT -> SettingText(uiStr(R.string.ui_value), value) { if ('\u0000' !in it) onValue(it) }
    }
}

@Composable
private fun MultiEnvironmentChoice(options: List<String>, value: String, onChanged: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val selectedText = value.ifBlank { uiStr(R.string.ui_none) }
    Surface(onClick = { open = true }, color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
            Text(uiStr(R.string.ui_value), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(selectedText, style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (open) {
        val selected = remember(value, open) {
            mutableStateListOf<String>().apply {
                addAll(value.split(',').map(String::trim).filter(String::isNotEmpty))
            }
        }
        ThemedDialog(onDismissRequest = { open = false }) {
            ThemedDialogTitle(uiStr(R.string.ui_select_values))
            val accent = controlAccentColor()
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 420.dp)) {
                items(options) { option ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = option in selected,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    // "key=value" options (scale=0.5 / scale=0.7, opacity=...) are
                                    // alternatives of one setting: picking one drops its siblings.
                                    val key = option.substringBefore('=', missingDelimiterValue = "")
                                    if (key.isNotEmpty()) selected.removeAll { it.startsWith("$key=") }
                                    if (option !in selected) selected.add(option)
                                } else selected.remove(option)
                            },
                            colors = accentCheckboxColors()
                        )
                        Text(option, modifier = Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            ThemedDialogActionRow { button ->
                OutlinedButton(
                    modifier = button,
                    onClick = { open = false },
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                    border = BorderStroke(1.dp, hairlineColor())
                ) { Text(uiStr(R.string.cancel)) }
                Button(
                    modifier = button,
                    onClick = {
                        // Keep the options' canonical order (not click order); values that aren't
                        // in the option list (typed by hand earlier) are kept at the end.
                        val ordered = options.filter { it in selected } + selected.filter { it !in options }
                        onChanged(ordered.joinToString(","))
                        open = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) { Text(uiStr(R.string.ui_done)) }
            }
        }
    }
}

private enum class AddMode { PRESET, CUSTOM }

@Composable
private fun AddEnvironmentVariableDialog(
    existing: Map<String, String>,
    onDismiss: () -> Unit,
    onAdd: (List<EditableEnvVariable>) -> Unit
) {
    val accent = controlAccentColor()
    val available = remember(existing) { knownEnvironmentVariables.filter { it.name !in existing } }
    var mode by remember { mutableStateOf(if (available.isEmpty()) AddMode.CUSTOM else AddMode.PRESET) }

    var presetName by remember { mutableStateOf(available.firstOrNull()?.name.orEmpty()) }
    val presetSpec = available.firstOrNull { it.name == presetName }
    var presetValue by remember(presetName) { mutableStateOf(defaultValueFor(presetSpec)) }

    var customName by remember { mutableStateOf("") }
    var customValue by remember { mutableStateOf("") }
    val bulk = '=' in customName
    val custom = remember(customName, customValue) { parseCustomInput(customName, customValue) }

    val toAdd: List<EditableEnvVariable> = when (mode) {
        AddMode.PRESET -> presetSpec?.let { listOf(EditableEnvVariable(it.name, presetValue)) } ?: emptyList()
        AddMode.CUSTOM -> custom
    }
    val replacing = toAdd.count { it.name in existing }

    ThemedDialog(onDismissRequest = onDismiss) {
        ThemedDialogTitle(uiStr(R.string.ui_add_environment_variable))
        ModeSwitch(mode, presetEnabled = available.isNotEmpty()) { mode = it }
        Spacer(Modifier.height(10.dp))
        ThemedDialogScrollBody(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (mode) {
                AddMode.PRESET -> {
                    SettingChoice(uiStr(R.string.ui_variable), presetName, available.map { it.name }) { presetName = it }
                    if (presetSpec != null) EnvValueEditor(presetSpec, presetValue) { presetValue = it }
                }
                AddMode.CUSTOM -> {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text(uiStr(R.string.ui_name)) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        maxLines = 4,
                        shape = WinZShapes.Small,
                        supportingText = if (bulk) { { Text(uiStr(R.string.ui_pasted_list_variable_s, custom.size)) } } else null
                    )
                    if (!bulk) {
                        OutlinedTextField(
                            value = customValue,
                            onValueChange = { customValue = it },
                            label = { Text(uiStr(R.string.ui_value)) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            maxLines = 4,
                            shape = WinZShapes.Small
                        )
                    } else if (custom.isNotEmpty()) {
                        SettingsCard {
                            custom.forEachIndexed { i, e ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp)) {
                                    Text(e.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false))
                                    Text(" = ${e.value}", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                }
                                if (i != custom.lastIndex) SettingsDivider()
                            }
                        }
                    }
                }
            }
            if (replacing > 0) {
                Text(
                    if (toAdd.size == 1) uiStr(R.string.ui_already_added_its_value_will_be_replaced)
                    else uiStr(R.string.ui_already_added_their_values_will_be_replac, replacing),
                    modifier = Modifier.padding(horizontal = 14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        ThemedDialogActionRow { button ->
            OutlinedButton(
                modifier = button,
                onClick = onDismiss,
                colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                border = BorderStroke(1.dp, hairlineColor())
            ) { Text(uiStr(R.string.cancel)) }
            Button(
                modifier = button,
                onClick = { onAdd(toAdd) },
                enabled = toAdd.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
            ) {
                Text(
                    when {
                        toAdd.size > 1 -> uiStr(R.string.ui_add, toAdd.size)
                        replacing > 0 -> uiStr(R.string.ui_replace)
                        else -> uiStr(R.string.ui_add_2)
                    }
                )
            }
        }
    }
}

@Composable
private fun ModeSwitch(mode: AddMode, presetEnabled: Boolean, onMode: (AddMode) -> Unit) {
    val accent = controlAccentColor()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = WinZShapes.Medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, hairlineColor())
    ) {
        // The accent pill slides between the two options instead of jumping.
        val slide by animateFloatAsState(if (mode == AddMode.PRESET) 0f else 1f, tween(WinZMotion.DurationPill, easing = FastOutSlowInEasing), label = "modeSlide")
        val pillRadius = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
        Row(
            Modifier.padding(3.dp).drawBehind {
                val w = size.width / 2f
                drawRoundRect(accent, topLeft = Offset(slide * w, 0f), size = Size(w, size.height), cornerRadius = CornerRadius(pillRadius))
            }
        ) {
            listOf(AddMode.PRESET to uiStr(R.string.preset), AddMode.CUSTOM to uiStr(R.string.ui_custom)).forEach { (m, label) ->
                val selected = m == mode
                val enabled = m != AddMode.PRESET || presetEnabled
                val textColor by animateColorAsState(
                    when {
                        selected -> Color.White
                        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    tween(220), label = "modeText"
                )
                Surface(
                    onClick = { onMode(m) },
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    shape = WinZShapes.Small,
                    color = Color.Transparent
                ) {
                    Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (m == AddMode.PRESET && !presetEnabled) uiStr(R.string.ui_all_added, label) else label,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = textColor
                        )
                    }
                }
            }
        }
    }
}
