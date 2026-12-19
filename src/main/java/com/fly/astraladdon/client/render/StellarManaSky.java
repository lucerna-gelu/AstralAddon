package com.fly.astraladdon.client.render;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.lib.ShadersAS;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class StellarManaSky {
    public static final ResourceLocation FOUR_POINT_STAR = AstralAddon.key("textures/gui/four_point_star.png");
    // The texture has an extra transparent column and row on the right and bottom.
    public static final float FOUR_POINT_STAR_ANCHOR = 15.5F / 32F;

    private static final float[] STAR_CHARGE = new float[StellarMana.MAX_DISPLAY_STARS];
    private static CachedLayout field;
    private static LocalPlayer trackedPlayer;
    private static int displayedCapacity;
    private static int displayedStarCapacity;
    private static long displayedPrimarySeed;
    private static long displayedGlimmerSeed;
    private static double previousMana;
    private static double displayedMana;
    private static double previousStars;
    private static double displayedStars;
    private static double lastTargetStars;

    private StellarManaSky() {}

    public static void clear() {
        trackedPlayer = null;
        field = null;
        StellarSkyEffects.clear();
    }

    public static float background(float original) {
        // The sky mana field replaces ordinary background stars so dark regions stay empty.
        return Minecraft.getInstance().player == null ? original : 0;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client.isPaused()) return;
        StellarSkyEffects.tick();
        var player = client.player;
        var state = player == null || !StellarMana.isUnlocked(player)
                ? null : player.getExistingDataOrNull(AttachmentsAA.STELLAR_MANA);
        if (state == null) {
            if (trackedPlayer != null) {
                trackedPlayer = null;
                StellarSkyEffects.clear();
            }
            return;
        }
        if (player != trackedPlayer) {
            trackedPlayer = player;
            StellarSkyEffects.clear();
            snapToState(state);
            return;
        }
        if (state.capacity() != displayedCapacity || state.starCapacity() != displayedStarCapacity) {
            snapToState(state);
            return;
        }

        // Glimmer (background stars): 1 point = 1 star scattered randomly across the whole sky.
        if (displayedGlimmerSeed != state.glimmerOrderSeed()) {
            displayedGlimmerSeed = state.glimmerOrderSeed();
            // A fresh random order starts from full glimmer even if refill and spend arrived in one tick.
            displayedMana = state.capacity();
        }
        previousMana = displayedMana;
        double manaDiff = state.mana() - displayedMana;
        double maxManaStep = Math.max(25.0, state.capacity() / 40.0);
        double manaStep = Math.min(maxManaStep, Math.max(1.5, Math.abs(manaDiff) / 7.0));
        displayedMana += Mth.clamp(manaDiff, -manaStep, manaStep);
        if (displayedMana < previousMana) {
            int bgCount = StellarSkyField.backgroundCount(state.capacity());
            double oldLit = state.litBackgroundStars(previousMana, bgCount);
            double newLit = state.litBackgroundStars(displayedMana, bgCount);
            int highest = Math.min(bgCount - 1, Mth.ceil(oldLit - 0.35) - 1);
            int lowest = Math.max(0, Mth.ceil(newLit - 0.35));
            if (highest >= lowest) {
                var sky = layout(state);
                boolean crowded = (highest - lowest + 1) > 12;
                for (int rank = highest; rank >= lowest; rank--) {
                    StellarSkyEffects.spawnGlimmer(sky.starByRank()[rank], crowded);
                }
            }
        }

        // Bright stars (primaries): independent pool with dedicated sky collapse & pulse VFX.
        if (displayedPrimarySeed != state.skyOrderSeed()) {
            displayedPrimarySeed = state.skyOrderSeed();
            displayedStars = state.starCapacity();
            lastTargetStars = state.starCapacity();
        }
        if (state.stars() < lastTargetStars) {
            var sky = layout(state);
            int count = state.displayedStars();
            boolean spawned = false;
            for (int rank = count - 1; rank >= 0; rank--) {
                if (state.starCharge(lastTargetStars, rank) > 0.5F && state.starCharge(state.stars(), rank) <= 0.5F) {
                    StellarSkyEffects.spawnPrimary(sky.primaryByRank()[rank]);
                    spawned = true;
                }
            }
            if (!spawned && Mth.floor(state.stars()) < Mth.floor(lastTargetStars)) {
                for (int rank = count - 1; rank >= 0; rank--) {
                    if (state.starCharge(lastTargetStars, rank) > state.starCharge(state.stars(), rank)) {
                        StellarSkyEffects.spawnPrimary(sky.primaryByRank()[rank]);
                        break;
                    }
                }
            }
        }
        lastTargetStars = state.stars();
        previousStars = displayedStars;
        double starStep = state.displayStarUnit() / 6.0;
        displayedStars += Mth.clamp(state.stars() - displayedStars, -starStep, starStep);
    }

    private static void snapToState(StellarMana state) {
        displayedCapacity = state.capacity();
        displayedStarCapacity = state.starCapacity();
        displayedPrimarySeed = state.skyOrderSeed();
        displayedGlimmerSeed = state.glimmerOrderSeed();
        previousMana = displayedMana = state.mana();
        previousStars = displayedStars = lastTargetStars = state.stars();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        var client = Minecraft.getInstance();
        var player = client.player;
        var level = client.level;
        if (level == null || player == null || level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL
                || player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS)
                || client.gui.getBossOverlay().shouldCreateWorldFog()
                || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        var unlockedState = StellarMana.isUnlocked(player) ? player.getExistingDataOrNull(AttachmentsAA.STELLAR_MANA) : null;
        boolean awakened = unlockedState != null;
        // Before attunement, draw the initial 300 background stars at full brightness without bright stars.
        var state = awakened ? unlockedState : StellarMana.INITIAL;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        double mana = awakened ? interpolatedMana(state, player, partial) : state.capacity();
        double stars = awakened ? interpolatedStars(state, player, partial) : 0;
        boolean hasEffects = awakened && StellarSkyEffects.hasActive();
        if (mana <= 0 && stars <= 0 && !hasEffects) return;
        float night = Mth.clamp(level.getStarBrightness(partial) * 2F, 0, 1) * (1 - level.getRainLevel(partial));
        if (night <= 0) return;

        var sky = layout(state);
        int bgCount = StellarSkyField.backgroundCount(state.capacity());
        double litBackgroundStars = state.litBackgroundStars(mana, bgCount);
        int primaryCount = state.displayedStars();
        if (awakened) {
            for (int rank = 0; rank < primaryCount; rank++) {
                STAR_CHARGE[rank] = state.starCharge(stars, rank);
            }
        }
        float animationTime = level.getGameTime() % 20000L + partial;

        float prevFogStart = RenderSystem.getShaderFogStart();
        float prevFogEnd = RenderSystem.getShaderFogEnd();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        FogRenderer.setupNoFog();

        try {
            if (litBackgroundStars > 0) drawBackground(sky, litBackgroundStars, night, animationTime);
            if (awakened && stars > 0) drawPrimaries(sky, night, animationTime);
            if (hasEffects) StellarSkyEffects.render(night, partial);
        } finally {
            RenderSystem.setShaderFogStart(prevFogStart);
            RenderSystem.setShaderFogEnd(prevFogEnd);
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void drawBackground(StellarSkyField.Layout sky, double litStars, float night, float animationTime) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = null;
        for (var star : sky.stars()) {
            int alpha = (int) (night * star.alpha(litStars, animationTime) * 255);
            if (alpha <= 0) continue;
            if (buffer == null) {
                buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            }
            int color = alpha << 24 | star.color();
            for (Vec3 point : star.vertices()) {
                buffer.addVertex((float) point.x, (float) point.y, (float) point.z).setColor(color);
            }
        }
        if (buffer != null) BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void drawPrimaries(StellarSkyField.Layout sky, float night, float animationTime) {
        BufferBuilder buffer = null;
        for (var star : sky.primaries()) {
            int alpha = (int) (night * star.alpha(STAR_CHARGE[star.rank()], animationTime) * 255);
            if (alpha <= 0) continue;
            if (buffer == null) {
                buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            }
            int color = alpha << 24 | 0xD6EEFF;
            var vertices = star.vertices();
            vertex(buffer, vertices[0], 0, 0, color);
            vertex(buffer, vertices[1], 0, 1, color);
            vertex(buffer, vertices[2], 1, 1, color);
            vertex(buffer, vertices[3], 1, 0, color);
        }
        if (buffer != null) {
            RenderSystem.setShader(ShadersAS::getPositionColorTexAlphaShader);
            RenderSystem.setShaderTexture(0, FOUR_POINT_STAR);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        }
    }

    private static void vertex(BufferBuilder buffer, Vec3 point, float u, float v, int color) {
        buffer.addVertex((float) point.x, (float) point.y, (float) point.z).setUv(u, v).setColor(color);
    }

    public static float hudStarCharge(StellarMana state, int site, float partial) {
        return state.starCharge(interpolatedStars(state, Minecraft.getInstance().player, partial),
                hudStarRank(state, site));
    }

    public static int hudStarRank(StellarMana state, int site) {
        return layout(state).rankBySite()[site];
    }

    public static double hudDisplayedMana(StellarMana state, float partial) {
        return interpolatedMana(state, Minecraft.getInstance().player, partial);
    }

    private static double interpolatedMana(StellarMana state, LocalPlayer player, float partial) {
        if (player != trackedPlayer || state.capacity() != displayedCapacity || state.starCapacity() != displayedStarCapacity) {
            return state.mana();
        }
        return state.glimmerOrderSeed() == displayedGlimmerSeed
                ? Mth.lerp(partial, previousMana, displayedMana) : state.capacity();
    }

    private static double interpolatedStars(StellarMana state, LocalPlayer player, float partial) {
        if (player != trackedPlayer || state.capacity() != displayedCapacity || state.starCapacity() != displayedStarCapacity) {
            return state.stars();
        }
        return state.skyOrderSeed() == displayedPrimarySeed
                ? Mth.lerp(partial, previousStars, displayedStars) : state.starCapacity();
    }

    private static StellarSkyField.Layout layout(StellarMana state) {
        int primaryCount = state.displayedStars();
        long primarySeed = state.skyOrderSeed();
        int backgroundCount = StellarSkyField.backgroundCount(state.capacity());
        long glimmerSeed = state.glimmerOrderSeed();
        if (field == null || field.primaryCount() != primaryCount || field.primarySeed() != primarySeed
                || field.backgroundCount() != backgroundCount || field.glimmerSeed() != glimmerSeed) {
            field = new CachedLayout(primaryCount, primarySeed, backgroundCount, glimmerSeed,
                    StellarSkyField.create(primaryCount, primarySeed, backgroundCount, glimmerSeed));
        }
        return field.layout();
    }

    private record CachedLayout(int primaryCount, long primarySeed, int backgroundCount, long glimmerSeed,
                                StellarSkyField.Layout layout) {}
}
