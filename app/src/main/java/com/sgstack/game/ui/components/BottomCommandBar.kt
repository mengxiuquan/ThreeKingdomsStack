package com.sgstack.game.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sgstack.game.core.engine.GameUiState
import com.sgstack.game.core.model.GridPos
import com.sgstack.game.ui.theme.*

/**
 * 复刻参考图底部居中区域（100% 全中文）：
 * - 左：写实主将立绘鎏金卡片（如周瑜大都督，带等级圆徽、中文名号与星级）
 * - 右上：实时行军/屯田任务队列条（带倒计时与点击定位）
 * - 右下：6 键深靛青导航条（出征 / 招募 / 城建 / 武将 / 编队 / 战报）
 */
@Composable
fun BottomCommandBar(
    state: GameUiState,
    onCycleShowcaseSquad: () -> Unit,
    onFocusPos: (GridPos) -> Unit,
    onOpenDispatch: () -> Unit,
    onOpenRecruit: () -> Unit,
    onOpenCity: () -> Unit,
    onOpenGenerals: () -> Unit,
    onOpenSquads: () -> Unit,
    onOpenReports: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hero = state.showcaseGeneralTemplate()
    val heroInst = state.showcaseGeneralInstance()
    val playerMarches = state.marches.filter { it.faction == state.playerFaction }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. 左侧写实主将立绘金框卡（精准复刻参考图）
        Box(
            modifier = Modifier
                .width(96.dp)
                .height(126.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF282038), Color(0xFF141824))))
                .border(2.dp, CivColors.BrassGold, RoundedCornerShape(8.dp))
                .clickable(onClick = onCycleShowcaseSquad)
        ) {
            GeneralPortraitView(
                general = hero,
                modifier = Modifier.fillMaxSize()
            )
            // 底部暗渐变衬托中文将名
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF00D141F))))
            )
            // 左上等级圆徽
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xE6152232))
                    .border(1.2.dp, CivColors.BrightGold, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${heroInst?.level ?: 5}",
                    color = CivColors.BrightGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            // 底部中文名号与星级
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = hero.name,
                    color = CivColors.IvoryText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Serif
                )
                Text(
                    text = hero.title,
                    color = CivColors.BrightGold,
                    fontSize = 9.sp,
                    lineHeight = 10.sp
                )
                Text(
                    text = "★★★★★",
                    color = Color(0xFFF5C84B),
                    fontSize = 8.sp,
                    lineHeight = 9.sp
                )
            }
        }

        // 2. 右侧：行军队列条 + 6 键功能条
        IndigoPanel(
            modifier = Modifier.width(380.dp),
            cornerRadius = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // 上方两行实时任务队列
                if (playerMarches.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x660D1620), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "1. ${state.squads.firstOrNull()?.name ?: "主力一军"} 城中整备待命",
                            color = CivColors.IvoryText,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("就绪", color = CivColors.JadeGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x440D1620), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val second = state.squads.getOrNull(1)
                        Text(
                            text = "2. ${second?.name ?: "先锋二军"} ${second?.status?.displayName ?: "可编队"}",
                            color = CivColors.MutedSlate,
                            fontSize = 10.sp
                        )
                        Text(
                            text = "点击沙盘相邻地出征",
                            color = CivColors.BrassGold,
                            fontSize = 10.sp
                        )
                    }
                } else {
                    playerMarches.take(2).forEachIndexed { idx, march ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x77102030), RoundedCornerShape(4.dp))
                                .clickable { onFocusPos(GridPos(march.worldX.toInt(), march.worldY.toInt())) }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${march.squadName} ${march.actionType.displayName}→${march.targetLabel}",
                                color = CivColors.IvoryText,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = formatCountdown(march.remainingSeconds()),
                                color = CivColors.BrightGold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 下方 6 键深靛青中文操作栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SteelActionButton("出征", onOpenDispatch, modifier = Modifier.weight(1f), fontSize = 11.sp)
                    SteelActionButton("招募", onOpenRecruit, modifier = Modifier.weight(1f), fontSize = 11.sp)
                    SteelActionButton("城建", onOpenCity, modifier = Modifier.weight(1f), fontSize = 11.sp)
                    SteelActionButton("武将", onOpenGenerals, modifier = Modifier.weight(1f), fontSize = 11.sp)
                    SteelActionButton("编队", onOpenSquads, modifier = Modifier.weight(1f), fontSize = 11.sp)
                    Box(modifier = Modifier.weight(1f)) {
                        SteelActionButton(
                            text = "战报",
                            onClick = onOpenReports,
                            modifier = Modifier.fillMaxWidth(),
                            highlighted = state.unreadReportCount > 0,
                            fontSize = 11.sp
                        )
                        if (state.unreadReportCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-3).dp)
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFD93832)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = state.unreadReportCount.coerceAtMost(9).toString(),
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
