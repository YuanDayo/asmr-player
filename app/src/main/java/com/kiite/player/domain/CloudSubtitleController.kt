package com.kiite.player.domain

import com.kiite.player.core.ParsedScript
import com.kiite.player.core.RemoteSubtitleRef
import com.kiite.player.data.RemoteSubtitleLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RemoteSubtitleUi(
    val stableKey: String? = null,
    val title: String? = null,
    val loading: Boolean = false,
    val parsed: ParsedScript? = null,
    val error: String? = null,
)

/** 远端播放字幕：按当前远端 stableKey 找匹配字幕并异步加载；失败不影响音频播放。 */
class CloudSubtitleController(
    private val loader: RemoteSubtitleLoader,
    private val scope: CoroutineScope,
    private val notify: (String) -> Unit,
) {
    private val _state = MutableStateFlow(RemoteSubtitleUi())
    val state: StateFlow<RemoteSubtitleUi> = _state.asStateFlow()

    private var refs: Map<String, RemoteSubtitleRef> = emptyMap()
    private var job: Job? = null
    private var currentKey: String? = null

    fun setRefs(map: Map<String, RemoteSubtitleRef>) {
        refs = map
    }

    fun onTrackChanged(stableKey: String?) {
        job?.cancel()
        job = null
        currentKey = stableKey
        if (stableKey == null) {
            _state.value = RemoteSubtitleUi()
            return
        }
        val ref = refs[stableKey]
        if (ref == null) {
            _state.value = RemoteSubtitleUi(stableKey = stableKey)
            return
        }
        _state.value = RemoteSubtitleUi(stableKey = stableKey, title = ref.path, loading = true)
        job = scope.launch {
            try {
                val parsed = loader.load(ref)
                if (currentKey == stableKey) {
                    _state.value = RemoteSubtitleUi(stableKey = stableKey, title = ref.path, parsed = parsed)
                }
            } catch (e: CancellationException) {
                if (currentKey == stableKey && job == coroutineContext[Job]) {
                    _state.value = RemoteSubtitleUi(stableKey = stableKey, title = ref.path, error = "字幕下载已取消，可重试")
                }
                throw e
            } catch (e: Exception) {
                if (currentKey == stableKey) {
                    _state.value = RemoteSubtitleUi(
                        stableKey = stableKey,
                        title = ref.path,
                        error = "字幕加载失败：" + (e.message ?: e.javaClass.simpleName),
                    )
                    notify("字幕加载失败，不影响音频播放")
                }
            }
        }
    }

    /** 重新加载当前曲目的字幕（加载失败或用户手动重试时用）。 */
    fun retry() {
        if (currentKey != null) onTrackChanged(currentKey)
    }

    fun clear() {
        job?.cancel()
        job = null
        currentKey = null
        _state.value = RemoteSubtitleUi()
    }
}
