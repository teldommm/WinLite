file(GLOB CORE_SOURCES CONFIGURE_DEPENDS core/*.cpp core/io/*.cpp core/cursor/*.cpp base/*.cpp)
add_library(ludashix11 SHARED
    ${CORE_SOURCES}
    ${LUDASHI_VULKAN_SOURCES}
    src/native_compat.cpp
    src/native_drawable.cpp
    src/native_extensions.cpp
    src/native_glx.cpp
    src/native_jni.cpp
    src/native_randr.cpp
    src/native_renderer.cpp
    src/native_screen.cpp
    src/native_xinput.cpp
)
add_dependencies(ludashix11 ludashi_vulkan_shaders)
target_compile_features(ludashix11 PRIVATE cxx_std_20)
target_compile_definitions(ludashix11 PRIVATE FMT_HEADER_ONLY=1 LUDASHI_NATIVE_X11=1)
target_include_directories(ludashix11 PRIVATE
    . include third_party
    ../winlator/renderer/vulkan
    ${CMAKE_CURRENT_BINARY_DIR}/..
)
target_compile_options(ludashix11 PRIVATE
    "$<$<COMPILE_LANGUAGE:CXX>:-include;${CMAKE_CURRENT_SOURCE_DIR}/include/common.h>"
    -Wall -Wextra -Wno-unused-parameter -Wno-missing-field-initializers -fvisibility=hidden
)
target_link_libraries(ludashix11 PRIVATE android log vulkan adrenotools dl atomic wfg)
