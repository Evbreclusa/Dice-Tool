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

/** 角色卡库 → 人物卡长表单。版式与交互骨架对齐克苏鲁公社调查员人物卡生成器 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharactersScreen(vm: AppViewModel) {
    val cards by vm.characters.collectAsState()
    val relations by vm.relations.collectAsState()
    val modules by vm.modules.collectAsState()
    var selected by remember { mutableStateOf<String?>(null) }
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
            SectionTitle("角色卡库")
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink),
                        modifier = Modifier.weight(1f)) { Text("导入") }
                    OutlinedButton(onClick = { exportText = vm.exportBundleText(); exportLauncher.launch("命轮投掷_整库备份.json") },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment),
                        modifier = Modifier.weight(1f)) { Text("整库导出") }
                }
            }
            SectionTitle("新建人物卡")
            var newName by remember { mutableStateOf("") }
            var newRules by remember { mutableStateOf(RulesetId.COC7) }
            var random by remember { mutableStateOf(true) }
            Panel {
                FieldBox(newName, { newName = it }, Modifier.fillMaxWidth(), label = "姓名")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RulesetId.values().forEach { r -> PickChip(r.label.take(6), newRules == r) { newRules = r } }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = random, onCheckedChange = { random = it },
                        colors = CheckboxDefaults.colors(checkedColor = Palette.Brass, uncheckedColor = Palette.Muted))
                    Text("随机掷属性", color = Palette.Parchment, style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = { vm.newCard(newRules, newName.ifBlank { "新角色" }, random); newName = "" },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("创建") }
                Text("派生值由模板公式自动计算；创建后进入长表单就地填写。",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            SectionTitle("已有角色卡")
            Panel {
                Row { HeaderCell("名称", 2f); HeaderCell("规则", 1.4f); HeaderCell("HP", 0.7f); HeaderCell("rev", 0.7f); HeaderCell("", 0.8f) }
                HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
                if (cards.isEmpty()) Text("暂无角色卡，在上方新建。", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                cards.forEach { c ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Cell(c.displayName(), 2f, bold = true)
                        Cell(c.ruleset.label.take(5), 1.4f)
                        Cell("${c.current["hp"] ?: Ruleset.of(c.ruleset).derivedValue(c, "hp_max")}", 0.7f)
                        Cell("${c.baseRevision}", 0.7f)
                        Box(Modifier.weight(0.8f), contentAlignment = Alignment.CenterEnd) {
                            TextButton(onClick = { selected = c.uuid },
                                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("打开") }
                        }
                    }
                    val tags = TagEngine.characterTags(c, relations, modules)
                    if (tags.isNotEmpty()) Text(tags.joinToString("  ") { it.name },
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    HorizontalDivider(color = Palette.Brass.copy(alpha = 0.12f))
                }
            }
        }
    } else {
        CharacterDetail(vm, card, onBack = { selected = null },
            onExport = { text, name -> exportText = text; exportLauncher.launch(name) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterDetail(vm: AppViewModel, card: CharacterCard, onBack: () -> Unit,
                            onExport: (String, String) -> Unit) {
    // 就地编辑全部落在 draft 上，页脚一次性保存；不每改一格就写库
    var draft by remember(card.uuid) { mutableStateOf(card) }
    val rules = Ruleset.of(draft.ruleset)
    val derived = rules.effectiveDerived(draft)
    val descriptors = rules.descriptors(draft)
    val relations by vm.relations.collectAsState()
    val modules by vm.modules.collectAsState()
    val nodes by vm.timeline.collectAsState()
    val myNodes = nodes.filter { it.cardUuid == card.uuid }
    val segments = vm.timelineSegments(card.uuid)
    var diffKey by remember { mutableStateOf(rules.difficulties().first().key) }
    var advantage by remember { mutableStateOf(0) }
    var dcText by remember { mutableStateOf("10") }
    var chosen by remember { mutableStateOf<CheckDescriptor?>(null) }
    var outcome by remember { mutableStateOf<Pair<RollResult, CheckOutcome>?>(null) }
    var dirty by remember(card.uuid) { mutableStateOf(false) }

    val edit: ((CharacterCard) -> CharacterCard) -> Unit = { f -> draft = f(draft); dirty = true }
    val setBg: (String, String) -> Unit = { k, v -> edit { c ->
        val m = c.background.toMutableMap(); if (v.isEmpty()) m.remove(k) else m[k] = v
        c.copy(background = m)
    } }

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // 页头
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack,
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("← 返回") }
                Text(draft.displayName(), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = Palette.Brass, modifier = Modifier.weight(1f))
                if (dirty) Text("未保存", style = MaterialTheme.typography.bodySmall, color = Palette.Error)
            }
            Text("${draft.ruleset.label} · rev ${draft.baseRevision} · uuid ${draft.uuid.take(8)}",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }

        // 1 年代 / 规则集
        Block("年代 / 规则集") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RulesetId.values().forEach { r -> PickChip(r.label.take(6), draft.ruleset == r) {
                    edit { c -> c.copy(ruleset = r) }
                    chosen = null; outcome = null
                } }
            }
            FieldBox(draft.meta.era, { edit { c -> c.copy(meta = c.meta.copy(era = it)) } },
                Modifier.fillMaxWidth(), label = "年代")
        }

        // 2 基础信息
        Block("基础信息 Basic Information") {
            InfoRow("姓名", draft.meta.name, "name", draft.ruleset) { edit { c -> c.copy(meta = c.meta.copy(name = it)) } }
            InfoRow("玩家", draft.meta.player, "player", draft.ruleset) { edit { c -> c.copy(meta = c.meta.copy(player = it)) } }
            InfoRow("职业", draft.meta.occupation, "occupation", draft.ruleset) { edit { c -> c.copy(meta = c.meta.copy(occupation = it)) } }
            InfoRow("年龄", draft.meta.age.toString(), "age", draft.ruleset, numeric = true) { edit { c -> c.copy(meta = c.meta.copy(age = it.toIntOrNull() ?: 0)) } }
            InfoRow("性别", draft.meta.gender, "gender", draft.ruleset) { edit { c -> c.copy(meta = c.meta.copy(gender = it)) } }
            InfoRow("现居地", draft.meta.residence, "residence", draft.ruleset) { edit { c -> c.copy(meta = c.meta.copy(residence = it)) } }
            InfoRow("出生地", draft.meta.birthplace, "birthplace", draft.ruleset) { edit { c -> c.copy(meta = c.meta.copy(birthplace = it)) } }
        }

        // 3 属性
        Block("属性 Characteristics", draft.ruleset, "dice") {
            Row { HeaderCell("属性", 1.8f); HeaderCell("骰式", 1.5f); HeaderCell("值", 0.9f)
                HeaderCell("半值", 0.9f); HeaderCell("1/5", 0.9f); HeaderCell("❓", 0.6f); HeaderCell("", 0.7f) }
            HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
            rules.attributeKeys().forEach { k ->
                val v = draft.attributes[k] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cell(rules.attributeLabel(k), 1.8f)
                    Cell(rules.attributeDice(k), 1.5f, color = Palette.Muted)
                    IntFieldBox(v, { edit { c ->
                        val a = c.attributes.toMutableMap(); a[k] = it; c.copy(attributes = a)
                    } }, Modifier.weight(0.9f))
                    Cell("${v / 2}", 0.9f, color = Palette.Muted)
                    Cell("${v / 5}", 0.9f, color = Palette.Muted)
                    Box(Modifier.weight(0.6f), contentAlignment = Alignment.Center) { HintButton(draft.ruleset, k) }
                    Box(Modifier.weight(0.7f), contentAlignment = Alignment.Center) {
                        TextButton(onClick = {
                            val expr = if (draft.ruleset == RulesetId.COC7)
                                if (rules.attributeDice(k).startsWith("(2d6")) "2d6+6" else "3d6"
                            else "4d6kh3"
                            val base = vm.roll(expr)?.total ?: return@TextButton
                            val value = if (draft.ruleset == RulesetId.COC7) base * 5 else base
                            edit { c -> val a = c.attributes.toMutableMap(); a[k] = value; c.copy(attributes = a) }
                        }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("掷") }
                    }
                }
            }
            if (draft.ruleset == RulesetId.DND5E) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cell("等级", 1.8f); Cell("1–20", 1.5f, color = Palette.Muted)
                    IntFieldBox(draft.attributes["level"] ?: 1, { edit { c ->
                        val a = c.attributes.toMutableMap(); a["level"] = it.coerceIn(1, 20); c.copy(attributes = a)
                    } }, Modifier.weight(0.9f))
                    Cell("熟练 +${rules.derivedValue(draft, "prof")}", 2.4f, color = Palette.Muted)
                    Box(Modifier.weight(0.6f), contentAlignment = Alignment.Center) { HintButton(draft.ruleset, "level") }
                    Spacer(Modifier.weight(0.7f))
                }
            }
            val problems = rules.validate(draft)
            problems.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Error) }
        }

        // 4 生命 / 魔法 / 理智
        Block("生命 / 魔法 / 理智") {
            Row { HeaderCell("项目", 1.3f); HeaderCell("现有值", 1f); HeaderCell("上限 / 初始", 1f)
                HeaderCell("❓", 0.6f); HeaderCell("覆写", 1f) }
            HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
            val rows = if (draft.ruleset == RulesetId.COC7)
                listOf("hp" to "hp_max", "mp" to "mp_max", "san" to "san_max")
            else listOf("hp" to "hp_max", "temp_hp" to null, "death_save_success" to null, "death_save_fail" to null)
            rows.forEach { (cur, maxKey) ->
                val d = derived.firstOrNull { it.key == maxKey }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cell(StateEngine.fieldLabel(cur), 1.3f)
                    IntFieldBox(draft.current[cur] ?: (d?.value ?: 0), { edit { c ->
                        val m = c.current.toMutableMap(); m[cur] = it; c.copy(current = m)
                    } }, Modifier.weight(1f))
                    Column(Modifier.weight(1f)) {
                        Text("${d?.value ?: "—"}", style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                        d?.formula?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }
                    }
                    Box(Modifier.weight(0.6f), contentAlignment = Alignment.Center) { HintButton(draft.ruleset, cur) }
                    if (maxKey != null) {
                        val ov = draft.overrides[maxKey]
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                edit { c -> val o = c.overrides.toMutableMap()
                                    if (o.containsKey(maxKey)) o.remove(maxKey) else o[maxKey] = (d?.value ?: 0)
                                    c.copy(overrides = o) }
                            }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) {
                                Text(if (ov == null) "自动" else "手动")
                            }
                            if (ov != null) IntFieldBox(ov, { edit { c ->
                                val o = c.overrides.toMutableMap(); o[maxKey] = it; c.copy(overrides = o)
                            } }, Modifier.width(64.dp))
                        }
                    } else Spacer(Modifier.weight(1f))
                }
            }
            if (draft.ruleset == RulesetId.COC7) {
                Text("SAN 初始值 ${rules.derivedValue(draft, "san_init")} · 理智上限 ${rules.derivedValue(draft, "san_max")}",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            } else {
                Text("AC ${rules.derivedValue(draft, "ac")} · 先攻 ${rules.derivedValue(draft, "initiative")} · 被动察觉 ${rules.derivedValue(draft, "passive_perception")}",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }

        // 5 人物状态
        Block("人物状态 Character Status") {
            val statuses = if (draft.ruleset == RulesetId.COC7)
                listOf("status_wounded" to "重伤", "status_unconscious" to "昏迷", "status_dead" to "死亡",
                    "status_temp_insane" to "临时疯狂", "status_indef_insane" to "不定期疯狂", "status_perm_insane" to "永久疯狂")
            else listOf("status_poisoned" to "中毒", "status_prone" to "倒地", "status_concentration" to "专注")
            statuses.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { (key, label) ->
                        val on = draft.background["status:$key"] == "1"
                        PickChip(label, on) { setBg("status:$key", if (on) "" else "1") }
                    }
                }
            }
        }

        // 6 技能
        Block("技能 Skill", draft.ruleset, if (draft.ruleset == RulesetId.COC7) "skill_success" else "skill_bonus") {
            if (draft.ruleset == RulesetId.COC7) CocSkillTable(draft, edit, setBg) { d -> chosen = d; outcome = null }
            else DndSkillTable(draft, edit) { d -> chosen = d; outcome = null }

            chosen?.let { d ->
                HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
                Text("检定 · ${d.fieldLabel}（${d.baseValue}）", fontWeight = FontWeight.Bold, color = Palette.Brass)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    rules.difficulties().forEach { df -> PickChip(df.label, diffKey == df.key) { diffKey = df.key } }
                }
                if (draft.ruleset == RulesetId.DND5E) FieldBox(dcText, { dcText = it }, Modifier.width(110.dp), label = "DC")
                Text("优劣势档位 $advantage", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (-2..2).forEach { a -> PickChip("$a", advantage == a) { advantage = a } }
                }
                Button(onClick = { outcome = vm.performCheck(draft, d, diffKey, advantage, dcText.toIntOrNull()) },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("掷骰判定") }
                outcome?.let { (r, o) ->
                    Text("${r.expression} → ${r.detail}", fontWeight = FontWeight.Bold, color = Palette.Parchment)
                    Text("${if (o.success) "达成" else "未达成"} · ${o.grade}", color = Palette.Brass)
                    Text(o.detail, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
            }
        }

        // 7 武器
        Block("武器 Weapons", draft.ruleset, "weapon_name") {
            val w = draft.weapons
            Row { HeaderCell("名称", 1.5f); HeaderCell("使用技能", 1.5f); HeaderCell("成功率", 1f)
                HeaderCell("伤害", 1.2f); HeaderCell("射程", 1f); HeaderCell("次数", 0.8f)
                HeaderCell("装弹量", 0.9f); HeaderCell("故障", 0.8f); HeaderCell("", 0.6f) }
            HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
            w.forEachIndexed { i, wp ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FieldBox(wp.name, { v -> edit { c -> val l = c.weapons.toMutableList(); l[i] = l[i].copy(name = v); c.copy(weapons = l) } }, Modifier.weight(1.5f))
                    FieldBox(wp.skill, { v -> edit { c -> val l = c.weapons.toMutableList(); l[i] = l[i].copy(skill = v); c.copy(weapons = l) } }, Modifier.weight(1.5f))
                    IntFieldBox(wp.rate, { v -> edit { c -> val l = c.weapons.toMutableList(); l[i] = l[i].copy(rate = v); c.copy(weapons = l) } }, Modifier.weight(1f))
                    FieldBox(wp.damage, { v -> edit { c -> val l = c.weapons.toMutableList(); l[i] = l[i].copy(damage = v); c.copy(weapons = l) } }, Modifier.weight(1.2f))
                    FieldBox(wp.range, { v -> edit { c -> val l = c.weapons.toMutableList(); l[i] = l[i].copy(range = v); c.copy(weapons = l) } }, Modifier.weight(1f))
                    FieldBox(wp.ammo, { v -> edit { c -> val l = c.weapons.toMutableList(); l[i] = l[i].copy(ammo = v); c.copy(weapons = l) } }, Modifier.weight(0.8f))
                    FieldBox(wp.malfunction, { v -> edit { c -> val l = c.weapons.toMutableList(); l[i] = l[i].copy(malfunction = v); c.copy(weapons = l) } }, Modifier.weight(0.9f))
                    Box(Modifier.weight(0.6f), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { edit { c -> val l = c.weapons.toMutableList(); l.removeAt(i); c.copy(weapons = l) } },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("×") }
                    }
                }
            }
            TextButton(onClick = { edit { c -> c.copy(weapons = (c.weapons + Weapon()).toMutableList()) } },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("＋ 新增武器行") }
        }

        // 8 物品与装备 / 资产
        Block("物品与装备 / 资产", draft.ruleset, "credit_rating") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("信用评级", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                HintButton(draft.ruleset, "credit_rating")
                IntFieldBox(draft.skills["信用评级"] ?: 0, { v -> edit { c ->
                    val s = c.skills.toMutableMap(); s["信用评级"] = v; c.copy(skills = s)
                } }, Modifier.width(90.dp))
            }
            InfoRow("现金", draft.background["cash"] ?: "", "cash", draft.ruleset) { setBg("cash", it) }
            InfoRow("消费水平", draft.background["spending"] ?: "", "spending", draft.ruleset) { setBg("spending", it) }
            InfoRow("资产", draft.background["assets"] ?: "", "assets", draft.ruleset) { setBg("assets", it) }
            Text("物品与装备", style = MaterialTheme.typography.bodySmall, color = Palette.Brass)
            FieldBox(draft.background["gear"] ?: "", { setBg("gear", it) }, Modifier.fillMaxWidth(),
                singleLine = false, maxLines = 6)
        }

        // 9 背景故事
        Block("背景故事 Story") {
            listOf("bg_intro" to "个人介绍", "bg_appearance" to "形象描述", "bg_belief" to "思想与信念",
                "bg_important" to "重要之人", "bg_place" to "意义非凡之地", "bg_treasure" to "宝贵之物",
                "bg_trait" to "特质", "bg_scars" to "伤口与疤痕", "bg_phantoms" to "恐惧症与精神症状",
                "bg_symptoms" to "疯狂症状").forEach { (key, label) ->
                StoryRow(label, draft.background[key] ?: "", draft.ruleset, key) { setBg(key, it) }
            }
        }

        // 时间线：表格式节点列表，涂色段作为行底色
        SectionTitle("角色时间线")
        Panel {
            if (segments.isEmpty() && myNodes.isEmpty()) Text("暂无跑团记录。导入带跑团记录的卡会自动生成节点。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            Row { HeaderCell("模组 / 状态", 2f); HeaderCell("时间", 1.6f); HeaderCell("seq", 0.6f); HeaderCell("", 1f) }
            HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
            segments.forEach { s ->
                Row(Modifier.fillMaxWidth().background(
                    if (s.closed) Palette.Teal.copy(alpha = 0.18f)
                    else if (s.paused) Palette.Brass.copy(alpha = 0.12f)
                    else Palette.Brass.copy(alpha = 0.22f)
                ), verticalAlignment = Alignment.CenterVertically) {
                    Cell("${s.moduleTitle.ifBlank { "未命名模组" }} · ${if (s.closed) "已结团" else if (s.paused) "暂停" else "跑团中"}", 2f)
                    Cell("${CardMerge.fmt(s.startAt)} ～ ${s.endAt?.let { CardMerge.fmt(it) } ?: "进行中"}", 1.6f, color = Palette.Muted)
                    Cell("${s.startSeq}", 0.6f, color = Palette.Muted)
                    if (!s.closed && s.moduleUuid != null) {
                        TextButton(onClick = { vm.markModuleCompleted(s.moduleUuid!!) },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("标记结团") }
                    } else Spacer(Modifier.weight(1f))
                }
            }
            myNodes.sortedByDescending { it.seq }.forEach { n ->
                Row { Cell("${CardMerge.fmt(n.at)} ${n.label}${if (n.locked) "（锁定）" else ""}", 4.2f, color = Palette.Muted)
                    Cell("${n.seq}", 0.6f, color = Palette.Muted) }
            }
        }

        SectionTitle("标签")
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TagEngine.characterTags(card, relations, modules).forEach { t ->
                    val onRemove: (() -> Unit)? = if (t.system) null else { { vm.removeTag("card", card.uuid, t.name) } }
                    TagChip(t.name, t.system, onRemove)
                }
            }
            var tagText by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FieldBox(tagText, { tagText = it }, Modifier.weight(1f), label = "自定义标签")
                TextButton(onClick = { vm.addTag("card", card.uuid, tagText); tagText = "" },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("添加") }
            }
        }

        // 页脚
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { vm.saveCard(draft); dirty = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink),
                    modifier = Modifier.weight(1f)) { Text("保存人物卡") }
                OutlinedButton(onClick = { onExport(vm.exportCard(draft), "${draft.displayName()}.json") },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment),
                    modifier = Modifier.weight(1f)) { Text("导出此卡") }
            }
            TextButton(onClick = { vm.deleteCard(card); onBack() },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("删除人物卡") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String, hintKey: String, ruleset: RulesetId,
                    numeric: Boolean = false, onValue: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
        HintButton(ruleset, hintKey)
        FieldBox(value, onValue, Modifier.weight(2f), numeric = numeric)
    }
}

@Composable
private fun StoryRow(label: String, value: String, ruleset: RulesetId, key: String, onValue: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
        HintButton(ruleset, key)
    }
    FieldBox(value, onValue, Modifier.fillMaxWidth(), singleLine = false, maxLines = 4)
}

/** COC7 技能表：基础% / 职业% / 兴趣% / 成长% / 成功率% / 困难50% / 噩梦20% */
@Composable
private fun CocSkillTable(card: CharacterCard,
                          edit: ((CharacterCard) -> CharacterCard) -> Unit,
                          setBg: (String, String) -> Unit,
                          onCheck: (CheckDescriptor) -> Unit) {
    val baseMap = Coc7Rules.initialSkills(card)
    val keys = (Coc7Rules.skillBase().keys + listOf("母语", "闪避")).distinct()
    val occTotal = Ruleset.of(RulesetId.COC7).derivedValue(card, "occupation_points")
    val intTotal = Ruleset.of(RulesetId.COC7).derivedValue(card, "interest_points")
    val spentOcc = keys.sumOf { card.background["skill_occ:$it"]?.toIntOrNull() ?: 0 }
    val spentInt = keys.sumOf { card.background["skill_int:$it"]?.toIntOrNull() ?: 0 }
    Row {
        Text("职业点数 $occTotal / 剩余 ${occTotal - spentOcc}　兴趣点数 $intTotal / 剩余 ${intTotal - spentInt}",
            style = MaterialTheme.typography.bodySmall, color = Palette.Brass, fontWeight = FontWeight.Bold)
    }
    Row {
        HeaderCell("技能名", 1.8f); HeaderCell("基础%", 0.8f); HeaderCell("职业%", 0.8f)
        HeaderCell("兴趣%", 0.8f); HeaderCell("成长%", 0.8f); HeaderCell("成功率%", 0.9f)
        HeaderCell("困难", 0.7f); HeaderCell("噩梦", 0.7f); HeaderCell("", 0.7f)
    }
    HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
    keys.forEach { k ->
        val base = baseMap[k] ?: 0
        // 兼容早期卡：没有分项记录时，把旧的成功率减基础值归入成长%
        val hasRecord = listOf("skill_occ:", "skill_int:", "skill_growth:").any { card.background.containsKey("$it$k") }
        val occ = card.background["skill_occ:$k"]?.toIntOrNull() ?: 0
        val interest = card.background["skill_int:$k"]?.toIntOrNull() ?: 0
        val growth = card.background["skill_growth:$k"]?.toIntOrNull()
            ?: if (hasRecord) 0 else ((card.skills[k] ?: base) - base).coerceAtLeast(0)
        val success = base + occ + interest + growth
        fun put(key: String, v: Int, other1: Int, other2: Int) {
            setBg(key, if (v == 0) "" else v.toString())
            edit { c ->
                val s = c.skills.toMutableMap(); s[k] = base + v + other1 + other2; c.copy(skills = s)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cell(k, 1.8f)
            Cell("$base", 0.8f, color = Palette.Muted)
            IntFieldBox(occ, { put("skill_occ:$k", it, interest, growth) }, Modifier.weight(0.8f))
            IntFieldBox(interest, { put("skill_int:$k", it, occ, growth) }, Modifier.weight(0.8f))
            IntFieldBox(growth, { put("skill_growth:$k", it, occ, interest) }, Modifier.weight(0.8f))
            Cell("$success", 0.9f, bold = true)
            Cell("${success / 2}", 0.7f, color = Palette.Muted)
            Cell("${success / 5}", 0.7f, color = Palette.Muted)
            Box(Modifier.weight(0.7f), contentAlignment = Alignment.Center) {
                TextButton(onClick = {
                    onCheck(CheckDescriptor(RulesetId.COC7, k, k, FieldType.SKILL, success, "1d100"))
                }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("检定") }
            }
        }
    }
    Text("困难为成功率一半、噩梦为五分之一，均向下取整；点「检定」在下方行内判定。",
        style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
}

/** DND5e 技能表：属性 / 熟练 / 加值，另附豁免行 */
@Composable
private fun DndSkillTable(card: CharacterCard,
                          edit: ((CharacterCard) -> CharacterCard) -> Unit,
                          onCheck: (CheckDescriptor) -> Unit) {
    val r = Dnd5eRules
    val ability = mapOf(
        "运动" to "str", "杂技" to "dex", "巧手" to "dex", "隐匿" to "dex",
        "奥秘" to "int", "历史" to "int", "调查" to "int", "自然" to "int", "宗教" to "int",
        "驯兽" to "wis", "洞悉" to "wis", "医药" to "wis", "察觉" to "wis", "求生" to "wis",
        "欺瞒" to "cha", "威吓" to "cha", "表演" to "cha", "游说" to "cha")
    Row { HeaderCell("技能 / 豁免", 2f); HeaderCell("属性调整", 1f); HeaderCell("熟练", 1f)
        HeaderCell("合计加值", 1f); HeaderCell("", 0.8f) }
    HorizontalDivider(color = Palette.Brass.copy(alpha = 0.35f))
    (ability.keys + r.attributeKeys().map { "豁免:$it" }).forEach { k ->
        val attr = if (k.startsWith("豁免:")) k.removePrefix("豁免:") else ability[k] ?: "wis"
        val modValue = Math.floorDiv((card.attributes[attr] ?: 10) - 10, 2)
        val bonus = modValue + r.proficiency(card) * (card.skills[k] ?: 0)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cell(k, 2f)
            Cell("$modValue", 1f, color = Palette.Muted)
            IntFieldBox(card.skills[k] ?: 0, { v -> edit { c ->
                val s = c.skills.toMutableMap(); s[k] = v.coerceIn(0, 2); c.copy(skills = s)
            } }, Modifier.weight(1f))
            Cell("$bonus", 1f, bold = true)
            Box(Modifier.weight(0.8f), contentAlignment = Alignment.Center) {
                TextButton(onClick = { onCheck(CheckDescriptor(RulesetId.DND5E, k, k,
                    if (k.startsWith("豁免:")) FieldType.SAVE else FieldType.SKILL, bonus, "1d20")) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("检定") }
            }
        }
    }
    Text("熟练 0=未受训 1=熟练 2=专家（加值加倍）；合计加值即 d20 判定加值。",
        style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
}
