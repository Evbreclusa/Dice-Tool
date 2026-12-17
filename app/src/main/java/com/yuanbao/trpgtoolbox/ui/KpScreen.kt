package com.yuanbao.trpgtoolbox.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.core.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KpScreen(vm: AppViewModel) {
    val kp by vm.kp.collectAsState()
    val cards by vm.characters.collectAsState()
    val monsters by vm.monsters.collectAsState()
    val modules by vm.modules.collectAsState()
    val logs by vm.logs.collectAsState()
    val ready by vm.exportReady.collectAsState()
    var showStop by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf(SessionOutcome.PAUSED) }
    var selected by remember { mutableStateOf<String?>(null) }
    var field by remember { mutableStateOf("hp") }
    var kind by remember { mutableStateOf(StateChangeKind.FIXED) }
    var amount by remember { mutableStateOf("3") }
    var note by remember { mutableStateOf("") }
    var darkDice by remember { mutableStateOf("1d100") }
    var exportText by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.writeUri(it, exportText) }
    }

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())) {
        SectionTitle("KP 桌面台 · 单机线下")
        Text("无联网、无账号；战斗裁决由 KP 口头进行，App 只给数据、骰子与状态流水。",
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)

        if (!kp.active) {
            SectionTitle("开启本团")
            Panel {
                var pick by remember { mutableStateOf<String?>(null) }
                Text("选择本团模组（可选）", fontWeight = FontWeight.Bold, color = Palette.Brass)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    modules.take(8).forEach { m -> PickChip(m.title, pick == m.uuid) { pick = m.uuid } }
                }
                Button(onClick = { vm.startKp(pick) },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                    Text("开启 KP 桌面台")
                }
            }
        } else {
            SectionTitle("本团信息")
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(kp.moduleTitle.ifBlank { "自由团" }, fontWeight = FontWeight.Bold, color = Palette.Brass)
                        Text("session ${kp.sessionId.take(8)} · ${CardMerge.fmt(kp.startedAt)} 开始",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                    Button(onClick = { showStop = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Error, contentColor = Palette.Ink)) {
                        Text("停止跑团")
                    }
                }
            }

            SectionTitle("选入角色 / 怪物")
            Panel {
                Text("＋ 玩家卡", style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    cards.take(8).forEach { c -> PickChip(c.displayName(), kp.combatants.any { it.uuid == c.uuid }) { vm.addCombatant(c) } }
                }
                Text("＋ 怪物卡", style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    monsters.take(8).forEach { m -> PickChip(m.name, kp.combatants.any { it.uuid == m.uuid }) { vm.addMonsterCombatant(m) } }
                }
            }

            SectionTitle("战斗表")
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { vm.rollInitiative() },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("掷先攻并排序") }
                    OutlinedButton(onClick = { vm.nextTurn() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment)) { Text("下一回合") }
                }
                Row { HeaderCell("角色 / 怪物", 2f); HeaderCell("HP", 1f); HeaderCell("先攻", 0.8f)
                    HeaderCell("选中", 0.8f); HeaderCell("", 0.8f) }
                HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
                if (kp.combatants.isEmpty()) Text("尚未选入角色", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                kp.combatants.forEachIndexed { i, c ->
                    val isTurn = i == kp.turn
                    Row(Modifier.fillMaxWidth().background(
                        if (isTurn) Palette.Brass.copy(alpha = 0.20f) else Color.Transparent
                    ), verticalAlignment = Alignment.CenterVertically) {
                        Cell("${if (isTurn) "▶ " else ""}${c.name}${if (c.isMonster) "（怪物）" else ""}", 2f,
                            bold = isTurn, color = if (isTurn) Palette.Brass else Palette.Parchment)
                        Cell("${c.hp}/${c.maxHp}", 1f)
                        Cell("${c.initiative}", 0.8f, color = Palette.Muted)
                        TextButton(onClick = { selected = c.uuid },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("选中") }
                        TextButton(onClick = { vm.removeCombatant(c.uuid) },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("移出") }
                    }
                }
            }

            selected?.let { uuid ->
                val c = kp.combatants.firstOrNull { it.uuid == uuid }
                if (c != null) {
                    val rid = c.card?.ruleset ?: c.monster?.ruleset ?: RulesetId.COC7
                    val fields = StateEngine.stateFields(rid)
                    SectionTitle("状态增减 · ${c.name}")
                    Panel {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            fields.forEach { f -> PickChip(StateEngine.fieldLabel(f), field == f) { field = f } }
                            if (field !in fields) field = "hp"
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            PickChip("固定值", kind == StateChangeKind.FIXED) { kind = StateChangeKind.FIXED }
                            PickChip("骰式", kind == StateChangeKind.DICE) { kind = StateChangeKind.DICE }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FieldBox(amount, { amount = it }, Modifier.weight(1f),
                                label = if (kind == StateChangeKind.DICE) "骰式，如 1d6 / 2d6+1" else "增减量（HP 填正数表示扣除）",
                                numeric = kind == StateChangeKind.FIXED)
                            FieldBox(note, { note = it }, Modifier.weight(1f), label = "备注（成功/失败事件）")
                        }
                        Text("规则联动（护甲减伤、抗性、死亡豁免等）用状态标记与备注兜底，首期不自动结算。",
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { vm.applyChange(uuid, field, kind, amount.toIntOrNull() ?: 0, amount, note) },
                                colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("应用增减") }
                            OutlinedButton(onClick = { vm.undoChange() },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment)) { Text("撤销上一步") }
                        }
                        Text("本团流水", style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
                        Row { HeaderCell("对象 / 字段", 2f); HeaderCell("变化", 1f); HeaderCell("备注", 2f) }
                        kp.changes.takeLast(8).reversed().forEach { ch ->
                            Row {
                                Cell("${kp.combatants.firstOrNull { it.uuid == ch.targetUuid }?.name ?: ch.targetUuid.take(6)} · ${StateEngine.fieldLabel(ch.field)}", 2f)
                                Cell("${ch.amount}（${ch.kind.name}）", 1f, color = Palette.Brass)
                                Cell(ch.note, 2f, color = Palette.Muted)
                            }
                        }
                        if (kp.changes.isEmpty()) Text("暂无变化", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                }
            }

            SectionTitle("KP 暗骰")
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FieldBox(darkDice, { darkDice = it }, Modifier.weight(1f), label = "暗骰骰式")
                    Button(onClick = { vm.rollHidden(darkDice) },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("暗骰") }
                }
                val hidden = logs.filter { it.hidden }.take(5)
                if (hidden.isEmpty()) Text("暂无暗骰", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                hidden.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Cell("${CardMerge.fmt(l.at)} 暗骰 · 已打码", 3f, color = Palette.Muted)
                        TextButton(onClick = { vm.revealLog(l.id) },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("揭示") }
                    }
                }
            }
        }

        ready?.let { text ->
            SectionTitle("本团结算")
            Panel {
                Text("已落本地库。导出文件含本团全部角色卡 + outcome，玩家导入时 uuid 一致会询问覆盖，覆盖前自动备份进时间线。",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Button(onClick = {
                    exportText = text
                    exportLauncher.launch("命轮投掷_结算_${CardMerge.fmt(System.currentTimeMillis()).replace(":", "")}.json")
                    vm.consumeExport()
                }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                    Text("导出本团角色记录卡")
                }
                TextButton(onClick = { vm.consumeExport() },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("暂不导出（之后可从库补导）") }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showStop) {
        AlertDialog(
            onDismissRequest = { showStop = false },
            containerColor = Palette.PanelBg,
            titleContentColor = Palette.Brass,
            textContentColor = Palette.Parchment,
            title = { Text("停止跑团 · 结算落库", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("选择本次记录状态（写进导出卡的 outcome，决定玩家侧时间线涂色是否闭合）：")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PickChip("记录暂停", outcome == SessionOutcome.PAUSED) { outcome = SessionOutcome.PAUSED }
                        PickChip("结团", outcome == SessionOutcome.COMPLETED) { outcome = SessionOutcome.COMPLETED }
                    }
                    Text("必结算：生成会话快照并更新本机角色库；导出可选，可稍后补导。",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.stopKp(outcome); showStop = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("结算并继续") }
            },
            dismissButton = {
                TextButton(onClick = { showStop = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("取消") }
            }
        )
    }
}
