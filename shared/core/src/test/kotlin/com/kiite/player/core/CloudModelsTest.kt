package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudModelsTest {

    @Test
    fun `work keys encode and parse roundtrip`() {
        val asmr = CloudKeys.asmrWork(243448)
        assertEquals("work:asmr:243448", asmr)
        val parsedAsmr = CloudKeys.parseWork(asmr) as ParsedCloudKey.Work
        assertEquals(CloudSource.ASMR_ONE, parsedAsmr.source)
        assertEquals(243448L, parsedAsmr.asmrId)

        val dlsite = CloudKeys.dlsiteWork("rj01688387")
        assertEquals("work:dlsite:RJ01688387", dlsite)
        val parsedDlsite = CloudKeys.parseWork(dlsite) as ParsedCloudKey.Work
        assertEquals(CloudSource.DLSITE, parsedDlsite.source)
        assertEquals("RJ01688387", parsedDlsite.dlsiteCode)
    }

    @Test
    fun `invalid work keys rejected`() {
        assertNull(CloudKeys.parseWork("work:asmr:0"))
        assertNull(CloudKeys.parseWork("work:asmr:-1"))
        assertNull(CloudKeys.parseWork("work:dlsite:RJ12"))
        assertNull(CloudKeys.parseWork("work:dlsite:RJ01688387x"))
        assertNull(CloudKeys.parseWork("work:local:abc"))
        assertNull(CloudKeys.normalizeDlsiteCode("RJ12345"))
        assertNotNull(CloudKeys.normalizeDlsiteCode("RJ01688387"))
        assertNotNull(CloudKeys.normalizeDlsiteCode("VJ012345"))
    }

    @Test
    fun `track keys encode and parse roundtrip`() {
        val asmr = CloudKeys.asmrTrack(243448, "51934")
        assertEquals("remote:asmr:243448:51934", asmr)
        val pa = CloudKeys.parseTrack(asmr) as ParsedCloudKey.Track
        assertEquals(CloudSource.ASMR_ONE, pa.source)
        assertEquals("work:asmr:243448", pa.workKey)
        assertEquals(243448L, pa.asmrWorkId)
        assertEquals("51934", pa.asmrFileId)

        val dl = CloudKeys.dlsiteTrack("rj01688387", "abc123.mp3")
        assertEquals("remote:dlsite:RJ01688387:abc123.mp3", dl)
        val pd = CloudKeys.parseTrack(dl) as ParsedCloudKey.Track
        assertEquals(CloudSource.DLSITE, pd.source)
        assertEquals("work:dlsite:RJ01688387", pd.workKey)
        assertEquals("RJ01688387", pd.dlsiteCode)
        assertEquals("abc123.mp3", pd.dlsiteFileName)
        assertTrue(CloudKeys.isRemoteTrackKey(asmr))
        assertFalse(CloudKeys.isRemoteTrackKey("/storage/emulated/0/a.mp3"))
    }

    @Test
    fun `invalid track keys rejected`() {
        assertNull(CloudKeys.parseTrack("remote:asmr:0:1"))
        assertNull(CloudKeys.parseTrack("remote:asmr:243448:"))
        assertNull(CloudKeys.parseTrack("remote:dlsite:XX123:file.mp3"))
        assertNull(CloudKeys.parseTrack("remote:other:1:2"))
        assertFalse(CloudKeys.isRemoteTrackKey("remote:asmr:1"))
    }

    @Test
    fun `cloud work converts to asmr one work only for asmr source`() {
        val asmr = CloudWork(
            key = "work:asmr:42",
            source = CloudSource.ASMR_ONE,
            numericId = 42,
            sourceId = "RJ123456",
            title = "T",
            circleName = "C",
            isR18 = true,
            coverUrl = "https://example.com/cover.jpg",
        )
        val converted = asmr.toAsmrOneWork()
        assertNotNull(converted)
        assertEquals(42L, converted!!.id)
        assertEquals("RJ123456", converted.code)
        assertEquals("T", converted.title)
        assertEquals("C", converted.circleName)
        assertEquals(true, converted.nsfw)
        val dlsite = CloudWork(
            key = "work:dlsite:RJ123456",
            source = CloudSource.DLSITE,
            sourceId = "RJ123456",
            title = "D",
        )
        assertNull(dlsite.toAsmrOneWork())
    }

    @Test
    fun `remote uri roundtrip encodes special characters`() {
        val key = CloudKeys.dlsiteTrack("RJ01688387", "file name#1.mp3")
        val uri = CloudKeys.encodeRemoteUri(key)
        assertTrue(uri.startsWith(CloudKeys.REMOTE_URI_PREFIX))
        assertEquals(key, CloudKeys.decodeRemoteUri(uri))
        assertNull(CloudKeys.decodeRemoteUri("https://example.com/a.mp3"))
        assertNull(CloudKeys.decodeRemoteUri(CloudKeys.REMOTE_URI_PREFIX + "not-a-key"))
    }
}
