package com.github.avbox.osc.ui.player

import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import com.github.avbox.osc.bean.SourceSubtitle
import com.github.avbox.osc.player.state.SubtitleSearchSheetState
import com.github.avbox.osc.player.state.SubtitleSheetState
import com.github.avbox.osc.sourcedata.SubtitleViewModel
import com.github.avbox.osc.ui.components.CouiSelectableChip
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsRow
import com.github.avbox.osc.ui.components.couiSelectableChipContainer
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.osc.ui.platform.PlatformBackHandler
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.util.SubtitleHelper
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_back
import com.github.avbox.shared.ui.resources.subtitle_builtin
import com.github.avbox.shared.ui.resources.subtitle_color
import com.github.avbox.shared.ui.resources.subtitle_local
import com.github.avbox.shared.ui.resources.subtitle_online
import com.github.avbox.shared.ui.resources.subtitle_position
import com.github.avbox.shared.ui.resources.subtitle_position_value
import com.github.avbox.shared.ui.resources.subtitle_search_hint
import com.github.avbox.shared.ui.resources.subtitle_settings
import com.github.avbox.shared.ui.resources.subtitle_size
import com.github.avbox.shared.ui.resources.subtitle_size_minus
import com.github.avbox.shared.ui.resources.subtitle_size_plus
import com.github.avbox.shared.ui.resources.subtitle_style_pink
import com.github.avbox.shared.ui.resources.subtitle_style_white
import com.github.avbox.shared.ui.resources.subtitle_time
import com.github.avbox.shared.ui.resources.theme_reset
import com.github.avbox.shared.ui.resources.toast_input_empty
import com.github.avbox.shared.ui.resources.toast_subtitle_not_found
import com.github.avbox.shared.ui.resources.toast_subtitle_style_ok
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun CouiSubtitleSheet(
    payload: SubtitleSheetState?,
    onDismiss: () -> Unit,
) {
    CouiPlayerSheetHost(payload, onDismiss) { sheet, visible, dismiss ->
        val dark = CouiTheme.isDark
        val dialogColors = CouiDialogDefaults.themeColors(dark)
        val context = LocalContext.current
        val styleOkTip = stringResource(Res.string.toast_subtitle_style_ok)
        val scope = rememberCoroutineScope()
        val exo = sheet.exoInternal
        val settings = sheet.settings()
        val actions = sheet.actions
        val autoSize = SubtitleHelper.subtitleTextAutoSize(context.findActivityOrNull())
        var sizeText by remember {
            mutableStateOf(
                if (exo) settings.exoScale.toString() + "%" else settings.textSizeOr(autoSize).toString(),
            )
        }
        var posText by remember {
            mutableStateOf(
                if (exo) {
                    val p = settings.exoPosition
                    if (p == 0.0f) "0" else "$p%"
                } else {
                    ""
                },
            )
        }
        var delayText by remember {
            val d = settings.timeDelay
            mutableStateOf(if (d == 0) "0" else (d / 1000.0).toString())
        }

        BottomSheet(
            visible = visible,
            onDismissRequest = dismiss,
            dark = dark,
            material = null,
            colors = couiSheetColors(dark),
            showDragHandle = true,
            orientation = playerSheetOrientation(),
            leadingButton = playerCancelButton(visible.value, dismiss),
            trailingButton = CouiSheetButton(
                onClick = {
                    sheet.onReset()
                    val reset = sheet.settings()
                    sizeText = if (exo) reset.exoScale.toString() + "%"
                    else reset.textSizeOr(autoSize).toString()
                    posText = if (reset.exoPosition == 0.0f) "0" else "${reset.exoPosition}%"
                    delayText = reset.timeDelay.let { if (it == 0) "0" else (it / 1000.0).toString() }
                },
                label = stringResource(Res.string.theme_reset),
                enabled = visible.value,
            ),
            titleContent = {
                CouiText(
                    text = stringResource(Res.string.subtitle_settings),
                    kind = CouiTextKind.SheetTitle,
                    color = dialogColors.title,
                )
            },
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                CouiSettingsGroup(title = null) {
                    if (sheet.hasInternal) {
                        CouiSettingsRow(
                            title = stringResource(Res.string.subtitle_builtin),
                            showChevron = true,
                            onClick = {
                                dismiss()
                                scope.launch {
                                    delay(300)
                                    sheet.onSelectInternal()
                                }
                            },
                        )
                        CouiSettingsDivider(
                            startIndent = CouiPageDefaults.rowPadding,
                            endIndent = CouiPageDefaults.rowPadding,
                        )
                    }
                    CouiSettingsRow(
                        title = stringResource(Res.string.subtitle_online),
                        showChevron = true,
                        onClick = {
                            dismiss()
                            scope.launch {
                                delay(300)
                                sheet.onSelectRemote()
                            }
                        },
                    )
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    CouiSettingsRow(
                        title = stringResource(Res.string.subtitle_local),
                        showChevron = true,
                        onClick = {
                            dismiss()
                            scope.launch {
                                delay(300)
                                sheet.onSelectLocal()
                            }
                        },
                    )
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    if (exo) {
                        CouiSettingsRow(
                            title = stringResource(Res.string.subtitle_position),
                            trailing = {
                                CouiPlayerStepper(
                                    valueText = posText,
                                    onMinus = {
                                        val position = (sheet.settings().exoPosition - 0.5f).coerceAtLeast(-80.0f)
                                        actions.setExoPosition(position)
                                        posText = if (position == 0.0f) "0" else "$position%"
                                    },
                                    onPlus = {
                                        val position = (sheet.settings().exoPosition + 0.5f).coerceAtMost(80.0f)
                                        actions.setExoPosition(position)
                                        posText = if (position == 0.0f) "0" else "$position%"
                                    },
                                )
                            },
                        )
                    } else {
                        CouiSettingsRow(
                            title = stringResource(Res.string.subtitle_color),
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CouiSelectableChip(
                                        text = stringResource(Res.string.subtitle_style_white),
                                        selected = settings.textStyle == 0,
                                        onClick = {
                                            sheet.onSelectStyle(0)
                                            dismiss()
                                            PlatformToast.show(styleOkTip)
                                        },
                                        containerColor = if (settings.textStyle == 0) null else couiSelectableChipContainer(dark),
                                    )
                                    CouiSelectableChip(
                                        text = stringResource(Res.string.subtitle_style_pink),
                                        selected = settings.textStyle == 1,
                                        onClick = {
                                            sheet.onSelectStyle(1)
                                            dismiss()
                                            PlatformToast.show(styleOkTip)
                                        },
                                        containerColor = if (settings.textStyle == 1) null else couiSelectableChipContainer(dark),
                                    )
                                }
                            },
                        )
                    }
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    CouiSettingsRow(
                        title = stringResource(Res.string.subtitle_size),
                        trailing = {
                            CouiPlayerStepper(
                                valueText = sizeText,
                                onMinus = {
                                    if (exo) {
                                        val scale = (sheet.settings().exoScale - 5).coerceAtLeast(50)
                                        sizeText = "$scale%"
                                        actions.setExoScale(scale)
                                    } else {
                                        val cur = (sizeText.toIntOrNull() ?: 16) - 2
                                        val next = cur.coerceAtLeast(12)
                                        sizeText = next.toString()
                                        actions.setTextSize(next)
                                        sheet.onTextSizeChange()
                                    }
                                },
                                onPlus = {
                                    if (exo) {
                                        val scale = (sheet.settings().exoScale + 5).coerceAtMost(200)
                                        sizeText = "$scale%"
                                        actions.setExoScale(scale)
                                    } else {
                                        val cur = (sizeText.toIntOrNull() ?: 16) + 2
                                        val next = cur.coerceAtMost(60)
                                        sizeText = next.toString()
                                        actions.setTextSize(next)
                                        sheet.onTextSizeChange()
                                    }
                                },
                            )
                        },
                    )
                    CouiSettingsDivider(
                        startIndent = CouiPageDefaults.rowPadding,
                        endIndent = CouiPageDefaults.rowPadding,
                    )
                    CouiSettingsRow(
                        title = stringResource(Res.string.subtitle_time),
                        trailing = {
                            CouiPlayerStepper(
                                valueText = delayText,
                                onMinus = {
                                    val time = (delayText.toDoubleOrNull() ?: 0.0) - 0.5
                                    actions.setTimeDelay((time * 1000).toInt())
                                    delayText = if (time == 0.0) "0" else time.toString()
                                },
                                onPlus = {
                                    val time = (delayText.toDoubleOrNull() ?: 0.0) + 0.5
                                    actions.setTimeDelay((time * 1000).toInt())
                                    delayText = if (time == 0.0) "0" else time.toString()
                                },
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun CouiSubtitleSearchSheet(
    payload: SubtitleSearchSheetState?,
    onDismiss: () -> Unit,
) {
    CouiPlayerSheetHost(payload, onDismiss) { sheet, visible, dismiss ->
        val dark = CouiTheme.isDark
        val emptyTip = stringResource(Res.string.toast_input_empty)
        val notFoundTip = stringResource(Res.string.toast_subtitle_not_found)
        val context = LocalContext.current
        val activity = remember(context) { context.findActivityOrNull() as? ComponentActivity }
        if (activity == null) return@CouiPlayerSheetHost
        val viewModel = remember(activity) { ViewModelProvider(activity)[SubtitleViewModel::class.java] }
        val listState = rememberLazyListState()
        var word by remember { mutableStateOf("") }
        var items by remember { mutableStateOf(emptyList<SourceSubtitle>()) }
        var loading by remember { mutableStateOf(false) }
        var mode by remember { mutableStateOf("search") }
        var page by remember { mutableIntStateOf(1) }
        var canLoadMore by remember { mutableStateOf(false) }
        val zipCache = remember { mutableListOf<SourceSubtitle>() }
        var release by remember { mutableStateOf<SourceSubtitle?>(null) }
        val maxPage = 5
        val mainHandler = remember { Handler(Looper.getMainLooper()) }

        val search: (String) -> Unit = { raw ->
            val w = raw.trim()
            if (w.isEmpty()) {
                PlatformToast.show(emptyTip)
            } else {
                mode = "search"
                release = null
                items = emptyList()
                loading = true
                word = w
                page = 1
                viewModel.searchResult(w, 1)
            }
        }

        LaunchedEffect(viewModel, activity) {
            activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.searchResult.flow.collect { data ->
                    mainHandler.post {
                        loading = false
                        val result = data
                        val list = result?.subtitleList
                        if (result == null || list == null) {
                            PlatformToast.show(notFoundTip)
                            return@post
                        }
                        if (list.isNotEmpty()) {
                            if (result.isZip == true) {
                                if (result.isNew == true) {
                                    items = list
                                    zipCache.clear()
                                    zipCache.addAll(list)
                                } else {
                                    items = items + list
                                    zipCache.addAll(list)
                                }
                                page++
                                if (page > maxPage) {
                                    canLoadMore = false
                                } else {
                                    canLoadMore = true
                                }
                            } else {
                                items = list
                                canLoadMore = false
                            }
                        } else {
                            canLoadMore = false
                        }
                    }
                }
            }
        }

        LaunchedEffect(Unit) {
            var wd = sheet.searchWord
            wd = wd.replace(Regex("(?:（|\\(|\\[|【|\\.mp4|\\.mkv|\\.avi|\\.MP4|\\.MKV|\\.AVI)"), "")
            wd = wd.replace(Regex("(?:：|\\:|）|\\)|\\]|】|\\.)"), " ")
            wd = wd.take(36).trim()
            word = wd
            if (wd.isNotEmpty()) search(wd)
        }

        PlatformBackHandler(enabled = mode == "zipfiles") {
            mode = "search"
            release = null
            items = zipCache.toList()
            canLoadMore = page < maxPage
            loading = false
        }

        LaunchedEffect(listState, canLoadMore, mode, items) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
                .collect { last ->
                    if (canLoadMore && mode == "search" && items.isNotEmpty() &&
                        items.firstOrNull()?.isZip == true && last != null && last >= items.size - 3
                    ) {
                        canLoadMore = false
                        viewModel.searchResult(word, page)
                    }
                }
        }

        CouiPlayerSearchSheet(
            visible = visible,
            dismiss = dismiss,
            dark = dark,
            title = stringResource(Res.string.subtitle_online),
            hint = stringResource(Res.string.subtitle_search_hint),
            word = word,
            onWordChange = { word = it },
            onSearch = { search(word) },
            loading = loading,
            items = items,
            listState = listState,
            sheetHeightFraction = 0.8f,
            itemTitle = { item -> "${item.name}(${if (item.isZip) "压缩包" else "文件"})" },
            onItemClick = { item ->
                if (item.isZip) {
                    mode = "zipfiles"
                    release = item
                    loading = true
                    viewModel.searchResultSubtitleUrls(item)
                } else {
                    val releaseUrl = release?.url.orEmpty()
                    viewModel.getSubtitleUrl(item) { subtitle ->
                        mainHandler.post {
                            if (subtitle.url != null) sheet.onLoadSubtitle(subtitle, releaseUrl)
                        }
                    }
                    dismiss()
                }
            },
            header = {
                if (mode == "zipfiles") {
                    CouiSettingsGroup(title = null) {
                        CouiSettingsRow(
                            title = stringResource(Res.string.common_back),
                            showChevron = true,
                            onClick = {
                                mode = "search"
                                release = null
                                items = zipCache.toList()
                                canLoadMore = page < maxPage
                                loading = false
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            },
        )
    }
}