package com.sgstack.game.core.model

import kotlinx.serialization.Serializable

@Serializable
data class GridPos(val x: Int, val y: Int) {
    fun manhattanTo(other: GridPos): Int =
        kotlin.math.abs(x - other.x) + kotlin.math.abs(y - other.y)

    fun neighbors4(width: Int, height: Int): List<GridPos> {
        val list = ArrayList<GridPos>(4)
        if (x > 0) list.add(GridPos(x - 1, y))
        if (x + 1 < width) list.add(GridPos(x + 1, y))
        if (y > 0) list.add(GridPos(x, y - 1))
        if (y + 1 < height) list.add(GridPos(x, y + 1))
        return list
    }
}

@Serializable
enum class TileType(
    val displayName: String,
    val terrainDesc: String,
    val passable: Boolean,
    val capturable: Boolean
) {
    PLAIN("丘陵平地", "开阔丘陵", true, true),
    FARM("金穗农田", "肥沃河谷", true, true),
    FOREST("秋色林场", "松枫林地", true, true),
    QUARRY("苍岩石矿", "石崖丘陵", true, true),
    IRON_MINE("玄铁矿山", "玄铁矿脉", true, true),
    ROAD("驿道官路", "平坦驿道", true, true),
    BRIDGE("木桥渡口", "江河津渡", true, true),
    WATER("碧波江河", "宽阔水道", false, false),
    MOUNTAIN("险峻山岳", "绝壁天险", false, false),
    PASS("雄关要塞", "险峻关隘", true, true),
    CITY("郡城主城", "坚固城池", true, true),
    LUOYANG("洛阳皇城", "司隶帝都", true, true)
}

@Serializable
enum class FieldStructure(val displayName: String, val defenseBonus: Float) {
    NONE("无", 0f),
    CAMP("行军营帐", 0.10f),
    WATCHTOWER("箭塔哨楼", 0.25f)
}

@Serializable
data class Resources(
    val food: Long = 8000L,
    val wood: Long = 8000L,
    val iron: Long = 6000L,
    val stone: Long = 8000L,
    val copper: Long = 18000L,
    val orders: Int = 18,
    val maxOrders: Int = 20
) {
    operator fun plus(other: Resources): Resources = copy(
        food = food + other.food,
        wood = wood + other.wood,
        iron = iron + other.iron,
        stone = stone + other.stone,
        copper = copper + other.copper
    )

    fun canAfford(cost: Resources): Boolean =
        food >= cost.food && wood >= cost.wood && iron >= cost.iron &&
            stone >= cost.stone && copper >= cost.copper && orders >= cost.orders

    fun minus(cost: Resources): Resources = copy(
        food = (food - cost.food).coerceAtLeast(0),
        wood = (wood - cost.wood).coerceAtLeast(0),
        iron = (iron - cost.iron).coerceAtLeast(0),
        stone = (stone - cost.stone).coerceAtLeast(0),
        copper = (copper - cost.copper).coerceAtLeast(0),
        orders = (orders - cost.orders).coerceAtLeast(0)
    )
}

@Serializable
data class ResourceRate(
    val foodPerHour: Int = 0,
    val woodPerHour: Int = 0,
    val ironPerHour: Int = 0,
    val stonePerHour: Int = 0,
    val copperPerHour: Int = 0
)

@Serializable
data class MapTile(
    val x: Int,
    val y: Int,
    val type: TileType,
    val level: Int = 1,
    val owner: Faction = Faction.NEUTRAL,
    val name: String = "",
    val garrisonTroops: Int = 0,
    val maxGarrisonTroops: Int = 0,
    val garrisonTroopType: TroopType = TroopType.SPEAR,
    val durability: Int = 100,
    val maxDurability: Int = 100,
    val structure: FieldStructure = FieldStructure.NONE,
    val treeVariant: Int = 0 // 0=松柏 1=金杏 2=红枫，呈现《文明6》秋日林木色彩层次
) {
    val pos: GridPos get() = GridPos(x, y)

    val displayTitle: String
        get() = when {
            name.isNotBlank() -> "$name · ${level}级"
            type == TileType.PLAIN || type == TileType.ROAD || type == TileType.BRIDGE -> type.displayName
            type == TileType.WATER || type == TileType.MOUNTAIN -> type.displayName
            else -> "${type.displayName} · ${level}级"
        }

    fun hourlyYield(): ResourceRate {
        val base = when (level) {
            1 -> 220
            2 -> 420
            3 -> 720
            4 -> 1150
            5 -> 1750
            else -> 2400
        }
        return when (type) {
            TileType.FARM -> ResourceRate(foodPerHour = base)
            TileType.FOREST -> ResourceRate(woodPerHour = base)
            TileType.IRON_MINE -> ResourceRate(ironPerHour = base)
            TileType.QUARRY -> ResourceRate(stonePerHour = base)
            TileType.CITY -> ResourceRate(
                foodPerHour = 900,
                woodPerHour = 900,
                ironPerHour = 750,
                stonePerHour = 900,
                copperPerHour = 1200
            )
            TileType.LUOYANG -> ResourceRate(
                foodPerHour = 3000,
                woodPerHour = 3000,
                ironPerHour = 3000,
                stonePerHour = 3000,
                copperPerHour = 5000
            )
            TileType.PASS -> ResourceRate(copperPerHour = 600)
            else -> ResourceRate(foodPerHour = 80)
        }
    }

    fun powerScore(): Int = when (type) {
        TileType.LUOYANG -> 2000
        TileType.CITY -> 800
        TileType.PASS -> 400
        TileType.FARM, TileType.FOREST, TileType.IRON_MINE, TileType.QUARRY -> level * 60
        else -> 20
    }
}
