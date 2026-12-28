cmake_minimum_required(VERSION 3.22.1)
project(orchardbridge_native LANGUAGES C CXX)

include(FetchContent)

# The upstream libusb repository is Autotools-based and does not define a
# CMake library target. Use the community CMake build wrapper, which vendors
# upstream libusb and includes an Android backend.
set(LIBUSB_INSTALL_TARGETS OFF CACHE BOOL "" FORCE)
set(LIBUSB_EXPORT_INSTALL_TARGETS OFF CACHE BOOL "" FORCE)
set(LIBUSB_INSTALL_PKGCONFIG OFF CACHE BOOL "" FORCE)
set(LIBUSB_BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LIBUSB_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LIBUSB_BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(LIBUSB_ENABLE_UDEV OFF CACHE BOOL "" FORCE)

FetchContent_Declare(
    libusb_cmake
    GIT_REPOSITORY https://github.com/libusb/libusb-cmake.git
    GIT_TAG v1.0.30-0
    GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(libusb_cmake)

add_library(orchardbridge SHARED usb_bridge.cpp)
target_compile_features(orchardbridge PRIVATE cxx_std_17)
target_link_libraries(orchardbridge PRIVATE libusb::usb-1.0 log)
