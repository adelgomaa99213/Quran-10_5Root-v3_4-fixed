package com.quranapp.ui.reader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.quranapp.audio.AudioController
import com.quranapp.audio.AudioPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.quranapp.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.FileNotFoundException

/** ViewModel واحد مشترك (نطاق Activity) بين كل الشاشات. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ReaderViewModel(app: Application) : AndroidViewModel(app) {
    private val settingsRepo = SettingsRepository(app)
    private val quran = QuranRepository(app)
    private val appCtx: Application = app
    private val audio = AudioController(app, viewModelScope)

    /** عدد ملفات الصوت المستوردة، وحالة الاستيراد (نص للعرض أو null). */
    val audioPackCount = MutableStateFlow(AudioPack.count(app))
    val audioImport = MutableStateFlow<String?>(null)

    fun importAudioPack(uri: Uri) {
        if (audioImport.value?.startsWith("جارٍ") == true) return
        viewModelScope.launch {
            audioImport.value = "جارٍ فك الحزمة…"
            val r = runCatching {
                withContext(Dispatchers.IO) { AudioPack.import(appCtx, uri) { audioImport.value = "جارٍ فك الحزمة… $it ملف" } }
            }
            afterAudioChange()
            audioImport.value = r.fold(
                { n -> if (n == 0) "لم أجد ملفات .opus صالحة داخل الملف" else "تم استيراد $n ملفاً صوتياً" },
                { "تعذّر الاستيراد: ${it.javaClass.simpleName} — تأكد من المساحة الحرة وأن الملف ZIP سليم" }
            )
        }
    }

    fun deleteAudioPack() {
        AudioPack.clear(appCtx)
        afterAudioChange()
        audioImport.value = "تم حذف الصوت"
    }

    private fun afterAudioChange() {
        audio.stop()
        audio.refresh()
        audioPackCount.value = AudioPack.count(appCtx)
        opened.value?.surah?.let { audioMode.value = audio.modeOf(it) }
    }

    val settings = settingsRepo.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    val loadState = MutableStateFlow<LoadState>(LoadState.Loading)
    val index = MutableStateFlow<List<SurahInfo>>(emptyList())
    val query = MutableStateFlow("")
    val indexTab = MutableStateFlow(0)
    val filteredIndex = combine(index, query) { l, q -> QuranRepository.filter(l, q) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val lastRead = combine(settings, index) { st, idx ->
        idx.firstOrNull { it.number == st.lastSurah }?.let { LastRead(it.number, it.name, st.lastAyah) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val opened = MutableStateFlow<Opened?>(null)
    val hasMeanings = MutableStateFlow(false)

    /** الإشارات المرجعية (بلا حد): نص الآية كما في المصحف + السورة والآية والجزء، الأحدث أولاً. */
    val bookmarks = combine(settings, index) { st, idx ->
        if (idx.isEmpty()) emptyList() else st.bookmarks.mapNotNull { b ->
            val p = b.split(":")
            if (p.size < 3) return@mapNotNull null
            val s = p[0].toIntOrNull() ?: return@mapNotNull null
            val a = p[1].toIntOrNull() ?: return@mapNotNull null
            val name = idx.firstOrNull { it.number == s }?.name ?: return@mapNotNull null
            BookmarkItem(s, name, a, QuranMarks.juzOf(s, a), quran.ayahText(s, a) ?: "", p[2].toLongOrNull() ?: 0L)
        }.sortedByDescending { it.time }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ---------- البحث الشامل ----------
    val searchQuery = MutableStateFlow("")
    val searchResult = searchQuery
        .debounce(250)
        .mapLatest { q -> if (q.trim().length < 2) null else quran.search(q) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // ---------- المتشابهات ----------
    val mutGroups = MutableStateFlow<List<MutGroup>>(emptyList())
    val mutLoaded = MutableStateFlow(false)

    fun loadMut() {
        if (mutLoaded.value) return
        viewModelScope.launch {
            mutGroups.value = quran.mutashabihat()
            mutLoaded.value = true
        }
    }

    // ---------- الصوت ----------
    val audioPlaying = audio.isPlaying
    val audioAyah = audio.currentAyah
    val audioPos = audio.positionMs
    val audioDur = audio.durationMs
    val audioMsg = audio.message
    val audioApprox = audio.approximate
    val audioMode = MutableStateFlow(AudioMode.NONE)
    val repeatCfg = MutableStateFlow(RepeatCfg())
    val autoNext = MutableStateFlow(true)

    init {
        audio.onFinished = { playNextSurahAuto() }
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            loadState.value = LoadState.Loading
            loadState.value = try {
                index.value = quran.load().index
                hasMeanings.value = quran.hasMeanings
                LoadState.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LoadState.Error(describe(e))
            }
        }
    }

    private fun describe(e: Exception) = when (e) {
        is FileNotFoundException -> "لم يُعثر على ملف quran.json داخل app/src/main/assets (راجع README)"
        is IllegalStateException -> "ملف quran.json فارغ أو غير صالح"
        else -> "تعذّر قراءة بيانات المصحف (${e.javaClass.simpleName})"
    }

    fun setQuery(q: String) { query.value = q }
    fun setIndexTab(i: Int) { indexTab.value = i }
    fun setSearchText(q: String) { searchQuery.value = q }

    /** يفتح السورة فوراً من الذاكرة. */
    fun openSurah(number: Int, ayah: Int? = null) {
        val s = quran.surahOrNull(number) ?: return
        audio.stop()
        audio.clearMessage()
        opened.value = Opened(s, ayah)
        audioMode.value = audio.modeOf(s)
        repeatCfg.value = RepeatCfg(1, s.ayahs.size, 1)
    }

    fun nextSurah() { opened.value?.surah?.number?.let { if (it < 114) openSurah(it + 1) } }
    fun prevSurah() { opened.value?.surah?.number?.let { if (it > 1) openSurah(it - 1) } }

    private fun playNextSurahAuto() {
        val cur = opened.value?.surah?.number ?: return
        if (cur >= 114) return
        openSurah(cur + 1)
        if (audioMode.value != AudioMode.NONE) startAudio()
    }

    fun saveProgress(surah: Int, ayah: Int) {
        viewModelScope.launch { settingsRepo.setLastRead(surah, ayah) }
    }

    // ---------- تحكم الصوت ----------
    private fun startAudio() {
        val s = opened.value?.surah ?: return
        val c = repeatCfg.value
        audio.start(s, c.from, c.to, c.times)
    }

    fun toggleAudio() {
        if (audio.hasPlan()) audio.toggle() else startAudio()
    }

    fun audioNextAyah() = audio.nextAyah()
    fun audioPrevAyah() = audio.prevAyah()
    fun audioSeek(fraction: Float) { audio.seekTo((audio.durationMs.value * fraction).toLong()) }
    fun stopAudio() = audio.stop()

    fun setRepeat(cfg: RepeatCfg, next: Boolean) {
        repeatCfg.value = cfg
        autoNext.value = next
        audio.autoNext = next
        if (audio.hasPlan()) startAudio()
    }

    fun meaningOf(word: String): String? = quran.meaning(word)

    suspend fun tafsirOf(surah: Int, ayah: Int): String? = quran.tafsir(surah, ayah)

    fun toggleBookmark(surah: Int, ayah: Int) = viewModelScope.launch { settingsRepo.toggleBookmark(surah, ayah) }
    fun setTafsirSource(v: String) = viewModelScope.launch { settingsRepo.setTafsirSource(v) }
    fun setKeepScreenOn(v: Boolean) = viewModelScope.launch { settingsRepo.setKeepScreenOn(v) }
    fun setStroke(v: Int) = viewModelScope.launch { settingsRepo.setStroke(v) }
    fun setFrameStyle(v: Int) = viewModelScope.launch { settingsRepo.setFrameStyle(v) }
    fun setTutorialSeen(v: Boolean) = viewModelScope.launch { settingsRepo.setTutorialSeen(v) }
    fun clearAudioMsg() = audio.clearMessage()
    fun setFont(v: Int) = viewModelScope.launch { settingsRepo.setFont(v) }
    fun setDark(v: Boolean) = viewModelScope.launch { settingsRepo.setDark(v) }
    fun setBg(v: Int) = viewModelScope.launch { settingsRepo.setBg(v) }
    fun setSpeed(v: Float) = viewModelScope.launch { settingsRepo.setSpeed(v) }

    override fun onCleared() { audio.release() }
}
