package com.masterofchessstrategy.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt

/** Preview intermediate values locally and persist once when the gesture ends. */
@Composable
internal fun AutoPlaybackSpeedSlider(speedPermille: Int, enabled: Boolean, tag: String, onSpeed: (Int) -> Unit) {
    var draft by remember(speedPermille, enabled) { mutableIntStateOf(speedPermille) }
    val speed = draft / 1_000f
    Text("演局速度 ${speed.toString().trimEnd('0').trimEnd('.')}×")
    Slider(
        value = speed,
        onValueChange = { draft = (it * 1_000).roundToInt() },
        onValueChangeFinished = { if (draft != speedPermille) onSpeed(draft) },
        enabled = enabled,
        valueRange = 0.5f..4f,
        modifier = Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = "演局速度" },
    )
}
