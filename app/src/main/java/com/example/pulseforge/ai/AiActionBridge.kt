package com.example.pulseforge.ai

import com.example.pulseforge.commands.PulseCommand

/**
 * Architectural contract reserved for Phase 3 (AI JSON action execution).
 * No AI network calls or mock responses exist in Phase 1.
 */
interface AiActionBridge {
    fun parseActionsToCommands(rawJson: String): Result<List<PulseCommand>>
}
