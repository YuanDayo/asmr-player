package com.kiite.player.data

import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalFavoriteStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun work(id: Long, source: CloudSource = CloudSource.ASMR_ONE) = CloudWork(
        key = if (source == CloudSource.ASMR_ONE) "work:asmr:$id" else "work:dlsite:RJ$id",
        source = source,
        numericId = if (source == CloudSource.ASMR_ONE) id else null,
        sourceId = if (source == CloudSource.ASMR_ONE) "RJ$id" else "RJ$id",
        title = "作品 $id",
    )

    @Test
    fun `toggle adds then removes and persists newest first`() {
        val file = File(tmp.root, "cloud-local-favorites.json")
        var now = 1000L
        val store = LocalFavoriteStore(file, clock = { now++ })
        val a = work(1)
        val b = work(2)
        val (first, addedA) = store.toggle(a)
        assertTrue(addedA)
        val (second, addedB) = store.toggle(b)
        assertTrue(addedB)
        assertEquals(listOf(b.key, a.key), second.map { it.work.key })
        val reloaded = LocalFavoriteStore(file).load()
        assertEquals(listOf(b.key, a.key), reloaded.map { it.work.key })
        assertEquals("作品 2", reloaded.first().work.title)
        val (third, stillAdded) = store.toggle(a)
        assertFalse(stillAdded)
        assertEquals(listOf(b.key), third.map { it.work.key })
        assertFalse(store.contains(a.key))
        assertTrue(store.contains(b.key))
    }

    @Test
    fun `same work toggled by key across sources does not duplicate`() {
        val file = File(tmp.root, "fav.json")
        val store = LocalFavoriteStore(file)
        val a = work(1)
        store.toggle(a)
        val (list, added) = store.toggle(a.copy(title = "改名后的快照"))
        assertFalse(added)
        assertTrue(list.isEmpty())
        store.toggle(a)
        val (list2, _) = store.toggle(a)
        assertFalse(list2.any { it.work.key == a.key })
    }

    @Test
    fun `corrupt file is quarantined and treated as empty`() {
        val file = File(tmp.root, "fav.json")
        file.writeText("{bad json")
        val store = LocalFavoriteStore(file)
        assertTrue(store.load().isEmpty())
        assertTrue(tmp.root.listFiles()!!.any { it.name.contains("corrupt") })
    }

    @Test
    fun `clear removes file`() {
        val file = File(tmp.root, "fav.json")
        val store = LocalFavoriteStore(file)
        store.toggle(work(9))
        assertTrue(file.isFile)
        store.clear()
        assertFalse(file.exists())
        assertNull(store.load().firstOrNull())
    }
}
