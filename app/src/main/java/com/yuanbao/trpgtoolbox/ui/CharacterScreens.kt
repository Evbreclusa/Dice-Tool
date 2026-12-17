package com.yuanbao.trpgtoolbox.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuanbao.trpgtoolbox.AppViewModel
import com.yuanbao.trpgtoolbox.core.*

/**
 * 角色卡库 → 人物卡长表单。
 * 版式按参考页与截图：独立大肖像框 → 年代 → 基础信息 → 属性 → HP/MP/SAN →
 * 人物状态 → 技能 → 武器 → 战斗 → 物品与装备 → 背景故事。
 * 全页单列纵向滚动，表格横向滑动 + 冻结列；编辑态退出自动保存。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharactersScreen(vm: AppViewModel) {
    val cards by vm.characters.collectAsState()
    val avatarMap by vm.avatarMap.collectAsState()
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
                ChipFlow { RulesetId.values().forEach { r -> PickChip(r.label.take(6), newRules == r) { newRules = r } } }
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
                WideTable(listOf(Col("头像 / 名称", 190.dp), Col("规则", 110.dp), Col("操作", 90.dp)),
                    cards.size, frozenCount = 1) { c, r ->
                    val x = cards[r]
                    when (c) {
                        0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(avatarMap[x.uuid] ?: "", 30.dp, x.displayName())
                            Spacer(Modifier.width(12.dp))
                            Text(x.displayName(), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                        }
                        1 -> WText(x.ruleset.label.take(6), color = Palette.Muted)
                        2 -> TextButton(onClick = { selected = x.uuid },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("打开") }
                    }
                }
                if (cards.isEmpty()) Text("暂无角色卡，在上方新建。", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
    } else {
        LaunchedEffect(card.uuid) { vm.ensureStandardSkills(card.uuid) }
        CharacterDetail(vm, card, avatarMap, onBack = { selected = null },
            onExport = { text, name -> exportText = text; exportLauncher.launch(name) })
    }
}

/** 随机姓名：纯本地常用姓 + 名，用于姓名框末尾小按钮 */
private fun randomName(): String {
    val surname = listOf("陈", "林", "李", "王", "张", "周", "吴", "徐", "沈", "顾", "许", "陆", "叶", "苏", "程")
    val given = listOf("之遥", "默", "砚", "清和", "知远", "未央", "寒山", "照", "念安", "既明", "疏桐", "怀瑾")
    return surname.random() + given.random()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterDetail(vm: AppViewModel, card: CharacterCard, avatarMap: Map<String, String>,
                            onBack: () -> Unit, onExport: (String, String) -> Unit) {
    var draft by remember(card.uuid, card.skills.size) { mutableStateOf(card) }
    val rules = Ruleset.of(draft.ruleset)
    val derived = rules.effectiveDerived(draft)
    val relations by vm.relations.collectAsState()
    val modules by vm.modules.collectAsState()
    val nodes by vm.timeline.collectAsState()
    val myNodes = nodes.filter { it.cardUuid == card.uuid }
    val segments = vm.timelineSegments(card.uuid)
    var diffKey by remember(draft.ruleset) { mutableStateOf(draft.skillConfig.checkPreset.difficulty) }
    var advantage by remember(draft.ruleset) { mutableStateOf(draft.skillConfig.checkPreset.advantage) }
    var dcText by remember(draft.ruleset) { mutableStateOf(draft.skillConfig.checkPreset.dc.toString()) }
    var checkTarget by remember { mutableStateOf<CheckDescriptor?>(null) }
    var outcome by remember { mutableStateOf<Pair<RollResult, CheckOutcome>?>(null) }
    var dirty by remember(card.uuid) { mutableStateOf(false) }
    var occupationPicker by remember { mutableStateOf(false) }

    val edit: ((CharacterCard) -> CharacterCard) -> Unit = { f -> draft = f(draft); dirty = true }
    val setBg: (String, String) -> Unit = { k, v -> edit { c ->
        val m = c.background.toMutableMap(); if (v.isEmpty()) m.remove(k) else m[k] = v
        c.copy(background = m)
    } }
    val setCfg: (SkillConfig) -> Unit = { cfg -> draft = draft.copy(skillConfig = cfg); dirty = true }

    // 退出页面 / 切底部 Tab 自动保存；草稿提到会话级，不打字即写库
    val draftRef = rememberUpdatedState(draft)
    val dirtyRef = rememberUpdatedState(dirty)
    DisposableEffect(card.uuid) {
        onDispose { if (dirtyRef.value) vm.autoSaveCard(draftRef.value) }
    }

    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.setAvatar(it, card.uuid, "card") }
    }

    /** 就职：回填职业 + 自动勾选本职技能 + 点数按职业公式重算 */
    fun applyOccupation(name: String, skills: List<String>) {
        edit { c -> c.copy(meta = c.meta.copy(occupation = name)) }
        val rows = draft.skillConfig.rows.toMutableMap()
        draft.skills.keys.forEach { k ->
            val base = k.substringBefore("(").trim()
            rows[k] = (rows[k] ?: SkillRowMeta()).copy(occupation = k in skills || base in skills)
        }
        setCfg(draft.skillConfig.copy(rows = rows))
        occupationPicker = false
    }

    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack,
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("← 返回") }
                Text(draft.displayName(), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = Palette.Brass, modifier = Modifier.weight(1f))
                Text("自动保存", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            Text("${draft.ruleset.label} · rev ${draft.baseRevision} · uuid ${draft.uuid.take(8)}",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }

        // 1 独立大肖像框（参考页位置与大小）
        Panel {
            PortraitBox(avatarMap[card.uuid] ?: "", draft.displayName(),
                onChange = { pickAvatar.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemove = { vm.removeAvatar(card.uuid, "card") })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("年代：", style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                FieldBox(draft.meta.era, { edit { c -> c.copy(meta = c.meta.copy(era = it)) } },
                    Modifier.weight(1f), placeholder = "请输入年代")
            }
            Text("规则集", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            ChipScrollRow { RulesetId.values().forEach { r -> PickChip(r.label.take(6), draft.ruleset == r) {
                edit { c -> c.copy(ruleset = r) }; checkTarget = null; outcome = null
            } } }
        }

        // 2 基础信息：布局按图1
        SectionTitle("基础信息 Basic Information")
        Panel {
            BasicNameRow(draft.meta.name, draft.ruleset) { edit { c -> c.copy(meta = c.meta.copy(name = it)) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("职业", Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                HintButton(draft.ruleset, "occupation")
                FieldBox(draft.meta.occupation, { edit { c -> c.copy(meta = c.meta.copy(occupation = it)) } },
                    Modifier.weight(1f), placeholder = "选择或自定义职业")
                TextButton(onClick = { occupationPicker = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("▽") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("年龄", Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                FieldBox(draft.meta.age.toString(), { edit { c -> c.copy(meta = c.meta.copy(age = it.toIntOrNull() ?: 0)) } },
                    Modifier.weight(1f), numeric = true)
                Text("性别", Modifier.width(52.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                FieldBox(draft.meta.gender, { edit { c -> c.copy(meta = c.meta.copy(gender = it)) } },
                    Modifier.weight(1f))
            }
            InfoRow("现居地", draft.meta.residence, "residence", draft.ruleset) { edit { c -> c.copy(meta = c.meta.copy(residence = it)) } }
            InfoRow("出生地", draft.meta.birthplace, "birthplace", draft.ruleset) { edit { c -> c.copy(meta = c.meta.copy(birthplace = it)) } }
        }

        // 3 属性
        Block("属性 Characteristics", draft.ruleset, "dice") {
            val cols = listOf(Col("属性", 110.dp), Col("骰式", 130.dp), Col("值", 88.dp),
                Col("半值", 60.dp), Col("1/5", 60.dp), Col("?", 36.dp), Col("掷", 56.dp))
            WideTable(cols, rules.attributeKeys().size + if (draft.ruleset == RulesetId.DND5E) 1 else 0,
                frozenCount = 1) { c, r ->
                if (r < rules.attributeKeys().size) {
                    val k = rules.attributeKeys()[r]
                    val v = draft.attributes[k] ?: 0
                    when (c) {
                        0 -> WText(rules.attributeLabel(k))
                        1 -> WText(rules.attributeDice(k), color = Palette.Muted)
                        2 -> IntFieldBox(v, { edit { x ->
                            val a = x.attributes.toMutableMap(); a[k] = it; x.copy(attributes = a)
                        } }, Modifier.fillMaxWidth())
                        3 -> WText("${v / 2}", color = Palette.Muted)
                        4 -> WText("${v / 5}", color = Palette.Muted)
                        5 -> HintButton(draft.ruleset, k)
                        6 -> TextButton(onClick = {
                            val expr = if (draft.ruleset == RulesetId.COC7)
                                if (rules.attributeDice(k).startsWith("(2d6")) "2d6+6" else "3d6" else "4d6kh3"
                            val base = vm.roll(expr)?.total ?: return@TextButton
                            val value = if (draft.ruleset == RulesetId.COC7) base * 5 else base
                            edit { x -> val a = x.attributes.toMutableMap(); a[k] = value; x.copy(attributes = a) }
                        }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("掷") }
                    }
                } else {
                    when (c) {
                        0 -> WText("等级")
                        1 -> WText("1–20", color = Palette.Muted)
                        2 -> IntFieldBox(draft.attributes["level"] ?: 1, { edit { x ->
                            val a = x.attributes.toMutableMap(); a["level"] = it.coerceIn(1, 20); x.copy(attributes = a)
                        } }, Modifier.fillMaxWidth())
                        3 -> WText("熟练 +${rules.derivedValue(draft, "prof")}", color = Palette.Muted)
                        5 -> HintButton(draft.ruleset, "level")
                    }
                }
            }
            rules.validate(draft).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Error) }
        }

        // 4 生命 HP / 魔法 MP / 理智 SAN（三张卡片，灰底横条）
        if (draft.ruleset == RulesetId.COC7) {
            VitalityCard("生命 HP", listOf("现有值" to "hp", "最大值" to "hp_max"), draft, derived, edit, true)
            VitalityCard("魔法 MP", listOf("现有值" to "mp", "最大值" to "mp_max"), draft, derived, edit, false)
            VitalityCard("理智 SAN", listOf("现有值" to "san", "初始值" to "san_init", "最大值" to "san_max"),
                draft, derived, edit, false)
        } else {
            Block("生命 / 临时生命 / 死亡豁免") {
                val rows = listOf("hp", "temp_hp", "death_save_success", "death_save_fail")
                WideTable(listOf(Col("项目", 120.dp), Col("现有值", 88.dp), Col("上限", 150.dp), Col("?", 36.dp)),
                    rows.size, frozenCount = 1) { c, r ->
                    val k = rows[r]
                    when (c) {
                        0 -> WText(StateEngine.fieldLabel(k))
                        1 -> IntFieldBox(draft.current[k] ?: 0, { edit { x ->
                            val m = x.current.toMutableMap(); m[k] = it; x.copy(current = m)
                        } }, Modifier.fillMaxWidth())
                        2 -> WText("${rules.derivedValue(draft, "hp_max")}", color = Palette.Muted)
                        3 -> HintButton(draft.ruleset, k)
                    }
                }
            }
        }

        // 5 人物状态（三个疯狂换第二行）
        SectionTitle("人物状态 Character Status")
        Panel {
            if (draft.ruleset == RulesetId.COC7) {
                StatusLine(listOf("status_wounded" to "重伤", "status_unconscious" to "昏迷", "status_dead" to "死亡"), draft, setBg)
                StatusLine(listOf("status_temp_insane" to "临时疯狂", "status_indef_insane" to "不定期疯狂",
                    "status_perm_insane" to "永久疯狂"), draft, setBg)
            } else {
                StatusLine(listOf("status_poisoned" to "中毒", "status_prone" to "倒地",
                    "status_concentration" to "专注", "status_dead" to "死亡"), draft, setBg)
            }
        }

        // 6 技能（职业提示条 + 单行分类 + 表格）
        SkillBlock(vm, draft, edit, setBg, setCfg, diffKey, advantage, dcText,
            onDiff = { diffKey = it }, onAdv = { advantage = it }, onDc = { dcText = it },
            onCheck = { d -> checkTarget = d; outcome = null })

        // 7 武器
        WeaponBlock(vm, draft, edit) { d -> checkTarget = d; outcome = null }

        // 8 战斗 Combat（竖排四行，自动值只读、护甲手动）
        CombatBlock(draft, rules, derived, edit, setBg)

        // 9 物品与装备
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

        // 10 背景故事
        Block("背景故事 Story") {
            listOf("bg_intro" to "个人介绍", "bg_appearance" to "形象描述", "bg_belief" to "思想与信念",
                "bg_important" to "重要之人", "bg_place" to "意义非凡之地", "bg_treasure" to "宝贵之物",
                "bg_trait" to "特质", "bg_scars" to "伤口与疤痕", "bg_phantoms" to "恐惧症与精神症状",
                "bg_symptoms" to "疯狂症状").forEach { (key, label) ->
                StoryRow(label, draft.background[key] ?: "", draft.ruleset, key) { setBg(key, it) }
            }
        }

        // 时间线
        SectionTitle("角色时间线")
        Panel {
            if (segments.isEmpty() && myNodes.isEmpty()) Text("暂无跑团记录。导入带跑团记录的卡会自动生成节点。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            segments.forEach { s ->
                Row(Modifier.fillMaxWidth().background(
                    if (s.closed) Palette.Teal.copy(alpha = 0.18f)
                    else if (s.paused) Palette.Brass.copy(alpha = 0.12f)
                    else Palette.Brass.copy(alpha = 0.22f)
                ), verticalAlignment = Alignment.CenterVertically) {
                    Text("${s.moduleTitle.ifBlank { "未命名模组" }} · ${if (s.closed) "已结团" else if (s.paused) "暂停" else "跑团中"}",
                        Modifier.weight(2f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                    Text("${CardMerge.fmt(s.startAt)} ～ ${s.endAt?.let { CardMerge.fmt(it) } ?: "进行中"}",
                        Modifier.weight(2f), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    if (!s.closed && s.moduleUuid != null) {
                        TextButton(onClick = { vm.markModuleCompleted(s.moduleUuid!!) },
                            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("标记结团") }
                    }
                }
            }
            myNodes.sortedByDescending { it.seq }.forEach { n ->
                Text("${CardMerge.fmt(n.at)} ${n.label}${if (n.locked) "（锁定）" else ""} · seq ${n.seq}",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }

        SectionTitle("标签")
        Panel {
            ChipFlow {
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

        Panel {
            var withAvatar by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = withAvatar, onCheckedChange = { withAvatar = it },
                    colors = CheckboxDefaults.colors(checkedColor = Palette.Brass, uncheckedColor = Palette.Muted))
                Text("导出含头像", style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { vm.saveCard(draft); dirty = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink),
                    modifier = Modifier.weight(1f)) { Text("保存人物卡") }
                OutlinedButton(onClick = { onExport(vm.exportCard(draft, null, withAvatar), "${draft.displayName()}.json") },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Parchment),
                    modifier = Modifier.weight(1f)) { Text("导出此卡") }
            }
            TextButton(onClick = { vm.deleteCard(card); onBack() },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("删除人物卡") }
        }
        Spacer(Modifier.height(24.dp))
    }

    // 职业选择二级菜单（大类手风琴 + 职业卡片「就职」）
    if (occupationPicker) {
        OccupationPicker(current = draft.meta.occupation,
            onPick = { p -> applyOccupation(p.name, p.skills) },
            onCustom = { s -> applyOccupation(s, emptyList()) },
            onDismiss = { occupationPicker = false })
    }

    // 检定小页面
    checkTarget?.let { d ->
        CheckDialog(vm, draft, d, diffKey, advantage, dcText, outcome,
            onDiff = { diffKey = it }, onAdv = { advantage = it }, onDc = { dcText = it },
            onRoll = { outcome = vm.performCheck(d, diffKey, advantage, dcText.toIntOrNull(),
                draft.uuid, draft.displayName()) },
            onDismiss = { checkTarget = null; outcome = null })
    }
}

// ---------------- 基础信息 / 生命 / 状态 / 战斗 小组件 ----------------

@Composable
private fun BasicNameRow(name: String, ruleset: RulesetId, onValue: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("姓名", Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
        HintButton(ruleset, "name")
        FieldBox(name, onValue, Modifier.weight(1f))
        TextButton(onClick = { onValue(randomName()) },
            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("⚄") }
    }
}

@Composable
private fun InfoRow(label: String, value: String, hintKey: String, ruleset: RulesetId,
                    numeric: Boolean = false, onValue: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
        HintButton(ruleset, hintKey)
        FieldBox(value, onValue, Modifier.fillMaxWidth(), numeric = numeric)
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

/** 生命/魔法/理智卡片：灰底横条，格间细竖线；SAN 三格 */
@Composable
private fun VitalityCard(title: String, cells: List<Pair<String, String>>, card: CharacterCard,
                         derived: List<DerivedValue>, edit: ((CharacterCard) -> CharacterCard) -> Unit,
                         drop: Boolean) {
    SectionTitle(title)
    Panel {
        Row(Modifier.fillMaxWidth().background(Palette.Surface, RoundedCornerShape(4.dp))
            .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            cells.forEachIndexed { i, (label, key) ->
                if (i > 0) Box(Modifier.width(1.dp).height(46.dp).background(Palette.BrassDim.copy(alpha = 0.6f)))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    if (label == "现有值") {
                        IntFieldBox(card.current[key] ?: (derived.firstOrNull { it.key == key }?.value ?: 0),
                            { v -> edit { x -> val m = x.current.toMutableMap(); m[key] = v; x.copy(current = m) } },
                            Modifier.width(72.dp))
                    } else {
                        Text("${derived.firstOrNull { it.key == key }?.value ?: 0}",
                            style = MaterialTheme.typography.bodyMedium, color = Palette.Parchment)
                        derived.firstOrNull { it.key == key }?.formula?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                    }
                }
            }
        }
        if (drop) Text("◆", color = Palette.Brass, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun StatusLine(items: List<Pair<String, String>>, card: CharacterCard, setBg: (String, String) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (key, label) ->
            val on = card.background["status:$key"] == "1"
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = on, onCheckedChange = { setBg("status:$key", if (on) "" else "1") },
                    modifier = Modifier.size(28.dp),
                    colors = CheckboxDefaults.colors(checkedColor = Palette.Brass, uncheckedColor = Palette.Muted))
                Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
            }
        }
    }
}

/** 战斗 Combat：竖排四行，自动值灰显只读 + 公式小字常驻，护甲手动填 */
@Composable
private fun CombatBlock(card: CharacterCard, rules: Ruleset, derived: List<DerivedValue>,
                        edit: ((CharacterCard) -> CharacterCard) -> Unit, setBg: (String, String) -> Unit) {
    SectionTitle("战斗 Combat")
    Panel {
        val rows = if (card.ruleset == RulesetId.COC7)
            listOf("db", "build", "mov", "dodge_base")
        else listOf("ac", "initiative", "prof", "passive_perception")
        rows.forEach { k ->
            val d = derived.firstOrNull { it.key == k }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d?.label ?: k, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                HintButton(card.ruleset, k)
                FieldBox("${d?.value ?: 0}", {}, Modifier.width(90.dp), enabled = false)
            }
            d?.formula?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("护甲（手动填）", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
            HintButton(card.ruleset, "armor")
            FieldBox(card.background["armor"] ?: "", { setBg("armor", it) }, Modifier.width(90.dp))
        }
        Text("武器行快速检定：在下方武器卡点「检定」。", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

// ---------------- 职业选择二级菜单 ----------------

@Composable
private fun OccupationPicker(current: String, onPick: (OccupationPreset) -> Unit,
                             onCustom: (String) -> Unit, onDismiss: () -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    var custom by remember { mutableStateOf("") }
    AppDialog(onDismiss = onDismiss, title = "选择职业") {
        Text("大类 ▶ 收起 / ▼ 展开；点「就职」自动勾选本职技能并按公式重算职业点数。",
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Occupations.groups.forEach { g ->
            PickChip("${if (open == g) "▼" else "▶"}  $g", open == g) { open = if (open == g) null else g }
            if (open == g) Occupations.inGroup(g).forEach { p ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, color = Palette.Brass)
                        Button(onClick = { onPick(p) },
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) {
                            Text("就职")
                        }
                    }
                    Text("本职技能：" + p.skills.joinToString("，") + "。",
                        style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                    Text("信用评级：${p.credit}", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    Text("职业点数：${p.formula.replace("*", "×")}", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
            }
        }
        Text("自定义职业", fontWeight = FontWeight.Bold, color = Palette.Brass)
        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldBox(custom, { custom = it }, Modifier.weight(1f), placeholder = "输入职业名")
            TextButton(onClick = { if (custom.isNotBlank()) onCustom(custom.trim()) },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("使用") }
        }
        if (current.isNotBlank()) Text("当前职业：$current", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

// ---------------- 检定小页面 ----------------

@Composable
private fun CheckDialog(vm: AppViewModel, card: CharacterCard, desc: CheckDescriptor,
                        diffKey: String, advantage: Int, dcText: String,
                        outcome: Pair<RollResult, CheckOutcome>?,
                        onDiff: (String) -> Unit, onAdv: (Int) -> Unit, onDc: (String) -> Unit,
                        onRoll: () -> Unit, onDismiss: () -> Unit) {
    val rules = Ruleset.of(card.ruleset)
    val big by vm.bigText.collectAsState()
    AppDialog(onDismiss = onDismiss, title = "检定 · ${desc.fieldLabel}（${desc.baseValue}）") {
        Text("细调由技能卡开头预设带出，本次改动不回写预设。",
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        ChipFlow { rules.difficulties().forEach { df -> PickChip(df.label, diffKey == df.key) { onDiff(df.key) } } }
        if (card.ruleset == RulesetId.DND5E)
            FieldBox(dcText, onDc, Modifier.width(120.dp), label = "DC", numeric = true)
        Text("奖惩/优劣势档位 $advantage", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        ChipFlow { (-2..2).forEach { a -> PickChip("$a", advantage == a) { onAdv(a) } } }
        Button(onClick = onRoll,
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("投掷") }
        outcome?.let { (r, o) ->
            ResultCard(r, big, verdict = "${if (o.success) "达成" else "未达成"} · ${o.grade}")
            Text(o.detail, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}

// ---------------- 技能卡 ----------------

@Composable
private fun SkillBlock(
    vm: AppViewModel, card: CharacterCard,
    edit: ((CharacterCard) -> CharacterCard) -> Unit,
    setBg: (String, String) -> Unit, setCfg: (SkillConfig) -> Unit,
    diffKey: String, advantage: Int, dcText: String,
    onDiff: (String) -> Unit, onAdv: (Int) -> Unit, onDc: (String) -> Unit,
    onCheck: (CheckDescriptor) -> Unit
) {
    val preset = card.skillConfig.checkPreset
    var category by remember { mutableStateOf("全部技能") }
    var specGroup by remember { mutableStateOf<String?>(null) }
    var languageFor by remember { mutableStateOf<String?>(null) }
    var editCategorySkill by remember { mutableStateOf<String?>(null) }
    var newCustom by remember { mutableStateOf(false) }

    SectionTitle("技能 Skill")
    Panel {
        if (card.ruleset == RulesetId.DND5E) {
            DndSkillTable(card, edit, onCheck)
        } else {
            val cfg = card.skillConfig
            val keys = card.skills.keys.toList()
            fun baseOf(k: String): Int {
                if (specGroupOf(k, cfg.meta(k))?.autoBase == true) return card.attributes["edu"] ?: 0
                return cfg.meta(k).base.takeIf { it >= 0 }
                    ?: (SkillSpecs.slotOf(k)?.first?.defaultBase
                    ?: Coc7Rules.skillBase()[k]
                    ?: if (k == "闪避") (card.attributes["dex"] ?: 0) / 2 else 0)
            }
            if (card.skillConfig.rows.isEmpty()) LaunchedEffect(card.uuid) { vm.ensureStandardSkills(card.uuid) }
            fun parts(k: String) = Triple(
                card.background["skill_occ:$k"]?.toIntOrNull() ?: 0,
                card.background["skill_int:$k"]?.toIntOrNull() ?: 0,
                card.background["skill_growth:$k"]?.toIntOrNull() ?: 0)
            fun success(k: String): Int { val (o, i, g) = parts(k); return baseOf(k) + o + i + g }
            fun spent(k: String): Boolean = card.skills[k]?.let { it > baseOf(k) } == true ||
                    (parts(k).let { it.first + it.second + it.third } > 0)

            val occTotal = Ruleset.of(RulesetId.COC7).derivedValue(card, "occupation_points")
            val intTotal = Ruleset.of(RulesetId.COC7).derivedValue(card, "interest_points")
            val spentOcc = keys.sumOf { parts(it).first }
            val spentInt = keys.sumOf { parts(it).second }
            val occ = Occupations.preset(card.meta.occupation)

            // 职业信息【提示】条（来自基础信息选中的职业）
            if (occ != null || card.meta.occupation.isNotBlank()) {
                Box(Modifier.fillMaxWidth().background(Palette.Brass.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                    .padding(8.dp)) {
                    Text(buildString {
                        append("【提示】职业名：${card.meta.occupation}")
                        if (occ != null) {
                            append(" | 信用评级：${occ.credit}")
                            append(" | 本职技能：${occ.skills.joinToString("，")}。")
                        }
                    }, style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                }
            }

            // 点数条 + 上限 + 检定预设（技能卡片开头）
            Panel {
                Text("职业点数 $occTotal / 已用 $spentOcc / 剩余 ${occTotal - spentOcc}　" +
                        "兴趣点数 $intTotal / 已用 $spentInt / 剩余 ${intTotal - spentInt}",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Brass, fontWeight = FontWeight.Bold)
                Text("成功率上限（超出直接截断，多余点数退回预算）",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("本职", Modifier.width(48.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                    IntFieldBox(preset.limitOccupation, { v -> setCfg(cfg.copy(checkPreset = preset.copy(limitOccupation = v))) }, Modifier.width(72.dp))
                    HintButton(card.ruleset, "limit_occupation")
                    Text("其它", Modifier.width(48.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                    IntFieldBox(preset.limitOther, { v -> setCfg(cfg.copy(checkPreset = preset.copy(limitOther = v))) }, Modifier.width(72.dp))
                    HintButton(card.ruleset, "limit_other")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("全部", Modifier.width(48.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                    IntFieldBox(preset.limitAll, { v -> setCfg(cfg.copy(checkPreset = preset.copy(limitAll = v))) }, Modifier.width(72.dp))
                    HintButton(card.ruleset, "limit_all")
                    Text("默认 DC", Modifier.width(60.dp), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                    IntFieldBox(preset.dc, { v -> setCfg(cfg.copy(checkPreset = preset.copy(dc = v))) }, Modifier.width(72.dp))
                }
                Text("检定预设：默认难度 / 奖惩骰档位 / DC；检定小页面由它带出",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                ChipFlow { Ruleset.of(card.ruleset).difficulties().forEach { df ->
                    PickChip("默认 ${df.label}", preset.difficulty == df.key) {
                        setCfg(cfg.copy(checkPreset = preset.copy(difficulty = df.key))); onDiff(df.key)
                    } } }
                ChipFlow { (-2..2).forEach { a -> PickChip("档位 $a", preset.advantage == a) {
                    setCfg(cfg.copy(checkPreset = preset.copy(advantage = a))); onAdv(a)
                } } }
            }

            // 分类：单行横滑；按参考页可多类归属
            ChipScrollRow {
                SkillCategories.all.forEach { c -> PickChip(c, category == c) { category = c } }
            }

            fun visible(k: String): Boolean = category == "全部技能" || category in cfg.categoriesOf(k)
            // 取消未加点折叠：整类技能一律显示，已加点置顶
            val shown = keys.filter { visible(it) }.sortedByDescending { if (spent(it)) 1 else 0 }

            // 表格按参考页列：专职 / 技能名称 两列冻结 → 基础% 职业% 兴趣% 成长% 成功率% 困难50% 噩梦20%
            val cols = listOf(Col("专职", 60.dp), Col("技能名称", 220.dp), Col("基础%", 64.dp), Col("职业%", 68.dp),
                Col("兴趣%", 68.dp), Col("成长%", 68.dp), Col("成功率%", 76.dp),
                Col("困难 50%", 76.dp), Col("噩梦 20%", 76.dp), Col("分类", 84.dp),
                Col("检定", 60.dp), Col("", 44.dp))
            WideTable(cols, shown.size, frozenCount = 2) { c, r ->
                val k = shown[r]
                val b = baseOf(k)
                val (occPts, interest, growth) = parts(k)
                val s = success(k)
                val m = cfg.meta(k)
                val group = specGroupOf(k, m)
                fun put(field: String, v: Int) {
                    val limit = cfg.limitFor(m.occupation, preset)
                    var vv = v.coerceAtLeast(0)
                    val total = b +
                            (if (field.startsWith("skill_occ")) vv else occPts) +
                            (if (field.startsWith("skill_int")) vv else interest) +
                            (if (field.startsWith("skill_growth")) vv else growth)
                    if (total > limit) {
                        vv = (vv - (total - limit)).coerceAtLeast(0)
                        vm.notify("「$k」已截断至上限 $limit，多余点数退回预算")
                    }
                    val finalV = vv
                    setBg(field, if (finalV == 0) "" else finalV.toString())
                    edit { x -> val sk = x.skills.toMutableMap(); sk[k] = (b +
                            (if (field.startsWith("skill_occ")) finalV else occPts) +
                            (if (field.startsWith("skill_int")) finalV else interest) +
                            (if (field.startsWith("skill_growth")) finalV else growth))
                        .coerceAtMost(limit)
                    x.copy(skills = sk) }
                }
                when (c) {
                    0 -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Checkbox(checked = m.occupation, onCheckedChange = { v ->
                            val rows = cfg.rows.toMutableMap(); rows[k] = m.copy(occupation = v); setCfg(cfg.copy(rows = rows))
                        }, modifier = Modifier.size(26.dp),
                            colors = CheckboxDefaults.colors(checkedColor = Palette.Brass, uncheckedColor = Palette.Muted))
                    }
                    1 -> Row(verticalAlignment = Alignment.CenterVertically) {
                        if (group != null) {
                            // 空槽只显示一次组名，不再出现「生存 生存」
                            Text(group.label, style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                            Box(Modifier.height(30.dp).clip(RoundedCornerShape(6.dp))
                                .background(Palette.Brass.copy(alpha = 0.18f))
                                .clickable {
                                    if (group.key == "own" || group.key == "other_lang") languageFor = k
                                    else specGroup = "${group.key}|$k"
                                }.padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center) {
                                Text(m.spec.ifBlank { "选择类型" },
                                    style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                            }
                        } else Text(k, style = MaterialTheme.typography.bodySmall,
                            color = Palette.Parchment, fontWeight = if (spent(k)) FontWeight.Bold else FontWeight.Normal)
                    }
                    2 -> WText("$b", color = Palette.Muted)
                    3 -> IntFieldBox(occPts, { put("skill_occ:$k", it) }, Modifier.fillMaxWidth())
                    4 -> IntFieldBox(interest, { put("skill_int:$k", it) }, Modifier.fillMaxWidth())
                    5 -> IntFieldBox(growth, { put("skill_growth:$k", it) }, Modifier.fillMaxWidth())
                    6 -> WText("$s", bold = true)
                    7 -> WText("${s / 2}", color = Palette.Muted)
                    8 -> WText("${s / 5}", color = Palette.Muted)
                    9 -> TextButton(onClick = { editCategorySkill = k },
                        colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text(cfg.category(k)) }
                    10 -> TextButton(onClick = { onCheck(CheckDescriptor(card.ruleset, k, k, FieldType.SKILL, s, "1d100")) },
                        colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("检定") }
                    11 -> if (m.custom || group != null) TextButton(onClick = {
                        edit { x -> x.copy(skills = (x.skills - k).toMutableMap() as MutableMap<String, Int>) }
                    }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("×") }
                }
            }
            PickChip("＋ 自定义技能行", false) { newCustom = true }
            Text("已加点技能置顶；左侧复选框只勾本职，行内按钮才选专攻；分类只影响显示分组，可多类归属。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }

    // 语言细选菜单（图6 网格）
    languageFor?.let { k ->
        val cfg = card.skillConfig
        val group = specGroupOf(k, cfg.meta(k))
        var sel by remember(k) { mutableStateOf(cfg.meta(k).spec) }
        var custom by remember(k) { mutableStateOf("") }
        AppDialog(onDismiss = { languageFor = null }, title = "选择语言") {
            Text("可用语言：", style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
            ChipFlow {
                LanguageOptions.all.forEach { l -> PickChip(l, sel == l) { sel = l } }
            }
            FieldBox(custom, { custom = it }, Modifier.fillMaxWidth(), label = "自定义语言")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { languageFor = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("取消") }
                Button(onClick = {
                    val name = custom.trim().ifBlank { sel }
                    if (name.isNotBlank() && group != null) {
                        renameSpecRow(card, group, k, name, edit, setCfg, setBg, group.defaultBase)
                    }
                    languageFor = null
                }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("确认") }
            }
        }
    }

    // 专攻细选菜单（含自定义 + 存为我的预选 + 新增一行）
    specGroup?.let { sg ->
        val gKey = sg.substringBefore("|")
        val rowKey = sg.substringAfter("|", "")
        val group = SkillSpecs.group(gKey)
        val cfg = card.skillConfig
        var customName by remember { mutableStateOf("") }
        var customBase by remember { mutableStateOf((group?.defaultBase ?: 1).toString()) }
        AppDialog(onDismiss = { specGroup = null }, title = "细选 · ${group?.label ?: "自定义专攻"}") {
            if (group != null) {
                Text("COC7 里按专攻单独加点，不买总类；各专攻基础值不同。",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                ChipFlow {
                    group.options.forEach { o -> PickChip("${o.label} ${o.base}", false) {
                        if (rowKey.isNotBlank()) renameSpecRow(card, group, rowKey, o.label, edit, setCfg, setBg, o.base)
                        else addSpecRow(card, group, o.label, o.base, edit, setCfg) { }
                        specGroup = null
                    } }
                }
                Text("＋ 自定义…", fontWeight = FontWeight.Bold, color = Palette.Brass)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FieldBox(customName, { customName = it }, Modifier.weight(1f), label = "专攻名")
                    FieldBox(customBase, { customBase = it }, Modifier.width(80.dp), label = "基础%", numeric = true)
                }
                var savePreset by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = savePreset, onCheckedChange = { savePreset = it },
                        colors = CheckboxDefaults.colors(checkedColor = Palette.Brass, uncheckedColor = Palette.Muted))
                    Text("存为我的预选（随整库导出）", style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
                }
                Button(onClick = {
                    val name = customName.ifBlank { return@Button }
                    val cb = customBase.toIntOrNull() ?: group.defaultBase
                    if (rowKey.isNotBlank()) renameSpecRow(card, group, rowKey, name, edit, setCfg, setBg, cb)
                    else addSpecRow(card, group, name, cb, edit, setCfg) { }
                    if (savePreset) setCfg(cfg.copy(customSpecs = (cfg.customSpecs + "${group.key}:$name").toMutableList()))
                    specGroup = null
                }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("添加自定义专攻") }
                if (rowKey.isBlank()) PickChip("＋ 新增一行（默认专攻）", false) {
                    val o = group.options.firstOrNull()
                    if (o != null) addSpecRow(card, group, o.label, o.base, edit, setCfg) { }
                    specGroup = null
                }
            }
            cfg.customSpecs.filter { group == null || it.startsWith("${group.key}:") }.forEach { cs ->
                val name = cs.substringAfter(":")
                PickChip("我的预选 · $name", false) {
                    if (group != null) {
                        if (rowKey.isNotBlank()) renameSpecRow(card, group, rowKey, name, edit, setCfg, setBg, group.defaultBase)
                        else addSpecRow(card, group, name, group.defaultBase, edit, setCfg) { }
                    }
                    specGroup = null
                }
            }
        }
    }

    // 改分类弹层
    editCategorySkill?.let { k ->
        val cfg = card.skillConfig
        AppDialog(onDismiss = { editCategorySkill = null }, title = "分类 · $k") {
            Text("改分类只影响显示分组，不影响点数、成功率、本职与检定。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            ChipFlow { SkillCategories.all.filter { it != "全部技能" }.forEach { c ->
                PickChip(c, cfg.category(k) == c) {
                    val m = cfg.categoryOverrides.toMutableMap(); m[k] = c
                    setCfg(cfg.copy(categoryOverrides = m)); editCategorySkill = null
                } } }
            TextButton(onClick = {
                val m = cfg.categoryOverrides.toMutableMap(); m.remove(k)
                setCfg(cfg.copy(categoryOverrides = m)); editCategorySkill = null
            }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.Muted)) { Text("恢复默认归类") }
        }
    }

    // 自定义技能行
    if (newCustom) {
        var name by remember { mutableStateOf("") }
        var base by remember { mutableStateOf("1") }
        AppDialog(onDismiss = { newCustom = false }, title = "＋ 自定义技能") {
            Text("自己写技能名与基础%，COC7 里由 KP 裁定；和预置技能一样能加点、勾本职。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            FieldBox(name, { name = it }, Modifier.fillMaxWidth(), label = "技能名")
            FieldBox(base, { base = it }, Modifier.width(120.dp), label = "基础%", numeric = true)
            Button(onClick = {
                val k = name.ifBlank { return@Button }
                val b = base.toIntOrNull() ?: 1
                edit { x -> x.copy(skills = (x.skills + (k to b)).toMutableMap() as MutableMap<String, Int>) }
                val rows = card.skillConfig.rows.toMutableMap()
                rows[k] = SkillRowMeta(group = "", spec = "", custom = true, base = b, category = "其它")
                setCfg(card.skillConfig.copy(rows = rows))
                newCustom = false
            }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("添加") }
        }
    }
}

/** 由行名或行配置推断所属专攻组 */
private fun specGroupOf(k: String, m: SkillRowMeta): SpecGroup? {
    if (m.group.isNotBlank()) return SkillSpecs.group(m.group)
    SkillSpecs.slotOf(k)?.let { return it.first }
    val head = k.substringBefore("(").trim()
    return SkillSpecs.groups.firstOrNull { it.label == head }
}

/** 行内改专攻：迁移技能值、加点与行配置，不动本职勾选与分类 */
private fun renameSpecRow(card: CharacterCard, group: SpecGroup, oldKey: String, spec: String,
                          edit: ((CharacterCard) -> CharacterCard) -> Unit,
                          setCfg: (SkillConfig) -> Unit, setBg: (String, String) -> Unit,
                          newBase: Int? = null) {
    val newKey = SkillSpecs.display(group.key, spec)
    if (newKey == oldKey) return
    val value = card.skills[oldKey] ?: 0
    val b = card.background.toMutableMap()
    listOf("skill_occ", "skill_int", "skill_growth").forEach { p ->
        val v = b["$p:$oldKey"]
        if (!v.isNullOrBlank()) { b["$p:$newKey"] = v; b.remove("$p:$oldKey") }
    }
    val rows = card.skillConfig.rows.toMutableMap()
    val meta = rows[oldKey] ?: SkillRowMeta()
    val oldBase = meta.base.takeIf { it >= 0 } ?: (SkillSpecs.slotOf(oldKey)?.first?.defaultBase ?: group.defaultBase)
    // 选中专攻后按规则书专攻基础值重算，已投入的点数保留
    val nb = newBase ?: group.options.firstOrNull { it.label == spec }?.base ?: oldBase
    val newValue = if (group.autoBase) (card.attributes["edu"] ?: 0)
        else (value - oldBase + nb).coerceAtLeast(0)
    rows.remove(oldKey)
    rows[newKey] = meta.copy(group = group.key, spec = spec, base = if (group.autoBase) 0 else nb,
        category = SkillCategories.categoryOfGroup(group.key))
    val finalValue = newValue
    edit { x -> x.copy(skills = ((x.skills - oldKey) + (newKey to finalValue)).toMutableMap() as MutableMap<String, Int>,
        background = b) }
    setCfg(card.skillConfig.copy(rows = rows))
}

private fun addSpecRow(card: CharacterCard, group: SpecGroup, spec: String, base: Int,
                       edit: ((CharacterCard) -> CharacterCard) -> Unit,
                       setCfg: (SkillConfig) -> Unit, close: () -> Unit) {
    val k = SkillSpecs.display(group.key, spec)
    val value = if (group.autoBase) (card.attributes["edu"] ?: 0) else base
    edit { x -> x.copy(skills = (x.skills + (k to value)).toMutableMap() as MutableMap<String, Int>) }
    val rows = card.skillConfig.rows.toMutableMap()
    rows[k] = SkillRowMeta(group = group.key, spec = spec, base = base,
        category = SkillCategories.categoryOfGroup(group.key))
    setCfg(card.skillConfig.copy(rows = rows))
    close()
}

/** DND5e 技能表：属性调整 / 熟练 / 合计加值 + 豁免行 */
@Composable
private fun DndSkillTable(card: CharacterCard, edit: ((CharacterCard) -> CharacterCard) -> Unit,
                          onCheck: (CheckDescriptor) -> Unit) {
    val r = Dnd5eRules
    val ability = mapOf(
        "运动" to "str", "杂技" to "dex", "巧手" to "dex", "隐匿" to "dex",
        "奥秘" to "int", "历史" to "int", "调查" to "int", "自然" to "int", "宗教" to "int",
        "驯兽" to "wis", "洞悉" to "wis", "医药" to "wis", "察觉" to "wis", "求生" to "wis",
        "欺瞒" to "cha", "威吓" to "cha", "表演" to "cha", "游说" to "cha")
    val keys = (ability.keys + r.attributeKeys().map { "豁免:$it" }).toList()
    val cols = listOf(Col("技能 / 豁免", 140.dp), Col("属性调整", 90.dp), Col("熟练", 80.dp),
        Col("合计加值", 90.dp), Col("?", 36.dp), Col("检定", 64.dp))
    WideTable(cols, keys.size, frozenCount = 1) { c, row ->
        val k = keys[row]
        val attr = if (k.startsWith("豁免:")) k.removePrefix("豁免:") else ability[k] ?: "wis"
        val modValue = Math.floorDiv((card.attributes[attr] ?: 10) - 10, 2)
        val bonus = modValue + r.proficiency(card) * (card.skills[k] ?: 0)
        when (c) {
            0 -> WText(k)
            1 -> WText("$modValue", color = Palette.Muted)
            2 -> IntFieldBox(card.skills[k] ?: 0, { v -> edit { x ->
                val s = x.skills.toMutableMap(); s[k] = v.coerceIn(0, 2); x.copy(skills = s)
            } }, Modifier.fillMaxWidth())
            3 -> WText("$bonus", bold = true)
            4 -> HintButton(card.ruleset, if (k.startsWith("豁免:")) "save" else "skill_bonus")
            5 -> TextButton(onClick = { onCheck(CheckDescriptor(card.ruleset, k, k,
                if (k.startsWith("豁免:")) FieldType.SAVE else FieldType.SKILL, bonus, "1d20")) },
                colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("检定") }
        }
    }
    Text("熟练 0=未受训 1=熟练 2=专家（加值加倍）；合计加值即 d20 判定加值。DND5e 无专攻机制，只保留自定义技能行。",
        style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    var custom by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    PickChip("＋ 自定义技能行", false) { custom = true }
    if (custom) AppDialog(onDismiss = { custom = false }, title = "＋ 自定义技能行") {
        FieldBox(name, { name = it }, Modifier.fillMaxWidth(), label = "名称")
        Button(onClick = { val k = name.ifBlank { return@Button }
            edit { x -> x.copy(skills = (x.skills + (k to 0)).toMutableMap() as MutableMap<String, Int>) }
            custom = false }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("添加") }
    }
}

// ---------------- 武器卡 ----------------

@Composable
private fun WeaponBlock(vm: AppViewModel, card: CharacterCard,
                        edit: ((CharacterCard) -> CharacterCard) -> Unit,
                        onCheck: (CheckDescriptor) -> Unit) {
    var pickerRow by remember { mutableStateOf<Int?>(null) }
    var skillRow by remember { mutableStateOf<Int?>(null) }
    Block("武器 Weapons", card.ruleset, "weapon_name") {
        val w = card.weapons
        val cols = listOf(Col("武器名称", 140.dp), Col("使用技能", 140.dp), Col("成功率", 80.dp),
            Col("伤害", 110.dp), Col("射程", 100.dp), Col("贯穿", 60.dp), Col("次数", 80.dp),
            Col("装弹量", 80.dp), Col("故障率", 70.dp), Col("年代", 90.dp), Col("价格", 90.dp),
            Col("?", 36.dp), Col("检定", 64.dp), Col("", 50.dp))
        WideTable(cols, w.size, frozenCount = 3) { c, r ->
            val wp = w[r]
            fun upd(f: (Weapon) -> Weapon) = edit { x ->
                val l = x.weapons.toMutableList(); l[r] = f(l[r]); x.copy(weapons = l)
            }
            when (c) {
                0 -> TextButton(onClick = { pickerRow = r },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) {
                    Text(wp.name.ifBlank { "点击选择武器" }, style = MaterialTheme.typography.bodySmall)
                }
                1 -> TextButton(onClick = { skillRow = r },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Parchment)) {
                    Text(wp.skill.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall)
                }
                2 -> IntFieldBox(wp.successRate(), { v -> upd { it.copy(success = v, rate = v) } }, Modifier.fillMaxWidth())
                3 -> FieldBox(wp.damage, { v -> upd { it.copy(damage = v) } }, Modifier.fillMaxWidth())
                4 -> FieldBox(wp.range, { v -> upd { it.copy(range = v) } }, Modifier.fillMaxWidth())
                5 -> Checkbox(checked = wp.pierce, onCheckedChange = { v -> upd { it.copy(pierce = v) } },
                    colors = CheckboxDefaults.colors(checkedColor = Palette.Brass, uncheckedColor = Palette.Muted))
                6 -> FieldBox(wp.uses, { v -> upd { it.copy(uses = v) } }, Modifier.fillMaxWidth())
                7 -> FieldBox(wp.ammo, { v -> upd { it.copy(ammo = v) } }, Modifier.fillMaxWidth())
                8 -> FieldBox(wp.malfunction, { v -> upd { it.copy(malfunction = v) } }, Modifier.fillMaxWidth())
                9 -> FieldBox(wp.era, { v -> upd { it.copy(era = v) } }, Modifier.fillMaxWidth())
                10 -> FieldBox(wp.price, { v -> upd { it.copy(price = v) } }, Modifier.fillMaxWidth())
                11 -> HintButton(card.ruleset, "weapon_name")
                12 -> TextButton(onClick = { onCheck(CheckDescriptor(card.ruleset, "weapon:${wp.name}", wp.name,
                    FieldType.WEAPON, wp.successRate(), "1d100")) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("检定") }
                13 -> TextButton(onClick = { edit { x ->
                    val l = x.weapons.toMutableList(); l.removeAt(r); x.copy(weapons = l) } },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("×") }
            }
        }
        TextButton(onClick = { edit { x -> x.copy(weapons = (x.weapons + Weapon()).toMutableList()) } },
            colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("＋ 新增武器行（再点名称选预置）") }
        Text("点击「武器名称」打开武器库弹层装备预置；点击「使用技能」从预置清单或本卡技能选择。",
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }

    pickerRow?.let { r ->
        WeaponPicker(vm, card.ruleset,
            onEquip = { p -> edit { x ->
                val l = x.weapons.toMutableList()
                if (l.size <= r) while (l.size <= r) l += Weapon()
                l[r] = Weapon(name = p.name, skill = p.skill, success = card.skills[p.skill] ?: 0,
                    damage = p.damage, range = p.range, pierce = p.pierce, uses = p.uses,
                    ammo = p.ammo, malfunction = p.malfunction, era = p.era, price = p.price)
                x.copy(weapons = l) }
                pickerRow = null },
            onRemove = { edit { x -> val l = x.weapons.toMutableList(); if (r < l.size) l.removeAt(r); x.copy(weapons = l) }; pickerRow = null },
            onDismiss = { pickerRow = null })
    }

    skillRow?.let { r ->
        AppDialog(onDismiss = { skillRow = null }, title = "选择使用技能") {
            var custom by remember { mutableStateOf("") }
            ChipFlow {
                (WeaponSkills.of(card.ruleset) + card.skills.keys.toList()).distinct().forEach { s ->
                    PickChip(s, false) {
                        edit { x -> val l = x.weapons.toMutableList()
                            if (r < l.size) l[r] = l[r].copy(skill = s, success = x.skills[s] ?: 0)
                            x.copy(weapons = l) }
                        skillRow = null
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FieldBox(custom, { custom = it }, Modifier.weight(1f), label = "自定义技能名")
                TextButton(onClick = { edit { x -> val l = x.weapons.toMutableList()
                    if (r < l.size) l[r] = l[r].copy(skill = custom)
                    x.copy(weapons = l) }; skillRow = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.Brass)) { Text("使用") }
            }
        }
    }
}

/** 武器库弹层：顶部自定义/移除当前武器，分类手风琴，武器卡片 3 列字段 + 装备 */
@Composable
private fun WeaponPicker(vm: AppViewModel, ruleset: RulesetId,
                         onEquip: (WeaponPreset) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val templates = vm.weaponTemplatesFor(ruleset)
    val cats = templates.map { it.category }.distinct()
    var open by remember { mutableStateOf<String?>(cats.firstOrNull()) }
    var customMode by remember { mutableStateOf(false) }
    AppDialog(onDismiss = onDismiss, title = "选择武器") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            PickChip("自定义", customMode) { customMode = !customMode }
            PickChip("移除当前武器", false) { onRemove() }
        }
        if (customMode) {
            var name by remember { mutableStateOf("") }
            var skill by remember { mutableStateOf("") }
            var damage by remember { mutableStateOf("") }
            var range by remember { mutableStateOf("") }
            FieldBox(name, { name = it }, Modifier.fillMaxWidth(), label = "武器名")
            FieldBox(skill, { skill = it }, Modifier.fillMaxWidth(), label = "使用技能")
            FieldBox(damage, { damage = it }, Modifier.fillMaxWidth(), label = "伤害")
            FieldBox(range, { range = it }, Modifier.fillMaxWidth(), label = "射程")
            Button(onClick = {
                val p = WeaponPreset(name.ifBlank { "自定义武器" }, "自定义", skill, damage, range,
                    false, "1", "", "", "", "")
                vm.saveWeaponTemplate(p); onEquip(p)
            }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("保存并装备") }
            Text("自定义模板按规则集分开存本机，可随时移除（整库导出携带）。",
                style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        cats.forEach { cat ->
            PickChip("${if (open == cat) "▼" else "▶"}  $cat", open == cat) { open = if (open == cat) null else cat }
            if (open == cat) templates.filter { it.category == cat }.forEach { p ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${p.name}【${p.skill}】", Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Palette.Brass)
                        Button(onClick = { onEquip(p) },
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Brass, contentColor = Palette.Ink)) { Text("装备") }
                    }
                    PresetGridRow("伤害：${p.damage}", "次数：${p.uses}", "贯穿：${if (p.pierce) "贯穿" else "非贯穿"}")
                    PresetGridRow("射程：${p.range}", "装弹量：${p.ammo}", "故障率：${p.malfunction}")
                    PresetGridRow("年代：${p.era}", "价格：${p.price}", "")
                    if (p.category == "自定义") TextButton(onClick = { vm.deleteWeaponTemplate(p) },
                        colors = ButtonDefaults.textButtonColors(contentColor = Palette.Error)) { Text("移除此模板") }
                }
            }
        }
    }
}

@Composable
private fun PresetGridRow(a: String, b: String, c: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(a, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
        Text(b, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
        Text(c, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.Parchment)
    }
}
