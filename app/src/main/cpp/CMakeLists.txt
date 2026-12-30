cmake_minimum_required(VERSION 3.22.1)
project(adaflow LANGUAGES C CXX)

add_library(tinyasr STATIC IMPORTED)
set_target_properties(tinyasr PROPERTIES
    IMPORTED_LOCATION "${CMAKE_CURRENT_SOURCE_DIR}/prebuilt/${ANDROID_ABI}/libtinyasr.a"
)

add_library(adaflow SHARED tinyasr_jni.cpp)
target_include_directories(adaflow PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/include)
target_compile_features(adaflow PRIVATE cxx_std_17)
target_link_options(adaflow PRIVATE "-Wl,-z,max-page-size=16384")
target_link_libraries(adaflow PRIVATE tinyasr log android dl m c++_shared)
