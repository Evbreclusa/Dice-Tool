package com.yuanbao.trpgtoolbox

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yuanbao.trpgtoolbox.core.*
import com.yuanbao.trpgtoolbox.data.AppDatabase
import com.yuanbao.trpgtoolbox.data.Repository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class Combatant(
    val uuid: String,
    val name: String,
    val isMonster: Boolean,
    val card: CharacterCard? = null,
    val monster: MonsterCard? = null,
    val hp: Int = 0,
    val maxHp: Int = 0,
    val initiative: Int = 0
)

/** KP 会话实例（本团快照）：战斗中只改这里，停止跑团时才结算落库 */
data class KpState(
    val active: Boolean = false,
    val sessionId: String = "",
    val moduleUuid: String? = null,
    val moduleTitle: String = "",
    val startedAt: Long = 0,
    val combatants: List<Combatant> = emptyList(),
    val turn: Int = 0,
    val changes: List<StateChange> = emptyList()
)

data class PendingImport(
    val parsed: ParsedFile,
    val cards: List<CharacterCard>,
    val sameUuidCount: Int,
    val conflictedCount: Int,
    val summary: String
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

    private val _diceInput = MutableStateFlow("1d100")
    val diceInput: StateFlow<String> = _diceInput
    private val _lastRoll = MutableStateFlow<RollResult?>(null)
    val lastRoll: StateFlow<RollResult?> = _lastRoll
    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message
    private val _pending = MutableStateFlow<PendingImport?>(null)
    val pendingImport: StateFlow<PendingImport?> = _pending
    private val _kp = MutableStateFlow(KpState())
    val kp: StateFlow<KpState> = _kp
    private val _bigText = MutableStateFlow(prefs.getBoolean("big_text", false))
    val bigText: StateFlow<Boolean> = _bigText
    private val _exportReady = MutableStateFlow<String?>(null)
    val exportReady: StateFlow<String?> = _exportReady

    val shortcuts = listOf("1d100", "d20优势", "d20劣势", "3d6", "4d6kh3", "1d8+3", "1d100b1", "1d100p1")

    fun notify(s: String) { _message.value = s }
    fun clearMessage() { _message.value = "" }
    fun setDiceInput(s: String) { _diceInput.value = s }
    fun setBigText(b: Boolean) { _bigText.value = b; prefs.edit().putBoolean("big_text", b).apply() }

    private fun nextSeq(): Long = (timeline.value.maxOfOrNull { it.seq } ?: 0) + 1

    // ---------------- 骰子与日志 ----------------

    fun roll(expr: String = _diceInput.value, hidden: Boolean = false, cardName: String = "", fieldLabel: String = "", grade: String = ""): RollResult? {
        return try {
            val r = roller.roll(expr)
            _lastRoll.value = r
            viewModelScope.launch {
                repo.saveLog(RollLogEntry(
                    expression = expr, diceDetail = r.detail, total = r.total,
                    cardName = cardName, fieldLabel = fieldLabel, grade = grade,
                    hidden = hidden, revealed = !hidden, sessionId = _kp.value.sessionId.ifBlank { null }
                ))
            }
            r
        } catch (e: Exception) {
            notify("骰式错误：${e.message}")
            null
        }
    }

    /** 暗骰：本地随机 + 事后揭示，日志默认折叠打码 */
    fun rollHidden(expr: String) = roll(expr, hidden = true)

    fun revealLog(id: String) {
        viewModelScope.launch {
            logs.value.firstOrNull { it.id == id }?.let { repo.saveLog(it.copy(hidden = false, revealed = true)) }
        }
    }

    fun clearLogs() { viewModelScope.launch { repo.clearLogs(); notify("检定日志已清空") } }

    // ---------------- 检定 ----------------

    fun performCheck(
        card: CharacterCard, desc: CheckDescriptor,
        difficultyKey: String, advantage: Int, dc: Int?, hidden: Boolean = false
    ): Pair<RollResult, CheckOutcome>? {
        val rules = Ruleset.of(card.ruleset)
        val expr = rules.buildDice(desc, advantage)
        val r = try { roller.roll(expr) } catch (e: Exception) { notify("骰式错误：${e.message}"); return null }
        val diff = rules.difficulty(difficultyKey)
        val outcome = rules.evaluate(desc, diff, dc, r)
        val final = rules.finalTotal(desc, r)
        _lastRoll.value = r
        viewModelScope.launch {
            repo.saveLog(RollLogEntry(
                cardUuid = card.uuid, cardName = card.displayName(), expression = expr,
                diceDetail = r.detail, total = final, fieldKey = desc.fieldKey,
                fieldLabel = desc.fieldLabel, difficulty = diff.label, advantage = advantage,
                grade = outcome.grade, hidden = hidden, revealed = !hidden,
                sessionId = _kp.value.sessionId.ifBlank { null }
            ))
        }
        return r to outcome
    }

    // ---------------- 人物卡 ----------------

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
            repo.saveCard(card)
            notify("已创建 ${card.displayName()}")
        }
    }

    fun saveCard(card: CharacterCard) {
        viewModelScope.launch { repo.saveCard(card.copy(updatedAt = System.currentTimeMillis(), baseRevision = card.baseRevision + 1)); notify("已保存") }
    }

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

    fun saveMonster(m: MonsterCard) { viewModelScope.launch { repo.saveMonster(m); notify("怪物卡已保存") } }
    fun deleteMonster(m: MonsterCard) { viewModelScope.launch { repo.deleteMonster(m.uuid) } }
    fun saveModule(m: ModuleDoc) { viewModelScope.launch { repo.saveModule(m); notify("模组已保存") } }
    fun deleteModule(m: ModuleDoc) { viewModelScope.launch { repo.deleteModule(m.uuid) } }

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

    // ---------------- 导入导出（SAF） ----------------

    fun writeUri(uri: Uri, text: String): Boolean = try {
        getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        notify("已导出文件")
        true
    } catch (e: Exception) { notify("导出失败：${e.message}"); false }

    fun readUri(uri: Uri): String? = try {
        getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
    } catch (e: Exception) { notify("读取失败：${e.message}"); null }

    fun exportCard(card: CharacterCard, delta: SessionDelta? = null): String =
        CardJson.encodeCharacter(card, delta).toString(2)

    fun exportBundleText(): String {
        // 同步取当前内存快照，避免阻塞 UI
        return CardJson.encodeBundle(LibraryBundle(
            characters = characters.value.toMutableList(),
            monsters = monsters.value.toMutableList(),
            modules = modules.value.toMutableList(),
            relations = relations.value.toMutableList(),
            sessions = sessions.value.toMutableList(),
            timeline = timeline.value.toMutableList(),
            rollLogs = logs.value.toMutableList()
        )).toString(2)
    }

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
            is ParsedFile.BundleFile -> "库整体包：${cards.size} 卡 / ${parsed.bundle.monsters.size} 怪物 / ${parsed.bundle.modules.size} 模组"
            is ParsedFile.PlainText -> "纯文本角色卡：${parsed.card.displayName()}"
            else -> "未知文件"
        }
        _pending.value = PendingImport(parsed, cards, same, conflicted, summary)
        if (same == 0) notify("新文件，可直接导入")
    }

    fun cancelImport() { _pending.value = null }
    fun consumeExport() { _exportReady.value = null }

    /** decision 由预览页三选一给出；uuid 一致时才生效 */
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
                    importCards(p.cards, delta, decision)
                    (p.parsed as? ParsedFile.SessionExport)?.session?.let { repo.saveSession(it) }
                }
            }
            notify("导入完成")
        }
    }

    private suspend fun importCards(cards: List<CharacterCard>, delta: SessionDelta?, decision: CardMerge.Decision) {
        var seq = nextSeq()
        cards.forEach { incoming ->
            val local = characters.value.firstOrNull { it.uuid == incoming.uuid }
            val use = if (local == null) CardMerge.Decision.STATE_ONLY else decision
            val ref = "snap-${incoming.uuid}-$seq"
            val result = CardMerge.merge(local, incoming, delta, use, seq, ref)
            seq += 2
            result.backup?.let { repo.saveSnapshot(ref, it) }
            result.nodes.forEach { repo.saveTimeline(it) }
            result.card?.let { repo.saveCard(it) }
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
        importCards(b.characters, null, decision)
    }

    // ---------------- KP 桌面台 ----------------

    fun startKp(moduleUuid: String? = null) {
        val mod = modules.value.firstOrNull { it.uuid == moduleUuid }
        _kp.value = KpState(active = true, sessionId = UUID.randomUUID().toString(),
            moduleUuid = moduleUuid, moduleTitle = mod?.title ?: "", startedAt = System.currentTimeMillis())
        notify("KP 桌面台已开启")
    }

    fun addCombatant(card: CharacterCard) {
        val s = _kp.value
        if (!s.active || s.combatants.any { it.uuid == card.uuid }) return
        val rules = Ruleset.of(card.ruleset)
        val hp = card.current["hp"] ?: rules.derivedValue(card, "hp_max")
        _kp.value = s.copy(combatants = s.combatants + Combatant(card.uuid, card.displayName(), false, card = card, hp = hp, maxHp = rules.derivedValue(card, "hp_max")))
    }

    fun addMonsterCombatant(m: MonsterCard) {
        val s = _kp.value
        if (!s.active || s.combatants.any { it.uuid == m.uuid }) return
        val hp = m.current["hp"] ?: (m.attributes["hp"] ?: 10)
        _kp.value = s.copy(combatants = s.combatants + Combatant(m.uuid, m.name, true, monster = m, hp = hp, maxHp = hp))
    }

    fun removeCombatant(uuid: String) {
        val s = _kp.value
        _kp.value = s.copy(combatants = s.combatants.filter { it.uuid != uuid }, turn = s.turn.coerceAtMost((s.combatants.size - 2).coerceAtLeast(0)))
    }

    fun rollInitiative() {
        val s = _kp.value
        val sorted = s.combatants.map { c ->
            val dice = "1d20" + (c.card?.let { "+${Ruleset.of(it.ruleset).derivedValue(it, "initiative")}" } ?: "")
            c.copy(initiative = try { roller.roll(dice).total } catch (e: Exception) { roller.roll("1d20").total })
        }.sortedByDescending { it.initiative }
        _kp.value = s.copy(combatants = sorted, turn = 0)
        notify("先攻已掷并排序")
    }

    fun nextTurn() {
        val s = _kp.value
        if (s.combatants.isEmpty()) return
        _kp.value = s.copy(turn = (s.turn + 1) % s.combatants.size)
    }

    /** 固定值或骰式增减；只改会话实例的当前值，可撤销 */
    fun applyChange(uuid: String, field: String, kind: StateChangeKind, amount: Int, expression: String, note: String) {
        val s = _kp.value
        val idx = s.combatants.indexOfFirst { it.uuid == uuid }
        if (idx < 0) return
        val real = if (kind == StateChangeKind.DICE) {
            try { roller.roll(expression).total } catch (e: Exception) { notify("骰式错误：${e.message}"); return }
        } else amount
        val delta = if (field == "hp") -real else real
        val c = s.combatants[idx]
        val updated = c.copy(hp = (c.hp + delta).coerceAtLeast(0).coerceAtMost(c.maxHp.coerceAtLeast(0)))
        val change = StateChange(uuid, field, kind, real, expression, note)
        val list = s.combatants.toMutableList(); list[idx] = updated
        _kp.value = s.copy(combatants = list, changes = s.changes + change)
        viewModelScope.launch {
            repo.saveLog(RollLogEntry(
                cardName = c.name, expression = if (kind == StateChangeKind.DICE) expression else "${if (delta > 0) "+" else ""}$delta",
                total = real, fieldLabel = StateEngine.fieldLabel(field), grade = "状态增减",
                hidden = false, revealed = true, sessionId = s.sessionId.ifBlank { null }
            ))
        }
        notify("${c.name} ${StateEngine.fieldLabel(field)} ${if (delta > 0) "+" else ""}$delta")
    }

    fun undoChange() {
        val s = _kp.value
        val last = s.changes.lastOrNull() ?: return
        val idx = s.combatants.indexOfFirst { it.uuid == last.targetUuid }
        if (idx < 0) return
        val back = if (last.field == "hp") last.amount else -last.amount
        val c = s.combatants[idx]
        val list = s.combatants.toMutableList()
        list[idx] = c.copy(hp = (c.hp + back).coerceAtLeast(0))
        _kp.value = s.copy(combatants = list, changes = s.changes.dropLast(1))
        notify("已撤销上一步")
    }

    /** 停止跑团：必结算落库、导出可选；outcome 写进导出卡，玩家导入即闭环 */
    fun stopKp(outcome: SessionOutcome): List<CharacterCard> {
        val s = _kp.value
        if (!s.active) return emptyList()
        val now = System.currentTimeMillis()
        val seq = nextSeq()
        val players = s.combatants.filter { !it.isMonster && it.card != null }
        val delta = SessionDelta(
            sessionId = s.sessionId, moduleUuid = s.moduleUuid, moduleTitle = s.moduleTitle,
            outcome = outcome, startedAt = s.startedAt, endedAt = now,
            participantUuids = s.combatants.map { it.uuid }.toMutableList(),
            stateChanges = s.changes.toMutableList(), seq = seq
        )
        val session = SessionRecord(
            sessionId = s.sessionId, moduleUuid = s.moduleUuid, moduleTitle = s.moduleTitle,
            outcome = outcome, startedAt = s.startedAt, endedAt = now,
            participantUuids = s.combatants.map { it.uuid }.toMutableList(),
            stateChanges = s.changes.toMutableList(), seq = seq
        )
        val exported = players.map { c ->
            val card = c.card!!.copy(current = c.card.current.toMutableMap())
            card.current["hp"] = c.hp
            card.copy(activeSessionRef = if (outcome == SessionOutcome.COMPLETED) null else s.sessionId)
        }
        viewModelScope.launch {
            repo.saveSession(session)
            exported.forEach { card ->
                repo.saveCard(card.copy(baseRevision = card.baseRevision + 1, updatedAt = now))
                if (outcome == SessionOutcome.COMPLETED) {
                    repo.saveTimeline(TimelineNode(
                        cardUuid = card.uuid, seq = seq, kind = TimelineKind.SESSION_END,
                        sessionId = s.sessionId, moduleUuid = s.moduleUuid, moduleTitle = s.moduleTitle,
                        outcome = SessionOutcome.COMPLETED, label = "结团 · ${s.moduleTitle.ifBlank { "未命名模组" }}", locked = true
                    ))
                    if (s.moduleUuid != null) repo.saveRelation(Relation(
                        type = RelationType.CHARACTER_PLAYED_MODULE, fromUuid = card.uuid, toUuid = s.moduleUuid
                    ))
                } else {
                    repo.saveTimeline(TimelineNode(
                        cardUuid = card.uuid, seq = seq, kind = TimelineKind.SESSION_START,
                        sessionId = s.sessionId, moduleUuid = s.moduleUuid, moduleTitle = s.moduleTitle,
                        outcome = SessionOutcome.PAUSED, label = "跑团中 · ${s.moduleTitle.ifBlank { "未命名模组" }}（暂停）"
                    ))
                }
            }
        }
        _kp.value = KpState()
        _exportReady.value = exportSessionText(exported, delta, session)
        notify(if (outcome == SessionOutcome.COMPLETED) "已结团，结算落库完成，可导出角色卡" else "已暂停，结算落库完成，可导出角色卡")
        return exported
    }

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
