#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec2 UV3;
layout(location = 3) in float LineWidth;
layout(location = 4) in ivec2 UV1;
layout(location = 5) in ivec2 UV2;

layout(location = 0) out vec2 ground;
layout(location = 1) flat out vec4 Size;
layout(location = 2) flat out vec2 Center;
layout(location = 3) flat out int Shape;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    ground = UV0;
    Size = vec4(UV3, LineWidth, float(UV1.y) * (6.2831853 / 32767.0));
    Center = vec2(UV2) / 32767.0;
    Shape = UV1.x;
}
