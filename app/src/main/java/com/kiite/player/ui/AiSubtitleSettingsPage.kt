@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.ai.translate.Glossary
import com.kiite.player.ai.translate.MtStyles
import com.kiite.player.data.AppSettings
import com.kiite.player.data.ai.AiDisplayModes
import com.kiite.player.data.ai.AiDownloadState
import com.kiite.player.data.ai.AiModelDownloader
import com.kiite.player.data.ai.AiModelEntry
import com.kiite.player.data.ai.AiModelKinds
import com.kiite.player.data.ai.CloudAiProfile
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AiLicenseMaxHeight = 320.dp
private val AiGlossaryFieldMinHeight = 120.dp

/**
 * 设置 → 字幕与 AI 二级页（WP6）：
 * 模型管理（应用内按需下载 / 删除）→ 本地识别与翻译设置 → 云端 API（可选）→ 网络连接模式（HTTP 双模式 + 自定义 origin）。
 */
@Composable
internal fun AiSubtitleSettingsPage(vm: MainViewModel, settings: AppSettings) {
    val downloadStates by vm.aiDownloadStates.collectAsStateWithLifecycle()
    val task by vm.aiTask.collectAsStateWithLifecycle()
    val models = vm.aiModels
    val totalReady = models.sumOf { vm.aiModelUsedBytes(it.modelId) }
    val context = LocalContext.current
    val queue by vm.aiQueue.collectAsStateWithLifecycle()
    val aiRevision by vm.aiRevision.collectAsStateWithLifecycle()
    var pendingImportModelId by remember { mutableStateOf<String?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = pendingImportModelId
        pendingImportModelId = null
        if (uri != null && id != null) vm.aiImportModel(id, uri)
    }
    var licenseModel by remember { mutableStateOf<AiModelEntry?>(null) }
    val cloudTest by vm.aiCloudTest.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var pendingGlossaryImport by remember { mutableStateOf(false) }
    val glossaryImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingGlossaryImport = false
        if (uri != null) {
            scope.launch {
                val text = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }
                }.getOrNull()
                if (text.isNullOrBlank()) {
                    vm.say("无法读取所选术语文件")
                } else {
                    val parsed = runCatching { Glossary.parseImported(text) }.getOrNull()
                    if (parsed.isNullOrEmpty()) {
                        vm.say("术语文件解析失败：支持 JSON、CSV（原文,译法）或每行一条「原文=译法」")
                    } else {
                        vm.setAiGlossary(Glossary.formatLines(parsed))
                        vm.say("已导入术语 " + parsed.size + " 条")
                    }
                }
            }
        }
    }
    var pendingGlossaryExport by remember { mutableStateOf<Pair<String, String>?>(null) }
    val glossaryExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val req = pendingGlossaryExport
        pendingGlossaryExport = null
        if (uri != null && req != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(req.second.toByteArray(Charsets.UTF_8))
                } ?: error("无法打开输出流")
            }.isSuccess
            vm.say(if (ok) "已导出 " + req.first else "导出失败，请重试")
        }
    }

    var advanced by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    SectionCard("字幕与 AI · ${vm.aiTargetLabel()}") {
        val missing = remember(aiRevision, downloadStates, settings.aiAsrModelId) { vm.aiModelsForGenerate() }
        FieldHint(if (missing.isEmpty()) "识别已就绪" else "识别待安装：" + missing.joinToString { it.displayName })
        val backend = if (settings.aiTranslateBackend.startsWith("cloud")) "云端" else "本地"
        FieldHint("$backend 翻译 · " + if (vm.aiTranslationConfigured()) "已配置" else "待配置或安装")
        TextAction(text = if (advanced) "收起高级设置" else "高级设置 · 参数、术语表和网络", onClick = { advanced = !advanced })
    }
    // 展开的高级项紧跟开关卡片：以前散落在「本地识别 / 云端 API」附近，
    // 点开按钮后当前屏看不到任何变化、新增内容还在两三屏之下，读起来就像「点了没用」。
    if (advanced) {
        SectionCard("高级设置 · 识别热词") {
            FieldLabel("识别热词（Qwen3-ASR 生效，逗号分隔；留空时自动使用术语表原文）")
            var hotwordsText by remember(settings.aiAsrHotwords) { mutableStateOf(settings.aiAsrHotwords) }
            OutlinedTextField(
                value = hotwordsText,
                onValueChange = { hotwordsText = it },
                label = { Text("如：先輩,メイド,ご主人様") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextAction(text = "保存热词", onClick = {
                    vm.setAiAsrHotwords(hotwordsText.trim())
                    vm.say("热词已保存")
                })
            }
        }
        SectionCard("高级设置 · 术语表与文风") {
            FieldLabel("文风预设")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                for ((id, label) in MtStyles.ALL) {
                    AsmrFilterChip(
                        selected = settings.aiMtStyle == id,
                        onClick = { vm.setAiMtStyle(id) },
                        label = { Text(label) },
                    )
                }
            }
            FieldHint("文风要求会注入本地 Hy-MT3 与云端翻译的提示词：自然口语 / 亲昵称呼 / 忠实直译。")
            FieldLabel("术语表（每行一条：原文=译法；只注入本批命中的术语）")
            var glossaryText by remember(settings.aiGlossary) { mutableStateOf(settings.aiGlossary) }
            OutlinedTextField(
                value = glossaryText,
                onValueChange = { glossaryText = it },
                label = { Text("原文=译法") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AiGlossaryFieldMinHeight),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextAction(text = "保存术语表", onClick = {
                    val normalized = Glossary.formatLines(Glossary.parse(glossaryText))
                    glossaryText = normalized
                    vm.setAiGlossary(normalized)
                    vm.say("术语表已保存（" + Glossary.parse(normalized).size + " 条）")
                })
                TextAction(text = "导入 JSON/CSV", onClick = {
                    pendingGlossaryImport = true
                    glossaryImportLauncher.launch(arrayOf("application/json", "text/csv", "text/plain", "text/comma-separated-values", "*/*"))
                })
                TextAction(text = "导出 JSON", onClick = {
                    val map = Glossary.parse(glossaryText)
                    if (map.isEmpty()) {
                        vm.say("术语表为空")
                    } else {
                        pendingGlossaryExport = "kiite-glossary.json" to Glossary.toJson(map)
                        glossaryExportLauncher.launch("kiite-glossary.json")
                    }
                })
                TextAction(text = "导出 CSV", onClick = {
                    val map = Glossary.parse(glossaryText)
                    if (map.isEmpty()) {
                        vm.say("术语表为空")
                    } else {
                        pendingGlossaryExport = "kiite-glossary.csv" to Glossary.toCsv(map)
                        glossaryExportLauncher.launch("kiite-glossary.csv")
                    }
                })
            }
            FieldHint("术语表与文风修改后，重新翻译时生效；手动编辑过的译文默认受保护，不覆盖。")
        }
        SectionCard("高级设置 · 网络连接模式（云端 API）") {
            FieldLabel("模式")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                AsmrFilterChip(
                    selected = settings.aiNetworkMode != "lan",
                    onClick = { vm.setAiNetworkMode("secure") },
                    label = { Text("安全模式（仅 HTTPS，默认）") },
                )
                AsmrFilterChip(
                    selected = settings.aiNetworkMode == "lan",
                    onClick = { vm.setAiNetworkMode("lan") },
                    label = { Text("局域网兼容模式（放行私网 IP HTTP）") },
                )
            }
            FieldHint(
                "安全模式：明文 HTTP 只放行本机回环（127.0.0.1 / localhost / ::1）。\n" +
                    "局域网兼容模式：额外放行私网字面 IP 的 HTTP（如 http://192.168.1.10:11434），" +
                    "公网 IP 与普通域名仍强制 HTTPS。",
            )
            FieldLabel("自定义允许的 HTTP origin（每行一个，如 http://192.168.1.10:11434）")
            var originsText by remember(settings.aiCleartextOrigins) { mutableStateOf(settings.aiCleartextOrigins) }
            OutlinedTextField(
                value = originsText,
                onValueChange = { originsText = it },
                label = { Text("http://host:port") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextAction(text = "保存白名单", onClick = { vm.setAiCleartextOrigins(originsText.trim()) })
                TextAction(text = "一键清空", onClick = {
                    originsText = ""
                    vm.setAiCleartextOrigins("")
                })
            }
            FieldHint("明文 HTTP 不加密，API Key 与字幕文本可能被窃听或篡改；只为你信任的地址开启。")
        }
    }
    SectionCard("翻译后端与语言") {
        FieldLabel("目标语言")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf(
                "zh-CN" to "简体中文",
                "zh-TW" to "繁体中文",
                "en" to "英语",
                "ja" to "日语",
                "ko" to "韩语",
            ).forEach { (id, label) ->
                AsmrFilterChip(
                    selected = settings.aiTranslateTargetLang == id,
                    onClick = { vm.setAiTranslateTargetLang(id) },
                    label = { Text(label) },
                )
            }
        }
        FieldLabel("翻译后端")
        val config = vm.aiCloudConfig()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            AsmrFilterChip(
                selected = settings.aiTranslateBackend == "local",
                onClick = { vm.setAiTranslateBackend("local") },
                label = { Text("本地模型（Hy-MT3 · 推荐）") },
            )
            for (profile in config.profiles) {
                val backend = "cloud:${profile.id}"
                AsmrFilterChip(
                    selected = settings.aiTranslateBackend == backend,
                    onClick = { vm.setAiTranslateBackend(backend) },
                    label = { Text("云端 · ${profile.name}") },
                )
            }
        }
        FieldHint("本地模型无云端内容审核、文本不出设备；未下载本地模型时可先用云端翻译（ASMR/R18 内容可能被服务商拒译或净化）。")

        FieldLabel("默认显示语言")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf(
                AiDisplayModes.ORIGINAL to "原文",
                AiDisplayModes.TRANSLATED to "译文",
                AiDisplayModes.BILINGUAL to "双语",
            ).forEach { (id, label) ->
                AsmrFilterChip(
                    selected = settings.aiDisplayLanguage == id,
                    onClick = { vm.setAiDisplayLanguage(id) },
                    label = { Text(label) },
                )
            }
        }
        FieldLabel("双语上下顺序")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            AsmrFilterChip(
                selected = settings.aiBilingualTranslatedFirst,
                onClick = { vm.setAiBilingualTranslatedFirst(true) },
                label = { Text("译文在上") },
            )
            AsmrFilterChip(
                selected = !settings.aiBilingualTranslatedFirst,
                onClick = { vm.setAiBilingualTranslatedFirst(false) },
                label = { Text("原文在上") },
            )
        }
        SwitchRow(
            "无人工时间轴台本时，AI 字幕生成后自动切换显示",
            settings.aiAutoSwitchAiScript,
            vm::setAiAutoSwitchAiScript,
        )
        FieldHint("切换时会有提示，可在台本详情里随时切回内嵌歌词 / 原字幕；切回后会记住你的选择，不再自动强切。")
    }

    val guideUri = androidx.compose.ui.platform.LocalUriHandler.current
    SectionCard("使用说明") {
        FieldHint("模型怎么选、任务怎么跑、云端 API 怎么填、常见问题怎么解？打开详细使用说明（托管在 GitHub）。")
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TextAction(
                text = "打开使用说明（GitHub）",
                onClick = { runCatching { guideUri.openUri(com.kiite.player.AppInfo.USER_GUIDE_URL) } },
            )
        }
    }

    SectionCard("模型管理（应用内按需下载）") {
        FieldHint(
            "模型权重不随安装包内置、不会自动下载；只有点「下载」才会获取模型，" +
                "下载完成后按目录内硬编码的 SHA-256 校验，校验不过不会启用。",
        )
        Text(
            "已占用空间：" + AiModelDownloader.formatBytes(totalReady),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.xs))
        for (model in models) {
            AiModelRow(
                vm = vm,
                model = model,
                state = downloadStates[model.modelId],
                taskRunning = task.running,
                aiRevision = aiRevision,
                onImport = { id ->
                    pendingImportModelId = id
                    importLauncher.launch(arrayOf("*/*"))
                },
            )
            Spacer(Modifier.height(Spacing.xs))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TextAction(text = "一键下载推荐组合", onClick = { vm.aiDownloadRecommended() }, enabled = models.any {
                    !vm.aiModelReady(it.modelId) && downloadStates[it.modelId] !is AiDownloadState.Downloading
                })
        }
        FieldHint(
            "推荐组合：SenseVoiceSmall INT8 + Silero VAD（约 240 MB）+ Hy-MT3-1.8B Q4_K_M（约 1.35 GB）。" +
                "只下 ASR 可生成原文字幕并搭配云端翻译；已有台本也可只下翻译模型。",
        )
    }

    SectionCard("许可与署名") {
        for (model in models) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(model.displayName + " · " + model.licenseId, style = MaterialTheme.typography.bodySmall)
                    if (model.attribution.isNotBlank()) {
                        Text(
                            model.attribution,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextAction(text = "查看许可", onClick = { licenseModel = model })
            }
        }
        FieldHint("SenseVoiceSmall 依据 FunASR Model License v1.1 使用并署名；Hy-MT3-1.8B 为 Apache-2.0；Silero VAD 为 MIT。")
    }

    SectionCard("本地识别") {
        FieldLabel("默认识别模型")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            for (model in models.filter { it.kind == AiModelKinds.ASR }) {
                AsmrFilterChip(
                    selected = settings.aiAsrModelId == model.modelId,
                    onClick = { vm.setAiAsrModelId(model.modelId) },
                    label = { Text(model.displayName) },
                )
            }
        }
        FieldHint(
            "SenseVoiceSmall（约 240 MB，默认）：中/英/日/韩/粤，带词级时间戳。" +
                "Qwen3-ASR-0.6B（约 987 MB，高精度可选，需另下载）：30 种语言 + 22 种中文方言、支持热词，" +
                "无词级时间戳（时间轴按 VAD 句级边界），对带 BGM/歌声更稳；建议 8 GB RAM 以上。",
        )
        FieldLabel("源语言")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf(
                "auto" to "自动",
                "ja" to "日语",
                "zh" to "中文",
                "en" to "英语",
                "ko" to "韩语",
                "yue" to "粤语",
            ).forEach { (id, label) ->
                AsmrFilterChip(
                    selected = settings.aiAsrSourceLang == id,
                    onClick = { vm.setAiAsrSourceLang(id) },
                    label = { Text(label) },
                )
            }
        }
        SwitchRow("保留事件标签（笑声、水声等显示为括号提示）", settings.aiAsrShowEventTags, vm::setAiAsrShowEventTags)
        SwitchRow("识别完成后自动接着翻译", settings.aiAsrAutoTranslate, vm::setAiAsrAutoTranslate)
    }

    SectionCard("云端 API（可选）") {
        var profilesRev by remember { mutableIntStateOf(0) }
        val cloudConfig = remember(profilesRev, settings.aiCloudActiveProfile) { vm.aiCloudConfig() }
        FieldHint("只上传字幕文本，不上传音频；费用与隐私政策以所选服务商为准。")
        for (profile in cloudConfig.profiles) {
            var confirmDelete by remember(profile.id) { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(profile.name, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        profile.model + " · " + profile.baseUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "API Key：" + CloudAiProfileSummary.keyHint(vm.aiCloudApiKey(profile.id)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextAction(text = "删除", onClick = { confirmDelete = true })
            }
            if (confirmDelete) {
                AppDialog(onDismissRequest = { confirmDelete = false }, title = "删除云端配置？") {
                    Text("会删除「${profile.name}」及其 API Key 密文。", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(Spacing.sm))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextAction(text = "取消", onClick = { confirmDelete = false })
                        TextAction(text = "删除", onClick = {
                            vm.aiDeleteCloudProfile(profile.id)
                            if (settings.aiTranslateBackend == "cloud:${profile.id}") vm.setAiTranslateBackend("local")
                            profilesRev++
                            confirmDelete = false
                        })
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))

        var name by remember { mutableStateOf("") }
        var baseUrl by remember { mutableStateOf("") }
        var model by remember { mutableStateOf("") }
        var apiKey by remember { mutableStateOf("") }
        FieldHint("常见 Base URL：DeepSeek https://api.deepseek.com ；OpenAI https://api.openai.com/v1 ；通义兼容模式 https://dashscope.aliyuncs.com/compatible-mode/v1 ；本机 Ollama http://127.0.0.1:11434/v1")
        FieldLabel("预设（点一下填入下方表单，可再修改）")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val presets = listOf(
                Triple("DeepSeek", "https://api.deepseek.com", "deepseek-chat"),
                Triple("通义千问", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
                Triple("硅基流动", "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-7B-Instruct"),
                Triple("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
                Triple("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
                Triple("本机 Ollama", "http://127.0.0.1:11434/v1", "qwen2.5:7b"),
            )
            for ((presetName, presetUrl, presetModel) in presets) {
                AsmrFilterChip(
                    selected = baseUrl.trim() == presetUrl && model.trim() == presetModel,
                    onClick = {
                        name = presetName
                        baseUrl = presetUrl
                        model = presetModel
                    },
                    label = { Text(presetName) },
                )
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("名称（如 DeepSeek）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text("Base URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text("模型名（如 deepseek-chat）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API Key（加密保存，不写入备份）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TextAction(text = "测试连接", onClick = {
                if (baseUrl.isBlank() || model.isBlank()) {
                    vm.say("请先填写 Base URL 与模型名")
                    return@TextAction
                }
                vm.aiTestCloudConnection(baseUrl, model, apiKey)
            })
            TextAction(text = "保存云端配置", onClick = {
                if (baseUrl.isBlank() || model.isBlank()) {
                    vm.say("请先填写 Base URL 与模型名")
                    return@TextAction
                }
                if (!baseUrl.trim().startsWith("https://") && !baseUrl.trim().startsWith("http://")) {
                    vm.say("Base URL 需要以 https:// 或 http:// 开头")
                    return@TextAction
                }
                val id = "p" + java.util.UUID.randomUUID().toString().replace("-", "").take(8)
                vm.aiSaveCloudProfile(
                    CloudAiProfile(
                        id = id,
                        name = name.trim().ifBlank { model.trim() },
                        baseUrl = baseUrl.trim(),
                        model = model.trim(),
                    ),
                    apiKey,
                )
                name = ""
                baseUrl = ""
                model = ""
                apiKey = ""
                profilesRev++
            })
        }
        cloudTest?.let { result ->
            Text(
                result.message,
                style = MaterialTheme.typography.bodySmall,
                color = if (result.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
        FieldHint("「测试连接」用上方表单里的 Base URL / 模型 / Key 发 1 句固定日译中（消耗极小），显示延迟与示例译文或错误原因；测试使用当前网络连接模式。")
    }

    SectionCard("当前 AI 任务") {
        if (task.running) {
            Text(
                "${task.stageLabel} · ${task.title}" +
                    (task.percent?.let { " · $it%" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextAction(text = "取消任务", onClick = { vm.aiCancelTask() })
            }
        } else if (!task.message.isNullOrBlank() || !task.error.isNullOrBlank()) {
            Text(
                task.error ?: task.message ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = if (task.stage == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FieldHint("当前没有运行中的 AI 任务。在播放页展开台本状态胶囊可使用「AI 生成字幕 / 翻译 / 切回之前的来源」。")
        }
    }

    SectionCard("任务队列") {
        val active = queue.count { it.isActive }
        FieldHint(
            if (queue.isEmpty()) {
                "队列为空。在播放页台本详情里可单曲生成/翻译，或点「批量排队本作品」。"
            } else {
                "排队 / 运行中 $active 首 · 共 ${queue.size} 条记录（串行执行）"
            },
        )
        for (item in queue) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title + " · " + queueKindLabel(item.kind) + " · " + queueStateLabel(item.state),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!item.message.isNullOrBlank()) {
                        Text(
                            item.message ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (item.state == "queued") {
                    TextAction(text = "移除", onClick = { vm.aiRemoveQueued(item.id) })
                }
            }
        }
        if (queue.any { !it.isActive }) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextAction(text = "清空已完成", onClick = { vm.aiClearFinishedQueue() })
            }
        }
    }

    licenseModel?.let { model ->
        val licenseText = remember(model.modelId) {
            runCatching {
                context.assets.open(model.licenseTextAsset).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrDefault("无法读取许可文本：" + model.licenseTextAsset)
        }
        AppDialog(onDismissRequest = { licenseModel = null }, title = model.displayName + " · " + model.licenseId) {
            Text(
                model.attribution,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                licenseText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = AiLicenseMaxHeight)
                    .verticalScroll(rememberScrollState()),
            )
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction(text = "关闭", onClick = { licenseModel = null })
            }
        }
    }
}

@Composable
private fun AiModelRow(
    vm: MainViewModel,
    model: AiModelEntry,
    state: AiDownloadState?,
    taskRunning: Boolean,
    aiRevision: Int,
    onImport: (String) -> Unit,
) {
    val ready = remember(aiRevision, state) { vm.aiModelReady(model.modelId) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    model.displayName + "（" + kindLabel(model.kind) + "）",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    AiModelDownloader.formatBytes(model.sizeBytes) + " · " + model.licenseId +
                        (if (model.attribution.isNotBlank()) " · " + model.attribution else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    statusText(ready, state),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state is AiDownloadState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val tasks by vm.downloadTasks.collectAsStateWithLifecycle()
            val download = tasks.firstOrNull { (it.spec as? com.kiite.player.core.DownloadJobSpec.Model)?.id == model.modelId }
            Column(horizontalAlignment = Alignment.End) {
                when {
                    download != null && (download.active || download.retryable && !ready) -> {
                        TextAction(text = "查看下载", onClick = { vm.openDownloads(download.id) })
                        if (!download.active) TextAction(text = "导入文件", onClick = { onImport(model.modelId) })
                    }
                    ready -> TextAction(text = "删除", onClick = { confirmDelete = true }, enabled = !taskRunning)
                    else -> {
                        TextAction(text = "下载", onClick = { vm.aiDownloadModel(model.modelId) }, enabled = !taskRunning)
                        TextAction(text = "导入文件", onClick = { onImport(model.modelId) }, enabled = !taskRunning)
                    }
                }
            }
        }
        if (confirmDelete) {
            AppDialog(onDismissRequest = { confirmDelete = false }, title = "删除模型？") {
                Text(
                    "会删除「${model.displayName}」已下载的模型文件（" + AiModelDownloader.formatBytes(model.sizeBytes) +
                        "），下次使用需要重新下载或导入。",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Spacing.sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextAction(text = "取消", onClick = { confirmDelete = false })
                    TextAction(text = "删除", onClick = {
                        vm.aiDeleteModel(model.modelId)
                        confirmDelete = false
                    })
                }
            }
        }
    }
}

private fun queueKindLabel(kind: String): String = when (kind) {
    "generate" -> "生成字幕"
    "translate" -> "翻译"
    "translateFailed" -> "重试失败行"
    else -> kind
}

private fun queueStateLabel(state: String): String = when (state) {
    "queued" -> "排队中"
    "running" -> "运行中"
    "done" -> "已完成"
    "failed" -> "失败"
    "cancelled" -> "已取消"
    else -> state
}

private object CloudAiProfileSummary {
    fun keyHint(key: String): String = if (key.isBlank()) "未设置" else "****" + key.takeLast(4)
}

private fun kindLabel(kind: String): String = when (kind) {
    AiModelKinds.ASR -> "语音识别"
    AiModelKinds.MT -> "本地翻译"
    AiModelKinds.VAD -> "公共组件"
    else -> kind
}

private fun statusText(ready: Boolean, state: AiDownloadState?): String = when {
    state is AiDownloadState.Downloading -> {
        val pct = if (state.total > 0) (state.bytes * 100 / state.total) else 0
        "下载中 · $pct%（${AiModelDownloader.formatBytes(state.bytes)} / ${AiModelDownloader.formatBytes(state.total)}）"
    }
    state is AiDownloadState.Verifying -> "下载完成，正在校验 SHA-256…"
    state is AiDownloadState.Paused -> "已暂停（点击续传）"
    state is AiDownloadState.Failed -> "失败：" + state.reason
    ready -> "已就绪"
    else -> "未下载"
}
