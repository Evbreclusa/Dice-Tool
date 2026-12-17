package com.yuanbao.trpgtoolbox.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.core.CardMerge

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
            Button(onClick = { vm.roll() },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                Text("掷骰 · 直接出结果")
            }
        }

        SectionTitle("常用骰快捷")
        Panel {
            vm.shortcuts.chunked(4).forEach { row ->
                ChipFlow { row.forEach { s -> PickChip(s, input == s) { vm.setDiceInput(s); vm.roll(s) } } }
            }
        }

        SectionTitle("结果")
        last?.let { r -> ResultCard(r, big) }
            ?: Panel { Text("尚未掷骰。", style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }

        SectionTitle("检定日志（本地）")
        Panel {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("共 ${logs.size} 条", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                TextButton(onClick = { vm.clearLogs() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("清空") }
            }
            HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
            if (logs.isEmpty()) Text("暂无记录", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            logs.take(60).forEach { l ->
                LogRow(l, vm)
                HorizontalDivider(color = Palette.Brass.copy(alpha = 0.10f))
            }
        }
    }
}
