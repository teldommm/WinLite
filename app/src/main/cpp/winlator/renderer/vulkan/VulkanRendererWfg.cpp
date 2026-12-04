#include "VulkanRendererContext.h"
#include "wfg/vkr_wfg.h"

void VulkanRendererContext::processFrameGeneration(VkCommandBuffer cb, VkImage source,
                                                    uint32_t generatedCount) {
    vkr_wfg_process(wfg, cb, source, swapchainExt.width, swapchainExt.height, generatedCount);
}

void VulkanRendererContext::generateFrameGeneration(VkCommandBuffer cb, uint32_t generation,
                                                     uint32_t, VkImage image, VkImageView view) {
    vkr_wfg_generate_into(wfg, cb, generation, image, view, swapchainExt.width, swapchainExt.height);
}
