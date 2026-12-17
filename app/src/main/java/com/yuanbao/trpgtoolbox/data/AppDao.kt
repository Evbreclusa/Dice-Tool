package com.yuanbao.trpgtoolbox.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** 主表存 JSON 列 + 索引字段；关联、会话、时间线为独立轻量表 */
@Entity(tableName = "cards")
data class CardEntity(
    @PrimaryKey val uuid: String,
    val name: String,
    val ruleset: String,
    val isTemplate: Boolean,
    val updatedAt: Long,
    val json: String
)

@Entity(tableName = "monsters")
data class MonsterEntity(
    @PrimaryKey val uuid: String,
    val name: String,
    val ruleset: String,
    val json: String
)

@Entity(tableName = "modules")
data class ModuleEntity(
    @PrimaryKey val uuid: String,
    val title: String,
    val ruleset: String,
    val json: String
)

@Entity(tableName = "relations")
data class RelationEntity(
    @PrimaryKey val id: String,
    val type: String,
    val fromUuid: String,
    val toUuid: String
)

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val sessionId: String,
    val seq: Long,
    val json: String
)

@Entity(tableName = "timeline")
data class TimelineEntity(
    @PrimaryKey val id: String,
    val cardUuid: String,
    val seq: Long,
    val json: String
)

@Entity(tableName = "roll_logs")
data class LogEntity(
    @PrimaryKey val id: String,
    val at: Long,
    val hidden: Boolean,
    val json: String
)

/** 覆盖前的旧卡快照，时间线只存引用 ID 指向此表 */
@Entity(tableName = "snapshots")
data class SnapshotEntity(
    @PrimaryKey val id: String,
    val at: Long,
    val json: String
)

/** v2 新增：敌人实例、KP 存档、自定义武器模板、头像数据 */
@Entity(tableName = "enemy_instances")
data class EnemyInstanceEntity(
    @PrimaryKey val uuid: String,
    val archiveId: String,
    val json: String
)

@Entity(tableName = "archives")
data class ArchiveEntity(
    @PrimaryKey val id: String,
    val moduleUuid: String,
    val state: String,
    val json: String
)

@Entity(tableName = "weapon_templates")
data class WeaponTemplateEntity(
    @PrimaryKey val id: String,
    val ruleset: String,
    val json: String
)

@Entity(tableName = "avatars")
data class AvatarEntity(
    @PrimaryKey val uuid: String,
    val data: String
)

@Dao
interface AppDao {
    @Query("SELECT * FROM cards ORDER BY updatedAt DESC")
    fun observeCards(): Flow<List<CardEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCard(e: CardEntity)
    @Query("DELETE FROM cards WHERE uuid = :uuid") suspend fun deleteCard(uuid: String)

    @Query("SELECT * FROM monsters ORDER BY name")
    fun observeMonsters(): Flow<List<MonsterEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMonster(e: MonsterEntity)
    @Query("DELETE FROM monsters WHERE uuid = :uuid") suspend fun deleteMonster(uuid: String)

    @Query("SELECT * FROM modules ORDER BY title")
    fun observeModules(): Flow<List<ModuleEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putModule(e: ModuleEntity)
    @Query("DELETE FROM modules WHERE uuid = :uuid") suspend fun deleteModule(uuid: String)

    @Query("SELECT * FROM relations")
    fun observeRelations(): Flow<List<RelationEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRelation(e: RelationEntity)
    @Query("DELETE FROM relations WHERE id = :id") suspend fun deleteRelation(id: String)
    @Query("DELETE FROM relations WHERE fromUuid = :uuid OR toUuid = :uuid") suspend fun deleteRelationsOf(uuid: String)

    @Query("SELECT * FROM sessions ORDER BY seq DESC")
    fun observeSessions(): Flow<List<SessionEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSession(e: SessionEntity)

    @Query("SELECT * FROM timeline WHERE cardUuid = :cardUuid ORDER BY seq")
    fun observeTimeline(cardUuid: String): Flow<List<TimelineEntity>>
    @Query("SELECT * FROM timeline ORDER BY seq")
    fun observeAllTimeline(): Flow<List<TimelineEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTimeline(e: TimelineEntity)

    @Query("SELECT * FROM roll_logs ORDER BY at DESC LIMIT :limit")
    fun observeLogs(limit: Int): Flow<List<LogEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putLog(e: LogEntity)
    @Query("DELETE FROM roll_logs") suspend fun clearLogs()
    @Query("DELETE FROM roll_logs WHERE id = :id") suspend fun deleteLog(id: String)

    @Query("SELECT * FROM snapshots WHERE id = :id")
    suspend fun snapshot(id: String): SnapshotEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSnapshot(e: SnapshotEntity)

    @Query("SELECT * FROM enemy_instances")
    fun observeEnemies(): Flow<List<EnemyInstanceEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putEnemy(e: EnemyInstanceEntity)
    @Query("DELETE FROM enemy_instances WHERE uuid = :uuid") suspend fun deleteEnemy(uuid: String)

    @Query("SELECT * FROM archives ORDER BY json")
    fun observeArchives(): Flow<List<ArchiveEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putArchive(e: ArchiveEntity)
    @Query("DELETE FROM archives WHERE id = :id") suspend fun deleteArchive(id: String)

    @Query("SELECT * FROM weapon_templates")
    fun observeWeaponTemplates(): Flow<List<WeaponTemplateEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putWeaponTemplate(e: WeaponTemplateEntity)
    @Query("DELETE FROM weapon_templates WHERE id = :id") suspend fun deleteWeaponTemplate(id: String)

    @Query("SELECT * FROM avatars")
    fun observeAvatars(): Flow<List<AvatarEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putAvatar(e: AvatarEntity)
    @Query("DELETE FROM avatars WHERE uuid = :uuid") suspend fun deleteAvatar(uuid: String)
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `enemy_instances` (`uuid` TEXT NOT NULL, `archiveId` TEXT NOT NULL, `json` TEXT NOT NULL, PRIMARY KEY(`uuid`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `archives` (`id` TEXT NOT NULL, `moduleUuid` TEXT NOT NULL, `state` TEXT NOT NULL, `json` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `weapon_templates` (`id` TEXT NOT NULL, `ruleset` TEXT NOT NULL, `json` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `avatars` (`uuid` TEXT NOT NULL, `data` TEXT NOT NULL, PRIMARY KEY(`uuid`))")
    }
}

@Database(
    entities = [CardEntity::class, MonsterEntity::class, ModuleEntity::class,
        RelationEntity::class, SessionEntity::class, TimelineEntity::class,
        LogEntity::class, SnapshotEntity::class,
        EnemyInstanceEntity::class, ArchiveEntity::class, WeaponTemplateEntity::class, AvatarEntity::class],
    version = 2, exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "trpg_toolbox.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
