package com.kiite.player.contract

import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContractPurityTest {

    private val contractClasses: List<Class<*>> by lazy {
        val root = File(ContractVersions::class.java.protectionDomain.codeSource.location.toURI())
        root.walkTopDown()
            .filter { it.isFile && it.extension == "class" && '$' !in it.name }
            .map { file ->
                val rel = file.relativeTo(root).path.replace(File.separatorChar, '.').removeSuffix(".class")
                Class.forName(rel)
            }
            .toList()
    }

    private val fieldNameBlacklist = listOf(
        "path", "absolutePath", "rootPath", "folderPath", "filePath", "scriptPath",
        "drive", "unc", "cookie", "apikey", "api_key", "password", "privatekey",
    )

    @Test
    fun `字段命名黑名单检查覆盖全部契约字段`() {
        val violations = mutableListOf<String>()
        for (cls in contractClasses) {
            val candidates = cls.declaredFields.map { it.name }
            for (name in candidates) {
                val lower = name.lowercase()
                if (fieldNameBlacklist.any { b -> lower.contains(b.lowercase()) }) {
                    violations += "${cls.simpleName}.$name"
                }
            }
        }
        assertTrue("发现黑名单字段：$violations", violations.isEmpty())
    }

    @Test
    fun `M1 不含任何凭据或票据字段也不含接口 DTO`() {
        for (cls in contractClasses) {
            assertFalse("不允许 hostgw/网关类：$cls", cls.name.contains("hostgw", ignoreCase = true))
            for (f in cls.declaredFields) {
                val n = f.name.lowercase()
                assertFalse("M1 禁止凭据字段 ${cls.simpleName}.$n", n == "devicetoken" || n == "ticket" || n.contains("token"))
            }
            assertFalse("M1 禁止提前写接口响应 DTO：${cls.simpleName}", cls.simpleName.endsWith("Result") && cls.simpleName != "PageResult")
        }
        assertTrue(contractClasses.isNotEmpty())
    }

    @Test
    fun `序列化样本值不含绝对路径盘符或 UNC`() {
        val json = Json { encodeDefaults = true }
        val encodedSamples: List<String> = listOf(
            json.encodeToString(ContractVersions.Value.serializer(), ContractVersions.Value()),
            json.encodeToString(ContractVersions.Value.serializer(), ContractVersions.Value(major = 1, minor = 2)),
            json.encodeToString(PageCursor.serializer(), PageCursor("cursor:opaque-123", 50)),
            json.encodeToString(PageWindow.serializer(), PageWindow("next:123", true, 42L)),
            json.encodeToString(WorkIdValue.serializer(), WorkIdValue("w:code:RJ0123456")),
            json.encodeToString(InstanceIdValue.serializer(), InstanceIdValue("9f8e7d6c-0000-1111-2222-abcdef012345")),
            json.encodeToString(TrackIdValue.serializer(), TrackIdValue("t:abc123:def456")),
            json.encodeToString(AssetIdValue.serializer(), AssetIdValue("a:opaque01")),
            json.encodeToString(Capability.serializer(), Capability.CATALOG_READ),
            json.encodeToString(PermissionScope.serializer(), PermissionScope.LIBRARY_DELETE),
            json.encodeToString(ErrorCategory.serializer(), ErrorCategory.RANGE_NOT_SATISFIABLE),
        )
        val driveRegex = Regex("""^[A-Za-z]:[\\/]""")
        val uncRegex = Regex("""^\\\\""")
        val forbiddenInfix = listOf("/storage", "/home/", "/Users/")
        for (encoded in encodedSamples) {
            for (el in json.parseToJsonElement(encoded).allStrings()) {
                assertFalse("盘符泄漏：$el", driveRegex.containsMatchIn(el))
                assertFalse("UNC 泄漏：$el", uncRegex.containsMatchIn(el))
                assertFalse("POSIX 绝对路径泄漏：$el", forbiddenInfix.any { el.startsWith(it) || it in el })
            }
        }
    }

    @Test
    fun `scope 默认授权仅含目录读取与媒体流`() {
        assertEquals(setOf(PermissionScope.CATALOG_READ, PermissionScope.MEDIA_STREAM), PermissionScope.pilotDefaults)
        assertFalse(PermissionScope.LIBRARY_DELETE.grantedByDefault)
        assertFalse(PermissionScope.METADATA_WRITE.grantedByDefault)
        assertEquals(0, ContractVersions.MAJOR)
        assertEquals(1, ContractVersions.MINOR)
    }

    @Test
    fun `字节码常量池不含网络 socket 数据库与文件访问引用`() {
        val root = File(ContractVersions::class.java.protectionDomain.codeSource.location.toURI())
        val banned = listOf("java/net/Socket", "java/net/ServerSocket", "java/net/DatagramSocket", "java/sql/", "java/io/File")
        for (f in root.walkTopDown().filter { it.isFile && it.extension == "class" }) {
            val bytes = String(f.readBytes(), Charsets.ISO_8859_1)
            for (b in banned) {
                assertFalse("${f.name} 引用了 $b", b in bytes)
            }
        }
    }

    private fun kotlinx.serialization.json.JsonElement.allStrings(): List<String> = when (this) {
        is kotlinx.serialization.json.JsonPrimitive -> if (isString) listOf(content) else emptyList()
        is kotlinx.serialization.json.JsonObject -> values.flatMap { it.allStrings() }
        is kotlinx.serialization.json.JsonArray -> flatMap { it.allStrings() }
    }
}
