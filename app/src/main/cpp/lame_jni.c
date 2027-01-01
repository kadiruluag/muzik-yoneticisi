#include <jni.h>
#include <stdlib.h>
#include "lame.h"

JNIEXPORT jlong JNICALL Java_com_muzikyoneticisi_Mp3Enc_nInit(JNIEnv *env, jclass c, jint rate, jint ch, jint kbps, jint quality) {
    lame_t g = lame_init();
    if (!g) return 0;
    lame_set_in_samplerate(g, rate);
    lame_set_num_channels(g, ch);
    lame_set_out_samplerate(g, rate);
    lame_set_brate(g, kbps);
    lame_set_quality(g, quality);
    lame_set_mode(g, ch == 1 ? MONO : JOINT_STEREO);
    if (lame_init_params(g) < 0) { lame_close(g); return 0; }
    return (jlong)(size_t)g;
}

JNIEXPORT jint JNICALL Java_com_muzikyoneticisi_Mp3Enc_nEncode(JNIEnv *env, jclass c, jlong h, jshortArray pcm, jint frames, jbyteArray out) {
    lame_t g = (lame_t)(size_t)h;
    jshort *p = (*env)->GetShortArrayElements(env, pcm, NULL);
    jsize cap = (*env)->GetArrayLength(env, out);
    unsigned char *o = (unsigned char *)malloc(cap);
    int n = lame_encode_buffer_interleaved(g, (short *)p, frames, o, cap);
    (*env)->ReleaseShortArrayElements(env, pcm, p, JNI_ABORT);
    if (n > 0) (*env)->SetByteArrayRegion(env, out, 0, n, (jbyte *)o);
    free(o);
    return n;
}

JNIEXPORT jint JNICALL Java_com_muzikyoneticisi_Mp3Enc_nFlush(JNIEnv *env, jclass c, jlong h, jbyteArray out) {
    lame_t g = (lame_t)(size_t)h;
    jsize cap = (*env)->GetArrayLength(env, out);
    unsigned char *o = (unsigned char *)malloc(cap);
    int n = lame_encode_flush(g, o, cap);
    if (n > 0) (*env)->SetByteArrayRegion(env, out, 0, n, (jbyte *)o);
    free(o);
    return n;
}

JNIEXPORT void JNICALL Java_com_muzikyoneticisi_Mp3Enc_nClose(JNIEnv *env, jclass c, jlong h) {
    if (h) lame_close((lame_t)(size_t)h);
}
