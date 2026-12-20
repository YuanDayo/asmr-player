package com.kiite.player.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 连接 PlaybackService 的 MediaController。
 *
 * [connect] 是单飞的：同一时刻多处调用（启动时初始化、懒连接）只会建一个 MediaController，
 * 后来的调用拿到的是同一个实例。否则两个 controller 各挂一份 Player.Listener，
 * 换曲 / 播放事件会回调两次（历史重复记录），先建的那个还会被覆盖后永远不释放。
 */
class PlayerConnection(private val context: Context) {

    private val _controller = MutableStateFlow<MediaController?>(null)
    val controller: StateFlow<MediaController?> = _controller.asStateFlow()

    private val connectLock = Mutex()

    suspend fun connect(): MediaController {
        _controller.value?.let { return it }
        return connectLock.withLock {
            _controller.value?.let { return@withLock it }
            suspendCancellableCoroutine { cont ->
                val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                val future = MediaController.Builder(context, token).buildAsync()
                future.addListener(
                    {
                        try {
                            val controller = future.get()
                            if (cont.isActive) {
                                _controller.value = controller
                                cont.resume(controller)
                            } else {
                                // 等待方已取消（例如调用方作用域被销毁）：别把没人接手的连接留下
                                runCatching { controller.release() }
                            }
                        } catch (e: Exception) {
                            cont.resumeWithException(e)
                        }
                    },
                    ContextCompat.getMainExecutor(context),
                )
                cont.invokeOnCancellation { MediaController.releaseFuture(future) }
            }
        }
    }

    fun release() {
        _controller.value?.release()
        _controller.value = null
    }
}
