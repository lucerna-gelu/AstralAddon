#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform int MaskMode;
uniform float Phase;
uniform float Alpha;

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
    vec2 center = 0.22 + 0.56 * vec2(hash(cell + 3.2), hash(cell + 9.7));
    float dist = length(fract(position) - center) / size;
    float glow = exp(-8.0 * dist * dist);
    float core = exp(-42.0 * dist * dist);
    float twinkle = 0.72 + 0.28 * sin(TAU * (2.0 * Phase + seed));
    return step(1.0 - density, seed) * (0.40 * glow + 0.60 * core) * twinkle;
}

vec3 divineLight(vec2 position) {
    vec2 drift = vec2(6.0 * Phase, 0.22 * sin(TAU * Phase));
    float silk = cloudNoise(position * vec2(0.068, 0.14) - drift, 8.0);
    float wisps = cloudNoise(position * vec2(0.15, 0.28) - 1.8 * drift + vec2(2.7, 4.3), 8.0);
    float ribbon = 0.5 + 0.5 * sin(position.x * 0.11 + position.y * 0.22 - 2.0 * TAU * Phase + 2.0 * silk);

    // Sacred luminous white palette: pearl alabaster -> moonlight silver -> warm champagne-white -> pure blazing white
    vec3 pearl = vec3(0.80, 0.87, 0.98);
    vec3 silver = vec3(0.92, 0.96, 1.00);
    vec3 champagne = vec3(1.00, 0.96, 0.88);
    vec3 pureWhite = vec3(1.00, 1.00, 1.00);

    vec3 base = mix(pearl, silver, smoothstep(0.18, 0.82, silk));
    base = mix(base, mix(champagne, pureWhite, wisps), smoothstep(0.18, 0.92, 0.62 * ribbon + 0.38 * wisps));

    // Gentle sacred radiance wave sweeping across the script
    float wave = 0.5 + 0.5 * sin(position.x * 0.055 - TAU * Phase * 2.0);
    base = mix(base, pureWhite, 0.28 * pow(wave, 3.0));

    // Fine incandescent diamond stars twinkling inside the white divine glyph strokes
    float glint = stars(position / 4.2 - vec2(12.0 * Phase, 0.10 * sin(TAU * Phase)), 0.56, 0.56);
    glint += 0.85 * stars(position / 7.5 - vec2(12.0 * Phase, 0.0) + vec2(4.1, 2.3), 0.50, 0.48);
    return mix(base, pureWhite, clamp(glint * 0.95, 0.0, 1.0));
}

void main() {
    vec4 glyph = texture(Sampler0, glyphUv);
    float coverage = MaskMode == 1 ? glyph.r : glyph.a;
    if (MaskMode == 2) {
        float distance = coverage - 127.0 / 255.0 + 0.04;
        coverage = clamp(distance / max(fwidth(distance), 0.001) + 0.5, 0.0, 1.0);
    }
    float alpha = coverage * vertexColor.a * ColorModulator.a * Alpha;
    if (alpha < 0.01) discard;

    // Drop shadow rendered as a soft dark-astral ink veil so pure divine white stays crisp even over white marble
    if (vertexColor.r < 0.5) {
        fragColor = vec4(vec3(0.08, 0.13, 0.25) * ColorModulator.rgb, alpha * 0.72);
        return;
    }

    vec3 color = divineLight(titlePos);
    fragColor = vec4(color * ColorModulator.rgb, alpha);
}
