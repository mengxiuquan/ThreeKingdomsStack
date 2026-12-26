package com.sgstack.game.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MarchActionType(val displayName: String) {
    ATTACK("出征攻占"),
    MOVE("行军驻守"),
    RETURN("撤兵回城"),
    FARM_TUNTIAN("屯田采集")
}

@Serializable
data class MarchOrder(
    val id: String,
    val squadId: String,
    val squadName: String,
    val faction: Faction,
    val troopType: TroopType,
    val actionType: MarchActionType,
    val path: List<GridPos>,
    val currentSegment: Int = 0,
    val segmentProgress: Float = 0f, // 0..1 within segment
    val speedTilesPerSec: Float = 1.6f,
    val worldX: Float = 0f,
    val worldY: Float = 0f,
    val facingRad: Float = 0f,
    val targetLabel: String = "",
    val totalTroops: Int = 0
) {
    val targetPos: GridPos get() = path.last()

    fun remainingSeconds(): Int {
        if (path.size <= 1) return 0
        val remainingTiles = ((path.size - 1) - currentSegment - segmentProgress).coerceAtLeast(0f)
        return kotlin.math.ceil(remainingTiles / speedTilesPerSec).toInt()
    }
}

@Serializable
data class BattleLogEntry(
    val turn: Int, // 0 = 准备回合, 1..8 = 战斗回合
    val text: String,
    val isHighlight: Boolean = false
)

@Serializable
data class BattleReport(
    val id: String,
    val timestampMillis: Long,
    val locationName: String,
    val pos: GridPos,
    val attackerFaction: Faction,
    val attackerName: String,
    val attackerTroopType: TroopType,
    val attackerStartTroops: Int,
    val attackerEndTroops: Int,
    val attackerWoundedRecovered: Int,
    val defenderFaction: Faction,
    val defenderName: String,
    val defenderTroopType: TroopType,
    val defenderStartTroops: Int,
    val defenderEndTroops: Int,
    val attackerWon: Boolean,
    val capturedTile: Boolean,
    val turnsFought: Int,
    val counterNote: String,
    val copperReward: Int,
    val expReward: Int,
    val logs: List<BattleLogEntry>
)

@Serializable
enum class BuildingType(
    val displayName: String,
    val maxLevel: Int,
    val effectDesc: String
) {
    PALACE("君王殿", 10, "提升统御上限、领地上限并解锁高级内政"),
    FARM("主城农场", 10, "每级提升主城粮草产出 +450/时"),
    LUMBER_MILL("伐木工坊", 10, "每级提升主城木材产出 +450/时"),
    QUARRY_YARD("采石石场", 10, "每级提升主城石料产出 +450/时"),
    FOUNDRY("冶铁锻炉", 10, "每级提升主城铁矿产出 +450/时"),
    BARRACKS("精锐军营", 10, "每级提升每位武将带兵上限 +450"),
    CONSCRIPTION("征兵大营", 10, "每级降低征兵耗粮并加速预备兵补充"),
    COMMAND_HALL("点将台", 5, "每级解锁更多副将槽与编队战力加成")
}

@Serializable
data class CityState(
    val faction: Faction,
    val capitalPos: GridPos,
    val buildings: Map<BuildingType, Int> = mapOf(
        BuildingType.PALACE to 1,
        BuildingType.FARM to 1,
        BuildingType.LUMBER_MILL to 1,
        BuildingType.QUARRY_YARD to 1,
        BuildingType.FOUNDRY to 1,
        BuildingType.BARRACKS to 1,
        BuildingType.CONSCRIPTION to 1,
        BuildingType.COMMAND_HALL to 1
    ),
    val reserveTroops: Int = 3600
) {
    fun levelOf(type: BuildingType): Int = buildings[type] ?: 1

    fun maxTerritoryLimit(): Int = 12 + levelOf(BuildingType.PALACE) * 5

    fun maxTroopsPerGeneral(): Int = 1200 + (levelOf(BuildingType.BARRACKS) - 1) * 450

    fun maxCommandCost(): Int = 14 + levelOf(BuildingType.PALACE)

    fun upgradeCost(type: BuildingType): Resources {
        val lv = levelOf(type)
        val scale = (lv * lv * 350L) + lv * 500L
        return when (type) {
            BuildingType.PALACE -> Resources(
                food = scale, wood = scale * 2, iron = scale, stone = scale * 3, copper = lv * 600L, orders = 0
            )
            BuildingType.BARRACKS, BuildingType.CONSCRIPTION -> Resources(
                food = scale * 2, wood = scale, iron = scale * 2, stone = scale, copper = lv * 400L, orders = 0
            )
            else -> Resources(
                food = scale, wood = scale, iron = scale, stone = scale * 2, copper = lv * 300L, orders = 0
            )
        }
    }
}
