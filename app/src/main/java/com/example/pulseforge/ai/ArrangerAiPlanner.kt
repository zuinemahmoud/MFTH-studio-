package com.example.pulseforge.ai

import com.example.pulseforge.commands.AddArrangerSectionCommand
import com.example.pulseforge.commands.ApplyArrangerArrangementCommand
import com.example.pulseforge.commands.ApplyTransitionCommand
import com.example.pulseforge.commands.CompositeCommand
import com.example.pulseforge.commands.DeleteArrangerSectionCommand
import com.example.pulseforge.commands.DoubleArrangerSectionCommand
import com.example.pulseforge.commands.DuplicateArrangerSectionCommand
import com.example.pulseforge.commands.InsertArrangerBarsCommand
import com.example.pulseforge.commands.MuteTrackInSectionCommand
import com.example.pulseforge.commands.PulseCommand
import com.example.pulseforge.commands.ResizeArrangerSectionCommand
import com.example.pulseforge.model.ArrangerGenerator
import com.example.pulseforge.model.ArrangerSection
import com.example.pulseforge.model.ArrangerTemplateKind
import com.example.pulseforge.model.ArrangerTransitionKind
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SectionKind
import com.example.pulseforge.model.TrackRole
import java.text.Normalizer
import java.util.UUID

data class ArrangerAiPlan(
    val prompt: String,
    val title: String,
    val details: List<String>,
    val commands: List<PulseCommand>
) {
    fun toCompositeCommand(): CompositeCommand =
        CompositeCommand(commands = commands, description = "IA Arrangeur : $title")
}

/**
 * Local, deterministic French command planner for the Arranger.
 * Works 100% offline with zero API keys or cloud requirements.
 * Every proposal is previewed first, then executed through CommandManager so Undo works everywhere.
 */
object ArrangerAiPlanner {

    val quickPrompts = listOf(
        "Ajoute un break de 8 mesures avant le dernier refrain",
        "Enlève la basse dans le couplet 2",
        "Double le refrain",
        "Duplique le dernier refrain",
        "Passe l'intro à 8 mesures",
        "Ajoute un fill avant le refrain",
        "Ajoute un fondu de sortie",
        "Modèle Deep House depuis la boucle"
    )

    fun plan(project: PulseForgeProject, rawPrompt: String): Result<ArrangerAiPlan> {
        val cleanPrompt = rawPrompt.trim()
        if (cleanPrompt.isBlank()) {
            return Result.failure(IllegalArgumentException("Écrivez une instruction (ex. « ajoute un break de 8 mesures avant le dernier refrain »)."))
        }
        val norm = normalize(cleanPrompt)
        val arr = project.resolvedArrangement()

        // 1. Structure templates / Loop-to-song
        if ("modele" in norm || "boucle" in norm || "morceau complet" in norm || "structure" in norm) {
            val tpl = when {
                "deep house" in norm || "house" in norm -> ArrangerTemplateKind.DEEP_HOUSE
                "garage" in norm || "ukg" in norm -> ArrangerTemplateKind.UK_GARAGE
                "lounge" in norm || "chill" in norm -> ArrangerTemplateKind.LOUNGE
                "vide" in norm || "efface" in norm -> ArrangerTemplateKind.EMPTY
                else -> ArrangerTemplateKind.POP
            }
            val useLoop = "boucle" in norm || "pattern" in norm || "depuis" in norm
            val preview = ArrangerGenerator.buildFromTemplate(
                project = project,
                template = tpl,
                sourcePatternId = if (useLoop) project.activePattern.id else null
            )
            return Result.success(
                ArrangerAiPlan(
                    prompt = cleanPrompt,
                    title = preview.title,
                    details = listOf(preview.summary, "Vos patterns et samples d'origine restent intacts."),
                    commands = listOf(ApplyArrangerArrangementCommand(preview))
                )
            )
        }

        // 2. Mute / Unmute track in a section (e.g. "enlève la basse dans le couplet 2")
        val isMute = listOf("enleve", "coupe", "mute", "retire", "supprime la", "sans ").any { it in norm }
        val isUnmute = listOf("remets", "remet", "reactive", "ajoute la", "unmute", "ramene").any { it in norm }
        val roleHit = detectTrackRole(norm)
        if ((isMute || isUnmute) && roleHit != null) {
            val targetSec = resolveTargetSection(arr.sections, norm)
                ?: return Result.failure(IllegalArgumentException("Je ne trouve pas la section cible dans votre arrangement."))
            val targetTracks = arr.tracks.filter { it.role == roleHit }
            if (targetTracks.isEmpty()) {
                return Result.failure(IllegalArgumentException("Aucune piste « ${roleHit.label} » trouvée dans l'arrangement."))
            }
            val mute = isMute && !isUnmute
            val cmds = targetTracks.map { MuteTrackInSectionCommand(it.id, targetSec.id, mute) }
            val verb = if (mute) "Couper" else "Réactiver"
            return Result.success(
                ArrangerAiPlan(
                    prompt = cleanPrompt,
                    title = "$verb ${roleHit.label} dans « ${targetSec.name} »",
                    details = listOf(
                        "${targetTracks.size} piste(s) ${roleHit.label} concernée(s) : ${targetTracks.joinToString { it.name }}.",
                        "Section visée : ${targetSec.name} (M${targetSec.startBar + 1}–${targetSec.endBar}).",
                        "Les blocs d'origine ne sont pas supprimés."
                    ),
                    commands = cmds
                )
            )
        }

        // 3. Transitions (fill / crash / riser / fade in / fade out)
        if (listOf("fill", "roulement", "crash", "montee", "riser", "fondu", "fade").any { it in norm }) {
            val kind = when {
                "fill" in norm || "roulement" in norm -> ArrangerTransitionKind.FILL
                "crash" in norm || "impact" in norm -> ArrangerTransitionKind.CRASH
                "fondu" in norm && ("intro" in norm || "entree" in norm || "debut" in norm) -> ArrangerTransitionKind.FADE_IN
                "fondu" in norm || "fade" in norm -> ArrangerTransitionKind.FADE_OUT
                else -> ArrangerTransitionKind.RISER
            }
            val allSuggestions = ArrangerGenerator.suggestTransitions(project)
            val targetSec = resolveTargetSection(arr.sections, norm)
            val picked = allSuggestions.firstOrNull { s ->
                s.kind == kind && (targetSec == null || s.sectionId == targetSec.id)
            } ?: allSuggestions.firstOrNull { it.kind == kind }
            ?: return Result.failure(IllegalArgumentException("Ajoutez d'abord des sections pour placer cette transition."))
            return Result.success(
                ArrangerAiPlan(
                    prompt = cleanPrompt,
                    title = picked.title,
                    details = listOf(picked.detail, "Transition ajoutée de façon non destructive et annulable."),
                    commands = listOf(ApplyTransitionCommand(picked))
                )
            )
        }

        // 4. Insert blank bars (e.g. "insère 8 mesures à la mesure 1" / "allonge de 8 mesures")
        if ("insere" in norm || "inserer" in norm || ("allonge" in norm && "intro" !in norm && resolveTargetSection(arr.sections, norm) == null)) {
            val bars = extractBarsCount(norm) ?: 8
            val atBar = when {
                "debut" in norm -> 0
                "fin" in norm -> arr.effectiveTotalBars()
                else -> {
                    val m = Regex("mesure\\s*(\\d+)").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (m != null) (m - 1).coerceAtLeast(0) else 0
                }
            }
            return Result.success(
                ArrangerAiPlan(
                    prompt = cleanPrompt,
                    title = "Insérer $bars mesures à M${atBar + 1}",
                    details = listOf("Décalage automatique de toutes les sections et blocs suivants vers la droite."),
                    commands = listOf(InsertArrangerBarsCommand(atBar, bars))
                )
            )
        }

        // 5. Add a section (e.g. "ajoute un break de 8 mesures avant le dernier refrain")
        if ("ajoute" in norm || "ajouter" in norm || "cree" in norm || "creer" in norm) {
            val targetClause = when {
                "avant" in norm -> norm.substringBefore("avant")
                "apres" in norm -> norm.substringBefore("apres")
                else -> norm
            }
            val secKind = detectSectionKind(targetClause) ?: detectSectionKind(norm) ?: SectionKind.BREAK
            val bars = extractBarsCount(targetClause) ?: extractBarsCount(norm) ?: 8
            val anchor = resolveAnchorSection(arr.sections, norm)
            val beforeAnchor = "avant" in norm
            val startBar = when {
                anchor != null && beforeAnchor -> anchor.startBar
                anchor != null -> anchor.endBar
                "debut" in norm -> 0
                else -> arr.sections.maxOfOrNull { it.endBar } ?: 0
            }
            val newSec = ArrangerSection(
                id = "sec_ai_${UUID.randomUUID().toString().take(6)}",
                name = secKind.label,
                kind = secKind,
                startBar = startBar,
                lengthBars = bars,
                colorHex = secKind.colorHex
            )
            val cmds = if (startBar < arr.effectiveTotalBars()) {
                listOf(InsertArrangerBarsCommand(startBar, bars), AddArrangerSectionCommand(newSec))
            } else {
                listOf(AddArrangerSectionCommand(newSec))
            }
            val placement = if (anchor != null) {
                if (beforeAnchor) "avant « ${anchor.name} » (M${startBar + 1})" else "après « ${anchor.name} » (M${startBar + 1})"
            } else "à M${startBar + 1}"
            return Result.success(
                ArrangerAiPlan(
                    prompt = cleanPrompt,
                    title = "Ajouter ${secKind.label} de $bars mesures",
                    details = listOf(
                        "Placement : $placement.",
                        if (startBar < arr.effectiveTotalBars()) "La suite du morceau est décalée de $bars mesures." else "Ajouté en fin de morceau."
                    ),
                    commands = cmds
                )
            )
        }

        // 6. Duplicate section
        if ("duplique" in norm || "repete" in norm || "copie" in norm) {
            val target = resolveTargetSection(arr.sections, norm)
                ?: return Result.failure(IllegalArgumentException("Précisez quelle section dupliquer (ex. « duplique le refrain »)."))
            return Result.success(
                ArrangerAiPlan(
                    prompt = cleanPrompt,
                    title = "Dupliquer « ${target.name} »",
                    details = listOf("Copie la section (${target.lengthBars}m) et tous ses blocs, puis décale la suite."),
                    commands = listOf(DuplicateArrangerSectionCommand(target.id))
                )
            )
        }

        // 7. Double section
        if ("double" in norm || "doubler" in norm || "x2" in norm) {
            val target = resolveTargetSection(arr.sections, norm)
                ?: return Result.failure(IllegalArgumentException("Précisez quelle section doubler (ex. « double le refrain »)."))
            return Result.success(
                ArrangerAiPlan(
                    prompt = cleanPrompt,
                    title = "Doubler « ${target.name} » (${target.lengthBars}m → ${target.lengthBars * 2}m)",
                    details = listOf("La section est doublée et la suite du morceau est décalée."),
                    commands = listOf(DoubleArrangerSectionCommand(target.id))
                )
            )
        }

        // 8. Resize section (e.g. "passe l'intro à 8 mesures")
        if ("passe" in norm || "etends" in norm || "allonge" in norm || "raccourcis" in norm) {
            val target = resolveTargetSection(arr.sections, norm)
                ?: return Result.failure(IllegalArgumentException("Précisez quelle section redimensionner (ex. « passe l'intro à 8 mesures »)."))
            val bars = extractBarsCount(norm) ?: 8
            return Result.success(
                ArrangerAiPlan(
                    prompt = cleanPrompt,
                    title = "Passer « ${target.name} » à $bars mesures",
                    details = listOf("Durée actuelle : ${target.lengthBars}m → ${bars}m. Les sections suivantes se décalent."),
                    commands = listOf(ResizeArrangerSectionCommand(target.id, bars))
                )
            )
        }

        // 9. Delete section
        if ("supprime" in norm || "efface" in norm) {
            val target = resolveTargetSection(arr.sections, norm)
                ?: return Result.failure(IllegalArgumentException("Précisez quelle section supprimer (ex. « supprime le break »)."))
            return Result.success(
                ArrangerAiPlan(
                    prompt = cleanPrompt,
                    title = "Supprimer « ${target.name} »",
                    details = listOf("Retire la section M${target.startBar + 1}–${target.endBar}. Vos blocs restent conservés."),
                    commands = listOf(DeleteArrangerSectionCommand(target.id, removeContainedClips = false))
                )
            )
        }

        return Result.failure(
            IllegalArgumentException("Instruction non reconnue. Essayez : « ajoute un break de 8 mesures avant le dernier refrain », « enlève la basse dans le couplet 2 » ou « double le refrain ».")
        )
    }

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").trim()
    }

    private fun extractBarsCount(norm: String): Int? {
        Regex("(\\d+)\\s*(?:mesure|mesures|bar|bars|m)\\b").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            return it.coerceIn(1, 64)
        }
        return Regex("\\b(2|4|8|12|16|24|32)\\b").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun detectSectionKind(norm: String): SectionKind? = when {
        "intro" in norm -> SectionKind.INTRO
        "couplet" in norm || "verse" in norm -> SectionKind.VERSE
        "montee" in norm || "build" in norm -> SectionKind.BUILD
        "refrain" in norm || "drop" in norm || "chorus" in norm -> SectionKind.CHORUS
        "break" in norm || "pause" in norm -> SectionKind.BREAK
        "pont" in norm || "bridge" in norm -> SectionKind.BRIDGE
        "outro" in norm || "fin" in norm -> SectionKind.OUTRO
        else -> null
    }

    private fun detectTrackRole(norm: String): TrackRole? = when {
        "basse" in norm || "bass" in norm || "sub" in norm -> TrackRole.BASS
        "batterie" in norm || "drum" in norm || "kick" in norm || "rythme" in norm -> TrackRole.DRUM
        "synthe" in norm || "synth" in norm || "melodie" in norm || "pad" in norm || "accord" in norm -> TrackRole.SYNTH
        "voix" in norm || "vocal" in norm || "vox" in norm -> TrackRole.VOCAL
        "fx" in norm || "effet" in norm -> TrackRole.FX
        "audio" in norm || "sample" in norm -> TrackRole.AUDIO
        else -> null
    }

    private fun resolveTargetSection(sections: List<ArrangerSection>, norm: String): ArrangerSection? {
        if (sections.isEmpty()) return null
        val kind = detectSectionKind(norm)
        val candidates = if (kind != null) sections.filter { it.kind == kind } else sections
        if (candidates.isEmpty()) return null

        if ("dernier" in norm || "derniere" in norm || "final" in norm) {
            return candidates.last()
        }
        if ("premier" in norm || "premiere" in norm) {
            return candidates.first()
        }
        val explicitIdx = Regex("(?:couplet|refrain|drop|verse|break|pont|montee|section)\\s*(\\d+)")
            .find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (explicitIdx != null) {
            candidates.getOrNull(explicitIdx - 1)?.let { return it }
        }
        return candidates.first()
    }

    private fun resolveAnchorSection(sections: List<ArrangerSection>, norm: String): ArrangerSection? {
        val marker = when {
            "avant" in norm -> norm.substringAfter("avant")
            "apres" in norm -> norm.substringAfter("apres")
            else -> return null
        }
        return resolveTargetSection(sections, marker)
    }
}
