@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.core.ui.components

import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.cycling.core.designsystem.components.M3SymbolIcon
import com.cycling.core.designsystem.components.SymbolIconName

/**
 * 列表页共用的排序菜单：选中项实底 + 勾，分组形状由 Expressive 的 [MenuDefaults] 提供。
 * 调用方只给候选项、当前项和标签，选中后统一先回调再收起。
 */
@Composable
fun <T> SortMenu(
    expanded: Boolean,
    orders: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
            orders.forEachIndexed { index, order ->
                val isSelected = order == selected
                SelectableDropdownMenuItem(
                    selected = isSelected,
                    onClick = {
                        onSelect(order)
                        onDismiss()
                    },
                    text = { Text(text = label(order)) },
                    shapes = MenuDefaults.itemShape(index, orders.size),
                    trailingContent = if (isSelected) {
                        {
                            M3SymbolIcon(
                                name = SymbolIconName.Check,
                                contentDescription = null,
                                filled = true,
                                size = MenuDefaults.TrailingIconSize
                            )
                        }
                    } else {
                        null
                    }
                )
            }
        }
    }
}
