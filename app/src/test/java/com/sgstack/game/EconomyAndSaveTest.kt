package com.sgstack.game

import com.sgstack.game.core.engine.*
import com.sgstack.game.core.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class EconomyAndSaveTest {

    @Test
    fun offlineAccrualCapsAtTwelveHours() {
        val base = Resources(food = 1000, wood = 1000, iron = 1000, stone = 1000, copper = 1000)
        val rate = ResourceRate(foodPerHour = 1000, woodPerHour = 500, ironPerHour = 500, stonePerHour = 500, copperPerHour = 200)

        val oneHour = EconomyManager.accrueResources(base, rate, 3600.0)
        assertEquals(2000L, oneHour.food)
        assertEquals(1500L, oneHour.wood)

        val twentyFourHours = EconomyManager.accrueResources(base, rate, 24 * 3600.0)
        assertEquals("离线收益最高补算 12 小时", 13000L, twentyFourHours.food)
    }

    @Test
    fun worldSaveAndLoadRoundTripPreservesState() {
        var now = 1_000_000L
        val world = GameWorld(clockMillis = { now }, random = Random(123L))
        world.startNewGame(Faction.WU, seed = 208L)

        // 升级君王殿并征兵、招募一次名将
        assertNull(world.upgradeBuilding(BuildingType.PALACE))
        assertNull(world.conscriptReserve(500))
        val (recruited, _) = world.recruitWithCopper()
        assertNotNull(recruited)

        val snapBefore = world.exportSnapshot()
        val encoded = SaveRepository.encode(snapBefore)
        val decoded = SaveRepository.decode(encoded)
        assertNotNull("JSON 存档反序列化不应为空", decoded)
        assertEquals(Faction.WU, decoded!!.playerFaction)
        assertEquals(2, decoded.city.levelOf(BuildingType.PALACE))
        assertEquals(snapBefore.generals.size, decoded.generals.size)

        // 模拟离线 30 分钟后读档，验证离线资源自动增长
        now += 30 * 60 * 1000L
        val restored = GameWorld(clockMillis = { now }, random = Random(123L))
        restored.loadSnapshot(decoded)
        assertTrue(restored.uiState.value.started)
        assertTrue(
            "离线 30 分钟读档后粮草应自动补算增长",
            restored.uiState.value.resources.food > snapBefore.resources.food
        )
    }

    @Test
    fun marchingAndTickCompletesPlayerCapture() {
        val world = GameWorld(clockMillis = { 5000L }, random = Random(11L))
        world.startNewGame(Faction.SHU, seed = 208L)
        val cap = MapGenerator.SHU_CAPITAL
        // 找到紧邻主城 3×3 领地的第一块可攻打中立低级地
        val target = (cap.x + 2..cap.x + 3).flatMap { x ->
            (cap.y - 1..cap.y + 1).map { y -> GridPos(x, y) }
        }.first { p ->
            val t = world.tileAt(p)
            t.owner != Faction.SHU && t.type.capturable && world.isConnectedToPlayer(p)
        }

        val squadId = world.uiState.value.squads.first().id
        val err = world.dispatchSquad(squadId, target, MarchActionType.ATTACK)
        assertNull("出征相邻低级地应成功: $err", err)
        assertTrue("派兵后应产生可见行军订单", world.uiState.value.marches.isNotEmpty())

        // 步进仿真直到部队抵达交战
        repeat(80) { world.tick(0.2) }
        assertTrue("抵达交战后应生成中文战报", world.uiState.value.reports.isNotEmpty())
    }
}
