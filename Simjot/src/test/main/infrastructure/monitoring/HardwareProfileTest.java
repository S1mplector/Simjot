/*
 * SIMJOT - No Derivatives License
 *
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 *
 * See LICENSE for full terms.
 */

package main.infrastructure.monitoring;

import static main.infrastructure.monitoring.HardwareProfile.Architecture.APPLE_SILICON;
import static main.infrastructure.monitoring.HardwareProfile.Architecture.INTEL_64;
import static main.infrastructure.monitoring.HardwareProfile.Architecture.UNKNOWN;
import static main.infrastructure.monitoring.HardwareProfile.GraphicsCapability.METAL_COMPAT;
import static main.infrastructure.monitoring.HardwareProfile.GraphicsCapability.METAL_NATIVE;
import static main.infrastructure.monitoring.HardwareProfile.GraphicsCapability.OPENGL_FULL;
import static main.infrastructure.monitoring.HardwareProfile.GraphicsCapability.OPENGL_LEGACY;
import static main.infrastructure.monitoring.HardwareProfile.GraphicsCapability.SOFTWARE;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HardwareProfileTest {

    @Test
    void usesMetalOnIntegratedIntelGpuWhenSupported() {
        assertEquals(METAL_COMPAT, HardwareProfile.classifyGraphicsCapability(
            INTEL_64, true, false, "Intel(R) Core(TM) i5", 8));
    }

    @Test
    void usesMetalOnDiscreteIntelGpuWhenSupported() {
        assertEquals(METAL_COMPAT, HardwareProfile.classifyGraphicsCapability(
            INTEL_64, true, true, "Intel(R) Core(TM) i7", 8));
    }

    @Test
    void fallsBackToOpenGlForCapableIntelGpuWithoutMetal() {
        assertEquals(OPENGL_FULL, HardwareProfile.classifyGraphicsCapability(
            INTEL_64, false, false, "Intel(R) Core(TM) i5", 4));
    }

    @Test
    void fallsBackToLegacyOpenGlForOlderIntelGpu() {
        assertEquals(OPENGL_LEGACY, HardwareProfile.classifyGraphicsCapability(
            INTEL_64, false, false, "Intel Core 2 Duo", 2));
    }

    @Test
    void keepsNativeMetalProfileOnAppleSilicon() {
        assertEquals(METAL_NATIVE, HardwareProfile.classifyGraphicsCapability(
            APPLE_SILICON, true, false, "Apple M4", 10));
    }

    @Test
    void usesSoftwareRenderingForUnknownHardware() {
        assertEquals(SOFTWARE, HardwareProfile.classifyGraphicsCapability(
            UNKNOWN, false, false, "Unknown CPU", 1));
    }
}
