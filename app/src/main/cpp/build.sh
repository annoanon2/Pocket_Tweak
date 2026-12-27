#!/bin/sh
# Rebuilds jniLibs/arm64-v8a/libpocketled.so. Needs ANDROID_NDK_HOME.
cd "$(dirname "$0")" && "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android30-clang -shared -fPIC -Os -s -Wall -Wextra -Wno-unused-parameter -Wl,-z,max-page-size=16384 -Wl,--build-id=none -o ../jniLibs/arm64-v8a/libpocketled.so pocketled.c
