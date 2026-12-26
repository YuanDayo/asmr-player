package com.kiite.player.core

/** 文件树里的一个音频 / 文本叶子节点（来源无关输入）。 */
data class CloudFileCandidate(
    val path: String,
    val streamUrl: String? = null,
    val downloadUrl: String? = null,
    val lowStreamUrl: String? = null,
    val durationMs: Long? = null,
    val sizeBytes: Long? = null,
    val format: String? = null,
)

data class CloudSubtitleCandidate(
    val path: String,
    val url: String,
    val language: String? = null,
)

data class CloudTrackSlot(
    val variantGroup: String,
    val title: String,
    val relativePath: String,
    val selected: CloudFileCandidate,
    val alternatives: List<CloudFileCandidate> = emptyList(),
    val isBonus: Boolean = false,
    val subtitle: CloudSubtitleCandidate? = null,
)

data class CloudSelection(
    val main: List<CloudTrackSlot>,
    val bonuses: List<CloudTrackSlot>,
) {
    fun queue(includeBonus: Boolean): List<CloudTrackSlot> = if (includeBonus) main + bonuses else main
}

/**
 * 远端文件树选轨：把「格式桶目录 / SE 变体 / 特典目录 / 双扩展名字幕」归一成默认连播队列。
 *
 * 输入与来源无关（asmr.one 节点、DLsite Play 的 tree/playfile 都先转成 [CloudFileCandidate]），
 * 因此规则可以在 JVM 单测里覆盖，不需要网络。
 */
object CloudTrackSelector {

    val AUDIO_EXTENSIONS = listOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")
    val FORMAT_PRIORITY = listOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")
    private val SUBTITLE_EXTENSIONS = setOf("vtt", "srt", "lrc", "ass", "txt")
    private val AUDIO_EXT_SUFFIX = Regex(
        "\\.(" + AUDIO_EXTENSIONS.joinToString("|") + ")(\\.[^.]+)?$",
        RegexOption.IGNORE_CASE,
    )
    private val FORMAT_DIRS = AUDIO_EXTENSIONS.toSet()
    private val SE_TOKENS = listOf(
        "seなし", "se無し", "se无", "se off", "no se", "seあり", "se有り", "se有", "with se",
        "se cut", "se_cut", "secut", "seカット",
    )
    private val BONUS_WORDS = listOf("特典", "おまけ", "omake", "bonus", "after", "赠品", "贈品")
    private val FORMAT_DIR_REGEX = Regex(
        "^(?:\\d+[\\s_.\\-]*)?(mp3|wav|flac|m4a|aac|ogg|opus)(?:[\\s_.\\-]*(?:版|ファイル|音源))?$",
        RegexOption.IGNORE_CASE,
    )
    private val SUBTITLE_LANG_PATTERNS = listOf(
        "zh-hans" to Regex("zh[-_]?hans|zh[-_]?cn|简体|简中|\\bchs\\b|\\bsc\\b"),
        "zh-hant" to Regex("zh[-_]?hant|zh[-_]?tw|繁體|繁体|繁中|\\bcht\\b|\\btc\\b"),
        "zh" to Regex("中文|\\bzh\\b|\\bchi\\b"),
        "ja" to Regex("日本語|\\bja\\b|\\bjp\\b|日文"),
        "en" to Regex("english|\\ben\\b|英文"),
    )
    val DEFAULT_SUBTITLE_LANGUAGES = listOf("zh-hans", "zh-hant", "zh", "ja", "en")

    fun fileName(path: String): String = path.replace('\\', '/').substringAfterLast('/')

    fun extensionOf(path: String): String =
        fileName(path).substringAfterLast('.', "").lowercase()

    fun isAudioPath(path: String): Boolean {
        val ext = extensionOf(path)
        return ext in AUDIO_EXTENSIONS && !fileName(path).lowercase().endsWith(".wav.vtt")
    }

    fun isSubtitlePath(path: String): Boolean {
        val name = fileName(path).lowercase()
        val ext = name.substringAfterLast('.', "")
        if (ext !in SUBTITLE_EXTENSIONS) return false
        if (ext == "txt" && !name.contains("track") && !name.any { it.isDigit() }) return false
        return true
    }

    fun isBonusDir(segment: String): Boolean {
        val lower = segment.lowercase()
        return BONUS_WORDS.any { lower.contains(it) }
    }

    fun isBonusPath(path: String): Boolean =
        path.replace('\\', '/').split('/').any { isBonusDir(it) }

    fun isFormatDir(segment: String): Boolean {
        val trimmed = segment.trim()
        return trimmed.lowercase() in FORMAT_DIRS || FORMAT_DIR_REGEX.matches(trimmed)
    }

    fun isSeVariantDir(segment: String): Boolean {
        val lower = segment.trim().lowercase()
        return SE_TOKENS.any { lower == it || lower.contains(it) }
    }

    /** 去掉格式目录 / SE 变体标记 / 前导零后的内容槽位；不同格式桶的同名轨会落到同一个槽位。 */
    fun variantGroup(path: String): String {
        val segments = path.replace('\\', '/').split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return ""
        val dirs = segments.dropLast(1).filterNot { isFormatDir(it) || isSeVariantDir(it) }
        val stem = stripAudioExtension(segments.last())
        val parts = dirs.map { normalizeStem(it) }.filter { it.isNotEmpty() } + normalizeStem(stem)
        return parts.joinToString("/")
    }

    fun normalizeStem(raw: String): String {
        var s = raw.lowercase().trim()
        for (token in SE_TOKENS) {
            s = s.replace(token, " ")
        }
        s = s.replace(Regex("[()\\[\\]【】]"), " ")
        s = s.replace(Regex("[\\s_]+"), " ").trim()
        s = s.replace(Regex("(?<![0-9])0+(\\d)"), "$1")
        return s
    }

    private fun stripAudioExtension(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext in AUDIO_EXTENSIONS) name.substringBeforeLast('.') else name
    }

    /** 字幕文件匹配用的槽位：`Track01.wav.vtt`、`Track01.vtt`、`台本/01.lrc` 都能归一。 */
    fun subtitleGroup(path: String): String {
        val segments = path.replace('\\', '/').split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return ""
        var name = segments.last()
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext in SUBTITLE_EXTENSIONS) name = name.substringBeforeLast('.')
        // `Track01.wav.vtt` 与 `Track01.wav.zh-CN.vtt` 都要归到 Track01
        name = name.replace(AUDIO_EXT_SUFFIX, "")
        val dirs = segments.dropLast(1).filterNot { isFormatDir(it) || isSeVariantDir(it) }
        return (dirs.map { normalizeStem(it) } + normalizeStem(name)).filter { it.isNotEmpty() }.joinToString("/")
    }

    fun subtitleLanguage(path: String, declared: String? = null): String {
        val hint = ((declared ?: "") + " " + path).lowercase()
        return SUBTITLE_LANG_PATTERNS.firstOrNull { it.second.containsMatchIn(hint) }?.first ?: "und"
    }

    private fun languageRank(lang: String, preference: List<String>): Int {
        val idx = preference.indexOfFirst { it.equals(lang, ignoreCase = true) }
        return if (idx >= 0) idx else 100
    }

    fun select(
        files: List<CloudFileCandidate>,
        subtitles: List<CloudSubtitleCandidate> = emptyList(),
        lowQualityPreferred: Boolean = false,
        subtitleLanguages: List<String> = DEFAULT_SUBTITLE_LANGUAGES,
    ): CloudSelection {
        val audio = files.filter { isAudioPath(it.path) }
        val slots = audio.groupBy { variantGroup(it.path) }.map { (group, list) ->
            val sorted = list.sortedWith { a, b ->
                val byRank = formatRank(a, lowQualityPreferred).compareTo(formatRank(b, lowQualityPreferred))
                if (byRank != 0) byRank else naturalCompare(a.path, b.path)
            }
            val selected = sorted.first()
            val bonus = list.all { isBonusPath(it.path) } || isBonusPath(selected.path)
            CloudTrackSlot(
                variantGroup = group,
                title = stripAudioExtension(fileName(selected.path)),
                relativePath = selected.path.replace('\\', '/'),
                selected = selected,
                alternatives = sorted.drop(1),
                isBonus = bonus,
                subtitle = bestSubtitle(group, subtitles, subtitleLanguages),
            )
        }.sortedWith { a, b -> naturalCompare(a.relativePath, b.relativePath) }
        return CloudSelection(main = slots.filter { !it.isBonus }, bonuses = slots.filter { it.isBonus })
    }

    private fun formatRank(candidate: CloudFileCandidate, lowQualityPreferred: Boolean): Int {
        val extRank = FORMAT_PRIORITY.indexOf(extensionOf(candidate.path)).let { if (it < 0) 99 else it }
        val lowRank = if (lowQualityPreferred && !candidate.lowStreamUrl.isNullOrBlank()) 0 else 1
        return lowRank * 100 + extRank
    }

    private fun bestSubtitle(
        group: String,
        subtitles: List<CloudSubtitleCandidate>,
        preference: List<String>,
    ): CloudSubtitleCandidate? {
        if (subtitles.isEmpty()) return null
        val baseName = group.substringAfterLast('/')
        val scored = subtitles.mapNotNull { sub ->
            val subGroup = subtitleGroup(sub.path)
            val subBase = subGroup.substringAfterLast('/')
            val score = when {
                subGroup == group -> 0
                subBase == baseName && baseName.isNotEmpty() -> 1
                else -> return@mapNotNull null
            }
            val lang = subtitleLanguage(sub.path, sub.language)
            Triple(sub, score, languageRank(lang, preference))
        }.sortedWith(compareBy({ it.second }, { it.third }, { it.first.path }))
        return scored.firstOrNull()?.first
    }

    /** 自然排序：`Track2` < `Track10`，`Disc 1` < `Disc 2`。 */
    fun naturalCompare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val si = i
                while (i < a.length && a[i].isDigit()) i++
                val sj = j
                while (j < b.length && b[j].isDigit()) j++
                val na = a.substring(si, i).trimStart('0').ifEmpty { "0" }
                val nb = b.substring(sj, j).trimStart('0').ifEmpty { "0" }
                if (na.length != nb.length) return na.length.compareTo(nb.length)
                val cmp = na.compareTo(nb)
                if (cmp != 0) return cmp
            } else {
                val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmp != 0) return cmp
                i++
                j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }
}
