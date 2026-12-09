cmake_minimum_required(VERSION 3.22.1)
project(bengali_story_studio LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)

add_library(story_native_engine SHARED
    story_native_engine.cpp
)

target_compile_options(story_native_engine PRIVATE
    -O3
    -fvisibility=hidden
    -Wall
    -Wextra
)

# ---------------------------------------------------------------------------
# Optional integration: llama.cpp (located at app/src/main/cpp/llama.cpp)
# ---------------------------------------------------------------------------
if(EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp/CMakeLists.txt")
    message(STATUS "BengaliStoryStudio: Found llama.cpp submodule, enabling native GGUF LLM inference.")
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)

    add_subdirectory(llama.cpp EXCLUDE_FROM_ALL)

    target_include_directories(story_native_engine PRIVATE
        "${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp/include"
        "${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp/ggml/include"
    )
    target_link_libraries(story_native_engine PRIVATE llama)
    if(TARGET ggml)
        target_link_libraries(story_native_engine PRIVATE ggml)
    endif()
    target_compile_definitions(story_native_engine PRIVATE HAS_LLAMA_CPP=1)
else()
    message(WARNING "BengaliStoryStudio: app/src/main/cpp/llama.cpp not found. Compiling JNI engine in diagnostic mode until llama.cpp is added.")
endif()

# ---------------------------------------------------------------------------
# Optional integration: stable-diffusion.cpp (app/src/main/cpp/stable-diffusion.cpp)
# ---------------------------------------------------------------------------
if(EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/stable-diffusion.cpp/CMakeLists.txt")
    message(STATUS "BengaliStoryStudio: Found stable-diffusion.cpp submodule, enabling native 2D SD inference.")
    set(SD_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(SD_BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

    add_subdirectory(stable-diffusion.cpp EXCLUDE_FROM_ALL)

    target_include_directories(story_native_engine PRIVATE
        "${CMAKE_CURRENT_SOURCE_DIR}/stable-diffusion.cpp"
    )
    target_link_libraries(story_native_engine PRIVATE stable-diffusion)
    target_compile_definitions(story_native_engine PRIVATE HAS_SD_CPP=1)
else()
    message(WARNING "BengaliStoryStudio: app/src/main/cpp/stable-diffusion.cpp not found. Compiling JNI engine without SD backend.")
endif()

find_library(log-lib log)
find_library(android-lib android)
find_library(z-lib z)

target_link_libraries(story_native_engine PRIVATE
    ${log-lib}
    ${android-lib}
    ${z-lib}
)
