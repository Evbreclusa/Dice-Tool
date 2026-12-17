package com.yuanbao.trpgtoolbox.core

/**
 * 字段小提示：只回答「这个框是干什么的」以及「按 COC7 / DND5e 规则它影响什么」。
 * 每个可填框都有对应条目，文案随 APK 打包、离线可用。
 */
data class FieldHint(val title: String, val body: String)

object Hints {
    private fun h(title: String, body: String) = FieldHint(title, body)

    /** 两个规则集通用：基础信息、表格列、物品、背景故事 */
    private val common: Map<String, FieldHint> = mapOf(
        "name" to h("姓名", "调查员或冒险者的名字，写在这里方便桌上辨认这张卡；不影响任何数值。"),
        "player" to h("玩家", "使用这张卡的人，仅作记录；不影响检定。"),
        "occupation" to h("职业", "角色的身份背景。COC7 决定职业技能清单与信用评级区间，DND5e 决定职业特性与生命骰。"),
        "age" to h("年龄", "角色岁数。COC7 里 40 岁后每年段扣减 MOV，并影响 EDU 增强检定；DND5e 一般不影响数值。"),
        "gender" to h("性别", "角色设定信息，仅用于描述，不参与计算。"),
        "residence" to h("现居地", "角色当前居住的地方，属于背景描述，不参与计算。"),
        "birthplace" to h("出生地", "角色出生的地方，属于背景描述，不参与计算。"),
        "era" to h("年代", "跑团所处的时代。COC7 影响可用装备、技能与技能成功率上限的桌上判断。"),

        "dice" to h("属性骰式", "掷这个式子得到属性初始值。COC7 多数属性 3d6×5，SIZ/INT/EDU 用 (2d6+6)×5；DND5e 常用 4d6 取高三颗。"),
        "half" to h("半值", "属性或数值的一半，向下取整。COC7 里用于困难难度的判定阈值。"),
        "fifth" to h("五分之一值", "属性或数值的五分之一，向下取整。COC7 里用于极限难度的判定阈值。"),

        "hp_current" to h("生命 现有值", "角色当前剩余 HP，受伤扣减、治疗恢复。COC7 里降到 0 昏迷、次轮未救治死亡；DND5e 里降到 0 进入死亡豁免。"),
        "hp_max" to h("生命 最大值", "HP 的上限。COC7 由 (CON+SIZ)/10 得出；DND5e 由职业生命骰与 CON 调整值决定。"),
        "mp_current" to h("魔法 现有值", "当前剩余 MP，施放魔法时消耗。COC7 专用于魔法与部分神话物品。"),
        "mp_max" to h("魔法 最大值", "MP 上限，COC7 由 POW/5 得出；DND5e 不使用 MP，改用法术位。"),
        "san_current" to h("理智 现有值", "当前 SAN，接触神话真相、目击恐怖或施法时下降。COC7 里降到 0 永久疯狂。"),
        "san_init" to h("理智 初始值", "开局 SAN，COC7 里等于 POW，用于对照当前 SAN 判断损失程度。"),
        "san_max" to h("理智 最大值", "SAN 天花板，COC7 里等于 99 减克苏鲁神话技能，神话知识越高上限越低。"),
        "luck" to h("幸运", "可用于重掷或幸运检定的消耗性数值。COC7 里每团结束可掷点恢复。"),

        "status_wounded" to h("重伤", "COC7 状态：单次伤害超过 HP 上限一半即重伤，需急救且无法进行部分行动。"),
        "status_unconscious" to h("昏迷", "COC7 状态：HP 归零时昏迷，当轮未获急救则死亡。"),
        "status_dead" to h("死亡", "标记角色已死亡。COC7 里 HP 归零后未救治或头部/躯干致命伤时成立。"),
        "status_temp_insane" to h("临时疯狂", "COC7 状态：单次 SAN 损失达 5 点触发，持续 1d10 轮，由 KP 决定症状。"),
        "status_indef_insane" to h("不定期疯狂", "COC7 状态：单次 SAN 损失达当前 SAN 五分之一，持续到剧情结束或经治疗。"),
        "status_perm_insane" to h("永久疯狂", "COC7 状态：SAN 归零，角色不再由玩家控制。"),

        "occupation_points" to h("职业点数", "只能投到本职业技能与信用评级上的加点预算。COC7 常见为 EDU×4，部分职业另有公式。"),
        "interest_points" to h("兴趣点数", "可自由投到任意技能（克苏鲁神话除外）的加点预算。COC7 为 INT×2。"),
        "skill_limit" to h("技能成功率上限", "单技能能堆到的最高成功率。COC7 常规为 99%，本职技能与 GM 裁定有关。"),
        "skill_base" to h("基础%", "技能自带的初始成功率，来自规则书技能表。COC7 里如侦查 25、闪避为 DEX/2。"),
        "skill_occupation" to h("职业%", "用职业点数加进去的部分，只能投本职技能。COC7 里职业点与兴趣点分开记账。"),
        "skill_interest" to h("兴趣%", "用兴趣点数加进去的部分，可投任意技能。COC7 里与职业点分开记账。"),
        "skill_growth" to h("成长%", "跑团中技能成功检定后成长或训练获得加点；记录用，不占建卡预算。"),
        "skill_success" to h("成功率%", "基础% + 职业% + 兴趣% + 成长%，检定时用 d100 小于等于它即成功。"),
        "skill_hard" to h("困难 50%", "成功率的一半，向下取整。COC7 困难难度的检定阈值。"),
        "skill_extreme" to h("噩梦 20%", "成功率的五分之一，向下取整。COC7 极限难度的检定阈值。"),

        "armor" to h("护甲", "手动填写的减伤值。COC7 里命中后从伤害中扣减，DND5e 里影响 AC；参与桌上的战斗裁决，不自动结算。"),
        "weapon_name" to h("武器名称", "给这件武器起名，用于在战斗表里快速选中。"),
        "weapon_skill" to h("使用技能", "这件武器对应的技能，如射击(手枪)、格斗(斗殴)。COC7 里命中判定用它的成功率。"),
        "weapon_success" to h("成功率", "使用技能的成功率数值，便于掷 d100 时直接对照，不重复计算。"),
        "weapon_damage" to h("伤害", "命中后掷出的伤害式，如 1D8 或 1D6+DB。COC7 里近战可加伤害加值 DB。"),
        "weapon_range" to h("射程", "武器的有效距离。COC7 里超出基础射程按困难/极限难度处理。"),
        "weapon_pierce" to h("贯穿", "标记武器能否贯穿护甲，桌上由 KP 判定护甲是否生效。"),
        "weapon_rate" to h("次数", "每轮可攻击的次数。COC7 里多次攻击会叠惩罚骰，DND5e 里由职业特性给出。"),
        "weapon_ammo" to h("装弹量", "弹匣容量，用于记录剩余弹药。COC7 里还用于判断故障值随弹数变化。"),
        "weapon_malfunction" to h("故障", "掷点大于等于该数值时武器卡壳。COC7 常见于枪械，桌上由 KP 判定。"),

        "credit_rating" to h("信用评级", "财富与社会地位。COC7 里只能用职业点投入且须落在职业区间，并决定现金与资产。"),
        "cash" to h("现金", "手头可立即动用的钱。COC7 常按信用评级×2 估算。"),
        "spending" to h("消费水平", "日常可负担的花销档位，COC7 里由信用评级推导。"),
        "assets" to h("资产", "房产、车辆等不动产。COC7 常按信用评级×10 估算。"),
        "gear" to h("物品与装备", "随身物品清单，纯记录，不参与数值计算。"),

        "bg_intro" to h("个人介绍", "角色的来历与自我介绍，供 KP 和队友了解人设，不参与计算。"),
        "bg_appearance" to h("形象描述", "外貌、衣着与给人的第一印象，供桌上描述使用。"),
        "bg_belief" to h("思想与信念", "角色信奉什么、为何愿意涉险，COC7 里常作为 SAN 相关剧情的抓手。"),
        "bg_important" to h("重要之人", "角色最在意的人，常被 KP 用于剧情钩子，不参与计算。"),
        "bg_place" to h("意义非凡之地", "对角色有特殊意义的地点，属于背景描述。"),
        "bg_treasure" to h("宝贵之物", "角色最珍视的物件，属于背景描述。"),
        "bg_trait" to h("特质", "一两个词概括角色性格或习惯，方便桌上快速代入。"),
        "bg_scars" to h("伤口与疤痕", "记录角色受过的伤与留下的痕迹，属于描述信息。"),
        "bg_phantoms" to h("恐惧症与精神症状", "COC7 里疯狂或重大 SAN 损失后由 KP 给出的症状记录。"),
        "bg_symptoms" to h("疯狂症状", "记录临时/不定期疯狂期间的表现，COC7 桌上由 KP 裁定。"),

        "occupation_check" to h("本职勾选", "标记这行技能是否属于本职业。COC7 里职业点数只能投到勾了本职的行，且本职行的成功率上限单独计算。"),
        "skill_category" to h("技能分类", "只决定这行技能显示在哪个分类标签下。改分类不影响点数、成功率、本职判定与检定结果。"),
        "skill_spec" to h("技能专攻", "给「科学/格斗/射击/外语/生存/驾驶/技艺」等选一个具体方向，如科学(化学)。COC7 里按专攻单独加点，不买总类，各专攻基础值不同。"),
        "skill_custom" to h("自定义技能", "自己写一行技能名与基础值。COC7 里由 KP 裁定，和预置技能一样能加点、投职业点、勾本职与检定。"),
        "limit_occupation" to h("本职上限", "勾了本职的技能成功率能堆到的最高值，超出直接截断、多出点数退回预算。"),
        "limit_other" to h("其它上限", "未勾本职的技能成功率能堆到的最高值，超出直接截断。"),
        "limit_all" to h("全部上限", "所有技能的全局天花板，与前两者取最小值。COC7 常规为 99。"),
        "check_preset" to h("检定预设", "技能卡开头的默认难度、奖惩骰档位与 DC。检定小页面由它带出，页内临时改动只作用本次。"),
        "avatar" to h("头像", "从相册选一张图作卡面肖像，压缩后存在本机私有目录，不联网、不上传；整库导出时随包带走。"),
        "combat_status" to h("战斗结束状态", "KP 手动给敌我双方勾的状态标记（重伤/昏迷/死亡/三种疯狂等），不选则无；COC7 与 DND5e 清单不同。"),
        "enemy_instance" to h("敌人实例", "由敌人模板生成本存档专属的一只敌人，独立编号与数值，改动只作用于实例、不影响模板。死亡只是标记，销毁由 KP 手动执行。"),
        "check_item" to h("判定项", "可从卡面点选进行投掷的属性或技能。COC7 里 d100 小于等于数值即成功，DND5e 里为 d20 加加值对 DC。"),
        "custom_tags" to h("自定义标签", "自己加的分类词，用于给这张卡打标记，不参与规则计算。")
    )

    private val coc: Map<String, FieldHint> = mapOf(
        "str" to h("力量 STR", "能举多重、近战能打出多少伤害。COC7 里和体型一起决定伤害加值 DB 与体格，也用于力量属性检定。"),
        "dex" to h("敏捷 DEX", "身手灵活度与出手先后。COC7 里决定闪避初始值与 MOV，也用于敏捷属性检定。"),
        "siz" to h("体型 SIZ", "块头与体格。COC7 里和体质决定 HP、和力量决定 DB，也用于体型属性检定。"),
        "app" to h("外貌 APP", "好看或顺眼的程度。COC7 里影响社交场面的第一印象，年龄增长会扣减。"),
        "con" to h("体质 CON", "耐力与抗打击能力。COC7 里和体型决定 HP，也关系到重伤与昏迷判定。"),
        "int" to h("智力 INT", "反应与理解力。COC7 里兴趣点数为 INT×2，也用于灵感检定。"),
        "pow" to h("意志 POW", "精神强度与魔法天赋。COC7 里决定 MP、SAN 初始值，也用于意志检定与对抗魔法。"),
        "edu" to h("教育 EDU", "受过的正规教育。COC7 里决定职业技能点、母语，并可用于知识类检定。"),
        "luk" to h("幸运 LUK", "可消耗的重掷资源。COC7 里用于幸运检定，属性骰为 3d6×5，15–19 岁可掷两次取高。"),
        "db" to h("伤害加值 DB", "近战命中的额外伤害骰。COC7 里由 STR+SIZ 查表得出，同时给出体格 Build。"),
        "build" to h("体格 Build", "体型标度。COC7 里由 STR+SIZ 查表得出，用于格斗、擒抱与体型比较。"),
        "mov" to h("移动力 MOV", "每轮可移动的距离。COC7 里由 DEX/STR 与 SIZ 的大小关系给出 7/8/9，再扣年龄。"),
        "dodge_base" to h("闪避初始值", "躲开攻击的基础成功率。COC7 里等于 DEX/2，可再加点。"),
        "own_language" to h("母语", "角色说得最熟的语言技能。COC7 里等于 EDU，不占技能点预算。"),
        "san_max" to h("理智上限 SAN", "SAN 能回到多高。COC7 里为 99 减克苏鲁神话技能值，神话知识越高上限越低。"),
        "hp" to h("生命 现有值", "角色当前剩余 HP，受伤扣减、治疗恢复。COC7 里降到 0 昏迷，次轮未救治死亡。"),
        "mp" to h("魔法 现有值", "当前剩余 MP，施放魔法时消耗。COC7 里由 POW/5 决定上限，随休息恢复。"),
        "san" to h("理智 现有值", "当前 SAN，接触神话真相、目击恐怖时下降。COC7 里单次损失达 5 点触发临时疯狂，归零则永久疯狂。"),
        "death_save_success" to h("死亡豁免成功", "DND5e 死亡豁免计数项，COC7 不使用。"),
        "death_save_fail" to h("死亡豁免失败", "DND5e 死亡豁免计数项，COC7 不使用。"),
        "temp_hp" to h("临时生命", "DND5e 的额外缓冲生命，COC7 不使用。")
    )

    private val dnd: Map<String, FieldHint> = mapOf(
        "str" to h("力量 STR", "肌肉力量与负重。DND5e 里影响近战攻击与伤害、运动技能、力量豁免和负重上限。"),
        "dex" to h("敏捷 DEX", "反应与灵巧。DND5e 里影响先攻、无甲 AC、远程攻击，以及杂技、巧手、隐匿。"),
        "con" to h("体质 CON", "耐力与生命韧性。DND5e 里加到每级 HP、影响体质豁免与专注检定。"),
        "int" to h("智力 INT", "学识与推理。DND5e 里影响奥秘、历史、调查、自然、宗教，也是法师的施法属性。"),
        "wis" to h("感知 WIS", "观察力与意志。DND5e 里影响察觉、被动察觉、洞悉、医药、求生，以及感知豁免。"),
        "cha" to h("魅力 CHA", "人格力量与交涉。DND5e 里影响欺瞒、威吓、表演、游说，也是术士等的施法属性。"),
        "level" to h("等级", "角色成长阶段。DND5e 里决定熟练加值、生命骰数量与职业特性解锁。"),
        "prof" to h("熟练加值", "随等级成长的通用加值。DND5e 里加到熟练技能、豁免、武器攻击与法术 DC。"),
        "ac" to h("护甲等级 AC", "被命中的难度。DND5e 里无甲为 10+DEX 调整值，着甲按护甲类型计算。"),
        "initiative" to h("先攻", "决定战斗顺序。DND5e 里等于 DEX 调整值，战斗开始掷 d20 加它排序。"),
        "hp_max" to h("生命上限 HP", "能承受多少伤害。DND5e 里首级为职业生命骰最大值加 CON 调整值，升级再加骰。"),
        "hit_die_base" to h("职业首级生命值", "一级时的基础 HP。DND5e 里按职业生命骰取最大值，再加 CON 调整值。"),
        "hp" to h("生命 现有值", "当前剩余 HP，受伤先扣临时生命再扣它。DND5e 里降到 0 进入死亡豁免，不再直接昏迷判定。"),
        "passive_perception" to h("被动察觉", "不掷骰的察觉底线。DND5e 里为 10 加察觉技能加值，用于发现埋伏与暗门。"),
        "spell_dc" to h("法术豁免 DC", "敌人抵抗你法术的难度。DND5e 里为 8 加熟练加值加施法属性调整值。"),
        "spell_attack" to h("法术攻击加值", "法术攻击骰的加值。DND5e 里为熟练加值加施法属性调整值。"),
        "skill_prof" to h("熟练勾选", "标记这个技能是否受训。DND5e 里熟练时把熟练加值加进技能检定，专家则加倍。"),
        "skill_bonus" to h("技能加值", "掷 d20 时加到结果上的数。DND5e 里为属性调整值，熟练时再加熟练加值。"),
        "save" to h("豁免", "对抗法术、毒素与陷阱的防御检定。DND5e 里为 d20 加属性调整值，熟练时再加熟练加值。"),
        "advantage" to h("优势 / 劣势", "掷两颗 d20 取高或取低。DND5e 里由环境、状态或 DM 裁定给予，不叠加。"),
        "attribute_mod" to h("属性调整值", "属性换算成的加减值。DND5e 里为 (属性−10)/2 向下取整，几乎所有检定都用它。"),
        "status_poisoned" to h("中毒", "DND5e 状态：攻击与属性检定具有劣势。"),
        "status_prone" to h("倒地", "DND5e 状态：移动需消耗速度起身，自身攻击劣势，近战攻击它占优。"),
        "status_concentration" to h("专注", "DND5e 状态：维持某些法术，受伤后需过体质豁免否则法术中断。"),
        "death_save_success" to h("死亡豁免成功", "DND5e 里 HP 归零后每轮掷 d20，累计 3 次成功则稳定下来。"),
        "death_save_fail" to h("死亡豁免失败", "DND5e 里 HP 归零后累计 3 次失败即死亡，自然 1 记两次失败。"),
        "temp_hp" to h("临时生命", "DND5e 里先于 HP 被扣的缓冲值，不叠加、不能靠治疗恢复。")
    )

    fun get(ruleset: RulesetId, key: String): FieldHint {
        val exact = when (ruleset) {
            RulesetId.COC7 -> coc[key] ?: common[key]
            RulesetId.DND5E -> dnd[key] ?: common[key]
        }
        return exact ?: h(key, "填写或查看这一项，供人物卡记录与检定使用。")
    }
}
