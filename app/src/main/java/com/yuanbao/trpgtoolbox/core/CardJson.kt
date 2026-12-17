package com.yuanbao.trpgtoolbox.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

sealed class ParsedFile {
    data class CardFile(val card: CharacterCard, val delta: SessionDelta?, val version: Int,
                        val avatarData: String? = null) : ParsedFile()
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
 * 唯一导出格式：版本化 JSON。v2 一次升级合并：
 * 武器字段扩充 / 技能专攻与分类与本职与检定预设 / 敌人实例与模组存档 / 头像 / 自定义武器模板。
 * 低版本由单一迁移器 migrateToCurrent 就地升级，不出现第二套格式。
 */
object CardJson {
    const val SCHEMA_VERSION = 2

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

    // ---------------- 武器 ----------------

    private fun weaponToJson(w: Weapon) = JSONObject().apply {
        put("name", w.name); put("skill", w.skill); put("rate", w.successRate())
        put("damage", w.damage); put("range", w.range); put("ammo", w.ammo)
        put("malfunction", w.malfunction); put("success", w.successRate())
        put("pierce", w.pierce); put("uses", w.uses); put("era", w.era); put("price", w.price)
    }

    private fun jsonToWeapon(o: JSONObject) = Weapon(
        o.optString("name"), o.optString("skill"), o.optInt("rate"),
        o.optString("damage"), o.optString("range"), o.optString("ammo"),
        o.optString("malfunction"),
        o.optInt("success").let { if (it != 0) it else o.optInt("rate") },
        o.optBoolean("pierce"), o.optString("uses"), o.optString("era"), o.optString("price")
    )

    private fun weaponsFrom(a: JSONArray?): MutableList<Weapon> = ArrayList<Weapon>().apply {
        if (a == null) return@apply
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(jsonToWeapon(it)) }
    }

    // ---------------- 技能配置 ----------------

    private fun skillRowToJson(m: SkillRowMeta) = JSONObject().apply {
        put("group", m.group); put("spec", m.spec); put("occupation", m.occupation)
        put("category", m.category); put("custom", m.custom); put("base", m.base)
    }

    private fun jsonToSkillRow(o: JSONObject) = SkillRowMeta(
        o.optString("group"), o.optString("spec"), o.optBoolean("occupation"),
        o.optString("category"), o.optBoolean("custom"), o.optInt("base", -1)
    )

    private fun presetToJson(p: CheckPreset) = JSONObject().apply {
        put("difficulty", p.difficulty); put("advantage", p.advantage); put("dc", p.dc)
        put("limit_occupation", p.limitOccupation); put("limit_other", p.limitOther); put("limit_all", p.limitAll)
    }

    private fun jsonToPreset(o: JSONObject?) = CheckPreset(
        o?.optString("difficulty", "regular") ?: "regular", o?.optInt("advantage") ?: 0,
        o?.optInt("dc", 10) ?: 10, o?.optInt("limit_occupation", 99) ?: 99,
        o?.optInt("limit_other", 50) ?: 50, o?.optInt("limit_all", 99) ?: 99
    )

    private fun skillConfigToJson(c: SkillConfig) = JSONObject().apply {
        val rows = JSONObject()
        c.rows.forEach { (k, v) -> rows.put(k, skillRowToJson(v)) }
        put("rows", rows)
        putMap("category_overrides", c.categoryOverrides)
        putList("custom_specs", c.customSpecs)
        put("check_preset", presetToJson(c.checkPreset))
    }

    private fun jsonToSkillConfig(o: JSONObject?): SkillConfig {
        if (o == null) return SkillConfig()
        val rows = mutableMapOf<String, SkillRowMeta>()
        o.optJSONObject("rows")?.let { r -> keys(r).forEach { k -> r.optJSONObject(k)?.let { rows[k] = jsonToSkillRow(it) } } }
        return SkillConfig(rows, strMap(o.optJSONObject("category_overrides")),
            strList(o.optJSONArray("custom_specs")), jsonToPreset(o.optJSONObject("check_preset")))
    }

    // ---------------- 人物卡 ----------------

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

    private fun stateChangesFrom(a: JSONArray?) = ArrayList<StateChange>().apply {
        if (a == null) return@apply
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(jsonToStateChange(it)) }
    }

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
            stateChangesFrom(it.optJSONArray("state_changes")), it.optLong("seq")
        )
    }

    /** avatarData 仅整库 bundle 使用（压缩 base64），单卡导出默认不带 */
    fun encodeCharacter(card: CharacterCard, delta: SessionDelta? = null, avatarData: String? = null): JSONObject = JSONObject().apply {
        put("schema_version", SCHEMA_VERSION)
        put("kind", "character")
        put("ruleset", card.ruleset.name)
        val c = JSONObject().apply {
            put("uuid", card.uuid); put("meta", metaToJson(card.meta))
            put("base_revision", card.baseRevision); put("updated_at", card.updatedAt)
            put("is_template", card.isTemplate)
            put("active_session_ref", card.activeSessionRef ?: "")
            put("avatar", card.avatar); if (avatarData != null) put("avatar_data", avatarData)
            putMap("attributes", card.attributes)
            putMap("skills", card.skills)
            putMap("current", card.current)
            putMap("overrides", card.overrides)
            putMap("background", card.background)
            putList("custom_tags", card.customTags)
            put("weapons", JSONArray(card.weapons.map { weaponToJson(it) }))
            put("skill_config", skillConfigToJson(card.skillConfig))
        }
        put("character", c)
        if (delta != null) put("session_delta", deltaToJson(delta))
    }

    private fun jsonToCharacter(top: JSONObject): CharacterCard {
        val c = top.optJSONObject("character") ?: JSONObject()
        val rid = runCatching { RulesetId.valueOf(top.optString("ruleset", "COC7")) }.getOrDefault(RulesetId.COC7)
        return CharacterCard(
            uuid = c.optString("uuid").ifBlank { UUID.randomUUID().toString() },
            ruleset = rid, meta = jsonToMeta(c.optJSONObject("meta")),
            attributes = intMap(c.optJSONObject("attributes")),
            skills = intMap(c.optJSONObject("skills")),
            current = intMap(c.optJSONObject("current")),
            overrides = intMap(c.optJSONObject("overrides")),
            customTags = strList(c.optJSONArray("custom_tags")),
            weapons = weaponsFrom(c.optJSONArray("weapons")),
            background = strMap(c.optJSONObject("background")),
            baseRevision = c.optInt("base_revision", 1),
            updatedAt = c.optLong("updated_at", System.currentTimeMillis()),
            isTemplate = c.optBoolean("is_template", false),
            activeSessionRef = c.optString("active_session_ref").ifBlank { null },
            avatar = c.optString("avatar"),
            skillConfig = jsonToSkillConfig(c.optJSONObject("skill_config"))
        )
    }

    // ---------------- 敌人模板 / 模组 / 敌人实例 / 存档 ----------------

    fun monsterToJson(m: MonsterCard) = JSONObject().apply {
        put("uuid", m.uuid); put("ruleset", m.ruleset.name); put("name", m.name)
        put("description", m.description); putMap("attributes", m.attributes)
        putMap("current", m.current); put("damage", m.damage); put("armor", m.armor)
        put("notes", m.notes); putList("custom_tags", m.customTags)
        put("avatar", m.avatar); putMap("check_items", m.checkItems)
        put("weapons", JSONArray(m.weapons.map { weaponToJson(it) }))
    }

    private fun jsonToMonster(o: JSONObject) = MonsterCard(
        o.optString("uuid", UUID.randomUUID().toString()),
        runCatching { RulesetId.valueOf(o.optString("ruleset", "COC7")) }.getOrDefault(RulesetId.COC7),
        o.optString("name"), o.optString("description"),
        intMap(o.optJSONObject("attributes")), intMap(o.optJSONObject("current")),
        o.optString("damage"), o.optString("armor"), o.optString("notes"),
        strList(o.optJSONArray("custom_tags")), o.optString("avatar"),
        intMap(o.optJSONObject("check_items")), weaponsFrom(o.optJSONArray("weapons"))
    )

    private fun moduleToJson(m: ModuleDoc) = JSONObject().apply {
        put("uuid", m.uuid); put("ruleset", m.ruleset.name); put("title", m.title)
        put("players", m.players); put("duration", m.duration); put("version", m.version)
        put("body", m.body); putList("custom_tags", m.customTags); put("status", m.status)
        put("avatar", m.avatar)
    }

    private fun jsonToModule(o: JSONObject) = ModuleDoc(
        o.optString("uuid", UUID.randomUUID().toString()),
        runCatching { RulesetId.valueOf(o.optString("ruleset", "COC7")) }.getOrDefault(RulesetId.COC7),
        o.optString("title"), o.optString("players"), o.optString("duration"),
        o.optString("version"), o.optString("body"), strList(o.optJSONArray("custom_tags")),
        o.optString("status", "planned"), o.optString("avatar")
    )

    private fun enemyToJson(e: EnemyInstance) = JSONObject().apply {
        put("uuid", e.uuid); put("template_uuid", e.templateUuid ?: "")
        put("archive_id", e.archiveId); put("module_uuid", e.moduleUuid ?: "")
        put("ruleset", e.ruleset.name); put("name", e.name); put("avatar", e.avatar)
        putMap("attributes", e.attributes); putMap("current", e.current)
        put("damage", e.damage); put("armor", e.armor); put("notes", e.notes)
        putMap("check_items", e.checkItems)
        put("weapons", JSONArray(e.weapons.map { weaponToJson(it) }))
        putList("status", e.status); put("dead", e.dead); put("archived", e.archived)
        put("created_at", e.createdAt)
    }

    private fun jsonToEnemy(o: JSONObject) = EnemyInstance(
        o.optString("uuid", UUID.randomUUID().toString()),
        o.optString("template_uuid").ifBlank { null }, o.optString("archive_id"),
        o.optString("module_uuid").ifBlank { null },
        runCatching { RulesetId.valueOf(o.optString("ruleset", "COC7")) }.getOrDefault(RulesetId.COC7),
        o.optString("name", "敌人"), o.optString("avatar"),
        intMap(o.optJSONObject("attributes")), intMap(o.optJSONObject("current")),
        o.optString("damage"), o.optString("armor"), o.optString("notes"),
        intMap(o.optJSONObject("check_items")), weaponsFrom(o.optJSONArray("weapons")),
        strList(o.optJSONArray("status")), o.optBoolean("dead"), o.optBoolean("archived"),
        o.optLong("created_at", System.currentTimeMillis())
    )

    private fun archiveToJson(a: KpArchive) = JSONObject().apply {
        put("id", a.id); put("session_id", a.sessionId); put("module_uuid", a.moduleUuid ?: "")
        put("module_title", a.moduleTitle); put("ruleset", a.ruleset.name)
        put("state", a.state); put("outcome", a.outcome?.name ?: "")
        put("started_at", a.startedAt); put("ended_at", a.endedAt)
        putList("character_uuids", a.characterUuids); putList("enemy_uuids", a.enemyUuids)
        putList("combat_uuids", a.combatUuids)
        val cs = JSONObject()
        a.combatStatus.forEach { (k, v) -> cs.put(k, JSONArray(v)) }
        put("combat_status", cs)
        putMap("current_values", a.currentValues)
        putMap("initiatives", a.initiatives)
        put("changes", JSONArray(a.changes.map { stateChangeToJson(it) }))
        put("turn", a.turn)
    }

    private fun jsonToArchive(o: JSONObject): KpArchive {
        val cs = mutableMapOf<String, MutableList<String>>()
        o.optJSONObject("combat_status")?.let { obj -> keys(obj).forEach { k -> cs[k] = strList(obj.optJSONArray(k)) } }
        return KpArchive(
            o.optString("id", UUID.randomUUID().toString()),
            o.optString("session_id", UUID.randomUUID().toString()),
            o.optString("module_uuid").ifBlank { null }, o.optString("module_title"),
            runCatching { RulesetId.valueOf(o.optString("ruleset", "COC7")) }.getOrDefault(RulesetId.COC7),
            o.optString("state", "running"),
            o.optString("outcome").takeIf { it.isNotBlank() }?.let { runCatching { SessionOutcome.valueOf(it) }.getOrNull() },
            o.optLong("started_at"), o.optLong("ended_at"),
            strList(o.optJSONArray("character_uuids")), strList(o.optJSONArray("enemy_uuids")),
            strList(o.optJSONArray("combat_uuids")), cs,
            intMap(o.optJSONObject("current_values")),
            intMap(o.optJSONObject("initiatives")),
            stateChangesFrom(o.optJSONArray("changes")), o.optInt("turn")
        )
    }

    private fun weaponPresetToJson(w: WeaponPreset) = JSONObject().apply {
        put("name", w.name); put("category", w.category); put("skill", w.skill)
        put("damage", w.damage); put("range", w.range); put("pierce", w.pierce)
        put("uses", w.uses); put("ammo", w.ammo); put("malfunction", w.malfunction)
        put("era", w.era); put("price", w.price)
    }

    private fun jsonToWeaponPreset(o: JSONObject) = WeaponPreset(
        o.optString("name"), o.optString("category"), o.optString("skill"),
        o.optString("damage"), o.optString("range"), o.optBoolean("pierce"),
        o.optString("uses"), o.optString("ammo"), o.optString("malfunction"),
        o.optString("era"), o.optString("price")
    )

    // ---------------- 关联 / 会话 / 时间线 / 日志 ----------------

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
        stateChangesFrom(o.optJSONArray("state_changes")), o.optLong("seq")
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
        put("secret", l.secret); put("session_id", l.sessionId ?: ""); put("archive_id", l.archiveId ?: "")
    }

    private fun jsonToLog(o: JSONObject) = RollLogEntry(
        o.optString("id", UUID.randomUUID().toString()), o.optLong("at"),
        o.optString("card_uuid").ifBlank { null }, o.optString("card_name"),
        o.optString("expression"), o.optString("dice_detail"), o.optInt("total"),
        o.optString("field_key"), o.optString("field_label"), o.optString("difficulty"),
        o.optInt("advantage"), o.optString("grade"), o.optBoolean("hidden"),
        o.optBoolean("revealed"), o.optBoolean("secret"), o.optString("session_id").ifBlank { null },
        o.optString("archive_id").ifBlank { null }
    )

    // ---------------- 库整体 ----------------

    fun encodeBundle(b: LibraryBundle): JSONObject = JSONObject().apply {
        put("schema_version", SCHEMA_VERSION)
        put("kind", "bundle")
        put("characters", JSONArray(b.characters.map { encodeCharacter(it, null, b.avatars[it.uuid]) }))
        put("monsters", JSONArray(b.monsters.map { monsterToJson(it).put("avatar_data", b.avatars[it.uuid] ?: "") }))
        put("modules", JSONArray(b.modules.map { moduleToJson(it).put("avatar_data", b.avatars[it.uuid] ?: "") }))
        put("relations", JSONArray(b.relations.map { relationToJson(it) }))
        put("sessions", JSONArray(b.sessions.map { sessionToJson(it) }))
        put("timeline", JSONArray(b.timeline.map { timelineToJson(it) }))
        put("roll_logs", JSONArray(b.rollLogs.map { logToJson(it) }))
        put("enemies", JSONArray(b.enemies.map { enemyToJson(it) }))
        put("archives", JSONArray(b.archives.map { archiveToJson(it) }))
        put("weapon_templates", JSONArray(b.weaponTemplates.map { weaponPresetToJson(it) }))
    }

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
    fun enemyToJsonString(e: EnemyInstance) = enemyToJson(e).toString()
    fun enemyFromJson(s: String) = jsonToEnemy(JSONObject(s))
    fun archiveToJsonString(a: KpArchive) = archiveToJson(a).toString()
    fun archiveFromJson(s: String) = jsonToArchive(JSONObject(s))
    fun weaponTemplateToJsonString(w: WeaponPreset) = weaponPresetToJson(w).toString()
    fun weaponTemplateFromJson(s: String) = jsonToWeaponPreset(JSONObject(s))

    /** KP 停止跑团后的导出：一张文件含本团全部角色卡 + 会话增量，玩家各自导入各自那张 */
    fun encodeSessionExport(cards: List<CharacterCard>, delta: SessionDelta?, session: SessionRecord?) =
        JSONObject().apply {
            put("schema_version", SCHEMA_VERSION)
            put("kind", "session_export")
            put("characters", JSONArray(cards.map { encodeCharacter(it) }))
            if (delta != null) put("session_delta", deltaToJson(delta))
            if (session != null) put("session", sessionToJson(session))
        }

    // ---------------- 单一迁移器 v1 -> v2 ----------------

    /** 就地升级旧 JSON：武器 rate→success、补默认技能配置、补齐新段与头像字段 */
    private fun migrateToCurrent(top: JSONObject, version: Int): JSONObject {
        if (version >= SCHEMA_VERSION) return top
        fun chars(json: JSONObject): List<JSONObject> {
            val out = mutableListOf<JSONObject>()
            json.optJSONArray("characters")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { out += it } }
            json.optJSONObject("character")?.let { out += it }
            return out
        }
        chars(top).forEach { t ->
            val c = t.optJSONObject("character") ?: t
            c.optJSONArray("weapons")?.let { a ->
                for (i in 0 until a.length()) a.optJSONObject(i)?.let { w ->
                    if (!w.has("success")) w.put("success", w.optInt("rate"))
                    if (!w.has("pierce")) w.put("pierce", false)
                    if (!w.has("uses")) w.put("uses", "")
                    if (!w.has("era")) w.put("era", "")
                    if (!w.has("price")) w.put("price", "")
                }
            }
            if (!c.has("avatar")) c.put("avatar", "")
            if (!c.has("skill_config")) {
                val cfg = JSONObject()
                val rows = JSONObject()
                val occ = Occupations.of(jsonToMeta(c.optJSONObject("meta")).occupation)
                intMap(c.optJSONObject("skills")).keys.forEach { k ->
                    rows.put(k, skillRowToJson(SkillRowMeta(occupation = k in occ)))
                }
                cfg.put("rows", rows)
                cfg.put("category_overrides", JSONObject())
                cfg.put("custom_specs", JSONArray())
                cfg.put("check_preset", presetToJson(CheckPreset()))
                c.put("skill_config", cfg)
            }
        }
        top.optJSONArray("monsters")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { m ->
            if (!m.has("avatar")) m.put("avatar", "")
            if (!m.has("check_items")) m.put("check_items", JSONObject())
            if (!m.has("weapons")) m.put("weapons", JSONArray())
        } }
        top.optJSONArray("modules")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { m ->
            if (!m.has("avatar")) m.put("avatar", "")
        } }
        listOf("enemies", "archives", "weapon_templates").forEach { if (!top.has(it)) top.put(it, JSONArray()) }
        top.put("schema_version", SCHEMA_VERSION)
        return top
    }

    // ---------------- 解析入口 ----------------

    fun decode(text: String): ParsedFile {
        val t = text.trim()
        if (t.isEmpty()) return ParsedFile.Failure("文件为空")
        if (!t.startsWith("{")) return parsePlainText(t)
        val raw = try { JSONObject(t) } catch (e: Exception) { return ParsedFile.Failure("JSON 解析失败：${e.message}") }
        val version = raw.optInt("schema_version", 0)
        if (version > SCHEMA_VERSION) return ParsedFile.Failure("文件版本 v$version 高于本 App(v$SCHEMA_VERSION)，请先升级 App")
        val top = migrateToCurrent(raw, version)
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
                ParsedFile.CardFile(card, jsonToDelta(top.optJSONObject("session_delta")), version,
                    top.optJSONObject("character")?.optString("avatar_data")?.takeIf { it.isNotBlank() })
            }
            else -> ParsedFile.Failure("无法识别的文件类型（kind=${top.optString("kind", "空")}）")
        }
    }

    private fun jsonToBundle(top: JSONObject): LibraryBundle {
        fun arr(k: String): JSONArray = top.optJSONArray(k) ?: JSONArray()
        val b = LibraryBundle()
        for (i in 0 until arr("characters").length()) arr("characters").optJSONObject(i)?.let {
            b.characters += jsonToCharacter(it)
            val d = it.optJSONObject("character")?.optString("avatar_data") ?: ""
            if (d.isNotBlank()) b.avatars[it.optJSONObject("character")?.optString("uuid") ?: ""] = d
        }
        for (i in 0 until arr("monsters").length()) arr("monsters").optJSONObject(i)?.let {
            b.monsters += jsonToMonster(it)
            val d = it.optString("avatar_data"); if (d.isNotBlank()) b.avatars[it.optString("uuid")] = d
        }
        for (i in 0 until arr("modules").length()) arr("modules").optJSONObject(i)?.let {
            b.modules += jsonToModule(it)
            val d = it.optString("avatar_data"); if (d.isNotBlank()) b.avatars[it.optString("uuid")] = d
        }
        for (i in 0 until arr("relations").length()) arr("relations").optJSONObject(i)?.let { b.relations += jsonToRelation(it) }
        for (i in 0 until arr("sessions").length()) arr("sessions").optJSONObject(i)?.let { b.sessions += jsonToSession(it) }
        for (i in 0 until arr("timeline").length()) arr("timeline").optJSONObject(i)?.let { b.timeline += jsonToTimeline(it) }
        for (i in 0 until arr("roll_logs").length()) arr("roll_logs").optJSONObject(i)?.let { b.rollLogs += jsonToLog(it) }
        for (i in 0 until arr("enemies").length()) arr("enemies").optJSONObject(i)?.let { b.enemies += jsonToEnemy(it) }
        for (i in 0 until arr("archives").length()) arr("archives").optJSONObject(i)?.let { b.archives += jsonToArchive(it) }
        for (i in 0 until arr("weapon_templates").length()) arr("weapon_templates").optJSONObject(i)?.let { b.weaponTemplates += jsonToWeaponPreset(it) }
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
