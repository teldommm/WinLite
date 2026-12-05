#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wmissing-field-initializers"
#include "VulkanRendererContext.h"
#include <stdexcept>
#include <cstdlib>
#include <cstring>
#include <cmath>
#include <algorithm>
#include <utility>
#include <chrono>
#include <inttypes.h>
#include <dlfcn.h>
#include "wfg/vkr_wfg.h"
#include "window_vert.h"
#include "window_frag.h"
#include "window_sgsr_frag.h"
#include "window_sgsr_plus_frag.h"
#include "window_sgsr_hq_frag.h"
#include "window_sgsr_half_frag.h"
#include "window_sgsr_plus_half_frag.h"
#include "window_sgsr_hq_half_frag.h"
#include "window_stretch_frag.h"
#include "window_postfx_frag.h"

namespace {
VKAPI_ATTR VkBool32 VKAPI_CALL logValidationMessage(
    VkDebugUtilsMessageSeverityFlagBitsEXT severity,
    VkDebugUtilsMessageTypeFlagsEXT,
    const VkDebugUtilsMessengerCallbackDataEXT* data,
    void*) {
    const int priority = (severity & VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT)
        ? ANDROID_LOG_ERROR : ANDROID_LOG_WARN;
    __android_log_print(priority, "Winlator_VulkanValidation", "%s",
                        data && data->pMessage ? data->pMessage : "(no message)");
    return VK_FALSE;
}
}

VulkanRendererContext::VulkanRendererContext(ANativeWindow* win, int cW, int cH,
                                             void* aHandle, bool enableValidation)
    : window(win), surfaceWidth(cW), surfaceHeight(cH),
      containerWidth(cW), containerHeight(cH),
      adrenotoolsHandle(aHandle), validationRequested(enableValidation)
{
    createInstance(); createSurface(); pickPhysicalDevice(); createLogicalDevice();
    createSwapchain(); createRenderPass(); createDSLayout();
    createPipeline(true, pipeline);
#ifdef LUDASHI_NATIVE_X11
    // Compile once at startup, never while processing a game frame. Keep the
    // blended pipeline for the alpha cursor and as a driver-error fallback.
    try { createPipeline(false, opaquePipeline); }
    catch (const std::exception& e) {
        opaquePipeline = VK_NULL_HANDLE;
        RLOG_E("Native opaque pipeline unavailable: %s", e.what());
    }
#endif
    createFramebuffers(); createCmdPool(); createSampler();
    createWinTexPool(); createCursorDS(); createCmdBufs(); createSyncObjects();
}

VulkanRendererContext::~VulkanRendererContext() {
    std::lock_guard<std::mutex> lk(renderMutex);
    vk_.DeviceWaitIdle(device);
    for (auto& [id, wt] : texMap) destroyWinTex(wt);
    texMap.clear();

    for (auto& retired : deleteQueue) destroyTexNow(retired);
    deleteQueue.clear();
    destroyFrameGeneration();
    cleanupSwapchain(); cleanupCursorTex();

    vk_.DestroySampler(device, sampler, nullptr);
    vk_.DestroyDescriptorPool(device, winTexPool, nullptr);
    if (sgsrPipeline != VK_NULL_HANDLE) vk_.DestroyPipeline(device, sgsrPipeline, nullptr);
    if (sgsrPlusPipeline != VK_NULL_HANDLE) vk_.DestroyPipeline(device, sgsrPlusPipeline, nullptr);
    if (sgsrHqPipeline != VK_NULL_HANDLE) vk_.DestroyPipeline(device, sgsrHqPipeline, nullptr);
    if (lanczosPipeline != VK_NULL_HANDLE) vk_.DestroyPipeline(device, lanczosPipeline, nullptr);
    if (stretchPipeline != VK_NULL_HANDLE) vk_.DestroyPipeline(device, stretchPipeline, nullptr);
    if (postfxPipeline != VK_NULL_HANDLE) vk_.DestroyPipeline(device, postfxPipeline, nullptr);
    vk_.DestroyPipeline(device, pipeline, nullptr);
#ifdef LUDASHI_NATIVE_X11
    if (opaquePipeline != VK_NULL_HANDLE) vk_.DestroyPipeline(device, opaquePipeline, nullptr);
    if (nativeNoClearPass != VK_NULL_HANDLE) vk_.DestroyRenderPass(device, nativeNoClearPass, nullptr);
#endif
    vk_.DestroyPipelineLayout(device, pipeLayout, nullptr);
    vk_.DestroyDescriptorSetLayout(device, dsLayout, nullptr);
    for (uint32_t i = 0; i < MAX_FRAMES_IN_FLIGHT; i++) {
        vk_.DestroySemaphore(device, imgAvailSems[i], nullptr);
        vk_.DestroyFence(device, inFlightFences[i], nullptr);
    }
    vk_.DestroyCommandPool(device, cmdPool, nullptr);
    if (frameGenRenderPass != VK_NULL_HANDLE)
        vk_.DestroyRenderPass(device, frameGenRenderPass, nullptr);
    vk_.DestroyRenderPass(device, renderPass, nullptr);
#ifdef LUDASHI_NATIVE_X11
    if (nativeGpuQueries != VK_NULL_HANDLE) vk_.DestroyQueryPool(device, nativeGpuQueries, nullptr);
#endif
    vk_.DestroyDevice(device, nullptr);
    vk_.DestroySurfaceKHR(instance, surface, nullptr);
    if (validationMessenger != VK_NULL_HANDLE) {
        auto destroyMessenger = reinterpret_cast<PFN_vkDestroyDebugUtilsMessengerEXT>(
            gipa(instance, "vkDestroyDebugUtilsMessengerEXT"));
        if (destroyMessenger) destroyMessenger(instance, validationMessenger, nullptr);
    }
    vk_.DestroyInstance(instance, nullptr);
    if (adrenotoolsHandle) { dlclose(adrenotoolsHandle); adrenotoolsHandle = nullptr; }
}

void VulkanRendererContext::loadInstanceDispatch() {
    auto i = [&](const char* name) { return gipa ? gipa(instance, name) : nullptr; };
#define LOAD_I2(fn) vk_.fn = (PFN_vk##fn)i("vk"#fn)
    LOAD_I2(DestroyInstance);
    LOAD_I2(EnumeratePhysicalDevices);
    LOAD_I2(GetPhysicalDeviceProperties);
    LOAD_I2(GetPhysicalDeviceMemoryProperties);
    LOAD_I2(GetPhysicalDeviceFeatures2);
    LOAD_I2(GetPhysicalDeviceFormatProperties);
    LOAD_I2(GetPhysicalDeviceSurfaceCapabilitiesKHR);
    LOAD_I2(GetPhysicalDeviceSurfaceFormatsKHR);
    LOAD_I2(GetPhysicalDeviceSurfacePresentModesKHR);
    LOAD_I2(GetPhysicalDeviceQueueFamilyProperties);
    LOAD_I2(GetPhysicalDeviceSurfaceSupportKHR);
    LOAD_I2(CreateDevice);
    LOAD_I2(DestroySurfaceKHR);
    LOAD_I2(CreateAndroidSurfaceKHR);
    LOAD_I2(GetDeviceProcAddr);
}

void VulkanRendererContext::loadDeviceDispatch() {
    auto d = [&](const char* name) -> PFN_vkVoidFunction {
        return vk_.GetDeviceProcAddr ? vk_.GetDeviceProcAddr(device, name) : nullptr;
    };
#define LOAD_D2(fn) vk_.fn = (PFN_vk##fn)d("vk"#fn)
    LOAD_D2(DestroyDevice);
    LOAD_D2(GetDeviceQueue);
    LOAD_D2(DeviceWaitIdle);
    LOAD_D2(CreateSwapchainKHR);
    LOAD_D2(DestroySwapchainKHR);
    LOAD_D2(GetSwapchainImagesKHR);
    LOAD_D2(AcquireNextImageKHR);
    LOAD_D2(QueuePresentKHR);
    LOAD_D2(QueueSubmit);
    LOAD_D2(CreateRenderPass);
    LOAD_D2(DestroyRenderPass);
    LOAD_D2(CreateFramebuffer);
    LOAD_D2(DestroyFramebuffer);
    LOAD_D2(CreateImageView);
    LOAD_D2(DestroyImageView);
    LOAD_D2(CreateImage);
    LOAD_D2(DestroyImage);
    LOAD_D2(CreateBuffer);
    LOAD_D2(DestroyBuffer);
    LOAD_D2(AllocateMemory);
    LOAD_D2(FreeMemory);
    LOAD_D2(MapMemory);
    LOAD_D2(FlushMappedMemoryRanges);
    LOAD_D2(BindBufferMemory);
    LOAD_D2(BindImageMemory);
    LOAD_D2(GetBufferMemoryRequirements);
    LOAD_D2(GetImageMemoryRequirements);
    LOAD_D2(CreateDescriptorSetLayout);
    LOAD_D2(DestroyDescriptorSetLayout);
    LOAD_D2(CreateDescriptorPool);
    LOAD_D2(DestroyDescriptorPool);
    LOAD_D2(AllocateDescriptorSets);
    LOAD_D2(FreeDescriptorSets);
    LOAD_D2(UpdateDescriptorSets);
    LOAD_D2(CreatePipelineLayout);
    LOAD_D2(DestroyPipelineLayout);
    LOAD_D2(CreateShaderModule);
    LOAD_D2(DestroyShaderModule);
    LOAD_D2(CreateGraphicsPipelines);
    LOAD_D2(DestroyPipeline);
    LOAD_D2(CreateCommandPool);
    LOAD_D2(DestroyCommandPool);
    LOAD_D2(AllocateCommandBuffers);
    LOAD_D2(FreeCommandBuffers);
    LOAD_D2(BeginCommandBuffer);
    LOAD_D2(EndCommandBuffer);
    LOAD_D2(ResetCommandBuffer);
    LOAD_D2(CmdBeginRenderPass);
    LOAD_D2(CmdEndRenderPass);
    LOAD_D2(CmdBindPipeline);
    LOAD_D2(CmdBindDescriptorSets);
    LOAD_D2(CmdDraw);
    LOAD_D2(CmdExecuteCommands);
    LOAD_D2(CmdPushConstants);
    LOAD_D2(CmdSetViewport);
    LOAD_D2(CmdSetScissor);
    LOAD_D2(CmdPipelineBarrier);
    LOAD_D2(CmdCopyImage);
    LOAD_D2(CmdCopyBufferToImage);
    LOAD_D2(CreateSampler);
    LOAD_D2(DestroySampler);
    LOAD_D2(CreateSemaphore);
    LOAD_D2(DestroySemaphore);
    LOAD_D2(CreateFence);
    LOAD_D2(DestroyFence);
    LOAD_D2(WaitForFences);
    LOAD_D2(ResetFences);
    LOAD_D2(GetFenceStatus);
#ifdef LUDASHI_NATIVE_X11
    LOAD_D2(CreateQueryPool);
    LOAD_D2(DestroyQueryPool);
    LOAD_D2(GetQueryPoolResults);
    LOAD_D2(CmdResetQueryPool);
    LOAD_D2(CmdWriteTimestamp);
#endif

    vk_.GetAndroidHardwareBufferPropertiesANDROID =
        (PFN_vkGetAndroidHardwareBufferPropertiesANDROID)d("vkGetAndroidHardwareBufferPropertiesANDROID");
}

void VulkanRendererContext::createInstance() {
    RLOG("createInstance: adrenotoolsHandle=%p (custom driver %s)",
        adrenotoolsHandle, adrenotoolsHandle?"ACTIVE":"NOT SET - using stock driver");

    if (adrenotoolsHandle) {
        gipa = (PFN_vkGetInstanceProcAddr)dlsym(adrenotoolsHandle, "vkGetInstanceProcAddr");
    }
    if (!gipa) {
        void* loaderLib = dlopen("libvulkan.so", RTLD_NOW | RTLD_GLOBAL);
        if (loaderLib)
            gipa = (PFN_vkGetInstanceProcAddr)dlsym(loaderLib, "vkGetInstanceProcAddr");
    }

    if (!gipa) throw std::runtime_error("Vulkan loader unavailable");
    vk_.CreateInstance = (PFN_vkCreateInstance)gipa(nullptr, "vkCreateInstance");
    if (!vk_.CreateInstance) throw std::runtime_error("vkCreateInstance unavailable");
    VkApplicationInfo ai{}; ai.sType=VK_STRUCTURE_TYPE_APPLICATION_INFO;
    ai.pApplicationName="Winlator"; ai.apiVersion=VK_API_VERSION_1_3;
    auto enumerateVersion = reinterpret_cast<PFN_vkEnumerateInstanceVersion>(
        gipa(nullptr, "vkEnumerateInstanceVersion"));
    uint32_t loaderVersion = VK_API_VERSION_1_0;
    if (enumerateVersion && enumerateVersion(&loaderVersion) == VK_SUCCESS)
        ai.apiVersion = std::min(ai.apiVersion, loaderVersion);
    const char* ext[]={"VK_KHR_surface","VK_KHR_android_surface",
                       VK_EXT_DEBUG_UTILS_EXTENSION_NAME, nullptr};
    VkInstanceCreateInfo ci{}; ci.sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    ci.pApplicationInfo=&ai; ci.enabledExtensionCount=2; ci.ppEnabledExtensionNames=ext;

    const char* validationLayer = "VK_LAYER_KHRONOS_validation";
    bool enableValidation = false;
    bool enableDebugUtils = false;
#ifdef LUDASHI_NATIVE_X11
    const VkValidationFeatureEnableEXT syncFeature = VK_VALIDATION_FEATURE_ENABLE_SYNCHRONIZATION_VALIDATION_EXT;
    VkValidationFeaturesEXT validationFeatures{};
#endif
    VkDebugUtilsMessengerCreateInfoEXT debugInfo{};
    if (validationRequested) {
        auto enumerateLayers = reinterpret_cast<PFN_vkEnumerateInstanceLayerProperties>(
            gipa(nullptr, "vkEnumerateInstanceLayerProperties"));
        uint32_t count = 0;
        if (enumerateLayers && enumerateLayers(&count, nullptr) == VK_SUCCESS) {
            std::vector<VkLayerProperties> layers(count);
            if (enumerateLayers(&count, layers.data()) == VK_SUCCESS) {
                enableValidation = std::any_of(layers.begin(), layers.end(),
                    [&](const VkLayerProperties& layer) {
                        return strcmp(layer.layerName, validationLayer) == 0;
                    });
            }
        }
        if (enableValidation) {
            ci.enabledLayerCount = 1;
            ci.ppEnabledLayerNames = &validationLayer;

            auto enumerateExtensions = reinterpret_cast<PFN_vkEnumerateInstanceExtensionProperties>(
                gipa(nullptr, "vkEnumerateInstanceExtensionProperties"));
            auto hasExtension = [&](const char* layerName, const char* name) {
                uint32_t extensionCount = 0;
                if (!enumerateExtensions ||
                    enumerateExtensions(layerName, &extensionCount, nullptr) != VK_SUCCESS)
                    return false;
                std::vector<VkExtensionProperties> extensions(extensionCount);
                return enumerateExtensions(layerName, &extensionCount, extensions.data()) == VK_SUCCESS &&
                    std::any_of(extensions.begin(), extensions.end(), [&](const VkExtensionProperties& e) {
                        return strcmp(e.extensionName, name) == 0;
                    });
            };
            if (hasExtension(nullptr, VK_EXT_DEBUG_UTILS_EXTENSION_NAME) ||
                hasExtension(validationLayer, VK_EXT_DEBUG_UTILS_EXTENSION_NAME)) {
                enableDebugUtils = true;
                ci.enabledExtensionCount = 3;
                debugInfo.sType = VK_STRUCTURE_TYPE_DEBUG_UTILS_MESSENGER_CREATE_INFO_EXT;
                debugInfo.messageSeverity = VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT |
                    VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT;
                debugInfo.messageType = VK_DEBUG_UTILS_MESSAGE_TYPE_GENERAL_BIT_EXT |
                    VK_DEBUG_UTILS_MESSAGE_TYPE_VALIDATION_BIT_EXT |
                    VK_DEBUG_UTILS_MESSAGE_TYPE_PERFORMANCE_BIT_EXT;
                debugInfo.pfnUserCallback = logValidationMessage;
                ci.pNext = &debugInfo;
            }
#ifdef LUDASHI_NATIVE_X11
            // Explicit validation opt-in only. Core validation alone does not
            // enable the read/write hazard checks needed for stale-frame diagnosis.
            if (hasExtension(validationLayer, VK_EXT_VALIDATION_FEATURES_EXTENSION_NAME) ||
                hasExtension(nullptr, VK_EXT_VALIDATION_FEATURES_EXTENSION_NAME)) {
                ext[ci.enabledExtensionCount++] = VK_EXT_VALIDATION_FEATURES_EXTENSION_NAME;
                validationFeatures.sType = VK_STRUCTURE_TYPE_VALIDATION_FEATURES_EXT;
                validationFeatures.pNext = ci.pNext;
                validationFeatures.enabledValidationFeatureCount = 1;
                validationFeatures.pEnabledValidationFeatures = &syncFeature;
                ci.pNext = &validationFeatures;
            }
#endif
        } else {
            RLOG_E("WINLATOR_VULKAN_VALIDATION requested, but VK_LAYER_KHRONOS_validation is unavailable");
        }
    }

    VkResult result = vk_.CreateInstance(&ci, nullptr, &instance);
    if (result != VK_SUCCESS && enableValidation) {
        RLOG_E("validation instance creation failed (%d), retrying without the layer", result);
        enableValidation = false;
        enableDebugUtils = false;
        ci.enabledLayerCount = 0;
        ci.ppEnabledLayerNames = nullptr;
        ci.enabledExtensionCount = 2;
        ci.pNext = nullptr;
        result = vk_.CreateInstance(&ci, nullptr, &instance);
    }
    if (result != VK_SUCCESS) throw std::runtime_error("instance");

    loadInstanceDispatch();
    if (enableValidation) {
        RLOG_E("VK_LAYER_KHRONOS_validation enabled for Vulkan renderer (debug_utils=%d)",
               enableDebugUtils ? 1 : 0);
        if (enableDebugUtils) {
            auto createMessenger = reinterpret_cast<PFN_vkCreateDebugUtilsMessengerEXT>(
                gipa(instance, "vkCreateDebugUtilsMessengerEXT"));
            if (!createMessenger ||
                createMessenger(instance, &debugInfo, nullptr, &validationMessenger) != VK_SUCCESS) {
                RLOG_E("VK_EXT_debug_utils messenger unavailable; check Android VALIDATION logs");
            }
        }
    }
}

void VulkanRendererContext::createSurface() {
    VkAndroidSurfaceCreateInfoKHR ci{}; ci.sType=VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR;
    ci.window=window;
    if (vk_.CreateAndroidSurfaceKHR(instance,&ci,nullptr,&surface)!=VK_SUCCESS) throw std::runtime_error("surface");
}

void VulkanRendererContext::pickPhysicalDevice() {
    uint32_t n=0; vk_.EnumeratePhysicalDevices(instance,&n,nullptr);
    std::vector<VkPhysicalDevice> devs(n); vk_.EnumeratePhysicalDevices(instance,&n,devs.data());
    physicalDevice = VK_NULL_HANDLE;
    graphicsQueueFamilyIndex = 0;
    for (auto d : devs) {
        uint32_t qCount = 0;
        vk_.GetPhysicalDeviceQueueFamilyProperties(d, &qCount, nullptr);
        std::vector<VkQueueFamilyProperties> qProps(qCount);
        vk_.GetPhysicalDeviceQueueFamilyProperties(d, &qCount, qProps.data());
        for (uint32_t i = 0; i < qCount; i++) {
            VkBool32 present = VK_FALSE;
            vk_.GetPhysicalDeviceSurfaceSupportKHR(d, i, surface, &present);
            if ((qProps[i].queueFlags & VK_QUEUE_GRAPHICS_BIT) && present) {
                physicalDevice = d;
                graphicsQueueFamilyIndex = i;
                graphicsQueueSupportsCompute = (qProps[i].queueFlags & VK_QUEUE_COMPUTE_BIT) != 0;
                return;
            }
        }
    }
    if (n > 0) physicalDevice = devs[0];
}

void VulkanRendererContext::createLogicalDevice() {
    float p=1.f;
    VkDeviceQueueCreateInfo qi{}; qi.sType=VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
    qi.queueFamilyIndex=graphicsQueueFamilyIndex; qi.queueCount=1; qi.pQueuePriorities=&p;

    PFN_vkEnumerateDeviceExtensionProperties enumDevExts =
        (PFN_vkEnumerateDeviceExtensionProperties)gipa(instance, "vkEnumerateDeviceExtensionProperties");
    if (!enumDevExts)
        throw std::runtime_error("vkEnumerateDeviceExtensionProperties unavailable");

    uint32_t extCount = 0;
    if (enumDevExts(physicalDevice, nullptr, &extCount, nullptr) != VK_SUCCESS)
        throw std::runtime_error("enumerating Vulkan device extensions");
    std::vector<VkExtensionProperties> availableExts(extCount);
    if (enumDevExts(physicalDevice, nullptr, &extCount, availableExts.data()) != VK_SUCCESS)
        throw std::runtime_error("reading Vulkan device extensions");

    bool hasForeignQueue = false;
    for (const auto& ext : availableExts) {
        RLOG("Available Vulkan device extension: %s (specVersion=%u)",
             ext.extensionName, ext.specVersion);
        if (strcmp(ext.extensionName, VK_EXT_QUEUE_FAMILY_FOREIGN_EXTENSION_NAME) == 0)
            hasForeignQueue = true;
    }
    if (!hasForeignQueue) {
        RLOG_E("AHB requires VK_EXT_queue_family_foreign, but the selected Vulkan device does not advertise it");
        throw std::runtime_error("AHB Vulkan extension dependency unavailable");
    }

    std::vector<const char*> extList = {
        VK_KHR_SWAPCHAIN_EXTENSION_NAME,
        VK_ANDROID_EXTERNAL_MEMORY_ANDROID_HARDWARE_BUFFER_EXTENSION_NAME,
        VK_EXT_QUEUE_FAMILY_FOREIGN_EXTENSION_NAME
    };
    for (const char* ext : extList)
        RLOG("Enabled Vulkan device extension: %s", ext);

    VkPhysicalDeviceProperties props{};
    vk_.GetPhysicalDeviceProperties(physicalDevice, &props);

    VkPhysicalDeviceFeatures2 featureProbe{};
    featureProbe.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2;
    if (vk_.GetPhysicalDeviceFeatures2)
        vk_.GetPhysicalDeviceFeatures2(physicalDevice, &featureProbe);

    const VkFormat requiredFormats[] = {
        VK_FORMAT_R8G8B8A8_UNORM,
        VK_FORMAT_R8_UNORM,
        VK_FORMAT_R16G16B16A16_SFLOAT,
    };
    bool formatsSupported = vk_.GetPhysicalDeviceFormatProperties != nullptr;
    for (VkFormat format : requiredFormats) {
        VkFormatProperties formatProps{};
        if (formatsSupported)
            vk_.GetPhysicalDeviceFormatProperties(physicalDevice, format, &formatProps);
        const VkFormatFeatureFlags required =
            VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT;
        if (format == VK_FORMAT_R8G8B8A8_UNORM) {
            const VkFormatFeatureFlags compositeRequired = required |
                VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_TRANSFER_SRC_BIT |
                VK_FORMAT_FEATURE_TRANSFER_DST_BIT;
            frameGenCompositeFormatSupported =
                (formatProps.optimalTilingFeatures & compositeRequired) == compositeRequired;
        }
        if ((formatProps.optimalTilingFeatures & required) != required) {
            formatsSupported = false;
            break;
        }
    }

    wfgDeviceSupported = props.apiVersion >= VK_API_VERSION_1_1 && graphicsQueueSupportsCompute &&
        frameGenCompositeFormatSupported &&
        featureProbe.features.shaderStorageImageExtendedFormats == VK_TRUE;

    VkPhysicalDeviceFeatures enabledFeatures{};
    if (wfgDeviceSupported)
        enabledFeatures.shaderStorageImageExtendedFormats = VK_TRUE;
    VkDeviceCreateInfo ci{}; ci.sType=VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
    ci.pQueueCreateInfos=&qi; ci.queueCreateInfoCount=1;
    ci.enabledExtensionCount=(uint32_t)extList.size(); ci.ppEnabledExtensionNames=extList.data();
    ci.pEnabledFeatures = &enabledFeatures;
    if (vk_.CreateDevice(physicalDevice,&ci,nullptr,&device)!=VK_SUCCESS) throw std::runtime_error("device");
    vk_.GetDeviceProcAddr = (PFN_vkGetDeviceProcAddr)gipa(instance, "vkGetDeviceProcAddr");
    loadDeviceDispatch();
    vk_.GetDeviceQueue(device,graphicsQueueFamilyIndex,0,&graphicsQueue);

    vk_.GetPhysicalDeviceMemoryProperties(physicalDevice, &memProperties);

    maxAnisotropy = props.limits.maxSamplerAnisotropy;
}

void VulkanRendererContext::createSwapchain() {
    VkSurfaceCapabilitiesKHR caps;
    vk_.GetPhysicalDeviceSurfaceCapabilitiesKHR(physicalDevice,surface,&caps);

    VkExtent2D logicalExt;
    if (caps.currentExtent.width != 0xFFFFFFFF) {
        logicalExt = caps.currentExtent;
    } else if (window) {
        int winW = ANativeWindow_getWidth(window);
        int winH = ANativeWindow_getHeight(window);
        logicalExt = {
            (uint32_t)std::clamp(winW, (int)caps.minImageExtent.width, (int)caps.maxImageExtent.width),
            (uint32_t)std::clamp(winH, (int)caps.minImageExtent.height, (int)caps.maxImageExtent.height)
        };
    } else {
        logicalExt = {(uint32_t)surfaceWidth, (uint32_t)surfaceHeight};
    }

    VkSurfaceTransformFlagBitsKHR pre;
    switch (caps.currentTransform) {
        case VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR:
        case VK_SURFACE_TRANSFORM_ROTATE_90_BIT_KHR:
        case VK_SURFACE_TRANSFORM_ROTATE_180_BIT_KHR:
        case VK_SURFACE_TRANSFORM_ROTATE_270_BIT_KHR:
            pre = caps.currentTransform;
            break;
        default:

            RLOG_E("createSwapchain: currentTransform inesperado (0x%x), usando IDENTITY",
                (unsigned)caps.currentTransform);
            pre = VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR;
            break;
    }
    surfaceTransform = pre;

    if (pre == VK_SURFACE_TRANSFORM_ROTATE_90_BIT_KHR || pre == VK_SURFACE_TRANSFORM_ROTATE_270_BIT_KHR) {
        swapchainExt = { logicalExt.height, logicalExt.width };
    } else {
        swapchainExt = logicalExt;
    }

    uint32_t fmtN=0; vk_.GetPhysicalDeviceSurfaceFormatsKHR(physicalDevice,surface,&fmtN,nullptr);
    std::vector<VkSurfaceFormatKHR> fmts(fmtN); vk_.GetPhysicalDeviceSurfaceFormatsKHR(physicalDevice,surface,&fmtN,fmts.data());
    swapchainFmt = VK_FORMAT_R8G8B8A8_UNORM;
    VkColorSpaceKHR colorSpace = VK_COLOR_SPACE_SRGB_NONLINEAR_KHR;
    for (const auto& format : fmts) {
        if (format.format == swapchainFmt) {
            colorSpace = format.colorSpace;
            break;
        }
    }

    const bool transferDstSupported =
        (caps.supportedUsageFlags & VK_IMAGE_USAGE_TRANSFER_DST_BIT) != 0;
    const bool storageUsageSupported =
        (caps.supportedUsageFlags & VK_IMAGE_USAGE_STORAGE_BIT) != 0;
    frameGenSurfaceSupported = transferDstSupported &&
                               frameGenCompositeFormatSupported;
    const bool wantsFrameGen = frameGenRequested && frameGenerationDeviceSupported() && frameGenSurfaceSupported;

    uint32_t imgCount=caps.minImageCount+1;
    if (caps.maxImageCount>0&&imgCount>caps.maxImageCount) imgCount=caps.maxImageCount;

    uint32_t pmCount=0;
    vk_.GetPhysicalDeviceSurfacePresentModesKHR(physicalDevice,surface,&pmCount,nullptr);
    availablePresentModes.resize(pmCount);
    vk_.GetPhysicalDeviceSurfacePresentModesKHR(physicalDevice,surface,&pmCount,availablePresentModes.data());
    VkPresentModeKHR presentMode=VK_PRESENT_MODE_FIFO_KHR;
    if (!wantsFrameGen) {
        for (auto pm:availablePresentModes) if(pm==requestedPresentMode){presentMode=pm;break;}
    }
    if(verboseLog){
        std::string pmList;
        for(auto pm:availablePresentModes) pmList+=std::to_string((int)pm)+" ";
        RLOG("createSwapchain: logical=%dx%d identity=%dx%d fmt=%d preTransform=0x%x supportedPresentModes=[%s] chosen=%d req=%d",
            logicalExt.width,logicalExt.height,swapchainExt.width,swapchainExt.height,
            (int)swapchainFmt,(unsigned)pre,pmList.c_str(),(int)presentMode,(int)requestedPresentMode);
    }

    VkCompositeAlphaFlagBitsKHR compositeAlpha=
        (caps.supportedCompositeAlpha&VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)?
        VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR:VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR;

    VkSwapchainKHR oldSwapchain=swapchain;

    VkSwapchainCreateInfoKHR ci{}; ci.sType=VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
    ci.surface=surface; ci.minImageCount=imgCount; ci.imageFormat=swapchainFmt;
    ci.imageColorSpace=colorSpace; ci.imageExtent=swapchainExt;
    ci.imageArrayLayers=1; ci.imageUsage=VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    if (wantsFrameGen) ci.imageUsage |= VK_IMAGE_USAGE_TRANSFER_DST_BIT;
    // Direct storage writes remove the intermediate generated images and their
    // copies.  Acquisition remains strictly sequential because Android
    // BufferQueue implementations may allow only one dequeued image.
    frameGenSwapchainStorage = wantsFrameGen && storageUsageSupported &&
                               !frameGenSwapchainStorageRejected;
    if (frameGenSwapchainStorage) ci.imageUsage |= VK_IMAGE_USAGE_STORAGE_BIT;
    ci.imageSharingMode=VK_SHARING_MODE_EXCLUSIVE; ci.preTransform=pre;
    ci.compositeAlpha=compositeAlpha; ci.presentMode=presentMode; ci.clipped=VK_TRUE;
    ci.oldSwapchain=oldSwapchain;
    VkSwapchainKHR newSwapchain = VK_NULL_HANDLE;
    VkResult swapchainResult = vk_.CreateSwapchainKHR(device,&ci,nullptr,&newSwapchain);
    if (swapchainResult != VK_SUCCESS && wantsFrameGen && frameGenSwapchainStorage) {
        FGLOG_E("Frame generation fast swapchain failed result=%d usage=0x%x supportedUsage=0x%x; "
                "retrying without STORAGE",
                (int)swapchainResult, (unsigned)ci.imageUsage,
                (unsigned)caps.supportedUsageFlags);
        frameGenSwapchainStorage = false;
        frameGenSwapchainStorageRejected = true;
        ci.imageUsage &= ~VK_IMAGE_USAGE_STORAGE_BIT;
        newSwapchain = VK_NULL_HANDLE;
        swapchainResult = vk_.CreateSwapchainKHR(device,&ci,nullptr,&newSwapchain);
    }
    if (swapchainResult != VK_SUCCESS) {
        FGLOG_E("createSwapchain failed result=%d requested=%d usage=0x%x "
                "supportedUsage=0x%x images=%u min=%u max=%u extent=%ux%u",
                (int)swapchainResult, (int)frameGenRequested, (unsigned)ci.imageUsage,
                (unsigned)caps.supportedUsageFlags, imgCount, caps.minImageCount,
                caps.maxImageCount, swapchainExt.width, swapchainExt.height);
        throw std::runtime_error("swapchain");
    }
    swapchain = newSwapchain;
    RLOG("swapchain created: %dx%d format=%d presentMode=%d compositeAlpha=%d imgCount=%u",
        swapchainExt.width,swapchainExt.height,(int)swapchainFmt,(int)presentMode,(int)compositeAlpha,imgCount);
    if (oldSwapchain!=VK_NULL_HANDLE) vk_.DestroySwapchainKHR(device,oldSwapchain,nullptr);
    vk_.GetSwapchainImagesKHR(device,swapchain,&imgCount,nullptr);
    swapchainImages.resize(imgCount); vk_.GetSwapchainImagesKHR(device,swapchain,&imgCount,swapchainImages.data());
    swapchainImages.resize(imgCount);
    RLOG("swapchain created: %dx%d format=%d presentMode=%d compositeAlpha=%d imgCount=%u",
        swapchainExt.width,swapchainExt.height,(int)swapchainFmt,(int)presentMode,(int)compositeAlpha,imgCount);
    swapchainViews.resize(imgCount);
    for (size_t i=0;i<imgCount;i++) {
        VkImageViewCreateInfo vi{}; vi.sType=VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
        vi.image=swapchainImages[i]; vi.viewType=VK_IMAGE_VIEW_TYPE_2D; vi.format=swapchainFmt;
        vi.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
        VkComponentMapping mapping{};
        mapping.r = VK_COMPONENT_SWIZZLE_IDENTITY;
        mapping.g = VK_COMPONENT_SWIZZLE_IDENTITY;
        mapping.b = VK_COMPONENT_SWIZZLE_IDENTITY;
        mapping.a = VK_COMPONENT_SWIZZLE_IDENTITY;
        vi.components = mapping;
        if (vk_.CreateImageView(device,&vi,nullptr,&swapchainViews[i])!=VK_SUCCESS) throw std::runtime_error("imgview");
    }
    renderDoneSems.resize(imgCount, VK_NULL_HANDLE);
    VkSemaphoreCreateInfo si{}; si.sType=VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
    for (auto& sem : renderDoneSems)
        if (vk_.CreateSemaphore(device,&si,nullptr,&sem)!=VK_SUCCESS) throw std::runtime_error("present semaphore");
}

void VulkanRendererContext::createRenderPass() {
    VkAttachmentDescription att{}; att.format=swapchainFmt; att.samples=VK_SAMPLE_COUNT_1_BIT;
    att.loadOp=VK_ATTACHMENT_LOAD_OP_CLEAR; att.storeOp=VK_ATTACHMENT_STORE_OP_STORE;
    att.stencilLoadOp=VK_ATTACHMENT_LOAD_OP_DONT_CARE; att.stencilStoreOp=VK_ATTACHMENT_STORE_OP_DONT_CARE;
    att.initialLayout=VK_IMAGE_LAYOUT_UNDEFINED; att.finalLayout=VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
    VkAttachmentReference ref{0,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
    VkSubpassDescription sub{}; sub.pipelineBindPoint=VK_PIPELINE_BIND_POINT_GRAPHICS;
    sub.colorAttachmentCount=1; sub.pColorAttachments=&ref;
    VkSubpassDependency dep{}; dep.srcSubpass=VK_SUBPASS_EXTERNAL; dep.dstSubpass=0;
    dep.srcStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT; dep.srcAccessMask=0;
    dep.dstStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    dep.dstAccessMask=VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    VkRenderPassCreateInfo ci{}; ci.sType=VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
    ci.attachmentCount=1; ci.pAttachments=&att; ci.subpassCount=1; ci.pSubpasses=&sub;
    ci.dependencyCount=1; ci.pDependencies=&dep;
    if (vk_.CreateRenderPass(device,&ci,nullptr,&renderPass)!=VK_SUCCESS) throw std::runtime_error("renderpass");
#ifdef LUDASHI_NATIVE_X11
    // Load/store operations do not affect render-pass compatibility. The same
    // framebuffers/pipelines can use this pass when an opaque draw covers them.
    att.loadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
    if (vk_.CreateRenderPass(device,&ci,nullptr,&nativeNoClearPass)!=VK_SUCCESS) {
        nativeNoClearPass = VK_NULL_HANDLE;
        RLOG_E("Native no-clear render pass unavailable; using CLEAR");
    }
#endif
}

void VulkanRendererContext::createFrameGenRenderPass() {
    if (frameGenRenderPass != VK_NULL_HANDLE) return;
    VkAttachmentDescription att{}; att.format=swapchainFmt; att.samples=VK_SAMPLE_COUNT_1_BIT;
    att.loadOp=VK_ATTACHMENT_LOAD_OP_CLEAR; att.storeOp=VK_ATTACHMENT_STORE_OP_STORE;
    att.stencilLoadOp=VK_ATTACHMENT_LOAD_OP_DONT_CARE; att.stencilStoreOp=VK_ATTACHMENT_STORE_OP_DONT_CARE;
    att.initialLayout=VK_IMAGE_LAYOUT_UNDEFINED; att.finalLayout=VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
    VkAttachmentReference ref{0,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
    VkSubpassDescription sub{}; sub.pipelineBindPoint=VK_PIPELINE_BIND_POINT_GRAPHICS;
    sub.colorAttachmentCount=1; sub.pColorAttachments=&ref;
    VkSubpassDependency dep{}; dep.srcSubpass=VK_SUBPASS_EXTERNAL; dep.dstSubpass=0;
    dep.srcStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT; dep.srcAccessMask=0;
    dep.dstStageMask=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    dep.dstAccessMask=VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    VkRenderPassCreateInfo ci{}; ci.sType=VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
    ci.attachmentCount=1; ci.pAttachments=&att; ci.subpassCount=1; ci.pSubpasses=&sub;
    ci.dependencyCount=1; ci.pDependencies=&dep;
    att.finalLayout = VK_IMAGE_LAYOUT_GENERAL;
    VkSubpassDependency frameGenDeps[2]{};
    frameGenDeps[0].srcSubpass = VK_SUBPASS_EXTERNAL;
    frameGenDeps[0].dstSubpass = 0;
    frameGenDeps[0].srcStageMask = VK_PIPELINE_STAGE_TRANSFER_BIT |
                                        VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT;
    frameGenDeps[0].dstStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    frameGenDeps[0].srcAccessMask = VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_SHADER_READ_BIT;
    frameGenDeps[0].dstAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    frameGenDeps[1].srcSubpass = 0;
    frameGenDeps[1].dstSubpass = VK_SUBPASS_EXTERNAL;
    frameGenDeps[1].srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    frameGenDeps[1].dstStageMask = VK_PIPELINE_STAGE_TRANSFER_BIT |
                                        VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT;
    frameGenDeps[1].srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    frameGenDeps[1].dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_SHADER_READ_BIT;
    ci.dependencyCount = 2;
    ci.pDependencies = frameGenDeps;
    if (vk_.CreateRenderPass(device, &ci, nullptr, &frameGenRenderPass) != VK_SUCCESS)
        throw std::runtime_error("framegen renderpass");
}

void VulkanRendererContext::createDSLayout() {
    VkDescriptorSetLayoutBinding b{}; b.binding=0; b.descriptorCount=1;
    b.descriptorType=VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER; b.stageFlags=VK_SHADER_STAGE_FRAGMENT_BIT;
    VkDescriptorSetLayoutCreateInfo ci{}; ci.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
    ci.bindingCount=1; ci.pBindings=&b;
    if (vk_.CreateDescriptorSetLayout(device,&ci,nullptr,&dsLayout)!=VK_SUCCESS) throw std::runtime_error("dslayout");
}

VkShaderModule VulkanRendererContext::makeShader(const uint32_t* code, size_t sz) {
    VkShaderModuleCreateInfo ci{}; ci.sType=VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
    ci.codeSize=sz; ci.pCode=code; VkShaderModule m;
    if (vk_.CreateShaderModule(device,&ci,nullptr,&m)!=VK_SUCCESS) throw std::runtime_error("shader");
    return m;
}

void VulkanRendererContext::createPipeline(bool blend, VkPipeline& out) {
    if (pipeLayout==VK_NULL_HANDLE) {
        VkPushConstantRange pc{}; pc.stageFlags=VK_SHADER_STAGE_VERTEX_BIT|VK_SHADER_STAGE_FRAGMENT_BIT;
        pc.size=sizeof(WindowPushConstantsSGSR);
        VkPipelineLayoutCreateInfo li{}; li.sType=VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
        li.setLayoutCount=1; li.pSetLayouts=&dsLayout; li.pushConstantRangeCount=1; li.pPushConstantRanges=&pc;
        if (vk_.CreatePipelineLayout(device,&li,nullptr,&pipeLayout)!=VK_SUCCESS) throw std::runtime_error("pipelayout");
    }
    auto vert=makeShader(window_vert_code,sizeof(window_vert_code));
    auto frag=makeShader(window_frag_code,sizeof(window_frag_code));
    VkPipelineShaderStageCreateInfo stages[2]{};
    stages[0].sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO; stages[0].stage=VK_SHADER_STAGE_VERTEX_BIT; stages[0].module=vert; stages[0].pName="main";
    stages[1].sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO; stages[1].stage=VK_SHADER_STAGE_FRAGMENT_BIT; stages[1].module=frag; stages[1].pName="main";
    VkPipelineVertexInputStateCreateInfo vi{}; vi.sType=VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
    VkPipelineInputAssemblyStateCreateInfo ia{}; ia.sType=VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO; ia.topology=VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP;
    VkDynamicState dyn[]={VK_DYNAMIC_STATE_VIEWPORT,VK_DYNAMIC_STATE_SCISSOR};
    VkPipelineDynamicStateCreateInfo ds{}; ds.sType=VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO; ds.dynamicStateCount=2; ds.pDynamicStates=dyn;
    VkPipelineViewportStateCreateInfo vp{}; vp.sType=VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO; vp.viewportCount=1; vp.scissorCount=1;
    VkPipelineRasterizationStateCreateInfo rast{}; rast.sType=VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO; rast.polygonMode=VK_POLYGON_MODE_FILL; rast.lineWidth=1.f; rast.cullMode=VK_CULL_MODE_NONE; rast.frontFace=VK_FRONT_FACE_COUNTER_CLOCKWISE;
    VkPipelineMultisampleStateCreateInfo ms{}; ms.sType=VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO; ms.rasterizationSamples=VK_SAMPLE_COUNT_1_BIT;
    VkPipelineColorBlendAttachmentState ba{}; ba.colorWriteMask=0xF; ba.blendEnable=blend?VK_TRUE:VK_FALSE;
    if (blend){ba.srcColorBlendFactor=VK_BLEND_FACTOR_SRC_ALPHA;ba.dstColorBlendFactor=VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;ba.colorBlendOp=VK_BLEND_OP_ADD;ba.srcAlphaBlendFactor=VK_BLEND_FACTOR_ONE;ba.dstAlphaBlendFactor=VK_BLEND_FACTOR_ZERO;ba.alphaBlendOp=VK_BLEND_OP_ADD;}
    VkPipelineColorBlendStateCreateInfo cb{}; cb.sType=VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO; cb.attachmentCount=1; cb.pAttachments=&ba;
    VkGraphicsPipelineCreateInfo pi{}; pi.sType=VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
    pi.stageCount=2; pi.pStages=stages; pi.pVertexInputState=&vi; pi.pInputAssemblyState=&ia;
    pi.pViewportState=&vp; pi.pRasterizationState=&rast; pi.pMultisampleState=&ms;
    pi.pColorBlendState=&cb; pi.pDynamicState=&ds; pi.layout=pipeLayout; pi.renderPass=renderPass; pi.subpass=0;
    const VkResult pipelineResult = vk_.CreateGraphicsPipelines(device,VK_NULL_HANDLE,1,&pi,nullptr,&out);
    vk_.DestroyShaderModule(device,frag,nullptr); vk_.DestroyShaderModule(device,vert,nullptr);
    if (pipelineResult!=VK_SUCCESS) throw std::runtime_error("pipeline");
}

VkPipeline VulkanRendererContext::buildFilterPipeline(const uint32_t* code, size_t size, const char* name) {
    auto vert=makeShader(window_vert_code,sizeof(window_vert_code));
    VkShaderModule frag{};
    try {
        frag = makeShader(code, size);
    } catch (...) {
        vk_.DestroyShaderModule(device, vert, nullptr);
        throw;
    }
    VkPipelineShaderStageCreateInfo stages[2]{};
    stages[0].sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO; stages[0].stage=VK_SHADER_STAGE_VERTEX_BIT; stages[0].module=vert; stages[0].pName="main";
    stages[1].sType=VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO; stages[1].stage=VK_SHADER_STAGE_FRAGMENT_BIT; stages[1].module=frag; stages[1].pName="main";
    VkPipelineVertexInputStateCreateInfo vi{}; vi.sType=VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
    VkPipelineInputAssemblyStateCreateInfo ia{}; ia.sType=VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO; ia.topology=VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP;
    VkDynamicState dyn[]={VK_DYNAMIC_STATE_VIEWPORT,VK_DYNAMIC_STATE_SCISSOR};
    VkPipelineDynamicStateCreateInfo ds{}; ds.sType=VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO; ds.dynamicStateCount=2; ds.pDynamicStates=dyn;
    VkPipelineViewportStateCreateInfo vp{}; vp.sType=VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO; vp.viewportCount=1; vp.scissorCount=1;
    VkPipelineRasterizationStateCreateInfo rast{}; rast.sType=VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO; rast.polygonMode=VK_POLYGON_MODE_FILL; rast.lineWidth=1.f; rast.cullMode=VK_CULL_MODE_NONE; rast.frontFace=VK_FRONT_FACE_COUNTER_CLOCKWISE;
    VkPipelineMultisampleStateCreateInfo ms{}; ms.sType=VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO; ms.rasterizationSamples=VK_SAMPLE_COUNT_1_BIT;
    VkPipelineColorBlendAttachmentState ba{}; ba.colorWriteMask=0xF; ba.blendEnable=VK_FALSE;
    VkPipelineColorBlendStateCreateInfo cb{}; cb.sType=VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO; cb.attachmentCount=1; cb.pAttachments=&ba;
    VkGraphicsPipelineCreateInfo pi{}; pi.sType=VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
    pi.stageCount=2; pi.pStages=stages; pi.pVertexInputState=&vi; pi.pInputAssemblyState=&ia;
    pi.pViewportState=&vp; pi.pRasterizationState=&rast; pi.pMultisampleState=&ms;
    pi.pColorBlendState=&cb; pi.pDynamicState=&ds; pi.layout=pipeLayout; pi.renderPass=renderPass; pi.subpass=0;
    VkPipeline out = VK_NULL_HANDLE;
    const auto result = vk_.CreateGraphicsPipelines(device, VK_NULL_HANDLE, 1, &pi, nullptr, &out);
    vk_.DestroyShaderModule(device, frag, nullptr);
    vk_.DestroyShaderModule(device, vert, nullptr);
    if (result != VK_SUCCESS) throw std::runtime_error(name);
    return out;
}

VkPipeline VulkanRendererContext::buildUpscaler(const uint32_t* full, size_t fullSize,
                                               const uint32_t* half, size_t halfSize, const char* name) {
    VkPhysicalDeviceProperties props{};
    vk_.GetPhysicalDeviceProperties(physicalDevice, &props);
    if (props.vendorID == 0x5143u) {
        try {
            return buildFilterPipeline(half, halfSize, name);
        } catch (const std::exception& error) {
            RLOG_E("%s relaxed-precision pipeline failed: %s", name, error.what());
        }
    }
    return buildFilterPipeline(full, fullSize, name);
}

void VulkanRendererContext::createSgsrPipeline() {
    if (sgsrPipeline == VK_NULL_HANDLE)
        sgsrPipeline = buildUpscaler(window_sgsr_frag_code, sizeof(window_sgsr_frag_code),
                                      window_sgsr_half_frag_code, sizeof(window_sgsr_half_frag_code), "SGSR");
}

void VulkanRendererContext::createSgsrPlusPipeline() {
    if (sgsrPlusPipeline == VK_NULL_HANDLE)
        sgsrPlusPipeline = buildUpscaler(window_sgsr_plus_frag_code, sizeof(window_sgsr_plus_frag_code),
                                      window_sgsr_plus_half_frag_code, sizeof(window_sgsr_plus_half_frag_code), "SGSR+");
}

void VulkanRendererContext::createSgsrHqPipeline() {
    if (sgsrHqPipeline == VK_NULL_HANDLE)
        sgsrHqPipeline = buildUpscaler(window_sgsr_hq_frag_code, sizeof(window_sgsr_hq_frag_code),
                                      window_sgsr_hq_half_frag_code, sizeof(window_sgsr_hq_half_frag_code), "SGSR HQ");
}

void VulkanRendererContext::createStretchPipeline() {
    if (stretchPipeline == VK_NULL_HANDLE)
        stretchPipeline = buildFilterPipeline(window_stretch_frag_code, sizeof(window_stretch_frag_code), "Stretch");
}

void VulkanRendererContext::createPostFXPipeline() {
    if (postfxPipeline == VK_NULL_HANDLE)
        postfxPipeline = buildFilterPipeline(window_postfx_frag_code, sizeof(window_postfx_frag_code), "PostFX");
}

void VulkanRendererContext::setPostFXMode(int mode) {
    postFXMode = std::clamp(mode, 0, 20);
    if (postFXMode || filterMode == 5) {
        try {
            createPostFXPipeline();
        } catch (const std::exception& error) {
            RLOG_E("Vulkan post-effect pipeline could not be created: %s", error.what());
        }
    }
}

void VulkanRendererContext::setFrameRates(int limit, float refresh) {
    const int64_t displayPeriod = refresh >= 1.f ? static_cast<int64_t>(1e9 / refresh) : 1000000000LL / 60;
    const int64_t limitPeriod = limit > 0 ? 1000000000LL / limit : 0;
    perfTargetNs = std::max(displayPeriod, limitPeriod);

    if (producerFpsLimit != limit) {
        producerFpsLimit = limit;
        // The producer now uses a different cadence. Relearn timing without dropping image history.
        vkr_wfg_reset_pacing(wfg);
    }
}

void VulkanRendererContext::setSharpness(float s) {
    sharpness = std::clamp(s, 0.0f, 1.0f);
}

void VulkanRendererContext::createFramebuffers() {
    swapchainFBs.resize(swapchainViews.size());
    for (size_t i=0;i<swapchainViews.size();i++) {
        VkImageView att[]={swapchainViews[i]};
        VkFramebufferCreateInfo fi{}; fi.sType=VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
        fi.renderPass=renderPass; fi.attachmentCount=1; fi.pAttachments=att;
        fi.width=swapchainExt.width; fi.height=swapchainExt.height; fi.layers=1;
        if (vk_.CreateFramebuffer(device,&fi,nullptr,&swapchainFBs[i])!=VK_SUCCESS) throw std::runtime_error("fb");
    }

    if (frameGenRequested && frameGenSurfaceSupported) {
        createFrameGenRenderPass();
        frameGenRenderDoneSems.resize(swapchainImages.size(), VK_NULL_HANDLE);
        VkSemaphoreCreateInfo si{};
        si.sType = VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
        for (VkSemaphore& semaphore : frameGenRenderDoneSems) {
            if (vk_.CreateSemaphore(device, &si, nullptr, &semaphore) != VK_SUCCESS)
                throw std::runtime_error("framegen present semaphore");
        }
        if (!ensureFrameGenerationResources())
            FGLOG_E("Frame generation resources unavailable; renderer will use the direct path");
    }
}

void VulkanRendererContext::createCmdPool() {
    VkCommandPoolCreateInfo ci{}; ci.sType=VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
    ci.flags=VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT; ci.queueFamilyIndex=graphicsQueueFamilyIndex;
    if (vk_.CreateCommandPool(device,&ci,nullptr,&cmdPool)!=VK_SUCCESS) throw std::runtime_error("cmdpool");
}

void VulkanRendererContext::createSampler() {
    VkFilter filter = (filterMode == 1) ? VK_FILTER_NEAREST : VK_FILTER_LINEAR;
    RLOG("createSampler: filter=%s (filterMode=%d)",
        filterMode==1?"NEAREST":"LINEAR", filterMode);
    VkSamplerCreateInfo ci{}; ci.sType=VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO;
    ci.magFilter=filter; ci.minFilter=filter;
    ci.addressModeU=ci.addressModeV=ci.addressModeW=VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
    ci.mipmapMode=VK_SAMPLER_MIPMAP_MODE_NEAREST;
    ci.minLod=0.f; ci.maxLod=0.f;
    if (vk_.CreateSampler(device,&ci,nullptr,&sampler)!=VK_SUCCESS) throw std::runtime_error("sampler");
}

void VulkanRendererContext::createWinTexPool() {
    VkDescriptorPoolSize ps{VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 129};
    VkDescriptorPoolCreateInfo ci{}; ci.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO;
    ci.flags=VK_DESCRIPTOR_POOL_CREATE_FREE_DESCRIPTOR_SET_BIT;
    ci.poolSizeCount=1; ci.pPoolSizes=&ps; ci.maxSets=129;
    if (vk_.CreateDescriptorPool(device,&ci,nullptr,&winTexPool)!=VK_SUCCESS) throw std::runtime_error("wintexpool");
}

void VulkanRendererContext::createCursorDS() {
    VkDescriptorSetAllocateInfo ai{}; ai.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
    ai.descriptorPool=winTexPool; ai.descriptorSetCount=1; ai.pSetLayouts=&dsLayout;
    vk_.AllocateDescriptorSets(device,&ai,&cursorDS);
}

void VulkanRendererContext::createCmdBufs() {
    cmdBufs.resize(MAX_FRAMES_IN_FLIGHT);
    VkCommandBufferAllocateInfo ai{}; ai.sType=VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
    ai.commandPool=cmdPool; ai.level=VK_COMMAND_BUFFER_LEVEL_PRIMARY; ai.commandBufferCount=MAX_FRAMES_IN_FLIGHT;
    if (vk_.AllocateCommandBuffers(device,&ai,cmdBufs.data())!=VK_SUCCESS) throw std::runtime_error("cmdbuf");

#ifdef LUDASHI_NATIVE_X11
    ai.level = VK_COMMAND_BUFFER_LEVEL_SECONDARY;
    if (vk_.AllocateCommandBuffers(device, &ai, nativeCursorCommands.data()) != VK_SUCCESS)
        throw std::runtime_error("native cursor cmdbuf");
    ai.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
#endif
    if (frameGenRequested && frameGenSurfaceSupported) {
        VkSemaphoreCreateInfo si{}; si.sType=VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
        for (auto& semaphores : frameGenAcquireSems)
            for (auto& semaphore : semaphores)
                if (vk_.CreateSemaphore(device, &si, nullptr, &semaphore) != VK_SUCCESS)
                    throw std::runtime_error("framegen acquire semaphore");
        ai.commandBufferCount = MAX_FRAMEGEN_GENERATIONS;
        for (auto& buffers : frameGenPresentCmdBufs) {
            if (vk_.AllocateCommandBuffers(device, &ai, buffers.data()) != VK_SUCCESS)
                throw std::runtime_error("framegen present cmdbuf");
        }
    }
}

void VulkanRendererContext::createSyncObjects() {
    imgAvailSems.resize(MAX_FRAMES_IN_FLIGHT); inFlightFences.resize(MAX_FRAMES_IN_FLIGHT);
    VkSemaphoreCreateInfo si{}; si.sType=VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
    VkFenceCreateInfo fi{}; fi.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO; fi.flags=VK_FENCE_CREATE_SIGNALED_BIT;
    for (uint32_t i=0;i<MAX_FRAMES_IN_FLIGHT;i++) {
        if (vk_.CreateSemaphore(device,&si,nullptr,&imgAvailSems[i])!=VK_SUCCESS||
            vk_.CreateFence(device,&fi,nullptr,&inFlightFences[i])!=VK_SUCCESS) throw std::runtime_error("sync");
    }
}

void VulkanRendererContext::cleanupSwapchain() {
#ifdef LUDASHI_NATIVE_X11
    // All callers drain GPU work before destroying the swapchain.
    nativeCommands.Clear([&](VkCommandBuffer cb) { vk_.FreeCommandBuffers(device, cmdPool, 1, &cb); });
    for (auto& cb : nativeCursorCommands) if (cb != VK_NULL_HANDLE) {
        vk_.FreeCommandBuffers(device, cmdPool, 1, &cb); cb = VK_NULL_HANDLE;
    }
    nativeSceneCommand = VK_NULL_HANDLE;
    nativeGpuPending.fill(false);
#endif
    for (auto& semaphores : frameGenAcquireSems)
        for (auto& semaphore : semaphores) {
            if (semaphore != VK_NULL_HANDLE) vk_.DestroySemaphore(device, semaphore, nullptr);
            semaphore = VK_NULL_HANDLE;
        }
    destroyFrameGenTargets();
    for (VkSemaphore semaphore : frameGenRenderDoneSems)
        if (semaphore != VK_NULL_HANDLE) vk_.DestroySemaphore(device, semaphore, nullptr);
    frameGenRenderDoneSems.clear();
    for (auto fb:swapchainFBs)
        if (fb != VK_NULL_HANDLE) vk_.DestroyFramebuffer(device,fb,nullptr);
    swapchainFBs.clear();
    for (auto iv:swapchainViews)
        if (iv != VK_NULL_HANDLE) vk_.DestroyImageView(device,iv,nullptr);
    swapchainViews.clear();
    for (auto sem:renderDoneSems) if (sem!=VK_NULL_HANDLE) vk_.DestroySemaphore(device,sem,nullptr);
    renderDoneSems.clear();
    if (!cmdBufs.empty()){vk_.FreeCommandBuffers(device,cmdPool,(uint32_t)cmdBufs.size(),cmdBufs.data());cmdBufs.clear();}
    for (auto& buffers : frameGenPresentCmdBufs) {
        if (buffers[0] != VK_NULL_HANDLE)
            vk_.FreeCommandBuffers(device, cmdPool, MAX_FRAMEGEN_GENERATIONS, buffers.data());
        buffers.fill(VK_NULL_HANDLE);
    }
    if (swapchain!=VK_NULL_HANDLE) {
        vk_.DestroySwapchainKHR(device,swapchain,nullptr);
        swapchain=VK_NULL_HANDLE;
    }
    swapchainImages.clear();
    imgInFlight.clear();
    frameGenSwapchainStorage = false;
}

uint32_t VulkanRendererContext::desiredFrameGenGenerations() const {
    if (!frameGenRequested) return 0;
    if (frameGenTargetRate != 0) return MAX_FRAMEGEN_GENERATIONS;
    const uint32_t multiplier = std::clamp(frameGenMultiplier, 2u, 4u);
    return std::min(multiplier - 1u, MAX_FRAMEGEN_GENERATIONS);
}

uint32_t VulkanRendererContext::frameGenCapacity() const {
    if (swapchainImages.empty()) return 0;
    return std::min(desiredFrameGenGenerations(), MAX_FRAMEGEN_GENERATIONS);
}

bool VulkanRendererContext::frameGenerationActive() const {
    if (!frameGenRequested || !frameGenerationDeviceSupported() || !frameGenSurfaceSupported ||
        !frameGenPrepared || !wfg || frameGenCapacity() == 0 ||
        frameGenRenderDoneSems.size() != swapchainImages.size()) {
        return false;
    }
    for (const auto& buffers : frameGenPresentCmdBufs)
        for (uint32_t i = 0; i < frameGenCapacity(); ++i)
            if (buffers[i] == VK_NULL_HANDLE) return false;
    const uint32_t requiredTargets = MAX_FRAMES_IN_FLIGHT +
        (frameGenSwapchainStorage ? 0u : frameGenCapacity());
    return frameGenTargets.size() >= requiredTargets;
}

bool VulkanRendererContext::createFrameGenTargets(uint32_t count) {
    if (count < MAX_FRAMES_IN_FLIGHT || count > MAX_FRAMEGEN_TARGETS ||
        swapchainExt.width == 0 || swapchainExt.height == 0 ||
        frameGenRenderPass == VK_NULL_HANDLE) {
        return false;
    }
    if (frameGenTargets.size() == count && !frameGenTargets.empty() &&
        frameGenTargets[0].width == swapchainExt.width &&
        frameGenTargets[0].height == swapchainExt.height) {
        return true;
    }

    destroyFrameGenTargets();
    frameGenTargets.resize(count);
    try {
        for (FrameGenTarget& target : frameGenTargets) {
            target.width = swapchainExt.width;
            target.height = swapchainExt.height;

            VkImageCreateInfo imageInfo{};
            imageInfo.sType = VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
            imageInfo.imageType = VK_IMAGE_TYPE_2D;
            imageInfo.format = swapchainFmt;
            imageInfo.extent = {target.width, target.height, 1};
            imageInfo.mipLevels = 1;
            imageInfo.arrayLayers = 1;
            imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
            imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
            imageInfo.usage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT |
                              VK_IMAGE_USAGE_SAMPLED_BIT |
                              VK_IMAGE_USAGE_STORAGE_BIT |
                              VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
            imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
            imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            if (vk_.CreateImage(device, &imageInfo, nullptr, &target.image) != VK_SUCCESS)
                throw std::runtime_error("framegen image");

            VkMemoryRequirements requirements{};
            vk_.GetImageMemoryRequirements(device, target.image, &requirements);
            VkMemoryAllocateInfo memoryInfo{};
            memoryInfo.sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
            memoryInfo.allocationSize = requirements.size;
            memoryInfo.memoryTypeIndex = findMemType(
                requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            if (vk_.AllocateMemory(device, &memoryInfo, nullptr, &target.memory) != VK_SUCCESS ||
                vk_.BindImageMemory(device, target.image, target.memory, 0) != VK_SUCCESS) {
                throw std::runtime_error("framegen image memory");
            }

            VkImageViewCreateInfo viewInfo{};
            viewInfo.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
            viewInfo.image = target.image;
            viewInfo.viewType = VK_IMAGE_VIEW_TYPE_2D;
            viewInfo.format = swapchainFmt;
            viewInfo.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            if (vk_.CreateImageView(device, &viewInfo, nullptr, &target.view) != VK_SUCCESS)
                throw std::runtime_error("framegen image view");

            VkFramebufferCreateInfo framebufferInfo{};
            framebufferInfo.sType = VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
            framebufferInfo.renderPass = frameGenRenderPass;
            framebufferInfo.attachmentCount = 1;
            framebufferInfo.pAttachments = &target.view;
            framebufferInfo.width = target.width;
            framebufferInfo.height = target.height;
            framebufferInfo.layers = 1;
            if (vk_.CreateFramebuffer(device, &framebufferInfo, nullptr,
                                      &target.framebuffer) != VK_SUCCESS) {
                throw std::runtime_error("framegen framebuffer");
            }
        }
    } catch (...) {
        destroyFrameGenTargets();
        return false;
    }
    return true;
}

void VulkanRendererContext::destroyFrameGenTargets() {
    if (wfg) vkr_wfg_forget_targets(wfg);
    for (FrameGenTarget& target : frameGenTargets) {
        if (target.framebuffer != VK_NULL_HANDLE)
            vk_.DestroyFramebuffer(device, target.framebuffer, nullptr);
        if (target.view != VK_NULL_HANDLE)
            vk_.DestroyImageView(device, target.view, nullptr);
        if (target.image != VK_NULL_HANDLE)
            vk_.DestroyImage(device, target.image, nullptr);
        if (target.memory != VK_NULL_HANDLE)
            vk_.FreeMemory(device, target.memory, nullptr);
    }
    frameGenTargets.clear();
    frameGenPrepared = false;
}

void VulkanRendererContext::destroyFrameGeneration() {
    destroyFrameGenTargets();
    frameGenPrepared = false;
    if (wfg) { vkr_wfg_destroy(wfg); wfg = nullptr; }
    frameGenGeneratedFrames.store(0, std::memory_order_relaxed);
}

bool VulkanRendererContext::ensureFrameGenerationResources() {
    if (!frameGenRequested || !frameGenerationDeviceSupported() || !frameGenSurfaceSupported ||
        frameGenCapacity() == 0) {
        frameGenPrepared = false;
        return false;
    }

    if (!wfgDispatchReady) {
        wfgDispatchReady = vkr_wfg_bind_dispatch(gipa, instance);
        if (!wfgDispatchReady) return false;
    }
    if (!wfg) wfg = vkr_wfg_create(device, physicalDevice);
    if (!wfg) return false;
    vkr_wfg_configure(wfg, frameGenMultiplier, frameGenTargetRate,
                      static_cast<uint32_t>(std::lround(frameGenFlowScale * 100.f)),
                      frameGenRefreshRate);
    const uint32_t count = MAX_FRAMES_IN_FLIGHT +
        (frameGenSwapchainStorage ? 0u : frameGenCapacity());
    if (!createFrameGenTargets(count)) return false;
    vkr_wfg_forget_targets(wfg);
    frameGenPrepared = vkr_wfg_prepare(wfg, swapchainExt.width, swapchainExt.height, swapchainFmt);
    return frameGenPrepared;
}

void VulkanRendererContext::copyFrameGenTarget(VkCommandBuffer cb,
                                                const FrameGenTarget& src,
                                                VkImage dst) {
    transition(cb, dst, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
               0, VK_ACCESS_TRANSFER_WRITE_BIT, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
               VK_PIPELINE_STAGE_TRANSFER_BIT);

    VkImageCopy copy{};
    copy.srcSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
    copy.dstSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
    copy.extent = {swapchainExt.width, swapchainExt.height, 1};
    vk_.CmdCopyImage(cb, src.image, VK_IMAGE_LAYOUT_GENERAL,
                     dst, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &copy);

    transition(cb, dst, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR,
               VK_ACCESS_TRANSFER_WRITE_BIT, 0, VK_PIPELINE_STAGE_TRANSFER_BIT,
               VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT);
}

void VulkanRendererContext::recordFrameGenOutputCmd(VkCommandBuffer cb,
                                                     uint32_t output,
                                                     uint32_t generatedCount,
                                                     uint32_t swapchainIndex) {
    VkCommandBufferBeginInfo begin{};
    begin.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
    begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    if (vk_.BeginCommandBuffer(cb, &begin) != VK_SUCCESS)
        throw std::runtime_error("begin framegen output cmdbuf");

    if (frameGenSwapchainStorage && output < generatedCount) {
        // Every preceding generated submission is fenced before this command
        // is recorded, so one descriptor target can be rebound safely.  This
        // keeps the direct path independent of the swapchain image count.
        generateFrameGeneration(cb, output, 0, swapchainImages[swapchainIndex],
                                swapchainViews[swapchainIndex]);
        transitionGeneratedSwapchainImage(cb, swapchainImages[swapchainIndex]);
    } else {
        const FrameGenTarget& src = output < generatedCount
            ? frameGenTargets[MAX_FRAMES_IN_FLIGHT + output]
            : frameGenTargets[currentFrame];

        VkImageMemoryBarrier sourceReady{};
        sourceReady.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
        sourceReady.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT |
                                    VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        sourceReady.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
        sourceReady.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
        sourceReady.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        sourceReady.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        sourceReady.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        sourceReady.image = src.image;
        sourceReady.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        vk_.CmdPipelineBarrier(cb,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT |
                VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
            VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 0, nullptr, 0, nullptr, 1, &sourceReady);

        copyFrameGenTarget(cb, src, swapchainImages[swapchainIndex]);
    }
    if (vk_.EndCommandBuffer(cb) != VK_SUCCESS)
        throw std::runtime_error("end framegen output cmdbuf");
}

void VulkanRendererContext::transitionGeneratedSwapchainImage(VkCommandBuffer cb,
                                                               VkImage image) {
    transition(cb, image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR,
               VK_ACCESS_SHADER_WRITE_BIT, 0, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
               VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT);
}

uint32_t VulkanRendererContext::findMemType(uint32_t filter, VkMemoryPropertyFlags props) {
    for (uint32_t i=0;i<memProperties.memoryTypeCount;i++)
        if ((filter&(1u<<i))&&(memProperties.memoryTypes[i].propertyFlags&props)==props) return i;
    throw std::runtime_error("memtype");
}

void VulkanRendererContext::createBuffer(VkDeviceSize sz, VkBufferUsageFlags usage,
    VkMemoryPropertyFlags props, VkBuffer& buf, VkDeviceMemory& mem)
{
    VkBufferCreateInfo bi{}; bi.sType=VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO; bi.size=sz; bi.usage=usage; bi.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
    if (vk_.CreateBuffer(device,&bi,nullptr,&buf)!=VK_SUCCESS) throw std::runtime_error("buffer");
    VkMemoryRequirements req; vk_.GetBufferMemoryRequirements(device,buf,&req);
    VkMemoryAllocateInfo ai{}; ai.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO; ai.allocationSize=req.size; ai.memoryTypeIndex=findMemType(req.memoryTypeBits,props);
    if (vk_.AllocateMemory(device,&ai,nullptr,&mem)!=VK_SUCCESS) throw std::runtime_error("bufmem");
    vk_.BindBufferMemory(device,buf,mem,0);
}

void VulkanRendererContext::transition(VkCommandBuffer cb, VkImage img,
    VkImageLayout ol, VkImageLayout nl, VkAccessFlags sa, VkAccessFlags da,
    VkPipelineStageFlags ss, VkPipelineStageFlags dss)
{
    VkImageMemoryBarrier b{}; b.sType=VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    b.oldLayout=ol; b.newLayout=nl; b.srcQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED; b.dstQueueFamilyIndex=VK_QUEUE_FAMILY_IGNORED;
    b.image=img; b.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1}; b.srcAccessMask=sa; b.dstAccessMask=da;
    vk_.CmdPipelineBarrier(cb,ss,dss,0,0,nullptr,0,nullptr,1,&b);
}

bool VulkanRendererContext::createWinTexResources(WinTex& wt, int w, int h) {
    VkImageCreateInfo ii{}; ii.sType=VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO; ii.imageType=VK_IMAGE_TYPE_2D;
    ii.extent={(uint32_t)w,(uint32_t)h,1}; ii.mipLevels=1; ii.arrayLayers=1; ii.format=VK_FORMAT_B8G8R8A8_UNORM;
    ii.tiling=VK_IMAGE_TILING_OPTIMAL; ii.initialLayout=VK_IMAGE_LAYOUT_UNDEFINED;
    ii.usage=VK_IMAGE_USAGE_TRANSFER_DST_BIT|VK_IMAGE_USAGE_SAMPLED_BIT; ii.samples=VK_SAMPLE_COUNT_1_BIT; ii.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
    if (vk_.CreateImage(device,&ii,nullptr,&wt.img)!=VK_SUCCESS) return false;
    VkMemoryRequirements req; vk_.GetImageMemoryRequirements(device,wt.img,&req);
    VkMemoryAllocateInfo ai{}; ai.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO; ai.allocationSize=req.size; ai.memoryTypeIndex=findMemType(req.memoryTypeBits,VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
    if (vk_.AllocateMemory(device,&ai,nullptr,&wt.mem)!=VK_SUCCESS){vk_.DestroyImage(device,wt.img,nullptr);wt.img=VK_NULL_HANDLE;return false;}
    vk_.BindImageMemory(device,wt.img,wt.mem,0);
    VkImageViewCreateInfo vi{}; vi.sType=VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO; vi.image=wt.img; vi.viewType=VK_IMAGE_VIEW_TYPE_2D; vi.format=VK_FORMAT_B8G8R8A8_UNORM; vi.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
    vi.components={swapRB?VK_COMPONENT_SWIZZLE_B:VK_COMPONENT_SWIZZLE_IDENTITY,VK_COMPONENT_SWIZZLE_IDENTITY,swapRB?VK_COMPONENT_SWIZZLE_R:VK_COMPONENT_SWIZZLE_IDENTITY,VK_COMPONENT_SWIZZLE_IDENTITY};
    if (vk_.CreateImageView(device,&vi,nullptr,&wt.view)!=VK_SUCCESS){destroyWinTex(wt);return false;}
    VkDescriptorSetAllocateInfo dsai{}; dsai.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO; dsai.descriptorPool=winTexPool; dsai.descriptorSetCount=1; dsai.pSetLayouts=&dsLayout;
    if (vk_.AllocateDescriptorSets(device,&dsai,&wt.ds)!=VK_SUCCESS){destroyWinTex(wt);return false;}
    VkDescriptorImageInfo dii{}; dii.imageLayout=VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL; dii.imageView=wt.view; dii.sampler=sampler;
    VkWriteDescriptorSet wr{}; wr.sType=VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET; wr.dstSet=wt.ds; wr.dstBinding=0; wr.descriptorType=VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER; wr.descriptorCount=1; wr.pImageInfo=&dii;
    vk_.UpdateDescriptorSets(device,1,&wr,0,nullptr);
    VkDeviceSize stgSz=(VkDeviceSize)w*h*4;
    createBuffer(stgSz,VK_BUFFER_USAGE_TRANSFER_SRC_BIT,
        VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,wt.stg,wt.stgMem);
    vk_.MapMemory(device,wt.stgMem,0,stgSz,0,&wt.mapped);
    wt.cap=stgSz; wt.w=w; wt.h=h; wt.needsTransition=true;
    return true;
}

bool VulkanRendererContext::importAHBToWinTex(WinTex& wt, AHardwareBuffer* ahb) {
    if (!vk_.GetAndroidHardwareBufferPropertiesANDROID)
        return false;

    VkAndroidHardwareBufferFormatPropertiesANDROID fmtP{};
    fmtP.sType=VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_FORMAT_PROPERTIES_ANDROID;
    VkAndroidHardwareBufferPropertiesANDROID props{};
    props.sType=VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_PROPERTIES_ANDROID;
    props.pNext=&fmtP;
    if (vk_.GetAndroidHardwareBufferPropertiesANDROID(device,ahb,&props)!=VK_SUCCESS)
        return false;

    AHardwareBuffer_Desc desc{};
    AHardwareBuffer_describe(ahb,&desc);

    VkFormat imageFormat = fmtP.format;
    if (imageFormat == VK_FORMAT_UNDEFINED) {
        if (desc.format == AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM)
            imageFormat = VK_FORMAT_R8G8B8A8_UNORM;
        else if (desc.format == 5u)
            imageFormat = VK_FORMAT_B8G8R8A8_UNORM;
        else {
            RLOG_E("importAHBToWinTex: unsupported external-only AHB format=%u externalFormat=%" PRIu64,
                desc.format, fmtP.externalFormat);
            return false;
        }
        RLOG("importAHBToWinTex: using compatible VkFormat fallback=%d for AHB format=%u",
            (int)imageFormat, desc.format);
    }

    VkExternalMemoryImageCreateInfo emi{};
    emi.sType=VK_STRUCTURE_TYPE_EXTERNAL_MEMORY_IMAGE_CREATE_INFO;
    emi.handleTypes=VK_EXTERNAL_MEMORY_HANDLE_TYPE_ANDROID_HARDWARE_BUFFER_BIT_ANDROID;

    VkImageCreateInfo ii{};
    ii.sType=VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
    ii.pNext=&emi; ii.imageType=VK_IMAGE_TYPE_2D;
    ii.format=imageFormat;
    ii.extent={desc.width,desc.height,1};
    ii.mipLevels=1; ii.arrayLayers=1; ii.samples=VK_SAMPLE_COUNT_1_BIT;
    ii.tiling=VK_IMAGE_TILING_OPTIMAL; ii.usage=VK_IMAGE_USAGE_SAMPLED_BIT;
    ii.sharingMode=VK_SHARING_MODE_EXCLUSIVE; ii.initialLayout=VK_IMAGE_LAYOUT_UNDEFINED;
    if (vk_.CreateImage(device,&ii,nullptr,&wt.img)!=VK_SUCCESS)
        return false;

    VkImportAndroidHardwareBufferInfoANDROID imp{};
    imp.sType=VK_STRUCTURE_TYPE_IMPORT_ANDROID_HARDWARE_BUFFER_INFO_ANDROID;
    imp.buffer=ahb;

    VkMemoryDedicatedAllocateInfo ded{};
    ded.sType=VK_STRUCTURE_TYPE_MEMORY_DEDICATED_ALLOCATE_INFO;
    ded.pNext=&imp; ded.image=wt.img;

    VkMemoryAllocateInfo mai{};
    mai.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
    mai.pNext=&ded; mai.allocationSize=props.allocationSize;
    mai.memoryTypeIndex=findMemType(props.memoryTypeBits,0);
    if (vk_.AllocateMemory(device,&mai,nullptr,&wt.mem)!=VK_SUCCESS){
        vk_.DestroyImage(device,wt.img,nullptr);
        wt.img=VK_NULL_HANDLE;
        return false;
    }
    vk_.BindImageMemory(device,wt.img,wt.mem,0);

    VkImageViewCreateInfo vi{};
    vi.sType=VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
    vi.image=wt.img; vi.viewType=VK_IMAGE_VIEW_TYPE_2D;
    vi.format=imageFormat;
    vi.components={VK_COMPONENT_SWIZZLE_IDENTITY,VK_COMPONENT_SWIZZLE_IDENTITY,
                   VK_COMPONENT_SWIZZLE_IDENTITY,VK_COMPONENT_SWIZZLE_IDENTITY};
    vi.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
    if (vk_.CreateImageView(device,&vi,nullptr,&wt.view)!=VK_SUCCESS){
        destroyWinTex(wt);
        return false;
    }

    VkDescriptorSetAllocateInfo dsai{};
    dsai.sType=VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
    dsai.descriptorPool=winTexPool; dsai.descriptorSetCount=1; dsai.pSetLayouts=&dsLayout;
    VkResult dsRes=vk_.AllocateDescriptorSets(device,&dsai,&wt.ds);
    if (dsRes==VK_ERROR_OUT_OF_POOL_MEMORY){
        RLOG_E("importAHBToWinTex: descriptor pool exhausted for AHB texture");
        destroyWinTex(wt);
        return false;
    }
    if (dsRes!=VK_SUCCESS){ destroyWinTex(wt); return false; }

    VkDescriptorImageInfo dii{};
    dii.imageLayout=VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
    dii.imageView=wt.view; dii.sampler=sampler;

    VkWriteDescriptorSet wr{};
    wr.sType=VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
    wr.dstSet=wt.ds; wr.dstBinding=0;
    wr.descriptorType=VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
    wr.descriptorCount=1; wr.pImageInfo=&dii;
    vk_.UpdateDescriptorSets(device,1,&wr,0,nullptr);

    wt.needsTransition=true;
    wt.isAHB=true;
    wt.w=(int)desc.width;
    wt.h=(int)desc.height;
    return true;
}

void VulkanRendererContext::destroyWinTex(WinTex& wt) {
    if (wt.isAHB) { wt = {}; return; }
    if (wt.img!=VK_NULL_HANDLE || wt.stg!=VK_NULL_HANDLE) {
        WinTex deferred = wt;
        deferred.isAHB = false;
        deleteQueue.push_back({deferred, pendingFrameSerial ? pendingFrameSerial : submittedSerial, nullptr});
        retirePending.store(true, std::memory_order_release);
    }
    wt={};
}

void VulkanRendererContext::ensureCursorTex(short w, short h) {
    if (cursorImg!=VK_NULL_HANDLE && cursorTexW==w && cursorTexH==h) return;
    cleanupCursorTex();
    VkImageCreateInfo ii{}; ii.sType=VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO; ii.imageType=VK_IMAGE_TYPE_2D;
    ii.extent={(uint32_t)w,(uint32_t)h,1}; ii.mipLevels=1; ii.arrayLayers=1; ii.format=VK_FORMAT_B8G8R8A8_UNORM;
    ii.tiling=VK_IMAGE_TILING_OPTIMAL; ii.initialLayout=VK_IMAGE_LAYOUT_UNDEFINED;
    ii.usage=VK_IMAGE_USAGE_TRANSFER_DST_BIT|VK_IMAGE_USAGE_SAMPLED_BIT; ii.samples=VK_SAMPLE_COUNT_1_BIT; ii.sharingMode=VK_SHARING_MODE_EXCLUSIVE;
    vk_.CreateImage(device,&ii,nullptr,&cursorImg);
    VkMemoryRequirements req; vk_.GetImageMemoryRequirements(device,cursorImg,&req);
    VkMemoryAllocateInfo ai{}; ai.sType=VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO; ai.allocationSize=req.size; ai.memoryTypeIndex=findMemType(req.memoryTypeBits,VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
    vk_.AllocateMemory(device,&ai,nullptr,&cursorMem); vk_.BindImageMemory(device,cursorImg,cursorMem,0);
    VkImageViewCreateInfo vi{}; vi.sType=VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO; vi.image=cursorImg; vi.viewType=VK_IMAGE_VIEW_TYPE_2D; vi.format=VK_FORMAT_B8G8R8A8_UNORM; vi.subresourceRange={VK_IMAGE_ASPECT_COLOR_BIT,0,1,0,1};
    vk_.CreateImageView(device,&vi,nullptr,&cursorView);
    VkDescriptorImageInfo dii{}; dii.imageLayout=VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL; dii.imageView=cursorView; dii.sampler=sampler;
    VkWriteDescriptorSet wr{}; wr.sType=VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET; wr.dstSet=cursorDS; wr.dstBinding=0; wr.descriptorType=VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER; wr.descriptorCount=1; wr.pImageInfo=&dii;
    vk_.UpdateDescriptorSets(device,1,&wr,0,nullptr);
    cursorTexW=w; cursorTexH=h;
    if (validationRequested) RLOG("cursor image: img=%p (%dx%d)", (void*)cursorImg, w, h);
}

void VulkanRendererContext::cleanupCursorTex() {
#ifdef LUDASHI_NATIVE_X11
    ++nativeTextureEpoch;
#endif
    if (cursorView!=VK_NULL_HANDLE){vk_.DestroyImageView(device,cursorView,nullptr);cursorView=VK_NULL_HANDLE;}
    if (cursorImg!=VK_NULL_HANDLE){vk_.DestroyImage(device,cursorImg,nullptr);cursorImg=VK_NULL_HANDLE;}
    if (cursorMem!=VK_NULL_HANDLE){vk_.FreeMemory(device,cursorMem,nullptr);cursorMem=VK_NULL_HANDLE;}
    for (uint32_t slot=0; slot<MAX_FRAMES_IN_FLIGHT; ++slot) {
        if (cursorStg[slot]!=VK_NULL_HANDLE) {
            vk_.DestroyBuffer(device,cursorStg[slot],nullptr);
            vk_.FreeMemory(device,cursorStgM[slot],nullptr);
            cursorStg[slot]=VK_NULL_HANDLE; cursorStgM[slot]=VK_NULL_HANDLE;
            cursorStgP[slot]=nullptr; cursorStgC[slot]=0;
        }
    }
    cursorTexW=0; cursorTexH=0;
}

void VulkanRendererContext::ensureCursorStaging(VkDeviceSize sz, uint32_t slot) {
    if (cursorStgC[slot]>=sz) return;
    if (cursorStg[slot]!=VK_NULL_HANDLE) {
        vk_.DestroyBuffer(device,cursorStg[slot],nullptr);
        vk_.FreeMemory(device,cursorStgM[slot],nullptr);
    }
    createBuffer(sz,VK_BUFFER_USAGE_TRANSFER_SRC_BIT,VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT|VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,cursorStg[slot],cursorStgM[slot]);
    vk_.MapMemory(device,cursorStgM[slot],0,sz,0,&cursorStgP[slot]); cursorStgC[slot]=sz;
}

void VulkanRendererContext::destroyTexNow(RetiredTex& retired) {
#ifdef LUDASHI_NATIVE_X11
    // Handle values may be reused after destruction. Never reuse an executable
    // command buffer recorded against the previous lifetime of that handle.
    ++nativeTextureEpoch;
#endif
    WinTex& wt=retired.wt;
    if (wt.ds  !=VK_NULL_HANDLE) vk_.FreeDescriptorSets(device,winTexPool,1,&wt.ds);
    if (wt.view!=VK_NULL_HANDLE) vk_.DestroyImageView(device,wt.view,nullptr);
    if (wt.img !=VK_NULL_HANDLE) vk_.DestroyImage(device,wt.img,nullptr);
    if (wt.mem !=VK_NULL_HANDLE) vk_.FreeMemory(device,wt.mem,nullptr);
    if (wt.stg !=VK_NULL_HANDLE){vk_.DestroyBuffer(device,wt.stg,nullptr);vk_.FreeMemory(device,wt.stgMem,nullptr);}
    if (retired.ahb) AHardwareBuffer_release(retired.ahb);
}

#ifdef LUDASHI_NATIVE_X11
void VulkanRendererContext::prepareNativeGpuTiming(uint32_t slot) {
    if (!nativeGpuAttempted) {
        nativeGpuAttempted = true;
        VkPhysicalDeviceProperties properties{};
        vk_.GetPhysicalDeviceProperties(physicalDevice, &properties);
        nativeTimestampPeriod = properties.limits.timestampPeriod;
        uint32_t count{};
        vk_.GetPhysicalDeviceQueueFamilyProperties(physicalDevice, &count, nullptr);
        std::vector<VkQueueFamilyProperties> queues(count);
        vk_.GetPhysicalDeviceQueueFamilyProperties(physicalDevice, &count, queues.data());
        if (graphicsQueueFamilyIndex < count)
            nativeTimestampBits = queues[graphicsQueueFamilyIndex].timestampValidBits;
        if (nativeTimestampBits && nativeTimestampPeriod > 0.f &&
            vk_.CreateQueryPool && vk_.DestroyQueryPool && vk_.GetQueryPoolResults &&
            vk_.CmdResetQueryPool && vk_.CmdWriteTimestamp) {
            VkQueryPoolCreateInfo info{};
            info.sType = VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO;
            info.queryType = VK_QUERY_TYPE_TIMESTAMP;
            info.queryCount = MAX_FRAMES_IN_FLIGHT * 2;
            if (vk_.CreateQueryPool(device, &info, nullptr, &nativeGpuQueries) != VK_SUCCESS)
                nativeGpuQueries = VK_NULL_HANDLE;
        }
        __android_log_print(ANDROID_LOG_INFO, "Winlator_NativeX11",
            "X11GpuTiming supported=%d timestamp_bits=%u period_ns=%.3f mode=nonblocking device=%s driver=%u",
            nativeGpuQueries != VK_NULL_HANDLE, nativeTimestampBits, nativeTimestampPeriod, properties.deviceName, properties.driverVersion);
    }
    if (!nativeGpuPending[slot]) return;
    nativeGpuPending[slot] = false;
    // Slot fence has already signaled. Never add WAIT_BIT or a driver wait for
    // diagnostics, including when a driver returns an unavailable query.
    uint64_t values[4]{}; // timestamp, availability for each query
    const VkResult result = vk_.GetQueryPoolResults(device, nativeGpuQueries, slot * 2, 2,
        sizeof(values), values, sizeof(uint64_t) * 2,
        VK_QUERY_RESULT_64_BIT | VK_QUERY_RESULT_WITH_AVAILABILITY_BIT);
    if (result == VK_SUCCESS && values[1] && values[3]) {
        const uint64_t mask = nativeTimestampBits >= 64 ? UINT64_MAX :
            ((uint64_t(1) << nativeTimestampBits) - 1);
        const double ns = double((values[2] - values[0]) & mask) * nativeTimestampPeriod;
        if (std::isfinite(ns) && ns >= 0. && ns < double(UINT64_MAX))
            nativeMetrics.gpu.Add(uint64_t(ns));
        else ++nativeMetrics.gpuUnavailable;
    } else ++nativeMetrics.gpuUnavailable;
}
void VulkanRendererContext::beginNativeGpuTiming(VkCommandBuffer cb) {
    if (!nativeDiagnosticsEnabled || nativeGpuQueries == VK_NULL_HANDLE) return;
    vk_.CmdResetQueryPool(cb, nativeGpuQueries, currentFrame * 2, 2);
    vk_.CmdWriteTimestamp(cb, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, nativeGpuQueries, currentFrame * 2);
}
void VulkanRendererContext::endNativeGpuTiming(VkCommandBuffer cb) {
    if (!nativeDiagnosticsEnabled || nativeGpuQueries == VK_NULL_HANDLE) return;
    vk_.CmdWriteTimestamp(cb, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, nativeGpuQueries, currentFrame * 2 + 1);
}

void VulkanRendererContext::reportNativeMetrics() {
    auto& m = nativeMetrics;
    const auto now = NativeVulkanMetrics::Clock::now();
    if (m.window == NativeVulkanMetrics::Clock::time_point{}) m.window = now;
    const double seconds = std::chrono::duration<double>(now - m.window).count();
    if (seconds < 1.) return;
    const auto& s = m.stages;
    __android_log_print(ANDROID_LOG_INFO, "Winlator_NativeX11",
        "X11VulkanMetrics seconds=%.2f frames=%llu opaque=%llu no_clear=%llu "
        "slot_us(avg/max)=%.1f/%.1f acquire_us(avg/max)=%.1f/%.1f "
        "image_wait_us(avg/max)=%.1f/%.1f prepare_us(avg/max)=%.1f/%.1f record_us(avg/max)=%.1f/%.1f "
        "submit_us(avg/max)=%.1f/%.1f present_us(avg/max)=%.1f/%.1f "
        "gpu_span_us(avg/max)=%.1f/%.1f gpu_samples=%llu gpu_unavailable=%llu "
        "cmd_cache_hit=%llu cmd_cache_miss=%llu cmd_cache_bypass=%llu cmd_cache_enabled=%d "
        "cache_layers=%llu cache_upload=%llu cache_transition=%llu cache_non_ahb=%llu cache_effect=%llu cache_layer_limit=4",
        seconds, (unsigned long long)m.frames, (unsigned long long)m.opaque, (unsigned long long)m.noClear,
        s[0].AverageUs(), s[0].MaximumUs(), s[1].AverageUs(), s[1].MaximumUs(),
        s[2].AverageUs(), s[2].MaximumUs(), s[3].AverageUs(), s[3].MaximumUs(),
        s[4].AverageUs(), s[4].MaximumUs(), s[5].AverageUs(), s[5].MaximumUs(),
        s[6].AverageUs(), s[6].MaximumUs(),
        m.gpu.AverageUs(), m.gpu.MaximumUs(), (unsigned long long)m.gpu.count,
        (unsigned long long)m.gpuUnavailable, (unsigned long long)m.cacheHits,
        (unsigned long long)m.cacheMisses, (unsigned long long)m.cacheBypass, nativeCommandCacheEnabled,
        (unsigned long long)m.bypassLayers, (unsigned long long)m.bypassUploads,
        (unsigned long long)m.bypassTransitions, (unsigned long long)m.bypassNonAHB,
        (unsigned long long)m.bypassEffects);
    m = {};
    m.window = now;
}
#endif

void VulkanRendererContext::renderFrame() {
    std::shared_lock<std::shared_mutex> frameLock(frameMutex);
#ifdef LUDASHI_NATIVE_X11
    using NativeClock = NativeVulkanMetrics::Clock;
    const bool nativeTrace = nativeDiagnosticsEnabled;
#endif

    if (surfaceDetached.load(std::memory_order_acquire)) return;
    if (surfaceWidth==0||surfaceHeight==0) { swapchainRetryPending.store(true); return; }

    if (fbResized.load()) {
        for (auto& f:inFlightFences) vk_.WaitForFences(device,1,&f,VK_TRUE,UINT64_MAX);
        vk_.DeviceWaitIdle(device);
        cleanupSwapchain();
        // A successful acquire followed by a failed submit leaves its semaphore
        // signaled. Retire acquire semaphores only while recreating the swapchain.
        VkSemaphoreCreateInfo semInfo{}; semInfo.sType=VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
        for (auto& sem:imgAvailSems) {
            if (sem!=VK_NULL_HANDLE) vk_.DestroySemaphore(device,sem,nullptr);
            sem=VK_NULL_HANDLE;
            if (vk_.CreateSemaphore(device,&semInfo,nullptr,&sem)!=VK_SUCCESS)
                throw std::runtime_error("recreate acquire semaphore");
        }
        bool ok=false;
        try{createSwapchain();createFramebuffers();createCmdBufs();imgInFlight.assign(swapchainImages.size(),VK_NULL_HANDLE);ok=true;}
        catch(const std::exception& e){
            if (!swapchainRetryPending.exchange(true)) RLOG_E("swapchain recreate failed: %s",e.what());
        }
        if (ok) {
            fbResized.store(false);
            swapchainRetryPending.store(false);
        }
        return;
    }

    if (swapchain==VK_NULL_HANDLE || cmdBufs.empty()) {
        fbResized.store(true);
        swapchainRetryPending.store(true);
        return;
    }
    if (currentFrame >= cmdBufs.size() || cmdBufs[currentFrame] == VK_NULL_HANDLE) {
        fbResized.store(true);
        swapchainRetryPending.store(true);
        return;
    }
    bool currentFenceWaited = false;
#ifdef LUDASHI_NATIVE_X11
    const auto nativeSlotStart = nativeTrace ? NativeClock::now() : NativeClock::time_point{};
#endif
    VkResult fenceState=vk_.GetFenceStatus ? vk_.GetFenceStatus(device,inFlightFences[currentFrame]) : VK_NOT_READY;
    if (fenceState==VK_NOT_READY) {
        if (vk_.WaitForFences(device,1,&inFlightFences[currentFrame],VK_TRUE,UINT64_MAX)!=VK_SUCCESS)
            throw std::runtime_error("frame fence wait");
        currentFenceWaited = true;
    } else if (fenceState!=VK_SUCCESS) throw std::runtime_error("frame fence status");
#ifdef LUDASHI_NATIVE_X11
    NativeForgetCompletedImageFence(imgInFlight, inFlightFences[currentFrame]);
    if (nativeTrace) {
        nativeMetrics.RecordStage(NativeVulkanMetrics::Slot, nativeSlotStart);
        prepareNativeGpuTiming(currentFrame);
    } else nativeGpuPending[currentFrame] = false;
#endif
    completedSerial=std::max(completedSerial,slotSerial[currentFrame]);
    if (retirePending.load(std::memory_order_acquire)) {
        std::lock_guard<std::mutex> lk(renderMutex);
        if (!deleteQueue.empty()) {
            size_t keep=0;
            for (auto& retired:deleteQueue) {
                if (retired.serial<=completedSerial) destroyTexNow(retired);
                else deleteQueue[keep++]=std::move(retired);
            }
            deleteQueue.resize(keep);
        }
        retirePending.store(!deleteQueue.empty(),std::memory_order_release);
    }

    bool useFrameGeneration = frameGenRequested && frameGenerationActive();
    uint32_t generatedCount = 0;

    uint32_t imgIdx;
#ifdef LUDASHI_NATIVE_X11
    const auto nativeAcquireStart = nativeTrace ? NativeClock::now() : NativeClock::time_point{};
#endif
    VkResult res=vk_.AcquireNextImageKHR(device,swapchain,UINT64_MAX,imgAvailSems[currentFrame],VK_NULL_HANDLE,&imgIdx);
#ifdef LUDASHI_NATIVE_X11
    if (nativeTrace) nativeMetrics.RecordStage(NativeVulkanMetrics::Acquire, nativeAcquireStart);
#endif
    if (res==VK_ERROR_OUT_OF_DATE_KHR||res==VK_ERROR_SURFACE_LOST_KHR){fbResized.store(true);return;}
    if (res!=VK_SUCCESS&&res!=VK_SUBOPTIMAL_KHR) return;
    if (imgIdx >= swapchainFBs.size() || imgIdx >= swapchainImages.size()) {
        RLOG_E("renderFrame: invalid acquired image index=%u (fb=%zu images=%zu)",
            imgIdx, swapchainFBs.size(), swapchainImages.size());
        return;
    }

#ifdef LUDASHI_NATIVE_X11
    const auto nativeImageWaitStart = nativeTrace ? NativeClock::now() : NativeClock::time_point{};
#endif
    if (imgInFlight.size()!=swapchainImages.size()) imgInFlight.assign(swapchainImages.size(),VK_NULL_HANDLE);
    if (imgInFlight[imgIdx]!=VK_NULL_HANDLE &&
        (!currentFenceWaited || imgInFlight[imgIdx] != inFlightFences[currentFrame])) {
        if (!vk_.GetFenceStatus || vk_.GetFenceStatus(device, imgInFlight[imgIdx]) == VK_NOT_READY)
            vk_.WaitForFences(device,1,&imgInFlight[imgIdx],VK_TRUE,UINT64_MAX);
    }
    imgInFlight[imgIdx]=inFlightFences[currentFrame];
    const int64_t perfWorkStart = perfHint.beginWork();

#ifdef LUDASHI_NATIVE_X11
    if (nativeTrace) nativeMetrics.RecordStage(NativeVulkanMetrics::ImageWait, nativeImageWaitStart);
    const auto nativePrepareStart = nativeTrace ? NativeClock::now() : NativeClock::time_point{};
    // Latch the newest scene after acquire, so no producer buffer is pinned
    // throughout a potentially whole-refresh acquire wait.
    try {
        if (nativeFrameReady) nativeFrameReady(nativeFrameReadyData);
    } catch (...) {
        // Acquire already signaled its semaphore. Recover through the existing
        // swapchain path before another acquire can reuse it after an import error.
        fbResized.store(true);
        swapchainRetryPending.store(true);
        throw;
    }
#endif
    float ox,oy,sx,sy,cw,ch;
    short ptrX,ptrY,curHotX,curHotY,curW,curH; bool curVis;
    VkBuffer curUpload=VK_NULL_HANDLE; bool hasCurUpload=false;
    VkRect2D effectiveScissor{{0,0},swapchainExt};
    struct PendingAHBTransition { AHardwareBuffer* ahb; VkImage image; };
    struct PendingTexTransition { int64_t id; VkImage image; };
    std::vector<PendingAHBTransition> pendingAHB;
    std::vector<PendingTexTransition> pendingTex;

    {
        std::lock_guard<std::mutex> lk(renderMutex);

        // Sample the source count after the native adapter has latched the scene.
        if (useFrameGeneration) {
            generatedCount = std::min({vkr_wfg_plan(wfg, frameGenCapacity(),
                frameGenSourceFrames.load(std::memory_order_relaxed), frameGenRefreshRate),
                frameGenCapacity(), MAX_FRAMEGEN_GENERATIONS});
            if (!vkr_wfg_needs_history(wfg)) useFrameGeneration = false;
        }

        // Pin the draw list before releasing renderMutex: removeWindow may run
        // while commands are recorded but before their submit reaches the GPU.
        pendingFrameSerial=++submittedSerial;

        ox=sceneOffsetX; oy=sceneOffsetY; sx=sceneScaleX; sy=sceneScaleY;
        cw=(float)containerWidth; ch=(float)containerHeight;
        ptrX=(short)pointerX.load(); ptrY=(short)pointerY.load();
        curHotX=cursorHotX; curHotY=cursorHotY;
        curVis=cursorVisible.load();

        if (hasCustomScissor) effectiveScissor = rotateRectLogicalToIdentity(customScissor);

        frameDraws.clear();
        for (auto& re:renderList) {
            auto it=texMap.find(re.id);
            if (it==texMap.end()) continue;
            WinTex& wt=it->second;
            if (wt.ds==VK_NULL_HANDLE) continue;
            DrawEntry de{wt.img,wt.ds,VK_NULL_HANDLE,re.x,re.y,wt.w,wt.h};
            de.isAHB=wt.isAHB;
            if (wt.isAHB) {
                auto cit=ahbImportCache.find(wt.ahb);
                if (cit!=ahbImportCache.end() && cit->second.img==wt.img &&
                    cit->second.needsTransition &&
                    std::none_of(pendingAHB.begin(),pendingAHB.end(),
                        [&](const PendingAHBTransition& p){return p.image==wt.img;})) {
                    de.needsTransition=true;
                    pendingAHB.push_back({wt.ahb,wt.img});
                }
            } else if (wt.needsTransition &&
                std::none_of(pendingTex.begin(),pendingTex.end(),
                    [&](const PendingTexTransition& p){return p.image==wt.img;})) {
                de.needsTransition=true;
                pendingTex.push_back({re.id,wt.img});
            }
            if (wt.dirty && !wt.isAHB && wt.stg!=VK_NULL_HANDLE) { de.upload=wt.stg; wt.dirty=false; }
            else if (wt.isAHB) { wt.dirty=false; }
            frameDraws.push_back(de);
        }

        if (isCursorImageDirty.load() && !cursorPixels.empty()) {
            if (cursorImg==VK_NULL_HANDLE || cursorTexW!=cursorPendingW || cursorTexH!=cursorPendingH) {
                // The shared cursor descriptor and old image view can still be
                // referenced by either frame slot. Resizes are rare; wait only
                // here, never on pointer motion or same-size cursor updates.
                if (cursorImg!=VK_NULL_HANDLE)
                    for (auto& fence:inFlightFences)
                        if (vk_.WaitForFences(device,1,&fence,VK_TRUE,UINT64_MAX)!=VK_SUCCESS)
                            throw std::runtime_error("cursor resize fence wait");
                ensureCursorTex(cursorPendingW,cursorPendingH);
            }
            VkDeviceSize csz=(VkDeviceSize)cursorTexW*cursorTexH*4;
            ensureCursorStaging(csz,currentFrame);
            memcpy(cursorStgP[currentFrame],cursorPixels.data(),(size_t)csz);
            isCursorImageDirty.store(false); hasCurUpload=true; curUpload=cursorStg[currentFrame];
        }
        curW=cursorTexW; curH=cursorTexH;
    }

#ifdef LUDASHI_NATIVE_X11
    if (nativeTrace) nativeMetrics.RecordStage(NativeVulkanMetrics::Prepare, nativePrepareStart);
    const auto nativeRecordStart = nativeTrace ? NativeClock::now() : NativeClock::time_point{};
#endif
    VkCommandBuffer selectedCommand = cmdBufs[currentFrame];
    bool reuseCommand = false;
#ifdef LUDASHI_NATIVE_X11
    // A game may have static CPU-origin desktop/overlay textures behind it.
    // Reuse their read-only GPU commands too, but never cache uploads/transitions.
    const bool cacheLayers = !frameDraws.empty() && frameDraws.size() <= NATIVE_COMMAND_MAX_LAYERS;
    const bool cacheHasAHB = cacheLayers && std::any_of(frameDraws.begin(), frameDraws.end(), [](const auto& d) { return d.isAHB; });
    const bool cacheTexturesReady = cacheLayers && std::all_of(frameDraws.begin(), frameDraws.end(), [](const auto& d) {
        return d.img != VK_NULL_HANDLE && d.ds != VK_NULL_HANDLE && !d.needsTransition && d.upload == VK_NULL_HANDLE;
    });
    const bool cacheEligible = nativeCommandCacheEnabled && !useFrameGeneration && cacheLayers && cacheHasAHB &&
        cacheTexturesReady && !hasCurUpload && (filterMode == 0 || filterMode == 1) && postFXMode == 0 && stretchMode == 0;
    // A secondary scene buffer keeps cursor motion out of the scene cache key.
    // Hidden cursors keep the existing complete-primary replay fast path.
    const bool splitCursor = cacheEligible && curVis && cursorImg != VK_NULL_HANDLE && cursorDS != VK_NULL_HANDLE;
    nativeSceneCommand = VK_NULL_HANDLE;
    nativeSceneReplay = false;
    NativeCommandKey commandKey;
    NativeCommandCache<VkCommandBuffer, MAX_FRAMES_IN_FLIGHT>::Entry* cacheEntry = nullptr;
    if (cacheEligible) {
        commandKey.Add(nativeTextureEpoch); commandKey.Add(imgIdx);
        commandKey.Add(frameDraws.size());
        for (const auto& d : frameDraws) {
            commandKey.Add(d.img); commandKey.Add(d.ds); commandKey.Add(d.isAHB);
            commandKey.Add(d.x); commandKey.Add(d.y); commandKey.Add(d.w); commandKey.Add(d.h);
        }
        commandKey.Add(filterMode);
        commandKey.Add(ox); commandKey.Add(oy); commandKey.Add(sx); commandKey.Add(sy);
        commandKey.Add(cw); commandKey.Add(ch);
        commandKey.Add(effectiveScissor.offset.x); commandKey.Add(effectiveScissor.offset.y);
        commandKey.Add(effectiveScissor.extent.width); commandKey.Add(effectiveScissor.extent.height);
        commandKey.Add(pipeline); commandKey.Add(opaquePipeline); commandKey.Add(renderPass);
        commandKey.Add(nativeNoClearPass); commandKey.Add(swapRB);
        const auto queryPool = nativeTrace ? nativeGpuQueries : VK_NULL_HANDLE;
        commandKey.Add(queryPool);
        const bool drawsCursor = curVis && cursorImg != VK_NULL_HANDLE && cursorDS != VK_NULL_HANDLE;
        commandKey.Add(drawsCursor); commandKey.Add(splitCursor);
        if (drawsCursor && !splitCursor) {
            commandKey.Add(cursorImg); commandKey.Add(cursorDS);
            commandKey.Add(ptrX); commandKey.Add(ptrY); commandKey.Add(curHotX); commandKey.Add(curHotY);
            commandKey.Add(curW); commandKey.Add(curH);
        }
        const auto cached = nativeCommands.Find(currentFrame, commandKey);
        if (cached != VK_NULL_HANDLE) {
            if (splitCursor) { nativeSceneCommand = cached; nativeSceneReplay = true; }
            else { selectedCommand = cached; reuseCommand = true; }
            if (nativeTrace) ++nativeMetrics.cacheHits;
        } else {
            cacheEntry = &nativeCommands.Replace(currentFrame);
            // Vulkan command-buffer level is fixed at allocation. Eviction may
            // reuse a slot previously occupied by the other cursor path.
            if (cacheEntry->command != VK_NULL_HANDLE && cacheEntry->secondary != splitCursor) {
                vk_.FreeCommandBuffers(device, cmdPool, 1, &cacheEntry->command);
                cacheEntry->command = VK_NULL_HANDLE;
            }
            if (cacheEntry->command == VK_NULL_HANDLE) {
                cacheEntry->secondary = splitCursor;
                VkCommandBufferAllocateInfo allocation{};
                allocation.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
                allocation.commandPool = cmdPool; allocation.level = splitCursor ? VK_COMMAND_BUFFER_LEVEL_SECONDARY : VK_COMMAND_BUFFER_LEVEL_PRIMARY;
                allocation.commandBufferCount = 1;
                if (vk_.AllocateCommandBuffers(device, &allocation, &cacheEntry->command) != VK_SUCCESS) {
                    cacheEntry->command = VK_NULL_HANDLE;
                    cacheEntry = nullptr; // Allocation failure retains the general path.
                }
            }
            if (cacheEntry) {
                if (splitCursor) nativeSceneCommand = cacheEntry->command;
                else selectedCommand = cacheEntry->command;
            }
            if (nativeTrace) ++nativeMetrics.cacheMisses;
        }
    } else if (nativeTrace) {
        ++nativeMetrics.cacheBypass;
        nativeMetrics.bypassLayers += !cacheLayers;
        nativeMetrics.bypassUploads += hasCurUpload || std::any_of(frameDraws.begin(), frameDraws.end(), [](const auto& d) { return d.upload != VK_NULL_HANDLE; });
        nativeMetrics.bypassTransitions += std::any_of(frameDraws.begin(), frameDraws.end(), [](const auto& d) { return d.needsTransition; });
        nativeMetrics.bypassNonAHB += !std::any_of(frameDraws.begin(), frameDraws.end(), [](const auto& d) { return d.isAHB; });
        nativeMetrics.bypassEffects += useFrameGeneration || (filterMode != 0 && filterMode != 1) || postFXMode != 0 || stretchMode != 0;
    }
#endif
    if (!reuseCommand) {
#ifdef LUDASHI_NATIVE_X11
        vk_.ResetCommandBuffer(selectedCommand, 0);
#endif
        recordCmdBuf(selectedCommand,imgIdx,frameDraws,
            frameAhbTransitions,framePreUpload,framePostUpload,
            curUpload,hasCurUpload,
            ox,oy,sx,sy,cw,ch,ptrX,ptrY,curHotX,curHotY,curW,curH,curVis,
            effectiveScissor, generatedCount, useFrameGeneration);
#ifdef LUDASHI_NATIVE_X11
        if (cacheEntry) { cacheEntry->key = commandKey; cacheEntry->valid = true; }
#endif
    }
#ifdef LUDASHI_NATIVE_X11
    if (nativeTrace) nativeMetrics.RecordStage(NativeVulkanMetrics::Record, nativeRecordStart);
#endif

    VkSemaphore wSem[]={imgAvailSems[currentFrame]};
    VkSemaphore sSem[]={useFrameGeneration ? frameGenRenderDoneSems[imgIdx] : renderDoneSems[imgIdx]};
    VkPipelineStageFlags waitStage=VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    if (useFrameGeneration) {
        waitStage=VK_PIPELINE_STAGE_TRANSFER_BIT;
        if (frameGenSwapchainStorage) waitStage|=VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT;
    }
    VkPipelineStageFlags wStage[]={waitStage};
    VkSubmitInfo si{}; si.sType=VK_STRUCTURE_TYPE_SUBMIT_INFO;
    si.waitSemaphoreCount=1; si.pWaitSemaphores=wSem; si.pWaitDstStageMask=wStage;
    si.commandBufferCount=1; si.pCommandBuffers=&selectedCommand;
    si.signalSemaphoreCount=1; si.pSignalSemaphores=sSem;

    vk_.ResetFences(device,1,&inFlightFences[currentFrame]);
#ifdef LUDASHI_NATIVE_X11
    const auto nativeSubmitStart = nativeTrace ? NativeClock::now() : NativeClock::time_point{};
#endif
    const VkResult submitResult = vk_.QueueSubmit(graphicsQueue,1,&si,inFlightFences[currentFrame]);
#ifdef LUDASHI_NATIVE_X11
    if (nativeTrace) nativeMetrics.RecordStage(NativeVulkanMetrics::Submit, nativeSubmitStart);
#endif
    if (submitResult!=VK_SUCCESS) {
        { std::lock_guard<std::mutex> lk(renderMutex);
          pendingFrameSerial=0;
          if (hasCurUpload) isCursorImageDirty.store(true);
        }
        vk_.DestroyFence(device,inFlightFences[currentFrame],nullptr);
        VkFenceCreateInfo fi{}; fi.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO; fi.flags=VK_FENCE_CREATE_SIGNALED_BIT;
        vk_.CreateFence(device,&fi,nullptr,&inFlightFences[currentFrame]);
        fbResized.store(true);
        swapchainRetryPending.store(true);
        return;
    }
#ifdef LUDASHI_NATIVE_X11
    nativeGpuPending[currentFrame] = nativeTrace && nativeGpuQueries != VK_NULL_HANDLE;
#endif
    {
        std::lock_guard<std::mutex> lk(renderMutex);
        slotSerial[currentFrame]=pendingFrameSerial;
        pendingFrameSerial=0;
        for (const auto& p:pendingAHB) {
            auto it=ahbImportCache.find(p.ahb);
            if (it!=ahbImportCache.end() && it->second.img==p.image)
                it->second.needsTransition=false;
        }
        for (const auto& p:pendingTex) {
            auto it=texMap.find(p.id);
            if (it!=texMap.end() && it->second.img==p.image)
                it->second.needsTransition=false;
        }
    }
    VkSwapchainKHR scs[]={swapchain};
    VkPresentInfoKHR pi{}; pi.sType=VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;
    pi.waitSemaphoreCount=1; pi.pWaitSemaphores=sSem; pi.swapchainCount=1; pi.pSwapchains=scs; pi.pImageIndices=&imgIdx;

#ifdef LUDASHI_NATIVE_X11
    const auto nativePresentStart = nativeTrace ? NativeClock::now() : NativeClock::time_point{};
#endif
    res = vk_.QueuePresentKHR(graphicsQueue, &pi);
#ifdef LUDASHI_NATIVE_X11
    if (nativeTrace) {
        nativeMetrics.RecordStage(NativeVulkanMetrics::Present, nativePresentStart);
        ++nativeMetrics.frames;
        reportNativeMetrics();
    }
#endif

    bool recreateSwapchain = res==VK_ERROR_OUT_OF_DATE_KHR || res==VK_ERROR_SURFACE_LOST_KHR || res==VK_SUBOPTIMAL_KHR;
    const bool firstPresented = res==VK_SUCCESS || res==VK_SUBOPTIMAL_KHR;
    if (firstPresented)
        perfHint.reportWork(perfWorkStart, perfTargetNs);
    if (useFrameGeneration && generatedCount > 0 && firstPresented)
        frameGenGeneratedFrames.fetch_add(1, std::memory_order_relaxed);
    auto presentImage = [&](uint32_t index, VkSemaphore semaphore) -> bool {
        VkPresentInfoKHR pi{}; pi.sType=VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;
        pi.waitSemaphoreCount=1; pi.pWaitSemaphores=&semaphore;
        pi.swapchainCount=1; pi.pSwapchains=&swapchain; pi.pImageIndices=&index;
        const VkResult result=vk_.QueuePresentKHR(graphicsQueue,&pi);
        if (result==VK_ERROR_OUT_OF_DATE_KHR || result==VK_ERROR_SURFACE_LOST_KHR || result==VK_SUBOPTIMAL_KHR)
            recreateSwapchain=true;
        const bool queued=result==VK_SUCCESS || result==VK_SUBOPTIMAL_KHR;
        return queued;
    };
    // Some Android WSI implementations expose several swapchain images but
    // permit only one image to be dequeued at a time.  Present each output
    // before acquiring the next one.  With storage-capable swapchains,
    // interpolated outputs are generated directly into the acquired image;
    // the final output is the real frame and needs only one image copy.
    if (useFrameGeneration && generatedCount > 0 && firstPresented &&
        !recreateSwapchain) {
        for (uint32_t output = 1; output <= generatedCount; ++output) {
            const uint32_t slot = output - 1;
            if (!vk_.GetFenceStatus ||
                vk_.GetFenceStatus(device, inFlightFences[currentFrame]) == VK_NOT_READY) {
                vk_.WaitForFences(device, 1, &inFlightFences[currentFrame],
                                  VK_TRUE, UINT64_MAX);
            }

            uint32_t nextIndex = 0;
            const VkResult acquireResult = vk_.AcquireNextImageKHR(
                device, swapchain, UINT64_MAX,
                frameGenAcquireSems[currentFrame][slot], VK_NULL_HANDLE, &nextIndex);
            if (acquireResult == VK_ERROR_OUT_OF_DATE_KHR ||
                acquireResult == VK_ERROR_SURFACE_LOST_KHR) {
                recreateSwapchain = true;
                break;
            }
            if ((acquireResult != VK_SUCCESS && acquireResult != VK_SUBOPTIMAL_KHR) ||
                nextIndex >= swapchainImages.size()) {
                FGLOG_E("Frame generation sequential acquire %u/%u failed: %d index=%u",
                       output, generatedCount, (int)acquireResult, nextIndex);
                recreateSwapchain = true;
                break;
            }

            VkFence imageFence = imgInFlight[nextIndex];
            if (imageFence != VK_NULL_HANDLE &&
                imageFence != inFlightFences[currentFrame] &&
                (!vk_.GetFenceStatus || vk_.GetFenceStatus(device, imageFence) == VK_NOT_READY)) {
                vk_.WaitForFences(device, 1, &imageFence, VK_TRUE, UINT64_MAX);
            }

            VkCommandBuffer presentCmd = frameGenPresentCmdBufs[currentFrame][slot];
            vk_.ResetCommandBuffer(presentCmd, 0);
            recordFrameGenOutputCmd(presentCmd, output, generatedCount, nextIndex);

            VkPipelineStageFlags waitStage =
                frameGenSwapchainStorage && output < generatedCount
                    ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT
                    : VK_PIPELINE_STAGE_TRANSFER_BIT;
            VkSemaphore waitSemaphore = frameGenAcquireSems[currentFrame][slot];
            VkSemaphore signalSemaphore = frameGenRenderDoneSems[nextIndex];
            VkSubmitInfo presentSubmit{};
            presentSubmit.sType = VK_STRUCTURE_TYPE_SUBMIT_INFO;
            presentSubmit.waitSemaphoreCount = 1;
            presentSubmit.pWaitSemaphores = &waitSemaphore;
            presentSubmit.pWaitDstStageMask = &waitStage;
            presentSubmit.commandBufferCount = 1;
            presentSubmit.pCommandBuffers = &presentCmd;
            presentSubmit.signalSemaphoreCount = 1;
            presentSubmit.pSignalSemaphores = &signalSemaphore;

            vk_.ResetFences(device, 1, &inFlightFences[currentFrame]);
            imgInFlight[nextIndex] = inFlightFences[currentFrame];
            if (vk_.QueueSubmit(graphicsQueue, 1, &presentSubmit,
                                inFlightFences[currentFrame]) != VK_SUCCESS) {
                vk_.DestroyFence(device, inFlightFences[currentFrame], nullptr);
                VkFenceCreateInfo fi{}; fi.sType=VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
                fi.flags=VK_FENCE_CREATE_SIGNALED_BIT;
                vk_.CreateFence(device, &fi, nullptr, &inFlightFences[currentFrame]);
                fbResized.store(true);
                swapchainRetryPending.store(true);
                return;
            }
            const bool outputPresented = presentImage(nextIndex, signalSemaphore);
            if (output < generatedCount && outputPresented)
                frameGenGeneratedFrames.fetch_add(1, std::memory_order_relaxed);
            if (!outputPresented || recreateSwapchain) break;
        }
    }

    if (recreateSwapchain) fbResized.store(true);
    currentFrame=(currentFrame+1)%MAX_FRAMES_IN_FLIGHT;
}

void VulkanRendererContext::onSurfaceResized(int w, int h) {
    std::lock_guard<std::mutex> lk(renderMutex);
    if (w==0||h==0) return;
    surfaceWidth=w; surfaceHeight=h; fbResized.store(true);
}

void VulkanRendererContext::detachSurface() {
    perfHint.close();
    surfaceDetached.store(true, std::memory_order_release);
    { std::unique_lock<std::shared_mutex> frameLock(frameMutex); }
    vk_.DeviceWaitIdle(device);
    cleanupSwapchain();
    if (surface != VK_NULL_HANDLE) {
        vk_.DestroySurfaceKHR(instance, surface, nullptr);
        surface = VK_NULL_HANDLE;
    }
    if (window) { ANativeWindow_release(window); window = nullptr; }
}

bool VulkanRendererContext::reattachSurface(ANativeWindow* newWindow) {
    if (window) { ANativeWindow_release(window); window = nullptr; }
    window = newWindow;
    VkAndroidSurfaceCreateInfoKHR ci{};
    ci.sType  = VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR;
    ci.window = window;
    if (vk_.CreateAndroidSurfaceKHR(instance, &ci, nullptr, &surface) != VK_SUCCESS) {
        __android_log_print(ANDROID_LOG_ERROR, "Winlator_Renderer", "reattachSurface: CreateAndroidSurface failed");
        ANativeWindow_release(window); window = nullptr;
        return false;
    }
    {
        std::unique_lock<std::shared_mutex> frameLock(frameMutex);
        try {
            createSwapchain();
            createFramebuffers();
            createCmdBufs();
            imgInFlight.assign(swapchainImages.size(), VK_NULL_HANDLE);
        } catch (...) {
            __android_log_print(ANDROID_LOG_ERROR, "Winlator_Renderer", "reattachSurface: swapchain recreate failed");
            return false;
        }

        surfaceWidth  = ANativeWindow_getWidth(window);
        surfaceHeight = ANativeWindow_getHeight(window);
        swapchainRetryPending.store(false);
        surfaceDetached.store(false, std::memory_order_release);
    }
    __android_log_print(ANDROID_LOG_DEBUG, "Winlator_Renderer", "reattachSurface: OK");
    return true;
}

void VulkanRendererContext::setTransform(float ox, float oy, float sx, float sy) {
    std::lock_guard<std::mutex> lk(renderMutex);
    sceneOffsetX=ox;sceneOffsetY=oy;sceneScaleX=sx;sceneScaleY=sy;
}

void VulkanRendererContext::setCursorVisible(bool v) {
    cursorVisible.store(v);
}

void VulkanRendererContext::updateCursorImage(void* px, short w, short h, short stride, short hotX, short hotY) {
    if (!px||w<=0||h<=0) return;
    std::lock_guard<std::mutex> lk(renderMutex);
    cursorPixels.resize((size_t)w*h);
    const size_t srcStrideBytes=(size_t)std::max((int)stride,(int)w)*4;
    const size_t rowBytes=(size_t)w*4;
    const uint8_t* src=static_cast<const uint8_t*>(px);
    uint8_t* dst=reinterpret_cast<uint8_t*>(cursorPixels.data());
    for (int y=0;y<h;y++) memcpy(dst+(size_t)y*rowBytes,src+(size_t)y*srcStrideBytes,rowBytes);
    cursorPendingW=w; cursorPendingH=h;
    cursorHotX=hotX; cursorHotY=hotY;
    isCursorImageDirty.store(true);
}

void VulkanRendererContext::updateWindowContent(int64_t id, void* px, short w, short h, short stride, int, int) {
    if (!px||w<=0||h<=0) return;
    void* mapped=nullptr;
    {
        std::lock_guard<std::mutex> lk(renderMutex);
        WinTex& wt=texMap[id];
        if (wt.isAHB) wt={}; // The cached AHB owns the borrowed image.
        if (wt.img==VK_NULL_HANDLE || wt.w!=w || wt.h!=h) {
            if (wt.img!=VK_NULL_HANDLE) destroyWinTex(wt);
            if (!createWinTexResources(wt,w,h)) { texMap.erase(id); return; }
        }
        mapped=wt.mapped;
    }
    if (!mapped) return;
    const size_t dstPitch=(size_t)w*4;
    const int32_t srcStride=stride>0?stride:w;
    uint32_t* src2=static_cast<uint32_t*>(px);
    uint8_t*  dst2=static_cast<uint8_t*>(mapped);
    for (int row=0;row<h;++row)
        memcpy(dst2+(size_t)row*dstPitch, &src2[(size_t)row*srcStride], (size_t)w*4);
    {
        std::lock_guard<std::mutex> lk(renderMutex);
        auto it=texMap.find(id);
        if (it!=texMap.end()) it->second.dirty=true;
    }
}

void VulkanRendererContext::updateWindowContentAHB(int64_t id, AHardwareBuffer* ahb, short, short, int, int) {
    if (!ahb) return;
    std::lock_guard<std::mutex> lk(renderMutex);
    auto cit = ahbImportCache.find(ahb);
    if (cit == ahbImportCache.end()) {
        WinTex tmp{};
        if (!importAHBToWinTex(tmp, ahb)) {
            RLOG_E("updateWindowContentAHB: import failed for id=%" PRId64, id);
            return;
        }
        AHardwareBuffer_acquire(ahb);
        ahbImportCache[ahb] = tmp;
        windowAhbs[id].push_back(ahb);
        cit = ahbImportCache.find(ahb);
        RLOG("updateWindowContentAHB: imported new AHB %p img=%p for id=%" PRId64 " (%dx%d)",
            (void*)ahb, (void*)tmp.img, id, tmp.w, tmp.h);
    }
    WinTex& src = cit->second;
    WinTex& wt  = texMap[id];
    if (!wt.isAHB && wt.img!=VK_NULL_HANDLE) destroyWinTex(wt);
    wt.img  = src.img; wt.mem  = src.mem; wt.view = src.view; wt.ds   = src.ds;
    wt.isAHB = true; wt.ahb  = ahb; wt.w = src.w; wt.h = src.h;
    wt.needsTransition = false; // The first-use layout belongs to the cached VkImage.
}

void VulkanRendererContext::removeWindow(int64_t id) {
    std::lock_guard<std::mutex> lk(renderMutex);
    auto it = texMap.find(id);
    if (it != texMap.end()) {
        if (!it->second.isAHB) destroyWinTex(it->second);
        else it->second = {};
        texMap.erase(it);
    }
    auto wit = windowAhbs.find(id);
    if (wit != windowAhbs.end()) {
        for (AHardwareBuffer* ahb : wit->second) {
            auto cit = ahbImportCache.find(ahb);
            if (cit != ahbImportCache.end()) {
                WinTex deferred = cit->second; deferred.isAHB = false;
                deleteQueue.push_back({deferred, pendingFrameSerial ? pendingFrameSerial : submittedSerial, ahb});
                retirePending.store(true, std::memory_order_release);
                ahbImportCache.erase(cit);
            }
        }
        windowAhbs.erase(wit);
    }
    renderList.erase(std::remove_if(renderList.begin(),renderList.end(),
        [id](const RenderEntry& e){return e.id==id;}),renderList.end());
}

void VulkanRendererContext::setFilterMode(int mode) {
    if (mode < 0 || mode > 6) mode = 2;
    if (filterMode == mode) return;
    try {
        if (mode == 2) createSgsrPipeline();
        if (mode == 3) createSgsrPlusPipeline();
        if (mode == 4 && lanczosPipeline == VK_NULL_HANDLE) createLanczosPipeline();
        if (mode == 5) createPostFXPipeline();
        if (mode == 6) createSgsrHqPipeline();
    } catch (const std::exception& error) {
        RLOG_E("Vulkan filter %d could not be created: %s", mode, error.what());
    }
    const bool samplerChanged = (filterMode == 1) != (mode == 1);
    filterMode = mode;
    if (!samplerChanged) return;
    vk_.DeviceWaitIdle(device);
#ifdef LUDASHI_NATIVE_X11
    // Updating a descriptor without UPDATE_AFTER_BIND invalidates recordings
    // that used it, even after their submissions have finished.
    ++nativeTextureEpoch;
#endif
    if (sampler!=VK_NULL_HANDLE){vk_.DestroySampler(device,sampler,nullptr);sampler=VK_NULL_HANDLE;}
    createSampler();
    auto updateDS=[&](VkDescriptorSet ds, VkImageView view){
        if(ds==VK_NULL_HANDLE||view==VK_NULL_HANDLE) return;
        VkDescriptorImageInfo dii{}; dii.imageLayout=VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
        dii.imageView=view; dii.sampler=sampler;
        VkWriteDescriptorSet wr{}; wr.sType=VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        wr.dstSet=ds; wr.dstBinding=0; wr.descriptorType=VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        wr.descriptorCount=1; wr.pImageInfo=&dii;
        vk_.UpdateDescriptorSets(device,1,&wr,0,nullptr);
    };
    for (auto& [id,wt]:texMap) updateDS(wt.ds, wt.view);
    for (auto& [ahb,wt]:ahbImportCache) updateDS(wt.ds, wt.view);
    if (cursorDS!=VK_NULL_HANDLE&&cursorView!=VK_NULL_HANDLE) updateDS(cursorDS, cursorView);
}

void VulkanRendererContext::setStretchMode(int mode) {
    RLOG("setStretchMode: %d -> %d", stretchMode, mode);
    if (stretchMode == mode) return;
    stretchMode = mode;
    if (mode == 1 && stretchPipeline == VK_NULL_HANDLE) createStretchPipeline();
}

void VulkanRendererContext::setSwapRB(bool enabled) {
    if (swapRB == enabled) return;
    swapRB = enabled;
    RLOG("setSwapRB: %d", (int)swapRB);
}

void VulkanRendererContext::setPresentMode(VkPresentModeKHR mode) {
    bool supported = false;
    for (auto pm : availablePresentModes) if (pm == mode) { supported = true; break; }
    VkPresentModeKHR target = supported ? mode : VK_PRESENT_MODE_FIFO_KHR;
    RLOG("setPresentMode: requested=%d supported=%d -> applying=%d",(int)mode,(int)supported,(int)target);
    if (requestedPresentMode==target) { RLOG("setPresentMode: already set, skipping"); return; }
    requestedPresentMode=target;
    fbResized.store(true);
}

void VulkanRendererContext::configureFrameGeneration(bool enabled,
                                                       int multiplier, int targetRate,
                                                       int flowScalePercent,
                                                       float refreshRate) {
    const uint32_t newMultiplier = static_cast<uint32_t>(std::clamp(multiplier, 2, 4));
    const uint32_t newTargetRate = static_cast<uint32_t>(std::max(targetRate, 0));
    const float newFlowScale = static_cast<float>(
        std::clamp(flowScalePercent, 25, 100)) / 100.0f;
    const float newRefreshRate = refreshRate > 0.0f ? refreshRate : 0.0f;

    std::unique_lock<std::shared_mutex> frameLock(frameMutex);
    std::lock_guard<std::mutex> renderLock(renderMutex);

    const uint32_t oldExtra = desiredFrameGenGenerations();
    const bool requestChanged = frameGenRequested != enabled;
    const bool settingsChanged = frameGenMultiplier != newMultiplier ||
        frameGenTargetRate != newTargetRate || frameGenFlowScale != newFlowScale ||
        frameGenRefreshRate != newRefreshRate;

    frameGenRequested = enabled;
    frameGenMultiplier = newMultiplier;
    frameGenTargetRate = newTargetRate;
    frameGenFlowScale = newFlowScale;
    frameGenRefreshRate = newRefreshRate;
    const bool topologyChanged = requestChanged ||
        (enabled && oldExtra != desiredFrameGenGenerations());

    if (!requestChanged && !settingsChanged) return;
    // Disabled settings are only pending CPU state; no GPU drain or repaint.
    if ((!enabled && !requestChanged) || device == VK_NULL_HANDLE) return;

    vk_.DeviceWaitIdle(device);
    if (!enabled) destroyFrameGeneration();

    if (topologyChanged && swapchain != VK_NULL_HANDLE) {
        cleanupSwapchain();
        try {
            createSwapchain();
            createFramebuffers();
            createCmdBufs();
            imgInFlight.assign(swapchainImages.size(), VK_NULL_HANDLE);
            if (enabled && !frameGenerationActive())
                throw std::runtime_error("frame generation resources");
            fbResized.store(false);
        } catch (const std::exception& error) {
            FGLOG_E("Frame generation: swapchain rebuild failed while applying settings: %s; "
                    "restoring direct renderer", error.what());
            frameGenRequested = false;
            destroyFrameGeneration();
            cleanupSwapchain();
            try {
                createSwapchain();
                createFramebuffers();
                createCmdBufs();
                imgInFlight.assign(swapchainImages.size(), VK_NULL_HANDLE);
                fbResized.store(false);
            } catch (const std::exception& fallbackError) {
                RLOG_E("Direct renderer swapchain restore failed: %s", fallbackError.what());
                fbResized.store(true);
            }
        }
    } else if (enabled && swapchain != VK_NULL_HANDLE) {
        if (!ensureFrameGenerationResources()) {
            FGLOG_E("Frame generation: unable to apply settings");
            frameGenRequested = false;
            destroyFrameGeneration();
            cleanupSwapchain();
            try {
                createSwapchain();
                createFramebuffers();
                createCmdBufs();
                imgInFlight.assign(swapchainImages.size(), VK_NULL_HANDLE);
                fbResized.store(false);
            } catch (const std::exception& fallbackError) {
                RLOG_E("Direct renderer swapchain restore failed: %s", fallbackError.what());
                fbResized.store(true);
            }
        }
    }
}

void VulkanRendererContext::setFrameGenerationSourceCount(uint64_t count) {
    frameGenSourceFrames.store(count, std::memory_order_relaxed);
}

bool VulkanRendererContext::isFrameGenerationSupported() const {
    return frameGenerationDeviceSupported() && frameGenSurfaceSupported;
}

bool VulkanRendererContext::isFrameGenerationEnabled() const {
    return frameGenerationActive();
}

uint64_t VulkanRendererContext::getGeneratedFrameCount() const {
    return frameGenGeneratedFrames.load(std::memory_order_relaxed);
}

void VulkanRendererContext::setCustomScissor(int x, int y, int w, int h) {
    std::lock_guard<std::mutex> lk(renderMutex);
    customScissor  = {{x, y}, {(uint32_t)std::max(0, w), (uint32_t)std::max(0, h)}};
    hasCustomScissor = true;
}

void VulkanRendererContext::clearCustomScissor() {
    std::lock_guard<std::mutex> lk(renderMutex);
    hasCustomScissor = false;
}

#pragma GCC diagnostic pop
