package com.fly.astraladdon.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.awt.Color;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Samples and caches a luminous celestial star tint derived from each entity's rendered texture,
 * so debtor stars and star-cords on Libra's sky chart naturally echo the creature's own palette.
 */
public final class EntityTexturePalette {
    private static final int FALLBACK_COLOR = 0xEFE2B4;
    private static final Map<ResourceLocation, Integer> TEXTURE_CACHE = new ConcurrentHashMap<>();

    private EntityTexturePalette() {}

    public static void clear() {
        TEXTURE_CACHE.clear();
    }

    @SuppressWarnings("unchecked")
    public static int starColorFor(Entity entity) {
        if (entity == null) return FALLBACK_COLOR;
        var client = Minecraft.getInstance();
        try {
            EntityRenderer<Entity> renderer = (EntityRenderer<Entity>) client.getEntityRenderDispatcher().getRenderer(entity);
            ResourceLocation texture = renderer.getTextureLocation(entity);
            if (texture == null) return FALLBACK_COLOR;
            return TEXTURE_CACHE.computeIfAbsent(texture, EntityTexturePalette::sampleTextureColor);
        } catch (Throwable ignored) {
            return FALLBACK_COLOR;
        }
    }

    private static int sampleTextureColor(ResourceLocation texture) {
        var manager = Minecraft.getInstance().getResourceManager();
        Optional<Resource> resOpt = manager.getResource(texture);
        if (resOpt.isEmpty()) return FALLBACK_COLOR;

        try (InputStream stream = resOpt.get().open(); NativeImage image = NativeImage.read(stream)) {
            int width = image.getWidth();
            int height = image.getHeight();
            int stepX = Math.max(1, width / 64);
            int stepY = Math.max(1, height / 64);

            // Accumulate 24 hue buckets weighted by saturation & mid-high luminance so the creature's
            // signature hue (zombie green, enderman violet, warden sculk cyan, blaze gold) dominates cleanly.
            double[] bucketWeight = new double[24];
            double[] bucketR = new double[24];
            double[] bucketG = new double[24];
            double[] bucketB = new double[24];

            double totalAllW = 0.0;
            double sumR = 0.0, sumG = 0.0, sumB = 0.0;
            float[] hsb = new float[3];

            for (int y = 0; y < height; y += stepY) {
                for (int x = 0; x < width; x += stepX) {
                    int abgr = image.getPixelRGBA(x, y);
                    int alpha = FastColor.ABGR32.alpha(abgr);
                    if (alpha < 96) continue;
                    int r = FastColor.ABGR32.red(abgr);
                    int g = FastColor.ABGR32.green(abgr);
                    int b = FastColor.ABGR32.blue(abgr);

                    Color.RGBtoHSB(r, g, b, hsb);
                    float hue = hsb[0];
                    float sat = hsb[1];
                    float bri = hsb[2];

                    double baseW = (alpha / 255.0) * (0.20 + bri * 0.80);
                    totalAllW += baseW;
                    sumR += r * baseW;
                    sumG += g * baseW;
                    sumB += b * baseW;

                    if (sat > 0.14F && bri > 0.12F) {
                        double vividW = (alpha / 255.0) * Math.pow(sat, 1.55) * (0.25 + bri * 0.75);
                        int bucket = Mth.clamp((int) (hue * 24.0F), 0, 23);
                        bucketWeight[bucket] += vividW;
                        bucketR[bucket] += r * vividW;
                        bucketG[bucket] += g * vividW;
                        bucketB[bucket] += b * vividW;
                    }
                }
            }

            int bestBucket = -1;
            double bestWeight = 0.0;
            for (int i = 0; i < 24; i++) {
                // Smooth with immediate neighboring hue bins to pick coherent dominant palettes
                double neighborhood = bucketWeight[i]
                        + 0.45 * bucketWeight[(i + 23) % 24]
                        + 0.45 * bucketWeight[(i + 1) % 24];
                if (neighborhood > bestWeight) {
                    bestWeight = neighborhood;
                    bestBucket = i;
                }
            }

            int rawR, rawG, rawB;
            if (bestBucket >= 0 && bucketWeight[bestBucket] > Math.max(2.0, totalAllW * 0.025)) {
                double w = bucketWeight[bestBucket];
                rawR = (int) Math.round(bucketR[bestBucket] / w);
                rawG = (int) Math.round(bucketG[bestBucket] / w);
                rawB = (int) Math.round(bucketB[bestBucket] / w);
            } else if (totalAllW > 0.0) {
                rawR = (int) Math.round(sumR / totalAllW);
                rawG = (int) Math.round(sumG / totalAllW);
                rawB = (int) Math.round(sumB / totalAllW);
            } else {
                return FALLBACK_COLOR;
            }

            // Lift into a luminous, star-like tint so even dark-skinned mobs shine cleanly on the star chart.
            Color.RGBtoHSB(Mth.clamp(rawR, 0, 255), Mth.clamp(rawG, 0, 255), Mth.clamp(rawB, 0, 255), hsb);
            float outSat = hsb[1] < 0.10F ? hsb[1] * 0.75F : Mth.clamp(hsb[1] * 0.82F, 0.24F, 0.78F);
            float outBri = Mth.clamp(0.84F + hsb[2] * 0.16F, 0.86F, 1.0F);
            return Color.HSBtoRGB(hsb[0], outSat, outBri) & 0xFFFFFF;
        } catch (Throwable ignored) {
            return FALLBACK_COLOR;
        }
    }
}
