package com.yuanbao.trpgtoolbox.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())) {
        SectionTitle("基础骰子")
        Panel {
            Text("支持 3d6 / 4d6kh3 / 2d6+3 / d20优势 / 1d100b1（奖励骰）/ 1d100p1（惩罚骰）",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            FieldBox(input, vm::setDiceInput, Modifier.fillMaxWidth(), label = "骰式")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { vm.roll() },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink),
                    modifier = Modifier.weight(1f)) { Text("掷骰 · 直接出结果") }
                OutlinedButton(onClick = { vm.rollHidden(input) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment)) { Text("暗骰") }
            }
        }

        SectionTitle("常用骰快捷")
        Panel {
            vm.shortcuts.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { s ->
                        PickChip(s, input == s) { vm.setDiceInput(s); vm.roll(s) }
                    }
                }
            }
        }

        SectionTitle("结果")
        Panel {
            val r = last
            if (r == null) Text("尚未掷骰。", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            else {
                Row { HeaderCell("表达式", 1f); HeaderCell("逐骰出目", 2f); HeaderCell("合计", 0.8f) }
                HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cell(r.expression, 1f)
                    Cell(r.dice.joinToString(" ") { d ->
                        "${if (d.kept) "" else "✗"}${d.value}${if (d.tag.isBlank()) "" else "(${d.tag})"}"
                    }, 2f, color = Palette.Muted)
                    Text("${r.total}", modifier = Modifier.weight(0.8f),
                        fontSize = if (big) 26.sp else 22.sp, fontWeight = FontWeight.Bold, color = Palette.Brass)
                }
                Text(r.detail, style = MaterialTheme.typography.bodyMedium, color = Palette.Parchment)
                r.notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }
            }
        }

        SectionTitle("检定日志（本地）")
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("共 ${logs.size} 条", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                TextButton(onClick = { vm.clearLogs() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("清空") }
            }
            Row { HeaderCell("时间 / 角色", 1.6f); HeaderCell("骰式 → 结果", 2.4f); HeaderCell("结论", 1f) }
            HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
            if (logs.isEmpty()) Text("暂无记录", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            logs.take(60).forEach { l ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cell("${CardMerge.fmt(l.at)} ${l.cardName}", 1.6f, color = Palette.Muted)
                    if (l.hidden) Cell("暗骰 · 结果已打码", 2.4f, bold = true)
                    else Cell("${l.expression} → ${l.diceDetail}", 2.4f)
                    if (l.hidden) TextButton(onClick = { vm.revealLog(l.id) },
                        colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("揭示") }
                    else Cell(l.grade.ifBlank { if (l.fieldLabel.isNotBlank()) "合计 ${l.total}" else "" }, 1f,
                        color = Palette.Brass)
                }
                HorizontalDivider(color = Palette.Brass.copy(alpha = 0.10f))
            }
        }
    }
}
