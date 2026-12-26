package com.fly.astraladdon.client.gui;

import com.fly.astraladdon.client.render.StellarManaSky;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect.Style;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class StellarManaHudEffects {
    private static final int MAX_GLIMMER_EFFECTS = 14;
    private static final int COLLAPSE_TICKS = 5;
    private static final int COLLAPSE_TOTAL_TICKS = 18;
    private static final int SHATTER_TOTAL_TICKS = 14;
    private static final int RIPPLE_TOTAL_TICKS = 20;
    private static final int SPARK_TOTAL_TICKS = 12;
    private static final int SIPHON_TOTAL_TICKS = 12;
    private static final int DRIZZLE_TOTAL_TICKS = 14;
    private static final int SHIELD_TOTAL_TICKS = 11;
    private static final int PURIFY_TOTAL_TICKS = 13;
    private static final int SCALE_EQUINOX_TOTAL_TICKS = 13;
    private static final int STAR_EQUINOX_TOTAL_TICKS = 18;
    private static final int QUIET_TOTAL_TICKS = 8;
    private static final int RETURN_TOTAL_TICKS = 13;
    private static final int REKINDLE_TOTAL_TICKS = 18;

    private static final StarBurst[] STAR_BURSTS = new StarBurst[StellarMana.MAX_DISPLAY_STARS];
    private static final List<GlimmerEffect> GLIMMER_EFFECTS = new ArrayList<>();

    private StellarManaHudEffects() {}

    static void clear() {
        Arrays.fill(STAR_BURSTS, null);
        GLIMMER_EFFECTS.clear();
    }

    static void triggerStar(int site, Style style, int tick, int capacity, float strength, RandomSource random) {
        var previous = STAR_BURSTS[site];
        if (previous == null || previous.capacity() != capacity || previous.style() != style
                || previous.age(tick, 0) >= previous.duration() / 2F || strength >= previous.strength()) {
            STAR_BURSTS[site] = new StarBurst(style, tick, capacity, strength, random.nextFloat() * Mth.TWO_PI);
        }
    }

    static void triggerGlimmer(Style style, int tick, float strength, int seed, List<StellarManaHud.GlimmerDot> anchors) {
        if (GLIMMER_EFFECTS.size() >= MAX_GLIMMER_EFFECTS) {
            GLIMMER_EFFECTS.removeFirst();
        }
        GLIMMER_EFFECTS.add(new GlimmerEffect(style, tick, strength, seed, List.copyOf(anchors)));
    }

    static ShieldPulse pruneAndSampleShieldPulse(int now, float partial) {
        GLIMMER_EFFECTS.removeIf(effect -> effect.age(now, partial) >= effect.duration());
        float shieldFlash = 0F;
        int shakeX = 0;
        int shakeY = 0;
        for (var effect : GLIMMER_EFFECTS) {
            if (effect.style() != Style.SHIELD_WEAVE) continue;
            float age = effect.age(now, partial);
            float p = Mth.clamp(age / SHIELD_TOTAL_TICKS, 0F, 1F);
            float fade = 1F - p;
            float intensity = Math.min(1F, (age + 0.6F) / 1.4F) * fade * fade * effect.strength();
            if (intensity > shieldFlash) {
                shieldFlash = intensity;
                float tp = Mth.clamp(age / 7.5F, 0F, 1F);
                float amp = 2.0F * (1F - tp) * (1F - tp) * effect.strength();
                float phase = (effect.seed() & 255) * 0.05F;
                shakeX = Math.round(Mth.sin(age * 3.0F + phase) * amp);
                shakeY = Math.round(Mth.cos(age * 3.5F + phase * 1.7F) * amp * 0.75F);
            }
        }
        return new ShieldPulse(shieldFlash, shakeX, shakeY);
    }

    static void renderGlimmerEffects(GuiGraphics gui, int originX, int originY, int now, float partial) {
        for (var effect : GLIMMER_EFFECTS) {
            float age = effect.age(now, partial);
            switch (effect.style()) {
                case SPARK_SCATTER -> drawSparkScatter(gui, originX, originY, effect, age);
                case STREAM_SIPHON -> drawStreamSiphon(gui, originX, originY, effect, age);
                case STAR_DRIZZLE -> drawStarDrizzle(gui, originX, originY, effect, age);
                case GLIMMER_RETURN -> drawGlimmerReturn(gui, originX, originY, effect, age);
                case PURIFY_BLOOM -> drawPurifyBloom(gui, originX, originY, effect, age);
                case SCALE_EQUINOX -> drawScaleEquinox(gui, originX, originY, effect, age);
                case QUIET_FADE -> drawQuietFade(gui, originX, originY, effect, age);
                default -> {}
            }
        }
    }

    static void renderStarBurstPixels(GuiGraphics gui, int site, int x, int y, int starCapacity, int now, float partial) {
        StarBurst burst = STAR_BURSTS[site];
        if (burst == null) return;
        float age = burst.age(now, partial);
        if (age >= burst.duration() || burst.capacity() != starCapacity) {
            STAR_BURSTS[site] = null;
            return;
        }
        switch (burst.style()) {
            case STAR_COLLAPSE -> drawCollapseDust(gui, x, y, burst, age);
            case STAR_SHATTER -> drawShatterRays(gui, x, y, burst, age);
            case STAR_RIPPLE -> drawRippleRing(gui, x, y, burst, age);
            case STAR_EQUINOX -> drawStarEquinox(gui, x, y, burst, age);
            case STAR_REKINDLE -> drawStarRekindle(gui, x, y, burst, age);
            default -> {}
        }
    }

    static void renderStarBurstFlare(GuiGraphics gui, int site, int x, int y, int now, float partial) {
        StarBurst burst = STAR_BURSTS[site];
        if (burst == null) return;
        float age = burst.age(now, partial);
        switch (burst.style()) {
            case STAR_COLLAPSE -> {
                float pulse = age / (COLLAPSE_TICKS + 4F);
                if (pulse >= 1F) return;
                float fade = 1F - pulse;
                float flare = Math.min(1F, age / 1.5F) * fade;
                int size = 5 + Math.round(18 * fade * burst.strength());
                drawFourPointStar(gui, x, y, size, 0.90F, 0.96F, 1F, flare * burst.strength());
            }
            case STAR_SHATTER -> {
                float pulse = age / 7F;
                if (pulse >= 1F) return;
                float fade = 1F - pulse;
                int size = 7 + Math.round(16 * fade * fade * burst.strength());
                drawFourPointStar(gui, x, y, size, 0.95F, 0.98F, 1F, fade * burst.strength());
            }
            case STAR_RIPPLE -> {
                float pulse = age / 11F;
                if (pulse >= 1F) return;
                float fade = 1F - pulse;
                int size = 6 + Math.round(11 * fade * burst.strength());
                drawFourPointStar(gui, x, y, size, 0.84F, 0.92F, 1F, fade * fade * 0.85F * burst.strength());
            }
            case STAR_EQUINOX -> {
                float pulse = age / 10F;
                if (pulse >= 1F) return;
                float fade = 1F - pulse;
                int size = 7 + Math.round(13 * fade * burst.strength());
                drawFourPointStar(gui, x, y, size, 0.97F, 0.90F, 0.68F, fade * burst.strength());
            }
            case STAR_REKINDLE -> {
                float p = (age - 3F) / 10F;
                if (p <= 0F || p >= 1F) return;
                float env = Mth.sin(p * Mth.PI);
                int size = 6 + Math.round(13 * env * burst.strength());
                drawFourPointStar(gui, x, y, size, 0.94F, 0.97F, 1F, env * 0.92F * burst.strength());
            }
            default -> {}
        }
    }

    private static void drawSparkScatter(GuiGraphics gui, int originX, int originY, GlimmerEffect effect, float age) {
        float p = age / SPARK_TOTAL_TICKS;
        float fade = 1F - p;
        float ease = 1F - fade * fade;
        int flashAlpha = age < 4.5F ? (int) (220 * effect.strength() * (1F - age / 4.5F)) : 0;
        int dustAlpha = (int) (200 * effect.strength() * fade * fade);
        for (int a = 0; a < effect.anchors().size(); a++) {
            var anchor = effect.anchors().get(a);
            int cx = originX + anchor.x();
            int cy = originY + anchor.y();
            if (flashAlpha > 8) {
                int core = flashAlpha << 24 | 0xF5FAFF;
                int wing = (flashAlpha / 2) << 24 | 0xB8D8FF;
                pixel(gui, cx, cy, core);
                pixel(gui, cx - 1, cy, wing);
                pixel(gui, cx + 1, cy, wing);
                pixel(gui, cx, cy - 1, wing);
                pixel(gui, cx, cy + 1, wing);
            }
            if (dustAlpha > 4) {
                for (int i = 0; i < 3; i++) {
                    int hash = effect.seed() ^ (a * 131 + i * 257);
                    float angle = (hash & 255) / 255F * Mth.TWO_PI;
                    float dist = 1.2F + ease * (3.5F + ((hash >> 8) & 3));
                    int dx = Math.round(Mth.cos(angle) * dist);
                    int dy = Math.round(Mth.sin(angle) * dist);
                    int color = i == 0 ? 0xF0F7FF : (i == 1 ? 0xABCFFF : 0xCCBAF2);
                    pixel(gui, cx + dx, cy + dy, dustAlpha << 24 | color);
                }
            }
        }
    }

    private static void drawStreamSiphon(GuiGraphics gui, int originX, int originY, GlimmerEffect effect, float age) {
        float p = age / SIPHON_TOTAL_TICKS;
        float fade = 1F - p;
        float rise = 1F - fade * fade;
        int alpha = (int) (190 * effect.strength() * Math.min(1F, age / 2F) * fade);
        if (alpha <= 4) return;
        for (int a = 0; a < effect.anchors().size(); a++) {
            var anchor = effect.anchors().get(a);
            int hash = effect.seed() ^ (a * 173);
            float driftX = 3.2F + ((hash & 7) * 0.45F);
            float driftY = -(5.5F + (((hash >> 3) & 7) * 0.55F));
            for (int seg = 0; seg < 4; seg++) {
                float t = Mth.clamp(rise - seg * 0.14F, 0F, 1F);
                int segAlpha = (int) (alpha * (1F - seg * 0.22F));
                if (segAlpha <= 4) continue;
                int px = originX + anchor.x() + Math.round(driftX * t);
                int py = originY + anchor.y() + Math.round(driftY * t);
                int color = seg == 0 ? 0xF5FAFF : (seg < 3 ? 0xB8DCFF : 0xCCBAF2);
                pixel(gui, px, py, segAlpha << 24 | color);
            }
        }
    }

    private static void drawStarDrizzle(GuiGraphics gui, int originX, int originY, GlimmerEffect effect, float age) {
        float p = age / DRIZZLE_TOTAL_TICKS;
        float fade = 1F - p;
        float fall = p * p;
        int alpha = (int) (210 * effect.strength() * Math.min(1F, age / 1.5F) * fade);
        if (alpha <= 4) return;
        for (int a = 0; a < effect.anchors().size(); a++) {
            var anchor = effect.anchors().get(a);
            int hash = effect.seed() ^ (a * 197);
            float driftX = -0.8F - ((hash & 3) * 0.35F);
            float dropY = 6.5F + (((hash >> 2) & 7) * 0.55F);
            for (int seg = 0; seg < 3; seg++) {
                float t = Mth.clamp(fall - seg * 0.12F, 0F, 1F);
                int segAlpha = (int) (alpha * (1F - seg * 0.28F));
                if (segAlpha <= 4) continue;
                int px = originX + anchor.x() + Math.round(driftX * t);
                int py = originY + anchor.y() + Math.round(dropY * t);
                int color = seg == 0 ? 0xF4FAFF : (seg == 1 ? 0x8BE8FF : 0x9B8BFF);
                pixel(gui, px, py, segAlpha << 24 | color);
            }
        }
    }

    private static void drawGlimmerReturn(GuiGraphics gui, int originX, int originY, GlimmerEffect effect, float age) {
        float p = Mth.clamp(age / RETURN_TOTAL_TICKS, 0F, 1F);
        float glide = Mth.clamp(age / 7.5F, 0F, 1F);
        float remain = 1F - glide;
        float ease = remain * remain;
        int trailAlpha = (int) (215 * effect.strength() * Math.min(1F, age / 2F) * (1F - p * 0.65F));
        int glintAlpha = age > 5.5F ? (int) (235 * effect.strength() * (1F - Mth.clamp((age - 5.5F) / (RETURN_TOTAL_TICKS - 5.5F), 0F, 1F))) : 0;
        for (int a = 0; a < effect.anchors().size(); a++) {
            var anchor = effect.anchors().get(a);
            int cx = originX + anchor.x();
            int cy = originY + anchor.y();
            if (glide < 1F && trailAlpha > 4) {
                int hash = effect.seed() ^ (a * 167);
                float angle = (hash & 255) / 255F * Mth.TWO_PI;
                float startDist = 5.0F + ((hash >> 8) & 3);
                float dx = Mth.cos(angle) * startDist * ease;
                float dy = Mth.sin(angle) * startDist * ease - 2.0F * ease;
                int px = cx + Math.round(dx);
                int py = cy + Math.round(dy);
                int color = (a & 1) == 0 ? 0xA8ECFF : 0xF4E2A0;
                pixel(gui, px, py, trailAlpha << 24 | color);
                int tailAlpha = trailAlpha / 2;
                if (tailAlpha > 4) {
                    pixel(gui, cx + Math.round(dx * 1.28F), cy + Math.round(dy * 1.28F), tailAlpha << 24 | 0xC8B8FF);
                }
            }
            if (glintAlpha > 8) {
                int core = glintAlpha << 24 | 0xF7FBFF;
                int wing = (glintAlpha / 2) << 24 | 0x9EE8FF;
                pixel(gui, cx, cy, core);
                pixel(gui, cx - 1, cy, wing);
                pixel(gui, cx + 1, cy, wing);
                pixel(gui, cx, cy - 1, wing);
                pixel(gui, cx, cy + 1, wing);
            }
        }
    }

    private static void drawStarRekindle(GuiGraphics gui, int x, int y, StarBurst burst, float age) {
        float gather = Mth.clamp(age / 7.5F, 0F, 1F);
        float gatherAlpha = (1F - gather * 0.45F) * Math.min(1F, age / 2F);
        int dustAlpha = (int) (220 * burst.strength() * gatherAlpha);
        if (gather < 1F && dustAlpha > 4) {
            float inv = 1F - gather;
            float distScale = inv * inv;
            for (int i = 0; i < 8; i++) {
                float angle = burst.phase() + i * (Mth.TWO_PI / 8F) + gather * 1.35F;
                float dist = 1.0F + distScale * (8.5F + (i % 3) * 2.5F);
                int dx = Math.round(Mth.cos(angle) * dist);
                int dy = Math.round(Mth.sin(angle) * dist * 0.85F);
                int color = i % 3 == 0 ? 0xFFF4CE : (i % 3 == 1 ? 0x9CE8FF : 0xCCB8FF);
                pixel(gui, x + dx, y + dy, dustAlpha << 24 | color);
            }
        }
        if (age > 5.5F) {
            float p = Mth.clamp((age - 5.5F) / (REKINDLE_TOTAL_TICKS - 5.5F), 0F, 1F);
            float fade = 1F - p;
            int ringAlpha = (int) (185 * burst.strength() * fade * fade);
            if (ringAlpha > 4) {
                float radius = 2.0F + (1F - fade * fade) * 11.5F * burst.strength();
                int segments = 18;
                for (int i = 0; i < segments; i++) {
                    float angle = burst.phase() + i * (Mth.TWO_PI / segments);
                    int dx = Math.round(Mth.cos(angle) * radius);
                    int dy = Math.round(Mth.sin(angle) * radius * 0.85F);
                    pixel(gui, x + dx, y + dy, ringAlpha << 24 | (i % 2 == 0 ? 0xF2F9FF : 0x9AE4FF));
                }
            }
        }
    }

    private static void drawPurifyBloom(GuiGraphics gui, int originX, int originY, GlimmerEffect effect, float age) {
        float p = Mth.clamp(age / PURIFY_TOTAL_TICKS, 0F, 1F);
        float fade = 1F - p;
        float bloom = 1F - fade * fade;
        int crossAlpha = age < 6.5F
                ? (int) (235 * effect.strength() * Math.min(1F, age / 1.5F) * (1F - age / 6.5F))
                : 0;
        int moteAlpha = (int) (205 * effect.strength() * Math.min(1F, age / 2F) * fade * fade);
        for (int a = 0; a < effect.anchors().size(); a++) {
            var anchor = effect.anchors().get(a);
            int cx = originX + anchor.x();
            int cy = originY + anchor.y();
            if (crossAlpha > 6) {
                int reach = age > 2.2F ? 2 : 1;
                int core = crossAlpha << 24 | 0xEEFFF8;
                int emerald = (int) (crossAlpha * 0.85F) << 24 | 0x6BF2BE;
                int cyan = (int) (crossAlpha * 0.55F) << 24 | 0x7CE6FF;
                pixel(gui, cx, cy, core);
                pixel(gui, cx - 1, cy, emerald);
                pixel(gui, cx + 1, cy, emerald);
                pixel(gui, cx, cy - 1, emerald);
                pixel(gui, cx, cy + 1, emerald);
                if (reach == 2 && cyan >>> 24 > 6) {
                    pixel(gui, cx - 2, cy, cyan);
                    pixel(gui, cx + 2, cy, cyan);
                    pixel(gui, cx, cy - 2, cyan);
                    pixel(gui, cx, cy + 2, cyan);
                }
            }
            if (moteAlpha > 4) {
                for (int i = 0; i < 2; i++) {
                    int hash = effect.seed() ^ (a * 149 + i * 263);
                    float swirl = ((hash & 255) / 255F) * Mth.TWO_PI + bloom * 2.2F;
                    float radius = 1.2F + bloom * (2.6F + ((hash >> 8) & 1) * 1.1F);
                    int dx = Math.round(Mth.cos(swirl) * radius);
                    int dy = Math.round(-bloom * (4.2F + i * 1.8F) + Mth.sin(swirl) * 0.8F);
                    int color = i == 0 ? 0x6BF2BE : 0x7CE6FF;
                    pixel(gui, cx + dx, cy + dy, moteAlpha << 24 | color);
                }
            }
        }
    }

    private static void drawQuietFade(GuiGraphics gui, int originX, int originY, GlimmerEffect effect, float age) {
        float fade = 1F - age / QUIET_TOTAL_TICKS;
        int alpha = (int) (130 * effect.strength() * fade * fade);
        if (alpha <= 4) return;
        for (var anchor : effect.anchors()) {
            pixel(gui, originX + anchor.x(), originY + anchor.y(), alpha << 24 | 0xDCEBFF);
        }
    }

    private static void drawScaleEquinox(GuiGraphics gui, int originX, int originY, GlimmerEffect effect, float age) {
        float p = Mth.clamp(age / SCALE_EQUINOX_TOTAL_TICKS, 0F, 1F);
        float fade = 1F - p;
        float split = 1F - fade * fade;
        int lineAlpha = age < 5.5F ? (int) (220 * effect.strength() * (1F - age / 5.5F)) : 0;
        int twinAlpha = (int) (215 * effect.strength() * Math.min(1F, age / 1.5F) * fade * fade);
        for (int a = 0; a < effect.anchors().size(); a++) {
            var anchor = effect.anchors().get(a);
            int cx = originX + anchor.x();
            int cy = originY + anchor.y();
            if (lineAlpha > 6) {
                pixel(gui, cx, cy, lineAlpha << 24 | 0xF7FBFF);
                pixel(gui, cx - 1, cy, (lineAlpha * 3 / 4) << 24 | 0xF2D27A);
                pixel(gui, cx + 1, cy, (lineAlpha * 3 / 4) << 24 | 0xD2E8FF);
            }
            if (twinAlpha > 4) {
                int span = Math.round(1.0F + split * 4.5F);
                pixel(gui, cx - span, cy, twinAlpha << 24 | 0xF2D27A);
                pixel(gui, cx + span, cy, twinAlpha << 24 | 0xD2E8FF);
                if (span >= 2) {
                    int tail = twinAlpha / 2;
                    pixel(gui, cx - span + 1, cy, tail << 24 | 0xFFE9A8);
                    pixel(gui, cx + span - 1, cy, tail << 24 | 0xF5FAFF);
                }
            }
        }
    }

    private static void drawStarEquinox(GuiGraphics gui, int x, int y, StarBurst burst, float age) {
        float p = Mth.clamp(age / STAR_EQUINOX_TOTAL_TICKS, 0F, 1F);
        float fade = 1F - p;
        float ease = 1F - fade * fade;

        // Horizontal moon-white & gold equinox hairline across the extinguished Bright Star
        int slashAlpha = (int) (240 * burst.strength() * fade);
        if (slashAlpha > 4) {
            int half = Math.round((4.0F + ease * 13.5F) * burst.strength());
            for (int dx = -half; dx <= half; dx++) {
                float edge = 1F - Math.abs(dx) / (float) Math.max(1, half + 1);
                int a = (int) (slashAlpha * edge);
                if (a <= 4) continue;
                int rgb = Math.abs(dx) <= 2 ? 0xF7FBFF : (dx < 0 ? 0xF2D27A : 0xD2E8FF);
                pixel(gui, x + dx, y, a << 24 | rgb);
            }
        }

        // Twin gold & silver stars sweeping from tilted angle into exact horizontal balance
        int twinAlpha = (int) (220 * burst.strength() * fade * fade);
        if (twinAlpha > 4) {
            float angle = 0.78F * (1F - ease);
            float radius = (4.5F + ease * 8.5F) * burst.strength();
            int gx = Math.round(-Mth.cos(angle) * radius);
            int gy = Math.round(Mth.sin(angle) * radius);
            int sx = -gx;
            int sy = -gy;
            pixel(gui, x + gx, y + gy, twinAlpha << 24 | 0xFFE69A);
            pixel(gui, x + sx, y + sy, twinAlpha << 24 | 0xDCEEFF);
            int halo = twinAlpha / 2;
            if (halo > 4) {
                pixel(gui, x + gx - 1, y + gy, halo << 24 | 0xF2D27A);
                pixel(gui, x + sx + 1, y + sy, halo << 24 | 0xB8DCFF);
            }
        }
    }

    private static void drawCollapseDust(GuiGraphics gui, int x, int y, StarBurst burst, float age) {
        boolean gathering = age < COLLAPSE_TICKS;
        float progress = gathering ? age / COLLAPSE_TICKS : (age - COLLAPSE_TICKS) / (COLLAPSE_TOTAL_TICKS - COLLAPSE_TICKS);
        float fade = 1F - progress;
        float reach = gathering ? fade * fade : 1F - fade * fade;
        float opacity = gathering ? Math.min(1F, age / 2F) : fade * fade;
        int alpha = (int) (225 * burst.strength() * opacity);
        if (alpha <= 4) return;
        for (int i = 0; i < 8; i++) {
            float angle = burst.phase() + i * (Mth.TWO_PI / 8F);
            float distance = 1F + reach * (6.5F + (i % 3) * 3F);
            int dx = Math.round(Mth.cos(angle) * distance);
            int dy = Math.round(Mth.sin(angle) * distance * 0.78F - (gathering ? 0 : progress * 4.5F));
            int color = i % 3 == 0 ? 0xF5FAFF : (i % 3 == 1 ? 0xABCFFF : 0xCCBAF2);
            pixel(gui, x + dx, y + dy, alpha << 24 | color);
        }
    }

    private static void drawShatterRays(GuiGraphics gui, int x, int y, StarBurst burst, float age) {
        float p = age / SHATTER_TOTAL_TICKS;
        float fade = 1F - p;
        float ease = 1F - fade * fade;

        int rayAlpha = (int) (235 * burst.strength() * fade);
        if (rayAlpha > 4) {
            for (int i = 0; i < 8; i++) {
                float angle = burst.phase() + i * (Mth.TWO_PI / 8F);
                float cos = Mth.cos(angle);
                float sin = Mth.sin(angle);
                float maxDist = (i % 2 == 0 ? 13.5F : 9.5F) * burst.strength();
                float tip = 2.0F + ease * maxDist;
                float tail = Math.max(1.0F, tip - (4.5F * fade));
                int steps = 4;
                for (int s = 0; s < steps; s++) {
                    float d = Mth.lerp(s / (float) (steps - 1), tail, tip);
                    int a = (int) (rayAlpha * (0.4F + 0.6F * (s / (float) (steps - 1))));
                    int color = s == steps - 1 ? 0xF7FBFF : (i % 2 == 0 ? 0xB8DCFF : 0xD2BEFA);
                    pixel(gui, x + Math.round(cos * d), y + Math.round(sin * d), a << 24 | color);
                }
            }
        }

        int shardAlpha = (int) (200 * burst.strength() * fade * fade);
        if (shardAlpha > 4) {
            for (int i = 0; i < 6; i++) {
                float angle = burst.phase() + 0.39F + i * (Mth.TWO_PI / 6F);
                float dist = 3F + ease * (10F + (i % 3) * 3.5F);
                int dx = Math.round(Mth.cos(angle) * dist);
                int dy = Math.round(Mth.sin(angle) * dist);
                int color = i % 2 == 0 ? 0xE6F4FF : 0xCCBAF2;
                pixel(gui, x + dx, y + dy, shardAlpha << 24 | color);
            }
        }
    }

    private static void drawRippleRing(GuiGraphics gui, int x, int y, StarBurst burst, float age) {
        float p = age / RIPPLE_TOTAL_TICKS;
        float fade = 1F - p;
        float ease = 1F - fade * fade;

        int outerAlpha = (int) (210 * burst.strength() * fade * fade);
        if (outerAlpha > 4) {
            float radius = 2.5F + ease * 15.5F * burst.strength();
            int segments = 24;
            for (int i = 0; i < segments; i++) {
                float angle = burst.phase() + i * (Mth.TWO_PI / segments);
                int dx = Math.round(Mth.cos(angle) * radius);
                int dy = Math.round(Mth.sin(angle) * radius * 0.85F);
                int color = i % 3 == 0 ? 0xF0F8FF : 0xA8D2FF;
                pixel(gui, x + dx, y + dy, outerAlpha << 24 | color);
            }
        }

        if (age > 2.5F) {
            float p2 = (age - 2.5F) / (RIPPLE_TOTAL_TICKS - 2.5F);
            float f2 = 1F - p2;
            int innerAlpha = (int) (165 * burst.strength() * f2 * f2);
            if (innerAlpha > 4) {
                float radius = 1.5F + (1F - f2 * f2) * 10.5F * burst.strength();
                int segments = 16;
                for (int i = 0; i < segments; i++) {
                    float angle = -burst.phase() + i * (Mth.TWO_PI / segments);
                    int dx = Math.round(Mth.cos(angle) * radius);
                    int dy = Math.round(Mth.sin(angle) * radius * 0.85F);
                    pixel(gui, x + dx, y + dy, innerAlpha << 24 | 0xCCBAF2);
                }
            }
        }

        int emberAlpha = (int) (185 * burst.strength() * fade * fade);
        if (emberAlpha > 4) {
            for (int i = 0; i < 6; i++) {
                float angle = burst.phase() + i * (Mth.TWO_PI / 6F);
                float dist = 2.5F + ease * (7.5F + (i % 2) * 3F);
                int dx = Math.round(Mth.cos(angle) * dist);
                int dy = Math.round(Mth.sin(angle) * dist * 0.65F - p * 5.5F);
                pixel(gui, x + dx, y + dy, emberAlpha << 24 | (i % 2 == 0 ? 0xE6F4FF : 0xCCBAF2));
            }
        }
    }

    private static void drawFourPointStar(GuiGraphics gui, int x, int y, int size, float red, float green, float blue, float alpha) {
        float offset = 0.5F - size * StellarManaSky.FOUR_POINT_STAR_ANCHOR;
        var pose = gui.pose();
        pose.pushPose();
        pose.translate(x + offset, y + offset, 0);
        gui.setColor(red, green, blue, alpha);
        gui.blit(StellarManaSky.FOUR_POINT_STAR, 0, 0, size, size, 0, 0, 32, 32, 32, 32);
        gui.setColor(1, 1, 1, 1);
        pose.popPose();
    }

    private static void pixel(GuiGraphics gui, int x, int y, int color) {
        gui.fill(x, y, x + 1, y + 1, color);
    }

    record ShieldPulse(float flash, int shakeX, int shakeY) {}

    private record GlimmerEffect(Style style, int tick, float strength, int seed, List<StellarManaHud.GlimmerDot> anchors) {
        private float age(int now, float partial) {
            return now - tick + partial;
        }

        private int duration() {
            return switch (style) {
                case STREAM_SIPHON -> SIPHON_TOTAL_TICKS;
                case STAR_DRIZZLE -> DRIZZLE_TOTAL_TICKS;
                case SHIELD_WEAVE -> SHIELD_TOTAL_TICKS;
                case PURIFY_BLOOM -> PURIFY_TOTAL_TICKS;
                case SCALE_EQUINOX -> SCALE_EQUINOX_TOTAL_TICKS;
                case GLIMMER_RETURN -> RETURN_TOTAL_TICKS;
                case QUIET_FADE -> QUIET_TOTAL_TICKS;
                default -> SPARK_TOTAL_TICKS;
            };
        }
    }

    private record StarBurst(Style style, int tick, int capacity, float strength, float phase) {
        private float age(int now, float partial) {
            return now - tick + partial;
        }

        private int duration() {
            return switch (style) {
                case STAR_SHATTER -> SHATTER_TOTAL_TICKS;
                case STAR_RIPPLE -> RIPPLE_TOTAL_TICKS;
                case STAR_EQUINOX -> STAR_EQUINOX_TOTAL_TICKS;
                case STAR_REKINDLE -> REKINDLE_TOTAL_TICKS;
                default -> COLLAPSE_TOTAL_TICKS;
            };
        }
    }
}
