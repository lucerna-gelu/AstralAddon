package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.guidingstar.Coronation;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual.ClientSession;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual.Phase;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.fly.astraladdon.common.guidingstar.WishEffectPalette;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EntityVisualFX;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXMotionFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.sky.constellation.SkyConstellationPosition;
import hellfirepvp.astralsorcery.client.sky.constellation.SkyConstellationPositionLoader;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.client.util.EffectUtil;
import hellfirepvp.astralsorcery.client.util.camera.CameraManager;
import hellfirepvp.astralsorcery.client.util.camera.CameraPersistencyFunction;
import hellfirepvp.astralsorcery.client.util.camera.CameraTransformerPlayerFocus;
import hellfirepvp.astralsorcery.client.util.camera.CameraUtil;
import hellfirepvp.astralsorcery.client.util.camera.CameraViewEntity;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.level.LevelSkyHandler;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static com.fly.astraladdon.common.guidingstar.Coronation.*;

/**
 * Authentic Astral Sorcery-styled visual choreography and first-person-to-finale camera
 * for the Sovereign Coronation ceremony, plus active-sky pillar illumination on return visits.
 */
public final class CoronationEffects {
    private static final BladeAttunement[] ORDER = BladeAttunement.values();

    // Matches SkyConstellationRenderer.java constants 1:1 (scaled proportionally to DOME_RADIUS = 42.0)
    private static final float YAW_PER_X = -0.35F;
    private static final float PITCH_PER_Y = 0.35F;
    private static final double SKY_RADIUS = 36.5;

    // Heaven-to-earth vertical span cleanly spanning the entire 42-block cosmos dome top-to-bottom
    private static final double BEAM_BOTTOM_OFFSET = -34.0;
    private static final double BEAM_TOP_OFFSET = 38.0;

    // Fallback matching AstralSorcery (10) + AstralAddon (2) constellation_positions.json
    private static final float[][] FALLBACK_SKY_POSITIONS = {
            {90F, 30F}, {140F, 40F}, {60F, 50F}, {100F, 55F},
            {30F, 42F}, {240F, 35F}, {300F, 30F}, {210F, 50F},
            {275F, 45F}, {330F, 45F}, {167F, 60F}, {350F, 62F}
    };

    private static final ColorWrapper SOVEREIGN_BEAM_OUTER = ColorWrapper.of(64, 146, 255);
    private static final ColorWrapper SOVEREIGN_BEAM_CORE = ColorWrapper.of(172, 228, 255);
    private static final ColorWrapper SOVEREIGN_GOLD = ColorWrapper.of(246, 224, 156);

    private static final ResourceLocation TEX_STAR_1 =
            ResourceLocation.fromNamespaceAndPath("astralsorcery", "textures/environment/star_1.png");
    private static final ResourceLocation TEX_STAR_LINE =
            ResourceLocation.fromNamespaceAndPath("astralsorcery", "textures/environment/star_line.png");

    private static final RenderType SKY_CONSTELLATION_STAR = RenderType.create(
            AstralAddon.key("coronation_sky_star").toString(),
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(TEX_STAR_1)
                    .blend(Blending.ADDITIVE_ALPHA)
                    .disableDepthMask()
                    .disableCull()
                    .particleShaderTarget()
                    .build());

    private static final RenderType SKY_CONSTELLATION_LINE = RenderType.create(
            AstralAddon.key("coronation_sky_line").toString(),
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(TEX_STAR_LINE)
                    .blend(Blending.ADDITIVE_ALPHA)
                    .disableDepthMask()
                    .disableCull()
                    .particleShaderTarget()
                    .build());

    /** Translucent jewel-tinted contrast aura for floating constellation glyphs hovering off the 4 capital faces (no box!). */
    private static final RenderType FLOATING_SIGIL_AURA = RenderType.create(
            AstralAddon.key("coronation_floating_sigil_aura").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ALPHA)
                    .build());

    /** Luminous additive starlight core for the floating constellation glyphs hovering off the 4 capital faces. */
    private static final RenderType FLOATING_SIGIL_CORE = RenderType.create(
            AstralAddon.key("coronation_floating_sigil_core").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ADDITIVE_ALPHA)
                    .particleShaderTarget()
                    .build());

    private static CameraTransformerPlayerFocus cameraFlight;
    private static CeremonyCamera activeCamera;
    private static ClientSession cameraSession;

    private CoronationEffects() {}

    static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(SKY_CONSTELLATION_STAR);
        event.registerRenderBuffer(SKY_CONSTELLATION_LINE);
        event.registerRenderBuffer(FLOATING_SIGIL_AURA);
        event.registerRenderBuffer(FLOATING_SIGIL_CORE);
    }

    static boolean isSovereign(ClientSession s) {
        return s != null && s.wishPalette.whisperMotif() == WishEffectPalette.WhisperMotif.SOVEREIGN;
    }

    /** Hides local player mesh while the first-person ceremony camera sits inside their eye position. */
    static boolean shouldHideLocalPlayer(Player player) {
        if (activeCamera == null || cameraFlight == null) return false;
        var local = Minecraft.getInstance().player;
        if (player != local || local == null) return false;
        return activeCamera.isFirstPerson();
    }

    /** True once the Astriform Artifact + Guiding Star merge climax has raised the central light pillar. */
    static boolean hasCentralPillar(ClientSession s, long now) {
        if (!isSovereign(s)) return false;
        return switch (s.phase) {
            case FULFILLING -> (now - s.clientPhaseTick) >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK;
            case CORONATION_WAIT, CORONATION_CEREMONY -> true;
            default -> false;
        };
    }

    static float ceremonyAge(ClientSession s, long now, float partial) {
        if (!isSovereign(s)) return -1F;
        if (s.phase == Phase.CORONATION_CEREMONY) {
            return Math.max(0F, now - s.clientPhaseTick + partial);
        }
        if (s.phase == Phase.COMPLETED || s.phase == Phase.RETURNING) {
            return END + 10F;
        }
        return -1F;
    }

    static float skyPulse(ClientSession s, long now, float partial) {
        float age = ceremonyAge(s, now, partial);
        if (age < OPEN + SUMMON) return 0F;
        if (age >= CLIMAX) {
            return 1F - smooth((age - CLIMAX) / 28F);
        }
        if (age >= FINALE) {
            return 0.32F * smooth((age - FINALE) / CONVERGE);
        }
        float beatT = (age - OPEN) % BEAT;
        if (beatT < SUMMON) return 0F;
        return (1F - smooth((beatT - SUMMON) / 11F)) * 0.72F;
    }

    /** True when the player already holds Sovereign authority and constellation {@code index} is active in tonight's sky. */
    static boolean isTonightActivePillar(ClientSession s, int index) {
        if (s == null || !s.courtyardUnlocked || isSovereign(s) || index < 0 || index >= COUNT) return false;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !Sovereign.crowned(mc.player)) return false;
        return isConstellationActiveInSky(mc.level, index);
    }

    private static boolean isConstellationActiveInSky(Level level, int index) {
        return LevelSkyHandler.getContext(level)
                .map(ctx -> ctx.getConstellationHandler().isCurrentlyActive(ORDER[index].constellation()))
                .orElse(false);
    }

    /** Unified 0..1 lit progress for pillar {@code index}: either seated during Coronation, or active tonight on return visits! */
    static float pillarLitProgress(ClientSession s, int index, long now, float partial) {
        if (s == null || index < 0 || index >= COUNT) return 0F;
        if (isSovereign(s)) {
            float age = ceremonyAge(s, now, partial);
            if (age < 0F) return 0F;
            if (age >= FINALE) return 1F;
            float localT = age - (OPEN + index * BEAT);
            if (localT < SUMMON) return 0F;
            return smooth((localT - SUMMON) / 7F);
        }
        if (isTonightActivePillar(s, index)) {
            float cElapsed = now - s.courtyardUnlockTick + partial;
            return smooth((cElapsed - (50F + index * 2.2F)) / 14F);
        }
        return 0F;
    }

    /** Pillar crown 4-pointed star color: cyan normally, constellation color once seated or active tonight after crowning. */
    static int pillarStarColor(ClientSession s, int index, int baseColor, long now, float partial) {
        float lit = pillarLitProgress(s, index, now, partial);
        if (lit <= 0.001F) return baseColor;
        int cstRgb = ORDER[index].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
        return FastColor.ARGB32.lerp(lit, baseColor, cstRgb) & 0xFFFFFF;
    }

    static double pillarStarRadius(ClientSession s, int index, double baseRadius, long now, float partial) {
        float lit = pillarLitProgress(s, index, now, partial);
        if (lit <= 0.001F) return baseRadius;
        float age = ceremonyAge(s, now, partial);
        float pop = 0F;
        if (age >= OPEN && age < FINALE) {
            float localT = age - (OPEN + index * BEAT);
            if (localT >= SUMMON && localT < BEAT) {
                pop = (1F - smooth((localT - SUMMON) / 10F)) * 0.18F;
            }
        }
        return Mth.lerp(lit, baseRadius, 0.30) + pop;
    }

    static float pillarStarFlare(ClientSession s, int index, float baseFlare, long now, float partial) {
        float lit = pillarLitProgress(s, index, now, partial);
        if (lit <= 0.001F) return baseFlare;
        return Mth.lerp(lit, baseFlare, 0.90F);
    }

    static void stop() {
        var old = cameraFlight;
        cameraFlight = null;
        activeCamera = null;
        cameraSession = null;
        if (old != null && Minecraft.getInstance().player != null) {
            CameraManager.getInstance().removeTransformer(old);
        }
    }

    // === Client Tick: Camera, Persistent Heaven-to-Earth Beams & Player-Homing Particles ===

    static void tick(ClientSession s, long now) {
        if (s != cameraSession) stop();
        var level = Minecraft.getInstance().level;
        if (s == null || level == null) {
            stop();
            return;
        }
        RandomSource rng = level.random;
        GuidingStarGeometry g = s.geometry;
        Vec3 center = g.courtyardCenter();

        // 0. Return Visit Ambient Lighting + Permanent Courtyard Blade Orbit Wake
        if (!isSovereign(s)) {
            stop();
            if (s.courtyardUnlocked && s.phase != Phase.RETURNING) {
                if (Sovereign.crowned(Minecraft.getInstance().player)) {
                    tickReturnVisitActivePillars(s, g, level, now, rng);
                }
                if (s.phase == Phase.IN_COURTYARD || s.phase == Phase.FULFILLING || s.phase == Phase.COMPLETED) {
                    tickCourtyardBladeWake(s, level, center, now, rng, false, 0.165);
                }
            }
            return;
        }

        // 1. Central Heaven-to-Earth Starlight Pillar:
        //    - Active during FULFILLING (post-climax), CORONATION_WAIT, and Finale Acts 3 & 4 (3rd-person camera).
        //    - Suppressed during Acts 1 & 2 (age < FINALE) while the player stands inside it in free-look first person so it never blocks vision!
        if (hasCentralPillar(s, now)) {
            boolean inCeremony = s.phase == Phase.CORONATION_CEREMONY;
            long cAge = inCeremony ? Math.max(0L, now - s.clientPhaseTick) : -1L;
            boolean freeFirstPerson = inCeremony && cAge < FINALE;
            if (!freeFirstPerson) {
                boolean inFinale = inCeremony && cAge >= FINALE && cAge < END - 18;
                boolean postClimax = inCeremony && cAge >= CLIMAX;
                tickCentralPillarVfx(center, now, inFinale, postClimax, rng);
            } else if ((now & 3L) == 0L) {
                // Subtle ankle-level floor starlight shimmer only (keeps eye-level 360° view completely unobstructed!)
                double ang = rng.nextDouble() * Math.TAU;
                double rad = 0.85 + rng.nextDouble() * 0.75;
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(center.x + Math.cos(ang) * rad, center.y + 0.08, center.z + Math.sin(ang) * rad))
                        .color(FXColorFunction.constant(SOVEREIGN_BEAM_CORE))
                        .setScale(0.16F + rng.nextFloat() * 0.10F)
                        .setAlpha(0.55F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(-Math.sin(ang) * 0.015, 0.018, Math.cos(ang) * 0.015))
                        .setMaxAge(16 + rng.nextInt(8));
            }
        }

        // 2. Active Ceremony: First-Person-to-Finale Camera + Persistent Heaven-to-Earth Pillar Beams + Homing Motes
        if (s.phase != Phase.CORONATION_CEREMONY) {
            stop();
            return;
        }

        long age = Math.max(0L, now - s.clientPhaseTick);
        if (age >= END) {
            stop();
            return;
        }

        // Acts 1 & 2 (age < FINALE): NO camera lock — player looks around freely!
        // Acts 3 & 4 (FINALE <= age < END): smoothly lock & pull back into panoramic 3rd-person orbit.
        if (age >= FINALE) {
            if (cameraFlight == null) {
                cameraSession = s;
                activeCamera = new CeremonyCamera(s);
                cameraFlight = new CameraTransformerPlayerFocus(activeCamera, new CameraPersistencyFunction.Simple());
                CameraManager.getInstance().addTransformer(cameraFlight);
            }
        } else {
            stop();
        }

        Vec3 playerCenter = center.add(0, 1.15 + Coronation.playerLift(age), 0);
        Vector3 playerTarget = new Vector3(playerCenter);

        // Per-constellation sky-to-pillar particle drain (no beam!) -> pillar eruption -> homing motes to player
        if (age >= OPEN && age < FINALE) {
            long beatElapsed = age - OPEN;
            int idx = (int) (beatElapsed / BEAT);
            int localT = (int) (beatElapsed % BEAT);
            if (idx >= 0 && idx < COUNT) {
                BaseConstellation cst = ORDER[idx].constellation();
                ColorWrapper cstColor = cst.getConstellationColor();
                ColorWrapper cstBright = cstColor.brighter();
                Vec3 pillarBase = g.pillarBase(idx);
                Vec3 pillarCrown = pillarBase.add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0);

                // Sky constellation emits starlight particles straight into the pillar while dimming out
                if (localT < SUMMON - 2) {
                    spawnSkyToPillarParticles(g, idx, pillarCrown, cst, cstColor, cstBright, rng, 6);
                }

                // Initial Heaven-to-Earth Eruption when the sky constellation finishes draining!
                if (localT == SUMMON) {
                    spawnPillarBurstEruption(pillarBase, cstColor, cstBright, rng);
                    spawnHomingParticlesToPlayer(pillarBase, playerTarget, cstColor, cstBright, rng, 22);
                } else if (localT > SUMMON) {
                    spawnHomingParticlesToPlayer(pillarBase, playerTarget, cstColor, cstBright, rng, 3);
                }
            }
        }

        // PERMANENT Heaven-to-Earth Constellation Beams for EVERY seated pillar until the final fade!
        int seated = Coronation.seatedCount(age);
        if (seated > 0 && age < END - 28) {
            boolean boostFinale = age >= FINALE && age < CLIMAX + 40;
            for (int i = 0; i < seated; i++) {
                if ((now + i * 2L) % 24L == 0L) {
                    ColorWrapper col = ORDER[i].constellation().getConstellationColor();
                    spawnPersistentHeavenEarthBeam(g.pillarBase(i), col, col.brighter(), boostFinale);
                }
            }
        }

        // Every activated pillar continuously sends homing constellation particles toward the player!
        if (seated > 0 && age < FINALE) {
            int activeSamples = Math.min(seated, 2);
            for (int k = 0; k < activeSamples; k++) {
                int pIdx = (int) ((now * 2L + k) % seated);
                ColorWrapper col = ORDER[pIdx].constellation().getConstellationColor();
                spawnHomingParticlesToPlayer(g.pillarBase(pIdx), playerTarget, col, col.brighter(), rng, 1);
            }
        }

        // Precessing 3D starlight halo rings around the player
        if (seated >= 3 && age < END - 26) {
            int ringCount = age >= FINALE ? 5 : (seated >= 8 ? 2 : 1);
            spawnPlayerOrbitRings(playerCenter, age, seated, ringCount, rng);
        }

        // Act 3: Massive 12-Constellation Particle Infusion into Player + Fast Inner-Ring Blade Orbit (NO rays!)
        if (age >= FINALE && age < CLIMAX) {
            long fT = age - FINALE;

            // Beat 3A (0..48t): Sweeping circular harmonic cascade around all 12 glowing pillars as camera pulls back!
            if (fT < 48 && fT % 4 == 0) {
                int idx = (int) (fT / 4);
                if (idx >= 0 && idx < COUNT) {
                    ColorWrapper col = ORDER[idx].constellation().getConstellationColor();
                    ColorWrapper bright = col.brighter();
                    Vec3 pCrown = g.pillarBase(idx).add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0);
                    EffectHelper.of(EffectTemplatesAS.ATTUNEMENT_RELAY_FLARE)
                            .spawn(new Vector3(pCrown))
                            .color(FXColorFunction.constant(bright))
                            .setScale(1.85F)
                            .setAlpha(0.84F)
                            .alpha(FXAlphaFunction.FADE_OUT)
                            .setMaxAge(22);
                    spawnHomingParticlesToPlayer(g.pillarBase(idx), playerTarget, col, bright, rng, 10);
                }
            }

            // Continuous torrential particle infusion from ALL 12 pillars directly into the player's chest!
            int infusionStreams = fT >= 48 ? 18 : 8;
            for (int m = 0; m < infusionStreams; m++) {
                int i = (int) ((now * 5L + m) % COUNT);
                ColorWrapper col = ORDER[i].constellation().getConstellationColor();
                spawnHomingParticlesToPlayer(g.pillarBase(i), playerTarget, col, col.brighter(), rng, 1);
            }
        }

        // Sparkling stardust wake strictly BEHIND the rendered Fated Star (and twin Dark Sword after CLIMAX) on the inner ring!
        if (age >= FINALE && age < END - 14) {
            tickCourtyardBladeWake(s, level, center, now, rng, age < CLIMAX + 104, Coronation.bladeAngularSpeed(age));
        }

        // Act 4: Crowning Supernova & Regal 8-Second Sovereign Showcase (CLIMAX .. END, 160 ticks)
        if (age == CLIMAX) {
            spawnFinaleSupernova(g, center, rng);
        }

        // Gentle lingering infusion motes right after CLIMAX + drifting 12-color stardust snow
        if (age > CLIMAX && age < CLIMAX + 36) {
            for (int m = 0; m < 4; m++) {
                int i = (int) ((now * 3L + m) % COUNT);
                ColorWrapper col = ORDER[i].constellation().getConstellationColor();
                spawnHomingParticlesToPlayer(g.pillarBase(i), playerTarget, col, col.brighter(), rng, 1);
            }
        }

        if (age > CLIMAX && age < END - 14) {
            int flakes = age < CLIMAX + 95 ? 6 : 3;
            for (int i = 0; i < flakes; i++) {
                double ang = rng.nextDouble() * Math.TAU;
                double rad = rng.nextDouble() * 12.0;
                Vector3 at = new Vector3(
                        center.x + Math.cos(ang) * rad,
                        center.y + 0.8 + rng.nextDouble() * 11.0,
                        center.z + Math.sin(ang) * rad);
                ColorWrapper col = ORDER[rng.nextInt(COUNT)].constellation().getConstellationColor().brighter();
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(at)
                        .color(FXColorFunction.constant(i == 0 ? ColorWrapper.WHITE : col))
                        .setAlpha(0.76F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setScale(0.24F + rng.nextFloat() * 0.16F)
                        .setMotion(new Vector3(
                                (rng.nextDouble() - 0.5) * 0.025,
                                -0.014 + rng.nextDouble() * 0.018,
                                (rng.nextDouble() - 0.5) * 0.025))
                        .setMaxAge(55 + rng.nextInt(30));
            }
        }
    }

    /** Spawns luminous starlight particles draining directly from the sky constellation's stars down into the pillar top. */
    private static void spawnSkyToPillarParticles(GuidingStarGeometry g, int index, Vec3 pillarCrown,
                                                  BaseConstellation cst, ColorWrapper col, ColorWrapper bright,
                                                  RandomSource rng, int count) {
        SkySlot slot = matchSkySlotsToPillars(g)[index];
        Vec3 domeCenterWorld = g.courtyardCenter().add(0, 2.0, 0);
        List<StarLocation> starList = new ArrayList<>(cst.getStars());
        if (starList.isEmpty()) return;

        Vector3 targetVec = new Vector3(pillarCrown);
        for (int i = 0; i < count; i++) {
            StarLocation sl = starList.get(rng.nextInt(starList.size()));
            Vec3 origin = skyStarWorld(domeCenterWorld, slot.yaw, slot.pitch, sl);
            Vec3 toPillar = pillarCrown.subtract(origin);
            double dist = Math.max(1.0, toPillar.length());
            Vec3 dir = toPillar.scale(1.0 / dist);
            Vec3 perp = dir.cross(new Vec3(0, 1, 0));
            if (perp.lengthSqr() < 1.0E-4) perp = new Vec3(1, 0, 0);
            perp = perp.normalize();

            double speed = 1.05 + rng.nextDouble() * 0.45;
            double scatter = (rng.nextDouble() - 0.5) * 0.42;
            Vector3 launchVel = new Vector3(
                    dir.x * speed + perp.x * scatter,
                    dir.y * speed + (rng.nextDouble() - 0.5) * 0.28,
                    dir.z * speed + perp.z * scatter);
            Vector3 spawnPos = new Vector3(
                    origin.x + (rng.nextDouble() - 0.5) * 0.7,
                    origin.y + (rng.nextDouble() - 0.5) * 0.7,
                    origin.z + (rng.nextDouble() - 0.5) * 0.7);
            float sz = 0.34F + rng.nextFloat() * 0.22F;
            int maxAge = 24 + rng.nextInt(9);
            ColorWrapper tint = (i % 3 == 0) ? ColorWrapper.WHITE : (i % 2 == 0 ? bright : col);

            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(spawnPos)
                    .color(FXColorFunction.constant(tint))
                    .setAlpha(0.92F)
                    .alpha(FXAlphaFunction.proximity(targetVec::copy, 1.55F))
                    .setScale(sz)
                    .setMotion(launchVel)
                    .motion(FXMotionFunction.target(targetVec::copy, 0.21F))
                    .setMaxAge(maxAge);

            if (tint != ColorWrapper.WHITE) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(spawnPos.copy())
                        .color(FXColorFunction.WHITE)
                        .setAlpha(0.95F)
                        .alpha(FXAlphaFunction.proximity(targetVec::copy, 1.55F))
                        .setScale(sz * 0.38F)
                        .setMotion(launchVel.copy())
                        .motion(FXMotionFunction.target(targetVec::copy, 0.21F))
                        .setMaxAge(maxAge);
            }
        }
    }

    /** Ambient starlight radiance on active-sky pillars when a crowned player returns for other wishes. */
    private static void tickCourtyardBladeWake(ClientSession s, Level level, Vec3 center, long now,
                                               RandomSource rng, boolean intense, double omega) {
        var box = new net.minecraft.world.phys.AABB(center, center).inflate(12.5);
        var blades = level.getEntitiesOfClass(AstralBladeEntity.class, box,
                b -> b.isAlive() && !b.isEcho() && b.visualOwner() == s.ownerId
                        && !b.isRecalled() && !b.isVoidHidden());
        if (blades.isEmpty()) return;
        for (AstralBladeEntity blade : blades) {
            Vec3 bladePos = blade.position();
            double dx = bladePos.x - center.x;
            double dz = bladePos.z - center.z;
            double rad = Math.hypot(dx, dz);
            if (rad < 4.8) continue;
            double headAng = Math.atan2(dz, dx);
            double hiltAng = headAng - 0.36 / rad;
            int wakeCount = intense ? 4 : 2;
            boolean dark = blade.isDarkTwin();
            for (int w = 0; w < wakeCount; w++) {
                double backAng = hiltAng - (w / (double) wakeCount) * omega * 0.85;
                double px = center.x + Math.cos(backAng) * rad;
                double pz = center.z + Math.sin(backAng) * rad;
                double bx = Math.sin(backAng);
                double bz = -Math.cos(backAng);
                ColorWrapper col = dark
                        ? (w == 0 ? ColorWrapper.of(206, 180, 255) : ColorWrapper.of(108, 62, 235))
                        : (w == 0 ? ColorWrapper.WHITE : ORDER[(int) ((now + w * 3L) % COUNT)].constellation().getConstellationColor().brighter());
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(
                                px + (rng.nextDouble() - 0.5) * 0.22,
                                bladePos.y + (rng.nextDouble() - 0.5) * 0.14,
                                pz + (rng.nextDouble() - 0.5) * 0.22))
                        .color(FXColorFunction.constant(col))
                        .setAlpha(intense ? 0.90F : 0.72F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setScale((intense ? 0.24F : 0.17F) + rng.nextFloat() * 0.12F)
                        .setMotion(new Vector3(
                                bx * 0.08 + (rng.nextDouble() - 0.5) * 0.03,
                                (rng.nextDouble() - 0.5) * 0.02,
                                bz * 0.08 + (rng.nextDouble() - 0.5) * 0.03))
                        .setMaxAge(16 + rng.nextInt(10));
            }
        }
    }

    private static void tickReturnVisitActivePillars(ClientSession s, GuidingStarGeometry g,
                                                     Level level, long now, RandomSource rng) {
        long cAge = now - s.courtyardUnlockTick;
        if (cAge < 54L) return;
        for (int i = 0; i < COUNT; i++) {
            if (!isConstellationActiveInSky(level, i)) continue;
            Vec3 pb = g.pillarBase(i);
            ColorWrapper col = ORDER[i].constellation().getConstellationColor();
            ColorWrapper bright = col.brighter();

            // Soft heaven-to-earth pillar envelope wrapping tonight's active marble columns
            if ((now + i * 3L) % 32L == 0L) {
                EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM)
                        .spawn(new Vector3(pb.add(0, -24.0, 0)))
                        .setup(new Vector3(pb.add(0, 34.0, 0)), 2.25, 2.25)
                        .color(FXColorFunction.constant(col))
                        .setAlpha(0.28F)
                        .alpha(FXAlphaFunction.PYRAMID)
                        .setMaxAge(58);
                EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER)
                        .spawn(new Vector3(pb.add(0, -24.0, 0)))
                        .setup(new Vector3(pb.add(0, 34.0, 0)), 1.20, 1.20)
                        .color(FXColorFunction.constant(bright))
                        .setAlpha(0.20F)
                        .alpha(FXAlphaFunction.PYRAMID)
                        .setMaxAge(54);
            }
            if ((now + i) % 8L == 0L) {
                Vector3 at = new Vector3(
                        pb.x + (rng.nextDouble() - 0.5) * 1.4,
                        pb.y + GuidingStarGeometry.PILLAR_HEIGHT - 0.8 + rng.nextDouble() * 1.6,
                        pb.z + (rng.nextDouble() - 0.5) * 1.4);
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(at)
                        .color(FXColorFunction.constant(rng.nextFloat() < 0.3F ? ColorWrapper.WHITE : bright))
                        .setScale(0.16F + rng.nextFloat() * 0.10F)
                        .setAlpha(0.68F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(0, 0.028 + rng.nextDouble() * 0.02, 0))
                        .setMaxAge(26 + rng.nextInt(14));
            }
        }
    }

    private static void spawnPlayerOrbitRings(Vec3 playerCenter, long age, int seated, int count, RandomSource rng) {
        double[] radii = {1.15, 1.62, 2.08};
        for (int i = 0; i < count; i++) {
            int planeIdx = rng.nextInt(radii.length);
            double r = radii[planeIdx];
            double tiltX = Math.sin(age * 0.025 + planeIdx * 2.1) * 0.65;
            double tiltZ = Math.cos(age * 0.021 + planeIdx * 1.7) * 0.65;
            double theta = rng.nextDouble() * Math.TAU;
            double lx = Math.cos(theta) * r;
            double lz = Math.sin(theta) * r;
            double ly = lx * Math.sin(tiltZ) + lz * Math.sin(tiltX);
            Vector3 spawn = new Vector3(playerCenter.x + lx, playerCenter.y + ly, playerCenter.z + lz);
            Vector3 tangent = new Vector3(-Math.sin(theta) * 0.024, (rng.nextDouble() - 0.5) * 0.012, Math.cos(theta) * 0.024);

            ColorWrapper col = ORDER[rng.nextInt(seated)].constellation().getConstellationColor().brighter();
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(spawn)
                    .color(FXColorFunction.constant(rng.nextInt(3) == 0 ? ColorWrapper.WHITE : col))
                    .setAlpha(0.72F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setScale(0.20F + rng.nextFloat() * 0.14F)
                    .setMotion(tangent)
                    .setMaxAge(34 + rng.nextInt(16));
        }
    }

    /** Heaven-to-earth central starlight pillar cleanly spanning the full 42-block cosmos dome. */
    private static void tickCentralPillarVfx(Vec3 center, long now, boolean inFinale, boolean postClimax, RandomSource rng) {
        int interval = inFinale ? 18 : 18;
        if (now % interval == 0) {
            double outerW = inFinale ? 2.40 : 1.80;
            double coreW = inFinale ? 0.96 : 0.68;
            float outerAlpha = postClimax ? 0.30F : (inFinale ? 0.48F : 0.38F);
            float coreAlpha = postClimax ? 0.34F : (inFinale ? 0.54F : 0.42F);
            int maxAge = inFinale ? 44 : 30;

            EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM)
                    .spawn(new Vector3(center.add(0, BEAM_BOTTOM_OFFSET, 0)))
                    .setup(new Vector3(center.add(0, BEAM_TOP_OFFSET, 0)), outerW, outerW)
                    .color(FXColorFunction.constant(SOVEREIGN_BEAM_OUTER))
                    .setAlpha(outerAlpha)
                    .alpha(FXAlphaFunction.PYRAMID)
                    .setMaxAge(maxAge);

            EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER)
                    .spawn(new Vector3(center.add(0, BEAM_BOTTOM_OFFSET, 0)))
                    .setup(new Vector3(center.add(0, BEAM_TOP_OFFSET, 0)), coreW, coreW)
                    .color(FXColorFunction.constant(SOVEREIGN_BEAM_CORE))
                    .setAlpha(coreAlpha)
                    .alpha(FXAlphaFunction.PYRAMID)
                    .setMaxAge(maxAge - 2);
        }

        int motes = inFinale ? 4 : 2;
        for (int i = 0; i < motes; i++) {
            double ang = rng.nextDouble() * Math.TAU;
            double rad = 0.25 + rng.nextDouble() * (inFinale ? 1.65 : 1.20);
            Vector3 pos = new Vector3(
                    center.x + Math.cos(ang) * rad,
                    center.y + 0.1 + rng.nextDouble() * 1.4,
                    center.z + Math.sin(ang) * rad);
            float scale = 0.22F + rng.nextFloat() * 0.18F;
            int maxAge = 34 + rng.nextInt(18);
            Vector3 vel = new Vector3(
                    -Math.sin(ang) * 0.028,
                    0.075 + rng.nextDouble() * 0.055,
                    Math.cos(ang) * 0.028);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(pos)
                    .color(FXColorFunction.constant(i == 0 && rng.nextFloat() < 0.25F ? SOVEREIGN_GOLD : SOVEREIGN_BEAM_OUTER))
                    .setScale(scale)
                    .setAlpha(0.80F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(vel)
                    .setMaxAge(maxAge);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(pos.copy())
                    .color(FXColorFunction.WHITE)
                    .setScale(scale * 0.36F)
                    .setAlpha(0.88F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(vel)
                    .setMaxAge(maxAge);
        }
    }

    /** Continuous heaven-to-earth vertical beam wide enough to cleanly envelop the entire 1x1 marble column! */
    private static void spawnPersistentHeavenEarthBeam(Vec3 pillarBase, ColorWrapper col, ColorWrapper bright, boolean finaleBoost) {
        // VFXLightBeam quad width has soft faded margins; 2.55+ guarantees its bright core extends well outside the 1.41-diagonal marble column!
        double outerW = finaleBoost ? 2.95 : 2.55;
        double coreW = finaleBoost ? 1.65 : 1.40;
        float outerAlpha = finaleBoost ? 0.50F : 0.42F;
        float coreAlpha = finaleBoost ? 0.42F : 0.34F;

        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM)
                .spawn(new Vector3(pillarBase.add(0, BEAM_BOTTOM_OFFSET, 0)))
                .setup(new Vector3(pillarBase.add(0, BEAM_TOP_OFFSET, 0)), outerW, outerW)
                .color(FXColorFunction.constant(col))
                .setAlpha(outerAlpha)
                .alpha(FXAlphaFunction.PYRAMID)
                .setMaxAge(48);

        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER)
                .spawn(new Vector3(pillarBase.add(0, BEAM_BOTTOM_OFFSET, 0)))
                .setup(new Vector3(pillarBase.add(0, BEAM_TOP_OFFSET, 0)), coreW, coreW)
                .color(FXColorFunction.constant(bright))
                .setAlpha(coreAlpha)
                .alpha(FXAlphaFunction.PYRAMID)
                .setMaxAge(46);
    }

    /** Initial impact flash when a constellation seats onto its pillar (followed by the permanent heaven-to-earth beam). */
    private static void spawnPillarBurstEruption(Vec3 pillarBase, ColorWrapper col, ColorWrapper bright, RandomSource rng) {
        Vec3 crown = pillarBase.add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0);

        // Immediate wide heaven-to-earth eruption pulse enveloping the entire marble pillar
        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM)
                .spawn(new Vector3(pillarBase.add(0, BEAM_BOTTOM_OFFSET, 0)))
                .setup(new Vector3(pillarBase.add(0, BEAM_TOP_OFFSET, 0)), 3.50, 3.30)
                .color(FXColorFunction.constant(col))
                .setAlpha(0.76F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(34);

        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER)
                .spawn(new Vector3(pillarBase.add(0, BEAM_BOTTOM_OFFSET, 0)))
                .setup(new Vector3(pillarBase.add(0, BEAM_TOP_OFFSET, 0)), 1.95, 1.80)
                .color(FXColorFunction.constant(bright))
                .setAlpha(0.70F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(30);

        // Immediately seed the sustained beam so there is zero flicker between burst and permanent state
        spawnPersistentHeavenEarthBeam(pillarBase, col, bright, false);

        EffectHelper.of(EffectTemplatesAS.ATTUNEMENT_RELAY_FLARE)
                .spawn(new Vector3(crown))
                .color(FXColorFunction.constant(bright))
                .setScale(2.35F)
                .setAlpha(0.92F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(28);

        // Rising dual-core starlight motes bursting along the entire pillar shaft
        for (int i = 0; i < 24; i++) {
            double ang = rng.nextDouble() * Math.TAU;
            double rad = 0.55 + rng.nextDouble() * 0.55;
            double h = rng.nextDouble() * (GuidingStarGeometry.PILLAR_HEIGHT + 1.4);
            Vector3 pos = new Vector3(pillarBase.x + Math.cos(ang) * rad, pillarBase.y + h, pillarBase.z + Math.sin(ang) * rad);
            Vector3 vel = new Vector3(Math.cos(ang) * 0.035, 0.09 + rng.nextDouble() * 0.10, Math.sin(ang) * 0.035);
            float sz = 0.24F + rng.nextFloat() * 0.20F;
            int age = 24 + rng.nextInt(16);
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(pos)
                    .color(FXColorFunction.constant(i % 4 == 0 ? ColorWrapper.WHITE : bright))
                    .setScale(sz)
                    .setAlpha(0.88F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(vel)
                    .setMaxAge(age);
            if ((i & 1) == 0) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(pos.copy())
                        .color(FXColorFunction.WHITE)
                        .setScale(sz * 0.35F)
                        .setAlpha(0.92F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(vel)
                        .setMaxAge(age);
            }
        }
    }

    /**
     * Full brightness all the way down to 1.0 block from the player, then smoothly dissolves as it absorbs
     * between 1.0 and 0.35 blocks so constellation streams visibly pour right up to the player's body!
     */
    private static FXAlphaFunction<EntityVisualFX> absorbAtOneBlock(Supplier<Vector3> targetSupplier) {
        return (fx, alpha, pTicks) -> {
            double d = fx.getInterpolatedPos(pTicks).distance(targetSupplier.get());
            float lifeRem = 1F - Mth.clamp((fx.getAge() + pTicks) / (float) Math.max(1, fx.getMaxAge()), 0F, 1F);
            float absorb = Mth.clamp((float) ((d - 0.35) / 0.65), 0F, 1F);
            return alpha * absorb * Math.min(1F, lifeRem * 3.0F);
        };
    }

    /** Purposeful Attunement-Altar-style homing particles pouring tightly into within 1.0 block of the player! */
    private static void spawnHomingParticlesToPlayer(Vec3 pillarBase, Vector3 playerTarget,
                                                     ColorWrapper col, ColorWrapper bright,
                                                     RandomSource rng, int count) {
        Vec3 toCenter = new Vec3(playerTarget.getX() - pillarBase.x, 0, playerTarget.getZ() - pillarBase.z);
        Vec3 inward = toCenter.lengthSqr() > 1.0E-4 ? toCenter.normalize() : new Vec3(0, 0, 1);
        Vec3 tangent = new Vec3(-inward.z, 0, inward.x);
        FXAlphaFunction<EntityVisualFX> alphaFn = absorbAtOneBlock(playerTarget::copy);

        for (int i = 0; i < count; i++) {
            double h = GuidingStarGeometry.PILLAR_HEIGHT - 1.4 + rng.nextDouble() * 2.4;
            Vector3 spawnPos = new Vector3(
                    pillarBase.x + (rng.nextDouble() - 0.5) * 0.95,
                    pillarBase.y + h,
                    pillarBase.z + (rng.nextDouble() - 0.5) * 0.95);
            double inwardSpeed = 0.28 + rng.nextDouble() * 0.22;
            double side = (rng.nextDouble() - 0.5) * 0.24;
            Vector3 launchVel = new Vector3(
                    inward.x * inwardSpeed + tangent.x * side,
                    0.06 + rng.nextDouble() * 0.14,
                    inward.z * inwardSpeed + tangent.z * side);
            float sz = 0.28F + rng.nextFloat() * 0.16F;
            int maxAge = 58 + rng.nextInt(18);
            // Always use the constellation's own hue for the outer particle (never white when count == 1!)
            ColorWrapper tint = rng.nextBoolean() ? bright : col;

            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(spawnPos)
                    .color(FXColorFunction.constant(tint))
                    .setAlpha(0.92F)
                    .alpha(alphaFn)
                    .setScale(sz)
                    .setMotion(launchVel)
                    .motion(FXMotionFunction.target(playerTarget::copy, 0.165F))
                    .setMaxAge(maxAge);

            if (rng.nextFloat() < 0.65F) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(spawnPos.copy())
                        .color(FXColorFunction.WHITE)
                        .setAlpha(0.92F)
                        .alpha(alphaFn)
                        .setScale(sz * 0.34F)
                        .setMotion(launchVel.copy())
                        .motion(FXMotionFunction.target(playerTarget::copy, 0.165F))
                        .setMaxAge(maxAge);
            }
        }
    }

    /** Grand Finale Supernova at {@code age == CLIMAX} (sound routed via {@code SoundsAA.CORONATION_CLIMAX}). */
    private static void spawnFinaleSupernova(GuidingStarGeometry g, Vec3 center, RandomSource rng) {
        Vector3 burstOrigin = new Vector3(center.add(0, Coronation.playerLift(CLIMAX) + Coronation.CHEST_HEIGHT_OFFSET, 0));

        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM)
                .spawn(new Vector3(center.add(0, BEAM_BOTTOM_OFFSET, 0)))
                .setup(new Vector3(center.add(0, BEAM_TOP_OFFSET, 0)), 4.2, 3.8)
                .color(FXColorFunction.constant(SOVEREIGN_BEAM_OUTER))
                .setAlpha(0.76F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(68);
        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER)
                .spawn(new Vector3(center.add(0, BEAM_BOTTOM_OFFSET, 0)))
                .setup(new Vector3(center.add(0, BEAM_TOP_OFFSET, 0)), 1.85, 1.65)
                .color(FXColorFunction.constant(SOVEREIGN_BEAM_CORE))
                .setAlpha(0.82F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(58);
        EffectHelper.of(EffectTemplatesAS.ATTUNEMENT_RELAY_FLARE)
                .spawn(burstOrigin.copy())
                .color(FXColorFunction.WHITE)
                .setScale(5.2F)
                .setAlpha(0.98F)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(52);

        for (int i = 0; i < COUNT; i++) {
            ColorWrapper col = ORDER[i].constellation().getConstellationColor();
            ColorWrapper bright = col.brighter();
            Vec3 pBase = g.pillarBase(i);

            EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM)
                    .spawn(new Vector3(pBase.add(0, BEAM_BOTTOM_OFFSET, 0)))
                    .setup(new Vector3(pBase.add(0, BEAM_TOP_OFFSET, 0)), 3.30, 3.10)
                    .color(FXColorFunction.constant(col))
                    .setAlpha(0.70F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(64);
            EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER)
                    .spawn(new Vector3(pBase.add(0, BEAM_BOTTOM_OFFSET, 0)))
                    .setup(new Vector3(pBase.add(0, BEAM_TOP_OFFSET, 0)), 1.85, 1.70)
                    .color(FXColorFunction.constant(bright))
                    .setAlpha(0.62F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(56);
        }

        for (int i = 0; i < 150; i++) {
            ColorWrapper col = ORDER[i % COUNT].constellation().getConstellationColor().brighter();
            Vector3 dir = Vector3.random(rng).normalize().multiply(0.08 + rng.nextDouble() * 0.20);
            dir.setY(dir.getY() * 0.65 + 0.03);
            float scale = 0.24F + rng.nextFloat() * 0.26F;
            int maxAge = 46 + rng.nextInt(34);

            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(burstOrigin.copy())
                    .color(FXColorFunction.constant(i % 5 == 0 ? ColorWrapper.WHITE : col))
                    .setScale(scale)
                    .setAlpha(0.92F)
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(dir)
                    .setGravity(new Vector3(0, -0.0012, 0))
                    .setMaxAge(maxAge);
            if ((i & 1) == 0) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(burstOrigin.copy())
                        .color(FXColorFunction.WHITE)
                        .setScale(scale * 0.34F)
                        .setAlpha(0.95F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(dir)
                        .setGravity(new Vector3(0, -0.0012, 0))
                        .setMaxAge(maxAge);
            }
        }
    }

    // === 3D World Rendering: Sky Constellations, Enveloping Pillar Beams & Floating Capital Sigils ===

    static void drawAdditiveEffects(VertexConsumer ribbons, VertexConsumer stars, ClientSession s,
                                    Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                    float visibility, float time, long now, float partial) {
        if (s == null || visibility <= 0.01F || !s.courtyardUnlocked) return;
        GuidingStarGeometry g = s.geometry;
        Vec3 centerWorld = g.courtyardCenter();
        Vec3 centerRel = centerWorld.subtract(camPos);
        boolean sovereign = isSovereign(s);
        float age = ceremonyAge(s, now, partial);

        // 1. Translucent 3D Cylindrical Starlight Sheaths cleanly WRAPPING every lit 1x1 marble pillar!
        //    (Both during Coronation and softly on subsequent return visits for tonight's active constellations.)
        float ceremonyEndFade = 1F;
        if (sovereign && s.phase == Phase.CORONATION_CEREMONY && age > END - 32F) {
            ceremonyEndFade = 1F - smooth((age - (END - 32F)) / 32F);
        } else if (sovereign && s.phase != Phase.CORONATION_CEREMONY && s.phase != Phase.CORONATION_WAIT) {
            ceremonyEndFade = 0F;
        }
        if (ceremonyEndFade > 0.01F) {
            for (int i = 0; i < COUNT; i++) {
                float lit = pillarLitProgress(s, i, now, partial);
                if (lit <= 0.01F) continue;

                float impactFlare = 0F;
                if (sovereign && age >= OPEN && age < FINALE) {
                    float localT = age - (OPEN + i * BEAT);
                    if (localT >= SUMMON) {
                        impactFlare = 1F - smooth((localT - SUMMON) / 22F);
                    }
                } else if (sovereign && age >= FINALE && age < CLIMAX) {
                    float fT = age - FINALE;
                    float waveDist = Math.abs(fT - i * 4F);
                    if (waveDist < 14F) {
                        impactFlare = (1F - waveDist / 14F) * 0.55F;
                    }
                    impactFlare += smooth((fT - 44F) / 76F) * 0.35F;
                } else if (sovereign && age >= CLIMAX) {
                    impactFlare = (1F - smooth((age - CLIMAX) / 48F)) * 0.85F;
                }

                int colRgb = ORDER[i].constellation().getConstellationColor().getColor() & 0xFFFFFF;
                int brightRgb = ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                Vec3 axisRel = g.pillarBase(i).subtract(camPos);
                float baseStrength = sovereign ? 1.0F : 0.44F;
                float sheathAlpha = visibility * lit * ceremonyEndFade * baseStrength;

                drawEnvelopingPillarSheath(ribbons, axisRel,
                        BEAM_BOTTOM_OFFSET, BEAM_TOP_OFFSET,
                        0.90 + impactFlare * 0.14, 1.34 + impactFlare * 0.24,
                        colRgb, brightRgb, sheathAlpha, impactFlare, time + i * 1.35F);
            }
        }

        // Permanent courtyard inner-ring comet ribbon for any active Fated Star (and twin Dark Sword when crowned).
        if (!sovereign && (s.phase == Phase.IN_COURTYARD || s.phase == Phase.FULFILLING || s.phase == Phase.COMPLETED)) {
            drawCourtyardOrbitBladeTrails(ribbons, s, centerWorld, camPos, time, 0.165, visibility * 0.82F, false, partial);
        }

        if (!sovereign) return;

        if (s.phase == Phase.CORONATION_WAIT || (s.phase == Phase.FULFILLING
                && (now - s.clientPhaseTick) >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK)) {
            float pulse = (time * 0.028F) % 1.0F;
            float ringAlpha = visibility * (1F - pulse) * (1F - pulse) * 0.68F;
            double r = 0.55 + (1F - (1F - pulse) * (1F - pulse)) * (ENTRY_RADIUS + 0.95);
            drawFloorRing(ribbons, centerRel.add(0, 0.08, 0), r, 0.08, 0x80DAFF, ringAlpha);
            drawFloorRing(ribbons, centerRel.add(0, 0.06, 0), ENTRY_RADIUS, 0.055, 0xE8F8FF,
                    visibility * (0.42F + 0.16F * Mth.sin(time * 0.10F)));
        }

        if (age < 0F) return;

        if (age >= OPEN && age < FINALE) {
            for (int i = 0; i < COUNT; i++) {
                float localT = age - (OPEN + i * BEAT);
                if (localT >= SUMMON && localT < SUMMON + 18F) {
                    float u = (localT - SUMMON) / 18F;
                    float expand = 1F - (1F - u) * (1F - u);
                    float fade = (1F - u) * (1F - u) * visibility;
                    int rgb = ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                    Vec3 crownRel = g.pillarBase(i).add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0).subtract(camPos);
                    Vec3 footRel = g.pillarBase(i).add(0, 0.12, 0).subtract(camPos);
                    GuidingStarEffects.drawFeatheredWaveRing(ribbons, crownRel, 0.55 + expand * 2.8,
                            0.65, 0.26, 0.18, rgb, fade * 0.84F);
                    GuidingStarEffects.drawFeatheredWaveRing(ribbons, footRel, 0.65 + expand * 3.4,
                            0.74, 0.30, 0.16, rgb, fade * 0.66F);
                }
            }
        }

        // High-speed chest-plane inner-ring curved comet ribbon trail anchored STRICTLY behind White Sword (and Dark Sword after CLIMAX)!
        if (s.phase == Phase.CORONATION_CEREMONY && age >= FINALE && age < END - 8F) {
            float trailFade = smooth((age - FINALE) / 18F) * (1F - smooth((age - (END - 28F)) / 22F));
            drawCourtyardOrbitBladeTrails(ribbons, s, centerWorld, camPos, age,
                    Coronation.bladeAngularSpeed(age), visibility * trailFade, true, partial);
        }

        // Act 3 Beat 3A: Circular harmonic cascade rings pulsing around all 12 pillars!
        if (age >= FINALE && age < CLIMAX) {
            float fT = age - FINALE;
            for (int i = 0; i < COUNT; i++) {
                float pT = fT - i * 4F;
                if (pT >= 0F && pT < 22F) {
                    float u = pT / 22F;
                    float expand = 1F - (1F - u) * (1F - u);
                    float fade = (1F - u) * (1F - u) * visibility;
                    int rgb = ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                    Vec3 crownRel = g.pillarBase(i).add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0).subtract(camPos);
                    GuidingStarEffects.drawFeatheredWaveRing(ribbons, crownRel, 0.65 + expand * 3.0,
                            0.55, 0.22, 0.14, rgb, fade * 0.72F);
                }
            }
            // Escalating convergence resonance ring around the courtyard floor
            if (fT >= 44F) {
                float cu = smooth((fT - 44F) / (CONVERGE - 44F));
                float pulse = (fT * 0.045F) % 1.0F;
                double r = Mth.lerp(1F - pulse, 1.4, 11.2);
                drawFloorRing(ribbons, centerRel.add(0, 0.12, 0), r, 0.10, 0x88D4FF,
                        visibility * cu * pulse * (1F - pulse) * 2.2F);
            }
        }

        if (age >= CLIMAX) {
            float ft = age - CLIMAX;
            float waveU = Mth.clamp(ft / 56F, 0F, 1F);
            if (waveU < 1F) {
                float expand = 1F - (1F - waveU) * (1F - waveU);
                float fade = (1F - waveU) * (1F - waveU) * visibility;
                GuidingStarEffects.drawFeatheredWaveRing(ribbons, centerRel.add(0, 0.16, 0),
                        Mth.lerp(expand, 0.6, 16.5), 2.3, 0.72, 0.45, 0x68B8FF, fade * 0.90F);
                GuidingStarEffects.drawFeatheredWaveRing(ribbons, centerRel.add(0, 0.24, 0),
                        Mth.lerp(expand, 0.35, 11.8), 1.45, 0.48, 0.32, 0xFFF4D4, fade * 0.94F);
            }
            // Secondary golden harmonic echo wave at CLIMAX + 28
            if (ft >= 28F && ft < 84F) {
                float echoU = (ft - 28F) / 56F;
                float expand = 1F - (1F - echoU) * (1F - echoU);
                float fade = (1F - echoU) * (1F - echoU) * visibility;
                GuidingStarEffects.drawFeatheredWaveRing(ribbons, centerRel.add(0, 0.20, 0),
                        Mth.lerp(expand, 0.8, 14.5), 1.6, 0.52, 0.30, 0xF6E09C, fade * 0.68F);
            }

            float crownVis = visibility * smooth(ft / 18F);
            if (s.phase == Phase.CORONATION_CEREMONY && age > END - 32F) {
                crownVis *= 1F - smooth((age - (END - 32F)) / 32F);
            } else if (s.phase != Phase.CORONATION_CEREMONY) {
                crownVis = 0F;
            }
            if (crownVis > 0.02F) {
                double lift = Coronation.playerLift(Math.min(age, END));
                Vec3 crownCenter = centerRel.add(0, lift + 2.42, 0);
                double radius = Mth.lerp(smooth(ft / 24F), 0.45, 1.58);
                double spin = ft * 0.026;
                drawFloorRing(ribbons, crownCenter, radius, 0.036, 0xCBEAFF, crownVis * 0.66F);
                drawFloorRing(ribbons, crownCenter.add(0, 0.05, 0), radius * 0.82, 0.022, 0xF6E09C, crownVis * 0.52F);

                Vec3 prevStar = null;
                Vec3 firstStar = null;
                for (int i = 0; i < COUNT; i++) {
                    double ang = spin + i * (Math.TAU / COUNT);
                    Vec3 pt = crownCenter.add(Math.cos(ang) * radius, 0.06 * Math.sin(ang * 3 + ft * 0.08), Math.sin(ang) * radius);
                    int rgb = ORDER[i].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                    ConstellationRenderer.star(stars, pt, camRight, camUp, 0.13, rgb, crownVis * 0.96F, 0.82F);
                    if (prevStar != null) {
                        ConstellationRenderer.connection(stars, prevStar, pt, 0.17, 0xDCEFFF, 1F, crownVis * 0.46F, 0.26F);
                    } else {
                        firstStar = pt;
                    }
                    prevStar = pt;
                }
                if (prevStar != null && firstStar != null) {
                    ConstellationRenderer.connection(stars, prevStar, firstStar, 0.17, 0xDCEFFF, 1F, crownVis * 0.46F, 0.26F);
                }
            }
        }
    }

    /**
     * Renders a silky, view-feathered 3D volumetric cylindrical starlight pillar strictly OUTSIDE the 1x1 marble
     * column (diagonal radius 0.707) so the marble pillar visibly stands wrapped INSIDE a heaven-to-earth beam!
     */
    private static void drawEnvelopingPillarSheath(VertexConsumer vc, Vec3 axisRel,
                                                   double yMin, double yMax,
                                                   double innerRadius, double outerRadius,
                                                   int outerRgb, int innerRgb,
                                                   float alpha, float impactFlare, float time) {
        if (alpha <= 0.01F) return;
        double distXZ = Math.hypot(axisRel.x, axisRel.z);
        double vx = distXZ > 1.0E-4 ? -axisRel.x / distXZ : 0.0;
        double vz = distXZ > 1.0E-4 ? -axisRel.z / distXZ : 1.0;

        float innerA = Mth.clamp(alpha * (0.28F + impactFlare * 0.24F), 0F, 0.62F);
        float outerA = Mth.clamp(alpha * (0.19F + impactFlare * 0.18F), 0F, 0.46F);

        drawFeatheredLightCylinder(vc, axisRel, yMin, yMax, innerRadius, vx, vz, innerRgb, innerA, time * 1.1F);
        drawFeatheredLightCylinder(vc, axisRel, yMin, yMax, outerRadius, vx, vz, outerRgb, outerA, -time * 0.7F);
    }

    private static void drawFeatheredLightCylinder(VertexConsumer vc, Vec3 axisRel,
                                                   double yMin, double yMax, double radius,
                                                   double vx, double vz, int rgb, float baseAlpha, float phase) {
        if (baseAlpha <= 0.006F) return;
        int segs = 16;
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        float y0 = (float) (axisRel.y + yMin);
        float y1 = (float) (axisRel.y + yMax);

        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.TAU;
            double a1 = ((i + 1) / (double) segs) * Math.TAU;
            double c0 = Math.cos(a0), s0 = Math.sin(a0);
            double c1 = Math.cos(a1), s1 = Math.sin(a1);

            // Smooth Fresnel-style falloff: brightest facing the camera, fading to 0 at silhouette edges (no hard cylinder rim!)
            double f0 = Math.pow(Math.abs(c0 * vx + s0 * vz), 1.45);
            double f1 = Math.pow(Math.abs(c1 * vx + s1 * vz), 1.45);
            double shimmer0 = 0.88 + 0.12 * Math.sin(phase * 0.08 + a0 * 2.0);
            double shimmer1 = 0.88 + 0.12 * Math.sin(phase * 0.08 + a1 * 2.0);

            int alpha0 = Mth.clamp(Math.round(baseAlpha * (float) (f0 * shimmer0) * 255F), 0, 255);
            int alpha1 = Mth.clamp(Math.round(baseAlpha * (float) (f1 * shimmer1) * 255F), 0, 255);
            if (alpha0 <= 1 && alpha1 <= 1) continue;

            int col0 = FastColor.ARGB32.color(alpha0, r, g, b);
            int col1 = FastColor.ARGB32.color(alpha1, r, g, b);

            float x0 = (float) (axisRel.x + c0 * radius);
            float z0 = (float) (axisRel.z + s0 * radius);
            float x1 = (float) (axisRel.x + c1 * radius);
            float z1 = (float) (axisRel.z + s1 * radius);

            vc.addVertex(x0, y0, z0).setColor(col0);
            vc.addVertex(x1, y0, z1).setColor(col1);
            vc.addVertex(x1, y1, z1).setColor(col1);
            vc.addVertex(x0, y1, z0).setColor(col0);
        }
    }

    /** True while the oversized Act 4 coronation crown is actively hovering over {@code player} (avoids double-crown). */
    public static boolean isPlayerInCeremonyCrown(net.minecraft.world.entity.player.Player player) {
        ClientSession s = GuidingStarRitual.clientSessionFor(player.getId());
        if (s == null || !isSovereign(s) || s.phase != Phase.CORONATION_CEREMONY) return false;
        var level = Minecraft.getInstance().level;
        if (level == null) return false;
        long age = level.getGameTime() - s.clientPhaseTick;
        return age >= CLIMAX && age < END;
    }

    private static void drawCourtyardOrbitBladeTrails(VertexConsumer ribbons, ClientSession s,
                                                      Vec3 centerWorld, Vec3 camPos, float animTime,
                                                      double omega, float alpha, boolean rainbow, float partial) {
        if (alpha <= 0.01F) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var box = new net.minecraft.world.phys.AABB(centerWorld, centerWorld).inflate(12.5);
        var blades = level.getEntitiesOfClass(AstralBladeEntity.class, box,
                b -> b.isAlive() && !b.isEcho() && b.visualOwner() == s.ownerId
                        && !b.isRecalled() && !b.isVoidHidden());
        for (AstralBladeEntity blade : blades) {
            Vec3 pos = blade.getPosition(partial);
            if (Math.hypot(pos.x - centerWorld.x, pos.z - centerWorld.z) < 4.8) continue;
            drawFastBladeOrbitTrail(ribbons, centerWorld, pos, camPos, animTime, omega, alpha, blade.isDarkTwin(), rainbow);
        }
    }

    /**
     * Renders an ultra-smooth curved starlight comet ribbon anchored STRICTLY at the rendered Fated Star's hilt
     * and sweeping backward along decreasing orbit angle (never ahead of the blade, regardless of entity sync lag!).
     */
    private static void drawFastBladeOrbitTrail(VertexConsumer ribbons, Vec3 centerWorld, Vec3 renderedBladeWorld,
                                                Vec3 camPos, float animTime, double omega, float alpha,
                                                boolean darkTwin, boolean rainbow) {
        if (alpha <= 0.01F) return;
        double dx = renderedBladeWorld.x - centerWorld.x;
        double dz = renderedBladeWorld.z - centerWorld.z;
        double headRadius = Math.hypot(dx, dz);
        if (headRadius < 0.8) return;

        double headAngle = Math.atan2(dz, dx);
        double headY = renderedBladeWorld.y;
        // Start strictly at the hilt (~0.42 blocks behind blade center) and sweep strictly backward (-angle)
        double hiltAngle = headAngle - 0.42 / headRadius;
        double arcSpan = Math.min(Math.PI * 1.15, omega * 9.5);
        if (arcSpan < 0.08) return;

        int steps = 48;
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 prevPt = null;
        Vec3 prevRad = null;
        float prevT = 0F;

        for (int i = 0; i <= steps; i++) {
            float u = i / (float) steps; // 0 at blade hilt -> 1 at tail tip
            double ang = hiltAngle - u * arcSpan;
            double cos = Math.cos(ang);
            double sin = Math.sin(ang);
            Vec3 worldPt = new Vec3(centerWorld.x + cos * headRadius, headY, centerWorld.z + sin * headRadius);
            Vec3 relPt = worldPt.subtract(camPos);
            Vec3 radDir = new Vec3(cos, 0, sin);

            if (prevPt != null) {
                float head0 = 1F - prevT;
                float head1 = 1F - u;
                float a0 = alpha * head0 * head0;
                float a1 = alpha * head1 * head1;

                int outerRgb;
                int coreRgb;
                if (darkTwin) {
                    outerRgb = 0x5B35D8;
                    coreRgb = 0xC8B4FF;
                } else if (rainbow) {
                    int cstIdx = ((int) Math.floor((animTime * 0.22 + u * 4.0) % COUNT) + COUNT) % COUNT;
                    int cstRgb = ORDER[cstIdx].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
                    outerRgb = FastColor.ARGB32.lerp(0.55F, 0x62B8FF, cstRgb) & 0xFFFFFF;
                    coreRgb = 0xFFF8E8;
                } else {
                    outerRgb = 0x9AD2FF;
                    coreRgb = 0xFFF6DE;
                }

                double outerW0 = Mth.lerp(prevT, 0.30, 0.02);
                double outerW1 = Mth.lerp(u, 0.30, 0.02);
                double coreW0 = Mth.lerp(prevT, 0.10, 0.01);
                double coreW1 = Mth.lerp(u, 0.10, 0.01);

                StarRainTrail.strip(ribbons, prevPt, relPt, prevRad.scale(outerW0), radDir.scale(outerW1),
                        outerRgb, a0 * 0.72F, a1 * 0.72F);
                StarRainTrail.strip(ribbons, prevPt, relPt, prevRad.scale(coreW0), radDir.scale(coreW1),
                        coreRgb, a0 * 0.92F, a1 * 0.92F);
                StarRainTrail.strip(ribbons, prevPt, relPt, up.scale(outerW0 * 0.72), up.scale(outerW1 * 0.72),
                        outerRgb, a0 * 0.56F, a1 * 0.56F);
                StarRainTrail.strip(ribbons, prevPt, relPt, up.scale(coreW0 * 0.78), up.scale(coreW1 * 0.78),
                        darkTwin ? 0xE2D6FF : 0xFFFFFF, a0 * 0.82F, a1 * 0.82F);
            }
            prevPt = relPt;
            prevRad = radDir;
            prevT = u;
        }
    }

    static void drawSkyConstellations(MultiBufferSource.BufferSource buffers, ClientSession s,
                                      Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                      long now, float partial, float opacity) {
        drawSkyConstellationPass(buffers, s, camPos, camRight, camUp, now, partial, opacity);
    }

    /**
     * Renders the pure floating starlight constellation projections hovering cleanly off the 4 vertical faces
     * of each lit pillar's top {@code marble_engraved} capital (zero opaque/black background!).
     */
    static void drawDescendingAndImprints(MultiBufferSource.BufferSource buffers, ClientSession s,
                                          Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                          long now, float partial, float opacity) {
        if (opacity <= 0.01F || !s.courtyardUnlocked) return;
        GuidingStarGeometry g = s.geometry;
        float age = ceremonyAge(s, now, partial);
        boolean sovereign = isSovereign(s);
        float animT = (now % 24000L) + partial;

        VertexConsumer auraVc = null;
        VertexConsumer coreVc = null;
        double topBlockCenterY = g.summitY() + GuidingStarGeometry.PILLAR_HEIGHT - 0.5;

        for (int i = 0; i < COUNT; i++) {
            float lit = pillarLitProgress(s, i, now, partial);
            if (lit <= 0.01F) continue;
            if (auraVc == null) {
                auraVc = buffers.getBuffer(FLOATING_SIGIL_AURA);
                coreVc = buffers.getBuffer(FLOATING_SIGIL_CORE);
            }

            BaseConstellation cst = ORDER[i].constellation();
            Vec3 pb = g.pillarBase(i);

            float impactGlow = 0F;
            if (sovereign && age >= OPEN && age < FINALE) {
                float localT = age - (OPEN + i * BEAT);
                if (localT >= SUMMON) {
                    impactGlow = 1F - smooth((localT - SUMMON) / 16F);
                }
            }

            // Gentle floating breath + vertical levitation so the sigil clearly hovers off the marble surface!
            double standOff = 0.5 + 0.16 + 0.016 * Mth.sin(animT * 0.065F + i * 0.85F) + impactGlow * 0.10;
            double vertBob = 0.024 * Mth.sin(animT * 0.052F + i * 1.15F);
            Vec3 blockCenter = new Vec3(pb.x, topBlockCenterY + vertBob, pb.z).subtract(camPos);

            float breathe = 0.90F + 0.10F * Mth.sin(animT * 0.08F + i * 0.9F);
            int rawRgb = cst.getConstellationColor().getColor() & 0xFFFFFF;
            int brightRgb = cst.getConstellationColor().brighter().getColor() & 0xFFFFFF;
            int contrastRgb = deepenForWhiteMarble(rawRgb);
            float sigilAlpha = Mth.clamp(opacity * lit * (0.88F * breathe + 0.12F * impactGlow), 0F, 1F);
            float flare = 0.42F + impactGlow * 0.52F;

            // Hovering pure starlight constellation projections off all 4 vertical faces (no dark box!)
            for (int face = 0; face < 4; face++) {
                Vec3 normal;
                Vec3 right;
                switch (face) {
                    case 0 -> { normal = new Vec3(0, 0, 1);  right = new Vec3(1, 0, 0); }   // South (+Z)
                    case 1 -> { normal = new Vec3(1, 0, 0);  right = new Vec3(0, 0, -1); }  // East  (+X)
                    case 2 -> { normal = new Vec3(0, 0, -1); right = new Vec3(-1, 0, 0); }  // North (-Z)
                    default -> { normal = new Vec3(-1, 0, 0); right = new Vec3(0, 0, 1); }  // West  (-X)
                }
                Vec3 up = new Vec3(0, 1, 0);
                Vec3 hoverCenter = blockCenter.add(normal.scale(standOff));
                drawFloatingConstellationSigil(auraVc, coreVc, hoverCenter, normal, right, up,
                        cst, contrastRgb, brightRgb, sigilAlpha, flare);
            }
        }

        if (auraVc != null) {
            buffers.endBatch(FLOATING_SIGIL_AURA);
            buffers.endBatch(FLOATING_SIGIL_CORE);
        }
    }

    /** Deepens & enriches a constellation color so floating starlight lines read crisply against white marble without any dark box. */
    private static int deepenForWhiteMarble(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        // If nearly white/pastel (like Horologium), pull toward rich deep celestial sapphire-indigo so it stays crisp on white stone
        if (max - min < 32 && max > 170) {
            return 0x2B59A8;
        }
        int dr = Mth.clamp(Math.round(r * 0.62F), 16, 210);
        int dg = Mth.clamp(Math.round(g * 0.62F), 16, 210);
        int db = Mth.clamp(Math.round(b * 0.68F), 24, 225);
        return (dr << 16) | (dg << 8) | db;
    }

    /**
     * Draws a pure floating 2-layer holographic constellation glyph (zero background rectangle):
     * 1. Soft jewel-tinted alpha-blended aura lines & star silhouettes (crisp legibility against bright white marble);
     * 2. Bright additive starlight filament + sparkling 4-point star nodes slightly in front for ethereal glow.
     */
    private static void drawFloatingConstellationSigil(VertexConsumer auraVc, VertexConsumer coreVc,
                                                       Vec3 center, Vec3 faceNormal, Vec3 right, Vec3 up,
                                                       BaseConstellation cst, int contrastRgb, int brightRgb,
                                                       float alpha, float flare) {
        float minX = 32F, maxX = 0F, minY = 32F, maxY = 0F;
        for (StarLocation sl : cst.getStars()) {
            if (sl.x() < minX) minX = sl.x();
            if (sl.x() > maxX) maxX = sl.x();
            if (sl.y() < minY) minY = sl.y();
            if (sl.y() > maxY) maxY = sl.y();
        }
        float midX = (minX + maxX) * 0.5F;
        float midY = (minY + maxY) * 0.5F;
        float span = Math.max(12F, Math.max(maxX - minX, maxY - minY));
        double scale = 0.62 / span; // half-width <= 0.31, cleanly clear of neighboring faces at standOff 0.66!

        Vec3 coreOffset = faceNormal.scale(0.005);
        Map<StarLocation, Vec3> auraPts = new HashMap<>(cst.getStars().size() * 2);
        Map<StarLocation, Vec3> corePts = new HashMap<>(cst.getStars().size() * 2);
        for (StarLocation sl : cst.getStars()) {
            Vec3 p = center
                    .add(right.scale((sl.x() - midX) * scale))
                    .add(up.scale((midY - sl.y()) * scale));
            auraPts.put(sl, p);
            corePts.put(sl, p.add(coreOffset));
        }

        // Layer 1 (ALPHA): Rich translucent colored star-lines & soft 4-point star silhouettes (no background box!)
        for (var conn : cst.getStarConnections()) {
            Vec3 a = auraPts.get(conn.getLeft());
            Vec3 b = auraPts.get(conn.getRight());
            if (a == null || b == null) continue;
            drawFlatInlayLine(auraVc, a, b, faceNormal, 0.017, contrastRgb, alpha * 0.72F);
        }
        for (Vec3 p : auraPts.values()) {
            drawFlatStarDiamond(auraVc, p, right, up, 0.044, contrastRgb, alpha * 0.82F);
        }

        // Layer 2 (ADDITIVE): Luminous floating starlight filaments + sparkling 4-point star gems
        for (var conn : cst.getStarConnections()) {
            Vec3 a = corePts.get(conn.getLeft());
            Vec3 b = corePts.get(conn.getRight());
            if (a == null || b == null) continue;
            drawFlatInlayLine(coreVc, a, b, faceNormal, 0.011, brightRgb, alpha * 0.84F);
            drawFlatInlayLine(coreVc, a, b, faceNormal, 0.0045, 0xFFFFFF, alpha * 0.90F);
        }
        for (Vec3 p : corePts.values()) {
            ConstellationRenderer.star(coreVc, p, right, up, 0.036, brightRgb, alpha, flare);
        }
    }

    /** Delicate 4-pointed star silhouette in the sigil's floating plane (for rich contrast on white marble). */
    private static void drawFlatStarDiamond(VertexConsumer vc, Vec3 center, Vec3 right, Vec3 up,
                                            double radius, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        double waist = radius * 0.28;
        int cCenter = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255),
                (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
        int cTip = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 0.20F * 255F), 0, 255),
                (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);

        Vec3 top = center.add(up.scale(radius));
        Vec3 bot = center.subtract(up.scale(radius));
        Vec3 rgt = center.add(right.scale(radius));
        Vec3 lft = center.subtract(right.scale(radius));
        Vec3 ne = center.add(right.scale(waist)).add(up.scale(waist));
        Vec3 nw = center.subtract(right.scale(waist)).add(up.scale(waist));
        Vec3 sw = center.subtract(right.scale(waist)).subtract(up.scale(waist));
        Vec3 se = center.add(right.scale(waist)).subtract(up.scale(waist));

        Vec3[] ring = {top, ne, rgt, se, bot, sw, lft, nw};
        for (int i = 0; i < 8; i++) {
            Vec3 p0 = ring[i];
            Vec3 p1 = ring[(i + 1) & 7];
            int col0 = (i & 1) == 0 ? cTip : cCenter;
            int col1 = ((i + 1) & 1) == 0 ? cTip : cCenter;
            vc.addVertex((float) center.x, (float) center.y, (float) center.z).setColor(cCenter);
            vc.addVertex((float) p0.x, (float) p0.y, (float) p0.z).setColor(col0);
            vc.addVertex((float) p1.x, (float) p1.y, (float) p1.z).setColor(col1);
        }
    }

    private static void drawFlatInlayLine(VertexConsumer vc, Vec3 a, Vec3 b, Vec3 faceNormal,
                                          double halfWidth, int rgb, float alpha) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-7) return;
        Vec3 side = dir.cross(faceNormal);
        if (side.lengthSqr() < 1.0E-7) return;
        side = side.normalize().scale(halfWidth);
        int argb = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255),
                (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
        Vec3 v0 = a.subtract(side);
        Vec3 v1 = a.add(side);
        Vec3 v2 = b.add(side);
        Vec3 v3 = b.subtract(side);
        vc.addVertex((float) v0.x, (float) v0.y, (float) v0.z).setColor(argb);
        vc.addVertex((float) v1.x, (float) v1.y, (float) v1.z).setColor(argb);
        vc.addVertex((float) v2.x, (float) v2.y, (float) v2.z).setColor(argb);
        vc.addVertex((float) v0.x, (float) v0.y, (float) v0.z).setColor(argb);
        vc.addVertex((float) v2.x, (float) v2.y, (float) v2.z).setColor(argb);
        vc.addVertex((float) v3.x, (float) v3.y, (float) v3.z).setColor(argb);
    }

    /**
     * Renders all 12 constellations stationary in their authentic sky positions:
     * during each constellation's {@code SUMMON} window it shimmers briefly as it releases particles down to its
     * pillar and smoothly dims out until extinguished, then re-ignites in full splendor after {@code CLIMAX}.
     */
    private static void drawSkyConstellationPass(MultiBufferSource.BufferSource buffers, ClientSession s,
                                                 Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                                 long now, float partial, float opacity) {
        if (opacity <= 0.01F || !s.courtyardUnlocked) return;
        float blend = GuidingStarEffects.localRealmBlend(partial);
        if (blend <= 0.02F) return;

        GuidingStarGeometry g = s.geometry;
        float age = ceremonyAge(s, now, partial);
        boolean sovereign = isSovereign(s);

        VertexConsumer lineVc = buffers.getBuffer(SKY_CONSTELLATION_LINE);
        VertexConsumer starVc = buffers.getBuffer(SKY_CONSTELLATION_STAR);
        boolean drewAny = false;

        SkySlot[] slots = matchSkySlotsToPillars(g);
        Vec3 domeCenterWorld = g.courtyardCenter().add(0, 2.0, 0);

        for (int i = 0; i < COUNT; i++) {
            BaseConstellation cst = ORDER[i].constellation();
            SkySlot slot = slots[i];

            float localT = (sovereign && age >= 0F) ? (age - (OPEN + i * BEAT)) : -100F;
            boolean draining = sovereign && age >= 0F && age < FINALE && localT >= 0F && localT < SUMMON;
            boolean alreadyDrained = sovereign && age >= 0F && (age >= FINALE || localT >= SUMMON);
            float skyReturn = (sovereign && age >= CLIMAX) ? smooth((age - CLIMAX) / 36F) : 0F;

            float visFactor;
            float drainFlash = 0F;
            if (alreadyDrained) {
                visFactor = skyReturn;
            } else if (draining) {
                float u = Mth.clamp(localT / (float) SUMMON, 0F, 1F);
                // Smoothly dims out as its starlight pours into the pillar, vanishing completely right at SUMMON!
                visFactor = 1F - smooth(u);
                drainFlash = Mth.sin(Mth.clamp(localT / 5F, 0F, 1F) * Mth.PI) * 0.45F;
            } else {
                visFactor = 1F;
            }

            float alphaMul = opacity * blend * visFactor;
            if (alphaMul <= 0.01F) continue;
            drewAny = true;

            Map<StarLocation, Vec3> starPositions = new HashMap<>(cst.getStars().size() * 2);
            for (StarLocation sl : cst.getStars()) {
                Vec3 skyWorld = skyStarWorld(domeCenterWorld, slot.yaw, slot.pitch, sl);
                starPositions.put(sl, skyWorld.subtract(camPos));
            }

            // Angularly 1:1 with SkyConstellationRenderer (0.01 * SKY_RADIUS = 0.365 at sky)
            double starHalf = 0.365 * (1.0 + drainFlash * 0.35);
            double lineHalf = 0.165 * (1.0 + drainFlash * 0.25);
            ColorWrapper cstColor = cst.getConstellationColor();
            ColorWrapper drawColor = drainFlash > 0.05F || skyReturn > 0.05F ? cstColor.brighter() : cstColor;

            for (var conn : cst.getStarConnections()) {
                Vec3 a = starPositions.get(conn.getLeft());
                Vec3 b = starPositions.get(conn.getRight());
                if (a == null || b == null) continue;
                RandomSource crng = RandomSource.create(conn.getLeft().hashCode() * 31L ^ conn.getRight().hashCode() * 31L);
                float flicker = EffectUtil.flicker(0.02F + crng.nextFloat() * 0.04F, partial);
                float br = Mth.clamp((flicker * 0.5F + 0.45F) * (1F + drainFlash * 0.5F) * alphaMul, 0F, 1F);
                int argb = drawColor.copyWithAlpha(Math.round(br * 255F)).getColor();
                drawTexturedLineQuad(lineVc, a, b, camRight, lineHalf, argb);
            }

            for (var entry : starPositions.entrySet()) {
                StarLocation sl = entry.getKey();
                Vec3 p = entry.getValue();
                RandomSource srng = RandomSource.create(sl.hashCode() * 31L);
                float flicker = EffectUtil.flicker(0.02F + srng.nextFloat() * 0.04F, partial);
                float br = Mth.clamp((flicker * 0.5F + 0.48F) * (1F + drainFlash * 0.55F) * alphaMul, 0F, 1F);
                int argb = drawColor.copyWithAlpha(Math.round(br * 255F)).getColor();
                drawBillboardTexQuad(starVc, p, camRight, camUp, starHalf, argb);
            }
        }

        if (drewAny) {
            buffers.endBatch(SKY_CONSTELLATION_LINE);
            buffers.endBatch(SKY_CONSTELLATION_STAR);
        }
    }

    // === Sky Projection Math (1:1 with AstralSorcery SkyConstellationRenderer) ===

    private record SkySlot(float yaw, float pitch, double azimuth) {}

    private static SkySlot[] matchSkySlotsToPillars(GuidingStarGeometry g) {
        List<SkySlot> raw = new ArrayList<>(COUNT);
        List<SkyConstellationPosition> loaded = SkyConstellationPositionLoader.getInstance().getPositions();
        if (loaded.size() >= COUNT) {
            for (int i = 0; i < COUNT; i++) {
                SkyConstellationPosition pos = loaded.get(i);
                Vec3 dir = skyUnitDir(pos.yaw(), pos.pitch());
                raw.add(new SkySlot(pos.yaw(), pos.pitch(), Math.atan2(dir.z, dir.x)));
            }
        } else {
            for (int i = 0; i < COUNT; i++) {
                float yaw = FALLBACK_SKY_POSITIONS[i][0];
                float pitch = FALLBACK_SKY_POSITIONS[i][1];
                Vec3 dir = skyUnitDir(yaw, pitch);
                raw.add(new SkySlot(yaw, pitch, Math.atan2(dir.z, dir.x)));
            }
        }

        Vec3 c = g.courtyardCenter();
        Vec3 p0 = g.pillarBase(0).subtract(c);
        double refAz = Math.atan2(p0.z, p0.x);
        raw.sort(Comparator.comparingDouble(slot -> wrapPositiveAngle(slot.azimuth - refAz)));

        SkySlot[] result = new SkySlot[COUNT];
        for (int i = 0; i < COUNT; i++) {
            result[i] = raw.get(i);
        }
        return result;
    }

    private static Vec3 skyStarWorld(Vec3 domeCenterWorld, float centerYaw, float centerPitch, StarLocation star) {
        int ox = star.x() - 16;
        int oy = star.y() - 16;
        float sp = centerPitch + oy * PITCH_PER_Y;
        float sy = centerYaw + adjustYaw(ox * YAW_PER_X, sp);
        return domeCenterWorld.add(skyUnitDir(sy, sp).scale(SKY_RADIUS));
    }

    private static float adjustYaw(float yaw, float atPitch) {
        float scaleFactor = (float) Math.pow(Math.max(1F - atPitch / 80F, 0F), 3.0);
        return yaw + (yaw * (scaleFactor * 4.5F));
    }

    private static Vec3 skyUnitDir(float yawDeg, float pitchDeg) {
        double yRad = Math.toRadians(yawDeg);
        double pRad = Math.toRadians(pitchDeg);
        double sinP = Math.sin(pRad);
        return new Vec3(-sinP * Math.cos(yRad), Math.cos(pRad), sinP * Math.sin(yRad));
    }

    private static double wrapPositiveAngle(double a) {
        double m = a % Math.TAU;
        return m < 0 ? m + Math.TAU : m;
    }

    // === Post-Seating Finale Camera (Activates ONLY once all 12 constellations are seated, age >= FINALE) ===

    private static final class CeremonyCamera extends CameraViewEntity {
        private final ClientSession session;
        private final double startBehindAz;
        private final Vec3 startFocus;
        private Vector3 prevFocus = new Vector3();
        private Vector3 curFocus = new Vector3();
        private boolean firstPerson = true;

        CeremonyCamera(ClientSession session) {
            this.session = session;
            Vec3 c = session.geometry.courtyardCenter();
            var player = Minecraft.getInstance().player;
            Vec3 look = player != null ? player.getLookAngle() : new Vec3(0, 0, 1);
            Vec3 horiz = new Vec3(look.x, 0, look.z);
            if (horiz.lengthSqr() < 1.0E-4) horiz = new Vec3(0, 0, 1);
            // Pull smoothly backward directly behind the player's current facing angle (zero snap!)
            this.startBehindAz = Math.atan2(-horiz.z, -horiz.x);
            this.startFocus = c.add(0, 1.62, 0).add(look.scale(10.0));

            sampleCamera(FINALE, true);
            xo = getX();
            yo = getY();
            zo = getZ();
            prevFocus = curFocus.copy();
        }

        boolean isFirstPerson() {
            return firstPerson;
        }

        @Override
        public void moveEntityTick(LocalPlayer player, int tick) {
            if (player == null || player.level() == null) return;
            float age = Math.max(FINALE, player.level().getGameTime() - session.clientPhaseTick);
            Vec3 c = session.geometry.courtyardCenter();
            double lift = Coronation.playerLift(Math.min(age, END));
            player.setDeltaMovement(Vec3.ZERO);
            player.setPos(c.x, c.y + lift, c.z);
            sampleCamera(age, false);
        }

        private void sampleCamera(float age, boolean init) {
            Vec3 c = session.geometry.courtyardCenter();
            double lift = Coronation.playerLift(Math.min(age, END));
            Vec3 pos;
            Vec3 focus;

            if (age < CLIMAX) {
                // Act 3 (6.0s): Smooth pull-back from player's exact current gaze into a grand elevated panorama!
                float rawU = Mth.clamp((age - FINALE) / (float) CONVERGE, 0F, 1F);
                float pullU = smooth(Mth.clamp(rawU / 0.42F, 0F, 1F));
                double camAz = startBehindAz + smooth(rawU) * 1.95;
                double r = Mth.lerp(pullU, 0.0, 15.6);
                double y = Mth.lerp(pullU, lift + 1.62, 10.6) + 0.7 * Math.sin(rawU * Math.PI);
                pos = c.add(Math.cos(camAz) * r, y, Math.sin(camAz) * r);
                firstPerson = r < 1.25;

                Vec3 chestFocus = c.add(0, lift + Coronation.CHEST_HEIGHT_OFFSET + 0.25, 0);
                Vec3 targetFocus = startFocus.lerp(chestFocus, pullU);
                focus = init ? targetFocus : new Vec3(curFocus.getX(), curFocus.getY(), curFocus.getZ()).lerp(targetFocus, 0.24);
            } else {
                // Act 4 (8.0s): Regal orbit showcasing the Crowned Sovereign, 12-star crown, fast inner-ring blade & all 12 pillars!
                float totalOut = END - CLIMAX;
                float ft = Mth.clamp(age - CLIMAX, 0F, totalOut);
                float u = ft / totalOut;
                double baseAz = startBehindAz + 1.95;
                double camAz = baseAz + smooth(u) * 1.65;

                double r;
                double y;
                Vec3 targetFocus;
                if (u < 0.72F) {
                    float w = smooth(u / 0.72F);
                    r = Mth.lerp(w, 15.6, 10.8);
                    y = Mth.lerp(w, 10.6, 5.8);
                    targetFocus = c.add(0, lift + Coronation.CHEST_HEIGHT_OFFSET + 0.35, 0);
                } else {
                    float ret = smooth((u - 0.72F) / 0.28F);
                    r = Mth.lerp(ret, 10.8, 0.0);
                    y = Mth.lerp(ret, 5.8, lift + 1.62);
                    Vec3 ahead = c.add(-Math.cos(camAz) * 8.0, 2.0, -Math.sin(camAz) * 8.0);
                    targetFocus = c.add(0, lift + Coronation.CHEST_HEIGHT_OFFSET + 0.35, 0).lerp(ahead, ret);
                }
                pos = c.add(Math.cos(camAz) * r, y, Math.sin(camAz) * r);
                firstPerson = r < 1.25;
                focus = init ? targetFocus : new Vec3(curFocus.getX(), curFocus.getY(), curFocus.getZ()).lerp(targetFocus, 0.24);
            }

            xo = getX();
            yo = getY();
            zo = getZ();
            setPosRaw(pos.x, pos.y, pos.z);
            prevFocus = curFocus.copy();
            curFocus = new Vector3(focus);
            setCameraFocus(curFocus);
        }

        @Override
        public void transformToFocusOnPoint(Vector3 toFocus, float pTicks, boolean propagate) {
            if (!propagate) return;
            double ix = Mth.lerp(pTicks, this.xo, this.getX());
            double iy = Mth.lerp(pTicks, this.yo, this.getY());
            double iz = Mth.lerp(pTicks, this.zo, this.getZ());

            double fx = Mth.lerp(pTicks, prevFocus.getX(), curFocus.getX());
            double fy = Mth.lerp(pTicks, prevFocus.getY(), curFocus.getY());
            double fz = Mth.lerp(pTicks, prevFocus.getZ(), curFocus.getZ());

            double dx = fx - ix;
            double dy = fy - iy;
            double dz = fz - iz;
            double horiz = Math.hypot(dx, dz);
            double yaw = Math.toDegrees(Math.atan2(-dx, dz));
            double pitch = -Math.toDegrees(Math.atan2(dy, Math.max(1.0E-5, horiz)));

            CameraUtil.positionCamera(this, pTicks,
                    this.getX(), this.getY(), this.getZ(),
                    this.xo, this.yo, this.zo,
                    yaw, yaw, pitch, pitch);
        }

        @Override
        public void onStopTransforming() {}
    }

    // === Low-Level Quad Helpers ===

    private static void drawBillboardTexQuad(VertexConsumer vc, Vec3 center, Vec3 right, Vec3 up, double half, int argb) {
        Vec3 r = right.scale(half);
        Vec3 u = up.scale(half);
        Vec3 a = center.subtract(r).subtract(u);
        Vec3 b = center.add(r).subtract(u);
        Vec3 c = center.add(r).add(u);
        Vec3 d = center.subtract(r).add(u);
        vc.addVertex((float) a.x, (float) a.y, (float) a.z).setUv(0F, 1F).setColor(argb);
        vc.addVertex((float) b.x, (float) b.y, (float) b.z).setUv(1F, 1F).setColor(argb);
        vc.addVertex((float) c.x, (float) c.y, (float) c.z).setUv(1F, 0F).setColor(argb);
        vc.addVertex((float) d.x, (float) d.y, (float) d.z).setUv(0F, 0F).setColor(argb);
    }

    private static void drawTexturedLineQuad(VertexConsumer vc, Vec3 from, Vec3 to, Vec3 fallbackRight, double halfW, int argb) {
        Vec3 span = to.subtract(from);
        if (span.lengthSqr() < 1.0E-6) return;
        Vec3 mid = from.add(to).scale(0.5);
        Vec3 perp = span.cross(mid);
        if (perp.lengthSqr() < 1.0E-6) perp = fallbackRight;
        perp = perp.normalize().scale(halfW);

        Vec3 a = from.subtract(perp);
        Vec3 b = to.subtract(perp);
        Vec3 c = to.add(perp);
        Vec3 d = from.add(perp);
        vc.addVertex((float) a.x, (float) a.y, (float) a.z).setUv(0F, 0F).setColor(argb);
        vc.addVertex((float) b.x, (float) b.y, (float) b.z).setUv(1F, 0F).setColor(argb);
        vc.addVertex((float) c.x, (float) c.y, (float) c.z).setUv(1F, 1F).setColor(argb);
        vc.addVertex((float) d.x, (float) d.y, (float) d.z).setUv(0F, 1F).setColor(argb);
    }

    private static void drawFloorRing(VertexConsumer ribbons, Vec3 center, double radius, double halfWidth, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        int segs = 40;
        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.TAU;
            double a1 = ((i + 1) / (double) segs) * Math.TAU;
            Vec3 n0 = new Vec3(Math.cos(a0), 0, Math.sin(a0));
            Vec3 n1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
            StarRainTrail.strip(ribbons, center.add(n0.scale(radius)), center.add(n1.scale(radius)),
                    n0.scale(halfWidth), n1.scale(halfWidth), rgb, alpha, alpha);
        }
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0F, 1F);
        return t * t * (3F - 2F * t);
    }
}
