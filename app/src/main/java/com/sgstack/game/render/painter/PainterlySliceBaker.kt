package com.sgstack.game.render.painter

import android.content.Context
import android.graphics.*
import com.sgstack.game.core.model.Faction
import com.sgstack.game.core.model.TroopType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class SliceUV(
    val u0: Float,
    val v0: Float,
    val u1: Float,
    val v1: Float
)

data class StackedAsset(
    val key: String,
    val slices: List<SliceUV>,
    val footprintScale: Float = 1.0f,
    val sliceHeightScale: Float = 0.036f
)

/**
 * 《文明 6》明快日光写实手绘风 · 高清抗锯齿精灵堆叠切片烘焙器。
 *
 * 与低分辨率像素方块完全不同：
 * - 单张 2048×2048 ARGB_8888 图集容纳上千层 64×64 抗锯齿手绘质感切片（GL_LINEAR 平滑采样）
 * - 使用矢量曲线、柔光径向渐变、秋色树冠（松柏/银杏金/枫叶红）、砖石肌理城墙、青瓦飞檐与中文阵营战旗
 * - 支持优先读取 app/src/main/assets/slices/<key>.png 外部高清切片条覆盖
 */
class PainterlySliceBaker(private val context: Context) {

    companion object {
        const val ATLAS_SIZE = 2048
        const val CELL_SIZE = 64
        const val CELLS_PER_ROW = ATLAS_SIZE / CELL_SIZE // 32
    }

    private var nextSlot = 0
    private val assets = HashMap<String, StackedAsset>(64)

    lateinit var atlasBitmap: Bitmap
        private set

    fun get(key: String): StackedAsset? = assets[key]

    fun bakeAll(): Bitmap {
        atlasBitmap = Bitmap.createBitmap(ATLAS_SIZE, ATLAS_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(atlasBitmap)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        nextSlot = 0
        assets.clear()

        // 1. 基础辅助图元（纯白柔边片、柔和地面阴影圆盘）
        bakeSingle(canvas, "white") { c, s ->
            val p = antiAliasPaint(Color.WHITE)
            c.drawRect(2f, 2f, s - 2f, s - 2f, p)
        }
        bakeSingle(canvas, "shadow") { c, s ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = RadialGradient(
                s * 0.5f, s * 0.5f, s * 0.46f,
                intArrayOf(0x66121A14, 0x38121A14, 0x00121A14),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(s * 0.5f, s * 0.5f, s * 0.46f, p)
        }

        // 2. 明快《文明 6》地表贴图（柔和自然纹理草坡、江河水波、官道、木桥、麦田泥土）
        bakeGroundTile(canvas, "ground_grass_a", 0xFF6B9446.toInt(), 0xFF7CA453.toInt(), 0xFF5A803B.toInt())
        bakeGroundTile(canvas, "ground_grass_b", 0xFF648C42.toInt(), 0xFF759E4E.toInt(), 0xFF537836.toInt())
        bakeGroundTile(canvas, "ground_farm", 0xFF8C8A44.toInt(), 0xFFA49F51.toInt(), 0xFF6D6C34.toInt())
        bakeGroundTile(canvas, "ground_rock", 0xFF6E7A65.toInt(), 0xFF818D76.toInt(), 0xFF586350.toInt())
        bakeWaterTile(canvas, "ground_water")
        bakeRoadTile(canvas, "ground_road")
        bakeBridgeTile(canvas, "ground_bridge")

        // 3. 喀斯特青山山岳（18 层圆润层叠山脊 + 翠绿山麓 + 淡灰峰顶）
        bakeMountain(canvas, "mountain", 18)

        // 4. 三种《文明 6》秋日林木（松柏深绿、银杏金黄、枫叶赤红，蓬松圆润树冠）
        bakeForest(canvas, "forest_0", 0xFF2B6135.toInt(), 0xFF3E7D44.toInt(), 0xFF62A458.toInt())
        bakeForest(canvas, "forest_1", 0xFF9C721E.toInt(), 0xFFCFA032.toInt(), 0xFFF2CF5E.toInt())
        bakeForest(canvas, "forest_2", 0xFF8C2D23.toInt(), 0xFFC24632.toInt(), 0xFFE6774C.toInt())

        // 5. 梯田麦浪农田、采石场、玄铁矿山、营帐、箭塔、江面帆船
        bakeFarm(canvas, "farm", 10)
        bakeQuarry(canvas, "quarry", 14)
        bakeIronMine(canvas, "iron_mine", 14)
        bakeCamp(canvas, "camp", 10)
        bakeWatchtower(canvas, "watchtower", 16)
        bakeSailboat(canvas, "sailboat", 10)

        // 6. 雄关要塞 & 阵营主城（4 阵营各自烘焙带真实汉字战旗的写实古建）
        for (faction in Faction.entries) {
            bakePass(canvas, "pass_${faction.name}", faction, 16)
            bakeMainCity(canvas, "city_${faction.name}", faction, 20)
            for (troop in TroopType.entries) {
                bakeArmyFormation(canvas, "army_${troop.name}_${faction.name}", troop, faction, 12)
            }
        }

        // 7. 中央司隶 · 洛阳皇城（24 层护城河金顶皇宫）
        bakeLuoyangCapital(canvas, "luoyang", 24)

        return atlasBitmap
    }

    private fun allocateSlot(canvas: Canvas, draw: (Canvas, Float) -> Unit): SliceUV {
        val slot = nextSlot++
        check(slot < CELLS_PER_ROW * CELLS_PER_ROW) { "图集槽位溢出: $slot" }
        val col = slot % CELLS_PER_ROW
        val row = slot / CELLS_PER_ROW
        val ox = (col * CELL_SIZE).toFloat()
        val oy = (row * CELL_SIZE).toFloat()

        canvas.save()
        canvas.translate(ox, oy)
        canvas.clipRect(0f, 0f, CELL_SIZE.toFloat(), CELL_SIZE.toFloat())
        draw(canvas, CELL_SIZE.toFloat())
        canvas.restore()

        // 向内微缩 0.75px 避免 GL_LINEAR 采样边缘渗色
        val pad = 0.75f / ATLAS_SIZE
        val u0 = ox / ATLAS_SIZE + pad
        val v0 = oy / ATLAS_SIZE + pad
        val u1 = (ox + CELL_SIZE) / ATLAS_SIZE - pad
        val v1 = (oy + CELL_SIZE) / ATLAS_SIZE - pad
        return SliceUV(u0, v0, u1, v1)
    }

    private fun bakeSingle(canvas: Canvas, key: String, draw: (Canvas, Float) -> Unit) {
        assets[key] = StackedAsset(key, listOf(allocateSlot(canvas, draw)))
    }

    private fun bakeStack(
        canvas: Canvas,
        key: String,
        layers: Int,
        footprintScale: Float = 1.0f,
        sliceHeightScale: Float = 0.036f,
        drawLayer: (Canvas, Float, Int, Int) -> Unit
    ) {
        // 如果 assets/slices/<key>.png 存在外部高清切片条，优先载入
        val external = tryLoadExternalStrip(canvas, key, footprintScale, sliceHeightScale)
        if (external != null) {
            assets[key] = external
            return
        }
        val list = ArrayList<SliceUV>(layers)
        for (z in 0 until layers) {
            list.add(allocateSlot(canvas) { c, s -> drawLayer(c, s, z, layers) })
        }
        assets[key] = StackedAsset(key, list, footprintScale, sliceHeightScale)
    }

    private fun tryLoadExternalStrip(
        canvas: Canvas,
        key: String,
        footprintScale: Float,
        sliceHeightScale: Float
    ): StackedAsset? {
        return runCatching {
            context.assets.open("slices/$key.png").use { stream ->
                val strip = BitmapFactory.decodeStream(stream) ?: return null
                val sliceW = strip.height
                if (sliceW <= 0 || strip.width < sliceW) return null
                val count = (strip.width / sliceW).coerceAtMost(32)
                val list = ArrayList<SliceUV>(count)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                for (i in 0 until count) {
                    val src = Rect(i * sliceW, 0, (i + 1) * sliceW, sliceW)
                    val dst = RectF(1f, 1f, CELL_SIZE - 1f, CELL_SIZE - 1f)
                    list.add(allocateSlot(canvas) { c, _ -> c.drawBitmap(strip, src, dst, paint) })
                }
                strip.recycle()
                StackedAsset(key, list, footprintScale, sliceHeightScale)
            }
        }.getOrNull()
    }

    private fun bakeGroundTile(canvas: Canvas, key: String, base: Int, light: Int, shade: Int) {
        bakeSingle(canvas, key) { c, s ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, s, s, light, base, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, s, s, p)
            // 柔和手绘草坡笔触斑点
            val dotP = antiAliasPaint(shade)
            dotP.alpha = 52
            c.drawOval(RectF(6f, 10f, 26f, 22f), dotP)
            c.drawOval(RectF(36f, 34f, 58f, 50f), dotP)
            val hiP = antiAliasPaint(0x40F5E8B5)
            c.drawOval(RectF(28f, 8f, 52f, 24f), hiP)
        }
    }

    private fun bakeWaterTile(canvas: Canvas, key: String) {
        bakeSingle(canvas, key) { c, s ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, s, s, 0xFF3E8EB5.toInt(), 0xFF286C94.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, s, s, p)
            val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x55BFE9FF
                style = Paint.Style.STROKE
                strokeWidth = 2.4f
                strokeCap = Paint.Cap.ROUND
            }
            c.drawArc(RectF(8f, 14f, 32f, 24f), 200f, 140f, false, wave)
            c.drawArc(RectF(28f, 38f, 54f, 48f), 200f, 140f, false, wave)
        }
    }

    private fun bakeRoadTile(canvas: Canvas, key: String) {
        bakeSingle(canvas, key) { c, s ->
            c.drawColor(0xFF6B9146.toInt())
            val road = antiAliasPaint(0xFFC4B084.toInt())
            c.drawRoundRect(RectF(20f, 0f, 44f, s), 6f, 6f, road)
            c.drawRoundRect(RectF(0f, 20f, s, 44f), 6f, 6f, road)
            val edge = antiAliasPaint(0x55755B34)
            c.drawCircle(27f, 28f, 2.5f, edge)
            c.drawCircle(38f, 36f, 2.2f, edge)
        }
    }

    private fun bakeBridgeTile(canvas: Canvas, key: String) {
        bakeSingle(canvas, key) { c, s ->
            c.drawColor(0xFF2F78A1.toInt())
            // 木桥板与两侧栏杆
            val deck = antiAliasPaint(0xFFA07042.toInt())
            c.drawRect(14f, 0f, 50f, s, deck)
            val plank = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF694423.toInt()
                strokeWidth = 1.6f
            }
            for (y in 4 until 64 step 8) {
                c.drawLine(15f, y.toFloat(), 49f, y.toFloat(), plank)
            }
            val rail = antiAliasPaint(0xFF543318.toInt())
            c.drawRect(13f, 0f, 17f, s, rail)
            c.drawRect(47f, 0f, 51f, s, rail)
        }
    }

    private fun bakeMountain(canvas: Canvas, key: String, layers: Int) {
        bakeStack(canvas, key, layers, footprintScale = 1.28f, sliceHeightScale = 0.045f) { c, s, z, h ->
            val t = z.toFloat() / (h - 1).coerceAtLeast(1)
            val baseCol = blendColor(0xFF4F7A44.toInt(), 0xFF9EA69E.toInt(), (t * 1.15f).coerceAtMost(1f))
            val hiCol = blendColor(0xFF7CA45E.toInt(), 0xFFDDE3DE.toInt(), t)
            // 主峰 + 侧峰柔边椭峰
            drawSoftPeak(c, s * 0.44f, s * 0.48f, (1f - t * 0.85f) * s * 0.36f, baseCol, hiCol)
            if (t < 0.78f) {
                val t2 = t / 0.78f
                drawSoftPeak(c, s * 0.68f, s * 0.62f, (1f - t2 * 0.85f) * s * 0.25f, baseCol, hiCol)
            }
        }
    }

    private fun drawSoftPeak(c: Canvas, cx: Float, cy: Float, radius: Float, dark: Int, light: Int) {
        if (radius < 2f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(
            cx - radius * 0.28f, cy - radius * 0.28f, radius * 1.15f,
            light, dark, Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, radius, p)
    }

    private fun bakeForest(canvas: Canvas, key: String, dark: Int, mid: Int, light: Int) {
        val trees = arrayOf(
            Triple(0.32f, 0.36f, 1.00f),
            Triple(0.68f, 0.40f, 0.88f),
            Triple(0.48f, 0.68f, 0.94f),
            Triple(0.24f, 0.66f, 0.72f)
        )
        bakeStack(canvas, key, 14, footprintScale = 1.12f, sliceHeightScale = 0.036f) { c, s, z, h ->
            val t = z.toFloat() / (h - 1)
            for ((tx, ty, size) in trees) {
                val cx = tx * s
                val cy = ty * s
                if (z < 3) {
                    c.drawCircle(cx, cy, 2.8f * size, antiAliasPaint(0xFF5E3A1E.toInt()))
                } else {
                    val crownT = ((z - 2).toFloat() / (h - 3)).coerceIn(0f, 1f)
                    val r = (1f - crownT * 0.78f) * 13.5f * size
                    val col = blendColor(dark, light, crownT)
                    val p = Paint(Paint.ANTI_ALIAS_FLAG)
                    p.shader = RadialGradient(cx - r * 0.25f, cy - r * 0.25f, r.coerceAtLeast(2f), light, col, Shader.TileMode.CLAMP)
                    c.drawCircle(cx, cy, r, p)
                    if (crownT < 0.6f) {
                        c.drawCircle(cx + r * 0.35f, cy + r * 0.15f, r * 0.62f, antiAliasPaint(mid))
                    }
                }
            }
        }
    }

    private fun bakeFarm(canvas: Canvas, key: String, layers: Int) {
        bakeStack(canvas, key, layers, footprintScale = 1.04f, sliceHeightScale = 0.032f) { c, s, z, _ ->
            if (z <= 2) {
                // 金黄麦浪田垄
                val wheat = antiAliasPaint(if (z == 2) 0xFFE8C14D.toInt() else 0xFFC29732.toInt())
                for (row in 0..4) {
                    val y = 9f + row * 10f
                    c.drawRoundRect(RectF(7f, y, 36f, y + 6.5f), 3f, 3f, wheat)
                }
            }
            // 右侧农舍与金黄茅草顶
            if (z in 0..5) {
                c.drawRoundRect(RectF(40f, 18f, 56f, 44f), 2f, 2f, antiAliasPaint(0xFFD9CBB0.toInt()))
                c.drawRect(40f, 18f, 43f, 44f, antiAliasPaint(0xFF8C6239.toInt()))
            } else if (z in 6..9) {
                val inset = (z - 6) * 2.2f
                c.drawRoundRect(
                    RectF(37f + inset, 15f + inset, 59f - inset, 47f - inset),
                    3f, 3f, antiAliasPaint(if (z >= 8) 0xFFD9A648.toInt() else 0xFFB07C2E.toInt())
                )
            }
        }
    }

    private fun bakeQuarry(canvas: Canvas, key: String, layers: Int) {
        bakeStack(canvas, key, layers, footprintScale = 1.12f, sliceHeightScale = 0.038f) { c, s, z, h ->
            val t = z.toFloat() / (h - 1)
            val r = (1f - t * 0.72f) * 22f
            val col = blendColor(0xFF7B7D78.toInt(), 0xFFD4D1C7.toInt(), t)
            c.drawRoundRect(RectF(s * 0.45f - r, s * 0.48f - r * 0.85f, s * 0.45f + r, s * 0.48f + r * 0.85f), 6f, 6f, antiAliasPaint(col))
            if (z < 6) {
                // 木质采石架
                c.drawRect(42f, 38f, 54f, 50f, antiAliasPaint(0xFF8C5D32.toInt()))
            }
        }
    }

    private fun bakeIronMine(canvas: Canvas, key: String, layers: Int) {
        bakeStack(canvas, key, layers, footprintScale = 1.12f, sliceHeightScale = 0.038f) { c, s, z, h ->
            val t = z.toFloat() / (h - 1)
            val r = (1f - t * 0.76f) * 21f
            drawSoftPeak(c, s * 0.44f, s * 0.46f, r, 0xFF3A4452.toInt(), 0xFF6B7D94.toInt())
            // 玄铁蓝灰矿脉与橘红冶铁炉火
            if (z in 2..7) {
                c.drawCircle(s * 0.36f, s * 0.42f, 3.5f, antiAliasPaint(0xFF69A8E3.toInt()))
            }
            if (z <= 8) {
                c.drawCircle(47f, 46f, (9f - z * 0.5f).coerceAtLeast(3f), antiAliasPaint(0xFF47494E.toInt()))
            }
            if (z in 8..11) {
                c.drawCircle(47f, 46f, 4.2f, antiAliasPaint(if (z > 9) 0xFFFDE047.toInt() else 0xFFF97316.toInt()))
            }
        }
    }

    private fun bakeCamp(canvas: Canvas, key: String, layers: Int) {
        bakeStack(canvas, key, layers, footprintScale = 0.96f, sliceHeightScale = 0.034f) { c, s, z, h ->
            val t = z.toFloat() / (h - 1)
            if (z < 4) {
                // 木栅栏
                val fence = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF7D5029.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                }
                c.drawRoundRect(RectF(8f, 8f, s - 8f, s - 8f), 6f, 6f, fence)
            }
            val r = (1f - t * 0.85f) * 16f
            drawSoftPeak(c, s * 0.5f, s * 0.5f, r, 0xFFC9BEA6.toInt(), 0xFFF5EFE0.toInt())
        }
    }

    private fun bakeWatchtower(canvas: Canvas, key: String, layers: Int) {
        bakeStack(canvas, key, layers, footprintScale = 0.92f, sliceHeightScale = 0.040f) { c, s, z, _ ->
            when {
                z < 10 -> {
                    val r = 13f - z * 0.35f
                    c.drawRoundRect(RectF(s * 0.5f - r, s * 0.5f - r, s * 0.5f + r, s * 0.5f + r), 3f, 3f, antiAliasPaint(0xFF8C867B.toInt()))
                }
                z < 13 -> c.drawRoundRect(RectF(18f, 18f, 46f, 46f), 3f, 3f, antiAliasPaint(0xFF8C3027.toInt()))
                else -> {
                    val inset = (z - 13) * 4f
                    c.drawRoundRect(RectF(14f + inset, 14f + inset, 50f - inset, 50f - inset), 3f, 3f, antiAliasPaint(0xFF34495E.toInt()))
                }
            }
        }
    }

    private fun bakeSailboat(canvas: Canvas, key: String, layers: Int) {
        bakeStack(canvas, key, layers, footprintScale = 0.70f, sliceHeightScale = 0.034f) { c, s, z, _ ->
            if (z <= 2) {
                c.drawOval(RectF(14f, 22f, 50f, 42f), antiAliasPaint(0xFF7B4D28.toInt()))
            } else {
                // 竖帆
                c.drawRect(30f, 20f, 34f, 44f, antiAliasPaint(0xFF5C3A1E.toInt()))
                val sailW = 14f - (z - 3) * 0.7f
                c.drawRoundRect(RectF(32f - sailW * 0.4f, 16f, 32f + sailW * 0.6f, 48f), 3f, 3f, antiAliasPaint(0xFFF4EAD2.toInt()))
            }
        }
    }

    private fun bakePass(canvas: Canvas, key: String, faction: Faction, layers: Int) {
        val roofCol = faction.roofColorHex.toInt()
        val priCol = faction.primaryColorHex.toInt()
        val banCol = faction.bannerColorHex.toInt()
        bakeStack(canvas, key, layers, footprintScale = 1.24f, sliceHeightScale = 0.042f) { c, s, z, _ ->
            // 两侧护关峭壁
            if (z < 11) {
                val r = 13f - z * 0.65f
                drawSoftPeak(c, 10f, s * 0.5f, r, 0xFF63685E.toInt(), 0xFF9EA398.toInt())
                drawSoftPeak(c, s - 10f, s * 0.5f, r, 0xFF63685E.toInt(), 0xFF9EA398.toInt())
            }
            // 中央灰石城关与青瓦城楼
            if (z < 8) {
                c.drawRect(12f, 20f, s - 12f, s - 20f, antiAliasPaint(0xFF9C968A.toInt()))
                if (z < 4) {
                    // 拱形门洞
                    c.drawRect(27f, 20f, 37f, s - 20f, antiAliasPaint(0xFF2B241E.toInt()))
                }
            } else if (z < 11) {
                c.drawRect(18f, 22f, s - 18f, s - 22f, antiAliasPaint(0xFF8C2A24.toInt()))
            } else {
                val inset = (z - 11) * 2.5f
                c.drawRoundRect(RectF(14f + inset, 18f + inset, s - 14f - inset, s - 18f - inset), 3f, 3f, antiAliasPaint(if (z == 15) 0xFFE6C87C.toInt() else roofCol))
            }
            // 城头阵营大旗
            if (z in 9..15) {
                drawMiniBanner(c, 46f, 24f, z - 9, banCol, priCol)
            }
        }
    }

    private fun bakeMainCity(canvas: Canvas, key: String, faction: Faction, layers: Int) {
        val roofCol = faction.roofColorHex.toInt()
        val priCol = faction.primaryColorHex.toInt()
        val banCol = faction.bannerColorHex.toInt()
        bakeStack(canvas, key, layers, footprintScale = 1.48f, sliceHeightScale = 0.040f) { c, s, z, _ ->
            // 1. 灰石城墙与内院（z = 0..7）
            if (z <= 1) {
                c.drawRoundRect(RectF(5f, 5f, s - 5f, s - 5f), 4f, 4f, antiAliasPaint(0xFF8B8477.toInt()))
            }
            if (z == 2) {
                // 城内石板广场
                c.drawRect(10f, 10f, s - 10f, s - 10f, antiAliasPaint(0xFFCBBFA8.toInt()))
            }
            if (z in 2..7) {
                val wallP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (z == 7) 0xFFB8B0A0.toInt() else 0xFF968E80.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = 6f
                }
                c.drawRect(8f, 8f, s - 8f, s - 8f, wallP)
                // 四角角楼
                val towerP = antiAliasPaint(0xFF7D766B.toInt())
                c.drawRect(5f, 5f, 14f, 14f, towerP)
                c.drawRect(s - 14f, 5f, s - 5f, 14f, towerP)
                c.drawRect(5f, s - 14f, 14f, s - 5f, towerP)
                c.drawRect(s - 14f, s - 14f, s - 5f, s - 5f, towerP)
                // 南门朱漆拱门
                if (z < 5) c.drawRect(28f, s - 12f, 36f, s - 4f, antiAliasPaint(0xFF2B1F1A.toInt()))
            }
            if (z in 8..9) {
                // 四角望楼深青飞檐顶
                val roofP = antiAliasPaint(roofCol)
                c.drawRoundRect(RectF(4f, 4f, 15f, 15f), 2f, 2f, roofP)
                c.drawRoundRect(RectF(s - 15f, 4f, s - 4f, 15f), 2f, 2f, roofP)
                c.drawRoundRect(RectF(4f, s - 15f, 15f, s - 4f), 2f, 2f, roofP)
                c.drawRoundRect(RectF(s - 15f, s - 15f, s - 4f, s - 4f), 2f, 2f, roofP)
                // 城门楼顶
                c.drawRoundRect(RectF(23f, s - 14f, 41f, s - 4f), 2f, 2f, roofP)
            }
            // 2. 中军主殿（z = 3..16）
            when {
                z in 3..4 -> c.drawRect(18f, 18f, s - 18f, s - 18f, antiAliasPaint(0xFFDED4C0.toInt()))
                z in 5..10 -> c.drawRect(20f, 20f, s - 20f, s - 20f, antiAliasPaint(0xFF942B24.toInt()))
                z in 11..16 -> {
                    val inset = (z - 11) * 2.4f
                    val col = if (z == 16) 0xFFE6C87C.toInt() else if (z % 2 == 0) priCol else roofCol
                    c.drawRoundRect(RectF(15f + inset, 15f + inset, s - 15f - inset, s - 15f - inset), 3f, 3f, antiAliasPaint(col))
                }
            }
            // 3. 飘扬阵营帅旗（z = 11..19）
            if (z in 11..19) {
                drawMiniBanner(c, 45f, 19f, z - 11, banCol, 0xFFF5D882.toInt())
            }
        }
    }

    private fun bakeLuoyangCapital(canvas: Canvas, key: String, layers: Int) {
        bakeStack(canvas, key, layers, footprintScale = 1.85f, sliceHeightScale = 0.042f) { c, s, z, _ ->
            if (z == 0) {
                // 护城碧水与四方白石桥
                c.drawRoundRect(RectF(1f, 1f, s - 1f, s - 1f), 6f, 6f, antiAliasPaint(0xFF2B76A3.toInt()))
                c.drawRect(27f, 1f, 37f, s - 1f, antiAliasPaint(0xFFDCD3C1.toInt()))
                c.drawRect(1f, 27f, s - 1f, 37f, antiAliasPaint(0xFFDCD3C1.toInt()))
            }
            if (z in 1..8) {
                val wallP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (z == 8) 0xFFD9CFBC.toInt() else 0xFFA39B8D.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = 5.5f
                }
                if (z == 2) c.drawRect(8f, 8f, s - 8f, s - 8f, antiAliasPaint(0xFFD8CEBC.toInt()))
                c.drawRect(7f, 7f, s - 7f, s - 7f, wallP)
            }
            // 汉白玉台基 + 朱红大殿 + 重檐琉璃金顶
            when {
                z in 3..5 -> c.drawRoundRect(RectF(15f, 15f, s - 15f, s - 15f), 3f, 3f, antiAliasPaint(0xFFEBE4D5.toInt()))
                z in 6..12 -> c.drawRect(18f, 18f, s - 18f, s - 18f, antiAliasPaint(0xFF9C2222.toInt()))
                z in 13..15 -> {
                    val inset = (z - 13) * 2.5f
                    c.drawRoundRect(RectF(13f + inset, 13f + inset, s - 13f - inset, s - 13f - inset), 3f, 3f, antiAliasPaint(0xFFD9A436.toInt()))
                }
                z in 16..18 -> c.drawRect(21f, 21f, s - 21f, s - 21f, antiAliasPaint(0xFFA62626.toInt()))
                z in 19..23 -> {
                    val inset = (z - 19) * 2.6f
                    c.drawRoundRect(RectF(16f + inset, 16f + inset, s - 16f - inset, s - 16f - inset), 3f, 3f, antiAliasPaint(if (z >= 22) 0xFFFCE28D.toInt() else 0xFFE6B640.toInt()))
                }
            }
        }
    }

    private fun bakeArmyFormation(canvas: Canvas, key: String, troop: TroopType, faction: Faction, layers: Int) {
        val pri = faction.primaryColorHex.toInt()
        val lit = faction.lightColorHex.toInt()
        val ban = faction.bannerColorHex.toInt()
        val spots = arrayOf(
            20f to 20f, 20f to 44f, 42f to 22f, 42f to 44f, 31f to 32f
        )
        bakeStack(canvas, key, layers, footprintScale = 0.94f, sliceHeightScale = 0.036f) { c, _, z, _ ->
            for ((x, y) in spots) {
                when (troop) {
                    TroopType.CAVALRY -> {
                        if (z <= 3) c.drawOval(RectF(x - 7f, y - 4f, x + 7f, y + 4f), antiAliasPaint(0xFF6E3F1E.toInt()))
                        if (z in 3..6) c.drawCircle(x, y, 4.4f, antiAliasPaint(pri))
                        if (z in 6..8) c.drawCircle(x, y, 3.3f, antiAliasPaint(if (z == 8) lit else 0xFFF0C69C.toInt()))
                        if (z == 5) c.drawLine(x + 2f, y + 2f, x + 13f, y + 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE2E8F0.toInt(); strokeWidth = 2f })
                    }
                    TroopType.SHIELD -> {
                        if (z <= 5) {
                            c.drawRoundRect(RectF(x + 3f, y - 5.5f, x + 7.5f, y + 5.5f), 2f, 2f, antiAliasPaint(0xFF475569.toInt()))
                            c.drawCircle(x - 1f, y, 4.2f, antiAliasPaint(pri))
                        }
                        if (z in 6..7) c.drawCircle(x - 1f, y, 3.2f, antiAliasPaint(0xFFDCE3EB.toInt()))
                    }
                    TroopType.ARCHER -> {
                        if (z <= 5) c.drawCircle(x, y, 4.0f, antiAliasPaint(pri))
                        if (z in 3..5) c.drawArc(RectF(x + 2f, y - 5f, x + 9f, y + 5f), -70f, 140f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC78836.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f })
                        if (z in 6..7) c.drawCircle(x, y, 3.0f, antiAliasPaint(0xFFF0C69C.toInt()))
                    }
                    TroopType.SPEAR -> {
                        if (z <= 5) c.drawCircle(x, y, 4.2f, antiAliasPaint(pri))
                        if (z in 6..7) c.drawCircle(x, y, 3.2f, antiAliasPaint(lit))
                        if (z in 3..9) {
                            val tipX = x + 3f + (z - 3) * 1.4f
                            c.drawCircle(tipX, y + 3f, 1.5f, antiAliasPaint(if (z >= 8) 0xFFF8FAFC.toInt() else 0xFF9C692A.toInt()))
                        }
                    }
                }
            }
            // 中军阵营帅旗
            if (z in 2..11) {
                drawMiniBanner(c, 28f, 32f, z - 2, ban, 0xFFF7DC88.toInt())
            }
        }
    }

    private fun drawMiniBanner(c: Canvas, poleX: Float, poleY: Float, localZ: Int, flagColor: Int, trimColor: Int) {
        c.drawCircle(poleX, poleY, 1.6f, antiAliasPaint(0xFFF3EBDC.toInt()))
        if (localZ >= 4) {
            val wave = sin(localZ * 0.8f) * 1.4f
            c.drawRoundRect(
                RectF(poleX - 11f, poleY - 2f + wave, poleX, poleY + 2.5f + wave),
                1.5f, 1.5f, antiAliasPaint(flagColor)
            )
            c.drawCircle(poleX - 5.5f, poleY + wave, 1.4f, antiAliasPaint(trimColor))
        }
    }

    private fun antiAliasPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    private fun blendColor(c1: Int, c2: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * k).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * k).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * k).toInt()
        return Color.rgb(r, g, b)
    }
}
