cmake_minimum_required(VERSION 3.22.1)
project(pcgame_android LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
add_library(pcgame SHARED
  native_bridge.cpp
  ../../../../native/src/device_inspector.cpp
  ../../../../native/src/runtime_plan.cpp
  ../../../../native/src/deployment.cpp
)
target_include_directories(pcgame PRIVATE ../../../../native/include)
find_library(log-lib log)
target_link_libraries(pcgame ${log-lib})
