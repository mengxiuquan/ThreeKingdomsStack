package com.sgstack.game.core.engine

import com.sgstack.game.core.model.*
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

data class CombatUnit(
    val template: GeneralTemplate,
    val level: Int,
    var troops: Int,
    val maxTroops: Int,
    var stunned: Boolean = false,
    var disarmed: Boolean = false,
    var burnTurns: Int = 0,
    var shieldRatio: Float = 0f
)

data class CombatSide(
    val faction: Faction,
    val name: String,
    val troopType: TroopType,
    val morale: Int,
    val units: List<CombatUnit>,
    val defenseTerrainBonus: Float = 0f
) {
    val commander: CombatUnit get() = units.first()
    fun totalTroops(): Int = units.sumOf { it.troops.coerceAtLeast(0) }
    fun hasSameFactionSynergy(): Boolean =
        units.size >= 2 && units.all { it.template.faction == faction }
}

data class CombatOutcome(
    val report: BattleReport,
    val attackerRemainingByGeneral: Map<String, Int>,
    val attackerWoundedByGeneral: Map<String, Int>,
    val defenderRemainingTotal: Int
)

/**
 * 确定性 8 回合三战自动战斗结算引擎：
 * - 准备回合（兵种克制、同阵营协力 +10%、指挥/被动战法生效）
 * - 1~8 回合按速度依次行动（控制状态 → 主动战法 → 普攻 → 灼烧结算）
 * - 任一方主将兵力归零即分胜负，计算轻伤恢复与战功奖励
 */
object CombatResolver {

    fun resolve(
        reportId: String,
        timestampMillis: Long,
        locationName: String,
        pos: GridPos,
        attacker: CombatSide,
        defender: CombatSide,
        random: Random = Random.Default
    ): CombatOutcome {
        val logs = ArrayList<BattleLogEntry>(24)
        val atkStart = attacker.totalTroops()
        val defStart = defender.totalTroops()

        val counterRel = attacker.troopType.counterRelationAgainst(defender.troopType)
        val atkCounterDmg = when (counterRel) {
            1 -> 1.15f
            -1 -> 0.85f
            else -> 1.0f
        }
        val defCounterDmg = when (counterRel) {
            1 -> 0.85f
            -1 -> 1.15f
            else -> 1.0f
        }
        val counterNote = when (counterRel) {
            1 -> "${attacker.troopType.displayName}克制${defender.troopType.displayName}（+15%增伤/-15%承伤）"
            -1 -> "${attacker.troopType.displayName}被${defender.troopType.displayName}克制（-15%伤害）"
            else -> "${attacker.troopType.displayName}对阵${defender.troopType.displayName}（兵种均势）"
        }

        // 士气修正：士气低于 100 时每少 1 点降低 0.5% 伤害（最低保留 50%）
        val atkMoraleMul = (1f - (100 - attacker.morale.coerceIn(0, 100)) * 0.005f).coerceAtLeast(0.50f)
        val defMoraleMul = (1f - (100 - defender.morale.coerceIn(0, 100)) * 0.005f).coerceAtLeast(0.50f)

        val atkSynergy = if (attacker.hasSameFactionSynergy()) 1.10f else 1.0f
        val defSynergy = if (defender.hasSameFactionSynergy()) 1.10f else 1.0f

        logs.add(
            BattleLogEntry(
                turn = 0,
                text = "战前态势：$counterNote；我军士气 ${attacker.morale}" +
                    if (atkSynergy > 1f) "，触发【${attacker.faction.displayName}阵营协力 +10%】" else "",
                isHighlight = counterRel != 0
            )
        )

        // 准备回合：指挥/被动护盾与开局控制
        applyPrepTactics(attacker, defender, logs)
        applyPrepTactics(defender, attacker, logs)

        var turnsFought = 0
        for (turn in 1..8) {
            if (attacker.commander.troops <= 0 || defender.commander.troops <= 0) break
            turnsFought = turn

            // 所有存活武将按速度降序行动
            val order = (attacker.units.map { true to it } + defender.units.map { false to it })
                .filter { it.second.troops > 0 }
                .sortedByDescending { it.second.template.speed + it.second.level }

            for ((isAtk, actor) in order) {
                if (actor.troops <= 0) continue
                if (attacker.commander.troops <= 0 || defender.commander.troops <= 0) break

                val mySide = if (isAtk) attacker else defender
                val enemySide = if (isAtk) defender else attacker
                val dmgMul = if (isAtk) atkCounterDmg * atkMoraleMul * atkSynergy else defCounterDmg * defMoraleMul * defSynergy
                val enemyDefBonus = if (isAtk) defender.defenseTerrainBonus else attacker.defenseTerrainBonus

                // 灼烧结算
                if (actor.burnTurns > 0) {
                    val burnDmg = max(35, (actor.troops * 0.05f).roundToInt())
                    actor.troops = (actor.troops - burnDmg).coerceAtLeast(0)
                    actor.burnTurns -= 1
                    logs.add(BattleLogEntry(turn, "${actor.template.name}受【灼烧】影响损失 $burnDmg 兵力"))
                    if (actor.troops <= 0) continue
                }

                // 震慑判定
                if (actor.stunned) {
                    actor.stunned = false
                    logs.add(BattleLogEntry(turn, "${actor.template.name}陷入【震慑】，本回合无法行动"))
                    continue
                }

                val tactic = actor.template.tactic
                // 指挥/被动治疗或主动战法检定
                if (tactic.effectType == TacticEffectType.HEAL_ALLIES && random.nextFloat() <= tactic.triggerRate) {
                    val targets = mySide.units.filter { it.troops > 0 }.sortedBy { it.troops }.take(2)
                    var totalHeal = 0
                    for (t in targets) {
                        val heal = max(40, ((actor.template.intel + actor.level * 2) * tactic.powerRatio * 2.1f).roundToInt())
                        val actual = heal.coerceAtMost(t.maxTroops - t.troops)
                        t.troops += actual
                        totalHeal += actual
                    }
                    if (totalHeal > 0) {
                        logs.add(BattleLogEntry(turn, "${actor.template.name}发动【${tactic.name}】，为我军恢复 $totalHeal 兵力", isHighlight = true))
                    }
                } else if (tactic.triggerType != TacticTriggerType.COMMAND && random.nextFloat() <= tactic.triggerRate) {
                    executeOffensiveTactic(turn, actor, mySide, enemySide, dmgMul, enemyDefBonus, logs, random)
                }

                // 普通攻击（未缴械时）
                if (actor.disarmed) {
                    actor.disarmed = false
                } else if (enemySide.units.any { it.troops > 0 }) {
                    val target = pickLivingTarget(enemySide, random)
                    val dmg = computeDamage(
                        actor = actor,
                        target = target,
                        actorTroopType = mySide.troopType,
                        skillRatio = 0.85f,
                        useStrategy = false,
                        sideMul = dmgMul,
                        terrainDefBonus = enemyDefBonus,
                        random = random
                    )
                    target.troops = (target.troops - dmg).coerceAtLeast(0)
                    if (turn <= 3 || target === enemySide.commander) {
                        logs.add(BattleLogEntry(turn, "${actor.template.name}普攻${target.template.name}，造成 $dmg 兵刃伤害"))
                    }
                }
            }
        }

        val attackerWon = defender.commander.troops <= 0 ||
            (attacker.commander.troops > 0 && attacker.totalTroops() > defender.totalTroops())

        val atkEnd = attacker.totalTroops()
        val defEnd = defender.totalTroops()

        // 战后 45% 战损转为轻伤回城恢复
        val remainingMap = HashMap<String, Int>()
        val woundedMap = HashMap<String, Int>()
        var totalRecovered = 0
        for (u in attacker.units) {
            val lost = (u.maxTroops - u.troops).coerceAtLeast(0)
            val recovered = if (attackerWon) (lost * 0.45f).roundToInt() else (lost * 0.25f).roundToInt()
            totalRecovered += recovered
            remainingMap[u.template.id] = u.troops.coerceAtLeast(0)
            woundedMap[u.template.id] = recovered
        }

        val copperReward = if (attackerWon) (350 + (defStart - defEnd) / 6).coerceAtMost(4500) else 80
        val expReward = (120 + (defStart - defEnd) / 3).coerceAtLeast(80)

        logs.add(
            BattleLogEntry(
                turn = turnsFought,
                text = if (attackerWon) {
                    "捷报！${attacker.name}大获全胜，歼敌 ${defStart - defEnd}，缴获铜币 +$copperReward、武将经验 +$expReward！"
                } else {
                    "战败撤退！敌军守势甚坚，我军折损 ${atkStart - atkEnd}，需整军再战。"
                },
                isHighlight = true
            )
        )

        val report = BattleReport(
            id = reportId,
            timestampMillis = timestampMillis,
            locationName = locationName,
            pos = pos,
            attackerFaction = attacker.faction,
            attackerName = attacker.name,
            attackerTroopType = attacker.troopType,
            attackerStartTroops = atkStart,
            attackerEndTroops = atkEnd,
            attackerWoundedRecovered = totalRecovered,
            defenderFaction = defender.faction,
            defenderName = defender.name,
            defenderTroopType = defender.troopType,
            defenderStartTroops = defStart,
            defenderEndTroops = defEnd,
            attackerWon = attackerWon,
            capturedTile = attackerWon,
            turnsFought = turnsFought,
            counterNote = counterNote,
            copperReward = copperReward,
            expReward = expReward,
            logs = logs
        )

        return CombatOutcome(
            report = report,
            attackerRemainingByGeneral = remainingMap,
            attackerWoundedByGeneral = woundedMap,
            defenderRemainingTotal = defEnd
        )
    }

    private fun applyPrepTactics(mySide: CombatSide, enemySide: CombatSide, logs: MutableList<BattleLogEntry>) {
        for (u in mySide.units) {
            when (u.template.tactic.effectType) {
                TacticEffectType.SHIELD_BUFF -> {
                    mySide.units.forEach { it.shieldRatio = (it.shieldRatio + u.template.tactic.powerRatio).coerceAtMost(0.45f) }
                    logs.add(BattleLogEntry(0, "${u.template.name}发动【${u.template.tactic.name}】，全军获得 ${(u.template.tactic.powerRatio * 100).roundToInt()}% 减伤护盾", isHighlight = true))
                }
                TacticEffectType.DISARM_CONTROL -> {
                    enemySide.units.firstOrNull()?.disarmed = true
                    logs.add(BattleLogEntry(0, "${u.template.name}发动【${u.template.tactic.name}】，令敌军主将首回合【缴械】", isHighlight = true))
                }
                else -> Unit
            }
        }
    }

    private fun executeOffensiveTactic(
        turn: Int,
        actor: CombatUnit,
        mySide: CombatSide,
        enemySide: CombatSide,
        sideMul: Float,
        terrainDefBonus: Float,
        logs: MutableList<BattleLogEntry>,
        random: Random
    ) {
        val tactic = actor.template.tactic
        val livingEnemies = enemySide.units.filter { it.troops > 0 }
        if (livingEnemies.isEmpty()) return

        when (tactic.effectType) {
            TacticEffectType.SINGLE_PHYSICAL -> {
                val target = pickLivingTarget(enemySide, random)
                val dmg = computeDamage(actor, target, mySide.troopType, tactic.powerRatio, false, sideMul, terrainDefBonus, random)
                target.troops = (target.troops - dmg).coerceAtLeast(0)
                logs.add(BattleLogEntry(turn, "${actor.template.name}发动【${tactic.name}】，重创${target.template.name}造成 $dmg 伤害！", isHighlight = true))
            }
            TacticEffectType.AOE_PHYSICAL, TacticEffectType.AOE_STRATEGY -> {
                val isStrat = tactic.effectType == TacticEffectType.AOE_STRATEGY
                var total = 0
                for (t in livingEnemies) {
                    val dmg = computeDamage(actor, t, mySide.troopType, tactic.powerRatio * 0.72f, isStrat, sideMul, terrainDefBonus, random)
                    t.troops = (t.troops - dmg).coerceAtLeast(0)
                    total += dmg
                }
                val kind = if (isStrat) "谋略" else "兵刃"
                logs.add(BattleLogEntry(turn, "${actor.template.name}发动【${tactic.name}】，对敌全体造成 $total $kind 伤害！", isHighlight = true))
            }
            TacticEffectType.STUN_AOE -> {
                var total = 0
                var stunnedCount = 0
                for (t in livingEnemies) {
                    val dmg = computeDamage(actor, t, mySide.troopType, tactic.powerRatio * 0.70f, false, sideMul, terrainDefBonus, random)
                    t.troops = (t.troops - dmg).coerceAtLeast(0)
                    total += dmg
                    if (t.troops > 0 && random.nextFloat() < 0.45f) {
                        t.stunned = true
                        stunnedCount++
                    }
                }
                val ctrl = if (stunnedCount > 0) "并施加【震慑】" else ""
                logs.add(BattleLogEntry(turn, "${actor.template.name}发动【${tactic.name}】，横扫敌阵造成 $total 伤害$ctrl！", isHighlight = true))
            }
            TacticEffectType.BURN_AOE -> {
                var total = 0
                for (t in livingEnemies) {
                    val dmg = computeDamage(actor, t, mySide.troopType, tactic.powerRatio * 0.68f, true, sideMul, terrainDefBonus, random)
                    t.troops = (t.troops - dmg).coerceAtLeast(0)
                    t.burnTurns = 2
                    total += dmg
                }
                logs.add(BattleLogEntry(turn, "${actor.template.name}发动【${tactic.name}】，烈焰焚营造成 $total 谋略伤害并附带【灼烧】！", isHighlight = true))
            }
            else -> Unit
        }
    }

    private fun computeDamage(
        actor: CombatUnit,
        target: CombatUnit,
        actorTroopType: TroopType,
        skillRatio: Float,
        useStrategy: Boolean,
        sideMul: Float,
        terrainDefBonus: Float,
        random: Random
    ): Int {
        val aptMul = actor.template.aptitudeFor(actorTroopType).multiplier
        val atkStat = if (useStrategy) actor.template.intel else actor.template.force
        val defStat = if (useStrategy) target.template.intel else target.template.command
        val statDiff = (1.0f + (atkStat - defStat) * 0.008f).coerceIn(0.55f, 1.75f)
        val troopFactor = sqrt(actor.troops.coerceAtLeast(50).toDouble()).toFloat() * 5.6f
        val mitigation = (1.0f - target.shieldRatio - terrainDefBonus).coerceIn(0.45f, 1.0f)
        val variance = 0.92f + random.nextFloat() * 0.16f
        return max(25, (troopFactor * skillRatio * aptMul * statDiff * sideMul * mitigation * variance).roundToInt())
    }

    private fun pickLivingTarget(side: CombatSide, random: Random): CombatUnit {
        val alive = side.units.filter { it.troops > 0 }
        return alive[random.nextInt(alive.size)]
    }
}
