package com.sgstack.game.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class TroopType(val displayName: String, val shortName: String) {
    CAVALRY("骑兵", "骑"),
    SHIELD("盾兵", "盾"),
    ARCHER("弓兵", "弓"),
    SPEAR("枪兵", "枪");

    /**
     * 经典三战兵种克制循环：骑 → 盾 → 弓 → 枪 → 骑
     * 返回 +1 表示克制目标，-1 表示被目标克制，0 表示平克。
     */
    fun counterRelationAgainst(other: TroopType): Int = when (this) {
        CAVALRY -> when (other) {
            SHIELD -> 1
            SPEAR -> -1
            else -> 0
        }
        SHIELD -> when (other) {
            ARCHER -> 1
            CAVALRY -> -1
            else -> 0
        }
        ARCHER -> when (other) {
            SPEAR -> 1
            SHIELD -> -1
            else -> 0
        }
        SPEAR -> when (other) {
            CAVALRY -> 1
            ARCHER -> -1
            else -> 0
        }
    }

    fun countersName(): String = when (this) {
        CAVALRY -> "盾兵"
        SHIELD -> "弓兵"
        ARCHER -> "枪兵"
        SPEAR -> "骑兵"
    }

    fun counteredByName(): String = when (this) {
        CAVALRY -> "枪兵"
        SHIELD -> "骑兵"
        ARCHER -> "盾兵"
        SPEAR -> "弓兵"
    }
}

@Serializable
enum class Aptitude(val label: String, val multiplier: Float) {
    S("S", 1.20f),
    A("A", 1.00f),
    B("B", 0.85f),
    C("C", 0.70f)
}

@Serializable
enum class TacticTriggerType(val displayName: String) {
    ACTIVE("主动"),
    COMMAND("指挥"),
    PASSIVE("被动")
}

@Serializable
enum class TacticEffectType {
    SINGLE_PHYSICAL,
    AOE_PHYSICAL,
    AOE_STRATEGY,
    HEAL_ALLIES,
    STUN_AOE,
    BURN_AOE,
    SHIELD_BUFF,
    DISARM_CONTROL
}

@Serializable
data class Tactic(
    val id: String,
    val name: String,
    val triggerType: TacticTriggerType,
    val triggerRate: Float, // 0f..1f
    val effectType: TacticEffectType,
    val powerRatio: Float, // 伤害/治疗系数
    val description: String
)

@Serializable
data class GeneralTemplate(
    val id: String,
    val name: String,
    val title: String,
    val faction: Faction,
    val rarity: Int, // 4 or 5 stars
    val cost: Int, // 统御值 5..7
    val force: Int, // 武力
    val intel: Int, // 智力
    val command: Int, // 统率
    val speed: Int, // 速度
    val cavalryApt: Aptitude,
    val shieldApt: Aptitude,
    val archerApt: Aptitude,
    val spearApt: Aptitude,
    val tactic: Tactic,
    val portraitAsset: String? = null
) {
    fun aptitudeFor(troopType: TroopType): Aptitude = when (troopType) {
        TroopType.CAVALRY -> cavalryApt
        TroopType.SHIELD -> shieldApt
        TroopType.ARCHER -> archerApt
        TroopType.SPEAR -> spearApt
    }

    fun bestTroopType(): TroopType = TroopType.entries.maxBy { aptitudeFor(it).multiplier }
}

@Serializable
data class GeneralInstance(
    val templateId: String,
    val level: Int = 1,
    val exp: Int = 0,
    val troops: Int = 1200,
    val maxTroops: Int = 1200,
    val wounded: Int = 0,
    val stamina: Int = 120
) {
    fun expToNextLevel(): Int = 400 + level * level * 90
}

@Serializable
enum class SquadStatus(val displayName: String) {
    IDLE("待命"),
    MARCHING("行军中"),
    RETURNING("回城中"),
    GARRISONED("驻守中")
}

@Serializable
data class Squad(
    val id: String,
    val name: String,
    val faction: Faction,
    val generalIds: List<String>, // 第一个为主将，后两个为副将
    val troopType: TroopType,
    val pos: GridPos,
    val morale: Int = 100,
    val status: SquadStatus = SquadStatus.IDLE
)

/**
 * 18 位经典三国名将完整图鉴（魏/蜀/吴各 6 位）
 */
object GeneralCatalog {
    val all: List<GeneralTemplate> = listOf(
        // ==================== 东吴 (6) ====================
        GeneralTemplate(
            id = "zhouyu", name = "周瑜", title = "大都督", faction = Faction.WU, rarity = 5, cost = 7,
            force = 74, intel = 98, command = 92, speed = 86,
            cavalryApt = Aptitude.B, shieldApt = Aptitude.A, archerApt = Aptitude.S, spearApt = Aptitude.A,
            tactic = Tactic("shenhuoji", "神火计", TacticTriggerType.ACTIVE, 0.55f, TacticEffectType.BURN_AOE, 1.45f, "发动火攻焚烧敌军全体，并附带持续灼烧"),
            portraitAsset = "portraits/zhouyu.jpg"
        ),
        GeneralTemplate(
            id = "sunquan", name = "孙权", title = "吴大帝", faction = Faction.WU, rarity = 5, cost = 7,
            force = 76, intel = 88, command = 94, speed = 82,
            cavalryApt = Aptitude.S, shieldApt = Aptitude.A, archerApt = Aptitude.S, spearApt = Aptitude.A,
            tactic = Tactic("zuoduan", "坐断东南", TacticTriggerType.COMMAND, 1.0f, TacticEffectType.SHIELD_BUFF, 0.22f, "稳定提升全军破阵与减伤护盾"),
            portraitAsset = "portraits/sunquan.jpg"
        ),
        GeneralTemplate(
            id = "luxun", name = "陆逊", title = "火烧连营", faction = Faction.WU, rarity = 5, cost = 7,
            force = 68, intel = 97, command = 89, speed = 83,
            cavalryApt = Aptitude.B, shieldApt = Aptitude.A, archerApt = Aptitude.S, spearApt = Aptitude.S,
            tactic = Tactic("huoshao", "火烧连营", TacticTriggerType.ACTIVE, 0.50f, TacticEffectType.BURN_AOE, 1.55f, "引爆连营烈焰，对敌全体造成巨额谋略伤害"),
            portraitAsset = "portraits/luxun.jpg"
        ),
        GeneralTemplate(
            id = "ganning", name = "甘宁", title = "锦帆游侠", faction = Faction.WU, rarity = 5, cost = 6,
            force = 95, intel = 65, command = 82, speed = 85,
            cavalryApt = Aptitude.A, shieldApt = Aptitude.B, archerApt = Aptitude.S, spearApt = Aptitude.A,
            tactic = Tactic("jinfan", "锦帆百翎", TacticTriggerType.ACTIVE, 0.45f, TacticEffectType.SINGLE_PHYSICAL, 2.25f, "大幅提升会心暴击，斩杀敌军要害"),
            portraitAsset = "portraits/ganning.jpg"
        ),
        GeneralTemplate(
            id = "taishici", name = "太史慈", title = "笃烈神射", faction = Faction.WU, rarity = 5, cost = 6,
            force = 94, intel = 72, command = 86, speed = 90,
            cavalryApt = Aptitude.S, shieldApt = Aptitude.B, archerApt = Aptitude.S, spearApt = Aptitude.A,
            tactic = Tactic("shenshe", "神射", TacticTriggerType.PASSIVE, 0.70f, TacticEffectType.SINGLE_PHYSICAL, 1.75f, "连击迅射并削弱敌将统率"),
            portraitAsset = "portraits/taishici.jpg"
        ),
        GeneralTemplate(
            id = "lvmeng", name = "吕蒙", title = "白衣渡江", faction = Faction.WU, rarity = 5, cost = 6,
            force = 86, intel = 90, command = 91, speed = 79,
            cavalryApt = Aptitude.A, shieldApt = Aptitude.A, archerApt = Aptitude.S, spearApt = Aptitude.S,
            tactic = Tactic("baiyi", "白衣渡江", TacticTriggerType.COMMAND, 1.0f, TacticEffectType.DISARM_CONTROL, 1.15f, "前两回合为我军施加护盾并伺机缴械敌将"),
            portraitAsset = "portraits/lvmeng.jpg"
        ),

        // ==================== 蜀汉 (6) ====================
        GeneralTemplate(
            id = "liubei", name = "刘备", title = "昭烈帝", faction = Faction.SHU, rarity = 5, cost = 7,
            force = 78, intel = 88, command = 93, speed = 76,
            cavalryApt = Aptitude.A, shieldApt = Aptitude.S, archerApt = Aptitude.B, spearApt = Aptitude.S,
            tactic = Tactic("rende", "仁德载世", TacticTriggerType.COMMAND, 1.0f, TacticEffectType.HEAL_ALLIES, 0.95f, "每回合稳定治疗我军兵力并提振军心"),
            portraitAsset = "portraits/liubei.jpg"
        ),
        GeneralTemplate(
            id = "guanyu", name = "关羽", title = "武圣", faction = Faction.SHU, rarity = 5, cost = 7,
            force = 98, intel = 80, command = 95, speed = 88,
            cavalryApt = Aptitude.S, shieldApt = Aptitude.A, archerApt = Aptitude.C, spearApt = Aptitude.S,
            tactic = Tactic("weizhen", "威震华夏", TacticTriggerType.ACTIVE, 0.42f, TacticEffectType.STUN_AOE, 1.60f, "横扫敌军全体，大概率施加【震慑】"),
            portraitAsset = "portraits/guanyu.jpg"
        ),
        GeneralTemplate(
            id = "zhangfei", name = "张飞", title = "万人敌", faction = Faction.SHU, rarity = 5, cost = 6,
            force = 99, intel = 45, command = 88, speed = 84,
            cavalryApt = Aptitude.A, shieldApt = Aptitude.S, archerApt = Aptitude.C, spearApt = Aptitude.S,
            tactic = Tactic("yanren", "燕人咆哮", TacticTriggerType.PASSIVE, 0.55f, TacticEffectType.AOE_PHYSICAL, 1.50f, "震天怒吼破防敌阵，造成高额全体兵刃伤害"),
            portraitAsset = "portraits/zhangfei.jpg"
        ),
        GeneralTemplate(
            id = "zhaoyun", name = "赵云", title = "常胜将军", faction = Faction.SHU, rarity = 5, cost = 6,
            force = 97, intel = 78, command = 94, speed = 93,
            cavalryApt = Aptitude.S, shieldApt = Aptitude.A, archerApt = Aptitude.B, spearApt = Aptitude.S,
            tactic = Tactic("yishen", "一身是胆", TacticTriggerType.PASSIVE, 1.0f, TacticEffectType.SHIELD_BUFF, 0.25f, "洞察免疫控制，全面强化四维与突击"),
            portraitAsset = "portraits/zhaoyun.jpg"
        ),
        GeneralTemplate(
            id = "zhugeliang", name = "诸葛亮", title = "卧龙军师", faction = Faction.SHU, rarity = 5, cost = 7,
            force = 48, intel = 100, command = 96, speed = 78,
            cavalryApt = Aptitude.B, shieldApt = Aptitude.A, archerApt = Aptitude.S, spearApt = Aptitude.S,
            tactic = Tactic("shenji", "神机妙算", TacticTriggerType.COMMAND, 0.52f, TacticEffectType.AOE_STRATEGY, 1.65f, "算计敌军主动战法并予以猛烈谋略反击"),
            portraitAsset = "portraits/zhugeliang.jpg"
        ),
        GeneralTemplate(
            id = "huangzhong", name = "黄忠", title = "老当益壮", faction = Faction.SHU, rarity = 5, cost = 6,
            force = 94, intel = 62, command = 84, speed = 74,
            cavalryApt = Aptitude.A, shieldApt = Aptitude.S, archerApt = Aptitude.S, spearApt = Aptitude.A,
            tactic = Tactic("baibu", "百步穿杨", TacticTriggerType.ACTIVE, 0.45f, TacticEffectType.AOE_PHYSICAL, 1.75f, "凝神拉弓，对敌全体倾泻高暴击箭雨"),
            portraitAsset = "portraits/huangzhong.jpg"
        ),

        // ==================== 曹魏 (6) ====================
        GeneralTemplate(
            id = "caocao", name = "曹操", title = "魏武帝", faction = Faction.WEI, rarity = 5, cost = 7,
            force = 76, intel = 92, command = 99, speed = 80,
            cavalryApt = Aptitude.S, shieldApt = Aptitude.S, archerApt = Aptitude.A, spearApt = Aptitude.A,
            tactic = Tactic("luanshi", "乱世奸雄", TacticTriggerType.COMMAND, 1.0f, TacticEffectType.SHIELD_BUFF, 0.26f, "全军增伤减伤，副将输出时为自身回复兵力"),
            portraitAsset = "portraits/caocao.jpg"
        ),
        GeneralTemplate(
            id = "zhangliao", name = "张辽", title = "威震逍遥津", faction = Faction.WEI, rarity = 5, cost = 7,
            force = 95, intel = 82, command = 92, speed = 94,
            cavalryApt = Aptitude.S, shieldApt = Aptitude.A, archerApt = Aptitude.B, spearApt = Aptitude.S,
            tactic = Tactic("xiandeng", "陷阵突袭", TacticTriggerType.ACTIVE, 0.55f, TacticEffectType.SINGLE_PHYSICAL, 2.30f, "锁定敌军主将直取中军，发动致命突击"),
            portraitAsset = "portraits/zhangliao.jpg"
        ),
        GeneralTemplate(
            id = "simayi", name = "司马懿", title = "冢虎", faction = Faction.WEI, rarity = 5, cost = 7,
            force = 64, intel = 98, command = 97, speed = 77,
            cavalryApt = Aptitude.A, shieldApt = Aptitude.S, archerApt = Aptitude.A, spearApt = Aptitude.S,
            tactic = Tactic("yinggui", "鹰视狼顾", TacticTriggerType.PASSIVE, 0.65f, TacticEffectType.AOE_STRATEGY, 1.65f, "中后期爆发谋略攻心并自我回复兵力"),
            portraitAsset = "portraits/simayi.jpg"
        ),
        GeneralTemplate(
            id = "xiahoudun", name = "夏侯惇", title = "刚烈独眼", faction = Faction.WEI, rarity = 5, cost = 6,
            force = 93, intel = 68, command = 90, speed = 80,
            cavalryApt = Aptitude.S, shieldApt = Aptitude.S, archerApt = Aptitude.B, spearApt = Aptitude.A,
            tactic = Tactic("ganglie", "刚烈不屈", TacticTriggerType.PASSIVE, 0.55f, TacticEffectType.AOE_PHYSICAL, 1.40f, "提升统率并在受击时猛烈反击敌阵"),
            portraitAsset = "portraits/xiahoudun.jpg"
        ),
        GeneralTemplate(
            id = "guojia", name = "郭嘉", title = "鬼才奉孝", faction = Faction.WEI, rarity = 5, cost = 6,
            force = 35, intel = 97, command = 82, speed = 84,
            cavalryApt = Aptitude.S, shieldApt = Aptitude.A, archerApt = Aptitude.A, spearApt = Aptitude.B,
            tactic = Tactic("shisheng", "十胜十败", TacticTriggerType.COMMAND, 1.0f, TacticEffectType.HEAL_ALLIES, 0.90f, "护佑主将免疫控制并减免大量伤害"),
            portraitAsset = "portraits/guojia.jpg"
        ),
        GeneralTemplate(
            id = "xuchu", name = "许褚", title = "虎痴", faction = Faction.WEI, rarity = 5, cost = 6,
            force = 98, intel = 42, command = 88, speed = 75,
            cavalryApt = Aptitude.A, shieldApt = Aptitude.S, archerApt = Aptitude.C, spearApt = Aptitude.S,
            tactic = Tactic("huchi", "虎痴", TacticTriggerType.ACTIVE, 0.50f, TacticEffectType.SINGLE_PHYSICAL, 2.20f, "锁定一名敌将猛攻，破敌后乘胜追击"),
            portraitAsset = "portraits/xuchu.jpg"
        )
    )

    private val byId: Map<String, GeneralTemplate> = all.associateBy { it.id }

    fun get(id: String): GeneralTemplate =
        byId[id] ?: error("未知武将 ID: $id")

    fun startersFor(faction: Faction): List<GeneralTemplate> = when (faction) {
        Faction.WU -> listOf(get("zhouyu"), get("sunquan"), get("taishici"))
        Faction.SHU -> listOf(get("liubei"), get("guanyu"), get("zhangfei"))
        Faction.WEI -> listOf(get("caocao"), get("zhangliao"), get("xiahoudun"))
        Faction.NEUTRAL -> listOf(get("zhouyu"), get("guanyu"), get("zhangliao"))
    }
}
