package com.github.avbox.osc.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

data class ConnectedActionItem(
    val iconRes: DrawableResource,
    val contentDescription: String,
    val checked: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun ConnectedActionGroup(
    items: List<ConnectedActionItem>,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    checkedContainerColor: Color? = null,
    checkedContentColor: Color? = null,
) {
    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            customItem(
                buttonGroupContent = {
                    CapsuleSegmentToggle(
                        checked = item.checked,
                        onCheckedChange = { item.onClick() },
                        index = index,
                        count = items.size,
                        style = SegmentStyle.Connected,
                        modifier = Modifier.weight(1f),
                        containerColor = containerColor,
                        contentColor = contentColor,
                        checkedContainerColor = checkedContainerColor,
                        checkedContentColor = checkedContentColor,
                        role = Role.Button,
                    ) {
                        Icon(
                            painter = painterResource(item.iconRes),
                            contentDescription = item.contentDescription,
                        )
                    }
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        text = { Text(item.contentDescription) },
                        onClick = {
                            item.onClick()
                            menuState.dismiss()
                        },
                        leadingIcon = {
                            Icon(painter = painterResource(item.iconRes), contentDescription = null)
                        },
                    )
                },
            )
        }
    }
}
