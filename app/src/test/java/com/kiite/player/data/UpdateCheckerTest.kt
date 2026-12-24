package com.kiite.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    // —— 纯版本比较 ——
    @Test fun newerPatch() = assertTrue(UpdateChecker.isNewer("1.5.3", "1.5.2"))
    @Test fun olderIsNotNewer() = assertFalse(UpdateChecker.isNewer("1.5.1", "1.5.2"))
    @Test fun sameIsNotNewer() = assertFalse(UpdateChecker.isNewer("1.5.2", "1.5.2"))
    @Test fun minorBeatsPatch() = assertTrue(UpdateChecker.isNewer("1.6", "1.5.9"))
    @Test fun majorBeatsMinor() = assertTrue(UpdateChecker.isNewer("2.0.0", "1.9.9"))
    @Test fun shorterVersionPadsWithZero() = assertFalse(UpdateChecker.isNewer("1.5", "1.5.0"))
    @Test fun stableBeatsOwnPrerelease() = assertTrue(UpdateChecker.isNewer("2.5.2", "2.5.2-beta1"))

    // —— 更新通道策略：正式版用户只收正式版 ——
    private fun should(latest: String, current: String, latestCode: Int = 0, currentCode: Int = 0, pre: Boolean = false) =
        UpdateChecker.shouldUpdate(latest, latestCode, pre, current, currentCode)

    @Test fun stableUserGetsNextStable() = assertTrue(should("2.5.2", "2.5.1"))
    @Test fun stableUserIgnoresBeta() = assertFalse(should("2.5.2-beta1", "2.5.1"))
    @Test fun stableUserIgnoresBetaEvenWithHigherCode() =
        assertFalse(should("2.6.0-beta1", "2.5.1", latestCode = 99, currentCode = 53))

    @Test fun betaUserGetsStable() = assertTrue(should("2.5.2", "2.5.2-beta1"))
    @Test fun betaUserGetsNextBeta() = assertTrue(should("2.5.2-beta2", "2.5.2-beta1"))
    @Test fun betaUserDoesNotDowngradeBeta() = assertFalse(should("2.5.2-beta1", "2.5.2-beta2"))
    @Test fun stableUserDoesNotDowngradeToBeta() = assertFalse(should("2.5.2-beta1", "2.5.2"))
    @Test fun noDowngradeToOlderStable() = assertFalse(should("2.5.1", "2.5.2"))
    @Test fun sameVersionIsNotUpdate() = assertFalse(should("2.5.2", "2.5.2"))

    // —— versionCode 优先 ——
    @Test fun versionCodeDrivesDecision() {
        assertTrue(should("2.5.2", "2.5.1", latestCode = 55, currentCode = 53))
        assertFalse(should("2.5.2", "2.5.1", latestCode = 53, currentCode = 53))
    }

    // —— 预发布标记来自 API 时同样拦 ——
    @Test fun apiPrereleaseFlagBlocksStableUser() =
        assertFalse(should("2.6.0", "2.5.1", pre = true))

    // —— 多来源合并：测试版用户不能被 version.json 的「正式版更旧」挡住 ——
    private val shaA = "a".repeat(64)
    private val shaB = "b".repeat(64)

    private fun cand(
        tag: String,
        code: Int = 0,
        apk: String? = null,
        sha: String? = null,
        pre: Boolean = false,
    ) = UpdateChecker.Candidate(
        tag = tag,
        versionCode = code,
        info = UpdateInfo(
            tag = "v$tag",
            url = "https://github.com/YuanDayo/asmr-player/releases",
            apkUrl = apk,
            sha256 = sha,
            prerelease = pre,
        ),
    )

    @Test fun betaUserGetsNewerBetaEvenWhenVersionJsonListsOlderStable() {
        val best = UpdateChecker.pickBest(
            listOf(
                cand("2.6.2", 102, apk = "https://example.com/a.apk", sha = shaA),
                cand("2.6.3-beta8", apk = "https://example.com/b.apk", sha = shaB, pre = true),
            ),
            current = "2.6.3-beta7",
            currentCode = 109,
        )
        assertEquals("2.6.3-beta8", best?.tag)
        assertEquals("v2.6.3-beta8", best?.info?.tag)
        assertNotNull(best?.info?.apkUrl)
    }

    @Test fun stableUserIgnoresNewerBetaCandidates() {
        val best = UpdateChecker.pickBest(
            listOf(
                cand("2.6.2", 102, apk = "https://example.com/a.apk", sha = shaA),
                cand("2.6.3-beta8", apk = "https://example.com/b.apk", sha = shaB, pre = true),
            ),
            current = "2.6.2",
            currentCode = 102,
        )
        assertNull(best)
    }

    @Test fun stableUserStillGetsNewerStable() {
        val best = UpdateChecker.pickBest(
            listOf(cand("2.6.4", 112, apk = "https://example.com/c.apk", sha = shaB)),
            current = "2.6.2",
            currentCode = 102,
        )
        assertEquals("2.6.4", best?.tag)
    }

    @Test fun sameVersionFromTwoSourcesPrefersOneWithApkAndDigest() {
        val best = UpdateChecker.pickBest(
            listOf(
                cand("2.6.3-beta8", apk = "https://example.com/b.apk"),          // 例如网页源：只有版本号
                cand("2.6.3-beta8", apk = "https://example.com/b.apk", sha = shaB),
            ),
            current = "2.6.3-beta7",
            currentCode = 109,
        )
        assertEquals(shaB, best?.info?.sha256)
    }

    @Test fun versionCodeDecidesWhenBothSourcesProvideIt() {
        val best = UpdateChecker.pickBest(
            listOf(
                cand("2.6.3-beta8", 110, apk = "https://example.com/b.apk", sha = shaB, pre = true),
                cand("2.6.4", 111, apk = "https://example.com/c.apk", sha = shaA),
            ),
            current = "2.6.3-beta7",
            currentCode = 109,
        )
        assertEquals("2.6.4", best?.tag)
    }

    @Test fun olderCandidatesAreIgnored() {
        val best = UpdateChecker.pickBest(
            listOf(cand("2.6.3-beta6", 108, pre = true), cand("2.6.2", 102)),
            current = "2.6.3-beta7",
            currentCode = 109,
        )
        assertNull(best)
    }

    // —— sha256.txt 资产解析（GitHub 资产 digest 缺失时的兜底） ——
    @Test fun parseShaFileMatchesExactApkName() {
        val txt = shaB + "  ./com.kiite.player-2.6.3-beta8.apk\n"
        assertEquals(shaB, UpdateChecker.parseShaFile(txt, "com.kiite.player-2.6.3-beta8.apk"))
        assertNull(UpdateChecker.parseShaFile(txt, "com.kiite.player-2.6.3-beta9.apk"))
        assertNull(UpdateChecker.parseShaFile("not a hash", "com.kiite.player-2.6.3-beta8.apk"))
    }
}
