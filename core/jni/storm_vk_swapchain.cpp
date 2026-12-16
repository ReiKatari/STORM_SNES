#ifdef ANDROID

#include "storm_vk_internal.hpp"

namespace storm {

uint32_t VulkanRenderer::find_mem_type(uint32_t bits, VkMemoryPropertyFlags flags) {
    for (uint32_t i = 0; i < mem_props_.memoryTypeCount; ++i) {
        if ((bits & (1u << i)) && (mem_props_.memoryTypes[i].propertyFlags & flags) == flags) {
            return i;
        }
    }
    if (flags & VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT) {
        for (uint32_t i = 0; i < mem_props_.memoryTypeCount; ++i) {
            if ((bits & (1u << i)) && (mem_props_.memoryTypes[i].propertyFlags & VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT)) {
                return i;
            }
        }
    }
    if (flags & VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT) {
        for (uint32_t i = 0; i < mem_props_.memoryTypeCount; ++i) {
            if (bits & (1u << i)) {
                return i;
            }
        }
    }
    return UINT32_MAX;
}

void VulkanRenderer::transition_image(VkCommandBuffer cmd, VkImage img, VkImageLayout old_l, VkImageLayout new_l,
                      VkAccessFlags src_acc, VkAccessFlags dst_acc,
                      VkPipelineStageFlags src_stage, VkPipelineStageFlags dst_stage) {
    VkImageMemoryBarrier b{};
    b.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    b.oldLayout = old_l;
    b.newLayout = new_l;
    b.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    b.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    b.image = img;
    b.subresourceRange = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1 };
    b.srcAccessMask = src_acc;
    b.dstAccessMask = dst_acc;
    vk_.cmdPipelineBarrier(cmd, src_stage, dst_stage, 0, 0, nullptr, 0, nullptr, 1, &b);
}

void VulkanRenderer::transition_target(VkCommandBuffer cmd, OffscreenTarget& t, VkImageLayout new_l,
                                       VkAccessFlags dst_acc, VkPipelineStageFlags dst_stage) {
    if (t.layout == new_l && t.layout != VK_IMAGE_LAYOUT_UNDEFINED) return;
    VkAccessFlags src_acc = 0;
    VkPipelineStageFlags src_stage = VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT;
    switch (t.layout) {
        case VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL:
            src_acc = VK_ACCESS_TRANSFER_WRITE_BIT;
            src_stage = VK_PIPELINE_STAGE_TRANSFER_BIT;
            break;
        case VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL:
            src_acc = VK_ACCESS_TRANSFER_READ_BIT;
            src_stage = VK_PIPELINE_STAGE_TRANSFER_BIT;
            break;
        case VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL:
            src_acc = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
            src_stage = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
            break;
        case VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL:
            src_acc = VK_ACCESS_SHADER_READ_BIT;
            src_stage = VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
            break;
        default:
            src_acc = 0;
            src_stage = VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT | VK_PIPELINE_STAGE_TRANSFER_BIT | VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
            break;
    }
    transition_image(cmd, t.img, t.layout, new_l, src_acc, dst_acc, src_stage, dst_stage);
    t.layout = new_l;
}

void VulkanRenderer::recreate_frame_img_avail_locked(FrameSlot& slot) {
    if (!device_) return;
    if (slot.img_avail && vk_.destroySemaphore) {
        vk_.destroySemaphore(device_, slot.img_avail, nullptr);
        slot.img_avail = VK_NULL_HANDLE;
    }
    if (vk_.createSemaphore) {
        VkSemaphoreCreateInfo sci{ VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO, nullptr, 0 };
        vk_.createSemaphore(device_, &sci, nullptr, &slot.img_avail);
    }
}

bool VulkanRenderer::ensure_staging_locked(FrameSlot& slot, VkDeviceSize bytes) {
    if (slot.staging_buf && slot.staging_bytes >= bytes && slot.mapped_ptr) return true;
    if (slot.staging_buf || slot.staging_mem) {
        RetiredVkResource ret{};
        ret.retire_seq = frame_seq_;
        ret.buf = slot.staging_buf;
        ret.mem = slot.staging_mem;
        ret.mapped = slot.mapped_ptr;
        retired_resources_.push_back(ret);
        slot.staging_buf = VK_NULL_HANDLE;
        slot.staging_mem = VK_NULL_HANDLE;
        slot.mapped_ptr = nullptr;
        slot.staging_bytes = 0;
    }

    VkBufferCreateInfo bci{};
    bci.sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
    bci.size = std::max<VkDeviceSize>(bytes, 256);
    bci.usage = VK_BUFFER_USAGE_TRANSFER_SRC_BIT;
    bci.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
    if (vk_.createBuffer(device_, &bci, nullptr, &slot.staging_buf) != VK_SUCCESS) {
        destroy_slot_staging_locked(slot);
        return false;
    }
    VkMemoryRequirements breq{};
    vk_.getBufferMemoryRequirements(device_, slot.staging_buf, &breq);
    uint32_t memType = find_mem_type(breq.memoryTypeBits, VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
    if (memType == UINT32_MAX) {
        destroy_slot_staging_locked(slot);
        return false;
    }
    VkMemoryAllocateInfo bai{ VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO, nullptr, breq.size, memType };
    if (vk_.allocateMemory(device_, &bai, nullptr, &slot.staging_mem) != VK_SUCCESS ||
        vk_.bindBufferMemory(device_, slot.staging_buf, slot.staging_mem, 0) != VK_SUCCESS ||
        vk_.mapMemory(device_, slot.staging_mem, 0, bci.size, 0, &slot.mapped_ptr) != VK_SUCCESS ||
        !slot.mapped_ptr) {
        destroy_slot_staging_locked(slot);
        return false;
    }
    slot.staging_bytes = bci.size;
    return true;
}

bool VulkanRenderer::ensure_offscreen_locked(OffscreenTarget& t, uint32_t w, uint32_t h) {
    if (t.img && t.w == w && t.h == h) return true;
    if (t.img || t.fb || t.view || t.mem) {
        RetiredVkResource ret{};
        ret.retire_seq = frame_seq_;
        ret.img = t.img;
        ret.view = t.view;
        ret.fb = t.fb;
        ret.mem = t.mem;
        retired_resources_.push_back(ret);
        t.img = VK_NULL_HANDLE;
        t.view = VK_NULL_HANDLE;
        t.fb = VK_NULL_HANDLE;
        t.mem = VK_NULL_HANDLE;
        t.w = t.h = 0;
        t.layout = VK_IMAGE_LAYOUT_UNDEFINED;
    }

    VkImageCreateInfo ici{};
    ici.sType = VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
    ici.imageType = VK_IMAGE_TYPE_2D;
    ici.format = VK_FORMAT_R8G8B8A8_UNORM;
    ici.extent = { w, h, 1 };
    ici.mipLevels = 1;
    ici.arrayLayers = 1;
    ici.samples = VK_SAMPLE_COUNT_1_BIT;
    ici.tiling = VK_IMAGE_TILING_OPTIMAL;
    ici.usage = VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT |
                VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    ici.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    if (vk_.createImage(device_, &ici, nullptr, &t.img) != VK_SUCCESS) {
        destroy_offscreen_locked(t);
        return false;
    }
    VkMemoryRequirements req{};
    vk_.getImageMemoryRequirements(device_, t.img, &req);
    uint32_t memType = find_mem_type(req.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
    if (memType == UINT32_MAX) {
        destroy_offscreen_locked(t);
        return false;
    }
    VkMemoryAllocateInfo ai{ VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO, nullptr, req.size, memType };
    if (vk_.allocateMemory(device_, &ai, nullptr, &t.mem) != VK_SUCCESS ||
        vk_.bindImageMemory(device_, t.img, t.mem, 0) != VK_SUCCESS) {
        destroy_offscreen_locked(t);
        return false;
    }
    if (vk_.createImageView) {
        VkImageViewCreateInfo ivci{};
        ivci.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
        ivci.image = t.img;
        ivci.viewType = VK_IMAGE_VIEW_TYPE_2D;
        ivci.format = VK_FORMAT_R8G8B8A8_UNORM;
        ivci.subresourceRange = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1 };
        vk_.createImageView(device_, &ivci, nullptr, &t.view);
    }
    if (offscreen_rp_ && t.view && vk_.createFramebuffer) {
        VkFramebufferCreateInfo fbci{};
        fbci.sType = VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
        fbci.renderPass = offscreen_rp_;
        fbci.attachmentCount = 1;
        fbci.pAttachments = &t.view;
        fbci.width = w;
        fbci.height = h;
        fbci.layers = 1;
        vk_.createFramebuffer(device_, &fbci, nullptr, &t.fb);
    }
    t.w = w;
    t.h = h;
    t.layout = VK_IMAGE_LAYOUT_UNDEFINED;
    return true;
}

bool VulkanRenderer::ensure_raw_images_locked(uint32_t w, uint32_t h) {
    return ensure_offscreen_locked(raw_targets_[0], w, h) &&
           ensure_offscreen_locked(raw_targets_[1], w, h);
}

bool VulkanRenderer::ensure_fsr_targets_locked(uint32_t fi, uint32_t st_w, uint32_t st_h,
                                               uint32_t dst_w, uint32_t dst_h, bool need_history) {
    if (!ensure_offscreen_locked(fsr_stage1_targets_[fi], st_w, st_h)) return false;
    if (!ensure_offscreen_locked(fsr_rcas_targets_[fi], dst_w, dst_h)) return false;
    if (need_history) {
        if (fsr_history_target_.w != st_w || fsr_history_target_.h != st_h || !fsr_history_target_.img) {
            if (!ensure_offscreen_locked(fsr_history_target_, st_w, st_h)) return false;
            fsr3_history_valid_ = false;
        }
    }
    return true;
}

void VulkanRenderer::destroy_swapchain_views_and_fbs_locked() {
    for (VkFramebuffer fb : swap_framebuffers_) {
        if (fb && vk_.destroyFramebuffer) vk_.destroyFramebuffer(device_, fb, nullptr);
    }
    swap_framebuffers_.clear();
    for (VkImageView iv : swap_views_) {
        if (iv && vk_.destroyImageView) vk_.destroyImageView(device_, iv, nullptr);
    }
    swap_views_.clear();
}

bool VulkanRenderer::recreate_swapchain_locked() {
    if (device_ && vk_.deviceWaitIdle) vk_.deviceWaitIdle(device_);
    librashader_reset_vk();

    const int win_w = window_ ? ANativeWindow_getWidth(window_) : 0;
    const int win_h = window_ ? ANativeWindow_getHeight(window_) : 0;
    if (win_w <= 0 || win_h <= 0) {
        LOGW("Skipping swapchain creation on 0x0 ANativeWindow");
        return false;
    }

    VkSurfaceCapabilitiesKHR caps{};
    if (vk_.getPhysicalDeviceSurfaceCapabilitiesKHR(phys_, surface_, &caps) != VK_SUCCESS) {
        ready_ = false;
        return false;
    }

    const VkSurfaceTransformFlagBitsKHR pre_transform =
        (caps.supportedTransforms & VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR)
            ? VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR
            : caps.currentTransform;
    swap_pre_transform_ = pre_transform;
    swap_current_transform_ = caps.currentTransform;

    const uint32_t req_w = static_cast<uint32_t>(surface_w_ > 0 ? surface_w_ : win_w);
    const uint32_t req_h = static_cast<uint32_t>(surface_h_ > 0 ? surface_h_ : win_h);
    const bool transform_matches = (pre_transform == caps.currentTransform);
    if (transform_matches &&
        caps.currentExtent.width != UINT32_MAX && caps.currentExtent.height != UINT32_MAX &&
        caps.currentExtent.width > 0 && caps.currentExtent.height > 0) {
        swap_extent_ = caps.currentExtent;
    } else {
        const uint32_t max_w = caps.maxImageExtent.width > 0 ? caps.maxImageExtent.width : req_w;
        const uint32_t max_h = caps.maxImageExtent.height > 0 ? caps.maxImageExtent.height : req_h;
        const uint32_t min_w = std::min(caps.minImageExtent.width, max_w);
        const uint32_t min_h = std::min(caps.minImageExtent.height, max_h);
        swap_extent_.width = std::clamp(req_w, min_w, max_w);
        swap_extent_.height = std::clamp(req_h, min_h, max_h);
    }
    if (swap_extent_.width == 0 || swap_extent_.height == 0) {
        ready_ = false;
        return false;
    }

    uint32_t fmt_count = 0;
    vk_.getPhysicalDeviceSurfaceFormatsKHR(phys_, surface_, &fmt_count, nullptr);
    std::vector<VkSurfaceFormatKHR> raw_fmts(fmt_count);
    if (fmt_count > 0) {
        vk_.getPhysicalDeviceSurfaceFormatsKHR(phys_, surface_, &fmt_count, raw_fmts.data());
    }
    std::vector<VkSurfaceFormatKHR> ranked_fmts;
    ranked_fmts.reserve(raw_fmts.size() + 1);
    for (const auto& f : raw_fmts) {
        if (f.format == VK_FORMAT_UNDEFINED) {
            ranked_fmts.push_back({ VK_FORMAT_R8G8B8A8_UNORM, VK_COLOR_SPACE_SRGB_NONLINEAR_KHR });
        } else if (!is_a8b8g8r8_pack32(f.format)) {
            ranked_fmts.push_back(f);
        }
    }
    if (ranked_fmts.empty()) {
        if (!raw_fmts.empty()) {
            ranked_fmts.push_back(raw_fmts[0]);
        } else {
            ranked_fmts.push_back({ VK_FORMAT_R8G8B8A8_UNORM, VK_COLOR_SPACE_SRGB_NONLINEAR_KHR });
        }
    }
    std::stable_sort(ranked_fmts.begin(), ranked_fmts.end(), [](const VkSurfaceFormatKHR& a, const VkSurfaceFormatKHR& b) {
        return rank_surface_format(a) < rank_surface_format(b);
    });

    // Safe tear-free priority: MAILBOX -> FIFO -> FIFO_RELAXED -> IMMEDIATE (SNES-033)
    std::vector<VkPresentModeKHR> avail_pms;
    if (vk_.getPhysicalDeviceSurfacePresentModesKHR) {
        uint32_t pm_count = 0;
        if (vk_.getPhysicalDeviceSurfacePresentModesKHR(phys_, surface_, &pm_count, nullptr) == VK_SUCCESS && pm_count > 0) {
            avail_pms.resize(pm_count);
            vk_.getPhysicalDeviceSurfacePresentModesKHR(phys_, surface_, &pm_count, avail_pms.data());
        }
    }
    std::vector<VkPresentModeKHR> ranked_pms;
    const VkPresentModeKHR pm_order[] = {
        VK_PRESENT_MODE_MAILBOX_KHR,
        VK_PRESENT_MODE_FIFO_KHR,
        VK_PRESENT_MODE_FIFO_RELAXED_KHR,
        VK_PRESENT_MODE_IMMEDIATE_KHR,
    };
    for (VkPresentModeKHR cand : pm_order) {
        if (std::find(avail_pms.begin(), avail_pms.end(), cand) != avail_pms.end()) {
            ranked_pms.push_back(cand);
        }
    }
    if (std::find(ranked_pms.begin(), ranked_pms.end(), VK_PRESENT_MODE_FIFO_KHR) == ranked_pms.end()) {
        ranked_pms.push_back(VK_PRESENT_MODE_FIFO_KHR);
    }

    uint32_t img_count = std::max(2u, caps.minImageCount);
    if (caps.maxImageCount > 0 && img_count > caps.maxImageCount) img_count = caps.maxImageCount;

    VkCompositeAlphaFlagBitsKHR comp_alpha = VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
    if (caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR) {
        comp_alpha = VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
    } else if (caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR) {
        comp_alpha = VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR;
    } else if (caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR) {
        comp_alpha = VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR;
    } else if (caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR) {
        comp_alpha = VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR;
    }

    destroy_swapchain_views_and_fbs_locked();

    VkSwapchainKHR old_swapchain = swapchain_;
    swapchain_ = VK_NULL_HANDLE;

    VkSwapchainKHR new_swapchain = VK_NULL_HANDLE;
    VkSurfaceFormatKHR chosen_fmt = ranked_fmts[0];
    bool created = false;
    for (VkPresentModeKHR pm : ranked_pms) {
        for (const VkSurfaceFormatKHR& sf : ranked_fmts) {
            VkSwapchainCreateInfoKHR sci{};
            sci.sType = VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
            sci.surface = surface_;
            sci.minImageCount = img_count;
            sci.imageFormat = sf.format;
            sci.imageColorSpace = sf.colorSpace;
            sci.imageExtent = swap_extent_;
            sci.imageArrayLayers = 1;
            sci.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
            sci.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
            sci.preTransform = pre_transform;
            sci.compositeAlpha = comp_alpha;
            sci.presentMode = pm;
            sci.clipped = VK_TRUE;
            sci.oldSwapchain = old_swapchain;

            if (vk_.createSwapchainKHR(device_, &sci, nullptr, &new_swapchain) == VK_SUCCESS &&
                new_swapchain != VK_NULL_HANDLE) {
                chosen_fmt = sf;
                created = true;
                break;
            }
            if (old_swapchain != VK_NULL_HANDLE) {
                vk_.destroySwapchainKHR(device_, old_swapchain, nullptr);
                old_swapchain = VK_NULL_HANDLE;
            }
        }
        if (created) break;
    }

    if (old_swapchain != VK_NULL_HANDLE) {
        vk_.destroySwapchainKHR(device_, old_swapchain, nullptr);
        old_swapchain = VK_NULL_HANDLE;
    }
    if (!created && pre_transform != caps.currentTransform) {
        const VkExtent2D fallback_ext =
            (caps.currentExtent.width != UINT32_MAX && caps.currentExtent.height != UINT32_MAX &&
             caps.currentExtent.width > 0 && caps.currentExtent.height > 0)
                ? caps.currentExtent : swap_extent_;
        for (VkPresentModeKHR pm : ranked_pms) {
            for (const VkSurfaceFormatKHR& sf : ranked_fmts) {
                VkSwapchainCreateInfoKHR sci{};
                sci.sType = VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
                sci.surface = surface_;
                sci.minImageCount = img_count;
                sci.imageFormat = sf.format;
                sci.imageColorSpace = sf.colorSpace;
                sci.imageExtent = fallback_ext;
                sci.imageArrayLayers = 1;
                sci.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
                sci.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
                sci.preTransform = caps.currentTransform;
                sci.compositeAlpha = comp_alpha;
                sci.presentMode = pm;
                sci.clipped = VK_TRUE;
                sci.oldSwapchain = VK_NULL_HANDLE;
                if (vk_.createSwapchainKHR(device_, &sci, nullptr, &new_swapchain) == VK_SUCCESS &&
                    new_swapchain != VK_NULL_HANDLE) {
                    chosen_fmt = sf;
                    swap_pre_transform_ = caps.currentTransform;
                    swap_extent_ = fallback_ext;
                    created = true;
                    break;
                }
            }
            if (created) break;
        }
    }
    if (!created) {
        LOGE("vkCreateSwapchainKHR failed across all (presentMode, format) pairs");
        ready_ = false;
        return false;
    }
    swapchain_ = new_swapchain;
    swap_format_ = chosen_fmt.format;

    if (!ensure_present_renderpass_and_pipeline_locked(swap_format_)) {
        LOGE("Failed to build present RenderPass/Pipeline for swap format %d", static_cast<int>(swap_format_));
        ready_ = false;
        return false;
    }

    uint32_t sc_cnt = 0;
    vk_.getSwapchainImagesKHR(device_, swapchain_, &sc_cnt, nullptr);
    swap_images_.resize(sc_cnt);
    if (sc_cnt > 0) {
        vk_.getSwapchainImagesKHR(device_, swapchain_, &sc_cnt, swap_images_.data());
    }
    if (swap_images_.empty()) {
        ready_ = false;
        return false;
    }

    swap_views_.resize(swap_images_.size(), VK_NULL_HANDLE);
    swap_framebuffers_.resize(swap_images_.size(), VK_NULL_HANDLE);
    for (size_t i = 0; i < swap_images_.size(); ++i) {
        VkImageViewCreateInfo ivci{};
        ivci.sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
        ivci.image = swap_images_[i];
        ivci.viewType = VK_IMAGE_VIEW_TYPE_2D;
        ivci.format = swap_format_;
        ivci.subresourceRange = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1 };
        if (vk_.createImageView(device_, &ivci, nullptr, &swap_views_[i]) != VK_SUCCESS) {
            ready_ = false;
            return false;
        }
        VkFramebufferCreateInfo fbci{};
        fbci.sType = VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
        fbci.renderPass = present_rp_;
        fbci.attachmentCount = 1;
        fbci.pAttachments = &swap_views_[i];
        fbci.width = swap_extent_.width;
        fbci.height = swap_extent_.height;
        fbci.layers = 1;
        if (vk_.createFramebuffer(device_, &fbci, nullptr, &swap_framebuffers_[i]) != VK_SUCCESS) {
            ready_ = false;
            return false;
        }
    }

    for (VkSemaphore s : render_done_sems_) {
        if (s && vk_.destroySemaphore) vk_.destroySemaphore(device_, s, nullptr);
    }
    render_done_sems_.assign(swap_images_.size(), VK_NULL_HANDLE);
    VkSemaphoreCreateInfo sem_ci{ VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO, nullptr, 0 };
    for (size_t i = 0; i < swap_images_.size(); ++i) {
        if (vk_.createSemaphore(device_, &sem_ci, nullptr, &render_done_sems_[i]) != VK_SUCCESS) {
            ready_ = false;
            return false;
        }
    }
    return true;
}

void VulkanRenderer::prune_retired_locked(bool all) {
    if (retired_resources_.empty() || !device_) return;
    size_t keep = 0;
    for (size_t i = 0; i < retired_resources_.size(); ++i) {
        auto& e = retired_resources_[i];
        if (all || frame_seq_ >= e.retire_seq + kVkFramesInFlight) {
            if (e.mapped && e.mem && vk_.unmapMemory) { vk_.unmapMemory(device_, e.mem); e.mapped = nullptr; }
            if (e.buf && vk_.destroyBuffer) { vk_.destroyBuffer(device_, e.buf, nullptr); }
            if (e.fb && vk_.destroyFramebuffer) { vk_.destroyFramebuffer(device_, e.fb, nullptr); }
            if (e.view && vk_.destroyImageView) { vk_.destroyImageView(device_, e.view, nullptr); }
            if (e.img && vk_.destroyImage) { vk_.destroyImage(device_, e.img, nullptr); }
            if (e.mem && vk_.freeMemory) { vk_.freeMemory(device_, e.mem, nullptr); }
        } else {
            if (keep != i) retired_resources_[keep] = e;
            ++keep;
        }
    }
    retired_resources_.resize(keep);
}

void VulkanRenderer::destroy_slot_staging_locked(FrameSlot& slot) {
    if (slot.mapped_ptr && slot.staging_mem && vk_.unmapMemory) {
        vk_.unmapMemory(device_, slot.staging_mem);
        slot.mapped_ptr = nullptr;
    }
    if (slot.staging_buf && vk_.destroyBuffer) { vk_.destroyBuffer(device_, slot.staging_buf, nullptr); slot.staging_buf = VK_NULL_HANDLE; }
    if (slot.staging_mem && vk_.freeMemory) { vk_.freeMemory(device_, slot.staging_mem, nullptr); slot.staging_mem = VK_NULL_HANDLE; }
    slot.staging_bytes = 0;
}

void VulkanRenderer::destroy_offscreen_locked(OffscreenTarget& t) {
    if (t.fb && vk_.destroyFramebuffer) { vk_.destroyFramebuffer(device_, t.fb, nullptr); t.fb = VK_NULL_HANDLE; }
    if (t.view && vk_.destroyImageView) { vk_.destroyImageView(device_, t.view, nullptr); t.view = VK_NULL_HANDLE; }
    if (t.img && vk_.destroyImage) { vk_.destroyImage(device_, t.img, nullptr); t.img = VK_NULL_HANDLE; }
    if (t.mem && vk_.freeMemory) { vk_.freeMemory(device_, t.mem, nullptr); t.mem = VK_NULL_HANDLE; }
    t.w = t.h = 0;
    t.layout = VK_IMAGE_LAYOUT_UNDEFINED;
}

} // namespace storm

#endif // ANDROID
