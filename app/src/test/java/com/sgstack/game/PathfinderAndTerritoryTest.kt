package com.sgstack.game

import com.sgstack.game.core.engine.MapGenerator
import com.sgstack.game.core.engine.Pathfinder
import com.sgstack.game.core.model.Faction
import com.sgstack.game.core.model.GridPos
import com.sgstack.game.core.model.MapTile
import com.sgstack.game.core.model.TileType
import org.junit.Assert.*
import org.junit.Test

class PathfinderAndTerritoryTest {

    @Test
    fun pathfinderRoutesAroundWaterAndMountains() {
        val w = 7
        val h = 7
        val grid = MutableList(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            MapTile(x, y, TileType.PLAIN)
        }
        // 在 x=3 修建一道江河，只在 y=5 留一座木桥
        for (y in 0 until h) {
            grid[y * w + 3] = MapTile(3, y, if (y == 5) TileType.BRIDGE else TileType.WATER)
        }
        val path = Pathfinder.findPath(
            start = GridPos(1, 1),
            goal = GridPos(5, 1),
            faction = Faction.WU,
            width = w,
            height = h,
            tileAt = { p -> grid[p.y * w + p.x] }
        )
        assertNotNull("应能经木桥找到可行军路径", path)
        assertTrue("路径必须经过木桥 (3,5)", GridPos(3, 5) in path!!)
        assertTrue("路径绝不能踏入水域", path.none { grid[it.y * w + it.x].type == TileType.WATER })
    }

    @Test
    fun connectedTerritoryRuleRequiresAdjacentOwnedTile() {
        val tiles = MapGenerator.generate(208L)
        val tileAt: (GridPos) -> MapTile = { p -> tiles[p.y * MapGenerator.MAP_WIDTH + p.x] }
        val wuCap = MapGenerator.WU_CAPITAL

        // 主城周边 3×3 归东吴，外扩 1 格应满足连地
        val adjacentTarget = GridPos(wuCap.x + 2, wuCap.y)
        assertTrue(
            "紧邻己方边界地块应满足连地条件",
            Pathfinder.isConnectedForAttack(adjacentTarget, Faction.WU, MapGenerator.MAP_WIDTH, MapGenerator.MAP_HEIGHT, tileAt)
        )

        // 远在司隶洛阳尚未铺路连地，应返回 false
        assertFalse(
            "未连地的洛阳不可直接越境攻打",
            Pathfinder.isConnectedForAttack(MapGenerator.LUOYANG_POS, Faction.WU, MapGenerator.MAP_WIDTH, MapGenerator.MAP_HEIGHT, tileAt)
        )
    }

    @Test
    fun enemyPassBlocksTransitUntilCaptured() {
        val w = 5
        val h = 3
        val grid = MutableList(w * h) { idx ->
            MapTile(idx % w, idx / w, TileType.MOUNTAIN)
        }
        // 仅中行 y=1 通行，(2,1) 为中立雄关
        for (x in 0 until w) {
            grid[1 * w + x] = MapTile(x, 1, if (x == 2) TileType.PASS else TileType.ROAD, owner = Faction.NEUTRAL)
        }
        val tileAt: (GridPos) -> MapTile = { p -> grid[p.y * w + p.x] }

        // 无法越过未攻破的雄关直达 (4,1)
        val blocked = Pathfinder.findPath(GridPos(0, 1), GridPos(4, 1), Faction.SHU, w, h, tileAt)
        assertNull("未攻破雄关应阻挡越关行军", blocked)

        // 但可直接出征攻打雄关本体 (2,1)
        val attackPass = Pathfinder.findPath(GridPos(0, 1), GridPos(2, 1), Faction.SHU, w, h, tileAt)
        assertNotNull("应允许直接行军至雄关攻城", attackPass)

        // 攻占雄关后可顺利通行至 (4,1)
        grid[1 * w + 2] = grid[1 * w + 2].copy(owner = Faction.SHU)
        val open = Pathfinder.findPath(GridPos(0, 1), GridPos(4, 1), Faction.SHU, w, h, tileAt)
        assertNotNull("攻克雄关后路线应贯通", open)
    }
}
