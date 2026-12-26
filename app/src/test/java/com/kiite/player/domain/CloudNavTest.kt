package com.kiite.player.domain

import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.CloudSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** B1/B2：云端二级导航纯栈逻辑。 */
class CloudNavTest {

    @Test
    fun `收藏进入详情再返回保留收藏层`() {
        var stack = CloudRouteStack().openFavorites()
        stack = stack.openDetail(CloudSource.ASMR_ONE, "123")
        assertEquals(CloudRoute.Favorites, stack.routes.first())
        assertEquals(CloudRoute.Detail(CloudSource.ASMR_ONE, "123"), stack.current)
        assertEquals(2, stack.routes.size)

        stack = stack.back()
        assertEquals(CloudRoute.Favorites, stack.current)
        assertTrue(stack.isOpen)
        stack = stack.back()
        assertFalse(stack.isOpen)
    }

    @Test
    fun `详情打开官方页与文件选择页都是入栈且返回只弹一层`() {
        var stack = CloudRouteStack().openDetail(CloudSource.DLSITE, "rj123456")
        // DLsite 编号归一化，便于和控制器缓存命中
        assertEquals(CloudRoute.Detail(CloudSource.DLSITE, "RJ123456"), stack.current)
        stack = stack.openWeb("RJ123456", "https://www.dlsite.com/maniax/work/=/product_id/RJ123456.html")
        assertTrue(stack.current is CloudRoute.DlsiteWeb)
        assertEquals(2, stack.routes.size)
        stack = stack.back()
        assertEquals(CloudRoute.Detail(CloudSource.DLSITE, "RJ123456"), stack.current)

        val work = AsmrOneWork(id = 99L, title = "测试作品")
        stack = stack.openPicker(work)
        assertTrue(stack.current is CloudRoute.AsmrPicker)
        assertEquals(2, stack.routes.size)
        stack = stack.back()
        assertEquals(CloudRoute.Detail(CloudSource.DLSITE, "RJ123456"), stack.current)
    }

    @Test
    fun `栈顶已是同一路由时不重复入栈`() {
        var stack = CloudRouteStack().openFavorites().openFavorites()
        assertEquals(1, stack.routes.size)
        stack = stack.openDetail(CloudSource.ASMR_ONE, "42").openDetail(CloudSource.ASMR_ONE, "42")
        assertEquals(2, stack.routes.size)
        stack = stack.openDetail(CloudSource.ASMR_ONE, "43")
        assertEquals(3, stack.routes.size)
        assertEquals(CloudRoute.Detail(CloudSource.ASMR_ONE, "43"), stack.current)
    }

    @Test
    fun `空栈返回为空且 clear 清空所有层`() {
        assertEquals(CloudRouteStack(), CloudRouteStack().back())
        val cleared = CloudRouteStack().openFavorites()
            .openDetail(CloudSource.ASMR_ONE, "1")
            .openPicker(AsmrOneWork(id = 1L))
            .clear()
        assertFalse(cleared.isOpen)
        assertEquals(null, cleared.current)
    }

    @Test
    fun `每层路由的状态键稳定且不同作品互不复用`() {
        val favorites = CloudRoute.Favorites.stateKey()
        assertEquals(favorites, CloudRoute.Favorites.stateKey())
        val a = CloudRoute.Detail(CloudSource.ASMR_ONE, "1").stateKey()
        val b = CloudRoute.Detail(CloudSource.ASMR_ONE, "2").stateKey()
        val dlsite = CloudRoute.Detail(CloudSource.DLSITE, "RJ123456").stateKey()
        assertNotEquals(a, b)
        assertNotEquals(a, dlsite)
        val web1 = CloudRoute.DlsiteWeb("RJ1", "https://example.com/a").stateKey()
        val web2 = CloudRoute.DlsiteWeb("RJ1", "https://example.com/b").stateKey()
        assertNotEquals(web1, web2)
        val pick = CloudRoute.AsmrPicker(AsmrOneWork(id = 7L)).stateKey()
        assertEquals(pick, CloudRoute.AsmrPicker(AsmrOneWork(id = 7L)).stateKey())
    }
}
