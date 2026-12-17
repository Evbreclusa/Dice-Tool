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

/** KP 台：先选模组存档，再进该团操作台（角色卡盒 / 敌人卡盒 / 战斗盘 / 判定卡） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KpScreen(vm: AppViewModel) {
    val archive by vm.currentArchive.collectAsState()
    val archives by vm.archives.collectAsState()
    val modules by vm.modules.collectAsState()
    val avatarMap by vm.avatarMap.collectAsState()
    val ready by vm.exportReady.collectAsState()
    var showStop by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf(SessionOutcome.PAUSED) }
    var exportText by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.writeUri(it, exportText) }
    }

    if (archive == null) {
        Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())) {
            SectionTitle("KP 操作台 · 模组存档")
            Text("单机线下、无联网。存档会标记「跑团中 / 停团」，点进去即进入该团的 KP 操作台。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            Panel {
                var pick by remember { mutableStateOf<String?>(null) }
                Text("新建存档 · 选择模组（可选）", fontWeight = FontWeight.Bold, color = Palette.Brass)
                ChipFlow {
                    modules.take(10).forEach { m -> PickChip(m.title, pick == m.uuid) { pick = m.uuid } }
                    PickChip("自由团", pick == null) { pick = null }
                }
                Button(onClick = { vm.createArchive(pick) },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                    Text("＋ 创建存档并进入")
                }
            }
            SectionTitle("存档列表")
            Panel {
                WideTable(listOf(Col("模组 / 存档", 180.dp), Col("状态", 90.dp), Col("角色", 60.dp),
                    Col("敌人", 60.dp), Col("操作", 170.dp)), archives.size) { c, r ->
                    val a = archives[r]
                    when (c) {
                        0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                            a.moduleUuid?.let { Avatar(avatarMap[it] ?: "", 28.dp, a.moduleTitle) }
                            Text(a.moduleTitle.ifBlank { "自由团" }, style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                        }
                        1 -> WText(a.stateLabel(), color = if (a.state == "running") Palette.Brass else Palette.Muted)
                        2 -> WText("${a.characterUuids.size}")
                        3 -> WText("${a.enemyUuids.size}")
                        4 -> Row {
                            TextButton(onClick = {
                                if (a.state == "running") vm.openArchive(a.id) else vm.resumeArchive(a.id)
                            }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) {
                                Text(if (a.state == "running") "进入" else "续团")
                            }
                            TextButton(onClick = { vm.deleteArchive(a.id) },
                                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("删除") }
                        }
                    }
                }
                if (archives.isEmpty()) Text("暂无存档", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            ready?.let { text ->
                SectionTitle("本团结算")
                Panel {
                    Text("已落本地库。导出文件含本团全部角色卡 + outcome，玩家导入即按 uuid 询问覆盖并写时间线。",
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
        }
        return
    }

    val a = archive!!
    OperationDesk(vm, a, avatarMap, showStop, { showStop = it }, outcome, { outcome = it })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OperationDesk(vm: AppViewModel, a: KpArchive, avatarMap: Map<String, String>,
                          showStop: Boolean, setShowStop: (Boolean) -> Unit,
                          outcome: SessionOutcome, setOutcome: (SessionOutcome) -> Unit) {
    val characters by vm.characters.collectAsState()
    val monsters by vm.monsters.collectAsState()
    val enemies by vm.enemies.collectAsState()
    val logs by vm.logs.collectAsState()
    val myEnemies = enemies.filter { it.archiveId == a.id }
    var selectedCheck by remember { mutableStateOf<Triple<String, String, CheckDescriptor>?>(null) }
    var readCard by remember { mutableStateOf<String?>(null) }
    var editEnemy by remember { mutableStateOf<String?>(null) }
    var createEnemy by remember { mutableStateOf(false) }
    var finishCombat by remember { mutableStateOf(false) }
    var judgePage by remember { mutableStateOf("判定页") }
    var rawDice by remember { mutableStateOf("1d100") }
    var diffKey by remember { mutableStateOf("regular") }
    var advantage by remember { mutableStateOf(0) }
    var dcText by remember { mutableStateOf("10") }
    var lastOutcome by remember { mutableStateOf<Pair<RollResult, CheckOutcome>?>(null) }
    val combatants = vm.combatants(a)

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())) {
        SectionTitle("KP 操作台 · ${a.moduleTitle.ifBlank { "自由团" }}")
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${a.stateLabel()} · ${CardMerge.fmt(a.startedAt)} 开始",
                        fontWeight = FontWeight.Bold, color = Palette.Brass)
                    Text("角色 ${a.characterUuids.size} · 敌人 ${a.enemyUuids.size} · 战斗 ${a.combatUuids.size}",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                TextButton(onClick = { vm.openArchive(null) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("返回存档") }
            }
            Button(onClick = { setShowStop(true) },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Error, contentColor = Palette.Ink)) {
                Text("停止跑团 · 结算落库")
            }
        }

        // 1 角色卡盒
        SectionTitle("角色卡盒")
        Panel {
            Text("点卡片打开可读卡（只读，仅状态值可改；卡面可点属性/技能送往判定卡）",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            ChipFlow {
                characters.take(10).forEach { c -> PickChip(c.displayName(), c.uuid in a.characterUuids) {
                    if (c.uuid in a.characterUuids) vm.removeCharacterFromBox(c.uuid) else vm.addCharacterToBox(c.uuid)
                } }
            }
            WideTable(listOf(Col("角色", 160.dp), Col("HP", 80.dp), Col("状态", 120.dp), Col("操作", 100.dp)),
                a.characterUuids.size) { c, r ->
                val uuid = a.characterUuids[r]
                val card = characters.firstOrNull { it.uuid == uuid }
                when (c) {
                    0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(avatarMap[uuid] ?: "", 28.dp, card?.displayName() ?: "")
                        Text(card?.displayName() ?: uuid.take(6), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                    }
                    1 -> WText("${a.currentValues["$uuid:hp"] ?: card?.current?.get("hp") ?: 0}")
                    2 -> WText((a.combatStatus[uuid] ?: emptyList()).joinToString("、").ifBlank { "—" }, color = Palette.Muted)
                    3 -> Row {
                        TextButton(onClick = { readCard = uuid },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("可读卡") }
                    }
                }
            }
        }

        // 2 敌人卡盒
        SectionTitle("敌人卡盒")
        Panel {
            Text("敌人是模板生成的独立实例，属性可改；死亡只是标记，销毁需 KP 手动选择。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            Button(onClick = { createEnemy = true },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                Text("＋ 创建敌人")
            }
            WideTable(listOf(Col("敌人", 160.dp), Col("HP", 80.dp), Col("状态", 120.dp), Col("操作", 160.dp)),
                myEnemies.size) { c, r ->
                val e = myEnemies[r]
                when (c) {
                    0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(avatarMap[e.templateUuid ?: ""] ?: "", 28.dp, e.name)
                        Text(e.name + if (e.archived) "（归档只读）" else "", style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                    }
                    1 -> WText("${a.currentValues["${e.uuid}:hp"] ?: e.hp()}/${e.maxHp()}")
                    2 -> WText(e.status.joinToString("、").ifBlank { "—" }, color = if (e.dead) Palette.Error else Palette.Muted)
                    3 -> Row {
                        TextButton(onClick = { editEnemy = e.uuid },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("可读卡") }
                        TextButton(onClick = { vm.destroyEnemy(e.uuid) },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("销毁") }
                    }
                }
            }
            if (myEnemies.isEmpty()) Text("暂无敌人，点上方创建。", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }

        // 3 战斗操作盘
        SectionTitle("战斗操作盘")
        Panel {
            Text("从两个卡盒选入本场战斗；全选角色即 PVP（不加阵营、不自动裁决）。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            ChipFlow {
                (a.characterUuids + a.enemyUuids).forEach { uuid ->
                    val name = characters.firstOrNull { it.uuid == uuid }?.displayName()
                        ?: myEnemies.firstOrNull { it.uuid == uuid }?.name ?: uuid.take(6)
                    PickChip(name, uuid in a.combatUuids) {
                        if (uuid in a.combatUuids) vm.removeFromCombat(uuid) else vm.addToCombat(uuid)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { vm.rollInitiative() },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("掷先攻并排序") }
                OutlinedButton(onClick = { vm.nextTurn() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment)) { Text("下一回合") }
                OutlinedButton(onClick = { finishCombat = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment)) { Text("战斗结束") }
            }
            WideTable(listOf(Col("参战", 160.dp), Col("HP", 90.dp), Col("先攻", 70.dp),
                Col("状态", 150.dp), Col("选中", 80.dp)), combatants.size,
                highlightRow = { it == a.turn }) { c, r ->
                val x = combatants[r]
                when (c) {
                    0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(avatarMap[x.uuid] ?: "", 26.dp, x.name)
                        Text("${if (r == a.turn) "▶ " else ""}${x.name}${if (x.isEnemy) "（敌人）" else ""}",
                            style = MaterialTheme.typography.bodySmall, color = if (r == a.turn) Palette.Brass else Palette.Parchment)
                    }
                    1 -> WText("${x.hp}/${x.maxHp}", color = if (x.hp <= 0) Palette.Error else Palette.Parchment)
                    2 -> WText("${x.initiative}", color = Palette.Muted)
                    3 -> WText(x.status.joinToString("、").ifBlank { "—" }, color = Palette.Muted)
                    4 -> TextButton(onClick = { readCard = x.uuid },
                        colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("状态") }
                }
            }
            if (combatants.isEmpty()) Text("尚未选入参战对象", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            // 状态增减（行内）
            var field by remember { mutableStateOf("hp") }
            var kind by remember { mutableStateOf(StateChangeKind.FIXED) }
            var amount by remember { mutableStateOf("3") }
            var note by remember { mutableStateOf("") }
            ChipFlow { StateEngine.stateFields(a.ruleset).forEach { f ->
                PickChip(StateEngine.fieldLabel(f), field == f) { field = f } } }
            ChipFlow {
                PickChip("固定值", kind == StateChangeKind.FIXED) { kind = StateChangeKind.FIXED }
                PickChip("骰式", kind == StateChangeKind.DICE) { kind = StateChangeKind.DICE }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FieldBox(amount, { amount = it }, Modifier.weight(1f),
                    label = if (kind == StateChangeKind.DICE) "骰式，如 1d6" else "增减量（HP 正数=扣除）",
                    numeric = kind == StateChangeKind.FIXED)
                FieldBox(note, { note = it }, Modifier.weight(1f), label = "事件备注")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val target = combatants.getOrNull(a.turn)?.uuid
                Button(onClick = { target?.let { vm.applyChange(it, field, kind, amount.toIntOrNull() ?: 0, amount, note) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("应用到当前回合") }
                OutlinedButton(onClick = { vm.undoChange() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment)) { Text("撤销") }
            }
            Text("规则联动（护甲减伤、抗性等）用状态标记与备注兜底，首期不自动结算。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            a.changes.takeLast(5).reversed().forEach { ch ->
                Text("${CardMerge.fmt(ch.at)} · ${StateEngine.fieldLabel(ch.field)} ${ch.amount}（${ch.kind.name}）${ch.note}",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }

        // 4 判定卡片（选暗骰时整卡变「暗头卡片」）
        val hidden = judgePage == "暗骰页"
        SectionTitle(if (hidden) "暗头卡片 · 暗骰" else "判定卡片 · 判定页")
        Panel(dark = hidden) {
            if (hidden) Text("【暗】本卡投掷与鉴定日志均属暗骰，结果默认打码；揭示后可再隐藏。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
            ChipFlow {
                PickChip("判定页", judgePage == "判定页") { judgePage = "判定页" }
                PickChip("暗骰页", judgePage == "暗骰页") { judgePage = "暗骰页" }
            }
            selectedCheck?.let { (uuid, name, desc) ->
                Panel {
                    Text("当前判定项：$name · ${desc.fieldLabel}（${desc.baseValue}）",
                        fontWeight = FontWeight.Bold, color = Palette.Brass)
                    ChipFlow { Ruleset.of(desc.ruleset).difficulties().forEach { df ->
                        PickChip(df.label, diffKey == df.key) { diffKey = df.key } } }
                    if (desc.ruleset == RulesetId.DND5E)
                        FieldBox(dcText, { dcText = it }, Modifier.width(110.dp), label = "DC", numeric = true)
                    ChipFlow { (-2..2).forEach { v -> PickChip("档位 $v", advantage == v) { advantage = v } } }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = {
                            lastOutcome = vm.performCheck(desc, diffKey, advantage, dcText.toIntOrNull(),
                                uuid, name, hidden, a.id)
                        }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                            Text(if (hidden) "暗骰" else "投掷")
                        }
                        TextButton(onClick = { selectedCheck = null; lastOutcome = null },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("清除判定项") }
                    }
                }
            } ?: Text("未选判定项：可在角色/敌人可读卡面点属性或技能，或直接用下方投掷骰式（日志只记时间与结果）。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FieldBox(rawDice, { rawDice = it }, Modifier.weight(1f), label = "投掷骰式")
                Button(onClick = {
                    if (selectedCheck == null) vm.rollRaw(a.id, rawDice, hidden)
                    else selectedCheck?.let { (uuid, name, desc) ->
                        lastOutcome = vm.performCheck(desc, diffKey, advantage, dcText.toIntOrNull(),
                            uuid, name, hidden, a.id)
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                    Text(if (hidden) "暗骰" else "投掷")
                }
            }
            if (!hidden) lastOutcome?.let { (r, o) ->
                Text("${r.expression} → ${r.total} · ${if (o.success) "达成" else "未达成"} · ${o.grade}",
                    fontWeight = FontWeight.Bold, color = Palette.Brass)
                Text(o.detail, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            Text(if (hidden) "鉴定日志 · 暗头卡片（本存档）" else "鉴定日志 · 判定页（本存档）",
                style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
            val mine = logs.filter { it.archiveId == a.id &&
                    (if (hidden) (it.secret || it.hidden) else !(it.secret || it.hidden)) }.take(40)
            if (mine.isEmpty()) Text("暂无记录", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            mine.forEach { l -> LogRow(l, vm); HorizontalDivider(color = Palette.Brass.copy(alpha = 0.10f)) }
        }
        Spacer(Modifier.height(16.dp))
    }

    // 可读卡（角色只读 / 敌人可编辑），卡面可点判定项
    readCard?.let { uuid ->
        val card = characters.firstOrNull { it.uuid == uuid }
        val enemy = myEnemies.firstOrNull { it.uuid == uuid }
        if (card != null) ReadOnlyCard(vm, a, card, avatarMap,
            onCheck = { d -> selectedCheck = Triple(uuid, card.displayName(), d) },
            onDismiss = { readCard = null })
        else if (enemy != null) EnemyReadCard(vm, a, enemy,
            onCheck = { d -> selectedCheck = Triple(uuid, enemy.name, d) },
            onDismiss = { readCard = null })
    }

    // 创建敌人小窗口
    if (createEnemy) {
        var name by remember { mutableStateOf("") }
        var template by remember { mutableStateOf<MonsterCard?>(null) }
        AppDialog(onDismiss = { createEnemy = false }, title = "创建敌人") {
            Text("可选导入敌人卡库模板后修改数值，也可现场创建；创建后加入敌人卡盒，模板不受影响。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            ChipFlow {
                PickChip("现场创建", template == null) { template = null }
                monsters.take(10).forEach { m -> PickChip(m.name, template?.uuid == m.uuid) { template = m } }
            }
            FieldBox(name, { name = it }, Modifier.fillMaxWidth(), label = "名称（留空自动编号）")
            Button(onClick = { vm.createEnemy(a.id, template, name); createEnemy = false },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("创建并加入卡盒") }
        }
    }

    // 战斗结束状态标记
    if (finishCombat) {
        val marks = remember { mutableStateMapOf<String, List<String>>() }
        LaunchedEffect(Unit) { combatants.forEach { marks[it.uuid] = a.combatStatus[it.uuid] ?: emptyList() } }
        AppDialog(onDismiss = { finishCombat = false }, title = "战斗结束 · 状态标记") {
            Text("KP 手动给敌我双方勾状态，不选则没有；清单按规则集切换。死亡只是标记，销毁到敌人卡盒手动执行。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            combatants.forEach { x ->
                Text(x.name, fontWeight = FontWeight.Bold, color = Palette.Brass)
                ChipFlow { CombatStatus.of(a.ruleset).forEach { s ->
                    val on = s in (marks[x.uuid] ?: emptyList())
                    PickChip(s, on) {
                        val l = (marks[x.uuid] ?: emptyList()).toMutableList()
                        if (on) l.remove(s) else l.add(s); marks[x.uuid] = l
                    }
                } }
            }
            Button(onClick = { vm.finishCombat(marks.toMap()); finishCombat = false },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("记录状态") }
        }
    }

    // 停止跑团结算
    if (showStop) {
        AlertDialog(
            onDismissRequest = { setShowStop(false) },
            containerColor = Palette.PanelBg,
            titleContentColor = Palette.Brass,
            textContentColor = Palette.Parchment,
            title = { Text("停止跑团 · 结算落库", fontWeight = FontWeight.Bold, color = Palette.Brass) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("选择本次记录状态（写进导出卡的 outcome，决定玩家侧时间线涂色是否闭合）：",
                        color = Palette.Parchment)
                    ChipFlow {
                        PickChip("记录暂停", outcome == SessionOutcome.PAUSED) { setOutcome(SessionOutcome.PAUSED) }
                        PickChip("结团", outcome == SessionOutcome.COMPLETED) { setOutcome(SessionOutcome.COMPLETED) }
                    }
                    Text("必结算：生成会话快照并更新本机角色库；导出可选，可稍后补导。",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.stopArchive(outcome); setShowStop(false) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("结算并继续") }
            },
            dismissButton = {
                TextButton(onClick = { setShowStop(false) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("取消") }
            }
        )
    }
}

/** 角色可读卡：只读，仅状态当前值可改；卡面点属性/技能送往判定卡 */
@Composable
private fun ReadOnlyCard(vm: AppViewModel, a: KpArchive, card: CharacterCard,
                         avatarMap: Map<String, String>, onCheck: (CheckDescriptor) -> Unit,
                         onDismiss: () -> Unit) {
    val rules = Ruleset.of(card.ruleset)
    AppDialog(onDismiss = onDismiss, title = "只读卡 · ${card.displayName()}") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(avatarMap[card.uuid] ?: "", 56.dp, card.displayName())
            Text("${card.ruleset.label} · ${card.meta.occupation}", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        Text("只读 · 仅状态当前值与状态标记可改", fontWeight = FontWeight.Bold, color = Palette.Brass)
        WideTable(listOf(Col("属性", 110.dp), Col("值", 80.dp), Col("判定", 60.dp)),
            rules.attributeKeys().size) { c, r ->
            val k = rules.attributeKeys()[r]
            val v = card.attributes[k] ?: 0
            when (c) {
                0 -> WText(rules.attributeLabel(k))
                1 -> WText("$v", bold = true)
                2 -> TextButton(onClick = { onCheck(CheckDescriptor(card.ruleset, k, rules.attributeLabel(k),
                    FieldType.ATTRIBUTE, v, "1d100")) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("判定") }
            }
        }
        SectionTitle("技能 / 判定项（点名称送往判定卡）")
        ChipFlow { card.skills.keys.take(40).forEach { k ->
            PickChip(k, false) { onCheck(CheckDescriptor(card.ruleset, k, k, FieldType.SKILL,
                card.skills[k] ?: 0, "1d100")) }
        } }
        SectionTitle("状态当前值（可改，只落本存档）")
        StateEngine.stateFields(card.ruleset).forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(StateEngine.fieldLabel(f), Modifier.width(100.dp),
                    style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                val v = a.currentValues["${card.uuid}:$f"] ?: card.current[f] ?: 0
                IntFieldBox(v, { vm.setCombatantValue(card.uuid, f, it) }, Modifier.width(90.dp))
            }
        }
    }
}

/** 敌人可读卡：属性等可修改（实例，不碰模板），可标记状态与销毁 */
@Composable
private fun EnemyReadCard(vm: AppViewModel, a: KpArchive, e: EnemyInstance,
                          onCheck: (CheckDescriptor) -> Unit, onDismiss: () -> Unit) {
    var name by remember(e.uuid) { mutableStateOf(e.name) }
    var hp by remember(e.uuid) { mutableStateOf((a.currentValues["${e.uuid}:hp"] ?: e.hp()).toString()) }
    var damage by remember(e.uuid) { mutableStateOf(e.damage) }
    var armor by remember(e.uuid) { mutableStateOf(e.armor) }
    var status by remember(e.uuid) { mutableStateOf(e.status.toMutableList()) }
    val save: () -> Unit = {
        if (!e.archived) {
            val v = hp.toIntOrNull() ?: e.hp()
            vm.updateEnemy(e.copy(name = name, damage = damage, armor = armor,
                current = (e.current + ("hp" to v)).toMutableMap() as MutableMap<String, Int>,
                status = status, dead = status.contains("死亡")))
            vm.setCombatantValue(e.uuid, "hp", v)
        }
    }
    val saveRef = rememberUpdatedState(save)
    DisposableEffect(e.uuid) { onDispose { saveRef.value() } }
    AppDialog(onDismiss = onDismiss, title = "敌人可读卡 · ${e.name}") {
        if (e.archived) Text("已归档只读", fontWeight = FontWeight.Bold, color = Palette.Error)
        Text("改动只作用于该实例，不影响敌人模板卡。", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        FieldBox(name, { name = it }, Modifier.fillMaxWidth(), label = "名称", enabled = !e.archived)
        Row {
            FieldBox(hp, { hp = it }, Modifier.weight(1f), label = "当前 HP", numeric = true, enabled = !e.archived)
            FieldBox(damage, { damage = it }, Modifier.weight(1f), label = "伤害", enabled = !e.archived)
        }
        FieldBox(armor, { armor = it }, Modifier.fillMaxWidth(), label = "护甲", enabled = !e.archived)
        SectionTitle("判定项（点名称送往判定卡）")
        WideTable(listOf(Col("名称", 150.dp), Col("数值", 90.dp), Col("判定", 60.dp)), e.checkItems.size) { c, r ->
            val k = e.checkItems.keys.toList()[r]
            when (c) {
                0 -> WText(k)
                1 -> WText("${e.checkItems[k] ?: 0}", bold = true)
                2 -> TextButton(onClick = { onCheck(CheckDescriptor(e.ruleset, k, k, FieldType.SKILL,
                    e.checkItems[k] ?: 0, if (e.ruleset == RulesetId.COC7) "1d100" else "1d20")) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("判定") }
            }
        }
        SectionTitle("状态标记（死亡不销毁）")
        ChipFlow { CombatStatus.of(e.ruleset).forEach { s ->
            val on = s in status
            PickChip(s, on) {
                val l = status.toMutableList(); if (on) l.remove(s) else l.add(s); status = l
            }
        } }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { save(); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("保存实例") }
            TextButton(onClick = { vm.destroyEnemy(e.uuid); onDismiss() },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("销毁敌人") }
        }
    }
}
