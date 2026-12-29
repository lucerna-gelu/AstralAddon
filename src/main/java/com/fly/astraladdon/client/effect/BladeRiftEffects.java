package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders jagged 3D spatial void rifts for the Sovereign Dark Sword:
 * <ol>
 *   <li>Slices open as a crooked, lightning-jagged spatial fracture line (never a stiff straight line).</li>
 *   <li>Snaps violently apart with punchy elastic recoil (easeOutBack) to reveal a faceted, jagged
 *       pitch-black starry void cavity with twinkling stars suspended inside.</li>
 *   <li>Holds open while the Dark Sword dives into or surges out of the void.</li>
 *   <li>Accelerates sharply shut (power-law slam), stretching slightly longer as it collapses into a
 *       crisp 3-layer Libra-style diamond slash pinch that snaps out of existence!</li>
 * </ol>
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class BladeRiftEffects {
    private static final int NODE_COUNT = 9; // 8 sharp jagged fracture segments (zero oval curve!)
    private static final int BRANCH_COUNT = 3;

    private static final RenderType VOID_INTERIOR = RenderType.create(
            AstralAddon.key("blade_void_rift_interior").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ALPHA).particleShaderTarget().build());

    private static final RenderType RIFT_GLOW = RenderType.create(
            AstralAddon.key("blade_void_rift_glow").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());

    private static final RenderType CLOSE_DIAMOND = RenderType.create(
            AstralAddon.key("blade_void_rift_close_diamond").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 4096, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());

    private static final int COLOR_OUTER_VIOLET = 0x6E2EFF;
    private static final int COLOR_MID_LAVENDER = 0xB88CFF;
    private static final int COLOR_CORE_WHITE = 0xFFFFFF;

    private static final List<VoidRift> RIFTS = new ArrayList<>();
    private static ClientLevel riftLevel;

    private BladeRiftEffects() {}

    public static void clear() {
        RIFTS.clear();
        riftLevel = null;
    }

    public static void spawn(Vec3 center, boolean arrive, boolean vanish, RandomSource random) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (riftLevel != level) {
            RIFTS.clear();
            riftLevel = level;
        }
        double yaw = random.nextDouble() * Math.TAU;
        // Varied dramatic spatial slash angle (more upright on vanish portal, sharper diagonal in combat).
        double tilt = vanish ? (0.14 + random.nextDouble() * 0.14) : (0.32 + random.nextDouble() * 0.34);
        Vec3 axis = new Vec3(Math.cos(yaw) * tilt, 1.0, Math.sin(yaw) * tilt).normalize();
        double halfLen = vanish ? 1.50 : (arrive ? 1.38 : 1.28);
        double maxHalfW = vanish ? 0.42 : (arrive ? 0.36 : 0.34);
        if (RIFTS.size() >= 32) {
            RIFTS.removeFirst();
        }
        RIFTS.add(new VoidRift(center, axis, halfLen, maxHalfW, vanish, random.nextLong()));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != riftLevel) {
            RIFTS.clear();
            riftLevel = mc.level;
            return;
        }
        if (riftLevel == null || mc.isPaused() || RIFTS.isEmpty()) {
            return;
        }
        RIFTS.removeIf(VoidRift::tickAndExpired);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || RIFTS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != riftLevel || riftLevel == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 camPos = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();

        // Pass 1: Jagged polygonal pitch-black cosmic void cavity (ALPHA blend).
        VertexConsumer voidVerts = buffers.getBuffer(VOID_INTERIOR);
        for (VoidRift rift : RIFTS) {
            renderInterior(voidVerts, rift, camPos, partial);
        }
        buffers.endBatch(VOID_INTERIOR);

        // Pass 2: Jagged violet/white spatial tear edges, micro-fracture branches & interior twinkling void stars.
        VertexConsumer glowVerts = buffers.getBuffer(RIFT_GLOW);
        for (VoidRift rift : RIFTS) {
            renderJaggedRimAndStars(glowVerts, rift, camPos, partial);
        }
        buffers.endBatch(RIFT_GLOW);

        // Pass 3: Libra-style razor-sharp elongated diamond pinch-close flash as the rift snaps shut!
        VertexConsumer diamondVerts = buffers.getBuffer(CLOSE_DIAMOND);
        for (VoidRift rift : RIFTS) {
            renderCloseDiamondFlash(diamondVerts, rift, camPos, partial);
        }
        buffers.endBatch(CLOSE_DIAMOND);
    }

    private static void renderInterior(VertexConsumer verts, VoidRift rift, Vec3 camPos, float partial) {
        float age = rift.age + partial;
        float open = rift.openFraction(age);
        float lenFrac = rift.lengthFraction(age);
        if (open <= 0.015F || lenFrac <= 0.01F) return;

        Vec3 rel = rift.center.subtract(camPos);
        if (rel.lengthSqr() > 128.0 * 128.0) return;
        Vec3 side = axialBillboardSide(rift.axis, rel);
        double halfLen = rift.halfLength * lenFrac;
        double maxW = rift.maxHalfWidth * open;
        float alpha = Mth.clamp(open * 1.85F, 0.0F, 0.98F);

        for (int i = 0; i < NODE_COUNT - 1; i++) {
            Vec3 c0 = nodeSpine(rel, rift, side, i, halfLen);
            Vec3 c1 = nodeSpine(rel, rift, side, i + 1, halfLen);

            double lW0 = maxW * rift.leftProfile[i];
            double lW1 = maxW * rift.leftProfile[i + 1];
            double rW0 = maxW * rift.rightProfile[i];
            double rW1 = maxW * rift.rightProfile[i + 1];

            double lCore0 = lW0 * 0.72, lCore1 = lW1 * 0.72;
            double rCore0 = rW0 * 0.72, rCore1 = rW1 * 0.72;

            // Pitch-black cosmic void interior bounded by the jagged asymmetric teeth.
            quad(verts,
                    c0.subtract(side.scale(lCore0)), c0.add(side.scale(rCore0)),
                    c1.add(side.scale(rCore1)), c1.subtract(side.scale(lCore1)),
                    0.012F, 0.006F, 0.032F, alpha,
                    0.012F, 0.006F, 0.032F, alpha);

            // Deep abyssal violet rim gradient right inside each jagged tooth.
            quad(verts,
                    c0.add(side.scale(rCore0)), c0.add(side.scale(rW0)),
                    c1.add(side.scale(rW1)), c1.add(side.scale(rCore1)),
                    0.012F, 0.006F, 0.032F, alpha,
                    0.14F, 0.05F, 0.34F, alpha * 0.88F);
            quad(verts,
                    c0.subtract(side.scale(lW0)), c0.subtract(side.scale(lCore0)),
                    c1.subtract(side.scale(lCore1)), c1.subtract(side.scale(lW1)),
                    0.14F, 0.05F, 0.34F, alpha * 0.88F,
                    0.012F, 0.006F, 0.032F, alpha);
        }
    }

    private static void renderJaggedRimAndStars(VertexConsumer verts, VoidRift rift, Vec3 camPos, float partial) {
        float age = rift.age + partial;
        float open = rift.openFraction(age);
        float lenFrac = rift.lengthFraction(age);
        float rimFade = rift.jaggedRimAlpha(age);
        if (lenFrac <= 0.01F || rimFade <= 0.01F) return;

        Vec3 rel = rift.center.subtract(camPos);
        if (rel.lengthSqr() > 128.0 * 128.0) return;
        Vec3 side = axialBillboardSide(rift.axis, rel);
        Vec3 towardCam = rel.lengthSqr() > 1.0E-5 ? rel.normalize().scale(-0.007) : Vec3.ZERO;
        Vec3 baseRel = rel.add(towardCam);

        double halfLen = rift.halfLength * lenFrac;
        double maxW = rift.maxHalfWidth * open;

        // Sharp tension flash right at the crooked fracture-cut and right when snapping open!
        float fractureBoost = age < 3.2F ? 1.25F : 1.0F;
        double outerThick = Mth.lerp(Math.min(1.0F, open), 0.058, 0.135) * fractureBoost;
        double innerThick = Mth.lerp(Math.min(1.0F, open), 0.022, 0.036) * fractureBoost;

        for (int i = 0; i < NODE_COUNT - 1; i++) {
            Vec3 c0 = nodeSpine(baseRel, rift, side, i, halfLen);
            Vec3 c1 = nodeSpine(baseRel, rift, side, i + 1, halfLen);

            double lW0 = maxW * rift.leftProfile[i];
            double lW1 = maxW * rift.leftProfile[i + 1];
            double rW0 = maxW * rift.rightProfile[i];
            double rW1 = maxW * rift.rightProfile[i + 1];

            double tip0 = (i == 0) ? 0.20 : 1.0;
            double tip1 = (i + 1 == NODE_COUNT - 1) ? 0.20 : 1.0;

            // Outer royal-violet fracture glow hugging both jagged lips.
            quad(verts,
                    c0.add(side.scale(rW0)), c0.add(side.scale(rW0 + outerThick * tip0)),
                    c1.add(side.scale(rW1 + outerThick * tip1)), c1.add(side.scale(rW1)),
                    0.48F, 0.22F, 1.00F, 0.86F * rimFade,
                    0.30F, 0.10F, 0.88F, 0.0F);
            quad(verts,
                    c0.subtract(side.scale(lW0 + outerThick * tip0)), c0.subtract(side.scale(lW0)),
                    c1.subtract(side.scale(lW1)), c1.subtract(side.scale(lW1 + outerThick * tip1)),
                    0.30F, 0.10F, 0.88F, 0.0F,
                    0.48F, 0.22F, 1.00F, 0.86F * rimFade);

            // Razor-bright jagged white-lavender fracture seams (coalesce into one crooked bolt when open == 0!).
            double rIn0 = Math.max(0.0, rW0 - innerThick * 0.40 * tip0);
            double rIn1 = Math.max(0.0, rW1 - innerThick * 0.40 * tip1);
            double lIn0 = Math.max(0.0, lW0 - innerThick * 0.40 * tip0);
            double lIn1 = Math.max(0.0, lW1 - innerThick * 0.40 * tip1);

            quad(verts,
                    c0.add(side.scale(rIn0)), c0.add(side.scale(rW0 + innerThick * tip0)),
                    c1.add(side.scale(rW1 + innerThick * tip1)), c1.add(side.scale(rIn1)),
                    0.96F, 0.90F, 1.00F, 0.98F * rimFade,
                    0.76F, 0.58F, 1.00F, 0.20F * rimFade);
            quad(verts,
                    c0.subtract(side.scale(lW0 + innerThick * tip0)), c0.subtract(side.scale(lIn0)),
                    c1.subtract(side.scale(lIn1)), c1.subtract(side.scale(lW1 + innerThick * tip1)),
                    0.76F, 0.58F, 1.00F, 0.20F * rimFade,
                    0.96F, 0.90F, 1.00F, 0.98F * rimFade);
        }

        // Sharp secondary space-crack hairline branches jutting out from jagged corners!
        float branchAlpha = rimFade * (age < 4.5F ? 0.95F : 0.62F);
        if (branchAlpha > 0.05F) {
            for (int b = 0; b < BRANCH_COUNT; b++) {
                int idx = rift.branchNode[b];
                int dirSign = rift.branchSide[b];
                double lipW = maxW * (dirSign > 0 ? rift.rightProfile[idx] : rift.leftProfile[idx]);
                Vec3 root = nodeSpine(baseRel, rift, side, idx, halfLen).add(side.scale(dirSign * lipW));
                double bLen = rift.branchLen[b] * lenFrac * (0.45 + 0.55 * Math.min(1.0F, open + 0.35F));
                Vec3 tip = root.add(side.scale(dirSign * bLen * 0.82)).add(rift.axis.scale(rift.branchTilt[b] * bLen));
                Vec3 segDir = tip.subtract(root);
                Vec3 perp = segDir.cross(baseRel);
                perp = perp.lengthSqr() > 1.0E-6 ? perp.normalize() : rift.axis;
                // Tapered fracture needle (thick at corner -> razor zero point at tip).
                quad(verts,
                        root.subtract(perp.scale(0.032)), root.add(perp.scale(0.032)),
                        tip, tip,
                        0.68F, 0.42F, 1.00F, 0.85F * branchAlpha,
                        0.96F, 0.90F, 1.00F, 0.0F);
                quad(verts,
                        root.subtract(perp.scale(0.012)), root.add(perp.scale(0.012)),
                        tip, tip,
                        1.00F, 0.96F, 1.00F, 0.95F * branchAlpha,
                        1.00F, 0.96F, 1.00F, 0.0F);
            }
        }

        // Twinkling 4-point stars suspended strictly INSIDE the jagged pitch-black void cavity!
        if (open > 0.16F) {
            float starVis = Mth.clamp((open - 0.16F) / 0.32F, 0.0F, 1.0F) * rimFade;
            for (int k = 0; k < rift.starSeg.length; k++) {
                int seg = rift.starSeg[k];
                double f = rift.starFrac[k];
                Vec3 c = nodeSpine(baseRel, rift, side, seg, halfLen)
                        .lerp(nodeSpine(baseRel, rift, side, seg + 1, halfLen), f);
                double lW = maxW * Mth.lerp(f, rift.leftProfile[seg], rift.leftProfile[seg + 1]);
                double rW = maxW * Mth.lerp(f, rift.rightProfile[seg], rift.rightProfile[seg + 1]);
                double span = (lW + rW) * 0.64;
                if (span < 0.08) continue;
                double lateral = Mth.lerp(rift.starX[k], -lW * 0.62, rW * 0.62);
                Vec3 pt = c.add(side.scale(lateral));
                float twinkle = 0.62F + 0.38F * Mth.sin(age * 0.72F + k * 2.1F);
                double starR = (0.028 + 0.018 * (k % 2)) * Math.min(1.0, span / 0.24);
                drawVoidStar(verts, pt, side, rift.axis, starR,
                        k % 2 == 0 ? 1.0F : 0.84F,
                        k % 2 == 0 ? 0.96F : 0.72F,
                        1.0F, starVis * twinkle);
            }
        }
    }

    /**
     * Libra-inspired razor-sharp 3-layer elongated diamond closing flash (<======>):
     * Ignites right as the jagged void walls slam shut, stretching slightly longer along the rift axis
     * while pinching violently from both sides into a hair-thin blinding white slit before snapping out!
     */
    private static void renderCloseDiamondFlash(VertexConsumer vc, VoidRift rift, Vec3 camPos, float partial) {
        float age = rift.age + partial;
        float flashAge = age - rift.closeDiamondStart;
        if (flashAge < 0.0F || flashAge >= VoidRift.CLOSE_DIAMOND_DURATION) return;

        float snapDur = 1.4F;
        float openT = Mth.clamp(flashAge / snapDur, 0.0F, 1.0F);
        float pinchT = flashAge <= snapDur ? 0.0F
                : Mth.clamp((flashAge - snapDur) / (VoidRift.CLOSE_DIAMOND_DURATION - snapDur), 0.0F, 1.0F);

        // Explosive whip-stretch along the rift axis, continuing to elongate slightly as the diamond pinches shut!
        float axisScale = (0.72F + 0.28F * easeOutCubic(openT)) * (1.0F + 0.26F * easeOutCubic(pinchT));
        // Instant lateral pop on slam impact, followed by Libra's crisp non-linear pinch down to a razor line!
        float popW = 0.55F + 0.45F * easeOutCubic(Mth.clamp(flashAge / 1.1F, 0.0F, 1.0F));
        float invPinch = 1.0F - pinchT;
        float outerWScale = popW * (float) Math.pow(invPinch, 2.40);
        float midWScale = popW * (float) Math.pow(invPinch, 2.15);
        float coreWScale = popW * (float) Math.pow(invPinch, 1.85);
        float alpha = Mth.clamp(1.0F - (float) Math.pow(pinchT, 2.35), 0.0F, 1.0F);
        if (alpha <= 0.015F) return;

        Vec3 rel = rift.center.subtract(camPos);
        if (rel.lengthSqr() > 128.0 * 128.0) return;
        Vec3 towardCam = rel.lengthSqr() > 1.0E-5 ? rel.normalize().scale(-0.010) : Vec3.ZERO;
        Vec3 center = rel.add(towardCam);
        Vec3 side = axialBillboardSide(rift.axis, rel);

        double halfLen = rift.halfLength * 1.24 * axisScale;
        double outerH = rift.maxHalfWidth * 0.92 * outerWScale;
        double midH = rift.maxHalfWidth * 0.48 * midWScale;
        double coreH = rift.maxHalfWidth * 0.22 * coreWScale;

        if (outerH > 0.002) {
            drawDiamondSlash(vc, center, rift.axis, side, halfLen, outerH, COLOR_OUTER_VIOLET, alpha * 0.68F, 0.0F);
        }
        if (midH > 0.002) {
            drawDiamondSlash(vc, center, rift.axis, side, halfLen * 0.96, midH, COLOR_MID_LAVENDER, alpha * 0.90F, alpha * 0.22F);
        }
        if (coreH > 0.001) {
            drawDiamondSlash(vc, center, rift.axis, side, halfLen * 1.08, coreH, COLOR_CORE_WHITE, alpha, alpha * 0.46F);
        }
    }

    private static void drawDiamondSlash(VertexConsumer vc, Vec3 center, Vec3 axis, Vec3 side,
                                         double halfLen, double halfW, int rgb,
                                         float centerAlpha, float edgeAlpha) {
        Vec3 tipA = center.subtract(axis.scale(halfLen));
        Vec3 tipB = center.add(axis.scale(halfLen));
        Vec3 sideA = center.add(side.scale(halfW));
        Vec3 sideB = center.subtract(side.scale(halfW));

        int cCenter = argb(rgb, centerAlpha);
        int cTip = argb(rgb, 0.0F);
        int cPeak = argb(rgb, edgeAlpha);

        addTri(vc, center, tipA, sideA, cCenter, cTip, cPeak);
        addTri(vc, center, sideA, tipB, cCenter, cPeak, cTip);
        addTri(vc, center, tipB, sideB, cCenter, cTip, cPeak);
        addTri(vc, center, sideB, tipA, cCenter, cPeak, cTip);
    }

    private static void addTri(VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, int ca, int cb, int cc) {
        vc.addVertex((float) a.x, (float) a.y, (float) a.z).setColor(ca);
        vc.addVertex((float) b.x, (float) b.y, (float) b.z).setColor(cb);
        vc.addVertex((float) c.x, (float) c.y, (float) c.z).setColor(cc);
    }

    private static int argb(int rgb, float alpha) {
        return FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255.0F), 0, 255),
                (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
    }

    private static Vec3 nodeSpine(Vec3 baseRel, VoidRift rift, Vec3 side, int idx, double halfLen) {
        return baseRel
                .add(rift.axis.scale(rift.nodeS[idx] * halfLen))
                .add(side.scale(rift.spineOffset[idx]));
    }

    private static void drawVoidStar(VertexConsumer verts, Vec3 c, Vec3 u, Vec3 v, double r,
                                     float red, float green, float blue, float alpha) {
        double w = r * 0.22;
        Vec3 n = c.add(v.scale(r)), s = c.subtract(v.scale(r));
        Vec3 e = c.add(u.scale(r)), west = c.subtract(u.scale(r));
        Vec3 ne = c.add(u.scale(w)).add(v.scale(w));
        Vec3 nw = c.subtract(u.scale(w)).add(v.scale(w));
        Vec3 sw = c.subtract(u.scale(w)).subtract(v.scale(w));
        Vec3 se = c.add(u.scale(w)).subtract(v.scale(w));
        kite(verts, c, nw, n, ne, red, green, blue, alpha);
        kite(verts, c, ne, e, se, red, green, blue, alpha);
        kite(verts, c, se, s, sw, red, green, blue, alpha);
        kite(verts, c, sw, west, nw, red, green, blue, alpha);
    }

    private static void kite(VertexConsumer verts, Vec3 c, Vec3 a, Vec3 tip, Vec3 b,
                             float r, float g, float bl, float alpha) {
        verts.addVertex((float) c.x, (float) c.y, (float) c.z).setColor(r, g, bl, alpha);
        verts.addVertex((float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, alpha * 0.78F);
        verts.addVertex((float) tip.x, (float) tip.y, (float) tip.z).setColor(r, g, bl, alpha * 0.15F);
        verts.addVertex((float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, alpha * 0.78F);
    }

    private static Vec3 axialBillboardSide(Vec3 axis, Vec3 toCenter) {
        Vec3 side = axis.cross(toCenter);
        if (side.lengthSqr() > 1.0E-6) {
            return side.normalize();
        }
        Vec3 fallback = axis.cross(new Vec3(1.0, 0.0, 0.0));
        if (fallback.lengthSqr() < 1.0E-6) {
            fallback = axis.cross(new Vec3(0.0, 0.0, 1.0));
        }
        return fallback.normalize();
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.95F;
        float c3 = c1 + 1.0F;
        float x = Mth.clamp(t, 0.0F, 1.0F) - 1.0F;
        return 1.0F + c3 * x * x * x + c1 * x * x;
    }

    private static void quad(VertexConsumer verts, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                             float r0, float g0, float b0, float a0,
                             float r1, float g1, float b1, float a1) {
        verts.addVertex((float) p0.x, (float) p0.y, (float) p0.z).setColor(r0, g0, b0, a0);
        verts.addVertex((float) p1.x, (float) p1.y, (float) p1.z).setColor(r1, g1, b1, a1);
        verts.addVertex((float) p2.x, (float) p2.y, (float) p2.z).setColor(r1, g1, b1, a1);
        verts.addVertex((float) p3.x, (float) p3.y, (float) p3.z).setColor(r0, g0, b0, a0);
    }

    private static final class VoidRift {
        private static final float SLICE_END = 1.8F;
        private static final float TENSION_END = 2.5F;
        private static final float OPEN_END = 6.0F;
        private static final float CLOSE_DIAMOND_DURATION = 5.5F;

        private final Vec3 center;
        private final Vec3 axis;
        private final double halfLength;
        private final double maxHalfWidth;
        private final float holdEnd;
        private final float slamEnd;
        private final float closeDiamondStart;
        private final int totalTicks;

        private final double[] nodeS = new double[NODE_COUNT];
        private final double[] spineOffset = new double[NODE_COUNT];
        private final double[] leftProfile = new double[NODE_COUNT];
        private final double[] rightProfile = new double[NODE_COUNT];
        private final int[] branchNode = new int[BRANCH_COUNT];
        private final int[] branchSide = new int[BRANCH_COUNT];
        private final double[] branchLen = new double[BRANCH_COUNT];
        private final double[] branchTilt = new double[BRANCH_COUNT];
        private final int[] starSeg = new int[6];
        private final double[] starFrac = new double[6];
        private final double[] starX = new double[6];
        private int age;

        private VoidRift(Vec3 center, Vec3 axis, double halfLength, double maxHalfWidth,
                         boolean vanish, long seed) {
            this.center = center;
            this.axis = axis;
            this.halfLength = halfLength;
            this.maxHalfWidth = maxHalfWidth;
            this.holdEnd = vanish ? 10.5F : 11.0F;
            this.slamEnd = holdEnd + 3.6F;
            this.closeDiamondStart = slamEnd - 0.8F;
            this.totalTicks = Mth.ceil(closeDiamondStart + CLOSE_DIAMOND_DURATION);

            RandomSource rng = RandomSource.create(seed);
            // Generate jagged, faceted fracture nodes (sharp angular zigzags, NEVER a smooth oval!).
            int zigSign = rng.nextBoolean() ? 1 : -1;
            for (int i = 0; i < NODE_COUNT; i++) {
                double baseS = -1.0 + 2.0 * i / (NODE_COUNT - 1.0);
                if (i == 0 || i == NODE_COUNT - 1) {
                    nodeS[i] = baseS;
                    spineOffset[i] = 0.0;
                    leftProfile[i] = 0.0;
                    rightProfile[i] = 0.0;
                } else {
                    // Slight irregular spacing along the fault line enhances the shattered glass silhouette.
                    nodeS[i] = Mth.clamp(baseS + (rng.nextDouble() - 0.5) * 0.09, -0.92, 0.92);
                    double env = 1.0 - Math.abs(baseS) * 0.72;
                    // Alternating lightning-crack kinks along the initial fracture polyline!
                    spineOffset[i] = zigSign * (0.07 + rng.nextDouble() * 0.14) * env;
                    zigSign = -zigSign;
                    // Asymmetric sharp angular teeth on the left & right torn lips.
                    double diamondEnv = 1.0 - Math.abs(baseS) * 0.84;
                    leftProfile[i] = Math.max(0.18, diamondEnv * (0.58 + rng.nextDouble() * 0.72));
                    rightProfile[i] = Math.max(0.18, diamondEnv * (0.58 + rng.nextDouble() * 0.72));
                }
            }
            // Pick 3 interior jagged corners for sharp space-crack branches.
            int[] candidateNodes = {2, 4, 6};
            for (int b = 0; b < BRANCH_COUNT; b++) {
                branchNode[b] = candidateNodes[b] + (rng.nextBoolean() ? 0 : (b == 1 ? 1 : -1));
                branchNode[b] = Mth.clamp(branchNode[b], 1, NODE_COUNT - 2);
                branchSide[b] = (b % 2 == 0) ? 1 : -1;
                branchLen[b] = 0.24 + rng.nextDouble() * 0.24;
                branchTilt[b] = (rng.nextDouble() - 0.5) * 1.1;
            }
            // Distribute twinkling stars inside the middle jagged segments.
            for (int k = 0; k < starSeg.length; k++) {
                starSeg[k] = 1 + (k % (NODE_COUNT - 3));
                starFrac[k] = 0.15 + rng.nextDouble() * 0.70;
                starX[k] = rng.nextDouble();
            }
        }

        private boolean tickAndExpired() {
            return ++age >= totalTicks;
        }

        private float lengthFraction(float t) {
            // Explosive whip-slash expansion along the jagged polyline (0 -> 1.8t).
            if (t < SLICE_END) {
                float u = Mth.clamp(t / SLICE_END, 0.0F, 1.0F);
                return Mth.lerp(easeOutCubic(u), 0.10F, 1.0F);
            }
            // Stretches slightly LONGER as it slams shut (high-energy tension into the Libra diamond close!).
            if (t > holdEnd && t < slamEnd) {
                float u = Mth.clamp((t - holdEnd) / (slamEnd - holdEnd), 0.0F, 1.0F);
                return 1.0F + 0.14F * u * u;
            }
            if (t >= slamEnd) {
                return 1.14F;
            }
            return 1.0F;
        }

        private float openFraction(float t) {
            // 1. Crooked razor fracture line slashes across air & holds brief tension (0..2.5t).
            if (t < TENSION_END) return 0.0F;
            // 2. Explosive snap-open with subtle elastic overshoot recoil (easeOutBack, 2.5..6.0t)!
            if (t < OPEN_END) {
                float u = Mth.clamp((t - TENSION_END) / (OPEN_END - TENSION_END), 0.0F, 1.0F);
                return Math.max(0.0F, easeOutBack(u));
            }
            // 3. Open jagged void cavity with subtle alive energy pulse (6.0..holdEnd).
            if (t <= holdEnd) {
                return 1.0F + 0.035F * Mth.sin((t - OPEN_END) * 0.85F);
            }
            // 4. Accelerating violent SLAM SHUT (power-law easeIn, slow initial draw -> whipping snap shut!).
            if (t < slamEnd) {
                float u = Mth.clamp((t - holdEnd) / (slamEnd - holdEnd), 0.0F, 1.0F);
                return Math.max(0.0F, 1.0F - (float) Math.pow(u, 3.2));
            }
            return 0.0F;
        }

        private float jaggedRimAlpha(float t) {
            if (t < 0.7F) return Mth.clamp(t / 0.7F, 0.35F, 1.0F);
            // Smoothly hands off to the Libra-style diamond pinch-close right at slam impact!
            if (t >= closeDiamondStart) {
                float u = Mth.clamp((t - closeDiamondStart) / 1.4F, 0.0F, 1.0F);
                return 1.0F - u * u;
            }
            return 1.0F;
        }
    }
}
