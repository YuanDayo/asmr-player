package com.kiite.desktop.library

import com.kiite.player.core.TagIO
import java.io.File
import java.io.RandomAccessFile

/**
 * 扫描期元数据读取器（计划书 3.2 / 4.3）：
 * - 时长：纯 JVM 文件头/容器解析（WAV/FLAC/MP3 Xing+CBR/M4A mvhd/OGG granule），不逐个拉起外部进程、不打开播放引擎；
 * - 内嵌歌词：仅 MP3 / FLAC / M4A 调用 `TagIO.readLyrics`；ogg/opus/ape/wav 直接返回 null（不报错冒充）；
 * - 严禁调用 `TagIO.writeLyrics`。
 */
object MediaMetadataReader {

    private val lyricContainers = setOf("mp3", "flac", "m4a")

    fun readEmbeddedLyrics(file: File): String? {
        val ext = file.extension.lowercase(java.util.Locale.ROOT)
        if (ext !in lyricContainers) return null
        return runCatching { TagIO.readLyrics(file) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun readDurationMs(file: File): Long? {
        if (!file.isFile || file.length() <= 12L) return null
        return runCatching {
            when (file.extension.lowercase(java.util.Locale.ROOT)) {
                "wav", "wave" -> wavDurationMs(file)
                "flac" -> flacDurationMs(file)
                "mp3" -> mp3DurationMs(file)
                "m4a", "m4b", "mp4", "m4v", "mov" -> mp4MvhdDurationMs(file)
                "ogg", "oga", "opus" -> oggDurationMs(file)
                else -> null
            }
        }.getOrNull()?.takeIf { it > 0L }
    }

    fun readLyricsAndDuration(file: File): Pair<Long?, String?> =
        readDurationMs(file) to readEmbeddedLyrics(file)

    // ── WAV RIFF ──────────────────────────────────────────────────────────────
    private fun wavDurationMs(f: File): Long? {
        RandomAccessFile(f, "r").use { raf ->
            val hdr = ByteArray(12)
            if (raf.read(hdr) != 12 || String(hdr, 0, 4, Charsets.US_ASCII) != "RIFF") return null
            if (String(hdr, 8, 4, Charsets.US_ASCII) != "WAVE") return null
            var byteRate: Long = 0
            var pos = 12L
            while (pos + 8 <= raf.length()) {
                raf.seek(pos)
                val ch = ByteArray(8)
                if (raf.read(ch) != 8) break
                val id = String(ch, 0, 4, Charsets.US_ASCII)
                val size = u32le(ch, 4)
                when (id) {
                    "fmt " -> {
                        if (size < 16) return null
                        val fmt = ByteArray(16)
                        raf.readFully(fmt)
                        byteRate = u32le(fmt, 8)
                    }
                    "data" -> {
                        val dataBytes = if (size == 0xFFFFFFFFL || size <= 0L) (raf.length() - (pos + 8)).coerceAtLeast(0L) else size
                        if (byteRate <= 0L) return null
                        return dataBytes * 1000L / byteRate
                    }
                }
                pos += 8L + size + (size and 1L)
            }
            return null
        }
    }

    private fun u32le(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFF) or ((b[off + 1].toLong() and 0xFF) shl 8) or
            ((b[off + 2].toLong() and 0xFF) shl 16) or ((b[off + 3].toLong() and 0xFF) shl 24)

    // ── FLAC STREAMINFO ───────────────────────────────────────────────────────
    private fun flacDurationMs(f: File): Long? {
        RandomAccessFile(f, "r").use { raf ->
            val magic = ByteArray(4)
            if (raf.read(magic) != 4 || String(magic, Charsets.US_ASCII) != "fLaC") return null
            val blockHeader = ByteArray(4)
            if (raf.read(blockHeader) != 4) return null
            val type = blockHeader[0].toInt() and 0x7F
            if (type != 0) return null
            val len = ((blockHeader[1].toInt() and 0xFF) shl 16) or ((blockHeader[2].toInt() and 0xFF) shl 8) or (blockHeader[3].toInt() and 0xFF)
            if (len < 18) return null
            val info = ByteArray(len)
            if (raf.read(info) != len) return null
            // info[10..17] = sampleRate(20b), channels-1(3b), bps-1(5b), totalSamples(36b)
            val b10 = info[10].toLong() and 0xFF
            val b11 = info[11].toLong() and 0xFF
            val b12 = info[12].toLong() and 0xFF
            val b13 = info[13].toLong() and 0xFF
            val sampleRate = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
            var totalSamples = ((b12 and 0x0F) shl 32) or (b13 shl 24)
            for (i in 14..17) {
                totalSamples = (totalSamples shl 8) or (info[i].toLong() and 0xFF)
            }
            if (sampleRate <= 0L || totalSamples <= 0L) return null
            return totalSamples * 1000L / sampleRate
        }
    }

    // ── MP3 frame header + Xing/Info ──────────────────────────────────────────
    private val brV1L3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
    private val brV2L3 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0)
    private val srBase = intArrayOf(44100, 48000, 32000, 0)

    private fun mp3DurationMs(f: File): Long? {
        RandomAccessFile(f, "r").use { raf ->
            var start = 0L
            val id3 = ByteArray(10)
            raf.seek(0)
            if (raf.read(id3) == 10 && id3[0] == 'I'.code.toByte() && id3[1] == 'D'.code.toByte() && id3[2] == '3'.code.toByte()) {
                val size = ((id3[6].toInt() and 0x7F) shl 21) or ((id3[7].toInt() and 0x7F) shl 14) or
                    ((id3[8].toInt() and 0x7F) shl 7) or (id3[9].toInt() and 0x7F)
                start = 10L + size + (if ((id3[5].toInt() and 0x10) != 0) 10L else 0L)
            }
            val searchLen = (raf.length() - start).coerceAtMost(131072L).coerceAtLeast(0L)
            if (searchLen < 4L) return null
            val buf = ByteArray(searchLen.toInt())
            raf.seek(start)
            raf.readFully(buf)
            var off = -1
            var i = 0
            while (i <= buf.size - 4) {
                if ((buf[i].toInt() and 0xFF) == 0xFF && (buf[i + 1].toInt() and 0xE0) == 0xE0) {
                    val v = (buf[i + 1].toInt() shr 3) and 3
                    val layer = (buf[i + 1].toInt() shr 1) and 3
                    val bi = (buf[i + 2].toInt() shr 4) and 0xF
                    val si = (buf[i + 2].toInt() shr 2) and 3
                    if (v != 1 && layer != 0 && bi != 0 && bi != 15 && si != 3) {
                        off = i
                        break
                    }
                }
                i++
            }
            if (off < 0) return null
            val ver = (buf[off + 1].toInt() shr 3) and 3 // 3=MPEG1, 2=MPEG2, 0=MPEG2.5
            val layer = (buf[off + 1].toInt() shr 1) and 3 // 1=Layer III, 2=II, 3=I
            val bi = (buf[off + 2].toInt() shr 4) and 0xF
            val si = (buf[off + 2].toInt() shr 2) and 3
            val channelMode = (buf[off + 3].toInt() shr 6) and 3
            val bitrateKbps: Int = when {
                layer == 1 -> if (ver == 3) brV1L3[bi] else brV2L3[bi] // Layer III
                layer == 2 -> if (ver == 3) brV1L3[bi] else brV2L3[bi] // 近似 Layer II（仅无 Xing 兜底）
                else -> if (ver == 3) brV1L3[bi] else brV2L3[bi]
            }
            val srDiv = if (ver == 3) 1 else if (ver == 2) 2 else 4
            val sampleRate = srBase[si] / srDiv
            val samplesPerFrame = when (layer) {
                3 -> 384
                2 -> 1152
                else -> if (ver == 3) 1152 else 576
            }
            if (bitrateKbps <= 0 || sampleRate <= 0) return null

            // Xing / Info VBR header
            val xingOffset = off + if (ver == 3) {
                if (channelMode == 3) 21 else 36
            } else {
                if (channelMode == 3) 13 else 21
            }
            if (xingOffset + 16 <= buf.size) {
                val tag = String(buf, xingOffset, 4, Charsets.US_ASCII)
                if (tag == "Xing" || tag == "Info") {
                    val flags = ((buf[xingOffset + 7].toInt() and 0xFF)) or
                        ((buf[xingOffset + 6].toInt() and 0xFF) shl 8) or
                        ((buf[xingOffset + 5].toInt() and 0xFF) shl 16) or
                        ((buf[xingOffset + 4].toInt() and 0xFF) shl 24)
                    if ((flags and 0x01) != 0) {
                        val frames = ((buf[xingOffset + 11].toLong() and 0xFF)) or
                            ((buf[xingOffset + 10].toLong() and 0xFF) shl 8) or
                            ((buf[xingOffset + 9].toLong() and 0xFF) shl 16) or
                            ((buf[xingOffset + 8].toLong() and 0xFF) shl 24)
                        if (frames > 0L) return frames * samplesPerFrame * 1000L / sampleRate
                    }
                }
            }
            val audioBytes = (raf.length() - (start + off)).coerceAtLeast(0L)
            return audioBytes * 8L / bitrateKbps // 字节*8 / kbps == ms
        }
    }

    // ── MP4 / M4A mvhd atom ───────────────────────────────────────────────────
    private fun mp4MvhdDurationMs(f: File): Long? {
        RandomAccessFile(f, "r").use { raf ->
            return findMvhd(raf, 0L, raf.length())
        }
    }

    private fun findMvhd(raf: RandomAccessFile, from: Long, to: Long): Long? {
        var pos = from
        while (pos + 8 <= to) {
            raf.seek(pos)
            val hdr = ByteArray(8)
            if (raf.read(hdr) != 8) return null
            var size = ((hdr[0].toLong() and 0xFF) shl 24) or ((hdr[1].toLong() and 0xFF) shl 16) or
                ((hdr[2].toLong() and 0xFF) shl 8) or (hdr[3].toLong() and 0xFF)
            val type = String(hdr, 4, 4, Charsets.US_ASCII)
            var headerSize = 8L
            if (size == 1L) {
                val ext = ByteArray(8)
                if (raf.read(ext) != 8) return null
                size = 0L
                for (b in ext) size = (size shl 8) or (b.toLong() and 0xFF)
                headerSize = 16L
            } else if (size == 0L) {
                size = to - pos
            }
            if (size < headerSize) return null
            when (type) {
                "moov" -> {
                    findMvhd(raf, pos + headerSize, (pos + size).coerceAtMost(to))?.let { return it }
                }
                "mvhd" -> {
                    raf.seek(pos + headerSize)
                    val body = ByteArray(24)
                    if (raf.read(body) < 20) return null
                    val version = body[0].toInt() and 0xFF
                    if (version == 1) {
                        if (size < headerSize + 32) return null
                        val more = ByteArray(32)
                        raf.seek(pos + headerSize)
                        raf.readFully(more)
                        val ts = ((more[20].toLong() and 0xFF) shl 24) or ((more[21].toLong() and 0xFF) shl 16) or
                            ((more[22].toLong() and 0xFF) shl 8) or (more[23].toLong() and 0xFF)
                        var dur = 0L
                        for (i in 24 until 32) dur = (dur shl 8) or (more[i].toLong() and 0xFF)
                        if (ts > 0L && dur > 0L && dur != -1L) return dur * 1000L / ts
                    } else {
                        val ts = ((body[12].toLong() and 0xFF) shl 24) or ((body[13].toLong() and 0xFF) shl 16) or
                            ((body[14].toLong() and 0xFF) shl 8) or (body[15].toLong() and 0xFF)
                        val dur = ((body[16].toLong() and 0xFF) shl 24) or ((body[17].toLong() and 0xFF) shl 16) or
                            ((body[18].toLong() and 0xFF) shl 8) or (body[19].toLong() and 0xFF)
                        if (ts > 0L && dur > 0L && dur != 0xFFFFFFFFL) return dur * 1000L / ts
                    }
                }
            }
            pos += size
        }
        return null
    }

    // ── OGG / Opus granule ────────────────────────────────────────────────────
    private fun oggDurationMs(f: File): Long? {
        RandomAccessFile(f, "r").use { raf ->
            val head = ByteArray(minOf(4096L, raf.length()).toInt())
            raf.seek(0)
            raf.readFully(head)
            val headIdx = findOggS(head, 0)
            if (headIdx < 0 || headIdx + 28 > head.size) return null
            val packets = String(head, Charsets.ISO_8859_1)
            val isOpus = packets.contains("OpusHead")
            val sampleRate: Long = if (isOpus) 48000L else {
                val vIdx = packets.indexOf("\u0001vorbis")
                if (vIdx < 0 || vIdx + 16 > head.size) return null
                u32le(head, vIdx + 12)
            }
            if (sampleRate <= 0L) return null
            val preSkip: Long = if (isOpus) {
                val oIdx = packets.indexOf("OpusHead")
                if (oIdx >= 0 && oIdx + 12 <= head.size) ((head[oIdx + 10].toInt() and 0xFF) or ((head[oIdx + 11].toInt() and 0xFF) shl 8)).toLong() else 0L
            } else 0L

            val tailLen = minOf(131072L, raf.length()).toInt()
            val tail = ByteArray(tailLen)
            raf.seek(raf.length() - tailLen)
            raf.readFully(tail)
            var idx = tail.size - 4
            while (idx >= 0) {
                if (tail[idx] == 'O'.code.toByte() && tail[idx + 1] == 'g'.code.toByte() && tail[idx + 2] == 'g'.code.toByte() && tail[idx + 3] == 'S'.code.toByte() && idx + 14 <= tail.size) {
                    var granule = 0L
                    for (i in 13 downTo 6) {
                        granule = (granule shl 8) or (tail[idx + i].toLong() and 0xFF)
                    }
                    if (granule > 0L) return ((granule - preSkip).coerceAtLeast(0L)) * 1000L / sampleRate
                }
                idx--
            }
            return null
        }
    }

    private fun findOggS(buf: ByteArray, from: Int): Int {
        var i = from
        while (i + 4 <= buf.size) {
            if (buf[i] == 'O'.code.toByte() && buf[i + 1] == 'g'.code.toByte() && buf[i + 2] == 'g'.code.toByte() && buf[i + 3] == 'S'.code.toByte()) return i
            i++
        }
        return -1
    }
}
