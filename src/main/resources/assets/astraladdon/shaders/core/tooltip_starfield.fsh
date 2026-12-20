#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform int MaskMode;
uniform float Phase;

in vec4 vertexColor;
in vec2 glyphUv;
in vec2 titlePos;

out vec4 fragColor;

const float TAU = 6.28318530718;

float hash(vec2 cell) {
    vec3 p = fract(vec3(cell.xyx) * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float cloudNoise(vec2 position, float period) {
    vec2 cell = floor(position);
    vec2 blend = fract(position);
    blend = blend * blend * (3.0 - 2.0 * blend);
    float lower = mix(hash(mod(cell, period)), hash(mod(cell + vec2(1.0, 0.0), period)), blend.x);
    float upper = mix(hash(mod(cell + vec2(0.0, 1.0), period)), hash(mod(cell + 1.0, period)), blend.x);
    return mix(lower, upper, blend.y);
}

float stars(vec2 position, float density, float size) {
    vec2 cell = mod(floor(position), 16.0);
    float seed = hash(cell);
    vec2 center = 0.25 + 0.5 * vec2(hash(cell + 3.2), hash(cell + 9.7));
    float distance = length(fract(position) - center) / size;
    float glow = exp(-9.0 * distance * distance);
    float core = exp(-46.0 * distance * distance);
    float twinkle = 0.75 + 0.25 * sin(TAU * (2.0 * Phase + seed));
    return step(1.0 - density, seed) * (0.38 * glow + 0.62 * core) * twinkle;
}

vec3 starfield(vec2 position) {
    vec2 drift = vec2(8.0 * Phase, 0.27 * sin(TAU * Phase));
    float cloud = cloudNoise(position * vec2(0.077, 0.16) - drift, 8.0);
    float wisps = cloudNoise(position * vec2(0.17, 0.31) - 2.0 * drift + vec2(3.1, 5.2), 8.0);
    float ribbon = 0.5 + 0.5 * sin(position.x * 0.145 + position.y * 0.24 - 2.0 * TAU * Phase + 2.3 * cloud);
    vec3 violet = vec3(0.62, 0.39, 0.96);
    vec3 indigo = vec3(0.37, 0.50, 0.98);
    vec3 ice = vec3(0.64, 0.88, 1.0);
    vec3 lavender = vec3(0.84, 0.70, 1.0);
    vec3 sky = mix(violet, indigo, smoothstep(0.17, 0.85, cloud));
    sky = mix(sky, mix(lavender, ice, cloud), smoothstep(0.16, 0.91, 0.63 * ribbon + 0.37 * wisps));
    float glow = stars(position / 4.8 - vec2(16.0 * Phase, 0.12 * sin(TAU * Phase)), 0.52, 0.58);
    glow += 0.92 * stars(position / 8.4 - vec2(16.0 * Phase, 0.0) + vec2(5.2, 1.3), 0.48, 0.49);
    return mix(sky, vec3(0.96, 0.98, 1.0), clamp(glow, 0.0, 1.0));
}

void main() {
    vec4 glyph = texture(Sampler0, glyphUv);
    float coverage = MaskMode == 1 ? glyph.r : glyph.a;
    if (MaskMode == 2) {
        float distance = coverage - 127.0 / 255.0 + 0.04;
        coverage = clamp(distance / max(fwidth(distance), 0.001) + 0.5, 0.0, 1.0);
    }
    float alpha = coverage * vertexColor.a * ColorModulator.a;
    if (alpha < 0.01) discard;

    // Both font renderers darken white vertices for the tooltip's drop shadow.
    vec3 color = vertexColor.r < 0.5 ? vec3(0.13, 0.08, 0.24) : starfield(titlePos);
    fragColor = vec4(color * ColorModulator.rgb, alpha);
}
