cmake_minimum_required(VERSION 3.22.1)
project(orchardbridge_native LANGUAGES C CXX)

include(FetchContent)
set(ENABLE_UDEV OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(UNIT_TESTS OFF CACHE BOOL "" FORCE)

FetchContent_Declare(
    libusb
    GIT_REPOSITORY https://github.com/libusb/libusb.git
    GIT_TAG v1.0.27
    GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(libusb)

add_library(orchardbridge SHARED usb_bridge.cpp)
target_compile_features(orchardbridge PRIVATE cxx_std_17)
target_include_directories(orchardbridge PRIVATE "${libusb_SOURCE_DIR}/libusb")
target_link_libraries(orchardbridge PRIVATE usb-1.0 log)
