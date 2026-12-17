package com.yuanbao.trpgtoolbox.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle("KP 桌面台 · 单机线下")
        Text("无联网、无账号、无暗骰骰主体系；战斗裁决由 KP 口头进行，App 只给数据、骰子与状态流水。",
            style = MaterialTheme.typography.bodySmall)

        if (!kp.active) {
            Panel {
                Text("选择本团模组（可选）", fontWeight = FontWeight.Bold)
                var pick by remember { mutableStateOf<String?>(null) }
                var exp by remember { mutableStateOf(false) }
                TextButton(onClick = { exp = true }) { Text(pick?.let { u -> modules.firstOrNull { it.uuid == u }?.title } ?: "不关联模组") }
                DropdownMenu(expanded = exp, onDismissRequest = { exp = false }) {
                    modules.forEach { m -> DropdownMenuItem(text = { Text(m.title) }, onClick = { pick = m.uuid; exp = false }) }
                }
                Button(onClick = { vm.startKp(pick) }) { Text("开启 KP 桌面台") }
            }
        } else {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("本团：${kp.moduleTitle.ifBlank { "自由团" }}", fontWeight = FontWeight.Bold)
                        Text("session ${kp.sessionId.take(8)} · ${CardMerge.fmt(kp.startedAt)} 开始", style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = { showStop = true }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                        Text("停止跑团")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    var cExp by remember { mutableStateOf(false) }
                    var mExp by remember { mutableStateOf(false) }
                    TextButton(onClick = { cExp = true }) { Text("＋ 玩家卡") }
                    DropdownMenu(expanded = cExp, onDismissRequest = { cExp = false }) {
                        cards.forEach { c -> DropdownMenuItem(text = { Text(c.displayName()) },
                            onClick = { vm.addCombatant(c); cExp = false }) }
                    }
                    TextButton(onClick = { mExp = true }) { Text("＋ 怪物卡") }
                    DropdownMenu(expanded = mExp, onDismissRequest = { mExp = false }) {
                        monsters.forEach { m -> DropdownMenuItem(text = { Text(m.name) },
                            onClick = { vm.addMonsterCombatant(m); mExp = false }) }
                    }
                }
            }

            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { vm.rollInitiative() }) { Text("掷先攻并排序") }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { vm.nextTurn() }) { Text("下一回合") }
                }
                if (kp.combatants.isNotEmpty()) Text("当前回合：${kp.combatants.getOrNull(kp.turn)?.name ?: "—"}", fontWeight = FontWeight.Bold)
                kp.combatants.forEachIndexed { i, c ->
                    val isTurn = i == kp.turn
                    Card(Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        colors = CardDefaults.cardColors(containerColor = if (isTurn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${if (isTurn) "▶ " else ""}${c.name}${if (c.isMonster) "（怪物）" else ""}", fontWeight = FontWeight.Bold)
                                Text("HP ${c.hp}/${c.maxHp} · 先攻 ${c.initiative}", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { selected = c.uuid }) { Text("选中") }
                            TextButton(onClick = { vm.removeCombatant(c.uuid) }) { Text("移出") }
                        }
                    }
                }
            }

            selected?.let { uuid ->
                val c = kp.combatants.firstOrNull { it.uuid == uuid }
                if (c != null) {
                    val rid = c.card?.ruleset ?: c.monster?.ruleset ?: RulesetId.COC7
                    val fields = StateEngine.stateFields(rid)
                    Panel {
                        Text("状态增减 · ${c.name}", fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            fields.forEach { f -> FilterChip(selected = field == f, onClick = { field = f },
                                label = { Text(StateEngine.fieldLabel(f)) }) }
                            if (field !in fields) field = "hp"
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(selected = kind == StateChangeKind.FIXED, onClick = { kind = StateChangeKind.FIXED }, label = { Text("固定值") })
                            FilterChip(selected = kind == StateChangeKind.DICE, onClick = { kind = StateChangeKind.DICE }, label = { Text("骰式") })
                        }
                        OutlinedTextField(value = amount, onValueChange = { amount = it },
                            label = { Text(if (kind == StateChangeKind.DICE) "骰式，如 1d6 / 2d6+1" else "增减量（HP 填正数表示扣除）") }, singleLine = true)
                        OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注（成功/失败事件）") }, singleLine = true)
                        Text("规则联动（护甲减伤、抗性、死亡豁免等）用状态标记与备注兜底，首期不自动结算。",
                            style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                vm.applyChange(uuid, field, kind, amount.toIntOrNull() ?: 0, amount, note)
                            }) { Text("应用增减") }
                            OutlinedButton(onClick = { vm.undoChange() }) { Text("撤销上一步") }
                        }
                        Text("本团流水 ${kp.changes.size} 条", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Panel {
                Text("KP 暗骰", fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = darkDice, onValueChange = { darkDice = it }, modifier = Modifier.weight(1f), singleLine = true)
                    Button(onClick = { vm.rollHidden(darkDice) }) { Text("暗骰") }
                }
                logs.filter { it.hidden }.take(5).forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${CardMerge.fmt(l.at)} 暗骰 · 已打码", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { vm.revealLog(l.id) }) { Text("揭示") }
                    }
                }
            }
        }

        ready?.let { text ->
            Panel {
                Text("本团结算已完成（已落本地库）", fontWeight = FontWeight.Bold)
                Text("导出文件含本团全部角色卡 + outcome，玩家导入时若 uuid 一致会询问覆盖，覆盖前自动备份进时间线。",
                    style = MaterialTheme.typography.bodySmall)
                Button(onClick = { exportText = text; exportLauncher.launch("跑团结算_${CardMerge.fmt(System.currentTimeMillis()).replace(":", "")}.json"); vm.consumeExport() }) {
                    Text("导出本团角色记录卡")
                }
                TextButton(onClick = { vm.consumeExport() }) { Text("暂不导出（之后可从库补导）") }
            }
        }
    }

    if (showStop) {
        AlertDialog(
            onDismissRequest = { showStop = false },
            title = { Text("停止跑团 · 结算落库") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("选择本次记录状态（会写进导出卡的 outcome，决定玩家侧时间线涂色是否闭合）：")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = outcome == SessionOutcome.PAUSED, onClick = { outcome = SessionOutcome.PAUSED }, label = { Text("记录暂停") })
                        FilterChip(selected = outcome == SessionOutcome.COMPLETED, onClick = { outcome = SessionOutcome.COMPLETED }, label = { Text("结团") })
                    }
                    Text("必结算：生成会话快照并更新本机角色库；导出为可选，可稍后补导。", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { vm.stopKp(outcome); showStop = false }) { Text("结算并继续") } },
            dismissButton = { TextButton(onClick = { showStop = false }) { Text("取消") } }
        )
    }
}
