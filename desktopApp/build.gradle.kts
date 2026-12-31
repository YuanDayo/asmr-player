import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

// 默认基线对齐 M3 Beta；打包测试 RC/GA 升级矩阵时可通过 -PkiiteDesktopVersion / -PkiiteDesktopMsiVersion 覆盖，不改仓库默认版本线。
val desktopVersionName = (project.findProperty("kiiteDesktopVersion") as String?) ?: "0.9.0-beta"
val desktopMsiVersion = (project.findProperty("kiiteDesktopMsiVersion") as String?) ?: desktopVersionName.substringBefore('-')
// MSI UpgradeCode：一经发布永久固定，禁止随版本变动（per-user 覆盖升级识别同一产品）
val kiiteMsiUpgradeUuid = "5fabda9c-f464-436a-8e2d-e9bdff7cab65"

val generateDesktopVersion = tasks.register("generateDesktopVersion") {
    val outDir = layout.buildDirectory.dir("generated/version/com/kiite/desktop")
    inputs.property("versionName", desktopVersionName)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile
        dir.mkdirs()
        File(dir, "BuildInfo.kt").writeText(
            """
            package com.kiite.desktop

            object BuildInfo {
                const val VERSION_NAME: String = "$desktopVersionName"
                const val MSI_VERSION: String = "$desktopMsiVersion"
                const val UPGRADE_UUID: String = "$kiiteMsiUpgradeUuid"
                const val RELEASES_URL: String = "https://github.com/YuanDayo/asmr-player/releases"
            }
            """.trimIndent() + "\n",
            Charsets.UTF_8,
        )
    }
}

sourceSets {
    main {
        java.srcDir(layout.buildDirectory.dir("generated/version"))
    }
}

tasks.matching { it.name.startsWith("compile") && it.name.endsWith("Kotlin") }.configureEach {
    dependsOn(generateDesktopVersion)
}

compose.desktop {
        application {
            mainClass = "com.kiite.desktop.MainKt"

            jvmArgs("--add-opens=java.desktop/sun.awt.windows=ALL-UNNAMED", "--add-opens=java.desktop/java.awt=ALL-UNNAMED")

            nativeDistributions {
                // jlink 内嵌运行时除 Compose 默认模块外，显式包含 SQLite JDBC 与 PDFBox 所需模块。
                modules("java.sql", "java.naming", "java.management", "jdk.unsupported")
                // Gradle 负责 createRuntimeImage + flattenJars；
                // app-image 与 per-user MSI 由 scripts/desktop_package.py 直接调用 jpackage + 固定 WiX 3.14 生成，
                // 绕开插件内置的 downloadWix（其固定拉 WiX 3.11.2 而非计划书锁定的 WiX 3.14）。
                targetFormats(TargetFormat.AppImage)
                packageName = "Kiite"
                packageVersion = desktopMsiVersion

                windows {
                    perUserInstall = true
                    menu = true
                    shortcut = true
                    menuGroup = "Kiite"
                    upgradeUuid = kiiteMsiUpgradeUuid
                }
            }
        }
}

dependencies {
    implementation(project(":shared:core"))
    implementation(project(":shared:contract"))

    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    implementation(libs.kotlinx.serialization.json)
    implementation("net.java.dev.jna:jna:5.17.0")
    implementation("net.java.dev.jna:jna-platform:5.17.0")
    implementation("org.apache.pdfbox:pdfbox:3.0.5")
    implementation("org.xerial:sqlite-jdbc:3.46.1.3")
    implementation("org.slf4j:slf4j-api:2.0.16")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.16")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(compose.desktop.uiTestJUnit4)
}

tasks.test {
    systemProperty("java.awt.headless", "false")
    // Skiko 软件渲染：CI 无物理 GPU 与本机软件路径统一（可用环境变量 SKIKO_RENDER_API 覆盖）
    systemProperty("skiko.renderApi", System.getenv("SKIKO_RENDER_API") ?: "SOFTWARE")
    testLogging {
        events("failed", "skipped")
        showStackTraces = true
    }
}
