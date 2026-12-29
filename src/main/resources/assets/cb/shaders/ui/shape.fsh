#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 local;
layout(location = 2) in vec2 extent;
layout(location = 3) in vec3 look;
layout(location = 4) in float radius;

layout(location = 0) out vec4 fragColor;

// Distance from p to the edge of a box of half size b with corners of radius r: negative inside.
float roundedBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

// Distance from p to the line from the origin to b.
float line(vec2 p, vec2 b) {
    float t = clamp(dot(p, b) / max(dot(b, b), 1e-4), 0.0, 1.0);
    return length(p - b * t);
}

void main() {
    float outline = look.x * 32.0;
    float softness = look.y * 64.0;
    float d = look.z > 0.5 ? line(local, extent) - radius : roundedBox(local, extent, radius);
    if (outline > 0.0) d = abs(d + outline * 0.5) - outline * 0.5;
    vec4 color = vertexColor;
    color.a *= softness > 0.0 ? 1.0 - smoothstep(-softness, softness, d) : clamp(0.5 - d, 0.0, 1.0);
    if (color.a <= 0.002) {
        discard;
    }
    fragColor = color * ColorModulator;
}
