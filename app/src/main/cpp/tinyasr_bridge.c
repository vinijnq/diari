#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include "tinyasr.h"

enum { BLOCK_SAMPLES = 4096 };

typedef struct {
    tinyasr_models *models;
    tinyasr_file *file;
} decoder;

static decoder *from_handle(jlong handle) { return (decoder *)(intptr_t)handle; }

JNIEXPORT jlong JNICALL Java_com_vinijnq_diari_voice_TinyAsrNative_open(
    JNIEnv *env, jclass type, jstring model_path, jstring vad_path) {
    const char *model = (*env)->GetStringUTFChars(env, model_path, NULL);
    if (model == NULL) return 0;
    const char *vad = (*env)->GetStringUTFChars(env, vad_path, NULL);
    if (vad == NULL) {
        (*env)->ReleaseStringUTFChars(env, model_path, model);
        return 0;
    }
    tinyasr_models *models = tinyasr_load_file(model, vad, NULL, 0);
    (*env)->ReleaseStringUTFChars(env, vad_path, vad);
    (*env)->ReleaseStringUTFChars(env, model_path, model);
    if (models == NULL) return 0;
    tinyasr_file *file = tinyasr_file_new(models, "pt", 0, NULL, 0);
    if (file == NULL) {
        tinyasr_free(models);
        return 0;
    }
    decoder *d = malloc(sizeof(*d));
    if (d == NULL) {
        tinyasr_file_free(file);
        tinyasr_free(models);
        return 0;
    }
    *d = (decoder){ models, file };
    return (jlong)(intptr_t)d;
}

JNIEXPORT void JNICALL Java_com_vinijnq_diari_voice_TinyAsrNative_push(
    JNIEnv *env, jclass type, jlong handle, jshortArray pcm, jint offset, jint count) {
    if (count <= 0 || count > BLOCK_SAMPLES || offset < 0 || offset > (*env)->GetArrayLength(env, pcm) - count) {
        jclass error = (*env)->FindClass(env, "java/lang/IllegalArgumentException");
        if (error != NULL) (*env)->ThrowNew(env, error, "Invalid PCM slice");
        return;
    }
    jshort input[BLOCK_SAMPLES];
    float samples[BLOCK_SAMPLES];
    (*env)->GetShortArrayRegion(env, pcm, offset, count, input);
    if ((*env)->ExceptionCheck(env)) return;
    for (jint i = 0; i < count; ++i) samples[i] = input[i] / 32768.0f;
    tinyasr_file_push(from_handle(handle)->file, samples, (size_t)count);
}

JNIEXPORT void JNICALL Java_com_vinijnq_diari_voice_TinyAsrNative_finish(
    JNIEnv *env, jclass type, jlong handle) {
    tinyasr_file_finish(from_handle(handle)->file);
}

JNIEXPORT jbyteArray JNICALL Java_com_vinijnq_diari_voice_TinyAsrNative_next(
    JNIEnv *env, jclass type, jlong handle) {
    const char *words = tinyasr_file_next(from_handle(handle)->file);
    if (words == NULL) return NULL;
    // The engine emits ordinary UTF-8, not the modified UTF-8 that NewStringUTF expects.
    jsize length = (jsize)strlen(words);
    jbyteArray bytes = (*env)->NewByteArray(env, length);
    if (bytes != NULL) (*env)->SetByteArrayRegion(env, bytes, 0, length, (const jbyte *)words);
    return bytes;
}

JNIEXPORT void JNICALL Java_com_vinijnq_diari_voice_TinyAsrNative_close(
    JNIEnv *env, jclass type, jlong handle) {
    decoder *d = from_handle(handle);
    tinyasr_file_free(d->file);
    tinyasr_free(d->models);
    free(d);
}
