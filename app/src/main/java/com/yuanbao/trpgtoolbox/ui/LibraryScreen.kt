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
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("module" to "模组库", "card" to "角色卡库", "monster" to "怪物卡库").forEach { (k, label) ->
                FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }) { Text("导入") }
            TextButton(onClick = { exportText = vm.exportBundleText(); exportLauncher.launch("跑团库整体备份.json") }) { Text("库整体导出") }
        }
        Text("系统标签由关联自动生成、不可手删；自定义标签可增删改。模组正文为纯文本。",
            style = MaterialTheme.typography.bodySmall)

        when (kind) {
            "module" -> {
                Button(onClick = {
                    val m = ModuleDoc(title = "新模组"); vm.saveModule(m); editingModule = m.uuid
                }) { Text("新建模组（文本）") }
                modules.forEach { m ->
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(m.title, fontWeight = FontWeight.Bold)
                                Text("${m.ruleset.label} · ${m.players} 人 · ${m.duration} · ${m.status}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { editingModule = m.uuid }) { Text("查看") }
                        }
                        val linkedChars = TagEngine.moduleCharacters(m.uuid, relations)
                        val linkedMonsters = TagEngine.moduleMonsters(m.uuid, relations)
                        Text("关联角色：${linkedChars.map { u -> cards.firstOrNull { it.uuid == u }?.displayName() ?: u }.joinToString("、").ifBlank { "无" }}",
                            style = MaterialTheme.typography.bodySmall)
                        Text("出场怪物：${linkedMonsters.map { u -> monsters.firstOrNull { it.uuid == u }?.name ?: u }.joinToString("、").ifBlank { "无" }}",
                            style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            m.customTags.forEach { t -> TagChip(t, false) { vm.removeTag("module", m.uuid, t) } }
                        }
                    }
                }
            }
            "card" -> {
                cards.forEach { c ->
                    Panel {
                        Text(c.displayName(), fontWeight = FontWeight.Bold)
                        val tags = TagEngine.characterTags(c, relations, modules)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            tags.forEach { t -> TagChip(t.name, t.system, if (t.system) null else { { vm.removeTag("card", c.uuid, t.name) } }) }
                        }
                        Text("经历模组：${TagEngine.characterModules(c.uuid, relations).map { u -> modules.firstOrNull { it.uuid == u }?.title ?: u }.joinToString("、").ifBlank { "无" }}",
                            style = MaterialTheme.typography.bodySmall)
                        if (modules.isNotEmpty()) ModuleLinkRow(modules) { m -> vm.linkCharacterToModule(c.uuid, m.uuid) }
                    }
                }
            }
            "monster" -> {
                Button(onClick = {
                    val m = MonsterCard(name = "新怪物"); vm.saveMonster(m); editingMonster = m.uuid
                }) { Text("新建怪物卡") }
                monsters.forEach { m ->
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(m.name, fontWeight = FontWeight.Bold)
                                Text("${m.ruleset.label} · 伤害 ${m.damage} · 护甲 ${m.armor}", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { editingMonster = m.uuid }) { Text("编辑") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TagEngine.monsterTags(m, relations, modules).forEach { t ->
                                TagChip(t.name, t.system, if (t.system) null else { { vm.removeTag("monster", m.uuid, t.name) } })
                            }
                        }
                        if (modules.isNotEmpty()) ModuleLinkRow(modules) { mod -> vm.linkMonsterToModule(m.uuid, mod.uuid) }
                        TextButton(onClick = { vm.deleteMonster(m) }) { Text("删除") }
                    }
                }
            }
        }
    }

    editingModule?.let { id ->
        modules.firstOrNull { it.uuid == id }?.let { m ->
            ModuleEditDialog(vm, m, cards, monsters, relations) { editingModule = null }
        }
    }
    editingMonster?.let { id ->
        monsters.firstOrNull { it.uuid == id }?.let { m -> MonsterEditDialog(vm, m) { editingMonster = null } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModuleLinkRow(modules: List<ModuleDoc>, onPick: (ModuleDoc) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    TextButton(onClick = { expanded = true }) { Text("＋ 关联模组") }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        modules.forEach { m ->
            DropdownMenuItem(text = { Text(m.title) }, onClick = { onPick(m); expanded = false })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModuleEditDialog(vm: AppViewModel, m: ModuleDoc, cards: List<CharacterCard>,
                            monsters: List<MonsterCard>, relations: List<Relation>, onDone: () -> Unit) {
    var title by remember { mutableStateOf(m.title) }
    var body by remember { mutableStateOf(m.body) }
    var players by remember { mutableStateOf(m.players) }
    var duration by remember { mutableStateOf(m.duration) }
    var status by remember { mutableStateOf(m.status) }
    var tag by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("模组（纯文本）") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("标题") }, singleLine = true)
                Row {
                    OutlinedTextField(value = players, onValueChange = { players = it }, label = { Text("人数") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("时长") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("正文 / 章节文本") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp), maxLines = 12)
                Text("状态：$status（结团时由玩家侧导入或本地标记同步）", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("planned" to "未开", "running" to "跑团中", "completed" to "已结团").forEach { (k, label) ->
                        FilterChip(selected = status == k, onClick = { status = k }, label = { Text(label) })
                    }
                }
                Text("自定义标签：${m.customTags.joinToString("、")}", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = tag, onValueChange = { tag = it }, label = { Text("加标签") }, modifier = Modifier.weight(1f), singleLine = true)
                    TextButton(onClick = { vm.addTag("module", m.uuid, tag); tag = "" }) { Text("添加") }
                }
                // 双向跳转索引的反向入口：在模组里挂角色/怪物
                var cExp by remember { mutableStateOf(false) }
                TextButton(onClick = { cExp = true }) { Text("＋ 标记角色经历过本模组") }
                DropdownMenu(expanded = cExp, onDismissRequest = { cExp = false }) {
                    cards.forEach { c -> DropdownMenuItem(text = { Text(c.displayName()) },
                        onClick = { vm.linkCharacterToModule(c.uuid, m.uuid); cExp = false }) }
                }
                var mExp by remember { mutableStateOf(false) }
                TextButton(onClick = { mExp = true }) { Text("＋ 标记怪物在本模组出场") }
                DropdownMenu(expanded = mExp, onDismissRequest = { mExp = false }) {
                    monsters.forEach { mo -> DropdownMenuItem(text = { Text(mo.name) },
                        onClick = { vm.linkMonsterToModule(mo.uuid, m.uuid); mExp = false }) }
                }
                Text("关联角色 ${TagEngine.moduleCharacters(m.uuid, relations).size} · 出场怪物 ${TagEngine.moduleMonsters(m.uuid, relations).size}",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.saveModule(m.copy(title = title, body = body, players = players, duration = duration, status = status)); onDone()
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = { vm.deleteModule(m); onDone() }) { Text("删除") } }
    )
}

@Composable
private fun MonsterEditDialog(vm: AppViewModel, m: MonsterCard, onDone: () -> Unit) {
    var name by remember { mutableStateOf(m.name) }
    var hp by remember { mutableStateOf((m.current["hp"] ?: m.attributes["hp"] ?: 10).toString()) }
    var damage by remember { mutableStateOf(m.damage) }
    var armor by remember { mutableStateOf(m.armor) }
    var notes by remember { mutableStateOf(m.notes) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("怪物卡") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                Row {
                    OutlinedTextField(value = hp, onValueChange = { hp = it }, label = { Text("HP") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = damage, onValueChange = { damage = it }, label = { Text("伤害") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(value = armor, onValueChange = { armor = it }, label = { Text("护甲") }, singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("备注 / 状态") }, maxLines = 4)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val c = m.copy(name = name, damage = damage, armor = armor, notes = notes,
                    current = mutableMapOf("hp" to (hp.toIntOrNull() ?: 10)),
                    attributes = mutableMapOf("hp" to (hp.toIntOrNull() ?: 10)))
                vm.saveMonster(c); onDone()
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("取消") } }
    )
}
