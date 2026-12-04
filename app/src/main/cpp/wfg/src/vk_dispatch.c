#include "vk_dispatch.h"

#include <android/log.h>
#include <string.h>

#define LOG_TAG "WfgVkDispatch"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

WfgVkDispatch wfg_vkd;

static VkInstance wfg_vkd_owner_instance;

static bool wfg_vkd_load_instance(VkInstance instance) {
    if (!wfg_vkd.GetInstanceProcAddr || instance == VK_NULL_HANDLE) return false;

    // Device entry points resolve via vkGetInstanceProcAddr too — the loader trampolines.
    // See vk_dispatch.h for the rationale.
    #define LOAD(name) \
        wfg_vkd.name = (PFN_vk##name)wfg_vkd.GetInstanceProcAddr(instance, "vk" #name)

    // Instance / physical-device
    LOAD(DestroyInstance);
    LOAD(EnumeratePhysicalDevices);
    LOAD(GetPhysicalDeviceProperties);
    LOAD(GetPhysicalDeviceMemoryProperties);
    LOAD(GetPhysicalDeviceFeatures2);
    LOAD(GetPhysicalDeviceQueueFamilyProperties);
    LOAD(GetPhysicalDeviceFormatProperties);
    LOAD(GetPhysicalDeviceImageFormatProperties);
    LOAD(GetPhysicalDeviceSurfaceCapabilitiesKHR);
    LOAD(GetPhysicalDeviceSurfaceFormatsKHR);
    LOAD(GetPhysicalDeviceSurfacePresentModesKHR);
    LOAD(GetPhysicalDeviceSurfaceSupportKHR);
    LOAD(CreateAndroidSurfaceKHR);
    LOAD(DestroySurfaceKHR);
    LOAD(CreateDevice);
    LOAD(EnumerateDeviceExtensionProperties);
    LOAD(CreateDebugUtilsMessengerEXT);
    LOAD(DestroyDebugUtilsMessengerEXT);

    // Device
    LOAD(GetDeviceProcAddr);
    LOAD(DestroyDevice);
    LOAD(GetDeviceQueue);
    LOAD(DeviceWaitIdle);

    // Memory
    LOAD(AllocateMemory);
    LOAD(FreeMemory);
    LOAD(MapMemory);
    LOAD(UnmapMemory);
    LOAD(FlushMappedMemoryRanges);
    LOAD(InvalidateMappedMemoryRanges);
    LOAD(GetAndroidHardwareBufferPropertiesANDROID);

    // Buffer
    LOAD(CreateBuffer);
    LOAD(DestroyBuffer);
    LOAD(BindBufferMemory);
    LOAD(GetBufferMemoryRequirements);

    // Image / image view
    LOAD(CreateImage);
    LOAD(DestroyImage);
    LOAD(BindImageMemory);
    LOAD(GetImageMemoryRequirements);
    LOAD(CreateImageView);
    LOAD(DestroyImageView);

    // Sampler / YCbCr
    LOAD(CreateSampler);
    LOAD(DestroySampler);
    LOAD(CreateSamplerYcbcrConversion);
    LOAD(DestroySamplerYcbcrConversion);
    LOAD(CreateSamplerYcbcrConversionKHR);
    LOAD(DestroySamplerYcbcrConversionKHR);

    // Descriptors
    LOAD(CreateDescriptorSetLayout);
    LOAD(DestroyDescriptorSetLayout);
    LOAD(CreateDescriptorPool);
    LOAD(DestroyDescriptorPool);
    LOAD(AllocateDescriptorSets);
    LOAD(FreeDescriptorSets);
    LOAD(UpdateDescriptorSets);

    // Pipeline
    LOAD(CreatePipelineLayout);
    LOAD(DestroyPipelineLayout);
    LOAD(CreateGraphicsPipelines);
    LOAD(CreateComputePipelines);
    LOAD(DestroyPipeline);
    LOAD(CreateShaderModule);
    LOAD(DestroyShaderModule);

    // RenderPass / Framebuffer
    LOAD(CreateRenderPass);
    LOAD(DestroyRenderPass);
    LOAD(CreateFramebuffer);
    LOAD(DestroyFramebuffer);

    // Sync
    LOAD(CreateFence);
    LOAD(DestroyFence);
    LOAD(ResetFences);
    LOAD(WaitForFences);
    LOAD(CreateSemaphore);
    LOAD(DestroySemaphore);

    // Commands
    LOAD(CreateCommandPool);
    LOAD(DestroyCommandPool);
    LOAD(ResetCommandPool);
    LOAD(AllocateCommandBuffers);
    LOAD(FreeCommandBuffers);
    LOAD(BeginCommandBuffer);
    LOAD(EndCommandBuffer);
    LOAD(ResetCommandBuffer);
    LOAD(CmdBeginRenderPass);
    LOAD(CmdEndRenderPass);
    LOAD(CmdBindPipeline);
    LOAD(CmdBindDescriptorSets);
    LOAD(CmdBindVertexBuffers);
    LOAD(CmdPushConstants);
    LOAD(CmdSetViewport);
    LOAD(CmdSetScissor);
    LOAD(CmdDraw);
    LOAD(CmdPipelineBarrier);
    LOAD(CmdCopyBufferToImage);
    LOAD(CmdBlitImage);
    LOAD(CmdCopyImage);
    LOAD(CmdDispatch);

    // Queue
    LOAD(QueueSubmit);
    LOAD(QueueWaitIdle);
    LOAD(QueuePresentKHR);

    // Swapchain
    LOAD(CreateSwapchainKHR);
    LOAD(DestroySwapchainKHR);
    LOAD(GetSwapchainImagesKHR);
    LOAD(AcquireNextImageKHR);

    #undef LOAD

    if (!wfg_vkd.DestroyInstance || !wfg_vkd.EnumeratePhysicalDevices || !wfg_vkd.CreateDevice) {
        LOGE("wfg_vkd_load_instance: required core entry points missing");
        return false;
    }
    wfg_vkd_owner_instance = instance;
    return true;
}

bool wfg_vkd_bind_proc(PFN_vkGetInstanceProcAddr gipa, VkInstance instance) {
    if (!gipa || instance == VK_NULL_HANDLE) return false;
    if (wfg_vkd.GetInstanceProcAddr == gipa && wfg_vkd_owner_instance == instance) return true;

    memset(&wfg_vkd, 0, sizeof(wfg_vkd));
    wfg_vkd_owner_instance = VK_NULL_HANDLE;
    wfg_vkd.GetInstanceProcAddr = gipa;
    return wfg_vkd_load_instance(instance);
}
