#version 330
#extension GL_ARB_separate_shader_objects : require

// cb's menu: boxes, outlines, shadows and lines. Each is worked out per pixel from its distance to the shape's edge, so
// it is smooth over exactly one screen pixel at any size. See rabidrat.cb.ui.kit.Shape for what each attribute carries.

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
// A box: this corner's offset from its centre. A line: the offset from its start.
layout(location = 2) in vec2 UV0;
// A box: half its width and height. A line: from its start to its end.
layout(location = 3) in vec2 UV3;
// x: outline width / 32 (0 fills), y: softness / 64 (0 is a one-pixel edge), z: 0 for a box, 1 for a line.
layout(location = 4) in vec3 Normal;
// A box: its corner radius. A line: half its thickness.
layout(location = 5) in float LineWidth;

layout(location = 0) out vec4 vertexColor;
layout(location = 1) out vec2 local;
layout(location = 2) out vec2 extent;
layout(location = 3) out vec3 look;
layout(location = 4) out float radius;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexColor = Color;
    local = UV0;
    extent = UV3;
    look = Normal;
    radius = LineWidth;
}
