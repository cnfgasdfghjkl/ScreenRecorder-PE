/*
 * NetScope/ScreenRecorder PE (Pojav/FCL Edition) native audio.
 * Uses Android AAudio to capture microphone into a 16-bit PCM WAV file.
 * Does NOT depend on Termux/ffmpeg audio devices.
 * Compiled for aarch64; dynamically loads libaaudio.so at runtime.
 */
#include <jni.h>
#include <dlfcn.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <pthread.h>

/* ---- AAudio function types (subset) ---- */
typedef int32_t (*fn_create)(void**);
typedef void    (*fn_set_dir)(void*, int32_t);
typedef void    (*fn_set_fmt)(void*, int32_t);
typedef void    (*fn_set_rate)(void*, int32_t);
typedef void    (*fn_set_ch)(void*, int32_t);
typedef void    (*fn_set_perf)(void*, int32_t);
typedef int32_t (*fn_open)(void*, void**);
typedef int32_t (*fn_req_start)(void*);
typedef int32_t (*fn_req_stop)(void*);
typedef int32_t (*fn_read)(void*, void*, int32_t, int64_t);
typedef int32_t (*fn_close)(void*);
typedef void    (*fn_destroy)(void*);

typedef struct {
    void *lib;
    void *builder;
    void *stream;
    fn_create create; fn_set_dir set_dir; fn_set_fmt set_fmt;
    fn_set_rate set_rate; fn_set_ch set_ch; fn_set_perf set_perf;
    fn_open open; fn_req_start req_start; fn_req_stop req_stop;
    fn_read read; fn_close close; fn_destroy destroy;
    pthread_t thread;
    int running;
    FILE *wav;
    long data_size;
    int sample_rate;
    int channels;
} aa_ctx;

static aa_ctx g = {0};

/* AAudio constants */
#define AAUDIO_DIRECTION_INPUT 1
#define AAUDIO_FORMAT_PCM_I16  1
#define AAUDIO_PERFORMANCE_MODE_LOW_LATENCY 1

static void* sym(void *lib, const char *n) { return dlsym(lib, n); }

static void write_wav_header(FILE *f, long data_bytes, int rate, int ch) {
    rewind(f);
    uint16_t ch16 = (uint16_t)ch;
    uint32_t rate32 = (uint32_t)rate;
    uint32_t byte_rate = rate32 * ch16 * 2;
    uint16_t block = (uint16_t)(ch16*2), bits = 16;
    uint8_t h[44];
    memcpy(h, "RIFF", 4);
    uint32_t riff = (uint32_t)(36 + data_bytes);
    memcpy(h+4, &riff, 4);
    memcpy(h+8, "WAVEfmt ", 8);
    uint32_t fmtsz = 16; memcpy(h+16, &fmtsz, 4);
    uint16_t pcm = 1; memcpy(h+20, &pcm, 2);
    memcpy(h+22, &ch16, 2);
    memcpy(h+24, &rate32, 4);
    memcpy(h+28, &byte_rate, 4);
    memcpy(h+32, &block, 2);
    memcpy(h+34, &bits, 2);
    memcpy(h+36, "data", 4);
    memcpy(h+40, &data_bytes, 4);
    fwrite(h, 1, 44, f);
}

static void* cap_thread(void *arg) {
    (void)arg;
    int16_t buf[960*2];
    int64_t timeout = 20 * 1000 * 1000LL; /* 20ms */
    while (g.running && g.stream) {
        int32_t n = g.read(g.stream, buf, 960, timeout);
        if (n > 0 && g.wav) {
            fwrite(buf, 2, (size_t)n, g.wav);
            g.data_size += (long)n * 2;
        }
    }
    return NULL;
}

JNIEXPORT jboolean JNICALL
Java_com_fg_screenrecorder_MicCapture_nativeStart(JNIEnv *env, jclass cls, jstring path, jint rate, jint ch) {
    (void)cls;
    if (g.running) return JNI_FALSE;

    g.lib = dlopen("libaaudio.so", RTLD_NOW);
    if (!g.lib) return JNI_FALSE;

    g.create   = (fn_create)sym(g.lib, "AAudio_createStreamBuilder");
    g.set_dir  = (fn_set_dir)sym(g.lib, "AAudioStreamBuilder_setDirection");
    g.set_fmt  = (fn_set_fmt)sym(g.lib, "AAudioStreamBuilder_setFormat");
    g.set_rate = (fn_set_rate)sym(g.lib, "AAudioStreamBuilder_setSampleRate");
    g.set_ch   = (fn_set_ch)sym(g.lib, "AAudioStreamBuilder_setChannelCount");
    g.set_perf = (fn_set_perf)sym(g.lib, "AAudioStreamBuilder_setPerformanceMode");
    g.open     = (fn_open)sym(g.lib, "AAudioStreamBuilder_openStream");
    g.req_start= (fn_req_start)sym(g.lib, "AAudioStream_requestStart");
    g.req_stop = (fn_req_stop)sym(g.lib, "AAudioStream_requestStop");
    g.read     = (fn_read)sym(g.lib, "AAudioStream_read");
    g.close    = (fn_close)sym(g.lib, "AAudioStream_close");
    g.destroy  = (fn_destroy)sym(g.lib, "AAudioStreamBuilder_delete");
    if (!g.create || !g.open || !g.read || !g.req_start) { dlclose(g.lib); g.lib=NULL; return JNI_FALSE; }

    g.sample_rate = rate; g.channels = ch;
    g.create(&g.builder);
    if (!g.builder) { dlclose(g.lib); g.lib=NULL; return JNI_FALSE; }
    g.set_dir(g.builder, AAUDIO_DIRECTION_INPUT);
    g.set_fmt(g.builder, AAUDIO_FORMAT_PCM_I16);
    g.set_rate(g.builder, rate);
    g.set_ch(g.builder, ch);
    g.set_perf(g.builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    if (g.open(g.builder, &g.stream) != 0 || !g.stream || g.req_start(g.stream) != 0) {
        if (g.stream) g.close(g.stream);
        g.destroy(g.builder); g.builder=NULL; g.stream=NULL;
        dlclose(g.lib); g.lib=NULL; return JNI_FALSE;
    }

    const char *p = (*env)->GetStringUTFChars(env, path, NULL);
    g.wav = fopen(p, "wb");
    (*env)->ReleaseStringUTFChars(env, path, p);
    if (!g.wav) {
        g.req_stop(g.stream); g.close(g.stream); g.destroy(g.builder);
        dlclose(g.lib); g.lib=NULL; g.stream=NULL; g.builder=NULL;
        return JNI_FALSE;
    }
    write_wav_header(g.wav, 0, rate, ch);
    g.data_size = 0;
    g.running = 1;
    pthread_create(&g.thread, NULL, cap_thread, NULL);
    return JNI_TRUE;
}

JNIEXPORT jlong JNICALL
Java_com_fg_screenrecorder_MicCapture_nativeStop(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    if (!g.running) return 0;
    g.running = 0;
    pthread_join(g.thread, NULL);
    if (g.stream) { g.req_stop(g.stream); g.close(g.stream); g.stream=NULL; }
    if (g.builder) { g.destroy(g.builder); g.builder=NULL; }
    long total = g.data_size;
    if (g.wav) { write_wav_header(g.wav, total, g.sample_rate, g.channels); fclose(g.wav); g.wav=NULL; }
    if (g.lib) { dlclose(g.lib); g.lib=NULL; }
    return (jlong)total;
}

JNIEXPORT jboolean JNICALL
Java_com_fg_screenrecorder_MicCapture_nativeAvailable(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    void *h = dlopen("libaaudio.so", RTLD_NOW);
    if (!h) return JNI_FALSE;
    dlclose(h);
    return JNI_TRUE;
}
