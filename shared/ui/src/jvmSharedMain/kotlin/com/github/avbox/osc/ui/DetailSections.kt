package com.github.avbox.osc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.AVBoxOptionMenu
import com.github.avbox.osc.ui.components.glassTopBarSurface
import com.github.avbox.osc.ui.components.isTopBarGlassActive
import com.github.avbox.osc.ui.platform.htmlToPlainText
import com.github.avbox.osc.ui.theme.continuousCapsule
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SectionTitleIcon(painter: Painter) {
    Icon(
        painter = painter,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(22.dp),
    )
}

@Composable
internal fun SectionTitleIcon(imageVector: ImageVector) {
    Icon(
        imageVector = imageVector,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(22.dp),
    )
}

@Composable
internal fun detailCardColor(): Color =
    MaterialTheme.colorScheme.surfaceContainer

internal val DetailItemHeight = 70.dp
internal val DetailItemMinWidth = 160.dp

private const val DetailGlassGlossAlpha = 0.06f
private const val DetailGlassHighlightTopAlpha = 0.35f
private const val DetailGlassHighlightBottomAlpha = 0.06f

internal val DetailTopBarFallbackColor: Color = Color.Black.copy(alpha = 0.38f)

@Composable
internal fun Modifier.detailGlass(shape: Shape): Modifier = this
    .clip(shape)
    .background(detailCardColor())
    .background(
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = DetailGlassGlossAlpha),
            0.45f to Color.Transparent,
        ),
    )
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = DetailGlassHighlightTopAlpha),
                Color.White.copy(alpha = DetailGlassHighlightBottomAlpha),
            ),
        ),
        shape = shape,
    )

@Composable
internal fun DetailSourceCapsule(
    sourceChips: List<DetailSourceChip>,
    currentSourceName: String?,
    sourcesSearching: Boolean,
    onSourceSwitch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val entries = remember(sourceChips, currentSourceName) {
        buildList {
            if (currentSourceName != null && sourceChips.none { it.name == currentSourceName }) {
                add(currentSourceName to null)
            }
            sourceChips.forEach { add(it.name to it.key) }
        }
    }
    val glassActive = isTopBarGlassActive()
    val contentColor = if (glassActive) MaterialTheme.colorScheme.onSurface else Color.White
    val iconColor = if (glassActive) MaterialTheme.colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.85f)
    val label = currentSourceName
        ?: if (sourcesSearching) {
            stringResource(Res.string.detail_finding_source)
        } else {
            stringResource(Res.string.detail_switch_source)
        }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .height(40.dp)
                .widthIn(max = 200.dp)
                .glassTopBarSurface(continuousCapsule(), DetailTopBarFallbackColor)
                .clickable(enabled = entries.isNotEmpty()) { expanded = true }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                painter = painterResource(Res.drawable.ic_arrow_down),
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(20.dp),
            )
        }
        Box(modifier = Modifier.align(Alignment.BottomEnd)) {
            AVBoxOptionMenu(
                expanded = expanded,
                options = entries.map { it.first },
                selectedIndex = entries.indexOfFirst { it.second == null || it.first == currentSourceName },
                onSelect = { index ->
                    expanded = false
                    entries.getOrNull(index)?.second?.let(onSourceSwitch)
                },
                onDismissRequest = { expanded = false },
            )
        }
    }
}

private val CR_LINK_REGEX = Regex("\\[a=cr:(?:\\{.*?\\}|\\[.*?\\])/](.*?)\\[/a]")
private val WHITESPACE_REGEX = Regex("\\s")

internal fun removeHtmlTag(info: String?): String {
    if (info.isNullOrEmpty()) return ""
    var text = info.replace(CR_LINK_REGEX, "$1")
    text = htmlToPlainText(text)
    return text.replace(WHITESPACE_REGEX, "")
}
