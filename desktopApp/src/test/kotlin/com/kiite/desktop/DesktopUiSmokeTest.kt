package com.kiite.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.kiite.desktop.app.AppState
import com.kiite.desktop.bootstrap.AppServices
import com.kiite.desktop.ui.KiiteAppRoot
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 桌面 Compose 壳与四个主入口渲染冒烟（隔离临时数据目录，不触碰真实用户目录，不加载原生播放引擎）。
 * 可通过 -Dskiko.renderApi=SOFTWARE 验证无 GPU 软件渲染路径。
 */
class DesktopUiSmokeTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private var services: AppServices? = null

    @After fun tearDown() {
        services?.close()
        services = null
    }

    @Test fun fourMainDestinationsRenderAndNavigate() {
        Assume.assumeTrue(System.getProperty("java.awt.headless") != "true")
        val s = AppServices.create(tmp.newFolder("ui-data"))
        services = s
        val app = AppState(s, CoroutineScope(SupervisorJob() + Dispatchers.Default))

        rule.setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                KiiteAppRoot(app = app)
            }
        }

        rule.onNodeWithText("欢迎使用 Kiite", substring = true).assertIsDisplayed()
        saveShot("home")

        rule.onNodeWithContentDescription("导航到曲库").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("批量整理").assertIsDisplayed()
        saveShot("library")

        rule.onNodeWithContentDescription("导航到正在播放").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("当前没有正在播放的曲目，请到曲库选择作品播放").assertIsDisplayed()

        rule.onNodeWithContentDescription("导航到设置").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("版本：", substring = true).performScrollTo().assertIsDisplayed()
        saveShot("settings")
    }

    private fun saveShot(name: String) {
        runCatching {
            val bmp = rule.onRoot().captureToImage().toAwtImage()
            val dir = File(System.getProperty("kiite.ui.shot.dir") ?: ".verify").apply { mkdirs() }
            ImageIO.write(bmp, "png", File(dir, "desktop-ui-$name.png"))
        }
    }
}
