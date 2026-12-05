package com.example.plaintexteditor.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.plaintexteditor.R
import kotlinx.coroutines.delay

/**
 * 编辑区底部的「查找替换」面板（布局仿 VS Code，尽量压扁）：
 *
 * - 第一行：展开箭头 + 查找框 + 上一个 / 下一个 / 关闭
 * - 第二行：Aa / ab / .* / ¶ 四个小开关 + 右侧匹配计数
 * - 替换框默认收起，点第一行开头的箭头才展开
 *
 * 背景与编辑区同为 surface（浅色模式下就是白色），提示语颜色更淡。
 * 触摸目标仍保留约 34dp，比标准 48dp 小，但比纯图标按钮好按。
 *
 * @param statusMessage 已经拼好的提示（正则写错 / 匹配过多），没有时为 null
 * @param readOnly 只读模式（大文件）下不允许替换
 */
@Composable
fun FindReplacePanel(
    query: String,
    onQueryChange: (String) -> Unit,
    replacement: String,
    onReplacementChange: (String) -> Unit,
    useRegex: Boolean,
    onUseRegexChange: (Boolean) -> Unit,
    caseSensitive: Boolean,
    onCaseSensitiveChange: (Boolean) -> Unit,
    wholeWord: Boolean,
    onWholeWordChange: (Boolean) -> Unit,
    multiline: Boolean,
    onMultilineChange: (Boolean) -> Unit,
    matchCount: Int,
    currentIndex: Int,
    isSearching: Boolean,
    statusMessage: String?,
    readOnly: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    var replaceExpanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // 打开面板就把光标放进查找框，键盘自动弹出
        delay(120)
        runCatching { focusRequester.requestFocus() }
    }

    val counterText = when {
        isSearching -> stringResource(R.string.find_searching)
        statusMessage != null -> statusMessage
        matchCount == 0 -> stringResource(R.string.find_no_match)
        else -> stringResource(R.string.find_match_counter, currentIndex + 1, matchCount)
    }

    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
    val counterColor = if (statusMessage != null) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )

            // ---- 第一行：查找 ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TinyIconButton(
                    imageVector = if (replaceExpanded) {
                        Icons.Filled.KeyboardArrowDown
                    } else {
                        Icons.AutoMirrored.Filled.KeyboardArrowRight
                    },
                    contentDescription = stringResource(
                        if (replaceExpanded) {
                            R.string.action_collapse_replace
                        } else {
                            R.string.action_expand_replace
                        },
                    ),
                    onClick = { replaceExpanded = !replaceExpanded },
                )
                CompactInput(
                    value = query,
                    onValueChange = onQueryChange,
                    hint = stringResource(R.string.find_hint),
                    hintColor = hintColor,
                    focusRequester = focusRequester,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    modifier = Modifier.weight(1f),
                )
                TinyIconButton(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.action_find_previous),
                    enabled = matchCount > 0,
                    onClick = onPrevious,
                )
                TinyIconButton(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.action_find_next),
                    enabled = matchCount > 0,
                    onClick = onNext,
                )
                TinyIconButton(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onClose,
                )
            }

            // ---- 第二行：选项开关 + 匹配情况 ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactToggle(
                    label = stringResource(R.string.option_case_short),
                    description = stringResource(R.string.option_case_sensitive),
                    selected = caseSensitive,
                    onClick = { onCaseSensitiveChange(!caseSensitive) },
                )
                CompactToggle(
                    label = stringResource(R.string.option_whole_word_short),
                    description = stringResource(R.string.option_whole_word),
                    selected = wholeWord,
                    onClick = { onWholeWordChange(!wholeWord) },
                )
                CompactToggle(
                    label = stringResource(R.string.option_regex_short),
                    description = stringResource(R.string.option_regex),
                    selected = useRegex,
                    onClick = { onUseRegexChange(!useRegex) },
                )
                CompactToggle(
                    label = stringResource(R.string.option_multiline_short),
                    description = stringResource(R.string.option_multiline),
                    selected = multiline && useRegex,
                    enabled = useRegex,
                    onClick = { onMultilineChange(!multiline) },
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = counterText,
                    style = MaterialTheme.typography.bodySmall,
                    color = counterColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            // ---- 替换（默认收起） ----
            if (replaceExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactInput(
                        value = replacement,
                        onValueChange = onReplacementChange,
                        hint = stringResource(R.string.replace_hint),
                        hintColor = hintColor,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 2.dp),
                    )
                    CompactAction(
                        text = stringResource(R.string.action_replace),
                        enabled = !readOnly && matchCount > 0,
                        onClick = onReplace,
                    )
                    CompactAction(
                        text = stringResource(R.string.action_replace_all_short),
                        enabled = !readOnly && matchCount > 0,
                        onClick = onReplaceAll,
                    )
                }
            }

            if (readOnly) {
                Text(
                    text = stringResource(R.string.panel_readonly_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                )
            }
        }
    }
}

/** 紧凑的输入框：36dp 高，背景比面板略深一点，提示语颜色很淡。 */
@Composable
private fun CompactInput(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    hintColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val fieldModifier = if (focusRequester != null) {
        Modifier.fillMaxWidth().focusRequester(focusRequester)
    } else {
        Modifier.fillMaxWidth()
    }

    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = hintColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = fieldModifier,
        )
    }
}

/** 34dp 的小图标按钮；用于查找面板内部，比标准 IconButton 省地方。 */
@Composable
private fun TinyIconButton(
    imageVector: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            },
            modifier = Modifier.size(19.dp),
        )
    }
}

/** 查找选项的小开关（Aa / ab / .* / ¶），选中时变主题色。 */
@Composable
private fun CompactToggle(
    label: String,
    description: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val toggleBackground = if (selected && enabled) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    } else {
        androidx.compose.ui.graphics.Color.Transparent
    }
    val textColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(toggleBackground)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            maxLines = 1,
        )
    }
}

/** 替换 / 全部替换的小按钮。 */
@Composable
private fun CompactAction(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            },
            maxLines = 1,
        )
    }
}
