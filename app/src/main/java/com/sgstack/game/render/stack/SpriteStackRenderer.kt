package com.sgstack.game.render.stack

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.sgstack.game.core.engine.GameWorld
import com.sgstack.game.core.model.*
import com.sgstack.game.render.painter.PainterlySliceBaker
import com.sgstack.game.render.painter.SliceUV
import com.sgstack.game.render.painter.StackedAsset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * OpenGL ES 2.0 高清平滑写实精灵堆叠批处理渲染器：
 * - 单张 2048×2048 GL_LINEAR 图集零切换合批，锁定 60 FPS
 * - 4 遍管线：日光地表与领地边界 → 发光行军光路与柔和投影 → 深度排序多层切片 → 战局高亮
 */
class SpriteStackRenderer(
    private val context: Context,
    private val world: GameWorld,
    private val onCameraChanged: (Float, Float, Float) -> Unit
) : GLSurfaceView.Renderer {

    companion object {
        private const val MAX_QUADS = 5000
        private const val FLOATS_PER_VERTEX = 9 // x, y, u, v, r, g, b, a, heightRatio
        private const val VERTS_PER_QUAD = 4
        private const val INDICES_PER_QUAD = 6
    }

    val camera = IsoStackCamera()

    @Volatile
    var autoOrbitDemo: Boolean = true

    private lateinit var baker: PainterlySliceBaker
    private var programId = 0
    private var textureId = 0

    private var uProjectionLoc = 0
    private var uTextureLoc = 0
    private var uSunTintLoc = 0
    private var aPositionLoc = 0
    private var aTexCoordLoc = 0
    private var aColorLoc = 0
    private var aHeightLoc = 0

    private val projectionMatrix = FloatArray(16)
    private val vertexData = FloatArray(MAX_QUADS * VERTS_PER_QUAD * FLOATS_PER_VERTEX)
    private var vertexFloatCount = 0
    private var quadCount = 0

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(vertexData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private val indexBuffer: ShortBuffer = ByteBuffer
        .allocateDirect(MAX_QUADS * INDICES_PER_QUAD * 2)
        .order(ByteOrder.nativeOrder())
        .asShortBuffer()
        .apply {
            val indices = ShortArray(MAX_QUADS * INDICES_PER_QUAD)
            var vi = 0
            for (i in 0 until MAX_QUADS) {
                val base = i * 6
                indices[base] = vi.toShort()
                indices[base + 1] = (vi + 1).toShort()
                indices[base + 2] = (vi + 2).toShort()
                indices[base + 3] = vi.toShort()
                indices[base + 4] = (vi + 2).toShort()
                indices[base + 5] = (vi + 3).toShort()
                vi += 4
            }
            put(indices)
            position(0)
        }

    private var frameClockSec = 0f
    private var lastFrameNanos = System.nanoTime()

    private data class DepthDrawable(
        val depth: Float,
        val draw: () -> Unit
    )

    private val depthList = ArrayList<DepthDrawable>(512)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // 明快《文明 6》暖阳天际青绿底色
        GLES20.glClearColor(0.24f, 0.36f, 0.31f, 1.0f)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)

        programId = StackShaders.compileProgram()
        uProjectionLoc = GLES20.glGetUniformLocation(programId, "uProjection")
        uTextureLoc = GLES20.glGetUniformLocation(programId, "uTexture")
        uSunTintLoc = GLES20.glGetUniformLocation(programId, "uSunTint")
        aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition")
        aTexCoordLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
        aColorLoc = GLES20.glGetAttribLocation(programId, "aColor")
        aHeightLoc = GLES20.glGetAttribLocation(programId, "aHeightRatio")

        baker = PainterlySliceBaker(context)
        val atlas = baker.bakeAll()
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        // GL_LINEAR 平滑过滤：确保写实手绘切片丝滑细腻，彻底无像素锯齿
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, atlas, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        camera.viewportWidth = width.toFloat().coerceAtLeast(1f)
        camera.viewportHeight = height.toFloat().coerceAtLeast(1f)
        Matrix.orthoM(projectionMatrix, 0, 0f, camera.viewportWidth, camera.viewportHeight, 0f, -1f, 1f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrameNanos = now
        frameClockSec += dt

        if (autoOrbitDemo) {
            camera.rotateBy(dt * 0.16f)
        }

        val snap = world.getRenderSnapshot()
        if (snap.tiles.isEmpty()) return

        onCameraChanged(camera.camX, camera.camY, camera.yawRad)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(programId)
        GLES20.glUniformMatrix4fv(uProjectionLoc, 1, false, projectionMatrix, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glUniform1i(uTextureLoc, 0)

        // 明快《文明 6》暖阳日光色温（微微呼吸律动，始终通透明亮）
        val sunPulse = 0.5f + 0.5f * sin(snap.dayTimePhase * PI.toFloat() * 2f)
        GLES20.glUniform3f(
            uSunTintLoc,
            1.02f + sunPulse * 0.04f,
            0.99f + sunPulse * 0.02f,
            0.93f + (1f - sunPulse) * 0.05f
        )

        val bounds = camera.visibleTileBounds(snap.mapWidth, snap.mapHeight)
        val whiteUv = baker.get("white")!!.slices[0]
        val shadowUv = baker.get("shadow")!!.slices[0]
        val pitch = camera.pitchSquash
        val yaw = camera.yawRad
        val tileSize = camera.zoom

        depthList.clear()

        // ==================== PASS 1: 明快日光地表 + 阵营领地边界 ====================
        for (y in bounds.minY..bounds.maxY) {
            for (x in bounds.minX..bounds.maxX) {
                val tile = snap.tiles[y * snap.mapWidth + x]
                val p = camera.worldToScreen(x.toFloat(), y.toFloat())
                val groundKey = when (tile.type) {
                    TileType.WATER -> "ground_water"
                    TileType.ROAD -> "ground_road"
                    TileType.BRIDGE -> "ground_bridge"
                    TileType.FARM -> "ground_farm"
                    TileType.QUARRY, TileType.IRON_MINE -> "ground_rock"
                    else -> if ((x + y) % 2 == 0) "ground_grass_a" else "ground_grass_b"
                }
                val uv = baker.get(groundKey)!!.slices[0]
                pushProjectedQuad(p.sx, p.sy, tileSize * 1.018f, tileSize * 1.018f, yaw, pitch, uv, 1f, 1f, 1f, 1f, 0.6f)

                // 阵营归属柔和光带边框
                if (tile.owner != Faction.NEUTRAL) {
                    val (r, g, b) = colorToRgb(tile.owner.bannerColorHex)
                    pushProjectedBorder(p.sx, p.sy, tileSize * 0.94f, yaw, pitch, whiteUv, r, g, b, 0.72f, 3.2f)
                }

                // 选中地块暖金脉动高亮框
                if (snap.selectedPos == tile.pos) {
                    val pulse = 0.65f + 0.35f * sin(frameClockSec * 5.5f)
                    pushProjectedQuad(p.sx, p.sy, tileSize * 0.92f, tileSize * 0.92f, yaw, pitch, whiteUv, 0.96f, 0.84f, 0.45f, 0.22f * pulse, 1f)
                    pushProjectedBorder(p.sx, p.sy, tileSize * 0.96f, yaw, pitch, whiteUv, 0.98f, 0.85f, 0.44f, pulse, 4.5f)
                }

                // 收集 Pass 3 立体精灵堆叠对象
                val propAsset = assetForTile(tile)
                if (propAsset != null) {
                    depthList.add(DepthDrawable(p.depth) {
                        drawStackedAsset(propAsset, p.sx, p.sy, yaw, 0f, pitch, shadowUv)
                    })
                }
                // 江面点缀行船帆影
                if (tile.type == TileType.WATER && (x * 7 + y * 13) % 11 == 0) {
                    val boat = baker.get("sailboat")!!
                    val drift = sin(frameClockSec * 1.1f + x) * 0.14f
                    val bp = camera.worldToScreen(x + drift, y.toFloat())
                    depthList.add(DepthDrawable(bp.depth + 0.5f) {
                        drawStackedAsset(boat, bp.sx, bp.sy, yaw, 0.4f, pitch, shadowUv)
                    })
                }
            }
        }

        // ==================== PASS 2: 发光行军路线（复刻《文明 6》参考图金蓝光带） ====================
        for (march in snap.marches) {
            val (r, g, b) = if (march.faction == snap.playerFaction) {
                Triple(0.98f, 0.86f, 0.45f) // 玩家暖金发光路线
            } else {
                colorToRgb(march.faction.lightColorHex)
            }
            for (i in march.currentSegment until march.path.size - 1) {
                val a = march.path[i]
                val bPos = march.path[i + 1]
                val pa = camera.worldToScreen(a.x.toFloat(), a.y.toFloat())
                val pb = camera.worldToScreen(bPos.x.toFloat(), bPos.y.toFloat())
                pushGlowingSegment(pa.sx, pa.sy, pb.sx, pb.sy, whiteUv, r, g, b)
            }

            // 将行军军阵加入深度排序列表
            val mp = camera.worldToScreen(march.worldX, march.worldY)
            val armyKey = "army_${march.troopType.name}_${march.faction.name}"
            val armyAsset = baker.get(armyKey)
            if (armyAsset != null) {
                val bob = abs(sin(frameClockSec * 7.5f)) * (camera.zoom * 0.045f)
                depthList.add(DepthDrawable(mp.depth + 2.5f) {
                    drawStackedAsset(armyAsset, mp.sx, mp.sy - bob, yaw, march.facingRad, pitch, shadowUv)
                })
            }
        }

        // ==================== PASS 3: 深度排序（远→近）多层精灵堆叠绘制 ====================
        depthList.sortBy { it.depth }
        for (i in depthList.indices) {
            depthList[i].draw()
        }

        flushBatch()
    }

    private fun assetForTile(tile: MapTile): StackedAsset? {
        if (tile.structure == FieldStructure.CAMP) return baker.get("camp")
        if (tile.structure == FieldStructure.WATCHTOWER) return baker.get("watchtower")
        return when (tile.type) {
            TileType.MOUNTAIN -> baker.get("mountain")
            TileType.FOREST -> baker.get("forest_${tile.treeVariant.coerceIn(0, 2)}")
            TileType.FARM -> baker.get("farm")
            TileType.QUARRY -> baker.get("quarry")
            TileType.IRON_MINE -> baker.get("iron_mine")
            TileType.PASS -> baker.get("pass_${tile.owner.name}")
            TileType.CITY -> baker.get("city_${tile.owner.name}")
            TileType.LUOYANG -> baker.get("luoyang")
            else -> null
        }
    }

    private fun drawStackedAsset(
        asset: StackedAsset,
        sx: Float,
        sy: Float,
        camYaw: Float,
        localRot: Float,
        pitch: Float,
        shadowUv: SliceUV
    ) {
        val sizePx = camera.zoom * asset.footprintScale
        val stepPx = camera.sliceStepPx(asset.sliceHeightScale)
        val angle = camYaw + localRot

        // 柔和日光地面投影
        pushProjectedQuad(
            cx = sx + stepPx * 2.8f,
            cy = sy + stepPx * 1.4f,
            w = sizePx * 0.96f,
            h = sizePx * 0.96f,
            angleRad = angle,
            pitch = pitch,
            uv = shadowUv,
            r = 1f, g = 1f, b = 1f, a = 0.72f,
            heightRatio = 0.0f
        )

        val count = asset.slices.size
        val denom = (count - 1).coerceAtLeast(1).toFloat()
        for (z in 0 until count) {
            val hRatio = z / denom
            pushProjectedQuad(
                cx = sx,
                cy = sy - z * stepPx,
                w = sizePx,
                h = sizePx,
                angleRad = angle,
                pitch = pitch,
                uv = asset.slices[z],
                r = 1f, g = 1f, b = 1f, a = 1f,
                heightRatio = hRatio
            )
        }
    }

    private fun pushProjectedBorder(
        cx: Float,
        cy: Float,
        size: Float,
        angleRad: Float,
        pitch: Float,
        whiteUv: SliceUV,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        thickness: Float
    ) {
        val half = size * 0.5f
        val c = cos(angleRad)
        val s = sin(angleRad)
        fun corner(lx: Float, ly: Float): Pair<Float, Float> {
            val rx = lx * c - ly * s
            val ry = (lx * s + ly * c) * pitch
            return (cx + rx) to (cy + ry)
        }
        val p0 = corner(-half, -half)
        val p1 = corner(half, -half)
        val p2 = corner(half, half)
        val p3 = corner(-half, half)
        pushLine(p0.first, p0.second, p1.first, p1.second, thickness, whiteUv, r, g, b, a)
        pushLine(p1.first, p1.second, p2.first, p2.second, thickness, whiteUv, r, g, b, a)
        pushLine(p2.first, p2.second, p3.first, p3.second, thickness, whiteUv, r, g, b, a)
        pushLine(p3.first, p3.second, p0.first, p0.second, thickness, whiteUv, r, g, b, a)
    }

    private fun pushGlowingSegment(
        x0: Float, y0: Float, x1: Float, y1: Float,
        whiteUv: SliceUV, r: Float, g: Float, b: Float
    ) {
        // 外层柔和光晕 + 内层高亮路线
        pushLine(x0, y0, x1, y1, 9f, whiteUv, r, g, b, 0.28f)
        pushLine(x0, y0, x1, y1, 4f, whiteUv, 1f, 0.96f, 0.82f, 0.88f)
    }

    private fun pushLine(
        x0: Float, y0: Float, x1: Float, y1: Float,
        thickness: Float, uv: SliceUV,
        r: Float, g: Float, b: Float, a: Float
    ) {
        val dx = x1 - x0
        val dy = y1 - y0
        val len = hypot(dx, dy)
        if (len < 0.5f) return
        val nx = -dy / len * (thickness * 0.5f)
        val ny = dx / len * (thickness * 0.5f)
        pushRawQuad(
            x0 + nx, y0 + ny,
            x1 + nx, y1 + ny,
            x1 - nx, y1 - ny,
            x0 - nx, y0 - ny,
            uv, r, g, b, a, 1.0f
        )
    }

    private fun pushProjectedQuad(
        cx: Float, cy: Float, w: Float, h: Float,
        angleRad: Float, pitch: Float, uv: SliceUV,
        r: Float, g: Float, b: Float, a: Float, heightRatio: Float
    ) {
        val hw = w * 0.5f
        val hh = h * 0.5f
        val c = cos(angleRad)
        val s = sin(angleRad)

        val x0 = cx + (-hw * c - -hh * s)
        val y0 = cy + (-hw * s + -hh * c) * pitch

        val x1 = cx + (hw * c - -hh * s)
        val y1 = cy + (hw * s + -hh * c) * pitch

        val x2 = cx + (hw * c - hh * s)
        val y2 = cy + (hw * s + hh * c) * pitch

        val x3 = cx + (-hw * c - hh * s)
        val y3 = cy + (-hw * s + hh * c) * pitch

        pushRawQuad(x0, y0, x1, y1, x2, y2, x3, y3, uv, r, g, b, a, heightRatio)
    }

    private fun pushRawQuad(
        x0: Float, y0: Float, x1: Float, y1: Float,
        x2: Float, y2: Float, x3: Float, y3: Float,
        uv: SliceUV, r: Float, g: Float, b: Float, a: Float, hRatio: Float
    ) {
        if (quadCount >= MAX_QUADS) flushBatch()
        var idx = vertexFloatCount
        // v0 (top-left)
        vertexData[idx++] = x0; vertexData[idx++] = y0; vertexData[idx++] = uv.u0; vertexData[idx++] = uv.v0
        vertexData[idx++] = r; vertexData[idx++] = g; vertexData[idx++] = b; vertexData[idx++] = a; vertexData[idx++] = hRatio
        // v1 (top-right)
        vertexData[idx++] = x1; vertexData[idx++] = y1; vertexData[idx++] = uv.u1; vertexData[idx++] = uv.v0
        vertexData[idx++] = r; vertexData[idx++] = g; vertexData[idx++] = b; vertexData[idx++] = a; vertexData[idx++] = hRatio
        // v2 (bottom-right)
        vertexData[idx++] = x2; vertexData[idx++] = y2; vertexData[idx++] = uv.u1; vertexData[idx++] = uv.v1
        vertexData[idx++] = r; vertexData[idx++] = g; vertexData[idx++] = b; vertexData[idx++] = a; vertexData[idx++] = hRatio
        // v3 (bottom-left)
        vertexData[idx++] = x3; vertexData[idx++] = y3; vertexData[idx++] = uv.u0; vertexData[idx++] = uv.v1
        vertexData[idx++] = r; vertexData[idx++] = g; vertexData[idx++] = b; vertexData[idx++] = a; vertexData[idx++] = hRatio

        vertexFloatCount = idx
        quadCount++
    }

    private fun flushBatch() {
        if (quadCount == 0) return
        vertexBuffer.clear()
        vertexBuffer.put(vertexData, 0, vertexFloatCount)
        vertexBuffer.position(0)

        val stride = FLOATS_PER_VERTEX * 4
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glEnableVertexAttribArray(aTexCoordLoc)
        GLES20.glEnableVertexAttribArray(aColorLoc)
        GLES20.glEnableVertexAttribArray(aHeightLoc)

        vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, stride, vertexBuffer)
        vertexBuffer.position(2)
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, stride, vertexBuffer)
        vertexBuffer.position(4)
        GLES20.glVertexAttribPointer(aColorLoc, 4, GLES20.GL_FLOAT, false, stride, vertexBuffer)
        vertexBuffer.position(8)
        GLES20.glVertexAttribPointer(aHeightLoc, 1, GLES20.GL_FLOAT, false, stride, vertexBuffer)

        GLES20.glDrawElements(GLES20.GL_TRIANGLES, quadCount * INDICES_PER_QUAD, GLES20.GL_UNSIGNED_SHORT, indexBuffer)

        quadCount = 0
        vertexFloatCount = 0
    }

    private fun colorToRgb(hex: Long): Triple<Float, Float, Float> {
        val r = ((hex shr 16) and 0xFF) / 255f
        val g = ((hex shr 8) and 0xFF) / 255f
        val b = (hex and 0xFF) / 255f
        return Triple(r, g, b)
    }
}
