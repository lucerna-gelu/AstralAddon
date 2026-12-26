package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.RainySeasonEffects;
import com.fly.astraladdon.client.event.handler.RainySeasonInputHandler;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

public final class RainySeasonItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        private RainySeasonItemRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) {
                renderer = new RainySeasonItemRenderer(Minecraft.getInstance());
            }
            return renderer;
        }
    };

    private static final ResourceLocation PARTS_TEXTURE = AstralAddon.key("textures/item/rainy_season_parts_3d.png");
    private static final ResourceLocation CANOPY_TEXTURE = AstralAddon.key("textures/item/rainy_season_canopy_3d.png");
    private static final RenderType PARTS_RENDER_TYPE = RenderType.entityCutoutNoCull(PARTS_TEXTURE);
    private static final RenderType CANOPY_RENDER_TYPE = RenderType.entityCutoutNoCull(CANOPY_TEXTURE);

    private static final int CANOPY_FRAMES = 12;
    private static final int TICKS_PER_FRAME = 4;
    private static final long CANOPY_CYCLE_TICKS = (long) CANOPY_FRAMES * TICKS_PER_FRAME;
    private static final int SIDES = 8;
    private static final float[] COS = new float[SIDES];
    private static final float[] SIN = new float[SIDES];
    private static final float[][] CRYSTAL_CORNERS = {{1F, 0F}, {0F, 1F}, {-1F, 0F}, {0F, -1F}};

    static {
        for (int i = 0; i < SIDES; i++) {
            double angle = i * Math.TAU / SIDES;
            COS[i] = (float) Math.cos(angle);
            SIN[i] = (float) Math.sin(angle);
        }
    }

    private RainySeasonItemRenderer(Minecraft client) {
        super(client.getBlockEntityRenderDispatcher(), client.getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses,
                             MultiBufferSource buffers, int light, int overlay) {
        var client = Minecraft.getInstance();
        float partial = client.getTimer().getGameTimeDeltaPartialTick(true);
        float open = resolveOpenProgress(stack, partial);
        long gameTime = client.level != null ? client.level.getGameTime() : 0L;
        int frame = Math.floorMod((int) (((gameTime % CANOPY_CYCLE_TICKS) + partial) / TICKS_PER_FRAME), CANOPY_FRAMES);

        poses.pushPose();
        if (context == ItemDisplayContext.GROUND) {
            // Dropped on ground: slant the 3D furled parasol gracefully around its midpoint so it spins
            // cleanly centered inside DroppedEquipmentRenderer's starlight arcs.
            poses.translate(0.5F, 0.50F, 0.5F);
            poses.mulPose(Axis.ZP.rotationDegrees(-36F));
            poses.mulPose(Axis.XP.rotationDegrees(10F));
            poses.translate(0F, -0.74F, 0F);
        } else {
            boolean firstPerson = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                    || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
            float liftY = firstPerson ? 0.24F * open : 0.14F * open;
            poses.translate(0.5F, 0.04F + liftY, 0.5F);
        }

        PoseStack.Pose pose = poses.last();

        // === 1. Hardware parts (vanilla-style square cuboids at uniform 16 px/block texel density) ===
        var parts = buffers.getBuffer(PARTS_RENDER_TYPE);

        // Bottom gold pommel cap (y: 0.00 .. 0.0625)
        drawBox(parts, pose, 0.052F, 0.000F, 0.0625F, 17F / 32F, 0F, 21F / 32F, 2F / 32F, light, overlay);
        // Wrapped deep-sapphire straight grip (y: 0.0625 .. 0.3125)
        drawBox(parts, pose, 0.040F, 0.0625F, 0.3125F, 9F / 32F, 0F, 13F / 32F, 8F / 32F, light, overlay);
        // Thin gold grip collar (y: 0.3125 .. 0.34375)
        drawBox(parts, pose, 0.046F, 0.3125F, 0.34375F, 17F / 32F, 2F / 32F, 21F / 32F, 4F / 32F, light, overlay);
        // Crisp 1px-wide square star-steel straight shaft (y: 0.34375 .. 1.24)
        drawBox(parts, pose, 0.026F, 0.34375F, 1.240F, 1F / 32F, 0F, 3F / 32F, 18F / 32F, light, overlay);

        // Sliding gold runner ring & 8 straight stretcher ribs when opened
        float canopyTopY = 1.250F;
        float rimRadius = Mth.lerp(open, 0.145F, 0.66F);
        float rimY = Mth.lerp(open, 0.50F, 0.95F);
        float runnerY = Mth.lerp(open, 0.52F, 0.93F);
        drawBox(parts, pose, 0.044F, runnerY - 0.028F, runnerY + 0.028F,
                17F / 32F, 4F / 32F, 21F / 32F, 6F / 32F, light, overlay);

        if (open > 0.08F) {
            for (int i = 0; i < SIDES; i++) {
                float midR = Mth.lerp(0.56F, 0.048F, rimRadius);
                float midY = Mth.lerp(0.56F, canopyTopY, rimY) - 0.012F;
                drawRibBar(parts, pose,
                        COS[i] * 0.036F, runnerY, SIN[i] * 0.036F,
                        COS[i] * midR, midY, SIN[i] * midR,
                        0.009F, 18F / 32F, 0F, 20F / 32F, 10F / 32F, light, overlay);
            }
        }

        // Gold crown collar capping the shaft & canopy apex (y: 1.24 .. 1.31)
        drawBox(parts, pose, 0.056F, 1.240F, 1.310F, 17F / 32F, 0F, 22F / 32F, 3F / 32F, light, overlay);

        // Aquamarine crystal tip seated cleanly ABOVE the gold crown (y: 1.31 .. 1.48, zero clipping!)
        drawCrystalTip(parts, pose, 1.310F, 1.480F, 0.044F, 25F / 32F, 0F, 31F / 32F, 15F / 32F, overlay);

        // === 2. Animated 12-frame outer & inner octagonal cone canopy ===
        var canopy = buffers.getBuffer(CANOPY_RENDER_TYPE);
        float v0 = frame / (float) CANOPY_FRAMES;
        float v1 = (frame + 1) / (float) CANOPY_FRAMES;

        // Outer sapphire starry canopy with gold skirt rim (world-lit)
        drawAnimatedCanopy(canopy, pose, canopyTopY, 0.048F, rimY, rimRadius, v0, v1, false, light, overlay);

        // Inner full-bright starry night sky canopy (offset slightly inward/downward so zero z-fighting)
        drawAnimatedCanopy(canopy, pose, canopyTopY - 0.009F, 0.044F, rimY - 0.005F,
                Math.max(0.05F, rimRadius - 0.006F), v0, v1, true, LightTexture.FULL_BRIGHT, overlay);

        poses.popPose();
    }

    private static float resolveOpenProgress(ItemStack stack, float partialTick) {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null) return 0F;
        var local = client.player;
        if (local != null && local.getMainHandItem() == stack) {
            return RainySeasonInputHandler.localOpenProgress(partialTick);
        }
        for (Player player : level.players()) {
            if (player.getMainHandItem() == stack && RainySeasonEffects.isUmbrellaOpen(player.getId())) {
                return 1F;
            }
            if (player.isUsingItem() && player.getUseItem() == stack) {
                float raw = Mth.clamp((player.getTicksUsingItem() + partialTick) / RainySeasonCombat.OPEN_TICKS, 0F, 1F);
                return 1F - (1F - raw) * (1F - raw);
            }
        }
        return 0F;
    }

    /**
     * Renders the 8 octagonal cone facets as true non-degenerate trapezoids (capping cleanly into the gold crown)
     * to prevent GPU degenerate-quad UV shearing and preserve crisp Minecraft pixel art across all 12 frames.
     */
    private static void drawAnimatedCanopy(VertexConsumer vc, PoseStack.Pose pose,
                                           float topY, float topR, float rimY, float rimR,
                                           float v0, float v1, boolean inward, int light, int overlay) {
        float dy = topY - rimY;
        float baseUOffset = inward ? 0.50F : 0.00F;
        for (int i = 0; i < SIDES; i++) {
            int next = (i + 1) % SIDES;
            float tx0 = COS[i] * topR;
            float tz0 = SIN[i] * topR;
            float tx1 = COS[next] * topR;
            float tz1 = SIN[next] * topR;

            float bx0 = COS[i] * rimR;
            float bz0 = SIN[i] * rimR;
            float bx1 = COS[next] * rimR;
            float bz1 = SIN[next] * rimR;

            // Alternate between panel A/B and horizontal mirror so adjacent facets show non-repeating stars.
            float panelU0 = baseUOffset + ((i & 1) == 0 ? 0.0F : 0.25F);
            float panelU1 = panelU0 + 0.25F;
            boolean flip = ((i >> 1) & 1) == 1;
            float uBot0 = flip ? panelU1 : panelU0;
            float uBot1 = flip ? panelU0 : panelU1;
            float uMid = (panelU0 + panelU1) * 0.5F;
            float topHalfU = 0.045F;
            float uTop0 = flip ? (uMid + topHalfU) : (uMid - topHalfU);
            float uTop1 = flip ? (uMid - topHalfU) : (uMid + topHalfU);

            float mx = (bx0 + bx1) * 0.5F;
            float mz = (bz0 + bz1) * 0.5F;
            float horiz = Mth.sqrt(mx * mx + mz * mz);
            float slopeX = horiz - topR * 0.9239F;
            float len = Mth.sqrt(slopeX * slopeX + dy * dy);
            float nx = len > 1.0E-4F ? (mx / Math.max(horiz, 1.0E-4F)) * (dy / len) : 0F;
            float ny = len > 1.0E-4F ? slopeX / len : 1F;
            float nz = len > 1.0E-4F ? (mz / Math.max(horiz, 1.0E-4F)) * (dy / len) : 0F;

            if (inward) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
                putVertex(vc, pose, tx1, topY, tz1, uTop1, v0, nx, ny, nz, light, overlay);
                putVertex(vc, pose, tx0, topY, tz0, uTop0, v0, nx, ny, nz, light, overlay);
                putVertex(vc, pose, bx0, rimY, bz0, uBot0, v1, nx, ny, nz, light, overlay);
                putVertex(vc, pose, bx1, rimY, bz1, uBot1, v1, nx, ny, nz, light, overlay);
            } else {
                putVertex(vc, pose, tx0, topY, tz0, uTop0, v0, nx, ny, nz, light, overlay);
                putVertex(vc, pose, tx1, topY, tz1, uTop1, v0, nx, ny, nz, light, overlay);
                putVertex(vc, pose, bx1, rimY, bz1, uBot1, v1, nx, ny, nz, light, overlay);
                putVertex(vc, pose, bx0, rimY, bz0, uBot0, v1, nx, ny, nz, light, overlay);
            }
        }
    }

    /** Crisp 6-face Minecraft cuboid centered on X/Z = 0, matching vanilla pixel-art rods and fittings. */
    private static void drawBox(VertexConsumer vc, PoseStack.Pose pose, float half, float y0, float y1,
                                float u0, float v0, float u1, float v1, int light, int overlay) {
        // +Z (South)
        putVertex(vc, pose, -half, y1, half, u0, v0, 0F, 0F, 1F, light, overlay);
        putVertex(vc, pose, -half, y0, half, u0, v1, 0F, 0F, 1F, light, overlay);
        putVertex(vc, pose, half, y0, half, u1, v1, 0F, 0F, 1F, light, overlay);
        putVertex(vc, pose, half, y1, half, u1, v0, 0F, 0F, 1F, light, overlay);
        // -Z (North)
        putVertex(vc, pose, half, y1, -half, u0, v0, 0F, 0F, -1F, light, overlay);
        putVertex(vc, pose, half, y0, -half, u0, v1, 0F, 0F, -1F, light, overlay);
        putVertex(vc, pose, -half, y0, -half, u1, v1, 0F, 0F, -1F, light, overlay);
        putVertex(vc, pose, -half, y1, -half, u1, v0, 0F, 0F, -1F, light, overlay);
        // +X (East)
        putVertex(vc, pose, half, y1, half, u0, v0, 1F, 0F, 0F, light, overlay);
        putVertex(vc, pose, half, y0, half, u0, v1, 1F, 0F, 0F, light, overlay);
        putVertex(vc, pose, half, y0, -half, u1, v1, 1F, 0F, 0F, light, overlay);
        putVertex(vc, pose, half, y1, -half, u1, v0, 1F, 0F, 0F, light, overlay);
        // -X (West)
        putVertex(vc, pose, -half, y1, -half, u0, v0, -1F, 0F, 0F, light, overlay);
        putVertex(vc, pose, -half, y0, -half, u0, v1, -1F, 0F, 0F, light, overlay);
        putVertex(vc, pose, -half, y0, half, u1, v1, -1F, 0F, 0F, light, overlay);
        putVertex(vc, pose, -half, y1, half, u1, v0, -1F, 0F, 0F, light, overlay);
        // +Y (Top cap)
        putVertex(vc, pose, -half, y1, -half, u0, v0, 0F, 1F, 0F, light, overlay);
        putVertex(vc, pose, -half, y1, half, u0, v0 + (u1 - u0), 0F, 1F, 0F, light, overlay);
        putVertex(vc, pose, half, y1, half, u1, v0 + (u1 - u0), 0F, 1F, 0F, light, overlay);
        putVertex(vc, pose, half, y1, -half, u1, v0, 0F, 1F, 0F, light, overlay);
        // -Y (Bottom cap)
        putVertex(vc, pose, -half, y0, half, u0, v0, 0F, -1F, 0F, light, overlay);
        putVertex(vc, pose, -half, y0, -half, u0, v0 + (u1 - u0), 0F, -1F, 0F, light, overlay);
        putVertex(vc, pose, half, y0, -half, u1, v0 + (u1 - u0), 0F, -1F, 0F, light, overlay);
        putVertex(vc, pose, half, y0, half, u1, v0, 0F, -1F, 0F, light, overlay);
    }

    private static void drawRibBar(VertexConsumer vc, PoseStack.Pose pose,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float halfWidth, float u0, float v0, float u1, float v1, int light, int overlay) {
        float dx = x1 - x0;
        float dz = z1 - z0;
        float hLen = Mth.sqrt(dx * dx + dz * dz);
        float nx = hLen > 1.0E-4F ? -dz / hLen : 1F;
        float nz = hLen > 1.0E-4F ? dx / hLen : 0F;
        float px = nx * halfWidth;
        float pz = nz * halfWidth;
        putVertex(vc, pose, x0 - px, y0, z0 - pz, u0, v1, 0F, 1F, 0F, light, overlay);
        putVertex(vc, pose, x0 + px, y0, z0 + pz, u1, v1, 0F, 1F, 0F, light, overlay);
        putVertex(vc, pose, x1 + px, y1, z1 + pz, u1, v0, 0F, 1F, 0F, light, overlay);
        putVertex(vc, pose, x1 - px, y1, z1 - pz, u0, v0, 0F, 1F, 0F, light, overlay);

        putVertex(vc, pose, x0, y0 - halfWidth, z0, u0, v1, nx, 0F, nz, light, overlay);
        putVertex(vc, pose, x0, y0 + halfWidth, z0, u1, v1, nx, 0F, nz, light, overlay);
        putVertex(vc, pose, x1, y1 + halfWidth, z1, u1, v0, nx, 0F, nz, light, overlay);
        putVertex(vc, pose, x1, y1 - halfWidth, z1, u0, v0, nx, 0F, nz, light, overlay);
    }

    /** Crisp aquamarine octahedron crystal seated strictly above the gold crown collar (baseY < midY < tipY). */
    private static void drawCrystalTip(VertexConsumer vc, PoseStack.Pose pose, float baseY, float tipY, float r,
                                       float u0, float v0, float u1, float v1, int overlay) {
        float midY = Mth.lerp(0.36F, baseY, tipY);
        float uMid = (u0 + u1) * 0.5F;
        float vMid = Mth.lerp(0.55F, v0, v1);
        for (int i = 0; i < 4; i++) {
            float[] c0 = CRYSTAL_CORNERS[i];
            float[] c1 = CRYSTAL_CORNERS[(i + 1) & 3];
            float c0x = c0[0] * r, c0z = c0[1] * r;
            float c1x = c1[0] * r, c1z = c1[1] * r;
            float mx = (c0[0] + c1[0]) * 0.5F;
            float mz = (c0[1] + c1[1]) * 0.5F;
            float mLen = Mth.sqrt(mx * mx + mz * mz);
            float nx = mx / mLen * 0.707F;
            float nz = mz / mLen * 0.707F;

            // Upper spire (tipY down to midY)
            putVertex(vc, pose, 0F, tipY, 0F, uMid, v0, nx, 0.707F, nz, LightTexture.FULL_BRIGHT, overlay);
            putVertex(vc, pose, 0F, tipY, 0F, uMid, v0, nx, 0.707F, nz, LightTexture.FULL_BRIGHT, overlay);
            putVertex(vc, pose, c0x, midY, c0z, u0, vMid, nx, 0.707F, nz, LightTexture.FULL_BRIGHT, overlay);
            putVertex(vc, pose, c1x, midY, c1z, u1, vMid, nx, 0.707F, nz, LightTexture.FULL_BRIGHT, overlay);

            // Lower facet (midY down to baseY seated on top of gold crown)
            putVertex(vc, pose, 0F, baseY, 0F, uMid, v1, nx, -0.707F, nz, LightTexture.FULL_BRIGHT, overlay);
            putVertex(vc, pose, 0F, baseY, 0F, uMid, v1, nx, -0.707F, nz, LightTexture.FULL_BRIGHT, overlay);
            putVertex(vc, pose, c1x, midY, c1z, u1, vMid, nx, -0.707F, nz, LightTexture.FULL_BRIGHT, overlay);
            putVertex(vc, pose, c0x, midY, c0z, u0, vMid, nx, -0.707F, nz, LightTexture.FULL_BRIGHT, overlay);
        }
    }

    private static void putVertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z,
                                  float u, float v, float nx, float ny, float nz, int light, int overlay) {
        vc.addVertex(pose, x, y, z)
                .setColor(0xFFFFFFFF)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
