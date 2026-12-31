package com.kiite.desktop.data

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

@Serializable
data class DesktopSettings(
    val rootId: String? = null, // 只存 RootId，绝不存根绝对路径
    val themeMode: String = "SYSTEM", // SYSTEM / LIGHT / DARK
    val fontScale: Float = 1.0f, // 1.0 / 1.15 / 1.3
    val playbackSpeed: Float = 1.0f,
    val volume: Int = 80,
    val closeToTrayWhenPlaying: Boolean = true,
    val closeToTrayPromptShown: Boolean = false,
    val windowWidth: Int = 1280,
    val windowHeight: Int = 800,
    val windowX: Int? = null,
    val windowY: Int? = null,
    val windowMaximized: Boolean = false,
    val queuePlayMode: String = "sequence", // sequence / loop / shuffle
    val gridView: Boolean = false,
)

/**
 * 设置原子写 + 损坏隔离。
 * 备份白名单明确排除：窗口位置/尺寸/最大化、关闭到托盘行为、托盘提示状态（计划书 3.4）。
 */
class SettingsStore(private val file: File) {

    @Volatile
    var current: DesktopSettings = load()
        private set

    fun update(transform: (DesktopSettings) -> DesktopSettings): DesktopSettings {
        synchronized(this) {
            val next = transform(current)
            save(next)
            current = next
            return next
        }
    }

    fun save(value: DesktopSettings) {
        val text = prettyJson.encodeToString(DesktopSettings.serializer(), value)
        AtomicTextFile.write(file, text)
    }

    private fun load(): DesktopSettings {
        if (!file.isFile) return DesktopSettings()
        return try {
            json.decodeFromString(DesktopSettings.serializer(), file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            val quarantine = File(file.parentFile, file.name + ".corrupt-" + System.currentTimeMillis())
            runCatching { file.renameTo(quarantine) }
            DesktopSettings()
        }
    }

    /** 导出可备份的设置白名单子集（纯 JSON 对象，不含设备窗口/托盘/根目录本地映射字段）。 */
    fun toBackupJsonObject(): JsonObject = buildJsonObject {
        val s = current
        put("themeMode", JsonPrimitive(s.themeMode))
        put("fontScale", JsonPrimitive(s.fontScale))
        put("playbackSpeed", JsonPrimitive(s.playbackSpeed))
        put("volume", JsonPrimitive(s.volume))
        put("queuePlayMode", JsonPrimitive(s.queuePlayMode))
        put("gridView", JsonPrimitive(s.gridView))
    }

    /** 从备份白名单恢复（绝不覆盖窗口/托盘/根映射等设备专属键）。 */
    fun applyBackupJsonObject(obj: JsonObject) {
        val allowed = setOf("themeMode", "fontScale", "playbackSpeed", "volume", "queuePlayMode", "gridView")
        val bad = obj.keys - allowed
        require(bad.isEmpty()) { "备份设置包含非白名单字段：$bad" }
        update { cur ->
            val nextMode = (obj["themeMode"] as? JsonPrimitive)?.content ?: cur.themeMode
            require(nextMode in setOf("SYSTEM", "LIGHT", "DARK")) { "非法主题模式" }
            val speed = (obj["playbackSpeed"] as? JsonPrimitive)?.floatOrNull ?: cur.playbackSpeed
            require(speed in 0.25f..4.0f) { "非法倍速" }
            val vol = (obj["volume"] as? JsonPrimitive)?.intOrNull ?: cur.volume
            require(vol in 0..100) { "非法音量" }
            cur.copy(
                themeMode = nextMode,
                fontScale = (obj["fontScale"] as? JsonPrimitive)?.floatOrNull ?: cur.fontScale,
                playbackSpeed = speed,
                volume = vol,
                queuePlayMode = (obj["queuePlayMode"] as? JsonPrimitive)?.content ?: cur.queuePlayMode,
                gridView = (obj["gridView"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: cur.gridView,
            )
        }
    }

    fun checkWhitelist(obj: JsonObject) {
        val allowed = setOf("themeMode", "fontScale", "playbackSpeed", "volume", "queuePlayMode", "gridView")
        val bad = obj.keys - allowed
        require(bad.isEmpty()) { "备份设置包含非白名单字段：$bad" }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = false; encodeDefaults = true }
        private val prettyJson = Json { prettyPrint = true; encodeDefaults = true }
    }
}

object AtomicTextFile {
    fun write(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (file.exists()) {
            if (!tmp.renameTo(file)) {
                java.nio.file.Files.move(
                    tmp.toPath(), file.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                )
            }
        } else {
            if (!tmp.renameTo(file)) {
                java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
}
