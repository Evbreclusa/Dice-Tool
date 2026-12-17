package com.yuanbao.trpgtoolbox.core

data class FieldHint(
    val title: String,
    val short: String,
    val detail: String,
    val formula: String = ""
)

/** 文案随 APK 打包、离线可用；与代码分离，按 ruleset → field_key 索引 */
object Hints {
    private fun h(title: String, short: String, detail: String, formula: String = "") =
        FieldHint(title, short, detail, formula)

    private val coc = mapOf(
        "str" to h("力量 STR", "举重、近战伤害、体格", "影响伤害加值 DB、体格 Build 与 MOV；掷点 3d6×5。半值/五分之一值用于困难与极限判定。", "3d6×5"),
        "dex" to h("敏捷 DEX", "先手、闪避、移动", "决定闪避初始值（DEX/2）与 MOV；越高越灵活。", "3d6×5"),
        "siz" to h("体型 SIZ", "体格与生命", "与 CON 决定 HP 上限，与 STR 决定 DB/Build。", "(2d6+6)×5"),
        "app" to h("外貌 APP", "观感与第一印象", "影响取悦、话术等社交场景的观感描述，年龄增长会扣减。", "3d6×5"),
        "con" to h("体质 CON", "耐力与生命", "与 SIZ 决定 HP 上限，影响重伤与昏迷阈值。", "3d6×5"),
        "int" to h("智力 INT", "兴趣技能点与灵感", "兴趣技能点 = INT×2；也用于灵感检定。", "(2d6+6)×5"),
        "pow" to h("意志 POW", "理智、魔法、SAN 起点", "MP 上限 = POW/5，SAN 初始值 = POW，影响魔法抗性。", "3d6×5"),
        "edu" to h("教育 EDU", "职业技能点、母语", "职业技能点常见 EDU×4，母语 = EDU；年龄可做 EDU 增强检定。", "(2d6+6)×5"),
        "luk" to h("幸运 LUK", "可消耗的重掷资源", "幸运检定用；损失后不可被 SAN/伤害影响。15–19 岁掷两次取高。", "3d6×5"),
        "hp_max" to h("生命上限 HP", "能承受的伤害", "重伤、昏迷与死亡由当前 HP 与上限比较得出。当前值在 KP 页与时间线里变动，不改上限。", "(CON+SIZ)/10 向下取整"),
        "mp_max" to h("魔法上限 MP", "施法消耗", "施放魔法消耗 MP，随时间恢复。", "POW/5 向下取整"),
        "san_init" to h("理智初始 SAN", "开局理智", "等于 POW；接触神话与恐怖事件会扣当前 SAN。", "= POW"),
        "san_max" to h("理智上限 SAN", "理智天花板", "随克苏鲁神话技能上升而下降，永久疯狂阈值由此收窄。", "99 − 克苏鲁神话"),
        "db" to h("伤害加值 DB", "近战额外伤害骰", "由 STR+SIZ 查表得出，不是公式；非人生物可手动覆写。", "STR+SIZ 查表"),
        "build" to h("体格 Build", "体型标度", "用于格斗、擒抱与体型比较，与 DB 同表。", "STR+SIZ 查表"),
        "mov" to h("移动力 MOV", "每轮移动距离", "由 DEX/STR 与 SIZ 的大小关系得出 7/8/9，再扣年龄；每点约 5 码/米。", "DEX·STR·SIZ 比较 + 年龄扣减"),
        "occupation_points" to h("职业技能点", "职业相关技能预算", "最常见 EDU×4，部分职业用 EDU×2+DEX×2 等；只能投职业清单内技能与信用评级。", "EDU×4"),
        "interest_points" to h("兴趣技能点", "自由加点预算", "INT×2，可投除克苏鲁神话外任意技能；闪避与母语不占点。", "INT×2"),
        "侦查" to h("侦查 Spot Hidden", "主动搜查找线索", "调查核心技能，初始 25；困难用半值、极限用五分之一值。", "初始 25"),
        "图书馆使用" to h("图书馆使用 Library Use", "查资料找线索", "调查核心技能，初始 20，常与线索检索绑定。", "初始 20"),
        "闪避" to h("闪避 Dodge", "躲避攻击", "初始 DEX/2，可加点；不占技能点预算。", "DEX/2 向下取整"),
        "信用评级" to h("信用评级 Credit Rating", "财富与社会地位", "只能用职业点投入且须落在职业区间内；CR×2 为现金、CR×10 为资产。", "职业区间内加点"),
        "克苏鲁神话" to h("克苏鲁神话 Cthulhu Mythos", "神话知识", "建卡不可加点；每提升都会降低 SAN 上限（99 − 神话）。", "99 − 神话 = SAN 上限")
    )

    private val dnd = mapOf(
        "str" to h("力量 STR", "近战、负重、运动", "调整值 = (属性−10)/2 向下取整；影响力量豁免、运动与近战攻击加值。", "(STR−10)/2 向下取整"),
        "dex" to h("敏捷 DEX", "先攻、AC、隐匿", "影响先攻、无甲 AC、杂技/巧手/隐匿与远程攻击加值。", "(DEX−10)/2 向下取整"),
        "con" to h("体质 CON", "生命与豁免", "加到每级生命值，影响体质豁免与专注。", "(CON−10)/2 向下取整"),
        "int" to h("智力 INT", "知识与法术", "影响奥秘/历史/调查/自然/宗教，以及部分施法职业的法术 DC。", "(INT−10)/2 向下取整"),
        "wis" to h("感知 WIS", "察觉与意志", "影响察觉、被动察觉、洞悉、医药、求生与感知豁免。", "(WIS−10)/2 向下取整"),
        "cha" to h("魅力 CHA", "交涉与施法", "影响欺瞒/威吓/表演/游说，以及术士/吟游诗人等施法属性。", "(CHA−10)/2 向下取整"),
        "prof" to h("熟练加值", "随等级成长的通用加值", "按等级档位 +2…+6；加到熟练的技能、豁免、攻击与法术 DC。", "1-4 +2 / 5-8 +3 / 9-12 +4 / 13-16 +5 / 17-20 +6"),
        "ac" to h("护甲等级 AC", "被命中的难度", "无甲 10+DEX；着甲按护甲类型公式，中甲 DEX 上限 +2，重甲不计 DEX。特殊计算请手动覆写。", "10 + DEX 调整值"),
        "hp_max" to h("生命上限 HP", "能承受的伤害", "首级 = 职业首级生命值 + CON 调整值；后续升级按生命骰均值+CON。当前 HP 不改上限。", "职业首级值 + CON 调整值"),
        "initiative" to h("先攻", "战斗顺序", "= DEX 调整值；KP 页按先攻掷点排序轮转。", "= DEX 调整值"),
        "passive_perception" to h("被动察觉", "不掷骰的察觉值", "10 + 察觉技能加值（含熟练/专家）。", "10 + 察觉加值"),
        "spell_dc" to h("法术豁免 DC", "敌人抵抗你法术的难度", "8 + 熟练加值 + 施法属性调整值；施法属性由职业决定。", "8 + 熟练 + 施法调整值"),
        "spell_attack" to h("法术攻击加值", "法术攻击命中", "熟练加值 + 施法属性调整值。", "熟练 + 施法调整值")
    )

    fun keys(ruleset: RulesetId): List<String> = when (ruleset) {
        RulesetId.COC7 -> coc.keys.toList()
        RulesetId.DND5E -> dnd.keys.toList()
    }

    /** 低频字段走分类级兜底，不逐条写文案 */
    fun get(ruleset: RulesetId, key: String): FieldHint {
        val exact = when (ruleset) {
            RulesetId.COC7 -> coc[key]
            RulesetId.DND5E -> dnd[key]
        }
        if (exact != null) return exact
        return when (ruleset) {
            RulesetId.COC7 -> h(
                key, "d100 技能/属性检定",
                "该条目按 d100 ≤ 数值判定；困难用半值、极限用五分之一值。具体效果参见《守密人规则书》或咨询 KP。",
                "d100 ≤ 数值"
            )
            RulesetId.DND5E -> h(
                key, "d20 + 加值检定",
                "该条目按 d20 + 加值对 DC 判定；熟练时额外加熟练加值。具体效果参见 5e SRD 或咨询 DM。",
                "d20 + 加值 ≥ DC"
            )
        }
    }
}
