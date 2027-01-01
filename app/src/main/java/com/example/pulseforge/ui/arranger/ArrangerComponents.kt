package com.example.pulseforge.ui.arranger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalStudioPalette

@Composable
internal fun ArrangerChip(
    label: String,
    active: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 7.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accent.copy(alpha = 0.22f) else palette.surface)
            .border(1.dp, if (active) accent else palette.borderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (active) accent else palette.textPrimary,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
internal fun ArrangerIconChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val tint = if (active) palette.primary else palette.textSecondary
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 7.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) palette.primary.copy(alpha = 0.20f) else palette.surface)
            .border(1.dp, if (active) palette.primary else palette.borderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDesc, tint = tint, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = tint, fontWeight = FontWeight.Bold)
            )
        }
    }
}
