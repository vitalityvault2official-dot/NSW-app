#include <jni.h>
#include <android/log.h>
#include <zlib.h>

#include <atomic>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <mutex>
#include <sstream>
#include <string>
#include <type_traits>
#include <utility>
#include <vector>

#ifdef HAS_LLAMA_CPP
#include "llama.h"
#endif

#ifdef HAS_SD_CPP
#include "stable-diffusion.h"
#endif

#define LOG_TAG "BengaliStoryNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

std::mutex g_engine_mutex;
std::atomic<bool> g_cancel_requested{false};

#ifdef HAS_LLAMA_CPP
llama_model* g_llama_model = nullptr;
llama_context* g_llama_ctx = nullptr;
bool g_llama_backend_initialized = false;
#endif

#ifdef HAS_SD_CPP
sd_ctx_t* g_sd_ctx = nullptr;

template <typename T, typename = void>
struct has_flash_attn_field : std::false_type {};
template <typename T>
struct has_flash_attn_field<T, std::void_t<decltype(std::declval<T&>().flash_attn = true)>> : std::true_type {};

template <typename ResT, typename = void>
struct has_items_field : std::false_type {};
template <typename ResT>
struct has_items_field<ResT, std::void_t<decltype(std::declval<ResT&>().items[0].data)>> : std::true_type {};

template <typename ResT, typename = void>
struct has_images_field : std::false_type {};
template <typename ResT>
struct has_images_field<ResT, std::void_t<decltype(std::declval<ResT&>().images[0].data)>> : std::true_type {};

template <typename ResT, typename = void>
struct has_direct_data_field : std::false_type {};
template <typename ResT>
struct has_direct_data_field<ResT, std::void_t<decltype(std::declval<ResT&>().data)>> : std::true_type {};

template <typename ResT, typename = void>
struct has_free_sd_res_1 : std::false_type {};
template <typename ResT>
struct has_free_sd_res_1<ResT, std::void_t<decltype(free_sd_image_generation_result(std::declval<ResT*>()))>> : std::true_type {};

template <typename ResT, typename = void>
struct has_free_sd_res_2 : std::false_type {};
template <typename ResT>
struct has_free_sd_res_2<ResT, std::void_t<decltype(sd_free_image_generation_result(std::declval<ResT*>()))>> : std::true_type {};

template <typename ResT>
void release_sd_result(ResT* res) {
    if (res == nullptr) return;
    if constexpr (has_free_sd_res_1<ResT>::value) {
        free_sd_image_generation_result(res);
    } else if constexpr (has_free_sd_res_2<ResT>::value) {
        sd_free_image_generation_result(res);
    } else if constexpr (has_items_field<ResT>::value) {
        if (res->items != nullptr) {
            for (size_t i = 0; i < static_cast<size_t>(res->count); ++i) {
                free(res->items[i].data);
            }
            free(res->items);
        }
        free(res);
    } else if constexpr (has_images_field<ResT>::value) {
        if (res->images != nullptr) {
            for (size_t i = 0; i < static_cast<size_t>(res->image_count); ++i) {
                free(res->images[i].data);
            }
            free(res->images);
        }
        free(res);
    } else if constexpr (has_direct_data_field<ResT>::value) {
        free(res->data);
        free(res);
    } else {
        free(res);
    }
}
#endif

std::string jstring_to_std_string(JNIEnv* env, jstring jstr) {
    if (jstr == nullptr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    if (chars == nullptr) return "";
    std::string result(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return result;
}

bool validate_gguf_header(const std::string& path, std::string& out_error) {
    std::ifstream file(path, std::ios::binary);
    if (!file.is_open()) {
        out_error = "Cannot open model file: " + path;
        return false;
    }
    char magic[4] = {0, 0, 0, 0};
    file.read(magic, 4);
    if (file.gcount() < 4) {
        out_error = "Model file is truncated or empty.";
        return false;
    }
    if (magic[0] == 'G' && magic[1] == 'G' && magic[2] == 'U' && magic[3] == 'F') {
        return true;
    }
    out_error = "Invalid GGUF header signature.";
    return false;
}

bool file_exists_non_empty(const std::string& path) {
    std::ifstream file(path, std::ios::binary | std::ios::ate);
    return file.is_open() && file.tellg() > 0;
}

void unload_llm_locked() {
#ifdef HAS_LLAMA_CPP
    if (g_llama_ctx != nullptr) {
        llama_free(g_llama_ctx);
        g_llama_ctx = nullptr;
        LOGI("Unloaded llama_context from RAM.");
    }
    if (g_llama_model != nullptr) {
        llama_model_free(g_llama_model);
        g_llama_model = nullptr;
        LOGI("Unloaded llama_model from RAM.");
    }
    if (g_llama_backend_initialized) {
        llama_backend_free();
        g_llama_backend_initialized = false;
        LOGI("Freed llama backend.");
    }
#endif
}

void unload_sd_locked() {
#ifdef HAS_SD_CPP
    if (g_sd_ctx != nullptr) {
        free_sd_ctx(g_sd_ctx);
        g_sd_ctx = nullptr;
        LOGI("Unloaded Stable Diffusion context from RAM.");
    }
#endif
}

void write_be32(std::vector<uint8_t>& out, uint32_t value) {
    out.push_back(static_cast<uint8_t>((value >> 24) & 0xFF));
    out.push_back(static_cast<uint8_t>((value >> 16) & 0xFF));
    out.push_back(static_cast<uint8_t>((value >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>(value & 0xFF));
}

void append_png_chunk(std::vector<uint8_t>& out, const char type[4], const uint8_t* data, size_t len) {
    write_be32(out, static_cast<uint32_t>(len));
    size_t type_offset = out.size();
    out.insert(out.end(), type, type + 4);
    if (len > 0 && data != nullptr) {
        out.insert(out.end(), data, data + len);
    }
    uLong crc = crc32(0L, Z_NULL, 0);
    crc = crc32(crc, out.data() + type_offset, static_cast<uInt>(4 + len));
    write_be32(out, static_cast<uint32_t>(crc));
}

bool write_png_file(const std::string& path, int width, int height, int channels, const uint8_t* pixels) {
    if (pixels == nullptr || width <= 0 || height <= 0 || (channels != 3 && channels != 4)) {
        return false;
    }

    const size_t stride = static_cast<size_t>(width) * static_cast<size_t>(channels);
    std::vector<uint8_t> raw_scanlines(static_cast<size_t>(height) * (stride + 1));
    for (int y = 0; y < height; ++y) {
        size_t dst_row = static_cast<size_t>(y) * (stride + 1);
        raw_scanlines[dst_row] = 0;
        std::memcpy(&raw_scanlines[dst_row + 1], pixels + static_cast<size_t>(y) * stride, stride);
    }

    uLongf compressed_bound = compressBound(static_cast<uLong>(raw_scanlines.size()));
    std::vector<uint8_t> compressed(compressed_bound);
    int z_res = compress2(
        compressed.data(),
        &compressed_bound,
        raw_scanlines.data(),
        static_cast<uLong>(raw_scanlines.size()),
        Z_BEST_SPEED
    );
    if (z_res != Z_OK) {
        LOGE("zlib compress2 failed: %d", z_res);
        return false;
    }
    compressed.resize(compressed_bound);

    std::vector<uint8_t> png;
    static const uint8_t kPngSig[8] = {137, 80, 78, 71, 13, 10, 26, 10};
    png.insert(png.end(), kPngSig, kPngSig + 8);

    std::vector<uint8_t> ihdr;
    write_be32(ihdr, static_cast<uint32_t>(width));
    write_be32(ihdr, static_cast<uint32_t>(height));
    ihdr.push_back(8);
    ihdr.push_back(channels == 4 ? 6 : 2);
    ihdr.push_back(0);
    ihdr.push_back(0);
    ihdr.push_back(0);
    append_png_chunk(png, "IHDR", ihdr.data(), ihdr.size());

    append_png_chunk(png, "IDAT", compressed.data(), compressed.size());
    append_png_chunk(png, "IEND", nullptr, 0);

    std::ofstream out(path, std::ios::binary);
    if (!out.is_open()) {
        LOGE("Failed to open PNG output path: %s", path.c_str());
        return false;
    }
    out.write(reinterpret_cast<const char*>(png.data()), static_cast<std::streamsize>(png.size()));
    return out.good();
}

#ifdef HAS_SD_CPP
template <typename Ctx, typename Params>
bool synthesize_and_save_sd(
    sd_image_t* (*fn)(Ctx*, const Params*),
    Ctx* ctx,
    const Params* params,
    const std::string& output_path,
    bool& saved_ok
) {
    sd_image_t* images = fn(ctx, params);
    if (images == nullptr || images[0].data == nullptr) {
        return false;
    }
    saved_ok = write_png_file(
        output_path,
        static_cast<int>(images[0].width),
        static_cast<int>(images[0].height),
        static_cast<int>(images[0].channel),
        images[0].data
    );
    free(images[0].data);
    free(images);
    return true;
}

template <typename Ctx, typename Params, typename ResT>
bool synthesize_and_save_sd(
    bool (*fn)(Ctx*, const Params*, ResT**),
    Ctx* ctx,
    const Params* params,
    const std::string& output_path,
    bool& saved_ok
) {
    ResT* result = nullptr;
    if (!fn(ctx, params, &result) || result == nullptr) {
        release_sd_result(result);
        return false;
    }

    if constexpr (has_items_field<ResT>::value) {
        if (result->count == 0 || result->items == nullptr || result->items[0].data == nullptr) {
            release_sd_result(result);
            return false;
        }
        saved_ok = write_png_file(
            output_path,
            static_cast<int>(result->items[0].width),
            static_cast<int>(result->items[0].height),
            static_cast<int>(result->items[0].channel),
            result->items[0].data
        );
    } else if constexpr (has_images_field<ResT>::value) {
        if (result->image_count == 0 || result->images == nullptr || result->images[0].data == nullptr) {
            release_sd_result(result);
            return false;
        }
        saved_ok = write_png_file(
            output_path,
            static_cast<int>(result->images[0].width),
            static_cast<int>(result->images[0].height),
            static_cast<int>(result->images[0].channel),
            result->images[0].data
        );
    } else if constexpr (has_direct_data_field<ResT>::value) {
        if (result->data == nullptr) {
            release_sd_result(result);
            return false;
        }
        saved_ok = write_png_file(
            output_path,
            static_cast<int>(result->width),
            static_cast<int>(result->height),
            static_cast<int>(result->channel),
            result->data
        );
    }

    release_sd_result(result);
    return true;
}
#endif

std::string build_bengali_story_prompt(
    const std::string& user_prompt,
    const std::string& previous_summary,
    int part_number
) {
    std::ostringstream ss;
    ss << "<|im_start|>system\n"
       << "You are a master Bengali novelist and audio-drama director. "
       << "Write an immersive Bengali story episode (Part " << part_number << ") using strictly these structural tags:\n"
       << "[IMAGE_PROMPT] <concise English 2D anime scene description for Stable Diffusion>\n"
       << "[NARRATOR] <rich descriptive Bengali narration>\n"
       << "[MALE_1] <Bengali dialogue for primary male character>\n"
       << "[FEMALE_1] <Bengali dialogue for primary female character>\n"
       << "[MALE_2] <Bengali dialogue for secondary male character if needed>\n"
       << "[FEMALE_2] <Bengali dialogue for secondary female character if needed>\n"
       << "Include 2 to 3 [IMAGE_PROMPT] scene shifts spaced across the episode. "
       << "End the episode with a single line:\n"
       << "[SUMMARY] <concise 2-sentence Bengali summary for next-episode continuity>\n"
       << "<|im_end|>\n"
       << "<|im_start|>user\n";

    if (part_number > 1 && !previous_summary.empty()) {
        ss << "Previous Episode Summary: " << previous_summary << "\n\n";
    }
    ss << "Story Premise (Part " << part_number << "): " << user_prompt << "\n"
       << "<|im_end|>\n"
       << "<|im_start|>assistant\n";
    return ss.str();
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_story_studio_engine_NativeStoryBridge_nativeGetEngineCapabilities(
    JNIEnv* env,
    jobject /* thiz */
) {
    bool has_llama = false;
    bool has_sd = false;
#ifdef HAS_LLAMA_CPP
    has_llama = true;
#endif
#ifdef HAS_SD_CPP
    has_sd = true;
#endif
    std::ostringstream json;
    json << "{\"hasLlamaCpp\":" << (has_llama ? "true" : "false")
         << ",\"hasStableDiffusionCpp\":" << (has_sd ? "true" : "false")
         << ",\"arch\":\"arm64-v8a\"}";
    return env->NewStringUTF(json.str().c_str());
}

JNIEXPORT jstring JNICALL
Java_com_story_studio_engine_NativeStoryBridge_nativeLoadLlm(
    JNIEnv* env,
    jobject /* thiz */,
    jstring j_model_path,
    jint context_size,
    jint threads
) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    g_cancel_requested.store(false);

    unload_sd_locked();
    unload_llm_locked();

    const std::string model_path = jstring_to_std_string(env, j_model_path);
    std::string validation_error;
    if (!validate_gguf_header(model_path, validation_error)) {
        return env->NewStringUTF(("ERROR:" + validation_error).c_str());
    }

#ifdef HAS_LLAMA_CPP
    llama_backend_init();
    g_llama_backend_initialized = true;

    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;
    model_params.use_mmap = true;
    model_params.use_mlock = false;

    g_llama_model = llama_model_load_from_file(model_path.c_str(), model_params);
    if (g_llama_model == nullptr) {
        unload_llm_locked();
        return env->NewStringUTF("ERROR:Failed to load GGUF model via llama_model_load_from_file.");
    }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = static_cast<uint32_t>(context_size > 0 ? context_size : 2048);
    ctx_params.n_batch = 512;
    ctx_params.n_threads = threads > 0 ? threads : 4;
    ctx_params.n_threads_batch = threads > 0 ? threads : 4;

    g_llama_ctx = llama_init_from_model(g_llama_model, ctx_params);
    if (g_llama_ctx == nullptr) {
        unload_llm_locked();
        return env->NewStringUTF("ERROR:Failed to allocate llama_context (insufficient RAM).");
    }

    LOGI("Loaded GGUF LLM model successfully: %s", model_path.c_str());
    return env->NewStringUTF("OK");
#else
    (void)context_size;
    (void)threads;
    return env->NewStringUTF(
        "ERROR:GGUF verified, but llama.cpp source tree was not found at app/src/main/cpp/llama.cpp during NDK build."
    );
#endif
}

JNIEXPORT jstring JNICALL
Java_com_story_studio_engine_NativeStoryBridge_nativeGenerateStory(
    JNIEnv* env,
    jobject /* thiz */,
    jstring j_prompt,
    jstring j_previous_summary,
    jint part_number,
    jint max_tokens,
    jobject progress_callback
) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    g_cancel_requested.store(false);

    const std::string user_prompt = jstring_to_std_string(env, j_prompt);
    const std::string prev_summary = jstring_to_std_string(env, j_previous_summary);
    const std::string full_prompt = build_bengali_story_prompt(user_prompt, prev_summary, part_number);

#ifdef HAS_LLAMA_CPP
    if (g_llama_model == nullptr || g_llama_ctx == nullptr) {
        return env->NewStringUTF("ERROR:LLM model is not loaded.");
    }

    const llama_vocab* vocab = llama_model_get_vocab(g_llama_model);
    const int n_prompt_tokens_est = -llama_tokenize(
        vocab, full_prompt.c_str(), static_cast<int>(full_prompt.size()), nullptr, 0, true, true
    );
    if (n_prompt_tokens_est <= 0) {
        return env->NewStringUTF("ERROR:Failed to tokenize Bengali story prompt.");
    }

    std::vector<llama_token> prompt_tokens(static_cast<size_t>(n_prompt_tokens_est));
    if (llama_tokenize(
            vocab,
            full_prompt.c_str(),
            static_cast<int>(full_prompt.size()),
            prompt_tokens.data(),
            static_cast<int>(prompt_tokens.size()),
            true,
            true
        ) < 0) {
        return env->NewStringUTF("ERROR:Tokenization mismatch.");
    }

    llama_batch batch = llama_batch_get_one(prompt_tokens.data(), static_cast<int32_t>(prompt_tokens.size()));
    if (llama_decode(g_llama_ctx, batch) != 0) {
        return env->NewStringUTF("ERROR:llama_decode failed during prompt prefill.");
    }

    auto sparams = llama_sampler_chain_default_params();
    llama_sampler* sampler = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(sampler, llama_sampler_init_penalties(64, 1.12f, 0.0f, 0.0f));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.92f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.75f));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    jmethodID on_token_method = nullptr;
    if (progress_callback != nullptr) {
        jclass cb_cls = env->GetObjectClass(progress_callback);
        on_token_method = env->GetMethodID(cb_cls, "onToken", "(Ljava/lang/String;)V");
        env->DeleteLocalRef(cb_cls);
    }

    std::string generated_output;
    std::string utf8_pending;
    const int token_limit = max_tokens > 0 ? max_tokens : 768;

    for (int i = 0; i < token_limit; ++i) {
        if (g_cancel_requested.load()) {
            LOGW("LLM generation cancelled by user.");
            break;
        }

        llama_token new_token_id = llama_sampler_sample(sampler, g_llama_ctx, -1);
        if (llama_vocab_is_eog(vocab, new_token_id)) {
            break;
        }

        char buf[256];
        int n = llama_token_to_piece(vocab, new_token_id, buf, sizeof(buf), 0, true);
        if (n > 0) {
            generated_output.append(buf, static_cast<size_t>(n));
            utf8_pending.append(buf, static_cast<size_t>(n));

            if (on_token_method != nullptr && !utf8_pending.empty()) {
                uint8_t last = static_cast<uint8_t>(utf8_pending.back());
                if ((last & 0x80) == 0 || (utf8_pending.size() >= 12)) {
                    jstring chunk = env->NewStringUTF(utf8_pending.c_str());
                    if (chunk != nullptr) {
                        env->CallVoidMethod(progress_callback, on_token_method, chunk);
                        env->DeleteLocalRef(chunk);
                    }
                    utf8_pending.clear();
                }
            }
        }

        llama_batch next_batch = llama_batch_get_one(&new_token_id, 1);
        if (llama_decode(g_llama_ctx, next_batch) != 0) {
            LOGE("llama_decode failed during token step %d", i);
            break;
        }
    }

    if (on_token_method != nullptr && !utf8_pending.empty()) {
        jstring chunk = env->NewStringUTF(utf8_pending.c_str());
        if (chunk != nullptr) {
            env->CallVoidMethod(progress_callback, on_token_method, chunk);
            env->DeleteLocalRef(chunk);
        }
    }

    llama_sampler_free(sampler);
    return env->NewStringUTF(generated_output.c_str());
#else
    (void)max_tokens;
    (void)progress_callback;
    (void)full_prompt;
    return env->NewStringUTF(
        "ERROR:llama.cpp native submodule is not present in app/src/main/cpp/llama.cpp."
    );
#endif
}

JNIEXPORT void JNICALL
Java_com_story_studio_engine_NativeStoryBridge_nativeUnloadLlm(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    unload_llm_locked();
}

JNIEXPORT jstring JNICALL
Java_com_story_studio_engine_NativeStoryBridge_nativeLoadSdModel(
    JNIEnv* env,
    jobject /* thiz */,
    jstring j_model_path,
    jint threads
) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    g_cancel_requested.store(false);

    unload_llm_locked();
    unload_sd_locked();

    const std::string model_path = jstring_to_std_string(env, j_model_path);
    if (!file_exists_non_empty(model_path)) {
        return env->NewStringUTF(("ERROR:2D image model file not found: " + model_path).c_str());
    }

#ifdef HAS_SD_CPP
    sd_ctx_params_t params;
    sd_ctx_params_init(&params);
    params.model_path = model_path.c_str();
    params.n_threads = threads > 0 ? threads : 4;
    if constexpr (has_flash_attn_field<sd_ctx_params_t>::value) {
        params.flash_attn = true;
    }

    g_sd_ctx = new_sd_ctx(&params);
    if (g_sd_ctx == nullptr) {
        return env->NewStringUTF("ERROR:Failed to initialize Stable Diffusion context (check model format or RAM).");
    }

    LOGI("Loaded Stable Diffusion 2D model successfully: %s", model_path.c_str());
    return env->NewStringUTF("OK");
#else
    (void)threads;
    return env->NewStringUTF(
        "ERROR:stable-diffusion.cpp submodule was not found at app/src/main/cpp/stable-diffusion.cpp during NDK build."
    );
#endif
}

JNIEXPORT jstring JNICALL
Java_com_story_studio_engine_NativeStoryBridge_nativeGenerateSceneImage(
    JNIEnv* env,
    jobject /* thiz */,
    jstring j_image_prompt,
    jstring j_output_png_path,
    jint width,
    jint height,
    jint steps,
    jlong seed
) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);

    const std::string raw_prompt = jstring_to_std_string(env, j_image_prompt);
    const std::string output_path = jstring_to_std_string(env, j_output_png_path);

#ifdef HAS_SD_CPP
    if (g_sd_ctx == nullptr) {
        return env->NewStringUTF("ERROR:Stable Diffusion context is not loaded.");
    }
    if (g_cancel_requested.load()) {
        return env->NewStringUTF("ERROR:Generation cancelled.");
    }

    const std::string styled_prompt =
        "2D anime illustration, crisp lineart, warm atmospheric lighting, studio quality background art, " + raw_prompt;
    const std::string negative_prompt =
        "3d render, photorealistic, blurry, lowres, watermark, text, deformed, bad anatomy";

    sd_img_gen_params_t gen_params;
    sd_img_gen_params_init(&gen_params);
    gen_params.prompt = styled_prompt.c_str();
    gen_params.negative_prompt = negative_prompt.c_str();
    gen_params.width = width > 0 ? width : 512;
    gen_params.height = height > 0 ? height : 512;
    gen_params.sample_params.sample_steps = steps > 0 ? steps : 12;
    gen_params.sample_params.guidance.txt_cfg = 6.5f;
    gen_params.seed = static_cast<int64_t>(seed);

    bool saved = false;
    bool ok = synthesize_and_save_sd(&generate_image, g_sd_ctx, &gen_params, output_path, saved);
    if (!ok) {
        return env->NewStringUTF("ERROR:Stable Diffusion failed to synthesize scene image.");
    }
    if (!saved) {
        return env->NewStringUTF(("ERROR:Failed to write PNG file to " + output_path).c_str());
    }
    LOGI("Saved 512x512 2D scene PNG: %s", output_path.c_str());
    return env->NewStringUTF("OK");
#else
    (void)raw_prompt;
    (void)output_path;
    (void)width;
    (void)height;
    (void)steps;
    (void)seed;
    return env->NewStringUTF(
        "ERROR:stable-diffusion.cpp native submodule is not present in app/src/main/cpp/stable-diffusion.cpp."
    );
#endif
}

JNIEXPORT void JNICALL
Java_com_story_studio_engine_NativeStoryBridge_nativeUnloadSdModel(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    std::lock_guard<std::mutex> lock(g_engine_mutex);
    unload_sd_locked();
}

JNIEXPORT void JNICALL
Java_com_story_studio_engine_NativeStoryBridge_nativeCancelGeneration(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    g_cancel_requested.store(true);
}

} // extern "C"
