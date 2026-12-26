package com.sgstack.game.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sgstack.game.core.engine.GameUiState
import com.sgstack.game.core.model.BuildingType
import com.sgstack.game.ui.theme.*

/**
 * 复刻参考图顶部的深靛青鎏金资源条（100% 全中文）：
 * - 左：主公圆形写实头像、君王殿等级、阵营徽章、总战力
 * - 中：粮草 / 木材 / 铁矿 / 石料（带每小时增产）、铜币、政令
 * - 右：当前视角坐标 (X, Y)、旋转视角按钮、一键存档
 */
@Composable
fun TopResourceBar(
    state: GameUiState,
    cameraTileX: Int,
    cameraTileY: Int,
    onRotateClick: () -> Unit,
    onResetNorthClick: () -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val lordBmp = remember { AssetBitmapCache.load(ctx, "portraits/lord.jpg") }
    val palaceLv = state.city.levelOf(BuildingType.PALACE)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF519293A), Color(0xEB101C28))
                )
            )
            .border(width = 1.dp, color = CivColors.BrassGoldSoft)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // 左侧：主公头像 + 阵营 + 战力
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(contentAlignment = Alignment.BottomCenter) {
                if (lordBmp != null) {
                    Image(
                        bitmap = lordBmp,
                        contentDescription = "主公头像",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, CivColors.BrightGold, CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(factionColor(state.playerFaction))
                            .border(1.5.dp, CivColors.BrightGold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(state.playerFaction.shortFlag, color = CivColors.BrightGold, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    modifier = Modifier
                        .background(Color(0xFF142230), RoundedCornerShape(4.dp))
                        .border(0.8.dp, CivColors.BrassGold, RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 0.5.dp)
                ) {
                    Text("${palaceLv}级", color = CivColors.BrightGold, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }

            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .background(factionColor(state.playerFaction), RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = state.playerFaction.displayName,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "战力 ${state.powerScore}",
                        color = CivColors.BrightGold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Serif
                    )
                }
                Text(
                    text = "领地 ${state.territoryCount}/${state.maxTerritory}",
                    color = CivColors.MutedSlate,
                    fontSize = 10.sp
                )
            }
        }

        // 中部：四大战略资源 + 铜币 + 政令
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ResourcePill("粮", Color(0xFFE5B84B), state.resources.food, state.resourceRate.foodPerHour)
            ResourcePill("木", Color(0xFFC28A54), state.resources.wood, state.resourceRate.woodPerHour)
            ResourcePill("铁", Color(0xFF93AEC7), state.resources.iron, state.resourceRate.ironPerHour)
            ResourcePill("石", Color(0xFFC7CDD4), state.resources.stone, state.resourceRate.stonePerHour)
            ResourcePill("铜", Color(0xFFF2CC68), state.resources.copper, state.resourceRate.copperPerHour)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("政令", color = Color(0xFF7FD4E8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${state.resources.orders}/${state.resources.maxOrders}",
                    color = CivColors.IvoryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 右侧：坐标 + 旋转视角 + 归北 + 存档
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .background(Color(0xFF0E1822), RoundedCornerShape(12.dp))
                    .border(1.dp, CivColors.BrassGoldSoft, RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "坐标 $cameraTileX,$cameraTileY",
                    color = CivColors.IvoryText,
                    fontSize = 11.sp
                )
            }
            SmallRoundControl("旋", onRotateClick)
            SmallRoundControl("北", onResetNorthClick)
            SmallRoundControl("存", onSaveClick)
        }
    }
}

@Composable
private fun ResourcePill(
    label: String,
    badgeColor: Color,
    amount: Long,
    perHour: Int
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(badgeColor.copy(alpha = 0.25f))
                .border(1.dp, badgeColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Column {
            Text(
                text = formatCompactNumber(amount),
                color = CivColors.IvoryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 12.sp
            )
            Text(
                text = "+$perHour/时",
                color = CivColors.JadeGreen,
                fontSize = 9.sp,
                lineHeight = 10.sp
            )
        }
    }
}

@Composable
private fun SmallRoundControl(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(CivColors.SteelBtnTop)
            .border(1.dp, CivColors.BrassGold, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = CivColors.BrightGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
