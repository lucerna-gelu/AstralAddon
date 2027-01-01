package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.guidingstar.Coronation;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual.ClientSession;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual.Phase;
import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.util.camera.CameraManager;
import hellfirepvp.astralsorcery.client.util.camera.CameraPersistencyFunction;
import hellfirepvp.astralsorcery.client.util.camera.CameraTransformerPlayerFocus;
import hellfirepvp.astralsorcery.client.util.camera.CameraUtil;
import hellfirepvp.astralsorcery.client.util.camera.CameraViewEntity;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.level.LevelSkyHandler;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

import javax.annotation.Nullable;

import static com.fly.astraladdon.common.guidingstar.Coronation.BEAT;
import static com.fly.astraladdon.common.guidingstar.Coronation.CLIMAX;
import static com.fly.astraladdon.common.guidingstar.Coronation.CONVERGE;
import static com.fly.astraladdon.common.guidingstar.Coronation.COUNT;
import static com.fly.astraladdon.common.guidingstar.Coronation.END;
import static com.fly.astraladdon.common.guidingstar.Coronation.FINALE;
import static com.fly.astraladdon.common.guidingstar.Coronation.OPEN;
import static com.fly.astraladdon.common.guidingstar.Coronation.SUMMON;

public class CoronationEffects {

    public static final CourtyardCeremonyClient CLIENT = new CourtyardCeremonyClient() {
        @Override
        public ResourceLocation getId() {
            return Coronation.CEREMONY_ID;
        }

        @Override
        public boolean handlesSession(ClientSession session) {
            return Coronation.CEREMONY_ID.equals(session.ceremonyId) || session.ceremonyId == null;
        }

        @Override
        public void registerRenderBuffers(RegisterRenderBuffersEvent event) {
            CoronationEffects.registerRenderBuffers(event);
        }

        @Override
        public void tick(@Nullable ClientSession session, long now) {
            CoronationEffects.tick(session, now);
        }

        @Override
        public void stop() {
            CoronationEffects.stop();
        }

        @Override
        public boolean shouldHideLocalPlayer(Player player) {
            return CoronationEffects.shouldHideLocalPlayer(player);
        }

        @Override
        public float skyPulse(ClientSession session, long now, float partial) {
            return CoronationEffects.skyPulse(session, now, partial);
        }

        @Override
        public int pillarStarColor(ClientSession session, int pillarIdx, int baseRgb, long now, float partial) {
            return CoronationEffects.pillarStarColor(session, pillarIdx, baseRgb, now, partial);
        }

        @Override
        public double pillarStarRadius(ClientSession session, int pillarIdx, double baseRadius, long now, float partial) {
            return CoronationEffects.pillarStarRadius(session, pillarIdx, baseRadius, now, partial);
        }

        @Override
        public float pillarStarFlare(ClientSession session, int pillarIdx, float baseFlare, long now, float partial) {
            return CoronationEffects.pillarStarFlare(session, pillarIdx, baseFlare, now, partial);
        }

        @Override
        public void drawSky(MultiBufferSource.BufferSource buffers, ClientSession session,
                            Vec3 camPos, Vec3 camRight, Vec3 camUp,
                            long now, float partial, float visibility) {
            CoronationEffects.drawSkyConstellations(buffers, session, camPos, camRight, camUp, now, partial, visibility);
        }

        @Override
        public void drawAdditive(VertexConsumer ribbons, VertexConsumer stars, ClientSession session,
                                 Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                 float visibility, float time, long now, float partial) {
            CoronationEffects.drawAdditiveEffects(ribbons, stars, session, camPos, camRight, camUp, visibility, time, now, partial);
        }

        @Override
        public void drawPostBatch(MultiBufferSource.BufferSource buffers, ClientSession session,
                                  Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                  long now, float partial, float visibility) {
            CoronationEffects.drawDescendingAndImprints(buffers, session, camPos, camRight, camUp, now, partial, visibility);
        }

        @Override
        @Nullable
        public String waitWhisperHintKey(ClientSession session) {
            return isSovereign(session) && Coronation.WHISPER_CROWN_HERE.equals(session.whisperKey)
                    ? Coronation.WHISPER_CROWN_HINT
                    : null;
        }

        @Override
        public float wishWhisperFadeOut(ClientSession session, float age) {
            if (isSovereign(session) && Coronation.WISH.equals(session.whisperKey)) {
                return Mth.clamp((age - 54F) / 24F, 0F, 1F);
            }
            return -1F;
        }
    };

    static final BladeAttunement[] ORDER = BladeAttunement.values();
    static final double BEAM_BOTTOM_OFFSET = -34.0;
    static final double BEAM_TOP_OFFSET = 38.0;

    static final ColorWrapper SOVEREIGN_BEAM_OUTER = ColorWrapper.of(64, 146, 255);
    static final ColorWrapper SOVEREIGN_BEAM_CORE = ColorWrapper.of(172, 228, 255);
    static final ColorWrapper SOVEREIGN_GOLD = ColorWrapper.of(246, 224, 156);

    private static CameraTransformerPlayerFocus cameraFlight;
    private static CeremonyCamera activeCamera;
    private static ClientSession cameraSession;

    public static boolean isPlayerInCeremonyCrown(Player player) {
        ClientSession session = GuidingStarRitual.clientSessionFor(player.getId());
        if (session == null || !isSovereign(session) || session.phase != Phase.CEREMONY_ACTIVE) return false;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return false;
        long age = level.getGameTime() - session.clientPhaseTick;
        return age >= CLIMAX && age < END;
    }

    static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        CoronationCeremonyRenderer.registerRenderBuffers(event);
    }

    static boolean isSovereign(ClientSession session) {
        return session != null && Coronation.CEREMONY_ID.equals(session.ceremonyId);
    }

    static boolean shouldHideLocalPlayer(Player player) {
        if (activeCamera == null || cameraFlight == null) return false;
        LocalPlayer local = Minecraft.getInstance().player;
        if (player != local || local == null) return false;
        return activeCamera.isFirstPerson();
    }

    static boolean hasCentralPillar(ClientSession session, long now) {
        if (!isSovereign(session)) return false;
        return switch (session.phase) {
            case FULFILLING -> (now - session.clientPhaseTick) >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK;
            case CEREMONY_WAIT, CEREMONY_ACTIVE -> true;
            default -> false;
        };
    }

    static float ceremonyAge(ClientSession session, long now, float partial) {
        if (!isSovereign(session)) return -1F;
        if (session.phase == Phase.CEREMONY_ACTIVE) {
            return Math.max(0F, now - session.clientPhaseTick + partial);
        }
        if (session.phase == Phase.COMPLETED || session.phase == Phase.RETURNING) {
            return END + 10F;
        }
        return -1F;
    }

    static float skyPulse(ClientSession session, long now, float partial) {
        float age = ceremonyAge(session, now, partial);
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

    static boolean isTonightActivePillar(ClientSession session, int index) {
        if (session == null || !session.courtyardUnlocked || isSovereign(session) || index < 0 || index >= COUNT) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !Sovereign.crowned(mc.player)) return false;
        return isConstellationActiveInSky(mc.level, index);
    }

    static boolean isConstellationActiveInSky(Level level, int index) {
        return LevelSkyHandler.getContext(level)
                .map(ctx -> ctx.getConstellationHandler().isCurrentlyActive(ORDER[index].constellation()))
                .orElse(false);
    }

    static float pillarLitProgress(ClientSession session, int index, long now, float partial) {
        if (session == null || index < 0 || index >= COUNT) return 0F;
        if (isSovereign(session)) {
            float age = ceremonyAge(session, now, partial);
            if (age < 0F) return 0F;
            if (age >= FINALE) return 1F;
            float localT = age - (OPEN + index * BEAT);
            if (localT < SUMMON) return 0F;
            return smooth((localT - SUMMON) / 7F);
        }
        if (isTonightActivePillar(session, index)) {
            float elapsed = now - session.courtyardUnlockTick + partial;
            return smooth((elapsed - (50F + index * 2.2F)) / 14F);
        }
        return 0F;
    }

    static int pillarStarColor(ClientSession session, int index, int baseColor, long now, float partial) {
        float lit = pillarLitProgress(session, index, now, partial);
        if (lit <= 0.001F) return baseColor;
        int cstRgb = ORDER[index].constellation().getConstellationColor().brighter().getColor() & 0xFFFFFF;
        return FastColor.ARGB32.lerp(lit, baseColor, cstRgb) & 0xFFFFFF;
    }

    static double pillarStarRadius(ClientSession session, int index, double baseRadius, long now, float partial) {
        float lit = pillarLitProgress(session, index, now, partial);
        if (lit <= 0.001F) return baseRadius;
        float age = ceremonyAge(session, now, partial);
        float pop = 0F;
        if (age >= OPEN && age < FINALE) {
            float localT = age - (OPEN + index * BEAT);
            if (localT >= SUMMON && localT < BEAT) {
                pop = (1F - smooth((localT - SUMMON) / 10F)) * 0.18F;
            }
        }
        return Mth.lerp(lit, baseRadius, 0.30) + pop;
    }

    static float pillarStarFlare(ClientSession session, int index, float baseFlare, long now, float partial) {
        float lit = pillarLitProgress(session, index, now, partial);
        if (lit <= 0.001F) return baseFlare;
        return Mth.lerp(lit, baseFlare, 0.90F);
    }

    static void stop() {
        CameraTransformerPlayerFocus old = cameraFlight;
        cameraFlight = null;
        activeCamera = null;
        cameraSession = null;
        if (old != null && Minecraft.getInstance().player != null) {
            CameraManager.getInstance().removeTransformer(old);
        }
    }

    static void tick(ClientSession session, long now) {
        if (session != cameraSession) {
            stop();
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (session == null || level == null) {
            stop();
            return;
        }
        RandomSource rand = level.random;
        GuidingStarGeometry geo = session.geometry;
        Vec3 center = geo.courtyardCenter();

        if (!isSovereign(session)) {
            stop();
            if (session.courtyardUnlocked && session.phase != Phase.RETURNING) {
                if (Sovereign.crowned(Minecraft.getInstance().player)) {
                    CoronationParticleEffects.tickReturnVisitActivePillars(session, geo, level, now, rand);
                }
                if (session.phase == Phase.IN_COURTYARD || session.phase == Phase.FULFILLING || session.phase == Phase.COMPLETED) {
                    CoronationParticleEffects.tickCourtyardBladeWake(session, level, center, now, rand, false, 0.165);
                }
            }
            return;
        }

        if (hasCentralPillar(session, now)) {
            boolean inCeremony = session.phase == Phase.CEREMONY_ACTIVE;
            long ceremonyAge = inCeremony ? Math.max(0L, now - session.clientPhaseTick) : -1L;
            boolean freeFirstPerson = inCeremony && ceremonyAge < FINALE;
            if (!freeFirstPerson) {
                boolean inFinale = inCeremony && ceremonyAge >= FINALE && ceremonyAge < END - 18;
                boolean postClimax = inCeremony && ceremonyAge >= CLIMAX;
                CoronationParticleEffects.tickCentralPillarVfx(center, now, inFinale, postClimax, rand);
            } else if ((now & 3L) == 0L) {
                // Keep eye-level view unobstructed during the free-look phase.
                double ang = rand.nextDouble() * Math.TAU;
                double rad = 0.85 + rand.nextDouble() * 0.75;
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(center.x + Math.cos(ang) * rad, center.y + 0.08, center.z + Math.sin(ang) * rad))
                        .color(FXColorFunction.constant(SOVEREIGN_BEAM_CORE))
                        .setScale(0.16F + rand.nextFloat() * 0.10F)
                        .setAlpha(0.55F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(-Math.sin(ang) * 0.015, 0.018, Math.cos(ang) * 0.015))
                        .setMaxAge(16 + rand.nextInt(8));
            }
        }

        if (session.phase != Phase.CEREMONY_ACTIVE) {
            stop();
            return;
        }

        long age = Math.max(0L, now - session.clientPhaseTick);
        if (age >= END) {
            stop();
            return;
        }

        if (age >= FINALE) {
            if (cameraFlight == null) {
                cameraSession = session;
                activeCamera = new CeremonyCamera(session);
                cameraFlight = new CameraTransformerPlayerFocus(activeCamera, new CameraPersistencyFunction.Simple());
                CameraManager.getInstance().addTransformer(cameraFlight);
            }
        } else {
            stop();
        }

        Vec3 playerCenter = center.add(0, 1.15 + Coronation.playerLift(age), 0);
        Vector3 playerTarget = new Vector3(playerCenter);

        if (age >= OPEN && age < FINALE) {
            long beatElapsed = age - OPEN;
            int idx = (int) (beatElapsed / BEAT);
            int localT = (int) (beatElapsed % BEAT);
            if (idx >= 0 && idx < COUNT) {
                BaseConstellation cst = ORDER[idx].constellation();
                ColorWrapper cstColor = cst.getConstellationColor();
                ColorWrapper cstBright = cstColor.brighter();
                Vec3 pillarBase = geo.pillarBase(idx);
                Vec3 pillarCrown = pillarBase.add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0);

                if (localT < SUMMON - 2) {
                    CoronationParticleEffects.spawnSkyToPillarParticles(geo, idx, pillarCrown, cst, cstColor, cstBright, rand, 6);
                }

                if (localT == SUMMON) {
                    CoronationParticleEffects.spawnPillarBurstEruption(pillarBase, cstColor, cstBright, rand);
                    CoronationParticleEffects.spawnHomingParticlesToPlayer(pillarBase, playerTarget, cstColor, cstBright, rand, 22);
                } else if (localT > SUMMON) {
                    CoronationParticleEffects.spawnHomingParticlesToPlayer(pillarBase, playerTarget, cstColor, cstBright, rand, 3);
                }
            }
        }

        int seated = Coronation.seatedCount(age);
        if (seated > 0 && age < END - 28) {
            boolean boostFinale = age >= FINALE && age < CLIMAX + 40;
            for (int i = 0; i < seated; i++) {
                if ((now + i * 2L) % 24L == 0L) {
                    ColorWrapper col = ORDER[i].constellation().getConstellationColor();
                    CoronationParticleEffects.spawnPersistentHeavenEarthBeam(geo.pillarBase(i), col, col.brighter(), boostFinale);
                }
            }
        }

        if (seated > 0 && age < FINALE) {
            int activeSamples = Math.min(seated, 2);
            for (int k = 0; k < activeSamples; k++) {
                int pillarIdx = (int) ((now * 2L + k) % seated);
                ColorWrapper col = ORDER[pillarIdx].constellation().getConstellationColor();
                CoronationParticleEffects.spawnHomingParticlesToPlayer(geo.pillarBase(pillarIdx), playerTarget, col, col.brighter(), rand, 1);
            }
        }

        if (seated >= 3 && age < END - 26) {
            int ringCount = age >= FINALE ? 5 : (seated >= 8 ? 2 : 1);
            CoronationParticleEffects.spawnPlayerOrbitRings(playerCenter, age, seated, ringCount, rand);
        }

        if (age >= FINALE && age < CLIMAX) {
            long finaleTick = age - FINALE;
            if (finaleTick < 48 && finaleTick % 4 == 0) {
                int idx = (int) (finaleTick / 4);
                if (idx >= 0 && idx < COUNT) {
                    ColorWrapper col = ORDER[idx].constellation().getConstellationColor();
                    ColorWrapper bright = col.brighter();
                    Vec3 crown = geo.pillarBase(idx).add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0);
                    EffectHelper.of(EffectTemplatesAS.ATTUNEMENT_RELAY_FLARE)
                            .spawn(new Vector3(crown))
                            .color(FXColorFunction.constant(bright))
                            .setScale(1.85F)
                            .setAlpha(0.84F)
                            .alpha(FXAlphaFunction.FADE_OUT)
                            .setMaxAge(22);
                    CoronationParticleEffects.spawnHomingParticlesToPlayer(geo.pillarBase(idx), playerTarget, col, bright, rand, 10);
                }
            }

            int infusionStreams = finaleTick >= 48 ? 18 : 8;
            for (int m = 0; m < infusionStreams; m++) {
                int idx = (int) ((now * 5L + m) % COUNT);
                ColorWrapper col = ORDER[idx].constellation().getConstellationColor();
                CoronationParticleEffects.spawnHomingParticlesToPlayer(geo.pillarBase(idx), playerTarget, col, col.brighter(), rand, 1);
            }
        }

        if (age >= FINALE && age < END - 14) {
            CoronationParticleEffects.tickCourtyardBladeWake(session, level, center, now, rand, age < CLIMAX + 104, Coronation.bladeAngularSpeed(age));
        }

        if (age == CLIMAX) {
            CoronationParticleEffects.spawnFinaleSupernova(geo, center, rand);
        }

        if (age > CLIMAX && age < CLIMAX + 36) {
            for (int m = 0; m < 4; m++) {
                int idx = (int) ((now * 3L + m) % COUNT);
                ColorWrapper col = ORDER[idx].constellation().getConstellationColor();
                CoronationParticleEffects.spawnHomingParticlesToPlayer(geo.pillarBase(idx), playerTarget, col, col.brighter(), rand, 1);
            }
        }

        if (age > CLIMAX && age < END - 14) {
            int flakes = age < CLIMAX + 95 ? 6 : 3;
            for (int i = 0; i < flakes; i++) {
                double ang = rand.nextDouble() * Math.TAU;
                double rad = rand.nextDouble() * 12.0;
                Vector3 at = new Vector3(
                        center.x + Math.cos(ang) * rad,
                        center.y + 0.8 + rand.nextDouble() * 11.0,
                        center.z + Math.sin(ang) * rad);
                ColorWrapper col = ORDER[rand.nextInt(COUNT)].constellation().getConstellationColor().brighter();
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(at)
                        .color(FXColorFunction.constant(i == 0 ? ColorWrapper.WHITE : col))
                        .setAlpha(0.76F)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setScale(0.24F + rand.nextFloat() * 0.16F)
                        .setMotion(new Vector3(
                                (rand.nextDouble() - 0.5) * 0.025,
                                -0.014 + rand.nextDouble() * 0.018,
                                (rand.nextDouble() - 0.5) * 0.025))
                        .setMaxAge(55 + rand.nextInt(30));
            }
        }
    }

    static void drawAdditiveEffects(VertexConsumer ribbons, VertexConsumer stars, ClientSession session,
                                    Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                    float visibility, float time, long now, float partial) {
        CoronationCeremonyRenderer.drawAdditiveEffects(ribbons, stars, session, camPos, camRight, camUp, visibility, time, now, partial);
    }

    static void drawSkyConstellations(MultiBufferSource.BufferSource buffers, ClientSession session,
                                      Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                      long now, float partial, float opacity) {
        CoronationCeremonyRenderer.drawSkyConstellations(buffers, session, camPos, camRight, camUp, now, partial, opacity);
    }

    static void drawDescendingAndImprints(MultiBufferSource.BufferSource buffers, ClientSession session,
                                          Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                          long now, float partial, float opacity) {
        CoronationCeremonyRenderer.drawDescendingAndImprints(buffers, session, camPos, camRight, camUp, now, partial, opacity);
    }

    static float smooth(float prog) {
        float clamped = Mth.clamp(prog, 0F, 1F);
        return clamped * clamped * (3F - 2F * clamped);
    }

    private static class CeremonyCamera extends CameraViewEntity {

        private final ClientSession session;
        private final double startBehindAz;
        private final Vec3 startFocus;
        private Vector3 prevFocus = new Vector3();
        private Vector3 curFocus = new Vector3();
        private boolean firstPerson = true;

        CeremonyCamera(ClientSession session) {
            this.session = session;
            Vec3 center = session.geometry.courtyardCenter();
            LocalPlayer player = Minecraft.getInstance().player;
            Vec3 look = player != null ? player.getLookAngle() : new Vec3(0, 0, 1);
            Vec3 horiz = new Vec3(look.x, 0, look.z);
            if (horiz.lengthSqr() < 1.0E-4) {
                horiz = new Vec3(0, 0, 1);
            }
            this.startBehindAz = Math.atan2(-horiz.z, -horiz.x);
            this.startFocus = center.add(0, 1.62, 0).add(look.scale(10.0));

            this.sampleCamera(FINALE, true);
            this.xo = this.getX();
            this.yo = this.getY();
            this.zo = this.getZ();
            this.prevFocus = this.curFocus.copy();
        }

        boolean isFirstPerson() {
            return this.firstPerson;
        }

        @Override
        public void moveEntityTick(LocalPlayer player, int tick) {
            if (player == null || player.level() == null) return;
            float age = Math.max(FINALE, player.level().getGameTime() - this.session.clientPhaseTick);
            Vec3 center = this.session.geometry.courtyardCenter();
            double lift = Coronation.playerLift(Math.min(age, END));
            player.setDeltaMovement(Vec3.ZERO);
            player.setPos(center.x, center.y + lift, center.z);
            this.sampleCamera(age, false);
        }

        @Override
        public void transformToFocusOnPoint(Vector3 toFocus, float pTicks, boolean propagate) {
            if (!propagate) return;
            double ix = Mth.lerp(pTicks, this.xo, this.getX());
            double iy = Mth.lerp(pTicks, this.yo, this.getY());
            double iz = Mth.lerp(pTicks, this.zo, this.getZ());

            double fx = Mth.lerp(pTicks, this.prevFocus.getX(), this.curFocus.getX());
            double fy = Mth.lerp(pTicks, this.prevFocus.getY(), this.curFocus.getY());
            double fz = Mth.lerp(pTicks, this.prevFocus.getZ(), this.curFocus.getZ());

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

        private void sampleCamera(float age, boolean init) {
            Vec3 center = this.session.geometry.courtyardCenter();
            double lift = Coronation.playerLift(Math.min(age, END));
            Vec3 pos;
            Vec3 focus;

            if (age < CLIMAX) {
                float rawU = Mth.clamp((age - FINALE) / (float) CONVERGE, 0F, 1F);
                float pullU = smooth(Mth.clamp(rawU / 0.42F, 0F, 1F));
                double camAz = this.startBehindAz + smooth(rawU) * 1.95;
                double rad = Mth.lerp(pullU, 0.0, 15.6);
                double y = Mth.lerp(pullU, lift + 1.62, 10.6) + 0.7 * Math.sin(rawU * Math.PI);
                pos = center.add(Math.cos(camAz) * rad, y, Math.sin(camAz) * rad);
                this.firstPerson = rad < 1.25;

                Vec3 chestFocus = center.add(0, lift + Coronation.CHEST_HEIGHT_OFFSET + 0.25, 0);
                Vec3 targetFocus = this.startFocus.lerp(chestFocus, pullU);
                focus = init
                        ? targetFocus
                        : new Vec3(this.curFocus.getX(), this.curFocus.getY(), this.curFocus.getZ()).lerp(targetFocus, 0.24);
            } else {
                float totalOut = END - CLIMAX;
                float ft = Mth.clamp(age - CLIMAX, 0F, totalOut);
                float u = ft / totalOut;
                double baseAz = this.startBehindAz + 1.95;
                double camAz = baseAz + smooth(u) * 1.65;

                double rad;
                double y;
                Vec3 targetFocus;
                if (u < 0.72F) {
                    float w = smooth(u / 0.72F);
                    rad = Mth.lerp(w, 15.6, 10.8);
                    y = Mth.lerp(w, 10.6, 5.8);
                    targetFocus = center.add(0, lift + Coronation.CHEST_HEIGHT_OFFSET + 0.35, 0);
                } else {
                    float ret = smooth((u - 0.72F) / 0.28F);
                    rad = Mth.lerp(ret, 10.8, 0.0);
                    y = Mth.lerp(ret, 5.8, lift + 1.62);
                    Vec3 ahead = center.add(-Math.cos(camAz) * 8.0, 2.0, -Math.sin(camAz) * 8.0);
                    targetFocus = center.add(0, lift + Coronation.CHEST_HEIGHT_OFFSET + 0.35, 0).lerp(ahead, ret);
                }
                pos = center.add(Math.cos(camAz) * rad, y, Math.sin(camAz) * rad);
                this.firstPerson = rad < 1.25;
                focus = init
                        ? targetFocus
                        : new Vec3(this.curFocus.getX(), this.curFocus.getY(), this.curFocus.getZ()).lerp(targetFocus, 0.24);
            }

            this.xo = this.getX();
            this.yo = this.getY();
            this.zo = this.getZ();
            this.setPosRaw(pos.x, pos.y, pos.z);
            this.prevFocus = this.curFocus.copy();
            this.curFocus = new Vector3(focus);
            this.setCameraFocus(this.curFocus);
        }
    }
}
