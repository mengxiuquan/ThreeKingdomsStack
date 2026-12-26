package com.sgstack.game.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sgstack.game.core.engine.GameUiState
import com.sgstack.game.core.engine.MapGenerator
import com.sgstack.game.core.model.Faction
import com.sgstack.game.core.model.GridPos
import com.sgstack.game.core.model.TileType
import com.sgstack.game.ui.theme.CivColors
import com.sgstack.game.ui.theme.factionColor

/**
 * 复刻参考图左下角「圆形黄铜天下大势小地图」：
 * - 实时绘制 48×48 三国版图（魏蓝、蜀绿、吴红、江河碧蓝、洛阳金印）与白色视野框
 * - 点击圆盘任意处可瞬间定位大地图镜头，旁侧附「主城」「洛阳」快捷按钮
 */
@Composable
fun CircularMinimap(
    state: GameUiState,
    cameraX: Float,
    cameraY: Float,
    onJumpTo: (GridPos) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.size(134.dp)) {
        // 圆形黄铜镶边小地图本体
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(106.dp)
                .clip(CircleShape)
                .background(Color(0xFF1A2936))
                .border(2.5.dp, CivColors.BrassGold, CircleShape)
                .pointerInput(state.mapWidth, state.mapHeight) {
                    detectTapGestures { offset ->
                        val gx = ((offset.x / size.width) * state.mapWidth).toInt().coerceIn(1, state.mapWidth - 2)
                        val gy = ((offset.y / size.height) * state.mapHeight).toInt().coerceIn(1, state.mapHeight - 2)
                        onJumpTo(GridPos(gx, gy))
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = state.mapWidth.coerceAtLeast(1)
                val h = state.mapHeight.coerceAtLeast(1)
                val cellW = size.width / w
                val cellH = size.height / h

                for (tile in state.tiles) {
                    val col = when {
                        tile.type == TileType.LUOYANG -> Color(0xFFF5C842)
                        tile.type == TileType.WATER -> Color(0xFF2E79A8)
                        tile.type == TileType.MOUNTAIN -> Color(0xFF47574B)
                        tile.owner != Faction.NEUTRAL -> factionColor(tile.owner)
                        else -> Color(0xFF5D7A47)
                    }
                    drawRect(
                        color = col,
                        topLeft = Offset(tile.x * cellW, tile.y * cellH),
                        size = Size(cellW + 0.6f, cellH + 0.6f)
                    )
                }

                // 白色当前视野框
                val boxW = cellW * 12f
                val boxH = cellH * 8f
                val cx = (cameraX / w) * size.width
                val cy = (cameraY / h) * size.height
                drawRect(
                    color = Color.White,
                    topLeft = Offset(cx - boxW * 0.5f, cy - boxH * 0.5f),
                    size = Size(boxW, boxH),
                    style = Stroke(width = 1.8f)
                )
            }
        }

        // 左上快捷圆钮：回主城
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(30.dp)
                .clip(CircleShape)
                .background(CivColors.IndigoPanelBot)
                .border(1.2.dp, CivColors.BrassGold, CircleShape)
                .clickable { onJumpTo(state.city.capitalPos) },
            contentAlignment = Alignment.Center
        ) {
            Text("主城", color = CivColors.BrightGold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }

        // 右上快捷圆钮：看洛阳
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-10).dp, y = 4.dp)
                .background(CivColors.IndigoPanelBot, RoundedCornerShape(10.dp))
                .border(1.dp, CivColors.BrassGold, RoundedCornerShape(10.dp))
                .clickable { onJumpTo(MapGenerator.LUOYANG_POS) }
                .padding(horizontal = 6.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("洛阳", color = CivColors.BrightGold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}
