#ifdef ANDROID

#include "storm_vk_internal.hpp"
#include "storm_vk_shaders.hpp"
#include "storm_vk_present_spv.h"

namespace storm {

bool VkFuncs::load_instance(VkInstance inst) {
    auto g = [&](auto& fn, const char* name) {
        auto p = reinterpret_cast<std::decay_t<decltype(fn)>>(getInstanceProcAddr(inst, name));
        if (!p && !using_direct_icd && lib) {
            p = reinterpret_cast<std::decay_t<decltype(fn)>>(dlsym(lib, name));
        }
        fn = p;
    };
    g(getDeviceProcAddr, "vkGetDeviceProcAddr");
    g(destroyInstance, "vkDestroyInstance");
    g(enumeratePhysicalDevices, "vkEnumeratePhysicalDevices");
    g(enumerateDeviceExtensionProperties, "vkEnumerateDeviceExtensionProperties");
    g(getPhysicalDeviceProperties, "vkGetPhysicalDeviceProperties");
    g(getPhysicalDeviceProperties2, "vkGetPhysicalDeviceProperties2");
    g(getPhysicalDeviceMemoryProperties, "vkGetPhysicalDeviceMemoryProperties");
    g(getPhysicalDeviceQueueFamilyProperties, "vkGetPhysicalDeviceQueueFamilyProperties");
    g(createDevice, "vkCreateDevice");
    g(destroyDevice, "vkDestroyDevice");
    g(getDeviceQueue, "vkGetDeviceQueue");
    g(deviceWaitIdle, "vkDeviceWaitIdle");
    g(createAndroidSurfaceKHR, "vkCreateAndroidSurfaceKHR");
    g(destroySurfaceKHR, "vkDestroySurfaceKHR");
    g(getPhysicalDeviceSurfaceSupportKHR, "vkGetPhysicalDeviceSurfaceSupportKHR");
    g(getPhysicalDeviceSurfaceCapabilitiesKHR, "vkGetPhysicalDeviceSurfaceCapabilitiesKHR");
    g(getPhysicalDeviceSurfaceFormatsKHR, "vkGetPhysicalDeviceSurfaceFormatsKHR");
    g(getPhysicalDeviceSurfacePresentModesKHR, "vkGetPhysicalDeviceSurfacePresentModesKHR");
    g(createSwapchainKHR, "vkCreateSwapchainKHR");
    g(destroySwapchainKHR, "vkDestroySwapchainKHR");
    g(getSwapchainImagesKHR, "vkGetSwapchainImagesKHR");
    g(acquireNextImageKHR, "vkAcquireNextImageKHR");
    g(queuePresentKHR, "vkQueuePresentKHR");
    g(createCommandPool, "vkCreateCommandPool");
    g(destroyCommandPool, "vkDestroyCommandPool");
    g(allocateCommandBuffers, "vkAllocateCommandBuffers");
    g(resetCommandBuffer, "vkResetCommandBuffer");
    g(beginCommandBuffer, "vkBeginCommandBuffer");
    g(endCommandBuffer, "vkEndCommandBuffer");
    g(queueSubmit, "vkQueueSubmit");
    g(createSemaphore, "vkCreateSemaphore");
    g(destroySemaphore, "vkDestroySemaphore");
    g(createFence, "vkCreateFence");
    g(destroyFence, "vkDestroyFence");
    g(waitForFences, "vkWaitForFences");
    g(resetFences, "vkResetFences");
    g(createBuffer, "vkCreateBuffer");
    g(destroyBuffer, "vkDestroyBuffer");
    g(getBufferMemoryRequirements, "vkGetBufferMemoryRequirements");
    g(bindBufferMemory, "vkBindBufferMemory");
    g(createImage, "vkCreateImage");
    g(destroyImage, "vkDestroyImage");
    g(getImageMemoryRequirements, "vkGetImageMemoryRequirements");
    g(bindImageMemory, "vkBindImageMemory");
    g(createImageView, "vkCreateImageView");
    g(destroyImageView, "vkDestroyImageView");
    g(createFramebuffer, "vkCreateFramebuffer");
    g(destroyFramebuffer, "vkDestroyFramebuffer");
    g(createRenderPass, "vkCreateRenderPass");
    g(destroyRenderPass, "vkDestroyRenderPass");
    g(createSampler, "vkCreateSampler");
    g(destroySampler, "vkDestroySampler");
    g(createShaderModule, "vkCreateShaderModule");
    g(destroyShaderModule, "vkDestroyShaderModule");
    g(createDescriptorSetLayout, "vkCreateDescriptorSetLayout");
    g(destroyDescriptorSetLayout, "vkDestroyDescriptorSetLayout");
    g(createDescriptorPool, "vkCreateDescriptorPool");
    g(destroyDescriptorPool, "vkDestroyDescriptorPool");
    g(allocateDescriptorSets, "vkAllocateDescriptorSets");
    g(updateDescriptorSets, "vkUpdateDescriptorSets");
    g(createPipelineLayout, "vkCreatePipelineLayout");
    g(destroyPipelineLayout, "vkDestroyPipelineLayout");
    g(createPipelineCache, "vkCreatePipelineCache");
    g(destroyPipelineCache, "vkDestroyPipelineCache");
    g(getPipelineCacheData, "vkGetPipelineCacheData");
    g(createGraphicsPipelines, "vkCreateGraphicsPipelines");
    g(destroyPipeline, "vkDestroyPipeline");
    g(allocateMemory, "vkAllocateMemory");
    g(freeMemory, "vkFreeMemory");
    g(mapMemory, "vkMapMemory");
    g(unmapMemory, "vkUnmapMemory");
    g(cmdPipelineBarrier, "vkCmdPipelineBarrier");
    g(cmdCopyBufferToImage, "vkCmdCopyBufferToImage");
    g(cmdBeginRenderPass, "vkCmdBeginRenderPass");
    g(cmdEndRenderPass, "vkCmdEndRenderPass");
    g(cmdBindPipeline, "vkCmdBindPipeline");
    g(cmdBindDescriptorSets, "vkCmdBindDescriptorSets");
    g(cmdPushConstants, "vkCmdPushConstants");
    g(cmdSetViewport, "vkCmdSetViewport");
    g(cmdSetScissor, "vkCmdSetScissor");
    g(cmdDraw, "vkCmdDraw");
    return enumeratePhysicalDevices && createDevice && createAndroidSurfaceKHR &&
           getPhysicalDeviceProperties && getPhysicalDeviceMemoryProperties &&
           getPhysicalDeviceQueueFamilyProperties;
}

bool VkFuncs::load_device(VkDevice device) {
    if (!getDeviceProcAddr || device == VK_NULL_HANDLE) {
        return createSwapchainKHR && createRenderPass && createGraphicsPipelines;
    }
    auto d = [&](auto& fn, const char* name) {
        auto p = reinterpret_cast<std::decay_t<decltype(fn)>>(vkGetDeviceProcAddr_dispatch(device, name));
        if (p) fn = p;
        if (!fn && !using_direct_icd && lib) {
            fn = reinterpret_cast<std::decay_t<decltype(fn)>>(dlsym(lib, name));
        }
    };
    d(destroyDevice, "vkDestroyDevice");
    d(getDeviceQueue, "vkGetDeviceQueue");
    d(deviceWaitIdle, "vkDeviceWaitIdle");
    d(createSwapchainKHR, "vkCreateSwapchainKHR");
    d(destroySwapchainKHR, "vkDestroySwapchainKHR");
    d(getSwapchainImagesKHR, "vkGetSwapchainImagesKHR");
    d(acquireNextImageKHR, "vkAcquireNextImageKHR");
    d(queuePresentKHR, "vkQueuePresentKHR");
    d(createCommandPool, "vkCreateCommandPool");
    d(destroyCommandPool, "vkDestroyCommandPool");
    d(allocateCommandBuffers, "vkAllocateCommandBuffers");
    d(resetCommandBuffer, "vkResetCommandBuffer");
    d(beginCommandBuffer, "vkBeginCommandBuffer");
    d(endCommandBuffer, "vkEndCommandBuffer");
    d(queueSubmit, "vkQueueSubmit");
    d(createSemaphore, "vkCreateSemaphore");
    d(destroySemaphore, "vkDestroySemaphore");
    d(createFence, "vkCreateFence");
    d(destroyFence, "vkDestroyFence");
    d(waitForFences, "vkWaitForFences");
    d(resetFences, "vkResetFences");
    d(createBuffer, "vkCreateBuffer");
    d(destroyBuffer, "vkDestroyBuffer");
    d(getBufferMemoryRequirements, "vkGetBufferMemoryRequirements");
    d(bindBufferMemory, "vkBindBufferMemory");
    d(createImage, "vkCreateImage");
    d(destroyImage, "vkDestroyImage");
    d(getImageMemoryRequirements, "vkGetImageMemoryRequirements");
    d(bindImageMemory, "vkBindImageMemory");
    d(createImageView, "vkCreateImageView");
    d(destroyImageView, "vkDestroyImageView");
    d(createFramebuffer, "vkCreateFramebuffer");
    d(destroyFramebuffer, "vkDestroyFramebuffer");
    d(createRenderPass, "vkCreateRenderPass");
    d(destroyRenderPass, "vkDestroyRenderPass");
    d(createSampler, "vkCreateSampler");
    d(destroySampler, "vkDestroySampler");
    d(createShaderModule, "vkCreateShaderModule");
    d(destroyShaderModule, "vkDestroyShaderModule");
    d(createDescriptorSetLayout, "vkCreateDescriptorSetLayout");
    d(destroyDescriptorSetLayout, "vkDestroyDescriptorSetLayout");
    d(createDescriptorPool, "vkCreateDescriptorPool");
    d(destroyDescriptorPool, "vkDestroyDescriptorPool");
    d(allocateDescriptorSets, "vkAllocateDescriptorSets");
    d(updateDescriptorSets, "vkUpdateDescriptorSets");
    d(createPipelineLayout, "vkCreatePipelineLayout");
    d(destroyPipelineLayout, "vkDestroyPipelineLayout");
    d(createPipelineCache, "vkCreatePipelineCache");
    d(destroyPipelineCache, "vkDestroyPipelineCache");
    d(getPipelineCacheData, "vkGetPipelineCacheData");
    d(createGraphicsPipelines, "vkCreateGraphicsPipelines");
    d(destroyPipeline, "vkDestroyPipeline");
    d(allocateMemory, "vkAllocateMemory");
    d(freeMemory, "vkFreeMemory");
    d(mapMemory, "vkMapMemory");
    d(unmapMemory, "vkUnmapMemory");
    d(cmdPipelineBarrier, "vkCmdPipelineBarrier");
    d(cmdCopyBufferToImage, "vkCmdCopyBufferToImage");
    d(cmdBeginRenderPass, "vkCmdBeginRenderPass");
    d(cmdEndRenderPass, "vkCmdEndRenderPass");
    d(cmdBindPipeline, "vkCmdBindPipeline");
    d(cmdBindDescriptorSets, "vkCmdBindDescriptorSets");
    d(cmdPushConstants, "vkCmdPushConstants");
    d(cmdSetViewport, "vkCmdSetViewport");
    d(cmdSetScissor, "vkCmdSetScissor");
    d(cmdDraw, "vkCmdDraw");
    return createSwapchainKHR && getSwapchainImagesKHR && acquireNextImageKHR &&
           queuePresentKHR && createFence && resetFences && waitForFences &&
           createCommandPool && allocateCommandBuffers && queueSubmit &&
           createRenderPass && createFramebuffer && createGraphicsPipelines &&
           createShaderModule && createSampler && createDescriptorSetLayout &&
           createDescriptorPool && allocateDescriptorSets && updateDescriptorSets &&
           createPipelineLayout && cmdBeginRenderPass && cmdEndRenderPass &&
           cmdBindPipeline && cmdBindDescriptorSets && cmdPushConstants && cmdDraw;
}

bool VkFuncs::supports_device_extension(VkPhysicalDevice phys, const char* ext_name) const {
    if (!enumerateDeviceExtensionProperties) return std::strcmp(ext_name, VK_KHR_SWAPCHAIN_EXTENSION_NAME) == 0;
    uint32_t cnt = 0;
    if (enumerateDeviceExtensionProperties(phys, nullptr, &cnt, nullptr) != VK_SUCCESS || cnt == 0) {
        return false;
    }
    std::vector<VkExtensionProperties> exts(cnt);
    if (enumerateDeviceExtensionProperties(phys, nullptr, &cnt, exts.data()) != VK_SUCCESS) {
        return false;
    }
    for (const auto& e : exts) {
        if (std::strcmp(e.extensionName, ext_name) == 0) {
            return true;
        }
    }
    return false;
}

std::string VulkanRenderer::pipeline_cache_file_path() const {
    std::lock_guard<std::mutex> lk(g_vk_cache_dir_mu);
    if (g_vk_cache_dir.empty()) return {};
    int vk_major = 1;
    int vk_minor = 0;
    std::sscanf(instance_api_ver_.c_str(), "%d.%d", &vk_major, &vk_minor);
    const PostProcessParams pp = get_post_process_params();
    const uint32_t pp_flags = static_cast<uint32_t>(pp.fsr_mode & 0x3) |
                              (static_cast<uint32_t>(pp.fsr_quality & 0x7) << 2) |
                              (static_cast<uint32_t>(pp.depth_3d_mode & 0x3) << 5) |
                              (pp.frame_gen_enabled ? (1u << 7) : 0u);
    const uint64_t cfg_hash = GetShaderCacheSettingsHash(
        1, vk_major, vk_minor, pp_flags, custom_driver_mtime_);
    char buf[192];
    std::snprintf(buf, sizeof(buf), "/vk_pipeline_%04x_%04x_%08x_%016llx_140.bin",
                  vendor_id_, device_id_, driver_ver_,
                  static_cast<unsigned long long>(cfg_hash));
    return g_vk_cache_dir + buf;
}

void VulkanRenderer::save_pipeline_cache_locked() {
    if (!device_ || !pipeline_cache_ || !vk_.getPipelineCacheData) return;
    const std::string path = pipeline_cache_file_path();
    if (path.empty()) return;
    size_t sz = 0;
    if (vk_.getPipelineCacheData(device_, pipeline_cache_, &sz, nullptr) != VK_SUCCESS || sz == 0 || sz > 32 * 1024 * 1024) {
        return;
    }
    std::vector<uint8_t> data(sz);
    if (vk_.getPipelineCacheData(device_, pipeline_cache_, &sz, data.data()) != VK_SUCCESS || sz == 0) {
        return;
    }
    const std::string tmp = path + ".tmp";
    std::ofstream os(tmp, std::ios::binary | std::ios::trunc);
    if (!os) return;
    os.write(reinterpret_cast<const char*>(data.data()), static_cast<std::streamsize>(sz));
    os.close();
    if (os.good()) {
        std::rename(tmp.c_str(), path.c_str());
    } else {
        std::remove(tmp.c_str());
    }
}

bool VulkanRenderer::init_shared_descriptors_and_samplers_locked() {
    if (vk_.createPipelineCache && pipeline_cache_ == VK_NULL_HANDLE) {
        std::vector<uint8_t> init_data;
        const std::string p = pipeline_cache_file_path();
        if (!p.empty()) {
            std::ifstream is(p, std::ios::binary | std::ios::ate);
            if (is) {
                const auto end_pos = is.tellg();
                if (end_pos > 0 && end_pos <= 32 * 1024 * 1024) {
                    init_data.resize(static_cast<size_t>(end_pos));
                    is.seekg(0);
                    if (!is.read(reinterpret_cast<char*>(init_data.data()), end_pos)) {
                        init_data.clear();
                    }
                }
            }
        }
        VkPipelineCacheCreateInfo pcci{};
        pcci.sType = VK_STRUCTURE_TYPE_PIPELINE_CACHE_CREATE_INFO;
        pcci.initialDataSize = init_data.size();
        pcci.pInitialData = init_data.empty() ? nullptr : init_data.data();
        if (vk_.createPipelineCache(device_, &pcci, nullptr, &pipeline_cache_) != VK_SUCCESS && !init_data.empty()) {
            pcci.initialDataSize = 0;
            pcci.pInitialData = nullptr;
            vk_.createPipelineCache(device_, &pcci, nullptr, &pipeline_cache_);
        }
    }

    auto make_sampler = [&](VkFilter filter, VkSampler& out_s) -> bool {
        VkSamplerCreateInfo sci{};
        sci.sType = VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO;
        sci.magFilter = filter;
        sci.minFilter = filter;
        sci.mipmapMode = VK_SAMPLER_MIPMAP_MODE_NEAREST;
        sci.addressModeU = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        sci.addressModeV = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        sci.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        sci.maxAnisotropy = 1.0f;
        return vk_.createSampler(device_, &sci, nullptr, &out_s) == VK_SUCCESS;
    };
    if (!make_sampler(VK_FILTER_NEAREST, nearest_sampler_) ||
        !make_sampler(VK_FILTER_LINEAR, linear_sampler_)) {
        return false;
    }

    VkDescriptorSetLayoutBinding bindings[3]{};
    for (uint32_t i = 0; i < 3; ++i) {
        bindings[i].binding = i;
        bindings[i].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        bindings[i].descriptorCount = 1;
        bindings[i].stageFlags = VK_SHADER_STAGE_FRAGMENT_BIT;
    }
    VkDescriptorSetLayoutCreateInfo dslci{};
    dslci.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
    dslci.bindingCount = 3;
    dslci.pBindings = bindings;
    if (vk_.createDescriptorSetLayout(device_, &dslci, nullptr, &ds_layout_) != VK_SUCCESS) {
        return false;
    }

    VkDescriptorSetLayoutBinding pbindings[2]{};
    for (uint32_t i = 0; i < 2; ++i) {
        pbindings[i].binding = i;
        pbindings[i].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        pbindings[i].descriptorCount = 1;
        pbindings[i].stageFlags = VK_SHADER_STAGE_FRAGMENT_BIT;
    }
    VkDescriptorSetLayoutCreateInfo pdslci{};
    pdslci.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
    pdslci.bindingCount = 2;
    pdslci.pBindings = pbindings;
    if (vk_.createDescriptorSetLayout(device_, &pdslci, nullptr, &present_ds_layout_) != VK_SUCCESS) {
        return false;
    }

    constexpr uint32_t kOffscreenSetCount = kVkFramesInFlight * 4u;
    constexpr uint32_t kPresentSetCount = kVkFramesInFlight;
    constexpr uint32_t kTotalSets = kOffscreenSetCount + kPresentSetCount;
    constexpr uint32_t kTotalSamplers = kOffscreenSetCount * 3u + kPresentSetCount * 2u;

    VkDescriptorPoolSize pool_size{ VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, kTotalSamplers };
    VkDescriptorPoolCreateInfo dpci{};
    dpci.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO;
    dpci.maxSets = kTotalSets;
    dpci.poolSizeCount = 1;
    dpci.pPoolSizes = &pool_size;
    if (vk_.createDescriptorPool(device_, &dpci, nullptr, &ds_pool_) != VK_SUCCESS) {
        return false;
    }

    std::array<VkDescriptorSetLayout, kTotalSets> alloc_layouts{};
    for (uint32_t i = 0; i < kOffscreenSetCount; ++i) alloc_layouts[i] = ds_layout_;
    for (uint32_t i = 0; i < kPresentSetCount; ++i) alloc_layouts[kOffscreenSetCount + i] = present_ds_layout_;

    std::array<VkDescriptorSet, kTotalSets> alloc_sets{};
    VkDescriptorSetAllocateInfo dsai{};
    dsai.sType = VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
    dsai.descriptorPool = ds_pool_;
    dsai.descriptorSetCount = kTotalSets;
    dsai.pSetLayouts = alloc_layouts.data();
    if (vk_.allocateDescriptorSets(device_, &dsai, alloc_sets.data()) != VK_SUCCESS) {
        return false;
    }
    for (uint32_t f = 0; f < kVkFramesInFlight; ++f) {
        for (uint32_t s = 0; s < 4u; ++s) ds_sets_[f][s] = alloc_sets[f * 4u + s];
        present_ds_sets_[f] = alloc_sets[kOffscreenSetCount + f];
    }

    // Both vertex (rotation) and fragment (CC/filter/sharpen) consume PresentPushConstants
    VkPushConstantRange ppcr{
        VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT,
        0,
        sizeof(PresentPushConstants)
    };
    VkPipelineLayoutCreateInfo pplci{};
    pplci.sType = VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
    pplci.setLayoutCount = 1;
    pplci.pSetLayouts = &present_ds_layout_;
    pplci.pushConstantRangeCount = 1;
    pplci.pPushConstantRanges = &ppcr;
    if (vk_.createPipelineLayout(device_, &pplci, nullptr, &present_pipe_layout_) != VK_SUCCESS) {
        return false;
    }
    return true;
}

bool VulkanRenderer::ensure_present_renderpass_and_pipeline_locked(VkFormat fmt) {
    if (present_rp_ != VK_NULL_HANDLE && present_pipe_ != VK_NULL_HANDLE && present_pipe_fmt_ == fmt) {
        return true;
    }
    if (present_pipe_ != VK_NULL_HANDLE && vk_.destroyPipeline) {
        vk_.destroyPipeline(device_, present_pipe_, nullptr);
        present_pipe_ = VK_NULL_HANDLE;
    }
    if (present_rp_ != VK_NULL_HANDLE && vk_.destroyRenderPass) {
        vk_.destroyRenderPass(device_, present_rp_, nullptr);
        present_rp_ = VK_NULL_HANDLE;
    }

    VkAttachmentDescription att{};
    att.format = fmt;
    att.samples = VK_SAMPLE_COUNT_1_BIT;
    att.loadOp = VK_ATTACHMENT_LOAD_OP_CLEAR;
    att.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
    att.stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
    att.stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
    att.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    att.finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;

    VkAttachmentReference ref{ 0, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL };
    VkSubpassDescription sub{};
    sub.pipelineBindPoint = VK_PIPELINE_BIND_POINT_GRAPHICS;
    sub.colorAttachmentCount = 1;
    sub.pColorAttachments = &ref;

    VkSubpassDependency deps[2]{};
    deps[0].srcSubpass = VK_SUBPASS_EXTERNAL;
    deps[0].dstSubpass = 0;
    deps[0].srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT | VK_PIPELINE_STAGE_TRANSFER_BIT;
    deps[0].dstStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    deps[0].srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT;
    deps[0].dstAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    deps[0].dependencyFlags = VK_DEPENDENCY_BY_REGION_BIT;

    deps[1].srcSubpass = 0;
    deps[1].dstSubpass = VK_SUBPASS_EXTERNAL;
    deps[1].srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    deps[1].dstStageMask = VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT;
    deps[1].srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    deps[1].dstAccessMask = 0;
    deps[1].dependencyFlags = VK_DEPENDENCY_BY_REGION_BIT;

    VkRenderPassCreateInfo rpci{};
    rpci.sType = VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
    rpci.attachmentCount = 1;
    rpci.pAttachments = &att;
    rpci.subpassCount = 1;
    rpci.pSubpasses = &sub;
    rpci.dependencyCount = 2;
    rpci.pDependencies = deps;
    if (vk_.createRenderPass(device_, &rpci, nullptr, &present_rp_) != VK_SUCCESS) {
        return false;
    }

    auto make_mod = [&](const uint32_t* words, size_t word_count, VkShaderModule& mod) -> bool {
        VkShaderModuleCreateInfo smci{};
        smci.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
        smci.codeSize = word_count * sizeof(uint32_t);
        smci.pCode = words;
        return vk_.createShaderModule(device_, &smci, nullptr, &mod) == VK_SUCCESS;
    };

    VkShaderModule vert_mod = VK_NULL_HANDLE;
    VkShaderModule frag_mod = VK_NULL_HANDLE;
    if (!make_mod(kStormVkPresentVertSpv, sizeof(kStormVkPresentVertSpv) / sizeof(uint32_t), vert_mod) ||
        !make_mod(kStormVkPresentFragSpv, sizeof(kStormVkPresentFragSpv) / sizeof(uint32_t), frag_mod)) {
        if (vert_mod) vk_.destroyShaderModule(device_, vert_mod, nullptr);
        if (frag_mod) vk_.destroyShaderModule(device_, frag_mod, nullptr);
        return false;
    }

    VkPipelineShaderStageCreateInfo stages[2]{};
    stages[0].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
    stages[0].stage = VK_SHADER_STAGE_VERTEX_BIT;
    stages[0].module = vert_mod;
    stages[0].pName = "main";
    stages[1].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
    stages[1].stage = VK_SHADER_STAGE_FRAGMENT_BIT;
    stages[1].module = frag_mod;
    stages[1].pName = "main";

    VkPipelineVertexInputStateCreateInfo vi{ VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO };
    VkPipelineInputAssemblyStateCreateInfo ia{ VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO };
    ia.topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;

    VkPipelineViewportStateCreateInfo vp{ VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO };
    vp.viewportCount = 1;
    vp.scissorCount = 1;

    VkPipelineRasterizationStateCreateInfo rs{ VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO };
    rs.polygonMode = VK_POLYGON_MODE_FILL;
    rs.cullMode = VK_CULL_MODE_NONE;
    rs.frontFace = VK_FRONT_FACE_COUNTER_CLOCKWISE;
    rs.lineWidth = 1.0f;

    VkPipelineMultisampleStateCreateInfo ms{ VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO };
    ms.rasterizationSamples = VK_SAMPLE_COUNT_1_BIT;

    VkPipelineColorBlendAttachmentState cba{};
    cba.colorWriteMask = VK_COLOR_COMPONENT_R_BIT | VK_COLOR_COMPONENT_G_BIT |
                         VK_COLOR_COMPONENT_B_BIT | VK_COLOR_COMPONENT_A_BIT;
    VkPipelineColorBlendStateCreateInfo cb{ VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO };
    cb.attachmentCount = 1;
    cb.pAttachments = &cba;

    VkDynamicState dyn_states[2] = { VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR };
    VkPipelineDynamicStateCreateInfo dyn{ VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO };
    dyn.dynamicStateCount = 2;
    dyn.pDynamicStates = dyn_states;

    VkGraphicsPipelineCreateInfo gpci{};
    gpci.sType = VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
    gpci.stageCount = 2;
    gpci.pStages = stages;
    gpci.pVertexInputState = &vi;
    gpci.pInputAssemblyState = &ia;
    gpci.pViewportState = &vp;
    gpci.pRasterizationState = &rs;
    gpci.pMultisampleState = &ms;
    gpci.pColorBlendState = &cb;
    gpci.pDynamicState = &dyn;
    gpci.layout = present_pipe_layout_;
    gpci.renderPass = present_rp_;
    gpci.subpass = 0;

    VkResult pres = vk_.createGraphicsPipelines(device_, pipeline_cache_, 1, &gpci, nullptr, &present_pipe_);
    if ((pres != VK_SUCCESS || present_pipe_ == VK_NULL_HANDLE) && pipeline_cache_ != VK_NULL_HANDLE) {
        pres = vk_.createGraphicsPipelines(device_, VK_NULL_HANDLE, 1, &gpci, nullptr, &present_pipe_);
    }
    vk_.destroyShaderModule(device_, vert_mod, nullptr);
    vk_.destroyShaderModule(device_, frag_mod, nullptr);
    if (pres != VK_SUCCESS || present_pipe_ == VK_NULL_HANDLE) {
        return false;
    }
    present_pipe_fmt_ = fmt;
    save_pipeline_cache_locked();
    return true;
}

bool VulkanRenderer::init_gpu_postprocess_locked() {
    gpu_post_ready_ = false;
    if (!vk_.createRenderPass || !vk_.createGraphicsPipelines || !vk_.createShaderModule ||
        !vk_.createPipelineLayout || !vk_.createImageView || !vk_.createFramebuffer) {
        return false;
    }

    VkPushConstantRange pcr{ VK_SHADER_STAGE_FRAGMENT_BIT, 0, sizeof(PushConstantsData) };
    VkPipelineLayoutCreateInfo plci{};
    plci.sType = VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
    plci.setLayoutCount = 1;
    plci.pSetLayouts = &ds_layout_;
    plci.pushConstantRangeCount = 1;
    plci.pPushConstantRanges = &pcr;
    if (vk_.createPipelineLayout(device_, &plci, nullptr, &pipe_layout_) != VK_SUCCESS) {
        return false;
    }

    VkAttachmentDescription att{};
    att.format = VK_FORMAT_R8G8B8A8_UNORM;
    att.samples = VK_SAMPLE_COUNT_1_BIT;
    att.loadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
    att.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
    att.stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
    att.stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
    att.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    att.finalLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;

    VkAttachmentReference ref{ 0, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL };
    VkSubpassDescription sub{};
    sub.pipelineBindPoint = VK_PIPELINE_BIND_POINT_GRAPHICS;
    sub.colorAttachmentCount = 1;
    sub.pColorAttachments = &ref;

    VkSubpassDependency deps[2]{};
    deps[0].srcSubpass = VK_SUBPASS_EXTERNAL;
    deps[0].dstSubpass = 0;
    deps[0].srcStageMask = VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT | VK_PIPELINE_STAGE_TRANSFER_BIT;
    deps[0].dstStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    deps[0].srcAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_TRANSFER_READ_BIT;
    deps[0].dstAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    deps[0].dependencyFlags = VK_DEPENDENCY_BY_REGION_BIT;

    deps[1].srcSubpass = 0;
    deps[1].dstSubpass = VK_SUBPASS_EXTERNAL;
    deps[1].srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    deps[1].dstStageMask = VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT | VK_PIPELINE_STAGE_TRANSFER_BIT;
    deps[1].srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    deps[1].dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_TRANSFER_READ_BIT;
    deps[1].dependencyFlags = VK_DEPENDENCY_BY_REGION_BIT;

    VkRenderPassCreateInfo rpci{};
    rpci.sType = VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
    rpci.attachmentCount = 1;
    rpci.pAttachments = &att;
    rpci.subpassCount = 1;
    rpci.pSubpasses = &sub;
    rpci.dependencyCount = 2;
    rpci.pDependencies = deps;
    if (vk_.createRenderPass(device_, &rpci, nullptr, &offscreen_rp_) != VK_SUCCESS) {
        return false;
    }

    auto make_mod = [&](const uint32_t* words, size_t word_count, VkShaderModule& mod) -> bool {
        VkShaderModuleCreateInfo smci{};
        smci.sType = VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
        smci.codeSize = word_count * sizeof(uint32_t);
        smci.pCode = words;
        return vk_.createShaderModule(device_, &smci, nullptr, &mod) == VK_SUCCESS;
    };

    VkShaderModule vert_mod = VK_NULL_HANDLE;
    if (!make_mod(kStormVkQuadVertSpv, sizeof(kStormVkQuadVertSpv) / 4, vert_mod)) return false;

    auto make_pipe = [&](const uint32_t* frag_words, size_t frag_count, VkPipeline& out_pipe) {
        VkShaderModule frag_mod = VK_NULL_HANDLE;
        if (!make_mod(frag_words, frag_count, frag_mod)) return;

        VkPipelineShaderStageCreateInfo stages[2]{};
        stages[0].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        stages[0].stage = VK_SHADER_STAGE_VERTEX_BIT;
        stages[0].module = vert_mod;
        stages[0].pName = "main";
        stages[1].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        stages[1].stage = VK_SHADER_STAGE_FRAGMENT_BIT;
        stages[1].module = frag_mod;
        stages[1].pName = "main";

        VkPipelineVertexInputStateCreateInfo vi{ VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO };
        VkPipelineInputAssemblyStateCreateInfo ia{ VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO };
        ia.topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP;

        VkPipelineViewportStateCreateInfo vp{ VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO };
        vp.viewportCount = 1;
        vp.scissorCount = 1;

        VkPipelineRasterizationStateCreateInfo rs{ VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO };
        rs.polygonMode = VK_POLYGON_MODE_FILL;
        rs.cullMode = VK_CULL_MODE_NONE;
        rs.frontFace = VK_FRONT_FACE_COUNTER_CLOCKWISE;
        rs.lineWidth = 1.0f;

        VkPipelineMultisampleStateCreateInfo ms{ VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO };
        ms.rasterizationSamples = VK_SAMPLE_COUNT_1_BIT;

        VkPipelineColorBlendAttachmentState cba{};
        cba.colorWriteMask = VK_COLOR_COMPONENT_R_BIT | VK_COLOR_COMPONENT_G_BIT |
                             VK_COLOR_COMPONENT_B_BIT | VK_COLOR_COMPONENT_A_BIT;
        VkPipelineColorBlendStateCreateInfo cb{ VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO };
        cb.attachmentCount = 1;
        cb.pAttachments = &cba;

        VkDynamicState dyn_states[2] = { VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR };
        VkPipelineDynamicStateCreateInfo dyn{ VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO };
        dyn.dynamicStateCount = 2;
        dyn.pDynamicStates = dyn_states;

        VkGraphicsPipelineCreateInfo gpci{};
        gpci.sType = VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
        gpci.stageCount = 2;
        gpci.pStages = stages;
        gpci.pVertexInputState = &vi;
        gpci.pInputAssemblyState = &ia;
        gpci.pViewportState = &vp;
        gpci.pRasterizationState = &rs;
        gpci.pMultisampleState = &ms;
        gpci.pColorBlendState = &cb;
        gpci.pDynamicState = &dyn;
        gpci.layout = pipe_layout_;
        gpci.renderPass = offscreen_rp_;
        gpci.subpass = 0;

        vk_.createGraphicsPipelines(device_, pipeline_cache_, 1, &gpci, nullptr, &out_pipe);
        vk_.destroyShaderModule(device_, frag_mod, nullptr);
    };

    make_pipe(kStormVkFrameGenFragSpv, sizeof(kStormVkFrameGenFragSpv) / 4, fg_pipe_);
    make_pipe(kStormVkFsr1EasuFragSpv, sizeof(kStormVkFsr1EasuFragSpv) / 4, easu_pipe_);
    make_pipe(kStormVkFsr3TemporalFragSpv, sizeof(kStormVkFsr3TemporalFragSpv) / 4, temporal_pipe_);
    make_pipe(kStormVkFsrRcasFragSpv, sizeof(kStormVkFsrRcasFragSpv) / 4, rcas_pipe_);
    make_pipe(kStormVkDepth3dFragSpv, sizeof(kStormVkDepth3dFragSpv) / 4, depth3d_pipe_);

    vk_.destroyShaderModule(device_, vert_mod, nullptr);
    save_pipeline_cache_locked();

    gpu_post_ready_ = (rcas_pipe_ != VK_NULL_HANDLE && easu_pipe_ != VK_NULL_HANDLE &&
                       temporal_pipe_ != VK_NULL_HANDLE && fg_pipe_ != VK_NULL_HANDLE &&
                       depth3d_pipe_ != VK_NULL_HANDLE);
    return gpu_post_ready_;
}

} // namespace storm

#endif // ANDROID
