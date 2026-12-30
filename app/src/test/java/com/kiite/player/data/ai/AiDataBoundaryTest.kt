package com.kiite.player.data.ai

import com.kiite.player.data.UserDataAssets
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 备份 / 换机边界：AI 字幕随用户数据走；模型、凭据、checkpoint、来源偏好不进备份。 */
class AiDataBoundaryTest {

    @Test
    fun aiSubtitleDocsAndSrtAreBackedUpAndTransferred() {
        assertTrue(UserDataAssets.isBackupPath("ai-subtitles/docs/abc123.json"))
        assertTrue(UserDataAssets.isTransferPath("ai-subtitles/docs/abc123.json"))
        assertTrue(UserDataAssets.isBackupPath("ai-subtitles/srt/abc123.srt"))
        assertTrue(UserDataAssets.isTransferPath("ai-subtitles/srt/abc123.srt"))
    }

    @Test
    fun modelsCredentialsCheckpointsAndPrefsAreExcluded() {
        val excluded = listOf(
            "ai-models/sensevoice-small-int8-20240717/model.int8.onnx",
            "ai-models/hy-mt3-1.8b-q4km/Hy-MT3-1.8B-Q4_K_M.gguf",
            "ai-models/.download/hy-mt3-1.8b-q4km/x.part",
            "ai-credentials/profile-1.enc",
            "ai-cloud-config.json",
            "ai-subtitles/checkpoints/abc123.json",
            "ai-subtitles/source-prefs.json",
        )
        for (path in excluded) {
            assertFalse("不应进入备份: $path", UserDataAssets.isBackupPath(path))
            assertFalse("不应进入换机: $path", UserDataAssets.isTransferPath(path))
        }
    }
}
