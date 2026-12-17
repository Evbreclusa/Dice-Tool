package com.yuanbao.trpgtoolbox.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.core.CardMerge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiceScreen(vm: AppViewModel) {
    val input by vm.diceInput.collectAsState()
    val last by vm.lastRoll.collectAsState()
    val logs by vm.logs.collectAsState()
    val big by vm.bigText.collectAsState()

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("基础骰子", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("支持 3d6 / 4d6kh3 / 2d6+3 / d20优势 / 1d100b1（奖励骰）/ 1d100p1（惩罚骰）",
            style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(value = input, onValueChange = vm::setDiceInput, label = { Text("骰式") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.roll() }, modifier = Modifier.weight(1f)) { Text("掷骰 · 直接出结果") }
            OutlinedButton(onClick = { vm.rollHidden(input) }) { Text("暗骰") }
        }
        SectionTitle("常用骰快捷")
        FlowRowWrap(vm.shortcuts) { s ->
            AssistChip(onClick = { vm.setDiceInput(s); vm.roll(s) }, label = { Text(s, style = MaterialTheme.typography.bodySmall) })
        }

        last?.let { r ->
            Panel {
                Text("结果", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(r.detail, fontSize = if (big) 30.sp else 26.sp, fontWeight = FontWeight.Bold,
                    color = Palette.Brass)
                Text("合计 ${r.total}", fontSize = if (big) 26.sp else 22.sp,
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                r.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text("逐骰出目：${r.dice.joinToString(" ") { d -> "${if (d.kept) "" else "✗"}${d.value}${if (d.tag.isBlank()) "" else "(${d.tag})"}" }}",
                    style = MaterialTheme.typography.bodySmall)
            }
        }

        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            SectionTitle("检定日志（本地）")
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.clearLogs() }) { Text("清空") }
        }
        if (logs.isEmpty()) Text("暂无记录", style = MaterialTheme.typography.bodySmall)
        logs.take(60).forEach { l ->
            Panel {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("${CardMerge.fmt(l.at)}  ${l.cardName}", modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall)
                    if (l.hidden) TextButton(onClick = { vm.revealLog(l.id) }) { Text("揭示暗骰") }
                }
                if (l.hidden) Text("暗骰 · 结果已打码", fontWeight = FontWeight.Bold)
                else {
                    Text("${l.expression} → ${l.diceDetail}", fontWeight = FontWeight.Bold)
                    if (l.fieldLabel.isNotBlank()) Text("${l.fieldLabel} · ${l.difficulty} · 优劣势 ${l.advantage}", style = MaterialTheme.typography.bodySmall)
                    if (l.grade.isNotBlank()) Text("结论：${l.grade}", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlowRowWrap(items: List<String>, content: @Composable (String) -> Unit) {
    // 竖向屏幕下按每行 4 个排布，避免引入实验性 FlowRow
    items.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { content(it) }
        }
    }
}
