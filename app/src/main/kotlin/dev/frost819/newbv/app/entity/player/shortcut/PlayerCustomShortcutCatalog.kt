package dev.frost819.newbv.app.entity.player.shortcut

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
            add(simple("open_settings", "開啟播放器設定選單", PlayerCustomShortcutAction.OpenSettings))
            add(simple("open_related_videos", "開啟相關影片", PlayerCustomShortcutAction.OpenRelatedVideos))
            add(simple("play_previous", "播放上一集", PlayerCustomShortcutAction.PlayPrevious))
            add(simple("play_next", "播放下一集", PlayerCustomShortcutAction.PlayNext))
            add(simple("open_video_detail", "開啟影片詳情", PlayerCustomShortcutAction.OpenVideoDetail))
            add(simple("open_up_page", "開啟 UP 主頁", PlayerCustomShortcutAction.OpenUpPage))
            add(simple("open_comments", "開啟評論", PlayerCustomShortcutAction.OpenComments))
            add(simple("open_interaction", "開啟影片互動", PlayerCustomShortcutAction.OpenInteraction))
            add(simple("toggle_loop", "單影片循環開關", PlayerCustomShortcutAction.ToggleLoop))
            add(simple("toggle_danmaku", "彈幕開關", PlayerCustomShortcutAction.ToggleDanmaku))
            add(simple("toggle_danmaku_mask", "彈幕防遮擋開關", PlayerCustomShortcutAction.ToggleDanmakuMask))
            add(simple("toggle_subtitle", "字幕開關", PlayerCustomShortcutAction.ToggleSubtitle))
            add(
                simple(
                    "toggle_persistent_bottom_progress",
                    "開關底部常駐迷你進度條",
                    PlayerCustomShortcutAction.TogglePersistentBottomProgress,
                ),
            )

            // 参数化动作
            add(
                valueGroup(
                    id = "toggle_playback_speed",
                    displayName = "倍速播放開關",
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
