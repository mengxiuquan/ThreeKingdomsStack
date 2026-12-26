package com.sgstack.game.core.model

import kotlinx.serialization.Serializable

/**
 * 三国阵营定义（魏、蜀、吴及中立汉室守军）
 * 颜色采用《文明 6》明快写实风配色，同时供 2.5D 写实切片染色与 UI 徽章使用。
 */
@Serializable
enum class Faction(
    val displayName: String,
    val shortFlag: String,
    val rulerName: String,
    val capitalName: String,
    val primaryColorHex: Long,
    val lightColorHex: Long,
    val darkColorHex: Long,
    val roofColorHex: Long,
    val bannerColorHex: Long,
    val goldAccentHex: Long,
    val motto: String
) {
    WEI(
        displayName = "曹魏",
        shortFlag = "魏",
        rulerName = "曹操",
        capitalName = "许昌",
        primaryColorHex = 0xFF2F66B0L,
        lightColorHex = 0xFF6FA8E8L,
        darkColorHex = 0xFF1E3F73L,
        roofColorHex = 0xFF33475BL,
        bannerColorHex = 0xFF3674C9L,
        goldAccentHex = 0xFFE6C87CL,
        motto = "挟天子以令诸侯，铁骑横扫中原"
    ),
    SHU(
        displayName = "蜀汉",
        shortFlag = "蜀",
        rulerName = "刘备",
        capitalName = "成都",
        primaryColorHex = 0xFF2B8258L,
        lightColorHex = 0xFF66C792L,
        darkColorHex = 0xFF1A5237L,
        roofColorHex = 0xFF2D4D42L,
        bannerColorHex = 0xFF2E9964L,
        goldAccentHex = 0xFFF0D484L,
        motto = "兴复汉室，五虎精锐枪盾并进"
    ),
    WU(
        displayName = "东吴",
        shortFlag = "吴",
        rulerName = "孙权",
        capitalName = "建业",
        primaryColorHex = 0xFFB83939L,
        lightColorHex = 0xFFE8746BL,
        darkColorHex = 0xFF752020L,
        roofColorHex = 0xFF4F2B2BL,
        bannerColorHex = 0xFFD4423EL,
        goldAccentHex = 0xFFF2CD72L,
        motto = "据守江东天险，赤壁火攻名震天下"
    ),
    NEUTRAL(
        displayName = "汉室守军",
        shortFlag = "汉",
        rulerName = "汉廷守将",
        capitalName = "洛阳",
        primaryColorHex = 0xFFB08438L,
        lightColorHex = 0xFFE8C678L,
        darkColorHex = 0xFF6E4E1BL,
        roofColorHex = 0xFF4E4B45L,
        bannerColorHex = 0xFFC99838L,
        goldAccentHex = 0xFFF9E4A6L,
        motto = "洛阳皇城雄踞司隶，得之者定鼎天下"
    );

    companion object {
        val playableFactions: List<Faction> = listOf(WEI, SHU, WU)
    }
}
