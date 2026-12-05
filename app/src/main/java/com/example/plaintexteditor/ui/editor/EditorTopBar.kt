package com.example.plaintexteditor.ui.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.plaintexteditor.R

/**
 * 顶部栏：左边菜单按钮，中间标题，右边“保存 / 查找 / 更多”。
 *
 * 没有用 Material 的 TopAppBar：它的默认高度是 64dp，上下空白偏多。
 * 这里改成 48dp 的自定义一行，状态栏高度单独留出来，整体更紧凑。
 *
 * 标题前有未保存修改时显示一个主题色的“*”。星号放在最前面，
 * 文件名再长、尾部被省略，星号也不会消失。
 *
 * @param title 中间显示的文字（文件名或应用名）
 * @param isModified 当前文件是否有未保存的修改
 * @param canSave 保存按钮是否可以点（没打开文件、或没有改动时是灰的）
 * @param onSwitchEncoding 点“更多 → 切换编码…”时调用
 * @param onSwitchLineEnding 点“更多 → 切换换行符…”时调用
 * @param showCurrentLine 是否显示当前行号（菜单里打勾）
 * @param onToggleCurrentLine 点“显示当前行号”时调用
 * @param onOpenSettings 点“设置…”时调用
 * @param canShare 当前是否有文件可以分享
 * @param onShare 点“分享当前文件”时调用
 */
@Composable
fun EditorTopBar(
    title: String,
    isModified: Boolean,
    canSave: Boolean,
    onMenuClick: () -> Unit,
    onSaveClick: () -> Unit,
    onFindClick: () -> Unit,
    onSwitchEncoding: () -> Unit,
    onSwitchLineEnding: () -> Unit,
    showCurrentLine: Boolean,
    onToggleCurrentLine: () -> Unit,
    onOpenSettings: () -> Unit,
    canShare: Boolean,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var moreMenuOpen by remember { mutableStateOf(false) }
    val accentColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = stringResource(R.string.action_open_drawer),
                    )
                }

                Text(
                    text = buildAnnotatedString {
                        if (isModified) {
                            withStyle(
                                SpanStyle(
                                    color = accentColor,
                                    fontWeight = FontWeight.Bold,
                                ),
                            ) {
                                append("* ")
                            }
                        }
                        append(title)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp),
                )

                IconButton(
                    onClick = onSaveClick,
                    enabled = canSave,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Done,
                        contentDescription = stringResource(R.string.action_save),
                    )
                }

                IconButton(
                    onClick = onFindClick,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.action_find),
                    )
                }

                // “更多”菜单：编码 / 换行符 / 行号 / 分享 / 设置
                Box {
                    IconButton(
                        onClick = { moreMenuOpen = true },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.action_more),
                        )
                    }
                    DropdownMenu(
                        expanded = moreMenuOpen,
                        onDismissRequest = { moreMenuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.action_switch_encoding)) },
                            onClick = {
                                moreMenuOpen = false
                                onSwitchEncoding()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.action_switch_line_ending)) },
                            onClick = {
                                moreMenuOpen = false
                                onSwitchLineEnding()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.action_toggle_current_line)) },
                            trailingIcon = {
                                if (showCurrentLine) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                    )
                                }
                            },
                            // 故意不关菜单：勾选状态变了能立刻看到
                            onClick = onToggleCurrentLine,
                        )
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.action_share)) },
                            enabled = canShare,
                            onClick = {
                                moreMenuOpen = false
                                onShare()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.settings_title) + "…") },
                            onClick = {
                                moreMenuOpen = false
                                onOpenSettings()
                            },
                        )
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            )
        }
    }
}
