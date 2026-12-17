package com.yuanbao.trpgtoolbox.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.core.CardMerge
import com.yuanbao.trpgtoolbox.core.Hints
import com.yuanbao.trpgtoolbox.core.RulesetId

/** 分区块标题：铜金色，带一条细分隔线 */
@Composable
fun SectionTitle(text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = Palette.Brass)
        HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f), thickness = 1.dp)
    }
}

/** 统一卡片：面板底色 + 铜金描边 + 浅色文字兜底 */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = Palette.PanelBg.copy(alpha = 0.90f),
            contentColor = Palette.Parchment
        ),
        border = BorderStroke(1.dp, Palette.Brass.copy(alpha = 0.35f))
    ) {
        CompositionLocalProvider(LocalContentColor provides Palette.Parchment) {
            Column(Modifier.padding(10.dp), content = content)
        }
    }
}

/** 分区块：标题行 + 可选问号 + 表格化内容 */
@Composable
fun Block(title: String, ruleset: RulesetId? = null, hintKey: String? = null,
          content: @Composable ColumnScope.() -> Unit) {
    SectionTitle(title)
    Panel {
        if (ruleset != null && hintKey != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Hints.get(ruleset, hintKey).body, modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                HintButton(ruleset, hintKey)
            }
        }
        content()
    }
}

/** 行内问号：一两句浮层，只讲这个框是干什么的、规则里影响什么 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HintButton(ruleset: RulesetId, key: String) {
    var show by remember { mutableStateOf(false) }
    IconButton(onClick = { show = true }, modifier = Modifier.size(28.dp)) {
        Surface(shape = RoundedCornerShape(50), color = Palette.Brass.copy(alpha = 0.20f),
            contentColor = Palette.Brass) {
            Text("?", modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                color = Palette.Brass)
        }
    }
    if (show) {
        val h = Hints.get(ruleset, key)
        AlertDialog(
            onDismissRequest = { show = false },
            containerColor = Palette.PanelBg,
            titleContentColor = Palette.Brass,
            textContentColor = Palette.Parchment,
            title = { Text(h.title, fontWeight = FontWeight.Bold) },
            text = { Text(h.body, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { show = false },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("知道了") } }
        )
    }
}

/** 统一输入框：所有文字色显式给定，深色背景下不出现黑字 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldBox(
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    numeric: Boolean = false,
    maxLines: Int = 1
) {
    val labelContent: @Composable (() -> Unit)? = if (label != null) {
        { Text(label, color = Palette.Muted, style = MaterialTheme.typography.bodySmall) }
    } else null
    OutlinedTextField(
        value = value,
        onValueChange = { s -> if (!numeric || s.isEmpty() || s.all { it.isDigit() || it == '-' }) onValue(s) },
        modifier = modifier,
        label = labelContent,
        singleLine = singleLine,
        maxLines = maxLines,
        shape = RoundedCornerShape(6.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Palette.Parchment,
            unfocusedTextColor = Palette.Parchment,
            disabledTextColor = Palette.Muted,
            focusedLabelColor = Palette.Brass,
            unfocusedLabelColor = Palette.Muted,
            focusedBorderColor = Palette.Brass,
            unfocusedBorderColor = Palette.BrassDim,
            cursorColor = Palette.Brass,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledBorderColor = Palette.BrassDim
        ),
        textStyle = MaterialTheme.typography.bodyMedium
    )
}

@Composable
fun IntFieldBox(value: Int, onValue: (Int) -> Unit, modifier: Modifier = Modifier) {
    FieldBox(value.toString(), { s -> if (s.isEmpty()) onValue(0) else s.toIntOrNull()?.let(onValue) },
        modifier = modifier, numeric = true)
}

/** 表头单元格 */
@Composable
fun RowScope.HeaderCell(text: String, weight: Float = 1f) {
    Text(text, modifier = Modifier.weight(weight), style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold, color = Palette.Brass)
}

/** 表格正文单元格 */
@Composable
fun RowScope.Cell(text: String, weight: Float = 1f, color: Color = Palette.Parchment,
                  bold: Boolean = false) {
    Text(text, modifier = Modifier.weight(weight), style = MaterialTheme.typography.bodySmall,
        color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
}

/** 表格数字格（就地编辑） */
@Composable
fun RowScope.NumCell(value: Int, onValue: ((Int) -> Unit)? = null, weight: Float = 1f) {
    if (onValue == null) Cell(value.toString(), weight)
    else IntFieldBox(value, onValue, Modifier.weight(weight))
}

@Composable
fun NumberField(label: String, value: Int, onValue: (Int) -> Unit,
                modifier: Modifier = Modifier, ruleset: RulesetId? = null, hintKey: String? = null) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = Palette.Parchment)
        if (ruleset != null && hintKey != null) HintButton(ruleset, hintKey)
        IntFieldBox(value, onValue, Modifier.width(88.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagChip(text: String, system: Boolean = false, onRemove: (() -> Unit)? = null) {
    AssistChip(
        onClick = { onRemove?.invoke() },
        label = { Text(if (system) "【系统】$text" else text,
            style = MaterialTheme.typography.bodySmall, color = Palette.Parchment) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = if (system) Palette.Teal.copy(alpha = 0.25f) else Palette.Brass.copy(alpha = 0.20f),
            labelColor = Palette.Parchment
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickChip(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick,
        label = { Text(text, style = MaterialTheme.typography.bodySmall) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Palette.PanelBg,
            labelColor = Palette.Parchment,
            selectedContainerColor = Palette.Brass.copy(alpha = 0.28f),
            selectedLabelColor = Palette.Brass
        )
    )
}

/** 导入前预览确认：uuid 一致才询问三选一，默认推荐只合并状态字段 */
@Composable
fun ImportPreviewDialog(vm: AppViewModel) {
    val pending by vm.pendingImport.collectAsState()
    val p = pending ?: return
    AlertDialog(
        onDismissRequest = { vm.cancelImport() },
        containerColor = Palette.PanelBg,
        titleContentColor = Palette.Brass,
        textContentColor = Palette.Parchment,
        title = { Text("导入预览确认", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(p.summary)
                if (p.sameUuidCount > 0) {
                    Text("检测到 ${p.sameUuidCount} 张 uuid 一致的角色卡，请选择处理方式：", fontWeight = FontWeight.Bold)
                    if (p.conflictedCount > 0) {
                        Text("其中 ${p.conflictedCount} 张本地已改动（基线版本不同），整卡覆盖会吃掉你自己的加点与装备。",
                            color = Palette.Error, style = MaterialTheme.typography.bodySmall)
                    }
                } else Text("未检测到 uuid 冲突，将直接加入角色卡库。")
                Text("系统时间只作展示；时间线按本地序号排序，覆盖前会备份旧卡。", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.commitImport(CardMerge.Decision.STATE_ONLY) },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) {
                Text(if (p.sameUuidCount > 0) "只合并状态字段（推荐）" else "导入")
            }
        },
        dismissButton = {
            Row {
                if (p.sameUuidCount > 0) TextButton(onClick = { vm.commitImport(CardMerge.Decision.OVERWRITE) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("整卡覆盖") }
                TextButton(onClick = { vm.cancelImport() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("取消") }
            }
        }
    )
}

@Composable
fun SimpleMessage(vm: AppViewModel) {
    val msg by vm.message.collectAsState()
    if (msg.isNotBlank()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Snackbar(
                modifier = Modifier.padding(12.dp),
                containerColor = Palette.PanelBg,
                contentColor = Palette.Parchment,
                action = { TextButton(onClick = { vm.clearMessage() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("关闭") } }
            ) { Text(msg) }
        }
    }
}
