package com.sgstack.game.core.engine

import com.sgstack.game.core.model.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class WorldSnapshot(
    val version: Int = 1,
    val savedAtMillis: Long,
    val playerFaction: Faction,
    val mapWidth: Int,
    val mapHeight: Int,
    val tiles: List<MapTile>,
    val resources: Resources,
    val city: CityState,
    val generals: Map<String, GeneralInstance>,
    val squads: List<Squad>,
    val marches: List<MarchOrder>,
    val reports: List<BattleReport>,
    val gameTimeSeconds: Double = 0.0,
    val victoryAchieved: Boolean = false
)

/**
 * 纯 Kotlin JSON 序列化存档仓库，便于 JVM 单元测试及 Android 本地文件持久化复用。
 */
object SaveRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun encode(snapshot: WorldSnapshot): String = json.encodeToString(snapshot)

    fun decode(raw: String): WorldSnapshot? = runCatching {
        json.decodeFromString<WorldSnapshot>(raw)
    }.getOrNull()
}
