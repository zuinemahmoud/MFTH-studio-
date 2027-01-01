package com.example.pulseforge.ui

enum class WikiCategory(val label: String) {
    ALL("Tous"),
    AUDIO_BT("Audio & BT"),
    MIDI_LIVE("MIDI & Live"),
    AI_LOCAL("IA & Local"),
    MIX_PRESETS("Mix & UI")
}

data class WikiArticle(
    val id: String,
    val title: String,
    val tabId: String,
    val tabLabel: String,
    val keywords: List<String>,
    val summary: String,
    val steps: List<String>,
    val category: WikiCategory = WikiCategory.MIX_PRESETS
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
            id = "synth",
            title = "Synthé, Batterie & Éditeur d'instruments",
            tabId = "synth",
            tabLabel = "Synthé",
            keywords = listOf("synthé", "synth", "adsr", "filtre", "oscillateur", "pitch", "decay", "batterie", "canal", "preset", "clavier"),
            summary = "Façonnez chaque canal batterie (type, accordage ±12 dt, decay) ou synthé polyphonique (3 oscillateurs, filtre SVF, courbe ADSR) et créez/supprimez vos canaux.",
            steps = listOf(
                "Sélectionnez un canal dans la barre du haut ou touchez « + Canal » pour ajouter une batterie ou un synthé poly.",
                "Glissez les curseurs ADSR et Filtre pour observer la courbe en temps réel, puis testez via le pad ou le mini-clavier.",
                "Depuis le Rack, touchez l'icône réglage d'un canal pour ouvrir son éditeur rapide sans quitter le séquenceur."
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
            title = "Samples, Micro, Découpeur & Bibliothèques Open",
            tabId = "samples",
            tabLabel = "Samples",
            keywords = listOf("sample", "micro", "enregistrer", "slice", "tranches", "bpm", "kit", "open", "cc0", "télécharger"),
            summary = "Importez des fichiers audio, enregistrez au micro, explorez 12 bibliothèques open/CC0 par catégorie ou téléchargez une URL HTTPS directe.",
            steps = listOf(
                "Filtrez les bibliothèques open (Drums, One-shots, Orchestre, FX, Lo-Fi/Bass) ou téléchargez via URL HTTPS directe (≤ 15 Mo).",
                "Découpez automatiquement en tranches, touchez « Envoyer au Rack » ou passez en Partition pour composer."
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
            title = "Scènes Live, Stutter & Transitions",
            tabId = "live",
            tabLabel = "Live",
            keywords = listOf("live", "stutter", "tape", "xy", "latch", "verrou", "scène", "transition", "quantify"),
            summary = "Performer en direct avec scènes quantifiées (1 mes, 1/2, 1/4), barre de phase, Stutter 1/4 à 1/32, Tape-Stop et Pad XY avec verrou.",
            steps = listOf(
                "En lecture, toucher une scène la met en file d'attente jusqu'au prochain repère rythmique.",
                "Activez le cadenas du Pad XY pour maintenir le filtre après avoir levé le doigt, ou touchez Reset."
            ),
            category = WikiCategory.MIDI_LIVE
        ),
        WikiArticle(
            id = "midi_learn",
            title = "MIDI Learn & Mapping CC persistant",
            tabId = "live",
            tabLabel = "Live",
            keywords = listOf("midi", "learn", "cc", "usb", "bluetooth", "clavier", "potentiomètre", "mapping", "persistant"),
            summary = "Associez n'importe quel potentiomètre ou bouton CC de votre contrôleur MIDI USB/BT à Volume, Swing, Filtre XY, Stutter, Tape-Stop ou Lecture.",
            steps = listOf(
                "Ouvrez « MIDI » dans Mode Live ou le Menu Intelligent et connectez votre périphérique.",
                "Touchez « Learn » sur la cible souhaitée, puis bougez le potentiomètre CC : le mapping est sauvegardé automatiquement."
            ),
            category = WikiCategory.MIDI_LIVE
        ),
        WikiArticle(
            id = "score",
            title = "Partition, Piano Roll & Import MIDI",
            tabId = "score",
            tabLabel = "Partition",
            keywords = listOf("partition", "piano", "roll", "note", "mélodie", "accord", "gamme", "hijaz", "strum", "midi", "synthé"),
            summary = "Basculez entre Piano Roll tactile (redimensionnement & vélocité) et vue Portée, importez un fichier .mid avec tempo détecté et écoutez le synthé polyphonique en direct.",
            steps = listOf(
                "Choisissez votre piste (mélodie, basse ou synthé) et chargez l'un des 20 modèles musicaux prêts à l'emploi.",
                "Lors d'un import MIDI (.mid), touchez « Appliquer BPM » dans le bandeau pour caler le projet instantanément."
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
            summary = "Double moteur IA unifié : API personnalisée (Mode A) ou petit modèle local sur téléphone/LAN (Mode B).",
            steps = listOf(
                "Mode A : ajoutez une URL compatible OpenAI et votre clé chiffrée Android Keystore.",
                "Mode B : dans Fournisseurs, touchez « Détecter » pour scanner les ports locaux (11434, 8080, 1234…).",
                "Réglez l'ordre « Local → API » ou « API → Local » avec bascule automatique par latence."
            ),
            category = WikiCategory.AI_LOCAL
        ),
        WikiArticle(
            id = "local_lan_llm",
            title = "IA Locale / LAN, Santé & Bascule rapide",
            tabId = "providers",
            tabLabel = "Fournisseurs",
            keywords = listOf("lan", "ip", "192.168", "10.0.2.2", "santé", "health", "latence", "failover", "bascule", "modèle", "recherche", "ollama"),
            summary = "Scannez un serveur LLM sur votre réseau local privé, vérifiez sa latence et changez de modèle en 1 tap depuis l'onglet IA.",
            steps = listOf(
                "Saisissez votre IP privée (ex: 192.168.1.25) ou choisissez « PC Émulateur (10.0.2.2) » puis « Détecter ».",
                "Utilisez l'icône Santé sur chaque fournisseur pour mesurer la latence et rafraîchir le cache des modèles.",
                "Dans l'onglet IA, touchez la pastille « ⇄ Modèle » pour rechercher et activer un modèle instantanément."
            ),
            category = WikiCategory.AI_LOCAL
        ),
        WikiArticle(
            id = "audio_diag",
            title = "Audio Stable, Bluetooth & Garde-fous Latence",
            tabId = "live",
            tabLabel = "Live",
            keywords = listOf("bluetooth", "son", "latence", "décrochage", "coupure", "buffer", "stable", "batterie", "profil", "journal", "à propos"),
            summary = "Auto-détection Bluetooth/casque, bandeau d'alerte latence dans Mode Live, AudioFocus propre et profil JSON portable.",
            steps = listOf(
                "En Bluetooth ou dès qu'une coupure apparaît, touchez « Activer Stable » dans le bandeau audio du Mode Live.",
                "Depuis le Menu Intelligent (bouton IA flottant) ou « À propos », exportez votre profil portable ou consultez le journal."
            ),
            category = WikiCategory.AUDIO_BT
        ),
        WikiArticle(
            id = "themes_accessibility",
            title = "11 Thèmes, Clair Studio, TalkBack & Ergonomie",
            tabId = "rack",
            tabLabel = "Rack",
            keywords = listOf("thème", "contraste", "clair", "daylight", "talkback", "accessibilité", "portrait", "paysage", "compact", "wcag"),
            summary = "Contraste audité sur les 11 palettes (y compris Clair Studio plein jour), cibles tactiles 48 dp, annonces TalkBack et vues adaptatives portrait/paysage.",
            steps = listOf(
                "Basculez entre les 11 thèmes depuis le Menu Intelligent IA ou le bouton ⚡ Accès rapide.",
                "Sur petit écran portrait, Live et IA découpent leurs panneaux en onglets clairs sans texte coupé."
            ),
            category = WikiCategory.MIX_PRESETS
        ),
        WikiArticle(
            id = "presets_library",
            title = "Bibliothèque de Presets, Favoris & Sauvegarde JSON",
            tabId = "mixer",
            tabLabel = "Mixeur",
            keywords = listOf("preset", "favori", "dupliquer", "exporter", "importer", "json", "bibliothèque", "doublon", "uk garage", "phonk", "neo-soul", "amapiano", "dub", "dnb"),
            summary = "22 presets intégrés (UK Garage, Phonk, Neo-Soul, Salsa, Psytrance, Raï, Dub…) + vos réglages favoris : dupliquez, modifiez et exportez en JSON sans doublons.",
            steps = listOf(
                "Ouvrez « Presets » depuis le Menu Intelligent IA ou le bouton ⚡ Accès rapide.",
                "Touchez « Capturer » pour sauvegarder votre tempo, swing, FX Master et gains actuels.",
                "Épinglez vos favoris (★), dupliquez, exportez un preset individuel ou toute la bibliothèque en JSON."
            ),
            category = WikiCategory.MIX_PRESETS
        ),
        WikiArticle(
            id = "shortcuts_quick_actions",
            title = "Actions rapides ordonnées, Suggestions IA & Raccourcis Android",
            tabId = "ai",
            tabLabel = "IA",
            keywords = listOf("raccourci", "action", "ordre", "suggestion", "haptique", "annuler", "mode a", "mode b", "dub", "funk", "dnb", "hats", "swing"),
            summary = "Réordonnez vos actions rapides (↑/↓) conservées dans votre profil portable, testez Hats OFF / Swing + / IA Dub / Funk / DnB et profitez des suggestions IA contextualisées.",
            steps = listOf(
                "Appui long sur l'icône Drums Forge sur votre écran d'accueil Android pour ouvrir Rack, Mixeur, IA ou Diagnostic.",
                "Touchez l'icône réglages de la barre Quick Actions pour épingler, réorganiser (↑ / ↓) ou rétablir l'ordre par défaut.",
                "Les suggestions contextuelles s'adaptent au CPU, Bluetooth, vélocités plates, onglet actif et Mode A / B / hors-ligne."
            ),
            category = WikiCategory.AI_LOCAL
        )
    )

    private fun normalize(raw: String): String {
        val decomposed = java.text.Normalizer.normalize(raw.trim(), java.text.Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase()
    }

    fun search(query: String, category: WikiCategory = WikiCategory.ALL): List<WikiArticle> {
        val base = if (category == WikiCategory.ALL) articles else articles.filter { it.category == category }
        val q = normalize(query)
        if (q.isEmpty()) return base
        val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        return base.filter { art ->
            val hay = buildString {
                append(normalize(art.title)).append(' ')
                append(normalize(art.summary)).append(' ')
                append(normalize(art.keywords.joinToString(" "))).append(' ')
                append(normalize(art.steps.joinToString(" ")))
            }
            tokens.any { hay.contains(it) }
        }.ifEmpty { if (category == WikiCategory.ALL) articles else emptyList() }
    }

    fun buildOfflineAnswer(question: String): String {
        val match = search(question).firstOrNull() ?: articles.first()
        return "${match.title} — ${match.summary} ${match.steps.firstOrNull().orEmpty()}"
    }
}
