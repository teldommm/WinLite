#include <jni.h>
#include <android/native_window_jni.h>
#include "core/display_runtime.h"
#include "core/key_state.h"
#include "core/pointer_input.h"
#include "core/window_node.h"
#include "core/offscreen_image.h"
#include <cctype>
#include "core/window_tree.h"
#include "core/atom_catalog.h"
#include "native_screen.h"
#include <map>

namespace {
std::mutex sessions_mutex;
std::map<jlong, std::shared_ptr<ludashi::x11::DisplayRuntime>> sessions;
jlong next_session = 1;
std::shared_ptr<ludashi::x11::DisplayRuntime> session(jlong handle) {
    std::lock_guard lock(sessions_mutex);
    auto i = sessions.find(handle); return i == sessions.end() ? nullptr : i->second;
}
void fail(JNIEnv* env, const char* message) {
    env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), message);
}
struct JavaString {
    JNIEnv* env; jstring value; const char* text;
    JavaString(JNIEnv* e, jstring s) : env(e), value(s), text(e->GetStringUTFChars(s, nullptr)) {}
    ~JavaString() { if (text) env->ReleaseStringUTFChars(value, text); }
};
bool attach(JavaVM* vm, JNIEnv** env) {
#ifdef __ANDROID__
    return vm->AttachCurrentThread(env, nullptr) == JNI_OK;
#else
    return vm->AttachCurrentThread(reinterpret_cast<void**>(env), nullptr) == JNI_OK;
#endif
}
struct WindowListener {
    JavaVM* vm{};
    jobject view{};
    jmethodID mapped{};
    ~WindowListener() {
        JNIEnv* env{};
        bool attached = vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK;
        if (attached && !attach(vm, &env)) return;
        env->DeleteGlobalRef(view);
        if (attached) vm->DetachCurrentThread();
    }
    void notify(ludashi::x11::WindowNode* window, const ludashi::x11::AtomCatalog& atoms) {
        auto property = [&](const char* name) {
            auto atom = atoms.Find(name);
            return atom >= 0 ? window->GetProperty(atom) : nullptr;
        };
        std::uint32_t pid{};
        if (auto* p = property("_NET_WM_PID"); p && p->GetData().size() >= sizeof(pid))
            memcpy(&pid, p->GetData().data(), sizeof(pid));
        auto* wow = property("_NET_WM_WOW64");
        bool isWow = wow && !wow->GetData().empty() && wow->GetData()[0] == 1;
        std::vector<jchar> name;
        if (auto* p = property("WM_CLASS"))
            for (std::uint8_t c : p->GetData()) { if (!c) break; name.push_back(c); }
        if (!pid && name.empty()) return;
        JNIEnv* env{};
        bool attached = vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK;
        if (attached && !attach(vm, &env)) return;
        auto text = env->NewString(name.data(), jsize(name.size()));
        if (text) {
            env->CallVoidMethod(view, mapped, jint(pid), text, jboolean(isWow));
            env->DeleteLocalRef(text);
        }
        if (env->ExceptionCheck()) env->ExceptionClear();
        if (attached) vm->DetachCurrentThread();
    }
};
}
#define JNI_NAME(name) Java_com_winlator_cmod_widget_NativeX11View_##name
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeWindowListener)(JNIEnv* env, jclass, jlong handle, jobject view) {
    auto server = session(handle); if (!server) return;
    auto listener = std::make_shared<WindowListener>();
    env->GetJavaVM(&listener->vm);
    listener->view = env->NewGlobalRef(view);
    auto cls = env->GetObjectClass(view);
    listener->mapped = env->GetMethodID(cls, "onNativeWindowMapped", "(ILjava/lang/String;Z)V");
    env->DeleteLocalRef(cls);
    if (!listener->view || !listener->mapped) return;
    auto lock = server->Lock();
    server->Windows().onWindowMapped = [listener, &atoms = server->Atoms()](ludashi::x11::WindowNode* window) { listener->notify(window, atoms); };
}
extern "C" JNIEXPORT jlong JNICALL JNI_NAME(nativeCreate)(JNIEnv* env, jclass, jint width, jint height, jboolean validation,
        jstring driverPath, jstring libraryName, jstring nativeLibDir, jint presentMode, jboolean swapRB) {
    try {
        if (width < 1 || height < 1 || width > 16384 || height > 16384)
            throw std::runtime_error("Invalid native X11 resolution");
        JavaString path(env, driverPath), library(env, libraryName), nativeLib(env, nativeLibDir);
        if (!path.text || !library.text || !nativeLib.text) return 0;
        ludashi::x11::NativeRendererConfig config;
        config.driverPath = path.text; config.libraryName = library.text; config.nativeLibDir = nativeLib.text;
        config.swapRB = swapRB == JNI_TRUE; config.presentMode = presentMode >= 0 && presentMode <= 3 ? presentMode : 2;
        auto server = std::make_shared<ludashi::x11::DisplayRuntime>(ludashi::x11::DisplayDimensions(width, height),
                validation == JNI_TRUE, std::move(config));
        std::lock_guard lock(sessions_mutex); jlong handle = next_session++;
        sessions.emplace(handle, std::move(server)); return handle;
    } catch (const std::exception& e) { fail(env, e.what()); return 0; }
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeStart)(JNIEnv* env, jclass, jlong handle, jstring path, jstring shm) {
    auto server = session(handle); if (!server) return;
    JavaString socketPath(env, path), shmPath(env, shm);
    if (!socketPath.text || !shmPath.text) return;
    try { auto lock = server->Lock(); server->Start(socketPath.text, shmPath.text); }
    catch (const std::exception& e) { fail(env, e.what()); }
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeDestroy)(JNIEnv*, jclass, jlong handle) {
    std::shared_ptr<ludashi::x11::DisplayRuntime> server;
    { std::lock_guard lock(sessions_mutex); auto i = sessions.find(handle);
      if (i != sessions.end()) { server = std::move(i->second); sessions.erase(i); } }
    // Release outside registry lock: shutdown joins native worker threads.
    server.reset();
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeSurface)(JNIEnv* env, jclass, jlong handle, jobject surface) {
    auto server = session(handle); if (!server) return;
    auto* window = surface ? ANativeWindow_fromSurface(env, surface) : nullptr;
    server->UpdateSurface(window);
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeInput)(JNIEnv* env, jclass, jlong handle, jint kind, jint a, jint b) {
    auto server = session(handle); if (!server) return;
    try {
        auto lock = server->Lock();
        if (kind == 0) server->PointerDevice().MoveTo(a, b);
        else if (kind == 3) server->PointerDevice().MoveBy(a, b);
        else if (kind == 4) server->PointerDevice().AnchorTo(a, b);
        else if (kind == 6) server->PointerDevice().PositionSilently(a, b);
        else if (kind == 5) server->PointerDevice().SetRawInputEnabled(a != 0);
        else if (kind == 1) server->PointerDevice().SetButton(a, b != 0);
        else if (kind == 2) server->Keys().SetKeyState(static_cast<uint32_t>(a), b != 0);
    } catch (const std::exception& e) { fail(env, e.what()); }
}
extern "C" JNIEXPORT jint JNICALL JNI_NAME(nativePointerState)(JNIEnv*, jclass, jlong handle, jint field) {
    auto server = session(handle);
    if (!server) return 0;
    auto lock = server->Lock();
    const auto& pointer = server->PointerDevice();
    if (field == 0) return pointer.X();
    if (field == 1) return pointer.Y();
    return pointer.ButtonState();
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeKey)(JNIEnv* env, jclass, jlong handle,
        jint code, jint keysym, jboolean down) {
    auto server = session(handle);
    if (!server) return;
    try {
        server->Keys().SetKeyState(code, down, keysym);
    } catch (const std::exception& e) { fail(env, e.what()); }
}
extern "C" JNIEXPORT jint JNICALL JNI_NAME(nativeFindWindow)(JNIEnv* env, jclass, jlong handle, jstring process) {
    auto server = session(handle);
    if (!server || !process) return 0;
    JavaString text(env, process);
    if (!text.text) return 0;
    auto lower = [](std::string value) {
        for (auto& ch : value) ch = static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
        return value;
    };
    auto name = lower(text.text);
    if (name.ends_with(".exe")) name.resize(name.size() - 4);
    if (name.empty()) return 0;
    auto lock = server->Lock();
    const auto atom = server->Atoms().Find("WM_CLASS");
    if (atom < 0) return 0;
    using ludashi::x11::WindowNode;
    std::vector<const WindowNode*> windows{server->Windows().GetRootWindow()};
    uint32_t first = 0;
    while (!windows.empty()) {
        auto* window = windows.back();
        windows.pop_back();
        windows.insert(windows.end(), window->GetChildren().begin(), window->GetChildren().end());
        if (first && window->id >= first) continue;
        const auto* property = window->GetProperty(atom);
        if (!property || property->GetData().empty()) continue;
        const auto data = property->GetData();
        if (lower(std::string(data.begin(), data.end())).find(name) != std::string::npos) first = window->id;
    }
    return jint(first);
}
extern "C" JNIEXPORT jbyteArray JNICALL JNI_NAME(nativeWindowIcon)(JNIEnv* env, jclass, jlong handle, jint id) {
    auto server = session(handle);
    if (!server) return nullptr;
    auto lock = server->Lock();
    using namespace ludashi::x11;
    auto* resource = server->GetResource(id);
    const auto hintsAtom = server->Atoms().Find("WM_HINTS");
    if (!resource || resource->GetType() != ObjectKind::WindowNode || hintsAtom < 0) return nullptr;
    auto* prop = resource->As<WindowNode>()->GetProperty(hintsAtom);
    if (!prop || prop->format != 32) return nullptr;
    const auto data = prop->GetData();
    auto pixmap = [&](size_t index) -> sp<NativeDrawable> {
        uint32_t value{};
        if (data.size() < (index + 1) * sizeof(value)) return {};
        memcpy(&value, data.data() + index * sizeof(value), sizeof(value));
        auto* object = server->GetResource(value);
        return object && object->GetType() == ObjectKind::OffscreenImage
            ? object->As<OffscreenImage>()->Image() : nullptr;
    };
    auto color = pixmap(3);
    if (!color || !color->Pixels()) return nullptr;
    const uint32_t width = color->GetWidth(), height = color->GetHeight();
    if (!width || !height || width > 1024 || height > 1024) return nullptr;
    auto mask = pixmap(7);
    if (mask && (mask->GetWidth() != width || mask->GetHeight() != height || !mask->Pixels()))
        mask.reset();

    std::vector<uint8_t> result(8 + size_t(width) * height * 4);
    memcpy(result.data(), &width, 4);
    memcpy(result.data() + 4, &height, 4);
    const auto colorPixels = color->Pixels();
    const auto maskPixels = mask ? mask->Pixels() : nullptr;
    for (uint32_t y = 0; y < height; ++y) {
        for (uint32_t x = 0; x < width; ++x) {
            const size_t read = size_t(y) * color->GetStride() + 4 * x;
            const size_t write = 8 + (size_t(y) * width + x) * 4;
            result[write] = (*colorPixels)[read + 2];
            result[write + 1] = (*colorPixels)[read + 1];
            result[write + 2] = (*colorPixels)[read];
            result[write + 3] = maskPixels
                ? ((*maskPixels)[size_t(y) * mask->GetStride() + 4 * x] ? 255 : 0) : 255;
        }
    }
    auto bytes = env->NewByteArray(jsize(result.size()));
    if (bytes) env->SetByteArrayRegion(bytes, 0, jsize(result.size()),
            reinterpret_cast<const jbyte*>(result.data()));
    return bytes;
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeOptions)(JNIEnv*, jclass, jlong handle, jboolean fullscreen,
                                                          jboolean cursor, jint fps, jfloat refresh) {
    auto server = session(handle); if (!server) return;
    server->GetScreen().SetOptions(fullscreen, cursor, fps, refresh);
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeMagnifierZoom)(JNIEnv*, jclass, jlong handle, jfloat zoom) {
    auto server = session(handle); if (!server) return;
    server->GetScreen().SetMagnifierZoom(zoom);
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeKeyboardOffset)(JNIEnv*, jclass, jlong handle, jboolean enabled) {
    auto server = session(handle); if (!server) return;
    server->GetScreen().SetKeyboardOffset(enabled == JNI_TRUE);
}
extern "C" JNIEXPORT jint JNICALL JNI_NAME(nativeDesktopSize)(JNIEnv*, jclass, jlong handle) {
    auto server = session(handle); if (!server) return 0;
    const auto [width, height] = server->GetScreen().EffectiveDesktopSize();
    return jint((std::uint32_t(width) << 16) | height);
}
extern "C" JNIEXPORT jstring JNICALL JNI_NAME(nativeError)(JNIEnv* env, jclass, jlong handle) {
    auto server = session(handle); if (!server) return env->NewStringUTF("");
    auto message = server->GetScreen().LastError();
    return env->NewStringUTF(message.c_str());
}
extern "C" JNIEXPORT jlong JNICALL JNI_NAME(nativeVisualOptions)(JNIEnv*, jclass, jlong handle,
        jint filter, jint postFX, jint stretch, jfloat sharpness, jboolean perfHint, jboolean wfg,
        jint multiplier, jint targetRate, jint flowScale, jfloat refresh) {
    auto server = session(handle); if (!server) return 0;
    ludashi::x11::NativeVisualOptions options;
    options.perfHint = perfHint == JNI_TRUE;
    options.filter = filter; options.postFX = postFX; options.stretch = stretch; options.sharpness = sharpness;
    options.frameGen = wfg == JNI_TRUE; options.multiplier = multiplier; options.targetRate = targetRate;
    options.flowScale = flowScale; options.refresh = refresh;
    return server->GetScreen().SetVisualOptions(std::move(options));
}
extern "C" JNIEXPORT jlongArray JNICALL JNI_NAME(nativeVisualState)(JNIEnv* env, jclass, jlong handle) {
    auto server = session(handle); if (!server) return nullptr;
    const auto state = server->GetScreen().VisualState();
    const jlong values[] = {jlong(state[0]), jlong(state[1]), jlong(state[2])};
    auto result = env->NewLongArray(3);
    if (result) env->SetLongArrayRegion(result, 0, 3, values);
    return result;
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeDiagnostics)(JNIEnv*, jclass, jlong handle, jboolean enabled, jboolean commandCacheEnabled) {
    auto server = session(handle); if (!server) return;
    auto& screen = server->GetScreen();
    screen.SetCommandCacheEnabled(commandCacheEnabled);
    screen.SetDiagnostics(enabled);
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeUnviewableWMClasses)(JNIEnv* env, jclass, jlong handle, jobjectArray values) {
    auto server = session(handle); if (!server) return;
    std::vector<std::string> classes;
    const jsize count = values ? env->GetArrayLength(values) : 0;
    for (jsize i = 0; i < count; ++i) {
        auto value = static_cast<jstring>(env->GetObjectArrayElement(values, i));
        if (env->ExceptionCheck()) return;
        if (!value) continue;
        {
            JavaString text(env, value);
            if (text.text) classes.emplace_back(text.text);
        }
        env->DeleteLocalRef(value);
        if (env->ExceptionCheck()) return;
    }
    auto lock = server->Lock();
    server->GetScreen().SetUnviewableWMClasses(std::move(classes));
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeRefreshRates)(JNIEnv* env, jclass, jlong handle, jintArray values, jint active) {
    auto server = session(handle); if (!server || !values) return;
    const jsize count = env->GetArrayLength(values);
    if (count < 1 || count > 1024) return;
    std::vector<jint> input(count);
    env->GetIntArrayRegion(values, 0, count, input.data());
    if (env->ExceptionCheck()) return;
    std::vector<std::uint16_t> rates;
    for (jint hz : input) if (hz > 0 && hz <= 1000) rates.push_back(hz);
    auto lock = server->Lock();
    server->GetScreen().SetRandrRates(std::move(rates), std::clamp(active, 0, 1000));
}

extern "C" JNIEXPORT jboolean JNICALL JNI_NAME(nativeHasContent)(JNIEnv*, jclass, jlong handle) {
    auto server = session(handle); if (!server) return false;
    return server->GetScreen().presentedCount.load() != 0;
}

namespace {
uint64_t windowHandle(ludashi::x11::WindowNode* w, std::uint32_t atom) {
    for (; w; w = w->GetParent()) {
        auto* property = w->GetProperty(atom);
        if (!property) continue;
        auto data = property->GetData(); uint64_t handle{};
        if (data.size() >= 4) memcpy(&handle, data.data(), std::min(data.size(), sizeof(handle)));
        if (handle) return handle;
    }
    return 0;
}
bool findHandle(ludashi::x11::WindowNode* w, std::uint32_t atom, uint64_t handle) {
    if (w->IsMapped() && windowHandle(w, atom) == handle) return true;
    for (auto* child : w->GetChildren()) if (findHandle(child, atom, handle)) return true;
    return false;
}
}
extern "C" JNIEXPORT jlong JNICALL JNI_NAME(nativeFocusHandle)(JNIEnv*, jclass, jlong handle) {
    auto server = session(handle); if (!server) return 0;
    auto lock = server->Lock();
    const auto atom = server->Atoms().Find("_NET_WM_HWND");
    return atom >= 0 ? windowHandle(server->Windows().FocusedWindow(), atom) : 0;
}
extern "C" JNIEXPORT jboolean JNICALL JNI_NAME(nativeHasWindow)(JNIEnv*, jclass, jlong sessionHandle, jlong hwnd) {
    auto server = session(sessionHandle); if (!server || !hwnd) return false;
    auto lock = server->Lock();
    const auto atom = server->Atoms().Find("_NET_WM_HWND");
    return atom >= 0 && findHandle(server->Windows().GetRootWindow(), atom, hwnd);
}

extern "C" JNIEXPORT jboolean JNICALL JNI_NAME(nativeStartupContent)(JNIEnv*, jclass, jlong handle) {
    auto server = session(handle); if (!server) return JNI_FALSE;
    return server->GetScreen().HasStartupContent() ? JNI_TRUE : JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL JNI_NAME(nativeHudEnabled)(JNIEnv*, jclass, jlong handle, jboolean enabled) {
    auto server = session(handle); if (!server) return;
    auto lock = server->Lock();
    server->GetScreen().SetHudEnabled(enabled);
}
extern "C" JNIEXPORT jobjectArray JNICALL JNI_NAME(nativeHudSnapshot)(JNIEnv* env, jclass, jlong handle) {
    auto server = session(handle); if (!server) return nullptr;
    std::array<std::string, 5> values;
    {
        auto lock = server->Lock();
        auto& screen = server->GetScreen();
        auto* r = server->GetResource(screen.HudWindow());
        auto* window = r && r->GetType() == ludashi::x11::ObjectKind::WindowNode ? r->As<ludashi::x11::WindowNode>() : nullptr;
        for (auto* w = window; w; w = w->GetParent()) if (!w->IsMapped()) { window = nullptr; break; }
        values[0] = std::to_string(window ? window->id : 0);
        const auto visual = screen.VisualState();
        const bool wfgActive = (visual[1] & 4) != 0;
        // Swapchain presents also include cursor and UI redraws of the same game frame.
        values[1] = std::to_string(screen.HudFrames() + (wfgActive ? visual[2] : 0));
        values[4] = wfgActive ? "1" : "0";
        const char* names[] = {"_MESA_DRV_ENGINE_NAME", "_MESA_DRV_GPU_NAME"};
        for (int i = 0; window && i < 2; ++i) {
            auto atom = server->Atoms().Find(names[i]);
            auto* property = atom >= 0 ? window->GetProperty(atom) : nullptr;
            if (!property) continue;
            for (std::uint8_t c : property->GetData()) {
                if (!c || values[i+2].size() == 256) break;
                values[i+2] += c >= 32 && c < 127 ? char(c) : '?';
            }
        }
    }
    auto stringClass = env->FindClass("java/lang/String");
    if (!stringClass) return nullptr;
    auto result = env->NewObjectArray(jsize(values.size()), stringClass, nullptr); env->DeleteLocalRef(stringClass);
    if (!result) return nullptr;
    for (jsize i = 0; i < jsize(values.size()); ++i) {
        auto value = env->NewStringUTF(values[i].c_str()); if (!value) return nullptr;
        env->SetObjectArrayElement(result, i, value); env->DeleteLocalRef(value);
        if (env->ExceptionCheck()) return nullptr;
    }
    return result;
}
