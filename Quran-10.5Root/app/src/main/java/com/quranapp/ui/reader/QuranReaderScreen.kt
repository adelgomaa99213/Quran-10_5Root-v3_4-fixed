package com.quranapp.ui.reader

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quranapp.data.AudioMode
import com.quranapp.data.Ayah
import com.quranapp.data.QuranMarks
import com.quranapp.data.RepeatCfg
import com.quranapp.ui.index.QuickNavDialog
import com.quranapp.ui.theme.*
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** دالة إصلاح علامات التشكيل قبل العرض (الافتراضي: بدون تغيير). يمكن تزويدها عبر CompositionLocalProvider. */
val LocalQuranMarkFix = staticCompositionLocalOf<(String) -> String> { { it } }

/** مقياس زخرفة رقم الآية بالنسبة لحجم الخط. */
private const val ORN = 1.55f
/** الوردة تكبر قليلاً لأرقام الآيات الثلاثية حتى يتّسع قلبها للرقم دون أن يخرج منه. */
private fun ornDiaEm(n: Int) = if (n >= 100) ORN + 0.24f else ORN
/** حجم رقم الآية داخل الوردة حسب عدد خاناته. */
private fun digitEm(len: Int) = when {
    len >= 3 -> 0.34f
    len == 2 -> 0.40f
    else -> 0.46f
}
/** أقصى فراغ مسموح بين كلمتين عند الضبط (بوحدة em) — يمنع الفجوات الواسعة القبيحة. */
private const val MAX_SPACE_EM = 0.40f
/** الفراغ بين وردة الآية والكلمة التالية (صغير جداً: لا فجوة بعد الآيات). */
private const val AFTER_BADGE_EM = 0.05f
/** إزاحة عمودية دقيقة للوردة لتطابق المنتصف البصري للخط العثماني (موجبة = لأسفل). */
private const val ORN_SHIFT_EM = 0.06f
/** سماكة التحسين حول الحروف (em): 0.03 خفيف، 0.045 متوسط، 0.06 سميك جداً. */
private const val STROKE_EM = 0.045f
/** يحذف رموز نهاية الآية وأرقامها المضمّنة في النص (تظهر دوائر سوداء) — الوردة الذهبية وحدها تعرض الرقم. */
private val AYAH_GLYPHS = Regex("[\u06DD\u06DE\u0660-\u0669\u06F0-\u06F90-9\uFD3E\uFD3F\u25CF\u26AB\u2B24\u25EF\u25CB()\\[\\]]")
/** علامات لا يرسمها الخط العثماني فتظهر دوائر سوداء منقطة: U+06DF (ا۟) (و U+06E0 عبر markFix إن غاب من الخط). تُحذف من العرض فقط، ونص quran.json لا يتغير. */
private val INVISIBLE_MARKS = Regex("[\u06DF\u25CC]")
private fun stripAyahGlyphs(t: String) = t.replace(INVISIBLE_MARKS, "").replace(AYAH_GLYPHS, " ").replace(Regex("[\\s\u00A0\u200F\u200E]+"), " ").trim()
/** هل الكلمة علامة وقف/ضبط فقط (ۖ ۗ ۚ ۛ ۘ ...) فتُلصق بما قبلها ولا تُحسب فراغاً مستقلاً. */
private fun isMarkOnly(w: String) = w.all { it in '\u06D6'..'\u06ED' || it == '\u0670' || Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
private val NO_MEANING: (String) -> String? = { null }

private data class AyahSheet(val surah: Int, val ayah: Int, val word: String)

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun QuranReaderScreen(vm: ReaderViewModel, onOpenIndex: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val opened by vm.opened.collectAsStateWithLifecycle()
    val index by vm.index.collectAsStateWithLifecycle()
    val hasMeanings by vm.hasMeanings.collectAsStateWithLifecycle()
    val audioPlaying by vm.audioPlaying.collectAsStateWithLifecycle()
    val audioAyah by vm.audioAyah.collectAsStateWithLifecycle()
    val audioPos by vm.audioPos.collectAsStateWithLifecycle()
    val audioDur by vm.audioDur.collectAsStateWithLifecycle()
    val audioMsg by vm.audioMsg.collectAsStateWithLifecycle()
    val audioApprox by vm.audioApprox.collectAsStateWithLifecycle()
    val audioMode by vm.audioMode.collectAsStateWithLifecycle()
    val repeatCfg by vm.repeatCfg.collectAsStateWithLifecycle()
    val autoNext by vm.autoNext.collectAsStateWithLifecycle()
    val surah = opened?.surah
    val startAyah = opened?.startAyah
    val gharib = s.tafsirSource == "gharib" && hasMeanings

    val dark = s.dark ?: isSystemInDarkTheme()
    val bgOptions = ReaderBackground.forMode(dark)
    val bg = bgOptions[s.bgIndex.coerceIn(0, bgOptions.lastIndex)]
    val minF = MIN_FONT_UNIT.toFloat()
    val maxF = MAX_FONT_UNIT.toFloat()

    val targets = remember { mutableStateMapOf<String, Rect>() }
    val strokeEm = STROKE_LEVELS[s.strokeLevel.coerceIn(0, STROKE_LEVELS.lastIndex)]
    var guideReady by remember { mutableStateOf(false) }
    LaunchedEffect(surah != null) { if (surah != null) { delay(900); guideReady = true } }
    val showGuide = !s.tutorialSeen && guideReady && surah != null

    var barsVisible by rememberSaveable { mutableStateOf(true) }
    var paletteOpen by remember { mutableStateOf(false) }
    var barsTick by remember { mutableIntStateOf(0) }
    var autoScroll by rememberSaveable { mutableStateOf(false) }
    var showFont by remember { mutableStateOf(false) }
    var showQuick by remember { mutableStateOf(false) }
    var showRepeat by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<AyahSheet?>(null) }

    var liveSize by remember { mutableFloatStateOf(s.fontSize.toFloat().coerceIn(minF, maxF)) }
    LaunchedEffect(s.fontSize) { liveSize = s.fontSize.toFloat().coerceIn(minF, maxF) }
    var liveSpeed by remember { mutableFloatStateOf(s.speed) }
    LaunchedEffect(s.speed) { liveSpeed = s.speed }

    // فقرات متصلة من 25 آية (لأداء التمرير)
    val chunkSize = remember(surah) { val n = surah?.ayahs?.size ?: 1; 25 }
    val chunks = remember(surah) { surah?.ayahs?.chunked(chunkSize) ?: emptyList() }
    val layouts = remember(surah) { HashMap<Int, Map<Int, Int>>() }
    val bookmarked = remember(s.bookmarks, surah?.number) {
        s.bookmarks.mapNotNull { b ->
            val p = b.split(":")
            if (p.getOrNull(0)?.toIntOrNull() == surah?.number) p.getOrNull(1)?.toIntOrNull() else null
        }.toSet()
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current.density
    val pxPerSec by rememberUpdatedState((15f + liveSpeed * 250f) * density)
    val firstAyah by remember(surah) {
        derivedStateOf {
            chunks.getOrNull((listState.firstVisibleItemIndex - 1).coerceAtLeast(0))?.firstOrNull()?.number ?: 1
        }
    }

    ImmersiveEffect(immersive = !barsVisible)

    LaunchedEffect(showGuide) { if (showGuide) { barsVisible = true; autoScroll = false } }
    // إخفاء الأزرار تلقائياً بعد ثانيتين من آخر لمس لها (لا تُخفى أثناء نافذة أو قائمة أو الشرح)
    val busy = showGuide || showFont || showQuick || showRepeat || sheet != null || paletteOpen
    LaunchedEffect(barsVisible, busy, barsTick) {
        if (barsVisible && !busy) { delay(AUTO_HIDE_MS); barsVisible = false }
    }
    // رسالة الصوت (مثل عدم وجود ملفات) تظهر فقط بعد الضغط على التشغيل ثم تختفي وحدها
    LaunchedEffect(audioMsg) { if (audioMsg != null) { delay(3500); vm.clearAudioMsg() } }

    // إبقاء الشاشة مضاءة (FLAG_KEEP_SCREEN_ON) أثناء القراءة والاستماع
    val view = LocalView.current
    DisposableEffect(s.keepScreenOn) {
        val w = (view.context as? Activity)?.window
        if (s.keepScreenOn) w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    // عند مغادرة القارئ يتوقف الصوت
    DisposableEffect(Unit) { onDispose { vm.stopAudio() } }

    LaunchedEffect(surah?.number, startAyah) {
        val sr = surah ?: return@LaunchedEffect
        val idx = sr.ayahs.indexOfFirst { it.number == startAyah }
        listState.scrollToItem(if (startAyah == null || idx < 0) 0 else idx / chunkSize + 1)
    }

    LaunchedEffect(surah?.number) {
        val sr = surah ?: return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .debounce(800)
            .collect { i ->
                chunks.getOrNull((i - 1).coerceAtLeast(0))?.firstOrNull()?.let { vm.saveProgress(sr.number, it.number) }
            }
    }

    // تمرير تلقائي يتبع الآية التي تُتلى
    LaunchedEffect(audioAyah) {
        val a = audioAyah ?: return@LaunchedEffect
        val sr = surah ?: return@LaunchedEffect
        val idx = sr.ayahs.indexOfFirst { it.number == a }
        if (idx < 0) return@LaunchedEffect
        val ci = idx / chunkSize
        var info = layouts[ci]
        if (info == null) {
            listState.scrollToItem(ci + 1)
            repeat(3) { withFrameNanos { } }
            info = layouts[ci]
        }
        val off = info?.get(a) ?: 0
        listState.animateScrollToItem(ci + 1, (off - 24).coerceAtLeast(0))
    }

    LaunchedEffect(Unit) {
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) autoScroll = false }
    }

    LaunchedEffect(autoScroll) {
        if (!autoScroll) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last) / 1_000_000_000f
            last = now
            listState.scrollBy(pxPerSec * dt)
            if (!listState.canScrollForward) { autoScroll = false; break }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            Modifier.fillMaxSize().background(bg.color)
                .pinchToZoom(
                    onZoom = { liveSize = (liveSize * it).coerceIn(minF, maxF) },
                    onEnd = { vm.setFont(((liveSize / 2).roundToInt() * 2).coerceIn(MIN_FONT_UNIT, MAX_FONT_UNIT)) }
                )
        ) {
            if (surah != null) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        // لا هوامش Cutout: النص يمتد خلف الكاميرا في الوضع الأفقي
                        start = 14.dp, end = 14.dp,
                        top = 112.dp, bottom = 224.dp
                    )
                ) {
                    item(key = "header") {
                        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                            SurahBanner(
                                name = surah.name, prefix = "سورة ",
                                meta = "${QuranMarks.typeOf(surah.number)} • ${QuranMarks.ar(surah.ayahs.size)} آية",
                                styleIndex = s.frameStyle, height = 104.dp
                            )
                            surah.basmala?.let { b ->
                                Text(
                                    b, color = bg.text, fontFamily = LocalQuranFont.current,
                                    fontSize = (liveSize * 0.9f).sp, textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                                )
                            }
                        }
                    }
                    items(chunks.size, key = { it }) { i ->
                        AyahParagraph(
                            ayahs = chunks[i], fontSize = liveSize, color = bg.text,
                            bookmarked = bookmarked, underline = gharib, strokeEm = strokeEm,
                            current = audioAyah?.takeIf { a -> chunks[i].any { it.number == a } },
                            meaningOf = if (gharib) vm::meaningOf else NO_MEANING,
                            onWordTap = { n, w -> sheet = AyahSheet(surah.number, n, w) },
                            onTapBlank = { barsVisible = !barsVisible },
                            onLong = { n, w -> sheet = AyahSheet(surah.number, n, w) },
                            onLayout = { m -> layouts[i] = m },
                        )
                    }
                    item(key = "footer") {
                        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(
                                onClick = { vm.prevSurah() }, enabled = surah.number > 1,
                                modifier = Modifier.weight(1f), border = BorderStroke(1.dp, Gold)
                            ) { Text("السورة السابقة", color = Gold) }
                            OutlinedButton(
                                onClick = { vm.nextSurah() }, enabled = surah.number < 114,
                                modifier = Modifier.weight(1f), border = BorderStroke(1.dp, Gold)
                            ) { Text("السورة التالية", color = Gold) }
                        }
                    }
                }
            } else {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Gold)
            }

            AnimatedVisibility(
                visible = barsVisible, modifier = Modifier.align(Alignment.TopCenter).onBarTouch { barsTick++ },
                enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }
            ) {
                TopBar(
                    title = surah?.name ?: "",
                    subtitle = surah?.let { QuranMarks.label(it.number, firstAyah) } ?: "",
                    bgOptions = bgOptions, bgIndex = s.bgIndex,
                    onIndex = onOpenIndex, onQuick = { showQuick = true },
                    onFont = { showFont = true }, onBg = vm::setBg, targets = targets,
                    onMenuOpen = { paletteOpen = it }
                )
            }

            AnimatedVisibility(
                visible = barsVisible, modifier = Modifier.align(Alignment.BottomCenter).onBarTouch { barsTick++ },
                enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }
            ) {
                PlayerPanel(
                    audioMode = audioMode, playing = audioPlaying, message = audioMsg, approx = audioApprox,
                    pos = audioPos, dur = audioDur,
                    hasPrev = (surah?.number ?: 1) > 1, hasNext = (surah?.number ?: 114) < 114,
                    onPrevSurah = vm::prevSurah, onNextSurah = vm::nextSurah,
                    onPrevAyah = vm::audioPrevAyah, onNextAyah = vm::audioNextAyah,
                    onPlay = vm::toggleAudio, onSeek = vm::audioSeek, onRepeat = { showRepeat = true },
                    autoScroll = autoScroll, onAutoScroll = { autoScroll = !autoScroll },
                    speed = liveSpeed, onSpeed = { liveSpeed = it }, onSpeedDone = { vm.setSpeed(liveSpeed) },
                    targets = targets
                )
            }

            if (showGuide) GuideOverlay(targets, onFinish = { vm.setTutorialSeen(true) })
        }

        if (showFont) FontSizeDialog(
            current = ((liveSize / 2).roundToInt() * 2).coerceIn(MIN_FONT_UNIT, MAX_FONT_UNIT),
            stroke = s.strokeLevel.coerceIn(0, STROKE_LEVELS.lastIndex), onStroke = vm::setStroke,
            onSelect = { vm.setFont(it); liveSize = it.toFloat(); showFont = false },
            onDismiss = { showFont = false }
        )

        if (showQuick) QuickNavDialog(
            index = index, frameStyle = s.frameStyle,
            onGo = { sn, an -> vm.openSurah(sn, an); showQuick = false },
            onDismiss = { showQuick = false }
        )

        if (showRepeat && surah != null) RepeatDialog(
            n = surah.ayahs.size, cfg = repeatCfg, autoNext = autoNext,
            onApply = { c, nx -> vm.setRepeat(c, nx); showRepeat = false },
            onDismiss = { showRepeat = false }
        )

        sheet?.let { sh ->
            val isBm = sh.ayah in bookmarked
            val tafsir by produceState("جارٍ التحميل…", sh.surah, sh.ayah, gharib) {
                value = if (gharib) "" else
                    vm.tafsirOf(sh.surah, sh.ayah) ?: "لا يتوفر تفسير لهذه الآية (تأكد من وجود tafsir.json في assets)"
            }
            ModalBottomSheet(
                onDismissRequest = { sheet = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp).navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // الإشارة المرجعية في أعلى النافذة (فوق التفسير)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("سورة ${surah?.name ?: ""} · الآية ${QuranMarks.ar(sh.ayah)}", color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(QuranMarks.label(sh.surah, sh.ayah), fontSize = 13.sp, color = GoldSoft)
                        }
                        Button(
                            onClick = { vm.toggleBookmark(sh.surah, sh.ayah) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color.Black)
                        ) {
                            Icon(if (isBm) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBm) "إزالة الإشارة" else "إشارة مرجعية", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Gold)
                    if (gharib) {
                        Text("غريب القرآن", fontSize = 13.sp, color = GoldSoft)
                        Text(sh.word, fontFamily = LocalQuranFont.current, fontSize = 32.sp, color = Gold)
                        Text(
                            vm.meaningOf(sh.word) ?: "لا يتوفر معنى لهذه الكلمة",
                            fontSize = 18.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        Text("تفسير الآية — التفسير الميسر", fontSize = 13.sp, color = GoldSoft)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            tafsir, fontSize = 18.sp, lineHeight = 31.sp, textAlign = TextAlign.Justify,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

/** وردة إسلامية: حلقتان وبتلات من نقاط ذهبية. */
private fun DrawScope.rosette(c: Offset, r: Float, petals: Int) {
    drawCircle(Gold.copy(alpha = 0.16f), radius = r, center = c)
    drawCircle(Gold, radius = r * 0.84f, center = c, style = Stroke(r * 0.07f))
    drawCircle(GoldSoft, radius = r * 0.66f, center = c, style = Stroke(r * 0.035f))
    for (i in 0 until petals) {
        val a = 2.0 * PI * i / petals
        drawCircle(
            Gold, radius = r * 0.075f,
            center = Offset(c.x + (r * 0.96f * cos(a)).toFloat(), c.y + (r * 0.96f * sin(a)).toFloat())
        )
    }
}

/* ------------------- فقرة متصلة: تقطيع أسطر وضبط يدوي (Justify) + رقم آية مزخرف ------------------- */
/*
 * لا نعتمد على TextAlign.Justify مع InlineTextContent لأنه يزيح مكان الوردة فوق آخر حرف ويُنتج فجوات واسعة.
 * بدلاً من ذلك: نقيس كل كلمة، نربط شارة الآية بآخر كلمة فيها كوحدة واحدة لا تنكسر (بديل المسافة غير
 * القابلة للكسر)، نقطّع الأسطر بخوارزمية تقلّل تفاوت الفراغات (تقليل مجموع مكعّب الفراغ الزائد)،
 * ثم نرسم كل سطر Row بتوزيع SpaceBetween فلا تتداخل الوردة مع الحروف أبداً.
 */

private data class WUnit(val ayah: Int, val word: String, val badge: Int?, val first: Boolean, val widthPx: Float)
private data class LineSpec(val units: List<WUnit>, val justify: Boolean)

private fun breakLines(units: List<WUnit>, availPx: Float, spacePx: Float, maxSpacePx: Float, afterBadgePx: Float): List<LineSpec> {
    val n = units.size
    if (n == 0) return emptyList()
    val gapAfter = FloatArray(n) { if (units[it].badge != null) afterBadgePx else spacePx }
    val pre = FloatArray(n + 1)
    for (i in 0 until n) pre[i + 1] = pre[i] + units[i].widthPx + gapAfter[i]
    fun lineW(i: Int, j: Int) = pre[j] - pre[i] - gapAfter[j - 1]
    val best = DoubleArray(n + 1)
    val next = IntArray(n + 1)
    best[n] = 0.0
    for (i in n - 1 downTo 0) {
        var bc = Double.MAX_VALUE
        var bj = i + 1
        var j = i + 1
        while (j <= n) {
            val w = lineW(i, j)
            if (w > availPx && j > i + 1) break
            val slack = (availPx - w).coerceAtLeast(0f) / availPx
            val cost = if (j == n) {
                if (slack > 0.25f) 0.0 else (slack * slack * slack).toDouble()
            } else {
                val s = if (j - i == 1) slack * 1.5f else slack   // سطر بكلمة واحدة مكروه
                val gaps = (j - i - 1).coerceAtLeast(1)
                val gap = spacePx + (availPx - w).coerceAtLeast(0f) / gaps
                // عقوبة كبيرة لأي سطر يحتاج فراغاً أوسع من الحد المسموح ← يختار تقطيعاً أكثر توازناً
                val over = if (gap > maxSpacePx) ((gap - maxSpacePx) / maxSpacePx).toDouble() * 4.0 else 0.0
                (s * s * s).toDouble() + over + 0.0005
            }
            val total = cost + best[j]
            if (total < bc) { bc = total; bj = j }
            j++
        }
        best[i] = bc
        next[i] = bj
    }
    val out = ArrayList<LineSpec>()
    var i = 0
    while (i < n) {
        val j = next[i]
        val last = j == n
        val fill = lineW(i, j) / availPx
        out += LineSpec(units.subList(i, j), justify = !last || fill >= 0.75f)
        i = j
    }
    return out
}

@Composable
private fun AyahParagraph(
    ayahs: List<Ayah>, fontSize: Float, color: Color, bookmarked: Set<Int>, underline: Boolean, strokeEm: Float, current: Int?,
    meaningOf: (String) -> String?,
    onWordTap: (Int, String) -> Unit, onTapBlank: () -> Unit, onLong: (Int, String) -> Unit,
    onLayout: (Map<Int, Int>) -> Unit,
) {
    val density = LocalDensity.current
    val fontFamily = LocalQuranFont.current
    val markFix = LocalQuranMarkFix.current
    val measurer = rememberTextMeasurer(cacheSize = 512)
    val tapBlank by rememberUpdatedState(onTapBlank)
    val tapWord by rememberUpdatedState(onWordTap)
    val longPress by rememberUpdatedState(onLong)
    val meaning by rememberUpdatedState(meaningOf)
    val emPx = with(density) { fontSize.sp.toPx() }
    val lineHPx = emPx * 1.95f
    val padPx = emPx * 0.05f          // حماية جانبية لكل كلمة (للتشكيل والحروف الممتدة)
    val badgeGapPx = emPx * 0.14f     // المسافة الصغيرة الثابتة بين آخر كلمة والوردة
    val spacePx = emPx * 0.20f        // أدنى فراغ بين الكلمات
    val maxSpacePx = emPx * MAX_SPACE_EM
    val afterBadgePx = emPx * AFTER_BADGE_EM

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val availPx = with(density) { maxWidth.toPx() } - 2f
        val lines = remember(ayahs, fontSize, availPx, fontFamily, markFix, density.fontScale) {
            val style = TextStyle(fontFamily = fontFamily, fontSize = fontSize.sp, fontWeight = FontWeight.Bold)
            val units = ArrayList<WUnit>()
            ayahs.forEach { ay ->
                // علامات الوقف تُلصق بالكلمة السابقة بمسافة غير قابلة للكسر فلا تُنشئ فجوة مستقلة
                val words = ArrayList<String>()
                stripAyahGlyphs(markFix(ay.text)).split(' ').map { it.trim() }.filter { it.isNotEmpty() }.forEach { t ->
                    if (isMarkOnly(t) && words.isNotEmpty()) words[words.lastIndex] = words.last() + "\u00A0" + t
                    else words += t
                }
                words.forEachIndexed { i, w ->
                    val isLast = i == words.lastIndex
                    var wd = measurer.measure(AnnotatedString(w), style).size.width + 2 * padPx
                    if (isLast) wd += badgeGapPx + emPx * ornDiaEm(ay.number)
                    units += WUnit(ay.number, w, if (isLast) ay.number else null, i == 0, wd)
                }
            }
            breakLines(units, availPx, spacePx, maxSpacePx, afterBadgePx)
        }
        val offsets = remember(lines, lineHPx) {
            val m = HashMap<Int, Int>()
            lines.forEachIndexed { li, l -> l.units.forEach { if (it.first) m[it.ayah] = (li * lineHPx).roundToInt() } }
            m
        }
        SideEffect { onLayout(offsets) }

        val padDp = with(density) { padPx.toDp() }
        val gapDp = with(density) { badgeGapPx.toDp() }
        val spaceDp = with(density) { spacePx.toDp() }
        val maxSpaceDp = with(density) { maxSpacePx.toDp() }
        val lineHSp = with(density) { lineHPx.toSp() }

        Column(
            Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures(onTap = { tapBlank() }) }
        ) {
            lines.forEach { line ->
                val us = line.units
                val badgeGaps = us.dropLast(1).count { it.badge != null }
                val normalGaps = us.size - 1 - badgeGaps
                val used = us.sumOf { it.widthPx.toDouble() }.toFloat()
                // ضبط محسوب: فراغ موحّد بين الكلمات بحد أقصى ثابت؛ وبعد الآية فراغ صغير ثابت فقط
                val gapPx = if (line.justify && normalGaps > 0)
                    ((availPx - used - badgeGaps * afterBadgePx) / normalGaps).coerceIn(spacePx, maxSpacePx) else spacePx
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    us.forEachIndexed { ui, u ->
                        val hl = when {
                            u.ayah == current -> Modifier.background(Gold.copy(alpha = 0.30f))
                            u.ayah in bookmarked -> Modifier.background(Gold.copy(alpha = 0.18f))
                            else -> Modifier
                        }
                        Row(hl, verticalAlignment = Alignment.CenterVertically) {
                            val tappable = underline && meaning(u.word) != null
                            val inkColor = if (tappable) GoldSoft else color
                            val baseStyle = TextStyle(
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
                            )
                            // تسميك نظيف: نفس الكلمة تُرسم مرتين؛ الأولى حواف (Stroke) بسماكة صغيرة موحّدة حول كل حرف،
                            // والثانية التعبئة العادية فوقها. بدون ظل مزاح فلا يظهر ازدواج أو ضبابية.
                            Box(
                                Modifier.padding(horizontal = padDp)
                                    .pointerInput(u.ayah, u.word, underline) {
                                        detectTapGestures(
                                            onTap = {
                                                if (underline && meaning(u.word) != null) tapWord(u.ayah, u.word) else tapBlank()
                                            },
                                            onLongPress = { longPress(u.ayah, u.word) }
                                        )
                                    }
                            ) {
                                Text(
                                    text = u.word,
                                    color = inkColor,
                                    fontFamily = fontFamily, fontSize = fontSize.sp, lineHeight = lineHSp,
                                    fontWeight = FontWeight.Bold,
                                    style = baseStyle.copy(
                                        drawStyle = Stroke(width = emPx * strokeEm, join = StrokeJoin.Round, cap = StrokeCap.Round)
                                    ),
                                    softWrap = false, maxLines = 1
                                )
                                Text(
                                    text = u.word,
                                    color = inkColor,
                                    textDecoration = if (tappable) TextDecoration.Underline else null,
                                    fontFamily = fontFamily, fontSize = fontSize.sp, lineHeight = lineHSp,
                                    fontWeight = FontWeight.Bold,
                                    style = baseStyle,
                                    softWrap = false, maxLines = 1
                                )
                            }
                            u.badge?.let { n ->
                                Spacer(Modifier.width(gapDp))
                                Ornament(
                                    n, fontSize,
                                    Modifier.offset(y = with(density) { (emPx * ORN_SHIFT_EM).toDp() })
                                        .pointerInput(n) {
                                        detectTapGestures(onTap = { tapBlank() }, onLongPress = { longPress(n, "") })
                                    }
                                )
                            }
                        }
                        if (ui < us.lastIndex) {
                            val g = if (u.badge != null) afterBadgePx else gapPx
                            Spacer(Modifier.width(with(density) { g.toDp() }))
                        }
                    }
                }
            }
        }
    }
}

/** رقم الآية داخل وردة إسلامية ذهبية (16 بتلة وحلقتان). حجمها = قطر الوردة فقط؛ الفراغات تُدار في السطر. */
@Composable
private fun Ornament(n: Int, fontSize: Float, modifier: Modifier = Modifier) {
    val d = LocalDensity.current
    val diaDp = with(d) { (fontSize * ornDiaEm(n)).sp.toDp() }
    val label = QuranMarks.ar(n)
    val measurer = rememberTextMeasurer()
    Canvas(modifier.size(diaDp)) {
        val r = size.minDimension / 2f
        rosette(center, r * 0.98f, 16)
        // الرقم يُقاس ثم يُصغَّر عند الحاجة حتى يبقى داخل الوردة
        val maxW = size.minDimension * 0.60f
        var style = TextStyle(
            color = Gold, fontSize = (fontSize * digitEm(label.length)).sp,
            fontWeight = FontWeight.Bold, fontFamily = FontFamily.Default, letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
        )
        var measured = measurer.measure(AnnotatedString(label), style)
        if (measured.size.width > maxW && measured.size.width > 0) {
            val scaled = fontSize * digitEm(label.length) * (maxW / measured.size.width)
            style = style.copy(fontSize = scaled.coerceAtLeast(fontSize * 0.22f).sp)
            measured = measurer.measure(AnnotatedString(label), style)
        }
        drawText(
            textLayoutResult = measured,
            // توسيط بصري حسب خط الأساس: الأرقام العربية تشغل تقريباً 0.70em فوق خط الأساس
            topLeft = Offset(
                center.x - measured.size.width / 2f,
                center.y - (measured.firstBaseline - style.fontSize.toPx() * 0.35f)
            )
        )
    }
}

/* ---------------------------- الأشرطة ---------------------------- */

private val BarIcon = Color(0xFFFFE7A3)
private val BarText = Color(0xFFE8D9B0)
private val PillShape = RoundedCornerShape(50)

@Composable
private fun FloatingPill(modifier: Modifier = Modifier, alpha: Float = 0.62f, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = PillShape,
        color = Color.Black.copy(alpha = alpha),
        shadowElevation = 6.dp,
        content = content
    )
}

@Composable
private fun BarIconButton(
    icon: ImageVector, desc: String, enabled: Boolean = true,
    size: Dp = 38.dp, tint: Color = BarIcon, iconSize: Dp = 21.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier.size(size).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = tint.copy(alpha = if (enabled) 1f else 0.35f), modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun TopBar(
    title: String, subtitle: String, bgOptions: List<ReaderBackground>, bgIndex: Int,
    onIndex: () -> Unit, onQuick: () -> Unit, onFont: () -> Unit, onBg: (Int) -> Unit,
    targets: SnapshotStateMap<String, Rect>, onMenuOpen: (Boolean) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(menu) { onMenuOpen(menu) }
    DisposableEffect(Unit) { onDispose { onMenuOpen(false) } }
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FloatingPill {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BarIconButton(Icons.Default.Menu, "الفهرس", modifier = Modifier.guideTarget("index", targets)) { onIndex() }
                Column(Modifier.padding(end = 14.dp)) {
                    Text(
                        title, color = BarIcon, fontFamily = LocalQuranFont.current,
                        fontSize = 16.sp, maxLines = 1
                    )
                    Text(subtitle, color = BarText, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        FloatingPill {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BarIconButton(Icons.Default.Explore, "الانتقال السريع", modifier = Modifier.guideTarget("quick", targets)) { onQuick() }
                BarIconButton(Icons.Default.FormatSize, "حجم الخط", modifier = Modifier.guideTarget("font", targets)) { onFont() }
                Box {
                    BarIconButton(Icons.Default.Palette, "الخلفية", modifier = Modifier.guideTarget("bg", targets)) { menu = true }
                    DropdownMenu(menu, { menu = false }) {
                        bgOptions.forEachIndexed { i, o ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier.size(22.dp).clip(CircleShape).background(o.color)
                                                .border(if (i == bgIndex.coerceIn(0, bgOptions.lastIndex)) 2.dp else 1.dp, Gold, CircleShape)
                                        )
                                        Spacer(Modifier.width(10.dp)); Text(o.label)
                                    }
                                },
                                onClick = { onBg(i); menu = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** أزرار التحكم العائمة: المشغل الصوتي + التنقل + التكرار + التمرير التلقائي + السرعة. */
@Composable
private fun PlayerPanel(
    audioMode: AudioMode, playing: Boolean, message: String?, approx: Boolean,
    pos: Long, dur: Long, hasPrev: Boolean, hasNext: Boolean,
    onPrevSurah: () -> Unit, onNextSurah: () -> Unit, onPrevAyah: () -> Unit, onNextAyah: () -> Unit,
    onPlay: () -> Unit, onSeek: (Float) -> Unit, onRepeat: () -> Unit,
    autoScroll: Boolean, onAutoScroll: () -> Unit,
    speed: Float, onSpeed: (Float) -> Unit, onSpeedDone: () -> Unit,
    targets: SnapshotStateMap<String, Rect>,
) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    // لا تظهر أي رسالة عن الصوت إلا عند الضغط على التشغيل (message) أو أثناء التشغيل الفعلي
    val status: String? = message ?: when {
        audioMode == AudioMode.NONE -> null
        approx && playing -> "الحصري · تزامن تقريبي (ملف سورة كاملة)"
        playing -> "القارئ: محمود خليل الحصري"
        else -> null
    }

    Column(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (status != null) FloatingPill(alpha = 0.50f) {
            Text(
                status, fontSize = 10.sp, color = BarText, maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        FloatingPill(Modifier.fillMaxWidth().guideTarget("seek", targets), alpha = 0.40f) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 2.dp)) {
                SlimSlider(
                    value = drag ?: frac,
                    onValueChange = { drag = it },
                    onValueChangeFinished = { drag?.let(onSeek); drag = null },
                    enabled = dur > 0,
                    activeColor = Gold,
                    inactiveColor = Color.White.copy(alpha = 0.26f)
                )
            }
        }

        FloatingPill(Modifier.fillMaxWidth(), alpha = 0.62f) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BarIconButton(Icons.Default.SkipNext, "السورة السابقة", enabled = hasPrev, modifier = Modifier.guideTarget("prevSurah", targets)) { onPrevSurah() }
                BarIconButton(Icons.Default.ChevronRight, "الآية السابقة", modifier = Modifier.guideTarget("prevAyah", targets)) { onPrevAyah() }
                Box(
                    Modifier.guideTarget("play", targets).size(52.dp).clip(CircleShape)
                        .background(if (playing) Gold else Gold.copy(alpha = 0.92f))
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "تشغيل",
                        tint = Color.Black, modifier = Modifier.size(30.dp)
                    )
                }
                BarIconButton(Icons.Default.ChevronLeft, "الآية التالية", modifier = Modifier.guideTarget("nextAyah", targets)) { onNextAyah() }
                BarIconButton(Icons.Default.SkipPrevious, "السورة التالية", enabled = hasNext, modifier = Modifier.guideTarget("nextSurah", targets)) { onNextSurah() }
                BarIconButton(Icons.Default.Repeat, "التكرار", modifier = Modifier.guideTarget("repeat", targets)) { onRepeat() }
                // زر التمرير التلقائي: أكبر وأبرز
                Box(
                    Modifier.guideTarget("auto", targets).size(44.dp).clip(CircleShape)
                        .background(if (autoScroll) Gold else Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = onAutoScroll),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.SwapVert, "تمرير تلقائي",
                        tint = if (autoScroll) Color.Black else BarIcon, modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        FloatingPill(Modifier.fillMaxWidth().guideTarget("speed", targets), alpha = 0.40f) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("بطيء", fontSize = 10.sp, color = BarText)
                Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    SlimSlider(
                        value = speed, onValueChange = onSpeed, onValueChangeFinished = onSpeedDone,
                        activeColor = Gold, inactiveColor = Color.White.copy(alpha = 0.26f)
                    )
                }
                Text("سريع", fontSize = 10.sp, color = BarText)
            }
        }
    }
}

/** تكرار: نطاق من آية إلى آية + عدد المرات + متابعة السورة التالية. */
@Composable
private fun RepeatDialog(
    n: Int, cfg: RepeatCfg, autoNext: Boolean,
    onApply: (RepeatCfg, Boolean) -> Unit, onDismiss: () -> Unit,
) {
    var from by remember { mutableStateOf(cfg.from.toString()) }
    var to by remember { mutableStateOf(cfg.to.toString()) }
    var times by remember { mutableStateOf(cfg.times) }
    var next by remember { mutableStateOf(autoNext) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("التكرار", color = Gold, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("نطاق الآيات (من 1 إلى ${QuranMarks.ar(n)})", color = GoldSoft, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = from, onValueChange = { from = it.filter(Char::isDigit).take(3) },
                        label = { Text("من الآية") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = to, onValueChange = { to = it.filter(Char::isDigit).take(3) },
                        label = { Text("إلى الآية") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text("عدد مرات التكرار", color = GoldSoft, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 3, 5, 10, 0).forEach { t ->
                        Chip(if (t == 0) "∞" else "$t", times == t) { times = t }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("متابعة السورة التالية تلقائياً", Modifier.weight(1f))
                    Switch(
                        checked = next, onCheckedChange = { next = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Gold)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val f = (from.toIntOrNull() ?: 1).coerceIn(1, n)
                val t = (to.toIntOrNull() ?: n).coerceIn(f, n)
                onApply(RepeatCfg(f, t, times), next)
            }) { Text("تطبيق", color = Gold) }
        },
        dismissButton = { TextButton(onDismiss) { Text("إلغاء", color = Gold) } }
    )
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) Gold else Gold.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    }
}

/* ---------------------------- أدوات مساعدة ---------------------------- */

/** مدة بقاء الأزرار على الشاشة قبل إخفائها تلقائياً (بالمللي ثانية). */
private const val AUTO_HIDE_MS = 2000L

/** يستدعي onTouch عند أي لمس داخل الشريط دون استهلاك الحدث (لإعادة تشغيل مؤقت الإخفاء). */
private fun Modifier.onBarTouch(onTouch: () -> Unit) = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            onTouch()
        }
    }
}

@Composable
private fun ImmersiveEffect(immersive: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val c = WindowCompat.getInsetsController(window, view)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (immersive) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(Unit) {
        onDispose {
            (view.context as? Activity)?.window?.let {
                WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

private fun Modifier.pinchToZoom(onZoom: (Float) -> Unit, onEnd: () -> Unit) =
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var zoomed = false
            do {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                if (ev.changes.size >= 2) {
                    val z = ev.calculateZoom()
                    if (z != 1f) { onZoom(z); zoomed = true }
                    ev.changes.forEach { it.consume() }
                }
            } while (ev.changes.any { it.pressed })
            if (zoomed) onEnd()
        }
    }
