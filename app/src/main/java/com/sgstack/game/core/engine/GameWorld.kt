package com.sgstack.game.core.engine

import com.sgstack.game.core.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 供 OpenGL 渲染线程无锁读取的大地图渲染快照。
 */
data class RenderSnapshot(
    val mapWidth: Int,
    val mapHeight: Int,
    val tiles: List<MapTile>,
    val marches: List<MarchOrder>,
    val selectedPos: GridPos?,
    val playerFaction: Faction,
    val dayTimePhase: Float // 0..1 循环昼夜（默认柔和阳光白昼为主）
)

/**
 * 供 Jetpack Compose HUD 订阅的全中文 UI 状态。
 */
data class GameUiState(
    val started: Boolean = false,
    val hasSavedGame: Boolean = false,
    val playerFaction: Faction = Faction.WU,
    val mapWidth: Int = MapGenerator.MAP_WIDTH,
    val mapHeight: Int = MapGenerator.MAP_HEIGHT,
    val tiles: List<MapTile> = emptyList(),
    val selectedPos: GridPos? = null,
    val resources: Resources = Resources(),
    val resourceRate: ResourceRate = ResourceRate(),
    val powerScore: Int = 0,
    val territoryCount: Int = 0,
    val maxTerritory: Int = 17,
    val city: CityState = CityState(Faction.WU, MapGenerator.WU_CAPITAL),
    val generals: Map<String, GeneralInstance> = emptyMap(),
    val squads: List<Squad> = emptyList(),
    val activeShowcaseSquadIndex: Int = 0,
    val marches: List<MarchOrder> = emptyList(),
    val reports: List<BattleReport> = emptyList(),
    val unreadReportCount: Int = 0,
    val factionShare: Map<Faction, Float> = emptyMap(),
    val bannerMessage: String? = null,
    val victoryAchieved: Boolean = false,
    val dayTimePhase: Float = 0.25f
) {
    val selectedTile: MapTile?
        get() = selectedPos?.let { p ->
            if (p.x in 0 until mapWidth && p.y in 0 until mapHeight && tiles.size == mapWidth * mapHeight) {
                tiles[p.y * mapWidth + p.x]
            } else null
        }

    fun showcaseGeneralTemplate(): GeneralTemplate {
        val squad = squads.getOrNull(activeShowcaseSquadIndex) ?: squads.firstOrNull()
        val id = squad?.generalIds?.firstOrNull() ?: GeneralCatalog.startersFor(playerFaction).first().id
        return GeneralCatalog.get(id)
    }

    fun showcaseGeneralInstance(): GeneralInstance? {
        val id = showcaseGeneralTemplate().id
        return generals[id]
    }
}

/**
 * 《三国堆叠志》核心单一可信数据源与实时仿真引擎。
 */
class GameWorld(
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val random: Random = Random.Default
) {
    private val idCounter = AtomicInteger(1)
    private var tiles = MutableList(MapGenerator.MAP_WIDTH * MapGenerator.MAP_HEIGHT) {
        MapTile(0, 0, TileType.PLAIN)
    }
    private var playerFaction: Faction = Faction.WU
    private var resources: Resources = Resources()
    private var city: CityState = CityState(Faction.WU, MapGenerator.WU_CAPITAL)
    private var generals: MutableMap<String, GeneralInstance> = LinkedHashMap()
    private var squads: MutableList<Squad> = ArrayList()
    private var marches: MutableList<MarchOrder> = ArrayList()
    private var reports: MutableList<BattleReport> = ArrayList()
    private var selectedPos: GridPos? = MapGenerator.WU_CAPITAL
    private var started: Boolean = false
    private var hasSavedGame: Boolean = false
    private var unreadReports: Int = 0
    private var activeShowcaseIndex: Int = 0
    private var gameTimeSeconds: Double = 0.0
    private var resourceAccumSec: Double = 0.0
    private var orderAccumSec: Double = 0.0
    private var aiAccumSec: Double = 0.0
    private var moraleAccumSec: Double = 0.0
    private var victoryAchieved: Boolean = false
    private var lastBanner: String? = null

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    @Volatile
    private var renderSnapshotCache: RenderSnapshot = RenderSnapshot(
        MapGenerator.MAP_WIDTH, MapGenerator.MAP_HEIGHT, emptyList(), emptyList(), null, Faction.WU, 0.25f
    )

    init {
        // 预生成展示地图，供开局界面背景 360° 实时展示
        tiles = MapGenerator.generate(208L).toMutableList()
        selectedPos = MapGenerator.LUOYANG_POS
        publishState()
    }

    fun setHasSavedGame(exists: Boolean) {
        hasSavedGame = exists
        publishState()
    }

    fun getRenderSnapshot(): RenderSnapshot = renderSnapshotCache

    fun tileAt(pos: GridPos): MapTile = tiles[pos.y * MapGenerator.MAP_WIDTH + pos.x]

    private fun setTile(tile: MapTile) {
        tiles[tile.y * MapGenerator.MAP_WIDTH + tile.x] = tile
    }

    /**
     * 开启新霸业：选择曹魏、蜀汉或东吴起兵。
     */
    @Synchronized
    fun startNewGame(faction: Faction, seed: Long = 208L) {
        playerFaction = faction
        tiles = MapGenerator.generate(seed).toMutableList()
        val capital = MapGenerator.capitalOf(faction)
        city = CityState(faction = faction, capitalPos = capital, reserveTroops = 4800)
        resources = Resources(
            food = 9500, wood = 9500, iron = 7500, stone = 9500, copper = 22000, orders = 18, maxOrders = 20
        )

        generals.clear()
        val starters = GeneralCatalog.startersFor(faction)
        starters.forEach { tpl ->
            generals[tpl.id] = GeneralInstance(
                templateId = tpl.id,
                level = 5,
                exp = 0,
                troops = city.maxTroopsPerGeneral(),
                maxTroops = city.maxTroopsPerGeneral()
            )
        }
        // 额外赠送一位本阵营名将以便马上编成第二队
        val extra = GeneralCatalog.all.first { it.faction == faction && it.id !in generals }
        generals[extra.id] = GeneralInstance(
            templateId = extra.id,
            level = 4,
            troops = city.maxTroopsPerGeneral(),
            maxTroops = city.maxTroopsPerGeneral()
        )

        squads.clear()
        val mainTroop = starters.first().bestTroopType()
        squads.add(
            Squad(
                id = "squad_1",
                name = "${faction.shortFlag}·主力一军",
                faction = faction,
                generalIds = starters.map { it.id },
                troopType = mainTroop,
                pos = capital,
                morale = 100
            )
        )
        squads.add(
            Squad(
                id = "squad_2",
                name = "${faction.shortFlag}·先锋二军",
                faction = faction,
                generalIds = listOf(extra.id),
                troopType = extra.bestTroopType(),
                pos = capital,
                morale = 100
            )
        )

        marches.clear()
        reports.clear()
        unreadReports = 0
        activeShowcaseIndex = 0
        selectedPos = GridPos((capital.x + 1).coerceAtMost(MapGenerator.MAP_WIDTH - 2), capital.y)
        started = true
        victoryAchieved = false
        gameTimeSeconds = 0.0
        lastBanner = "起兵${faction.capitalName}！点击相邻地块即可出征开荒，剑指司隶洛阳！"
        publishState()
    }

    @Synchronized
    fun exportSnapshot(): WorldSnapshot = WorldSnapshot(
        savedAtMillis = clockMillis(),
        playerFaction = playerFaction,
        mapWidth = MapGenerator.MAP_WIDTH,
        mapHeight = MapGenerator.MAP_HEIGHT,
        tiles = tiles.toList(),
        resources = resources,
        city = city,
        generals = generals.toMap(),
        squads = squads.toList(),
        marches = marches.toList(),
        reports = reports.take(40),
        gameTimeSeconds = gameTimeSeconds,
        victoryAchieved = victoryAchieved
    )

    @Synchronized
    fun loadSnapshot(snapshot: WorldSnapshot) {
        playerFaction = snapshot.playerFaction
        tiles = snapshot.tiles.toMutableList()
        city = snapshot.city
        generals = snapshot.generals.toMutableMap()
        squads = snapshot.squads.toMutableList()
        marches = snapshot.marches.toMutableList()
        reports = snapshot.reports.toMutableList()
        gameTimeSeconds = snapshot.gameTimeSeconds
        victoryAchieved = snapshot.victoryAchieved
        started = true
        hasSavedGame = true
        selectedPos = city.capitalPos

        // 离线资源补算
        val elapsedSec = ((clockMillis() - snapshot.savedAtMillis) / 1000.0).coerceAtLeast(0.0)
        val rate = EconomyManager.calculateHourlyRate(tiles, city, playerFaction)
        resources = EconomyManager.accrueResources(snapshot.resources, rate, elapsedSec)
        lastBanner = if (elapsedSec >= 60.0) {
            "欢迎归来，主公！已补算离线 ${(elapsedSec / 60).roundToInt()} 分钟城池与领地产出。"
        } else {
            "已载入霸业存档，主公请下达军令。"
        }
        publishState()
    }

    @Synchronized
    fun selectTile(pos: GridPos) {
        if (pos.x !in 0 until MapGenerator.MAP_WIDTH || pos.y !in 0 until MapGenerator.MAP_HEIGHT) return
        selectedPos = pos
        publishState()
    }

    @Synchronized
    fun selectShowcaseSquad(index: Int) {
        if (index in squads.indices) {
            activeShowcaseIndex = index
            publishState()
        }
    }

    @Synchronized
    fun clearBanner() {
        lastBanner = null
        publishState()
    }

    @Synchronized
    fun markReportsRead() {
        unreadReports = 0
        publishState()
    }

    fun isConnectedToPlayer(pos: GridPos): Boolean =
        Pathfinder.isConnectedForAttack(pos, playerFaction, MapGenerator.MAP_WIDTH, MapGenerator.MAP_HEIGHT, ::tileAt)

    /**
     * 派遣玩家部队出征、行军或回城。
     */
    @Synchronized
    fun dispatchSquad(squadId: String, target: GridPos, actionType: MarchActionType): String? {
        val squadIdx = squads.indexOfFirst { it.id == squadId }
        if (squadIdx < 0) return "未找到指定编队"
        val squad = squads[squadIdx]
        if (squad.status == SquadStatus.MARCHING || squad.status == SquadStatus.RETURNING) {
            return "${squad.name}正在行军途中，无法重复调遣"
        }
        val totalTroops = squad.generalIds.sumOf { generals[it]?.troops ?: 0 }
        if (totalTroops <= 0) return "部队兵力不足，请先在城建中征兵补兵"

        val actualTarget = if (actionType == MarchActionType.RETURN) city.capitalPos else target
        val targetTile = tileAt(actualTarget)

        if (actionType == MarchActionType.ATTACK) {
            if (!isConnectedToPlayer(actualTarget)) {
                return "需先占领相邻地块（连地铺路），方可出征攻打该地！"
            }
            if (targetTile.owner == playerFaction) {
                return "该地块已归属我军，请选择行军驻守或屯田"
            }
            val currentTerritories = tiles.count { it.owner == playerFaction }
            if (currentTerritories >= city.maxTerritoryLimit()) {
                return "领地已达上限（${city.maxTerritoryLimit()} 块），请升级君王殿或放弃低级地"
            }
        }

        if (actionType == MarchActionType.FARM_TUNTIAN) {
            if (targetTile.owner != playerFaction) return "仅可在己方已占领的资源地上屯田"
            if (resources.orders < 2) return "政令不足（屯田需消耗 2 点政令）"
            resources = resources.copy(orders = resources.orders - 2)
        }

        val path = Pathfinder.findPath(
            start = squad.pos,
            goal = actualTarget,
            faction = playerFaction,
            width = MapGenerator.MAP_WIDTH,
            height = MapGenerator.MAP_HEIGHT,
            tileAt = ::tileAt
        ) ?: return "江河山岳阻隔，暂无可行军路线（请先攻克关隘或绕行木桥）"

        if (path.size == 1) {
            if (actionType == MarchActionType.FARM_TUNTIAN) {
                val reward = EconomyManager.tuntianReward(targetTile)
                resources = resources + reward
                lastBanner = "屯田大丰收！获得 ${formatRewardSummary(reward)}"
                publishState()
                return null
            }
            return "部队已位于目标位置"
        }

        val dx = (path[1].x - path[0].x).toFloat()
        val dy = (path[1].y - path[0].y).toFloat()
        val speed = when (squad.troopType) {
            TroopType.CAVALRY -> 2.15f
            TroopType.ARCHER -> 1.75f
            TroopType.SPEAR -> 1.65f
            TroopType.SHIELD -> 1.45f
        }

        val order = MarchOrder(
            id = "m_${idCounter.getAndIncrement()}",
            squadId = squad.id,
            squadName = squad.name,
            faction = playerFaction,
            troopType = squad.troopType,
            actionType = actionType,
            path = path,
            currentSegment = 0,
            segmentProgress = 0f,
            speedTilesPerSec = speed,
            worldX = path[0].x.toFloat(),
            worldY = path[0].y.toFloat(),
            facingRad = atan2(dy, dx),
            targetLabel = targetTile.displayTitle,
            totalTroops = totalTroops
        )
        marches.add(order)
        squads[squadIdx] = squad.copy(
            status = if (actionType == MarchActionType.RETURN) SquadStatus.RETURNING else SquadStatus.MARCHING
        )
        lastBanner = "${squad.name}已拔营启程，${actionType.displayName} → ${targetTile.displayTitle}"
        publishState()
        return null
    }

    @Synchronized
    fun buildStructureOnTile(pos: GridPos, structure: FieldStructure): String? {
        val tile = tileAt(pos)
        if (tile.owner != playerFaction) return "仅可在己方领地上修筑军械设施"
        if (tile.type == TileType.CITY || tile.type == TileType.LUOYANG || tile.type == TileType.PASS) {
            return "城池与雄关无需再建外围设施"
        }
        val cost = Resources(food = 0, wood = 1200, iron = 600, stone = 1200, copper = 800, orders = 1)
        if (!resources.canAfford(cost)) return "资源或政令不足（需木1200/铁600/石1200/铜800/政令1）"
        resources = resources.minus(cost)
        setTile(tile.copy(structure = structure))
        lastBanner = "已在 (${pos.x},${pos.y}) 筑成【${structure.displayName}】，守备防御大幅提升！"
        publishState()
        return null
    }

    @Synchronized
    fun abandonTile(pos: GridPos): String? {
        val tile = tileAt(pos)
        if (tile.owner != playerFaction) return "无法放弃非己方领地"
        if (pos == city.capitalPos) return "不可放弃出生主城"
        setTile(tile.copy(owner = Faction.NEUTRAL, structure = FieldStructure.NONE, garrisonTroops = tile.maxGarrisonTroops.coerceAtLeast(600)))
        lastBanner = "已放弃 (${pos.x},${pos.y}) ${tile.displayTitle}，腾出 1 块领地名额。"
        publishState()
        return null
    }

    @Synchronized
    fun upgradeBuilding(type: BuildingType): String? {
        val lv = city.levelOf(type)
        if (lv >= type.maxLevel) return "${type.displayName}已升至满级"
        if (type != BuildingType.PALACE && lv >= city.levelOf(BuildingType.PALACE) + 1) {
            return "请先升级【君王殿】以解锁更高等级"
        }
        val cost = city.upgradeCost(type)
        if (!resources.canAfford(cost)) return "城建资源不足，请先开荒或屯田积累资源"
        resources = resources.minus(cost)
        val updatedMap = city.buildings.toMutableMap()
        updatedMap[type] = lv + 1
        city = city.copy(buildings = updatedMap)

        // 军营升级时同步提升所有武将带兵上限
        if (type == BuildingType.BARRACKS) {
            val newMax = city.maxTroopsPerGeneral()
            generals.keys.toList().forEach { id ->
                generals[id]?.let { g -> generals[id] = g.copy(maxTroops = newMax) }
            }
        }
        lastBanner = "【${type.displayName}】升至 Lv.${lv + 1}！"
        publishState()
        return null
    }

    @Synchronized
    fun conscriptReserve(amount: Int): String? {
        if (amount <= 0) return "征兵数量须大于 0"
        val cost = EconomyManager.conscriptCost(amount, city)
        if (!resources.canAfford(cost)) return "粮木铁资源不足，无法征募 $amount 预备兵"
        resources = resources.minus(cost)
        city = city.copy(reserveTroops = city.reserveTroops + amount)
        lastBanner = "征兵令下！已征募预备兵 +$amount，当前预备兵 ${city.reserveTroops}。"
        publishState()
        return null
    }

    @Synchronized
    fun refillSquadTroops(squadId: String): String? {
        val squad = squads.firstOrNull { it.id == squadId } ?: return "未找到编队"
        if (squad.status == SquadStatus.MARCHING || squad.status == SquadStatus.RETURNING) {
            return "行军中的部队无法补兵，请先回城"
        }
        var totalFilled = 0
        var reserve = city.reserveTroops
        for (gid in squad.generalIds) {
            val inst = generals[gid] ?: continue
            val need = (inst.maxTroops - inst.troops).coerceAtLeast(0)
            val fill = need.coerceAtMost(reserve)
            if (fill > 0) {
                generals[gid] = inst.copy(troops = inst.troops + fill)
                reserve -= fill
                totalFilled += fill
            }
        }
        if (totalFilled == 0) return if (reserve == 0) "预备兵已空，请先在城建征兵" else "${squad.name}已满编"
        city = city.copy(reserveTroops = reserve)
        lastBanner = "${squad.name}补兵完成（+$totalFilled 兵力），士气如虹！"
        publishState()
        return null
    }

    @Synchronized
    fun changeSquadTroopType(squadId: String, newType: TroopType): String? {
        val idx = squads.indexOfFirst { it.id == squadId }
        if (idx < 0) return "未找到编队"
        val squad = squads[idx]
        if (squad.status == SquadStatus.MARCHING || squad.status == SquadStatus.RETURNING) {
            return "部队行军中无法更换兵种"
        }
        squads[idx] = squad.copy(troopType = newType)
        lastBanner = "${squad.name}已整编为【${newType.displayName}】"
        publishState()
        return null
    }

    @Synchronized
    fun assignGeneralToSquad(squadId: String, generalId: String): String? {
        val idx = squads.indexOfFirst { it.id == squadId }
        if (idx < 0) return "未找到编队"
        if (generalId !in generals) return "尚未拥有该武将"
        val squad = squads[idx]
        if (squad.status == SquadStatus.MARCHING || squad.status == SquadStatus.RETURNING) {
            return "行军中的部队无法调整武将"
        }
        if (generalId in squad.generalIds) return "该武将已在本队中"
        if (squad.generalIds.size >= 3) return "每支编队最多上阵 3 名武将"

        // 先从其他空闲编队移除该武将
        for (i in squads.indices) {
            if (i != idx && generalId in squads[i].generalIds) {
                if (squads[i].status == SquadStatus.MARCHING) return "该武将正在其他部队出征中"
                if (squads[i].generalIds.size <= 1) return "其他编队至少需保留 1 名主将"
                squads[i] = squads[i].copy(generalIds = squads[i].generalIds - generalId)
            }
        }

        val newList = squad.generalIds + generalId
        val totalCost = newList.sumOf { GeneralCatalog.get(it).cost }
        if (totalCost > city.maxCommandCost()) {
            return "超出部队统御上限（当前 ${city.maxCommandCost()}），请升级【君王殿】"
        }
        squads[idx] = squad.copy(generalIds = newList)
        lastBanner = "${GeneralCatalog.get(generalId).name}已加入${squad.name}！"
        publishState()
        return null
    }

    @Synchronized
    fun recruitWithCopper(): Pair<GeneralTemplate?, String> {
        val cost = Resources(food = 0, wood = 0, iron = 0, stone = 0, copper = 3000, orders = 0)
        if (!resources.canAfford(cost)) {
            return null to "铜币不足（每次名将寻访需 3,000 铜币）"
        }
        resources = resources.minus(cost)
        val picked = EconomyManager.recruitGeneral(generals.keys, random)
        val msg = if (picked.id in generals) {
            val old = generals[picked.id]!!
            generals[picked.id] = old.copy(level = (old.level + 1).coerceAtMost(50))
            city = city.copy(reserveTroops = city.reserveTroops + 600)
            "寻访到【${picked.name}】（已进阶 Lv.${old.level + 1}，并获赠预备兵 +600）"
        } else {
            generals[picked.id] = GeneralInstance(
                templateId = picked.id,
                level = 5,
                troops = city.maxTroopsPerGeneral(),
                maxTroops = city.maxTroopsPerGeneral()
            )
            "恭贺主公！名将【${picked.faction.displayName}·${picked.name}】慕名来投！"
        }
        lastBanner = msg
        publishState()
        return picked to msg
    }

    /**
     * 实时仿真主循环步进（由 Activity / Coroutine 按 ~20Hz 驱动）。
     */
    @Synchronized
    fun tick(dtSeconds: Double) {
        if (!started || dtSeconds <= 0.0) return
        val dt = dtSeconds.coerceAtMost(0.25)
        gameTimeSeconds += dt
        resourceAccumSec += dt
        orderAccumSec += dt
        aiAccumSec += dt
        moraleAccumSec += dt

        var dirty = false

        // 1. 推进所有行军军团位置与转向角
        if (marches.isNotEmpty()) {
            dirty = true
            val completed = ArrayList<MarchOrder>()
            for (i in marches.indices) {
                val m = marches[i]
                var seg = m.currentSegment
                var prog = m.segmentProgress + (m.speedTilesPerSec * dt).toFloat()
                while (prog >= 1f && seg < m.path.size - 1) {
                    prog -= 1f
                    seg += 1
                    // 玩家行军每前进 1 格消耗 1 点士气
                    if (m.faction == playerFaction && m.actionType != MarchActionType.RETURN) {
                        val sIdx = squads.indexOfFirst { it.id == m.squadId }
                        if (sIdx >= 0) {
                            val sq = squads[sIdx]
                            squads[sIdx] = sq.copy(morale = (sq.morale - 1).coerceAtLeast(40))
                        }
                    }
                }
                if (seg >= m.path.size - 1) {
                    val lastPos = m.path.last()
                    completed.add(m.copy(currentSegment = m.path.size - 1, segmentProgress = 0f, worldX = lastPos.x.toFloat(), worldY = lastPos.y.toFloat()))
                } else {
                    val from = m.path[seg]
                    val to = m.path[seg + 1]
                    val wx = from.x + (to.x - from.x) * prog
                    val wy = from.y + (to.y - from.y) * prog
                    val facing = atan2((to.y - from.y).toFloat(), (to.x - from.x).toFloat())
                    marches[i] = m.copy(
                        currentSegment = seg,
                        segmentProgress = prog,
                        worldX = wx,
                        worldY = wy,
                        facingRad = facing
                    )
                }
            }
            if (completed.isNotEmpty()) {
                val doneIds = completed.map { it.id }.toSet()
                marches.removeAll { it.id in doneIds }
                completed.forEach { onMarchArrived(it) }
            }
        }

        // 2. 每 1 秒结算实时资源产出
        if (resourceAccumSec >= 1.0) {
            val rate = EconomyManager.calculateHourlyRate(tiles, city, playerFaction)
            resources = EconomyManager.accrueResources(resources, rate, resourceAccumSec)
            resourceAccumSec = 0.0
            dirty = true
        }

        // 3. 每 20 秒恢复 1 点政令
        if (orderAccumSec >= 20.0) {
            orderAccumSec = 0.0
            if (resources.orders < resources.maxOrders) {
                resources = resources.copy(orders = (resources.orders + 1).coerceAtMost(resources.maxOrders))
                dirty = true
            }
        }

        // 4. 每 3 秒恢复非行军部队士气
        if (moraleAccumSec >= 3.0) {
            moraleAccumSec = 0.0
            for (i in squads.indices) {
                val s = squads[i]
                if (s.status != SquadStatus.MARCHING && s.morale < 100) {
                    squads[i] = s.copy(morale = (s.morale + 4).coerceAtMost(100))
                    dirty = true
                }
            }
        }

        // 5. 每 14 秒触发一次魏/蜀/吴 AI 战略扩张
        if (aiAccumSec >= 14.0) {
            aiAccumSec = 0.0
            for (aiFaction in Faction.playableFactions) {
                if (aiFaction == playerFaction) continue
                val order = AiDirector.pickExpansionMarch(
                    faction = aiFaction,
                    tiles = tiles,
                    width = MapGenerator.MAP_WIDTH,
                    height = MapGenerator.MAP_HEIGHT,
                    activeMarches = marches,
                    nextMarchId = { "ai_m_${idCounter.getAndIncrement()}" },
                    random = random
                )
                if (order != null) {
                    marches.add(order)
                    dirty = true
                }
            }
        }

        if (dirty) publishState()
    }

    private fun onMarchArrived(order: MarchOrder) {
        val targetTile = tileAt(order.targetPos)

        // AI 势力到达结算
        if (order.faction != playerFaction) {
            val canBeat = order.totalTroops >= (targetTile.garrisonTroops * 0.85f).roundToInt()
            if (canBeat && targetTile.type != TileType.LUOYANG && targetTile.pos != city.capitalPos) {
                setTile(
                    targetTile.copy(
                        owner = order.faction,
                        garrisonTroops = (order.totalTroops * 0.55f).roundToInt().coerceAtLeast(800),
                        maxGarrisonTroops = (order.totalTroops * 0.70f).roundToInt().coerceAtLeast(1000),
                        garrisonTroopType = order.troopType
                    )
                )
                if (targetTile.owner == playerFaction) {
                    lastBanner = "警报！${order.faction.displayName}军团攻占了我方 (${targetTile.x},${targetTile.y}) ${targetTile.displayTitle}！"
                }
            }
            return
        }

        // 玩家部队到达结算
        val sIdx = squads.indexOfFirst { it.id == order.squadId }
        if (sIdx < 0) return
        val squad = squads[sIdx]

        when (order.actionType) {
            MarchActionType.RETURN -> {
                squads[sIdx] = squad.copy(pos = city.capitalPos, status = SquadStatus.IDLE, morale = 100)
                // 回城自动恢复轻伤兵
                for (gid in squad.generalIds) {
                    val g = generals[gid] ?: continue
                    if (g.wounded > 0) {
                        generals[gid] = g.copy(
                            troops = (g.troops + g.wounded).coerceAtMost(g.maxTroops),
                            wounded = 0
                        )
                    }
                }
                lastBanner = "${squad.name}已安然回城，轻伤将士已归建！"
            }
            MarchActionType.MOVE -> {
                squads[sIdx] = squad.copy(pos = order.targetPos, status = SquadStatus.GARRISONED)
                lastBanner = "${squad.name}已抵达 ${targetTile.displayTitle} 驻守待命。"
            }
            MarchActionType.FARM_TUNTIAN -> {
                squads[sIdx] = squad.copy(pos = order.targetPos, status = SquadStatus.GARRISONED)
                val reward = EconomyManager.tuntianReward(targetTile)
                resources = resources + reward
                lastBanner = "${squad.name}在 ${targetTile.displayTitle} 屯田大获丰收：${formatRewardSummary(reward)}"
            }
            MarchActionType.ATTACK -> {
                resolvePlayerBattle(sIdx, squad, targetTile)
            }
        }
    }

    private fun resolvePlayerBattle(squadIdx: Int, squad: Squad, targetTile: MapTile) {
        val atkUnits = squad.generalIds.mapNotNull { gid ->
            val inst = generals[gid] ?: return@mapNotNull null
            CombatUnit(GeneralCatalog.get(gid), inst.level, inst.troops, inst.maxTroops)
        }
        if (atkUnits.isEmpty()) return

        val defenderTroops = targetTile.garrisonTroops.coerceAtLeast(350)
        val defTemplate = when (targetTile.owner) {
            Faction.WEI -> GeneralCatalog.get("zhangliao")
            Faction.SHU -> GeneralCatalog.get("guanyu")
            Faction.WU -> GeneralCatalog.get("zhouyu")
            Faction.NEUTRAL -> GeneralCatalog.get("xuchu")
        }
        val defUnits = listOf(
            CombatUnit(
                template = defTemplate,
                level = (targetTile.level * 3).coerceAtLeast(3),
                troops = defenderTroops,
                maxTroops = defenderTroops
            )
        )

        val outcome = CombatResolver.resolve(
            reportId = "rpt_${idCounter.getAndIncrement()}",
            timestampMillis = clockMillis(),
            locationName = targetTile.displayTitle,
            pos = targetTile.pos,
            attacker = CombatSide(
                faction = playerFaction,
                name = squad.name,
                troopType = squad.troopType,
                morale = squad.morale,
                units = atkUnits
            ),
            defender = CombatSide(
                faction = targetTile.owner,
                name = "${targetTile.owner.displayName}守军",
                troopType = targetTile.garrisonTroopType,
                morale = 100,
                units = defUnits,
                defenseTerrainBonus = targetTile.structure.defenseBonus +
                    if (targetTile.type == TileType.PASS || targetTile.type == TileType.LUOYANG) 0.12f else 0f
            ),
            random = random
        )

        // 更新我方武将兵力、伤兵与经验升级
        for (gid in squad.generalIds) {
            val g = generals[gid] ?: continue
            val rem = outcome.attackerRemainingByGeneral[gid] ?: g.troops
            val wound = outcome.attackerWoundedByGeneral[gid] ?: 0
            var newLevel = g.level
            var newExp = g.exp + outcome.report.expReward
            while (newLevel < 50 && newExp >= (400 + newLevel * newLevel * 90)) {
                newExp -= (400 + newLevel * newLevel * 90)
                newLevel++
            }
            generals[gid] = g.copy(
                level = newLevel,
                exp = newExp,
                troops = rem,
                wounded = g.wounded + wound
            )
        }

        resources = resources.copy(copper = resources.copper + outcome.report.copperReward)
        reports.add(0, outcome.report)
        if (reports.size > 40) reports.removeAt(reports.lastIndex)
        unreadReports += 1

        if (outcome.report.attackerWon) {
            setTile(
                targetTile.copy(
                    owner = playerFaction,
                    garrisonTroops = 0,
                    durability = targetTile.maxDurability
                )
            )
            squads[squadIdx] = squad.copy(pos = targetTile.pos, status = SquadStatus.GARRISONED)
            if (targetTile.type == TileType.LUOYANG) {
                victoryAchieved = true
                lastBanner = "天下归一！我军攻克【洛阳皇城】，大业既成，名垂青史！"
            } else {
                lastBanner = "大胜！已占领 ${targetTile.displayTitle}，缴获铜币 +${outcome.report.copperReward}！"
            }
        } else {
            // 战败残留守军削弱，我军自动回城重整
            setTile(targetTile.copy(garrisonTroops = outcome.defenderRemainingTotal.coerceAtLeast(150)))
            squads[squadIdx] = squad.copy(pos = city.capitalPos, status = SquadStatus.IDLE, morale = 80)
            lastBanner = "攻打 ${targetTile.displayTitle} 受挫，${squad.name}已撤回主城休整（可查看战报）。"
        }
    }

    private fun formatRewardSummary(r: Resources): String {
        val parts = ArrayList<String>()
        if (r.food > 0) parts.add("粮草 +${r.food}")
        if (r.wood > 0) parts.add("木材 +${r.wood}")
        if (r.iron > 0) parts.add("铁矿 +${r.iron}")
        if (r.stone > 0) parts.add("石料 +${r.stone}")
        if (r.copper > 0) parts.add("铜币 +${r.copper}")
        return parts.joinToString("、")
    }

    private fun publishState() {
        val tilesCopy = tiles.toList()
        val marchesCopy = marches.toList()
        val rate = EconomyManager.calculateHourlyRate(tilesCopy, city, playerFaction)
        val power = EconomyManager.calculatePower(tilesCopy, city, generals, playerFaction)
        val ownedCount = tilesCopy.count { it.owner == playerFaction }

        val capturableTotal = tilesCopy.count { it.type.capturable }.coerceAtLeast(1).toFloat()
        val shares = Faction.playableFactions.associateWith { f ->
            tilesCopy.count { it.owner == f } / capturableTotal
        }
        // 明快《文明 6》暖阳白昼为主，仅轻微缓变光影
        val phase = ((gameTimeSeconds / 240.0) % 1.0).toFloat()

        renderSnapshotCache = RenderSnapshot(
            mapWidth = MapGenerator.MAP_WIDTH,
            mapHeight = MapGenerator.MAP_HEIGHT,
            tiles = tilesCopy,
            marches = marchesCopy,
            selectedPos = selectedPos,
            playerFaction = playerFaction,
            dayTimePhase = phase
        )

        _uiState.value = GameUiState(
            started = started,
            hasSavedGame = hasSavedGame,
            playerFaction = playerFaction,
            mapWidth = MapGenerator.MAP_WIDTH,
            mapHeight = MapGenerator.MAP_HEIGHT,
            tiles = tilesCopy,
            selectedPos = selectedPos,
            resources = resources,
            resourceRate = rate,
            powerScore = power,
            territoryCount = ownedCount,
            maxTerritory = city.maxTerritoryLimit(),
            city = city,
            generals = generals.toMap(),
            squads = squads.toList(),
            activeShowcaseSquadIndex = activeShowcaseIndex.coerceIn(0, (squads.size - 1).coerceAtLeast(0)),
            marches = marchesCopy,
            reports = reports.toList(),
            unreadReportCount = unreadReports,
            factionShare = shares,
            bannerMessage = lastBanner,
            victoryAchieved = victoryAchieved,
            dayTimePhase = phase
        )
    }
}
