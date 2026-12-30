package com.kiite.player.data.ai

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiModelCatalogTest {

    private val sha = "a".repeat(64)

    private fun validJson(
        modelId: String = "m1",
        filePath: String = "model.bin",
        url: String = "https://example.com/model.bin",
        size: Long = 10L,
        dependsOn: String = "[]",
    ): String = """
        {
          "schemaVersion": 1,
          "models": [
            {
              "modelId": "$modelId",
              "displayName": "Test Model",
              "kind": "asr",
              "sizeBytes": $size,
              "licenseId": "MIT",
              "licenseTextAsset": "licenses/test.txt",
              "dependsOn": $dependsOn,
              "files": [
                { "path": "$filePath", "sizeBytes": $size, "sha256": "$sha", "urls": ["$url"] }
              ]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parseAcceptsValidCatalog() {
        val catalog = AiModelCatalogLoader.parse(validJson())
        assertEquals(1, catalog.models.size)
        val m = catalog.require("m1")
        assertEquals(AiModelKinds.ASR, m.kind)
        assertEquals(10L, m.totalBytes)
        assertEquals(m.sizeBytes, m.totalBytes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsDuplicateModelId() {
        val json = """
            {
              "schemaVersion": 1,
              "models": [
                {"modelId":"m1","displayName":"A","kind":"asr","sizeBytes":10,"licenseId":"MIT","licenseTextAsset":"licenses/a.txt","files":[{"path":"a.bin","sizeBytes":10,"sha256":"$sha","urls":["https://example.com/a"]}]},
                {"modelId":"m1","displayName":"B","kind":"mt","sizeBytes":10,"licenseId":"MIT","licenseTextAsset":"licenses/b.txt","files":[{"path":"b.bin","sizeBytes":10,"sha256":"$sha","urls":["https://example.com/b"]}]}
              ]
            }
        """.trimIndent()
        AiModelCatalogLoader.parse(json)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsPathTraversal() {
        AiModelCatalogLoader.parse(validJson(filePath = "../evil.bin"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsAbsolutePath() {
        AiModelCatalogLoader.parse(validJson(filePath = "/system/evil.bin"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsBackslash() {
        AiModelCatalogLoader.parse(validJson(filePath = "sub\\evil.bin"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsHttpUrl() {
        AiModelCatalogLoader.parse(validJson(url = "http://example.com/model.bin"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsSizeMismatch() {
        AiModelCatalogLoader.parse(
            validJson(size = 10L).replaceFirst("\"sizeBytes\": 10,", "\"sizeBytes\": 11,"),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsBadSha() {
        AiModelCatalogLoader.parse(validJson().replace(sha, "zz".repeat(32)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseRejectsUnknownDependency() {
        AiModelCatalogLoader.parse(validJson(dependsOn = "[\"missing-model\"]"))
    }

    @Test
    fun safePathCheck() {
        assertTrue(AiModelCatalogLoader.isSafeRelativePath("model.int8.onnx"))
        assertTrue(AiModelCatalogLoader.isSafeRelativePath("sub/model.onnx"))
        assertFalse(AiModelCatalogLoader.isSafeRelativePath(""))
        assertFalse(AiModelCatalogLoader.isSafeRelativePath(".."))
        assertFalse(AiModelCatalogLoader.isSafeRelativePath("a/../b"))
        assertFalse(AiModelCatalogLoader.isSafeRelativePath("C:model.onnx"))
    }

    @Test
    fun bundledCatalogIsValidAndLicensesExist() {
        val asset = locateAsset("ai_models_catalog.json")
        val catalog = AiModelCatalogLoader.parse(asset.readText())
        assertTrue(catalog.models.isNotEmpty())
        val kinds = catalog.models.map { it.kind }.toSet()
        assertTrue("目录必须包含 ASR 默认模型", AiModelKinds.ASR in kinds)
        assertTrue("目录必须包含 VAD", AiModelKinds.VAD in kinds)
        assertTrue("目录必须包含默认本地翻译模型", AiModelKinds.MT in kinds)
        for (m in catalog.models) {
            val lic = locateAsset(m.licenseTextAsset)
            assertTrue("缺少许可文本: ${m.licenseTextAsset}", lic.isFile && lic.length() > 100)
        }
        // 推荐组合应为 SenseVoice + Silero VAD + Hy-MT3，约 1.6 GB
        val rec = catalog.recommended()
        assertTrue(rec.any { it.kind == AiModelKinds.ASR })
        assertTrue(rec.any { it.kind == AiModelKinds.VAD })
        assertTrue(rec.any { it.kind == AiModelKinds.MT })
        val total = rec.sumOf { it.sizeBytes }
        assertTrue("推荐组合体积应在 1.5–1.7 GB，实际 $total", total in 1_500_000_000L..1_700_000_000L)
        assertNotNull(catalog.find("sensevoice-small-int8-20240717"))
    }

    @Test
    fun bundledCatalogIncludesOptionalQwen3Asr() {
        val catalog = AiModelCatalogLoader.parse(locateAsset("ai_models_catalog.json").readText())
        val qwen = catalog.find("qwen3-asr-0.6b-int8-20260325")
        assertNotNull("目录应包含 Qwen3-ASR 可选高精度包", qwen)
        qwen!!
        assertEquals(AiModelKinds.ASR, qwen.kind)
        assertEquals(987_015_347L, qwen.sizeBytes)
        assertEquals(6, qwen.files.size)
        assertTrue(qwen.files.any { it.path == "tokenizer/vocab.json" })
        assertFalse("Qwen3-ASR 不进入默认推荐组合", qwen.recommended)
        assertTrue("Qwen3-ASR 依赖公共 VAD 组件", qwen.dependsOn.contains("silero-vad"))
    }

    private fun locateAsset(rel: String): File {
        val candidates = listOf(
            File("src/main/assets/$rel"),
            File("app/src/main/assets/$rel"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("找不到资产 $rel（已尝试 ${candidates.joinToString { it.absolutePath }}，user.dir=${System.getProperty("user.dir")}）")
    }
}
