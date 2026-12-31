package com.kiite.desktop.playback

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.io.File

/**
 * libvlc 3.x 薄 JNA 绑定（方案 B：禁 vlcj，仅声明本应用用到的函数）。
 *
 * 说明：
 * - 只通过 [LibVlcNative] 访问 libvlc；音频/解码/字幕解析全部走本地文件，不开启任何网络模块；
 * - 句柄 `Pointer` 只在引擎适配层内部流转，绝不暴露到 UI 状态模型。
 */
interface LibVlcNative : Library {
    fun libvlc_new(argc: Int, argv: Pointer): Pointer?
    fun libvlc_release(instance: Pointer)
    fun libvlc_errmsg(): Pointer?

    fun libvlc_media_new_path(instance: Pointer, path: String): Pointer?
    fun libvlc_media_new_location(instance: Pointer, location: String): Pointer?
    fun libvlc_media_release(media: Pointer)
    fun libvlc_media_get_duration(media: Pointer): Long

    fun libvlc_media_player_new(instance: Pointer): Pointer?
    fun libvlc_media_player_release(player: Pointer)
    fun libvlc_media_player_set_media(player: Pointer, media: Pointer)
    fun libvlc_media_player_play(player: Pointer): Int
    fun libvlc_media_player_pause(player: Pointer)
    fun libvlc_media_player_stop(player: Pointer)
    fun libvlc_media_player_set_pause(player: Pointer, doPause: Int)
    fun libvlc_media_player_is_playing(player: Pointer): Int
    fun libvlc_media_player_get_state(player: Pointer): Int
    fun libvlc_media_player_get_time(player: Pointer): Long
    fun libvlc_media_player_set_time(player: Pointer, time: Long): Int
    fun libvlc_media_player_get_length(player: Pointer): Long
    fun libvlc_media_player_set_rate(player: Pointer, rate: Float): Int
    fun libvlc_media_player_get_rate(player: Pointer): Float
    fun libvlc_media_player_set_hwnd(player: Pointer, drawable: Pointer?)

    fun libvlc_audio_set_volume(player: Pointer, volume: Int): Int
    fun libvlc_audio_get_volume(player: Pointer): Int
    fun libvlc_audio_set_mute(player: Pointer, status: Int)
    fun libvlc_audio_output_device_list_get(instance: Pointer, aout: String?): Pointer?
    fun libvlc_audio_output_device_list_release(list: Pointer)
    fun libvlc_audio_output_device_set(player: Pointer, module: String?, device_id: String?)
}

private interface Kernel32DllDir : StdCallLibrary {
    fun SetDllDirectoryW(lpPathName: String?): Boolean
}

/** 负责按显式目录加载 libvlc 并传入离线安全参数。 */
object LibVlcRuntimeLoader {

    /**
     * 离线参数（全部经 libvlc 3.0.21 `--longhelp --advanced` 与 libvlc_new 实测核验）：
     * - `--no-lua`：禁用 Lua 脚本（含在线扩展/解析器），彻底关闭 Lua 插件面；
     * - `--no-metadata-network-access`：禁止在线元数据/专辑封面联网请求；
     * - `--no-video-title-show`：不叠加视频 OSD 文件名；
     * - `--no-sub-autodetect-file` / `--no-sub-autodetect` / `--no-spu`：台本由侧栏自研渲染，不自动加载/渲染内封或外挂字幕轨；
     * - `--no-media-library`：不使用 libvlc 自带媒体库（由 Kiite 自建 SQLite 索引）；
     * - `--no-stats`：不上报/累计统计。
     * 纯软件解码由 `prepare_libvlc.py` 不打包 d3d11va/dxva2/mft 硬件解码插件保证（`--avcodec-hw` 是模块名参数，
     * 传 `none` 找不到同名模块会回退 `any`，因此从插件白名单源头裁剪）。
     * 以上全部经 Python ctypes 逐项 `libvlc_new` 实测接受（`--no-sap`/`--no-sub`/`--no-qt-*` 等在精简插件集下会导致 libvlc_new 失败，已剔除）。
     * 插件目录约定：libvlc 3.0 自动加载 `libvlc.dll` 同级 `plugins/` 目录（不支持 `--plugin-path` 启动参数）。
     */
    fun buildOfflineArgs(extra: List<String> = emptyList()): Array<String> {
        val base = mutableListOf(
            "--no-lua",
            "--no-metadata-network-access",
            "--no-video-title-show",
            "--no-sub-autodetect-file",
            "--no-sub-autodetect",
            "--no-spu",
            "--no-media-library",
            "--no-stats",
        )
        base.addAll(extra)
        return base.toTypedArray()
    }

    fun locateLibVlcDir(): File? {
        val appImageCandidate: File? = run {
            val appPath = System.getProperty("jpackage.app-path") ?: return@run null
            val exeDir = File(appPath).parentFile ?: return@run null
            File(exeDir, "libvlc")
        }
        val candidates = listOfNotNull(
            System.getProperty("kiite.libvlc.dir")?.let(::File),
            System.getenv("KIITE_LIBVLC_DIR")?.let(::File),
            appImageCandidate,
            File("desktopApp/build/bundled-libvlc"),
            File("build/bundled-libvlc"),
        )
        return candidates.firstOrNull { File(it, "libvlc.dll").isFile && File(it, "libvlccore.dll").isFile }
    }

    fun load(dir: File = locateLibVlcDir() ?: throw IllegalStateException("未找到随应用捆绑的 libvlc 运行库（libvlc.dll/libvlccore.dll）")): Pair<LibVlcNative, Array<String>> {
        require(File(dir, "libvlc.dll").isFile) { "libvlc.dll 不存在：$dir" }
        // 先让系统能找到 libvlccore 及插件依赖的第三方 DLL（avcodec/d3d 等位于 vlc 根目录）
        runCatching { Native.load("kernel32", Kernel32DllDir::class.java, W32APIOptions.UNICODE_OPTIONS).SetDllDirectoryW(dir.absolutePath) }
        // 先把 libvlccore.dll 装入进程模块列表，保证 libvlc.dll 的导入解析到本目录副本
        System.load(File(dir, "libvlccore.dll").absolutePath)
        val api = Native.load(File(dir, "libvlc.dll").absolutePath, LibVlcNative::class.java)
        return api to buildOfflineArgs()
    }
}
