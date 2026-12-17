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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.core.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharactersScreen(vm: AppViewModel) {
    val cards by vm.characters.collectAsState()
    val relations by vm.relations.collectAsState()
    val modules by vm.modules.collectAsState()
    var selected by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var exportText by remember { mutableStateOf("") }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.readUri(it)?.let { t -> vm.previewImport(t) } }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.writeUri(it, exportText) }
    }
    val card = cards.firstOrNull { it.uuid == selected }

    if (card == null) {
        Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("角色卡库")
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }) { Text("导入") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showCreate = true }, modifier = Modifier.weight(1f)) { Text("新建角色卡") }
                OutlinedButton(onClick = { exportText = vm.exportBundleText(); exportLauncher.launch("跑团库整体备份.json") }) { Text("整库导出") }
            }
            if (cards.isEmpty()) Text("还没有角色卡，点「新建角色卡」按 COC7 / DND5e 模板创建。")
            cards.forEach { c ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.displayName(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${c.ruleset.label} · HP ${c.current["hp"] ?: Ruleset.of(c.ruleset).derivedValue(c, "hp_max")} · rev ${c.baseRevision}",
                                style = MaterialTheme.typography.bodySmall)
                            val tags = TagEngine.characterTags(c, relations, modules)
                            if (tags.isNotEmpty()) Text(tags.joinToString(" ") { it.name }, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { selected = c.uuid }) { Text("打开") }
                    }
                }
            }
        }
        if (showCreate) CreateCardDialog(vm, onDone = { showCreate = false })
    } else {
        CharacterDetail(vm, card, onBack = { selected = null },
            onExport = { text, name -> exportText = text; exportLauncher.launch(name) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateCardDialog(vm: AppViewModel, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var ruleset by remember { mutableStateOf(RulesetId.COC7) }
    var random by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("按标准模板新建") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("角色名") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RulesetId.values().forEach { r ->
                        FilterChip(selected = ruleset == r, onClick = { ruleset = r }, label = { Text(r.label.take(6)) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = random, onCheckedChange = { random = it })
                    Text("随机掷属性（COC 骰式 / DND 4d6kh3）")
                }
                Text("派生值由模板公式自动计算，创建后仍可手动覆写。", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { vm.newCard(ruleset, name.ifBlank { "新角色" }, random); onDone() }) { Text("创建") } },
        dismissButton = { TextButton(onClick = onDone) { Text("取消") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterDetail(vm: AppViewModel, card: CharacterCard, onBack: () -> Unit,
                            onExport: (String, String) -> Unit) {
    val rules = Ruleset.of(card.ruleset)
    val derived = rules.effectiveDerived(card)
    val descriptors = rules.descriptors(card)
    val relations by vm.relations.collectAsState()
    val modules by vm.modules.collectAsState()
    var diffKey by remember { mutableStateOf(rules.difficulties().first().key) }
    var advantage by remember { mutableStateOf(0) }
    var dcText by remember { mutableStateOf("10") }
    var chosen by remember { mutableStateOf<CheckDescriptor?>(null) }
    var outcome by remember { mutableStateOf<Pair<RollResult, CheckOutcome>?>(null) }
    val segments = vm.timelineSegments(card.uuid)
    val nodes by vm.timeline.collectAsState()
    val myNodes = nodes.filter { it.cardUuid == card.uuid }

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← 返回") }
            Text(card.displayName(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Text("${card.ruleset.label} · rev ${card.baseRevision} · uuid ${card.uuid.take(8)}",
            style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onExport(vm.exportCard(card), "${card.displayName()}.json") }) { Text("导出此卡") }
            TextButton(onClick = { vm.deleteCard(card); onBack() }) { Text("删除") }
        }

        SectionTitle("核心属性（自动计算已生效）")
        rules.attributeKeys().forEach { k ->
            NumberField(rules.attributeLabel(k), card.attributes[k] ?: 0,
                { v -> vm.updateAttribute(card, k, v) }, ruleset = card.ruleset, hintKey = k)
        }
        if (card.ruleset == RulesetId.DND5E) {
            NumberField("等级", card.attributes["level"] ?: 1, { v -> vm.updateAttribute(card, "level", v) },
                ruleset = card.ruleset, hintKey = "prof")
        }

        SectionTitle("派生值（公式可见，点数值可手动覆写）")
        derived.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { d ->
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            HintButton(card.ruleset, d.key)
                        }
                        TextButton(onClick = { vm.toggleOverride(card, d.key, d.value) }) {
                            Text("${d.value}${if (d.formula == "手动覆写") "（覆写）" else ""}", fontWeight = FontWeight.Bold)
                        }
                        Text(d.formula, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        SectionTitle("当前状态（只改 current，不写覆写表）")
        StateEngine.stateFields(card.ruleset).forEach { f ->
            NumberField(StateEngine.fieldLabel(f), card.current[f] ?: 0, { v ->
                val c = card.copy(current = card.current.toMutableMap()); c.current[f] = v; vm.saveCard(c)
            })
        }

        SectionTitle("技能 / 条目（点击选中进行检定）")
        val items = descriptors.filter { it.fieldType == FieldType.SKILL || it.fieldType == FieldType.SAVE }
        items.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { d ->
                    OutlinedButton(onClick = { chosen = d; outcome = null }, modifier = Modifier.weight(1f)) {
                        Column {
                            Text(d.fieldLabel, style = MaterialTheme.typography.bodySmall)
                            Text("${d.baseValue}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        chosen?.let { d ->
            Panel {
                Text("检定抽屉 · ${d.fieldLabel}（${d.baseValue}）", fontWeight = FontWeight.Bold)
                Text(rules.difficulties().joinToString(" / ") { it.label }, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    rules.difficulties().forEach { df ->
                        FilterChip(selected = diffKey == df.key, onClick = { diffKey = df.key }, label = { Text(df.label) })
                    }
                }
                if (card.ruleset == RulesetId.DND5E) {
                    OutlinedTextField(value = dcText, onValueChange = { dcText = it }, label = { Text("DC") },
                        modifier = Modifier.width(120.dp), singleLine = true)
                }
                Text("优劣势档位：$advantage（COC 奖惩骰 / DND 优势劣势自动翻译）", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (-2..2).forEach { a -> OutlinedButton(onClick = { advantage = a }) { Text("$a") } }
                }
                Button(onClick = { outcome = vm.performCheck(card, d, diffKey, advantage, dcText.toIntOrNull()) }) {
                    Text("掷骰判定")
                }
                outcome?.let { (r, o) ->
                    Text("${r.expression} → ${r.detail}", fontWeight = FontWeight.Bold)
                    Text("${if (o.success) "达成" else "未达成"} · ${o.grade}", color = MaterialTheme.colorScheme.primary)
                    Text(o.detail, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        SectionTitle("角色时间线")
        if (segments.isEmpty() && myNodes.isEmpty()) Text("暂无跑团记录。导入带跑团记录的卡后会自动生成节点。",
            style = MaterialTheme.typography.bodySmall)
        segments.forEach { s ->
            val color = when {
                s.closed -> MaterialTheme.colorScheme.tertiaryContainer
                s.paused -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            }
            Card(Modifier.fillMaxWidth().padding(vertical = 3.dp), colors = CardDefaults.cardColors(containerColor = color)) {
                Column(Modifier.padding(10.dp)) {
                    Text("${s.moduleTitle.ifBlank { "未命名模组" }} · ${if (s.closed) "已结团（实心收尾）" else if (s.paused) "跑团中·暂停（虚线未闭合）" else "跑团中"}",
                        fontWeight = FontWeight.Bold)
                    Text("${CardMerge.fmt(s.startAt)} ～ ${s.endAt?.let { CardMerge.fmt(it) } ?: "进行中"} · seq ${s.startSeq}",
                        style = MaterialTheme.typography.bodySmall)
                    if (!s.closed && s.moduleUuid != null) {
                        TextButton(onClick = { vm.markModuleCompleted(s.moduleUuid!!) }) { Text("本地标记已结团") }
                    }
                }
            }
        }
        myNodes.sortedByDescending { it.seq }.forEach { n ->
            Text("· ${CardMerge.fmt(n.at)} ${n.label}${if (n.locked) "（锁定）" else ""}",
                style = MaterialTheme.typography.bodySmall)
        }

        SectionTitle("标签")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TagEngine.characterTags(card, relations, modules).forEach { t ->
                TagChip(t.name, t.system, if (t.system) null else { { vm.removeTag("card", card.uuid, t.name) } })
            }
        }
        var tagText by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = tagText, onValueChange = { tagText = it }, label = { Text("自定义标签") },
                modifier = Modifier.weight(1f), singleLine = true)
            TextButton(onClick = { vm.addTag("card", card.uuid, tagText); tagText = "" }) { Text("添加") }
        }
    }
}
