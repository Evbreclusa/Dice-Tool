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
fun LibraryScreen(vm: AppViewModel) {
    val cards by vm.characters.collectAsState()
    val monsters by vm.monsters.collectAsState()
    val modules by vm.modules.collectAsState()
    val relations by vm.relations.collectAsState()
    var kind by remember { mutableStateOf("module") }
    var editingModule by remember { mutableStateOf<String?>(null) }
    var editingMonster by remember { mutableStateOf<String?>(null) }
    var exportText by remember { mutableStateOf("") }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.readUri(it)?.let { t -> vm.previewImport(t) } }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.writeUri(it, exportText) }
    }

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState())) {
        SectionTitle("库 · 三库关联索引")
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("module" to "模组库", "card" to "角色卡库", "monster" to "怪物卡库").forEach { (k, label) ->
                    PickChip(label, kind == k) { kind = k }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink),
                    modifier = Modifier.weight(1f)) { Text("导入") }
                OutlinedButton(onClick = { exportText = vm.exportBundleText(); exportLauncher.launch("命轮投掷_整库备份.json") },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment),
                    modifier = Modifier.weight(1f)) { Text("整库导出") }
            }
            Text("系统标签由关联自动生成、不可手删；点模组名即可建立关联，无需弹窗。模组正文为纯文本。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }

        when (kind) {
            "module" -> {
                SectionTitle("模组库")
                Panel {
                    Button(onClick = { val m = ModuleDoc(title = "新模组"); vm.saveModule(m); editingModule = m.uuid },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                        Text("＋ 新建模组（文本）")
                    }
                    Row { HeaderCell("标题", 1.6f); HeaderCell("规则", 1f); HeaderCell("状态", 0.9f)
                        HeaderCell("角色", 0.6f); HeaderCell("怪物", 0.6f); HeaderCell("", 0.8f) }
                    HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
                    if (modules.isEmpty()) Text("暂无模组", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    modules.forEach { m ->
                        val linkedChars = TagEngine.moduleCharacters(m.uuid, relations)
                        val linkedMonsters = TagEngine.moduleMonsters(m.uuid, relations)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Cell(m.title, 1.6f, bold = true)
                            Cell(m.ruleset.label.take(5), 1f, color = Palette.Muted)
                            Cell(when (m.status) { "completed" -> "已结团"; "running" -> "跑团中"; else -> "未开" }, 0.9f)
                            Cell("${linkedChars.size}", 0.6f)
                            Cell("${linkedMonsters.size}", 0.6f)
                            Box(Modifier.weight(0.8f), contentAlignment = Alignment.CenterEnd) {
                                TextButton(onClick = { editingModule = if (editingModule == m.uuid) null else m.uuid },
                                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) {
                                    Text(if (editingModule == m.uuid) "收起" else "展开")
                                }
                            }
                        }
                        if (linkedChars.isNotEmpty()) Text("关联角色：" + linkedChars.joinToString("、") { u ->
                            cards.firstOrNull { it.uuid == u }?.displayName() ?: u },
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        if (linkedMonsters.isNotEmpty()) Text("出场怪物：" + linkedMonsters.joinToString("、") { u ->
                            monsters.firstOrNull { it.uuid == u }?.name ?: u },
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        if (editingModule == m.uuid) ModuleInlineEdit(vm, m, cards, monsters, relations) { editingModule = null }
                        HorizontalDivider(color = Palette.Brass.copy(alpha = 0.12f))
                    }
                }
            }
            "card" -> {
                SectionTitle("角色卡库")
                Panel {
                    Row { HeaderCell("名称", 1.4f); HeaderCell("规则", 1f); HeaderCell("标签", 2f); HeaderCell("经历模组", 1.4f) }
                    HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
                    if (cards.isEmpty()) Text("暂无角色卡", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    cards.forEach { c ->
                        val tags = TagEngine.characterTags(c, relations, modules)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Cell(c.displayName(), 1.4f, bold = true)
                            Cell(c.ruleset.label.take(5), 1f, color = Palette.Muted)
                            Cell(tags.joinToString("、") { it.name }.ifBlank { "—" }, 2f, color = Palette.Muted)
                            Cell(TagEngine.characterModules(c.uuid, relations).joinToString("、") { u ->
                                modules.firstOrNull { it.uuid == u }?.title ?: u }.ifBlank { "无" }, 1.4f,
                                color = Palette.Muted)
                        }
                        InlineModuleLinks(modules) { mod -> vm.linkCharacterToModule(c.uuid, mod.uuid) }
                        HorizontalDivider(color = Palette.Brass.copy(alpha = 0.12f))
                    }
                }
            }
            "monster" -> {
                SectionTitle("怪物卡库")
                Panel {
                    Button(onClick = { val m = MonsterCard(name = "新怪物"); vm.saveMonster(m); editingMonster = m.uuid },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                        Text("＋ 新建怪物卡")
                    }
                    Row { HeaderCell("名称", 1.4f); HeaderCell("HP", 0.7f); HeaderCell("伤害", 1f)
                        HeaderCell("护甲", 0.8f); HeaderCell("", 0.8f) }
                    HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
                    if (monsters.isEmpty()) Text("暂无怪物卡", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    monsters.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Cell(m.name, 1.4f, bold = true)
                            Cell("${m.current["hp"] ?: m.attributes["hp"] ?: 0}", 0.7f)
                            Cell(m.damage.ifBlank { "—" }, 1f)
                            Cell(m.armor.ifBlank { "—" }, 0.8f)
                            TextButton(onClick = { editingMonster = if (editingMonster == m.uuid) null else m.uuid },
                                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) {
                                Text(if (editingMonster == m.uuid) "收起" else "编辑")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TagEngine.monsterTags(m, relations, modules).forEach { t ->
                                val onRemove: (() -> Unit)? = if (t.system) null else { { vm.removeTag("monster", m.uuid, t.name) } }
                                TagChip(t.name, t.system, onRemove)
                            }
                        }
                        if (editingMonster == m.uuid) {
                            MonsterInlineEdit(vm, m, modules) { editingMonster = null }
                        }
                        HorizontalDivider(color = Palette.Brass.copy(alpha = 0.12f))
                    }
                }
            }
        }
    }
}

/** 行内关联：点一下模组名就建立关系，不弹确认框 */
@Composable
private fun InlineModuleLinks(modules: List<ModuleDoc>, onPick: (ModuleDoc) -> Unit) {
    if (modules.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("＋ 关联模组：", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        modules.take(6).forEach { m -> PickChip(m.title, false) { onPick(m) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModuleInlineEdit(vm: AppViewModel, m: ModuleDoc, cards: List<CharacterCard>,
                             monsters: List<MonsterCard>, relations: List<Relation>, onClose: () -> Unit) {
    var title by remember(m.uuid) { mutableStateOf(m.title) }
    var body by remember(m.uuid) { mutableStateOf(m.body) }
    var players by remember(m.uuid) { mutableStateOf(m.players) }
    var duration by remember(m.uuid) { mutableStateOf(m.duration) }
    var status by remember(m.uuid) { mutableStateOf(m.status) }
    var tag by remember(m.uuid) { mutableStateOf("") }
    Panel {
        Text("编辑模组（就地填写）", fontWeight = FontWeight.Bold, color = Palette.Brass)
        FieldBox(title, { title = it }, Modifier.fillMaxWidth(), label = "标题")
        Row {
            FieldBox(players, { players = it }, Modifier.weight(1f), label = "人数")
            FieldBox(duration, { duration = it }, Modifier.weight(1f), label = "时长")
        }
        FieldBox(body, { body = it }, Modifier.fillMaxWidth(), label = "正文 / 章节文本",
            singleLine = false, maxLines = 10)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("planned" to "未开", "running" to "跑团中", "completed" to "已结团").forEach { (k, label) ->
                PickChip(label, status == k) { status = k }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldBox(tag, { tag = it }, Modifier.weight(1f), label = "自定义标签")
            TextButton(onClick = { vm.addTag("module", m.uuid, tag); tag = "" },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("添加") }
        }
        Text("现有标签：${m.customTags.joinToString("、").ifBlank { "无" }}",
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Text("标记角色经历过本模组", style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            cards.take(6).forEach { c -> PickChip(c.displayName(), false) { vm.linkCharacterToModule(c.uuid, m.uuid) } }
        }
        Text("标记怪物在本模组出场", style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            monsters.take(6).forEach { mo -> PickChip(mo.name, false) { vm.linkMonsterToModule(mo.uuid, m.uuid) } }
        }
        Text("关联角色 ${TagEngine.moduleCharacters(m.uuid, relations).size} · 出场怪物 ${TagEngine.moduleMonsters(m.uuid, relations).size}",
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = {
                vm.saveModule(m.copy(title = title, body = body, players = players, duration = duration, status = status))
                onClose()
            }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink),
                modifier = Modifier.weight(1f)) { Text("保存") }
            OutlinedButton(onClick = onClose,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment)) { Text("收起") }
        }
        TextButton(onClick = { vm.deleteModule(m); onClose() },
            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("删除模组") }
    }
}

@Composable
private fun MonsterInlineEdit(vm: AppViewModel, m: MonsterCard, modules: List<ModuleDoc>, onClose: () -> Unit) {
    var name by remember(m.uuid) { mutableStateOf(m.name) }
    var hp by remember(m.uuid) { mutableStateOf((m.current["hp"] ?: m.attributes["hp"] ?: 10).toString()) }
    var damage by remember(m.uuid) { mutableStateOf(m.damage) }
    var armor by remember(m.uuid) { mutableStateOf(m.armor) }
    var notes by remember(m.uuid) { mutableStateOf(m.notes) }
    Panel {
        Text("编辑怪物卡（就地填写）", fontWeight = FontWeight.Bold, color = Palette.Brass)
        FieldBox(name, { name = it }, Modifier.fillMaxWidth(), label = "名称")
        Row {
            FieldBox(hp, { hp = it }, Modifier.weight(1f), label = "HP", numeric = true)
            FieldBox(damage, { damage = it }, Modifier.weight(1f), label = "伤害")
        }
        FieldBox(armor, { armor = it }, Modifier.fillMaxWidth(), label = "护甲")
        FieldBox(notes, { notes = it }, Modifier.fillMaxWidth(), label = "备注 / 状态",
            singleLine = false, maxLines = 4)
        InlineModuleLinks(modules) { mod -> vm.linkMonsterToModule(m.uuid, mod.uuid) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = {
                val v = hp.toIntOrNull() ?: 10
                vm.saveMonster(m.copy(name = name, damage = damage, armor = armor, notes = notes,
                    current = mutableMapOf("hp" to v), attributes = mutableMapOf("hp" to v)))
                onClose()
            }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink),
                modifier = Modifier.weight(1f)) { Text("保存") }
            OutlinedButton(onClick = onClose,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment)) { Text("收起") }
        }
        TextButton(onClick = { vm.deleteMonster(m); onClose() },
            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("删除怪物卡") }
    }
}
