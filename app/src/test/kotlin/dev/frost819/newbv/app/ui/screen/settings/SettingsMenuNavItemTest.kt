package dev.frost819.newbv.app.ui.screen.settings

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * [SettingsMenuNavItem] 枚举的单元测试。
 */
class SettingsMenuNavItemTest {
    @Test
    fun enum_hasFiveEntries() {
        assertThat(SettingsMenuNavItem.entries).hasSize(5)
    }

    @Test
    fun enum_entriesInExpectedOrder() {
        assertThat(SettingsMenuNavItem.entries[0]).isEqualTo(SettingsMenuNavItem.AudioVideo)
        assertThat(SettingsMenuNavItem.entries[1]).isEqualTo(SettingsMenuNavItem.UI)
        assertThat(SettingsMenuNavItem.entries[2]).isEqualTo(SettingsMenuNavItem.Other)
        assertThat(SettingsMenuNavItem.entries[3]).isEqualTo(SettingsMenuNavItem.Storage)
        assertThat(SettingsMenuNavItem.entries[4]).isEqualTo(SettingsMenuNavItem.Info)
    }

    @Test
    fun displayNames_allNonEmpty() {
        SettingsMenuNavItem.entries.forEach { item ->
            assertThat(item.displayName).isNotEmpty()
        }
    }

    @Test
    fun displayNames_knownValues() {
        assertThat(SettingsMenuNavItem.AudioVideo.displayName).isEqualTo("播放設定")
        assertThat(SettingsMenuNavItem.UI.displayName).isEqualTo("介面設定")
        assertThat(SettingsMenuNavItem.Other.displayName).isEqualTo("更多設定")
        assertThat(SettingsMenuNavItem.Storage.displayName).isEqualTo("儲存管理")
        assertThat(SettingsMenuNavItem.Info.displayName).isEqualTo("裝置資訊")
    }
}
