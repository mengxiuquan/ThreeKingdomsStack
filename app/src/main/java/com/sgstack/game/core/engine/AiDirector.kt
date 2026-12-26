package com.sgstack.game.core.engine

import com.sgstack.game.core.model.*
import kotlin.math.atan2
import kotlin.random.Random

/**
 * 魏/蜀/吴自治 AI 导演：
 * 定期评估非玩家阵营的领地边界，优先向高等级资源地、雄关与中央洛阳皇城发起可见的行军扩张。
 */
object AiDirector {

    fun pickExpansionMarch(
        faction: Faction,
        tiles: List<MapTile>,
        width: Int,
        height: Int,
        activeMarches: List<MarchOrder>,
        nextMarchId: () -> String,
        random: Random = Random.Default
    ): MarchOrder? {
        // 每个 AI 阵营最多同时派出 2 支行军军团，避免地图杂乱
        if (activeMarches.count { it.faction == faction } >= 2) return null

        val tileAt: (GridPos) -> MapTile = { p -> tiles[p.y * width + p.x] }
        val ownedTiles = tiles.filter { it.owner == faction }
        if (ownedTiles.isEmpty()) return null

        val targeted = activeMarches.map { it.targetPos }.toSet()
        val frontier = HashSet<MapTile>()
        for (owned in ownedTiles) {
            for (n in owned.pos.neighbors4(width, height)) {
                val t = tileAt(n)
                if (t.owner != faction && t.type.capturable && t.pos !in targeted) {
                    frontier.add(t)
                }
            }
        }
        if (frontier.isEmpty()) return null

        // 综合评分：越靠近洛阳越优先、资源地/雄关权重更高
        val candidates = frontier.sortedByDescending { t ->
            val distLuoyang = t.pos.manhattanTo(MapGenerator.LUOYANG_POS)
            val typeWeight = when (t.type) {
                TileType.LUOYANG -> 90
                TileType.PASS -> 55
                TileType.BRIDGE, TileType.ROAD -> 34
                TileType.IRON_MINE, TileType.FARM, TileType.FOREST, TileType.QUARRY -> 20 + t.level * 5
                else -> 10
            }
            typeWeight - distLuoyang * 1.4f + random.nextFloat() * 12f
        }

        val capital = MapGenerator.capitalOf(faction)
        val launchTile = ownedTiles.minBy { it.pos.manhattanTo(candidates.first().pos) }
        val chosenTarget = candidates.firstOrNull { target ->
            Pathfinder.findPath(launchTile.pos, target.pos, faction, width, height, tileAt) != null
        } ?: return null

        val startPos = if (launchTile.pos.manhattanTo(chosenTarget.pos) <= 4) {
            // 从离目标较近的己方城池/领地发兵，让玩家能在大地图上看到真实行军
            ownedTiles.maxByOrNull { it.pos.manhattanTo(chosenTarget.pos).coerceAtMost(5) }?.pos ?: capital
        } else {
            launchTile.pos
        }

        val path = Pathfinder.findPath(startPos, chosenTarget.pos, faction, width, height, tileAt) ?: return null
        if (path.size < 2) return null

        val dx = (path[1].x - path[0].x).toFloat()
        val dy = (path[1].y - path[0].y).toFloat()
        val troopType = when (faction) {
            Faction.WEI -> TroopType.CAVALRY
            Faction.SHU -> TroopType.SPEAR
            Faction.WU -> TroopType.ARCHER
            Faction.NEUTRAL -> TroopType.SHIELD
        }
        val armyTroops = (2400 + ownedTiles.size * 180).coerceAtMost(14000)

        return MarchOrder(
            id = nextMarchId(),
            squadId = "ai_${faction.name.lowercase()}_${random.nextInt(1000)}",
            squadName = "${faction.displayName}${troopType.displayName}先锋",
            faction = faction,
            troopType = troopType,
            actionType = MarchActionType.ATTACK,
            path = path,
            currentSegment = 0,
            segmentProgress = 0f,
            speedTilesPerSec = 1.25f,
            worldX = path[0].x.toFloat(),
            worldY = path[0].y.toFloat(),
            facingRad = atan2(dy, dx),
            targetLabel = chosenTarget.displayTitle,
            totalTroops = armyTroops
        )
    }
}
