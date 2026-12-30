package com.kiite.player.domain.ai

import com.kiite.player.data.ai.AiSourcePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitlePresentationResolverTest {

    private val track = "/music/a.mp3"

    private fun resolve(
        manualTimed: Boolean = false,
        embedded: Boolean = false,
        remote: Boolean = false,
        ai: Boolean = true,
        autoSwitch: Boolean = true,
        prefs: AiSourcePrefs = AiSourcePrefs(),
    ) = SubtitlePresentationResolver.resolve(
        trackKey = track,
        manualTimed = manualTimed,
        embeddedAvailable = embedded,
        remoteAvailable = remote,
        aiAvailable = ai,
        autoSwitchEnabled = autoSwitch,
        prefs = prefs,
    )

    @Test
    fun manualTimedScriptWinsOverAiAndDoesNotAutoReplace() {
        val r = resolve(manualTimed = true, ai = true, autoSwitch = true)
        assertEquals(SubtitlePresentationResolver.KEY_MANUAL, r.sourceKey)
        assertFalse(r.locked)
        assertTrue(r.aiAvailable)
    }

    @Test
    fun aiAutoSwitchesWhenNoManualTimedScript() {
        assertEquals(SubtitlePresentationResolver.KEY_AI, resolve(embedded = true).sourceKey)
        assertEquals(SubtitlePresentationResolver.KEY_AI, resolve(remote = true, embedded = true).sourceKey)
        assertEquals(SubtitlePresentationResolver.KEY_AI, resolve().sourceKey)
    }

    @Test
    fun autoSwitchDisabledFallsBackToRemoteThenEmbedded() {
        assertEquals(SubtitlePresentationResolver.KEY_REMOTE, resolve(remote = true, embedded = true, autoSwitch = false).sourceKey)
        assertEquals(SubtitlePresentationResolver.KEY_EMBEDDED, resolve(embedded = true, autoSwitch = false).sourceKey)
        // AI 仍作为兜底可用
        assertEquals(SubtitlePresentationResolver.KEY_AI, resolve(autoSwitch = false).sourceKey)
    }

    @Test
    fun remoteBeforeEmbeddedAndNoneWhenNothingAvailable() {
        assertEquals(SubtitlePresentationResolver.KEY_REMOTE, resolve(remote = true, embedded = true, ai = false, autoSwitch = true).sourceKey)
        assertEquals(SubtitlePresentationResolver.KEY_EMBEDDED, resolve(embedded = true, ai = false).sourceKey)
        assertNull(resolve(ai = false).sourceKey)
    }

    @Test
    fun userSelectedNonAiSourceIsLockedAndPreventsAutoSwitch() {
        // 用户切回内嵌歌词 → 锁定 embedded，后面 AI 稿可用也不再强切
        val prefs = SubtitlePresentationResolver.userSelect(AiSourcePrefs(), track, SubtitlePresentationResolver.KEY_EMBEDDED)
        assertEquals(SubtitlePresentationResolver.KEY_AI, prefs.previousSourceKey[track])
        val r = resolve(embedded = true, ai = true, autoSwitch = true, prefs = prefs)
        assertEquals(SubtitlePresentationResolver.KEY_EMBEDDED, r.sourceKey)
        assertTrue(r.locked)
        assertTrue(r.aiAvailable)
    }

    @Test
    fun lockSurvivesReentryAndCanBeCleared() {
        val prefs = SubtitlePresentationResolver.userSelect(AiSourcePrefs(), track, SubtitlePresentationResolver.KEY_EMBEDDED)
        // 重进播放页仍是锁定来源
        assertTrue(resolve(embedded = true, prefs = prefs).locked)
        // 清除锁定 → 恢复自动 → AI
        val cleared = SubtitlePresentationResolver.clearPrefs(prefs, track)
        val r = resolve(embedded = true, prefs = cleared)
        assertEquals(SubtitlePresentationResolver.KEY_AI, r.sourceKey)
        assertFalse(r.locked)
    }

    @Test
    fun lockedSourceUnavailableFallsBackToAuto() {
        val prefs = SubtitlePresentationResolver.userSelect(AiSourcePrefs(), track, SubtitlePresentationResolver.KEY_EMBEDDED)
        val r = resolve(embedded = false, ai = true, prefs = prefs)
        assertEquals(SubtitlePresentationResolver.KEY_AI, r.sourceKey)
        assertFalse(r.locked)
    }

    @Test
    fun switchBackReturnsPreviousSourceAndLocksIt() {
        val autoSwitched = SubtitlePresentationResolver.recordPrevious(AiSourcePrefs(), track, SubtitlePresentationResolver.KEY_EMBEDDED)
        val (prefs, prev) = SubtitlePresentationResolver.switchBack(autoSwitched, track)
        assertEquals(SubtitlePresentationResolver.KEY_EMBEDDED, prev)
        assertEquals(SubtitlePresentationResolver.KEY_EMBEDDED, prefs.lockedSourceKey[track])
        assertEquals(SubtitlePresentationResolver.KEY_AI, prefs.previousSourceKey[track])
        // 没有可切回来源
        val (same, none) = SubtitlePresentationResolver.switchBack(AiSourcePrefs(), track)
        assertNull(none)
        assertEquals(AiSourcePrefs(), same)
    }

    @Test
    fun shouldNotifyOnlyOnTransitionToUnlockedAi() {
        val auto = resolve(embedded = true)
        assertTrue(SubtitlePresentationResolver.shouldNotifyAutoSwitch(SubtitlePresentationResolver.KEY_EMBEDDED, auto))
        assertTrue(SubtitlePresentationResolver.shouldNotifyAutoSwitch(SubtitlePresentationResolver.KEY_REMOTE, auto))
        assertFalse(SubtitlePresentationResolver.shouldNotifyAutoSwitch(SubtitlePresentationResolver.KEY_AI, auto))
        assertFalse(SubtitlePresentationResolver.shouldNotifyAutoSwitch(null, auto))
        val lockedAi = resolve(prefs = SubtitlePresentationResolver.userSelect(AiSourcePrefs(), track, SubtitlePresentationResolver.KEY_AI))
        assertTrue(lockedAi.locked)
        assertFalse(SubtitlePresentationResolver.shouldNotifyAutoSwitch(SubtitlePresentationResolver.KEY_EMBEDDED, lockedAi))
        val manual = resolve(manualTimed = true)
        assertFalse(SubtitlePresentationResolver.shouldNotifyAutoSwitch(SubtitlePresentationResolver.KEY_AI, manual))
    }

    @Test
    fun recordPreviousIgnoresAiAndBlank() {
        val p0 = AiSourcePrefs()
        assertEquals(p0, SubtitlePresentationResolver.recordPrevious(p0, track, null))
        assertEquals(p0, SubtitlePresentationResolver.recordPrevious(p0, track, SubtitlePresentationResolver.KEY_AI))
        val p1 = SubtitlePresentationResolver.recordPrevious(p0, track, SubtitlePresentationResolver.KEY_REMOTE)
        assertEquals(SubtitlePresentationResolver.KEY_REMOTE, p1.previousSourceKey[track])
    }

    @Test
    fun labels() {
        assertEquals("AI 字幕", SubtitlePresentationResolver.label(SubtitlePresentationResolver.KEY_AI))
        assertEquals("内嵌歌词", SubtitlePresentationResolver.label(SubtitlePresentationResolver.KEY_EMBEDDED))
        assertEquals("无字幕", SubtitlePresentationResolver.label(null))
    }
}
