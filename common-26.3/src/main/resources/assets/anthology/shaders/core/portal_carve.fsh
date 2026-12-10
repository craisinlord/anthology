#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;

layout(location = 0) flat in vec2 depthValues;

layout(location = 0) out vec4 fragColor;

void main() {
    bool inside = texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0).r > 0.5;
    gl_FragDepth = inside ? depthValues.x : depthValues.y;
    fragColor = vec4(0.0);
}
