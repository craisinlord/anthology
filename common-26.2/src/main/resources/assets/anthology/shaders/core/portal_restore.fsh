#version 330

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    if (texelFetch(Sampler0, pixel, 0).r > 0.5) {
        discard;
    }
    gl_FragDepth = texelFetch(Sampler1, pixel, 0).r;
    fragColor = vec4(0.0);
}
