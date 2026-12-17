package com.yuanbao.trpgtoolbox.core

import kotlin.math.abs

/** 规则差异用策略接口隔离，UI 层只依赖本接口，不写规则分支 */
abstract class Ruleset {
    abstract val id: RulesetId
    abstract val displayName: String
    abstract fun attributeKeys(): List<String>
    abstract fun attributeLabel(key: String): String
    abstract fun attributeDice(key: String): String
    abstract fun skillBase(): Map<String, Int>
    abstract fun derived(card: CharacterCard): List<DerivedValue>
    abstract fun descriptors(card: CharacterCard): List<CheckDescriptor>
    abstract fun validate(card: CharacterCard): List<String>
    abstract fun buildDice(desc: CheckDescriptor, advantage: Int): String
    abstract fun evaluate(desc: CheckDescriptor, diff: Difficulty, dc: Int?, roll: RollResult): CheckOutcome

    open fun difficulties(): List<Difficulty> = listOf(Difficulty("dc", "DC", "由 DM 指定难度等级"))
    open fun levelLabel(): String = "等级"
    open fun finalTotal(desc: CheckDescriptor, roll: RollResult): Int = roll.total

    /** 派生值默认由公式算，只有用户手动改过的才读覆写表 */
    fun effectiveDerived(card: CharacterCard): List<DerivedValue> =
        derived(card).map { d -> card.overrides[d.key]?.let { d.copy(value = it, formula = "手动覆写") } ?: d }

    fun difficulty(key: String): Difficulty = difficulties().firstOrNull { it.key == key } ?: difficulties().first()
    fun derivedValue(card: CharacterCard, key: String): Int =
        effectiveDerived(card).firstOrNull { it.key == key }?.value ?: 0

    protected fun a(card: CharacterCard, key: String): Int = card.attributes[key] ?: 0
    protected fun mod(v: Int): Int = Math.floorDiv(v - 10, 2)

    companion object {
        fun of(id: RulesetId): Ruleset = when (id) {
            RulesetId.COC7 -> Coc7Rules
            RulesetId.DND5E -> Dnd5eRules
        }
    }
}

object Coc7Rules : Ruleset() {
    override val id = RulesetId.COC7
    override val displayName = "COC 第七版 调查员"
    override fun levelLabel() = "年代"

    private val keys = listOf("str", "dex", "siz", "app", "con", "int", "pow", "edu", "luk")
    private val labels = mapOf(
        "str" to "力量 STR", "dex" to "敏捷 DEX", "siz" to "体型 SIZ",
        "app" to "外貌 APP", "con" to "体质 CON", "int" to "智力 INT",
        "pow" to "意志 POW", "edu" to "教育 EDU", "luk" to "幸运 LUK"
    )
    private val dice = mapOf(
        "str" to "3d6×5", "dex" to "3d6×5", "siz" to "(2d6+6)×5",
        "app" to "3d6×5", "con" to "3d6×5", "int" to "(2d6+6)×5",
        "pow" to "3d6×5", "edu" to "(2d6+6)×5", "luk" to "3d6×5"
    )
    override fun attributeKeys() = keys
    override fun attributeLabel(key: String) = labels[key] ?: key
    override fun attributeDice(key: String) = dice[key] ?: "3d6×5"

    /**
     * COC7 第七版规则书标准技能表（非专攻组项），基础值按规则书。
     * 专攻组（母语/外语/科学/格斗/射击/生存/驾驶/技艺）由 slotSkills() 的固定槽位承载，
     * 不再预填具体专攻行；母语与闪避由属性自动算，在 initialSkills() 覆盖。
     */
    override fun skillBase(): Map<String, Int> = mapOf(
        "会计" to 5, "人类学" to 1, "估价" to 5, "考古学" to 1,
        "取悦" to 15, "攀爬" to 20, "信用评级" to 0, "克苏鲁神话" to 0,
        "乔装" to 5, "汽车驾驶" to 20, "电气维修" to 10, "话术" to 5,
        "急救" to 30, "历史" to 5, "恐吓" to 15, "跳跃" to 20,
        "法律" to 5, "图书馆使用" to 20, "聆听" to 20, "锁匠" to 1,
        "机械维修" to 10, "医学" to 1, "博物学" to 10, "领航" to 10,
        "神秘学" to 5, "操作重型机械" to 1, "说服" to 10, "精神分析" to 1,
        "心理学" to 10, "骑术" to 5, "妙手" to 10, "侦查" to 25,
        "潜行" to 20, "游泳" to 20, "投掷" to 20, "追踪" to 10,
        "计算机使用" to 1, "电子学" to 1, "电子学Ω" to 1, "爆破" to 1,
        "炮术" to 1, "催眠" to 1, "潜水" to 1, "药学" to 1,
        "驯兽" to 5
    )

    /** 固定专攻槽：外语 2，科学/格斗/射击/生存/驾驶/技艺 各 3；母语那 1 个由 skillBase 的「母语」裸键承担 */
    fun slotSkills(): MutableMap<String, Int> = SkillSpecs.groups
        .filter { it.key != "own" }
        .flatMap { g -> (1..SkillSpecs.slotCount(g.key)).map {
            SkillSpecs.slotKey(g.key, it) to g.defaultBase
        } }.toMap().toMutableMap()

    fun initialSkills(card: CharacterCard): MutableMap<String, Int> {
        val m = (skillBase() + slotSkills()).toMutableMap()
        m["母语"] = a(card, "edu")
        m["闪避"] = a(card, "dex") / 2
        return m
    }

    override fun difficulties() = listOf(
        Difficulty("regular", "常规", "掷点 ≤ 技能值"),
        Difficulty("hard", "困难", "掷点 ≤ 技能值/2（向下取整）"),
        Difficulty("extreme", "极限", "掷点 ≤ 技能值/5（向下取整）")
    )

    /** DB / Build 查表（STR+SIZ），非常规公式 */
    fun dbAndBuild(sum: Int): Pair<String, Int> = when {
        sum <= 64 -> "-2" to -2
        sum <= 84 -> "-1" to -1
        sum <= 124 -> "无" to 0
        sum <= 164 -> "+1D4" to 1
        sum <= 204 -> "+1D6" to 2
        sum <= 284 -> "+2D6" to 3
        sum <= 364 -> "+3D6" to 4
        sum <= 444 -> "+4D6" to 5
        else -> {
            val step = (sum - 445) / 80
            "+${5 + step}D6" to (6 + step)
        }
    }

    override fun derived(card: CharacterCard): List<DerivedValue> {
        val out = mutableListOf<DerivedValue>()
        val sum = a(card, "str") + a(card, "siz")
        val (db, build) = dbAndBuild(sum)
        out += DerivedValue("hp_max", "生命上限 HP", (a(card, "con") + a(card, "siz")) / 10, "(CON+SIZ)/10 向下取整")
        out += DerivedValue("mp_max", "魔法上限 MP", a(card, "pow") / 5, "POW/5 向下取整")
        out += DerivedValue("san_init", "理智初始 SAN", a(card, "pow"), "= POW")
        out += DerivedValue("san_max", "理智上限 SAN", 99 - (card.skills["克苏鲁神话"] ?: 0), "99 − 克苏鲁神话")
        out += DerivedValue("db", "伤害加值 DB / 体格 $build", build, "$db（STR+SIZ=$sum）")
        out += DerivedValue("build", "体格 Build", build, "由 STR+SIZ 查表")
        val mov = when {
            a(card, "dex") < a(card, "siz") && a(card, "str") < a(card, "siz") -> 7
            a(card, "dex") > a(card, "siz") && a(card, "str") > a(card, "siz") -> 9
            else -> 8
        }
        val agePenalty = when (card.meta.age) { in 40..49 -> 1; in 50..59 -> 2; in 60..69 -> 3; in 70..79 -> 4; in 80..99 -> 5; else -> 0 }
        out += DerivedValue("mov", "移动力 MOV", mov - agePenalty, "由 DEX/STR/SIZ 比较得出基础 $mov，年龄扣减 $agePenalty")
        out += DerivedValue("dodge_base", "闪避初始值", a(card, "dex") / 2, "DEX/2 向下取整")
        out += DerivedValue("own_language", "母语", a(card, "edu"), "= EDU")
        val occPoints = Occupations.points(card.meta.occupation, card.attributes)
        val occFormula = Occupations.preset(card.meta.occupation)?.formula ?: "EDU*4"
        out += DerivedValue("occupation_points", "职业技能点", occPoints, "$occFormula（职业：${card.meta.occupation.ifBlank { "未选择" }}）")
        out += DerivedValue("interest_points", "兴趣技能点", a(card, "int") * 2, "INT×2")
        keys.forEach { k ->
            val v = a(card, k)
            out += DerivedValue("${k}_half", "${attributeLabel(k)} 半值", v / 2, "$v/2 向下取整（困难阈值）")
            out += DerivedValue("${k}_fifth", "${attributeLabel(k)} 五分之一值", v / 5, "$v/5 向下取整（极限阈值）")
        }
        return out
    }

    override fun descriptors(card: CharacterCard): List<CheckDescriptor> {
        val out = mutableListOf<CheckDescriptor>()
        attributeKeys().forEach { k ->
            out += CheckDescriptor(id, k, attributeLabel(k), FieldType.ATTRIBUTE, a(card, k), "1d100", "属性检定：d100 ≤ 属性值")
        }
        card.skills.forEach { (k, v) ->
            // 未选专攻的空槽只用于选类型，不作为可判定技能
            if (SkillSpecs.slotOf(k) != null && card.skillConfig.meta(k).spec.isBlank()) return@forEach
            out += CheckDescriptor(id, k, k, FieldType.SKILL, v, "1d100", "技能检定：d100 ≤ 技能值")
        }
        card.weapons.forEach { w ->
            if (w.name.isNotBlank()) out += CheckDescriptor(id, "weapon:${w.name}", w.name, FieldType.WEAPON, w.successRate(), "1d100", "使用技能：${w.skill}")
        }
        return out
    }

    override fun buildDice(desc: CheckDescriptor, advantage: Int): String = when {
        advantage > 0 -> "1d100b${advantage.coerceAtMost(2)}"
        advantage < 0 -> "1d100p${(-advantage).coerceAtMost(2)}"
        else -> "1d100"
    }

    override fun evaluate(desc: CheckDescriptor, diff: Difficulty, dc: Int?, roll: RollResult): CheckOutcome {
        val v = roll.total
        val base = desc.baseValue
        val threshold = when (diff.key) {
            "hard" -> base / 2
            "extreme" -> base / 5
            else -> base
        }
        val fumbleFrom = if (base < 50) 96 else 100
        val grade = when {
            v == 1 -> "大成功"
            v >= fumbleFrom -> "大失败"
            v <= base / 5 -> "极限成功"
            v <= base / 2 -> "困难成功"
            v <= base -> "成功"
            else -> "失败"
        }
        val ok = v <= threshold
        return CheckOutcome(grade, ok, "d100=$v，${diff.label}阈值 $threshold，${desc.fieldLabel} $base → ${if (ok) "达成" else "未达成"}（$grade）")
    }

    override fun validate(card: CharacterCard): List<String> {
        val errs = mutableListOf<String>()
        attributeKeys().forEach { k ->
            val v = a(card, k)
            if (v !in 1..99) errs += "${attributeLabel(k)} 需在 1..99（当前 $v）"
        }
        card.skills.forEach { (k, v) -> if (v !in 0..99) errs += "技能「$k」需在 0..99" }
        val occ = derivedValue(card, "occupation_points")
        val interest = derivedValue(card, "interest_points")
        if (card.attributes["spent_occupation"]?.let { it > occ } == true) errs += "职业技能点超支"
        if (card.attributes["spent_interest"]?.let { it > interest } == true) errs += "兴趣技能点超支"
        return errs
    }
}

object Dnd5eRules : Ruleset() {
    override val id = RulesetId.DND5E
    override val displayName = "DND 5e 冒险者"

    private val keys = listOf("str", "dex", "con", "int", "wis", "cha")
    private val labels = mapOf(
        "str" to "力量 STR", "dex" to "敏捷 DEX", "con" to "体质 CON",
        "int" to "智力 INT", "wis" to "感知 WIS", "cha" to "魅力 CHA"
    )
    override fun attributeKeys() = keys
    override fun attributeLabel(key: String) = labels[key] ?: key
    override fun attributeDice(key: String) = "4d6kh3（或购点/标准阵列）"

    private val skillAbility = mapOf(
        "运动" to "str", "杂技" to "dex", "巧手" to "dex", "隐匿" to "dex",
        "奥秘" to "int", "历史" to "int", "调查" to "int", "自然" to "int", "宗教" to "int",
        "驯兽" to "wis", "洞悉" to "wis", "医药" to "wis", "察觉" to "wis", "求生" to "wis",
        "欺瞒" to "cha", "威吓" to "cha", "表演" to "cha", "游说" to "cha"
    )
    override fun skillBase(): Map<String, Int> = skillAbility.keys.associateWith { 0 }

    fun level(card: CharacterCard): Int = (card.attributes["level"] ?: 1).coerceIn(1, 20)
    fun proficiency(card: CharacterCard): Int = when (level(card)) {
        in 1..4 -> 2; in 5..8 -> 3; in 9..12 -> 4; in 13..16 -> 5; else -> 6
    }

    override fun derived(card: CharacterCard): List<DerivedValue> {
        val out = mutableListOf<DerivedValue>()
        keys.forEach { k -> out += DerivedValue("${k}_mod", "${attributeLabel(k)} 调整值", mod(a(card, k)), "(${a(card, k)}−10)/2 向下取整") }
        val p = proficiency(card)
        out += DerivedValue("prof", "熟练加值", p, "按等级 ${level(card)}：1-4 +2 / 5-8 +3 / 9-12 +4 / 13-16 +5 / 17-20 +6")
        out += DerivedValue("ac", "护甲等级 AC", 10 + mod(a(card, "dex")), "无甲 10+DEX 调整值（着甲请手动覆写）")
        out += DerivedValue("hp_max", "生命上限 HP", (card.attributes["hit_die_base"] ?: 10) + mod(a(card, "con")), "职业首级生命值 + CON 调整值")
        out += DerivedValue("initiative", "先攻", mod(a(card, "dex")), "= DEX 调整值")
        val perc = (card.skills["察觉"] ?: 0)
        out += DerivedValue("passive_perception", "被动察觉", 10 + mod(a(card, "wis")) + perc * p, "10 + 察觉技能加值")
        val spellKey = card.attributes["spell_key"]?.let { if (it in 0..5) keys[it] else "wis" } ?: "wis"
        val sm = mod(a(card, spellKey))
        out += DerivedValue("spell_dc", "法术豁免 DC", 8 + p + sm, "8 + 熟练加值 + 施法属性调整值")
        out += DerivedValue("spell_attack", "法术攻击加值", p + sm, "熟练加值 + 施法属性调整值")
        return out
    }

    override fun descriptors(card: CharacterCard): List<CheckDescriptor> {
        val out = mutableListOf<CheckDescriptor>()
        val p = proficiency(card)
        attributeKeys().forEach { k ->
            out += CheckDescriptor(id, k, attributeLabel(k), FieldType.ATTRIBUTE, mod(a(card, k)), "1d20", "d20 + 属性调整值")
        }
        skillBase().keys.forEach { s ->
            val profLevel = card.skills[s] ?: 0
            val value = mod(a(card, skillAbility[s] ?: "wis")) + p * profLevel
            out += CheckDescriptor(id, s, s, FieldType.SKILL, value, "1d20", "d20 + $value（${if (profLevel > 0) "熟练×$profLevel" else "未熟练"}）")
        }
        attributeKeys().forEach { k ->
            val prof = card.skills["豁免:$k"] ?: 0
            out += CheckDescriptor(id, "豁免:$k", "${attributeLabel(k)} 豁免", FieldType.SAVE, mod(a(card, k)) + p * prof, "1d20", "d20 + 豁免加值")
        }
        card.weapons.forEach { w ->
            if (w.name.isNotBlank()) out += CheckDescriptor(id, "weapon:${w.name}", w.name, FieldType.WEAPON, w.successRate(), "1d20", "攻击加值（伤害 ${w.damage}）")
        }
        return out
    }

    override fun buildDice(desc: CheckDescriptor, advantage: Int): String = when {
        advantage > 0 -> "2d20kh1"
        advantage < 0 -> "2d20kl1"
        else -> "1d20"
    }

    override fun finalTotal(desc: CheckDescriptor, roll: RollResult): Int = roll.total + desc.baseValue

    override fun evaluate(desc: CheckDescriptor, diff: Difficulty, dc: Int?, roll: RollResult): CheckOutcome {
        val total = finalTotal(desc, roll)
        val target = dc ?: 10
        val natural = roll.keptDice.firstOrNull { it.faces == 20 && it.tag.isEmpty() }?.value
        val grade = when {
            natural == 20 -> "自然 20"
            natural == 1 -> "自然 1"
            total >= target -> "成功"
            else -> "失败"
        }
        return CheckOutcome(grade, total >= target, "d20=${natural ?: "?"} + 加值 ${desc.baseValue} = $total，DC $target → $grade")
    }

    override fun validate(card: CharacterCard): List<String> {
        val errs = mutableListOf<String>()
        attributeKeys().forEach { k ->
            val v = a(card, k)
            if (v !in 1..30) errs += "${attributeLabel(k)} 需在 1..30（当前 $v）"
        }
        return errs
    }
}

/** 状态增减：只改 current 字段，绝不写 overrides；可撤销由 ViewModel 的流水实现 */
object StateEngine {
    fun apply(card: CharacterCard, field: String, delta: Int, rules: Ruleset): CharacterCard {
        val maxKey = when (field) {
            "hp" -> "hp_max"
            "mp" -> "mp_max"
            "san" -> "san_max"
            else -> null
        }
        val current = (card.current[field] ?: maxKey?.let { rules.derivedValue(card, it) } ?: 0)
        val next = current + delta
        val c = card.copy(current = card.current.toMutableMap())
        c.current[field] = next.coerceAtLeast(0)
        return c
    }

    fun stateFields(id: RulesetId): List<String> = when (id) {
        RulesetId.COC7 -> listOf("hp", "mp", "san", "luk")
        RulesetId.DND5E -> listOf("hp", "death_save_success", "death_save_fail", "temp_hp")
    }

    fun fieldLabel(field: String): String = when (field) {
        "hp" -> "生命 HP"; "mp" -> "魔法 MP"; "san" -> "理智 SAN"; "luk" -> "幸运 LUK"
        "death_save_success" -> "死亡豁免成功"; "death_save_fail" -> "死亡豁免失败"
        "temp_hp" -> "临时生命"; else -> field
    }
}
