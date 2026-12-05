package com.github.avbox.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.components.glassTopBarSurface
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.theme.continuousCapsule
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_back
import com.github.avbox.shared.ui.resources.common_clear
import com.github.avbox.shared.ui.resources.ic_arrow_left
import com.github.avbox.shared.ui.resources.ic_delete
import com.github.avbox.shared.ui.resources.log_empty
import com.github.avbox.shared.ui.resources.log_export
import com.github.avbox.shared.ui.resources.log_export_done
import com.github.avbox.shared.ui.resources.log_export_failed
import com.github.avbox.shared.ui.resources.log_level
import com.github.avbox.shared.ui.resources.log_level_debug
import com.github.avbox.shared.ui.resources.log_level_error
import com.github.avbox.shared.ui.resources.log_level_none
import com.github.avbox.shared.ui.resources.tab_log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun DesktopLogPage(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var level by remember { mutableStateOf(DesktopLog.level) }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var summary by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    val refresh: () -> Unit = {
        scope.launch {
            val snapshot = withContext(Dispatchers.IO) { DesktopLogReader.snapshot() }
            lines = snapshot.lines
            summary = snapshot.summary
            loaded = true
        }
    }
    LaunchedEffect(Unit) { refresh() }
    val exportDone = stringResource(Res.string.log_export_done)
    val exportFailed = stringResource(Res.string.log_export_failed)
    val exportTitle = stringResource(Res.string.log_export)
    val levelOrder = remember { listOf(DesktopLogLevel.NONE, DesktopLogLevel.DEBUG, DesktopLogLevel.ERROR) }
    val levelOptions = listOf(
        stringResource(Res.string.log_level_none),
        stringResource(Res.string.log_level_debug),
        stringResource(Res.string.log_level_error),
    )
    val export: () -> Unit = {
        val dialog = FileDialog(null as Frame?, exportTitle, FileDialog.SAVE)
        dialog.file = "log_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".txt"
        dialog.isVisible = true
        val name = dialog.file
        val directory = dialog.directory
        if (name != null && directory != null) {
            val target = File(directory, if (name.endsWith(".txt", true)) name else name + ".txt")
            scope.launch {
                val ok = withContext(Dispatchers.IO) { DesktopLogReader.export(target) }
                PlatformToast.show(if (ok) exportDone else exportFailed)
            }
        }
    }
    val clear: () -> Unit = {
        scope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                DesktopLogReader.clear()
                DesktopLogReader.snapshot()
            }
            lines = snapshot.lines
            summary = snapshot.summary
            loaded = true
        }
    }
    AppTopBarScaffold(
        collapseEnabled = false,
        titleContent = {
            Text(
                text = stringResource(Res.string.tab_log),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        },
        navigationIcon = {
            TopBarActionBox(Res.drawable.ic_arrow_left, stringResource(Res.string.common_back), onClick = onBack)
        },
        actions = {
            Row(
                modifier = Modifier
                    .height(40.dp)
                    .glassTopBarSurface(continuousCapsule(), MaterialTheme.colorScheme.surfaceBright),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LogAction(DesktopTags.LOG_CLEAR, clear) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_delete),
                        contentDescription = stringResource(Res.string.common_clear),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
                TextButton(onClick = export) {
                    Text(text = stringResource(Res.string.log_export), style = MaterialTheme.typography.labelLarge)
                }
            }
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag(DesktopTags.LOG_CONTENT)
                .padding(top = topPad)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            SettingsGroup(title = null) {
                SettingsCard(
                    position = SettingsCardPosition.FIRST,
                    color = MaterialTheme.colorScheme.surfaceBright,
                ) {
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.log_level),
                        options = levelOptions,
                        selectedIndex = levelOrder.indexOf(level).coerceAtLeast(0),
                        subtitle = summary.ifEmpty { null },
                        onSelect = { index ->
                            val next = levelOrder.getOrElse(index) { DesktopLogLevel.NONE }
                            DesktopLog.apply(next)
                            level = next
                            refresh()
                        },
                    )
                }
                SettingsCard(
                    position = SettingsCardPosition.LAST,
                    color = MaterialTheme.colorScheme.surfaceBright,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                    ) {
                        when {
                            !loaded -> Unit

                            lines.isEmpty() -> Text(
                                text = stringResource(Res.string.log_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Center),
                            )

                            else -> SelectionContainer {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    itemsIndexed(
                                        lines,
                                        key = { index, _ -> "__idx_$index" },
                                    ) { _, line ->
                                        Text(
                                            text = line,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogAction(tag: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .testTag(tag)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
