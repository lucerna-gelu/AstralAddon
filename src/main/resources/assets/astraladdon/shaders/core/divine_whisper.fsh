#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform int MaskMode;
uniform float Phase;
uniform float Alpha;
uniform vec3 AccentColor;
uniform vec3 CoreColor;
uniform vec2 TextSpan;
uniform float RelicBoost;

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
    float glow = exp(-10.0 * dist * dist);
    float core = exp(-40.0 * dist * dist);
    float twinkle = 0.65 + 0.35 * sin(TAU * (3.0 * Phase + seed));
    return step(1.0 - density, seed) * (0.35 * glow + 0.65 * core) * twinkle;
}

vec3 divineLight(vec2 pos) {
    float spanX = max(TextSpan.x, 12.0);
    float spanY = max(TextSpan.y, 8.0);
    float u = clamp(pos.x / spanX, 0.0, 1.0);
    float v = clamp(pos.y / spanY, 0.0, 1.0);

    // 1. High-contrast flowing silk-light ribbons inside the glyph strokes (clearly visible!)
    vec2 drift = vec2(7.5 * Phase, 0.28 * sin(TAU * Phase));
    float silk = cloudNoise(pos * vec2(0.085, 0.17) - drift, 8.0);
    float wisps = cloudNoise(pos * vec2(0.18, 0.30) - 1.7 * drift + vec2(2.7, 4.3), 8.0);
    float ribbon = 0.5 + 0.5 * sin(pos.x * 0.14 + pos.y * 0.28 - 2.0 * TAU * Phase + 2.6 * silk);

    // Deliberately deep-enough celestial valleys vs incandescent white crests so the flow reads clearly at a glance
    vec3 valley = mix(AccentColor * 0.56, vec3(0.46, 0.66, 0.96), 0.35 * (1.0 - RelicBoost));
    vec3 midTone = mix(AccentColor * 0.92, CoreColor, 0.38);
    vec3 crest = mix(CoreColor, vec3(1.0), 0.72);

    float flowField = clamp(0.55 * ribbon + 0.45 * wisps, 0.0, 1.0);
    vec3 base = mix(valley, midTone, smoothstep(0.14, 0.58, silk));
    base = mix(base, crest, smoothstep(0.32, 0.86, flowField));

    // Gentle vertical polish so upper strokes stay luminous while lower strokes carry richer flowing color
    base = mix(base, crest, (1.0 - smoothstep(0.0, 0.65, v)) * 0.22);

    // 2. Bold diagonal specular starlight wave sweeping continuously across the full inscription
    float sweepCycle = fract(Phase * (2.2 + 0.4 * RelicBoost));
    float sweepCenter = sweepCycle * 1.85 - 0.42;
    float diagDist = abs((u - v * 0.18) - sweepCenter);
    float sheen = exp(-diagDist * diagDist * (46.0 - 10.0 * RelicBoost));
    base = mix(base, vec3(1.0), clamp(sheen * (0.82 + 0.15 * RelicBoost), 0.0, 0.98));

    // 3. Crisp twinkling internal pixel starlight glints
    float glint = stars(pos / 4.2 - vec2(10.0 * Phase, 0.10 * sin(TAU * Phase)), 0.48 + 0.12 * RelicBoost, 0.54);
    return mix(base, vec3(1.0), clamp(glint * (0.85 + 0.15 * RelicBoost), 0.0, 1.0));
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

    // Crisp dark-astral drop shadow for clean contrast on white marble & night sky
    if (vertexColor.r < 0.5) {
        vec3 inkShadow = mix(vec3(0.03, 0.06, 0.14), AccentColor * 0.14, 0.22 * RelicBoost);
        fragColor = vec4(inkShadow * ColorModulator.rgb, alpha * 0.86);
        return;
    }

    vec3 color = divineLight(titlePos);
    fragColor = vec4(color * ColorModulator.rgb, alpha);
}
