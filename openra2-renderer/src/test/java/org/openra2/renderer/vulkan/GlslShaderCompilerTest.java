package org.openra2.renderer.vulkan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.Test;

final class GlslShaderCompilerTest {

    @Test
    void compilesPaletteShadersWhenShadercNativesAreAvailable() {
        GlslShaderCompiler.NativeProbe probe = GlslShaderCompiler.probeNatives();
        assumeTrue(probe.available(), probe.summary());
        try (GlslShaderCompiler compiler = new GlslShaderCompiler()) {
            byte[] vertex = compiler.compileResource("palette_sprite.vert", ShaderKind.VERTEX);
            byte[] fragment = compiler.compileResource("palette_sprite.frag", ShaderKind.FRAGMENT);
            assertTrue(vertex.length >= 20);
            assertTrue(fragment.length >= 20);
            assertEquals(0x07230203, magic(vertex));
            assertEquals(0x07230203, magic(fragment));
        }
    }

    private static int magic(byte[] spirv) {
        return (spirv[0] & 0xFF)
                | ((spirv[1] & 0xFF) << 8)
                | ((spirv[2] & 0xFF) << 16)
                | ((spirv[3] & 0xFF) << 24);
    }
}
