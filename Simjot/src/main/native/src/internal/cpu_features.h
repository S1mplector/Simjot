/*
 * SIMJOT - No Derivatives License
 *
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 *
 * See LICENSE for full terms.
 */

#ifndef SIMJOT_INTERNAL_CPU_FEATURES_H
#define SIMJOT_INTERNAL_CPU_FEATURES_H

/*
 * Keep the library's baseline compatible with older Intel Macs while allowing
 * individual hot functions to use newer instructions after a runtime check.
 * Clang and GCC compile target-attributed functions separately, so AVX2 opcodes
 * cannot leak into the baseline path or the library's global initializers.
 */
#if (defined(__x86_64__) || defined(__i386__)) \
        && (defined(__clang__) || defined(__GNUC__))
#define SIMJOT_X86_RUNTIME_DISPATCH 1
#define SIMJOT_TARGET_AVX2 __attribute__((target("avx2")))

static inline int simjot_cpu_supports_avx2(void) {
    return __builtin_cpu_supports("avx2") != 0;
}
#else
#define SIMJOT_X86_RUNTIME_DISPATCH 0
#define SIMJOT_TARGET_AVX2

static inline int simjot_cpu_supports_avx2(void) {
#ifdef __AVX2__
    return 1;
#else
    return 0;
#endif
}
#endif

#endif
