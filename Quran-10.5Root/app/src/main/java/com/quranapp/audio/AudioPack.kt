package com.quranapp.audio

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.zip.ZipInputStream

/**
 * حزمة الصوت المنفصلة: ملف ZIP يحوي ملفات 001.opus و 001001.opus ...
 * تُستورد من الإعدادات وتُفك داخل مساحة التطبيق الخاصة (لا تحتاج أي صلاحيات)،
 * فيبقى التطبيق نفسه خفيفاً ويعمل الصوت بلا إنترنت.
 */
object AudioPack {
    private val NAME = Regex("^\\d{3}(\\d{3})?\\.opus$")

    fun dir(ctx: Context) = File(ctx.filesDir, "audio")

    fun count(ctx: Context): Int = dir(ctx).list()?.count { NAME.matches(it) } ?: 0

    fun clear(ctx: Context) { dir(ctx).deleteRecursively() }

    /** يفك الـ ZIP (يتجاهل أي مجلدات داخله وأي ملف لا يطابق الاسم) ويعيد عدد الملفات. */
    fun import(ctx: Context, uri: Uri, onProgress: (Int) -> Unit): Int {
        val out = dir(ctx).apply { mkdirs() }
        val input = ctx.contentResolver.openInputStream(uri) ?: throw FileNotFoundException()
        var n = 0
        ZipInputStream(BufferedInputStream(input, 1 shl 16)).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                if (e.isDirectory) continue
                val base = e.name.substringAfterLast('/').substringAfterLast('\\')
                if (!NAME.matches(base)) continue          // يمنع أي مسار خارج المجلد
                val tmp = File(out, "$base.part")
                tmp.outputStream().buffered().use { zin.copyTo(it) }
                val dst = File(out, base)
                if (dst.exists()) dst.delete()
                tmp.renameTo(dst)
                n++
                if (n % 50 == 0) onProgress(n)
            }
        }
        onProgress(n)
        return n
    }
}
