package com.example.pulseforge.ui

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.pulseforge.ai.QuickActionsRegistry
import com.example.pulseforge.audio.AudioTelemetrySnapshot
import com.example.pulseforge.model.ChannelData
import com.example.pulseforge.model.ChannelKind
import com.example.pulseforge.model.DrumType
import com.example.pulseforge.model.NoteEvent
import com.example.pulseforge.model.PlaybackScope
import com.example.pulseforge.model.PulseForgeProject
import com.example.pulseforge.model.SynthParams
import com.example.pulseforge.providers.AiRoutingMode
import com.example.pulseforge.ui.export.ExportDialog
import com.example.pulseforge.ui.samples.OpenSampleLibrariesDialog
import com.example.pulseforge.ui.score.ScoreMidiBanner
import com.example.pulseforge.ui.score.ScoreScreen
import com.example.pulseforge.ui.score.ScoreTemplateCategory
import com.example.pulseforge.ui.score.ScoreTemplateLibrary
import com.example.pulseforge.ui.score.ScoreTemplatesDialog
import com.example.pulseforge.ui.synth.AddChannelDialog
import com.example.pulseforge.ui.synth.ChannelInstrumentSheetDialog
import com.example.pulseforge.ui.synth.SynthStudioScreen
import com.example.ui.theme.PulseForgeTheme
import com.example.ui.theme.StudioThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComposeUiAndAccessibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun exportDialog_rendersDaylightTheme_accessibleTargets_andSongScope() {
        val base = PulseForgeProject.createDefault()
        val project = base.copy(
            songArrangement = listOf(base.activePatternId, base.activePatternId),
            playbackScope = PlaybackScope.SONG
        )
        var dismissed = false

        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.DAYLIGHT_STUDIO) {
                ExportDialog(
                    project = project,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("export_close_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("export_folder_label").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("export_pick_folder_button").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("export_scope_song").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("export_scope_pattern").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("export_fmt_midi").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("export_fmt_musicxml").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("export_confirm_button").performScrollTo().assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag("export_close_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue("ExportDialog close button should invoke onDismiss", dismissed)
    }

    @Test
    fun scoreTemplatesDialog_filtersAppliesTemplate_andMeetsTouchTargets() {
        val bassTpl = ScoreTemplateLibrary.templates.first { it.category == ScoreTemplateCategory.BASS }
        var appliedNotes: List<NoteEvent> = emptyList()
        var appliedMerge: Boolean? = null
        var dismissed = false

        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.CYBER_AMBER) {
                ScoreTemplatesDialog(
                    channelId = "bass",
                    loopTicks = 384L,
                    onApplyTemplate = { notes, merge ->
                        appliedNotes = notes
                        appliedMerge = merge
                    },
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("score_templates_close_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("score_templates_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("score_tpl_cat_bass").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("score_tpl_merge_${bassTpl.id}").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("score_tpl_load_${bassTpl.id}").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()

        assertTrue("Applied template should yield notes", appliedNotes.isNotEmpty())
        assertEquals(false, appliedMerge)
        assertTrue("Applying template should dismiss dialog", dismissed)
    }

    @Test
    fun openSampleLibrariesDialog_switchesTabsAndValidatesTouchTargets() {
        var dismissed = false

        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.DAYLIGHT_STUDIO) {
                OpenSampleLibrariesDialog(
                    isDownloading = false,
                    statusMessage = "Prêt",
                    onDownloadUrl = { _, _ -> },
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("open_libs_close_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("open_libs_search_input").assertIsDisplayed().performTextInput("Versilian")
        composeRule.onNodeWithTag("open_lib_cat_orchestre").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_libs_list").performScrollToNode(hasTestTag("open_lib_btn_lib_versilian"))
        composeRule.onNodeWithTag("open_lib_btn_lib_versilian").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("open_lib_cat_all").performClick()
        composeRule.onNodeWithTag("open_libs_tab_direct_url").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("open_url_input").performScrollTo().assertIsDisplayed().performTextInput("https://example.org/kick.wav")
        composeRule.onNodeWithTag("open_url_download_button").performScrollTo().assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag("open_libs_close_button").performClick()
        composeRule.waitForIdle()
        assertTrue("OpenSampleLibrariesDialog close button should invoke onDismiss", dismissed)
    }

    @Test
    fun scoreScreen_togglesVelocityLaneAndModes_withAccessibleControls() {
        val project = PulseForgeProject.createDefault()
        val telemetry = AudioTelemetrySnapshot(sampleRateHz = 48000, currentTick = 48.0)

        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.DAYLIGHT_STUDIO) {
                ScoreScreen(
                    project = project,
                    telemetry = telemetry,
                    onSetChannelNotes = { _, _ -> },
                    onOpenExport = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("piano_roll_velocity_lane").assertIsDisplayed()
        composeRule.onNodeWithTag("score_velocity_toggle").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("piano_roll_velocity_lane").assertDoesNotExist()

        composeRule.onNodeWithTag("score_import_midi_button").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("score_templates_button").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("score_mode_staff").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("score_mode_piano_roll").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun floatingSmartMenu_showsAutoHealBannerModeChipAndMeetsTouchTargets() {
        val telemetry = AudioTelemetrySnapshot(
            underrunCount = 3,
            isBluetoothOutput = true,
            stableBufferMode = false
        )
        var routingMode = AiRoutingMode.CLOUD_FIRST
        var healed = false
        var dismissed = false

        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.CYBER_AMBER) {
                FloatingSmartMenuOverlay(
                    visible = true,
                    activeTabId = "rack",
                    activeTabLabel = "Rack",
                    bpm = 122f,
                    telemetry = telemetry,
                    activeTheme = StudioThemePreset.CYBER_AMBER,
                    hasPendingAiProposal = false,
                    compactWorkspace = false,
                    contextualActions = emptyList(),
                    aiQuickActions = QuickActionsRegistry.allActions.take(4),
                    onDismiss = { dismissed = true },
                    onSendAiPrompt = {},
                    onRunChainPreset = {},
                    onTriggerQuickAction = {},
                    onTogglePlayPause = {},
                    onAdjustBpm = {},
                    onSetBpmPreset = {},
                    onSelectStableMode = {},
                    onAutoHealAudio = { healed = true },
                    onToggleCompactWorkspace = {},
                    onSelectTheme = {},
                    onOpenDiagnostic = {},
                    onOpenExport = {},
                    onOpenMidi = {},
                    onOpenAiTab = {},
                    onOpenProvidersTab = {},
                    onOpenHelp = {},
                    routingMode = routingMode,
                    onSelectRoutingMode = { routingMode = it },
                    onPanicAudio = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("floating_ai_prompt_input").assertIsDisplayed()
        composeRule.onNodeWithTag("floating_ai_mode_chip").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(AiRoutingMode.LOCAL_FIRST, routingMode)

        composeRule.onNodeWithTag("smart_audio_auto_heal_banner").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertTrue("Auto-heal banner should invoke onAutoHealAudio", healed)

        composeRule.onNodeWithTag("smart_menu_close_button").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()
        assertTrue("Close button should invoke onDismiss", dismissed)
    }

    @Test
    fun quickAccessHub_displaysDynamicSamplesCount() {
        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.CYBER_AMBER) {
                QuickAccessHubDialog(
                    activeTheme = StudioThemePreset.CYBER_AMBER,
                    bpm = 124f,
                    samplesCount = 72,
                    onSelectTheme = {},
                    onSetBpmPreset = {},
                    onTriggerQuickAction = {},
                    onNavigateTab = {},
                    onOpenExport = {},
                    onOpenMidi = {},
                    onOpenDiagnostic = {},
                    onOpenHelp = {},
                    onPanicAudio = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hub_nav_samples").performScrollTo().assertHeightIsAtLeast(48.dp).assertTextContains("Samples (72)")
    }

    @Test
    fun scoreMidiBanner_appliesDetectedBpmAndMeetsTouchTarget() {
        var appliedBpm = 0f
        var bannerDismissed = false

        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.DAYLIGHT_STUDIO) {
                ScoreMidiBanner(
                    message = "16 notes MIDI importées · 128 BPM",
                    isError = false,
                    detectedBpm = 128f,
                    onApplyBpm = { appliedBpm = it },
                    onDismiss = { bannerDismissed = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("score_apply_midi_bpm_button").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()
        assertEquals(128f, appliedBpm, 0.01f)
        assertTrue("Applying BPM should dismiss banner", bannerDismissed)
    }

    @Test
    fun synthStudioScreen_switchesChannelsPresetsAndMeetsTouchTargets() {
        val synthCh = ChannelData(
            id = "lead",
            name = "Lead Forge",
            kind = ChannelKind.POLY_SYNTH,
            drumType = DrumType.KICK,
            colorHex = 0xFF00E5FFL,
            synthParams = SynthParams(presetName = "Lead Cyber")
        )
        val drumCh = PulseForgeProject.createDefault().channels.first()
        var selectedId = synthCh.id
        var appliedPreset = ""
        var auditionedMidi = -1
        var addClicked = false

        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.DAYLIGHT_STUDIO) {
                SynthStudioScreen(
                    channels = listOf(drumCh, synthCh),
                    selectedChannelId = selectedId,
                    onSelectChannel = { selectedId = it },
                    onAddChannelClick = { addClicked = true },
                    onDeleteChannel = {},
                    onUpdateSynth = { _, sp -> appliedPreset = sp.presetName },
                    onUpdateDrumType = { _, _ -> },
                    onUpdatePitch = { _, _ -> },
                    onUpdateDecay = { _, _ -> },
                    onUpdateVolume = { _, _ -> },
                    onUpdatePan = { _, _ -> },
                    onResetDrumTuning = {},
                    onBeginEdit = {},
                    onAuditionChannel = {},
                    onAuditionNote = { _, midi -> auditionedMidi = midi }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("synth_add_channel_button").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(addClicked)
        composeRule.onNodeWithTag("synth_preset_808_sub").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals("808 Sub", appliedPreset)
        composeRule.onNodeWithTag("synth_key_60").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(60, auditionedMidi)
    }

    @Test
    fun addChannelDialog_createsSynthChannelAndMeetsTouchTargets() {
        var createdName = ""
        var createdKind: ChannelKind? = null
        var dismissed = false

        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.CYBER_AMBER) {
                AddChannelDialog(
                    onCreate = { name, kind, _, _, _ ->
                        createdName = name
                        createdKind = kind
                    },
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_kind_synth").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("add_channel_confirm_button").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(ChannelKind.POLY_SYNTH, createdKind)
        assertTrue(createdName.isNotBlank())
        assertTrue(dismissed)
    }

    @Test
    fun channelInstrumentSheet_andAppBranding_matchDrumsForge() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals("Drums Forge", ctx.getString(R.string.app_name))
        assertEquals("Projet Drums Forge", ctx.getString(R.string.project_dialog_title))

        val ch = PulseForgeProject.createDefault().channels.first()
        var resetCalled = false
        var dismissed = false

        composeRule.setContent {
            PulseForgeTheme(themePreset = StudioThemePreset.CYBER_AMBER) {
                ChannelInstrumentSheetDialog(
                    channel = ch,
                    canDelete = true,
                    onRename = {},
                    onUpdateSynth = {},
                    onUpdateDrumType = {},
                    onUpdatePitch = {},
                    onUpdateDecay = {},
                    onUpdateVolume = {},
                    onUpdatePan = {},
                    onResetDrumTuning = { resetCalled = true },
                    onDelete = {},
                    onBeginEdit = {},
                    onAuditionChannel = {},
                    onAuditionNote = {},
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drum_reset_tuning_button").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(resetCalled)
        composeRule.onNodeWithTag("sheet_done_button").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(dismissed)
    }
}
