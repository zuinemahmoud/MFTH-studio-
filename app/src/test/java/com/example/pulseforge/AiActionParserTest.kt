package com.example.pulseforge

import com.example.pulseforge.ai.AiActionParser
import com.example.pulseforge.ai.LocalAlgorithmicGenerator
import com.example.pulseforge.commands.CommandManager
import com.example.pulseforge.model.MusicalKey
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.providers.OpenAiCompatibleClient
import com.example.pulseforge.providers.ProviderUrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionParserTest {

    private val parser = AiActionParser()

    @Test
    fun `parses prompt example JSON and applies as single undo step`() {
        val raw = """
            ```json
            {"resume":"Couplet à 92 BPM","actions":[
              {"op":"set_tempo","bpm":92},
              {"op":"create_pattern","id":"p2","bars":2},
              {"op":"add_notes","pattern":"p2","channel":"bass","notes":[[36,0,48,100],[39,96,24,90]]},
              {"op":"set_automation","target":"mix.bass.cutoff","points":[[0,300],[768,8000]]},
              {"op":"place_clip","pattern":"p2","track":1,"bar":9,"length":8},
            ]}
            ```
        """.trimIndent()

        val initial = PulseForgeProject.createDefault()
        val proposal = parser.parseProposal(raw, initial).getOrThrow()

        assertEquals("Couplet à 92 BPM", proposal.resume)
        assertEquals(5, proposal.commands.size)
        assertTrue(proposal.rejectedOps.isEmpty())

        val manager = CommandManager(initial)
        manager.execute(proposal.toCompositeCommand(), recordUndo = true)

        assertEquals(92f, manager.project.value.bpm, 0.01f)
        assertEquals("p2", manager.project.value.activePatternId)
        assertEquals(32, manager.project.value.activePattern.stepCount)
        assertEquals(2, manager.project.value.activePattern.channelNotes["bass"]?.size)
        assertEquals(1, manager.project.value.automations.size)
        assertEquals(1, manager.project.value.clips.size)

        // One single Undo reverts ALL 5 actions at once
        manager.undo()
        assertEquals(initial.bpm, manager.project.value.bpm, 0.01f)
        assertEquals(initial.activePatternId, manager.project.value.activePatternId)
        assertTrue(manager.project.value.automations.isEmpty())
        assertTrue(manager.project.value.clips.isEmpty())
    }

    @Test
    fun `rejects unknown ops and out of bounds tempo cleanly`() {
        val raw = """
            {"resume":"Test validation","actions":[
              {"op":"delete_everything"},
              {"op":"set_tempo","bpm":999},
              {"op":"set_swing","swing":0.25}
            ]}
        """.trimIndent()

        val proposal = parser.parseProposal(raw, PulseForgeProject.createDefault()).getOrThrow()
        assertEquals(1, proposal.commands.size)
        assertEquals(2, proposal.rejectedOps.size)
    }

    @Test
    fun `fails cleanly when no valid actions remain or JSON is broken`() {
        assertTrue(parser.parseProposal("pas du json du tout", PulseForgeProject.createDefault()).isFailure)
        assertTrue(
            parser.parseProposal("""{"resume":"Vide","actions":[{"op":"unknown"}]}""", PulseForgeProject.createDefault()).isFailure
        )
    }

    @Test
    fun `url validator enforces HTTPS except local LAN and loopback`() {
        assertTrue(ProviderUrlValidator.validateBaseUrl("https://api.groq.com/openai/v1").isSuccess)
        assertTrue(ProviderUrlValidator.validateBaseUrl("http://localhost:11434/v1").isSuccess)
        assertTrue(ProviderUrlValidator.validateBaseUrl("http://192.168.1.42:11434/v1").isSuccess)
        assertTrue(ProviderUrlValidator.validateBaseUrl("http://10.0.0.15:11434/v1").isSuccess)
        assertFalse(ProviderUrlValidator.validateBaseUrl("http://api.groq.com/openai/v1").isSuccess)
        assertFalse(ProviderUrlValidator.validateBaseUrl("ftp://example.com/v1").isSuccess)
    }

    @Test
    fun `model discovery parser handles OpenRouter free preference Cloudflare and Cohere`() {
        val openRouterJson = """
            {"data":[
              {"id":"openai/gpt-4o"},
              {"id":"meta-llama/llama-3.3-70b:free"},
              {"id":"openai/text-embedding-3-small"}
            ]}
        """.trimIndent()
        val orModels = OpenAiCompatibleClient.parseModelIds(openRouterJson, "openrouter")
        assertEquals(listOf("meta-llama/llama-3.3-70b:free"), orModels)

        val cfJson = """
            {"result":[
              {"name":"@cf/baai/bge-base-en","task":{"name":"Text Embeddings"}},
              {"name":"@cf/meta/llama-3.1-8b-instruct","task":{"name":"Text Generation"}}
            ]}
        """.trimIndent()
        val cfModels = OpenAiCompatibleClient.parseModelIds(cfJson, "cloudflare")
        assertEquals(listOf("@cf/meta/llama-3.1-8b-instruct"), cfModels)

        val cohereJson = """
            {"models":[
              {"name":"embed-v3","endpoints":["embed"]},
              {"name":"command-a","endpoints":["chat"]}
            ]}
        """.trimIndent()
        val coModels = OpenAiCompatibleClient.parseModelIds(cohereJson, "cohere")
        assertEquals(listOf("command-a"), coModels)
    }

    @Test
    fun `compact project context omits audio buffers and includes numeric metadata`() {
        val ctx = AiActionParser.buildCompactProjectContext(PulseForgeProject.createDefault())
        assertTrue(ctx.contains("\"bpm\":122.0"))
        assertTrue(ctx.contains("\"activePattern\":\"p1\""))
        assertTrue(ctx.contains("\"playbackScope\""))
        assertFalse(ctx.contains("pcm", ignoreCase = true))
    }

    @Test
    fun `set_steps on newly created multi-bar pattern preserves 32 step count`() {
        val raw = """
            {"resume":"Pattern 2 mesures","actions":[
              {"op":"create_pattern","id":"p_bridge","bars":2},
              {"op":"set_steps","pattern":"p_bridge","channel":"kick","steps":[0,4,8,12,16,20,24,28]}
            ]}
        """.trimIndent()
        val initial = PulseForgeProject.createDefault()
        val proposal = parser.parseProposal(raw, initial).getOrThrow()
        val manager = CommandManager(initial)
        manager.execute(proposal.toCompositeCommand(), recordUndo = true)

        val bridge = manager.project.value.patterns.first { it.id == "p_bridge" }
        assertEquals(32, bridge.stepCount)
        assertEquals(32, bridge.channelSteps["kick"]?.size)
        assertTrue(bridge.getStep("kick", 24).active)
    }

    @Test
    fun `compact context includes melodicTracks and LocalAlgorithmicGenerator adapts key and new styles`() {
        val base = PulseForgeProject.createDefault().copy(
            key = MusicalKey(rootMidi = 62, scale = "Dorien"),
            playbackScope = PlaybackScope.SONG,
            songArrangement = listOf("p1", "p1")
        )
        val pat = base.activePattern.copy(channelNotes = mapOf("melody" to listOf(NoteEvent(62, 0L, 48L, 100))))
        val proj = base.copy(patterns = listOf(pat))
        val ctx = AiActionParser.buildCompactProjectContext(proj)
        assertTrue(ctx.contains("\"songArrangement\""))
        assertTrue(ctx.contains("\"melodicTracks\""))
        assertTrue(ctx.contains("\"id\":\"melody\""))
        assertTrue(ctx.contains("\"noteCount\":1"))

        val ukGarage = LocalAlgorithmicGenerator.generateFromPrompt("Fais un beat UK Garage 2-step", proj)
        assertTrue(ukGarage.commands.isNotEmpty())
        assertTrue(ukGarage.resume.contains("UK Garage", ignoreCase = true))

        val phonk = LocalAlgorithmicGenerator.generateFromPrompt("Beat phonk drift sombre", proj)
        assertTrue(phonk.commands.isNotEmpty())
        assertTrue(phonk.resume.contains("Phonk", ignoreCase = true))

        val melody = LocalAlgorithmicGenerator.generateFromPrompt("Génère une mélodie", proj)
        assertTrue(melody.commands.isNotEmpty())
        assertTrue(melody.resume.contains("Dorien"))
    }
}
