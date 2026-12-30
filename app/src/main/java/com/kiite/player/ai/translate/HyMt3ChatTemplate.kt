package com.kiite.player.ai.translate

/**
 * Hy-MT3-1.8B 官方聊天模板的确定性字符串渲染（纯 JVM，无 Android / JNI 依赖）。
 *
 * 上游模板位于 `tencent/Hy-MT3-1.8B` 仓库的 `chat_template.jinja`
 * （固定 commit `3e6f986e50bc409f31168973183bf653b236174d`，654 B），GGUF 仓库本身不含模板文件。
 * 模板全文：
 *
 * ```
 * {% if messages[0]['role'] == 'system' %}{% set loop_messages = messages[1:] %}{% set system_message = messages[0]['content'] %}<｜hy_begin▁of▁sentence｜>{{ system_message }}<｜hy_place▁holder▁no▁3｜>{% else %}{% set loop_messages = messages %}<｜hy_begin▁of▁sentence｜>{% endif %}{% for message in loop_messages %}{% if message['role'] == 'user' %}<｜hy_User｜>{{ message['content'] }}{% elif message['role'] == 'assistant' %}<｜hy_Assistant｜>{{ message['content'] }}<｜hy_place▁holder▁no▁2｜>{% endif %}{% endfor %}{% if add_generation_prompt %}<｜hy_Assistant｜>{% else %}<｜hy_place▁holder▁no▁8｜>{% endif %}
 * ```
 *
 * 不能改用 `llama_chat_apply_template`：它不解析 Jinja，只认内置模板列表，不认识 Hy-MT3 的模板。
 * 特殊 token 使用全角竖线 `｜`，tokenize 时需 `add_special=false, parse_special=true`，
 * 否则模板里的 `<｜hy_...｜>` 会被拆成普通文本。模板升级时靠 golden 单测拦截静默漂移。
 */
object HyMt3ChatTemplate {

    const val BOS = "<｜hy_begin▁of▁sentence｜>"
    const val EOS = "<｜hy_end▁of▁sentence｜>"
    const val USER = "<｜hy_User｜>"
    const val ASSISTANT = "<｜hy_Assistant｜>"
    const val END_OF_TURN = "<｜hy_place▁holder▁no▁2｜>"
    const val END_OF_SYSTEM = "<｜hy_place▁holder▁no▁3｜>"
    const val END_OF_TEXT = "<｜hy_place▁holder▁no▁8｜>"

    data class Message(val role: String, val content: String) {
        companion object {
            fun system(content: String) = Message("system", content)
            fun user(content: String) = Message("user", content)
            fun assistant(content: String) = Message("assistant", content)
        }
    }

    /**
     * 按上游模板逐字渲染。
     *
     * 与 Jinja 模板保持完全一致的行为：
     * - 仅当首条消息 `role == "system"` 时作为 system 段输出并带 [END_OF_SYSTEM]；
     * - 其余消息中只输出 `user` 与 `assistant`，其它角色被忽略（与模板一致）；
     * - `assistant` 消息以 [END_OF_TURN] 收尾；
     * - `addGenerationPrompt=true` 以 [ASSISTANT] 结尾，否则以 [END_OF_TEXT] 结尾；
     * - 不添加任何换行或空格。
     */
    fun render(messages: List<Message>, addGenerationPrompt: Boolean = true): String {
        require(messages.isNotEmpty()) { "messages 不能为空" }
        val sb = StringBuilder()
        val first = messages.first()
        val loopMessages: List<Message>
        if (first.role == "system") {
            sb.append(BOS).append(first.content).append(END_OF_SYSTEM)
            loopMessages = messages.subList(1, messages.size)
        } else {
            sb.append(BOS)
            loopMessages = messages
        }
        for (m in loopMessages) {
            when (m.role) {
                "user" -> sb.append(USER).append(m.content)
                "assistant" -> sb.append(ASSISTANT).append(m.content).append(END_OF_TURN)
            }
        }
        sb.append(if (addGenerationPrompt) ASSISTANT else END_OF_TEXT)
        return sb.toString()
    }

    /** 常见单轮调用：可选 system + 一条 user。 */
    fun renderSingleTurn(
        system: String?,
        user: String,
        addGenerationPrompt: Boolean = true,
    ): String {
        val messages = buildList {
            if (system != null) add(Message.system(system))
            add(Message.user(user))
        }
        return render(messages, addGenerationPrompt)
    }
}
