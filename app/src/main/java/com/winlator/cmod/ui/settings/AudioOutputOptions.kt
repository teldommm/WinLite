package com.winlator.cmod.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.container.Container
import com.winlator.cmod.core.AudioOutputSettings
import com.winlator.cmod.core.StringUtils
import com.winlator.cmod.ui.theme.DialogButtonTone
import com.winlator.cmod.ui.theme.TablerIcons
import com.winlator.cmod.ui.theme.ThemedDialog
import com.winlator.cmod.ui.theme.ThemedDialogActionRow
import com.winlator.cmod.ui.theme.ThemedDialogButton
import com.winlator.cmod.ui.theme.ThemedDialogScrollBody
import com.winlator.cmod.ui.theme.ThemedDialogTitle
import com.winlator.cmod.ui.theme.accentSliderColors
import com.winlator.cmod.ui.uiStr
import kotlin.math.roundToInt

@Composable
internal fun AudioDriverOptions(
    driver: String,
    driverEntries: List<String>,
    value: (String) -> String,
    inherited: ((String) -> String)? = null,
    onDriverChanged: (String) -> Unit,
    onOptionsConfirmed: (Map<String, String>) -> Unit
) {
    val alsa = driver == Container.AUDIO_ALSA_OBOE
    val hasConfiguration = alsa || driver == Container.AUDIO_PULSE_OBOE
    val configurationLabel = uiStr(R.string.audio_configuration)
    var configuring by remember(driver) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            val selected = driverEntries.firstOrNull { StringUtils.parseIdentifier(it) == driver }
            SettingChoice(uiStr(R.string.ui_audio_driver), selected ?: driver, driverEntries) {
                onDriverChanged(StringUtils.parseIdentifier(it))
            }
        }
        if (hasConfiguration) {
            IconButton(onClick = { configuring = true }, modifier = Modifier.padding(end = 6.dp)) {
                Icon(TablerIcons.Settings, contentDescription = configurationLabel)
            }
        }
    }
    if (configuring && hasConfiguration) {
        AudioOutputDialog(
            configurationLabel,
            alsa,
            value = { key -> value(key).ifEmpty { inherited?.invoke(key).orEmpty() } },
            onDismiss = { configuring = false },
            onConfirm = onOptionsConfirmed
        )
    }
}

@Composable
private fun AudioOutputDialog(
    title: String,
    alsa: Boolean,
    value: (String) -> String,
    onDismiss: () -> Unit,
    onConfirm: (Map<String, String>) -> Unit
) {
    val apiLabels = mapOf(
        AudioOutputSettings.AUTO to uiStr(R.string.ui_automatic),
        AudioOutputSettings.AAUDIO to uiStr(R.string.audio_api_aaudio),
        AudioOutputSettings.OPENSL_ES to uiStr(R.string.audio_api_opensles)
    )
    var api by remember {
        mutableStateOf(value(AudioOutputSettings.API).takeIf(apiLabels::containsKey) ?: AudioOutputSettings.AUTO)
    }
    val amountKey = if (alsa) AudioOutputSettings.BUFFER else AudioOutputSettings.LATENCY
    val increment = if (alsa) AudioOutputSettings.BUFFER_STEP_BYTES else 1
    val maximum = if (alsa) AudioOutputSettings.MAX_BUFFER_BYTES else AudioOutputSettings.MAX_LATENCY_MS
    var amount by remember {
        mutableIntStateOf(
            if (alsa) AudioOutputSettings.bufferSize(value(amountKey))
            else AudioOutputSettings.latencyMs(value(amountKey))
        )
    }
    val amountLabel = uiStr(if (alsa) R.string.audio_buffer_size else R.string.audio_pulse_latency)
    val amountText = if (amount == 0) uiStr(R.string.ui_automatic)
    else uiStr(if (alsa) R.string.audio_buffer_bytes else R.string.audio_latency_ms, amount)
    ThemedDialog(onDismissRequest = onDismiss) {
        ThemedDialogTitle(title)
        ThemedDialogScrollBody {
            SettingsCard {
                SettingMappedChoice(uiStr(R.string.audio_output_api), api, apiLabels) { api = it }
                SettingsDivider()
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(amountLabel, modifier = Modifier.weight(1f))
                        Text(amountText, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Slider(
                        value = amount.toFloat(),
                        onValueChange = { amount = (it / increment).roundToInt() * increment },
                        valueRange = 0f..maximum.toFloat(),
                        colors = accentSliderColors(),
                        modifier = Modifier.fillMaxWidth().semantics {
                            contentDescription = amountLabel
                            stateDescription = amountText
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        ThemedDialogActionRow { button ->
            ThemedDialogButton(uiStr(R.string.cancel), button, onClick = onDismiss)
            ThemedDialogButton(uiStr(R.string.ok), button, DialogButtonTone.Accent) {
                onConfirm(mapOf(AudioOutputSettings.API to api, amountKey to amount.toString()))
                onDismiss()
            }
        }
    }
}
