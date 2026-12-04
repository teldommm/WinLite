#include "native_screen.h"
#include "VulkanRendererContext.h"
#include "native_magnifier.h"
#include <type_traits>
#include <cmath>
#ifdef __ANDROID__
#include "VulkanDriver.h"
#endif



namespace ludashi::x11 {
class LudashiRenderer final : public NativeRenderer {
public:
    LudashiRenderer(u16 w, u16 h, bool validate, const NativeRendererConfig& config)
        : width(w), height(h), validation(validate), rendererConfig(config), desktopSize(w, h) {}
    ~LudashiRenderer() override { if (context) context->detachSurface(); context.reset(); }
    void Surface(ANativeWindow* window) override {
        if (!window) { if (context) context->detachSurface(); return; }
        if (!context) {
            void* driver = nullptr;
#ifdef __ANDROID__
            if (!rendererConfig.driverPath.empty()) {
                driver = openAdrenotoolsDriver(rendererConfig.driverPath.c_str(),
                        rendererConfig.libraryName.c_str(), rendererConfig.nativeLibDir.c_str());
                if (!driver) {
                    unsetenv("ADRENOTOOLS_DRIVER_PATH");
                    unsetenv("ADRENOTOOLS_DRIVER_NAME");
                    unsetenv("ADRENOTOOLS_HOOKS_PATH");
                    __android_log_print(ANDROID_LOG_WARN, "Winlator_Renderer",
                            "Custom X++ Vulkan driver could not be opened; using system Vulkan");
                }
            }
#endif
            try {
                context = std::make_unique<VulkanRendererContext>(window, width, height, driver, validation);
                context->setVerboseLog(false);
            } catch (...) {
                ANativeWindow_release(window);
#ifdef __ANDROID__
                if (driver && !context) dlclose(driver);
#endif
                throw;
            }
            context->setPresentMode(static_cast<VkPresentModeKHR>(rendererConfig.presentMode));
            context->setSwapRB(rendererConfig.swapRB);
        } else {
            if (!context->surfaceDetached.load()) context->detachSurface();
            bool attached = context->reattachSurface(window);
            if (!attached) throw std::runtime_error("Cannot attach native Vulkan surface");
        }
        context->onSurfaceResized(ANativeWindow_getWidth(context->window), ANativeWindow_getHeight(context->window));
        UpdateTransform();
    }
    void Options(bool fs, bool visible, int limit, float rate, float newZoom) override {
        fullscreen = fs; cursor = visible; refresh = rate;
        if (zoom != newZoom) magnifierPan.Reset();
        zoom = newZoom;
        if (context) {
            context->setPerfFrameRates(limit, rate);
            context->setCursorVisible(visible);
            // Keep all zoom inside the existing Vulkan scene; no surface resize
            // or virtual RandR mode switch is needed.
            UpdateTransform();
        }
    }
    void VisualOptions(const NativeVisualOptions& options) override {
        const bool nextInteger = options.stretch == 2;
        const bool changed = integerScaling != nextInteger;
        integerScaling = nextInteger;
        if (!context) return;
        context->setFilterMode(integerScaling ? 1 : options.filter);
        context->setPostFXMode(integerScaling ? 0 : options.postFX);
        context->setStretchMode(options.stretch == 1 ? 1 : 0);
        if (changed) UpdateTransform();
        context->setSharpness(options.sharpness);
        context->setPerfHintEnabled(options.perfHint);
        const int target = options.targetRate == -1 ? int(std::round(options.refresh)) : options.targetRate;
        context->configureFrameGeneration(options.frameGen && context->isFrameGenerationSupported(),
            options.multiplier, target, options.flowScale, options.refresh);
    }
    NativeVisualState VisualState() const override {
        if (!context || context->surfaceDetached.load()) return {};
        return {true, context->isFrameGenerationSupported(), context->isFrameGenerationEnabled(),
            context->getGeneratedFrameCount()};
    }
    size_t PollCompleted(size_t maxReady) override {
        std::lock_guard lock(pendingMutex);
        return PollLocked(maxReady);
    }
    size_t WaitCompleted(size_t maxReady) override {
        Submission submission;
        {
            std::lock_guard lock(pendingMutex);
            if (!maxReady || pending.empty()) return 0;
            submission = pending.front();
        }
        // ReadyToDraw keeps this slot from being reset until retirement removes
        // it. NativeScreen serializes this wait with Drain/surface destruction.
        // Never hold pendingMutex while waiting: Draw may publish another slot.
        const auto result = submission.wait(submission.device, 1, &submission.fence,
                                            VK_TRUE, 10000000); // bounded shutdown/error latency
        if (result == VK_TIMEOUT) return 0;
        if (result != VK_SUCCESS) throw std::runtime_error("Native Vulkan fence wait failed");
        return PollCompleted(maxReady);
    }
    size_t PollLocked(size_t maxReady) {
        size_t ready = 0;
        while (ready < maxReady && !pending.empty()) {
            const auto& submission = pending.front();
            const VkResult status = submission.getStatus
                ? submission.getStatus(submission.device, submission.fence)
                : submission.wait(submission.device, 1, &submission.fence, VK_TRUE, 0);
            if (status == VK_NOT_READY || status == VK_TIMEOUT) break;
            if (status != VK_SUCCESS) throw std::runtime_error("Native Vulkan fence status failed");
            RetireFront();
            ++ready;
        }
        return ready;
    }
    size_t Drain() override {
        std::lock_guard lock(pendingMutex);
        size_t ready = PollLocked(SIZE_MAX);
        while (!pending.empty()) {
            const auto& submission = pending.front();
            if (submission.wait(submission.device, 1, &submission.fence, VK_TRUE, UINT64_MAX) != VK_SUCCESS)
                throw std::runtime_error("Native Vulkan surface drain failed");
            RetireFront();
            ++ready;
        }
        return ready;
    }
    bool ReadyToDraw() const override {
        if (!context || context->surfaceDetached.load()) return true;
        return (pendingSlots.load(std::memory_order_acquire) & SlotMask(context->currentFrame)) == 0;
    }
    NativeAHBMetrics TakeAHBMetrics() override {
        NativeAHBMetrics snapshot = ahbMetrics;
        snapshot.cacheEntries = context ? context->ahbImportCache.size() : 0;
        ahbMetrics = {};
        return snapshot;
    }
    bool Draw(NativeFrame& frame, const NativeFrameLatch& latch) override {
        if (!context || context->surfaceDetached.load()) return false;
        context->setNativeDiagnostics(frame.diagnostics);
        context->nativeCommandCacheEnabled = frame.commandCacheEnabled;
        // Never enter renderFrame's slot wait while the prior submission is still
        // running. Let the producer continue and retain the last valid scene.
        if (!ReadyToDraw()) return false;
        if (context->isFrameGenerationEnabled())
            context->setFrameGenerationSourceCount(frame.frameGenSourceFrames);
        const uint32_t slot = context->currentFrame;
        struct Binding {
            LudashiRenderer* renderer;
            NativeFrame* frame;
            const NativeFrameLatch* latch;
        } binding{this, &frame, &latch};
        context->nativeFrameReadyData = &binding;
        context->nativeFrameReady = [](void* value) {
            auto& b = *static_cast<Binding*>(value);
            if (*b.latch) (*b.latch)(*b.frame);
            b.renderer->UpdateScene(*b.frame);
            if (b.renderer->context->isFrameGenerationEnabled())
                b.renderer->context->setFrameGenerationSourceCount(b.frame->frameGenSourceFrames);
        };
        struct ClearBinding {
            VulkanRendererContext* context;
            ~ClearBinding() { context->nativeFrameReady = nullptr; context->nativeFrameReadyData = nullptr; }
        } clearBinding{context.get()};
        const u64 serial = context->slotSerial[slot];
        context->renderFrame();
        if (context->slotSerial[slot] == serial) return false;
        // Retain precisely the scene sampled after acquire, through its GPU fence.
        {
            std::lock_guard lock(pendingMutex);
            pending.push_back({slot, context->device, context->inFlightFences[slot],
                               context->vk_.GetFenceStatus, context->vk_.WaitForFences});
            pendingSlots.store(pendingSlots.load(std::memory_order_relaxed) | SlotMask(slot),
                               std::memory_order_release);
        }
        return true;
    }
private:
    void UpdateScene(const NativeFrame& frame) {
        scene.clear();
        scene.reserve(frame.entries.size());
        for (const auto& entry : frame.entries) {
            // Java-compatible IDLE does not invalidate scene content. Resource
            // references remain retained independently until this GPU work retires.
            auto& d = *entry.drawable;
            u64 id = d.ID(); registry.try_emplace(id, entry.drawable);
            if (AHardwareBuffer* ahb = d.HardwareBuffer()) {
                const auto imported = context->texMap.find(id);
                if (imported == context->texMap.end() || !imported->second.isAHB ||
                    imported->second.ahb != ahb) {
                    // Optional diagnostics: no cache probe or clock read when disabled.
                    const bool trace = frame.diagnostics;
                    const bool cached = trace && context->ahbImportCache.contains(ahb);
                    const auto start = trace && !cached
                        ? std::chrono::steady_clock::now() : std::chrono::steady_clock::time_point{};
                    context->updateWindowContentAHB(id, ahb, d.GetWidth(), d.GetHeight(), entry.x, entry.y);
                    const auto updated = context->texMap.find(id);
                    if (updated == context->texMap.end() || !updated->second.isAHB ||
                        updated->second.ahb != ahb)
                        throw std::runtime_error("Native AHB import failed");
                    if (trace) {
                        if (cached) {
                            ++ahbMetrics.cacheHits;
                        } else {
                            ++ahbMetrics.vkImports;
                            const auto ns = static_cast<u64>(std::chrono::duration_cast<std::chrono::nanoseconds>(
                                std::chrono::steady_clock::now() - start).count());
                            ahbMetrics.importNs += ns;
                            ahbMetrics.maxImportNs = std::max(ahbMetrics.maxImportNs, ns);
#ifdef LUDASHI_NATIVE_X11
                            if (importLogCount++ < 8)
                                __android_log_print(ANDROID_LOG_DEBUG, "Winlator_Renderer",
                                    "updateWindowContentAHB: imported new AHB %p img=%p for id=%llu (%dx%d)",
                                    (void*)ahb, (void*)updated->second.img,
                                    static_cast<unsigned long long>(id), updated->second.w, updated->second.h);
#endif
                        }
                    }
                } else if (frame.diagnostics) {
                    ++ahbMetrics.unchangedDrawables;
                }
            } else if (revisions[id] != entry.revision) {
                const auto& pixels = *entry.pixels;
                // X11's native little-endian 0xAARRGGBB is already BGRA in memory.
                // VulkanRendererContext's CPU texture is VK_FORMAT_B8G8R8A8_UNORM.
                // The upload copies these bytes without modifying the source.
                context->updateWindowContent(id, const_cast<u8*>(pixels.data()),
                                             d.GetWidth(), d.GetHeight(), d.GetWidth(),
                                             entry.x, entry.y);
                revisions[id] = entry.revision;
            }
            scene.push_back({static_cast<int64_t>(id), entry.x, entry.y});
        }
        for (auto i = registry.begin(); i != registry.end();) {
            if (i->second.expired()) {
                context->removeWindow(i->first); revisions.erase(i->first); i = registry.erase(i);
            } else ++i;
        }
        if (frame.cursor && frame.cursorPixels && cursorID != frame.cursor->ID()) {
            const auto& d = *frame.cursor;
            // PointerSprite pixels share the same BGRA byte order as desktop uploads.
            context->updateCursorImage(const_cast<u8*>(frame.cursorPixels->data()),
                                       d.GetWidth(), d.GetHeight(), d.GetWidth(), 0, 0);
            cursorID = d.ID();
        }
        context->swapExternalScene(scene, frame.cursorX, frame.cursorY, cursor && bool(frame.cursor));
        const bool desktopChanged = frame.desktopSize.first && frame.desktopSize.second &&
                                    desktopSize != frame.desktopSize;
        const bool keyboardChanged = keyboardOffset != frame.keyboardOffset;
        const bool cursorMoved = frame.cursorX != lastCursorX || frame.cursorY != lastCursorY;
        if (desktopChanged) desktopSize = frame.desktopSize;
        keyboardOffset = frame.keyboardOffset;
        lastCursorX = frame.cursorX;
        lastCursorY = frame.cursorY;
        if (desktopChanged) magnifierPan.Reset();
        if (desktopChanged || keyboardChanged || (cursorMoved && (zoom > 1.f || keyboardOffset)))
            UpdateTransform();
    }
    void UpdateTransform() {
        if (!context || context->surfaceWidth <= 0 || context->surfaceHeight <= 0) return;
        const int outW = context->surfaceWidth, outH = context->surfaceHeight;
        const auto [desktopW, desktopH] = desktopSize;
        double aspect = std::min(double(outW) / desktopW, double(outH) / desktopH);
        const int integerFactor = std::min(outW / desktopW, outH / desktopH);
        if (integerScaling && integerFactor >= 1) aspect = integerFactor;
        const bool stretch = fullscreen && !integerScaling;
        const int viewW = stretch ? outW : std::max(1, int(std::lround(desktopW * aspect)));
        const int viewH = stretch ? outH : std::max(1, int(std::lround(desktopH * aspect)));
        const int viewX = (outW - viewW) / 2;
        const int viewY = (outH - viewH) / 2;
        const float baseSx = float(viewW) / desktopW * width / outW;
        const float baseSy = float(viewH) / desktopH * height / outH;
        const float baseX = float(viewX) * width / outW;
        const float baseY = float(viewY) * height / outH;
        magnifierPan.Update(lastCursorX, lastCursorY, desktopW, desktopH, zoom);
        const float keyboardShift = keyboardOffset && !stretch
            ? std::clamp(lastCursorY - desktopH / 4.f, 0.f, desktopH / 2.f) : 0.f;
        context->setTransformAndScissor(
            baseX - magnifierPan.x * baseSx, baseY - (magnifierPan.y + keyboardShift) * baseSy,
            baseSx * zoom, baseSy * zoom, !stretch,
            viewX, viewY, viewW, viewH);
    }
    // The completion worker reads only immutable submission handles, never
    // mutable context state. ReadyToDraw prevents resetting a tracked slot;
    // removing its signaled fence under this mutex permits safe reuse.
    struct Submission {
        uint32_t slot;
        VkDevice device;
        VkFence fence;
        PFN_vkGetFenceStatus getStatus;
        PFN_vkWaitForFences wait;
    };
    mutable std::mutex pendingMutex;
    std::deque<Submission> pending;
    static_assert(std::extent_v<decltype(VulkanRendererContext::slotSerial)> <= 32);
    static uint32_t SlotMask(uint32_t slot) { return uint32_t{1} << slot; }
    std::atomic<uint32_t> pendingSlots{0};
    // All mask writes are serialized with the queue. Readiness can be checked
    // under the scene lock without also contending for the retirement lock.
    void RetireFront() {
        const uint32_t mask = SlotMask(pending.front().slot);
        pending.pop_front();
        pendingSlots.store(pendingSlots.load(std::memory_order_relaxed) & ~mask,
                           std::memory_order_release);
    }
    int width, height;
    const bool validation;
    const NativeRendererConfig rendererConfig;
    std::pair<u16, u16> desktopSize;
    bool fullscreen{}, cursor{true}, integerScaling{}, keyboardOffset{};
    float refresh{60}, zoom{1.f};
    int lastCursorX{}, lastCursorY{};
    NativeMagnifierPan magnifierPan{};
    u64 cursorID{};
    NativeAHBMetrics ahbMetrics{};
    u32 importLogCount{};
    std::unique_ptr<VulkanRendererContext> context;
    std::unordered_map<u64, u64> revisions;
    std::unordered_map<u64, std::weak_ptr<NativeDrawable>> registry;
    std::vector<VulkanRendererContext::RenderEntry> scene;
};
std::unique_ptr<NativeRenderer> CreateNativeRenderer(u16 w, u16 h, bool validation, const NativeRendererConfig& config) {
    return std::make_unique<LudashiRenderer>(w, h, validation, config);
}
}
