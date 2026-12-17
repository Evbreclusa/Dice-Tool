package com.yuanbao.trpgtoolbox.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    val avatarMap by vm.avatarMap.collectAsState()
    var kind by remember { mutableStateOf("module") }
    var editingModule by remember { mutableStateOf<String?>(null) }
    var editingEnemy by remember { mutableStateOf<String?>(null) }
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
            ChipFlow {
                listOf("module" to "模组库", "card" to "角色卡库", "monster" to "敌人卡库").forEach { (k, label) ->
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
            Text("系统标签由关联自动生成、不可手删；点模组名即可建立关联，无需弹窗。模组正文为纯文本，三类卡均可设头像。",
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
                    WideTable(listOf(Col("标题", 160.dp), Col("规则", 110.dp), Col("状态", 90.dp),
                        Col("角色", 60.dp), Col("敌人", 60.dp), Col("操作", 80.dp)), modules.size) { c, r ->
                        val m = modules[r]
                        val linkedChars = TagEngine.moduleCharacters(m.uuid, relations)
                        val linkedMonsters = TagEngine.moduleMonsters(m.uuid, relations)
                        when (c) {
                            0 -> Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Avatar(avatarMap[m.uuid] ?: "", 28.dp, m.title)
                                Text(m.title, style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                            }
                            1 -> WText(m.ruleset.label.take(5), color = Palette.Muted)
                            2 -> WText(when (m.status) { "completed" -> "已结团"; "running" -> "跑团中"; else -> "未开" })
                            3 -> WText("${linkedChars.size}")
                            4 -> WText("${linkedMonsters.size}")
                            5 -> TextButton(onClick = { editingModule = if (editingModule == m.uuid) null else m.uuid },
                                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) {
                                Text(if (editingModule == m.uuid) "收起" else "展开")
                            }
                        }
                    }
                    if (modules.isEmpty()) Text("暂无模组", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    modules.forEach { m ->
                        val linkedChars = TagEngine.moduleCharacters(m.uuid, relations)
                        val linkedMonsters = TagEngine.moduleMonsters(m.uuid, relations)
                        if (linkedChars.isNotEmpty()) Text("关联角色：" + linkedChars.joinToString("、") { u ->
                            cards.firstOrNull { it.uuid == u }?.displayName() ?: u },
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        if (linkedMonsters.isNotEmpty()) Text("出场敌人：" + linkedMonsters.joinToString("、") { u ->
                            monsters.firstOrNull { it.uuid == u }?.name ?: u },
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        if (editingModule == m.uuid) ModuleInlineEdit(vm, m, avatarMap, cards, monsters, relations) { editingModule = null }
                    }
                }
            }
            "card" -> {
                SectionTitle("角色卡库")
                Panel {
                    WideTable(listOf(Col("名称", 150.dp), Col("规则", 100.dp), Col("标签", 240.dp), Col("经历模组", 180.dp)), cards.size) { c, r ->
                        val x = cards[r]
                        val tags = TagEngine.characterTags(x, relations, modules)
                        when (c) {
                            0 -> Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Avatar(avatarMap[x.uuid] ?: "", 28.dp, x.displayName())
                                Text(x.displayName(), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                            }
                            1 -> WText(x.ruleset.label.take(5), color = Palette.Muted)
                            2 -> WText(tags.joinToString("、") { it.name }.ifBlank { "—" }, color = Palette.Muted)
                            3 -> WText(TagEngine.characterModules(x.uuid, relations).joinToString("、") { u ->
                                modules.firstOrNull { it.uuid == u }?.title ?: u }.ifBlank { "无" }, color = Palette.Muted)
                        }
                    }
                    if (cards.isEmpty()) Text("暂无角色卡", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    cards.forEach { x -> InlineModuleLinks(modules) { mod -> vm.linkCharacterToModule(x.uuid, mod.uuid) } }
                }
            }
            "monster" -> {
                SectionTitle("敌人卡库（模板）")
                Panel {
                    Text("敌人卡只是模板：KP 战斗盘导入后由模板生成独属于该模组存档的独立敌人，模板不受影响。",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    Button(onClick = { val m = MonsterCard(name = "新敌人"); vm.saveMonster(m); editingEnemy = m.uuid },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                        Text("＋ 新建敌人模板")
                    }
                    WideTable(listOf(Col("名称", 150.dp), Col("HP", 70.dp), Col("伤害", 110.dp),
                        Col("护甲", 90.dp), Col("操作", 80.dp)), monsters.size) { c, r ->
                        val m = monsters[r]
                        when (c) {
                            0 -> Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Avatar(avatarMap[m.uuid] ?: "", 28.dp, m.name)
                                Text(m.name, style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                            }
                            1 -> WText("${m.current["hp"] ?: m.attributes["hp"] ?: 0}")
                            2 -> WText(m.damage.ifBlank { "—" })
                            3 -> WText(m.armor.ifBlank { "—" })
                            4 -> TextButton(onClick = { editingEnemy = if (editingEnemy == m.uuid) null else m.uuid },
                                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) {
                                Text(if (editingEnemy == m.uuid) "收起" else "编辑")
                            }
                        }
                    }
                    if (monsters.isEmpty()) Text("暂无敌人模板", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    monsters.forEach { m ->
                        ChipFlow {
                            TagEngine.monsterTags(m, relations, modules).forEach { t ->
                                val onRemove: (() -> Unit)? = if (t.system) null else { { vm.removeTag("monster", m.uuid, t.name) } }
                                TagChip(t.name, t.system, onRemove)
                            }
                        }
                        if (editingEnemy == m.uuid) EnemyTemplateEdit(vm, m, avatarMap, modules) { editingEnemy = null }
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
    Text("＋ 关联模组：", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    ChipFlow { modules.take(8).forEach { m -> PickChip(m.title, false) { onPick(m) } } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModuleInlineEdit(vm: AppViewModel, m: ModuleDoc, avatarMap: Map<String, String>,
                             cards: List<CharacterCard>, monsters: List<MonsterCard>,
                             relations: List<Relation>, onClose: () -> Unit) {
    var title by remember(m.uuid) { mutableStateOf(m.title) }
    var body by remember(m.uuid) { mutableStateOf(m.body) }
    var players by remember(m.uuid) { mutableStateOf(m.players) }
    var duration by remember(m.uuid) { mutableStateOf(m.duration) }
    var status by remember(m.uuid) { mutableStateOf(m.status) }
    var tag by remember(m.uuid) { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.setAvatar(it, m.uuid, "module") }
    }
    Panel {
        Text("编辑模组（就地填写）", fontWeight = FontWeight.Bold, color = Palette.Brass)
        Row(verticalAlignment = androidx.compose.ui.Alignment.Top) {
            Column(Modifier.weight(1f)) {
                FieldBox(title, { title = it }, Modifier.fillMaxWidth(), label = "标题")
                Row {
                    FieldBox(players, { players = it }, Modifier.weight(1f), label = "人数")
                    FieldBox(duration, { duration = it }, Modifier.weight(1f), label = "时长")
                }
            }
            PortraitBox(avatarMap[m.uuid] ?: "", title,
                onChange = { pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemove = { vm.removeAvatar(m.uuid, "module") })
        }
        FieldBox(body, { body = it }, Modifier.fillMaxWidth(), label = "正文 / 章节文本",
            singleLine = false, maxLines = 10)
        ChipFlow { listOf("planned" to "未开", "running" to "跑团中", "completed" to "已结团").forEach { (k, label) ->
            PickChip(label, status == k) { status = k } } }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            FieldBox(tag, { tag = it }, Modifier.weight(1f), label = "自定义标签")
            TextButton(onClick = { vm.addTag("module", m.uuid, tag); tag = "" },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("添加") }
        }
        Text("标记角色经历过本模组", style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
        ChipFlow { cards.take(8).forEach { c -> PickChip(c.displayName(), false) { vm.linkCharacterToModule(c.uuid, m.uuid) } } }
        Text("标记敌人在本模组出场", style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
        ChipFlow { monsters.take(8).forEach { mo -> PickChip(mo.name, false) { vm.linkMonsterToModule(mo.uuid, m.uuid) } } }
        Text("关联角色 ${TagEngine.moduleCharacters(m.uuid, relations).size} · 出场敌人 ${TagEngine.moduleMonsters(m.uuid, relations).size}",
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

/** 敌人模板编辑：与人物卡同步优化（宽表、战斗、判定项、武器行、头像） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnemyTemplateEdit(vm: AppViewModel, m: MonsterCard, avatarMap: Map<String, String>,
                              modules: List<ModuleDoc>, onClose: () -> Unit) {
    var name by remember(m.uuid) { mutableStateOf(m.name) }
    var hp by remember(m.uuid) { mutableStateOf((m.current["hp"] ?: m.attributes["hp"] ?: 10).toString()) }
    var damage by remember(m.uuid) { mutableStateOf(m.damage) }
    var armor by remember(m.uuid) { mutableStateOf(m.armor) }
    var notes by remember(m.uuid) { mutableStateOf(m.notes) }
    var checkItems by remember(m.uuid) { mutableStateOf(m.checkItems.toMutableMap()) }
    var weapons by remember(m.uuid) { mutableStateOf(m.weapons.toMutableList()) }
    var newItem by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.setAvatar(it, m.uuid, "monster") }
    }
    fun build(): MonsterCard {
        val v = hp.toIntOrNull() ?: 10
        return m.copy(name = name, damage = damage, armor = armor, notes = notes,
            checkItems = checkItems, weapons = weapons,
            current = mutableMapOf("hp" to v), attributes = mutableMapOf("hp" to v))
    }
    val buildRef = rememberUpdatedState(build())
    DisposableEffect(m.uuid) { onDispose { vm.autoSaveMonster(buildRef.value) } }
    Panel {
        Text("编辑敌人模板（就地填写）", fontWeight = FontWeight.Bold, color = Palette.Brass)
        PortraitBox(avatarMap[m.uuid] ?: "", name,
            onChange = { pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onRemove = { vm.removeAvatar(m.uuid, "monster") })
        Column {
            FieldBox(name, { name = it }, Modifier.fillMaxWidth(), label = "名称")
            FieldBox(hp, { hp = it }, Modifier.width(120.dp), label = "HP", numeric = true)
            FieldBox(damage, { damage = it }, Modifier.fillMaxWidth(), label = "伤害")
            FieldBox(armor, { armor = it }, Modifier.fillMaxWidth(), label = "护甲")
        }
        FieldBox(notes, { notes = it }, Modifier.fillMaxWidth(), label = "备注 / 状态",
            singleLine = false, maxLines = 4)

        SectionTitle("战斗 Combat")
        WideTable(listOf(Col("项目", 120.dp), Col("值", 100.dp), Col("?", 36.dp)), 3) { c, r ->
            val (label, value) = when (r) { 0 -> "HP" to hp; 1 -> "伤害" to damage; else -> "护甲" to armor }
            when (c) { 0 -> WText(label); 1 -> WText(value, bold = true); 2 -> HintButton(m.ruleset, "enemy_instance") }
        }

        SectionTitle("判定项（可从卡面点选投掷）")
        WideTable(listOf(Col("名称", 160.dp), Col("数值", 90.dp), Col("", 50.dp)), checkItems.size) { c, r ->
            val k = checkItems.keys.toList()[r]
            when (c) {
                0 -> WText(k)
                1 -> IntFieldBox(checkItems[k] ?: 0, { v ->
                    val mm = checkItems.toMutableMap(); mm[k] = v; checkItems = mm }, Modifier.fillMaxWidth())
                2 -> TextButton(onClick = { val mm = checkItems.toMutableMap(); mm.remove(k); checkItems = mm },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("×") }
            }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            FieldBox(newItem, { newItem = it }, Modifier.weight(1f), label = "新增判定项")
            TextButton(onClick = { if (newItem.isNotBlank()) {
                val mm = checkItems.toMutableMap(); mm[newItem] = 50; checkItems = mm; newItem = "" } },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("添加") }
        }

        SectionTitle("武器 Weapons")
        WideTable(listOf(Col("名称", 140.dp), Col("使用技能", 140.dp), Col("成功率", 80.dp),
            Col("伤害", 110.dp), Col("射程", 100.dp), Col("", 50.dp)), weapons.size) { c, r ->
            val w = weapons[r]
            fun upd(f: (Weapon) -> Weapon) { val l = weapons.toMutableList(); l[r] = f(l[r]); weapons = l }
            when (c) {
                0 -> FieldBox(w.name, { v -> upd { it.copy(name = v) } }, Modifier.fillMaxWidth())
                1 -> FieldBox(w.skill, { v -> upd { it.copy(skill = v) } }, Modifier.fillMaxWidth())
                2 -> IntFieldBox(w.successRate(), { v -> upd { it.copy(success = v, rate = v) } }, Modifier.fillMaxWidth())
                3 -> FieldBox(w.damage, { v -> upd { it.copy(damage = v) } }, Modifier.fillMaxWidth())
                4 -> FieldBox(w.range, { v -> upd { it.copy(range = v) } }, Modifier.fillMaxWidth())
                5 -> TextButton(onClick = { val l = weapons.toMutableList(); l.removeAt(r); weapons = l },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("×") }
            }
        }
        TextButton(onClick = { weapons = (weapons + Weapon()).toMutableList() },
            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("＋ 新增武器行") }

        InlineModuleLinks(modules) { mod -> vm.linkMonsterToModule(m.uuid, mod.uuid) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { vm.saveMonster(build()); onClose() },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink),
                modifier = Modifier.weight(1f)) { Text("保存") }
            OutlinedButton(onClick = onClose,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment)) { Text("收起") }
        }
        TextButton(onClick = { vm.deleteMonster(m); onClose() },
            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("删除敌人模板") }
    }
}
