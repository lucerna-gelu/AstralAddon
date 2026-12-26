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
 * Custom 3D renderer for Libra:
 * - First-person: poised serenely in the lower-left facing squarely toward the player; left-click
 *   flashes both stars inside the smooth lathe bowls; right-click floats upward while rotating with
 *   a blooming fulcrum equinox ring and rising pan-rim starlight.
 * - Third-person / multiplayer: hovers overhead above the player's head, rotating slowly under world
 *   gravity with dedicated left-click ritual dip+star flash and right-click ascending spin animations.
 * - Smooth 32-segment curved lathe bowls with continuous vertical + directional metallic shading
 *   (zero low-poly facets and zero sideways edge-gradient seams).
 */
public final class LibraItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        private LibraItemRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) {
                renderer = new LibraItemRenderer(Minecraft.getInstance());
            }
            return renderer;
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

            // Cancel vanilla GameRenderer.bobView walk bounce so the floating balance glides dead-steady.
            var client = Minecraft.getInstance();
            if (client.options.bobView().get()) {
                float walkDelta = player.walkDist - player.walkDistO;
                float walkPos = -(player.walkDist + walkDelta * partialTick);
                float bob = Mth.lerp(partialTick, player.oBob, player.bob);
                poseStack.mulPose(Axis.XP.rotationDegrees(-Math.abs(Mth.cos(walkPos * Mth.PI - 0.2F) * bob) * 5.0F));
                poseStack.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(walkPos * Mth.PI) * bob * 3.0F));
                poseStack.translate(-Mth.sin(walkPos * Mth.PI) * bob * 0.5F,
                        Math.abs(Mth.cos(walkPos * Mth.PI) * bob), 0F);
            }

            // True bottom-right corner framing facing squarely toward the player; floats upward cleanly on right-click
            float x = Mth.lerp(channel, 0.72F, 0.62F);
            float y = Mth.lerp(channel, -0.42F, -0.18F) - equipProcess * 0.45F;
            float z = Mth.lerp(channel, -0.95F, -0.98F);

            // Subtle poised breath on left-click star flash & verdict release
            y += leftFlash * 0.014F + verdictFlash * 0.036F;
            z += verdictFlash * 0.025F;

            // Delicate celestial resonance micro-shimmer at high right-click charge
            if (usingNow && rawChannel > 0.55F) {
                float tremor = Mth.clamp((rawChannel - 0.55F) / 0.45F, 0F, 1F) * 0.0028F;
                x += Mth.sin(useAge * 2.8F) * tremor;
                y += Mth.cos(useAge * 3.4F) * tremor;
            }

            poseStack.translate(x, y, z);

            // Keep balance squarely facing the player (zero yaw angle!) with subtle gravity pitch compensation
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

    // High-resolution 32-segment circular lookup for silky-smooth curved 3D bowls & fulcrum rings
    private static final int BOWL_SIDES = 32;
    private static final float[] BOWL_COS = new float[BOWL_SIDES + 1];
    private static final float[] BOWL_SIN = new float[BOWL_SIDES + 1];
    private static final float[] BOWL_LIGHT = new float[BOWL_SIDES + 1];

    static {
        for (int i = 0; i <= BOWL_SIDES; i++) {
            double a = i * Math.TAU / BOWL_SIDES;
            BOWL_COS[i] = (float) Math.cos(a);
            BOWL_SIN[i] = (float) Math.sin(a);
            // Continuous smooth studio directional light around circumference (shared across adjacent vertices)
            BOWL_LIGHT[i] = 0.89F + 0.11F * (float) Math.cos(a - 0.85);
        }
    }

    private LibraItemRenderer(Minecraft client) {
        super(client.getBlockEntityRenderDispatcher(), client.getEntityModels());
    }

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(CORE_SOLID);
        event.registerRenderBuffer(GLOW_ADDITIVE);
    }

    private static final Map<Integer, PoseState> EVOKER_POSES = new HashMap<>();

    public static void clearPoseStates() {
        EVOKER_POSES.clear();
    }

    /**
     * Ticks smooth, non-twitching Evoker dual-arm raise blend for every player holding Libra.
     * Never snaps back to 0 mid-cast even when packets arrive or left-click is pressed repeatedly.
     */
    public static void tickEvokerPoses(ClientLevel level, long now) {
        var client = Minecraft.getInstance();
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
                if (state != null) EVOKER_POSES.remove(player.getId());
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

    /** Smooth 0..1 interpolated blend for third-person Evoker dual-arm spellcasting pose. */
    public static float evokerCastPoseBlend(Player player) {
        PoseState state = EVOKER_POSES.get(player.getId());
        if (state == null) return 0F;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        return Mth.clamp(Mth.lerp(partial, state.prevBlend, state.blend), 0F, 1F);
    }

    /** Smooth 0..1 weight for Evoker arm sway (active on right-click channel; steady poised raise on left-click). */
    public static float evokerCastWaveWeight(Player player) {
        PoseState state = EVOKER_POSES.get(player.getId());
        if (state == null) return 0F;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        return Mth.clamp(Mth.lerp(partial, state.prevWave, state.waveWeight), 0F, 1F);
    }

    private static final class PoseState {
        float prevBlend;
        float blend;
        float prevWave;
        float waveWeight;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses,
                             MultiBufferSource buffers, int light, int overlay) {
        if (context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return;
        }

        var client = Minecraft.getInstance();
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
        // Faces dead-front (0 deg) at rest; rotates smoothly during right-click and settles cleanly back to 0 deg!
        poses.mulPose(Axis.YP.rotationDegrees(spin));

        renderBalanceGeometry(buffers, poses, time, tiltRatio, charge, snap, starFlash, verdictFlash);
        poses.popPose();
    }

    /**
     * Third-person / multiplayer floating Libra hovering directly ABOVE the player's head:
     * - Slowly rotates continuously around Y under world gravity (-Y)
     * - Left-click: crisp ritual dip & rebound + twin bowl star flash + beam leveling glint
     * - Right-click: floats smoothly higher overhead, accelerates rotation, blooms equinox halo ring
     */
    public static void renderWorldFloating(MultiBufferSource.BufferSource buffers, Player player,
                                           Vec3 camPos, float partial, long now) {
        var client = Minecraft.getInstance();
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
            float p = leftAge / LibraInputHandler.LEFT_CAST_TICKS;
            leftFlash = leftAge < 1.6F ? leftAge / 1.6F : (1F - (leftAge - 1.6F) / (LibraInputHandler.LEFT_CAST_TICKS - 1.6F));
            leftFlash *= leftFlash;
            // Crisp downward poise dip followed by buoyant upward rebound
            leftDip = p < 0.28F
                    ? -0.055F * Mth.sin((p / 0.28F) * Mth.PI)
                    : 0.090F * Mth.sin(((p - 0.28F) / 0.72F) * Mth.PI) * (1F - p);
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

        // Serene slow continuous overhead rotation (~1.15 deg/tick) + accelerated right-click spin
        float slowOverheadRot = (time * 1.15F + extraSpin) % 360.0F;
        float bob = Mth.sin(time * 0.072F) * 0.032F;
        float chargeEase = charge * charge * (3F - 2F * charge);
        double overheadY = player.getBbHeight() + 0.74 + bob + chargeEase * 0.56 + leftDip + verdictFlash * 0.14;

        Vec3 pos = player.getPosition(partial).add(0, overheadY, 0).subtract(camPos);

        PoseStack poses = new PoseStack();
        poses.translate(pos.x, pos.y, pos.z);
        poses.mulPose(Axis.YP.rotationDegrees(slowOverheadRot));
        float worldScale = 0.96F + chargeEase * 0.18F + leftFlash * 0.11F + verdictFlash * 0.14F;
        poses.scale(worldScale, worldScale, worldScale);

        renderBalanceGeometry(buffers, poses, time, tiltRatio, charge, snap, starFlash, verdictFlash);
        buffers.endBatch(CORE_SOLID);
        buffers.endBatch(GLOW_ADDITIVE);
    }

    private static void renderBalanceGeometry(MultiBufferSource buffers, PoseStack poses,
                                              float time, float tiltRatio, float charge, float snap,
                                              float starFlash, float verdictFlash) {
        renderPass(buffers.getBuffer(CORE_SOLID), poses, true, time, tiltRatio, charge, snap, starFlash, verdictFlash);
        renderPass(buffers.getBuffer(GLOW_ADDITIVE), poses, false, time, tiltRatio, charge, snap, starFlash, verdictFlash);
    }

    private static void renderPass(VertexConsumer vc, PoseStack poses, boolean solidPass,
                                   float time, float tiltRatio, float charge, float snap,
                                   float starFlash, float verdictFlash) {
        float idleSway = Mth.sin(time * 0.060F) * 1.15F * (1F - charge);
        float tiltDegrees = Mth.clamp(tiltRatio * 34.0F, -8F, 40F) + idleSway;

        // 1. Central 3D Four-Point Star Fulcrum
        float fulcrumBoost = Math.max(snap, Math.max(starFlash * 0.65F, verdictFlash));
        float fulcrumSize = 0.054F + fulcrumBoost * 0.026F + charge * 0.016F;
        if (solidPass) {
            drawFourPointStar(vc, poses.last(), 0F, 0F, 0F, fulcrumSize, COLOR_MOON_WHITE, 1.0F);
        } else {
            drawFourPointStar(vc, poses.last(), 0F, 0F, 0F, fulcrumSize * 1.95F,
                    FastColor.ARGB32.lerp(verdictFlash * 0.65F, COLOR_STAR_GOLD, COLOR_MOON_WHITE),
                    0.62F + fulcrumBoost * 0.36F);

            // Right-click ascending celestial equinox halo ring blooming around the fulcrum!
            float ringStrength = Math.max(charge, verdictFlash);
            if (ringStrength > 0.03F) {
                float ringR = 0.12F + charge * 0.24F + verdictFlash * 0.28F;
                float ringAlpha = (charge * 0.65F + verdictFlash * 0.85F);
                drawHorizontalGlowRing(vc, poses.last(), 0F, 0F, 0F,
                        ringR - 0.018F, ringR + 0.018F, COLOR_STAR_GOLD, ringAlpha * 0.55F);
                drawHorizontalGlowRing(vc, poses.last(), 0F, 0F, 0F,
                        ringR - 0.005F, ringR + 0.005F, COLOR_MOON_WHITE, ringAlpha * 0.90F);
            }
        }

        // 2. Sculpted 3D Balance Beam (diamond cross-section tapered bar)
        float halfSpan = 0.295F;
        float glowBoost = Mth.clamp(tiltRatio * 0.60F + fulcrumBoost + charge * 0.55F, 0F, 1F);
        int beamGlowColor = FastColor.ARGB32.lerp(glowBoost, COLOR_STAR_GOLD, COLOR_HOT_GOLD);
        if (fulcrumBoost > 0.08F) {
            beamGlowColor = FastColor.ARGB32.lerp(fulcrumBoost * 0.70F, beamGlowColor, COLOR_MOON_WHITE);
        }

        poses.pushPose();
        poses.mulPose(Axis.ZP.rotationDegrees(tiltDegrees));

        if (solidPass) {
            draw3DBeamBar(vc, poses.last(), -halfSpan, halfSpan, 0.012F, COLOR_STAR_GOLD, COLOR_DEEP_GOLD, COLOR_MOON_WHITE);
            drawOctahedron(vc, poses.last(), -halfSpan, 0F, 0F, 0.018F, COLOR_MOON_WHITE, COLOR_STAR_GOLD);
            drawOctahedron(vc, poses.last(), halfSpan, 0F, 0F, 0.018F, COLOR_MOON_WHITE, COLOR_STAR_SILVER);
        } else {
            drawBeamGlow(vc, poses.last(), -halfSpan, halfSpan, 0.022F + fulcrumBoost * 0.016F,
                    beamGlowColor, 0.52F + fulcrumBoost * 0.38F);
        }

        // 3. Left Smooth 32-Segment 3D Lathe Bowl (Sun / Self): strictly vertical under world gravity
        float debtWeight = Mth.clamp(tiltRatio, 0F, 1.35F);
        int southGlow = FastColor.ARGB32.lerp(Mth.clamp(debtWeight, 0F, 1F), COLOR_STAR_GOLD, COLOR_HOT_GOLD);

        poses.pushPose();
        poses.translate(-halfSpan, 0F, 0F);
        poses.mulPose(Axis.ZP.rotationDegrees(-tiltDegrees));
        drawSmooth3DHangingBowl(vc, solidPass, poses.last(), 0.235F, 0.120F, 0.048F,
                COLOR_STAR_GOLD, COLOR_MID_GOLD, COLOR_DEEP_GOLD, southGlow,
                debtWeight, time, true, charge, starFlash, verdictFlash);
        poses.popPose();

        // 4. Right Smooth 32-Segment 3D Lathe Bowl (Moon / Foe): strictly vertical under world gravity
        poses.pushPose();
        poses.translate(halfSpan, 0F, 0F);
        poses.mulPose(Axis.ZP.rotationDegrees(-tiltDegrees));
        drawSmooth3DHangingBowl(vc, solidPass, poses.last(), 0.235F, 0.120F, 0.048F,
                COLOR_STAR_SILVER, COLOR_MID_SILVER, COLOR_DEEP_SILVER, COLOR_STAR_SILVER,
                charge * 0.50F + starFlash * 0.45F, -time, false, charge, starFlash, verdictFlash);
        poses.popPose();

        poses.popPose();
    }

    /**
     * Silky-smooth 32-segment curved lathe bowl with 5 continuous latitude rings, smooth vertical +
     * studio directional metallic shading (ZERO polygon edges, ZERO sideways gradient bugs),
     * 3 crisp suspension cords, and a luminous star crystal that flashes on left-click & levitates on right-click.
     */
    private static void drawSmooth3DHangingBowl(VertexConsumer vc, boolean solidPass, PoseStack.Pose pose,
                                                float dropLen, float rimR, float bowlDepth,
                                                int brightMetal, int midMetal, int shadeMetal, int coreGlow,
                                                float weight, float time, boolean isSouth,
                                                float charge, float starFlash, float verdictFlash) {
        float rimY = -dropLen;

        // 3 spatial suspension starlight cords spaced 120 deg apart around the smooth bowl rim
        for (int s = 0; s < 3; s++) {
            float a = (float) (s * (Math.TAU / 3.0) + Math.PI * 0.5);
            float tx = Mth.cos(a) * (rimR * 0.96F);
            float tz = Mth.sin(a) * (rimR * 0.96F);
            if (solidPass) {
                draw3DCord(vc, pose, 0F, 0F, 0F, tx, rimY, tz, 0.0028F, COLOR_MOON_WHITE, brightMetal);
            } else {
                float cordGlowW = 0.0072F + charge * 0.0030F + starFlash * 0.0035F;
                draw3DCord(vc, pose, 0F, 0F, 0F, tx, rimY, tz, cordGlowW,
                        FastColor.ARGB32.lerp(starFlash * 0.55F, coreGlow, COLOR_MOON_WHITE), coreGlow);
            }
        }

        if (solidPass) {
            // Smooth 5-ring curved outer saucer profile: flared rim lip -> outer rim -> upper belly -> lower belly -> rounded base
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

            // Outer lathe body (strictly top-ring -> bottom-ring vertex order so shading flows smoothly vertically!)
            for (int r = 0; r < ringR.length - 1; r++) {
                float rTop = ringR[r], yTop = ringY[r];
                float rBot = ringR[r + 1], yBot = ringY[r + 1];
                int baseTop = ringRgb[r], baseBot = ringRgb[r + 1];
                for (int i = 0; i < BOWL_SIDES; i++) {
                    float c0 = BOWL_COS[i], s0 = BOWL_SIN[i];
                    float c1 = BOWL_COS[i + 1], s1 = BOWL_SIN[i + 1];
                    int ct0 = shadeColor(baseTop, BOWL_LIGHT[i], 0.98F);
                    int ct1 = shadeColor(baseTop, BOWL_LIGHT[i + 1], 0.98F);
                    int cb0 = shadeColor(baseBot, BOWL_LIGHT[i], 0.98F);
                    int cb1 = shadeColor(baseBot, BOWL_LIGHT[i + 1], 0.98F);
                    quadRing(vc, pose,
                            c0 * rTop, yTop, s0 * rTop,
                            c1 * rTop, yTop, s1 * rTop,
                            c1 * rBot, yBot, s1 * rBot,
                            c0 * rBot, yBot, s0 * rBot,
                            ct0, ct1, cb1, cb0);
                }
            }

            // Smooth rounded bottom center cap
            float capY = rimY - bowlDepth * 1.04F;
            int cCapCenter = shadeColor(shadeMetal, 0.86F, 0.98F);
            float lastR = ringR[ringR.length - 1];
            float lastY = ringY[ringY.length - 1];
            for (int i = 0; i < BOWL_SIDES; i++) {
                float c0 = BOWL_COS[i], s0 = BOWL_SIN[i];
                float c1 = BOWL_COS[i + 1], s1 = BOWL_SIN[i + 1];
                tri(vc, pose,
                        0F, capY, 0F, cCapCenter,
                        c1 * lastR, lastY, s1 * lastR, shadeColor(shadeMetal, BOWL_LIGHT[i + 1], 0.98F),
                        c0 * lastR, lastY, s0 * lastR, shadeColor(shadeMetal, BOWL_LIGHT[i], 0.98F));
            }

            // Smooth satin concave inner basin (visible from first-person & oblique angles)
            float inRimR = rimR * 0.96F;
            float inRimY = rimY + 0.005F;
            float inMidR = rimR * 0.56F;
            float inMidY = rimY - bowlDepth * 0.34F;
            float inCenterY = rimY - bowlDepth * 0.50F;
            int inRimRgb = FastColor.ARGB32.lerp(0.32F, brightMetal, COLOR_MOON_WHITE);
            int inMidRgb = midMetal;
            int inCenterRgb = FastColor.ARGB32.lerp(0.35F, brightMetal, COLOR_MOON_WHITE);
            int cInCenter = shadeColor(inCenterRgb, 1.0F, 0.96F);
            for (int i = 0; i < BOWL_SIDES; i++) {
                float c0 = BOWL_COS[i], s0 = BOWL_SIN[i];
                float c1 = BOWL_COS[i + 1], s1 = BOWL_SIN[i + 1];
                quadRing(vc, pose,
                        c0 * inRimR, inRimY, s0 * inRimR,
                        c1 * inRimR, inRimY, s1 * inRimR,
                        c1 * inMidR, inMidY, s1 * inMidR,
                        c0 * inMidR, inMidY, s0 * inMidR,
                        shadeColor(inRimRgb, BOWL_LIGHT[i], 0.96F),
                        shadeColor(inRimRgb, BOWL_LIGHT[i + 1], 0.96F),
                        shadeColor(inMidRgb, BOWL_LIGHT[i + 1], 0.96F),
                        shadeColor(inMidRgb, BOWL_LIGHT[i], 0.96F));
                tri(vc, pose,
                        0F, inCenterY, 0F, cInCenter,
                        c0 * inMidR, inMidY, s0 * inMidR, shadeColor(inMidRgb, BOWL_LIGHT[i], 0.96F),
                        c1 * inMidR, inMidY, s1 * inMidR, shadeColor(inMidRgb, BOWL_LIGHT[i + 1], 0.96F));
            }
        } else {
            // Smooth luminous halo ring hugging the rim + expanding star-flash pulse ring on left-click!
            float baseGlowA = 0.40F + charge * 0.28F + starFlash * 0.42F;
            int rimGlowRgb = FastColor.ARGB32.lerp(starFlash * 0.50F, coreGlow, COLOR_MOON_WHITE);
            drawHorizontalGlowRing(vc, pose, 0F, rimY + 0.006F, 0F,
                    rimR * 0.92F, rimR * (1.22F + starFlash * 0.24F), rimGlowRgb, baseGlowA);

            // Rising celestial rim aura curtain during right-click float ascension!
            if (charge > 0.06F || verdictFlash > 0.05F) {
                float curtainH = (charge * 0.095F + verdictFlash * 0.13F);
                float curtainA = charge * 0.34F + verdictFlash * 0.52F;
                int cBot = color(FastColor.ARGB32.lerp(verdictFlash * 0.6F, coreGlow, COLOR_MOON_WHITE), curtainA);
                int cTop = color(COLOR_MOON_WHITE, 0F);
                float rBot = rimR * 0.98F;
                float rTop = rimR * (1.06F + verdictFlash * 0.16F);
                for (int i = 0; i < BOWL_SIDES; i++) {
                    float c0 = BOWL_COS[i], s0 = BOWL_SIN[i];
                    float c1 = BOWL_COS[i + 1], s1 = BOWL_SIN[i + 1];
                    quadRing(vc, pose,
                            c0 * rTop, rimY + curtainH, s0 * rTop,
                            c1 * rTop, rimY + curtainH, s1 * rTop,
                            c1 * rBot, rimY + 0.004F, s1 * rBot,
                            c0 * rBot, rimY + 0.004F, s0 * rBot,
                            cTop, cTop, cBot, cBot);
                }
            }
        }

        // Luminous star crystal floating inside the smooth bowl:
        // - Left-click: crisp blazing starlight flash in BOTH pans!
        // - Right-click: levitates gracefully upward above the dish and brightens into a radiant beacon!
        float orbY = rimY + 0.026F + charge * 0.026F + starFlash * 0.012F + Mth.sin(time * 0.11F) * 0.004F;
        float baseStarR = isSouth ? (0.027F + weight * 0.024F) : (0.025F + weight * 0.014F);
        float starRadius = baseStarR * (1.0F + charge * 0.25F + starFlash * 0.45F);
        float starAlpha = Mth.clamp(0.76F + Math.min(1F, weight) * 0.20F + charge * 0.22F + starFlash * 0.30F, 0F, 1F);
        drawStarNode(vc, solidPass, pose, 0F, orbY, 0F, starRadius, coreGlow, COLOR_MOON_WHITE,
                starAlpha, time * (0.09F + charge * 0.16F), starFlash);
    }

    private static void drawHorizontalGlowRing(VertexConsumer vc, PoseStack.Pose pose,
                                               float cx, float cy, float cz,
                                               float rIn, float rOut, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        float rMid = (rIn + rOut) * 0.5F;
        int cEdge = color(rgb, 0F);
        int cPeak = color(rgb, alpha);
        for (int i = 0; i < BOWL_SIDES; i++) {
            float c0 = BOWL_COS[i], s0 = BOWL_SIN[i];
            float c1 = BOWL_COS[i + 1], s1 = BOWL_SIN[i + 1];
            quadRing(vc, pose,
                    cx + c0 * rIn, cy, cz + s0 * rIn,
                    cx + c1 * rIn, cy, cz + s1 * rIn,
                    cx + c1 * rMid, cy, cz + s1 * rMid,
                    cx + c0 * rMid, cy, cz + s0 * rMid,
                    cEdge, cEdge, cPeak, cPeak);
            quadRing(vc, pose,
                    cx + c0 * rMid, cy, cz + s0 * rMid,
                    cx + c1 * rMid, cy, cz + s1 * rMid,
                    cx + c1 * rOut, cy, cz + s1 * rOut,
                    cx + c0 * rOut, cy, cz + s0 * rOut,
                    cPeak, cPeak, cEdge, cEdge);
        }
    }

    private static void draw3DCord(VertexConsumer vc, PoseStack.Pose pose,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float halfW, int topRgb, int botRgb) {
        int cTop = color(topRgb, 0.80F);
        int cBot = color(botRgb, 0.92F);
        quadRing(vc, pose,
                x0 - halfW, y0, z0,
                x0 + halfW, y0, z0,
                x1 + halfW, y1, z1,
                x1 - halfW, y1, z1,
                cTop, cTop, cBot, cBot);
        quadRing(vc, pose,
                x0, y0, z0 - halfW,
                x0, y0, z0 + halfW,
                x1, y1, z1 + halfW,
                x1, y1, z1 - halfW,
                cTop, cTop, cBot, cBot);
    }

    /** True 3D diamond-section tapered beam bar with proper vertical top/side/bottom facet shading. */
    private static void draw3DBeamBar(VertexConsumer vc, PoseStack.Pose pose, float x0, float x1,
                                      float midR, int goldRgb, int shadeRgb, int topRgb) {
        float xm = (x0 + x1) * 0.5F;
        float tipR = midR * 0.36F;
        int cTop = color(topRgb, 1.0F);
        int cSide = color(goldRgb, 1.0F);
        int cBot = color(shadeRgb, 1.0F);

        drawBeamSegment3D(vc, pose, x0, tipR, xm, midR, cTop, cSide, cBot);
        drawBeamSegment3D(vc, pose, xm, midR, x1, tipR, cTop, cSide, cBot);
    }

    private static void drawBeamSegment3D(VertexConsumer vc, PoseStack.Pose pose,
                                          float xa, float ra, float xb, float rb,
                                          int cTop, int cSide, int cBot) {
        // Upper-front, upper-back, lower-front, lower-back 4-sided diamond prism (consistent top->side->bottom shading)
        quadRing(vc, pose, xa, ra, 0F, xb, rb, 0F, xb, 0F, rb, xa, 0F, ra, cTop, cTop, cSide, cSide);
        quadRing(vc, pose, xa, ra, 0F, xb, rb, 0F, xb, 0F, -rb, xa, 0F, -ra, cTop, cTop, cSide, cSide);
        quadRing(vc, pose, xa, 0F, ra, xb, 0F, rb, xb, -rb, 0F, xa, -ra, 0F, cSide, cSide, cBot, cBot);
        quadRing(vc, pose, xa, 0F, -ra, xb, 0F, -rb, xb, -rb, 0F, xa, -ra, 0F, cSide, cSide, cBot, cBot);
    }

    private static void drawBeamGlow(VertexConsumer vc, PoseStack.Pose pose, float x0, float x1,
                                     float midHalfWidth, int rgb, float alpha) {
        int midColor = color(rgb, alpha);
        int tipColor = color(rgb, alpha * 0.35F);
        float xm = (x0 + x1) * 0.5F;
        float tipW = midHalfWidth * 0.30F;
        quadRing(vc, pose, x0, -tipW, 0F, x0, tipW, 0F, xm, midHalfWidth, 0F, xm, -midHalfWidth, 0F,
                tipColor, tipColor, midColor, midColor);
        quadRing(vc, pose, xm, -midHalfWidth, 0F, xm, midHalfWidth, 0F, x1, tipW, 0F, x1, -tipW, 0F,
                midColor, midColor, tipColor, tipColor);
        quadRing(vc, pose, x0, 0F, -tipW, x0, 0F, tipW, xm, 0F, midHalfWidth, xm, 0F, -midHalfWidth,
                tipColor, tipColor, midColor, midColor);
        quadRing(vc, pose, xm, 0F, -midHalfWidth, xm, 0F, midHalfWidth, x1, 0F, tipW, x1, 0F, -tipW,
                midColor, midColor, tipColor, tipColor);
    }

    private static void drawOctahedron(VertexConsumer vc, PoseStack.Pose pose,
                                       float cx, float cy, float cz, float r, int topRgb, int sideRgb) {
        int ct = color(topRgb, 1.0F);
        int cs = color(sideRgb, 1.0F);
        float[][] eq = {{cx + r, cy, cz}, {cx, cy, cz + r}, {cx - r, cy, cz}, {cx, cy, cz - r}};
        for (int i = 0; i < 4; i++) {
            float[] a = eq[i];
            float[] b = eq[(i + 1) & 3];
            tri(vc, pose, cx, cy + r, cz, ct, a[0], a[1], a[2], cs, b[0], b[1], b[2], cs);
            tri(vc, pose, cx, cy - r, cz, ct, b[0], b[1], b[2], cs, a[0], a[1], a[2], cs);
        }
    }

    private static void drawStarNode(VertexConsumer vc, boolean solidPass, PoseStack.Pose pose,
                                     float cx, float cy, float cz, float radius,
                                     int glowRgb, int coreRgb, float alpha, float spin, float starFlash) {
        if (!solidPass) {
            // Base soft star halo + dramatic left-click / verdict four-point starlight ray flare!
            float flareMult = 1.0F + starFlash * 1.45F;
            drawFourPointStar(vc, pose, cx, cy, cz, radius * 2.15F * flareMult, glowRgb,
                    Mth.clamp(alpha * 0.56F + starFlash * 0.42F, 0F, 1F));
            drawFourPointStar(vc, pose, cx, cy, cz, radius * 1.45F * (1.0F + starFlash * 1.15F), coreRgb,
                    Mth.clamp(alpha * 0.86F + starFlash * 0.30F, 0F, 1F));
            return;
        }
        float r = radius * 0.60F;
        float cs = Mth.cos(spin);
        float sn = Mth.sin(spin);
        float[][] eq = {
                {cx + cs * r, cy, cz + sn * r},
                {cx - sn * r, cy, cz + cs * r},
                {cx - cs * r, cy, cz - sn * r},
                {cx + sn * r, cy, cz - cs * r}
        };
        int coreTint = color(coreRgb, 1.0F);
        int edgeTint = color(FastColor.ARGB32.lerp(starFlash * 0.70F, glowRgb, coreRgb), 0.96F);
        for (int i = 0; i < 4; i++) {
            float[] a = eq[i];
            float[] b = eq[(i + 1) & 3];
            tri(vc, pose, cx, cy + r * 1.25F, cz, coreTint, a[0], a[1], a[2], edgeTint, b[0], b[1], b[2], edgeTint);
            tri(vc, pose, cx, cy - r * 1.25F, cz, coreTint, b[0], b[1], b[2], edgeTint, a[0], a[1], a[2], edgeTint);
        }
    }

    private static void drawFourPointStar(VertexConsumer vc, PoseStack.Pose pose,
                                          float cx, float cy, float cz, float radius, int rgb, float alpha) {
        float waist = radius * 0.20F;
        int center = color(rgb, alpha);
        int edge = color(rgb, alpha * 0.12F);
        float[][] pts = {
                {0F, radius}, {waist, waist}, {radius, 0F}, {waist, -waist},
                {0F, -radius}, {-waist, -waist}, {-radius, 0F}, {-waist, waist}
        };
        for (int i = 0; i < 8; i++) {
            float[] a = pts[i];
            float[] b = pts[(i + 1) & 7];
            tri(vc, pose, cx, cy, cz, center,
                    cx + a[0], cy + a[1], cz, edge,
                    cx + b[0], cy + b[1], cz, edge);
            tri(vc, pose, cx, cy, cz, center,
                    cx, cy + a[1], cz + a[0], edge,
                    cx, cy + b[1], cz + b[0], edge);
        }
    }

    private static void quadRing(VertexConsumer vc, PoseStack.Pose pose,
                                 float ax, float ay, float az,
                                 float bx, float by, float bz,
                                 float cx, float cy, float cz,
                                 float dx, float dy, float dz,
                                 int ca, int cb, int cc, int cd) {
        tri(vc, pose, ax, ay, az, ca, bx, by, bz, cb, cx, cy, cz, cc);
        tri(vc, pose, ax, ay, az, ca, cx, cy, cz, cc, dx, dy, dz, cd);
    }

    private static void tri(VertexConsumer vc, PoseStack.Pose pose,
                            float ax, float ay, float az, int ca,
                            float bx, float by, float bz, int cb,
                            float cx, float cy, float cz, int cc) {
        vc.addVertex(pose, ax, ay, az).setColor(ca);
        vc.addVertex(pose, bx, by, bz).setColor(cb);
        vc.addVertex(pose, cx, cy, cz).setColor(cc);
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
}
