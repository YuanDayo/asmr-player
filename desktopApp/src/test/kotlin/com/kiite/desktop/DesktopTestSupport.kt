package com.kiite.desktop

import com.kiite.desktop.data.Database
import com.kiite.desktop.data.PathMappingStore
import com.kiite.desktop.data.SettingsStore
import com.kiite.desktop.library.CoreScanner
import com.kiite.desktop.library.DefaultCoreScanner
import com.kiite.desktop.library.LibraryService
import com.kiite.desktop.platform.VolumeInfo
import com.kiite.desktop.platform.VolumeProbe
import java.io.File
import java.io.RandomAccessFile

class FakeVolumeProbe(
    var online: Boolean = true,
    var serial: String = "VOL-A",
    var driveType: String = "FIXED",
) : VolumeProbe {
    val probedPaths = mutableListOf<String>()
    override fun probe(rootWin: String): VolumeInfo {
        probedPaths.add(rootWin)
        val isOnline = online && File(rootWin).isDirectory
        return VolumeInfo(isOnline, if (isOnline) serial else null, driveType, "FakeVol")
    }
}

class TestEnv(
    val baseDir: File,
    openDb: Database? = null,
    val probe: FakeVolumeProbe = FakeVolumeProbe(),
    scanner: CoreScanner = DefaultCoreScanner(),
) {
    val db: Database = openDb ?: Database(File(baseDir, "kiite.db"), File(baseDir, "snapshots")).apply { open() }
    val settings: SettingsStore = SettingsStore(File(baseDir, "settings.json"))
    val mappings: PathMappingStore = PathMappingStore(db)
    val library: LibraryService = LibraryService(
        db = db,
        settings = settings,
        mappings = mappings,
        probe = probe,
        scanner = scanner,
    )

    fun close() {
        runCatching { db.close() }
    }

    companion object {
        /** 写一个合法 PCM WAV 静音文件，时长精确为 durationSec 秒，供扫描与时长解析测试。 */
        fun writeWav(file: File, durationSec: Double = 1.0, sampleRate: Int = 8000, filler: Byte = 0): File {
            file.parentFile?.mkdirs()
            val dataBytes = (sampleRate * 2 * durationSec).toInt().let { it - (it % 2) }.coerceAtLeast(2)
            RandomAccessFile(file, "rw").use { raf ->
                raf.setLength(0)
                val header = ByteArray(44)
                fun wInt(offset: Int, v: Int) {
                    header[offset] = (v and 0xFF).toByte()
                    header[offset + 1] = ((v ushr 8) and 0xFF).toByte()
                    header[offset + 2] = ((v ushr 16) and 0xFF).toByte()
                    header[offset + 3] = ((v ushr 24) and 0xFF).toByte()
                }
                header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
                wInt(4, 36 + dataBytes)
                header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
                header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
                wInt(16, 16)
                header[20] = 1; header[21] = 0
                header[22] = 1; header[23] = 0
                wInt(24, sampleRate)
                wInt(28, sampleRate * 2)
                header[32] = 2; header[33] = 0
                header[34] = 16; header[35] = 0
                header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
                wInt(40, dataBytes)
                raf.write(header)
                val chunk = ByteArray(8192) { filler }
                var left = dataBytes
                while (left > 0) {
                    val n = minOf(left, chunk.size)
                    raf.write(chunk, 0, n)
                    left -= n
                }
            }
            return file
        }
    }
}
