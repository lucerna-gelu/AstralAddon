package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.gui.SpectralScreenOverlay;
import com.fly.astraladdon.common.spectral.SpectralAuthority;
import com.fly.astraladdon.common.visual.SpectralEffect;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class SpectralEffects {

    private static final ColorWrapper SPECTRAL_CYAN = ColorWrapper.of(88, 166, 255);
    private static final ColorWrapper SPECTRAL_VIOLET = ColorWrapper.of(140, 91, 255);
    private static final ColorWrapper SPECTRAL_CORE = ColorWrapper.of(232, 247, 255);

    private static ClientLevel effectLevel;

    public static void clear() {
        SpectralTraces.clear();
        SpectralPlayerLayer.clear();
        SpectralScreenOverlay.clear();
    }

    public static void play(SpectralEffect effect, RandomSource random) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (effectLevel != level) {
            clear();
            effectLevel = level;
        }
        Vec3 pos = effect.position();
        if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(pos) > 64.0D * 64.0D) {
            return;
        }
        switch (effect.kind()) {
            case GRANT -> {
                SpectralTraces.spawnAdaptationRing(effect, random);
                spawnBurst(pos, 36, 0.15D, 0.22F, 26, random);
            }
            case ADAPT_COMPLETE -> {
                SpectralTraces.spawnAdaptationRing(effect, random);
                spawnBurst(pos, 22, 0.13D, 0.18F, 20, random);
            }
            case ADAPT_STEP -> {
                SpectralTraces.spawnAdaptationRing(effect, random);
                dust(pos, new Vec3(0.0D, 0.03D, 0.0D), 5 + Math.round(effect.progress() * 5.0F), random);
            }
            case PHASE_PASS, PHASE_SHIFT -> SpectralTraces.impact(effect, random);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        effectLevel = null;
        SpectralAuthority.clearClientState();
    }

    @SubscribeEvent
    public static void onBlockOverlay(RenderBlockScreenEffectEvent event) {
        if (event.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.BLOCK
                && SpectralAuthority.has(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != effectLevel) {
            clear();
            effectLevel = mc.level;
        }
        if (effectLevel == null || mc.isPaused()) return;

        SpectralTraces.tick(mc, effectLevel);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            SpectralPlayerLayer.beginFrame();
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            SpectralPlayerLayer.endCapture();
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != effectLevel || effectLevel == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        SpectralTraces.collectAfterimages(event.getCamera(), partial);
        if (!SpectralTraces.isEmpty()) {
            SpectralTraces.render(mc.renderBuffers().bufferSource(), effectLevel, event.getCamera(), partial);
        }
    }

    static void dust(Vec3 center, Vec3 drift, int count, RandomSource random) {
        int scaled = particleCount(center, count);
        for (int i = 0; i < scaled; i++) {
            Vector3 offset = Vector3.random(random).normalize().multiply(0.13D);
            ColorWrapper tint;
            if (i % 3 == 0) {
                tint = SPECTRAL_CORE;
            } else if (i % 2 == 0) {
                tint = SPECTRAL_CYAN;
            } else {
                tint = SPECTRAL_VIOLET;
            }
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(center).add(offset))
                    .color(FXColorFunction.constant(tint))
                    .setScale(0.09F + random.nextFloat() * 0.08F)
                    .setAlpha(0.76F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(drift).add(offset.multiply(0.24D)))
                    .setMaxAge(7 + random.nextInt(5));
        }
    }

    private static int particleCount(Vec3 center, int count) {
        Minecraft mc = Minecraft.getInstance();
        double distSq = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(center);
        ParticleStatus setting = mc.options.particles().get();
        if (distSq > 32.0D * 32.0D || setting == ParticleStatus.MINIMAL) return 0;
        if (setting != ParticleStatus.ALL || distSq > 16.0D * 16.0D) {
            count = (count + 1) / 2;
        }
        return count;
    }

    private static void spawnBurst(Vec3 center, int count, double speed, float scale, int maxAge, RandomSource rng) {
        int scaled = particleCount(center, count);
        for (int i = 0; i < scaled; i++) {
            Vector3 dir = Vector3.random(rng).normalize().multiply(speed * (0.45D + rng.nextDouble() * 0.95D));
            ColorWrapper tint = switch (i % 3) {
                case 0 -> SPECTRAL_CORE;
                case 1 -> SPECTRAL_CYAN;
                default -> SPECTRAL_VIOLET;
            };
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(center))
                    .color(FXColorFunction.constant(tint))
                    .setScale(scale * (0.65F + rng.nextFloat() * 0.55F))
                    .setAlpha(0.92F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(dir)
                    .setMaxAge(maxAge + rng.nextInt(10));
        }
    }
}
