package com.kiite.player.contract

import kotlinx.serialization.Serializable

/**
 * 未来安卓-Windows 联动的基础契约元数据（契约 v0.1 冻结项）。
 *
 * 严格边界（见《Kiite Windows 端开发计划书》4.2 / 5.8 / 7.6）：
 * - M1 只包含版本、能力、权限 scope、错误类别枚举与 ID/分页基础类型；
 * - 不包含任何请求/响应 DTO、令牌/票据字段、文件/数据库/HTTP/socket 访问；
 * - 任何字段名与序列化值均不得出现本机路径、盘符、UNC、账号或凭据。
 */
object ContractVersions {
    const val MAJOR: Int = 0
    const val MINOR: Int = 1

    @Serializable
    data class Value(
        val major: Int = MAJOR,
        val minor: Int = MINOR,
        val minClientMajor: Int = 0,
        val minClientMinor: Int = 1,
    )
}

/** 未来主机声明的能力位名称。新增可选能力向后兼容，未知能力客户端忽略。 */
@Serializable
enum class Capability(val wireName: String) {
    CATALOG_READ("catalog.read"),
    MEDIA_STREAM("media.stream"),
    METADATA_WRITE("metadata.write"),
    LIBRARY_RESCAN("library.rescan"),
    REMOTE_RECYCLE_DELETE("remote.recycle_delete"),
}

/**
 * 权限范围 scope。默认仅授予 [CATALOG_READ] 与 [MEDIA_STREAM]；
 * [LIBRARY_DELETE] 绝不随配对默认授予，须 Windows 本机单独显式开启并勾选。
 */
@Serializable
enum class PermissionScope(val wire: String, val grantedByDefault: Boolean) {
    CATALOG_READ("catalog.read", true),
    MEDIA_STREAM("media.stream", true),
    METADATA_WRITE("metadata.write", false),
    LIBRARY_RESCAN("library.rescan", false),
    LIBRARY_DELETE("library.delete", false),
    ;

    companion object {
        val pilotDefaults: Set<PermissionScope> = setOf(CATALOG_READ, MEDIA_STREAM)
    }
}

/** 统一错误类别，与客户端本地化文案解耦。 */
@Serializable
enum class ErrorCategory(val wire: String) {
    UNAUTHENTICATED("unauthenticated"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    OFFLINE_OR_EXPIRED("offline_or_expired"),
    REVISION_CONFLICT("revision_conflict"),
    RANGE_NOT_SATISFIABLE("range_not_satisfiable"),
    FORMAT_UNSUPPORTED("format_unsupported"),
    RATE_LIMITED("rate_limited"),
    HOST_BUSY("host_busy"),
    INTERNAL_ERROR("internal_error"),
}

// ── 通用 ID 值类型（仅作不透明标识，不编码本机路径语义） ─────────────────────────

@Serializable
@JvmInline
value class WorkIdValue(val value: String) {
    init {
        require(value.isNotBlank() && value.length <= 128) { "Invalid work id" }
    }
}

@Serializable
@JvmInline
value class InstanceIdValue(val value: String) {
    init {
        require(value.isNotBlank() && value.length <= 64) { "Invalid instance id" }
    }
}

@Serializable
@JvmInline
value class TrackIdValue(val value: String) {
    init {
        require(value.isNotBlank() && value.length <= 128) { "Invalid track id" }
    }
}

@Serializable
@JvmInline
value class AssetIdValue(val value: String) {
    init {
        require(value.isNotBlank() && value.length <= 128) { "Invalid asset id" }
    }
}

// ── 游标分页基础值类型 ─────────────────────────────────────────────────────────

@Serializable
data class PageCursor(
    val cursor: String? = null,
    val limit: Int = 50,
) {
    init {
        require(limit in 1..200) { "Page limit must be in 1..200" }
        require(cursor == null || cursor.length <= 256) { "Cursor too long" }
    }
}

@Serializable
data class PageWindow(
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
    val snapshotRevision: Long = 0L,
) {
    init {
        require(nextCursor == null || nextCursor.length <= 256) { "Cursor too long" }
        require(snapshotRevision >= 0L) { "Snapshot revision must be non-negative" }
    }
}
