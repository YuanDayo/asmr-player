package com.kiite.player.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.kiite.player.core.LibraryScanner
import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ScanResult
import com.kiite.player.core.ScriptFormat
import com.kiite.player.core.ScriptParser
import com.kiite.player.core.TagIO
import com.kiite.player.core.TagWriteResult
import com.kiite.player.pdf.PdfBoxTextExtractor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** 扫描、解析台本、读写标签。所有磁盘操作都在 IO 线程。 */
interface LibraryDataSource {
    suspend fun scan(
        root: File,
        isCancelled: () -> Boolean = { false },
        onProgress: ((com.kiite.player.core.ScanProgress) -> Unit)? = null,
        previous: com.kiite.player.core.ScanResult? = null,
    ): com.kiite.player.core.ScanResult

    suspend fun loadCache(): com.kiite.player.core.ScanResult?

    suspend fun parseScript(path: String): com.kiite.player.core.ParsedScript

    suspend fun readEmbeddedLyrics(trackPath: String): String?

    suspend fun countAudioFiles(dir: File): Int

    fun extractZip(archivePath: String, intoDir: File? = null): Int

    suspend fun loadManualLinks(): Map<String, String>

    suspend fun saveManualLink(trackPath: String, scriptPath: String)

    suspend fun clearManualLink(trackPath: String)

    /**
     * 路径重新定位后整体替换手动指定（B3）：改写前先备份旧文件为 `manual-links.json.bak`。
     * 默认实现回落到逐条写入，方便测试替身不实现也能编译。
     */
    suspend fun replaceManualLinks(links: Map<String, String>) {
        links.forEach { (track, script) -> saveManualLink(track, script) }
    }

    /** 已从曲库移除、但本地文件仍保留的作品目录（重扫时不复活）。 */
    suspend fun loadHiddenProjects(): Set<String> = emptySet()

    suspend fun saveHiddenProjects(paths: Set<String>) = Unit

    /** 台本匹配报告里被标记为「无台本 / 忽略」的音频路径（不再重复提醒）。 */
    suspend fun loadIgnoredScriptTracks(): Set<String> = emptySet()

    suspend fun saveIgnoredScriptTracks(paths: Set<String>) = Unit

    /** 真正删除本地目录；返回是否有文件被删掉。 */
    suspend fun deleteProjectFiles(path: String): Boolean = false
}

class LibraryRepository(private val context: Context) : LibraryDataSource {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val cacheFile: File get() = File(context.filesDir, "library-cache.json")

    private val hiddenFile: File get() = File(context.filesDir, "hidden-projects.json")

    val parser: ScriptParser by lazy { ScriptParser(PdfBoxTextExtractor(context)) }

    /**
     * 增量扫描：没有显式传 previous 时自动用磁盘缓存。
     * 快照一致时 LibraryScanner 直接复用上轮关联结果，不再重跑台本匹配。
     */
    override suspend fun scan(
        root: File,
        isCancelled: () -> Boolean,
        onProgress: ((com.kiite.player.core.ScanProgress) -> Unit)?,
        previous: com.kiite.player.core.ScanResult?,
    ): ScanResult = withContext(Dispatchers.IO) {
        val prev = previous ?: loadCache()?.takeIf { it.rootPath == root.absolutePath }
        val result = LibraryScanner().scan(root, isCancelled, onProgress, prev)
        runCatching { cacheFile.writeText(json.encodeToString(ScanResult.serializer(), result)) }
        result
    }

    override suspend fun loadCache(): ScanResult? = withContext(Dispatchers.IO) {
        if (!cacheFile.isFile) return@withContext null
        runCatching { json.decodeFromString(ScanResult.serializer(), cacheFile.readText()) }.getOrNull()
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        runCatching { cacheFile.delete() }
        Unit
    }

    override suspend fun loadHiddenProjects(): Set<String> = withContext(Dispatchers.IO) {
        if (!hiddenFile.isFile) return@withContext emptySet()
        runCatching {
            json.decodeFromString(ListSerializer(String.serializer()), hiddenFile.readText()).toSet()
        }.getOrDefault(emptySet())
    }

    override suspend fun saveHiddenProjects(paths: Set<String>) = withContext(Dispatchers.IO) {
        runCatching {
            hiddenFile.writeText(json.encodeToString(ListSerializer(String.serializer()), paths.toList()))
        }
        Unit
    }

    private val ignoredScriptFile: File get() = File(context.filesDir, "ignored-script-tracks.json")

    override suspend fun loadIgnoredScriptTracks(): Set<String> = withContext(Dispatchers.IO) {
        if (!ignoredScriptFile.isFile) return@withContext emptySet()
        runCatching {
            json.decodeFromString(ListSerializer(String.serializer()), ignoredScriptFile.readText()).toSet()
        }.getOrDefault(emptySet())
    }

    override suspend fun saveIgnoredScriptTracks(paths: Set<String>) = withContext(Dispatchers.IO) {
        runCatching {
            ignoredScriptFile.writeText(
                json.encodeToString(ListSerializer(String.serializer()), paths.toList()),
            )
        }
        Unit
    }

    override suspend fun deleteProjectFiles(path: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { File(path).deleteRecursively() }.getOrDefault(false)
    }

    override suspend fun parseScript(path: String): ParsedScript = withContext(Dispatchers.IO) {
        val f = File(path)
        if (!f.isFile) ParsedScript(ScriptFormat.UNKNOWN, "", warning = "台本文件不存在")
        else parser.parse(f)
    }

    override suspend fun readEmbeddedLyrics(trackPath: String): String? = withContext(Dispatchers.IO) {
        val f = File(trackPath)
        if (!f.isFile) null else TagIO.readLyrics(f)
    }

    /**
     * 解出来的封面临时缓存上限。
     *
     * 这一层和 Coil 的磁盘缓存是**两份**：Coil 存的是「解码前的原图 / 解码后的缩略图」，
     * 这里存的是从音频标签里抽出来的原始封面。没有上限时它只增不减 —— 而且换一次封面
     * （path+size+mtime 变了就是新 key）就多一份，删掉的曲目留下的那几份永远没人回收。
     */
    private val artworkCacheLimit = 64L * 1024 * 1024
    private val artworkCacheTarget = 48L * 1024 * 1024

    /** 每 32 次写入清一次（第一次也清，升级上来的老缓存能立刻收下来）。 */
    private val artworkWrites = java.util.concurrent.atomic.AtomicInteger(0)

    /** 把音频内嵌封面解出来缓存成图片文件，交给 Coil 加载；没有内嵌封面返回 null。 */
    suspend fun artworkFile(trackPath: String): File? = withContext(Dispatchers.IO) {
        val src = File(trackPath)
        if (!src.isFile) return@withContext null
        val dir = File(context.cacheDir, "artwork")
        if (!dir.isDirectory) dir.mkdirs()
        val key = (src.absolutePath + src.length() + src.lastModified()).hashCode().toString()
        val out = File(dir, key + ".img")
        if (out.isFile && out.length() > 64) return@withContext out
        val bytes = TagIO.readArtwork(src) ?: return@withContext null
        try {
            out.writeBytes(bytes)
            val n = artworkWrites.incrementAndGet()
            if (n == 1 || n % 32 == 0) pruneArtworkCache(dir)
            if (out.length() > 0) out else null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 封面缓存超上限时按「最久没写过」删到 [artworkCacheTarget]。
     *
     * 不按真正的 LRU 排序：命中时改 lastModified 等于每次读都多一次写盘，
     * 而这一层只是「省一次标签解析」的加速缓存，被删掉也只是下次重解一次。
     * 只碰自己这个目录里的 `.img`；曲库索引、已购台账、下载的音频都不在 cacheDir 下。
     */
    private fun pruneArtworkCache(dir: File) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".img") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= artworkCacheLimit) return
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total <= artworkCacheTarget) return
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    // ---------- 写标签前的原始文件备份 ----------

    private val tagBackupDir: File get() = File(context.filesDir, "tag-backup")
    private val tagBackupManifest: File get() = File(tagBackupDir, "manifest.json")

    @Serializable
    private data class TagBackupManifest(val entries: Map<String, String> = emptyMap())

    private fun loadTagBackupManifest(): Map<String, String> {
        if (!tagBackupManifest.isFile) return emptyMap()
        return runCatching {
            json.decodeFromString(TagBackupManifest.serializer(), tagBackupManifest.readText()).entries
        }.getOrDefault(emptyMap())
    }

    /**
     * 首次改写某个音频文件前，把原始文件备份到应用内部存储。
     * 之后再次写入不再重复备份（备份里永远是最初的原始版本）。
     */
    private suspend fun backupOriginalBeforeWrite(file: File) = withContext(Dispatchers.IO) {
        if (!file.isFile) return@withContext
        runCatching {
            if (!tagBackupDir.isDirectory) tagBackupDir.mkdirs()
            val manifest = loadTagBackupManifest().toMutableMap()
            val key = file.absolutePath.hashCode().toString()
            if (manifest.containsKey(key)) return@runCatching
            val backup = File(tagBackupDir, key + "_" + file.name)
            if (backup.isFile) return@runCatching
            file.copyTo(backup, overwrite = false)
            manifest[key] = file.absolutePath
            tagBackupManifest.writeText(
                json.encodeToString(TagBackupManifest.serializer(), TagBackupManifest(manifest)),
            )
        }
    }

    /** 已备份的原始文件数量。 */
    suspend fun tagBackupCount(): Int = withContext(Dispatchers.IO) { loadTagBackupManifest().size }

    /**
     * 把所有备份的原始文件恢复回去（覆盖当前被改写的版本）。
     * 返回成功恢复的数量；原始文件已被移动/删除的条目跳过。
     */
    suspend fun restoreTagBackups(): Int = withContext(Dispatchers.IO) {
        var restored = 0
        loadTagBackupManifest().forEach { (key, path) ->
            val backup = File(tagBackupDir, key + "_" + File(path).name)
            val target = File(path)
            if (backup.isFile && target.isFile) {
                runCatching {
                    backup.copyTo(target, overwrite = true)
                    restored++
                }
            }
        }
        restored
    }

    suspend fun embed(trackPath: String, text: String): TagWriteResult = withContext(Dispatchers.IO) {
        val f = File(trackPath)
        backupOriginalBeforeWrite(f)
        TagIO.writeLyrics(f, text)
    }

    suspend fun embedFromScript(trackPath: String, scriptPath: String): TagWriteResult =
        withContext(Dispatchers.IO) {
            val parsed = parser.parse(File(scriptPath))
            if (parsed.isEmpty) {
                TagWriteResult.Failed(parsed.warning ?: "台本内容为空，无法写入")
            } else {
                val f = File(trackPath)
                backupOriginalBeforeWrite(f)
                TagIO.writeLyrics(f, parsed.plainText)
            }
        }

    /** 递归列出可进入的子目录，用于内置文件夹选择器。 */
    suspend fun listSubDirectories(dir: File): List<File> = withContext(Dispatchers.IO) {
        val children = dir.listFiles() ?: return@withContext emptyList()
        children.filter { it.isDirectory && !it.name.startsWith('.') }
            .sortedBy { it.name.lowercase() }
    }

    override suspend fun countAudioFiles(dir: File): Int = withContext(Dispatchers.IO) {
        var count = 0
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        var visited = 0
        while (stack.isNotEmpty() && visited < 4000) {
            val d = stack.removeLast()
            visited++
            val kids = d.listFiles() ?: continue
            for (k in kids) {
                if (k.isDirectory) {
                    if (!k.name.startsWith('.')) stack.addLast(k)
                } else if (k.name.substringAfterLast('.', "").lowercase() in LibraryScanner.DEFAULT_AUDIO_EXT) {
                    count++
                    if (count > 5000) return@withContext count
                }
            }
        }
        count
    }

    // ---------- 压缩包 ----------

    /**
     * 解压 zip 到同级的「<名字>_解压」文件夹，返回写出的文件数。
     * rar / 7z 没有原生支持，界面上只做「识别 + 提示」。
     */
    override fun extractZip(archivePath: String, intoDir: File?): Int {
        val src = File(archivePath)
        require(src.isFile) { "压缩包不存在" }
        val target = intoDir ?: File(src.parentFile, src.nameWithoutExtension + "_解压")
        target.mkdirs()
        val rootCanonical = target.canonicalPath
        var count = 0
        java.util.zip.ZipInputStream(java.io.BufferedInputStream(java.io.FileInputStream(src))).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                val out = File(target, entry.name)
                // 防目录穿越
                if (!out.canonicalPath.startsWith(rootCanonical)) {
                    zin.closeEntry()
                    continue
                }
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    java.io.FileOutputStream(out).use { fos -> zin.copyTo(fos) }
                    count++
                }
                zin.closeEntry()
            }
        }
        return count
    }

    // ---------- 手动指定台本 ----------

    private val manualFile: File get() = File(context.filesDir, "manual-links.json")

    override suspend fun loadManualLinks(): Map<String, String> = withContext(Dispatchers.IO) {
        if (!manualFile.isFile) return@withContext emptyMap()
        runCatching {
            json.decodeFromString(ManualLinkStore.serializer(), manualFile.readText()).links
        }.getOrDefault(emptyMap())
    }

    override suspend fun saveManualLink(trackPath: String, scriptPath: String) = withContext(Dispatchers.IO) {
        val links = (loadManualLinksInner()).toMutableMap()
        links[trackPath] = scriptPath
        manualFile.writeText(json.encodeToString(ManualLinkStore.serializer(), ManualLinkStore(links)))
    }

    override suspend fun clearManualLink(trackPath: String) = withContext(Dispatchers.IO) {
        val links = (loadManualLinksInner()).toMutableMap()
        links.remove(trackPath)
        manualFile.writeText(json.encodeToString(ManualLinkStore.serializer(), ManualLinkStore(links)))
    }

    private fun loadManualLinksInner(): Map<String, String> {
        if (!manualFile.isFile) return emptyMap()
        return runCatching {
            json.decodeFromString(ManualLinkStore.serializer(), manualFile.readText()).links
        }.getOrDefault(emptyMap())
    }

    override suspend fun replaceManualLinks(links: Map<String, String>) = withContext(Dispatchers.IO) {
        runCatching {
            if (manualFile.isFile) {
                File(manualFile.parentFile, manualFile.name + ".bak").writeBytes(manualFile.readBytes())
            }
            if (links.isEmpty()) {
                manualFile.delete()
            } else {
                manualFile.writeText(json.encodeToString(ManualLinkStore.serializer(), ManualLinkStore(links)))
            }
        }
        Unit
    }

    // ---------- 从 SAF Uri 复制到应用内部存储 ----------

    /**
     * 把用户挑的图片复制成应用内部文件并校验可解码。
     * 不依赖路径还原，因此相册 / 云盘 / 任意 provider 都能用。
     */
    suspend fun saveBackgroundImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        val out = File(context.filesDir, "custom-background.img")
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { input.copyTo(it) }
            } != null
        }.getOrDefault(false)
        if (!ok || out.length() <= 0) {
            runCatching { out.delete() }
            return@withContext null
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(out.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            runCatching { out.delete() }
            return@withContext null
        }
        out.absolutePath
    }

    /** 无法还原成路径的台本（云盘等）复制进应用内部存储后再使用。 */
    suspend fun importScript(uri: Uri): String? = withContext(Dispatchers.IO) {
        val name = displayName(uri) ?: ("imported-" + System.currentTimeMillis() + ".txt")
        val dir = File(context.filesDir, "imported-scripts")
        if (!dir.isDirectory) dir.mkdirs()
        val out = File(dir, name.replace(File.separatorChar, '_'))
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { input.copyTo(it) }
            } != null
        }.getOrDefault(false)
        if (!ok || out.length() <= 0) {
            runCatching { out.delete() }
            return@withContext null
        }
        out.absolutePath
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    // ---------- 文件选择器用 ----------

    /** 列出目录（用于导航）与台本文件（用于选择）。 */
    suspend fun listForPicker(dir: File): DirListing = withContext(Dispatchers.IO) {
        val children = dir.listFiles() ?: return@withContext DirListing(emptyList(), emptyList())
        val dirs = children
            .filter { it.isDirectory && !it.name.startsWith('.') }
            .sortedBy { it.name.lowercase() }
        val scripts = children
            .filter { it.isFile && it.name.substringAfterLast('.', "").lowercase() in LibraryScanner.DEFAULT_SCRIPT_EXT }
            .sortedBy { it.name.lowercase() }
        DirListing(dirs, scripts)
    }
}

@Serializable
private data class ManualLinkStore(val links: Map<String, String> = emptyMap())

/** 文件选择器的列表结果：目录 + 台本文件。 */
data class DirListing(val dirs: List<File>, val scripts: List<File>)
