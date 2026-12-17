package com.yuanbao.trpgtoolbox.core

import java.util.UUID

enum class RulesetId(val label: String) {
    COC7("COC 第七版"),
    DND5E("DND 5e 2014 / SRD 5.1")
}

enum class RelationType {
    /** 角色经历过模组（历史事实） */
    CHARACTER_PLAYED_MODULE,
    /** 敌人在模组中出场（内容引用；键名保留以兼容旧文件） */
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

/**
 * 武器行：v2 扩充成功率/贯穿/次数/年代/价格。
 * rate 为 v1 旧字段（当时语义即成功率），迁移时同步到 success；
 * ammo 为装弹量文本，malfunction 为故障值文本。
 */
data class Weapon(
    val name: String = "", val skill: String = "", val rate: Int = 0,
    val damage: String = "", val range: String = "", val ammo: String = "",
    val malfunction: String = "",
    val success: Int = 0, val pierce: Boolean = false, val uses: String = "",
    val era: String = "", val price: String = ""
) {
    fun successRate(): Int = if (success != 0) success else rate
}

/** 单行技能的配置：专攻组/专攻名/本职勾选/分类/自定义/自定义基础值 */
data class SkillRowMeta(
    val group: String = "", val spec: String = "", val occupation: Boolean = false,
    val category: String = "", val custom: Boolean = false, val base: Int = -1
)

/** 技能卡开头预设 + 成功率上限（超出直接截断） */
data class CheckPreset(
    val difficulty: String = "regular", val advantage: Int = 0, val dc: Int = 10,
    val limitOccupation: Int = 99, val limitOther: Int = 50, val limitAll: Int = 99
)

/** 分类覆盖、自定义专攻预选、检定预设等本地配置，随整库导出 */
data class SkillConfig(
    val rows: MutableMap<String, SkillRowMeta> = mutableMapOf(),
    val categoryOverrides: MutableMap<String, String> = mutableMapOf(),
    val customSpecs: MutableList<String> = mutableListOf(),
    val checkPreset: CheckPreset = CheckPreset()
) {
    fun meta(skill: String): SkillRowMeta = rows[skill] ?: SkillRowMeta()
    fun category(skill: String): String = categoryOverrides[skill] ?: SkillCategories.categoryOf(skill, emptyMap())
    /** 显示过滤用：用户改过的分类优先，否则用规则书多对多归属 */
    fun categoriesOf(skill: String): List<String> =
        categoryOverrides[skill]?.let { listOf(it) } ?: SkillCategories.categoriesOf(skill)
    fun limitFor(occupation: Boolean, preset: CheckPreset): Int =
        minOf(preset.limitAll, if (occupation) preset.limitOccupation else preset.limitOther)
}

/**
 * 人物卡。自动派生值不落库，仅手动改过的写入 overrides；
 * 跑团中的血量等变化只写 current，绝不写 overrides。
 * avatar：私有目录相对文件名，或 data:image/...;base64 内嵌（导入时落地为文件）。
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
    val activeSessionRef: String? = null,
    val avatar: String = "",
    val skillConfig: SkillConfig = SkillConfig()
) {
    fun displayName(): String = meta.name.ifBlank { "未命名角色" }
}

/** 敌人模板卡：独立 schema，不复用人物卡模板；只是模板，不改状态 */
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
    val customTags: MutableList<String> = mutableListOf(),
    val avatar: String = "",
    val checkItems: MutableMap<String, Int> = mutableMapOf(),
    val weapons: MutableList<Weapon> = mutableListOf()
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
    val status: String = "planned",
    val avatar: String = ""
)

/**
 * 敌人实例：KP 从模板或现场创建，独属于某个模组存档。
 * 全程不读写模板卡；死亡只是 status 标记，销毁由 KP 在敌人卡盒手动执行。
 * 结团后 archived=true 归档只读。
 */
data class EnemyInstance(
    val uuid: String = UUID.randomUUID().toString(),
    val templateUuid: String? = null,
    val archiveId: String = "",
    val moduleUuid: String? = null,
    val ruleset: RulesetId = RulesetId.COC7,
    val name: String = "敌人",
    val avatar: String = "",
    val attributes: MutableMap<String, Int> = mutableMapOf(),
    val current: MutableMap<String, Int> = mutableMapOf(),
    val damage: String = "",
    val armor: String = "",
    val notes: String = "",
    val checkItems: MutableMap<String, Int> = mutableMapOf(),
    val weapons: MutableList<Weapon> = mutableListOf(),
    val status: MutableList<String> = mutableListOf(),
    val dead: Boolean = false,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun hp(): Int = current["hp"] ?: attributes["hp"] ?: 10
    fun maxHp(): Int = attributes["hp"] ?: 10
}

/** KP 模组存档：一个模组可挂多个存档；界面只显示「跑团中/停团」 */
data class KpArchive(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String = UUID.randomUUID().toString(),
    val moduleUuid: String? = null,
    val moduleTitle: String = "",
    val ruleset: RulesetId = RulesetId.COC7,
    val state: String = "running",       // running / stopped
    val outcome: SessionOutcome? = null, // 结算写进导出卡，用于玩家侧时间线闭合
    val startedAt: Long = System.currentTimeMillis(),
    val endedAt: Long = 0,
    val characterUuids: MutableList<String> = mutableListOf(),
    val enemyUuids: MutableList<String> = mutableListOf(),
    val combatUuids: MutableList<String> = mutableListOf(),
    val combatStatus: MutableMap<String, MutableList<String>> = mutableMapOf(),
    val currentValues: MutableMap<String, Int> = mutableMapOf(), // "uuid:field" -> 值，只读卡可改的状态
    val initiatives: MutableMap<String, Int> = mutableMapOf(),  // uuid -> 先攻值
    val changes: MutableList<StateChange> = mutableListOf(),
    val turn: Int = 0
) {
    fun stateLabel(): String = if (state == "running") "跑团中" else "停团"
}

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

/** 判定/暗骰共用日志：fieldLabel 为空时日志只记时间与结果 */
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
    /** 由暗头卡片产生；揭示后仍归暗骰页，日志按此分流 */
    val secret: Boolean = false,
    val sessionId: String? = null,
    val archiveId: String? = null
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
    val rollLogs: MutableList<RollLogEntry> = mutableListOf(),
    val enemies: MutableList<EnemyInstance> = mutableListOf(),
    val archives: MutableList<KpArchive> = mutableListOf(),
    val weaponTemplates: MutableList<WeaponPreset> = mutableListOf(),
    val avatars: MutableMap<String, String> = mutableMapOf() // uuid -> base64 压缩头像
)
