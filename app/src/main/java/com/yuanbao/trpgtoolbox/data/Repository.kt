package com.yuanbao.trpgtoolbox.data

import com.yuanbao.trpgtoolbox.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class Repository(private val dao: AppDao) {

    val characters: Flow<List<CharacterCard>> = dao.observeCards().map { l -> l.map { CardJson.cardFromJson(it.json) } }
    val monsters: Flow<List<MonsterCard>> = dao.observeMonsters().map { l -> l.map { CardJson.monsterFromJson(it.json) } }
    val modules: Flow<List<ModuleDoc>> = dao.observeModules().map { l -> l.map { CardJson.moduleFromJson(it.json) } }
    val relations: Flow<List<Relation>> = dao.observeRelations().map { l -> l.map { Relation(
        it.id, runCatching { RelationType.valueOf(it.type) }.getOrDefault(RelationType.CHARACTER_PLAYED_MODULE), it.fromUuid, it.toUuid
    ) } }
    val sessions: Flow<List<SessionRecord>> = dao.observeSessions().map { l -> l.map { CardJson.sessionFromJson(it.json) } }
    val allTimeline: Flow<List<TimelineNode>> = dao.observeAllTimeline().map { l -> l.map { CardJson.timelineFromJson(it.json) } }
    val logs: Flow<List<RollLogEntry>> = dao.observeLogs(5000).map { l -> l.map { CardJson.logFromJson(it.json) } }
    val enemies: Flow<List<EnemyInstance>> = dao.observeEnemies().map { l -> l.map { CardJson.enemyFromJson(it.json) } }
    val archives: Flow<List<KpArchive>> = dao.observeArchives().map { l -> l.map { CardJson.archiveFromJson(it.json) } }
    val weaponTemplates: Flow<List<WeaponPreset>> = dao.observeWeaponTemplates().map { l -> l.map { CardJson.weaponTemplateFromJson(it.json) } }
    val avatars: Flow<List<AvatarEntity>> = dao.observeAvatars()

    fun timeline(cardUuid: String): Flow<List<TimelineNode>> =
        dao.observeTimeline(cardUuid).map { l -> l.map { CardJson.timelineFromJson(it.json) } }

    suspend fun saveCard(c: CharacterCard) = dao.putCard(CardEntity(c.uuid, c.displayName(), c.ruleset.name, c.isTemplate, c.updatedAt, CardJson.cardToJson(c)))
    suspend fun deleteCard(uuid: String) { dao.deleteCard(uuid); dao.deleteRelationsOf(uuid); dao.deleteAvatar(uuid) }
    suspend fun saveMonster(m: MonsterCard) = dao.putMonster(MonsterEntity(m.uuid, m.name, m.ruleset.name, CardJson.monsterToJsonString(m)))
    suspend fun deleteMonster(uuid: String) { dao.deleteMonster(uuid); dao.deleteRelationsOf(uuid); dao.deleteAvatar(uuid) }
    suspend fun saveModule(m: ModuleDoc) = dao.putModule(ModuleEntity(m.uuid, m.title, m.ruleset.name, CardJson.moduleToJsonString(m)))
    suspend fun deleteModule(uuid: String) { dao.deleteModule(uuid); dao.deleteRelationsOf(uuid); dao.deleteAvatar(uuid) }
    suspend fun saveRelation(r: Relation) = dao.putRelation(RelationEntity(r.id, r.type.name, r.fromUuid, r.toUuid))
    suspend fun deleteRelation(id: String) = dao.deleteRelation(id)
    suspend fun saveSession(s: SessionRecord) = dao.putSession(SessionEntity(s.sessionId, s.seq, CardJson.sessionToJsonString(s)))
    suspend fun saveTimeline(n: TimelineNode) = dao.putTimeline(TimelineEntity(n.id, n.cardUuid, n.seq, CardJson.timelineToJsonString(n)))
    suspend fun saveLog(l: RollLogEntry) = dao.putLog(LogEntity(l.id, l.at, l.hidden, CardJson.logToJsonString(l)))
    suspend fun deleteLog(id: String) = dao.deleteLog(id)
    suspend fun clearLogs() = dao.clearLogs()
    suspend fun saveSnapshot(id: String, card: CharacterCard) = dao.putSnapshot(SnapshotEntity(id, System.currentTimeMillis(), CardJson.cardToJson(card)))
    suspend fun snapshot(id: String): CharacterCard? = dao.snapshot(id)?.let { CardJson.cardFromJson(it.json) }

    suspend fun saveEnemy(e: EnemyInstance) = dao.putEnemy(EnemyInstanceEntity(e.uuid, e.archiveId, CardJson.enemyToJsonString(e)))
    suspend fun deleteEnemy(uuid: String) = dao.deleteEnemy(uuid)
    suspend fun saveArchive(a: KpArchive) = dao.putArchive(ArchiveEntity(a.id, a.moduleUuid ?: "", a.state, CardJson.archiveToJsonString(a)))
    suspend fun deleteArchive(id: String) = dao.deleteArchive(id)
    suspend fun saveWeaponTemplate(w: WeaponPreset) =
        dao.putWeaponTemplate(WeaponTemplateEntity("${w.name}|${w.category}", "preset", CardJson.weaponTemplateToJsonString(w)))
    suspend fun deleteWeaponTemplate(id: String) = dao.deleteWeaponTemplate(id)
    suspend fun saveAvatar(uuid: String, base64: String) = dao.putAvatar(AvatarEntity(uuid, base64))
    suspend fun deleteAvatar(uuid: String) = dao.deleteAvatar(uuid)

    suspend fun exportBundle() = LibraryBundle(
        characters = characters.first().toMutableList(),
        monsters = monsters.first().toMutableList(),
        modules = modules.first().toMutableList(),
        relations = relations.first().toMutableList(),
        sessions = sessions.first().toMutableList(),
        timeline = allTimeline.first().toMutableList(),
        rollLogs = logs.first().toMutableList(),
        enemies = enemies.first().toMutableList(),
        archives = archives.first().toMutableList(),
        weaponTemplates = weaponTemplates.first().toMutableList(),
        avatars = avatars.first().associate { it.uuid to it.data }.toMutableMap()
    )
}
