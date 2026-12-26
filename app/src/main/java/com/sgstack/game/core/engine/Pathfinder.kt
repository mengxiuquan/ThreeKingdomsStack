package com.sgstack.game.core.engine

import com.sgstack.game.core.model.Faction
import com.sgstack.game.core.model.GridPos
import com.sgstack.game.core.model.MapTile
import com.sgstack.game.core.model.TileType
import java.util.PriorityQueue

/**
 * A* 网格寻路与三战经典“连地扩张”规则校验器。
 */
object Pathfinder {

    /**
     * 连地判定：攻占目标地块时，该地块必须可占领，且其四向相邻至少有一块已归属己方阵营。
     * （或者目标本身已归属己方，例如驻守/屯田）
     */
    fun isConnectedForAttack(
        target: GridPos,
        faction: Faction,
        width: Int,
        height: Int,
        tileAt: (GridPos) -> MapTile
    ): Boolean {
        val targetTile = tileAt(target)
        if (!targetTile.type.capturable) return false
        if (targetTile.owner == faction) return true
        return target.neighbors4(width, height).any { neighborPos ->
            tileAt(neighborPos).owner == faction
        }
    }

    /**
     * A* 寻路：绕开水域与山岳；未占领的雄关仅在作为终点时可进入攻打，不可直接绕穿。
     */
    fun findPath(
        start: GridPos,
        goal: GridPos,
        faction: Faction,
        width: Int,
        height: Int,
        tileAt: (GridPos) -> MapTile
    ): List<GridPos>? {
        if (start == goal) return listOf(start)
        val goalTile = tileAt(goal)
        if (!goalTile.type.passable) return null

        data class Node(val pos: GridPos, val g: Int, val f: Int)

        val open = PriorityQueue<Node>(compareBy { it.f })
        val gScore = HashMap<GridPos, Int>(256)
        val cameFrom = HashMap<GridPos, GridPos>(256)
        val closed = HashSet<GridPos>(256)

        gScore[start] = 0
        open.add(Node(start, 0, start.manhattanTo(goal)))

        while (open.isNotEmpty()) {
            val current = open.poll() ?: break
            if (current.pos == goal) {
                val path = ArrayList<GridPos>()
                var step: GridPos? = goal
                while (step != null) {
                    path.add(step)
                    step = cameFrom[step]
                }
                path.reverse()
                return path
            }
            if (!closed.add(current.pos)) continue

            for (next in current.pos.neighbors4(width, height)) {
                if (next in closed) continue
                val nextTile = tileAt(next)
                if (!nextTile.type.passable) continue
                // 未归属己方的雄关作为中间格时阻挡通行，必须先攻克
                if (next != goal && nextTile.type == TileType.PASS && nextTile.owner != faction) {
                    continue
                }
                val stepCost = if (nextTile.type == TileType.ROAD || nextTile.type == TileType.BRIDGE) 1 else 2
                val tentativeG = current.g + stepCost
                val prevG = gScore[next]
                if (prevG == null || tentativeG < prevG) {
                    gScore[next] = tentativeG
                    cameFrom[next] = current.pos
                    open.add(Node(next, tentativeG, tentativeG + next.manhattanTo(goal)))
                }
            }
        }
        return null
    }
}
