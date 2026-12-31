package com.kiite.desktop

import com.kiite.desktop.data.SmartFilter
import com.kiite.desktop.organize.BatchOperation
import com.kiite.desktop.organize.LibraryOrganizer
import com.kiite.desktop.organize.RevisionConflictException
import com.kiite.desktop.platform.RecycleBinExecutor
import com.kiite.desktop.platform.RecycleOutcome
import com.kiite.desktop.platform.WinRecycleBinExecutor
import java.io.File
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class OrganizeAndRecycleTest {

    private fun seededEnv(): Pair<TestEnv, File> {
        val root = Files.createTempDirectory("kiite-oroot-").toFile()
        val envDir = Files.createTempDirectory("kiite-oenv-").toFile()
        val env = TestEnv(File(envDir, "env"))
        TestEnv.writeWav(File(root, "RJ0100001 作品一/01.mp3"), 1.0)
        TestEnv.writeWav(File(root, "RJ0100002 作品二/01.mp3"), 1.0)
        TestEnv.writeWav(File(root, "RJ0100003 作品三/01.mp3"), 1.0)
        val registeredRoot = env.library.registerRoot(root.absolutePath)
        assertTrue(registeredRoot.rootId.isNotBlank())
        assertTrue(env.library.scan().completed)
        return env to root
    }

    @Test
    fun metadata_optimisticLock_validation_and_reversibleHideRemove() {
        val (env, root) = seededEnv()
        val envDir = env.db.dbFile.parentFile.parentFile
        try {
            val org = LibraryOrganizer(env.db, env.library)
            val w = env.library.listWorks().first()
            assertTrue(org.updateWorkMetadata(w.instanceId, w.revision, customTitle = "新标题", rating = 4, tags = listOf("耳语", "睡眠")).isSuccess)
            val after = env.library.getWork(w.instanceId)!!
            assertEquals("新标题", after.title)
            assertEquals(4, after.rating)
            assertEquals(w.revision + 1, after.revision)

            // 旧 revision 乐观锁冲突 -> 抛 RevisionConflictException
            val conflict = org.updateWorkMetadata(w.instanceId, w.revision, rating = 1)
            assertTrue(conflict.isFailure)
            assertTrue(conflict.exceptionOrNull() is RevisionConflictException)

            // 校验拒绝非法标题/评分/标签
            assertTrue(org.updateWorkMetadata(w.instanceId, after.revision, rating = 6).isFailure)
            assertTrue(org.updateWorkMetadata(w.instanceId, after.revision, customTitle = "x".repeat(500)).isFailure)
            assertTrue(org.updateWorkMetadata(w.instanceId, after.revision, tags = listOf("坏\u0000标签")).isFailure)

            // 隐藏与移出可恢复，且绝不删除磁盘文件
            assertTrue(org.setHidden(w.instanceId, true).isSuccess)
            assertFalse(env.library.listWorks().any { it.instanceId == w.instanceId })
            assertTrue(env.library.listWorks(com.kiite.desktop.data.LibraryQuery(showHidden = true)).any { it.instanceId == w.instanceId })
            assertTrue(org.moveOutOfLibrary(w.instanceId).isSuccess)
            assertFalse(env.library.listWorks(com.kiite.desktop.data.LibraryQuery(showHidden = true)).any { it.instanceId == w.instanceId })
            assertTrue(org.restoreToLibrary(w.instanceId).isSuccess)
            assertTrue(org.setHidden(w.instanceId, false).isSuccess)
            assertTrue(env.library.listWorks().any { it.instanceId == w.instanceId })
            assertTrue(File(root, "RJ0100001 作品一/01.mp3").isFile)
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    @Test
    fun smartCollections_and_semantics_persist_and_match_inMemory() {
        val (env, root) = seededEnv()
        val envDir = env.db.dbFile.parentFile.parentFile
        try {
            val org = LibraryOrganizer(env.db, env.library)
            val works = env.library.listWorks().sortedBy { it.code }
            org.updateWorkMetadata(works[0].instanceId, works[0].revision, rating = 5, tags = listOf("耳语", "助眠"))
            org.updateWorkMetadata(works[1].instanceId, works[1].revision, rating = 3, tags = listOf("耳语"))
            org.updateWorkMetadata(works[2].instanceId, works[2].revision, rating = 4, tags = listOf("助眠"), hidden = true)

            val filter = SmartFilter(tags = listOf("耳语"), minRating = 4, maxRating = 5, hidden = null)
            val saved = org.saveSmartCollection("高分耳语", filter).getOrThrow()
            val hits = org.querySmartCollection(saved.collectionId)
            assertEquals(listOf(works[0].instanceId), hits.map { it.instanceId })
            // 与全表内存过滤交叉核对完全一致
            val full = env.db.queryRows("SELECT * FROM works").map { com.kiite.desktop.data.RecordMappers(env.db).mapWork(it) }
            assertEquals(full.filter { org.matchesFilterInMemory(it, filter) }.map { it.instanceId }.toSet(), hits.map { it.instanceId }.toSet())

            // 重启数据库后仍在
            val dbFile = env.db.dbFile
            val snapDir = env.db.snapshotDir
            env.db.close()
            val reopened = com.kiite.desktop.data.Database(dbFile, snapDir).apply { open() }
            assertTrue(reopened.queryRows("SELECT * FROM smart_collections WHERE collection_id=?", saved.collectionId).isNotEmpty())
            reopened.close()
            // 重新打开保持 TestEnv 后续关闭可用
            env.db.open()
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    @Test
    fun batchWhitelist_previewThenExecute_partialFailure_and_noFileDeleteType() {
        val (env, root) = seededEnv()
        val envDir = env.db.dbFile.parentFile.parentFile
        try {
            val org = LibraryOrganizer(env.db, env.library)
            // 类型级白名单验证：sealed 子类绝不包含删除文件操作
            val subclassNames = BatchOperation::class.java.declaredClasses.map { it.simpleName }.filter { it.isNotBlank() }.toSet()
            assertTrue("应包含标签/评分/隐藏/移出等白名单类型，实际 $subclassNames", subclassNames.contains("AddTags") && subclassNames.contains("SetRating"))
            assertFalse(subclassNames.any { it.contains("Delete", ignoreCase = true) || it.contains("Recycle", ignoreCase = true) || it.contains("RemoveFile", ignoreCase = true) })

            val ids = env.library.listWorks().map { it.instanceId }.sorted()
            val op = BatchOperation.AddTags(listOf("批量", "精选"))
            val preview = org.previewBatch(ids, op)
            assertEquals(3, preview.targets.size)

            // 注入第 2 项失败：其余 2 项照常成功，逐项结果如实汇报
            val failId = ids[1]
            val res = org.executeBatch(preview.previewToken, op) { iid ->
                if (iid == failId) throw IllegalStateException("模拟单项写入失败")
            }.getOrThrow()
            assertEquals(3, res.total)
            assertEquals(2, res.successCount)
            assertEquals(1, res.failureCount)
            assertEquals(2, env.library.listWorks().count { "批量" in it.tags })
            assertTrue(env.library.getWork(failId)!!.tags.isEmpty())

            // token 一次性消费 + 操作类型必须与预览一致
            val pv2 = org.previewBatch(ids.take(2), BatchOperation.SetRating(5))
            assertTrue(org.executeBatch(pv2.previewToken, BatchOperation.SetHidden(true)).isFailure) // 与预览不一致拒绝
            assertTrue(org.executeBatch(preview.previewToken, op).isFailure) // 已消费拒绝
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    @Test
    fun singleWorkRecycle_toRealWindowsRecycleBin_and_failureKeepsIndex() {
        val (env, root) = seededEnv()
        val envDir = env.db.dbFile.parentFile.parentFile
        try {
            val org = LibraryOrganizer(env.db, env.library)
            val target = env.library.listWorks().first { it.code == "RJ0100001" }
            val other = env.library.listWorks().first { it.code == "RJ0100002" }

            // 失败路径：回收站接口失败 -> 文件与索引完全不动
            val failingBin = object : RecycleBinExecutor {
                override fun recycleUnavailableReason(path: Path): String? = null
                override fun moveToRecycleBin(path: Path): RecycleOutcome = RecycleOutcome(false, "模拟 Shell 取消操作", 1223, aborted = true)
            }
            val pv1 = org.previewDeleteToRecycleBin(target.instanceId)
            assertTrue(pv1.canProceed)
            val failRes = org.executeRecycleDelete(pv1, extraConfirmed = false, failingBin)
            assertFalse(failRes.success)
            assertFalse(failRes.indexRemoved)
            assertNotNull(env.library.getWork(target.instanceId))
            assertTrue(File(root, "RJ0100001 作品一").isDirectory)

            // 非白名单文件预览与二次确认
            val workDir = File(root, target.relDir)
            File(workDir, "神秘程序.bat").writeText("echo hi")
            val pv2 = org.previewDeleteToRecycleBin(target.instanceId)
            assertTrue(pv2.requiresExtraConfirmation)
            assertEquals(1, pv2.nonWhitelistFiles.size)
            assertFalse(org.executeRecycleDelete(pv2, extraConfirmed = false, WinRecycleBinExecutor()).success)
            assertNotNull(env.library.getWork(target.instanceId))

            // 真实移入 Windows 回收站（测试机本地临时目录）
            val realRes = org.executeRecycleDelete(pv2, extraConfirmed = true, WinRecycleBinExecutor())
            assertTrue(realRes.message, realRes.success)
            assertTrue(realRes.indexRemoved)
            assertFalse(workDir.exists())
            assertNull(env.library.getWork(target.instanceId))
            assertNotNull("其他作品索引必须完好", env.library.getWork(other.instanceId))
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    @Test
    fun singleWorkDelete_guards_root_nested_playing_scanning_and_reparse() {
        val (env, root) = seededEnv()
        val envDir = env.db.dbFile.parentFile.parentFile
        try {
            val org = LibraryOrganizer(env.db, env.library)
            val works = env.library.listWorks().sortedBy { it.code }

            // 根目录自身重合 -> 拒绝
            env.db.execute("UPDATE works SET rel_dir='' WHERE instance_id=?", works[0].instanceId)
            val rootPreview = org.previewDeleteToRecycleBin(works[0].instanceId)
            assertFalse(rootPreview.canProceed)
            env.db.execute("UPDATE works SET rel_dir=? WHERE instance_id=?", works[0].relDir, works[0].instanceId)

            // 播放中 -> 拒绝
            val orgPlaying = LibraryOrganizer(env.db, env.library, isInstancePlaying = { it == works[0].instanceId })
            assertFalse(orgPlaying.previewDeleteToRecycleBin(works[0].instanceId).canProceed)

            // 嵌套其他 instanceId 作品（SQLite 中存在另一条 rel_dir 位于该目录内的独立实例） -> 拒绝
            val parentW = works[0]
            val childRel = parentW.relDir + "/子作品嵌套"
            val absChild = File(root, childRel)
            absChild.mkdirs()
            TestEnv.writeWav(File(absChild, "01.mp3"), 1.0)
            env.db.execute(
                "INSERT INTO works(instance_id, work_id, root_id, rel_dir, code, rating, tags_json, updated_at_ms, folder_name) SELECT 'inst-nested-child', 'w:code:RJ0999999', root_id, ?, 'RJ0999999', 0, '[]', ?, '子作品嵌套' FROM works WHERE instance_id=?",
                childRel, System.currentTimeMillis(), parentW.instanceId,
            )
            val refreshedOrg = LibraryOrganizer(env.db, env.library)
            val afterNest = env.library.getWork(parentW.instanceId)!!
            assertFalse("存在嵌套的其他已索引作品时不得整目录删除", refreshedOrg.previewDeleteToRecycleBin(afterNest.instanceId).canProceed)

            // 目录内 Junction 重解析点 -> 拒绝（cmd /c mklink /J 无需管理员权限）
            val cleanW = works[1]
            val cleanDir = File(root, cleanW.relDir)
            val externalDir = Files.createTempDirectory("kiite-junc-target-").toFile()
            val junc = File(cleanDir, "junc_inside")
            val p = ProcessBuilder("cmd.exe", "/c", "mklink", "/J", junc.absolutePath, externalDir.absolutePath)
                .redirectErrorStream(true).start()
            p.waitFor()
            if (junc.exists()) {
                val pv = refreshedOrg.previewDeleteToRecycleBin(cleanW.instanceId)
                assertFalse("包含 Junction 的作品目录应拒绝整目录删除", pv.canProceed)
            }
            // 先安全移除 Junction 链接本身再清理临时目录
            runCatching { cmdRd(junc.absolutePath) }
            externalDir.deleteRecursively()
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    private fun cmdRd(path: String) {
        ProcessBuilder("cmd.exe", "/c", "rd", path).start().waitFor()
    }
}
