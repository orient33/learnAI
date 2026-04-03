#include <jni.h>
#include <android/log.h>
#include <atomic>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include "llama.h"

#define LOG_TAG "LearnAI-Native"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace {
struct Engine {
    std::mutex mu;
    std::string model_path;
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    llama_sampler * sampler = nullptr;
    std::atomic_bool cancel{false};

    ~Engine() {
        reset();
    }

    void reset() {
        cancel.store(true);
        std::lock_guard<std::mutex> lock(mu);
        model_path.clear();
        if (sampler) {
            llama_sampler_free(sampler);
            sampler = nullptr;
        }
        if (ctx) {
            llama_free(ctx);
            ctx = nullptr;
        }
        if (model) {
            llama_model_free(model);
            model = nullptr;
        }
    }
};

Engine g_engine;

static std::string jstring_to_std(JNIEnv * env, jstring js) {
    if (!js) return {};
    const char * cstr = env->GetStringUTFChars(js, nullptr);
    std::string out = cstr ? cstr : "";
    env->ReleaseStringUTFChars(js, cstr);
    return out;
}

static bool is_valid_utf8(const std::string & s) {
    // Minimal UTF-8 validator (accepts well-formed sequences; rejects overlong and surrogate ranges).
    const unsigned char * p = (const unsigned char *)s.data();
    size_t i = 0;
    const size_t n = s.size();
    while (i < n) {
        unsigned char c = p[i];
        if (c <= 0x7F) {
            i += 1;
            continue;
        }
        if ((c & 0xE0) == 0xC0) {
            if (i + 1 >= n) return false;
            unsigned char c1 = p[i + 1];
            if ((c1 & 0xC0) != 0x80) return false;
            uint32_t cp = ((c & 0x1F) << 6) | (c1 & 0x3F);
            if (cp < 0x80) return false; // overlong
            i += 2;
            continue;
        }
        if ((c & 0xF0) == 0xE0) {
            if (i + 2 >= n) return false;
            unsigned char c1 = p[i + 1];
            unsigned char c2 = p[i + 2];
            if ((c1 & 0xC0) != 0x80 || (c2 & 0xC0) != 0x80) return false;
            uint32_t cp = ((c & 0x0F) << 12) | ((c1 & 0x3F) << 6) | (c2 & 0x3F);
            if (cp < 0x800) return false; // overlong
            if (cp >= 0xD800 && cp <= 0xDFFF) return false; // surrogates
            i += 3;
            continue;
        }
        if ((c & 0xF8) == 0xF0) {
            if (i + 3 >= n) return false;
            unsigned char c1 = p[i + 1];
            unsigned char c2 = p[i + 2];
            unsigned char c3 = p[i + 3];
            if ((c1 & 0xC0) != 0x80 || (c2 & 0xC0) != 0x80 || (c3 & 0xC0) != 0x80) return false;
            uint32_t cp = ((c & 0x07) << 18) | ((c1 & 0x3F) << 12) | ((c2 & 0x3F) << 6) | (c3 & 0x3F);
            if (cp < 0x10000) return false; // overlong
            if (cp > 0x10FFFF) return false;
            i += 4;
            continue;
        }
        return false;
    }
    return true;
}

static size_t utf8_valid_prefix_len(const std::string & s) {
    // Returns length (bytes) of the longest valid UTF-8 prefix.
    const unsigned char * p = (const unsigned char *)s.data();
    size_t i = 0;
    const size_t n = s.size();
    while (i < n) {
        unsigned char c = p[i];
        if (c <= 0x7F) {
            i += 1;
            continue;
        }
        if ((c & 0xE0) == 0xC0) {
            if (i + 1 >= n) break;
            unsigned char c1 = p[i + 1];
            if ((c1 & 0xC0) != 0x80) break;
            uint32_t cp = ((c & 0x1F) << 6) | (c1 & 0x3F);
            if (cp < 0x80) break;
            i += 2;
            continue;
        }
        if ((c & 0xF0) == 0xE0) {
            if (i + 2 >= n) break;
            unsigned char c1 = p[i + 1];
            unsigned char c2 = p[i + 2];
            if ((c1 & 0xC0) != 0x80 || (c2 & 0xC0) != 0x80) break;
            uint32_t cp = ((c & 0x0F) << 12) | ((c1 & 0x3F) << 6) | (c2 & 0x3F);
            if (cp < 0x800) break;
            if (cp >= 0xD800 && cp <= 0xDFFF) break;
            i += 3;
            continue;
        }
        if ((c & 0xF8) == 0xF0) {
            if (i + 3 >= n) break;
            unsigned char c1 = p[i + 1];
            unsigned char c2 = p[i + 2];
            unsigned char c3 = p[i + 3];
            if ((c1 & 0xC0) != 0x80 || (c2 & 0xC0) != 0x80 || (c3 & 0xC0) != 0x80) break;
            uint32_t cp = ((c & 0x07) << 18) | ((c1 & 0x3F) << 12) | ((c2 & 0x3F) << 6) | (c3 & 0x3F);
            if (cp < 0x10000) break;
            if (cp > 0x10FFFF) break;
            i += 4;
            continue;
        }
        break;
    }
    return i;
}

static void emit_token(JNIEnv * env, jobject cb, jmethodID mid, const std::string & tok) {
    if (tok.empty()) return;
    if (!is_valid_utf8(tok)) {
        // Avoid crashing CheckJNI. Caller should buffer partial UTF-8.
        return;
    }
    jstring jtok = env->NewStringUTF(tok.c_str());
    env->CallVoidMethod(cb, mid, jtok);
    env->DeleteLocalRef(jtok);
}

static std::vector<llama_token> tokenize_prompt(const llama_vocab * vocab, const std::string & prompt) {
    // First call with null to get required size (negative return).
    int32_t n = llama_tokenize(vocab, prompt.c_str(), (int32_t)prompt.size(), nullptr, 0, true, true);
    if (n == INT32_MIN) {
        throw std::runtime_error("tokenize overflow");
    }
    int32_t n_tokens = n < 0 ? -n : n;
    std::vector<llama_token> tokens((size_t)n_tokens);

    int32_t n2 = llama_tokenize(vocab, prompt.c_str(), (int32_t)prompt.size(), tokens.data(), (int32_t)tokens.size(), true, true);
    if (n2 < 0) {
        throw std::runtime_error("tokenize failed");
    }
    tokens.resize((size_t)n2);
    return tokens;
}

static std::string token_to_piece(const llama_vocab * vocab, llama_token tok) {
    char buf[64 * 1024];
    int32_t n = llama_token_to_piece(vocab, tok, buf, (int32_t)sizeof(buf), 0, true);
    if (n < 0) return "";
    return std::string(buf, (size_t)n);
}

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_learnai_local_LlamaNative_version(JNIEnv *env, jobject /*thiz*/) {
    const char *ver = llama_print_system_info();
    return env->NewStringUTF(ver);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_learnai_local_LlamaNative_cancel(JNIEnv * env, jobject /*thiz*/) {
    (void)env;
    g_engine.cancel.store(true);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_learnai_local_LlamaNative_loadModel(JNIEnv * env, jobject /*thiz*/, jstring modelPath) {
    const std::string path = jstring_to_std(env, modelPath);
    if (path.empty()) {
        jclass ex = env->FindClass("java/lang/IllegalArgumentException");
        env->ThrowNew(ex, "modelPath is empty");
        return;
    }

    std::lock_guard<std::mutex> lock(g_engine.mu);

    if (g_engine.model && g_engine.ctx && g_engine.sampler && g_engine.model_path == path) {
        LOGI("loadModel skip: already loaded %s", path.c_str());
        g_engine.cancel.store(false);
        return;
    }

    llama_backend_init();

    // Free previous
    if (g_engine.sampler) {
        llama_sampler_free(g_engine.sampler);
        g_engine.sampler = nullptr;
    }
    if (g_engine.ctx) {
        llama_free(g_engine.ctx);
        g_engine.ctx = nullptr;
    }
    if (g_engine.model) {
        llama_model_free(g_engine.model);
        g_engine.model = nullptr;
    }
    g_engine.model_path.clear();

    const int64_t t0 = llama_time_us();

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;

    g_engine.model = llama_model_load_from_file(path.c_str(), mparams);
    if (!g_engine.model) {
        jclass ex = env->FindClass("java/lang/RuntimeException");
        env->ThrowNew(ex, "failed to load model");
        return;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = 2048;
    cparams.n_batch = 1024;

    g_engine.ctx = llama_init_from_model(g_engine.model, cparams);
    if (!g_engine.ctx) {
        llama_model_free(g_engine.model);
        g_engine.model = nullptr;
        jclass ex = env->FindClass("java/lang/RuntimeException");
        env->ThrowNew(ex, "failed to create context");
        return;
    }

    const int ncpu = (int)std::thread::hardware_concurrency();
    const int n_threads = ncpu > 0 ? std::min(8, ncpu) : 6;
    const int n_threads_batch = ncpu > 0 ? std::min(8, ncpu) : 6;
    llama_set_n_threads(g_engine.ctx, n_threads, n_threads_batch);

    auto sparams = llama_sampler_chain_default_params();
    g_engine.sampler = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(g_engine.sampler, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(g_engine.sampler, llama_sampler_init_top_p(0.9f, 1));
    llama_sampler_chain_add(g_engine.sampler, llama_sampler_init_temp(0.7f));
    llama_sampler_chain_add(g_engine.sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    g_engine.model_path = path;
    g_engine.cancel.store(false);

    const int64_t t1 = llama_time_us();
    LOGI("loadModel done: ms=%lld threads=%d/%d n_batch=%u", (long long)((t1 - t0) / 1000), n_threads, n_threads_batch, cparams.n_batch);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_learnai_local_LlamaNative_summarize(JNIEnv * env, jobject /*thiz*/, jstring inputText, jint maxChars, jobject onTokenCb) {
    if (onTokenCb == nullptr) return;

    const std::string input = jstring_to_std(env, inputText);

    // Grab references safely
    llama_model * model;
    llama_context * ctx;
    llama_sampler * sampler;

    {
        std::lock_guard<std::mutex> lock(g_engine.mu);
        model = g_engine.model;
        ctx = g_engine.ctx;
        sampler = g_engine.sampler;
    }

    if (!model || !ctx || !sampler) {
        jclass ex = env->FindClass("java/lang/IllegalStateException");
        env->ThrowNew(ex, "model not loaded");
        return;
    }

    jclass cbCls = env->GetObjectClass(onTokenCb);
    jmethodID mid = env->GetMethodID(cbCls, "onToken", "(Ljava/lang/String;)V");
    if (!mid) {
        jclass ex = env->FindClass("java/lang/IllegalArgumentException");
        env->ThrowNew(ex, "onTokenCb must have method onToken(String)");
        return;
    }

    const llama_vocab * vocab = llama_model_get_vocab(model);

    // Build a plain prompt (no chat template) for now.
    std::string prompt;
    prompt.reserve(input.size() + 256);
    prompt += "请将下面文本总结为不超过";
    prompt += std::to_string((int)maxChars);
    prompt += "字的中文摘要：\n\n";
    prompt += input;
    prompt += "\n\n摘要：";

    const int64_t t_tok0 = llama_time_us();
    std::vector<llama_token> tokens;
    try {
        tokens = tokenize_prompt(vocab, prompt);
    } catch (const std::exception & e) {
        jclass ex = env->FindClass("java/lang/RuntimeException");
        env->ThrowNew(ex, e.what());
        return;
    }
    const int64_t t_tok1 = llama_time_us();

    // Clear KV cache
    llama_memory_t mem = llama_get_memory(ctx);
    llama_memory_clear(mem, true);

    // Evaluate prompt (feed in chunks to respect n_batch and reduce huge single-call overhead)
    const int64_t t_eval0 = llama_time_us();

    const uint32_t n_batch = llama_n_batch(ctx);
    const int32_t total = (int32_t)tokens.size();

    int32_t rc = 0;
    int32_t pos = 0;
    while (pos < total) {
        const int32_t n = std::min<int32_t>((int32_t)n_batch, total - pos);
        llama_batch batch = llama_batch_init(n, 0, 1);
        batch.n_tokens = n;
        for (int32_t i = 0; i < n; i++) {
            batch.token[i] = tokens[(size_t)pos + (size_t)i];
            batch.pos[i] = pos + i;
            batch.seq_id[i][0] = 0;
            batch.n_seq_id[i] = 1;
            // Only request logits on the last token of the whole prompt.
            batch.logits[i] = ((pos + i) == (total - 1));
        }

        rc = llama_decode(ctx, batch);
        llama_batch_free(batch);
        if (rc != 0) break;
        pos += n;
    }

    const int64_t t_eval1 = llama_time_us();

    LOGI("summarize: prompt_bytes=%zu prompt_tokens=%zu n_batch=%u tokenize_ms=%lld prompt_eval_ms=%lld", prompt.size(), tokens.size(), n_batch, (long long)((t_tok1 - t_tok0) / 1000), (long long)((t_eval1 - t_eval0) / 1000));

    if (rc != 0) {
        jclass ex = env->FindClass("java/lang/RuntimeException");
        env->ThrowNew(ex, "llama_decode failed on prompt");
        return;
    }

    // Generate
    const int64_t t_gen0 = llama_time_us();

    std::string out;
    out.reserve((size_t)maxChars * 4);

    // Reset per-call UTF-8 buffer
    static thread_local std::string utf8_buf;
    utf8_buf.clear();

    const int max_new_tokens = 256;
    int n_past = total;
    int n_gen = 0;

    const int64_t flush_interval_us = 100 * 1000; // 100ms
    const size_t flush_bytes = 256;
    int64_t last_flush = llama_time_us();
    std::string emit_buf;
    emit_buf.reserve(1024);

    for (int i = 0; i < max_new_tokens; i++) {
        if (g_engine.cancel.load()) break;

        llama_token id = llama_sampler_sample(sampler, ctx, -1);
        llama_sampler_accept(sampler, id);

        if (llama_vocab_is_eog(vocab, id)) {
            break;
        }

        const std::string piece = token_to_piece(vocab, id);
        if (!piece.empty()) {
            out += piece;

            // Buffer tokens to avoid emitting invalid UTF-8 fragments (e.g. half of a Chinese character).
            static thread_local std::string utf8_buf;
            utf8_buf += piece;

            const size_t good = utf8_valid_prefix_len(utf8_buf);
            if (good > 0) {
                emit_buf.append(utf8_buf.data(), good);
                utf8_buf.erase(0, good);
            }

            const int64_t now = llama_time_us();
            if (!emit_buf.empty() && (emit_buf.size() >= flush_bytes || (now - last_flush) >= flush_interval_us)) {
                emit_token(env, onTokenCb, mid, emit_buf);
                emit_buf.clear();
                last_flush = now;
            }

            // crude char limit (UTF-8 bytes vs chars) - good enough for <=100 chars target.
            if ((int)out.size() >= maxChars * 4) {
                break;
            }
        }

        llama_batch b2 = llama_batch_init(1, 0, 1);
        b2.n_tokens = 1;
        b2.token[0] = id;
        b2.pos[0] = n_past;
        b2.seq_id[0][0] = 0;
        b2.n_seq_id[0] = 1;
        b2.logits[0] = 1;
        n_past++;

        int32_t rc2 = llama_decode(ctx, b2);
        llama_batch_free(b2);
        if (rc2 != 0) {
            break;
        }

        n_gen++;
    }

    // Flush remaining buffered text (ignore trailing partial UTF-8)
    if (!emit_buf.empty()) {
        emit_token(env, onTokenCb, mid, emit_buf);
        emit_buf.clear();
    }

    const int64_t t_gen1 = llama_time_us();
    const double gen_s = (double)(t_gen1 - t_gen0) / 1000000.0;
    const double tps = gen_s > 0.0 ? ((double)n_gen / gen_s) : 0.0;
    LOGI("summarize: gen_tokens=%d gen_ms=%lld tps=%.2f", n_gen, (long long)((t_gen1 - t_gen0) / 1000), tps);
}
