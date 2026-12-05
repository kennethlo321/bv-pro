package dev.frost819.newbv.app.ui.screen.settings.content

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
import dev.frost819.newbv.app.ui.text.Text
import dev.frost819.newbv.app.entity.player.shortcut.PlayerCustomShortcutsStore
import dev.frost819.newbv.app.ui.component.settings.OptionDialog
import dev.frost819.newbv.app.ui.component.settings.SettingListItem
import dev.frost819.newbv.app.ui.component.settings.SettingSwitchListItem
import dev.frost819.newbv.app.ui.component.settings.displayName
import dev.frost819.newbv.app.ui.screen.settings.SettingsMenuNavItem
import dev.frost819.newbv.data.datastore.ActionAfterPlay
import dev.frost819.newbv.data.datastore.Audio
import dev.frost819.newbv.data.datastore.PlaySpeed
import dev.frost819.newbv.data.datastore.Prefs
import dev.frost819.newbv.data.datastore.Resolution
import dev.frost819.newbv.data.datastore.VideoCodec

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
    var selectedVideoCodec by remember { mutableStateOf(Prefs.defaultVideoCodec) }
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
            title = "預設解析度",
            supportText = "目前：${selectedResolution.displayName}",
            onClick = { showResolutionDialog = true },
        )
        SettingListItem(
            title = "預設影片編碼",
            supportText = "目前：${selectedVideoCodec.displayName}",
            onClick = { showVideoCodecDialog = true },
        )
        SettingListItem(
            title = "預設音訊編碼",
            supportText = "目前：${selectedAudioCodec.displayName}",
            onClick = { showAudioCodecDialog = true },
        )
        SettingListItem(
            title = "預設播放速度",
            supportText = "目前：${selectedPlaySpeed.displayName}",
            onClick = { showPlaySpeedDialog = true },
        )
        SettingListItem(
            title = "播放結束動作",
            supportText = "目前：${selectedActionAfterPlay.displayName}",
            onClick = { showActionAfterPlayDialog = true },
        )
        SettingListItem(
            title = "自訂播放快捷鍵",
            supportText = "目前：${playerCustomShortcuts.size} 個綁定",
            onClick = { showPlayerCustomShortcutsDialog = true },
        )
        SettingSwitchListItem(
            title = "軟解影片",
            supportText = "使用軟體解碼器（相容性更好但效能較低）",
            checked = enableSoftwareVideoDecoder,
            onCheckedChange = {
                enableSoftwareVideoDecoder = it
                Prefs.enableSoftwareVideoDecoder = it
            },
        )
        SettingSwitchListItem(
            title = "播放器偵錯資訊",
            supportText = "在播放畫面上顯示解析度、編碼、位元率等資訊",
            checked = showPlayerDebugInfo,
            onCheckedChange = {
                showPlayerDebugInfo = it
                Prefs.showPlayerDebugInfo = it
            },
        )
        SettingSwitchListItem(
            title = "自動選擇最優 CDN",
            supportText = "起播前對候選節點測速並選擇最快者，失敗時自動切換；可能略微增加起播等待",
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
            options = VideoCodec.entries.toTypedArray(),
            selectedOption = selectedVideoCodec,
            onDismiss = { showVideoCodecDialog = false },
            onSelect = {
                Prefs.defaultVideoCodec = it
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
