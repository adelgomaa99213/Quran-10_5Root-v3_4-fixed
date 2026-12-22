package com.quranapp.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranapp.data.QuranMarks
import com.quranapp.ui.theme.LocalTitleFont
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * أشكال إطار اسم السورة، مستوحاة من الصورتين:
 *  0 = ذهبي على كحلي (الصورة الأولى: أجنحة مزخرفة وإطار مزدوج)
 *  1..5 = أشرطة ملوّنة بوحدة وسطية مدببة وزخرفة نباتية على الجانبين (الصورة الثانية)
 */
data class FrameStyle(
    val label: String,
    val band: Color,
    val bandDeep: Color,
    val motif: Color,
    val accent: Color,
    val cartouche: Color,
    val text: Color,
    val subText: Color,
    val gold: Boolean = false,
)

val FRAME_STYLES = listOf(
    FrameStyle(
        "ذهبي على كحلي", Color(0xFF1B2638), Color(0xFF0E1522), Color(0xFFD9B766), Color(0xFFF1D58A),
        Color(0x00000000), Color(0xFFE8C877), Color(0xFFC9A55C), gold = true
    ),
    FrameStyle(
        "رملي", Color(0xFFD8C8A2), Color(0xFFB59F6E), Color(0xFFF6EDD6), Color(0xFFC9A86A),
        Color(0xFFFBF1D6), Color(0xFF5A4723), Color(0xFF7D6638)
    ),
    FrameStyle(
        "بنفسجي", Color(0xFFA99DE2), Color(0xFF7C6CC4), Color(0xFFFFFFFF), Color(0xFFD64F8C),
        Color(0xFFFCE4EE), Color(0xFF45367F), Color(0xFF6A58AE)
    ),
    FrameStyle(
        "عنابي", Color(0xFF7B2E2E), Color(0xFF561C1C), Color(0xFFFFFFFF), Color(0xFFD9B58C),
        Color(0xFFEADFD3), Color(0xFF561C1C), Color(0xFF7B4A3A)
    ),
    FrameStyle(
        "أخضر", Color(0xFF4DA066), Color(0xFF2F7A48), Color(0xFFFFFFFF), Color(0xFFD6428C),
        Color(0xFFD8E9D3), Color(0xFF1D5A34), Color(0xFF3B7C53)
    ),
    FrameStyle(
        "أزرق", Color(0xFF2C40A0), Color(0xFF1B2B78), Color(0xFFFFFFFF), Color(0xFF9DB8F2),
        Color(0xFFCFE1F8), Color(0xFF1B2B78), Color(0xFF3E58B8)
    ),
)

fun frameStyleOf(i: Int): FrameStyle = FRAME_STYLES[i.coerceIn(0, FRAME_STYLES.lastIndex)]

/** شريط اسم السورة: الاسم في الوحدة الوسطية وتحته (مكية/مدنية • عدد الآيات). */
@Composable
fun SurahBanner(
    name: String,
    meta: String,
    styleIndex: Int,
    modifier: Modifier = Modifier,
    prefix: String = "",
    height: Dp = 100.dp,
    titleSize: TextUnit = 26.sp,
    metaSize: TextUnit = 13.sp,
) {
    val st = frameStyleOf(styleIndex)
    val font = LocalTitleFont.current
    BoxWithConstraints(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        val frac = if (st.gold) 0.56f else 0.44f
        val textW = maxWidth.value * frac
        val label = prefix + name
        // تقدير عرض الاسم ثم تصغيره إن لزم حتى يبقى داخل الوحدة الوسطية
        val est = label.length * titleSize.value * 0.52f
        val k = if (est > textW) (textW / est).coerceAtLeast(0.62f) else 1f
        Canvas(Modifier.fillMaxSize()) { if (st.gold) drawGoldBanner(st) else drawColorBanner(st) }
        Column(Modifier.fillMaxWidth(frac), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.Text(
                label, color = st.text, fontFamily = font, fontSize = (titleSize.value * k).sp,
                maxLines = 1, softWrap = false, textAlign = TextAlign.Center
            )
            androidx.compose.material3.Text(
                meta, color = st.subText, fontSize = (metaSize.value * (if (k < 1f) k.coerceAtLeast(0.85f) else 1f)).sp,
                fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center
            )
        }
    }
}

/** ميدالية رقم السورة (دائرة مسنّنة مثل الميداليات في الصورة الثانية). */
@Composable
fun NumberMedallion(n: Int, styleIndex: Int, size: Dp = 48.dp) {
    val st = frameStyleOf(styleIndex)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = this.size.minDimension / 2f
            val bumps = 14
            val fill = if (st.gold) st.band else st.band
            for (i in 0 until bumps) {
                val a = 2.0 * PI * i / bumps
                drawCircle(
                    fill, radius = r * 0.17f,
                    center = Offset(c.x + (r * 0.80f * cos(a)).toFloat(), c.y + (r * 0.80f * sin(a)).toFloat())
                )
            }
            drawCircle(fill, radius = r * 0.84f, center = c)
            val ring = if (st.gold) st.motif else st.motif.copy(alpha = 0.9f)
            drawCircle(ring, radius = r * 0.70f, center = c, style = Stroke(r * 0.045f))
            drawCircle(
                if (st.gold) st.bandDeep else st.cartouche, radius = r * 0.62f, center = c
            )
            if (st.gold) drawCircle(st.motif, radius = r * 0.62f, center = c, style = Stroke(r * 0.03f))
        }
        androidx.compose.material3.Text(
            QuranMarks.ar(n),
            color = if (st.gold) st.text else st.text,
            fontSize = (size.value * (if (n >= 100) 0.27f else 0.33f)).sp,
            fontWeight = FontWeight.Bold, maxLines = 1
        )
    }
}

/* ============================ الرسم ============================ */

private fun DrawScope.drawColorBanner(st: FrameStyle) {
    val w = size.width
    val h = size.height
    val top = h * 0.05f
    val bh = h * 0.90f
    val rr = CornerRadius(bh * 0.10f)
    // ظل خفيف + الجسم الملوّن + إطار فاتح رفيع
    drawRoundRect(Color.Black.copy(alpha = 0.10f), Offset(0f, top + bh * 0.03f), Size(w, bh), rr)
    drawRoundRect(st.band, Offset(0f, top), Size(w, bh), rr)
    drawRoundRect(
        st.cartouche.copy(alpha = 0.75f), Offset(bh * 0.03f, top + bh * 0.03f),
        Size(w - bh * 0.06f, bh * 0.94f), rr, style = Stroke(bh * 0.018f)
    )

    val yMid = top + bh / 2f
    val yT = top + bh * 0.13f
    val yB = top + bh * 0.87f
    val xlTip = w * 0.27f
    val xrTip = w * 0.73f
    val xlSh = w * 0.36f
    val xrSh = w * 0.64f
    val d = xrTip - xrSh

    // زخرفة الجانبين (اليسار ثم انعكاسها لليمين)
    val panelCx = (w * 0.03f + xlTip) / 2f + w * 0.005f
    val big = bh * 0.40f
    drawPanelMotif(panelCx, yMid, big, st.motif, st.accent, st.band)
    scale(-1f, 1f, pivot = Offset(w / 2f, yMid)) { drawPanelMotif(panelCx, yMid, big, st.motif, st.accent, st.band) }

    // الوحدة الوسطية المدببة الطرفين
    val cart = Path().apply {
        moveTo(xlSh, yT)
        lineTo(xrSh, yT)
        cubicTo(xrSh + d * 0.55f, yT, xrTip - d * 0.2f, yMid - bh * 0.18f, xrTip, yMid)
        cubicTo(xrTip - d * 0.2f, yMid + bh * 0.18f, xrSh + d * 0.55f, yB, xrSh, yB)
        lineTo(xlSh, yB)
        cubicTo(xlSh - d * 0.55f, yB, xlTip + d * 0.2f, yMid + bh * 0.18f, xlTip, yMid)
        cubicTo(xlTip + d * 0.2f, yMid - bh * 0.18f, xlSh - d * 0.55f, yT, xlSh, yT)
        close()
    }
    drawPath(cart, st.band.copy(alpha = 0.35f), style = Stroke(bh * 0.075f))
    drawPath(cart, st.cartouche)
    drawPath(cart, st.motif.copy(alpha = 0.95f), style = Stroke(bh * 0.022f))
    drawPath(cart, st.bandDeep.copy(alpha = 0.55f), style = Stroke(bh * 0.010f))
}

private fun DrawScope.drawGoldBanner(st: FrameStyle) {
    val w = size.width
    val h = size.height
    val rr = CornerRadius(h * 0.10f)
    drawRoundRect(
        Brush.verticalGradient(listOf(st.band, st.bandDeep)), Offset.Zero, Size(w, h), rr
    )
    val gold = st.motif
    val goldHi = st.accent
    val yT = h * 0.10f
    val yB = h * 0.90f
    val yM = h / 2f
    val xF1 = w * 0.19f
    val xF2 = w * 0.81f
    val wing = w * 0.17f

    // إطار مزدوج في الوسط
    val fr = CornerRadius(h * 0.06f)
    drawRoundRect(gold, Offset(xF1, h * 0.14f), Size(xF2 - xF1, h * 0.72f), fr, style = Stroke(h * 0.022f))
    drawRoundRect(
        gold.copy(alpha = 0.7f), Offset(xF1 + h * 0.045f, h * 0.14f + h * 0.045f),
        Size(xF2 - xF1 - h * 0.09f, h * 0.72f - h * 0.09f), CornerRadius(h * 0.04f), style = Stroke(h * 0.009f)
    )

    // جناح مزخرف (يسار) + انعكاسه (يمين)
    fun wingPath(xF: Float, xTip: Float) = Path().apply {
        val ww = xF - xTip
        val hh = (yB - yT) / 2f
        moveTo(xF, yT)
        cubicTo(xF - ww * 0.55f, yT, xTip + ww * 0.25f, yM - hh * 0.55f, xTip, yM)
        cubicTo(xTip + ww * 0.25f, yM + hh * 0.55f, xF - ww * 0.55f, yB, xF, yB)
        close()
    }
    val lw = wingPath(xF1, xF1 - wing)
    drawPath(lw, gold.copy(alpha = 0.12f))
    drawPath(lw, gold, style = Stroke(h * 0.020f))
    val rw = wingPath(xF2, xF2 + wing)
    drawPath(rw, gold.copy(alpha = 0.12f))
    drawPath(rw, gold, style = Stroke(h * 0.020f))
    val wc = xF1 - wing * 0.52f
    drawPanelMotif(wc, yM, h * 0.30f, gold, goldHi, st.band)
    scale(-1f, 1f, pivot = Offset(w / 2f, yM)) { drawPanelMotif(wc, yM, h * 0.30f, gold, goldHi, st.band) }

    // لمسات نقط ذهبية عند الطرفين
    drawCircle(goldHi, h * 0.028f, Offset(xF1 - wing - h * 0.02f, yM))
    drawCircle(goldHi, h * 0.028f, Offset(xF2 + wing + h * 0.02f, yM))
}

/** وحدة زخرفية: وردة ثمانية البتلات + لفّتان حلزونيتان + ساق وأوراق نحو الوسط (الاتجاه: يسار). */
private fun DrawScope.drawPanelMotif(cx: Float, cy: Float, R: Float, motif: Color, accent: Color, base: Color) {
    val sw = R * 0.075f
    // لفّتان حلزونيتان (أعلى وأسفل) تتجهان للخارج
    for (sgn in floatArrayOf(-1f, 1f)) {
        val sp = spiral(cx - R * 0.62f, cy + sgn * R * 0.62f, R * 0.40f, 1.45f, if (sgn < 0) 0.3f else -0.3f, -sgn)
        drawPath(sp, motif, style = Stroke(sw, cap = StrokeCap.Round))
        drawCircle(accent, R * 0.075f, Offset(cx - R * 0.62f, cy + sgn * R * 0.62f))
        // ساق تصل اللفّة بالوردة
        val stem = Path().apply {
            moveTo(cx - R * 0.15f, cy + sgn * R * 0.32f)
            cubicTo(
                cx - R * 0.35f, cy + sgn * R * 0.50f,
                cx - R * 0.30f, cy + sgn * R * 0.78f,
                cx - R * 0.62f, cy + sgn * R * 1.02f
            )
        }
        drawPath(stem, motif, style = Stroke(sw * 0.8f, cap = StrokeCap.Round))
    }
    // أوراق نحو الوسط (يمين المحور في الرسم) وإلى الخارج
    drawPath(leaf(cx + R * 0.42f, cy, 0f, R * 0.62f, R * 0.17f), motif)
    drawPath(leaf(cx - R * 0.42f, cy, PI.toFloat(), R * 0.62f, R * 0.17f), motif)
    // الوردة المركزية
    val petals = 8
    for (i in 0 until petals) {
        val a = (2.0 * PI * i / petals).toFloat()
        drawPath(leaf(cx + cos(a) * R * 0.20f, cy + sin(a) * R * 0.20f, a, R * 0.42f, R * 0.15f), motif.copy(alpha = 0.92f))
    }
    drawCircle(base, R * 0.20f, Offset(cx, cy))
    drawCircle(motif, R * 0.20f, Offset(cx, cy), style = Stroke(sw * 0.7f))
    drawCircle(accent, R * 0.085f, Offset(cx, cy))
}

private fun spiral(cx: Float, cy: Float, r0: Float, turns: Float, start: Float, dir: Float): Path {
    val p = Path()
    val steps = 40
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        val a = start * PI.toFloat() + dir * t * turns * 2f * PI.toFloat()
        val r = r0 * (1f - 0.80f * t)
        val x = cx + r * cos(a)
        val y = cy + r * sin(a)
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    return p
}

private fun leaf(x: Float, y: Float, ang: Float, len: Float, wd: Float): Path {
    val dx = cos(ang)
    val dy = sin(ang)
    val nx = -dy
    val ny = dx
    val tx = x + dx * len
    val ty = y + dy * len
    return Path().apply {
        moveTo(x, y)
        cubicTo(
            x + dx * len * 0.30f + nx * wd, y + dy * len * 0.30f + ny * wd,
            tx - dx * len * 0.25f + nx * wd * 0.5f, ty - dy * len * 0.25f + ny * wd * 0.5f, tx, ty
        )
        cubicTo(
            tx - dx * len * 0.25f - nx * wd * 0.5f, ty - dy * len * 0.25f - ny * wd * 0.5f,
            x + dx * len * 0.30f - nx * wd, y + dy * len * 0.30f - ny * wd, x, y
        )
        close()
    }
}
