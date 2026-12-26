package com.kiite.player.data

import com.kiite.player.core.CloudKeys
import com.kiite.player.core.CloudQueuePolicy
import com.kiite.player.core.RemoteQueueEntry
import com.kiite.player.core.RemoteQueueSnapshot
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CloudQueueStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun remoteEntry(key: String, title: String) = RemoteQueueEntry(
        key = key,
        isRemote = true,
        title = title,
        artist = "artist",
        coverUrl = "https://img.example.com/cover.jpg",
        workKey = CloudKeys.parseTrack(key)?.workKey,
        durationHintMs = 1234L,
    )

    @Test
    fun `mixed queue keeps order index and never stores signed params or tokens`() {
        val file = File(tmp.root, "cloud-play-queue.json")
        val store = CloudQueueStore(file)
        val keys = listOf("/music/a.mp3", "remote:asmr:243448:51934", "remote:dlsite:RJ01688387:opt.mp3")
        val snapshot = CloudQueuePolicy.buildSnapshot(keys, 2) { key ->
            if (CloudKeys.isRemoteTrackKey(key)) remoteEntry(key, "T-$key")
            else RemoteQueueEntry(key = key, isRemote = false, title = "本地")
        }
        assertTrue(store.save(snapshot))
        val loaded = store.load()
        assertNotNull(loaded)
        assertEquals(1, loaded!!.schemaVersion)
        assertEquals(keys, loaded.entries.map { it.key })
        assertEquals(listOf(false, true, true), loaded.entries.map { it.isRemote })
        assertEquals(2, loaded.currentIndex)
        val raw = file.readText()
        assertFalse(raw.contains("Signature"))
        assertFalse(raw.contains("Policy"))
        assertFalse(raw.contains("Authorization"))
        assertFalse(raw.contains("eyJ"))
        assertFalse(raw.contains("play_session"))
    }

    @Test
    fun `local only queue is not routed to cloud store`() {
        assertFalse(CloudQueuePolicy.requiresCloudStore(listOf("/music/a.mp3", "/music/b.mp3")))
        assertTrue(CloudQueuePolicy.requiresCloudStore(listOf("/music/a.mp3", "remote:asmr:1:2")))
    }

    @Test
    fun `planRestore skips missing entries and repositions current index`() {
        val snapshot = RemoteQueueSnapshot(
            entries = listOf(
                RemoteQueueEntry("/missing.mp3", false, "missing"),
                remoteEntry("remote:asmr:243448:51934", "A"),
                remoteEntry("remote:dlsite:RJ01688387:opt.mp3", "B"),
                RemoteQueueEntry("/music/here.mp3", false, "here"),
            ),
            currentIndex = 0,
        )
        val plan = CloudQueuePolicy.planRestore(snapshot) { entry ->
            entry.key != "/missing.mp3"
        }
        assertEquals(
            listOf("remote:asmr:243448:51934", "remote:dlsite:RJ01688387:opt.mp3", "/music/here.mp3"),
            plan.entries.map { it.key },
        )
        assertEquals(listOf("/missing.mp3"), plan.skippedKeys)
        assertEquals(0, plan.currentIndex)
    }

    @Test
    fun `planRestore all invalid yields empty plan`() {
        val snapshot = RemoteQueueSnapshot(entries = listOf(RemoteQueueEntry("/gone.mp3", false, "x")), currentIndex = 0)
        val plan = CloudQueuePolicy.planRestore(snapshot) { false }
        assertTrue(plan.entries.isEmpty())
        assertEquals(0, plan.currentIndex)
        assertEquals(listOf("/gone.mp3"), plan.skippedKeys)
    }

    @Test
    fun `legacy newline local queue still parses`() {
        val raw = "/music/a.mp3\n/music/b.mp3\n\n"
        val keys = CloudQueuePolicy.parseLegacyLocalQueue(raw, "/music/b.mp3")
        assertEquals(listOf("/music/a.mp3", "/music/b.mp3"), keys)
        assertEquals(1, CloudQueuePolicy.legacyCurrentIndex(keys, "/music/b.mp3"))
        assertEquals(0, CloudQueuePolicy.legacyCurrentIndex(keys, "/missing.mp3"))
    }

    @Test
    fun `corrupt snapshot returns null and is quarantined`() {
        val file = File(tmp.root, "cloud-play-queue.json")
        file.writeText("{broken")
        val store = CloudQueueStore(file)
        assertNull(store.load())
        assertTrue(File(tmp.root, "cloud-play-queue.json.corrupt").exists() || tmp.root.listFiles()!!.any { it.name.contains("corrupt") })
    }

    @Test
    fun `saving empty snapshot clears file`() {
        val file = File(tmp.root, "cloud-play-queue.json")
        val store = CloudQueueStore(file)
        store.save(RemoteQueueSnapshot(entries = emptyList(), currentIndex = 0))
        assertFalse(file.exists())
    }
}
