#version 150

uniform vec4 ColorModulator;
uniform float Cover;
uniform float Time;
uniform float Aspect;

in vec2 screenUv;

out vec4 fragColor;

const float TAU = 6.28318530718;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash12(i);
    float b = hash12(i + vec2(1.0, 0.0));
    float c = hash12(i + vec2(0.0, 1.0));
    float d = hash12(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * valueNoise(p);
        p = p * 2.03 + vec2(17.1, 31.7);
        amp *= 0.5;
    }
    return v;
}

vec3 starColor(float seed) {
    if (seed < 0.24) return vec3(1.00, 1.00, 1.00);
    if (seed < 0.48) return vec3(0.93, 0.96, 1.00);
    if (seed < 0.68) return vec3(0.81, 0.90, 1.00);
    if (seed < 0.82) return vec3(1.00, 0.95, 0.84);
    if (seed < 0.92) return vec3(0.87, 0.85, 1.00);
    return vec3(0.82, 0.96, 1.00);
}

// 3x3 neighborhood star sampling + smooth circular window eliminates any square cell cutoff!
vec3 dotStars(vec2 coord, float scale, float density, float radius, float seedShift) {
    vec2 g = coord * scale;
    vec2 baseCell = floor(g);
    vec2 f = fract(g);
    vec3 sum = vec3(0.0);
    for (int oy = -1; oy <= 1; oy++) {
        for (int ox = -1; ox <= 1; ox++) {
            vec2 off = vec2(float(ox), float(oy));
            vec2 cell = baseCell + off;
            float seed = hash12(cell + seedShift);
            if (seed < 1.0 - density) continue;
            vec2 center = 0.15 + 0.70 * hash22(cell + seedShift + 19.3);
            vec2 diff = f - (off + center);
            float dist = length(diff);
            float window = smoothstep(0.85, 0.12, dist);
            if (window <= 0.001) continue;
            float d = dist / radius;
            float core = exp(-4.8 * d * d);
            float halo = exp(-1.25 * d * d) * 0.24;
            float twinkle = 0.58 + 0.42 * sin(Time * (1.2 + 1.8 * fract(seed * 7.3)) + seed * TAU);
            sum += starColor(fract(seed * 13.7)) * (core + halo) * twinkle * window;
        }
    }
    return sum;
}

vec3 fourPointStars(vec2 coord, float scale, float density, float seedShift) {
    vec2 g = coord * scale;
    vec2 baseCell = floor(g);
    vec2 f = fract(g);
    vec3 sum = vec3(0.0);
    for (int oy = -1; oy <= 1; oy++) {
        for (int ox = -1; ox <= 1; ox++) {
            vec2 off = vec2(float(ox), float(oy));
            vec2 cell = baseCell + off;
            float seed = hash12(cell + seedShift);
            if (seed < 1.0 - density) continue;
            vec2 center = 0.20 + 0.60 * hash22(cell + seedShift + 41.7);
            vec2 diff = f - (off + center);
            float dist = length(diff);
            float window = smoothstep(0.95, 0.18, dist);
            if (window <= 0.001) continue;
            vec2 d = abs(diff);
            float r2 = dot(diff, diff);
            float core = exp(-190.0 * r2);
            float spikeH = exp(-15.0 * d.x) * exp(-260.0 * d.y * d.y);
            float spikeV = exp(-15.0 * d.y) * exp(-260.0 * d.x * d.x);
            float glow = exp(-34.0 * r2) * 0.26;
            float twinkle = 0.64 + 0.36 * sin(Time * (1.4 + 1.6 * fract(seed * 9.1)) + seed * TAU);
            vec3 tint = starColor(fract(seed * 23.1));
            sum += (tint * (glow + (spikeH + spikeV) * 0.72) + vec3(1.0) * core) * twinkle * window;
        }
    }
    return sum;
}

void main() {
    if (Cover <= 0.001) discard;

    // Aspect-balanced radial distance from center (corners ~ 0.99, edges ~ 0.68..0.72, center = 0.0)
    vec2 centered = (screenUv - 0.5) * 2.0;
    float dist = clamp(length(vec2(centered.x * 0.92, centered.y)) / 1.38, 0.0, 1.0);

    // Organic cosmic wisp noise (aspect-corrected so wisps are never stretched vertically/horizontally)
    vec2 aspectUv = vec2(screenUv.x * Aspect, screenUv.y);
    float wisp = (fbm(aspectUv * 3.8 + vec2(Time * 0.035, -Time * 0.02)) - 0.5) * 0.30;
    float thresh = clamp(1.0 - dist + wisp, 0.02, 0.98);

    // Smooth edge-to-center encroachment as Cover: 0->1, and center-to-edge opening as Cover: 1->0
    float edgeHalf = 0.13;
    float front = mix(-edgeHalf * 1.4, 1.0 + edgeHalf * 1.4, Cover);
    float mask = smoothstep(thresh - edgeHalf, thresh + edgeHalf, front);
    if (Cover >= 0.998) mask = 1.0;
    if (mask <= 0.002) discard;

    // Deep velvet obsidian cosmos matching the Astral Courtyard dome (#010104)
    vec3 col = vec3(0.004, 0.004, 0.016);

    // Subtle tilted Milky-Way starband mist
    float bandAxis = (centered.x * 0.55 + centered.y * 0.84);
    float milkyBand = exp(-4.5 * bandAxis * bandAxis);
    float nebula = fbm(aspectUv * 2.6 + vec2(Time * 0.012, 3.1));
    col += vec3(0.014, 0.024, 0.056) * milkyBand * smoothstep(0.32, 0.80, nebula);

    // Soft starlight frost shimmer right along the encroaching frontier
    float frontier = 4.0 * mask * (1.0 - mask);
    col += vec3(0.10, 0.17, 0.30) * frontier * 0.42;

    // Multi-layered Courtyard-style twinkling stars emerging inside the encroaching cosmos
    float starVis = smoothstep(0.22, 0.86, mask);
    if (starVis > 0.01) {
        vec2 driftUv = aspectUv + vec2(Time * 0.0032, -Time * 0.0006);
        vec3 stars = vec3(0.0);
        stars += dotStars(driftUv, 36.0, 0.26, 0.085, 3.1) * 0.72;
        stars += dotStars(driftUv, 20.0, 0.16, 0.095, 17.7) * 0.92;
        stars += dotStars(driftUv, 13.0, 0.14 * (0.45 + 0.95 * milkyBand), 0.080, 51.3) * 0.85;
        stars += fourPointStars(driftUv, 8.5, 0.11, 89.4) * 1.05;
        col += stars * starVis;
    }

    fragColor = vec4(col * ColorModulator.rgb, mask * ColorModulator.a);
}
