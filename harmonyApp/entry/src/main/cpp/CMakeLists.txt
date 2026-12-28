cmake_minimum_required(VERSION 3.16)
project(LazyNotesImageCache LANGUAGES CXX)

set(IMAGEKNIFE "${CMAKE_CURRENT_SOURCE_DIR}/../../../oh_modules/@ohos/imageknifepro")
add_library(imagecache SHARED AppImageCache.cpp)
target_compile_features(imagecache PRIVATE cxx_std_17)
target_include_directories(imagecache SYSTEM PRIVATE "${IMAGEKNIFE}/include")
target_link_libraries(imagecache PRIVATE libace_napi.z.so libohcrypto.so
    "${IMAGEKNIFE}/libs/${CMAKE_OHOS_ARCH_ABI}/libimageknifepro.so")
