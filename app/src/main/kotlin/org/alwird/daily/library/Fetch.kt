package org.alwird.daily.library

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/** Plain HTTPS downloads that continue where they stopped. */
object Fetch {
    private const val AGENT = "AlWirdDaily (+https://github.com/haitham266/al-wird-daily)"

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000; readTimeout = 25000
        setRequestProperty("User-Agent", AGENT)
    }

    /** The size the server would send, compressed when it can. */
    fun size(url: String): Long? = open(url).run {
        try { requestMethod = "HEAD"; setRequestProperty("Accept-Encoding", "gzip"); if (responseCode == 200) contentLengthLong.takeIf { it > 0 } else null } finally { disconnect() }
    }

    fun text(url: String): String = open(url).run {
        try { if (responseCode != 200) throw IOException("HTTP $responseCode"); inputStream.bufferedReader().use { it.readText() } } finally { disconnect() }
    }

    fun part(to: File) = File(to.path + ".part")
    private fun tag(to: File) = File(to.path + ".tag")

    /** [step] gets the bytes so far and the whole size (0 when unknown); it may throw to stop, and the part stays for the next time. */
    fun file(url: String, to: File, step: (Long, Long) -> Unit) = try { once(url, to, step) } catch (e: Changed) { once(url, to, step) }

    private fun once(url: String, to: File, step: (Long, Long) -> Unit) {
        to.parentFile!!.mkdirs()
        val part = part(to); val tag = tag(to)
        var got = if (tag.exists()) part.length() else 0L
        val c = open(url)
        try {
            c.setRequestProperty("Accept-Encoding", "gzip")
            if (got > 0) c.setRequestProperty("Range", "bytes=$got-")
            val code = c.responseCode
            val go = code == 206 && c.getHeaderField("Content-Range")?.startsWith("bytes $got-") == true
            // The rest must belong to the very same file as the part we have.
            if (code == 416 || (go && c.getHeaderField("ETag") != tag.readText())) { part.delete(); tag.delete(); throw Changed() }
            if (code != 200 && !go) throw IOException("HTTP $code")
            if (!go) got = 0
            val etag = c.getHeaderField("ETag")
            if (etag != null) tag.writeText(etag) else tag.delete()
            val length = c.contentLengthLong
            val whole = if (length > 0) got + length else 0L
            if (whole > 0 && to.parentFile!!.usableSpace < whole - got + 20_000_000) throw NoSpace()
            step(got, whole)
            c.inputStream.use { input -> FileOutputStream(part, go).use { out ->
                val buffer = ByteArray(32 * 1024)
                while (true) { val n = input.read(buffer); if (n < 0) break; out.write(buffer, 0, n); got += n; step(got, whole) }
            } }
            if (whole > 0 && got != whole) throw IOException("incomplete")
            if (!part.renameTo(to)) throw IOException("rename")
            tag.delete()
        } finally { c.disconnect() }
    }

    fun discard(to: File) { part(to).delete(); tag(to).delete() }

    private class Changed : IOException("changed")
    class NoSpace : IOException("space")

    fun message(e: IOException): String = when (e) {
        is NoSpace -> "لا توجد مساحة كافية في الهاتف."
        is UnknownHostException, is ConnectException -> "لا يوجد اتصال بالإنترنت."
        is SocketTimeoutException, is SocketException -> "انقطع الاتصال. سيكمل التنزيل من حيث وقف."
        else -> if (e.message?.startsWith("HTTP") == true) "لم يرد المصدر بالملف الآن. أعد المحاولة بعد قليل." else "توقف التنزيل. أعد المحاولة وسيكمل من حيث وقف."
    }
}
