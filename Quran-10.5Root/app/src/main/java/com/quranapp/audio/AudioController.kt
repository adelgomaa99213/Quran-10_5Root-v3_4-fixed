package com.quranapp.audio

import android.content.Context
import android.net.Uri
import java.io.File
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.quranapp.data.AudioMode
import com.quranapp.data.QuranRepository
import com.quranapp.data.Surah
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * مشغل صوتي Offline: يقرأ فقط من المسار الموحد app/src/main/assets/audio/ وبصيغة .opus فقط
 *  - ملف السورة    : 001.opus      (سورة 3 أرقام؛ 001 = الفاتحة)            ← تزامن تقريبي (بحسب طول النص)
 *  - ملفات الآيات  : 001001.opus   (سورة 3 أرقام + آية 3 أرقام، اختياري)    ← تزامن دقيق مع الآية
 * يعمل على الخيط الرئيسي (ExoPlayer) داخل ViewModel.
 */
class AudioController(private val ctx: Context, private val scope: CoroutineScope) {

    private val player: ExoPlayer = ExoPlayer.Builder(ctx).build().also {
        it.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
            true
        )
        it.setHandleAudioBecomingNoisy(true)
    }

    val isPlaying = MutableStateFlow(false)
    val currentAyah = MutableStateFlow<Int?>(null)
    val positionMs = MutableStateFlow(0L)
    val durationMs = MutableStateFlow(0L)
    val message = MutableStateFlow<String?>(null)
    val approximate = MutableStateFlow(false)

    var autoNext: Boolean = true
    var onFinished: (() -> Unit)? = null

    private class Plan(
        val surah: Surah, val mode: AudioMode, val from: Int, val to: Int, val times: Int, val bounds: DoubleArray
    ) {
        var left = times
        var positioned = false
    }

    private var plan: Plan? = null
    private var ticker: Job? = null

    /** المسار الموحد للصوت داخل assets (app/src/main/assets/audio/) والامتداد الوحيد المدعوم. */
    private companion object {
        const val AUDIO_DIR = "audio"
        const val AUDIO_EXT = "opus"
    }

    // الملفات من حزمة الصوت المستوردة (مساحة التطبيق) + أي ملفات ضمن assets
    private fun scan(): Set<String> =
        ((runCatching { ctx.assets.list(AUDIO_DIR) }.getOrNull() ?: emptyArray()).toSet() +
            (AudioPack.dir(ctx).list()?.toSet() ?: emptySet()))

    @Volatile private var names: Set<String> = scan()

    /** يعيد فحص الملفات بعد استيراد حزمة الصوت أو حذفها. */
    fun refresh() { names = scan() }

    /** يعيد اسم الملف SSS.opus أو SSSAAA.opus إن كان موجوداً في assets/audio، وإلا null. */
    private fun find(base: String): String? = "$base.$AUDIO_EXT".takeIf { names.contains(it) }
    private fun surahFile(s: Int): String? = find("%03d".format(s))
    private fun ayahFile(s: Int, a: Int): String? = find("%03d%03d".format(s, a))
    private fun assetUri(name: String): Uri {
        val f = File(AudioPack.dir(ctx), name)
        return if (f.exists()) Uri.fromFile(f) else Uri.parse("asset:///$AUDIO_DIR/$name")
    }

    fun modeOf(surah: Surah): AudioMode = when {
        ayahFile(surah.number, 1) != null -> AudioMode.AYAH
        surahFile(surah.number) != null -> AudioMode.SURAH
        else -> AudioMode.NONE
    }

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying.value = playing }

            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                if (plan?.mode == AudioMode.AYAH) currentAyah.value = item?.mediaId?.toIntOrNull()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    val p = plan ?: return
                    if (p.mode == AudioMode.SURAH) loopOrFinish(startMs(p, player.duration)) else finish()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                message.value = "تعذّر تشغيل الملف الصوتي"
                stopInternal()
            }
        })
    }

    /** يبدأ التشغيل من آية إلى آية؛ times = 0 تكرار لا نهائي. */
    fun start(surah: Surah, fromAyah: Int, toAyah: Int, times: Int) {
        stopInternal()
        message.value = null
        val mode = modeOf(surah)
        if (mode == AudioMode.NONE) {
            message.value = "لا توجد ملفات صوتية — استورد حزمة الصوت من الإعدادات"
            return
        }
        val n = surah.ayahs.size
        val from = fromAyah.coerceIn(1, n)
        val to = toAyah.coerceIn(from, n)
        approximate.value = mode == AudioMode.SURAH
        if (mode == AudioMode.AYAH) {
            val reps = if (times == 0) 1 else times
            val items = ArrayList<MediaItem>()
            for (r in 0 until reps) {
                for (a in from..to) {
                    val f = ayahFile(surah.number, a)
                    if (f != null) {
                        items.add(MediaItem.Builder().setMediaId(a.toString()).setUri(assetUri(f)).build())
                    }
                }
            }
            if (items.isEmpty()) { message.value = "لا توجد ملفات للنطاق المحدد"; return }
            plan = Plan(surah, mode, from, to, times, DoubleArray(0))
            player.repeatMode = if (times == 0) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
            player.setMediaItems(items)
        } else {
            plan = Plan(surah, mode, from, to, times, boundsOf(surah))
            player.repeatMode = Player.REPEAT_MODE_OFF
            val sf = surahFile(surah.number) ?: run { message.value = "ملف السورة غير موجود"; return }
            player.setMediaItem(MediaItem.Builder().setMediaId("surah").setUri(assetUri(sf)).build())
        }
        player.prepare()
        player.play()
        startTicker()
    }

    fun toggle() {
        if (plan == null) return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun hasPlan() = plan != null

    fun nextAyah() {
        val p = plan ?: return
        if (p.mode == AudioMode.AYAH) player.seekToNextMediaItem()
        else seekToAyah(p, (currentAyah.value ?: p.from) + 1)
    }

    fun prevAyah() {
        val p = plan ?: return
        if (p.mode == AudioMode.AYAH) player.seekToPreviousMediaItem()
        else seekToAyah(p, (currentAyah.value ?: p.from) - 1)
    }

    fun seekTo(ms: Long) { if (plan != null) player.seekTo(ms) }

    fun stop() = stopInternal()

    fun clearMessage() { message.value = null }

    fun release() {
        ticker?.cancel()
        player.release()
    }

    /* ------------------------------ داخلي ------------------------------ */

    private fun seekToAyah(p: Plan, ayah: Int) {
        val dur = player.duration
        if (dur <= 0 || dur == C.TIME_UNSET) return
        val t = ayah.coerceIn(p.from, p.to)
        player.seekTo((p.bounds[t - 1] * dur).toLong())
        currentAyah.value = t
    }

    private fun startMs(p: Plan, dur: Long): Long =
        if (dur <= 0 || dur == C.TIME_UNSET) 0L else (p.bounds[p.from - 1] * dur).toLong()

    private fun loopOrFinish(startMs: Long) {
        val p = plan ?: return
        if (p.times == 0 || p.left > 1) {
            if (p.times != 0) p.left--
            player.seekTo(startMs)
            player.play()
        } else {
            finish()
        }
    }

    private fun finish() {
        val cb = if (autoNext) onFinished else null
        stopInternal()
        if (cb != null) scope.launch { cb() }
    }

    private fun stopInternal() {
        ticker?.cancel()
        ticker = null
        plan = null
        player.stop()
        player.clearMediaItems()
        isPlaying.value = false
        currentAyah.value = null
        positionMs.value = 0L
        durationMs.value = 0L
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (plan != null) {
                val dur = player.duration
                val pos = player.currentPosition.coerceAtLeast(0L)
                positionMs.value = pos
                durationMs.value = if (dur == C.TIME_UNSET || dur < 0) 0L else dur
                val p = plan
                if (p != null && p.mode == AudioMode.SURAH && dur > 0 && dur != C.TIME_UNSET && player.isPlaying) {
                    if (!p.positioned) {
                        p.positioned = true
                        if (p.from > 1) player.seekTo(startMs(p, dur))
                    } else {
                        currentAyah.value = ayahAt(p, pos.toDouble() / dur)
                        val end = (p.bounds[p.to] * dur).toLong()
                        if (pos >= end - 120) loopOrFinish(startMs(p, dur))
                    }
                }
                delay(200)
            }
        }
    }

    private fun ayahAt(p: Plan, f: Double): Int {
        val n = p.surah.ayahs.size
        for (i in 1..n) if (f < p.bounds[i]) return i
        return n
    }

    /** حدود تقديرية لكل آية (نسبة من طول الملف) بحسب عدد الحروف؛ البسملة تُضاف للآية الأولى. */
    private fun boundsOf(s: Surah): DoubleArray {
        val w = DoubleArray(s.ayahs.size) {
            (QuranRepository.normalize(s.ayahs[it].text).replace(" ", "").length + 3).toDouble()
        }
        s.basmala?.let { w[0] += QuranRepository.normalize(it).replace(" ", "").length.toDouble() }
        val total = w.sum()
        val b = DoubleArray(w.size + 1)
        var acc = 0.0
        for (i in w.indices) { acc += w[i]; b[i + 1] = acc / total }
        return b
    }
}
