#version 450

layout(push_constant) uniform Viewport {
    vec2 size;
} viewport;

layout(location = 0) in vec2 inOffset;
layout(location = 1) in vec4 inDest;
layout(location = 2) in vec4 inUv;
layout(location = 3) in vec4 inDepthParams;
layout(location = 4) in uint inPaletteRow;
layout(location = 5) in uint inBlendMode;
layout(location = 6) in vec4 inTint;

layout(location = 0) out vec2 fragUv;
layout(location = 1) flat out vec4 fragDepthParams;
layout(location = 2) flat out uint fragPaletteRow;
layout(location = 3) flat out uint fragBlendMode;
layout(location = 4) flat out vec4 fragTint;

void main() {
    vec2 position = inDest.xy + inOffset * inDest.zw;
    vec2 ndc = vec2(
        position.x / viewport.size.x * 2.0 - 1.0,
        position.y / viewport.size.y * 2.0 - 1.0);
    gl_Position = vec4(ndc, inDepthParams.x, 1.0);
    fragUv = mix(inUv.xy, inUv.zw, inOffset);
    fragDepthParams = inDepthParams;
    fragPaletteRow = inPaletteRow;
    fragBlendMode = inBlendMode;
    fragTint = inTint;
}
