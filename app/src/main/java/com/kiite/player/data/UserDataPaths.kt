package com.kiite.player.data

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 恢复 / 一键换机后的旧路径重写（A2）。
 *
 * 备份数据里记录的绝对路径（自定义封面映射值、手动台本对应关系、文件锚点、下载任务路径等）
 * 在换目录后会失效，这里在写盘后统一改写：
 *  - 旧曲库根目录 → 新曲库根目录；
 *  - 已知旧 filesDir → 新 filesDir；来源未知时按托管资产目录名（`custom-covers/`、
 *    `imported-scripts/`）与 `custom-background.img` 文件名匹配到新 filesDir。
 *
 * 无法映射的绝对路径保留原记录并返回提示，不在加载时静默丢弃。
 */
data class PathRewriteContext(
    val oldRoot: String? = null,
    val newRoot: String? = null,
    val oldFilesDir: String? = null,
    val newFilesDir: String,
)

data class RewriteTextResult(
    val text: String,
    val unmapped: List<String> = emptyList(),
    val failed: Boolean = false,
)

object UserDataPaths {

    private val json = Json { ignoreUnknownKeys = true }

    /** 重写单个路径字符串；非绝对路径原样返回。 */
    fun rewriteString(value: String, ctx: PathRewriteContext): String {
        if (!value.startsWith("/")) return value
        val newFiles = ctx.newFilesDir.trimEnd('/')
        ctx.oldFilesDir?.trimEnd('/')?.takeIf { it.isNotEmpty() }?.let { oldFiles ->
            if (oldFiles != newFiles) {
                if (value == oldFiles) return newFiles
                if (value.startsWith("$oldFiles/")) return newFiles + value.removePrefix(oldFiles)
            }
        }
        for (asset in UserDataAssets.ASSETS) {
            if (asset.kind != UserDataAssets.Kind.BINARY) continue
            if (asset.isDirectory) {
                val marker = "/" + asset.path
                val idx = value.indexOf(marker)
                if (idx >= 0) {
                    val rel = asset.path + value.substring(idx + marker.length)
                    if (UserDataAssets.isSafeRelative(rel)) {
                        val candidate = File(newFiles, rel)
                        if (candidate.isFile) return candidate.absolutePath
                    }
                }
            } else if (value.endsWith("/" + asset.path)) {
                val candidate = File(newFiles, asset.path)
                if (candidate.isFile) return candidate.absolutePath
            }
        }
        val oldRoot = ctx.oldRoot?.trimEnd('/')?.takeIf { it.isNotEmpty() }
        val newRoot = ctx.newRoot?.trimEnd('/')?.takeIf { it.isNotEmpty() }
        if (oldRoot != null && newRoot != null && oldRoot != newRoot) {
            if (value == oldRoot) return newRoot
            if (value.startsWith("$oldRoot/")) return newRoot + value.removePrefix(oldRoot)
        }
        return value
    }

    private fun isMapped(value: String, ctx: PathRewriteContext): Boolean {
        fun under(prefix: String?): Boolean {
            val p = prefix?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return false
            return value == p || value.startsWith("$p/")
        }
        return under(ctx.newRoot) || under(ctx.newFilesDir) || under(ctx.oldRoot)
    }

    private fun rewriteElement(
        element: JsonElement,
        ctx: PathRewriteContext,
        unmapped: LinkedHashSet<String>,
    ): JsonElement {
        return when (element) {
            is JsonObject -> {
                val map = LinkedHashMap<String, JsonElement>()
                for ((key, value) in element) {
                    val newKey = rewriteString(key, ctx)
                    if (key.startsWith("/") && newKey == key && !isMapped(key, ctx)) unmapped.add(key)
                    map[newKey] = rewriteElement(value, ctx, unmapped)
                }
                JsonObject(map)
            }
            is JsonArray -> JsonArray(element.map { rewriteElement(it, ctx, unmapped) })
            is JsonPrimitive -> {
                if (!element.isString) {
                    element
                } else {
                    val raw = element.content
                    val next = rewriteString(raw, ctx)
                    if (raw.startsWith("/") && next == raw && !isMapped(raw, ctx)) unmapped.add(raw)
                    JsonPrimitive(next)
                }
            }
        }
    }

    /** 重写 JSON 文本里的所有绝对路径（对象键与字符串值）；非 JSON 原样返回并标记失败。 */
    fun rewriteJsonText(text: String, ctx: PathRewriteContext): RewriteTextResult {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull()
            ?: return RewriteTextResult(text, failed = true)
        val unmapped = LinkedHashSet<String>()
        val rewritten = rewriteElement(root, ctx, unmapped)
        val out = json.encodeToString(JsonElement.serializer(), rewritten)
        return RewriteTextResult(out, unmapped.toList())
    }

    /** 重写单个已写入的数据文件（仅对 [UserDataAssets.Asset.needsPathRewrite] 的资产调用）。 */
    fun rewriteInstalledFile(
        filesDir: File,
        relativePath: String,
        ctx: PathRewriteContext,
        warnings: MutableList<String>,
    ) {
        val asset = UserDataAssets.assetOf(relativePath) ?: return
        if (!asset.needsPathRewrite) return
        val file = File(filesDir, relativePath)
        if (!file.isFile) return
        val text = runCatching { file.readText() }.getOrNull()
        if (text == null) {
            warnings.add("「" + asset.label + "」读取失败，未重写其中的旧路径")
            return
        }
        val result = rewriteJsonText(text, ctx)
        if (result.failed) {
            warnings.add("「" + asset.label + "」不是预期格式，未重写其中的旧路径")
            return
        }
        if (result.text != text && !AtomicFiles.writeText(file, result.text)) {
            warnings.add("「" + asset.label + "」写入失败，未重写其中的旧路径")
            return
        }
        if (result.unmapped.isNotEmpty()) {
            warnings.add(
                "「" + asset.label + "」中有 " + result.unmapped.size + " 条路径无法自动重写，已保留原记录",
            )
        }
    }

    /** 一键换机接收完成后：重写所有已落盘、含路径引用数据文件里的旧路径，返回提示列表。 */
    fun rewriteInstalledFiles(filesDir: File, ctx: PathRewriteContext): List<String> {
        val warnings = ArrayList<String>()
        for (asset in UserDataAssets.ASSETS) {
            if (asset.isDirectory || !asset.needsPathRewrite || !asset.transfer) continue
            rewriteInstalledFile(filesDir, asset.path, ctx, warnings)
        }
        return warnings
    }

    /** 重写设置里记录的绝对路径（自定义背景、上次播放与播放队列）；曲库/下载根目录由调用方决定。 */
    fun rewriteSettings(settings: AppSettings, ctx: PathRewriteContext): AppSettings {
        fun rw(value: String?): String? = value?.let { rewriteString(it, ctx) }
        val queue = settings.playQueue.split('\n').joinToString("\n") { if (it.isBlank()) it else rewriteString(it, ctx) }
        return settings.copy(
            backgroundImage = rw(settings.backgroundImage),
            lastTrackPath = rw(settings.lastTrackPath),
            playQueue = queue,
            playQueueCurrent = rw(settings.playQueueCurrent) ?: "",
        )
    }
}
