package com.sgstack.game.render.stack

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class ProjectedPoint(
    val sx: Float,
    val sy: Float,
    val depth: Float
)

data class WorldPoint(
    val wx: Float,
    val wy: Float
)

data class TileBounds(
    val minX: Int,
    val maxX: Int,
    val minY: Int,
    val maxY: Int
)

/**
 * 2.5D 写实精灵堆叠沙盘相机（纯 Kotlin 数学实现，便于单测验证 360° 旋转反算精度）：
 * - 世界坐标 (wx, wy) 以“地块中心”为单位（如 (24f, 24f) 为洛阳中心）
 * - 支持 360° 自由旋转 yawRad、缩放 zoom（每格像素宽）及俯仰压缩比 pitchSquash
 */
class IsoStackCamera(
    var camX: Float = 24f,
    var camY: Float = 24f,
    var yawRad: Float = 0.56f, // ~32° 经典《文明 6》俯瞰偏角
    var zoom: Float = 96f,     // 每块地块屏幕基准像素尺寸
    var pitchSquash: Float = 0.58f,
    var viewportWidth: Float = 1920f,
    var viewportHeight: Float = 1080f
) {
    companion object {
        const val MIN_ZOOM = 46f
        const val MAX_ZOOM = 168f
    }

    /**
     * 每上升 1 层切片在屏幕 Y 轴上移的像素系数（基于俯仰角的真实正交投影分量）。
     */
    fun sliceStepPx(sliceScale: Float = 0.036f): Float =
        zoom * sliceScale * sqrt((1f - pitchSquash * pitchSquash).coerceAtLeast(0.1f))

    fun worldToScreen(wx: Float, wy: Float, heightOffsetPx: Float = 0f): ProjectedPoint {
        val dx = (wx - camX) * zoom
        val dy = (wy - camY) * zoom
        val c = cos(yawRad)
        val s = sin(yawRad)
        val rx = dx * c - dy * s
        val ry = dx * s + dy * c
        val sx = viewportWidth * 0.5f + rx
        val sy = viewportHeight * 0.5f + ry * pitchSquash - heightOffsetPx
        return ProjectedPoint(sx, sy, ry)
    }

    /**
     * 精确反向投影：将屏幕点击坐标 (sx, sy) 反算回地表世界坐标 (wx, wy)。
     */
    fun screenToWorld(sx: Float, sy: Float): WorldPoint {
        val rx = sx - viewportWidth * 0.5f
        val ry = (sy - viewportHeight * 0.5f) / pitchSquash
        val c = cos(-yawRad)
        val s = sin(-yawRad)
        val dx = (rx * c - ry * s) / zoom
        val dy = (rx * s + ry * c) / zoom
        return WorldPoint(camX + dx, camY + dy)
    }

    fun screenToTileCoords(sx: Float, sy: Float): Pair<Int, Int> {
        val wp = screenToWorld(sx, sy)
        return floor(wp.wx + 0.5f).toInt() to floor(wp.wy + 0.5f).toInt()
    }

    /**
     * 按当前旋转视角将手指屏幕拖拽偏移转为世界平移。
     */
    fun panByScreenDelta(dxPx: Float, dyPx: Float, mapWidth: Int, mapHeight: Int) {
        val rx = -dxPx
        val ry = -dyPx / pitchSquash
        val c = cos(-yawRad)
        val s = sin(-yawRad)
        val dWx = (rx * c - ry * s) / zoom
        val dWy = (rx * s + ry * c) / zoom
        camX = (camX + dWx).coerceIn(1f, (mapWidth - 2).toFloat())
        camY = (camY + dWy).coerceIn(1f, (mapHeight - 2).toFloat())
    }

    fun zoomBy(factor: Float) {
        zoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    fun rotateBy(deltaRad: Float) {
        val twoPi = (PI * 2.0).toFloat()
        yawRad = ((yawRad + deltaRad) % twoPi + twoPi) % twoPi
    }

    fun focusOn(wx: Float, wy: Float, mapWidth: Int, mapHeight: Int) {
        camX = wx.coerceIn(1f, (mapWidth - 2).toFloat())
        camY = wy.coerceIn(1f, (mapHeight - 2).toFloat())
    }

    /**
     * 视锥裁剪：根据视口四角反算当前可见的地块范围，外扩 3 格以覆盖高层建筑与山岳。
     */
    fun visibleTileBounds(mapWidth: Int, mapHeight: Int): TileBounds {
        val corners = arrayOf(
            screenToWorld(0f, 0f),
            screenToWorld(viewportWidth, 0f),
            screenToWorld(0f, viewportHeight),
            screenToWorld(viewportWidth, viewportHeight)
        )
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in corners) {
            minX = min(minX, p.wx)
            maxX = max(maxX, p.wx)
            minY = min(minY, p.wy)
            maxY = max(maxY, p.wy)
        }
        return TileBounds(
            minX = (floor(minX).toInt() - 3).coerceIn(0, mapWidth - 1),
            maxX = (floor(maxX).toInt() + 3).coerceIn(0, mapWidth - 1),
            minY = (floor(minY).toInt() - 3).coerceIn(0, mapHeight - 1),
            maxY = (floor(maxY).toInt() + 4).coerceIn(0, mapHeight - 1)
        )
    }
}
