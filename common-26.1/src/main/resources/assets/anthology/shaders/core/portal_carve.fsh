#version 330

uniform sampler2D Sampler0;

flat in vec2 depthValues;
out vec4 fragColor;

void main() {
    bool inside = texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0).r > 0.5;
    gl_FragDepth = inside ? depthValues.x : depthValues.y;
    fragColor = vec4(0.0);
}
