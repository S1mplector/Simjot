cmake_minimum_required(VERSION 3.20)
project(simjot_native C CXX)

option(SIMJOT_NATIVE_BUILD_TESTS "Build native test CLI" ON)
option(SIMJOT_NATIVE_BUILD_TOOLS "Build standalone native tools" ON)
option(SIMJOT_NATIVE_ENABLE_IPO "Enable interprocedural optimization in Release builds" ON)
option(SIMJOT_NATIVE_ENABLE_SANITIZERS "Enable AddressSanitizer and UndefinedBehaviorSanitizer" OFF)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

file(GLOB_RECURSE SIMJOT_SOURCES CONFIGURE_DEPENDS
    "${CMAKE_CURRENT_SOURCE_DIR}/src/*.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/src/*.cpp"
)

if(APPLE)
    enable_language(OBJCXX)
    file(GLOB_RECURSE SIMJOT_OBJCXX_SOURCES CONFIGURE_DEPENDS
        "${CMAKE_CURRENT_SOURCE_DIR}/src/*.mm"
    )
    list(APPEND SIMJOT_SOURCES ${SIMJOT_OBJCXX_SOURCES})
endif()

add_library(simjot_native SHARED ${SIMJOT_SOURCES})
set_target_properties(simjot_native PROPERTIES OUTPUT_NAME "simjot_native")
target_include_directories(simjot_native PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/include")

if(SIMJOT_NATIVE_ENABLE_IPO AND NOT SIMJOT_NATIVE_ENABLE_SANITIZERS)
    include(CheckIPOSupported)
    check_ipo_supported(RESULT SIMJOT_IPO_SUPPORTED OUTPUT SIMJOT_IPO_ERROR)
    if(SIMJOT_IPO_SUPPORTED)
        set_property(TARGET simjot_native PROPERTY INTERPROCEDURAL_OPTIMIZATION_RELEASE TRUE)
    else()
        message(WARNING "Native IPO unavailable: ${SIMJOT_IPO_ERROR}")
    endif()
endif()

function(simjot_enable_sanitizers target)
    if(NOT SIMJOT_NATIVE_ENABLE_SANITIZERS)
        return()
    endif()
    if(CMAKE_C_COMPILER_ID MATCHES "Clang|GNU" AND CMAKE_CXX_COMPILER_ID MATCHES "Clang|GNU")
        target_compile_options(${target} PRIVATE -fsanitize=address,undefined -fno-omit-frame-pointer)
        target_link_options(${target} PRIVATE -fsanitize=address,undefined)
    else()
        message(WARNING "Native sanitizers are not supported by this compiler toolchain")
    endif()
endfunction()

simjot_enable_sanitizers(simjot_native)

# Platform-specific linking for UI scaling
if(APPLE)
    find_library(QUICKLOOKTHUMBNAILING_FRAMEWORK QuickLookThumbnailing)
    target_link_libraries(simjot_native PRIVATE
        "-framework CoreGraphics"
        "-framework ApplicationServices"
        "-framework CoreServices"
        "-framework CoreText"
        "-framework CoreFoundation"
        "-framework Cocoa"
        "-framework Accelerate"
        "-framework IOKit"
        "-framework SystemConfiguration"
    )
    if(QUICKLOOKTHUMBNAILING_FRAMEWORK)
        target_link_libraries(simjot_native PRIVATE "${QUICKLOOKTHUMBNAILING_FRAMEWORK}")
    endif()
elseif(WIN32)
    target_link_libraries(simjot_native PRIVATE Shcore)
elseif(UNIX)
    find_package(X11)
    if(X11_FOUND)
        target_compile_definitions(simjot_native PRIVATE SIMJOT_HAVE_X11=1)
        target_include_directories(simjot_native PRIVATE ${X11_INCLUDE_DIR})
        target_link_libraries(simjot_native PRIVATE ${X11_LIBRARIES})
    endif()
endif()

function(simjot_set_local_rpath target)
    if(APPLE)
        set_target_properties(${target} PROPERTIES BUILD_RPATH "@loader_path")
    elseif(UNIX)
        set_target_properties(${target} PROPERTIES BUILD_RPATH "\$ORIGIN")
    endif()
endfunction()

if(SIMJOT_NATIVE_BUILD_TESTS)
    add_executable(simjot_native_cli tests/simjot_native_cli.c)
    target_link_libraries(simjot_native_cli PRIVATE simjot_native)
    target_include_directories(simjot_native_cli PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/include")
    simjot_set_local_rpath(simjot_native_cli)
    simjot_enable_sanitizers(simjot_native_cli)

    add_executable(simjot_font_cli tests/font_cli.c)
    target_link_libraries(simjot_font_cli PRIVATE simjot_native)
    target_include_directories(simjot_font_cli PRIVATE
        "${CMAKE_CURRENT_SOURCE_DIR}/include"
        "${CMAKE_CURRENT_SOURCE_DIR}/src/font"
    )
    simjot_set_local_rpath(simjot_font_cli)
    simjot_enable_sanitizers(simjot_font_cli)

    enable_testing()
    add_test(NAME simjot_native_cli COMMAND simjot_native_cli)
    add_test(NAME simjot_font_pipeline COMMAND simjot_font_cli test)
endif()

# Standalone profiler CLI tool
if(SIMJOT_NATIVE_BUILD_TOOLS)
    add_executable(profiler_cli tests/profiler_cli.c)
    target_include_directories(profiler_cli PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/include")

    if(APPLE)
        target_link_libraries(profiler_cli PRIVATE "-framework CoreFoundation")
    endif()

    set_target_properties(profiler_cli PROPERTIES OUTPUT_NAME "simjot_profiler")
    simjot_enable_sanitizers(profiler_cli)

    add_executable(image_pipeline_bench tests/image_pipeline_bench.c)
    target_link_libraries(image_pipeline_bench PRIVATE simjot_native)
    target_include_directories(image_pipeline_bench PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/include")
    simjot_set_local_rpath(image_pipeline_bench)
    set_target_properties(image_pipeline_bench PROPERTIES OUTPUT_NAME "simjot_image_bench")
    simjot_enable_sanitizers(image_pipeline_bench)
endif()
