package dev.frost819.newbv.app.ui.screen.settings.content

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.frost819.newbv.app.ui.component.settings.OptionDialog
import dev.frost819.newbv.app.ui.component.settings.SettingListItem
import dev.frost819.newbv.app.ui.component.settings.SettingSwitchListItem
import dev.frost819.newbv.app.ui.component.settings.displayName
import dev.frost819.newbv.app.ui.screen.main.displayName
import dev.frost819.newbv.app.ui.screen.settings.SettingsMenuNavItem
import dev.frost819.newbv.app.util.restartApp
import dev.frost819.newbv.data.datastore.AppLanguage
import dev.frost819.newbv.data.datastore.HomeTopNavItem
import dev.frost819.newbv.data.datastore.LeftNaviItem
import dev.frost819.newbv.data.datastore.PersonalTopNavItem
import dev.frost819.newbv.data.datastore.Prefs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 界面设置页。
 *
 * 启动页/首页 Tab/个人页 Tab/显示视频详情/常显进度条/Density/介面語言（繁／簡）。
 */
@Composable
fun UISetting(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showDensityDialog by remember { mutableStateOf(false) }
    var dialogDensity by remember { mutableFloatStateOf(Prefs.density) }
    var showStartupPageDialog by remember { mutableStateOf(false) }
    var showHomepageDialog by remember { mutableStateOf(false) }
    var showPersonalPageDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    var showVideoInfo by remember { mutableStateOf(Prefs.showVideoInfo) }
    var showPersistentSeek by remember { mutableStateOf(Prefs.showPersistentSeek) }
    var selectedLeftNavItem by remember { mutableStateOf(Prefs.homeLeftNavItem) }
    var selectedFirstHomeTopNavItem by remember { mutableStateOf(Prefs.firstHomeTopNavItem) }
    var selectedFirstPersonalTopNavItem by remember { mutableStateOf(Prefs.firstPersonalTopNavItem) }
    var selectedLanguage by remember { mutableStateOf(Prefs.appLanguage) }
    var density by remember { mutableFloatStateOf(Prefs.density) }

    Box(modifier = modifier) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    SettingListItem(
                        title = str(R.string.u_i_setting_1),
                        supportText = str(R.string.u_i_setting_2, selectedLeftNavItem.displayName),
                        onClick = { showStartupPageDialog = true },
                    )
                }
                item {
                    SettingListItem(
                        title = str(R.string.u_i_setting_3),
                        supportText = str(R.string.u_i_setting_4, selectedFirstHomeTopNavItem.displayName),
                        onClick = { showHomepageDialog = true },
                    )
                }
                item {
                    SettingListItem(
                        title = str(R.string.u_i_setting_5),
                        supportText = str(R.string.u_i_setting_6, selectedFirstPersonalTopNavItem.displayName),
                        onClick = { showPersonalPageDialog = true },
                    )
                }
                item {
                    SettingListItem(
                        title = str(R.string.u_i_setting_7),
                        supportText = str(R.string.u_i_setting_8, selectedLanguage.displayName),
                        onClick = { showLanguageDialog = true },
                    )
                }
                item {
                    SettingSwitchListItem(
                        title = str(R.string.u_i_setting_9),
                        supportText = str(R.string.u_i_setting_10),
                        checked = showVideoInfo,
                        onCheckedChange = {
                            showVideoInfo = it
                            Prefs.showVideoInfo = it
                        },
                    )
                }
                item {
                    SettingSwitchListItem(
                        title = str(R.string.u_i_setting_11),
                        supportText = str(R.string.u_i_setting_12),
                        checked = showPersistentSeek,
                        onCheckedChange = {
                            showPersistentSeek = it
                            Prefs.showPersistentSeek = it
                        },
                    )
                }
                item {
                    SettingListItem(
                        title = str(R.string.u_i_setting_13),
                        supportText = str(R.string.u_i_setting_14, density),
                        onClick = {
                            dialogDensity = density
                            showDensityDialog = true
                        },
                    )
                }
            }
        }
    }

    UIDensityDialog(
        show = showDensityDialog,
        onHideDialog = {
            showDensityDialog = false
            if (dialogDensity != density) {
                density = dialogDensity
                Prefs.density = dialogDensity
            }
        },
        density = dialogDensity,
        onDensityChange = { dialogDensity = it },
    )

    if (showStartupPageDialog) {
        OptionDialog(
            options = LeftNaviItem.entries.toTypedArray(),
            selectedOption = selectedLeftNavItem,
            onDismiss = { showStartupPageDialog = false },
            onSelect = {
                Prefs.homeLeftNavItem = it
                selectedLeftNavItem = it
            },
            getDisplayName = { it.displayName },
        )
    }

    if (showHomepageDialog) {
        OptionDialog(
            options = HomeTopNavItem.entries.toTypedArray(),
            selectedOption = selectedFirstHomeTopNavItem,
            onDismiss = { showHomepageDialog = false },
            onSelect = {
                Prefs.firstHomeTopNavItem = it
                selectedFirstHomeTopNavItem = it
            },
            getDisplayName = { it.displayName },
        )
    }

    if (showPersonalPageDialog) {
        OptionDialog(
            options = PersonalTopNavItem.entries.toTypedArray(),
            selectedOption = selectedFirstPersonalTopNavItem,
            onDismiss = { showPersonalPageDialog = false },
            onSelect = {
                Prefs.firstPersonalTopNavItem = it
                selectedFirstPersonalTopNavItem = it
            },
            getDisplayName = { it.displayName },
        )
    }

    if (showLanguageDialog) {
        OptionDialog(
            options = AppLanguage.entries.toTypedArray(),
            selectedOption = selectedLanguage,
            onDismiss = { showLanguageDialog = false },
            onSelect = {
                if (it != selectedLanguage) {
                    selectedLanguage = it
                    // 介面文字喺啟動時按語言載入，存好之後重新啟動 app
                    scope.launch {
                        Prefs.saveAppLanguage(it)
                        context.restartApp()
                    }
                }
            },
            getDisplayName = { it.displayName },
        )
    }
}

/**
 * Density 调节弹窗。
 *
 * D-Pad Up/Down 调整 density 值，范围 0.5 ~ 5.0，步进 0.1。
 * 弹窗打开期间仅更新本地 [dialogDensity]，关闭时才写入 Prefs，
 * 避免全局 density 变化导致 AlertDialog 窗口重建闪烁。
 */
@Composable
private fun UIDensityDialog(
    modifier: Modifier = Modifier,
    show: Boolean,
    onHideDialog: () -> Unit,
    density: Float,
    onDensityChange: (Float) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(show) {
        if (show) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    if (show) {
        AlertDialog(
            modifier = modifier,
            onDismissRequest = { onHideDialog() },
            title = { Text(text = str(R.string.u_i_setting_13)) },
            text = {
                Column(
                    modifier =
                        Modifier
                            .focusRequester(focusRequester)
                            .focusable()
                            .fillMaxWidth()
                            .onPreviewKeyEvent {
                                if ((it.key == Key.DirectionUp || it.key == Key.DirectionDown) &&
                                    it.type == KeyEventType.KeyDown
                                ) {
                                    var newDensity =
                                        if (it.key == Key.DirectionUp) {
                                            density + 0.1f
                                        } else {
                                            density - 0.1f
                                        }
                                    newDensity = (newDensity * 10).roundToInt() / 10f
                                    onDensityChange(newDensity.coerceIn(0.5f, 5f))
                                    true
                                } else {
                                    false
                                }
                            },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier =
                            Modifier.clickable {
                                var newDensity = density + 0.1f
                                newDensity = (newDensity * 10).roundToInt() / 10f
                                onDensityChange(newDensity.coerceIn(0.5f, 5f))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(imageVector = Icons.Rounded.ArrowDropUp, contentDescription = str(R.string.common_25))
                    }
                    Text(text = "$density")
                    Box(
                        modifier =
                            Modifier.clickable {
                                var newDensity = density - 0.1f
                                newDensity = (newDensity * 10).roundToInt() / 10f
                                onDensityChange(newDensity.coerceIn(0.5f, 5f))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(imageVector = Icons.Rounded.ArrowDropDown, contentDescription = str(R.string.common_26))
                    }
                }
            },
            confirmButton = {},
        )
    }
}
