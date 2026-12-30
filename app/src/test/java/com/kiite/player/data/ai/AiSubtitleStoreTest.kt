package com.kiite.player.data.ai

import com.kiite.player.core.ScriptFormat
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSubtitleStoreTest {

    private val tempDirs = mutableListOf<File>()

    private fun newStore(): AiSubtitleStore {
        val dir = Files.createTempDirectory("kiite-ai-sub-store").toFile()
        tempDirs.add(dir)
        return AiSubtitleStore(dir)
    }

    @After
    fun cleanup() {
        tempDirs.forEach { runCatching { it.deleteRecursively() } }
    }

    private fun sampleDoc(trackKey: String = "/music/a.mp3"): AiSubtitleDoc = AiSubtitleDoc(
        docId = "",
        trackKey = trackKey,
        trackPathAtCreation = "a.mp3",
        asr = AiAsrMeta(modelId = "sensevoice-small-int8-20240717", sourceLang = "ja"),
        lines = listOf(
            AiSubtitleLine(1000, 3000, "おはよう", "早上好", AiSubtitleLine.STATUS_DONE),
            AiSubtitleLine(4000, 6000, "またね", null, AiSubtitleLine.STATUS_FAILED),
        ),
    )

    @Test
    fun docIdIsStableSafeHex() {
        val store = newStore()
        val id1 = store.docIdFor("/music/a.mp3")
        val id2 = store.docIdFor("/music/a.mp3")
        assertEquals(id1, id2)
        assertTrue(AiSubtitleStore.isSafeDocId(id1))
        assertFalse(AiSubtitleStore.isSafeDocId("../x"))
    }

    @Test
    fun saveLoadAndDerivedSrt() {
        val store = newStore()
        val trackKey = "/music/a.mp3"
        val doc = sampleDoc(trackKey).copy(docId = store.docIdFor(trackKey))
        assertTrue(store.save(doc))
        val loaded = store.loadForTrack(trackKey)
        assertNotNull(loaded)
        assertEquals(doc, loaded)
        val srt = store.srtFile(doc.docId).readText()
        assertTrue(srt.contains("00:00:01,000 --> 00:00:03,000"))
        assertTrue(srt.contains("早上好\nおはよう"))
        assertTrue(srt.contains("1\n"))
        assertTrue(srt.contains("2\n"))
        // 未翻译/失败行回落原文，不出现 null
        assertTrue(srt.contains("またね"))
        assertFalse(srt.contains("null"))
    }

    @Test
    fun renderModes() {
        val doc = sampleDoc().copy(docId = "abc12345")
        val original = AiSubtitleRenderer.timedLines(doc, AiDisplayModes.ORIGINAL)
        assertEquals(listOf("おはよう", "またね"), original.map { it.text })
        assertEquals(1000L, original[0].startMs)
        assertEquals(3000L, original[0].endMs)

        val translated = AiSubtitleRenderer.timedLines(doc, AiDisplayModes.TRANSLATED)
        assertEquals(listOf("早上好", "またね"), translated.map { it.text })

        val bi = AiSubtitleRenderer.timedLines(doc, AiDisplayModes.BILINGUAL, translatedFirst = true)
        assertEquals("早上好\nおはよう", bi[0].text)
        assertEquals("またね", bi[1].text)

        val biReverse = AiSubtitleRenderer.timedLines(doc, AiDisplayModes.BILINGUAL, translatedFirst = false)
        assertEquals("おはよう\n早上好", biReverse[0].text)

        val parsed = AiSubtitleRenderer.toParsedScript(doc, AiDisplayModes.BILINGUAL)
        assertEquals(ScriptFormat.SRT, parsed.format)
        assertEquals(2, parsed.timedLines.size)
        assertTrue(parsed.isTimed)
        assertTrue(parsed.plainText.contains("早上好"))
    }

    @Test
    fun rendersVttWithDotTimestamps() {
        val doc = sampleDoc().copy(docId = "abc12345")
        val vtt = AiSubtitleRenderer.renderVtt(doc, AiDisplayModes.BILINGUAL, translatedFirst = true)
        assertTrue(vtt.startsWith("WEBVTT\n\n"))
        assertTrue(vtt.contains("00:00:01.000 --> 00:00:03.000"))
        assertTrue(vtt.contains("早上好\nおはよう"))
        assertTrue(vtt.contains("またね"))
        assertFalse(vtt.contains(","))
        assertEquals("01:02:03.004", AiSubtitleRenderer.formatVttTimestamp(3_723_004L))
    }

    @Test
    fun srtFixesInvalidEndTimeAndFormatsHours() {
        val doc = sampleDoc().copy(
            docId = "abc12345",
            lines = listOf(AiSubtitleLine(3_723_004L, 3_723_004L, "a", null)),
        )
        val srt = AiSubtitleRenderer.renderSrt(doc, AiDisplayModes.ORIGINAL)
        assertTrue(srt.contains("01:02:03,004 --> 01:02:03,104"))
        assertEquals("01:02:03,004", AiSubtitleRenderer.formatTimestamp(3_723_004L))
        assertEquals("00:00:00,000", AiSubtitleRenderer.formatTimestamp(-5))
    }

    @Test
    fun deleteRemovesDocSrtAndCheckpoint() {
        val store = newStore()
        val trackKey = "/music/a.mp3"
        val doc = sampleDoc(trackKey).copy(docId = store.docIdFor(trackKey))
        store.save(doc)
        store.saveCheckpoint(doc.docId, AiAsrCheckpoint(trackKey = trackKey, processedSegments = 2))
        assertTrue(store.docFile(doc.docId).isFile)
        assertTrue(store.srtFile(doc.docId).isFile)
        assertTrue(store.checkpointFile(doc.docId).isFile)
        assertTrue(store.delete(doc.docId))
        assertFalse(store.docFile(doc.docId).exists())
        assertFalse(store.srtFile(doc.docId).exists())
        assertFalse(store.checkpointFile(doc.docId).exists())
        assertNull(store.loadForTrack(trackKey))
    }

    @Test
    fun checkpointRoundTripAndClear() {
        val store = newStore()
        val id = store.docIdFor("/music/a.mp3")
        val cp = AiAsrCheckpoint(
            trackKey = "/music/a.mp3",
            processedSegments = 3,
            createdAtEpochMs = 123L,
            lines = listOf(AiSubtitleLine(0, 100, "x")),
        )
        store.saveCheckpoint(id, cp)
        assertEquals(cp, store.loadCheckpoint(id))
        store.clearCheckpoint(id)
        assertNull(store.loadCheckpoint(id))
        assertNull(store.loadCheckpoint("../evil"))
        assertFalse(store.saveCheckpoint("../evil", cp))
    }

    @Test
    fun sourcePrefsRoundTrip() {
        val store = newStore()
        assertEquals(AiSourcePrefs(), store.loadSourcePrefs())
        val prefs = AiSourcePrefs(previousSourceKey = mapOf("/a" to "embedded"), lockedSourceKey = mapOf("/a" to "embedded"))
        assertTrue(store.saveSourcePrefs(prefs))
        assertEquals(prefs, store.loadSourcePrefs())
    }
}
