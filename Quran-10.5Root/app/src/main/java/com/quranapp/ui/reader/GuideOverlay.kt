package com.quranapp.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranapp.data.QuranMarks
import com.quranapp.ui.theme.Gold
import com.quranapp.ui.theme.GoldSoft
import kotlin.math.sqrt

/** يسجّل مكان العنصر على الشاشة ليشير إليه الشرح بسهم. */
internal fun Modifier.guideTarget(key: String, targets: SnapshotStateMap<String, Rect>): Modifier =
    onGloballyPositioned { c ->
        if (!c.isAttached) return@onGloballyPositioned
        val r = c.boundsInRoot()
        if (targets[key] != r) targets[key] = r
    }

/** keys فارغة = منطقة نص المصحف في وسط الشاشة. */
private class GuideStep(val keys: List<String>, val title: String, val text: String)

private val STEPS = listOf(
    GuideStep(listOf("index"), "الفهرس", "يفتح قائمة السور والأجزاء والإشارات المرجعية والأدوات (المتشابهات والبحث الشامل)."),
    GuideStep(listOf("quick"), "الانتقال السريع", "انتقل إلى أي سورة أو جزء مباشرة وأنت داخل القراءة."),
    GuideStep(listOf("font"), "حجم الخط وسماكته", "اختر حجم الخط وسماكة الحروف ليكون النص أوضح وأريح للعين. ويمكنك أيضاً التكبير والتصغير بإصبعين."),
    GuideStep(listOf("bg"), "لون الخلفية", "غيّر لون صفحة القراءة بما يناسب عينيك نهاراً أو ليلاً."),
    GuideStep(emptyList(), "التفسير والإشارة المرجعية", "اضغط مطولاً على أي آية لعرض تفسيرها، وفي أعلى نافذة التفسير زر الإشارة المرجعية. واضغط على مكان فارغ لإخفاء الأشرطة أو إظهارها."),
    GuideStep(listOf("seek"), "شريط التقدّم", "يعرض موضع التلاوة، ويمكنك سحبه للتقديم أو التأخير."),
    GuideStep(listOf("play"), "تشغيل التلاوة", "يشغّل التلاوة ويوقفها، وتتظلل الآية التي تُتلى وتتبعها الصفحة تلقائياً."),
    GuideStep(listOf("prevAyah", "nextAyah"), "الآية السابقة والتالية", "السهمان على جانبي زر التشغيل ينقلانك بين الآيات."),
    GuideStep(listOf("prevSurah", "nextSurah"), "السورة السابقة والتالية", "الزران في طرفي الصف ينقلانك إلى السورة السابقة أو التالية."),
    GuideStep(listOf("repeat"), "التكرار", "كرّر آية أو مجموعة آيات للحفظ، وفعّل متابعة السورة التالية تلقائياً."),
    GuideStep(listOf("auto"), "زر الحركة (التمرير التلقائي)", "يحرّك الصفحة تلقائياً أثناء القراءة. يتوقف عندما تلمس الشاشة وتسحبها."),
    GuideStep(listOf("speed"), "سرعة الحركة", "اسحب نحو «سريع» أو «بطيء» لضبط سرعة التمرير التلقائي."),
)

/** جولة تعريفية بالأسهم تظهر عند أول فتح للقراءة (وتُعاد من الضبط). */
@Composable
internal fun GuideOverlay(targets: Map<String, Rect>, onFinish: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val st = STEPS[step]
    val last = step == STEPS.lastIndex
    BackHandler { onFinish() }

    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val pad = with(density) { 8.dp.toPx() }
        val gap = with(density) { 72.dp.toPx() }

        val found = st.keys.mapNotNull { targets[it] }
        val rects = found.ifEmpty {
            val top = hPx * 0.32f
            listOf(Rect(wPx * 0.10f, top, wPx * 0.90f, top + with(density) { 130.dp.toPx() }))
        }
        val ref = rects.reduce { a, b ->
            Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
        }
        val below = ref.center.y < hPx * 0.5f
        val edgeY = if (below) ref.bottom + pad + gap else ref.top - pad - gap

        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.82f))
            // ثقوب مضيئة حول العناصر المشروحة
            rects.forEach { r ->
                val tl = Offset(r.left - pad, r.top - pad)
                val sz = Size(r.width + 2 * pad, r.height + 2 * pad)
                val cr = CornerRadius(minOf(sz.width, sz.height) * 0.3f)
                drawRoundRect(Color.Black, tl, sz, cr, blendMode = BlendMode.Clear)
                drawRoundRect(Gold, tl, sz, cr, style = Stroke(2.5.dp.toPx()))
            }
            // أسهم من بطاقة الشرح إلى كل عنصر
            val margin = 48.dp.toPx()
            rects.forEach { r ->
                val tx = r.center.x
                val bx = tx.coerceIn(margin, size.width - margin)
                val tip = Offset(tx, if (below) r.bottom + pad + 3.dp.toPx() else r.top - pad - 3.dp.toPx())
                val from = Offset(bx, edgeY)
                val dx = tip.x - from.x
                val dy = tip.y - from.y
                val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                val ux = dx / len
                val uy = dy / len
                val head = 15.dp.toPx()
                val back = Offset(tip.x - ux * head, tip.y - uy * head)
                drawLine(Gold, from, back, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                val px = -uy
                val py = ux
                val hw = 8.dp.toPx()
                val arrow = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(back.x + px * hw, back.y + py * hw)
                    lineTo(back.x - px * hw, back.y - py * hw)
                    close()
                }
                drawPath(arrow, Gold)
            }
        }

        val bubbleMod = if (below)
            Modifier.align(Alignment.TopCenter).padding(top = with(density) { edgeY.toDp() })
        else
            Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (hPx - edgeY).toDp() })

        Surface(
            modifier = bubbleMod.padding(horizontal = 16.dp).fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF1B1B1B),
            border = BorderStroke(1.5.dp, Gold),
            shadowElevation = 8.dp
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(st.title, color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(6.dp))
                Text(st.text, color = Color(0xFFF1E8D0), fontSize = 15.sp, lineHeight = 24.sp)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onFinish) { Text("تخطي", color = GoldSoft) }
                    Spacer(Modifier.weight(1f))
                    Text("${QuranMarks.ar(step + 1)} / ${QuranMarks.ar(STEPS.size)}", color = GoldSoft, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    if (step > 0) TextButton(onClick = { step-- }) { Text("السابق", color = Gold) }
                    Button(
                        onClick = { if (last) onFinish() else step++ },
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black)
                    ) { Text(if (last) "ابدأ القراءة" else "التالي", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
