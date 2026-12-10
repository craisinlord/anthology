#version 330

in vec3 Position;
in vec4 Color;

flat out vec2 depthValues;

void main() {
    gl_Position = vec4(Position, 1.0);
    depthValues = Color.rg;
}
