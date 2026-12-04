cmake_minimum_required(VERSION 3.22.1)

project(Winlator)

set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -O2 -Wno-unused-function -Wimplicit-function-declaration")

# libadrenotools is third-party code (cloned by CI): its warnings are not ours to fix, so they
# are muted for that directory only.
set_property(DIRECTORY APPEND PROPERTY COMPILE_OPTIONS
        -Wno-missing-designated-field-initializers -Wno-format-truncation)
add_subdirectory(adrenotools)
set_property(DIRECTORY PROPERTY COMPILE_OPTIONS "")

add_library(winlator SHARED
        winlator/vulkan.c
        winlator/sysvshared_memory.c
        winlator/xconnector_epoll.c
        winlator/xinput_stream.c
        winlator/xoutput_stream.c
        winlator/thread_affinity.c
        winlator/gpu_turbo.c
        winlator/gpu_busy.c
)

target_include_directories(winlator PRIVATE winlator/include)

# JNI entry points have a fixed (env, obj) signature, so unused parameters are expected.
target_compile_options(winlator PRIVATE -Wall -Wextra -Wno-unused-parameter)

target_link_libraries(winlator
        log
        android
        jnigraphics
        adrenotools
        vulkan
        dl
        m
)

target_link_options(winlator PRIVATE -Wl,--gc-sections)

# Add Fake Input library for controller emulation (loaded via LD_PRELOAD)
add_library(fakeinput SHARED
        winlator/fakeinput.cpp
)

target_compile_options(fakeinput PRIVATE -Wall -Wextra -fvisibility=hidden)

target_link_libraries(fakeinput
        log
        dl
)

# Force SSBS: keeps PSTATE.SSBS set across Wine's signal returns on arm64ec layers that were not
# rebuilt with the SSBS fix (loaded via LD_PRELOAD when the container/game toggle is on).
# sigaction/signal/bsd_signal must stay default-visible, so no -fvisibility=hidden here.
add_library(ssbs SHARED
        winlator/ssbs_adapter.c
)

target_compile_options(ssbs PRIVATE -Wall -Wextra)

target_link_libraries(ssbs
        dl
)

# Vulkan shader and renderer sources for the Ludashi X11 JNI library.
set(VULKAN_RENDERER_DIR ${CMAKE_CURRENT_SOURCE_DIR}/winlator/renderer/vulkan)

# Shaders live in their own folder and are compiled to SPIR-V headers at build time
# (glslangValidator); the renderer includes the generated <base>.h from the build directory.
set(VULKAN_SHADER_DIR ${VULKAN_RENDERER_DIR}/shaders)
set(VULKAN_SHADER_HEADERS "")

# vulkan_shader(<source in shaders/> <base name> [USES_POSTFX] [EXTRA_ARGS <flags...>])
#   -> ${CMAKE_CURRENT_BINARY_DIR}/<base>.h defining the array <base>_code.
# USES_POSTFX: the shader #includes postfx_common.glsl, so it is rebuilt when that changes.
# EXTRA_ARGS: extra glslangValidator flags, e.g. -DBL_HALF to build the mediump
#   (fp16 RelaxedPrecision) variant of the same source next to the fp32 one.
function(vulkan_shader SOURCE BASE)
    cmake_parse_arguments(ARG "USES_POSTFX" "" "EXTRA_ARGS" ${ARGN})
    set(_src ${VULKAN_SHADER_DIR}/${SOURCE})
    set(_out ${CMAKE_CURRENT_BINARY_DIR}/${BASE}.h)
    set(_deps ${_src})
    if(ARG_USES_POSTFX)
        list(APPEND _deps ${VULKAN_SHADER_DIR}/postfx_common.glsl)
    endif()
    add_custom_command(
        OUTPUT ${_out}
        COMMAND glslangValidator -V ${ARG_EXTRA_ARGS} --vn ${BASE}_code -x -o ${_out} ${_src}
        DEPENDS ${_deps}
        COMMENT "Compiling ${SOURCE} -> ${BASE}.h"
        VERBATIM
    )
    set(VULKAN_SHADER_HEADERS ${VULKAN_SHADER_HEADERS} ${_out} PARENT_SCOPE)
endfunction()

vulkan_shader(window.vert         window_vert)
vulkan_shader(window.frag         window_frag)
vulkan_shader(window_stretch.frag window_stretch_frag)
vulkan_shader(window_sgsr.frag    window_sgsr_frag    USES_POSTFX)
vulkan_shader(window_sgsr_hq.frag window_sgsr_hq_frag USES_POSTFX)
vulkan_shader(window_sgsr_plus.frag window_sgsr_plus_frag USES_POSTFX)
# Relaxed-precision variants preferred by the renderer on Qualcomm Adreno.
vulkan_shader(window_sgsr.frag window_sgsr_half_frag USES_POSTFX EXTRA_ARGS -DBL_HALF)
vulkan_shader(window_sgsr_plus.frag window_sgsr_plus_half_frag USES_POSTFX EXTRA_ARGS -DBL_HALF)
vulkan_shader(window_sgsr_hq.frag window_sgsr_hq_half_frag USES_POSTFX EXTRA_ARGS -DBL_HALF)
vulkan_shader(window_lanczos.frag window_lanczos_frag USES_POSTFX)
vulkan_shader(window_postfx.frag  window_postfx_frag  USES_POSTFX)

include_directories(
        ${CMAKE_CURRENT_BINARY_DIR}
        ${VULKAN_RENDERER_DIR}
)

add_subdirectory(wfg)
set(LUDASHI_VULKAN_SOURCES
        winlator/renderer/vulkan/VulkanRendererContext.cpp
        winlator/renderer/vulkan/VulkanRendererFilters.cpp
        winlator/renderer/vulkan/VulkanRendererWfg.cpp
        winlator/renderer/perf_hint.cpp
)
list(TRANSFORM LUDASHI_VULKAN_SOURCES PREPEND "${CMAKE_CURRENT_SOURCE_DIR}/")
add_custom_target(ludashi_vulkan_shaders DEPENDS ${VULKAN_SHADER_HEADERS})
add_subdirectory(ludashix11)

# Optional Steam backend (Rust protocol client, libwinlitesteam.so). Packaged through a separate
# native target so the emulator core never loads Steam as a DT_NEEDED dependency when the
# feature is disabled.
add_subdirectory(winlite-steam-client)
add_dependencies(winlator winlitesteam_rust_build)
add_library(steam_optional SHARED steam_optional.c)
target_link_options(steam_optional PRIVATE "-Wl,--no-as-needed")
target_link_libraries(steam_optional winlitesteam)
add_dependencies(steam_optional winlitesteam_rust_build)
