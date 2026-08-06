/*
 * SIMJOT - No Derivatives License
 * 
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 * 
 * See LICENSE for full terms.
 */

#include "simjot_native.h"

#ifdef __APPLE__
#import <Accelerate/Accelerate.h>
#include <stdlib.h>

static inline int32_t simjot_clampi32(int32_t v, int32_t lo, int32_t hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}

static inline uint8_t simjot_clamp_u8(int v) {
    return (uint8_t)(v < 0 ? 0 : (v > 255 ? 255 : v));
}
#endif

extern "C" int32_t simjot_macos_image_scale_argb(const int32_t* src_argb, int32_t src_w, int32_t src_h,
                                                    int32_t* dst_argb, int32_t dst_w, int32_t dst_h,
                                                    int32_t quality) {
#ifdef __APPLE__
    if (!src_argb || !dst_argb || src_w <= 0 || src_h <= 0 || dst_w <= 0 || dst_h <= 0) return 0;

    /*
     * vImage operates on four independent 8-bit channels. The in-memory byte
     * order of a Java/C ARGB int is therefore irrelevant for scaling: using
     * the int buffers directly preserves the packed value while avoiding two
     * full-frame allocations and two conversion passes.
     */
    vImage_Buffer src = {
        .data = (void*)src_argb,
        .height = (vImagePixelCount)src_h,
        .width = (vImagePixelCount)src_w,
        .rowBytes = (size_t)src_w * 4u
    };
    vImage_Buffer dst = {
        .data = dst_argb,
        .height = (vImagePixelCount)dst_h,
        .width = (vImagePixelCount)dst_w,
        .rowBytes = (size_t)dst_w * 4u
    };

    vImage_Flags flags = kvImageNoFlags;
    if (quality >= 1) flags |= kvImageHighQualityResampling;

    vImage_Error err = vImageScale_ARGB8888(&src, &dst, NULL, flags);
    return err == kvImageNoError ? 1 : 0;
#else
    (void)src_argb;
    (void)src_w;
    (void)src_h;
    (void)dst_argb;
    (void)dst_w;
    (void)dst_h;
    (void)quality;
    return 0;
#endif
}

extern "C" int32_t simjot_macos_image_blur_argb(int32_t* argb, int32_t width, int32_t height, int32_t radius) {
#ifdef __APPLE__
    if (!argb || width <= 0 || height <= 0 || radius < 1) return 0;

    radius = simjot_clampi32(radius, 1, 64);
    uint32_t kernel = (uint32_t)(radius * 2 + 1);

    size_t bytes = (size_t)width * (size_t)height * sizeof(int32_t);
    vImage_Buffer in = {
        .data = argb,
        .height = (vImagePixelCount)height,
        .width = (vImagePixelCount)width,
        .rowBytes = (size_t)width * 4u
    };

    /* Ask Accelerate once for its scratch requirement and use one contiguous
     * workspace for both intermediate frames plus that scratch storage. */
    vImage_Flags flags = kvImageEdgeExtend;
    vImage_Error temp_query = vImageBoxConvolve_ARGB8888(
        &in, &in, NULL, 0, 0, kernel, kernel, NULL,
        flags | kvImageGetTempBufferSize);
    size_t temp_bytes = temp_query > 0 ? (size_t)temp_query : 0u;
    if (bytes > SIZE_MAX / 2u || temp_bytes > SIZE_MAX - bytes * 2u) return 0;

    uint8_t* workspace = (uint8_t*)malloc(bytes * 2u + temp_bytes);
    if (!workspace) return 0;
    uint8_t* mid_buf = workspace;
    uint8_t* out_buf = workspace + bytes;
    void* temp_buf = temp_bytes > 0 ? workspace + bytes * 2u : NULL;

    vImage_Buffer mid = {
        .data = mid_buf,
        .height = (vImagePixelCount)height,
        .width = (vImagePixelCount)width,
        .rowBytes = (size_t)width * 4u
    };
    vImage_Buffer out = {
        .data = out_buf,
        .height = (vImagePixelCount)height,
        .width = (vImagePixelCount)width,
        .rowBytes = (size_t)width * 4u
    };

    vImage_Error err = kvImageNoError;

    // Three box passes approximate Gaussian blur at much lower CPU cost.
    err = vImageBoxConvolve_ARGB8888(&in, &mid, temp_buf, 0, 0, kernel, kernel, NULL, flags);
    if (err == kvImageNoError) {
        err = vImageBoxConvolve_ARGB8888(&mid, &out, temp_buf, 0, 0, kernel, kernel, NULL, flags);
    }
    if (err == kvImageNoError) {
        err = vImageBoxConvolve_ARGB8888(&out, &in, temp_buf, 0, 0, kernel, kernel, NULL, flags);
    }

    free(workspace);
    return err == kvImageNoError ? 1 : 0;
#else
    (void)argb;
    (void)width;
    (void)height;
    (void)radius;
    return 0;
#endif
}

extern "C" int32_t simjot_macos_image_tint_argb(int32_t* argb, int32_t width, int32_t height,
                                                   int32_t tint_color, float intensity) {
#ifdef __APPLE__
    if (!argb || width <= 0 || height <= 0) return 0;

    if (intensity < 0.0f) intensity = 0.0f;
    if (intensity > 1.0f) intensity = 1.0f;

    int tr = (tint_color >> 16) & 0xFF;
    int tg = (tint_color >> 8) & 0xFF;
    int tb = tint_color & 0xFF;

    float inv = 1.0f - intensity;
    int32_t pixels = width * height;

    for (int32_t i = 0; i < pixels; i++) {
        int32_t p = argb[i];
        int a = (p >> 24) & 0xFF;
        int r = (p >> 16) & 0xFF;
        int g = (p >> 8) & 0xFF;
        int b = p & 0xFF;

        r = (int)(r * inv + tr * intensity + 0.5f);
        g = (int)(g * inv + tg * intensity + 0.5f);
        b = (int)(b * inv + tb * intensity + 0.5f);

        argb[i] = (a << 24) | (simjot_clamp_u8(r) << 16) | (simjot_clamp_u8(g) << 8) | simjot_clamp_u8(b);
    }

    return 1;
#else
    (void)argb;
    (void)width;
    (void)height;
    (void)tint_color;
    (void)intensity;
    return 0;
#endif
}
