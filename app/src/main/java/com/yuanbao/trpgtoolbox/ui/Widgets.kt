package com.yuanbao.trpgtoolbox.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.core.CardMerge
import com.yuanbao.trpgtoolbox.core.Hints
import com.yuanbao.trpgtoolbox.core.RulesetId

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        color = Palette.Brass, modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Palette.Surface.copy(alpha = 0.88f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Palette.Brass.copy(alpha = 0.35f))
    ) {
        Column(Modifier.padding(12.dp), content = content)
    }
}

/** 字段级问题小提示按钮：行内问号 → 弹出「是什么/影响什么/怎么算」说明 */
@Composable
fun HintButton(ruleset: RulesetId, key: String) {
    var show by remember { mutableStateOf(false) }
    IconButton(onClick = { show = true }, modifier = Modifier.size(28.dp)) {
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
            Text("?", modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
    if (show) {
        val h = Hints.get(ruleset, key)
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text(h.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("是什么 / 影响什么：${h.short}")
                    Text(h.detail)
                    if (h.formula.isNotBlank()) Text("怎么算：${h.formula}", fontWeight = FontWeight.Bold)
                    Text("规则出处：参见规则书或咨询 KP/DM；本说明为自撰简述。", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { show = false }) { Text("知道了") } }
        )
    }
}

@Composable
fun NumberField(label: String, value: Int, onValue: (Int) -> Unit,
                modifier: Modifier = Modifier, ruleset: RulesetId? = null, hintKey: String? = null) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (ruleset != null && hintKey != null) HintButton(ruleset, hintKey)
        OutlinedTextField(
            value = value.toString(),
            onValueChange = { s -> s.toIntOrNull()?.let(onValue) },
            modifier = Modifier.width(88.dp), singleLine = true
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagChip(text: String, system: Boolean = false, onRemove: (() -> Unit)? = null) {
    AssistChip(
        onClick = { onRemove?.invoke() },
        label = { Text(if (system) "【系统】$text" else text, style = MaterialTheme.typography.bodySmall) },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = if (system) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
        )
    )
}

/** 导入前预览确认：uuid 一致才询问三选一，默认推荐只合并状态字段 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPreviewDialog(vm: AppViewModel) {
    val pending by vm.pendingImport.collectAsState()
    val p = pending ?: return
    AlertDialog(
        onDismissRequest = { vm.cancelImport() },
        title = { Text("导入预览确认") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(p.summary)
                if (p.sameUuidCount > 0) {
                    Text("检测到 ${p.sameUuidCount} 张 uuid 一致的角色卡，请选择处理方式：", fontWeight = FontWeight.Bold)
                    if (p.conflictedCount > 0) {
                        Text("其中 ${p.conflictedCount} 张本地已改动（基线版本不同），整卡覆盖会吃掉你自己的加点与装备。",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text("未检测到 uuid 冲突，将直接加入角色卡库。")
                }
                Text("系统时间只作展示；时间线按本地序号排序，覆盖前会备份旧卡。", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.commitImport(CardMerge.Decision.STATE_ONLY) }) {
                Text(if (p.sameUuidCount > 0) "只合并状态字段（推荐）" else "导入")
            }
        },
        dismissButton = {
            Row {
                if (p.sameUuidCount > 0) TextButton(onClick = { vm.commitImport(CardMerge.Decision.OVERWRITE) }) { Text("整卡覆盖") }
                TextButton(onClick = { vm.cancelImport() }) { Text("取消") }
            }
        }
    )
}

@Composable
fun SimpleMessage(vm: AppViewModel) {
    val msg by vm.message.collectAsState()
    if (msg.isNotBlank()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Snackbar(modifier = Modifier.padding(12.dp),
                action = { TextButton(onClick = { vm.clearMessage() }) { Text("关闭") } }) { Text(msg) }
        }
    }
}
