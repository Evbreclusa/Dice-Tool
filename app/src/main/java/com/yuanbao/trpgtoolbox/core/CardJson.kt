package com.yuanbao.trpgtoolbox.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

sealed class ParsedFile {
    data class CardFile(val card: CharacterCard, val delta: SessionDelta?, val version: Int) : ParsedFile()
    data class BundleFile(val bundle: LibraryBundle, val version: Int) : ParsedFile()
    data class SessionExport(
        val cards: List<CharacterCard>,
        val delta: SessionDelta?,
        val session: SessionRecord?,
        val version: Int
    ) : ParsedFile()
    data class PlainText(val card: CharacterCard) : ParsedFile()
    data class Failure(val reason: String) : ParsedFile()
}

/**
 * 唯一导出格式：版本化 JSON。
 * - 人物卡导出：kind=character，可带 session_delta（既是卡又是时间线节点）
 * - 库整体导出：kind=bundle（含三库 + 关联表 + 会话 + 时间线 + 日志）
 * 不新造"角色记录卡"第二套格式。
 */
object CardJson {
    const val SCHEMA_VERSION = 1

    private fun keys(o: JSONObject): List<String> {
        val out = mutableListOf<String>()
        val it = o.keys()
        while (it.hasNext()) out += it.next()
        return out
    }

    private fun intMap(o: JSONObject?): MutableMap<String, Int> {
        val m = mutableMapOf<String, Int>()
        if (o == null) return m
        keys(o).forEach { m[it] = o.optInt(it, 0) }
        return m
    }

    private fun strMap(o: JSONObject?): MutableMap<String, String> {
        val m = mutableMapOf<String, String>()
        if (o == null) return m
        keys(o).forEach { m[it] = o.optString(it, "") }
        return m
    }

    private fun strList(a: JSONArray?): MutableList<String> {
        val l = mutableListOf<String>()
        if (a == null) return l
        for (i in 0 until a.length()) l += a.optString(i, "")
        return l
    }

    private fun JSONObject.putMap(k: String, m: Map<String, Any>) {
        val o = JSONObject()
        m.forEach { (key, v) -> o.put(key, v) }
        put(k, o)
    }

    private fun JSONObject.putList(k: String, l: List<String>) = put(k, JSONArray(l))

    private fun weaponToJson(w: Weapon) = JSONObject().apply {
        put("name", w.name); put("skill", w.skill); put("rate", w.rate)
        put("damage", w.damage); put("range", w.range); put("ammo", w.ammo)
        put("malfunction", w.malfunction)
    }

    private fun jsonToWeapon(o: JSONObject) = Weapon(
        o.optString("name"), o.optString("skill"), o.optInt("rate"),
        o.optString("damage"), o.optString("range"), o.optString("ammo"),
        o.optString("malfunction")
    )

    private fun metaToJson(m: Meta) = JSONObject().apply {
        put("name", m.name); put("player", m.player); put("occupation", m.occupation)
        put("age", m.age); put("gender", m.gender); put("residence", m.residence)
        put("birthplace", m.birthplace); put("era", m.era)
    }

    private fun jsonToMeta(o: JSONObject?) = Meta(
        o?.optString("name") ?: "", o?.optString("player") ?: "", o?.optString("occupation") ?: "",
        o?.optInt("age") ?: 0, o?.optString("gender") ?: "", o?.optString("residence") ?: "",
        o?.optString("birthplace") ?: "", o?.optString("era") ?: ""
    )

    private fun stateChangeToJson(s: StateChange) = JSONObject().apply {
        put("target_uuid", s.targetUuid); put("field", s.field); put("kind", s.kind.name)
        put("amount", s.amount); put("expression", s.expression); put("note", s.note); put("at", s.at)
    }

    private fun jsonToStateChange(o: JSONObject) = StateChange(
        o.optString("target_uuid"), o.optString("field"),
        runCatching { StateChangeKind.valueOf(o.optString("kind", "FIXED")) }.getOrDefault(StateChangeKind.FIXED),
        o.optInt("amount"), o.optString("expression"), o.optString("note"), o.optLong("at")
    )

    private fun deltaToJson(d: SessionDelta) = JSONObject().apply {
        put("session_id", d.sessionId); put("module_uuid", d.moduleUuid ?: "")
        put("module_title", d.moduleTitle); put("outcome", d.outcome.name)
        put("started_at", d.startedAt); put("ended_at", d.endedAt)
        putList("participants", d.participantUuids)
        put("before_ref", d.beforeRef ?: ""); put("after_ref", d.afterRef ?: "")
        put("seq", d.seq)
        put("state_changes", JSONArray(d.stateChanges.map { stateChangeToJson(it) }))
    }

    private fun jsonToDelta(o: JSONObject?) = o?.let {
        SessionDelta(
            it.optString("session_id", UUID.randomUUID().toString()),
            it.optString("module_uuid").ifBlank { null },
            it.optString("module_title"),
            runCatching { SessionOutcome.valueOf(it.optString("outcome", "PAUSED")) }.getOrDefault(SessionOutcome.PAUSED),
            it.optLong("started_at"), it.optLong("ended_at"),
            strList(it.optJSONArray("participants")),
            it.optString("before_ref").ifBlank { null }, it.optString("after_ref").ifBlank { null },
            ArrayList<StateChange>().apply {
                val arr = it.optJSONArray("state_changes")
                if (arr != null) for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { sc -> add(jsonToStateChange(sc)) }
                }
            },
            it.optLong("seq")
        )
    }

    // ---------------- 人物卡 ----------------

    fun encodeCharacter(card: CharacterCard, delta: SessionDelta? = null): JSONObject = JSONObject().apply {
        put("schema_version", SCHEMA_VERSION)
        put("kind", "character")
        put("ruleset", card.ruleset.name)
        val c = JSONObject().apply {
            put("uuid", card.uuid); put("meta", metaToJson(card.meta))
            put("base_revision", card.baseRevision); put("updated_at", card.updatedAt)
            put("is_template", card.isTemplate)
            put("active_session_ref", card.activeSessionRef ?: "")
            putMap("attributes", card.attributes)
            putMap("skills", card.skills)
            putMap("current", card.current)
            putMap("overrides", card.overrides)
            putMap("background", card.background)
            putList("custom_tags", card.customTags)
            put("weapons", JSONArray(card.weapons.map { weaponToJson(it) }))
        }
        put("character", c)
        if (delta != null) put("session_delta", deltaToJson(delta))
    }

    private fun jsonToCharacter(top: JSONObject): CharacterCard {
        val c = top.optJSONObject("character") ?: JSONObject()
        val rid = runCatching { RulesetId.valueOf(top.optString("ruleset", "COC7")) }.getOrDefault(RulesetId.COC7)
        val weapons = ArrayList<Weapon>()
        c.optJSONArray("weapons")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { weapons += jsonToWeapon(it) }
        }
        return CharacterCard(
            uuid = c.optString("uuid").ifBlank { UUID.randomUUID().toString() },
            ruleset = rid, meta = jsonToMeta(c.optJSONObject("meta")),
            attributes = intMap(c.optJSONObject("attributes")),
            skills = intMap(c.optJSONObject("skills")),
            current = intMap(c.optJSONObject("current")),
            overrides = intMap(c.optJSONObject("overrides")),
            customTags = strList(c.optJSONArray("custom_tags")),
            weapons = weapons,
            background = strMap(c.optJSONObject("background")),
            baseRevision = c.optInt("base_revision", 1),
            updatedAt = c.optLong("updated_at", System.currentTimeMillis()),
            isTemplate = c.optBoolean("is_template", false),
            activeSessionRef = c.optString("active_session_ref").ifBlank { null }
        )
    }

    // ---------------- 库整体 ----------------

    fun encodeBundle(b: LibraryBundle): JSONObject = JSONObject().apply {
        put("schema_version", SCHEMA_VERSION)
        put("kind", "bundle")
        put("characters", JSONArray(b.characters.map { encodeCharacter(it) }))
        put("monsters", JSONArray(b.monsters.map { monsterToJson(it) }))
        put("modules", JSONArray(b.modules.map { moduleToJson(it) }))
        put("relations", JSONArray(b.relations.map { relationToJson(it) }))
        put("sessions", JSONArray(b.sessions.map { sessionToJson(it) }))
        put("timeline", JSONArray(b.timeline.map { timelineToJson(it) }))
        put("roll_logs", JSONArray(b.rollLogs.map { logToJson(it) }))
    }

    fun monsterToJson(m: MonsterCard) = JSONObject().apply {
        put("uuid", m.uuid); put("ruleset", m.ruleset.name); put("name", m.name)
        put("description", m.description); putMap("attributes", m.attributes)
        putMap("current", m.current); put("damage", m.damage); put("armor", m.armor)
        put("notes", m.notes); putList("custom_tags", m.customTags)
    }

    private fun jsonToMonster(o: JSONObject) = MonsterCard(
        o.optString("uuid", UUID.randomUUID().toString()),
        runCatching { RulesetId.valueOf(o.optString("ruleset", "COC7")) }.getOrDefault(RulesetId.COC7),
        o.optString("name"), o.optString("description"),
        intMap(o.optJSONObject("attributes")), intMap(o.optJSONObject("current")),
        o.optString("damage"), o.optString("armor"), o.optString("notes"),
        strList(o.optJSONArray("custom_tags"))
    )

    private fun moduleToJson(m: ModuleDoc) = JSONObject().apply {
        put("uuid", m.uuid); put("ruleset", m.ruleset.name); put("title", m.title)
        put("players", m.players); put("duration", m.duration); put("version", m.version)
        put("body", m.body); putList("custom_tags", m.customTags); put("status", m.status)
    }

    private fun jsonToModule(o: JSONObject) = ModuleDoc(
        o.optString("uuid", UUID.randomUUID().toString()),
        runCatching { RulesetId.valueOf(o.optString("ruleset", "COC7")) }.getOrDefault(RulesetId.COC7),
        o.optString("title"), o.optString("players"), o.optString("duration"),
        o.optString("version"), o.optString("body"), strList(o.optJSONArray("custom_tags")),
        o.optString("status", "planned")
    )

    private fun relationToJson(r: Relation) = JSONObject().apply {
        put("id", r.id); put("type", r.type.name); put("from_uuid", r.fromUuid); put("to_uuid", r.toUuid)
    }

    private fun jsonToRelation(o: JSONObject) = Relation(
        o.optString("id", UUID.randomUUID().toString()),
        runCatching { RelationType.valueOf(o.optString("type")) }.getOrDefault(RelationType.CHARACTER_PLAYED_MODULE),
        o.optString("from_uuid"), o.optString("to_uuid")
    )

    private fun sessionToJson(s: SessionRecord) = JSONObject().apply {
        put("session_id", s.sessionId); put("module_uuid", s.moduleUuid ?: "")
        put("module_title", s.moduleTitle); put("outcome", s.outcome.name)
        put("started_at", s.startedAt); put("ended_at", s.endedAt)
        putList("participants", s.participantUuids)
        put("before_ref", s.beforeRef ?: ""); put("after_ref", s.afterRef ?: "")
        put("seq", s.seq)
        put("state_changes", JSONArray(s.stateChanges.map { stateChangeToJson(it) }))
    }

    private fun jsonToSession(o: JSONObject) = SessionRecord(
        o.optString("session_id", UUID.randomUUID().toString()),
        o.optString("module_uuid").ifBlank { null }, o.optString("module_title"),
        runCatching { SessionOutcome.valueOf(o.optString("outcome", "PAUSED")) }.getOrDefault(SessionOutcome.PAUSED),
        o.optLong("started_at"), o.optLong("ended_at"), strList(o.optJSONArray("participants")),
        o.optString("before_ref").ifBlank { null }, o.optString("after_ref").ifBlank { null },
        ArrayList<StateChange>().apply {
            o.optJSONArray("state_changes")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { add(jsonToStateChange(it)) }
            }
        }, o.optLong("seq")
    )

    private fun timelineToJson(t: TimelineNode) = JSONObject().apply {
        put("id", t.id); put("card_uuid", t.cardUuid); put("seq", t.seq); put("at", t.at)
        put("kind", t.kind.name); put("session_id", t.sessionId ?: "")
        put("module_uuid", t.moduleUuid ?: ""); put("module_title", t.moduleTitle ?: "")
        put("outcome", t.outcome?.name ?: ""); put("snapshot_ref", t.snapshotRef ?: "")
        put("label", t.label); put("locked", t.locked)
    }

    private fun jsonToTimeline(o: JSONObject) = TimelineNode(
        o.optString("id", UUID.randomUUID().toString()), o.optString("card_uuid"),
        o.optLong("seq"), o.optLong("at"),
        runCatching { TimelineKind.valueOf(o.optString("kind", "BACKUP")) }.getOrDefault(TimelineKind.BACKUP),
        o.optString("session_id").ifBlank { null }, o.optString("module_uuid").ifBlank { null },
        o.optString("module_title").ifBlank { null },
        o.optString("outcome").takeIf { it.isNotBlank() }?.let { runCatching { SessionOutcome.valueOf(it) }.getOrNull() },
        o.optString("snapshot_ref").ifBlank { null }, o.optString("label"), o.optBoolean("locked")
    )

    private fun logToJson(l: RollLogEntry) = JSONObject().apply {
        put("id", l.id); put("at", l.at); put("card_uuid", l.cardUuid ?: "")
        put("card_name", l.cardName); put("expression", l.expression)
        put("dice_detail", l.diceDetail); put("total", l.total)
        put("field_key", l.fieldKey); put("field_label", l.fieldLabel)
        put("difficulty", l.difficulty); put("advantage", l.advantage)
        put("grade", l.grade); put("hidden", l.hidden); put("revealed", l.revealed)
        put("session_id", l.sessionId ?: "")
    }

    private fun jsonToLog(o: JSONObject) = RollLogEntry(
        o.optString("id", UUID.randomUUID().toString()), o.optLong("at"),
        o.optString("card_uuid").ifBlank { null }, o.optString("card_name"),
        o.optString("expression"), o.optString("dice_detail"), o.optInt("total"),
        o.optString("field_key"), o.optString("field_label"), o.optString("difficulty"),
        o.optInt("advantage"), o.optString("grade"), o.optBoolean("hidden"),
        o.optBoolean("revealed"), o.optString("session_id").ifBlank { null }
    )

    // ---------------- 数据层编解码入口 ----------------

    fun cardToJson(c: CharacterCard) = encodeCharacter(c).toString()
    fun cardFromJson(s: String): CharacterCard = jsonToCharacter(JSONObject(s))
    fun monsterToJsonString(m: MonsterCard) = monsterToJson(m).toString()
    fun monsterFromJson(s: String) = jsonToMonster(JSONObject(s))
    fun moduleToJsonString(m: ModuleDoc) = moduleToJson(m).toString()
    fun moduleFromJson(s: String) = jsonToModule(JSONObject(s))
    fun relationToJsonString(r: Relation) = relationToJson(r).toString()
    fun relationFromJson(s: String) = jsonToRelation(JSONObject(s))
    fun sessionToJsonString(s: SessionRecord) = sessionToJson(s).toString()
    fun sessionFromJson(s: String) = jsonToSession(JSONObject(s))
    fun timelineToJsonString(t: TimelineNode) = timelineToJson(t).toString()
    fun timelineFromJson(s: String) = jsonToTimeline(JSONObject(s))
    fun logToJsonString(l: RollLogEntry) = logToJson(l).toString()
    fun logFromJson(s: String) = jsonToLog(JSONObject(s))
    fun deltaToJsonString(d: SessionDelta) = deltaToJson(d).toString()

    /** KP 停止跑团后的导出：一张文件含本团全部角色卡 + 会话增量，玩家各自导入各自那张 */
    fun encodeSessionExport(cards: List<CharacterCard>, delta: SessionDelta?, session: SessionRecord?) =
        JSONObject().apply {
            put("schema_version", SCHEMA_VERSION)
            put("kind", "session_export")
            put("characters", JSONArray(cards.map { encodeCharacter(it) }))
            if (delta != null) put("session_delta", deltaToJson(delta))
            if (session != null) put("session", sessionToJson(session))
        }

    // ---------------- 解析入口 ----------------

    fun decode(text: String): ParsedFile {
        val t = text.trim()
        if (t.isEmpty()) return ParsedFile.Failure("文件为空")
        if (!t.startsWith("{")) return parsePlainText(t)
        val top = try {
            JSONObject(t)
        } catch (e: Exception) {
            return ParsedFile.Failure("JSON 解析失败：${e.message}")
        }
        val version = top.optInt("schema_version", 0)
        if (version > SCHEMA_VERSION) return ParsedFile.Failure("文件版本 v$version 高于本 App(v$SCHEMA_VERSION)，请先升级 App")
        return when (top.optString("kind")) {
            "bundle" -> ParsedFile.BundleFile(jsonToBundle(top), version)
            "session_export" -> {
                val cards = ArrayList<CharacterCard>()
                top.optJSONArray("characters")?.let { arr ->
                    for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { cards += jsonToCharacter(it) }
                }
                ParsedFile.SessionExport(cards, jsonToDelta(top.optJSONObject("session_delta")),
                    top.optJSONObject("session")?.let { jsonToSession(it) }, version)
            }
            "character" -> {
                val card = jsonToCharacter(top)
                val problems = validate(card, version)
                if (problems.any { it.startsWith("严重") }) return ParsedFile.Failure(problems.joinToString("；"))
                ParsedFile.CardFile(card, jsonToDelta(top.optJSONObject("session_delta")), version)
            }
            else -> ParsedFile.Failure("无法识别的文件类型（kind=${top.optString("kind", "空")}）")
        }
    }

    private fun jsonToBundle(top: JSONObject): LibraryBundle {
        fun arr(k: String): JSONArray = top.optJSONArray(k) ?: JSONArray()
        val b = LibraryBundle()
        for (i in 0 until arr("characters").length()) arr("characters").optJSONObject(i)?.let { b.characters += jsonToCharacter(it) }
        for (i in 0 until arr("monsters").length()) arr("monsters").optJSONObject(i)?.let { b.monsters += jsonToMonster(it) }
        for (i in 0 until arr("modules").length()) arr("modules").optJSONObject(i)?.let { b.modules += jsonToModule(it) }
        for (i in 0 until arr("relations").length()) arr("relations").optJSONObject(i)?.let { b.relations += jsonToRelation(it) }
        for (i in 0 until arr("sessions").length()) arr("sessions").optJSONObject(i)?.let { b.sessions += jsonToSession(it) }
        for (i in 0 until arr("timeline").length()) arr("timeline").optJSONObject(i)?.let { b.timeline += jsonToTimeline(it) }
        for (i in 0 until arr("roll_logs").length()) arr("roll_logs").optJSONObject(i)?.let { b.rollLogs += jsonToLog(it) }
        return b
    }

    /** 三层校验：schema → 语义 → 版本迁移提示 */
    fun validate(card: CharacterCard, version: Int = SCHEMA_VERSION): List<String> {
        val out = mutableListOf<String>()
        if (card.uuid.isBlank()) out += "严重：缺少 uuid"
        if (card.meta.name.isBlank() && !card.isTemplate) out += "角色名为空（可继续导入）"
        out += Ruleset.of(card.ruleset).validate(card)
        if (version in 1 until SCHEMA_VERSION) out += "已从 v$version 迁移到 v$SCHEMA_VERSION"
        return out
    }

    /** 纯文本/键值文本导入：力量50 体质60 侦查75 */
    fun parsePlainText(text: String, ruleset: RulesetId = RulesetId.COC7): ParsedFile {
        val pairs = Regex("""([\u4e00-\u9fa5A-Za-z()（）/]+)\s*[:：]?\s*(\d+)""").findAll(text).toList()
        if (pairs.isEmpty()) return ParsedFile.Failure("既不是合法 JSON，也没有找到「名称+数值」的纯文本键值")
        val rules = Ruleset.of(ruleset)
        var card = CharacterCard(ruleset = ruleset, skills = rules.skillBase().toMutableMap())
        val attrByLabel = rules.attributeKeys().associateBy { k ->
            rules.attributeLabel(k).substringBefore(" ").trim()
        }
        val name = Regex("""(?:姓名|角色名)\s*[:：]\s*([^\s,，\n]+)""").find(text)?.groupValues?.get(1) ?: "导入角色"
        card = card.copy(meta = card.meta.copy(name = name))
        pairs.forEach { m ->
            val key = m.groupValues[1]
            val value = m.groupValues[2].toIntOrNull() ?: return@forEach
            if (attrByLabel.containsKey(key)) card.attributes[attrByLabel.getValue(key)] = value
            else card.skills[key] = value
        }
        if (ruleset == RulesetId.COC7) {
            card.skills["母语"] = card.attributes["edu"] ?: 0
            card.skills["闪避"] = (card.attributes["dex"] ?: 0) / 2
        }
        return ParsedFile.PlainText(card)
    }
}
