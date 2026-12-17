package com.yuanbao.trpgtoolbox.core

import java.util.UUID

enum class RulesetId(val label: String) {
    COC7("COC 第七版"),
    DND5E("DND 5e 2014 / SRD 5.1")
}

enum class RelationType {
    /** 角色经历过模组（历史事实） */
    CHARACTER_PLAYED_MODULE,
    /** 怪物在模组中出场（内容引用） */
    MONSTER_APPEARS_IN_MODULE
}

enum class SessionOutcome { PAUSED, COMPLETED }
enum class TimelineKind { BACKUP, SESSION_START, SESSION_END }
enum class FieldType { ATTRIBUTE, SKILL, WEAPON, SAVE, OTHER }
enum class StateChangeKind { FIXED, DICE }

data class Difficulty(val key: String, val label: String, val description: String)

data class DerivedValue(val key: String, val label: String, val value: Int, val formula: String)

data class CheckDescriptor(
    val ruleset: RulesetId,
    val fieldKey: String,
    val fieldLabel: String,
    val fieldType: FieldType,
    val baseValue: Int,
    val diceExpression: String,
    val note: String = ""
)

data class CheckOutcome(val grade: String, val success: Boolean, val detail: String)

data class Meta(
    val name: String = "", val player: String = "", val occupation: String = "",
    val age: Int = 0, val gender: String = "", val residence: String = "",
    val birthplace: String = "", val era: String = ""
)

data class Weapon(
    val name: String = "", val skill: String = "", val rate: Int = 0,
    val damage: String = "", val range: String = "", val ammo: String = "",
    val malfunction: String = ""
)

/**
 * 人物卡。自动派生值不落库，仅手动改过的写入 overrides；
 * 跑团中的血量等变化只写 current，绝不写 overrides。
 */
data class CharacterCard(
    val uuid: String = UUID.randomUUID().toString(),
    val ruleset: RulesetId = RulesetId.COC7,
    val meta: Meta = Meta(),
    val attributes: MutableMap<String, Int> = mutableMapOf(),
    val skills: MutableMap<String, Int> = mutableMapOf(),
    val current: MutableMap<String, Int> = mutableMapOf(),
    val overrides: MutableMap<String, Int> = mutableMapOf(),
    val customTags: MutableList<String> = mutableListOf(),
    val weapons: MutableList<Weapon> = mutableListOf(),
    val background: MutableMap<String, String> = mutableMapOf(),
    val baseRevision: Int = 1,
    val updatedAt: Long = System.currentTimeMillis(),
    val isTemplate: Boolean = false,
    val activeSessionRef: String? = null
) {
    fun displayName(): String = meta.name.ifBlank { "未命名角色" }
}

/** 怪物卡独立 schema，不复用人物卡模板 */
data class MonsterCard(
    val uuid: String = UUID.randomUUID().toString(),
    val ruleset: RulesetId = RulesetId.COC7,
    val name: String = "",
    val description: String = "",
    val attributes: MutableMap<String, Int> = mutableMapOf(),
    val current: MutableMap<String, Int> = mutableMapOf(),
    val damage: String = "",
    val armor: String = "",
    val notes: String = "",
    val customTags: MutableList<String> = mutableListOf()
)

/** 模组库：元数据 + 纯文本正文 + 章节锚点，不做富文本 */
data class ModuleDoc(
    val uuid: String = UUID.randomUUID().toString(),
    val ruleset: RulesetId = RulesetId.COC7,
    val title: String = "",
    val players: String = "",
    val duration: String = "",
    val version: String = "",
    val body: String = "",
    val customTags: MutableList<String> = mutableListOf(),
    val status: String = "planned"
)

data class Relation(
    val id: String = UUID.randomUUID().toString(),
    val type: RelationType,
    val fromUuid: String,
    val toUuid: String
)

data class StateChange(
    val targetUuid: String,
    val field: String,
    val kind: StateChangeKind,
    val amount: Int,
    val expression: String = "",
    val note: String = "",
    val at: Long = System.currentTimeMillis()
)

/** KP 结束跑团后落库的会话记录（结算落库，不是"同步"） */
data class SessionRecord(
    val sessionId: String = UUID.randomUUID().toString(),
    val moduleUuid: String? = null,
    val moduleTitle: String = "",
    val outcome: SessionOutcome = SessionOutcome.PAUSED,
    val startedAt: Long = System.currentTimeMillis(),
    val endedAt: Long = System.currentTimeMillis(),
    val participantUuids: MutableList<String> = mutableListOf(),
    val beforeRef: String? = null,
    val afterRef: String? = null,
    val stateChanges: MutableList<StateChange> = mutableListOf(),
    val seq: Long = 0
)

/** 时间线节点只存快照引用 ID，不内嵌整卡 JSON */
data class TimelineNode(
    val id: String = UUID.randomUUID().toString(),
    val cardUuid: String,
    val seq: Long,
    val at: Long = System.currentTimeMillis(),
    val kind: TimelineKind,
    val sessionId: String? = null,
    val moduleUuid: String? = null,
    val moduleTitle: String? = null,
    val outcome: SessionOutcome? = null,
    val snapshotRef: String? = null,
    val label: String = "",
    val locked: Boolean = false
)

data class RollLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val at: Long = System.currentTimeMillis(),
    val cardUuid: String? = null,
    val cardName: String = "",
    val expression: String = "",
    val diceDetail: String = "",
    val total: Int = 0,
    val fieldKey: String = "",
    val fieldLabel: String = "",
    val difficulty: String = "",
    val advantage: Int = 0,
    val grade: String = "",
    val hidden: Boolean = false,
    val revealed: Boolean = false,
    val sessionId: String? = null
)

/** 导出卡的可选段：一个文件既能当卡导入，又能当时间线节点导入 */
data class SessionDelta(
    val sessionId: String,
    val moduleUuid: String? = null,
    val moduleTitle: String = "",
    val outcome: SessionOutcome = SessionOutcome.PAUSED,
    val startedAt: Long = 0,
    val endedAt: Long = 0,
    val participantUuids: MutableList<String> = mutableListOf(),
    val beforeRef: String? = null,
    val afterRef: String? = null,
    val stateChanges: MutableList<StateChange> = mutableListOf(),
    val seq: Long = 0
)

data class LibraryBundle(
    val characters: MutableList<CharacterCard> = mutableListOf(),
    val monsters: MutableList<MonsterCard> = mutableListOf(),
    val modules: MutableList<ModuleDoc> = mutableListOf(),
    val relations: MutableList<Relation> = mutableListOf(),
    val sessions: MutableList<SessionRecord> = mutableListOf(),
    val timeline: MutableList<TimelineNode> = mutableListOf(),
    val rollLogs: MutableList<RollLogEntry> = mutableListOf()
)
