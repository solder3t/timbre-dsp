cmake_minimum_required(VERSION 3.22.1)

project("timbre_dsp")

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
        timbre_dsp
        SHARED
        jni_bridge.cpp
        dsp_engine.cpp
        biquad.cpp
)

target_compile_options(timbre_dsp PRIVATE -O3)
target_link_options(timbre_dsp PRIVATE "-Wl,-z,max-page-size=16384")

find_library(
        log-lib
        log
)

target_link_libraries(
        timbre_dsp
        ${log-lib}
)
