package com.github.avbox.osc.ui.page

import androidx.compose.runtime.Composable
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * 二级设置页的扁平索引，只服务于设置页顶栏搜索。
 *
 * 每条标题必须与 [CouiPlaySettingsScreen] / [CouiPreferenceSettingsScreen] /
 * [CouiThemeSettingsScreen] 里对应行的 title 用同一个字符串资源；那三页新增或改名设置行时，
 * 这里要同步增改，否则表现为"搜索漏项"而不是编译错误，门禁也抓不到。
 *
 * 每项的别名列表只参与匹配、不渲染，因此按数据判据处理并逐行标 `// i18n: keep`。
 * 命中行只跳到所属页面，不做页内定位。
 */
@Composable
internal fun secondarySettingsSearchEntries(
    actions: SettingsPageActions,
): List<SettingsDeepLinkEntry> =
    secondaryPageEntries(
        pageLabel = stringResource(Res.string.settings_play),
        iconRes = Res.drawable.ic_settings_play,
        tone = SettingsIconTone.Cyan,
        open = actions.openPlaySettings,
        items = listOf(
            Res.string.settings_play_kernel to listOf("内核", "播放器", "exo", "mpv", "ijk"), // i18n: keep
            Res.string.settings_play_render to listOf("渲染", "输出", "surface", "texture"), // i18n: keep
            Res.string.settings_play_scale to listOf("缩放", "画面比例", "裁剪", "拉伸", "填充"), // i18n: keep
            Res.string.settings_play_decode to listOf("解码", "硬解", "软解", "hardware", "software"), // i18n: keep
            Res.string.settings_play_anime4k to listOf("画质", "增强", "超分", "锐化"), // i18n: keep
            Res.string.settings_play_kernel_prewarm to listOf("预热", "预创建", "起播", "prewarm"), // i18n: keep
            Res.string.settings_play_tunnel to listOf("隧道", "tunnel"), // i18n: keep
            Res.string.settings_play_prefer_aac to listOf("音频", "音轨", "aac"), // i18n: keep
            Res.string.settings_music_page to listOf("音乐", "纯音频", "音频页"), // i18n: keep
            Res.string.settings_play_pip to listOf("画中画", "小窗", "浮窗", "pip"), // i18n: keep
            Res.string.preload_next_episode to listOf("预载", "预加载", "下一集", "连播"), // i18n: keep
            Res.string.preload_duration to listOf("预载", "时长", "秒"), // i18n: keep
            Res.string.preload_play_cache to listOf("缓存", "边播边缓存", "边下边播"), // i18n: keep
            Res.string.preload_cache_size to listOf("缓存", "容量", "大小", "gb", "mb"), // i18n: keep
        ),
    ) + secondaryPageEntries(
        pageLabel = stringResource(Res.string.settings_preference_title),
        iconRes = Res.drawable.ic_settings_preference,
        tone = SettingsIconTone.Blue,
        open = actions.openPreference,
        items = listOf(
            Res.string.settings_language to listOf("语言", "language", "中文", "英文", "繁体"), // i18n: keep
            Res.string.settings_collect_columns to listOf("收藏", "布局", "列数", "网格"), // i18n: keep
            Res.string.settings_detail_play to listOf("详情", "播放方式", "全屏"), // i18n: keep
            Res.string.settings_history_merge to listOf("历史", "记录", "合并"), // i18n: keep
            Res.string.settings_incognito to listOf("无痕", "隐私", "不记录"), // i18n: keep
            Res.string.settings_hide_status_bar to listOf("状态栏", "全屏", "沉浸"), // i18n: keep
            Res.string.settings_nav_live_hidden to listOf("导航", "直播", "隐藏", "底部"), // i18n: keep
            Res.string.settings_gesture_disable to listOf("手势", "亮度", "音量"), // i18n: keep
            Res.string.settings_nav_animation_disable to listOf("动画", "导航", "转场"), // i18n: keep
            Res.string.settings_danmu_switch to listOf("弹幕", "danmaku", "danmu"), // i18n: keep
            Res.string.settings_danmu_api to listOf("弹幕", "api", "接口", "服务器"), // i18n: keep
            Res.string.settings_auto_switch_line to listOf("换线", "线路", "自动"), // i18n: keep
            Res.string.settings_long_press_speed to listOf("倍速", "长按", "快进"), // i18n: keep
            Res.string.settings_buffer_time to listOf("缓冲", "buffer"), // i18n: keep
            Res.string.settings_search_threads to listOf("搜索", "线程", "并发"), // i18n: keep
        ),
    ) + secondaryPageEntries(
        pageLabel = stringResource(Res.string.settings_theme),
        iconRes = Res.drawable.ic_settings_theme,
        tone = SettingsIconTone.Yellow,
        open = actions.openTheme,
        items = listOf(
            Res.string.theme_monet to listOf("莫奈", "动态取色", "monet", "material you"), // i18n: keep
            Res.string.theme_mode to listOf("深色", "浅色", "暗色", "夜间", "模式"), // i18n: keep
            Res.string.theme_color to listOf("主题色", "颜色", "配色", "色盘"), // i18n: keep
            Res.string.theme_palette_style to listOf("配色", "风格", "鲜艳", "柔和"), // i18n: keep
            Res.string.theme_color_spec to listOf("规范", "spec", "material"), // i18n: keep
        ),
    )

@Composable
private fun secondaryPageEntries(
    pageLabel: String,
    iconRes: DrawableResource,
    tone: SettingsIconTone,
    open: () -> Unit,
    items: List<Pair<StringResource, List<String>>>,
): List<SettingsDeepLinkEntry> = items.map { (titleRes, keywords) ->
    SettingsDeepLinkEntry(
        title = stringResource(titleRes),
        pageLabel = pageLabel,
        iconRes = iconRes,
        tone = tone,
        extraSearchText = keywords,
        onClick = open,
    )
}
