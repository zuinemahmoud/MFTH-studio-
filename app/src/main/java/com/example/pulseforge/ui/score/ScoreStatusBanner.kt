package com.example.pulseforge.ui.score

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalStudioPalette

@Composable
internal fun ScoreMidiBanner(
    message: String,
    isError: Boolean,
    detectedBpm: Float?,
    onApplyBpm: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background((if (isError) palette.danger else palette.positive).copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (isError) palette.danger else palette.positive,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.weight(1f)
        )
        if (!isError && detectedBpm != null && detectedBpm in 40f..240f) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .clickable {
                        onApplyBpm(detectedBpm)
                        onDismiss()
                    }
                    .testTag("score_apply_midi_bpm_button")
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.primary.copy(alpha = 0.22f))
                    .border(1.dp, palette.primary, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Appliquer ${detectedBpm.toInt()} BPM",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = palette.primary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .clickable(onClick = onDismiss)
                .testTag("score_midi_banner_ok_button")
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "OK",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}
