package com.kiite.player.ai.translate

import java.security.MessageDigest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** 翻译文风预设（计划书 §10.2 / §9.4）。 */
object MtStyles {
    const val NATURAL = "natural"
    const val AFFECTIONATE = "affectionate"
    const val FAITHFUL = "faithful"

    val ALL: List<Pair<String, String>> = listOf(
        NATURAL to "自然口语",
        AFFECTIONATE to "亲昵称呼",
        FAITHFUL to "忠实直译",
    )

    fun label(code: String): String = ALL.firstOrNull { it.first == code }?.second ?: "自然口语"

    /** 注入提示词的文风要求；未知值回落到空串（不注入）。 */
    fun instruction(code: String): String = when (code) {
        AFFECTIONATE -> "称呼与语气更亲昵、柔和，保留亲密感，但不要添加原文没有的情节。"
        FAITHFUL -> "忠实直译，尽量贴合原文措辞与语气，不意译、不扩写。"
        NATURAL -> "采用自然口语，贴近日常对话，读起来像母语者说的话。"
        else -> ""
    }
}

/**
 * 简单术语表（原文 → 固定译法）：
 * - 存储 / 编辑格式：每行一条 `原文=译法`（`#` 开头为注释）；
 * - 支持导入导出 CSV（两列 `原文,译法`，支持双引号转义）与 JSON（`[{"source":..,"target":..}]` 或 `{"原文":"译法"}`）；
 * - [hash] 与条目顺序无关，用于翻译元数据里的 `glossaryHash`（改术语后可判断是否重翻）。
 */
object Glossary {

    fun parse(text: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val sep = line.indexOf('=').takeIf { it >= 0 } ?: line.indexOf('\t')
            if (sep <= 0) continue
            val key = line.substring(0, sep).trim()
            val value = line.substring(sep + 1).trim()
            if (key.isEmpty() || value.isEmpty()) continue
            out[key] = value
        }
        return out
    }

    /** 规范化成每行一条 `原文=译法`（保存 / 导入后回填编辑器用）。 */
    fun formatLines(glossary: Map<String, String>): String =
        glossary.entries.joinToString("\n") { (source, target) -> "$source=$target" }

    fun toJson(glossary: Map<String, String>): String = buildJsonArray {
        for ((source, target) in glossary) {
            addJsonObject {
                put("source", source)
                put("target", target)
            }
        }
    }.toString()

    fun fromJson(text: String): Map<String, String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyMap()
        val root = runCatching { Json.parseToJsonElement(trimmed) }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        when (root) {
            is JsonArray -> for (el in root) {
                val pair = when (el) {
                    is JsonObject -> {
                        val src = (el["source"] ?: el["原文"])?.jsonPrimitive?.contentOrNull
                        val dst = (el["target"] ?: el["译法"] ?: el["translation"])?.jsonPrimitive?.contentOrNull
                        if (src != null && dst != null) src.trim() to dst.trim() else null
                    }
                    is JsonArray -> el.takeIf { it.size >= 2 }
                        ?.let { arr ->
                            val src = (arr[0] as? JsonPrimitive)?.contentOrNull?.trim()
                            val dst = (arr[1] as? JsonPrimitive)?.contentOrNull?.trim()
                            if (src != null && dst != null) src to dst else null
                        }
                    else -> null
                }
                if (pair != null && pair.first.isNotEmpty() && pair.second.isNotEmpty()) out[pair.first] = pair.second
            }
            is JsonObject -> for ((k, v) in root) {
                val dst = (v as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                val src = k.trim()
                if (src.isNotEmpty() && dst.isNotEmpty()) out[src] = dst
            }
            else -> Unit
        }
        return out
    }

    fun toCsv(glossary: Map<String, String>): String {
        val sb = StringBuilder("原文,译法\n")
        for ((source, target) in glossary) {
            sb.append(csvField(source)).append(',').append(csvField(target)).append('\n')
        }
        return sb.toString()
    }

    fun fromCsv(text: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var first = true
        for (row in parseCsv(text)) {
            if (first) {
                first = false
                val head = row.map { it.trim().lowercase() }
                if (head.size >= 2 && (head[0] == "原文" || head[0] == "source") && (head[1] == "译法" || head[1] == "target")) continue
            }
            if (row.size < 2) continue
            val src = row[0].trim()
            val dst = row[1].trim()
            if (src.isNotEmpty() && dst.isNotEmpty()) out[src] = dst
        }
        return out
    }

    /** 自动识别导入内容：JSON（`{` / `[` 开头）、`原文=译法` 行格式，其余按 CSV 解析。 */
    fun parseImported(text: String): Map<String, String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyMap()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val json = fromJson(trimmed)
            if (json.isNotEmpty()) return json
        }
        val lines = parse(trimmed)
        if (lines.isNotEmpty()) return lines
        return fromCsv(trimmed)
    }

    /** 顺序无关的 SHA-256（空表返回空串）。 */
    fun hash(glossary: Map<String, String>): String {
        if (glossary.isEmpty()) return ""
        val normalized = glossary.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .sortedBy { it.key }
            .joinToString("\n") { "${it.key.trim()}=${it.value.trim()}" }
        return MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    private fun csvField(value: String): String {
        val needQuote = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needQuote) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }

    private fun parseCsv(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        fun endField() {
            row.add(field.toString())
            field.setLength(0)
        }
        fun endRow() {
            endField()
            if (row.any { it.isNotBlank() }) rows.add(row.toList())
            row.clear()
        }
        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }
                inQuotes && c == '"' -> inQuotes = false
                !inQuotes && c == '"' -> inQuotes = true
                !inQuotes && c == ',' -> endField()
                !inQuotes && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    endRow()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}
