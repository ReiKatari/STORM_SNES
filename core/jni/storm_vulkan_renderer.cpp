#ifdef ANDROID

#include "storm_vk_internal.hpp"
#include <dirent.h>
#include <unistd.h>


namespace {
std::mutex& g_last_vk_drv_mu() { static std::mutex m; return m; }
std::string& g_last_vk_drv_str() { static std::string s; return s; }
void g_last_vk_driver_info_set(const std::string& v) {
    std::lock_guard<std::mutex> lk(g_last_vk_drv_mu());
    g_last_vk_drv_str() = v;
}
} // namespace
namespace storm {
std::string vk_last_driver_info() {
    std::lock_guard<std::mutex> lk(g_last_vk_drv_mu());
    return g_last_vk_drv_str();
}
} // namespace storm

namespace storm {

std::mutex g_vk_cache_dir_mu;
std::string g_vk_cache_dir;

void* VkFuncs::try_open_direct_icd(const std::string& driver_path, PFN_vkGetInstanceProcAddr& out_get) {
    out_get = nullptr;
    if (driver_path.empty()) return nullptr;
    void* h = dlopen(driver_path.c_str(), RTLD_NOW | RTLD_LOCAL);
    if (!h) {
        LOGW("Direct ICD dlopen failed for %s: %s", driver_path.c_str(), dlerror() ? dlerror() : "unknown");
        return nullptr;
    }

    auto get = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(h, "vk_icdGetInstanceProcAddr"));
    if (!get) {
        return nullptr;
    }

    auto negotiate = reinterpret_cast<PFN_vk_icdNegotiateLoaderICDInterfaceVersion>(
        dlsym(h, "vk_icdNegotiateLoaderICDInterfaceVersion"));
    if (!negotiate) {
        negotiate = reinterpret_cast<PFN_vk_icdNegotiateLoaderICDInterfaceVersion>(
            get(VK_NULL_HANDLE, "vk_icdNegotiateLoaderICDInterfaceVersion"));
    }
    uint32_t iface_ver = 5;
    if (negotiate) {
        const VkResult nres = negotiate(&iface_ver);
        if (nres != VK_SUCCESS || iface_ver < 4) {
            LOGW("Direct ICD interface version rejected (%u, res=%d)", iface_ver, static_cast<int>(nres));
            return nullptr;
        }
    }

    auto enum_exts = reinterpret_cast<PFN_vkEnumerateInstanceExtensionProperties>(
        get(VK_NULL_HANDLE, "vkEnumerateInstanceExtensionProperties"));
    uint32_t ext_cnt = 0;
    if (!get(VK_NULL_HANDLE, "vkCreateInstance") || !enum_exts ||
        enum_exts(nullptr, &ext_cnt, nullptr) != VK_SUCCESS || ext_cnt == 0) {
        return nullptr;
    }

    std::vector<VkExtensionProperties> exts(ext_cnt);
    if (enum_exts(nullptr, &ext_cnt, exts.data()) != VK_SUCCESS) {
        return nullptr;
    }
    auto has_ext = [&](const char* name) {
        for (uint32_t i = 0; i < ext_cnt; ++i) {
            if (std::strcmp(exts[i].extensionName, name) == 0) return true;
        }
        return false;
    };
    if (!has_ext(VK_KHR_SURFACE_EXTENSION_NAME) || !has_ext(VK_KHR_ANDROID_SURFACE_EXTENSION_NAME)) {
        LOGW("Direct ICD missing required surface extensions on %s", driver_path.c_str());
        return nullptr;
    }

    out_get = get;
    return h;
}

bool VkFuncs::load_library(const std::string& custom_driver_path,
                  const std::string& native_lib_dir,
                  const std::string& tmp_dir) {
    safe_close_vk_lib(lib, using_custom_driver);
    getInstanceProcAddr = nullptr;
    getDeviceProcAddr = nullptr;
    enumerateInstanceExtensionProperties = nullptr;
    createInstance = nullptr;
    using_custom_driver = false;
    using_direct_icd = false;

    if (!custom_driver_path.empty()) {
        const bool is_panvk_or_mali =
            vk_contains_ci(custom_driver_path, "panvk") ||
            vk_contains_ci(custom_driver_path, "panfrost") ||
            vk_contains_ci(custom_driver_path, "malisx2") ||
            vk_contains_ci(custom_driver_path, "mali");

        if (is_panvk_or_mali) {
            setenv("PAN_I_WANT_A_BROKEN_VULKAN_DRIVER", "1", 1);
            setenv("MESA_NO_ERROR", "1", 1);
            if (post_process_state().storm_compiler_enabled.load(std::memory_order_relaxed)) {
                setenv("PAN_MESA_DEBUG", "gofaster", 0);
            }
            // Mali/PanVK: Tier-1 Direct ICD first
            PFN_vkGetInstanceProcAddr icd_get = nullptr;
            lib = try_open_direct_icd(custom_driver_path, icd_get);
            if (lib && icd_get) {
                getInstanceProcAddr = icd_get;
                using_custom_driver = true;
                using_direct_icd = true;
                LOGI("Loaded custom Mali/PanVK ICD via Direct ICD: %s", custom_driver_path.c_str());
            }
        } else {
            // Clear any prior Mali/PanVK env overrides when loading Turnip/Adreno or other ICDs (SNES-035)
            unsetenv("PAN_I_WANT_A_BROKEN_VULKAN_DRIVER");
            unsetenv("MESA_NO_ERROR");
            unsetenv("PAN_MESA_DEBUG");

#if defined(STORM_HAS_ADRENOTOOLS) && defined(__aarch64__)
            // Adreno/Turnip: libadrenotools MUST run before direct dlopen (SNES-035)
            if (!native_lib_dir.empty()) {
                std::string drv_dir, drv_name;
                vk_split_dir_and_file(custom_driver_path, drv_dir, drv_name);
                if (!drv_dir.empty() && !drv_name.empty()) {
                    const char* tmp_ptr = (android_get_device_api_level() < 29 && !tmp_dir.empty())
                        ? tmp_dir.c_str() : nullptr;
                    lib = adrenotools_open_libvulkan(
                        RTLD_NOW | RTLD_LOCAL,
                        ADRENOTOOLS_DRIVER_CUSTOM,
                        tmp_ptr,
                        native_lib_dir.c_str(),
                        drv_dir.c_str(),
                        drv_name.c_str(),
                        nullptr,
                        nullptr);
                    if (lib) {
                        using_custom_driver = true;
                        LOGI("Loaded custom Turnip/Adreno driver via libadrenotools: %s", drv_name.c_str());
                    }
                }
            }
#else
            (void)native_lib_dir;
            (void)tmp_dir;
#endif
            if (!lib) {
                PFN_vkGetInstanceProcAddr icd_get = nullptr;
                lib = try_open_direct_icd(custom_driver_path, icd_get);
                if (lib && icd_get) {
                    getInstanceProcAddr = icd_get;
                    using_custom_driver = true;
                    using_direct_icd = true;
                    LOGI("Loaded custom Vulkan driver via Direct ICD fallback: %s", custom_driver_path.c_str());
                }
            }
        }
    } else {
        unsetenv("PAN_I_WANT_A_BROKEN_VULKAN_DRIVER");
        unsetenv("MESA_NO_ERROR");
        unsetenv("PAN_MESA_DEBUG");
    }

    if (!lib) {
        if (!custom_driver_path.empty()) {
            LOGW("Custom Vulkan driver (%s) failed, falling back to system libvulkan.so", custom_driver_path.c_str());
        }
        lib = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    }
    if (!lib) {
        LOGE("Failed to dlopen libvulkan.so");
        return false;
    }

    if (!getInstanceProcAddr) {
        getInstanceProcAddr = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(lib, "vkGetInstanceProcAddr"));
        if (!getInstanceProcAddr) {
            getInstanceProcAddr = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(lib, "vk_icdGetInstanceProcAddr"));
        }
    }
    if (!getInstanceProcAddr) {
        safe_close_vk_lib(lib, using_custom_driver);
        return false;
    }
    enumerateInstanceExtensionProperties = reinterpret_cast<PFN_vkEnumerateInstanceExtensionProperties>(
        getInstanceProcAddr(VK_NULL_HANDLE, "vkEnumerateInstanceExtensionProperties"));
    if (!enumerateInstanceExtensionProperties && !using_direct_icd && lib) {
        enumerateInstanceExtensionProperties = reinterpret_cast<PFN_vkEnumerateInstanceExtensionProperties>(
            dlsym(lib, "vkEnumerateInstanceExtensionProperties"));
    }
    createInstance = reinterpret_cast<PFN_vkCreateInstance>(
        getInstanceProcAddr(VK_NULL_HANDLE, "vkCreateInstance"));
    if (!createInstance && !using_direct_icd && lib) {
        createInstance = reinterpret_cast<PFN_vkCreateInstance>(dlsym(lib, "vkCreateInstance"));
    }
    if (!createInstance) {
        safe_close_vk_lib(lib, using_custom_driver);
        getInstanceProcAddr = nullptr;
        return false;
    }
    return true;
}

bool VkFuncs::check_required_instance_extensions() const {
    if (!enumerateInstanceExtensionProperties) return true;
    uint32_t ext_cnt = 0;
    if (enumerateInstanceExtensionProperties(nullptr, &ext_cnt, nullptr) != VK_SUCCESS || ext_cnt == 0) {
        return false;
    }
    std::vector<VkExtensionProperties> exts(ext_cnt);
    if (enumerateInstanceExtensionProperties(nullptr, &ext_cnt, exts.data()) != VK_SUCCESS) {
        return false;
    }
    auto has = [&](const char* name) {
        for (const auto& e : exts) {
            if (std::strcmp(e.extensionName, name) == 0) return true;
        }
        return false;
    };
    return has(VK_KHR_SURFACE_EXTENSION_NAME) && has(VK_KHR_ANDROID_SURFACE_EXTENSION_NAME);
}

uint32_t VkFuncs::query_instance_version() const {
    if (!getInstanceProcAddr) return VK_API_VERSION_1_0;
    auto fn = reinterpret_cast<PFN_vkEnumerateInstanceVersion>(
        getInstanceProcAddr(VK_NULL_HANDLE, "vkEnumerateInstanceVersion"));
    uint32_t ver = VK_API_VERSION_1_0;
    if (fn && fn(&ver) == VK_SUCCESS && ver >= VK_API_VERSION_1_0) {
        return ver;
    }
    return VK_API_VERSION_1_0;
}

bool VulkanRenderer::probe_info(std::string& out_device_name,
                std::string& out_device_api_ver,
                std::string& out_instance_api_ver,
                const std::string& custom_driver_path,
                const std::string& native_lib_dir,
                const std::string& tmp_dir) {
    std::lock_guard<std::mutex> lock(mu_);
    const uint64_t drv_mtime = vk_query_file_mtime(custom_driver_path);
    if (probed_once_ && probe_ok_ &&
        custom_driver_path == probed_driver_path_ &&
        drv_mtime == probed_driver_mtime_) {
        out_device_name = device_name_;
        out_device_api_ver = device_api_ver_;
        out_instance_api_ver = instance_api_ver_;
        return true;
    }

    VkFuncs tmp{};
    if (!tmp.load_library(custom_driver_path, native_lib_dir, tmp_dir)) {
        return false;
    }
    if (!tmp.check_required_instance_extensions()) {
        safe_close_vk_lib(tmp.lib, tmp.using_custom_driver);
        return false;
    }

    uint32_t inst_ver = tmp.query_instance_version();
    uint32_t req_api = (inst_ver >= VK_API_VERSION_1_1) ? VK_API_VERSION_1_1 : VK_API_VERSION_1_0;

    VkApplicationInfo app{};
    app.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    app.pApplicationName = "STORM SNES";
    app.applicationVersion = VK_MAKE_VERSION(1, 4, 0);
    app.apiVersion = req_api;
    const char* exts[] = { VK_KHR_SURFACE_EXTENSION_NAME, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME };
    VkInstanceCreateInfo ci{};
    ci.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    ci.pApplicationInfo = &app;
    ci.enabledExtensionCount = 2;
    ci.ppEnabledExtensionNames = exts;
    VkInstance inst = VK_NULL_HANDLE;
    VkResult cres = tmp.createInstance(&ci, nullptr, &inst);
    if (cres != VK_SUCCESS && app.apiVersion != VK_API_VERSION_1_0) {
        app.apiVersion = VK_API_VERSION_1_0;
        inst_ver = VK_API_VERSION_1_0;
        cres = tmp.createInstance(&ci, nullptr, &inst);
    }
    std::string inst_ver_str = format_vk_version(inst_ver);
    if (cres != VK_SUCCESS || inst == VK_NULL_HANDLE) {
        safe_close_vk_lib(tmp.lib, tmp.using_custom_driver);
        return false;
    }
    tmp.load_instance(inst);

    uint32_t count = 0;
    bool ok = false;
    if (tmp.enumeratePhysicalDevices && tmp.enumeratePhysicalDevices(inst, &count, nullptr) == VK_SUCCESS && count > 0) {
        std::vector<VkPhysicalDevice> devs(count);
        if (tmp.enumeratePhysicalDevices(inst, &count, devs.data()) == VK_SUCCESS) {
            for (VkPhysicalDevice cand : devs) {
                if (!tmp.supports_device_swapchain(cand)) continue;
                uint32_t qfc = 0;
                tmp.getPhysicalDeviceQueueFamilyProperties(cand, &qfc, nullptr);
                if (qfc == 0) continue;
                std::vector<VkQueueFamilyProperties> qfs(qfc);
                tmp.getPhysicalDeviceQueueFamilyProperties(cand, &qfc, qfs.data());
                uint32_t gfx_qf = UINT32_MAX;
                for (uint32_t i = 0; i < qfc; ++i) {
                    if (qfs[i].queueFlags & VK_QUEUE_GRAPHICS_BIT) {
                        gfx_qf = i;
                        break;
                    }
                }
                if (gfx_qf == UINT32_MAX) continue;

                float prio = 1.0f;
                VkDeviceQueueCreateInfo qci{};
                qci.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
                qci.queueFamilyIndex = gfx_qf;
                qci.queueCount = 1;
                qci.pQueuePriorities = &prio;
                const char* dev_ext = VK_KHR_SWAPCHAIN_EXTENSION_NAME;
                VkDeviceCreateInfo dci{};
                dci.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
                dci.queueCreateInfoCount = 1;
                dci.pQueueCreateInfos = &qci;
                dci.enabledExtensionCount = 1;
                dci.ppEnabledExtensionNames = &dev_ext;
                VkDevice test_dev = VK_NULL_HANDLE;
                if (tmp.createDevice(cand, &dci, nullptr, &test_dev) != VK_SUCCESS || test_dev == VK_NULL_HANDLE) {
                    continue;
                }
                if (tmp.destroyDevice) tmp.destroyDevice(test_dev, nullptr);

                VkPhysicalDeviceProperties props{};
                tmp.getPhysicalDeviceProperties(cand, &props);
            std::string drv_str;
            if (tmp.getPhysicalDeviceProperties2 && props.apiVersion >= VK_API_VERSION_1_1) {
                VkPhysicalDeviceDriverProperties drv_props{};
                drv_props.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DRIVER_PROPERTIES;
                VkPhysicalDeviceProperties2 props2{};
                props2.sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2;
                props2.pNext = &drv_props;
                tmp.getPhysicalDeviceProperties2(cand, &props2);
                std::string dname(drv_props.driverName);
                std::string dinfo(drv_props.driverInfo);
                if (!dname.empty() && !dinfo.empty()) drv_str = dname + " " + dinfo;
                else if (!dname.empty()) drv_str = dname;
                else if (!dinfo.empty()) drv_str = dinfo;
            }
            driver_info_ = drv_str;
            g_last_vk_driver_info_set(drv_str);
                device_name_ = props.deviceName;
                device_api_ver_ = format_vk_version(props.apiVersion);
                instance_api_ver_ = inst_ver_str;
                out_device_name = device_name_;
                out_device_api_ver = device_api_ver_;
                out_instance_api_ver = instance_api_ver_;
                ok = true;
                break;
            }
        }
    }
    if (tmp.destroyInstance) tmp.destroyInstance(inst, nullptr);
    safe_close_vk_lib(tmp.lib, tmp.using_custom_driver);
    if (ok) {
        probed_once_ = true;
        probe_ok_ = true;
        probed_driver_path_ = custom_driver_path;
        probed_driver_mtime_ = drv_mtime;
    }
    return ok;
}

bool VulkanRenderer::init(ANativeWindow* window,
          const std::string& custom_driver_path,
          const std::string& native_lib_dir,
          const std::string& tmp_dir) {
    std::lock_guard<std::mutex> lock(mu_);
    destroy_locked();
    if (!window) return false;
    if (ANativeWindow_getWidth(window) <= 0 || ANativeWindow_getHeight(window) <= 0) {
        LOGW("vk_init deferred/rejected: ANativeWindow has 0x0 dimensions");
        return false;
    }
    window_ = window;
    ANativeWindow_acquire(window_);
    custom_driver_path_ = custom_driver_path;
    custom_driver_mtime_ = vk_query_file_mtime(custom_driver_path);

    if (!vk_.load_library(custom_driver_path, native_lib_dir, tmp_dir)) {
        probed_once_ = false;
        probed_driver_path_.clear();
        destroy_locked();
        return false;
    }
    if (!vk_.check_required_instance_extensions()) {
        LOGE("Vulkan instance missing VK_KHR_surface or VK_KHR_android_surface");
        destroy_locked();
        return false;
    }

    uint32_t inst_ver = vk_.query_instance_version();
    uint32_t req_api = (inst_ver >= VK_API_VERSION_1_1) ? VK_API_VERSION_1_1 : VK_API_VERSION_1_0;

    VkApplicationInfo app{};
    app.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    app.pApplicationName = "STORM SNES";
    app.applicationVersion = VK_MAKE_VERSION(1, 4, 0);
    app.pEngineName = "STORM SNES Core";
    app.engineVersion = VK_MAKE_VERSION(1, 4, 0);
    app.apiVersion = req_api;

    const char* inst_exts[] = { VK_KHR_SURFACE_EXTENSION_NAME, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME };
    VkInstanceCreateInfo ici{};
    ici.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    ici.pApplicationInfo = &app;
    ici.enabledExtensionCount = 2;
    ici.ppEnabledExtensionNames = inst_exts;

    VkResult cres = vk_.createInstance(&ici, nullptr, &instance_);
    if (cres != VK_SUCCESS && app.apiVersion != VK_API_VERSION_1_0) {
        app.apiVersion = VK_API_VERSION_1_0;
        inst_ver = VK_API_VERSION_1_0;
        cres = vk_.createInstance(&ici, nullptr, &instance_);
    }
    instance_api_ver_ = format_vk_version(inst_ver);
    if (cres != VK_SUCCESS || instance_ == VK_NULL_HANDLE) {
        LOGE("vkCreateInstance failed: %d", static_cast<int>(cres));
        destroy_locked();
        return false;
    }
    if (!vk_.load_instance(instance_)) {
        destroy_locked();
        return false;
    }

    VkAndroidSurfaceCreateInfoKHR sci{};
    sci.sType = VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR;
    sci.window = window_;
    if (vk_.createAndroidSurfaceKHR(instance_, &sci, nullptr, &surface_) != VK_SUCCESS || surface_ == VK_NULL_HANDLE) {
        LOGE("vkCreateAndroidSurfaceKHR failed");
        destroy_locked();
        return false;
    }

    uint32_t dev_count = 0;
    if (vk_.enumeratePhysicalDevices(instance_, &dev_count, nullptr) != VK_SUCCESS || dev_count == 0) {
        destroy_locked();
        return false;
    }
    std::vector<VkPhysicalDevice> devs(dev_count);
    if (vk_.enumeratePhysicalDevices(instance_, &dev_count, devs.data()) != VK_SUCCESS || dev_count == 0) {
        destroy_locked();
        return false;
    }

    // Require BOTH graphics AND surface present support (SNES-034: never pick graphics-only queue).
    for (VkPhysicalDevice candidate : devs) {
        if (!vk_.supports_device_swapchain(candidate)) continue;
        uint32_t qfc = 0;
        vk_.getPhysicalDeviceQueueFamilyProperties(candidate, &qfc, nullptr);
        if (qfc == 0) continue;
        std::vector<VkQueueFamilyProperties> qfs(qfc);
        vk_.getPhysicalDeviceQueueFamilyProperties(candidate, &qfc, qfs.data());
        uint32_t cand_qf = UINT32_MAX;
        for (uint32_t i = 0; i < qfc; ++i) {
            if (qfs[i].queueFlags & VK_QUEUE_GRAPHICS_BIT) {
                VkBool32 present_ok = VK_FALSE;
                if (!vk_.getPhysicalDeviceSurfaceSupportKHR ||
                    (vk_.getPhysicalDeviceSurfaceSupportKHR(candidate, i, surface_, &present_ok) == VK_SUCCESS && present_ok)) {
                    cand_qf = i;
                    break;
                }
            }
        }
        if (cand_qf == UINT32_MAX) continue;

        std::vector<const char*> enabled_dev_exts = { VK_KHR_SWAPCHAIN_EXTENSION_NAME };
        if (vk_.supports_device_extension(candidate, "VK_KHR_portability_subset")) {
            enabled_dev_exts.push_back("VK_KHR_portability_subset");
        }

        float prio = 1.0f;
        VkDeviceQueueCreateInfo qci{};
        qci.sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
        qci.queueFamilyIndex = cand_qf;
        qci.queueCount = 1;
        qci.pQueuePriorities = &prio;

        VkDeviceCreateInfo dci{};
        dci.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
        dci.queueCreateInfoCount = 1;
        dci.pQueueCreateInfos = &qci;
        dci.enabledExtensionCount = static_cast<uint32_t>(enabled_dev_exts.size());
        dci.ppEnabledExtensionNames = enabled_dev_exts.data();

        VkDevice cand_dev = VK_NULL_HANDLE;
        if (vk_.createDevice(candidate, &dci, nullptr, &cand_dev) != VK_SUCCESS || cand_dev == VK_NULL_HANDLE) {
            continue;
        }
        if (!vk_.load_device(cand_dev)) {
            if (vk_.destroyDevice) vk_.destroyDevice(cand_dev, nullptr);
            continue;
        }
        phys_ = candidate;
        queue_family_ = cand_qf;
        device_ = cand_dev;
        break;
    }

    if (device_ == VK_NULL_HANDLE || phys_ == VK_NULL_HANDLE || queue_family_ == UINT32_MAX) {
        LOGE("No usable Vulkan physical device with present support succeeded");
        destroy_locked();
        return false;
    }

    VkPhysicalDeviceProperties props{};
    vk_.getPhysicalDeviceProperties(phys_, &props);
    device_name_ = props.deviceName;
    device_api_ver_ = format_vk_version(props.apiVersion);
    vendor_id_ = props.vendorID;
    device_id_ = props.deviceID;
    driver_ver_ = props.driverVersion;
    vk_.getPhysicalDeviceMemoryProperties(phys_, &mem_props_);
    vk_.getDeviceQueue(device_, queue_family_, 0, &queue_);

    VkCommandPoolCreateInfo cpci{};
    cpci.sType = VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
    cpci.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
    cpci.queueFamilyIndex = queue_family_;
    if (vk_.createCommandPool(device_, &cpci, nullptr, &cmd_pool_) != VK_SUCCESS) {
        destroy_locked();
        return false;
    }

    std::array<VkCommandBuffer, kVkFramesInFlight> cmds{};
    VkCommandBufferAllocateInfo cbai{};
    cbai.sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
    cbai.commandPool = cmd_pool_;
    cbai.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
    cbai.commandBufferCount = kVkFramesInFlight;
    if (vk_.allocateCommandBuffers(device_, &cbai, cmds.data()) != VK_SUCCESS) {
        destroy_locked();
        return false;
    }

    VkSemaphoreCreateInfo sem_ci{ VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO, nullptr, 0 };
    VkFenceCreateInfo fence_ci{ VK_STRUCTURE_TYPE_FENCE_CREATE_INFO, nullptr, VK_FENCE_CREATE_SIGNALED_BIT };
    for (uint32_t i = 0; i < kVkFramesInFlight; ++i) {
        frames_[i].cmd = cmds[i];
        if (vk_.createSemaphore(device_, &sem_ci, nullptr, &frames_[i].img_avail) != VK_SUCCESS ||
            vk_.createFence(device_, &fence_ci, nullptr, &frames_[i].in_flight) != VK_SUCCESS) {
            destroy_locked();
            return false;
        }
    }

    if (!init_shared_descriptors_and_samplers_locked() || !recreate_swapchain_locked()) {
        destroy_locked();
        return false;
    }

    init_gpu_postprocess_locked();

    probed_once_ = true;
    probe_ok_ = true;
    probed_driver_path_ = custom_driver_path;
    probed_driver_mtime_ = vk_query_file_mtime(custom_driver_path);
    custom_driver_path_ = custom_driver_path;
    custom_driver_mtime_ = probed_driver_mtime_;
    ready_ = true;
    LOGI("Vulkan %s (instance %s, custom=%d, icd=%d, gpu_post=%d) initialized on %s (%ux%u, fmt=%d)",
         device_api_ver_.c_str(), instance_api_ver_.c_str(),
         vk_.using_custom_driver ? 1 : 0, vk_.using_direct_icd ? 1 : 0,
         gpu_post_ready_ ? 1 : 0,
         device_name_.c_str(), swap_extent_.width, swap_extent_.height,
         static_cast<int>(swap_format_));
    return true;
}

void VulkanRenderer::resize(int w, int h) {
    std::lock_guard<std::mutex> lock(mu_);
    if (!ready_ || w <= 0 || h <= 0) return;
    if (surface_w_ != w || surface_h_ != h || swap_extent_.width != static_cast<uint32_t>(w) || swap_extent_.height != static_cast<uint32_t>(h)) {
        surface_w_ = w;
        surface_h_ = h;
        need_recreate_ = true;
    }
}

void VulkanRenderer::destroy() {
    std::lock_guard<std::mutex> lock(mu_);
    destroy_locked();
}

std::string VulkanRenderer::device_name() {
    std::lock_guard<std::mutex> lock(mu_);
    return device_name_;
}

void VulkanRenderer::destroy_locked() {
    ready_ = false;
    need_recreate_ = false;
    gpu_post_ready_ = false;
    if (device_) {
        if (vk_.deviceWaitIdle) vk_.deviceWaitIdle(device_);
        prune_retired_locked(true);
        save_pipeline_cache_locked();
        librashader_reset_vk();

        destroy_swapchain_views_and_fbs_locked();
        if (present_pipe_ && vk_.destroyPipeline) { vk_.destroyPipeline(device_, present_pipe_, nullptr); present_pipe_ = VK_NULL_HANDLE; }
        if (present_rp_ && vk_.destroyRenderPass) { vk_.destroyRenderPass(device_, present_rp_, nullptr); present_rp_ = VK_NULL_HANDLE; }
        if (present_pipe_layout_ && vk_.destroyPipelineLayout) { vk_.destroyPipelineLayout(device_, present_pipe_layout_, nullptr); present_pipe_layout_ = VK_NULL_HANDLE; }
        if (present_ds_layout_ && vk_.destroyDescriptorSetLayout) { vk_.destroyDescriptorSetLayout(device_, present_ds_layout_, nullptr); present_ds_layout_ = VK_NULL_HANDLE; }
        present_ds_sets_.fill(VK_NULL_HANDLE);
        present_pipe_fmt_ = VK_FORMAT_UNDEFINED;

        destroy_offscreen_locked(raw_targets_[0]);
        destroy_offscreen_locked(raw_targets_[1]);
        destroy_offscreen_locked(fsr_history_target_);
        for (uint32_t i = 0; i < kVkFramesInFlight; ++i) {
            destroy_offscreen_locked(fg_targets_[i]);
            destroy_offscreen_locked(fsr_stage1_targets_[i]);
            destroy_offscreen_locked(fsr_rcas_targets_[i]);
            destroy_offscreen_locked(depth_targets_[i]);
            destroy_offscreen_locked(shader_out_targets_[i]);
        }

        auto dp = [&](VkPipeline& p) {
            if (p && vk_.destroyPipeline) { vk_.destroyPipeline(device_, p, nullptr); p = VK_NULL_HANDLE; }
        };
        dp(fg_pipe_); dp(easu_pipe_); dp(temporal_pipe_); dp(rcas_pipe_); dp(depth3d_pipe_);
        if (offscreen_rp_ && vk_.destroyRenderPass) { vk_.destroyRenderPass(device_, offscreen_rp_, nullptr); offscreen_rp_ = VK_NULL_HANDLE; }
        if (pipe_layout_ && vk_.destroyPipelineLayout) { vk_.destroyPipelineLayout(device_, pipe_layout_, nullptr); pipe_layout_ = VK_NULL_HANDLE; }
        if (ds_pool_ && vk_.destroyDescriptorPool) { vk_.destroyDescriptorPool(device_, ds_pool_, nullptr); ds_pool_ = VK_NULL_HANDLE; }
        for (auto& arr : ds_sets_) arr.fill(VK_NULL_HANDLE);
        if (ds_layout_ && vk_.destroyDescriptorSetLayout) { vk_.destroyDescriptorSetLayout(device_, ds_layout_, nullptr); ds_layout_ = VK_NULL_HANDLE; }
        if (nearest_sampler_ && vk_.destroySampler) { vk_.destroySampler(device_, nearest_sampler_, nullptr); nearest_sampler_ = VK_NULL_HANDLE; }
        if (linear_sampler_ && vk_.destroySampler) { vk_.destroySampler(device_, linear_sampler_, nullptr); linear_sampler_ = VK_NULL_HANDLE; }
        if (pipeline_cache_ && vk_.destroyPipelineCache) { vk_.destroyPipelineCache(device_, pipeline_cache_, nullptr); pipeline_cache_ = VK_NULL_HANDLE; }

        for (auto& slot : frames_) {
            destroy_slot_staging_locked(slot);
            if (slot.in_flight && vk_.destroyFence) { vk_.destroyFence(device_, slot.in_flight, nullptr); slot.in_flight = VK_NULL_HANDLE; }
            if (slot.img_avail && vk_.destroySemaphore) { vk_.destroySemaphore(device_, slot.img_avail, nullptr); slot.img_avail = VK_NULL_HANDLE; }
            slot.cmd = VK_NULL_HANDLE;
        }
        for (VkSemaphore s : render_done_sems_) {
            if (s && vk_.destroySemaphore) vk_.destroySemaphore(device_, s, nullptr);
        }
        render_done_sems_.clear();
        if (cmd_pool_ && vk_.destroyCommandPool) { vk_.destroyCommandPool(device_, cmd_pool_, nullptr); cmd_pool_ = VK_NULL_HANDLE; }
        if (swapchain_ && vk_.destroySwapchainKHR) { vk_.destroySwapchainKHR(device_, swapchain_, nullptr); swapchain_ = VK_NULL_HANDLE; }
        if (vk_.destroyDevice) vk_.destroyDevice(device_, nullptr);
        device_ = VK_NULL_HANDLE;
    }
    if (surface_ && instance_ && vk_.destroySurfaceKHR) { vk_.destroySurfaceKHR(instance_, surface_, nullptr); surface_ = VK_NULL_HANDLE; }
    if (instance_ && vk_.destroyInstance) { vk_.destroyInstance(instance_, nullptr); instance_ = VK_NULL_HANDLE; }
    if (window_) { ANativeWindow_release(window_); window_ = nullptr; }
    safe_close_vk_lib(vk_.lib, vk_.using_custom_driver);
    swap_images_.clear();
    raw_mirror_[0].clear();
    raw_mirror_[1].clear();
    raw_valid_[0] = raw_valid_[1] = false;
    cached_w_ = cached_h_ = 0;
    last_uploaded_seq_ = 0;
    fsr3_history_valid_ = false;
    fsr3_frame_idx_ = 0;
    frame_idx_ = 0;
}

namespace {
static VulkanRenderer g_vk;
} // namespace

void vk_set_cache_dir(const std::string& cache_dir) {
    std::lock_guard<std::mutex> lk(g_vk_cache_dir_mu);
    g_vk_cache_dir = cache_dir;
}

int vk_clear_shader_cache() {
    std::string dir;
    {
        std::lock_guard<std::mutex> lk(g_vk_cache_dir_mu);
        dir = g_vk_cache_dir;
    }
    if (dir.empty()) return 0;
    DIR* d = opendir(dir.c_str());
    if (!d) return 0;
    int removed = 0;
    struct dirent* ent = nullptr;
    while ((ent = readdir(d)) != nullptr) {
        if (std::strncmp(ent->d_name, "vk_pipeline_", 12) == 0) {
            const std::string full = dir + "/" + ent->d_name;
            if (unlink(full.c_str()) == 0) {
                ++removed;
            }
        }
    }
    closedir(d);
    return removed;
}

bool vk_probe_info(std::string& out_device_name,
                   std::string& out_device_api_ver,
                   std::string& out_instance_api_ver,
                   const std::string& custom_driver_path,
                   const std::string& native_lib_dir,
                   const std::string& tmp_dir) {
    return g_vk.probe_info(out_device_name, out_device_api_ver, out_instance_api_ver,
                           custom_driver_path, native_lib_dir, tmp_dir);
}

bool vk_probe_support(std::string& device_name) {
    std::string dev_ver, inst_ver;
    return vk_probe_info(device_name, dev_ver, inst_ver, "", "", "");
}

bool vk_init(ANativeWindow* window,
             const std::string& custom_driver_path,
             const std::string& native_lib_dir,
             const std::string& tmp_dir) {
    return g_vk.init(window, custom_driver_path, native_lib_dir, tmp_dir);
}

void vk_resize(int w, int h) { g_vk.resize(w, h); }

bool vk_render(const uint32_t* rgba, int w, int h,
               int vp_x, int vp_y, int vp_w, int vp_h,
               int display_mode, int rotation_deg,
               float ghosting, float cc_strength,
               bool is_grayscale, bool integer_scaling,
               int cc_mode, float target_fps) {
    return g_vk.render(rgba, w, h, vp_x, vp_y, vp_w, vp_h, display_mode, rotation_deg,
                       ghosting, cc_strength, is_grayscale, integer_scaling, cc_mode, target_fps);
}

void vk_destroy() { g_vk.destroy(); }

std::string vk_device_name() { return g_vk.device_name(); }

} // namespace storm

#endif // ANDROID
