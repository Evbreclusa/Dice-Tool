package com.yuanbao.trpgtoolbox.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 导入合并：uuid 一致才询问；base_revision 不一致给三选一；
 * 默认推荐"只合并状态字段"（导出物本质是状态增量，不吃掉玩家自己的加点/装备）。
 */
object CardMerge {
    enum class Decision { OVERWRITE, STATE_ONLY, CANCEL }

    data class Conflict(
        val uuidSame: Boolean,
        val revisionSame: Boolean,
        val local: CharacterCard?,
        val message: String,
        val recommended: Decision
    )

    data class MergeResult(
        val card: CharacterCard?,
        val backup: CharacterCard?,
        val nodes: List<TimelineNode>,
        val message: String
    )

    fun inspect(local: CharacterCard?, incoming: CharacterCard): Conflict {
        if (local == null) return Conflict(true, true, null, "新角色，将加入角色卡库", Decision.STATE_ONLY)
        val same = local.baseRevision == incoming.baseRevision
        return Conflict(
            true, same, local,
            if (same) "基线一致（rev ${local.baseRevision}），可安全覆盖"
            else "本地已改动（rev ${local.baseRevision}）与导出基线（rev ${incoming.baseRevision}）不一致，整卡覆盖会吃掉你的加点/装备",
            if (same) Decision.OVERWRITE else Decision.STATE_ONLY
        )
    }

    /**
     * @param seq 本地单调递增序号（系统时间只作展示，不作排序键）
     * @param snapshotRef 覆盖前旧卡的快照引用 ID，时间线节点只存引用不内嵌整卡
     */
    fun merge(
        local: CharacterCard?,
        incoming: CharacterCard,
        delta: SessionDelta?,
        decision: Decision,
        seq: Long,
        snapshotRef: String
    ): MergeResult {
        if (decision == Decision.CANCEL) return MergeResult(null, null, emptyList(), "已取消导入")
        if (local == null) {
            val c = incoming.copy(activeSessionRef = if (delta?.outcome == SessionOutcome.COMPLETED) null else incoming.activeSessionRef)
            return MergeResult(c, null, nodesFor(c, delta, seq, null), "已作为新角色加入角色卡库")
        }

        val backup = if (decision == Decision.OVERWRITE) local else null
        val merged = when (decision) {
            Decision.OVERWRITE -> incoming.copy(uuid = local.uuid, updatedAt = System.currentTimeMillis())
            Decision.STATE_ONLY -> {
                val current = local.current.toMutableMap()
                incoming.current.forEach { (k, v) -> current[k] = v }
                local.copy(
                    current = current,
                    baseRevision = incoming.baseRevision,
                    updatedAt = System.currentTimeMillis(),
                    activeSessionRef = if (delta?.outcome == SessionOutcome.COMPLETED) null else (delta?.sessionId ?: local.activeSessionRef)
                )
            }
            Decision.CANCEL -> local
        }
        val nodes = mutableListOf<TimelineNode>()
        if (backup != null) {
            nodes += TimelineNode(
                cardUuid = local.uuid, seq = seq, kind = TimelineKind.BACKUP,
                snapshotRef = snapshotRef, label = "覆盖前备份 · ${fmt(System.currentTimeMillis())}"
            )
        }
        nodes += nodesFor(merged, delta, seq + 1, if (backup != null) snapshotRef else null)
        val msg = if (decision == Decision.STATE_ONLY) "已只合并状态字段，技能/装备/背景保持不变" else "已整卡覆盖，旧卡已备份进时间线"
        return MergeResult(merged, backup, nodes, msg)
    }

    private fun nodesFor(card: CharacterCard, delta: SessionDelta?, seq: Long, beforeRef: String?): List<TimelineNode> {
        if (delta == null) return emptyList()
        val title = delta.moduleTitle.ifBlank { "未命名模组" }
        return when (delta.outcome) {
            SessionOutcome.COMPLETED -> listOf(
                TimelineNode(
                    cardUuid = card.uuid, seq = seq, kind = TimelineKind.SESSION_END,
                    sessionId = delta.sessionId, moduleUuid = delta.moduleUuid, moduleTitle = title,
                    outcome = SessionOutcome.COMPLETED, snapshotRef = beforeRef,
                    label = "结团 · $title", locked = true
                )
            )
            SessionOutcome.PAUSED -> listOf(
                TimelineNode(
                    cardUuid = card.uuid, seq = seq, kind = TimelineKind.SESSION_START,
                    sessionId = delta.sessionId, moduleUuid = delta.moduleUuid, moduleTitle = title,
                    outcome = SessionOutcome.PAUSED, snapshotRef = beforeRef,
                    label = "跑团中 · $title（暂停）"
                )
            )
        }
    }

    fun fmt(t: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(t))
}

data class TimelineSegment(
    val sessionId: String,
    val moduleUuid: String?,
    val moduleTitle: String,
    val startSeq: Long,
    val startAt: Long,
    val endSeq: Long? = null,
    val endAt: Long? = null,
    val outcome: SessionOutcome? = null,
    val closed: Boolean = false,
    val paused: Boolean = false
)

/** 涂色区间：[开始节点, 同会话 outcome=COMPLETED 的结束节点]；PAUSED 为虚线/浅色未闭合 */
object TimelinePainter {
    fun segments(nodes: List<TimelineNode>): List<TimelineSegment> {
        val open = LinkedHashMap<String, TimelineSegment>()
        val done = mutableListOf<TimelineSegment>()
        nodes.sortedBy { it.seq }.forEach { n ->
            val sid = n.sessionId ?: return@forEach
            when (n.kind) {
                TimelineKind.SESSION_START -> {
                    val cur = open[sid]
                    open[sid] = cur?.copy(paused = n.outcome == SessionOutcome.PAUSED || cur.paused)
                        ?: TimelineSegment(sid, n.moduleUuid, n.moduleTitle ?: "", n.seq, n.at,
                            paused = n.outcome == SessionOutcome.PAUSED)
                }
                TimelineKind.SESSION_END -> {
                    if (n.outcome == SessionOutcome.PAUSED) {
                        // 暂停只是断点：段保持开放，用虚线/浅色表示，等结团才实心收尾
                        open[sid]?.let { open[sid] = it.copy(paused = true) }
                        return@forEach
                    }
                    val s = open.remove(sid) ?: TimelineSegment(sid, n.moduleUuid, n.moduleTitle ?: "", n.seq, n.at)
                    done += s.copy(
                        endSeq = n.seq, endAt = n.at, outcome = n.outcome,
                        closed = n.outcome == SessionOutcome.COMPLETED, paused = false
                    )
                }
                else -> Unit
            }
        }
        return (done + open.values).sortedBy { it.startSeq }
    }
}
