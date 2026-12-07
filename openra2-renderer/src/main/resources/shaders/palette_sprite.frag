#version 450

layout(location = 0) in vec2 fragUv;
layout(location = 1) flat in vec4 fragDepthParams;
layout(location = 2) flat in uint fragPaletteRow;
layout(location = 3) flat in uint fragBlendMode;
layout(location = 4) flat in vec4 fragTint;
layout(location = 0) out vec4 outColor;

layout(set = 0, binding = 0) uniform sampler2D indexAtlas;
layout(set = 0, binding = 1) uniform sampler2D palettes;

void main() {
    vec2 texel = texture(indexAtlas, fragUv).rg;
    uint index = uint(round(texel.r * 255.0));
    if (index == 0u) {
        discard;
    }
    float depthOffset = round(texel.g * 255.0);
    gl_FragDepth = depthOffset > 0.0
        ? clamp(fragDepthParams.y + depthOffset * fragDepthParams.z, 0.0, 1.0)
        : fragDepthParams.x;

    // blendMode: 0=OPAQUE, 1=SHADOW, 2=ADDITIVE, 3=ALPHA, 4=ALPHA_IMAGE
    if (fragBlendMode == 1u) {
        outColor = vec4(0.0, 0.0, 0.0, 0.5);
        return;
    }
    float opacity = fragDepthParams.w;
    if (fragBlendMode == 4u) {
        float factor = 1.0 + (float(index) / 128.0 - 1.0) * opacity;
        float low = clamp(factor, 0.0, 1.0);
        float high = clamp(factor - 1.0, 0.0, 1.0);
        outColor = vec4(low, low, low, high);
        return;
    }
    vec4 color = texelFetch(palettes, ivec2(int(index), int(fragPaletteRow)), 0);
    vec3 litRgb = clamp(color.rgb * fragTint.rgb, 0.0, 1.0);
    if (fragBlendMode == 2u) {
        outColor = vec4(litRgb * opacity, 1.0);
        return;
    }
    if (fragBlendMode == 3u) {
        outColor = vec4(litRgb, opacity);
        return;
    }
    outColor = vec4(litRgb, 1.0);
}
