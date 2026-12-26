package com.sgstack.game.render.stack

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import com.sgstack.game.core.engine.GameWorld
import com.sgstack.game.core.model.GridPos
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * 支持单指平移、双指捏合缩放、双指 360° 扭转旋转及精准点选地块的 OpenGL 沙盘视图。
 */
@SuppressLint("ViewConstructor")
class MapGLSurfaceView(
    context: Context,
    private val world: GameWorld,
    private val onTileTapped: (GridPos) -> Unit,
    onCameraChanged: (Float, Float, Float) -> Unit
) : GLSurfaceView(context) {

    val mapRenderer: SpriteStackRenderer

    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var totalMove = 0f
    private var isMultiTouch = false
    private var prevSpan = 0f
    private var prevAngle = 0f

    init {
        setEGLContextClientVersion(2)
        mapRenderer = SpriteStackRenderer(context, world, onCameraChanged)
        setRenderer(mapRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun focusOnTile(pos: GridPos) {
        queueEvent {
            val snap = world.getRenderSnapshot()
            mapRenderer.camera.focusOn(pos.x.toFloat(), pos.y.toFloat(), snap.mapWidth, snap.mapHeight)
        }
    }

    fun rotateByDegrees(deg: Float) {
        queueEvent {
            mapRenderer.camera.rotateBy(Math.toRadians(deg.toDouble()).toFloat())
        }
    }

    fun resetNorth() {
        queueEvent {
            mapRenderer.camera.yawRad = 0.56f
        }
    }

    fun setDemoOrbit(enabled: Boolean) {
        mapRenderer.autoOrbitDemo = enabled
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val snap = world.getRenderSnapshot()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                totalMove = 0f
                isMultiTouch = false
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    isMultiTouch = true
                    prevSpan = span(event)
                    prevAngle = angle(event)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    isMultiTouch = true
                    val curSpan = span(event)
                    val curAngle = angle(event)
                    if (prevSpan > 20f && curSpan > 20f) {
                        val zoomFactor = (curSpan / prevSpan).coerceIn(0.85f, 1.18f)
                        val deltaAngle = normalizeDeltaAngle(curAngle - prevAngle)
                        queueEvent {
                            mapRenderer.camera.zoomBy(zoomFactor)
                            mapRenderer.camera.rotateBy(deltaAngle)
                        }
                    }
                    prevSpan = curSpan
                    prevAngle = curAngle
                } else if (!isMultiTouch) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    totalMove += hypot(dx, dy)
                    lastX = event.x
                    lastY = event.y
                    queueEvent {
                        mapRenderer.camera.panByScreenDelta(dx, dy, snap.mapWidth, snap.mapHeight)
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.pointerCount <= 2) {
                    val remainingIdx = if (event.actionIndex == 0) 1 else 0
                    if (remainingIdx < event.pointerCount) {
                        lastX = event.getX(remainingIdx)
                        lastY = event.getY(remainingIdx)
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (!isMultiTouch && totalMove < 22f) {
                    val tapX = event.x
                    val tapY = event.y
                    queueEvent {
                        val (gx, gy) = mapRenderer.camera.screenToTileCoords(tapX, tapY)
                        if (gx in 0 until snap.mapWidth && gy in 0 until snap.mapHeight) {
                            post { onTileTapped(GridPos(gx, gy)) }
                        }
                    }
                }
                isMultiTouch = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun span(e: MotionEvent): Float =
        hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

    private fun angle(e: MotionEvent): Float =
        atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0))

    private fun normalizeDeltaAngle(d: Float): Float {
        var out = d
        while (out > Math.PI) out -= (2.0 * Math.PI).toFloat()
        while (out < -Math.PI) out += (2.0 * Math.PI).toFloat()
        return out.coerceIn(-0.25f, 0.25f)
    }
}
