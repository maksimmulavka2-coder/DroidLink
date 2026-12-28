#include <jni.h>
#include <android/log.h>
#include <libusb.h>
#include <cstdint>
#include <cstdio>
#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_com_orchardbridge_app_NativeUsb_probeGrantedFd(JNIEnv* env, jobject, jint fd) {
    if (fd < 0) return env->NewStringUTF("Android USB file descriptor недействителен.");
    libusb_context* context = nullptr;
    int rc = libusb_init(&context);
    if (rc != LIBUSB_SUCCESS || context == nullptr) {
        std::string msg = "libusb_init: ";
        msg += libusb_error_name(rc);
        return env->NewStringUTF(msg.c_str());
    }
    libusb_device_handle* handle = nullptr;
    rc = libusb_wrap_sys_device(context, static_cast<intptr_t>(fd), &handle);
    if (rc != LIBUSB_SUCCESS || handle == nullptr) {
        std::string msg = "libusb_wrap_sys_device: ";
        msg += libusb_error_name(rc);
        libusb_exit(context);
        return env->NewStringUTF(msg.c_str());
    }
    libusb_device_descriptor descriptor{};
    rc = libusb_get_device_descriptor(libusb_get_device(handle), &descriptor);
    std::string result;
    if (rc == LIBUSB_SUCCESS) {
        char ids[96];
        std::snprintf(ids, sizeof(ids),
            "Native libusb подключён. VID=0x%04X PID=0x%04X. USB transfers не выполнялись.",
            descriptor.idVendor, descriptor.idProduct);
        result = ids;
    } else {
        result = "FD обёрнут, чтение device descriptor: ";
        result += libusb_error_name(rc);
    }
    libusb_close(handle);
    libusb_exit(context);
    return env->NewStringUTF(result.c_str());
}
