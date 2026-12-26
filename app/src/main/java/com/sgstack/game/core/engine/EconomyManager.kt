package com.sgstack.game.core.engine

import com.sgstack.game.core.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 经济产出、离线补算、主城建筑升级、征兵、屯田与名将招募结算器。
 */
object EconomyManager {

    fun calculateHourlyRate(tiles: List<MapTile>, city: CityState, faction: Faction): ResourceRate {
        var food = 600 + (city.levelOf(BuildingType.FARM) - 1) * 450
        var wood = 600 + (city.levelOf(BuildingType.LUMBER_MILL) - 1) * 450
        var iron = 450 + (city.levelOf(BuildingType.FOUNDRY) - 1) * 450
        var stone = 600 + (city.levelOf(BuildingType.QUARRY_YARD) - 1) * 450
        var copper = 800 + (city.levelOf(BuildingType.PALACE) - 1) * 350

        for (tile in tiles) {
            if (tile.owner == faction) {
                val y = tile.hourlyYield()
                food += y.foodPerHour
                wood += y.woodPerHour
                iron += y.ironPerHour
                stone += y.stonePerHour
                copper += y.copperPerHour
            }
        }
        return ResourceRate(food, wood, iron, stone, copper)
    }

    /**
     * 按秒（或离线时间差，最高补算 12 小时）结算资源增长。
     */
    fun accrueResources(current: Resources, rate: ResourceRate, elapsedSeconds: Double): Resources {
        val cappedSeconds = elapsedSeconds.coerceIn(0.0, 12.0 * 3600.0)
        val hours = cappedSeconds / 3600.0
        return current.copy(
            food = current.food + (rate.foodPerHour * hours).roundToInt(),
            wood = current.wood + (rate.woodPerHour * hours).roundToInt(),
            iron = current.iron + (rate.ironPerHour * hours).roundToInt(),
            stone = current.stone + (rate.stonePerHour * hours).roundToInt(),
            copper = current.copper + (rate.copperPerHour * hours).roundToInt()
        )
    }

    fun calculatePower(tiles: List<MapTile>, city: CityState, generals: Map<String, GeneralInstance>, faction: Faction): Int {
        val tilePower = tiles.filter { it.owner == faction }.sumOf { it.powerScore() }
        val cityPower = city.buildings.values.sum() * 120
        val troopPower = generals.values.sumOf { it.troops / 5 + it.level * 40 }
        return tilePower + cityPower + troopPower
    }

    fun conscriptCost(amount: Int, city: CityState): Resources {
        val discount = (1.0f - (city.levelOf(BuildingType.CONSCRIPTION) - 1) * 0.04f).coerceAtLeast(0.60f)
        val unitFood = (1.6f * discount)
        val unitWood = (0.7f * discount)
        val unitIron = (0.8f * discount)
        return Resources(
            food = (amount * unitFood).roundToInt().toLong(),
            wood = (amount * unitWood).roundToInt().toLong(),
            iron = (amount * unitIron).roundToInt().toLong(),
            stone = 0L,
            copper = (amount * 0.35f).roundToInt().toLong(),
            orders = 0
        )
    }

    fun tuntianReward(tile: MapTile): Resources {
        val base = tile.level * 1400L + 600L
        return when (tile.type) {
            TileType.FARM -> Resources(food = base, wood = 0, iron = 0, stone = 0, copper = 250, orders = 0)
            TileType.FOREST -> Resources(food = 0, wood = base, iron = 0, stone = 0, copper = 250, orders = 0)
            TileType.IRON_MINE -> Resources(food = 0, wood = 0, iron = base, stone = 0, copper = 250, orders = 0)
            TileType.QUARRY -> Resources(food = 0, wood = 0, iron = 0, stone = base, copper = 250, orders = 0)
            else -> Resources(food = base / 2, wood = base / 2, iron = 0, stone = 0, copper = 300, orders = 0)
        }
    }

    /**
     * 铜币名将招募：优先从未拥有的三国名将池中按权重抽取，保证单机体验爽快且无氪金壁垒。
     */
    fun recruitGeneral(ownedIds: Set<String>, random: Random = Random.Default): GeneralTemplate {
        val unowned = GeneralCatalog.all.filter { it.id !in ownedIds }
        return if (unowned.isNotEmpty() && random.nextFloat() < 0.78f) {
            unowned[random.nextInt(unowned.size)]
        } else {
            GeneralCatalog.all[random.nextInt(GeneralCatalog.all.size)]
        }
    }
}
