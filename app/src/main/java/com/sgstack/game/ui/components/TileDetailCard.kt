package com.sgstack.game.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sgstack.game.core.engine.GameUiState
import com.sgstack.game.core.model.FieldStructure
import com.sgstack.game.core.model.MapTile
import com.sgstack.game.core.model.TileType
import com.sgstack.game.ui.theme.*

/**
 * 复刻参考图右下角「城池/地块详情卡」（100% 全中文）：
 * - 顶部：中文地名与等级 + 写实地形微缩图
 * - 中部：地形 / 归属 / 守军 / 资源产量 / 连地状态
 * - 底部：暖金主按钮（攻打 / 屯田）+ 钢蓝次按钮（行军 / 筑塔 / 撤回 / 放弃）
 */
@Composable
fun TileDetailCard(
    state: GameUiState,
    tile: MapTile,
    isConnected: Boolean,
    onAttack: () -> Unit,
    onMove: () -> Unit,
    onTuntian: () -> Unit,
    onBuildTower: () -> Unit,
    onAbandon: () -> Unit,
    onReturnHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val previewBmp = remember { AssetBitmapCache.load(ctx, "portraits/terrain_preview.jpg") }
    val isOwned = tile.owner == state.playerFaction
    val yield = tile.hourlyYield()
    val yieldSummary = buildString {
        if (yield.foodPerHour > 0) append("粮+${yield.foodPerHour}/时 ")
        if (yield.woodPerHour > 0) append("木+${yield.woodPerHour}/时 ")
        if (yield.ironPerHour > 0) append("铁+${yield.ironPerHour}/时 ")
        if (yield.stonePerHour > 0) append("石+${yield.stonePerHour}/时 ")
        if (yield.copperPerHour > 0) append("铜+${yield.copperPerHour}/时")
    }.trim().ifEmpty { "战略通道" }

    IndigoPanel(
        modifier = modifier.width(214.dp),
        cornerRadius = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 标题栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tile.displayTitle,
                    color = CivColors.BrightGold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif
                )
                Text(
                    text = "(${tile.x},${tile.y})",
                    color = CivColors.MutedSlate,
                    fontSize = 10.sp
                )
            }

            // 写实微缩地形图预览条
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .border(1.dp, CivColors.BrassGoldSoft, RoundedCornerShape(5.dp))
            ) {
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp,
                        contentDescription = tile.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(factionColor(tile.owner).copy(alpha = 0.16f))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .background(
                            if (isOwned || isConnected) Color(0xCC1E593D) else Color(0xCC5E2424),
                            RoundedCornerShape(3.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = when {
                            isOwned -> "己方领地"
                            !tile.type.capturable -> "不可占领"
                            isConnected -> "已连地 · 可攻打"
                            else -> "未连地"
                        },
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 属性键值表
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                DetailRow("地形", tile.type.terrainDesc)
                DetailRow("归属", tile.owner.displayName, valueColor = factionColor(tile.owner))
                DetailRow(
                    "守军",
                    if (tile.garrisonTroops > 0) "${tile.garrisonTroops}（${tile.garrisonTroopType.displayName}）" else "无敌军守备",
                    valueColor = if (tile.garrisonTroops > 0 && !isOwned) CivColors.CrimsonLight else CivColors.JadeGreen
                )
                DetailRow("产量", yieldSummary, valueColor = CivColors.BrightGold)
                if (tile.structure != FieldStructure.NONE) {
                    DetailRow("设施", tile.structure.displayName, valueColor = CivColors.JadeGreen)
                }
            }

            // 2×2 行动按钮（暖金主 CTA + 钢蓝次按钮，完美复刻参考图）
            if (!isOwned) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GoldActionButton(
                        text = "攻打",
                        onClick = onAttack,
                        enabled = tile.type.capturable && isConnected,
                        modifier = Modifier.weight(1f),
                        fontSize = 12.sp
                    )
                    SteelActionButton(
                        text = "行军",
                        onClick = onMove,
                        enabled = tile.type.passable,
                        modifier = Modifier.weight(1f),
                        fontSize = 11.sp
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val hint = if (tile.garrisonTroops > 0) "克制：${tile.garrisonTroopType.counteredByName()}" else "无守军"
                    SteelActionButton(text = hint, onClick = {}, enabled = false, modifier = Modifier.weight(1f), fontSize = 10.sp)
                    SteelActionButton(text = "撤兵回城", onClick = onReturnHome, modifier = Modifier.weight(1f), fontSize = 10.sp)
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GoldActionButton(
                        text = "屯田",
                        onClick = onTuntian,
                        modifier = Modifier.weight(1f),
                        fontSize = 12.sp
                    )
                    SteelActionButton(
                        text = "驻守",
                        onClick = onMove,
                        modifier = Modifier.weight(1f),
                        fontSize = 11.sp
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SteelActionButton(
                        text = "筑箭塔",
                        onClick = onBuildTower,
                        enabled = tile.type != TileType.CITY && tile.type != TileType.LUOYANG && tile.structure == FieldStructure.NONE,
                        modifier = Modifier.weight(1f),
                        fontSize = 11.sp
                    )
                    SteelActionButton(
                        text = "放弃领地",
                        onClick = onAbandon,
                        enabled = tile.pos != state.city.capitalPos,
                        modifier = Modifier.weight(1f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color = CivColors.IvoryText) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = CivColors.MutedSlate, fontSize = 10.sp)
        Text(value, color = valueColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}
