#version 450

layout(location = 0) in vec2 fragUv;
layout(location = 1) flat in uint fragPaletteRow;
layout(location = 2) flat in uint fragDarkenDestination;
layout(location = 0) out vec4 outColor;

layout(set = 0, binding = 0) uniform sampler2D indexAtlas;
layout(set = 0, binding = 1) uniform sampler2D palettes;

void main() {
    float indexNormalized = texture(indexAtlas, fragUv).r;
    uint index = uint(round(indexNormalized * 255.0));
    if (index == 0u) {
        discard;
    }
    if (fragDarkenDestination != 0u) {
        outColor = vec4(0.0, 0.0, 0.0, 0.5);
        return;
    }
    vec4 color = texelFetch(palettes, ivec2(int(index), int(fragPaletteRow)), 0);
    outColor = vec4(color.rgb, 1.0);
}
