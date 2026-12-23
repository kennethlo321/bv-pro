package dev.frost819.newbv.app.ui.screen.settings.content

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.frost819.newbv.app.entity.player.shortcut.PlayerCustomShortcutsStore
import dev.frost819.newbv.app.ui.component.settings.OptionDialog
import dev.frost819.newbv.app.ui.component.settings.SettingListItem
import dev.frost819.newbv.app.ui.component.settings.SettingSwitchListItem
import dev.frost819.newbv.app.ui.component.settings.VideoCodecOption
import dev.frost819.newbv.app.ui.component.settings.displayName
import dev.frost819.newbv.app.ui.screen.settings.SettingsMenuNavItem
import dev.frost819.newbv.data.datastore.ActionAfterPlay
import dev.frost819.newbv.data.datastore.Audio
import dev.frost819.newbv.data.datastore.PlaySpeed
import dev.frost819.newbv.data.datastore.Prefs
import dev.frost819.newbv.data.datastore.Resolution

/**
 * 音视频设置页。
 *
 * 画质/编码/音轨/倍速/播放结束动作/快捷键/软解。
 */
@Composable
fun AudioVideoSetting(modifier: Modifier = Modifier) {
    val scrollState = rememberScrollState()

    var showResolutionDialog by remember { mutableStateOf(false) }
    var showAudioCodecDialog by remember { mutableStateOf(false) }
    var showVideoCodecDialog by remember { mutableStateOf(false) }
    var showPlaySpeedDialog by remember { mutableStateOf(false) }
    var showActionAfterPlayDialog by remember { mutableStateOf(false) }
    var showPlayerCustomShortcutsDialog by remember { mutableStateOf(false) }

    var selectedResolution by remember { mutableStateOf(Prefs.defaultQuality) }
    var selectedVideoCodec by remember { mutableStateOf(VideoCodecOption.of(Prefs.defaultVideoCodec)) }
    var selectedAudioCodec by remember { mutableStateOf(Prefs.defaultAudio) }
    var selectedPlaySpeed by remember { mutableStateOf(Prefs.defaultPlaySpeed) }
    var selectedActionAfterPlay by remember { mutableStateOf(Prefs.actionAfterPlay) }
    var playerCustomShortcuts by remember { mutableStateOf(PlayerCustomShortcutsStore.get()) }

    var enableSoftwareVideoDecoder by remember { mutableStateOf(Prefs.enableSoftwareVideoDecoder) }
    var showPlayerDebugInfo by remember { mutableStateOf(Prefs.showPlayerDebugInfo) }
    var autoSelectCdn by remember { mutableStateOf(Prefs.autoSelectCdn) }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SettingListItem(
            title = str(R.string.audio_video_setting_1),
            supportText = str(R.string.audio_video_setting_2, selectedResolution.displayName),
            onClick = { showResolutionDialog = true },
        )
        SettingListItem(
            title = str(R.string.audio_video_setting_3),
            supportText = str(R.string.audio_video_setting_4, selectedVideoCodec.displayName),
            onClick = { showVideoCodecDialog = true },
        )
        SettingListItem(
            title = str(R.string.audio_video_setting_5),
            supportText = str(R.string.audio_video_setting_6, selectedAudioCodec.displayName),
            onClick = { showAudioCodecDialog = true },
        )
        SettingListItem(
            title = str(R.string.audio_video_setting_7),
            supportText = str(R.string.audio_video_setting_8, selectedPlaySpeed.displayName),
            onClick = { showPlaySpeedDialog = true },
        )
        SettingListItem(
            title = str(R.string.audio_video_setting_9),
            supportText = str(R.string.audio_video_setting_10, selectedActionAfterPlay.displayName),
            onClick = { showActionAfterPlayDialog = true },
        )
        SettingListItem(
            title = str(R.string.audio_video_setting_11),
            supportText = str(R.string.audio_video_setting_12, playerCustomShortcuts.size),
            onClick = { showPlayerCustomShortcutsDialog = true },
        )
        SettingSwitchListItem(
            title = str(R.string.audio_video_setting_13),
            supportText = str(R.string.audio_video_setting_14),
            checked = enableSoftwareVideoDecoder,
            onCheckedChange = {
                enableSoftwareVideoDecoder = it
                Prefs.enableSoftwareVideoDecoder = it
            },
        )
        SettingSwitchListItem(
            title = str(R.string.audio_video_setting_15),
            supportText = str(R.string.audio_video_setting_16),
            checked = showPlayerDebugInfo,
            onCheckedChange = {
                showPlayerDebugInfo = it
                Prefs.showPlayerDebugInfo = it
            },
        )
        SettingSwitchListItem(
            title = str(R.string.audio_video_setting_17),
            supportText = str(R.string.audio_video_setting_18),
            checked = autoSelectCdn,
            onCheckedChange = {
                autoSelectCdn = it
                Prefs.autoSelectCdn = it
            },
        )
    }

    if (showResolutionDialog) {
        OptionDialog(
            options = Resolution.entries.toTypedArray(),
            selectedOption = selectedResolution,
            onDismiss = { showResolutionDialog = false },
            onSelect = {
                Prefs.defaultQuality = it
                selectedResolution = it
            },
            getDisplayName = { it.displayName },
        )
    }

    if (showVideoCodecDialog) {
        OptionDialog(
            options = VideoCodecOption.entries.toTypedArray(),
            selectedOption = selectedVideoCodec,
            onDismiss = { showVideoCodecDialog = false },
            onSelect = {
                Prefs.defaultVideoCodec = it.codec
                selectedVideoCodec = it
            },
            getDisplayName = { it.displayName },
        )
    }

    if (showAudioCodecDialog) {
        OptionDialog(
            options = Audio.entries.toTypedArray(),
            selectedOption = selectedAudioCodec,
            onDismiss = { showAudioCodecDialog = false },
            onSelect = {
                Prefs.defaultAudio = it
                selectedAudioCodec = it
            },
            getDisplayName = { it.displayName },
        )
    }

    if (showPlaySpeedDialog) {
        OptionDialog(
            options = PlaySpeed.entries.toTypedArray(),
            selectedOption = selectedPlaySpeed,
            onDismiss = { showPlaySpeedDialog = false },
            onSelect = {
                Prefs.defaultPlaySpeed = it
                selectedPlaySpeed = it
            },
            getDisplayName = { it.displayName },
        )
    }

    if (showActionAfterPlayDialog) {
        OptionDialog(
            options = ActionAfterPlay.entries.toTypedArray(),
            selectedOption = selectedActionAfterPlay,
            onDismiss = { showActionAfterPlayDialog = false },
            onSelect = {
                Prefs.actionAfterPlay = it
                selectedActionAfterPlay = it
            },
            getDisplayName = { it.displayName },
        )
    }

    if (showPlayerCustomShortcutsDialog) {
        PlayerCustomShortcutsDialog(
            onDismiss = { showPlayerCustomShortcutsDialog = false },
            onShortcutsChanged = { playerCustomShortcuts = it },
        )
    }
}
