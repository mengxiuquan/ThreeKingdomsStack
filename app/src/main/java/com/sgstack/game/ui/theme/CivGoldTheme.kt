package com.sgstack.game.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sgstack.game.core.model.Faction
import com.sgstack.game.core.model.GeneralTemplate

/**
 * 精准对齐《文明 6》× 三国写实参考图的深靛青鎏金视觉配色体系。
 */
object CivColors {
    val IndigoPanelTop = Color(0xEB1C2E40)
    val IndigoPanelBot = Color(0xF5111E2B)
    val IndigoCard = Color(0xFF1E3245)
    val IndigoDeep = Color(0xFF0E1823)

    val BrassGold = Color(0xFFC9A45C)
    val BrassGoldSoft = Color(0x88C9A45C)
    val BrightGold = Color(0xFFF5DA8C)

    val WarmGoldBtnTop = Color(0xFFE4AA44)
    val WarmGoldBtnBot = Color(0xFFAA6F1B)

    val SteelBtnTop = Color(0xFF335270)
    val SteelBtnBot = Color(0xFF1F364D)

    val CrimsonBtnTop = Color(0xFFB83834)
    val CrimsonBtnBot = Color(0xFF7D1F1D)

    val JadeGreen = Color(0xFF56CC8E)
    val CrimsonLight = Color(0xFFF07B73)
    val IvoryText = Color(0xFFF6F1E5)
    val MutedSlate = Color(0xFFA7B8C9)
}

private val CivDarkScheme = darkColorScheme(
    primary = CivColors.BrassGold,
    onPrimary = Color(0xFF1A1408),
    secondary = CivColors.SteelBtnTop,
    background = CivColors.IndigoDeep,
    surface = CivColors.IndigoCard,
    onBackground = CivColors.IvoryText,
    onSurface = CivColors.IvoryText
)

@Composable
fun CivGoldTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CivDarkScheme,
        content = content
    )
}

fun factionColor(faction: Faction): Color = Color(faction.bannerColorHex)

fun formatCompactNumber(v: Long): String = when {
    v >= 1_000_000 -> String.format("%.1fM", v / 1_000_000.0)
    v >= 10_000 -> String.format("%.1f万", v / 10_000.0)
    else -> v.toString()
}

fun formatCountdown(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    val m = s / 60
    val r = s % 60
    return String.format("%02d:%02d", m, r)
}

object AssetBitmapCache {
    private val cache = HashMap<String, ImageBitmap?>()

    fun load(context: Context, assetPath: String?): ImageBitmap? {
        if (assetPath.isNullOrBlank()) return null
        if (cache.containsKey(assetPath)) return cache[assetPath]
        val bmp: Bitmap? = runCatching {
            context.assets.open(assetPath).use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
        val img = bmp?.asImageBitmap()
        cache[assetPath] = img
        return img
    }
}

/**
 * 写实武将立绘显示组件：
 * - 优先加载 assets/portraits/<id>.jpg 高清写实立绘（如已内置的周瑜、主公）
 * - 未放入外部立绘的武将展示典雅的深靛鎏金国风勋章立绘底卡（绝不退化为丑陋像素人像）
 */
@Composable
fun GeneralPortraitView(
    general: GeneralTemplate,
    modifier: Modifier = Modifier,
    fallbackAssetPath: String? = null
) {
    val ctx = LocalContext.current
    val bitmap = remember(general.portraitAsset, fallbackAssetPath) {
        AssetBitmapCache.load(ctx, general.portraitAsset)
            ?: AssetBitmapCache.load(ctx, fallbackAssetPath)
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = general.name,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        val fColor = factionColor(general.faction)
        Box(
            modifier = modifier.background(
                Brush.radialGradient(
                    colors = listOf(fColor.copy(alpha = 0.55f), Color(0xFF172233), Color(0xFF0E1622))
                )
            ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .border(1.5.dp, CivColors.BrassGold, RoundedCornerShape(22.dp))
                        .background(fColor.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = general.name.take(1),
                        color = CivColors.BrightGold,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Serif
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = general.title,
                    color = CivColors.IvoryText.copy(alpha = 0.85f),
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
fun IndigoPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    borderColor: Color = CivColors.BrassGold,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(CivColors.IndigoPanelTop, CivColors.IndigoPanelBot)))
            .border(BorderStroke(1.2.dp, borderColor), shape),
        content = content
    )
}

@Composable
fun GoldActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fontSize: TextUnit = 13.sp
) {
    val shape = RoundedCornerShape(5.dp)
    val brush = if (enabled) {
        Brush.verticalGradient(listOf(CivColors.WarmGoldBtnTop, CivColors.WarmGoldBtnBot))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF454E59), Color(0xFF2E353D)))
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
            .border(1.dp, if (enabled) CivColors.BrightGold else Color(0xFF606B78), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) Color(0xFF1F1404) else Color(0xFF9AA5B1),
            fontSize = fontSize,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SteelActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    fontSize: TextUnit = 12.sp
) {
    val shape = RoundedCornerShape(5.dp)
    val brush = if (highlighted) {
        Brush.verticalGradient(listOf(CivColors.CrimsonBtnTop, CivColors.CrimsonBtnBot))
    } else {
        Brush.verticalGradient(listOf(CivColors.SteelBtnTop, CivColors.SteelBtnBot))
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
            .border(
                1.dp,
                if (highlighted) CivColors.BrightGold else CivColors.BrassGoldSoft,
                shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) CivColors.IvoryText else Color(0xFF7B8B9C),
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold
        )
    }
}
