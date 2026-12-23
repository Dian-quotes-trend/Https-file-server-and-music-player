cmake_minimum_required(VERSION 3.22.1)
project(wa_node_bridge)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Requires app/src/main/jniLibs/arm64-v8a/libnode.so built with Node.js 20+/24+
# and 16 KB ELF page alignment (-Wl,-z,max-page-size=16384).
add_library(node SHARED IMPORTED)
set_target_properties(node PROPERTIES
    IMPORTED_LOCATION ${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libnode.so
)

add_library(wa_node_bridge SHARED wa_node_bridge.cpp)

# Android 15/16 (targetSdk 36) 16 KB page-size alignment.
target_link_options(wa_node_bridge PRIVATE "-Wl,-z,max-page-size=16384")

find_library(log-lib log)
target_link_libraries(wa_node_bridge node ${log-lib})
