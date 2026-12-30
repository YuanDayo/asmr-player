// 薄 JNI 桥：只暴露 load / tokenize / generate / cancel / free 五个入口，
// 原生对象生命周期完全由 Kotlin 侧通过句柄管理（见计划书 §8.4）。

#include <jni.h>
#include <android/log.h>

#include <atomic>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

#define LOG_TAG "KiiteMtNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// Hy-MT3 模板特殊 token（全角竖线，见 HyMt3ChatTemplate.kt）。
constexpr llama_token kTokenEndOfTurn = 120020; // <｜hy_place▁holder▁no▁2｜>
constexpr llama_token kTokenEndOfText = 120026; // <｜hy_place▁holder▁no▁8｜>
constexpr int32_t kMaxBatch = 512;

struct MtHandle {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    const llama_vocab * vocab = nullptr;
    std::atomic<bool> cancel{false};
};

std::once_flag g_backend_once;

bool abort_callback(void * data) {
    auto * h = static_cast<MtHandle *>(data);
    return h != nullptr && h->cancel.load(std::memory_order_relaxed);
}

// JNI 的 jstring 是 UTF-16；自行编码为标准 UTF-8（含代理对 → 4 字节），
// 不依赖 modified UTF-8 的 GetStringUTFChars。
std::string jstring_to_utf8(JNIEnv * env, jstring js) {
    if (js == nullptr) return {};
    const jsize len = env->GetStringLength(js);
    const jchar * chars = env->GetStringChars(js, nullptr);
    if (chars == nullptr) return {};
    std::string out;
    out.reserve(static_cast<size_t>(len) * 3);
    for (jsize i = 0; i < len; ++i) {
        uint32_t cp = chars[i];
        if (cp >= 0xD800 && cp <= 0xDBFF && i + 1 < len) {
            const uint32_t lo = chars[i + 1];
            if (lo >= 0xDC00 && lo <= 0xDFFF) {
                cp = 0x10000 + ((cp - 0xD800) << 10) + (lo - 0xDC00);
                ++i;
            }
        }
        if (cp < 0x80) {
            out.push_back(static_cast<char>(cp));
        } else if (cp < 0x800) {
            out.push_back(static_cast<char>(0xC0 | (cp >> 6)));
            out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
        } else if (cp < 0x10000) {
            out.push_back(static_cast<char>(0xE0 | (cp >> 12)));
            out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
        } else {
            out.push_back(static_cast<char>(0xF0 | (cp >> 18)));
            out.push_back(static_cast<char>(0x80 | ((cp >> 12) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
            out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
        }
    }
    env->ReleaseStringChars(js, chars);
    return out;
}

std::u16string utf8_to_u16(const std::string & s) {
    std::u16string out;
    out.reserve(s.size());
    size_t i = 0;
    while (i < s.size()) {
        const uint8_t c = static_cast<uint8_t>(s[i]);
        uint32_t cp;
        size_t extra;
        if (c < 0x80) { cp = c; extra = 0; }
        else if ((c & 0xE0) == 0xC0) { cp = c & 0x1F; extra = 1; }
        else if ((c & 0xF0) == 0xE0) { cp = c & 0x0F; extra = 2; }
        else if ((c & 0xF8) == 0xF0) { cp = c & 0x07; extra = 3; }
        else { ++i; continue; } // 非法字节直接丢弃
        if (i + extra >= s.size()) break;
        bool ok = true;
        for (size_t k = 1; k <= extra; ++k) {
            const uint8_t cc = static_cast<uint8_t>(s[i + k]);
            if ((cc & 0xC0) != 0x80) { ok = false; break; }
            cp = (cp << 6) | (cc & 0x3F);
        }
        i += extra + 1;
        if (!ok) continue;
        if (cp >= 0x10000) {
            cp -= 0x10000;
            out.push_back(static_cast<char16_t>(0xD800 + (cp >> 10)));
            out.push_back(static_cast<char16_t>(0xDC00 + (cp & 0x3FF)));
        } else {
            out.push_back(static_cast<char16_t>(cp));
        }
    }
    return out;
}

jstring utf8_to_jstring(JNIEnv * env, const std::string & s) {
    const std::u16string u16 = utf8_to_u16(s);
    return env->NewString(reinterpret_cast<const jchar *>(u16.data()), static_cast<jsize>(u16.size()));
}

std::vector<llama_token> tokenize(const llama_vocab * vocab, const std::string & text,
                                  bool add_special, bool parse_special) {
    const int32_t needed = -llama_tokenize(vocab, text.c_str(), static_cast<int32_t>(text.size()),
                                           nullptr, 0, add_special, parse_special);
    if (needed <= 0) return {};
    std::vector<llama_token> tokens(static_cast<size_t>(needed));
    const int32_t got = llama_tokenize(vocab, text.c_str(), static_cast<int32_t>(text.size()),
                                       tokens.data(), needed, add_special, parse_special);
    if (got < 0) return {};
    tokens.resize(static_cast<size_t>(got));
    return tokens;
}

// 追加一批连续位置的 token，只为最后一个 token 要 logits。
bool decode_tokens(MtHandle * h, llama_batch_ext * batch, const llama_token * tokens,
                   int32_t n_tokens, llama_pos pos0) {
    llama_batch_ext_clear(batch);
    for (int32_t i = 0; i < n_tokens; ++i) {
        const int32_t idx = llama_batch_ext_add_token(batch, 0, tokens[i]);
        if (idx < 0) return false;
        const llama_pos pos = pos0 + i;
        llama_batch_ext_set_pos(batch, idx, &pos);
    }
    llama_batch_ext_set_output_logits(batch, n_tokens - 1, true);
    return llama_process(h->ctx, LLAMA_PROCESS_TYPE_DECODE, batch) == 0;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_kiite_player_ai_translate_LlamaMtNative_nativeLoad(
        JNIEnv * env, jobject /* thiz */, jstring jpath, jint n_ctx, jint n_threads) {
    const std::string path = jstring_to_utf8(env, jpath);
    std::call_once(g_backend_once, []() { llama_backend_init(); });

    auto * h = new MtHandle();
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    mp.load_mode = LLAMA_LOAD_MODE_MMAP;
    h->model = llama_model_load_from_file(path.c_str(), mp);
    if (h->model == nullptr) {
        LOGE("llama_model_load_from_file failed: %s", path.c_str());
        delete h;
        return 0;
    }

    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = static_cast<uint32_t>(n_ctx > 0 ? n_ctx : 4096);
    cp.n_batch = static_cast<uint32_t>(kMaxBatch);
    cp.n_ubatch = static_cast<uint32_t>(kMaxBatch);
    cp.n_threads = n_threads > 0 ? n_threads : 4;
    cp.n_threads_batch = cp.n_threads;
    cp.abort_callback = abort_callback;
    cp.abort_callback_data = h;
    h->ctx = llama_init_from_model(h->model, cp);
    if (h->ctx == nullptr) {
        LOGE("llama_init_from_model failed");
        llama_model_free(h->model);
        delete h;
        return 0;
    }
    h->vocab = llama_model_get_vocab(h->model);
    LOGI("loaded n_ctx=%u threads=%d", cp.n_ctx, cp.n_threads);
    return reinterpret_cast<jlong>(h);
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_kiite_player_ai_translate_LlamaMtNative_nativeTokenize(
        JNIEnv * env, jobject /* thiz */, jlong handle, jstring jtext,
        jboolean add_special, jboolean parse_special) {
    auto * h = reinterpret_cast<MtHandle *>(handle);
    std::vector<llama_token> tokens;
    if (h != nullptr && h->vocab != nullptr) {
        tokens = tokenize(h->vocab, jstring_to_utf8(env, jtext),
                          add_special != JNI_FALSE, parse_special != JNI_FALSE);
    }
    jintArray arr = env->NewIntArray(static_cast<jsize>(tokens.size()));
    if (arr != nullptr && !tokens.empty()) {
        env->SetIntArrayRegion(arr, 0, static_cast<jsize>(tokens.size()),
                               reinterpret_cast<const jint *>(tokens.data()));
    }
    return arr;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_kiite_player_ai_translate_LlamaMtNative_nativeGenerate(
        JNIEnv * env, jobject /* thiz */, jlong handle, jstring jprompt,
        jint max_new_tokens, jfloat temperature, jfloat top_p, jint top_k,
        jfloat repeat_penalty, jint seed, jintArray out_stats) {
    auto * h = reinterpret_cast<MtHandle *>(handle);
    if (h == nullptr || h->ctx == nullptr) return env->NewStringUTF("");
    h->cancel.store(false, std::memory_order_relaxed);

    const std::string prompt = jstring_to_utf8(env, jprompt);
    const auto tokens = tokenize(h->vocab, prompt, /* add_special */ false, /* parse_special */ true);
    if (tokens.empty()) {
        LOGE("empty prompt tokens");
        return env->NewStringUTF("");
    }

    llama_memory_clear(llama_get_memory(h->ctx), true);

    llama_batch_ext * batch = llama_batch_ext_init(h->ctx);
    if (batch == nullptr) return env->NewStringUTF("");

    int32_t n_prompt = static_cast<int32_t>(tokens.size());
    llama_pos pos = 0;
    bool ok = true;
    for (int32_t off = 0; off < n_prompt; off += kMaxBatch) {
        const int32_t n = (n_prompt - off) < kMaxBatch ? (n_prompt - off) : kMaxBatch;
        if (!decode_tokens(h, batch, tokens.data() + off, n, pos)) {
            ok = false;
            break;
        }
        pos += n;
        if (h->cancel.load(std::memory_order_relaxed)) {
            ok = false;
            break;
        }
    }

    std::string out;
    int32_t generated = 0;
    int32_t finish_reason = 0; // 0 = EOS/EOT, 1 = max_new_tokens, 2 = cancelled, 3 = error

    if (ok) {
        auto sparams = llama_sampler_chain_default_params();
        sparams.no_perf = true;
        llama_sampler * smpl = llama_sampler_chain_init(sparams);
        if (temperature <= 0.0f) {
            llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
        } else {
            llama_sampler_chain_add(smpl, llama_sampler_init_penalties(
                    llama_vocab_n_tokens(h->vocab), 64, repeat_penalty, 0.0f, 0.0f));
            if (top_k > 0) llama_sampler_chain_add(smpl, llama_sampler_init_top_k(top_k));
            if (top_p > 0.0f && top_p < 1.0f) {
                llama_sampler_chain_add(smpl, llama_sampler_init_top_p(top_p, 1));
            }
            llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
            llama_sampler_chain_add(smpl, llama_sampler_init_dist(static_cast<uint32_t>(seed)));
        }

        const int32_t limit = max_new_tokens > 0 ? max_new_tokens : 256;
        finish_reason = 1;
        for (int32_t i = 0; i < limit; ++i) {
            if (h->cancel.load(std::memory_order_relaxed)) {
                finish_reason = 2;
                break;
            }
            const llama_token id = llama_sampler_sample(smpl, h->ctx, -1);
            if (id == kTokenEndOfTurn || id == kTokenEndOfText || llama_vocab_is_eog(h->vocab, id)) {
                finish_reason = 0;
                break;
            }
            char buf[256];
            int n = llama_token_to_piece(h->vocab, id, buf, sizeof(buf), 0, true);
            if (n < 0) {
                std::vector<char> big(static_cast<size_t>(-n));
                n = llama_token_to_piece(h->vocab, id, big.data(), static_cast<int32_t>(big.size()), 0, true);
                if (n < 0) { finish_reason = 3; break; }
                out.append(big.data(), static_cast<size_t>(n));
            } else {
                out.append(buf, static_cast<size_t>(n));
            }
            ++generated;

            llama_batch_ext_clear(batch);
            const int32_t idx = llama_batch_ext_add_token(batch, 0, id);
            if (idx < 0) { finish_reason = 3; break; }
            const llama_pos p = pos++;
            llama_batch_ext_set_pos(batch, idx, &p);
            llama_batch_ext_set_output_logits(batch, idx, true);
            if (llama_process(h->ctx, LLAMA_PROCESS_TYPE_DECODE, batch) != 0) {
                finish_reason = 3;
                break;
            }
        }
        llama_sampler_free(smpl);
    } else {
        finish_reason = h->cancel.load(std::memory_order_relaxed) ? 2 : 3;
    }

    llama_batch_ext_free(batch);

    if (out_stats != nullptr && env->GetArrayLength(out_stats) >= 4) {
        const jint stats[4] = {n_prompt, generated, finish_reason, pos};
        env->SetIntArrayRegion(out_stats, 0, 4, stats);
    }
    return utf8_to_jstring(env, out);
}

extern "C" JNIEXPORT void JNICALL
Java_com_kiite_player_ai_translate_LlamaMtNative_nativeCancel(
        JNIEnv * /* env */, jobject /* thiz */, jlong handle) {
    auto * h = reinterpret_cast<MtHandle *>(handle);
    if (h != nullptr) h->cancel.store(true, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL
Java_com_kiite_player_ai_translate_LlamaMtNative_nativeFree(
        JNIEnv * /* env */, jobject /* thiz */, jlong handle) {
    auto * h = reinterpret_cast<MtHandle *>(handle);
    if (h == nullptr) return;
    if (h->ctx != nullptr) llama_free(h->ctx);
    if (h->model != nullptr) llama_model_free(h->model);
    delete h;
}
