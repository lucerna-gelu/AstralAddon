package com.fly.astraladdon.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.lib.ShadersAS;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

class StellarSkyEffects {

    private static final int MAX_GLIMMER_BURSTS = 160;
    private static final int MAX_PRIMARY_BURSTS = 12;
    private static final int GLIMMER_DURATION = 11;
    private static final float GLIMMER_FLASH_TICKS = 5F;
    private static final int PRIMARY_COLLAPSE_TICKS = 5;
    private static final int PRIMARY_RING_TICKS = 11;
    private static final int PRIMARY_DURATION = 22;
    private static final int RING_SEGMENTS = 28;
    private static final float[] RING_COS = new float[RING_SEGMENTS + 1];
    private static final float[] RING_SIN = new float[RING_SEGMENTS + 1];

    private static final List<GlimmerBurst> GLIMMERS = new ArrayList<>();
    private static final List<PrimaryBurst> PRIMARIES = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    static {
        for (int i = 0; i <= RING_SEGMENTS; i++) {
            double angle = i * Math.TAU / RING_SEGMENTS;
            RING_COS[i] = (float) Math.cos(angle);
            RING_SIN[i] = (float) Math.sin(angle);
        }
    }

    static void clear() {
        GLIMMERS.clear();
        PRIMARIES.clear();
    }

    static boolean hasActive() {
        return !GLIMMERS.isEmpty() || !PRIMARIES.isEmpty();
    }

    static void tick() {
        GLIMMERS.removeIf(burst -> ++burst.age >= GLIMMER_DURATION);
        PRIMARIES.removeIf(burst -> ++burst.age >= PRIMARY_DURATION);
    }

    static void spawnGlimmer(StellarSkyField.Star star, boolean crowded) {
        if (GLIMMERS.size() >= MAX_GLIMMER_BURSTS) {
            if (crowded) return;
            GLIMMERS.removeFirst();
        }
        Vec3 direction = star.direction();
        Vec3 center = direction.scale(StellarSkyField.SKY_DISTANCE - 0.12);
        Vec3 right = StellarSkyField.tangentRight(direction);
        Vec3 up = StellarSkyField.tangentUp(direction, right);
        int moteCount = crowded ? 2 : (GLIMMERS.size() > 70 ? 2 : 3);
        Mote[] motes = new Mote[moteCount];
        float baseAngle = RANDOM.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < moteCount; i++) {
            float angle = baseAngle + i * (Mth.TWO_PI / moteCount) + (RANDOM.nextFloat() - 0.5F) * 0.75F;
            float reach = 0.55F + RANDOM.nextFloat() * 0.62F;
            float size = 0.06F + RANDOM.nextFloat() * 0.055F;
            int color = i == 0 ? 0xF2F8FF : (i % 2 == 1 ? 0xABCFFF : 0xCCBAF2);
            motes[i] = new Mote(Mth.cos(angle), Mth.sin(angle), reach, size, color, RANDOM.nextFloat() * Mth.TWO_PI);
        }
        GLIMMERS.add(new GlimmerBurst(center, right, up, star.size(), star.color(), motes));
    }

    static void spawnPrimary(StellarSkyField.Primary primary) {
        if (PRIMARIES.size() >= MAX_PRIMARY_BURSTS) {
            PRIMARIES.removeFirst();
        }
        Vec3 direction = primary.direction();
        Vec3 center = direction.scale(StellarSkyField.SKY_DISTANCE - 0.25);
        Vec3 right = StellarSkyField.tangentRight(direction);
        Vec3 up = StellarSkyField.tangentUp(direction, right);
        float baseAngle = RANDOM.nextFloat() * Mth.TWO_PI;

        Mote[] gatherMotes = new Mote[8];
        for (int i = 0; i < gatherMotes.length; i++) {
            float angle = baseAngle + i * (Mth.TWO_PI / gatherMotes.length) + (RANDOM.nextFloat() - 0.5F) * 0.35F;
            float reach = (float) (primary.size() * (2.5 + RANDOM.nextDouble() * 1.4));
            float size = 0.10F + RANDOM.nextFloat() * 0.06F;
            int color = i % 3 == 0 ? 0xF5FAFF : (i % 3 == 1 ? 0xABCFFF : 0xCCBAF2);
            gatherMotes[i] = new Mote(Mth.cos(angle), Mth.sin(angle), reach, size, color, RANDOM.nextFloat() * Mth.TWO_PI);
        }

        Mote[] scatterMotes = new Mote[14];
        for (int i = 0; i < scatterMotes.length; i++) {
            float angle = baseAngle + 0.21F + i * (Mth.TWO_PI / scatterMotes.length) + (RANDOM.nextFloat() - 0.5F) * 0.32F;
            float reach = (float) (primary.size() * (2.6 + RANDOM.nextDouble() * 3.3));
            float size = 0.11F + RANDOM.nextFloat() * 0.11F;
            int color = i % 3 == 0 ? 0xF5FAFF : (i % 3 == 1 ? 0xABCFFF : 0xCCBAF2);
            scatterMotes[i] = new Mote(Mth.cos(angle), Mth.sin(angle), reach, size, color, RANDOM.nextFloat() * Mth.TWO_PI);
        }

        PRIMARIES.add(new PrimaryBurst(center, right, up, primary.size(), gatherMotes, scatterMotes));
    }

    static void render(float night, float partial) {
        if (!hasActive() || night <= 0F) return;

        Blending.ADDITIVE_ALPHA.apply();
        drawUntextured(night, partial);
        drawFlares(night, partial);
        RenderSystem.defaultBlendFunc();
    }

    private static void drawUntextured(float night, float partial) {
        BufferBuilder buffer = null;

        for (GlimmerBurst burst : GLIMMERS) {
            float age = burst.age + partial;
            if (age >= GLIMMER_DURATION) continue;
            float progress = age / GLIMMER_DURATION;
            float fade = 1F - progress;
            float easeOut = 1F - fade * fade;
            float alpha = night * fade * fade * 0.85F;
            if (alpha <= 0.01F) continue;
            if (buffer == null) {
                buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            }
            int alphaByte = (int) (alpha * 255);
            for (Mote mote : burst.motes) {
                float dist = mote.reach * easeOut;
                Vec3 pos = burst.center
                        .add(burst.right.scale(mote.cos * dist))
                        .add(burst.up.scale(mote.sin * dist));
                float size = mote.size * (0.45F + 0.55F * fade);
                addDiamond(buffer, pos, burst.right, burst.up, size, alphaByte << 24 | mote.color);
            }
        }

        for (PrimaryBurst burst : PRIMARIES) {
            float age = burst.age + partial;
            if (age >= PRIMARY_DURATION) continue;

            if (age < PRIMARY_COLLAPSE_TICKS) {
                float progress = age / PRIMARY_COLLAPSE_TICKS;
                float inward = (1F - progress) * (1F - progress);
                float alpha = night * Math.min(1F, age / 1.8F) * (0.55F + 0.45F * progress);
                if (alpha > 0.01F) {
                    if (buffer == null) {
                        buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                    }
                    int alphaByte = (int) (alpha * 230);
                    for (Mote mote : burst.gatherMotes) {
                        double dist = burst.baseSize * 0.25 + mote.reach * inward;
                        Vec3 pos = burst.center
                                .add(burst.right.scale(mote.cos * dist))
                                .add(burst.up.scale(mote.sin * dist));
                        addDiamond(buffer, pos, burst.right, burst.up, mote.size * (0.6F + 0.4F * progress),
                                alphaByte << 24 | mote.color);
                    }
                }
            } else {
                float postAge = age - PRIMARY_COLLAPSE_TICKS;

                if (postAge < PRIMARY_RING_TICKS) {
                    float ringProgress = postAge / PRIMARY_RING_TICKS;
                    float ringFade = 1F - ringProgress;
                    float ringAlpha = night * ringFade * ringFade * 0.52F;
                    if (ringAlpha > 0.01F) {
                        if (buffer == null) {
                            buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                        }
                        double ease = 1.0 - ringFade * ringFade;
                        double radius = burst.baseSize * Mth.lerp(ease, 0.55, 4.6);
                        double inner = Math.max(0.05, radius - burst.baseSize * (0.55 + 0.45 * ringProgress));
                        double outer = radius + burst.baseSize * 0.42;
                        addRing(buffer, burst.center, burst.right, burst.up, inner, radius, outer, ringAlpha, 0xBFE4FF);
                    }
                }

                float scatterProgress = postAge / (PRIMARY_DURATION - PRIMARY_COLLAPSE_TICKS);
                float scatterFade = 1F - scatterProgress;
                float easeOut = 1F - scatterFade * scatterFade;
                float baseAlpha = night * scatterFade * scatterFade * 0.92F;
                if (baseAlpha > 0.01F) {
                    if (buffer == null) {
                        buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                    }
                    for (Mote mote : burst.scatterMotes) {
                        float twinkle = 0.80F + 0.20F * Mth.sin(postAge * 0.55F + mote.phase);
                        int alphaByte = (int) (baseAlpha * twinkle * 255);
                        if (alphaByte <= 0) continue;
                        double dist = burst.baseSize * 0.25 + mote.reach * easeOut;
                        Vec3 pos = burst.center
                                .add(burst.right.scale(mote.cos * dist))
                                .add(burst.up.scale(mote.sin * dist));
                        float size = mote.size * (0.4F + 0.6F * scatterFade);
                        addDiamond(buffer, pos, burst.right, burst.up, size, alphaByte << 24 | mote.color);
                    }
                }
            }
        }

        if (buffer != null) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        }
    }

    private static void drawFlares(float night, float partial) {
        BufferBuilder buffer = null;

        for (GlimmerBurst burst : GLIMMERS) {
            float age = burst.age + partial;
            if (age >= GLIMMER_FLASH_TICKS) continue;
            float progress = age / GLIMMER_FLASH_TICKS;
            float fade = 1F - progress;
            float rise = Math.min(1F, age / 1.1F);
            float alpha = night * rise * fade * fade * 0.90F;
            if (alpha <= 0.01F) continue;
            if (buffer == null) {
                buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            }
            double halfSize = burst.baseSize * Mth.lerp(progress, 3.8, 1.3);
            int color = (int) (alpha * 255) << 24 | blendTint(burst.color, 0xF0F7FF, 0.65F);
            addStarFlare(buffer, burst.center, burst.right, burst.up, halfSize, 0F, color);
        }

        for (PrimaryBurst burst : PRIMARIES) {
            float age = burst.age + partial;
            if (age >= PRIMARY_COLLAPSE_TICKS + PRIMARY_RING_TICKS) continue;

            if (age < PRIMARY_COLLAPSE_TICKS) {
                float progress = age / PRIMARY_COLLAPSE_TICKS;
                float alpha = night * (0.55F + 0.45F * progress);
                if (alpha <= 0.01F) continue;
                if (buffer == null) {
                    buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                }
                double halfSize = burst.baseSize * Mth.lerp(progress * progress, 1.35, 0.78);
                int color = (int) (alpha * 255) << 24 | 0xF5FAFF;
                addStarFlare(buffer, burst.center, burst.right, burst.up, halfSize, 0F, color);
            } else {
                float progress = (age - PRIMARY_COLLAPSE_TICKS) / PRIMARY_RING_TICKS;
                float fade = 1F - progress;
                float alpha = night * fade * fade;
                if (alpha <= 0.01F) continue;
                if (buffer == null) {
                    buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                }
                double mainSize = burst.baseSize * (0.85 + 2.15 * fade);
                int mainColor = (int) (alpha * 255) << 24 | 0xF2FAFF;
                addStarFlare(buffer, burst.center, burst.right, burst.up, mainSize, 0F, mainColor);

                double crossSize = burst.baseSize * (0.55 + 1.50 * fade);
                int crossColor = (int) (alpha * 0.65F * 255) << 24 | 0xCCBAF2;
                addStarFlare(buffer, burst.center, burst.right, burst.up, crossSize, Mth.PI / 4F, crossColor);
            }
        }

        if (buffer != null) {
            RenderSystem.setShader(ShadersAS::getPositionColorTexAlphaShader);
            RenderSystem.setShaderTexture(0, StellarManaSky.FOUR_POINT_STAR);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        }
    }

    private static void addDiamond(BufferBuilder buffer, Vec3 center, Vec3 right, Vec3 up, float size, int color) {
        Vec3 rightVec = right.scale(size);
        Vec3 upVec = up.scale(size);
        Vec3 top = center.add(upVec);
        Vec3 east = center.add(rightVec);
        Vec3 bottom = center.subtract(upVec);
        Vec3 west = center.subtract(rightVec);
        posColor(buffer, top, color);
        posColor(buffer, west, color);
        posColor(buffer, bottom, color);
        posColor(buffer, top, color);
        posColor(buffer, bottom, color);
        posColor(buffer, east, color);
    }

    private static void addRing(BufferBuilder buffer, Vec3 center, Vec3 right, Vec3 up,
                                double innerRadius, double midRadius, double outerRadius, float peakAlpha, int rgb) {
        int peak = (int) (peakAlpha * 255) << 24 | rgb;
        int clear = rgb;
        for (int i = 0; i < RING_SEGMENTS; i++) {
            Vec3 dir0 = right.scale(RING_COS[i]).add(up.scale(RING_SIN[i]));
            Vec3 dir1 = right.scale(RING_COS[i + 1]).add(up.scale(RING_SIN[i + 1]));
            Vec3 in0 = center.add(dir0.scale(innerRadius));
            Vec3 in1 = center.add(dir1.scale(innerRadius));
            Vec3 mid0 = center.add(dir0.scale(midRadius));
            Vec3 mid1 = center.add(dir1.scale(midRadius));
            Vec3 out0 = center.add(dir0.scale(outerRadius));
            Vec3 out1 = center.add(dir1.scale(outerRadius));

            posColor(buffer, in0, clear);
            posColor(buffer, mid0, peak);
            posColor(buffer, mid1, peak);
            posColor(buffer, in0, clear);
            posColor(buffer, mid1, peak);
            posColor(buffer, in1, clear);

            posColor(buffer, mid0, peak);
            posColor(buffer, out0, clear);
            posColor(buffer, out1, clear);
            posColor(buffer, mid0, peak);
            posColor(buffer, out1, clear);
            posColor(buffer, mid1, peak);
        }
    }

    private static void addStarFlare(BufferBuilder buffer, Vec3 center, Vec3 right, Vec3 up,
                                     double halfSize, float rotation, int color) {
        float cos = Mth.cos(rotation);
        float sin = Mth.sin(rotation);
        Vec3 rightVec = right.scale(cos).add(up.scale(sin)).scale(halfSize * 2.0);
        Vec3 upVec = up.scale(cos).subtract(right.scale(sin)).scale(halfSize * 2.0);
        Vec3 topLeft = center
                .subtract(rightVec.scale(StellarManaSky.FOUR_POINT_STAR_ANCHOR))
                .add(upVec.scale(StellarManaSky.FOUR_POINT_STAR_ANCHOR));
        Vec3 bottomLeft = topLeft.subtract(upVec);
        Vec3 bottomRight = bottomLeft.add(rightVec);
        Vec3 topRight = topLeft.add(rightVec);
        posUvColor(buffer, topLeft, 0F, 0F, color);
        posUvColor(buffer, bottomLeft, 0F, 1F, color);
        posUvColor(buffer, bottomRight, 1F, 1F, color);
        posUvColor(buffer, topRight, 1F, 0F, color);
    }

    private static void posColor(BufferBuilder buffer, Vec3 point, int color) {
        buffer.addVertex((float) point.x, (float) point.y, (float) point.z).setColor(color);
    }

    private static void posUvColor(BufferBuilder buffer, Vec3 point, float u, float v, int color) {
        buffer.addVertex((float) point.x, (float) point.y, (float) point.z).setUv(u, v).setColor(color);
    }

    private static int blendTint(int from, int to, float blend) {
        int r = (int) Mth.lerp(blend, (from >> 16) & 0xFF, (to >> 16) & 0xFF);
        int g = (int) Mth.lerp(blend, (from >> 8) & 0xFF, (to >> 8) & 0xFF);
        int b = (int) Mth.lerp(blend, from & 0xFF, to & 0xFF);
        return (r << 16) | (g << 8) | b;
    }

    private record Mote(float cos, float sin, float reach, float size, int color, float phase) {}

    private static class GlimmerBurst {

        final Vec3 center;
        final Vec3 right;
        final Vec3 up;
        final float baseSize;
        final int color;
        final Mote[] motes;
        int age;

        GlimmerBurst(Vec3 center, Vec3 right, Vec3 up, float baseSize, int color, Mote[] motes) {
            this.center = center;
            this.right = right;
            this.up = up;
            this.baseSize = baseSize;
            this.color = color;
            this.motes = motes;
        }
    }

    private static class PrimaryBurst {

        final Vec3 center;
        final Vec3 right;
        final Vec3 up;
        final double baseSize;
        final Mote[] gatherMotes;
        final Mote[] scatterMotes;
        int age;

        PrimaryBurst(Vec3 center, Vec3 right, Vec3 up, double baseSize, Mote[] gatherMotes, Mote[] scatterMotes) {
            this.center = center;
            this.right = right;
            this.up = up;
            this.baseSize = baseSize;
            this.gatherMotes = gatherMotes;
            this.scatterMotes = scatterMotes;
        }
    }
}
