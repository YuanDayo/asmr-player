package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudTrackSelectorTest {

    private fun file(path: String, low: String? = null) = CloudFileCandidate(
        path = path,
        streamUrl = "https://cdn.example.com/stream/" + path,
        downloadUrl = "https://cdn.example.com/download/" + path,
        lowStreamUrl = low,
    )

    @Test
    fun `cross format folders collapse into one queue`() {
        val files = listOf(
            file("MP3/01 Intro.mp3"),
            file("WAV/01 Intro.wav"),
            file("MP3/02 Next.mp3"),
            file("WAV/02 Next.wav"),
            file("FLAC/01 Intro.flac"),
        )
        val sel = CloudTrackSelector.select(files)
        assertEquals(listOf("01 Intro", "02 Next"), sel.main.map { it.title })
        assertEquals(listOf("MP3/01 Intro.mp3", "MP3/02 Next.mp3"), sel.main.map { it.relativePath })
        assertEquals(2, sel.main[0].alternatives.size)
        assertTrue(sel.bonuses.isEmpty())
    }

    @Test
    fun `se variants and format buckets merge to one slot`() {
        val files = listOf(
            file("SEあり/01.mp3"),
            file("SEなし/01.mp3"),
            file("MP3/SEなし/01.mp3"),
        )
        val sel = CloudTrackSelector.select(files)
        assertEquals(1, sel.main.size)
        assertEquals("01", sel.main[0].title)
        assertEquals(2, sel.main[0].alternatives.size)
    }

    @Test
    fun `bonus folder excluded by default and appended at bottom optionally`() {
        val files = listOf(
            file("特典/おまけ.mp3"),
            file("MP3/01 本編.mp3"),
            file("MP3/02 本編.mp3"),
        )
        val sel = CloudTrackSelector.select(files)
        assertEquals(listOf("01 本編", "02 本編"), sel.main.map { it.title })
        assertEquals(listOf("おまけ"), sel.bonuses.map { it.title })
        assertFalse(sel.queue(false).any { it.isBonus })
        assertTrue(sel.queue(true).last().isBonus)
    }

    @Test
    fun `natural order sorts track2 before track10 and disc1 before disc2`() {
        val files = listOf(
            file("Disc 2/Track10.mp3"),
            file("Disc 1/Track2.mp3"),
            file("Disc 1/Track10.mp3"),
            file("Disc 2/Track1.mp3"),
        )
        val sel = CloudTrackSelector.select(files)
        assertEquals(
            listOf("Disc 1/Track2.mp3", "Disc 1/Track10.mp3", "Disc 2/Track1.mp3", "Disc 2/Track10.mp3"),
            sel.main.map { it.relativePath },
        )
    }

    @Test
    fun `low quality preference chooses candidate with low stream`() {
        val files = listOf(
            file("MP3/01.mp3"),
            file("WAV/01.wav", low = "https://fast.example.com/01.m4a"),
        )
        val normal = CloudTrackSelector.select(files)
        assertEquals("MP3/01.mp3", normal.main.single().selected.path)
        val low = CloudTrackSelector.select(files, lowQualityPreferred = true)
        assertEquals("WAV/01.wav", low.main.single().selected.path)
        assertEquals("https://fast.example.com/01.m4a", low.main.single().selected.lowStreamUrl)
    }

    @Test
    fun `subtitles match double extension and prefer simplified chinese`() {
        val files = listOf(file("MP3/Track01.mp3"), file("MP3/Track02.mp3"))
        val subs = listOf(
            CloudSubtitleCandidate("MP3/Track01.wav.ja.vtt", "https://cdn/ja.vtt"),
            CloudSubtitleCandidate("MP3/Track01.zh-TW.vtt", "https://cdn/tw.vtt"),
            CloudSubtitleCandidate("MP3/Track01.wav.zh-CN.vtt", "https://cdn/cn.vtt"),
            CloudSubtitleCandidate("MP3/Track02.vtt", "https://cdn/02.vtt"),
        )
        val sel = CloudTrackSelector.select(files, subs)
        assertEquals("https://cdn/cn.vtt", sel.main[0].subtitle?.url)
        assertEquals("zh-hans", CloudTrackSelector.subtitleLanguage(sel.main[0].subtitle!!.path))
        assertEquals("https://cdn/02.vtt", sel.main[1].subtitle?.url)
    }

    @Test
    fun `sibling subtitle directory matches by basename`() {
        val files = listOf(file("MP3/Track01.mp3"))
        val subs = listOf(CloudSubtitleCandidate("台本/Track01.lrc", "https://cdn/01.lrc"))
        val sel = CloudTrackSelector.select(files, subs)
        assertEquals("https://cdn/01.lrc", sel.main.single().subtitle?.url)
    }

    @Test
    fun `non audio and subtitle files are ignored as tracks`() {
        val files = listOf(
            file("MP3/01.mp3"),
            file("MP3/01.wav.vtt"),
            file("readme.txt"),
            file("cover.jpg"),
        )
        val sel = CloudTrackSelector.select(files)
        assertEquals(listOf("MP3/01.mp3"), sel.main.map { it.relativePath })
        assertTrue(CloudTrackSelector.isSubtitlePath("MP3/01.wav.vtt"))
        assertFalse(CloudTrackSelector.isAudioPath("MP3/01.wav.vtt"))
        assertNull(CloudTrackSelector.select(emptyList()).main.firstOrNull())
    }

    @Test
    fun `numbered format dirs and secut variants merge`() {
        val files = listOf(
            file("01_mp3/track01.mp3"),
            file("02_wav/track01.wav"),
            file("03_SEcut/01_mp3/track01(SECut).mp3"),
            file("01_mp3/track01.mp3.vtt"),
        )
        val sel = CloudTrackSelector.select(
            files,
            subtitles = listOf(CloudSubtitleCandidate("01_mp3/track01.mp3.vtt", "https://cdn/1.vtt")),
        )
        assertEquals(listOf("01_mp3/track01.mp3"), sel.main.map { it.relativePath })
        assertNotNull(sel.main.single().subtitle)
        assertTrue(CloudTrackSelector.isFormatDir("01_mp3"))
        assertTrue(CloudTrackSelector.isFormatDir("02_wav"))
        assertEquals(
            CloudTrackSelector.variantGroup("01_mp3/track01.mp3"),
            CloudTrackSelector.variantGroup("03_SEcut/01_mp3/track01(SECut).mp3"),
        )
    }

    @Test
    fun `real dlsite style tree picks mp3 and keeps nobgm folder separate`() {
        val files = listOf(
            file("WAV/Track1.wav", low = "https://fast/1.m4a"),
            file("WAV/Track2.wav", low = "https://fast/2.m4a"),
            file("WAV/无BGM/Track2.wav"),
            file("MP3/Track1.mp3"),
            file("MP3/Track2.mp3"),
            file("MP3/无BGM/Track2.mp3"),
            file("赠品/Track1.wav"),
        )
        val sel = CloudTrackSelector.select(files)
        assertEquals(listOf("MP3/Track1.mp3", "MP3/Track2.mp3", "MP3/无BGM/Track2.mp3"), sel.main.map { it.relativePath })
        assertNotNull(sel.bonuses.single())
        assertEquals("赠品/Track1.wav", sel.bonuses.single().relativePath)
    }
}
