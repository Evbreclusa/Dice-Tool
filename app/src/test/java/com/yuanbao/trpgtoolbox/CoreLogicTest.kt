package com.yuanbao.trpgtoolbox

import com.yuanbao.trpgtoolbox.core.*
import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/** 规则计算层为纯函数，可无 Android 环境测试 */
class CoreLogicTest {
    private val roller = DiceRoller(Random(42))

    @Test fun diceExpression() {
        val r = roller.roll("3d6")
        assertEquals(3, r.dice.size)
        assertTrue(r.total in 3..18)
        assertTrue(r.detail.contains("="))
        repeat(50) {
            val k = roller.roll("4d6kh3")
            assertEquals(3, k.keptDice.size)
            val b = roller.roll("1d100b1")
            assertEquals(2, b.dice.count { it.tag == "十位" })
            assertEquals(b.dice.filter { it.tag == "十位" }.minOf { it.value },
                b.dice.first { it.tag == "十位" && it.kept }.value)
            val p = roller.roll("1d100p1")
            assertEquals(p.dice.filter { it.tag == "十位" }.maxOf { it.value },
                p.dice.first { it.tag == "十位" && it.kept }.value)
            assertTrue(b.total in 1..100 && p.total in 1..100)
            val a = roller.roll("d20优势")
            assertEquals(2, a.dice.size)
            assertEquals(a.dice.maxOf { it.value }, a.total)
            assertTrue(roller.roll("2d6+3").total in 5..15)
        }
        assertThrows(DiceSyntaxException::class.java) { roller.roll("d") }
        assertThrows(DiceSyntaxException::class.java) { roller.roll("101d6") }
    }

    private val coc = CharacterCard(
        ruleset = RulesetId.COC7, meta = Meta(name = "测试调查员", age = 25),
        attributes = mutableMapOf("str" to 60, "dex" to 70, "siz" to 60, "app" to 50,
            "con" to 50, "int" to 70, "pow" to 60, "edu" to 70, "luk" to 50),
        skills = mutableMapOf("侦查" to 75, "克苏鲁神话" to 4)
    )

    @Test fun cocDerived() {
        assertEquals(11, Coc7Rules.derivedValue(coc, "hp_max"))
        assertEquals(12, Coc7Rules.derivedValue(coc, "mp_max"))
        assertEquals(60, Coc7Rules.derivedValue(coc, "san_init"))
        assertEquals(95, Coc7Rules.derivedValue(coc, "san_max"))
        assertEquals(280, Coc7Rules.derivedValue(coc, "occupation_points"))
        assertEquals(140, Coc7Rules.derivedValue(coc, "interest_points"))
        assertEquals(30, Coc7Rules.derivedValue(coc, "str_half"))
        assertEquals(12, Coc7Rules.derivedValue(coc, "str_fifth"))
        assertEquals("+1D4", Coc7Rules.dbAndBuild(145).first)
        assertEquals("-2", Coc7Rules.dbAndBuild(50).first)
        assertEquals(8, Coc7Rules.derivedValue(coc, "mov"))
        assertEquals(5, Coc7Rules.derivedValue(coc.copy(meta = coc.meta.copy(age = 65)), "mov"))
        assertEquals(20, Coc7Rules.effectiveDerived(coc.copy(overrides = mutableMapOf("hp_max" to 20)))
            .first { it.key == "hp_max" }.value)
    }

    private val dnd = CharacterCard(
        ruleset = RulesetId.DND5E, meta = Meta(name = "测试冒险者"),
        attributes = mutableMapOf("str" to 8, "dex" to 16, "con" to 14, "int" to 10,
            "wis" to 13, "cha" to 12, "level" to 5),
        skills = mutableMapOf("察觉" to 1)
    )

    @Test fun dndDerived() {
        assertEquals(-1, Dnd5eRules.derivedValue(dnd, "str_mod")) // 负数向下取整
        assertEquals(3, Dnd5eRules.derivedValue(dnd, "prof"))
        assertEquals(13, Dnd5eRules.derivedValue(dnd, "ac"))
        assertEquals(12, Dnd5eRules.derivedValue(dnd, "hp_max"))
        assertEquals(3, Dnd5eRules.derivedValue(dnd, "initiative"))
        assertEquals(14, Dnd5eRules.derivedValue(dnd, "passive_perception"))
        assertEquals(12, Dnd5eRules.derivedValue(dnd, "spell_dc"))
    }

    @Test fun judgementPipelines() {
        val desc = CheckDescriptor(RulesetId.COC7, "侦查", "侦查", FieldType.SKILL, 75, "1d100")
        val roll = RollResult("1d100", listOf(DieRoll(100, 40)), 0, 40, "40")
        assertTrue(Coc7Rules.evaluate(desc, Coc7Rules.difficulty("regular"), null, roll).success)
        assertFalse(Coc7Rules.evaluate(desc, Coc7Rules.difficulty("extreme"), null, roll).success)
        assertEquals("大成功", Coc7Rules.evaluate(desc, Coc7Rules.difficulty("regular"), null,
            RollResult("1d100", listOf(DieRoll(100, 1)), 0, 1, "1")).grade)
        assertEquals("1d100b2", Coc7Rules.buildDice(desc, 2))
        assertEquals("1d100p1", Coc7Rules.buildDice(desc, -1))
        val dd = CheckDescriptor(RulesetId.DND5E, "察觉", "察觉", FieldType.SKILL, 4, "1d20")
        val dr = RollResult("2d20kh1", listOf(DieRoll(20, 15, true), DieRoll(20, 3, false)), 0, 15, "15")
        assertEquals(19, Dnd5eRules.finalTotal(dd, dr))
        assertEquals("2d20kh1", Dnd5eRules.buildDice(dd, 1))
        assertTrue(Dnd5eRules.evaluate(dd, Dnd5eRules.difficulty("dc"), 18, dr).success)
    }

    @Test fun jsonRoundTrip() {
        val delta = SessionDelta("S1", moduleTitle = "测试模组", outcome = SessionOutcome.COMPLETED, seq = 3)
        val parsed = CardJson.decode(CardJson.encodeCharacter(coc, delta).toString())
        assertTrue(parsed is ParsedFile.CardFile)
        parsed as ParsedFile.CardFile
        assertEquals(coc.uuid, parsed.card.uuid)
        assertEquals(coc.attributes, parsed.card.attributes)
        assertEquals(coc.skills, parsed.card.skills)
        assertEquals(SessionOutcome.COMPLETED, parsed.delta?.outcome)
        val b = LibraryBundle().apply {
            characters += coc; modules += ModuleDoc(title = "测试模组")
            relations += Relation(type = RelationType.CHARACTER_PLAYED_MODULE, fromUuid = coc.uuid, toUuid = "M1")
            timeline += TimelineNode(cardUuid = coc.uuid, seq = 1, kind = TimelineKind.SESSION_END,
                sessionId = "S1", outcome = SessionOutcome.COMPLETED, locked = true)
        }
        val bp = CardJson.decode(CardJson.encodeBundle(b).toString())
        assertTrue(bp is ParsedFile.BundleFile)
        bp as ParsedFile.BundleFile
        assertEquals(1, bp.bundle.characters.size)
        assertEquals(1, bp.bundle.timeline.size)
        assertTrue(CardJson.decode("{\"schema_version\":99,\"kind\":\"character\"}") is ParsedFile.Failure)
        val plain = CardJson.decode("姓名 张三 力量50 体质60 侦查75 敏捷70")
        assertTrue(plain is ParsedFile.PlainText)
        plain as ParsedFile.PlainText
        assertEquals(50, plain.card.attributes["str"])
        assertEquals(35, plain.card.skills["闪避"])
    }

    @Test fun mergeAndTimeline() {
        val local = coc.copy(skills = mutableMapOf("侦查" to 90), current = mutableMapOf("hp" to 11), baseRevision = 2)
        val incoming = coc.copy(current = mutableMapOf("hp" to 6), baseRevision = 3)
        val conflict = CardMerge.inspect(local, incoming)
        assertFalse(conflict.revisionSame)
        assertEquals(CardMerge.Decision.STATE_ONLY, conflict.recommended)
        val mr = CardMerge.merge(local, incoming, SessionDelta("S1", outcome = SessionOutcome.COMPLETED,
            moduleTitle = "测试模组"), CardMerge.Decision.STATE_ONLY, 10, "SNAP1")
        assertEquals(90, mr.card!!.skills["侦查"])
        assertEquals(6, mr.card!!.current["hp"])
        assertNull(mr.backup)
        assertTrue(mr.nodes.any { it.kind == TimelineKind.SESSION_END && it.locked })
        val ow = CardMerge.merge(local, incoming, null, CardMerge.Decision.OVERWRITE, 20, "SNAP2")
        assertNotNull(ow.backup)
        assertTrue(ow.nodes.any { it.kind == TimelineKind.BACKUP && it.snapshotRef == "SNAP2" })
        val segs = TimelinePainter.segments(listOf(
            TimelineNode(cardUuid = coc.uuid, seq = 1, kind = TimelineKind.SESSION_START, sessionId = "S1"),
            TimelineNode(cardUuid = coc.uuid, seq = 2, kind = TimelineKind.SESSION_END, sessionId = "S1", outcome = SessionOutcome.PAUSED),
            TimelineNode(cardUuid = coc.uuid, seq = 3, kind = TimelineKind.SESSION_END, sessionId = "S1", outcome = SessionOutcome.COMPLETED)
        ))
        assertEquals(1, segs.size) // 暂停→续团仍属同一会话
        assertTrue(segs[0].closed)
    }

    @Test fun tagsAndStateEngine() {
        val rels = listOf(
            Relation(type = RelationType.CHARACTER_PLAYED_MODULE, fromUuid = coc.uuid, toUuid = "M1"),
            Relation(type = RelationType.MONSTER_APPEARS_IN_MODULE, fromUuid = "MON1", toUuid = "M1"))
        val mods = listOf(ModuleDoc(uuid = "M1", title = "测试模组"))
        assertTrue(TagEngine.characterTags(coc, rels, mods).any { it.system && it.name == "测试模组" })
        assertTrue(TagEngine.moduleCharacters("M1", rels).contains(coc.uuid))
        assertTrue(TagEngine.moduleMonsters("M1", rels).contains("MON1"))
        assertTrue(TagEngine.monsterModules(coc.uuid, rels).isEmpty())
        val after = StateEngine.apply(coc, "hp", -4, Coc7Rules)
        assertEquals(7, after.current["hp"])
        assertTrue(after.overrides.isEmpty())
        assertEquals(11, Coc7Rules.derivedValue(after, "hp_max"))
    }
}
