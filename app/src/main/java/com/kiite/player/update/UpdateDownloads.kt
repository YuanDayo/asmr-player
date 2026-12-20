package com.kiite.player.update

import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** [UpdateDownloader] 的应用级持有者：Activity / ViewModel 销毁不影响正在进行的下载。 */
object UpdateDownloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var instance: UpdateDownloader? = null

    fun get(context: Context): UpdateDownloader {
        instance?.let { return it }
        synchronized(this) {
            return instance ?: UpdateDownloader(
                updatesDir = File(context.applicationContext.filesDir, UpdateDownloader.UPDATES_DIR),
                scope = scope,
            ).also { instance = it }
        }
    }
}
