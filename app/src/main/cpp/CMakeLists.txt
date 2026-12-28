cmake_minimum_required(VERSION 3.22.1)
project(filmenglish_whisper LANGUAGES C CXX)
# Keep the APK debug-signed, but optimize native inference even in Debug.
# Directory options are inherited by FetchContent's whisper/ggml targets.
add_compile_options(
    "$<$<CONFIG:Debug>:-O3>"
    "$<$<CONFIG:Debug>:-DNDEBUG>"
)
include(FetchContent)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
FetchContent_Declare(whisper URL https://codeload.github.com/ggml-org/whisper.cpp/tar.gz/refs/tags/v1.7.6
    URL_HASH SHA256=166140e9a6d8a36f787a2bd77f8f44dd64874f12dd8359ff7c1f4f9acb86202e)
FetchContent_MakeAvailable(whisper)
add_library(filmenglish_whisper SHARED whisper_bridge.cpp)
target_compile_features(filmenglish_whisper PRIVATE cxx_std_17)
target_link_libraries(filmenglish_whisper PRIVATE whisper)
# Align loadable segments for both 4 KiB and 16 KiB Android devices.
if(ANDROID)
    target_link_options(filmenglish_whisper PRIVATE "-Wl,-z,max-page-size=16384")
endif()
