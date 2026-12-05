package dev.frost819.newbv.app.entity.player.shortcut

import dev.frost819.newbv.core.l10n.str
import dev.frost819.newbv.R
import dev.frost819.newbv.data.datastore.PlaySpeed

/**
 * 自定义快捷键动作目录。
 *
 * 列出所有可绑定的快捷键动作，按分组组织。
 * 用于配置 UI（设置 → 音视频 → 自定义播放快捷键）展示可选项。
 */
object PlayerCustomShortcutCatalog {
    /** 单个动作条目。 */
    data class ActionEntry(
        val action: PlayerCustomShortcutAction,
        val displayName: String,
    )

    /** 动作分组。每个分组包含一组 [ActionEntry]，简单动作只有 1 个条目。 */
    data class ActionGroup(
        val id: String,
        val displayName: String,
        val values: List<ActionEntry>,
    )

    /** 获取所有可绑定的动作分组。 */
    fun groups(): List<ActionGroup> =
        buildList {
            // 简单动作
            add(simple("open_settings", str(R.string.player_custom_shortcut_catalog_1), PlayerCustomShortcutAction.OpenSettings))
            add(simple("open_related_videos", str(R.string.player_custom_shortcut_catalog_2), PlayerCustomShortcutAction.OpenRelatedVideos))
            add(simple("play_previous", str(R.string.player_custom_shortcut_catalog_3), PlayerCustomShortcutAction.PlayPrevious))
            add(simple("play_next", str(R.string.common_1), PlayerCustomShortcutAction.PlayNext))
            add(simple("open_video_detail", str(R.string.player_custom_shortcut_catalog_4), PlayerCustomShortcutAction.OpenVideoDetail))
            add(simple("open_up_page", str(R.string.player_custom_shortcut_catalog_5), PlayerCustomShortcutAction.OpenUpPage))
            add(simple("open_comments", str(R.string.player_custom_shortcut_catalog_6), PlayerCustomShortcutAction.OpenComments))
            add(simple("open_interaction", str(R.string.player_custom_shortcut_catalog_7), PlayerCustomShortcutAction.OpenInteraction))
            add(simple("toggle_loop", str(R.string.player_custom_shortcut_catalog_8), PlayerCustomShortcutAction.ToggleLoop))
            add(simple("toggle_danmaku", str(R.string.common_2), PlayerCustomShortcutAction.ToggleDanmaku))
            add(simple("toggle_danmaku_mask", str(R.string.player_custom_shortcut_catalog_9), PlayerCustomShortcutAction.ToggleDanmakuMask))
            add(simple("toggle_subtitle", str(R.string.player_custom_shortcut_catalog_10), PlayerCustomShortcutAction.ToggleSubtitle))
            add(
                simple(
                    "toggle_persistent_bottom_progress",
                    str(R.string.player_custom_shortcut_catalog_11),
                    PlayerCustomShortcutAction.TogglePersistentBottomProgress,
                ),
            )

            // 参数化动作
            add(
                valueGroup(
                    id = "toggle_playback_speed",
                    displayName = str(R.string.player_custom_shortcut_catalog_12),
                    values =
                        PlaySpeed.entries.filter { it.speed != 1f }.map { speed ->
                            PlayerCustomShortcutAction.TogglePlaybackSpeed(speed.speed).entry(
                                displayName = "${speed.speed}x",
                            )
                        },
                ),
            )
        }

    /** 获取动作的显示名称。参数化动作返回分组名（不含参数值）。 */
    fun getActionDisplayName(action: PlayerCustomShortcutAction): String =
        groups()
            .flatMap { group -> group.values.map { ActionEntry(it.action, group.displayName) } }
            .firstOrNull { it.action == action }
            ?.displayName ?: action.javaClass.simpleName

    private fun simple(
        id: String,
        displayName: String,
        action: PlayerCustomShortcutAction,
    ): ActionGroup = ActionGroup(id = id, displayName = displayName, values = listOf(ActionEntry(action, displayName)))

    private fun valueGroup(
        id: String,
        displayName: String,
        values: List<ActionEntry>,
    ): ActionGroup = ActionGroup(id = id, displayName = displayName, values = values)

    private fun PlayerCustomShortcutAction.entry(displayName: String): ActionEntry =
        ActionEntry(action = this, displayName = displayName)
}
