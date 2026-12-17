package com.yuanbao.trpgtoolbox

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yuanbao.trpgtoolbox.core.*
import com.yuanbao.trpgtoolbox.data.AppDatabase
import com.yuanbao.trpgtoolbox.data.Repository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.UUID

data class PendingImport(
    val parsed: ParsedFile,
    val cards: List<CharacterCard>,
    val sameUuidCount: Int,
    val conflictedCount: Int,
    val summary: String
)

/** 战斗盘展示行：由存档的 combatUuids + 角色库/敌人实例现场拼出 */
data class Combatant(
    val uuid: String,
    val name: String,
    val isEnemy: Boolean,
    val hp: Int,
    val maxHp: Int,
    val initiative: Int,
    val avatar: String = "",
    val status: List<String> = emptyList()
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(AppDatabase.get(app).dao())
    private val roller = DiceRoller()
    private val prefs = app.getSharedPreferences("trpg_settings", Context.MODE_PRIVATE)

    val characters: StateFlow<List<CharacterCard>> = repo.characters.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val monsters: StateFlow<List<MonsterCard>> = repo.monsters.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val modules: StateFlow<List<ModuleDoc>> = repo.modules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val relations: StateFlow<List<Relation>> = repo.relations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sessions: StateFlow<List<SessionRecord>> = repo.sessions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val timeline: StateFlow<List<TimelineNode>> = repo.allTimeline.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val logs: StateFlow<List<RollLogEntry>> = repo.logs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val enemies: StateFlow<List<EnemyInstance>> = repo.enemies.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val archives: StateFlow<List<KpArchive>> = repo.archives.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val weaponTemplates: StateFlow<List<WeaponPreset>> = repo.weaponTemplates.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val avatarMap: StateFlow<Map<String, String>> =
        repo.avatars.map { l -> l.associate { it.uuid to it.data } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _diceInput = MutableStateFlow("1d100")
    val diceInput: StateFlow<String> = _diceInput
    private val _lastRoll = MutableStateFlow<RollResult?>(null)
    val lastRoll: StateFlow<RollResult?> = _lastRoll
    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message
    private val _pending = MutableStateFlow<PendingImport?>(null)
    val pendingImport: StateFlow<PendingImport?> = _pending
    private val _bigText = MutableStateFlow(prefs.getBoolean("big_text", false))
    val bigText: StateFlow<Boolean> = _bigText
    private val _exportReady = MutableStateFlow<String?>(null)
    val exportReady: StateFlow<String?> = _exportReady
    private val _openArchiveId = MutableStateFlow<String?>(null)
    val openArchiveId: StateFlow<String?> = _openArchiveId
    val currentArchive: StateFlow<KpArchive?> = combine(_openArchiveId, archives) { id, l ->
        l.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val shortcuts = listOf("1d100", "d20优势", "d20劣势", "3d6", "4d6kh3", "1d8+3", "1d100b1", "1d100p1")

    fun notify(s: String) { _message.value = s }
    fun clearMessage() { _message.value = "" }
    fun setDiceInput(s: String) { _diceInput.value = s }
    fun setBigText(b: Boolean) { _bigText.value = b; prefs.edit().putBoolean("big_text", b).apply() }

    private fun nextSeq(): Long = (timeline.value.maxOfOrNull { it.seq } ?: 0) + 1

    // ---------------- 骰子与日志 ----------------

    fun roll(expr: String = _diceInput.value): RollResult? = try {
        val r = roller.roll(expr)
        _lastRoll.value = r
        viewModelScope.launch {
            repo.saveLog(RollLogEntry(expression = expr, diceDetail = r.detail, total = r.total))
        }
        r
    } catch (e: Exception) { notify("骰式错误：${e.message}"); null }

    /** 判定卡片纯掷骰（无判定项）：日志只记时间与结果 */
    fun rollRaw(archiveId: String?, expr: String, hidden: Boolean) {
        try {
            val r = roller.roll(expr)
            if (!hidden) _lastRoll.value = r
            viewModelScope.launch {
                // 打码只切显示开关：真实逐骰与合计始终落库，揭示后才有结果可看
                repo.saveLog(RollLogEntry(expression = expr, diceDetail = r.detail,
                    total = r.total, hidden = hidden, revealed = !hidden,
                    secret = hidden,
                    archiveId = archiveId, sessionId = archives.value.firstOrNull { it.id == archiveId }?.sessionId))
            }
            notify(if (hidden) "暗骰已记录（结果打码）" else "已投掷")
        } catch (e: Exception) { notify("骰式错误：${e.message}") }
    }

    fun revealLog(id: String) {
        viewModelScope.launch {
            logs.value.firstOrNull { it.id == id }?.let { repo.saveLog(it.copy(hidden = false, revealed = true)) }
            notify("已揭示暗骰结果")
        }
    }

    /** 揭示后重新打码，可与揭示反复切换；secret 不变，仍归暗骰页 */
    fun hideLog(id: String) {
        viewModelScope.launch {
            logs.value.firstOrNull { it.id == id }?.let { repo.saveLog(it.copy(hidden = true)) }
            notify("已恢复隐藏")
        }
    }

    fun deleteLog(id: String) {
        viewModelScope.launch { repo.deleteLog(id); notify("已删除该条记录") }
    }

    fun clearLogs() { viewModelScope.launch { repo.clearLogs(); notify("检定日志已清空") } }

    // ---------------- 检定（判定卡片 / 技能卡通用） ----------------

    /**
     * 统一判定入口：把判定项（属性/技能/武器）带进日志。
     * 暗骰不写首页结果区，只在揭示后于日志可见。
     */
    fun performCheck(
        desc: CheckDescriptor,
        difficultyKey: String, advantage: Int, dc: Int?,
        cardUuid: String? = null, cardName: String = "",
        hidden: Boolean = false, archiveId: String? = null
    ): Pair<RollResult, CheckOutcome>? {
        val rules = Ruleset.of(desc.ruleset)
        val expr = rules.buildDice(desc, advantage)
        val r = try { roller.roll(expr) } catch (e: Exception) { notify("骰式错误：${e.message}"); return null }
        val diff = rules.difficulty(difficultyKey)
        val outcome = rules.evaluate(desc, diff, dc, r)
        val final = rules.finalTotal(desc, r)
        if (!hidden) _lastRoll.value = r
        viewModelScope.launch {
            repo.saveLog(RollLogEntry(
                cardUuid = cardUuid, cardName = cardName, expression = expr,
                diceDetail = r.detail, total = final,
                fieldKey = desc.fieldKey, fieldLabel = desc.fieldLabel,
                difficulty = diff.label, advantage = advantage, grade = outcome.grade,
                hidden = hidden, revealed = !hidden, secret = hidden, archiveId = archiveId,
                sessionId = archives.value.firstOrNull { it.id == archiveId }?.sessionId
            ))
        }
        return r to outcome
    }

    /** 从卡面生成可判定项；敌人实例用 checkItems + 武器 */
    fun descriptorsFor(uuid: String): List<CheckDescriptor> {
        characters.value.firstOrNull { it.uuid == uuid }?.let { return Ruleset.of(it.ruleset).descriptors(it) }
        val e = enemies.value.firstOrNull { it.uuid == uuid } ?: return emptyList()
        val out = mutableListOf<CheckDescriptor>()
        e.checkItems.forEach { (k, v) -> out += CheckDescriptor(e.ruleset, k, k, FieldType.SKILL, v,
            if (e.ruleset == RulesetId.COC7) "1d100" else "1d20", "敌人判定项") }
        e.weapons.forEach { w -> if (w.name.isNotBlank())
            out += CheckDescriptor(e.ruleset, "weapon:${w.name}", w.name, FieldType.WEAPON, w.successRate(),
                if (e.ruleset == RulesetId.COC7) "1d100" else "1d20", "使用技能：${w.skill}") }
        return out
    }

    fun descriptorFor(uuid: String, fieldKey: String): CheckDescriptor? =
        descriptorsFor(uuid).firstOrNull { it.fieldKey == fieldKey }

    // ---------------- 人物卡 ----------------

    private fun defaultSkillConfig(card: CharacterCard): SkillConfig {
        val occ = Occupations.of(card.meta.occupation)
        val rows = mutableMapOf<String, SkillRowMeta>()
        card.skills.keys.forEach { k ->
            val slot = SkillSpecs.slotOf(k)
            val head = k.substringBefore("(").trim()
            val g = slot?.first ?: SkillSpecs.groups.firstOrNull { it.label == head }
            val key = slot?.first?.key ?: g?.key ?: ""
            val spec = if (k.contains("(")) k.substringAfter("(").removeSuffix(")") else ""
            val isOcc = k in occ || (g != null && occ.any {
                it == g.label || it == "$head($spec)" || (spec.isBlank() && it.startsWith("$head("))
            })
            rows[k] = SkillRowMeta(
                group = key, spec = spec, occupation = isOcc,
                category = if (key.isNotBlank()) SkillCategories.categoryOfGroup(key) else SkillCategories.of(k),
                base = if (slot != null) slot.first.defaultBase else -1
            )
        }
        return SkillConfig(rows = rows)
    }

    /**
     * 旧卡补齐：规则书标准技能 + 固定专攻槽（母语 1、外语 2、其余各 3）。
     * 旧卡里的裸组名键与「组(专攻)」预填行迁移进槽位并保留加点，幂等；
     * 打开人物卡编辑页时调用一次。
     */
    fun ensureStandardSkills(uuid: String) {
        val card = characters.value.firstOrNull { it.uuid == uuid } ?: return
        if (card.ruleset != RulesetId.COC7) return
        val skills = card.skills.toMutableMap()
        val bg = card.background.toMutableMap()
        val rows = card.skillConfig.rows.toMutableMap()
        var changed = false

        // 1) 旧专攻键 → 固定槽位
        SkillSpecs.groups.filter { it.key != "own" }.forEach { g ->
            val old = skills.keys.filter { k ->
                SkillSpecs.slotOf(k) == null &&
                    (k == g.label || k.substringBefore("(").trim() == g.label)
            }
            var idx = 1
            for (k in old) {
                if (idx > SkillSpecs.slotCount(g.key)) break
                val sk = SkillSpecs.slotKey(g.key, idx)
                idx++
                if (sk in skills) continue
                val spec = if (k.contains("(")) k.substringAfter("(").removeSuffix(")") else ""
                val value = skills.remove(k) ?: g.defaultBase
                skills[sk] = value
                listOf("skill_occ", "skill_int", "skill_growth").forEach { p ->
                    bg["$p:$k"]?.let { bg["$p:$sk"] = it; bg.remove("$p:$k") }
                }
                val m = rows.remove(k) ?: SkillRowMeta()
                rows[sk] = m.copy(group = g.key, spec = spec,
                    category = SkillCategories.categoryOfGroup(g.key),
                    base = if (spec.isBlank()) g.defaultBase
                    else g.options.firstOrNull { it.label == spec }?.base ?: g.defaultBase)
                changed = true
            }
        }

        // 2) 补齐规则书标准技能与剩余槽位
        val need = (Coc7Rules.skillBase() + Coc7Rules.slotSkills()).toMutableMap()
        need["母语"] = card.attributes["edu"] ?: 0
        need["闪避"] = (card.attributes["dex"] ?: 0) / 2
        val missing = need.filterKeys { it !in skills }
        if (missing.isNotEmpty()) { skills.putAll(missing); changed = true }
        if (!changed) return

        val fresh = card.copy(skills = skills, background = bg)
        val cfg = defaultSkillConfig(fresh)
        val merged = cfg.rows.toMutableMap()
        rows.filterKeys { it in skills }.forEach { (k, m) ->
            val d = cfg.rows[k] ?: SkillRowMeta()
            merged[k] = d.copy(group = m.group.ifBlank { d.group }, spec = m.spec,
                base = m.base, category = m.category.ifBlank { d.category }, custom = m.custom)
        }
        viewModelScope.launch {
            repo.saveCard(fresh.copy(skillConfig = cfg.copy(
                rows = merged,
                categoryOverrides = card.skillConfig.categoryOverrides,
                customSpecs = card.skillConfig.customSpecs,
                checkPreset = card.skillConfig.checkPreset
            )))
        }
    }

    fun newCard(ruleset: RulesetId, name: String, randomize: Boolean = true) {
        viewModelScope.launch {
            val rules = Ruleset.of(ruleset)
            val card = CharacterCard(ruleset = ruleset, meta = Meta(name = name))
            if (randomize) {
                when (ruleset) {
                    RulesetId.COC7 -> Coc7Rules.attributeKeys().forEach { k ->
                        val spec = if (Coc7Rules.attributeDice(k).startsWith("(2d6")) "2d6+6" else "3d6"
                        card.attributes[k] = roller.roll(spec).total * 5
                    }
                    RulesetId.DND5E -> {
                        Dnd5eRules.attributeKeys().forEach { k -> card.attributes[k] = roller.roll("4d6kh3").total }
                        card.attributes["level"] = 1
                    }
                }
            }
            if (ruleset == RulesetId.COC7) card.skills.putAll(Coc7Rules.initialSkills(card))
            else card.skills.putAll(rules.skillBase())
            val maxHp = rules.derivedValue(card, "hp_max")
            card.current["hp"] = maxHp
            if (ruleset == RulesetId.COC7) {
                card.current["mp"] = rules.derivedValue(card, "mp_max")
                card.current["san"] = rules.derivedValue(card, "san_init")
            }
            repo.saveCard(card.copy(skillConfig = defaultSkillConfig(card)))
            notify("已创建 ${card.displayName()}")
        }
    }

    fun saveCard(card: CharacterCard) {
        viewModelScope.launch { repo.saveCard(card.copy(updatedAt = System.currentTimeMillis(), baseRevision = card.baseRevision + 1)); notify("已保存") }
    }

    /** 编辑态退出页面自动落库，避免打字间反复写库刷版本 */
    fun autoSaveCard(card: CharacterCard) {
        viewModelScope.launch { repo.saveCard(card.copy(updatedAt = System.currentTimeMillis(), baseRevision = card.baseRevision + 1)) }
    }
    fun autoSaveMonster(m: MonsterCard) { viewModelScope.launch { repo.saveMonster(m) } }

    fun deleteCard(card: CharacterCard) {
        viewModelScope.launch { repo.deleteCard(card.uuid); notify("已删除 ${card.displayName()}") }
    }

    fun updateAttribute(card: CharacterCard, key: String, value: Int) {
        val c = card.copy(attributes = card.attributes.toMutableMap())
        c.attributes[key] = value
        saveCard(c)
    }

    fun updateSkill(card: CharacterCard, key: String, value: Int) {
        val c = card.copy(skills = card.skills.toMutableMap())
        c.skills[key] = value
        saveCard(c)
    }

    /** 手动覆写派生值（写 overrides，不改当前状态值） */
    fun toggleOverride(card: CharacterCard, key: String, value: Int) {
        val c = card.copy(overrides = card.overrides.toMutableMap())
        if (c.overrides.containsKey(key)) c.overrides.remove(key) else c.overrides[key] = value
        saveCard(c)
    }

    // ---------------- 库 ----------------

    fun saveMonster(m: MonsterCard) { viewModelScope.launch { repo.saveMonster(m); notify("敌人模板已保存") } }
    fun deleteMonster(m: MonsterCard) { viewModelScope.launch { repo.deleteMonster(m.uuid); notify("敌人模板已删除") } }
    fun saveModule(m: ModuleDoc) { viewModelScope.launch { repo.saveModule(m); notify("模组已保存") } }
    fun deleteModule(m: ModuleDoc) { viewModelScope.launch { repo.deleteModule(m.uuid); notify("模组已删除") } }

    fun linkCharacterToModule(cardUuid: String, moduleUuid: String) {
        viewModelScope.launch {
            repo.saveRelation(Relation(type = RelationType.CHARACTER_PLAYED_MODULE, fromUuid = cardUuid, toUuid = moduleUuid))
            notify("已建立「经历过模组」关联")
        }
    }

    fun linkMonsterToModule(monsterUuid: String, moduleUuid: String) {
        viewModelScope.launch {
            repo.saveRelation(Relation(type = RelationType.MONSTER_APPEARS_IN_MODULE, fromUuid = monsterUuid, toUuid = moduleUuid))
            notify("已建立「在模组出场」关联")
        }
    }

    fun addTag(kind: String, uuid: String, tag: String) {
        if (tag.isBlank()) return
        viewModelScope.launch {
            when (kind) {
                "card" -> characters.value.firstOrNull { it.uuid == uuid }?.let { saveCard(it.copy(customTags = (it.customTags + tag).toMutableList())) }
                "monster" -> monsters.value.firstOrNull { it.uuid == uuid }?.let { repo.saveMonster(it.copy(customTags = (it.customTags + tag).toMutableList())) }
                "module" -> modules.value.firstOrNull { it.uuid == uuid }?.let { repo.saveModule(it.copy(customTags = (it.customTags + tag).toMutableList())) }
            }
        }
    }

    fun removeTag(kind: String, uuid: String, tag: String) {
        viewModelScope.launch {
            when (kind) {
                "card" -> characters.value.firstOrNull { it.uuid == uuid }?.let { saveCard(it.copy(customTags = (it.customTags - tag).toMutableList())) }
                "monster" -> monsters.value.firstOrNull { it.uuid == uuid }?.let { repo.saveMonster(it.copy(customTags = (it.customTags - tag).toMutableList())) }
                "module" -> modules.value.firstOrNull { it.uuid == uuid }?.let { repo.saveModule(it.copy(customTags = (it.customTags - tag).toMutableList())) }
            }
        }
    }

    // ---------------- 头像 ----------------

    /** 从相册选图：压缩 256×256 JPEG → base64 存本机，卡里只存相对名 */
    fun setAvatar(uri: Uri, uuid: String, kind: String) {
        viewModelScope.launch {
            try {
                val stream = getApplication<Application>().contentResolver.openInputStream(uri) ?: return@launch
                val bmp = BitmapFactory.decodeStream(stream) ?: return@launch
                stream.close()
                val w = bmp.width; val h = bmp.height
                val side = minOf(w, h).coerceAtLeast(1)
                val cropped = Bitmap.createBitmap(bmp, (w - side) / 2, (h - side) / 2, side, side)
                val scaled = Bitmap.createScaledBitmap(cropped, 256, 256, true)
                val bos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 80, bos)
                val data = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                repo.saveAvatar(uuid, data)
                when (kind) {
                    "card" -> characters.value.firstOrNull { it.uuid == uuid }?.let { repo.saveCard(it.copy(avatar = "avatar:$uuid")) }
                    "monster" -> monsters.value.firstOrNull { it.uuid == uuid }?.let { repo.saveMonster(it.copy(avatar = "avatar:$uuid")) }
                    "module" -> modules.value.firstOrNull { it.uuid == uuid }?.let { repo.saveModule(it.copy(avatar = "avatar:$uuid")) }
                }
                notify("头像已设置（仅本机保存）")
            } catch (e: Exception) { notify("头像读取失败：${e.message}") }
        }
    }

    fun removeAvatar(uuid: String, kind: String) {
        viewModelScope.launch {
            repo.deleteAvatar(uuid)
            when (kind) {
                "card" -> characters.value.firstOrNull { it.uuid == uuid }?.let { repo.saveCard(it.copy(avatar = "")) }
                "monster" -> monsters.value.firstOrNull { it.uuid == uuid }?.let { repo.saveMonster(it.copy(avatar = "")) }
                "module" -> modules.value.firstOrNull { it.uuid == uuid }?.let { repo.saveModule(it.copy(avatar = "")) }
            }
            notify("已移除头像")
        }
    }

    fun avatarData(uuid: String): String = avatarMap.value[uuid] ?: ""

    // ---------------- 自定义武器模板 ----------------

    fun saveWeaponTemplate(w: WeaponPreset) {
        viewModelScope.launch { repo.saveWeaponTemplate(w); notify("武器模板已保存") }
    }
    fun deleteWeaponTemplate(w: WeaponPreset) {
        viewModelScope.launch { repo.deleteWeaponTemplate("${w.name}|${w.category}"); notify("武器模板已移除") }
    }
    fun weaponTemplatesFor(id: RulesetId): List<WeaponPreset> =
        (WeaponPresets.of(id) + weaponTemplates.value).distinctBy { it.name + it.category }

    // ---------------- 导入导出（SAF） ----------------

    fun writeUri(uri: Uri, text: String): Boolean = try {
        getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        notify("已导出文件")
        true
    } catch (e: Exception) { notify("导出失败：${e.message}"); false }

    fun readUri(uri: Uri): String? = try {
        getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
    } catch (e: Exception) { notify("读取失败：${e.message}"); null }

    /** 单卡导出：默认不带头像，可开「含头像」 */
    fun exportCard(card: CharacterCard, delta: SessionDelta? = null, withAvatar: Boolean = false): String =
        CardJson.encodeCharacter(card, delta, if (withAvatar) avatarData(card.uuid).takeIf { it.isNotBlank() } else null).toString(2)

    fun exportBundleText(): String = CardJson.encodeBundle(LibraryBundle(
        characters = characters.value.toMutableList(),
        monsters = monsters.value.toMutableList(),
        modules = modules.value.toMutableList(),
        relations = relations.value.toMutableList(),
        sessions = sessions.value.toMutableList(),
        timeline = timeline.value.toMutableList(),
        rollLogs = logs.value.toMutableList(),
        enemies = enemies.value.toMutableList(),
        archives = archives.value.toMutableList(),
        weaponTemplates = weaponTemplates.value.toMutableList(),
        avatars = avatarMap.value.toMutableMap()
    )).toString(2)

    fun exportSessionText(cards: List<CharacterCard>, delta: SessionDelta?, session: SessionRecord?): String =
        CardJson.encodeSessionExport(cards, delta, session).toString(2)

    /** 读到的文本先做预览确认，不静默覆盖 */
    fun previewImport(text: String) {
        val parsed = CardJson.decode(text)
        if (parsed is ParsedFile.Failure) { notify(parsed.reason); return }
        val cards = when (parsed) {
            is ParsedFile.CardFile -> listOf(parsed.card)
            is ParsedFile.SessionExport -> parsed.cards
            is ParsedFile.BundleFile -> parsed.bundle.characters
            is ParsedFile.PlainText -> listOf(parsed.card)
            else -> emptyList()
        }
        val locals = characters.value
        val same = cards.count { c -> locals.any { it.uuid == c.uuid } }
        val conflicted = cards.count { c -> locals.firstOrNull { it.uuid == c.uuid }?.let { it.baseRevision != c.baseRevision } == true }
        val summary = when (parsed) {
            is ParsedFile.CardFile -> "人物卡：${parsed.card.displayName()}${if (parsed.delta != null) "（含跑团记录）" else ""}"
            is ParsedFile.SessionExport -> "跑团结算文件：${cards.size} 张角色卡"
            is ParsedFile.BundleFile -> "库整体包：${cards.size} 卡 / ${parsed.bundle.monsters.size} 敌人 / ${parsed.bundle.modules.size} 模组"
            is ParsedFile.PlainText -> "纯文本角色卡：${parsed.card.displayName()}"
            else -> "未知文件"
        }
        _pending.value = PendingImport(parsed, cards, same, conflicted, summary)
        if (same == 0) notify("新文件，可直接导入")
    }

    fun cancelImport() { _pending.value = null }
    fun consumeExport() { _exportReady.value = null }

    /** decision 由预览页三选一给出；uuid 一致时才生效。头像只在整卡覆盖时换 */
    fun commitImport(decision: CardMerge.Decision) {
        val p = _pending.value ?: return
        _pending.value = null
        if (decision == CardMerge.Decision.CANCEL) { notify("已取消导入"); return }
        viewModelScope.launch {
            val delta = when (p.parsed) {
                is ParsedFile.CardFile -> p.parsed.delta
                is ParsedFile.SessionExport -> p.parsed.delta
                else -> null
            }
            when (p.parsed) {
                is ParsedFile.BundleFile -> importBundle(p.parsed.bundle, decision)
                is ParsedFile.PlainText -> { repo.saveCard(p.parsed.card); notify("纯文本卡已加入角色库") }
                else -> {
                    importCards(p.cards, delta, decision, (p.parsed as? ParsedFile.CardFile)?.avatarData)
                    (p.parsed as? ParsedFile.SessionExport)?.session?.let { repo.saveSession(it) }
                }
            }
            notify("导入完成")
        }
    }

    private suspend fun importCards(cards: List<CharacterCard>, delta: SessionDelta?, decision: CardMerge.Decision,
                                    avatarData: String? = null) {
        var seq = nextSeq()
        cards.forEach { incoming ->
            val local = characters.value.firstOrNull { it.uuid == incoming.uuid }
            val use = if (local == null) CardMerge.Decision.STATE_ONLY else decision
            val ref = "snap-${incoming.uuid}-$seq"
            val result = CardMerge.merge(local, incoming, delta, use, seq, ref)
            seq += 2
            result.backup?.let { repo.saveSnapshot(ref, it) }
            result.nodes.forEach { repo.saveTimeline(it) }
            result.card?.let { c ->
                // 只合并状态字段时不动头像
                val finalCard = if (use == CardMerge.Decision.STATE_ONLY && local != null)
                    c.copy(avatar = local.avatar) else c
                repo.saveCard(finalCard)
            }
            // 单卡/整卡覆盖才落地内嵌头像数据
            if (use == CardMerge.Decision.OVERWRITE && avatarData != null) {
                repo.saveAvatar(incoming.uuid, avatarData)
            }
            if (delta?.outcome == SessionOutcome.COMPLETED && delta.moduleUuid != null) {
                repo.saveRelation(Relation(type = RelationType.CHARACTER_PLAYED_MODULE,
                    fromUuid = incoming.uuid, toUuid = delta.moduleUuid))
            }
        }
    }

    private suspend fun importBundle(b: LibraryBundle, decision: CardMerge.Decision) {
        b.monsters.forEach { repo.saveMonster(it) }
        b.modules.forEach { repo.saveModule(it) }
        b.relations.forEach { repo.saveRelation(it) }
        b.sessions.forEach { repo.saveSession(it) }
        b.timeline.forEach { repo.saveTimeline(it) }
        b.rollLogs.forEach { repo.saveLog(it) }
        b.enemies.forEach { repo.saveEnemy(it) }
        b.archives.forEach { repo.saveArchive(it) }
        b.weaponTemplates.forEach { repo.saveWeaponTemplate(it) }
        b.avatars.forEach { (uuid, data) -> repo.saveAvatar(uuid, data) }
        importCards(b.characters, null, decision)
    }

    // ---------------- KP 存档 ----------------

    fun createArchive(moduleUuid: String? = null) {
        viewModelScope.launch {
            val mod = modules.value.firstOrNull { it.uuid == moduleUuid }
            val a = KpArchive(moduleUuid = moduleUuid, moduleTitle = mod?.title ?: "自由团",
                ruleset = mod?.ruleset ?: RulesetId.COC7)
            repo.saveArchive(a)
            _openArchiveId.value = a.id
            notify("已创建存档：${a.moduleTitle}")
        }
    }

    /** 停团结算：仍弹选「暂停/结团」写进导出卡，用于玩家侧时间线涂色闭合 */
    fun resumeArchive(id: String) {
        viewModelScope.launch {
            archives.value.firstOrNull { it.id == id }?.let {
                repo.saveArchive(it.copy(state = "running", endedAt = 0))
                _openArchiveId.value = id
                notify("已续团（同一存档）")
            }
        }
    }

    fun openArchive(id: String?) { _openArchiveId.value = id }

    private fun updateArchive(f: (KpArchive) -> KpArchive) {
        val id = _openArchiveId.value ?: return
        viewModelScope.launch {
            val a = archives.value.firstOrNull { it.id == id } ?: return@launch
            repo.saveArchive(f(a))
        }
    }

    fun stopArchive(outcome: SessionOutcome) {
        val a = currentArchive.value ?: return
        val now = System.currentTimeMillis()
        val seq = nextSeq()
        val delta = SessionDelta(
            sessionId = a.sessionId, moduleUuid = a.moduleUuid, moduleTitle = a.moduleTitle,
            outcome = outcome, startedAt = a.startedAt, endedAt = now,
            participantUuids = a.characterUuids.toMutableList(),
            stateChanges = a.changes.toMutableList(), seq = seq
        )
        val session = SessionRecord(
            sessionId = a.sessionId, moduleUuid = a.moduleUuid, moduleTitle = a.moduleTitle,
            outcome = outcome, startedAt = a.startedAt, endedAt = now,
            participantUuids = a.characterUuids.toMutableList(),
            stateChanges = a.changes.toMutableList(), seq = seq
        )
        val exported = a.characterUuids.mapNotNull { uuid ->
            characters.value.firstOrNull { it.uuid == uuid }?.let { card ->
                val c = card.copy(current = card.current.toMutableMap())
                a.currentValues.forEach { (k, v) -> if (k.startsWith("$uuid:")) c.current[k.removePrefix("$uuid:")] = v }
                c.copy(activeSessionRef = if (outcome == SessionOutcome.COMPLETED) null else a.sessionId)
            }
        }
        viewModelScope.launch {
            repo.saveArchive(a.copy(state = "stopped", outcome = outcome, endedAt = now))
            repo.saveSession(session)
            exported.forEach { card ->
                repo.saveCard(card.copy(baseRevision = card.baseRevision + 1, updatedAt = now))
                if (outcome == SessionOutcome.COMPLETED) {
                    repo.saveTimeline(TimelineNode(
                        cardUuid = card.uuid, seq = seq, kind = TimelineKind.SESSION_END,
                        sessionId = a.sessionId, moduleUuid = a.moduleUuid, moduleTitle = a.moduleTitle,
                        outcome = SessionOutcome.COMPLETED, label = "结团 · ${a.moduleTitle}", locked = true))
                    if (a.moduleUuid != null) repo.saveRelation(Relation(
                        type = RelationType.CHARACTER_PLAYED_MODULE, fromUuid = card.uuid, toUuid = a.moduleUuid))
                } else {
                    repo.saveTimeline(TimelineNode(
                        cardUuid = card.uuid, seq = seq, kind = TimelineKind.SESSION_START,
                        sessionId = a.sessionId, moduleUuid = a.moduleUuid, moduleTitle = a.moduleTitle,
                        outcome = SessionOutcome.PAUSED, label = "跑团中 · ${a.moduleTitle}（暂停）"))
                }
            }
            // 结团：存活敌人实例归档只读；死亡不销毁，留在卡盒由 KP 手动销毁
            enemies.value.filter { it.archiveId == a.id && !it.dead }.forEach { repo.saveEnemy(it.copy(archived = true)) }
        }
        _openArchiveId.value = null
        _exportReady.value = exportSessionText(exported, delta, session)
        notify(if (outcome == SessionOutcome.COMPLETED) "已结团，结算落库完成，可导出角色卡" else "已暂停，结算落库完成，可导出角色卡")
    }

    fun deleteArchive(id: String) {
        viewModelScope.launch {
            enemies.value.filter { it.archiveId == id }.forEach { repo.deleteEnemy(it.uuid) }
            repo.deleteArchive(id)
            if (_openArchiveId.value == id) _openArchiveId.value = null
            notify("存档已删除")
        }
    }

    // ---------------- 角色卡盒 / 敌人卡盒 ----------------

    fun addCharacterToBox(uuid: String) = updateArchive { a ->
        if (uuid in a.characterUuids) a else a.copy(characterUuids = (a.characterUuids + uuid).toMutableList())
    }

    fun removeCharacterFromBox(uuid: String) = updateArchive { a ->
        a.copy(characterUuids = (a.characterUuids - uuid).toMutableList(),
            combatUuids = (a.combatUuids - uuid).toMutableList())
    }

    /** 从敌人模板或现场空白创建独立实例，加入敌人卡盒；全程不动模板 */
    fun createEnemy(archiveId: String, template: MonsterCard?, name: String) {
        viewModelScope.launch {
            val a = archives.value.firstOrNull { it.id == archiveId } ?: return@launch
            val count = enemies.value.count { it.archiveId == archiveId } + 1
            val e = if (template != null) EnemyInstance(
                templateUuid = template.uuid, archiveId = archiveId, moduleUuid = a.moduleUuid,
                ruleset = template.ruleset, name = name.ifBlank { "${template.name} #$count" },
                avatar = template.avatar,
                attributes = template.attributes.toMutableMap(),
                current = (template.current.toMutableMap().apply { if (!containsKey("hp")) put("hp", template.attributes["hp"] ?: 10) }),
                damage = template.damage, armor = template.armor, notes = template.notes,
                checkItems = template.checkItems.toMutableMap(),
                weapons = template.weapons.map { it.copy() }.toMutableList()
            ) else EnemyInstance(
                archiveId = archiveId, moduleUuid = a.moduleUuid, ruleset = a.ruleset,
                name = name.ifBlank { "敌人 #$count" },
                attributes = mutableMapOf("hp" to 10),
                current = mutableMapOf("hp" to 10),
                checkItems = mutableMapOf("侦查" to 50, "格斗(斗殴)" to 50)
            )
            repo.saveEnemy(e)
            val updated = a.copy(enemyUuids = (a.enemyUuids + e.uuid).toMutableList())
            repo.saveArchive(updated)
            notify("已创建敌人：${e.name}")
        }
    }

    fun updateEnemy(e: EnemyInstance) {
        if (e.archived) { notify("已归档实例为只读"); return }
        viewModelScope.launch { repo.saveEnemy(e) }
    }

    fun destroyEnemy(uuid: String) {
        viewModelScope.launch {
            repo.deleteEnemy(uuid)
            updateArchive { a -> a.copy(enemyUuids = (a.enemyUuids - uuid).toMutableList(),
                combatUuids = (a.combatUuids - uuid).toMutableList()) }
            notify("敌人已销毁（模板不受影响）")
        }
    }

    fun setEnemyStatus(uuid: String, status: List<String>, dead: Boolean) {
        viewModelScope.launch {
            enemies.value.firstOrNull { it.uuid == uuid }?.let { repo.saveEnemy(it.copy(
                status = status.toMutableList(), dead = dead)) }
        }
    }

    // ---------------- 战斗操作盘 ----------------

    fun combatants(a: KpArchive): List<Combatant> = a.combatUuids.mapNotNull { uuid ->
        val hpKey = "$uuid:hp"
        characters.value.firstOrNull { it.uuid == uuid }?.let { c ->
            Combatant(uuid, c.displayName(), false,
                a.currentValues[hpKey] ?: (c.current["hp"] ?: Ruleset.of(c.ruleset).derivedValue(c, "hp_max")),
                Ruleset.of(c.ruleset).derivedValue(c, "hp_max"), a.initiatives[uuid] ?: 0, c.avatar,
                a.combatStatus[uuid] ?: emptyList())
        } ?: enemies.value.firstOrNull { it.uuid == uuid }?.let { e ->
            Combatant(uuid, e.name, true, a.currentValues[hpKey] ?: e.hp(), e.maxHp(),
                a.initiatives[uuid] ?: 0, e.avatar, a.combatStatus[uuid] ?: emptyList())
        }
    }

    fun addToCombat(uuid: String) = updateArchive { a ->
        if (uuid in a.combatUuids) a else a.copy(combatUuids = (a.combatUuids + uuid).toMutableList())
    }

    fun removeFromCombat(uuid: String) = updateArchive { a ->
        a.copy(combatUuids = (a.combatUuids - uuid).toMutableList())
    }

    fun rollInitiative() {
        val a = currentArchive.value ?: return
        val m = mutableMapOf<String, Int>()
        a.combatUuids.forEach { uuid ->
            val bonus = characters.value.firstOrNull { it.uuid == uuid }?.let {
                Ruleset.of(it.ruleset).derivedValue(it, "initiative") } ?: 0
            m[uuid] = try { roller.roll("1d20+$bonus").total } catch (e: Exception) { roller.roll("1d20").total }
        }
        updateArchive { x -> x.copy(initiatives = m, combatUuids = a.combatUuids.sortedByDescending { m[it] ?: 0 }.toMutableList(), turn = 0) }
        notify("先攻已掷并排序")
    }

    fun nextTurn() {
        updateArchive { a -> if (a.combatUuids.isEmpty()) a else a.copy(turn = (a.turn + 1) % a.combatUuids.size) }
    }

    /** 只读卡/战斗盘的状态当前值：只改存档 currentValues，不碰库内原卡 */
    fun setCombatantValue(uuid: String, field: String, value: Int) = updateArchive { a ->
        val m = a.currentValues.toMutableMap()
        m["$uuid:$field"] = value.coerceAtLeast(0)
        a.copy(currentValues = m)
    }

    /** 固定值或骰式增减；只改会话实例的当前值，可撤销 */
    fun applyChange(uuid: String, field: String, kind: StateChangeKind, amount: Int, expression: String, note: String) {
        val a = currentArchive.value ?: return
        val real = if (kind == StateChangeKind.DICE) {
            try { roller.roll(expression).total } catch (e: Exception) { notify("骰式错误：${e.message}"); return }
        } else amount
        val delta = if (field == "hp") -real else real
        val key = "$uuid:hp"
        val cur = a.currentValues[key] ?: combatants(a).firstOrNull { it.uuid == uuid }?.hp ?: 0
        val change = StateChange(uuid, field, kind, real, expression, note)
        updateArchive { x ->
            val m = x.currentValues.toMutableMap()
            m[key] = (cur + delta).coerceAtLeast(0)
            x.copy(currentValues = m, changes = (x.changes + change).toMutableList())
        }
        viewModelScope.launch {
            repo.saveLog(RollLogEntry(
                cardName = combatants(a).firstOrNull { it.uuid == uuid }?.name ?: "",
                expression = if (kind == StateChangeKind.DICE) expression else "${if (delta > 0) "+" else ""}$delta",
                diceDetail = "", total = real, fieldLabel = StateEngine.fieldLabel(field),
                grade = "状态增减", archiveId = a.id, sessionId = a.sessionId))
        }
        notify("${StateEngine.fieldLabel(field)} ${if (delta > 0) "+" else ""}$delta")
    }

    fun undoChange() {
        val a = currentArchive.value ?: return
        val last = a.changes.lastOrNull() ?: return
        val key = "${last.targetUuid}:hp"
        val cur = a.currentValues[key] ?: combatants(a).firstOrNull { it.uuid == last.targetUuid }?.hp ?: 0
        val back = if (last.field == "hp") last.amount else -last.amount
        updateArchive { x ->
            val m = x.currentValues.toMutableMap(); m[key] = (cur + back).coerceAtLeast(0)
            x.copy(currentValues = m, changes = x.changes.dropLast(1).toMutableList())
        }
        notify("已撤销上一步")
    }

    /** 战斗结束：KP 手动标记，不选则无；死亡只是标记，不销毁敌人 */
    fun finishCombat(marks: Map<String, List<String>>) {
        val a = currentArchive.value ?: return
        updateArchive { x -> x.copy(combatStatus = marks.mapValues { it.value.toMutableList() }.toMutableMap()) }
        viewModelScope.launch {
            marks.forEach { (uuid, list) ->
                enemies.value.firstOrNull { it.uuid == uuid }?.let { e ->
                    repo.saveEnemy(e.copy(status = list.toMutableList(), dead = list.contains("死亡")))
                }
            }
        }
        notify("已记录战斗结束状态（死亡需到敌人卡盒手动销毁）")
    }

    // ---------------- 时间线 ----------------

    /** 玩家侧：手动把模组标记为已结团（无联网时的兜底闭环） */
    fun markModuleCompleted(moduleUuid: String) {
        viewModelScope.launch {
            modules.value.firstOrNull { it.uuid == moduleUuid }?.let { repo.saveModule(it.copy(status = "completed")) }
            timeline.value.filter { it.moduleUuid == moduleUuid && it.kind == TimelineKind.SESSION_START }.forEach { n ->
                repo.saveTimeline(n.copy(kind = TimelineKind.SESSION_END, outcome = SessionOutcome.COMPLETED, locked = true, label = "结团 · ${n.moduleTitle ?: ""}"))
            }
            notify("已在本地标记结团，时间线涂色结束")
        }
    }

    fun timelineSegments(cardUuid: String): List<TimelineSegment> =
        TimelinePainter.segments(timeline.value.filter { it.cardUuid == cardUuid })
}
