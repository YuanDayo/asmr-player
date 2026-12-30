package com.kiite.player.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.kiite.player.MainActivity
import com.kiite.player.R
import com.kiite.player.data.ai.AiDownloadState
import com.kiite.player.data.ai.AiModelDownloader
import com.kiite.player.domain.ai.AiTasks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * AI 字幕任务前台服务（`dataSync` 类型，通知 ID 独立于下载服务）：
 * 覆盖「模型下载」与「ASR / 翻译任务」两类长任务的进度通知与保活。
 * 任务真正跑在应用级 [com.kiite.player.domain.ai.AiTaskController] 中，本服务只做通知 + 保活 + 取消入口。
 */
class AiTaskService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // 必须 5 秒内 startForeground，先用占位通知
        runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                buildNotification("AI 任务", "准备中…", null),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                },
            )
        }
        val ai = AiTasks.get(application)
        scope.launch {
            combine(ai.status, ai.downloader.states) { st, ds -> st to ds }.collect { (st, ds) ->
                val download = summarizeDownloads(ds)
                when {
                    st.running -> notify(
                        buildNotification(
                            "AI 字幕 · ${st.title.ifBlank { "任务" }}",
                            st.stageLabel + progressSuffix(st.done, st.total, st.percent),
                            st.percent,
                        ),
                    )
                    download != null -> notify(buildNotification("AI 模型下载", download.first, download.second))
                    else -> {
                        ServiceCompat.stopForeground(this@AiTaskService, ServiceCompat.STOP_FOREGROUND_DETACH)
                        stopSelf()
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            val id = intent.getStringExtra("downloadId")
            val ai = AiTasks.get(application)
            if (id == null) ai.cancelTask() else {
                val board = com.kiite.player.domain.DownloadTasks.get()
                val task = board.find(id)?.takeIf { it.running } ?: return START_NOT_STICKY
                val spec = task.spec as? com.kiite.player.core.DownloadJobSpec.Model ?: return START_NOT_STICKY
                board.cancel(id)
                ai.cancelDownload(spec.id)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun summarizeDownloads(states: Map<String, AiDownloadState>): Pair<String, Int?>? {
        val running = states.values.filter {
            it is AiDownloadState.Downloading || it is AiDownloadState.Verifying
        }
        if (running.isEmpty()) return null
        val primary = running.first()
        val text = when (primary) {
            is AiDownloadState.Downloading -> {
                val pct = if (primary.total > 0) (primary.bytes * 100 / primary.total).toInt() else 0
                val extra = if (running.size > 1) "（另有 ${running.size - 1} 个）" else ""
                "正在下载 ${primary.fileName} · $pct%$extra"
            }
            is AiDownloadState.Verifying -> "正在校验 ${primary.fileName}…"
            else -> "正在下载模型"
        }
        val pct = (primary as? AiDownloadState.Downloading)?.let {
            if (it.total > 0) (it.bytes * 100 / it.total).toInt().coerceIn(0, 100) else null
        }
        return text to pct
    }

    private fun progressSuffix(done: Long, total: Long, percent: Int?): String = when {
        total > 0 && percent != null -> " · $done/$total 句（$percent%）"
        total > 0 -> " · $done/$total"
        done > 0 -> " · 已完成 $done"
        else -> ""
    }

    private fun notify(n: Notification) {
        runCatching { NotificationManagerCompat.from(this).notify(NOTIF_ID, n) }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "AI 字幕与模型",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "AI 字幕识别、翻译与模型下载进度"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        mgr.createNotificationChannel(ch)
    }

    private fun buildNotification(title: String, text: String, percent: Int?): Notification {
        val task = com.kiite.player.domain.DownloadTasks.getOrNull()?.tasks?.value?.firstOrNull {
            it.running && it.kind == com.kiite.player.core.DownloadTaskKind.MODEL
        }?.takeIf { title == "AI 模型下载" }
        val open = PendingIntent.getActivity(
            this,
            NOTIF_ID,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (task == null) putExtra("aiQueue", true) else putExtra("downloadId", task.id)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancel = PendingIntent.getService(
            this,
            1,
            Intent(this, AiTaskService::class.java).setAction(ACTION_CANCEL).putExtra("downloadId", task?.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, "取消", cancel)
        if (percent != null) b.setProgress(100, percent, false) else b.setProgress(0, 0, true)
        return b.build()
    }

    companion object {
        private const val CHANNEL_ID = "ai_task_progress"
        private const val NOTIF_ID = 4102
        const val ACTION_CANCEL = "com.kiite.player.ai.TASK_CANCEL"

        /** 把服务拉成前台（幂等：已在跑时重复调用无副作用）。 */
        fun start(ctx: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    ctx,
                    Intent(ctx.applicationContext, AiTaskService::class.java),
                )
            }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx.applicationContext, AiTaskService::class.java)) }
        }
    }
}
