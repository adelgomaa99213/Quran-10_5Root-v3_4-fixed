package com.quranapp.data

data class Ayah(val number: Int, val text: String)

/** basmala: تُملأ لكل السور عدا الفاتحة (آيتها الأولى) والتوبة. */
data class Surah(val number: Int, val name: String, val ayahs: List<Ayah>, val basmala: String? = null)

/** بيانات خفيفة لشاشة الفهرس. */
data class SurahInfo(val number: Int, val name: String, val ayahCount: Int)

data class QuranData(val surahs: List<Surah>, val index: List<SurahInfo>)

/** السورة المفتوحة حالياً + الآية التي يبدأ منها القارئ (null = من البداية). */
data class Opened(val surah: Surah, val startAyah: Int?)

data class BookmarkItem(
    val surah: Int, val surahName: String, val ayah: Int, val juz: Int, val text: String, val time: Long,
)

data class LastRead(val surahNumber: Int, val surahName: String, val ayah: Int)

data class SearchHit(val surah: Int, val ayah: Int, val surahName: String, val text: String)
data class SearchResult(val total: Int, val hits: List<SearchHit>)

/** آية متكررة حرفياً + كل مواضعها (سورة، آية). */
data class MutGroup(val text: String, val positions: List<Pair<Int, Int>>)

enum class AudioMode { NONE, AYAH, SURAH }

/** إعداد التكرار: من آية إلى آية، times = عدد المرات (0 = لا نهائي). */
data class RepeatCfg(val from: Int = 1, val to: Int = 1, val times: Int = 1)

sealed interface LoadState {
    object Loading : LoadState
    object Ready : LoadState
    data class Error(val message: String) : LoadState
}
