package com.fly.astraladdon.client.render.entity;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BladeEffects;
import com.fly.astraladdon.client.lib.CustomModelsAA;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.recipe.attunement.BladeAttunementRecipe;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.WeakHashMap;

public final class AstralBladeRenderer extends EntityRenderer<AstralBladeEntity> {

    public static final RenderType GLOW = RenderType.entityTranslucentEmissive(TextureAtlas.LOCATION_BLOCKS, false);
    private static final RenderType LUCERNA_PHASE = RenderType.create(AstralAddon.key("lucerna_blade_phase").toString(),
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 2048, false, true,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getRendertypeEntityTranslucentEmissiveShader))
                    .blockAtlasTexture().enableOverlay().disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ALPHA).build());
    private static final RandomSource QUAD_RANDOM = RandomSource.create(0);
    private static final Quaternionf SCRATCH_ROT = new Quaternionf();
    private static final Quaternionf IDENTITY_ROT = new Quaternionf();
    private final ModelManager models;
    private final Map<AstralBladeEntity, Occlusion> occlusionByBlade = new WeakHashMap<>();

    public AstralBladeRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getModelManager();
    }

    @Override
    public void render(AstralBladeEntity blade, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int packedLight) {
        float time = blade.tickCount + partialTick;
        var ritual = blade.activeAttunement();
        poses.pushPose();
        if (ritual != null) {
            ritualPose(poses, blade, ritual, partialTick, time);
        } else if (blade.isRecalled()) {
            poses.mulPose(Axis.YP.rotationDegrees(-yaw));
            poses.mulPose(Axis.XP.rotationDegrees(blade.getViewXRot(partialTick)));
            poses.mulPose(Axis.ZP.rotationDegrees(-15.0F));
        } else if (blade.isEcho()) {
            poses.mulPose(Axis.YP.rotationDegrees(-blade.getViewYRot(partialTick)));
            poses.mulPose(Axis.XP.rotationDegrees(90.0F + blade.getViewXRot(partialTick)));
            poses.mulPose(Axis.YP.rotationDegrees(6.0F * Mth.sin(time * 0.3F)));
        } else if (blade.isStriking()) {
            strikePose(poses, blade.getViewVector(partialTick), time);
        } else {
            Vec3 travel = blade.position().subtract(blade.getPosition(0.0F));
            double headingScale = 1.0 / Math.max(travel.horizontalDistance(), 0.12);
            double forwardX = travel.x * headingScale;
            double forwardZ = travel.z * headingScale;
            double lean = Math.tan(0.59F + 0.46F * Mth.sin(time * 0.08F));
            double bank = 0.22F * Mth.sin(time * 0.11F + 0.7F);
            Vec3 tip = new Vec3(forwardX * lean - forwardZ * bank, 1.0,
                    forwardZ * lean + forwardX * bank).normalize();
            poses.mulPose(SCRATCH_ROT.rotationTo(0.0F, 1.0F, 0.0F,
                    (float) tip.x, (float) tip.y, (float) tip.z));
            poses.mulPose(Axis.YP.rotationDegrees(time * 2.4F + 16.0F * Mth.sin(time * 0.09F)));
        }

        swordPose(poses);
        BakedModel glowModel = models.getModel(CustomModelsAA.ASTRAL_BLADE_GLOW);
        if (ritual == null && blade.hasVisualAttunement(BladeAttunement.LUCERNA) && isOccluded(blade)) {
            float opacity = blade.isEcho() ? 0.43F : 0.63F;
            draw(poses, buffers, glowModel, LUCERNA_PHASE, BladeEffects.rgb(BladeAttunement.LUCERNA), opacity);
            poses.popPose();
            super.render(blade, yaw, partialTick, poses, buffers, packedLight);
            return;
        }

        boolean echo = blade.isEcho();
        draw(poses, buffers, models.getModel(CustomModelsAA.ASTRAL_BLADE),
                echo ? Sheets.translucentCullBlockSheet() : Sheets.cutoutBlockSheet(),
                0xFFFFFF, echo ? 0.45F : 1.0F);
        if (echo) {
            glow(poses, buffers, glowModel, BladeEffects.rgb(BladeAttunement.PELOTRIO), 0.53F, 1.03F);
        }
        if (ritual != null) {
            float progress = ritual.progress(partialTick);
            float strength = progress * (0.66F + 0.09F * Mth.sin(time * 0.19F)) + 0.20F * progress * progress;
            glow(poses, buffers, glowModel, ritual.getConstellation().getConstellationColor().getColor() & 0xFFFFFF,
                    strength, 1.055F);
        } else if (blade.hasVisualAttunement(BladeAttunement.DISCIDIA)) {
            float intensity = blade.isStriking() ? 0.84F : 0.26F;
            glow(poses, buffers, models.getModel(CustomModelsAA.ASTRAL_BLADE_EDGE),
                    BladeEffects.rgb(BladeAttunement.DISCIDIA), echo ? intensity * 0.7F : intensity, 1.055F);
        }
        float ward = blade.wardFlash(partialTick);
        if (ward > 0) {
            glow(poses, buffers, glowModel, 0xFFDC67, ward * 0.65F, 1.10F);
        }
        float leech = blade.leechFlash(partialTick);
        if (leech > 0) {
            glow(poses, buffers, glowModel, 0x67FF82, leech * 0.65F, 1.10F);
        }
        poses.popPose();
        super.render(blade, yaw, partialTick, poses, buffers, packedLight);
    }

    public static void drawAfterimage(PoseStack poses, VertexConsumer vertices, BakedModel glowModel,
                                      float red, float green, float blue, Vec3 look, float time, float alpha) {
        strikePose(poses, look, time);
        swordPose(poses);
        drawQuads(poses, vertices, glowModel, red, green, blue, alpha);
    }

    private static void strikePose(PoseStack poses, Vec3 look, float time) {
        poses.mulPose(SCRATCH_ROT.rotationTo(0.0F, 1.0F, 0.0F, (float) look.x, (float) look.y, (float) look.z));
        poses.mulPose(Axis.YP.rotationDegrees(time * 9.0F));
    }

    private static void ritualPose(PoseStack poses, AstralBladeEntity blade, BladeAttunementRecipe.Active ritual,
                                   float partialTick, float time) {
        float rt = ritual.ritualTime(partialTick);
        var altarPos = blade.attunementAltar();
        if (altarPos != null && rt < BladeAttunementRecipe.Active.SETTLE_END) {
            Vec3 tangent = ritual.bladeTangent(altarPos, rt);
            Vec3 flightTip = tangent.scale(0.82).add(0.0, 0.58, 0.0).normalize();
            SCRATCH_ROT.rotationTo(0.0F, 1.0F, 0.0F,
                    (float) flightTip.x, (float) flightTip.y, (float) flightTip.z);
            if (rt > BladeAttunementRecipe.Active.ORBIT_END) {
                float v = (rt - BladeAttunementRecipe.Active.ORBIT_END)
                        / (BladeAttunementRecipe.Active.SETTLE_END - BladeAttunementRecipe.Active.ORBIT_END);
                float vs = v * v * (3.0F - 2.0F * v);
                SCRATCH_ROT.slerp(IDENTITY_ROT, vs);
            }
            poses.mulPose(SCRATCH_ROT);
            poses.mulPose(Axis.YP.rotationDegrees(time * 3.0F));
        } else {
            float w = Math.clamp((rt - BladeAttunementRecipe.Active.SETTLE_END)
                    / (float) (BladeAttunementRecipe.Active.DURATION - BladeAttunementRecipe.Active.SETTLE_END), 0F, 1F);
            poses.mulPose(Axis.YP.rotationDegrees(time * 3.0F + w * w * 240.0F));
        }
    }

    private static void swordPose(PoseStack poses) {
        // The diagonal sprite points along local +Y after this rotation.
        poses.mulPose(Axis.ZP.rotationDegrees(45.0F));
        poses.scale(0.5F, 0.5F, 0.5F);
        poses.translate(-0.5F, -0.5F, -0.5F);
    }

    private boolean isOccluded(AstralBladeEntity blade) {
        var viewer = Minecraft.getInstance().player;
        if (viewer == null || viewer.level() != blade.level()) return false;

        // The line from the player's eye to the blade is sampled once per client tick.
        int tick = viewer.tickCount;
        Occlusion cached = occlusionByBlade.get(blade);
        if (cached != null && cached.tick() == tick) return cached.blocked();

        boolean blocked = viewer.level().clip(new ClipContext(viewer.getEyePosition(), blade.position(),
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer)).getType() == HitResult.Type.BLOCK;
        occlusionByBlade.put(blade, new Occlusion(tick, blocked));
        return blocked;
    }

    private record Occlusion(int tick, boolean blocked) {}

    private static void glow(PoseStack poses, MultiBufferSource buffers, BakedModel model, int rgb, float alpha, float scale) {
        poses.pushPose();
        poses.translate(0.5F, 0.5F, 0.5F);
        poses.scale(scale, scale, scale);
        poses.translate(-0.5F, -0.5F, -0.5F);
        draw(poses, buffers, model, GLOW, rgb, alpha);
        poses.popPose();
    }

    private static void draw(PoseStack poses, MultiBufferSource buffers, BakedModel model, RenderType type, int rgb, float alpha) {
        drawQuads(poses, buffers.getBuffer(type), model,
                FastColor.ARGB32.red(rgb) / 255.0F,
                FastColor.ARGB32.green(rgb) / 255.0F,
                FastColor.ARGB32.blue(rgb) / 255.0F,
                alpha);
    }

    private static void drawQuads(PoseStack poses, VertexConsumer vertices, BakedModel model,
                                  float red, float green, float blue, float alpha) {
        QUAD_RANDOM.setSeed(0);
        for (BakedQuad quad : model.getQuads(null, null, QUAD_RANDOM)) {
            vertices.putBulkData(poses.last(), quad, red, green, blue, alpha, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(AstralBladeEntity blade) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
