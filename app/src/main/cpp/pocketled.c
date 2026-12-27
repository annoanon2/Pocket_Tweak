/* Pocket_Tweak, GPL-3.0. Writes the brightness of one stick's four RGB LEDs to its HTR3212 chip.
 * The caller has checked the chip's name. Build: cpp/build.sh (Android NDK). */
#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <linux/i2c-dev.h>
#include <sys/ioctl.h>
#include <unistd.h>

#define CHIP 0x3c
#define BRIGHTNESS 0x0d
#define TAKE_OVER 0x25

JNIEXPORT jint JNICALL Java_dev_nova_deck_RingWriter_open0(JNIEnv *env, jclass type, jstring path) {
    const char *name = (*env)->GetStringUTFChars(env, path, 0);
    if (!name) return -ENOMEM;
    int file = open(name, O_RDWR | O_CLOEXEC);
    int failed = errno;
    (*env)->ReleaseStringUTFChars(env, path, name);
    if (file < 0) return -failed;
    /* Forced: Retroid's own driver holds the address. */
    if (ioctl(file, I2C_SLAVE_FORCE, CHIP) < 0) {
        failed = errno;
        close(file);
        return -failed;
    }
    return file;
}

JNIEXPORT jint JNICALL Java_dev_nova_deck_RingWriter_paint0(JNIEnv *env, jclass type, jint file, jbyteArray values) {
    unsigned char block[13] = {BRIGHTNESS};
    const unsigned char apply[2] = {TAKE_OVER, 0};
    if ((*env)->GetArrayLength(env, values) != 12) return -EINVAL;
    (*env)->GetByteArrayRegion(env, values, 0, 12, (jbyte *) (block + 1));
    if (write(file, block, sizeof block) != sizeof block) return -errno;
    if (write(file, apply, sizeof apply) != sizeof apply) return -errno;
    return 0;
}

JNIEXPORT void JNICALL Java_dev_nova_deck_RingWriter_close0(JNIEnv *env, jclass type, jint file) {
    close(file);
}
