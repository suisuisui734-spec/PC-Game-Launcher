cmake_minimum_required(VERSION 3.16)
project(pcgame_native LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
add_library(pcgame_native
  src/device_inspector.cpp
  src/graphics_selector.cpp
  src/runtime_plan.cpp
  src/deployment.cpp
  src/runtime_chain.cpp
  src/process_supervisor.cpp
)
target_include_directories(pcgame_native PUBLIC include)
include(CTest)
if(BUILD_TESTING)
  add_executable(pcgame_tests tests/native_tests.cpp)
  target_link_libraries(pcgame_tests PRIVATE pcgame_native)
  add_test(NAME pcgame_tests COMMAND pcgame_tests)
endif()
