package com.sgstack.game

import com.sgstack.game.core.engine.CombatResolver
import com.sgstack.game.core.engine.CombatSide
import com.sgstack.game.core.engine.CombatUnit
import com.sgstack.game.core.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CombatResolverTest {

    @Test
    fun troopCounterGivesClearAdvantage() {
        val pos = GridPos(20, 20)
        // 骑兵 vs 盾兵（克制）vs 骑兵 vs 枪兵（被克制）
        fun runWithDefenderTroop(defTroop: TroopType): BattleReport {
            val atk = CombatSide(
                faction = Faction.WEI,
                name = "魏·铁骑",
                troopType = TroopType.CAVALRY,
                morale = 100,
                units = listOf(CombatUnit(GeneralCatalog.get("zhangliao"), 10, 3000, 3000))
            )
            val def = CombatSide(
                faction = Faction.SHU,
                name = "蜀·守军",
                troopType = defTroop,
                morale = 100,
                units = listOf(CombatUnit(GeneralCatalog.get("xuchu"), 10, 3000, 3000))
            )
            return CombatResolver.resolve("r1", 1000L, "虎牢关", pos, atk, def, Random(42L)).report
        }

        val favored = runWithDefenderTroop(TroopType.SHIELD)
        val countered = runWithDefenderTroop(TroopType.SPEAR)

        assertTrue("克制时剩兵应高于被克制", favored.attackerEndTroops > countered.attackerEndTroops)
        assertTrue("克制战报应包含中文克制说明", favored.counterNote.contains("克制"))
        assertTrue("战报回合应在 1..8 内", favored.turnsFought in 1..8)
        assertTrue("战报应包含中文日志", favored.logs.size >= 3)
    }

    @Test
    fun lowMoraleReducesCombatPerformance() {
        fun runWithMorale(morale: Int): Int {
            val atk = CombatSide(
                faction = Faction.WU,
                name = "吴·大都督",
                troopType = TroopType.ARCHER,
                morale = morale,
                units = listOf(CombatUnit(GeneralCatalog.get("zhouyu"), 10, 3200, 3200))
            )
            val def = CombatSide(
                faction = Faction.NEUTRAL,
                name = "汉室守军",
                troopType = TroopType.ARCHER,
                morale = 100,
                units = listOf(CombatUnit(GeneralCatalog.get("xiahoudun"), 10, 3200, 3200))
            )
            return CombatResolver.resolve("r2", 1000L, "赤壁", GridPos(32, 30), atk, def, Random(99L)).report.attackerEndTroops
        }

        assertTrue("满士气表现应显著优于低士气", runWithMorale(100) > runWithMorale(40))
    }

    @Test
    fun overwhelmingArmyWinsAndProducesRewards() {
        val atk = CombatSide(
            faction = Faction.SHU,
            name = "桃园枪阵",
            troopType = TroopType.SPEAR,
            morale = 100,
            units = listOf(
                CombatUnit(GeneralCatalog.get("liubei"), 15, 2500, 2500),
                CombatUnit(GeneralCatalog.get("guanyu"), 15, 2500, 2500),
                CombatUnit(GeneralCatalog.get("zhangfei"), 15, 2500, 2500)
            )
        )
        val def = CombatSide(
            faction = Faction.NEUTRAL,
            name = "山贼守军",
            troopType = TroopType.CAVALRY,
            morale = 100,
            units = listOf(CombatUnit(GeneralCatalog.get("xuchu"), 5, 1200, 1200))
        )
        val outcome = CombatResolver.resolve("r3", 2000L, "农田·2级", GridPos(8, 36), atk, def, Random(7L))
        assertTrue(outcome.report.attackerWon)
        assertTrue(outcome.report.copperReward > 0)
        assertTrue(outcome.report.expReward > 0)
    }
}
