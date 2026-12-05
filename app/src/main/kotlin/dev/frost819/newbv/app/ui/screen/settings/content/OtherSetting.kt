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
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.settings.OptionDialog
import dev.frost819.newbv.app.ui.component.settings.SettingListItem
import dev.frost819.newbv.app.ui.component.settings.displayName
import dev.frost819.newbv.app.ui.screen.settings.SettingsMenuNavItem
import dev.frost819.newbv.biliapi.entity.IpFamilyPreference
import dev.frost819.newbv.biliapi.http.util.BiliNetworkConfig
import dev.frost819.newbv.data.datastore.ApiType
import dev.frost819.newbv.data.datastore.Prefs

/**
 * 其他设置页。
 *
 * 接口选择/网络地址族/查看日志。
 *
 * @param onNavigateToLogViewer 跳转日志查看页回调。
 */
@Composable
fun OtherSetting(
    modifier: Modifier = Modifier,
    onNavigateToLogViewer: () -> Unit = {},
    screenFocusSaver: FocusSaver? = null,
) {
    val scrollState = rememberScrollState()

    var showPreferedApiDialog by remember { mutableStateOf(false) }
    var selectedApi by remember { mutableStateOf(Prefs.apiType) }
    var showIpFamilyDialog by remember { mutableStateOf(false) }
    var selectedIpFamily by remember { mutableStateOf(Prefs.ipFamilyPreference) }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SettingListItem(
            title = str(R.string.other_setting_1),
            supportText = str(R.string.other_setting_2, selectedApi.displayName),
            onClick = { showPreferedApiDialog = true },
        )

        SettingListItem(
            title = str(R.string.other_setting_3),
            supportText = str(R.string.other_setting_4, selectedIpFamily.displayName),
            onClick = { showIpFamilyDialog = true },
        )

        SettingListItem(
            modifier = screenFocusSaver?.let { Modifier.focusSaverItem(it, "content_log_viewer") } ?: Modifier,
            title = str(R.string.other_setting_5),
            supportText = str(R.string.other_setting_6),
            onClick = onNavigateToLogViewer,
        )
    }

    if (showPreferedApiDialog) {
        OptionDialog(
            options = ApiType.entries.toTypedArray(),
            selectedOption = selectedApi,
            onDismiss = { showPreferedApiDialog = false },
            onSelect = {
                Prefs.apiType = it
                selectedApi = it
            },
            getDisplayName = { it.displayName },
        )
    }

    if (showIpFamilyDialog) {
        OptionDialog(
            options = IpFamilyPreference.entries.toTypedArray(),
            selectedOption = selectedIpFamily,
            onDismiss = { showIpFamilyDialog = false },
            onSelect = {
                Prefs.ipFamilyPreference = it
                // DNS 每次解析时读取该全局配置，修改后立即生效，无需重启
                BiliNetworkConfig.addressFamily = it
                selectedIpFamily = it
            },
            getDisplayName = { it.displayName },
        )
    }
}
