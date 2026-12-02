cmake_minimum_required(VERSION 3.22.1)
project(pcgame_android LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
add_library(pcgame SHARED
  native_bridge.cpp
  ../../../../native/src/device_inspector.cpp
  ../../../../native/src/graphics_selector.cpp
  ../../../../native/src/runtime_plan.cpp
  ../../../../native/src/deployment.cpp
  ../../../../native/src/runtime_chain.cpp
  ../../../../native/src/process_supervisor.cpp
)
target_include_directories(pcgame PRIVATE ../../../../native/include)
find_library(log-lib log)
find_library(egl-lib EGL)
find_library(gles-lib GLESv2)
find_library(vulkan-lib vulkan)
target_link_libraries(pcgame ${log-lib} ${egl-lib} ${gles-lib} ${vulkan-lib})
