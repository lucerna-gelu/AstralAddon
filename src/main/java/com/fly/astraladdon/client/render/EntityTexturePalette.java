package com.fly.astraladdon.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.awt.Color;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Samples and caches a luminous star tint from an entity's rendered texture.
 */
public class EntityTexturePalette {

    private static final int FALLBACK_COLOR = 0xEFE2B4;
    private static final Map<ResourceLocation, Integer> TEXTURE_CACHE = new ConcurrentHashMap<>();

    public static void clear() {
        TEXTURE_CACHE.clear();
    }

    public static int starColorFor(Entity entity) {
        if (entity == null) return FALLBACK_COLOR;
        Minecraft client = Minecraft.getInstance();
        try {
            EntityRenderer<Entity> renderer = MiscUtil.cast(client.getEntityRenderDispatcher().getRenderer(entity));
            ResourceLocation texture = renderer.getTextureLocation(entity);
            if (texture == null) return FALLBACK_COLOR;
            return TEXTURE_CACHE.computeIfAbsent(texture, EntityTexturePalette::sampleTextureColor);
        } catch (Throwable ignored) {
            return FALLBACK_COLOR;
        }
    }

    private static int sampleTextureColor(ResourceLocation texture) {
        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        Optional<Resource> resOpt = manager.getResource(texture);
        if (resOpt.isEmpty()) return FALLBACK_COLOR;

        try (InputStream stream = resOpt.get().open(); NativeImage image = NativeImage.read(stream)) {
            int width = image.getWidth();
            int height = image.getHeight();
            int stepX = Math.max(1, width / 64);
            int stepY = Math.max(1, height / 64);

            // Accumulate 24 hue buckets weighted by saturation and luminance so dominant creature hues win.
            double[] bucketWeight = new double[24];
            double[] bucketR = new double[24];
            double[] bucketG = new double[24];
            double[] bucketB = new double[24];

            double totalWeight = 0.0;
            double sumR = 0.0;
            double sumG = 0.0;
            double sumB = 0.0;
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

                    double baseWeight = (alpha / 255.0) * (0.20 + bri * 0.80);
                    totalWeight += baseWeight;
                    sumR += r * baseWeight;
                    sumG += g * baseWeight;
                    sumB += b * baseWeight;

                    if (sat > 0.14F && bri > 0.12F) {
                        double vividWeight = (alpha / 255.0) * Math.pow(sat, 1.55) * (0.25 + bri * 0.75);
                        int bucket = Mth.clamp((int) (hue * 24.0F), 0, 23);
                        bucketWeight[bucket] += vividWeight;
                        bucketR[bucket] += r * vividWeight;
                        bucketG[bucket] += g * vividWeight;
                        bucketB[bucket] += b * vividWeight;
                    }
                }
            }

            int bestBucket = -1;
            double bestWeight = 0.0;
            for (int i = 0; i < 24; i++) {
                double neighborhood = bucketWeight[i]
                        + 0.45 * bucketWeight[(i + 23) % 24]
                        + 0.45 * bucketWeight[(i + 1) % 24];
                if (neighborhood > bestWeight) {
                    bestWeight = neighborhood;
                    bestBucket = i;
                }
            }

            int rawR;
            int rawG;
            int rawB;
            if (bestBucket >= 0 && bucketWeight[bestBucket] > Math.max(2.0, totalWeight * 0.025)) {
                double weight = bucketWeight[bestBucket];
                rawR = (int) Math.round(bucketR[bestBucket] / weight);
                rawG = (int) Math.round(bucketG[bestBucket] / weight);
                rawB = (int) Math.round(bucketB[bestBucket] / weight);
            } else if (totalWeight > 0.0) {
                rawR = (int) Math.round(sumR / totalWeight);
                rawG = (int) Math.round(sumG / totalWeight);
                rawB = (int) Math.round(sumB / totalWeight);
            } else {
                return FALLBACK_COLOR;
            }

            // Lift dark palettes into a luminous tint readable against the sky chart.
            Color.RGBtoHSB(Mth.clamp(rawR, 0, 255), Mth.clamp(rawG, 0, 255), Mth.clamp(rawB, 0, 255), hsb);
            float outSat = hsb[1] < 0.10F ? hsb[1] * 0.75F : Mth.clamp(hsb[1] * 0.82F, 0.24F, 0.78F);
            float outBri = Mth.clamp(0.84F + hsb[2] * 0.16F, 0.86F, 1.0F);
            return Color.HSBtoRGB(hsb[0], outSat, outBri) & 0xFFFFFF;
        } catch (Throwable ignored) {
            return FALLBACK_COLOR;
        }
    }
}
