package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.LibraEffects;
import com.fly.astraladdon.client.event.handler.LibraInputHandler;
import com.fly.astraladdon.common.lib.ConstellationsAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

import java.util.HashMap;
import java.util.Map;

/**
 * Custom 3D balance renderer for Libra in first-person, ground, and third-person overhead views.
 */
public class LibraItemRenderer extends BlockEntityWithoutLevelRenderer {

    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {

        private LibraItemRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (this.renderer == null) {
                this.renderer = new LibraItemRenderer(Minecraft.getInstance());
            }
            return this.renderer;
        }

        @Override
        public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
            return null;
        }

        @Override
        public boolean applyForgeHandTransform(PoseStack poseStack, LocalPlayer player, HumanoidArm arm,
                                               ItemStack itemInHand, float partialTick, float equipProcess,
                                               float swingProcess) {
            boolean mainArm = arm == player.getMainArm();
            float rawChannel = mainArm ? LibraInputHandler.chargeProgress(partialTick) : 0F;
            float channel = rawChannel * rawChannel * (3F - 2F * rawChannel);
            boolean usingNow = mainArm && LibraInputHandler.channeling(player);
            float useAge = usingNow ? player.getTicksUsingItem() + partialTick : 0F;
            float leftFlash = mainArm ? LibraInputHandler.leftStarFlash(partialTick) : 0F;
            float verdictFlash = mainArm ? LibraInputHandler.verdictFlash(partialTick) : 0F;

            // Cancel view bobbing so the floating balance stays steady in the corner of the screen.
            Minecraft client = Minecraft.getInstance();
            if (client.options.bobView().get()) {
                float walkDelta = player.walkDist - player.walkDistO;
                float walkPos = -(player.walkDist + walkDelta * partialTick);
                float bob = Mth.lerp(partialTick, player.oBob, player.bob);
                poseStack.mulPose(Axis.XP.rotationDegrees(-Math.abs(Mth.cos(walkPos * Mth.PI - 0.2F) * bob) * 5.0F));
                poseStack.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(walkPos * Mth.PI) * bob * 3.0F));
                poseStack.translate(-Mth.sin(walkPos * Mth.PI) * bob * 0.5F,
                        Math.abs(Mth.cos(walkPos * Mth.PI) * bob), 0F);
            }

            float handSign = arm == HumanoidArm.RIGHT ? 1F : -1F;
            float x = handSign * Mth.lerp(channel, 0.72F, 0.62F);
            float y = Mth.lerp(channel, -0.42F, -0.18F) - equipProcess * 0.45F;
            float z = Mth.lerp(channel, -0.95F, -0.98F);

            y += leftFlash * 0.014F + verdictFlash * 0.036F;
            z += verdictFlash * 0.025F;

            if (usingNow && rawChannel > 0.55F) {
                float tremor = Mth.clamp((rawChannel - 0.55F) / 0.45F, 0F, 1F) * 0.0028F;
                x += Mth.sin(useAge * 2.8F) * tremor;
                y += Mth.cos(useAge * 3.4F) * tremor;
            }

            poseStack.translate(x, y, z);

            float pitchComp = Mth.clamp(player.getViewXRot(partialTick) * 0.28F, -16F, 16F);
            poseStack.mulPose(Axis.XP.rotationDegrees(pitchComp));
            poseStack.scale(0.68F, 0.68F, 0.68F);
            return true;
        }
    };

    private static final RenderType CORE_SOLID = RenderType.create(
            AstralAddon.key("libra_hand_core").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 8192, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableCull()
                    .blend(Blending.DEFAULT)
                    .build());

    private static final RenderType GLOW_ADDITIVE = RenderType.create(
            AstralAddon.key("libra_hand_glow").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 8192, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ADDITIVE_ALPHA)
                    .build());

    private static final int COLOR_MOON_WHITE = 0xF7FBFF;
    private static final int COLOR_STAR_SILVER = 0xCCE6FF;
    private static final int COLOR_MID_SILVER = 0x8BB2E8;
    private static final int COLOR_DEEP_SILVER = 0x4261A0;
    private static final int COLOR_STAR_GOLD = ConstellationsAA.LIBRA_THEME_COLOR.getColor() & 0xFFFFFF;
    private static final int COLOR_MID_GOLD = 0xD2A046;
    private static final int COLOR_DEEP_GOLD = 0x8A5E1A;
    private static final int COLOR_HOT_GOLD = 0xFFF3C4;

    private static final int BOWL_SIDES = 32;
    private static final float[] BOWL_COS = new float[BOWL_SIDES + 1];
    private static final float[] BOWL_SIN = new float[BOWL_SIDES + 1];
    private static final float[] BOWL_LIGHT = new float[BOWL_SIDES + 1];

    private static final Map<Integer, PoseState> EVOKER_POSES = new HashMap<>();

    static {
        for (int i = 0; i <= BOWL_SIDES; i++) {
            double angle = i * Math.TAU / BOWL_SIDES;
            BOWL_COS[i] = (float) Math.cos(angle);
            BOWL_SIN[i] = (float) Math.sin(angle);
            BOWL_LIGHT[i] = 0.89F + 0.11F * (float) Math.cos(angle - 0.85);
        }
    }

    private LibraItemRenderer(Minecraft client) {
        super(client.getBlockEntityRenderDispatcher(), client.getEntityModels());
    }

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(CORE_SOLID);
        event.registerRenderBuffer(GLOW_ADDITIVE);
    }

    public static void clearPoseStates() {
        EVOKER_POSES.clear();
    }

    public static void tickEvokerPoses(ClientLevel level, long now) {
        Minecraft client = Minecraft.getInstance();
        for (Player player : level.players()) {
            boolean holding = player.isAlive() && !player.isSpectator()
                    && (player.getMainHandItem().is(ItemsAA.LIBRA) || player.getOffhandItem().is(ItemsAA.LIBRA));
            boolean isLocal = player == client.player;
            boolean channeling = holding && player.isUsingItem() && player.getUseItem().is(ItemsAA.LIBRA);

            boolean casting = false;
            if (holding) {
                float leftAge = isLocal
                        ? LibraInputHandler.leftCastAge(0F)
                        : LibraEffects.remoteLeftCastAge(player.getId(), now, 0F);
                float verdictAge = isLocal
                        ? LibraInputHandler.verdictKickAge(0F)
                        : LibraEffects.remoteVerdictAge(player.getId(), now, 0F);
                casting = channeling || leftAge < 8.0F || verdictAge < 6.0F;
            }

            PoseState state = EVOKER_POSES.get(player.getId());
            if (!casting && (state == null || state.blend < 0.004F)) {
                if (state != null) {
                    EVOKER_POSES.remove(player.getId());
                }
                continue;
            }
            if (state == null) {
                state = new PoseState();
                EVOKER_POSES.put(player.getId(), state);
            }
            state.prevBlend = state.blend;
            state.prevWave = state.waveWeight;
            float targetBlend = casting ? 1.0F : 0.0F;
            float targetWave = channeling ? 1.0F : 0.0F;
            state.blend = Mth.lerp(targetBlend > state.blend ? 0.34F : 0.22F, state.blend, targetBlend);
            state.waveWeight = Mth.lerp(0.25F, state.waveWeight, targetWave);
            if (!casting && state.blend < 0.004F) {
                state.blend = 0F;
            }
        }
        EVOKER_POSES.keySet().removeIf(id -> level.getEntity(id) == null);
    }

    public static float evokerCastPoseBlend(Player player) {
        PoseState state = EVOKER_POSES.get(player.getId());
        if (state == null) return 0F;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        return Mth.clamp(Mth.lerp(partial, state.prevBlend, state.blend), 0F, 1F);
    }

    public static float evokerCastWaveWeight(Player player) {
        PoseState state = EVOKER_POSES.get(player.getId());
        if (state == null) return 0F;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        return Mth.clamp(Mth.lerp(partial, state.prevWave, state.waveWeight), 0F, 1F);
    }

    public static void renderWorldFloating(MultiBufferSource.BufferSource buffers, Player player,
                                           Vec3 camPos, float partial, long now) {
        Minecraft client = Minecraft.getInstance();
        boolean isLocal = player == client.player;
        float time = (now % 24000L) + partial;

        float tiltRatio = isLocal ? LibraInputHandler.currentTilt(partial) : 0F;
        float charge = isLocal
                ? LibraInputHandler.chargeProgress(partial)
                : (player.isUsingItem() && player.getUseItem().is(ItemsAA.LIBRA)
                        ? Mth.clamp((player.getTicksUsingItem() + partial) / 20F, 0F, 1F) : 0F);

        float leftAge = isLocal
                ? LibraInputHandler.leftCastAge(partial)
                : LibraEffects.remoteLeftCastAge(player.getId(), now, partial);
        float leftFlash = 0F;
        float leftDip = 0F;
        if (leftAge < LibraInputHandler.LEFT_CAST_TICKS) {
            float progress = leftAge / LibraInputHandler.LEFT_CAST_TICKS;
            leftFlash = leftAge < 1.6F ? leftAge / 1.6F
                    : (1F - (leftAge - 1.6F) / (LibraInputHandler.LEFT_CAST_TICKS - 1.6F));
            leftFlash *= leftFlash;
            leftDip = progress < 0.28F
                    ? -0.055F * Mth.sin((progress / 0.28F) * Mth.PI)
                    : 0.090F * Mth.sin(((progress - 0.28F) / 0.72F) * Mth.PI) * (1F - progress);
        }

        float verdictAge = isLocal
                ? LibraInputHandler.verdictKickAge(partial)
                : LibraEffects.remoteVerdictAge(player.getId(), now, partial);
        float verdictFlash = verdictAge < LibraInputHandler.VERDICT_KICK_TICKS
                ? (1F - verdictAge / LibraInputHandler.VERDICT_KICK_TICKS)
                : 0F;
        verdictFlash *= verdictFlash;

        float snap = isLocal ? LibraInputHandler.snapFlash(partial) : Math.max(leftFlash, verdictFlash);
        float starFlash = Math.max(leftFlash, verdictFlash);
        float extraSpin = isLocal ? LibraInputHandler.channelSpin(partial) : (charge * time * 14.0F);

        float slowOverheadRot = (time * 1.15F + extraSpin) % 360.0F;
        float bob = Mth.sin(time * 0.072F) * 0.032F;
        float chargeEase = charge * charge * (3F - 2F * charge);
        double overheadY = player.getBbHeight() + 0.74 + bob + chargeEase * 0.56 + leftDip + verdictFlash * 0.14;

        Vec3 pos = player.getPosition(partial).add(0.0, overheadY, 0.0).subtract(camPos);

        PoseStack poses = new PoseStack();
        poses.translate(pos.x, pos.y, pos.z);
        poses.mulPose(Axis.YP.rotationDegrees(slowOverheadRot));
        float worldScale = 0.96F + chargeEase * 0.18F + leftFlash * 0.11F + verdictFlash * 0.14F;
        poses.scale(worldScale, worldScale, worldScale);

        renderBalanceGeometry(buffers, poses, time, tiltRatio, charge, snap, starFlash, verdictFlash);
        buffers.endBatch(CORE_SOLID);
        buffers.endBatch(GLOW_ADDITIVE);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses,
                             MultiBufferSource buffers, int light, int overlay) {
        if (context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        float partial = client.getTimer().getGameTimeDeltaPartialTick(true);
        float time = client.level != null ? (client.level.getGameTime() % 24000L) + partial : 0F;

        boolean localHeld = client.player != null
                && (client.player.getMainHandItem() == stack || client.player.getOffhandItem() == stack);
        float tiltRatio = localHeld ? LibraInputHandler.currentTilt(partial) : 0F;
        float charge = localHeld ? LibraInputHandler.chargeProgress(partial) : 0F;
        float spin = localHeld ? LibraInputHandler.channelSpin(partial) : 0F;
        float snap = localHeld ? LibraInputHandler.snapFlash(partial) : 0F;
        float starFlash = localHeld
                ? Math.max(LibraInputHandler.leftStarFlash(partial), LibraInputHandler.verdictFlash(partial))
                : 0F;
        float verdictFlash = localHeld ? LibraInputHandler.verdictFlash(partial) : 0F;

        boolean grounded = context == ItemDisplayContext.GROUND;
        float bob = grounded ? 0F : Mth.sin(time * 0.080F) * 0.014F;
        float scale = 1.0F + charge * 0.12F + verdictFlash * 0.07F;

        poses.pushPose();
        poses.translate(0.5F, (grounded ? 0.61F : 0.62F) + bob, 0.5F);
        poses.scale(scale, scale, scale);
        poses.mulPose(Axis.YP.rotationDegrees(spin));

        renderBalanceGeometry(buffers, poses, time, tiltRatio, charge, snap, starFlash, verdictFlash);
        poses.popPose();
    }

    private static void renderBalanceGeometry(MultiBufferSource buffers, PoseStack poses,
                                              float time, float tiltRatio, float charge, float snap,
                                              float starFlash, float verdictFlash) {
        renderPass(buffers.getBuffer(CORE_SOLID), poses, true, time, tiltRatio, charge, snap, starFlash, verdictFlash);
        renderPass(buffers.getBuffer(GLOW_ADDITIVE), poses, false, time, tiltRatio, charge, snap, starFlash, verdictFlash);
    }

    private static void renderPass(VertexConsumer vertices, PoseStack poses, boolean solidPass,
                                   float time, float tiltRatio, float charge, float snap,
                                   float starFlash, float verdictFlash) {
        float idleSway = Mth.sin(time * 0.060F) * 1.15F * (1F - charge);
        float tiltDegrees = Mth.clamp(tiltRatio * 34.0F, -8F, 40F) + idleSway;

        float fulcrumBoost = Math.max(snap, Math.max(starFlash * 0.65F, verdictFlash));
        float fulcrumSize = 0.054F + fulcrumBoost * 0.026F + charge * 0.016F;
        if (solidPass) {
            drawFourPointStar(vertices, poses.last(), 0F, 0F, 0F, fulcrumSize, COLOR_MOON_WHITE, 1.0F);
        } else {
            drawFourPointStar(vertices, poses.last(), 0F, 0F, 0F, fulcrumSize * 1.95F,
                    FastColor.ARGB32.lerp(verdictFlash * 0.65F, COLOR_STAR_GOLD, COLOR_MOON_WHITE),
                    0.62F + fulcrumBoost * 0.36F);

            float ringStrength = Math.max(charge, verdictFlash);
            if (ringStrength > 0.03F) {
                float ringRadius = 0.12F + charge * 0.24F + verdictFlash * 0.28F;
                float ringAlpha = charge * 0.65F + verdictFlash * 0.85F;
                drawHorizontalGlowRing(vertices, poses.last(), 0F, 0F, 0F,
                        ringRadius - 0.018F, ringRadius + 0.018F, COLOR_STAR_GOLD, ringAlpha * 0.55F);
                drawHorizontalGlowRing(vertices, poses.last(), 0F, 0F, 0F,
                        ringRadius - 0.005F, ringRadius + 0.005F, COLOR_MOON_WHITE, ringAlpha * 0.90F);
            }
        }

        float halfSpan = 0.295F;
        float glowBoost = Mth.clamp(tiltRatio * 0.60F + fulcrumBoost + charge * 0.55F, 0F, 1F);
        int beamGlowColor = FastColor.ARGB32.lerp(glowBoost, COLOR_STAR_GOLD, COLOR_HOT_GOLD);
        if (fulcrumBoost > 0.08F) {
            beamGlowColor = FastColor.ARGB32.lerp(fulcrumBoost * 0.70F, beamGlowColor, COLOR_MOON_WHITE);
        }

        poses.pushPose();
        poses.mulPose(Axis.ZP.rotationDegrees(tiltDegrees));

        if (solidPass) {
            draw3DBeamBar(vertices, poses.last(), -halfSpan, halfSpan, 0.012F,
                    COLOR_STAR_GOLD, COLOR_DEEP_GOLD, COLOR_MOON_WHITE);
            drawOctahedron(vertices, poses.last(), -halfSpan, 0F, 0F, 0.018F, COLOR_MOON_WHITE, COLOR_STAR_GOLD);
            drawOctahedron(vertices, poses.last(), halfSpan, 0F, 0F, 0.018F, COLOR_MOON_WHITE, COLOR_STAR_SILVER);
        } else {
            drawBeamGlow(vertices, poses.last(), -halfSpan, halfSpan, 0.022F + fulcrumBoost * 0.016F,
                    beamGlowColor, 0.52F + fulcrumBoost * 0.38F);
        }

        // Counter-rotate each pan so the hanging bowls stay vertical regardless of beam tilt.
        float debtWeight = Mth.clamp(tiltRatio, 0F, 1.35F);
        int southGlow = FastColor.ARGB32.lerp(Mth.clamp(debtWeight, 0F, 1F), COLOR_STAR_GOLD, COLOR_HOT_GOLD);

        poses.pushPose();
        poses.translate(-halfSpan, 0F, 0F);
        poses.mulPose(Axis.ZP.rotationDegrees(-tiltDegrees));
        drawSmooth3DHangingBowl(vertices, solidPass, poses.last(), 0.235F, 0.120F, 0.048F,
                COLOR_STAR_GOLD, COLOR_MID_GOLD, COLOR_DEEP_GOLD, southGlow,
                debtWeight, time, true, charge, starFlash, verdictFlash);
        poses.popPose();

        poses.pushPose();
        poses.translate(halfSpan, 0F, 0F);
        poses.mulPose(Axis.ZP.rotationDegrees(-tiltDegrees));
        drawSmooth3DHangingBowl(vertices, solidPass, poses.last(), 0.235F, 0.120F, 0.048F,
                COLOR_STAR_SILVER, COLOR_MID_SILVER, COLOR_DEEP_SILVER, COLOR_STAR_SILVER,
                charge * 0.50F + starFlash * 0.45F, -time, false, charge, starFlash, verdictFlash);
        poses.popPose();

        poses.popPose();
    }

    private static void drawSmooth3DHangingBowl(VertexConsumer vertices, boolean solidPass, PoseStack.Pose pose,
                                                float dropLen, float rimR, float bowlDepth,
                                                int brightMetal, int midMetal, int shadeMetal, int coreGlow,
                                                float weight, float time, boolean isSouth,
                                                float charge, float starFlash, float verdictFlash) {
        float rimY = -dropLen;

        for (int s = 0; s < 3; s++) {
            float angle = (float) (s * (Math.TAU / 3.0) + Math.PI * 0.5);
            float tipX = Mth.cos(angle) * (rimR * 0.96F);
            float tipZ = Mth.sin(angle) * (rimR * 0.96F);
            if (solidPass) {
                draw3DCord(vertices, pose, 0F, 0F, 0F, tipX, rimY, tipZ, 0.0028F, COLOR_MOON_WHITE, brightMetal);
            } else {
                float cordGlowW = 0.0072F + charge * 0.0030F + starFlash * 0.0035F;
                draw3DCord(vertices, pose, 0F, 0F, 0F, tipX, rimY, tipZ, cordGlowW,
                        FastColor.ARGB32.lerp(starFlash * 0.55F, coreGlow, COLOR_MOON_WHITE), coreGlow);
            }
        }

        if (solidPass) {
            float[] ringR = {
                    rimR * 1.055F,
                    rimR,
                    rimR * 0.875F,
                    rimR * 0.610F,
                    rimR * 0.260F
            };
            float[] ringY = {
                    rimY + 0.0075F,
                    rimY,
                    rimY - bowlDepth * 0.36F,
                    rimY - bowlDepth * 0.76F,
                    rimY - bowlDepth * 0.97F
            };
            int[] ringRgb = {
                    FastColor.ARGB32.lerp(0.55F, brightMetal, COLOR_MOON_WHITE),
                    brightMetal,
                    midMetal,
                    FastColor.ARGB32.lerp(0.55F, midMetal, shadeMetal),
                    shadeMetal
            };

            // Emit each lathe band top-to-bottom so vertex color interpolation runs vertically.
            for (int r = 0; r < ringR.length - 1; r++) {
                float rTop = ringR[r];
                float yTop = ringY[r];
                float rBot = ringR[r + 1];
                float yBot = ringY[r + 1];
                int baseTop = ringRgb[r];
                int baseBot = ringRgb[r + 1];
                for (int i = 0; i < BOWL_SIDES; i++) {
                    float cos0 = BOWL_COS[i];
                    float sin0 = BOWL_SIN[i];
                    float cos1 = BOWL_COS[i + 1];
                    float sin1 = BOWL_SIN[i + 1];
                    int topColor0 = shadeColor(baseTop, BOWL_LIGHT[i], 0.98F);
                    int topColor1 = shadeColor(baseTop, BOWL_LIGHT[i + 1], 0.98F);
                    int botColor0 = shadeColor(baseBot, BOWL_LIGHT[i], 0.98F);
                    int botColor1 = shadeColor(baseBot, BOWL_LIGHT[i + 1], 0.98F);
                    quadRing(vertices, pose,
                            cos0 * rTop, yTop, sin0 * rTop,
                            cos1 * rTop, yTop, sin1 * rTop,
                            cos1 * rBot, yBot, sin1 * rBot,
                            cos0 * rBot, yBot, sin0 * rBot,
                            topColor0, topColor1, botColor1, botColor0);
                }
            }

            float capY = rimY - bowlDepth * 1.04F;
            int capCenterColor = shadeColor(shadeMetal, 0.86F, 0.98F);
            float lastR = ringR[ringR.length - 1];
            float lastY = ringY[ringY.length - 1];
            for (int i = 0; i < BOWL_SIDES; i++) {
                float cos0 = BOWL_COS[i];
                float sin0 = BOWL_SIN[i];
                float cos1 = BOWL_COS[i + 1];
                float sin1 = BOWL_SIN[i + 1];
                tri(vertices, pose,
                        0F, capY, 0F, capCenterColor,
                        cos1 * lastR, lastY, sin1 * lastR, shadeColor(shadeMetal, BOWL_LIGHT[i + 1], 0.98F),
                        cos0 * lastR, lastY, sin0 * lastR, shadeColor(shadeMetal, BOWL_LIGHT[i], 0.98F));
            }

            float inRimR = rimR * 0.96F;
            float inRimY = rimY + 0.005F;
            float inMidR = rimR * 0.56F;
            float inMidY = rimY - bowlDepth * 0.34F;
            float inCenterY = rimY - bowlDepth * 0.50F;
            int inRimRgb = FastColor.ARGB32.lerp(0.32F, brightMetal, COLOR_MOON_WHITE);
            int inMidRgb = midMetal;
            int inCenterRgb = FastColor.ARGB32.lerp(0.35F, brightMetal, COLOR_MOON_WHITE);
            int innerCenterColor = shadeColor(inCenterRgb, 1.0F, 0.96F);
            for (int i = 0; i < BOWL_SIDES; i++) {
                float cos0 = BOWL_COS[i];
                float sin0 = BOWL_SIN[i];
                float cos1 = BOWL_COS[i + 1];
                float sin1 = BOWL_SIN[i + 1];
                quadRing(vertices, pose,
                        cos0 * inRimR, inRimY, sin0 * inRimR,
                        cos1 * inRimR, inRimY, sin1 * inRimR,
                        cos1 * inMidR, inMidY, sin1 * inMidR,
                        cos0 * inMidR, inMidY, sin0 * inMidR,
                        shadeColor(inRimRgb, BOWL_LIGHT[i], 0.96F),
                        shadeColor(inRimRgb, BOWL_LIGHT[i + 1], 0.96F),
                        shadeColor(inMidRgb, BOWL_LIGHT[i + 1], 0.96F),
                        shadeColor(inMidRgb, BOWL_LIGHT[i], 0.96F));
                tri(vertices, pose,
                        0F, inCenterY, 0F, innerCenterColor,
                        cos0 * inMidR, inMidY, sin0 * inMidR, shadeColor(inMidRgb, BOWL_LIGHT[i], 0.96F),
                        cos1 * inMidR, inMidY, sin1 * inMidR, shadeColor(inMidRgb, BOWL_LIGHT[i + 1], 0.96F));
            }
        } else {
            float baseGlowA = 0.40F + charge * 0.28F + starFlash * 0.42F;
            int rimGlowRgb = FastColor.ARGB32.lerp(starFlash * 0.50F, coreGlow, COLOR_MOON_WHITE);
            drawHorizontalGlowRing(vertices, pose, 0F, rimY + 0.006F, 0F,
                    rimR * 0.92F, rimR * (1.22F + starFlash * 0.24F), rimGlowRgb, baseGlowA);

            if (charge > 0.06F || verdictFlash > 0.05F) {
                float curtainH = charge * 0.095F + verdictFlash * 0.13F;
                float curtainA = charge * 0.34F + verdictFlash * 0.52F;
                int botColor = color(FastColor.ARGB32.lerp(verdictFlash * 0.6F, coreGlow, COLOR_MOON_WHITE), curtainA);
                int topColor = color(COLOR_MOON_WHITE, 0F);
                float rBot = rimR * 0.98F;
                float rTop = rimR * (1.06F + verdictFlash * 0.16F);
                for (int i = 0; i < BOWL_SIDES; i++) {
                    float cos0 = BOWL_COS[i];
                    float sin0 = BOWL_SIN[i];
                    float cos1 = BOWL_COS[i + 1];
                    float sin1 = BOWL_SIN[i + 1];
                    quadRing(vertices, pose,
                            cos0 * rTop, rimY + curtainH, sin0 * rTop,
                            cos1 * rTop, rimY + curtainH, sin1 * rTop,
                            cos1 * rBot, rimY + 0.004F, sin1 * rBot,
                            cos0 * rBot, rimY + 0.004F, sin0 * rBot,
                            topColor, topColor, botColor, botColor);
                }
            }
        }

        float orbY = rimY + 0.026F + charge * 0.026F + starFlash * 0.012F + Mth.sin(time * 0.11F) * 0.004F;
        float baseStarR = isSouth ? (0.027F + weight * 0.024F) : (0.025F + weight * 0.014F);
        float starRadius = baseStarR * (1.0F + charge * 0.25F + starFlash * 0.45F);
        float starAlpha = Mth.clamp(0.76F + Math.min(1F, weight) * 0.20F + charge * 0.22F + starFlash * 0.30F, 0F, 1F);
        drawStarNode(vertices, solidPass, pose, 0F, orbY, 0F, starRadius, coreGlow, COLOR_MOON_WHITE,
                starAlpha, time * (0.09F + charge * 0.16F), starFlash);
    }

    private static void drawHorizontalGlowRing(VertexConsumer vertices, PoseStack.Pose pose,
                                               float cx, float cy, float cz,
                                               float rIn, float rOut, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        float rMid = (rIn + rOut) * 0.5F;
        int edgeColor = color(rgb, 0F);
        int peakColor = color(rgb, alpha);
        for (int i = 0; i < BOWL_SIDES; i++) {
            float cos0 = BOWL_COS[i];
            float sin0 = BOWL_SIN[i];
            float cos1 = BOWL_COS[i + 1];
            float sin1 = BOWL_SIN[i + 1];
            quadRing(vertices, pose,
                    cx + cos0 * rIn, cy, cz + sin0 * rIn,
                    cx + cos1 * rIn, cy, cz + sin1 * rIn,
                    cx + cos1 * rMid, cy, cz + sin1 * rMid,
                    cx + cos0 * rMid, cy, cz + sin0 * rMid,
                    edgeColor, edgeColor, peakColor, peakColor);
            quadRing(vertices, pose,
                    cx + cos0 * rMid, cy, cz + sin0 * rMid,
                    cx + cos1 * rMid, cy, cz + sin1 * rMid,
                    cx + cos1 * rOut, cy, cz + sin1 * rOut,
                    cx + cos0 * rOut, cy, cz + sin0 * rOut,
                    peakColor, peakColor, edgeColor, edgeColor);
        }
    }

    private static void draw3DCord(VertexConsumer vertices, PoseStack.Pose pose,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float halfW, int topRgb, int botRgb) {
        int topColor = color(topRgb, 0.80F);
        int botColor = color(botRgb, 0.92F);
        quadRing(vertices, pose,
                x0 - halfW, y0, z0,
                x0 + halfW, y0, z0,
                x1 + halfW, y1, z1,
                x1 - halfW, y1, z1,
                topColor, topColor, botColor, botColor);
        quadRing(vertices, pose,
                x0, y0, z0 - halfW,
                x0, y0, z0 + halfW,
                x1, y1, z1 + halfW,
                x1, y1, z1 - halfW,
                topColor, topColor, botColor, botColor);
    }

    private static void draw3DBeamBar(VertexConsumer vertices, PoseStack.Pose pose, float x0, float x1,
                                      float midR, int goldRgb, int shadeRgb, int topRgb) {
        float midX = (x0 + x1) * 0.5F;
        float tipR = midR * 0.36F;
        int topColor = color(topRgb, 1.0F);
        int sideColor = color(goldRgb, 1.0F);
        int botColor = color(shadeRgb, 1.0F);

        drawBeamSegment3D(vertices, pose, x0, tipR, midX, midR, topColor, sideColor, botColor);
        drawBeamSegment3D(vertices, pose, midX, midR, x1, tipR, topColor, sideColor, botColor);
    }

    private static void drawBeamSegment3D(VertexConsumer vertices, PoseStack.Pose pose,
                                          float xa, float ra, float xb, float rb,
                                          int topColor, int sideColor, int botColor) {
        quadRing(vertices, pose, xa, ra, 0F, xb, rb, 0F, xb, 0F, rb, xa, 0F, ra, topColor, topColor, sideColor, sideColor);
        quadRing(vertices, pose, xa, ra, 0F, xb, rb, 0F, xb, 0F, -rb, xa, 0F, -ra, topColor, topColor, sideColor, sideColor);
        quadRing(vertices, pose, xa, 0F, ra, xb, 0F, rb, xb, -rb, 0F, xa, -ra, 0F, sideColor, sideColor, botColor, botColor);
        quadRing(vertices, pose, xa, 0F, -ra, xb, 0F, -rb, xb, -rb, 0F, xa, -ra, 0F, sideColor, sideColor, botColor, botColor);
    }

    private static void drawBeamGlow(VertexConsumer vertices, PoseStack.Pose pose, float x0, float x1,
                                     float midHalfWidth, int rgb, float alpha) {
        int midColor = color(rgb, alpha);
        int tipColor = color(rgb, alpha * 0.35F);
        float midX = (x0 + x1) * 0.5F;
        float tipW = midHalfWidth * 0.30F;
        quadRing(vertices, pose, x0, -tipW, 0F, x0, tipW, 0F, midX, midHalfWidth, 0F, midX, -midHalfWidth, 0F,
                tipColor, tipColor, midColor, midColor);
        quadRing(vertices, pose, midX, -midHalfWidth, 0F, midX, midHalfWidth, 0F, x1, tipW, 0F, x1, -tipW, 0F,
                midColor, midColor, tipColor, tipColor);
        quadRing(vertices, pose, x0, 0F, -tipW, x0, 0F, tipW, midX, 0F, midHalfWidth, midX, 0F, -midHalfWidth,
                tipColor, tipColor, midColor, midColor);
        quadRing(vertices, pose, midX, 0F, -midHalfWidth, midX, 0F, midHalfWidth, x1, 0F, tipW, x1, 0F, -tipW,
                midColor, midColor, tipColor, tipColor);
    }

    private static void drawOctahedron(VertexConsumer vertices, PoseStack.Pose pose,
                                       float cx, float cy, float cz, float radius, int topRgb, int sideRgb) {
        int topColor = color(topRgb, 1.0F);
        int sideColor = color(sideRgb, 1.0F);
        float[][] equator = {
                {cx + radius, cy, cz},
                {cx, cy, cz + radius},
                {cx - radius, cy, cz},
                {cx, cy, cz - radius}
        };
        for (int i = 0; i < 4; i++) {
            float[] cornerA = equator[i];
            float[] cornerB = equator[(i + 1) & 3];
            tri(vertices, pose, cx, cy + radius, cz, topColor,
                    cornerA[0], cornerA[1], cornerA[2], sideColor,
                    cornerB[0], cornerB[1], cornerB[2], sideColor);
            tri(vertices, pose, cx, cy - radius, cz, topColor,
                    cornerB[0], cornerB[1], cornerB[2], sideColor,
                    cornerA[0], cornerA[1], cornerA[2], sideColor);
        }
    }

    private static void drawStarNode(VertexConsumer vertices, boolean solidPass, PoseStack.Pose pose,
                                     float cx, float cy, float cz, float radius,
                                     int glowRgb, int coreRgb, float alpha, float spin, float starFlash) {
        if (!solidPass) {
            float flareMult = 1.0F + starFlash * 1.45F;
            drawFourPointStar(vertices, pose, cx, cy, cz, radius * 2.15F * flareMult, glowRgb,
                    Mth.clamp(alpha * 0.56F + starFlash * 0.42F, 0F, 1F));
            drawFourPointStar(vertices, pose, cx, cy, cz, radius * 1.45F * (1.0F + starFlash * 1.15F), coreRgb,
                    Mth.clamp(alpha * 0.86F + starFlash * 0.30F, 0F, 1F));
            return;
        }
        float coreRadius = radius * 0.60F;
        float cosSpin = Mth.cos(spin);
        float sinSpin = Mth.sin(spin);
        float[][] equator = {
                {cx + cosSpin * coreRadius, cy, cz + sinSpin * coreRadius},
                {cx - sinSpin * coreRadius, cy, cz + cosSpin * coreRadius},
                {cx - cosSpin * coreRadius, cy, cz - sinSpin * coreRadius},
                {cx + sinSpin * coreRadius, cy, cz - cosSpin * coreRadius}
        };
        int coreTint = color(coreRgb, 1.0F);
        int edgeTint = color(FastColor.ARGB32.lerp(starFlash * 0.70F, glowRgb, coreRgb), 0.96F);
        for (int i = 0; i < 4; i++) {
            float[] cornerA = equator[i];
            float[] cornerB = equator[(i + 1) & 3];
            tri(vertices, pose, cx, cy + coreRadius * 1.25F, cz, coreTint,
                    cornerA[0], cornerA[1], cornerA[2], edgeTint,
                    cornerB[0], cornerB[1], cornerB[2], edgeTint);
            tri(vertices, pose, cx, cy - coreRadius * 1.25F, cz, coreTint,
                    cornerB[0], cornerB[1], cornerB[2], edgeTint,
                    cornerA[0], cornerA[1], cornerA[2], edgeTint);
        }
    }

    private static void drawFourPointStar(VertexConsumer vertices, PoseStack.Pose pose,
                                          float cx, float cy, float cz, float radius, int rgb, float alpha) {
        float waist = radius * 0.20F;
        int center = color(rgb, alpha);
        int edge = color(rgb, alpha * 0.12F);
        float[][] points = {
                {0F, radius}, {waist, waist}, {radius, 0F}, {waist, -waist},
                {0F, -radius}, {-waist, -waist}, {-radius, 0F}, {-waist, waist}
        };
        for (int i = 0; i < 8; i++) {
            float[] pointA = points[i];
            float[] pointB = points[(i + 1) & 7];
            tri(vertices, pose, cx, cy, cz, center,
                    cx + pointA[0], cy + pointA[1], cz, edge,
                    cx + pointB[0], cy + pointB[1], cz, edge);
            tri(vertices, pose, cx, cy, cz, center,
                    cx, cy + pointA[1], cz + pointA[0], edge,
                    cx, cy + pointB[1], cz + pointB[0], edge);
        }
    }

    private static void quadRing(VertexConsumer vertices, PoseStack.Pose pose,
                                 float ax, float ay, float az,
                                 float bx, float by, float bz,
                                 float cx, float cy, float cz,
                                 float dx, float dy, float dz,
                                 int colorA, int colorB, int colorC, int colorD) {
        tri(vertices, pose, ax, ay, az, colorA, bx, by, bz, colorB, cx, cy, cz, colorC);
        tri(vertices, pose, ax, ay, az, colorA, cx, cy, cz, colorC, dx, dy, dz, colorD);
    }

    private static void tri(VertexConsumer vertices, PoseStack.Pose pose,
                            float ax, float ay, float az, int colorA,
                            float bx, float by, float bz, int colorB,
                            float cx, float cy, float cz, int colorC) {
        vertices.addVertex(pose, ax, ay, az).setColor(colorA);
        vertices.addVertex(pose, bx, by, bz).setColor(colorB);
        vertices.addVertex(pose, cx, cy, cz).setColor(colorC);
    }

    private static int shadeColor(int rgb, float factor, float alpha) {
        int r = Mth.clamp(Math.round(((rgb >> 16) & 0xFF) * factor), 0, 255);
        int g = Mth.clamp(Math.round(((rgb >> 8) & 0xFF) * factor), 0, 255);
        int b = Mth.clamp(Math.round((rgb & 0xFF) * factor), 0, 255);
        return (Math.round(255 * Mth.clamp(alpha, 0F, 1F)) << 24) | (r << 16) | (g << 8) | b;
    }

    private static int color(int rgb, float alpha) {
        return Math.round(255 * Mth.clamp(alpha, 0F, 1F)) << 24 | (rgb & 0xFFFFFF);
    }

    private static class PoseState {

        float prevBlend;
        float blend;
        float prevWave;
        float waveWeight;
    }
}
