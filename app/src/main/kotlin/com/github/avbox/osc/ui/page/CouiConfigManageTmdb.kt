package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsOptionMenuRow
import com.github.avbox.osc.ui.components.CouiSettingsSwitchRow
import com.github.avbox.osc.ui.components.SettingsTextFieldRow
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.theme.CouiTheme
import org.jetbrains.compose.resources.stringResource

private val TmdbFieldSpacing = 12.dp

private val TmdbBlockPadding = 16.dp

@Composable
fun CouiConfigTmdbContent(
    state: ConfigTmdbState,
    actions: ConfigTmdbActions,
    testing: TmdbTest,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val posterLabels = TmdbPosterStyle.entries.map { stringResource(it.labelRes()) }
    val pageColors = CouiPageDefaults.themeColors()
    Column(
        modifier = modifier
            .fillMaxSize()
            .couiVerticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        CouiSettingsGroup(title = null) {
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.tmdb_enable),
                checked = state.enabled,
                onCheckedChange = actions.setEnabled,
            )
            CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsOptionMenuRow(
                title = stringResource(Res.string.tmdb_poster_style),
                valueText = stringResource(state.posterStyle.labelRes()),
                options = posterLabels,
                selectedIndex = state.posterStyle.ordinal,
                onSelect = { index -> actions.setPosterStyle(TmdbPosterStyle.of(index)) },
            )
        }
        CouiSettingsGroup(title = null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TmdbBlockPadding, vertical = TmdbFieldSpacing),
                verticalArrangement = Arrangement.spacedBy(TmdbFieldSpacing),
            ) {
                CouiTmdbTextField(
                    label = stringResource(Res.string.tmdb_api_key),
                    value = state.apiKey,
                    onValueChange = actions.setApiKey,
                    placeholder = stringResource(Res.string.tmdb_api_key_public_hint),
                    masked = true,
                    clearable = true,
                )
                CouiSettingsDivider(startIndent = 0.dp, endIndent = 0.dp)
                CouiTmdbTextField(
                    label = stringResource(Res.string.tmdb_api_base),
                    value = state.apiBase,
                    onValueChange = actions.setApiBase,
                    placeholder = stringResource(Res.string.tmdb_field_optional),
                    errorText = if (state.apiBaseError) {
                        stringResource(Res.string.tmdb_api_base_invalid)
                    } else {
                        null
                    },
                    onFocusLost = actions.commitApiBase,
                )
                CouiSettingsDivider(startIndent = 0.dp, endIndent = 0.dp)
                CouiTmdbTextField(
                    label = stringResource(Res.string.tmdb_image_base),
                    value = state.imageBase,
                    onValueChange = actions.setImageBase,
                    placeholder = stringResource(Res.string.tmdb_field_optional),
                    errorText = if (state.imageBaseError) {
                        stringResource(Res.string.tmdb_api_base_invalid)
                    } else {
                        null
                    },
                    onFocusLost = actions.commitImageBase,
                )
            }
            CouiSettingsDivider(startIndent = TmdbBlockPadding, endIndent = TmdbBlockPadding)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TmdbBlockPadding, vertical = TmdbFieldSpacing),
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(pageColors.card),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TmdbFieldSpacing),
                ) {
                    TmdbTestButton(
                        text = stringResource(
                            if (testing == TmdbTest.Api) Res.string.tmdb_test_running else Res.string.tmdb_test_api,
                        ),
                        loading = testing == TmdbTest.Api,
                        onClick = actions.testApi,
                        modifier = Modifier.weight(1f),
                    )
                    TmdbTestButton(
                        text = stringResource(
                            if (testing == TmdbTest.Image) Res.string.tmdb_test_running else Res.string.tmdb_test_image,
                        ),
                        loading = testing == TmdbTest.Image,
                        onClick = actions.testImage,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(CouiPageDefaults.groupSpacing))
    }
}

@Composable
private fun TmdbTestButton(
    text: String,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CouiButtonDefaults.primaryColors(CouiTheme.isDark)
    Box(modifier) {
        Button(
            modifier = Modifier.fillMaxWidth(),
            text = text,
            onClick = onClick,
            enabled = !loading,
            style = CouiButtonStyle.Primary,
            colors = colors.copy(disabledSurface = colors.surface, disabledContent = colors.content),
        )
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.CenterStart).padding(start = TmdbFieldSpacing).size(16.dp),
                color = colors.content,
                strokeWidth = 2.dp,
            )
        }
    }
}

@Composable
private fun CouiTmdbTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String? = null,
    errorText: String? = null,
    masked: Boolean = false,
    clearable: Boolean = false,
    onFocusLost: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    SettingsTextFieldRow(
        label = label,
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focusState ->
                if (focused && !focusState.isFocused) onFocusLost()
                focused = focusState.isFocused
            },
        placeholder = placeholder,
        masked = masked,
        clearable = clearable,
        errorText = errorText,
    )
}