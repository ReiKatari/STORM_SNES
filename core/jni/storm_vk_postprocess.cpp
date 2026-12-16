#ifdef ANDROID

#include "storm_vk_internal.hpp"

namespace storm {

void VulkanRenderer::record_fullscreen_pass(VkCommandBuffer cmd, VkPipeline pipe, OffscreenTarget& dst,
                            VkImageView v0, VkImageView v1, VkImageView v2,
                            bool use_linear, const PushConstantsData& pc, size_t set_idx) {
    VkSampler samp = use_linear ? linear_sampler_ : nearest_sampler_;
    VkDescriptorSet ds = ds_sets_[frame_idx_][set_idx];
    VkDescriptorImageInfo infos[3]{
        { samp, v0, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL },
        { samp, v1, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL },
        { samp, v2, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL },
    };
    VkWriteDescriptorSet writes[3]{};
    for (uint32_t i = 0; i < 3; ++i) {
        writes[i].sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        writes[i].dstSet = ds;
        writes[i].dstBinding = i;
        writes[i].descriptorCount = 1;
        writes[i].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        writes[i].pImageInfo = &infos[i];
    }
    vk_.updateDescriptorSets(device_, 3, writes, 0, nullptr);

    VkRenderPassBeginInfo rpbi{};
    rpbi.sType = VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO;
    rpbi.renderPass = offscreen_rp_;
    rpbi.framebuffer = dst.fb;
    rpbi.renderArea = { {0, 0}, {dst.w, dst.h} };
    vk_.cmdBeginRenderPass(cmd, &rpbi, VK_SUBPASS_CONTENTS_INLINE);
    vk_.cmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pipe);
    vk_.cmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pipe_layout_, 0, 1, &ds, 0, nullptr);
    vk_.cmdPushConstants(cmd, pipe_layout_, VK_SHADER_STAGE_FRAGMENT_BIT, 0, sizeof(PushConstantsData), &pc);
    VkViewport vp{ 0.0f, 0.0f, static_cast<float>(dst.w), static_cast<float>(dst.h), 0.0f, 1.0f };
    VkRect2D sc{ {0, 0}, {dst.w, dst.h} };
    vk_.cmdSetViewport(cmd, 0, 1, &vp);
    vk_.cmdSetScissor(cmd, 0, 1, &sc);
    vk_.cmdDraw(cmd, 4, 1, 0, 0);
    vk_.cmdEndRenderPass(cmd);
    dst.layout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
}

bool VulkanRenderer::render(const uint32_t* rgba, int w, int h,
            int vp_x, int vp_y, int vp_w, int vp_h,
            int display_mode, int rotation_deg,
            float ghosting, float cc_strength,
            bool is_grayscale, bool integer_scaling,
            int cc_mode, float target_fps) {
    std::lock_guard<std::mutex> lock(mu_);
    if (!ready_ || !rgba || w <= 0 || h <= 0 || vp_w <= 0 || vp_h <= 0) return false;

    if (need_recreate_) {
        if (window_ && (ANativeWindow_getWidth(window_) <= 0 || ANativeWindow_getHeight(window_) <= 0)) {
            return true;
        }
        if (!recreate_swapchain_locked()) {
            return false;
        }
        need_recreate_ = false;
    }

    const int sw = static_cast<int>(swap_extent_.width);
    const int sh = static_cast<int>(swap_extent_.height);
    if (sw <= 0 || sh <= 0 || vp_w <= 0 || vp_h <= 0 || swapchain_ == VK_NULL_HANDLE ||
        present_rp_ == VK_NULL_HANDLE || present_pipe_ == VK_NULL_HANDLE) {
        return false;
    }

    const uint32_t fi = frame_idx_;
    FrameSlot& slot = frames_[fi];
    VkResult wf = vk_.waitForFences(device_, 1, &slot.in_flight, VK_TRUE, 50000000ULL);
    if (wf == VK_TIMEOUT) {
        return true;
    }
    if (wf == VK_ERROR_DEVICE_LOST) {
        ready_ = false;
        return false;
    }
    if (wf != VK_SUCCESS) {
        need_recreate_ = true;
        return false;
    }
    ++frame_seq_;
    prune_retired_locked(false);

    const PostProcessParams post = get_post_process_params();
    const bool fg_midpoint = post.frame_gen_enabled &&
                             post.frame_gen_alpha > 0.01f &&
                             post.frame_gen_alpha < 0.99f;

    const uint64_t cur_seq = pp_get_frame_seq();
    const size_t raw_count = static_cast<size_t>(w) * static_cast<size_t>(h);
    const size_t frame_bytes = raw_count * 4;

    if (!ensure_raw_images_locked(static_cast<uint32_t>(w), static_cast<uint32_t>(h))) return false;
    if (!ensure_staging_locked(slot, frame_bytes)) return false;

    const bool size_changed = (cached_w_ != w || cached_h_ != h || raw_mirror_[0].size() != raw_count);
    bool upload_needed = size_changed || (last_uploaded_seq_ != cur_seq) || !raw_valid_[cur_raw_];
    if (size_changed) {
        raw_mirror_[0].assign(rgba, rgba + raw_count);
        raw_mirror_[1].assign(rgba, rgba + raw_count);
        cached_w_ = w;
        cached_h_ = h;
        cur_raw_ = 0;
        raw_valid_[0] = false;
        raw_valid_[1] = false;
        fsr3_history_valid_ = false;
        fsr3_frame_idx_ = 0;
        last_uploaded_seq_ = cur_seq;
        upload_needed = true;
    } else if (last_uploaded_seq_ != cur_seq) {
        cur_raw_ ^= 1;
        last_uploaded_seq_ = cur_seq;
        upload_needed = true;
    }

    int dirty_min_y = 0;
    int dirty_max_y = h - 1;
    bool full_upload = !raw_valid_[cur_raw_];
    if (upload_needed) {
        if (!full_upload) {
            const bool use_simd = post.storm_compiler_enabled;
            const uint8_t* new_bytes = reinterpret_cast<const uint8_t*>(rgba);
            const uint8_t* old_bytes = reinterpret_cast<const uint8_t*>(raw_mirror_[cur_raw_].data());
            const size_t row_bytes = static_cast<size_t>(w) * 4;
            dirty_min_y = h;
            dirty_max_y = -1;
            for (int y = 0; y < h; ++y) {
                const uint8_t* nr = new_bytes + static_cast<size_t>(y) * row_bytes;
                const uint8_t* orow = old_bytes + static_cast<size_t>(y) * row_bytes;
                bool row_dirty = false;
                size_t off = 0;
                for (; off + 64 <= row_bytes; off += 64) {
                    if (StormCompiler::diff_segment_64(nr + off, orow + off, use_simd) != 0) {
                        row_dirty = true;
                        break;
                    }
                }
                if (!row_dirty && off < row_bytes && std::memcmp(nr + off, orow + off, row_bytes - off) != 0) {
                    row_dirty = true;
                }
                if (row_dirty) {
                    if (y < dirty_min_y) dirty_min_y = y;
                    dirty_max_y = y;
                }
            }
            if (dirty_max_y < dirty_min_y) upload_needed = false;
        }

        if (upload_needed) {
            if (full_upload) {
                dirty_min_y = 0;
                dirty_max_y = h - 1;
            }
            const size_t row_bytes = static_cast<size_t>(w) * 4;
            const size_t copy_offset = static_cast<size_t>(dirty_min_y) * row_bytes;
            const size_t copy_bytes = static_cast<size_t>(dirty_max_y - dirty_min_y + 1) * row_bytes;
            std::memcpy(reinterpret_cast<uint8_t*>(raw_mirror_[cur_raw_].data()) + copy_offset,
                        reinterpret_cast<const uint8_t*>(rgba) + copy_offset, copy_bytes);
            if (slot.mapped_ptr) {
                std::memcpy(slot.mapped_ptr,
                            reinterpret_cast<const uint8_t*>(rgba) + copy_offset, copy_bytes);
            }
        }
    }

    const int dx0 = std::clamp(vp_x, 0, sw - 1);
    const int dx1 = std::clamp(vp_x + vp_w, dx0 + 1, sw);
    const int dy0 = std::clamp(vp_y, 0, sh - 1);
    const int dy1 = std::clamp(vp_y + vp_h, dy0 + 1, sh);
    const uint32_t dst_w = static_cast<uint32_t>(dx1 - dx0);
    const uint32_t dst_h = static_cast<uint32_t>(dy1 - dy0);

    const int prev_raw = cur_raw_ ^ 1;
    const bool can_gpu_post = gpu_post_ready_ && ds_pool_ != VK_NULL_HANDLE;
    const bool want_fg = can_gpu_post && fg_midpoint && fg_pipe_ != VK_NULL_HANDLE &&
                         ensure_offscreen_locked(fg_targets_[fi], static_cast<uint32_t>(w), static_cast<uint32_t>(h));

    int raw_fsr = post.fsr_mode;
    if (raw_fsr == 0) {
        if (display_mode == 7) raw_fsr = 1;
        else if (display_mode == 8) raw_fsr = 2;
    }
    const int eff_fsr = (!librashader_has_preset() && can_gpu_post && (raw_fsr == 1 || raw_fsr == 2))
        ? raw_fsr : 0;

    uint32_t fsr_st_w = static_cast<uint32_t>(w);
    uint32_t fsr_st_h = static_cast<uint32_t>(h);
    bool run_fsr_gpu = false;
    if (eff_fsr != 0 && rcas_pipe_ != VK_NULL_HANDLE) {
        const float q_scale = fsr_quality_scale(post.fsr_quality);
        const uint32_t max_w = std::max(static_cast<uint32_t>(w), dst_w);
        const uint32_t max_h = std::max(static_cast<uint32_t>(h), dst_h);
        const uint32_t min_w = std::min(static_cast<uint32_t>(w), dst_w);
        const uint32_t min_h = std::min(static_cast<uint32_t>(h), dst_h);
        const uint32_t desired_w = static_cast<uint32_t>(std::lround(static_cast<float>(dst_w) * q_scale));
        const uint32_t desired_h = static_cast<uint32_t>(std::lround(static_cast<float>(dst_h) * q_scale));
        fsr_st_w = std::max(1u, std::clamp(desired_w, min_w, max_w));
        fsr_st_h = std::max(1u, std::clamp(desired_h, min_h, max_h));
        const bool need_hist = (eff_fsr == 2);
        const bool stage_pipe_ok = (eff_fsr == 1) ? (easu_pipe_ != VK_NULL_HANDLE) : (temporal_pipe_ != VK_NULL_HANDLE);
        if (stage_pipe_ok && ensure_fsr_targets_locked(fi, fsr_st_w, fsr_st_h, dst_w, dst_h, need_hist)) {
            run_fsr_gpu = true;
        }
    }

    const bool want_librashader = !run_fsr_gpu && librashader_has_preset() &&
                                  ensure_offscreen_locked(shader_out_targets_[fi], dst_w, dst_h);

    uint32_t d3_in_w = static_cast<uint32_t>(w);
    uint32_t d3_in_h = static_cast<uint32_t>(h);
    if (run_fsr_gpu || want_librashader) { d3_in_w = dst_w; d3_in_h = dst_h; }

    const uint32_t d3_out_w = (post.depth_3d_mode == 3 && d3_in_w < 384u) ? (d3_in_w * 2u) : d3_in_w;
    const uint32_t d3_out_h = d3_in_h;
    const bool want_depth3d = can_gpu_post && (post.depth_3d_mode != 0) && depth3d_pipe_ != VK_NULL_HANDLE &&
                              ensure_offscreen_locked(depth_targets_[fi], d3_out_w, d3_out_h);

    uint32_t img_idx = 0;
    VkResult acq = vk_.acquireNextImageKHR(device_, swapchain_, 50000000ULL, slot.img_avail, VK_NULL_HANDLE, &img_idx);
    if (acq == VK_TIMEOUT) {
        return true;
    }
    if (acq == VK_ERROR_OUT_OF_DATE_KHR) {
        need_recreate_ = true;
        return true;
    }
    if (acq == VK_ERROR_SURFACE_LOST_KHR || acq == VK_ERROR_DEVICE_LOST) {
        ready_ = false;
        return false;
    }
    if (acq != VK_SUCCESS && acq != VK_SUBOPTIMAL_KHR) {
        return false;
    }
    // From this point on, slot.img_avail IS signaled (SNES-032: never leak/reuse signaled img_avail).
    if (img_idx >= swap_images_.size() || img_idx >= swap_framebuffers_.size() || img_idx >= render_done_sems_.size()) {
        recreate_frame_img_avail_locked(slot);
        need_recreate_ = true;
        return true;
    }
    const bool acq_suboptimal = (acq == VK_SUBOPTIMAL_KHR);

    vk_.resetCommandBuffer(slot.cmd, 0);
    VkCommandBufferBeginInfo bi{
        VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO, nullptr, VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT, nullptr
    };
    vk_.beginCommandBuffer(slot.cmd, &bi);

    if (upload_needed) {
        const uint32_t dirty_h = static_cast<uint32_t>(dirty_max_y - dirty_min_y + 1);
        if (full_upload) raw_targets_[cur_raw_].layout = VK_IMAGE_LAYOUT_UNDEFINED;
        transition_target(slot.cmd, raw_targets_[cur_raw_],
                          VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                          VK_ACCESS_TRANSFER_WRITE_BIT,
                          VK_PIPELINE_STAGE_TRANSFER_BIT);
        VkBufferImageCopy region{};
        region.bufferOffset = 0;
        region.imageSubresource = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1 };
        region.imageOffset = { 0, dirty_min_y, 0 };
        region.imageExtent = { static_cast<uint32_t>(w), dirty_h, 1 };
        vk_.cmdCopyBufferToImage(slot.cmd, slot.staging_buf, raw_targets_[cur_raw_].img,
                                 VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &region);
        raw_valid_[cur_raw_] = true;

        if (!raw_valid_[prev_raw]) {
            raw_targets_[prev_raw].layout = VK_IMAGE_LAYOUT_UNDEFINED;
            transition_target(slot.cmd, raw_targets_[prev_raw],
                              VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                              VK_ACCESS_TRANSFER_WRITE_BIT,
                              VK_PIPELINE_STAGE_TRANSFER_BIT);
            vk_.cmdCopyBufferToImage(slot.cmd, slot.staging_buf, raw_targets_[prev_raw].img,
                                     VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &region);
            transition_target(slot.cmd, raw_targets_[prev_raw],
                              VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                              VK_ACCESS_SHADER_READ_BIT,
                              VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
            raw_valid_[prev_raw] = true;
        }
    }

    OffscreenTarget* active_src = &raw_targets_[cur_raw_];

    // 1. Optional GPU Frame Generation midpoint pass
    if (want_fg) {
        transition_target(slot.cmd, raw_targets_[prev_raw], VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                          VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
        transition_target(slot.cmd, raw_targets_[cur_raw_], VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                          VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
        PushConstantsData pc{};
        pc.v0[0] = 1.0f / static_cast<float>(w);
        pc.v0[1] = 1.0f / static_cast<float>(h);
        pc.v0[2] = post.frame_gen_alpha;
        record_fullscreen_pass(slot.cmd, fg_pipe_, fg_targets_[fi],
                               raw_targets_[prev_raw].view, raw_targets_[cur_raw_].view, raw_targets_[cur_raw_].view,
                               false, pc, 0);
        active_src = &fg_targets_[fi];
    }

    OffscreenTarget* final_img = active_src;
    uint32_t final_w = active_src->w;
    uint32_t final_h = active_src->h;
    bool force_linear_sampler = false;
    bool bypass_display_mode = false;
    const ColorCorrectionProfile& cc_prof = get_color_correction_profile(cc_mode);
    const float eff_cc_strength = (cc_mode == STORM_COLOR_CORRECTION_DISABLED) ? 0.0f : std::clamp(cc_strength, 0.0f, 1.0f);

    // 2. Librashader .slangp OR GPU FSR1/FSR3
    bool shaded = false;
    if (want_librashader) {
        OffscreenTarget& sh_out = shader_out_targets_[fi];
        transition_target(slot.cmd, *active_src, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                          VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
        transition_target(slot.cmd, sh_out, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                          VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_READ_BIT,
                          VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT);
        shaded = librashader_apply_vk(
            instance_, phys_, device_, queue_, vk_.getInstanceProcAddr, slot.cmd,
            active_src->img, VK_FORMAT_R8G8B8A8_UNORM, active_src->w, active_src->h,
            sh_out.img, VK_FORMAT_R8G8B8A8_UNORM, dst_w, dst_h,
            static_cast<uint32_t>(swap_images_.size()), rotation_deg, target_fps);
        if (shaded) {
            sh_out.layout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
            final_img = &sh_out;
            final_w = dst_w;
            final_h = dst_h;
            force_linear_sampler = true;
            bypass_display_mode = true;
        }
    } else if (run_fsr_gpu) {
        transition_target(slot.cmd, *active_src, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                          VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
        transition_target(slot.cmd, raw_targets_[prev_raw], VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                          VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);

        const float sharp = std::clamp(post.rcas_sharpness + fsr_quality_sharpness_bias(post.fsr_quality), 0.0f, 1.0f);
        OffscreenTarget& st1 = fsr_stage1_targets_[fi];
        OffscreenTarget& rcas_out = fsr_rcas_targets_[fi];
        if (eff_fsr == 1) {
            PushConstantsData epc{};
            epc.v0[0] = static_cast<float>(w);
            epc.v0[1] = static_cast<float>(h);
            epc.v0[2] = 1.0f / static_cast<float>(w);
            epc.v0[3] = 1.0f / static_cast<float>(h);
            record_fullscreen_pass(slot.cmd, easu_pipe_, st1,
                                   active_src->view, raw_targets_[prev_raw].view, raw_targets_[prev_raw].view,
                                   false, epc, 1);
        } else {
            transition_target(slot.cmd, fsr_history_target_, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                              VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
            const float jx = (vk_halton_seq((fsr3_frame_idx_ & 15) + 1, 2) - 0.5f) * 0.5f;
            const float jy = (vk_halton_seq((fsr3_frame_idx_ & 15) + 1, 3) - 0.5f) * 0.5f;
            PushConstantsData tpc{};
            tpc.v0[0] = static_cast<float>(w);
            tpc.v0[1] = static_cast<float>(h);
            tpc.v0[2] = 1.0f / static_cast<float>(w);
            tpc.v0[3] = 1.0f / static_cast<float>(h);
            tpc.v1[0] = 1.0f / static_cast<float>(fsr_st_w);
            tpc.v1[1] = 1.0f / static_cast<float>(fsr_st_h);
            tpc.v1[2] = jx;
            tpc.v1[3] = jy;
            tpc.v2[0] = fsr3_history_valid_ ? 0.0f : 1.0f;
            tpc.v2[2] = post.fsr_reactive_strength;
            record_fullscreen_pass(slot.cmd, temporal_pipe_, st1,
                                   active_src->view, raw_targets_[prev_raw].view, fsr_history_target_.view,
                                   false, tpc, 1);
        }

        PushConstantsData rpc{};
        rpc.v0[0] = 1.0f / static_cast<float>(fsr_st_w);
        rpc.v0[1] = 1.0f / static_cast<float>(fsr_st_h);
        rpc.v0[2] = sharp;
        rpc.v0[3] = eff_cc_strength;
        rpc.v1[0] = cc_prof.matrix[0]; rpc.v1[1] = cc_prof.matrix[3]; rpc.v1[2] = cc_prof.matrix[6]; rpc.v1[3] = cc_prof.gamma;
        rpc.v2[0] = cc_prof.matrix[1]; rpc.v2[1] = cc_prof.matrix[4]; rpc.v2[2] = cc_prof.matrix[7]; rpc.v2[3] = cc_prof.contrast;
        rpc.v3[0] = cc_prof.matrix[2]; rpc.v3[1] = cc_prof.matrix[5]; rpc.v3[2] = cc_prof.matrix[8]; rpc.v3[3] = cc_prof.brightness;
        record_fullscreen_pass(slot.cmd, rcas_pipe_, rcas_out,
                               st1.view, st1.view, st1.view,
                               true, rpc, 2);

        if (eff_fsr == 2) {
            std::swap(st1, fsr_history_target_);
            fsr3_history_valid_ = true;
            fsr3_frame_idx_ = (fsr3_frame_idx_ + 1) & 15;
        }

        final_img = &rcas_out;
        final_w = dst_w;
        final_h = dst_h;
        force_linear_sampler = true;
        bypass_display_mode = true;
    }

    // 3. Optional GPU 2.5D Depth3D pass (preserves builtin display_mode filters)
    if (want_depth3d) {
        transition_target(slot.cmd, *final_img, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                          VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
        PushConstantsData dpc{};
        dpc.v0[0] = 1.0f / static_cast<float>(std::max(1u, final_w));
        dpc.v0[1] = 1.0f / static_cast<float>(std::max(1u, final_h));
        dpc.v0[2] = static_cast<float>(post.depth_3d_mode);
        dpc.v0[3] = post.depth_3d_strength;
        dpc.v1[0] = post.depth_tilt_x;
        dpc.v1[1] = post.depth_tilt_y;
        OffscreenTarget& d3_out = depth_targets_[fi];
        record_fullscreen_pass(slot.cmd, depth3d_pipe_, d3_out,
                               final_img->view, final_img->view, final_img->view,
                               true, dpc, 3);
        final_img = &d3_out;
        final_w = d3_out.w;
        final_h = d3_out.h;
        if (post.depth_3d_mode == 3) force_linear_sampler = true;
    }

    // 4. Final Swapchain Present RenderPass
    transition_target(slot.cmd, *final_img, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                      VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
    transition_target(slot.cmd, raw_targets_[prev_raw], VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                      VK_ACCESS_SHADER_READ_BIT, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);

    const int present_mode = bypass_display_mode ? 1 : std::clamp(display_mode, 0, 8);
    const bool use_linear_present_sampler = force_linear_sampler || (present_mode == 1) || (present_mode == 6 && integer_scaling);
    VkSampler present_samp = use_linear_present_sampler ? linear_sampler_ : nearest_sampler_;
    VkImageView prev_view = (bypass_display_mode || want_depth3d) ? final_img->view : raw_targets_[prev_raw].view;
    VkDescriptorSet present_ds = present_ds_sets_[fi];
    VkDescriptorImageInfo p_img_infos[2]{
        { present_samp, final_img->view, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL },
        { present_samp, prev_view, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL },
    };
    VkWriteDescriptorSet p_writes[2]{};
    for (uint32_t i = 0; i < 2; ++i) {
        p_writes[i].sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        p_writes[i].dstSet = present_ds;
        p_writes[i].dstBinding = i;
        p_writes[i].descriptorCount = 1;
        p_writes[i].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        p_writes[i].pImageInfo = &p_img_infos[i];
    }
    vk_.updateDescriptorSets(device_, 2, p_writes, 0, nullptr);

    VkClearValue clear_black{};
    clear_black.color = {{0.0f, 0.0f, 0.0f, 1.0f}};
    VkRenderPassBeginInfo rpbi{};
    rpbi.sType = VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO;
    rpbi.renderPass = present_rp_;
    rpbi.framebuffer = swap_framebuffers_[img_idx];
    rpbi.renderArea = { {0, 0}, swap_extent_ };
    rpbi.clearValueCount = 1;
    rpbi.pClearValues = &clear_black;

    vk_.cmdBeginRenderPass(slot.cmd, &rpbi, VK_SUBPASS_CONTENTS_INLINE);
    vk_.cmdBindPipeline(slot.cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, present_pipe_);
    vk_.cmdBindDescriptorSets(slot.cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, present_pipe_layout_, 0, 1, &present_ds, 0, nullptr);

    const int rot_quad = shaded ? 0 : ((((rotation_deg % 360) + 360) % 360) / 90 & 3);
    PresentPushConstants ppc{};
    ppc.src_w = static_cast<float>(std::max(1u, final_w));
    ppc.src_h = static_cast<float>(std::max(1u, final_h));
    ppc.vp_w = static_cast<float>(std::max(1u, dst_w));
    ppc.vp_h = static_cast<float>(std::max(1u, dst_h));
    ppc.display_mode = static_cast<float>(present_mode);
    ppc.ghosting = (bypass_display_mode || want_depth3d) ? 0.0f : std::clamp(ghosting, 0.0f, 1.0f);
    ppc.cc_strength = run_fsr_gpu ? 0.0f : eff_cc_strength;
    ppc.is_grayscale = (is_grayscale && !shaded) ? 1.0f : 0.0f;
    ppc.integer_scaling = integer_scaling ? 1.0f : 0.0f;
    ppc.is_srgb_swapchain = is_srgb_swapchain_format(swap_format_) ? 1.0f : 0.0f;
    ppc.cc_gamma = cc_prof.gamma;
    ppc.cc_contrast = cc_prof.contrast;
    ppc.cc_col0[0] = cc_prof.matrix[0];
    ppc.cc_col0[1] = cc_prof.matrix[3];
    ppc.cc_col0[2] = cc_prof.matrix[6];
    ppc.cc_col0[3] = cc_prof.brightness;
    ppc.cc_col1[0] = cc_prof.matrix[1];
    ppc.cc_col1[1] = cc_prof.matrix[4];
    ppc.cc_col1[2] = cc_prof.matrix[7];
    ppc.cc_col1[3] = static_cast<float>(rot_quad);
    ppc.cc_col2[0] = cc_prof.matrix[2];
    ppc.cc_col2[1] = cc_prof.matrix[5];
    ppc.cc_col2[2] = cc_prof.matrix[8];
    vk_.cmdPushConstants(slot.cmd, present_pipe_layout_,
                         VK_SHADER_STAGE_VERTEX_BIT | VK_SHADER_STAGE_FRAGMENT_BIT,
                         0, sizeof(PresentPushConstants), &ppc);

    VkViewport vp{ static_cast<float>(dx0), static_cast<float>(dy0),
                   static_cast<float>(dst_w), static_cast<float>(dst_h), 0.0f, 1.0f };
    VkRect2D sc{ {dx0, dy0}, {dst_w, dst_h} };
    vk_.cmdSetViewport(slot.cmd, 0, 1, &vp);
    vk_.cmdSetScissor(slot.cmd, 0, 1, &sc);
    vk_.cmdDraw(slot.cmd, 3, 1, 0, 0);
    vk_.cmdEndRenderPass(slot.cmd);

    vk_.endCommandBuffer(slot.cmd);

    VkSemaphore render_done = render_done_sems_[img_idx];
    VkPipelineStageFlags wait_stage = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    VkSubmitInfo si{};
    si.sType = VK_STRUCTURE_TYPE_SUBMIT_INFO;
    si.waitSemaphoreCount = 1;
    si.pWaitSemaphores = &slot.img_avail;
    si.pWaitDstStageMask = &wait_stage;
    si.commandBufferCount = 1;
    si.pCommandBuffers = &slot.cmd;
    si.signalSemaphoreCount = 1;
    si.pSignalSemaphores = &render_done;

    vk_.resetFences(device_, 1, &slot.in_flight);
    VkResult sr = vk_.queueSubmit(queue_, 1, &si, slot.in_flight);
    if (sr != VK_SUCCESS) {
        recreate_frame_img_avail_locked(slot);
        if (slot.in_flight) {
            vk_.destroyFence(device_, slot.in_flight, nullptr);
            slot.in_flight = VK_NULL_HANDLE;
        }
        VkFenceCreateInfo fence_ci{ VK_STRUCTURE_TYPE_FENCE_CREATE_INFO, nullptr, VK_FENCE_CREATE_SIGNALED_BIT };
        vk_.createFence(device_, &fence_ci, nullptr, &slot.in_flight);
        if (sr == VK_ERROR_DEVICE_LOST || sr == VK_ERROR_SURFACE_LOST_KHR) {
            ready_ = false;
        } else {
            need_recreate_ = true;
        }
        return false;
    }

    VkPresentInfoKHR pi{};
    pi.sType = VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;
    pi.waitSemaphoreCount = 1;
    pi.pWaitSemaphores = &render_done;
    pi.swapchainCount = 1;
    pi.pSwapchains = &swapchain_;
    pi.pImageIndices = &img_idx;
    VkResult pr = vk_.queuePresentKHR(queue_, &pi);
    if (pr == VK_ERROR_SURFACE_LOST_KHR || pr == VK_ERROR_DEVICE_LOST) {
        ready_ = false;
        return false;
    }
    const bool rotated_suboptimal = (pr == VK_SUBOPTIMAL_KHR || acq_suboptimal) &&
                                    (swap_pre_transform_ != swap_current_transform_);
    bool extent_changed = false;
    if ((pr == VK_SUBOPTIMAL_KHR || acq_suboptimal) && rotated_suboptimal && window_) {
        const int cw = ANativeWindow_getWidth(window_);
        const int ch = ANativeWindow_getHeight(window_);
        if (cw > 0 && ch > 0 &&
            (static_cast<uint32_t>(cw) != swap_extent_.width || static_cast<uint32_t>(ch) != swap_extent_.height)) {
            extent_changed = true;
        }
    }
    if (pr == VK_ERROR_OUT_OF_DATE_KHR || ((pr == VK_SUBOPTIMAL_KHR || acq_suboptimal) && (!rotated_suboptimal || extent_changed))) {
        need_recreate_ = true;
    } else if (pr != VK_SUCCESS && pr != VK_SUBOPTIMAL_KHR) {
        return false;
    }

    frame_idx_ = (frame_idx_ + 1) % kVkFramesInFlight;
    return true;
}

} // namespace storm

#endif // ANDROID
