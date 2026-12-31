package com.kiite.desktop.data

import java.io.Closeable
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet

/**
 * 本地 SQLite 数据库（WAL + 外键 + 版本化迁移 + 迁移前自动 `VACUUM INTO` 快照）。
 *
 * 并发模型：单连接 + 可重入事务锁（避免多连接在桌面应用内写冲突导致 SQLITE_BUSY 静默丢数据）；
 * `VACUUM INTO` 在非事务模式下执行，保证生成一致性独立快照。
 */
class Database(
    val dbFile: File,
    val snapshotDir: File,
    private val migrations: List<Migration> = defaultMigrations(),
) : Closeable {

    val lock = Any()
    private var conn: Connection? = null
    private val txDepth = ThreadLocal.withInitial { 0 }

    val currentSchemaVersion: Int get() = migrations.maxOf { it.version }

    fun open() {
        synchronized(lock) {
            if (conn != null) return
            dbFile.parentFile?.mkdirs()
            snapshotDir.mkdirs()
            Class.forName("org.sqlite.JDBC")
            val c = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
            conn = c
            c.createStatement().use { st ->
                st.executeQuery("PRAGMA journal_mode=WAL").use { it.next() }
                st.execute("PRAGMA synchronous=NORMAL")
                st.execute("PRAGMA foreign_keys=ON")
                st.execute("PRAGMA busy_timeout=5000")
            }
            try {
                migrateIfNeeded(c)
            } catch (t: Throwable) {
                runCatching { c.close() }
                conn = null
                throw t
            }
        }
    }

    fun schemaVersion(): Int = synchronized(lock) {
        queryInt("PRAGMA user_version")
    }

    private fun migrateIfNeeded(c: Connection) {
        val targetVersion = currentSchemaVersion
        val fromVersion = queryInt("PRAGMA user_version")
        if (fromVersion > targetVersion) {
            throw IllegalStateException("数据库 schema 版本 $fromVersion 高于当前支持版本 $targetVersion，请升级应用，拒绝降级破坏数据")
        }
        if (fromVersion == targetVersion) return

        // Beta 起承诺：每次非零版本迁移前先用 VACUUM INTO 做迁移前快照
        val preSnapshot: File? = if (fromVersion >= 1) {
            val snap = File(snapshotDir, "pre-migration-${fromVersion}-to-${targetVersion}-${System.currentTimeMillis()}.db")
            vacuumInto(snap)
            snap
        } else null

        try {
            c.autoCommit = false
            txDepth.set(1)
            for (m in migrations.sortedBy { it.version }) {
                if (m.version > fromVersion) {
                    m.apply.invoke(this)
                    c.createStatement().use { st -> st.execute("PRAGMA user_version=${m.version}") }
                }
            }
            c.commit()
        } catch (t: Throwable) {
            runCatching { c.rollback() }
            throw IllegalStateException("数据库迁移失败（已回滚事务，迁移前快照：${preSnapshot?.name ?: "无"}）", t)
        } finally {
            txDepth.set(0)
            c.autoCommit = true
        }
    }

    fun inTransaction(block: () -> Unit) {
        synchronized(lock) {
            val c = connection()
            val outer = txDepth.get() == 0
            if (outer) {
                c.autoCommit = false
                txDepth.set(1)
            } else {
                txDepth.set(txDepth.get() + 1)
            }
            try {
                block()
                if (outer) {
                    c.commit()
                    c.autoCommit = true
                }
                txDepth.set(if (outer) 0 else txDepth.get() - 1)
            } catch (t: Throwable) {
                if (outer) {
                    runCatching { c.rollback() }
                    runCatching { c.autoCommit = true }
                    txDepth.set(0)
                } else {
                    txDepth.set(txDepth.get() - 1)
                }
                throw t
            }
        }
    }

    private fun connection(): Connection = conn ?: throw IllegalStateException("数据库尚未打开")

    fun <T> query(sql: String, vararg params: Any?, block: (ResultSet) -> T): T = synchronized(lock) {
        val c = connection()
        c.prepareStatement(sql).use { ps ->
            bind(ps, params)
            ps.executeQuery().use { rs -> block(rs) }
        }
    }

    fun queryRows(sql: String, vararg params: Any?): List<ResultSetRow> =
        query(sql, *params) { rs ->
            val meta = rs.metaData
            val cols = (1..meta.columnCount).map { meta.getColumnLabel(it) }
            val out = ArrayList<ResultSetRow>()
            while (rs.next()) {
                val row = HashMap<String, Any?>()
                for (c in cols) {
                    val v = rs.getObject(c)
                    row.putIfAbsent(c, v)
                    row.putIfAbsent(c.lowercase(java.util.Locale.ROOT), v)
                }
                out += ResultSetRow(row)
            }
            out
        }

    fun queryFirstOrNull(sql: String, vararg params: Any?): ResultSetRow? =
        queryRows(sql, *params).firstOrNull()

    fun execute(sql: String, vararg params: Any?): Int {
        synchronized(lock) {
            connection().prepareStatement(sql).use { ps ->
                bind(ps, params)
                return ps.executeUpdate()
            }
        }
    }

    /** 非事务内执行 VACUUM INTO 一致性快照；目标文件不得已存在。 */
    fun vacuumInto(target: File) {
        synchronized(lock) {
            val c = connection()
            check(c.autoCommit) { "VACUUM INTO 不能在事务中调用" }
            check(!target.exists()) { "VACUUM INTO 目标文件已存在" }
            target.parentFile?.mkdirs()
            val escaped = target.absolutePath.replace("'", "''").replace('\\', '/')
            c.createStatement().use { it.execute("VACUUM INTO '$escaped'") }
        }
    }

    fun checkpointFull() {
        synchronized(lock) {
            runCatching {
                connection().createStatement().use { st ->
                    st.executeQuery("PRAGMA wal_checkpoint(FULL)").use { rs -> rs.next() }
                }
            }
        }
    }

    fun integrityCheck(): String = query("PRAGMA integrity_check") { rs -> if (rs.next()) rs.getString(1) else "empty" }

    fun tableCount(table: String): Long {
        require(table.matches(Regex("""^[a-z_]+$"""))) { "非法表名" }
        return query("SELECT COUNT(*) FROM $table") { rs -> if (rs.next()) rs.getLong(1) else 0L }
    }

    private fun queryInt(sql: String): Int = query(sql) { rs -> if (rs.next()) rs.getInt(1) else 0 }

    override fun close() {
        synchronized(lock) {
            runCatching { conn?.close() }
            conn = null
        }
    }

    companion object {
        fun bind(ps: PreparedStatement, params: Array<out Any?>) {
            for (i in params.indices) {
                when (val v = params[i]) {
                    null -> ps.setObject(i + 1, null)
                    is Int -> ps.setInt(i + 1, v)
                    is Long -> ps.setLong(i + 1, v)
                    is String -> ps.setString(i + 1, v)
                    is Boolean -> ps.setInt(i + 1, if (v) 1 else 0)
                    is Float -> ps.setFloat(i + 1, v)
                    is Double -> ps.setDouble(i + 1, v)
                    else -> ps.setString(i + 1, v.toString())
                }
            }
        }

        fun defaultMigrations(): List<Migration> = listOf(
            Migration(1) { runMigrationsV1() },
            Migration(2) { runMigrationsV2() },
            Migration(3) { runMigrationsV3() },
        )
    }

    private fun runMigrationsV1() {
        execute("""CREATE TABLE roots(
            root_id TEXT PRIMARY KEY, display_name TEXT NOT NULL,
            volume_serial TEXT, volume_type TEXT NOT NULL DEFAULT 'FIXED',
            created_at_ms INTEGER NOT NULL)""")
        execute("""CREATE TABLE path_map(
            root_id TEXT PRIMARY KEY, abs_path TEXT NOT NULL, abs_key TEXT NOT NULL UNIQUE)""")
        execute("""CREATE TABLE works(
            instance_id TEXT PRIMARY KEY, work_id TEXT NOT NULL, root_id TEXT NOT NULL,
            rel_dir TEXT NOT NULL, code TEXT, custom_title TEXT, intro TEXT NOT NULL DEFAULT '',
            rating INTEGER NOT NULL DEFAULT 0, tags_json TEXT NOT NULL DEFAULT '[]',
            hidden INTEGER NOT NULL DEFAULT 0, removed INTEGER NOT NULL DEFAULT 0,
            cover_rel TEXT, revision INTEGER NOT NULL DEFAULT 1, updated_at_ms INTEGER NOT NULL,
            UNIQUE(root_id, rel_dir))""")
        execute("CREATE INDEX idx_works_work_id ON works(work_id)")
        execute("CREATE INDEX idx_works_root ON works(root_id, removed, hidden)")
        execute("""CREATE TABLE tracks(
            track_id TEXT PRIMARY KEY, instance_id TEXT NOT NULL, root_id TEXT NOT NULL,
            rel_path TEXT NOT NULL, name TEXT NOT NULL, ext TEXT NOT NULL,
            duration_ms INTEGER, size_bytes INTEGER NOT NULL, modified_ms INTEGER NOT NULL,
            embedded_lyrics TEXT, chapter_rel TEXT NOT NULL DEFAULT '', missing INTEGER NOT NULL DEFAULT 0,
            UNIQUE(instance_id, rel_path))""")
        execute("CREATE INDEX idx_tracks_instance ON tracks(instance_id)")
        execute("CREATE INDEX idx_tracks_root_ext ON tracks(ext)")
        execute("""CREATE TABLE track_scripts(
            track_id TEXT NOT NULL, script_id TEXT NOT NULL, rel_path TEXT NOT NULL,
            format TEXT NOT NULL, score INTEGER NOT NULL DEFAULT 0, reason TEXT NOT NULL DEFAULT '',
            manual INTEGER NOT NULL DEFAULT 0, ambiguous INTEGER NOT NULL DEFAULT 0,
            ordinal INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(track_id, script_id))""")
        execute("""CREATE TABLE track_manual_script(
            track_id TEXT PRIMARY KEY, script_rel TEXT, cleared INTEGER NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL)""")
        execute("""CREATE TABLE reading_positions(
            track_id TEXT NOT NULL, script_id TEXT NOT NULL, fingerprint TEXT NOT NULL,
            line_count INTEGER NOT NULL, line_index INTEGER NOT NULL, line_offset INTEGER NOT NULL,
            ratio REAL NOT NULL, manual INTEGER NOT NULL, updated_at_ms INTEGER NOT NULL,
            PRIMARY KEY(track_id, script_id))""")
        execute("""CREATE TABLE calibration(
            track_id TEXT NOT NULL, script_id TEXT NOT NULL, offset_ms INTEGER NOT NULL,
            line_count INTEGER NOT NULL, lines_json TEXT NOT NULL, updated_at_ms INTEGER NOT NULL,
            PRIMARY KEY(track_id, script_id))""")
        execute("""CREATE TABLE bookmarks(
            bookmark_id TEXT PRIMARY KEY, track_id TEXT NOT NULL, script_id TEXT NOT NULL,
            line_index INTEGER NOT NULL, position_ms INTEGER NOT NULL, excerpt TEXT NOT NULL,
            note TEXT NOT NULL DEFAULT '', tag TEXT NOT NULL DEFAULT '',
            prev_text TEXT NOT NULL DEFAULT '', next_text TEXT NOT NULL DEFAULT '',
            created_at_ms INTEGER NOT NULL)""")
        execute("CREATE INDEX idx_bookmarks_track ON bookmarks(track_id)")
        execute("""CREATE TABLE progress(
            track_id TEXT PRIMARY KEY, position_ms INTEGER NOT NULL, duration_ms INTEGER NOT NULL,
            updated_at_ms INTEGER NOT NULL)""")
        execute("""CREATE TABLE history(
            track_id TEXT PRIMARY KEY, position_ms INTEGER NOT NULL, duration_ms INTEGER NOT NULL,
            last_played_at_ms INTEGER NOT NULL, played_count INTEGER NOT NULL,
            finished_at_ms INTEGER NOT NULL DEFAULT 0)""")
        execute("""CREATE TABLE listening_daily(day TEXT PRIMARY KEY, ms INTEGER NOT NULL DEFAULT 0)""")
        execute("""CREATE TABLE entity_aliases(
            alias_type TEXT NOT NULL, old_id TEXT NOT NULL, new_id TEXT NOT NULL,
            created_at_ms INTEGER NOT NULL, PRIMARY KEY(alias_type, old_id))""")
        execute("""CREATE TABLE smart_collections(
            collection_id TEXT PRIMARY KEY, name TEXT NOT NULL, rules_json TEXT NOT NULL,
            created_at_ms INTEGER NOT NULL, updated_at_ms INTEGER NOT NULL)""")
        execute("""CREATE TABLE file_snapshots(
            root_id TEXT NOT NULL, rel_path TEXT NOT NULL, kind TEXT NOT NULL,
            size_bytes INTEGER NOT NULL, modified_ms INTEGER NOT NULL,
            PRIMARY KEY(root_id, rel_path))""")
        execute("""CREATE TABLE scan_meta(
            root_id TEXT PRIMARY KEY, last_scan_ms INTEGER NOT NULL, order_version INTEGER NOT NULL,
            root_rel_anchor TEXT NOT NULL DEFAULT '')""")
        execute("""CREATE TABLE path_conflicts(
            conflict_id TEXT PRIMARY KEY, root_id TEXT NOT NULL, abs_key TEXT NOT NULL,
            first_rel TEXT NOT NULL, second_rel TEXT NOT NULL, detected_at_ms INTEGER NOT NULL)""")
    }

    private fun runMigrationsV2() {
        execute("CREATE TABLE IF NOT EXISTS listening_hourly(hour INTEGER PRIMARY KEY, ms INTEGER NOT NULL DEFAULT 0)")
        execute("CREATE INDEX IF NOT EXISTS idx_works_rating ON works(rating)")
        execute("CREATE INDEX IF NOT EXISTS idx_tracks_ext ON tracks(ext)")
        // v2 新增作品聚合列（扫描时填充；升级保留所有既有用户数据）
        execute("ALTER TABLE works ADD COLUMN track_count INTEGER NOT NULL DEFAULT 0")
        execute("ALTER TABLE works ADD COLUMN script_count INTEGER NOT NULL DEFAULT 0")
        execute("ALTER TABLE works ADD COLUMN has_script INTEGER NOT NULL DEFAULT 0")
        execute("ALTER TABLE works ADD COLUMN formats_json TEXT NOT NULL DEFAULT '[]'")
        execute("ALTER TABLE works ADD COLUMN folder_name TEXT NOT NULL DEFAULT ''")
    }

    private fun runMigrationsV3() {
        // 文件内容锚点指纹（重命名追踪用）与同名多格式备选相对路径 JSON（core 合并 altPaths 落库）
        execute("ALTER TABLE tracks ADD COLUMN anchor_fp TEXT NOT NULL DEFAULT ''")
        execute("ALTER TABLE tracks ADD COLUMN alt_paths_json TEXT NOT NULL DEFAULT '[]'")
    }
}

class Migration(val version: Int, val apply: Database.() -> Unit)

/** 物化行快照：脱离 JDBC ResultSet 生命周期，关闭游标后仍可安全读取。 */
class ResultSetRow(private val values: Map<String, Any?>) {
    private fun v(col: String): Any? = if (values.containsKey(col)) values[col] else values[col.lowercase(java.util.Locale.ROOT)]
    fun str(col: String): String = v(col)?.toString() ?: ""
    fun strOrNull(col: String): String? = v(col)?.toString()
    fun int(col: String): Int = (v(col) as? Number)?.toInt() ?: v(col)?.toString()?.toIntOrNull() ?: 0
    fun long(col: String): Long = (v(col) as? Number)?.toLong() ?: v(col)?.toString()?.toLongOrNull() ?: 0L
    fun longOrNull(col: String): Long? = (v(col) as? Number)?.toLong() ?: v(col)?.toString()?.toLongOrNull()
    fun intOrNull(col: String): Int? = (v(col) as? Number)?.toInt() ?: v(col)?.toString()?.toIntOrNull()
    fun float(col: String): Float = (v(col) as? Number)?.toFloat() ?: v(col)?.toString()?.toFloatOrNull() ?: 0f
    fun bool(col: String): Boolean = int(col) != 0
}
