package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.DimmedStarItemEntity;
import com.fly.astraladdon.common.item.GuidingStarItem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import hellfirepvp.astralsorcery.client.ClientProxy;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.lib.TexturesAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.client.util.RenderConstellationUtil;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.List;
import java.util.Map;

/**
 * Clean, orb-free renderer for {@link DimmedStarItemEntity}:
 * <ul>
 *   <li>Stage 1 (微光): orbits all 14 crisp native Astral Lumen icons ({@link TexturesAS#ATLAS_LUMEN}),
 *       lighting up smoothly in authentic Lumen colors and emitting soft rising Astral particles,
 *       then spiraling into the core during the 14-Lumen convergence ceremony.</li>
 *   <li>Stage 2 (清辉): orbits the 5 Bright Constellation star-charts ({@link RenderConstellationUtil#drawConstellationInWorld}),
 *       illuminating one by one in authentic constellation colors with soft rising particles, then
 *       expanding and spiraling inward during the Guiding Star awakening ceremony.</li>
 * </ul>
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class DimmedStarEntityRenderer extends ItemEntityRenderer {

    private static final RenderType LUMEN_ICON = RenderType.create(
            AstralAddon.key("dimmed_star_lumen_icon").toString(),
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(TexturesAS.ATLAS_LUMEN)
                    .blend(Blending.DEFAULT)
                    .disableDepthMask()
                    .disableCull()
                    .build());

    public DimmedStarEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(LUMEN_ICON);
    }

    @Override
    public void render(ItemEntity rawEntity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        super.render(rawEntity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        if (!(rawEntity instanceof DimmedStarItemEntity star)) return;

        ItemStack stack = star.getItem();
        if (stack.isEmpty()) return;
        int stage = GuidingStarItem.getStage(stack);
        int ceremony = star.getCeremonyKind();
        float ceremonyAge = star.getClientCeremonyAge(partialTick);

        float time = star.tickCount + partialTick;
        long clientTick = ClientProxy.getClientTick();
        Quaternionf camRot = Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation();

        if (stage == GuidingStarItem.STAGE_GLIMMER
                || (ceremony == DimmedStarItemEntity.CEREMONY_LUMEN_MERGE
                    && ceremonyAge < DimmedStarItemEntity.LUMEN_MERGE_TRANSMUTE_TICK)) {
            float mergeProgress = ceremony == DimmedStarItemEntity.CEREMONY_LUMEN_MERGE
                    ? Mth.clamp(ceremonyAge / (float) DimmedStarItemEntity.LUMEN_MERGE_TRANSMUTE_TICK, 0F, 1F)
                    : 0F;
            poseStack.pushPose();
            poseStack.translate(0.0, 0.42, 0.0);
            renderLumenIcons(poseStack, bufferSource, camRot, stack, time, clientTick, mergeProgress);
            poseStack.popPose();
        } else if (stage == GuidingStarItem.STAGE_LUSTRE
                || (ceremony == DimmedStarItemEntity.CEREMONY_FIVE_STAR_AWAKEN
                    && ceremonyAge < DimmedStarItemEntity.FIVE_STAR_TRANSMUTE_TICK)) {
            float awakenProgress = ceremony == DimmedStarItemEntity.CEREMONY_FIVE_STAR_AWAKEN
                    ? Mth.clamp(ceremonyAge / (float) DimmedStarItemEntity.FIVE_STAR_TRANSMUTE_TICK, 0F, 1F)
                    : 0F;
            poseStack.pushPose();
            poseStack.translate(0.0, 0.42, 0.0);
            renderConstellations(poseStack, bufferSource, camRot, star, time, awakenProgress);
            poseStack.popPose();
        }
    }

    private static void renderLumenIcons(PoseStack poseStack, MultiBufferSource buffers, Quaternionf camRot,
                                         ItemStack stack, float time, long clientTick, float mergeProgress) {
        Map<ResourceLocation, Integer> absorbed = GuidingStarItem.getAbsorbedLumens(stack);
        List<LumenAS.DeferredLumen<?>> lumens = GuidingStarItem.REQUIRED_LUMENS;
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(TexturesAS.ATLAS_LUMEN);
        int n = lumens.size();

        VertexConsumer iconVc = buffers.getBuffer(LUMEN_ICON);
        float mergeFade = mergeProgress > 0.85F ? 1F - (mergeProgress - 0.85F) / 0.15F : 1F;

        for (int i = 0; i < n; i++) {
            LumenAS.DeferredLumen<?> holder = lumens.get(i);
            int amt = mergeProgress > 0F ? DimmedStarItemEntity.LUMEN_COST_PER_TYPE
                    : Math.max(0, absorbed.getOrDefault(holder.getId(), 0));
            float fill = Mth.clamp(amt / (float) DimmedStarItemEntity.LUMEN_COST_PER_TYPE, 0F, 1F);
            float[] pos = lumenOrbitOffset(i, n, time, mergeProgress);

            TextureAtlasSprite sprite = atlas.getSprite(holder.getId());
            int rgb = fill > 0F ? brightenRgb(holder.get().getColor(clientTick).getColor() & 0xFFFFFF, 0.25F) : 0x6F7785;
            float iconHalf = (fill > 0F ? (0.088F + fill * 0.032F) : 0.072F) * (1F - mergeProgress * 0.42F);
            float alpha = (fill > 0F ? (0.70F + fill * 0.30F) : 0.36F) * mergeFade;

            drawTexturedBillboard(poseStack, iconVc, camRot, pos[0], pos[1], pos[2],
                    iconHalf, sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1(), rgb, alpha);
        }
    }

    private static void renderConstellations(PoseStack poseStack, MultiBufferSource buffers, Quaternionf camRot,
                                             DimmedStarItemEntity star, float time, float awakenProgress) {
        int n = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.size();
        float mergeFade = awakenProgress > 0.86F ? 1F - (awakenProgress - 0.86F) / 0.14F : 1F;

        for (int i = 0; i < n; i++) {
            BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(i).get();
            boolean lit = awakenProgress > 0F || star.isConstellationLit(i);
            float[] pos = constellationOrbitOffset(i, n, time, awakenProgress);

            poseStack.pushPose();
            poseStack.translate(pos[0], pos[1], pos[2]);
            poseStack.mulPose(camRot);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));

            ColorWrapper color = lit ? cst.getConstellationColor().brighter() : ColorWrapper.opaque(0x6B7280);
            float alpha = (lit ? (0.90F + 0.10F * Mth.sin(time * 0.18F + i)) : 0.40F) * mergeFade;
            float chartScale = (lit ? 0.44F : 0.33F) * (1F - awakenProgress * 0.45F);
            RenderConstellationUtil.drawConstellationInWorld(color, cst, poseStack, buffers,
                    new Vector3(0, 0, 0), chartScale, lit ? 2.5F : 1.7F, alpha);
            poseStack.popPose();
        }
    }

    /** Spawns subtle upward-drifting matching-color Astral particles from lit Lumen icons & Constellation patterns. */
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) return;

        var rng = level.random;
        long clientTick = ClientProxy.getClientTick();
        List<DimmedStarItemEntity> nearby = level.getEntitiesOfClass(
                DimmedStarItemEntity.class,
                mc.player.getBoundingBox().inflate(24.0),
                e -> e.isAlive() && !e.getItem().isEmpty() && !GuidingStarItem.isAwakened(e.getItem()));

        for (DimmedStarItemEntity star : nearby) {
            ItemStack stack = star.getItem();
            int stage = GuidingStarItem.getStage(stack);
            int ceremony = star.getCeremonyKind();
            if (ceremony != DimmedStarItemEntity.CEREMONY_NONE) continue;

            float time = star.tickCount;
            double cx = star.getX();
            double cy = star.getY() + 0.42;
            double cz = star.getZ();

            if (stage == GuidingStarItem.STAGE_GLIMMER) {
                Map<ResourceLocation, Integer> absorbed = GuidingStarItem.getAbsorbedLumens(stack);
                List<LumenAS.DeferredLumen<?>> lumens = GuidingStarItem.REQUIRED_LUMENS;
                int n = lumens.size();
                for (int i = 0; i < n; i++) {
                    LumenAS.DeferredLumen<?> holder = lumens.get(i);
                    int amt = Math.max(0, absorbed.getOrDefault(holder.getId(), 0));
                    if (amt <= 0) continue;
                    float fill = Mth.clamp(amt / (float) DimmedStarItemEntity.LUMEN_COST_PER_TYPE, 0F, 1F);
                    if (rng.nextFloat() >= (0.07F + fill * 0.11F)) continue;

                    float[] off = lumenOrbitOffset(i, n, time, 0F);
                    ColorWrapper col = holder.get().getColor(clientTick);
                    EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                            .spawn(new Vector3(
                                    cx + off[0] + (rng.nextDouble() - 0.5) * 0.08,
                                    cy + off[1] + 0.04,
                                    cz + off[2] + (rng.nextDouble() - 0.5) * 0.08))
                            .setScale(0.09F + rng.nextFloat() * 0.06F)
                            .setAlpha(0.72F + fill * 0.22F)
                            .color(FXColorFunction.constant(col))
                            .alpha(FXAlphaFunction.FADE_OUT)
                            .setMotion(new Vector3(
                                    (rng.nextDouble() - 0.5) * 0.006,
                                    0.016 + rng.nextDouble() * 0.014,
                                    (rng.nextDouble() - 0.5) * 0.006))
                            .setMaxAge(16 + rng.nextInt(12));
                }
            } else if (stage == GuidingStarItem.STAGE_LUSTRE) {
                int n = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.size();
                for (int i = 0; i < n; i++) {
                    if (!star.isConstellationLit(i)) continue;
                    if (rng.nextFloat() >= 0.28F) continue;

                    BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(i).get();
                    float[] off = constellationOrbitOffset(i, n, time, 0F);
                    ColorWrapper col = cst.getConstellationColor().brighter();
                    EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                            .spawn(new Vector3(
                                    cx + off[0] + (rng.nextDouble() - 0.5) * 0.16,
                                    cy + off[1] + 0.06,
                                    cz + off[2] + (rng.nextDouble() - 0.5) * 0.16))
                            .setScale(0.11F + rng.nextFloat() * 0.08F)
                            .setAlpha(0.84F)
                            .color(FXColorFunction.constant(col))
                            .alpha(FXAlphaFunction.FADE_OUT)
                            .setMotion(new Vector3(
                                    (rng.nextDouble() - 0.5) * 0.008,
                                    0.020 + rng.nextDouble() * 0.018,
                                    (rng.nextDouble() - 0.5) * 0.008))
                            .setMaxAge(18 + rng.nextInt(14));
                }
            }
        }
    }

    public static float[] lumenOrbitOffset(int index, int count, float time, float mergeProgress) {
        float smooth = mergeProgress * mergeProgress * (3F - 2F * mergeProgress);
        float radius = Mth.lerp(smooth, 0.85F, 0.06F);
        float extraSpin = smooth * smooth * 10.5F;
        float ang = (index / (float) count) * Mth.TWO_PI + time * 0.020F + extraSpin;
        float staggerY = ((index & 1) == 0 ? 0.09F : -0.07F) * (1F - smooth);
        float oy = staggerY + Mth.sin(time * 0.065F + index * 0.72F) * 0.045F * (1F - smooth);
        return new float[]{Mth.cos(ang) * radius, oy, Mth.sin(ang) * radius};
    }

    public static float[] constellationOrbitOffset(int index, int count, float time, float awakenProgress) {
        // First gently swell outward to 1.35 during [0..0.30], then spiral rapidly inward to 0.05 during [0.30..1.0]
        float radius;
        if (awakenProgress <= 0F) {
            radius = 0.92F;
        } else if (awakenProgress < 0.30F) {
            float u = awakenProgress / 0.30F;
            radius = Mth.lerp(u * (2F - u), 0.92F, 1.35F);
        } else {
            float u = (awakenProgress - 0.30F) / 0.70F;
            radius = Mth.lerp(u * u, 1.35F, 0.05F);
        }
        float extraSpin = awakenProgress * awakenProgress * 14.0F;
        float ang = (index / (float) count) * Mth.TWO_PI + time * 0.026F + extraSpin;
        float oy = 0.06F * (1F - awakenProgress) + Mth.sin(time * 0.075F + index * 1.25F) * 0.065F * (1F - awakenProgress);
        return new float[]{Mth.cos(ang) * radius, oy, Mth.sin(ang) * radius};
    }

    private static void drawTexturedBillboard(PoseStack poseStack, VertexConsumer vc, Quaternionf camRot,
                                              float x, float y, float z, float halfSize,
                                              float u0, float v0, float u1, float v1, int rgb, float alpha) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        poseStack.mulPose(camRot);

        Matrix4f mat = poseStack.last().pose();
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int a = Math.round(Mth.clamp(alpha, 0F, 1F) * 255F);

        vc.addVertex(mat, -halfSize, -halfSize, 0F).setUv(u0, v1).setColor(r, g, b, a);
        vc.addVertex(mat, halfSize, -halfSize, 0F).setUv(u1, v1).setColor(r, g, b, a);
        vc.addVertex(mat, halfSize, halfSize, 0F).setUv(u1, v0).setColor(r, g, b, a);
        vc.addVertex(mat, -halfSize, halfSize, 0F).setUv(u0, v0).setColor(r, g, b, a);

        poseStack.popPose();
    }

    private static int brightenRgb(int rgb, float amount) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        r = Math.min(255, Math.round(r + (255 - r) * amount));
        g = Math.min(255, Math.round(g + (255 - g) * amount));
        b = Math.min(255, Math.round(b + (255 - b) * amount));
        return (r << 16) | (g << 8) | b;
    }
}
