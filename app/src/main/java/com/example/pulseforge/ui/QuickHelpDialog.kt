package com.example.pulseforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalStudioPalette

@Composable
fun QuickHelpDialog(
    onDismiss: () -> Unit,
    onOpenAi: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val tips = listOf(
        "Appui court / long sur un pas" to "Appui court active ou coupe un pas. Appui long ouvre la vélocité (0-127) et la probabilité (0-100 %).",
        "Actions rapides contextuelles" to "Utilisez le bouton « Actions » à droite des onglets pour afficher des raccourcis dédiés à l'onglet actif (Rack, Mixeur, Auto, Partition, IA…).",
        "Rack & Piano Roll en Canvas" to "Grille et tête de lecture dessinées en Canvas pour une fluidité optimale, avec bascule instantanée Piano Roll ↔ Portée.",
        "Mixeur & Automations rapides" to "6 presets Mixeur en 1 tap (Punchy, Chaleureux, Stéréo Large, Club & Sub, Clarté, Neutre) et 5 courbes d'automation génératives.",
        "11 Thèmes studio en direct" to "Touchez le bouton IA ou l’éclair ⚡ pour basculer entre les 11 ambiances, dont Clair Studio haute lisibilité en plein jour.",
        "Assistant IA & Recettes chaînées" to "Filtrez les idées par mot-clé ou lancez une recette chaînée (groove + basse + mix + filtre) annulable en 1 seul Undo.",
        "Diagnostic & Test 5 min" to "Touchez le vumètre pour tester le sinus 440 Hz, choisir Stable / Faible latence et lancer le test de charge de 5 minutes."
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxH = (maxHeight - 16.dp).coerceAtLeast(260.dp)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.console,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 720.dp)
                    .heightIn(max = maxH)
                    .border(1.5.dp, palette.secondary.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = null,
                                tint = palette.secondary
                            )
                            Text(
                                text = "Guide rapide Drums Forge",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Fermer", tint = palette.textSecondary)
                        }
                    }

                    tips.forEach { (title, desc) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = palette.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenAi()
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("Ouvrir l’IA", color = palette.primary)
                        }
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.secondary,
                                contentColor = palette.background
                            ),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Compris", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
