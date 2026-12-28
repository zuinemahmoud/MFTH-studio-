package com.example.pulseforge.ui

data class WikiArticle(
    val id: String,
    val title: String,
    val tabId: String,
    val tabLabel: String,
    val keywords: List<String>,
    val summary: String,
    val steps: List<String>
)

object InteractiveWikiCatalog {
    val articles: List<WikiArticle> = listOf(
        WikiArticle(
            id = "rack",
            title = "Rack & Séquenceur pas-à-pas",
            tabId = "rack",
            tabLabel = "Rack",
            keywords = listOf("rack", "pas", "step", "kick", "groove", "vélocité", "probabilité", "swing", "canvas"),
            summary = "Programmez jusqu'à 32 pas par canal avec grille Canvas fluide à 60 FPS.",
            steps = listOf(
                "Appui court sur un pas pour l'activer ou le couper.",
                "Appui long sur un pas pour régler sa vélocité (0-127) et sa probabilité (0-100 %).",
                "Utilisez « Actions » ou le Menu Intelligent IA pour humaniser ou ajouter un fill."
            )
        ),
        WikiArticle(
            id = "mixer",
            title = "Mixeur, Bus FX & Sidechain",
            tabId = "mixer",
            tabLabel = "Mixeur",
            keywords = listOf("mixeur", "mixer", "volume", "eq", "compresseur", "reverb", "delay", "sidechain", "preset"),
            summary = "Console de mixage complète avec EQ 3 bandes, compresseur, sidechain et 6 presets en 1 toucher.",
            steps = listOf(
                "Ajustez le gain, le panoramique et l'EQ par piste.",
                "Activez le ducking sidechain depuis le Kick pour faire respirer la basse.",
                "Testez les 6 presets rapides (Punchy, Club & Sub, Stéréo Large…) annulables via Undo."
            )
        ),
        WikiArticle(
            id = "samples",
            title = "Samples, Micro & Découpeur",
            tabId = "samples",
            tabLabel = "Samples",
            keywords = listOf("sample", "micro", "enregistrer", "slice", "tranches", "bpm", "kit"),
            summary = "Importez des fichiers audio, enregistrez au micro ou découpez des boucles en tranches envoyées au Rack.",
            steps = listOf(
                "Importez un son via le sélecteur Android sans permission invasive.",
                "Découpez automatiquement en tranches et touchez « Envoyer au Rack »."
            )
        ),
        WikiArticle(
            id = "auto",
            title = "Automations & Courbes Live",
            tabId = "auto",
            tabLabel = "Auto",
            keywords = listOf("automation", "filtre", "courbe", "lfo", "riser", "drop", "record"),
            summary = "Automatisez le filtre Master, le swing ou les volumes avec 5 courbes génératives.",
            steps = listOf(
                "Armez l'enregistrement d'automation pour capturer vos mouvements en direct.",
                "Appliquez une courbe prête à l'emploi (Build + Drop, Pulse 1/4, Balayage lent)."
            )
        ),
        WikiArticle(
            id = "live",
            title = "Scènes Live, Stutter & MIDI",
            tabId = "live",
            tabLabel = "Live",
            keywords = listOf("live", "stutter", "tape", "xy", "midi", "panic", "scène"),
            summary = "Performer en direct avec pads de scènes, Stutter rythmique, Tape-Stop et contrôleurs MIDI USB/BT.",
            steps = listOf(
                "Maintenez le pad XY pour balayer le filtre ou déclencher le Stutter.",
                "Connectez un clavier ou pad MIDI depuis le bouton MIDI."
            )
        ),
        WikiArticle(
            id = "score",
            title = "Partition & Piano Roll",
            tabId = "score",
            tabLabel = "Partition",
            keywords = listOf("partition", "piano", "roll", "note", "mélodie", "accord", "gamme", "hijaz", "strum"),
            summary = "Basculez entre Piano Roll tactile et vue Portée pour écrire mélodies, basses et accords.",
            steps = listOf(
                "Utilisez les Actions rapides pour transposer, quantifier ou appliquer un effet Strum.",
                "Exportez vos notes au format MIDI standard."
            )
        ),
        WikiArticle(
            id = "mastering",
            title = "Mastering BS.1770, A/B & Export",
            tabId = "mastering",
            tabLabel = "Mastering",
            keywords = listOf("mastering", "lufs", "peak", "limiter", "wav", "flac", "aac", "référence"),
            summary = "Analysez votre morceau en LUFS/True Peak, comparez A/B avec référence et exportez en WAV/FLAC/M4A.",
            steps = listOf(
                "Lancez l'analyse du Master projet ou d'un fichier importé.",
                "Comparez A/B en volume égalisé et exportez en WAV 16/24 bits ou M4A."
            )
        ),
        WikiArticle(
            id = "ai_modes",
            title = "Assistant IA : Mode A (API) & Mode B (Local)",
            tabId = "ai",
            tabLabel = "IA",
            keywords = listOf("ia", "ai", "local", "ollama", "api", "clé", "streaming", "recette", "chaîne"),
            summary = "Double moteur IA unifié : API personnalisée (Mode A) ou petit modèle local sur téléphone (Mode B).",
            steps = listOf(
                "Mode A : ajoutez une URL compatible OpenAI et votre clé chiffrée Android Keystore.",
                "Mode B : dans Fournisseurs, touchez « Détecter » pour scanner les ports locaux (11434, 8080, 1234…).",
                "Réglez l'ordre « Local → API » ou « API → Local » avec bascule automatique."
            )
        ),
        WikiArticle(
            id = "audio_diag",
            title = "Audio Stable, Bluetooth & Profil Portable",
            tabId = "rack",
            tabLabel = "Rack",
            keywords = listOf("bluetooth", "son", "latence", "décrochage", "batterie", "profil", "journal", "à propos"),
            summary = "Auto-détection Bluetooth/casque, AudioFocus propre, mode économie batterie et profil JSON portable.",
            steps = listOf(
                "En Bluetooth, laissez le mode « Stable » activé pour zéro coupure.",
                "Depuis le Menu Intelligent (bouton IA flottant) ou « À propos MFTH », exportez votre profil portable ou consultez le journal."
            )
        ),
        WikiArticle(
            id = "presets_library",
            title = "Bibliothèque de Presets, Favoris & Sauvegarde JSON",
            tabId = "mixer",
            tabLabel = "Mixeur",
            keywords = listOf("preset", "favori", "dupliquer", "exporter", "importer", "json", "bibliothèque", "doublon", "amapiano", "dub", "dnb", "funk"),
            summary = "10 presets intégrés + vos réglages favoris : dupliquez, modifiez, filtrez sans accents et exportez un preset ou toute la bibliothèque en JSON sans doublons.",
            steps = listOf(
                "Ouvrez « Presets » depuis le Menu Intelligent IA ou le bouton ⚡ Accès rapide.",
                "Touchez « Capturer » pour sauvegarder votre tempo, swing, FX Master et gains actuels.",
                "Épinglez vos favoris (★), dupliquez, exportez un preset individuel ou toute la bibliothèque en JSON."
            )
        ),
        WikiArticle(
            id = "shortcuts_quick_actions",
            title = "Actions rapides ordonnées, Suggestions IA & Raccourcis Android",
            tabId = "ai",
            tabLabel = "IA",
            keywords = listOf("raccourci", "action", "ordre", "suggestion", "haptique", "annuler", "mode a", "mode b", "dub", "funk", "dnb", "hats", "swing"),
            summary = "Réordonnez vos actions rapides (↑/↓) conservées dans votre profil portable, testez Hats OFF / Swing + / IA Dub / Funk / DnB et profitez des suggestions IA contextualisées.",
            steps = listOf(
                "Appui long sur l'icône PulseForge sur votre écran d'accueil Android pour ouvrir Rack, Mixeur, IA ou Diagnostic.",
                "Touchez l'icône réglages de la barre Quick Actions pour épingler, réorganiser (↑ / ↓) ou rétablir l'ordre par défaut.",
                "Les suggestions contextuelles s'adaptent au CPU, Bluetooth, vélocités plates, onglet actif et Mode A / B / hors-ligne."
            )
        )
    )

    private fun normalize(raw: String): String {
        val decomposed = java.text.Normalizer.normalize(raw.trim(), java.text.Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase()
    }

    fun search(query: String): List<WikiArticle> {
        val q = normalize(query)
        if (q.isEmpty()) return articles
        val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        return articles.filter { art ->
            val hay = buildString {
                append(normalize(art.title)).append(' ')
                append(normalize(art.summary)).append(' ')
                append(normalize(art.keywords.joinToString(" "))).append(' ')
                append(normalize(art.steps.joinToString(" ")))
            }
            tokens.any { hay.contains(it) }
        }.ifEmpty { articles }
    }

    fun buildOfflineAnswer(question: String): String {
        val match = search(question).firstOrNull() ?: articles.first()
        return "${match.title} — ${match.summary} ${match.steps.firstOrNull().orEmpty()}"
    }
}
