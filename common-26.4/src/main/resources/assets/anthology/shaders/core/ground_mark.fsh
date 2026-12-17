#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:oit.glsl>

layout(location = 0) in vec2 ground;
layout(location = 1) flat in vec4 Size;
layout(location = 2) flat in vec2 Center;
layout(location = 3) flat in int Shape;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

const vec3 PINK = vec3(0.84, 0.086, 0.376);
const vec3 PALE = vec3(1.0, 0.745, 0.84);

vec4 markColor() {
    vec2 snapped = (floor(ground * 8.0) + 0.5) / 8.0;
    vec2 q = snapped - Center;
    float r = length(q);
    if (Shape == 4) {
        if (r >= Size.x) discard;
        return vec4(0.07, 0.04, 0.17, r < Size.x * 0.72 ? 0.8 : 0.5);
    }
    if (Shape == 3) {
        float h = (r - Size.x + 0.8) / 1.6;
        if (h <= 0.0 || h >= 1.0) discard;
        vec3 ring = Size.y > 0.5
                ? (h > 0.86 || h < 0.28 ? vec3(0.184, 0.353, 0.063) : h > 0.5 ? vec3(0.941, 0.973, 0.659) : vec3(0.604, 0.82, 0.227))
                : (h > 0.86 || h < 0.28 ? vec3(0.13, 0.30, 0.44) : h > 0.5 ? vec3(0.886, 1.0, 0.984) : vec3(0.376, 0.714, 0.749));
        return vec4(ring, 1.0);
    }
    if (Shape == 5) {
        if (abs(r - Size.x * 0.95) >= max(0.14, Size.x * 0.06)) discard;
        return vec4(1.0, 0.83, 0.37, 0.45 + 0.55 * Size.z);
    }
    if (Shape == 6) {
        float rim = Size.x - r;
        if (rim <= 0.0) discard;
        if (rim < 0.18) return vec4(0.80, 1.0, 0.96, 0.95);
        if (rim < 0.34) return vec4(0.10, 0.26, 0.36, 0.8);
        float alpha;
        if (Size.y > 0.5) {
            float ahead = q.x * sin(Size.w) + q.y * cos(Size.w);
            float side = abs(q.x * cos(Size.w) - q.y * sin(Size.w));
            alpha = ahead > 0.0 && side < 0.55 ? (side < 0.3 ? 1.0 : 0.6) : 0.08;
        } else {
            alpha = mod(atan(q.x, q.y) - Size.w, 6.2831853) < Size.z * 6.2831853 ? 0.34 : 0.10;
        }
        return vec4(0.80, 1.0, 0.96, alpha);
    }
    float edge;
    float filled;
    float stripe;
    if (Shape == 0 || Shape == 7) {
        edge = Size.x - r;
        filled = Size.x * Size.z - r;
        stripe = step(fract((snapped.x + snapped.y) * 0.5), 0.42);
    } else if (Shape == 1) {
        edge = min(r - Size.x, Size.y - r);
        filled = Size.x + (Size.y - Size.x) * Size.z - r;
        stripe = step(fract((snapped.x + snapped.y) * 0.5), 0.42);
    } else if (Shape == 9) {
        float ahead = q.x * sin(Size.w) + q.y * cos(Size.w);
        float side = abs(q.x * cos(Size.w) - q.y * sin(Size.w));
        edge = min(Size.x - r, ahead * sin(Size.y) - side * cos(Size.y));
        filled = Size.x * Size.z - r;
        stripe = step(fract(r / 3.0 - Size.z * 3.0), 0.34);
    } else {
        float sn = sin(Size.w);
        float cs = cos(Size.w);
        float along = q.x * sn + q.y * cs;
        float across = abs(q.x * cs - q.y * sn);
        edge = min(Size.x - across, min(along, Size.y - along));
        filled = Size.y * Size.z - along;
        stripe = step(fract((along + across) / 3.0 - Size.z * 3.0), 0.34);
    }
    if (edge <= 0.0) discard;
    if (edge >= 0.4 && (Shape == 7 || Shape == 8)) discard;
    vec4 color = vec4(PINK, filled > 0.0 ? mix(0.62, 0.82, stripe) : mix(0.3, 0.5, stripe));
    if (abs(filled) < 0.13) color = vec4(PALE, 1.0);
    if (edge < 0.4) color = vec4(PINK * 1.05, 1.0);
    if (edge < 0.2) color = vec4(PALE, 1.0);
    return color;
}

void main() {
    vec4 color = markColor();
    if (color.a == 0.0) {
        discard;
    }
    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    #endif
    fragColor = color;
    #endif
}
