package com.sgstack.game

import com.sgstack.game.render.stack.IsoStackCamera
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class IsoStackCameraTest {

    @Test
    fun worldToScreenAndInversePickingMatchAcross360Degrees() {
        val cam = IsoStackCamera(
            camX = 24f,
            camY = 24f,
            zoom = 96f,
            pitchSquash = 0.58f,
            viewportWidth = 1920f,
            viewportHeight = 1080f
        )

        val testAnglesDeg = listOf(0f, 32f, 90f, 145f, 210f, 315f)
        val testPoints = listOf(24f to 24f, 18.25f to 27.5f, 30.1f to 19.8f, 22f to 20f)

        for (deg in testAnglesDeg) {
            cam.yawRad = (deg * PI / 180.0).toFloat()
            for ((wx, wy) in testPoints) {
                val projected = cam.worldToScreen(wx, wy, heightOffsetPx = 0f)
                val recovered = cam.screenToWorld(projected.sx, projected.sy)
                assertTrue(
                    "角度 ${deg}° 下 X 坐标反算误差过大: expected=$wx actual=${recovered.wx}",
                    abs(wx - recovered.wx) < 1e-3f
                )
                assertTrue(
                    "角度 ${deg}° 下 Y 坐标反算误差过大: expected=$wy actual=${recovered.wy}",
                    abs(wy - recovered.wy) < 1e-3f
                )
            }
        }
    }

    @Test
    fun screenToTileCoordsPicksExactGridCell() {
        val cam = IsoStackCamera(camX = 24f, camY = 24f, yawRad = 1.23f, zoom = 110f)
        val projected = cam.worldToScreen(26f, 22f)
        val (gx, gy) = cam.screenToTileCoords(projected.sx, projected.sy)
        assertEquals(26, gx)
        assertEquals(22, gy)
    }

    @Test
    fun visibleTileBoundsStayWithinMapLimits() {
        val cam = IsoStackCamera(camX = 2f, camY = 2f, zoom = 100f)
        val b = cam.visibleTileBounds(48, 48)
        assertTrue(b.minX >= 0 && b.maxX < 48)
        assertTrue(b.minY >= 0 && b.maxY < 48)
        assertTrue(b.minX <= b.maxX && b.minY <= b.maxY)
    }
}
