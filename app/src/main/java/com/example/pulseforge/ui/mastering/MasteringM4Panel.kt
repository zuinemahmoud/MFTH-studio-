package com.example.pulseforge.ui.mastering

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pulseforge.mastering.MasteringAiMessage
import com.example.pulseforge.mastering.MasteringAiProposal
import com.example.pulseforge.mastering.MasteringGuardrailAlert
import com.example.pulseforge.mastering.MasteringQuickAction
import com.example.pulseforge.mastering.MasteringQuickActionKind
import com.example.pulseforge.mastering.MasteringQuickActionsCatalog
import com.example.pulseforge.mastering.MixReturnSuggestion
import com.example.ui.theme.ConsoleSlate
import com.example.ui.theme.CyberAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCoral
import com.example.ui.theme.NeonMint
import com.example.ui.theme.RackBorder
import com.example.ui.theme.RackBorderSubtle
import com.example.ui.theme.RackSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale

@Composable
fun MasteringAiTab(
    messages: List<MasteringAiMessage>,
    pendingProposal: MasteringAiProposal?,
    isBusy: Boolean,
    progressText: String,
    guardrails: List<MasteringGuardrailAlert>,
    mixReturns: List<MixReturnSuggestion>,
    enabledProvidersCount: Int,
    onSendPrompt: (String) -> Unit,
    onCancel: () -> Unit,
    onApplyProposal: () -> Unit,
    onRejectProposal: () -> Unit,
    onApplyMixReturn: (MixReturnSuggestion) -> Unit,
    onOpenMixer: () -> Unit,
    onOpenPlatforms: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenTags: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var showMixReturns by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick Actions Strip (all 20 real implemented M4 actions)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ConsoleSlate)
                .border(1.dp, RackBorder, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(15.dp))
                    Text("Actions rapides Mastering", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Text(
                    text = if (enabledProvidersCount > 0) "$enabledProvidersCount fournisseur(s) IA + local" else "Mode hors ligne (règles locales)",
                    color = if (enabledProvidersCount > 0) NeonMint else CyberAmber,
                    fontSize = 9.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MasteringQuickActionsCatalog.all.forEach { qa ->
                    QuickActionChip(qa) {
                        when (qa.kind) {
                            MasteringQuickActionKind.AI_PROMPT -> onSendPrompt(qa.prompt)
                            MasteringQuickActionKind.OPEN_PLATFORMS -> onOpenPlatforms()
                            MasteringQuickActionKind.OPEN_MIX_RETURN -> showMixReturns = true
                            MasteringQuickActionKind.OPEN_EXPORT -> onOpenExport()
                            MasteringQuickActionKind.OPEN_TAGS_IDENTIFY,
                            MasteringQuickActionKind.OPEN_TAGS_CLEAN -> onOpenTags?.invoke()
                        }
                    }
                }
            }
        }

        // Live Guardrails Banner
        if (guardrails.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(NeonCoral.copy(alpha = 0.14f))
                    .border(1.dp, NeonCoral.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                guardrails.forEach { alert ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = alert.title, tint = if (alert.isCritical) NeonCoral else CyberAmber, modifier = Modifier.size(15.dp))
                        Text("${alert.title} : ${alert.message}", color = if (alert.isCritical) NeonCoral else CyberAmber, fontSize = 10.sp)
                    }
                }
            }
        }

        // Pending Proposal Review Card (Apply / Reject)
        pendingProposal?.let { prop ->
            PendingProposalCard(
                proposal = prop,
                onApply = onApplyProposal,
                onReject = onRejectProposal
            )
        }

        // Prompt Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Ex: « plus puissant sans écraser », « prêt pour Spotify », « enlève le souffle »", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("mastering_ai_input")
            )
            if (isBusy) {
                Button(
                    onClick = onCancel,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCoral, contentColor = VoidBlack),
                    modifier = Modifier.height(52.dp).testTag("mastering_ai_cancel")
                ) {
                    Icon(Icons.Filled.Cancel, contentDescription = "Annuler", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop")
                }
            } else {
                Button(
                    onClick = {
                        val t = inputText.trim()
                        if (t.isNotEmpty()) {
                            onSendPrompt(t)
                            inputText = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidBlack),
                    modifier = Modifier.height(52.dp).testTag("mastering_ai_send")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Envoyer", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Envoyer", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (isBusy) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(progressText.ifBlank { "Calcul et boucle d'itération locale…" }, color = ElectricCyan, fontSize = 10.sp)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ElectricCyan, trackColor = VoidBlack)
            }
        }

        // Mix-return suggestions ("Retour au mix")
        if (mixReturns.isNotEmpty() || showMixReturns) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConsoleSlate)
                    .border(1.dp, CyberAmber.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Tune, contentDescription = null, tint = CyberAmber, modifier = Modifier.size(16.dp))
                        Text("Retour au mix (${mixReturns.size})", color = CyberAmber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onOpenMixer, modifier = Modifier.height(48.dp)) {
                        Text("Ouvrir Mixeur", fontSize = 10.sp)
                    }
                }
                if (mixReturns.isEmpty()) {
                    Text("Aucun défaut majeur d'origine mixage détecté sur la source actuelle.", color = NeonMint, fontSize = 10.sp)
                } else {
                    mixReturns.forEach { mr ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(RackSurface)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(mr.issueTitle, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                Text(mr.reasonWithNumbers, color = TextSecondary, fontSize = 10.sp)
                            }
                            Button(
                                onClick = { onApplyMixReturn(mr) },
                                colors = ButtonDefaults.buttonColors(containerColor = CyberAmber, contentColor = VoidBlack),
                                modifier = Modifier.height(48.dp).testTag("mix_return_apply_${mr.id}")
                            ) {
                                Text("Corriger piste", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Conversation History
        if (messages.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ConsoleSlate)
                    .border(1.dp, RackBorderSubtle, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Historique assistant", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                messages.takeLast(8).forEach { m ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (m.fromUser) ElectricCyan.copy(alpha = 0.12f) else RackSurface)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(if (m.fromUser) "Vous" else "Assistant Mastering", color = if (m.fromUser) ElectricCyan else CyberAmber, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            if (m.sourceBadge.isNotBlank()) {
                                Text(m.sourceBadge, color = TextMuted, fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily)
                            }
                        }
                        Text(m.text, color = TextPrimary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionChip(qa: MasteringQuickAction, onClick: () -> Unit) {
    val accent = when (qa.accentKey) {
        "mint" -> NeonMint
        "amber" -> CyberAmber
        "coral" -> NeonCoral
        else -> ElectricCyan
    }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp)
            .testTag("m_qa_${qa.id}"),
        contentAlignment = Alignment.Center
    ) {
        Text(qa.label, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PendingProposalCard(
    proposal: MasteringAiProposal,
    onApply: () -> Unit,
    onReject: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ConsoleSlate)
            .border(1.5.dp, ElectricCyan, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Aperçu proposition IA", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(proposal.sourceLabel, color = CyberAmber, fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily)
        }
        Text(proposal.summary, color = TextPrimary, fontSize = 11.sp)
        Text(
            "Avant ${fmt1(proposal.beforeLufs)} LUFS (${fmt2(proposal.beforeTruePeakDbTp)} dBTP) → Après ${fmt1(proposal.afterLufs)} LUFS (${fmt2(proposal.afterTruePeakDbTp)} dBTP) · PLR ${fmt1(proposal.afterPlrDb)} dB · GR max ${fmt1(proposal.afterMaxGrDb)} dB · Gain calculé ${sign1(proposal.computedExactGainDb)} dB",
            color = NeonMint,
            fontSize = 10.sp,
            fontFamily = JetBrainsMonoFontFamily
        )
        proposal.explanations.take(5).forEach { exp ->
            Text("• $exp", color = TextSecondary, fontSize = 10.sp)
        }
        if (proposal.iterations.isNotEmpty()) {
            Text(
                "Boucle (${proposal.iterations.size}/5 itér.) : ${proposal.iterations.last().note}",
                color = TextMuted,
                fontSize = 9.sp,
                fontFamily = JetBrainsMonoFontFamily
            )
        }
        if (proposal.guardrails.isNotEmpty()) {
            proposal.guardrails.forEach { g ->
                Text("⚠ ${g.title} : ${g.message}", color = if (g.isCritical) NeonCoral else CyberAmber, fontSize = 10.sp)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onReject,
                modifier = Modifier.weight(1f).height(48.dp).testTag("mastering_ai_reject")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Rejeter", tint = NeonCoral, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Rejeter", color = NeonCoral)
            }
            Button(
                onClick = onApply,
                colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = VoidBlack),
                modifier = Modifier.weight(1f).height(48.dp).testTag("mastering_ai_apply")
            ) {
                Icon(Icons.Filled.Check, contentDescription = "Appliquer", modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Appliquer", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun fmt1(v: Double): String = String.format(Locale.FRANCE, "%.1f", v)
private fun fmt2(v: Double): String = String.format(Locale.FRANCE, "%.2f", v)
private fun sign1(v: Double): String = String.format(Locale.FRANCE, "%+.1f", v)
