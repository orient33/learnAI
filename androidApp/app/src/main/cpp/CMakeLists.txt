cmake_minimum_required(VERSION 3.22.1)
project(learnai_native)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Force optimized native code even for Android debug builds.
# (We still ship a debug APK; this only affects C/C++ performance.)
set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)

# Vendor: llama.cpp (CPU-only)
set(LLAMA_CPP_DIR ${CMAKE_SOURCE_DIR}/../../../../third_party/llama.cpp)

set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_LTO OFF CACHE BOOL "" FORCE)

# Disable optional features to keep build minimal.
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_BENCH OFF CACHE BOOL "" FORCE)

# Use static libraries for Android.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

add_subdirectory(${LLAMA_CPP_DIR} llama_cpp)

add_library(learnai_native SHARED
    native-lib.cpp
)

target_include_directories(learnai_native PRIVATE
    ${LLAMA_CPP_DIR}/include
    ${LLAMA_CPP_DIR}/ggml/include
)

target_link_libraries(learnai_native
    llama
    ggml
    android
    log
)
