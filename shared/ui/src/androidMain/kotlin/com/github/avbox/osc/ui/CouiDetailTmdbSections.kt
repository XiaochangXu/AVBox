package com.github.avbox.osc.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.avbox.osc.bean.TmdbCastMember
import com.github.avbox.osc.bean.TmdbPerson
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.osc.ui.components.mouseDragScroll
import com.github.avbox.osc.ui.components.SheetHeightFraction
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.github.avbox.osc.ui.theme.AVBoxTheme
import com.github.avbox.osc.util.TmdbImages
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import org.jetbrains.compose.resources.stringResource

private val CouiCastAvatarSize = 80.dp

private val CouiCastItemWidth = 92.dp

private val CouiCastSheetAvatarSize = 96.dp

private val CouiCastSheetLoadingSize = 40.dp

@Composable
fun CouiTmdbCastSection(state: DetailUiState, host: DetailHost, name: String?, altName: String?, year: Int) {
    val detail = rememberTmdbDetail(state, host, name, altName, year) ?: return
    if (detail.cast.isNotEmpty()) CouiTmdbCastBlock(state, host, detail.cast)
}

@Composable
private fun CouiTmdbCastBlock(state: DetailUiState, host: DetailHost, cast: List<TmdbCastMember>) {
    var selected by remember { mutableStateOf<TmdbCastMember?>(null) }
    var lastSelected by remember { mutableStateOf<TmdbCastMember?>(null) }
    val sheetVisible = remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        val member = selected
        if (member != null) {
            lastSelected = member
            sheetVisible.value = true
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
    ) {
        CouiTmdbSectionHeader(
            title = stringResource(Res.string.detail_cast),
        )
        val castState = rememberLazyListState()
        val castKeys = remember(cast) { cast.uniqueLazyKeys { it.id.toString() } }
        LazyRow(
            state = castState,
            modifier = Modifier.mouseDragScroll(castState),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(cast, key = { index, _ -> castKeys.getOrElse(index) { "__idx_$index" } }) { _, member ->
                CouiTmdbCastItem(
                    member = member,
                    onClick = { selected = member },
                )
            }
        }
    }
    lastSelected?.let { member ->
        CouiTmdbCastSheet(
            visible = sheetVisible,
            state = state,
            host = host,
            member = member,
            onDismiss = {
                sheetVisible.value = false
                selected = null
            },
        )
    }
}

@Composable
private fun CouiTmdbCastItem(
    member: TmdbCastMember,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = CouiPageDefaults.themeColors()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(CouiCastItemWidth),
    ) {
        AsyncImage(
            model = TmdbImages.profileUrl(member.profilePath),
            contentDescription = member.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(CouiCastAvatarSize)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                )
                .background(colors.card),
        )
        CouiText(
            text = member.name,
            kind = CouiTextKind.ItemSummary,
            color = colors.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}


@Composable
private fun CouiTmdbCastSheet(
    visible: MutableState<Boolean>,
    state: DetailUiState,
    host: DetailHost,
    member: TmdbCastMember,
    onDismiss: () -> Unit,
) {
    AVBoxTheme(manageStatusBarIcons = false) {
        CouiTmdbCastSheetContent(visible, state, host, member, onDismiss)
    }
}

@Composable
private fun CouiTmdbCastSheetContent(
    visible: MutableState<Boolean>,
    state: DetailUiState,
    host: DetailHost,
    member: TmdbCastMember,
    onDismiss: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    BottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        dark = dark,
        colors = couiSheetColors(dark),
        sheetHeight = (LocalConfiguration.current.screenHeightDp * SheetHeightFraction).dp,
        showDragHandle = true,
        scrollableContent = false,
        titleContent = {
            CouiText(
                text = stringResource(Res.string.detail_cast_info),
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
        val personState = rememberCastPerson(state, host, member.id)
        val person = (personState as? CastPersonState.Ready)?.person
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = CouiPageDefaults.groupSpacing, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = TmdbImages.profileUrl(castPersonAvatarPath(person?.profilePath, member.profilePath)),
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(CouiCastSheetAvatarSize)
                        .clip(CircleShape)
                        .background(colors.card),
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    CouiText(
                        text = castPersonDisplayName(person?.name, member.name),
                        kind = CouiTextKind.ItemTitle,
                        color = colors.title,
                    )
                    val meta = castPersonMeta(person?.birthday, person?.placeOfBirth)
                    if (meta.isNotEmpty()) {
                        CouiText(
                            text = meta,
                            kind = CouiTextKind.ItemSummary,
                            color = colors.summary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            if (personState is CastPersonState.Loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PlatformLoadingIndicator(Modifier.size(CouiCastSheetLoadingSize))
                }
            } else {
                val biography = person?.biography.orEmpty()
                if (biography.isNotBlank()) {
                    BasicText(
                        text = biography,
                        style = LocalCouiTextStyle.current.copy(color = colors.summary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CouiTmdbSectionHeader(title: String) {
    val colors = CouiPageDefaults.themeColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        CouiText(
            text = title,
            kind = CouiTextKind.TopBar,
            color = colors.title,
            textAlign = TextAlign.Start,
            maxLines = 1,
        )
    }
}