/*
 * SIMJOT - No Derivatives License
 *
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 *
 * See LICENSE for full terms.
 */

/*
 * Repeatable microbenchmark for the native image paths used by wallpapers,
 * editor backgrounds, icons, and pasted-image resizing.
 *
 * This is intentionally a standalone tool rather than a ctest: timings are
 * machine-dependent and should be compared on the same host/build.
 */

#include "simjot_native.h"

#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

static uint64_t monotonic_ns(void) {
    struct timespec ts;
    if (clock_gettime(CLOCK_MONOTONIC, &ts) != 0) return 0;
    return (uint64_t)ts.tv_sec * 1000000000ULL + (uint64_t)ts.tv_nsec;
}

static void fill_image(uint32_t* pixels, int width, int height) {
    uint32_t state = 0x6d2b79f5u;
    for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
            state = state * 1664525u + 1013904223u;
            uint32_t r = ((uint32_t)x * 255u) / (uint32_t)(width > 1 ? width - 1 : 1);
            uint32_t g = ((uint32_t)y * 255u) / (uint32_t)(height > 1 ? height - 1 : 1);
            uint32_t b = (state >> 24) & 0xffu;
            pixels[(size_t)y * (size_t)width + (size_t)x] =
                    0xff000000u | (r << 16) | (g << 8) | b;
        }
    }
}

static uint64_t checksum(const uint32_t* pixels, size_t count) {
    uint64_t hash = 1469598103934665603ULL;
    size_t stride = count > 4096 ? count / 4096 : 1;
    for (size_t i = 0; i < count; i += stride) {
        hash ^= pixels[i];
        hash *= 1099511628211ULL;
    }
    return hash;
}

static double benchmark_scale(const uint32_t* src, int src_w, int src_h,
                              uint32_t* dst, int dst_w, int dst_h, int iterations) {
    for (int i = 0; i < 2; i++) {
        if (!simjot_image_scale(src, src_w, src_h, dst, dst_w, dst_h, 2)) return -1.0;
    }

    uint64_t start = monotonic_ns();
    for (int i = 0; i < iterations; i++) {
        if (!simjot_image_scale(src, src_w, src_h, dst, dst_w, dst_h, 2)) return -1.0;
    }
    uint64_t elapsed = monotonic_ns() - start;
    return (double)elapsed / 1000000.0 / (double)iterations;
}

static double benchmark_blur(const uint32_t* original, uint32_t* work,
                             int width, int height, int radius, int iterations) {
    size_t bytes = (size_t)width * (size_t)height * sizeof(uint32_t);
    memcpy(work, original, bytes);
    if (!simjot_image_blur(work, width, height, radius)) return -1.0;

    uint64_t start = monotonic_ns();
    for (int i = 0; i < iterations; i++) {
        memcpy(work, original, bytes);
        if (!simjot_image_blur(work, width, height, radius)) return -1.0;
    }
    uint64_t elapsed = monotonic_ns() - start;
    return (double)elapsed / 1000000.0 / (double)iterations;
}

int main(int argc, char** argv) {
    int iterations = 12;
    if (argc == 2) {
        iterations = atoi(argv[1]);
        if (iterations < 1 || iterations > 1000) {
            fprintf(stderr, "iterations must be between 1 and 1000\n");
            return 2;
        }
    }

    const int src_w = 3840;
    const int src_h = 2160;
    const int dst_w = 1280;
    const int dst_h = 720;
    size_t src_count = (size_t)src_w * (size_t)src_h;
    size_t dst_count = (size_t)dst_w * (size_t)dst_h;

    uint32_t* src = (uint32_t*)malloc(src_count * sizeof(uint32_t));
    uint32_t* dst = (uint32_t*)malloc(dst_count * sizeof(uint32_t));
    uint32_t* blur = (uint32_t*)malloc(dst_count * sizeof(uint32_t));
    if (!src || !dst || !blur) {
        fprintf(stderr, "image benchmark allocation failed\n");
        free(src);
        free(dst);
        free(blur);
        return 1;
    }

    fill_image(src, src_w, src_h);
    double scale_ms = benchmark_scale(src, src_w, src_h, dst, dst_w, dst_h, iterations);
    double blur_ms = benchmark_blur(dst, blur, dst_w, dst_h, 5, iterations);
    if (scale_ms < 0.0 || blur_ms < 0.0) {
        fprintf(stderr, "native image operation failed\n");
        free(src);
        free(dst);
        free(blur);
        return 1;
    }

    printf("Simjot native image benchmark (%d iterations)\n", iterations);
    printf("scale 3840x2160 -> 1280x720: %.3f ms/op\n", scale_ms);
    printf("blur  1280x720 radius 5:      %.3f ms/op\n", blur_ms);
    printf("checksum: %016llx\n", (unsigned long long)(checksum(dst, dst_count) ^ checksum(blur, dst_count)));

    free(src);
    free(dst);
    free(blur);
    return 0;
}
