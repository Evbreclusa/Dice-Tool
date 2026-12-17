package com.yuanbao.trpgtoolbox.core

/**
 * 标签分两类：系统来源标签（由关联表自动生成、不可手删）与用户自定义标签。
 * "角色经历过模组"与"怪物在模组出场"是两种不同关系类型，不混用。
 */
data class TagView(
    val name: String,
    val system: Boolean,
    val moduleUuid: String? = null,
    val relation: RelationType? = null
)

object TagEngine {
    private fun moduleTitle(modules: List<ModuleDoc>, uuid: String): String =
        modules.firstOrNull { it.uuid == uuid }?.title?.ifBlank { "未命名模组" } ?: "未知模组"

    fun characterTags(card: CharacterCard, relations: List<Relation>, modules: List<ModuleDoc>): List<TagView> {
        val sys = relations.filter {
            it.type == RelationType.CHARACTER_PLAYED_MODULE && it.fromUuid == card.uuid
        }.map { TagView(moduleTitle(modules, it.toUuid), true, it.toUuid, it.type) }
        return sys + card.customTags.map { TagView(it, false) }
    }

    fun monsterTags(monster: MonsterCard, relations: List<Relation>, modules: List<ModuleDoc>): List<TagView> {
        val sys = relations.filter {
            it.type == RelationType.MONSTER_APPEARS_IN_MODULE && it.fromUuid == monster.uuid
        }.map { TagView(moduleTitle(modules, it.toUuid), true, it.toUuid, it.type) }
        return sys + monster.customTags.map { TagView(it, false) }
    }

    fun characterModules(cardUuid: String, relations: List<Relation>): List<String> = relations
        .filter { it.type == RelationType.CHARACTER_PLAYED_MODULE && it.fromUuid == cardUuid }
        .map { it.toUuid }.distinct()

    fun monsterModules(monsterUuid: String, relations: List<Relation>): List<String> = relations
        .filter { it.type == RelationType.MONSTER_APPEARS_IN_MODULE && it.fromUuid == monsterUuid }
        .map { it.toUuid }.distinct()

    fun moduleCharacters(moduleUuid: String, relations: List<Relation>): List<String> = relations
        .filter { it.type == RelationType.CHARACTER_PLAYED_MODULE && it.toUuid == moduleUuid }
        .map { it.fromUuid }.distinct()

    fun moduleMonsters(moduleUuid: String, relations: List<Relation>): List<String> = relations
        .filter { it.type == RelationType.MONSTER_APPEARS_IN_MODULE && it.toUuid == moduleUuid }
        .map { it.fromUuid }.distinct()

    /** 结团时批量建立"角色经历过模组"关系 */
    fun linkPlayed(session: SessionRecord, cardUuids: List<String>): List<Relation> =
        cardUuids.map {
            Relation(type = RelationType.CHARACTER_PLAYED_MODULE, fromUuid = it, toUuid = session.moduleUuid ?: "")
        }.filter { it.toUuid.isNotBlank() }
}
