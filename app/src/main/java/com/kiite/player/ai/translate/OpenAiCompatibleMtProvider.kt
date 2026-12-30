package com.kiite.player.ai.translate

import com.kiite.player.data.ai.CloudAiHttpClient
import com.kiite.player.data.ai.CloudAiHttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * 云端 OpenAI 兼容翻译后端：`POST {baseUrl}/chat/completions`（`stream=false`）。
 *
 * 只上传字幕文本（system + user 消息），不涉及音频；Key 由 [apiKeyProvider] 从加密存储读取，
 * 不落日志。返回内容同样走 [SubtitleAligner] 严格校验，拒答 / 截断 / 少翻一行都按失败处理。
 */
class OpenAiCompatibleMtProvider(
    private val http: CloudAiHttpClient,
    private val baseUrl: String,
    private val model: String,
    private val apiKeyProvider: () -> String?,
    private val temperature: Float = 0.3f,
    private val maxTokens: Int? = null,
    override val id: String = "cloud",
) : TranslationProvider {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override suspend fun translateBatch(
        lines: List<TranslationLine>,
        sourceLang: String,
        targetLang: String,
        options: MtOptions,
    ): List<TranslationLine> {
        if (lines.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            val key = apiKeyProvider()?.trim().orEmpty()
            if (key.isEmpty()) {
                throw CloudAiHttpException(0, "未配置 API Key，请先在云端 API 设置中填写", retryable = false)
            }
            val hits = TranslationPrompts.matchedGlossary(lines, options.glossary)
            val system = TranslationPrompts.systemPrompt(targetLang, options, hits)
            val user = TranslationPrompts.userPrompt(lines)
            val requestBody = buildJsonObject {
                put("model", model)
                put("stream", false)
                put("temperature", temperature)
                put("max_tokens", maxTokens ?: estimateMaxTokens(lines))
                putJsonArray("messages") {
                    addJsonObject {
                        put("role", "system")
                        put("content", system)
                    }
                    addJsonObject {
                        put("role", "user")
                        put("content", user)
                    }
                }
            }
            val url = endpointUrl(baseUrl)
            if (url.isEmpty()) throw CloudAiHttpException(0, "未配置 Base URL", retryable = false)
            val respText = http.postJson(url, key, requestBody.toString())

            val content: String
            val finishReason: String?
            val refusal: String?
            try {
                val root = json.parseToJsonElement(respText).jsonObject
                val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?: throw AlignmentException("云端响应缺少 choices")
                val msg = choice["message"]?.jsonObject
                content = when (val c = msg?.get("content")) {
                    is JsonPrimitive -> if (c.isString) c.content else c.toString()
                    null -> ""
                    else -> c.toString()
                }.trim()
                finishReason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull
                refusal = msg?.get("refusal")?.jsonPrimitive?.contentOrNull
            } catch (e: AlignmentException) {
                throw e
            } catch (t: Throwable) {
                throw AlignmentException("云端响应不是合法 JSON：${t.message ?: t.javaClass.simpleName}")
            }

            if (!refusal.isNullOrBlank()) {
                throw AlignmentException("该批被云端服务内容审核拒绝，可切换本地模型")
            }
            if (content.isEmpty()) {
                val errText = runCatching {
                    json.parseToJsonElement(respText).jsonObject["error"]?.toString()
                }.getOrNull()
                if (!errText.isNullOrBlank() && errText != "null") {
                    throw CloudAiHttpException(0, "云端返回错误：${errText.take(160)}", retryable = false)
                }
                throw AlignmentException("云端返回空内容")
            }
            if (finishReason == "content_filter") {
                throw AlignmentException("该批被云端服务内容审核拒绝，可切换本地模型")
            }
            if (finishReason == "length") {
                throw AlignmentException("云端输出达到长度上限被截断")
            }
            try {
                SubtitleAligner.toLines(content, lines)
            } catch (e: AlignmentException) {
                val reason = if (SubtitleAligner.looksLikeRefusal(content)) {
                    "该行被云端服务拒绝翻译或输出不是译文，可切换本地模型"
                } else {
                    e.message ?: "云端译文的行号对齐失败"
                }
                throw AlignmentException(reason)
            }
        }
    }

    companion object {
        /** Base URL 归一化：去尾斜杠；已是完整 `/chat/completions` 就复用，否则拼上。 */
        fun endpointUrl(baseUrl: String): String {
            val b = baseUrl.trim().trimEnd('/')
            if (b.isEmpty()) return ""
            return if (b.endsWith("/chat/completions")) b else "$b/chat/completions"
        }

        fun modelsUrl(baseUrl: String): String {
            val b = baseUrl.trim().trimEnd('/')
            if (b.isEmpty()) return ""
            val root = if (b.endsWith("/chat/completions")) b.removeSuffix("/chat/completions") else b
            return "$root/models"
        }

        fun estimateMaxTokens(lines: List<TranslationLine>): Int {
            val chars = lines.sumOf { it.text.length }
            return (chars * 2 + 256).coerceIn(256, 4096)
        }
    }
}
