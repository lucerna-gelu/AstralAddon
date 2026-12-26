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

vec3 divineRadiance(vec2 position) {
    // Vivid sacred contrast for 8px tooltip strokes:
    // luminous silver-white <-> warm radiant gold-ivory <-> incandescent sweeping white light beam!
    vec2 drift = vec2(6.0 * Phase, 0.25 * sin(TAU * Phase));
    float silk = cloudNoise(position * vec2(0.095, 0.20) - drift, 8.0);
    float ribbon = 0.5 + 0.5 * sin(position.x * 0.13 + position.y * 0.24 - 2.0 * TAU * Phase + 1.8 * silk);

    vec3 paleSilver = vec3(0.76, 0.87, 1.00);
    vec3 sacredGold = vec3(1.00, 0.90, 0.64);
    vec3 pureWhite = vec3(1.00, 1.00, 1.00);

    vec3 base = mix(paleSilver, sacredGold, smoothstep(0.18, 0.86, 0.55 * ribbon + 0.45 * silk));
    // Clean vertical crown brightness (top of glyphs burns incandescent white like backlit divine script)
    float topGlow = 1.0 - smoothstep(0.0, 7.5, position.y);
    base = mix(base, pureWhite, 0.42 * topGlow);

    // Crisp diagonal sweeping radiance crest gliding across the title
    float sweep = 0.5 + 0.5 * sin(position.x * 0.095 - position.y * 0.16 - 2.0 * TAU * Phase);
    base = mix(base, pureWhite, 0.58 * pow(sweep, 5.0));
    return base;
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

    // Warm gilded shadow gives clear depth under the luminous white-gold strokes
    vec3 color = vertexColor.r < 0.5 ? vec3(0.42, 0.35, 0.22) : divineRadiance(titlePos);
    fragColor = vec4(color * ColorModulator.rgb, alpha);
}
