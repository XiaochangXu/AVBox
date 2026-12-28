package com.github.avbox.osc.ui.page

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsRow
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.osc.ui.settings.SettingsLinks
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Scaffold
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.shape.CouiShape
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CollapsingTopAppBar
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import org.jetbrains.compose.resources.stringResource

private val HeaderAvatarSize = 56.dp

private val HeaderAvatarCorner = 16.dp

@Composable
fun CouiSettingsPage(
    ui: SettingsPageUi,
    actions: SettingsPageActions,
    openConfigPage: (ConfigMode) -> Unit,
    avatar: AvatarUi = AvatarUi(),
    onPickAvatar: (Uri) -> Unit = {},
    onSaveAvatar: (AvatarCrop) -> Unit = {},
    onResetAvatar: () -> Unit = {},
    onDiscardAvatar: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(0.dp),
    showLive: Boolean = true,
    backdrop: CouiBackdrop,
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    val aboutSheetVisible = rememberSaveable { mutableStateOf(false) }
    val clearCacheVisible = rememberSaveable { mutableStateOf(false) }
    val avatarSheetVisible = rememberSaveable { mutableStateOf(false) }
    val cacheClearedText = stringResource(Res.string.toast_cache_cleared)
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickAvatar(uri)
    }

    val listState = rememberScrollState()
    // 搜索结果与全量列表各用一条滚动状态：顶栏的恢复判定只读页面那条（exitUntilCollapsedScrollBehavior
    // 绑定的是 listState），搜索期间滚结果不会污染它；取消后内容切回页面那条，位置与顶栏状态同向。
    val searchListState = rememberScrollState()
    val scrollBehavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(listState)
    val density = LocalDensity.current
    val contentInsets = statusBarInsetsIgnoringVisibility().union(WindowInsets.displayCutout)
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    val searchState = rememberCouiSearchBarState(searchExpanded)
    val queryText = query.trim()
    val contentScroll = if (queryText.isNotEmpty()) searchListState else listState

    BackHandler(searchExpanded) {
        searchExpanded = false
        query = ""
    }
    // 结果列表每换一次关键词就从顶部开始（与上游 demo 的 componentSearchScroll 同口径）；
    // 页面那条不受影响，取消搜索后仍在原位置。
    LaunchedEffect(query) {
        searchListState.scrollTo(0)
    }

    val groups = settingsGroups(
        ui = ui,
        actions = actions,
        openConfigPage = openConfigPage,
        showLive = showLive,
        query = queryText,
        clearCacheOpen = clearCacheVisible.value,
        aboutOpen = aboutSheetVisible.value,
        onOpenClearCache = { clearCacheVisible.value = true },
        onOpenAbout = { aboutSheetVisible.value = true },
    )

    Scaffold(
        backdrop = backdrop,
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colors.background,
        windowInsets = contentInsets,
        topBar = {
            CollapsingTopAppBar(
                state = scrollBehavior.state,
                searchState = searchState,
                title = stringResource(Res.string.tab_settings),
                dark = dark,
                searchBar = {
                    SearchBar(
                        state = searchState,
                        query = query,
                        onQueryChange = { query = it },
                        onExpandedChange = { expanded ->
                            searchExpanded = expanded
                            if (!expanded) query = ""
                        },
                        onSearch = { keyboard?.hide() },
                        placeholder = stringResource(Res.string.settings_search_hint),
                        cancelText = stringResource(Res.string.common_cancel),
                        clearDescription = stringResource(Res.string.common_clear),
                        dark = dark,
                        shadowProgress = scrollBehavior.state.collapsedFraction,
                    )
                },
            )
        },
    ) { padding ->
        val pagePadding = remember(scrollBehavior, padding, density) {
            scrollBehavior.state.contentPadding(padding, density)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .couiVerticalScroll(contentScroll)
                .padding(pagePadding)
                .consumeWindowInsets(padding)
                .padding(start = navStart, bottom = 8.dp + navBottom),
        ) {
            if (queryText.isEmpty()) {
                CouiSettingsGroup(title = null) {
                    CouiSettingsHeaderRow(
                        appIcon = ui.appIcon,
                        avatar = avatar.saved,
                        versionName = ui.versionName,
                        pressFeedback = !avatarSheetVisible.value,
                        onClick = { avatarSheetVisible.value = true },
                    )
                }
            }

            if (groups.isEmpty()) {
                CouiSettingsGroup(title = null) {
                    CouiSettingsRow(
                        title = stringResource(Res.string.settings_search_empty),
                        modifier = Modifier.heightIn(min = SettingsRowMinHeight),
                    )
                }
            } else {
                groups.forEach { group -> SettingsGroupBlock(group.entries, dark, group.title) }
            }
        }
    }

    SettingsAboutSheet(
        visible = aboutSheetVisible,
        versionName = ui.versionName,
        dark = dark,
        onDismiss = { aboutSheetVisible.value = false },
    )

    CouiConfirmDialog(
        visible = clearCacheVisible.value,
        dark = dark,
        title = stringResource(Res.string.settings_clear_cache),
        message = stringResource(Res.string.settings_clear_cache_confirm_text),
        confirmText = stringResource(Res.string.common_confirm),
        dismissText = stringResource(Res.string.common_cancel),
        onConfirm = {
            clearCacheVisible.value = false
            actions.clearCache { PlatformToast.show(cacheClearedText, true) }
        },
        onDismiss = { clearCacheVisible.value = false },
    )

    CouiBrandAvatarDialog(
        visible = avatarSheetVisible,
        draft = avatar.draft,
        dark = dark,
        onPick = {
            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onConfirm = { crop ->
            onSaveAvatar(crop)
            avatarSheetVisible.value = false
        },
        onReset = {
            onResetAvatar()
            avatarSheetVisible.value = false
        },
        onDismiss = {
            onDiscardAvatar()
            avatarSheetVisible.value = false
        },
    )
}

@Composable
private fun SettingsAboutSheet(
    visible: MutableState<Boolean>,
    versionName: String,
    dark: Boolean,
    onDismiss: () -> Unit,
) {
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    BottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        dark = dark,
        colors = couiSheetColors(dark),
        showDragHandle = true,
        titleContent = {
            CouiText(
                text = stringResource(Res.string.settings_about),
                kind = CouiTextKind.SheetTitle,
                color = dialogColors.title,
            )
        },
        leadingButton = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_cancel),
            enabled = visible.value,
        ),
        trailingButton = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_confirm),
            enabled = visible.value,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = CouiPageDefaults.groupSpacing, bottom = 16.dp),
        ) {
            if (versionName.isNotEmpty()) {
                CouiText(
                    text = stringResource(Res.string.settings_about_version, versionName),
                    kind = CouiTextKind.ItemSummary,
                    color = dialogColors.message,
                )
            }
            CouiText(
                text = stringResource(Res.string.settings_about_disclaimer),
                kind = CouiTextKind.ItemSummary,
                color = dialogColors.message,
                modifier = Modifier.padding(top = 8.dp),
            )
            CouiText(
                text = SettingsLinks.GITHUB_REPO,
                kind = CouiTextKind.ItemSummary,
                color = dialogColors.message,
            )
        }
    }
}

@Composable
private fun CouiSettingsHeaderRow(
    appIcon: Painter?,
    avatar: ImageBitmap?,
    versionName: String,
    onClick: () -> Unit,
    pressFeedback: Boolean = true,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val titleStyle = rememberCouiTextStyle(CouiTextKind.ItemTitle)
    val source = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .couiButtonFeedback(dark, source, enabled = true, pressFeedback = pressFeedback, list = true)
            .clickable(source, null, true, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(HeaderAvatarSize)
                .clip(CouiShape(HeaderAvatarCorner))
                .background(colors.background),
            contentAlignment = Alignment.Center,
        ) {
            if (avatar != null) {
                Image(
                    bitmap = avatar,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (appIcon != null) {
                Image(
                    painter = appIcon,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = AppDisplayName,
                style = titleStyle.copy(color = colors.title),
            )
            CouiText(
                text = if (versionName.isEmpty()) {
                    "-"
                } else {
                    stringResource(Res.string.settings_brand_version, versionName)
                },
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
            )
        }
        Icon(
            imageVector = CouiIcons.Filled.Next,
            contentDescription = null,
            modifier = Modifier.padding(start = 4.dp).size(width = 12.dp, height = 24.dp),
            tint = colors.disabled,
        )
    }
}
