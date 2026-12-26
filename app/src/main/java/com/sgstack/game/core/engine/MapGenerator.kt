package com.sgstack.game.core.engine

import com.sgstack.game.core.model.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * 确定性 48×48 三国战略沙盘生成器：
 * - 中央司隶：洛阳皇城 (24,24) 及护城环带
 * - 三大出生主城：曹魏·许昌 (24,6)、蜀汉·成都 (7,36)、东吴·建业 (40,36)
 * - 三大雄关要塞：虎牢关 (24,15)、剑阁 (16,30)、赤壁要塞 (32,30)
 * - 蜿蜒江河、木桥渡口、喀斯特山脉与秋色林木（松柏/金杏/红枫）
 */
object MapGenerator {
    const val MAP_WIDTH = 48
    const val MAP_HEIGHT = 48

    val LUOYANG_POS = GridPos(24, 24)
    val WEI_CAPITAL = GridPos(24, 6)
    val SHU_CAPITAL = GridPos(7, 36)
    val WU_CAPITAL = GridPos(40, 36)

    val HULAO_PASS = GridPos(24, 15)
    val JIANGE_PASS = GridPos(16, 30)
    val CHIBI_PASS = GridPos(32, 30)

    fun capitalOf(faction: Faction): GridPos = when (faction) {
        Faction.WEI -> WEI_CAPITAL
        Faction.SHU -> SHU_CAPITAL
        Faction.WU -> WU_CAPITAL
        Faction.NEUTRAL -> LUOYANG_POS
    }

    fun generate(seed: Long = 208L): List<MapTile> {
        val rng = Random(seed)
        val tiles = ArrayList<MapTile>(MAP_WIDTH * MAP_HEIGHT)

        for (y in 0 until MAP_HEIGHT) {
            for (x in 0 until MAP_WIDTH) {
                val pos = GridPos(x, y)
                val tile = buildTileAt(pos, rng)
                tiles.add(tile)
            }
        }
        return tiles
    }

    private fun buildTileAt(pos: GridPos, rng: Random): MapTile {
        val x = pos.x
        val y = pos.y

        // 1. 核心名城与雄关
        if (pos == LUOYANG_POS) {
            return MapTile(
                x = x, y = y, type = TileType.LUOYANG, level = 10, owner = Faction.NEUTRAL,
                name = "洛阳皇城", garrisonTroops = 18000, maxGarrisonTroops = 18000,
                garrisonTroopType = TroopType.SHIELD, durability = 600, maxDurability = 600
            )
        }
        if (pos == WEI_CAPITAL) return buildCapital(pos, Faction.WEI, "许昌主城", TroopType.CAVALRY)
        if (pos == SHU_CAPITAL) return buildCapital(pos, Faction.SHU, "成都主城", TroopType.SPEAR)
        if (pos == WU_CAPITAL) return buildCapital(pos, Faction.WU, "建业主城", TroopType.ARCHER)

        if (pos == HULAO_PASS) return buildPass(pos, "虎牢关", 6, TroopType.CAVALRY)
        if (pos == JIANGE_PASS) return buildPass(pos, "剑阁雄关", 6, TroopType.SPEAR)
        if (pos == CHIBI_PASS) return buildPass(pos, "赤壁要塞", 6, TroopType.ARCHER)

        // 2. 出生主城周边 3×3 初始领地与平坦驿道
        for (faction in Faction.playableFactions) {
            val cap = capitalOf(faction)
            val dx = abs(x - cap.x)
            val dy = abs(y - cap.y)
            if (dx <= 1 && dy <= 1) {
                val starterType = when {
                    x == cap.x && y == cap.y + 1 -> TileType.ROAD
                    (x + y) % 4 == 0 -> TileType.FARM
                    (x + y) % 4 == 1 -> TileType.FOREST
                    (x + y) % 4 == 2 -> TileType.QUARRY
                    else -> TileType.IRON_MINE
                }
                return MapTile(
                    x = x, y = y, type = starterType, level = 1, owner = faction,
                    garrisonTroops = 0, maxGarrisonTroops = 0,
                    treeVariant = (x * 7 + y * 13) % 3
                )
            }
        }

        // 3. 蜿蜒长江（横贯南部）与黄河/洛水（北侧弧线），并在战略渡口修建木桥
        val yangtzeY = 30 + (sin(x * 0.22) * 2.1).toInt()
        val yellowY = 15 + (sin((x - 8) * 0.20) * 1.8).toInt()
        val isYangtze = abs(y - yangtzeY) == 0 && x in 4..43
        val isYellow = abs(y - yellowY) == 0 && x in 4..43

        val isBridgeSpot = (isYangtze && (x == 11 || x == 24 || x == 37)) ||
            (isYellow && (x == 13 || x == 35))

        if (isBridgeSpot) {
            return MapTile(
                x = x, y = y, type = TileType.BRIDGE, level = 1, owner = Faction.NEUTRAL,
                name = "江津木桥", garrisonTroops = 500, maxGarrisonTroops = 500,
                garrisonTroopType = TroopType.SPEAR
            )
        }
        if (isYangtze || isYellow) {
            // 确保三大关隘不被河流覆盖（上面已优先返回）
            return MapTile(x = x, y = y, type = TileType.WATER, level = 1, owner = Faction.NEUTRAL)
        }

        // 4. 通往洛阳的三条主要驿道官路
        val isRoad = (x == 24 && y in 8..22) ||
            (abs((x - 7) - (36 - y)) <= 0 && x in 8..23 && y in 25..35) ||
            (abs((40 - x) - (36 - y)) <= 0 && x in 25..39 && y in 25..35)
        if (isRoad) {
            return MapTile(
                x = x, y = y, type = TileType.ROAD, level = 1, owner = Faction.NEUTRAL,
                garrisonTroops = 350, maxGarrisonTroops = 350, garrisonTroopType = TroopType.CAVALRY
            )
        }

        // 5. 地图边缘与天然山脉屏障（保留充足通行路径）
        val onOuterBorder = x == 0 || y == 0 || x == MAP_WIDTH - 1 || y == MAP_HEIGHT - 1
        val distToLuoyang = hypot((x - 24).toDouble(), (y - 24).toDouble())
        val distToCap = Faction.playableFactions.minOf {
            val c = capitalOf(it)
            hypot((x - c.x).toDouble(), (y - c.y).toDouble())
        }
        val mountainNoise = sin(x * 0.43 + y * 0.27) * sin(x * 0.19 - y * 0.51)
        if (onOuterBorder || (distToCap > 4.5 && distToLuoyang > 4.5 && mountainNoise > 0.68)) {
            return MapTile(x = x, y = y, type = TileType.MOUNTAIN, level = 1, owner = Faction.NEUTRAL)
        }

        // 6. 资源地与丘陵平地分布（离主城越近等级越低，越靠近司隶洛阳等级越高 Lv.1~5）
        val level = when {
            distToCap <= 4.5 -> 1
            distToCap <= 7.8 -> 2
            distToLuoyang <= 5.5 -> 5
            distToLuoyang <= 9.5 -> 4
            else -> if (rng.nextFloat() < 0.55f) 3 else 2
        }

        val roll = rng.nextFloat()
        val type = when {
            roll < 0.22f -> TileType.FARM
            roll < 0.44f -> TileType.FOREST
            roll < 0.60f -> TileType.QUARRY
            roll < 0.76f -> TileType.IRON_MINE
            else -> TileType.PLAIN
        }

        val garrison = if (type == TileType.PLAIN) {
            level * 300
        } else {
            when (level) {
                1 -> 650
                2 -> 1400
                3 -> 2800
                4 -> 4800
                else -> 7600
            }
        }
        val garrisonType = TroopType.entries[(x * 5 + y * 3) % TroopType.entries.size]

        return MapTile(
            x = x,
            y = y,
            type = type,
            level = level,
            owner = Faction.NEUTRAL,
            garrisonTroops = garrison,
            maxGarrisonTroops = garrison,
            garrisonTroopType = garrisonType,
            durability = 100,
            maxDurability = 100,
            treeVariant = (x * 11 + y * 17) % 3
        )
    }

    private fun buildCapital(pos: GridPos, faction: Faction, name: String, troopType: TroopType): MapTile =
        MapTile(
            x = pos.x, y = pos.y, type = TileType.CITY, level = 5, owner = faction,
            name = name, garrisonTroops = 6000, maxGarrisonTroops = 6000,
            garrisonTroopType = troopType, durability = 300, maxDurability = 300
        )

    private fun buildPass(pos: GridPos, name: String, level: Int, troopType: TroopType): MapTile =
        MapTile(
            x = pos.x, y = pos.y, type = TileType.PASS, level = level, owner = Faction.NEUTRAL,
            name = name, garrisonTroops = 9500, maxGarrisonTroops = 9500,
            garrisonTroopType = troopType, durability = 350, maxDurability = 350
        )
}
