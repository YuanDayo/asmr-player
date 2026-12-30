cmake_minimum_required(VERSION 3.22.1)
project(kiite_mt LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# 无论 Gradle 传 Debug 还是 Release，llama.cpp 一律按 Release 优化编译；
# 否则 debug 变体的基准 RTF 没有参考价值。
set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)

set(LLAMA_SRC "" CACHE PATH "llama.cpp 源码目录（由 scripts/prepare_ai_deps.py 拉取到 .tmp/ai-deps/）")
if(NOT LLAMA_SRC OR NOT EXISTS "${LLAMA_SRC}/CMakeLists.txt")
    message(FATAL_ERROR "LLAMA_SRC 未设置或不存在：请先运行 python scripts/prepare_ai_deps.py")
endif()

# 只保留 CPU 推理所需的最小构建面（见计划书 §8.4）。
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(LLAMA_NATIVE OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)

add_subdirectory("${LLAMA_SRC}" "${CMAKE_BINARY_DIR}/llama.cpp" EXCLUDE_FROM_ALL)

add_library(kiite_mt SHARED kiite_mt_jni.cpp)
target_compile_options(kiite_mt PRIVATE -O3 -fvisibility=hidden)
target_link_libraries(kiite_mt PRIVATE llama android log)
