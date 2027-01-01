package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry.NodeKind;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry.PathNode;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.network.GuidingStarActionPacket;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4fStack;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public class GuidingStarEffects {

    static final int COLOR_MOON_WHITE = 0xF8FCFF;
    static final int COLOR_STARLIGHT_CYAN = 0xC6ECFF;
    static final int COLOR_STARLIGHT_BLUE = 0x8FC7FF;
    static final int COLOR_CHAMPAGNE_GOLD = 0xEED492;

    static final RenderType STARLIGHT_STARS = RenderTypesAA.TRIANGLES_DEPTH;
    static final RenderType STARLIGHT_RIBBONS = RenderTypesAA.QUADS_DEPTH;

    private static final int MAX_STAR_TRAIL = 14;

    private static final ColorWrapper FX_STAR_1 = ColorWrapper.of(132, 206, 255);
    private static final ColorWrapper FX_STAR_2 = ColorWrapper.of(184, 232, 255);
    private static final ColorWrapper FX_STAR_3 = ColorWrapper.of(232, 246, 255);
    private static final ColorWrapper FX_GOLD = ColorWrapper.of(246, 224, 156);

    private static ClientLevel currentLevel;
    private static float prevRealmBlend;
    private static float realmBlend;

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        GuidingStarVoxelRenderer.registerRenderBuffers(event);
        GuidingStarDomeRenderer.registerRenderBuffers(event);
        GuidingStarWishRenderer.registerRenderBuffers(event);
        CourtyardCeremonyRegistry.registerRenderBuffers(event);
    }

    public static void clear() {
        CourtyardCeremonyRegistry.stopAll();
        currentLevel = null;
        prevRealmBlend = 0F;
        realmBlend = 0F;
        GuidingStarRitual.clearClientSessions();
    }

    public static float localRealmBlend(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, prevRealmBlend, realmBlend), 0F, 1F);
    }

    public static void spawnStructureDissolve(Vec3 origin, Direction facing, long pathSeed,
                                              int minActiveNode, int maxUnlockedNode, boolean courtyardUnlocked) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        RandomSource rand = level.random;
        GuidingStarGeometry geo = new GuidingStarGeometry(origin, facing, pathSeed);

        int start = Math.max(0, minActiveNode);
        int limit = Math.min(maxUnlockedNode, geo.nodeCount() - 1);
        for (int i = start; i <= limit; i++) {
            PathNode node = geo.nodes().get(i);
            int count = (node.kind() == NodeKind.LANDING || node.kind() == NodeKind.ENTRY) ? 6 : 3;
            for (int m = 0; m < count; m++) {
                double ox = (rand.nextDouble() - 0.5) * 4.6;
                double oy = rand.nextDouble() * 1.1;
                double oz = (rand.nextDouble() - 0.5) * 4.6;
                ColorWrapper col = rand.nextFloat() < 0.24F ? FX_GOLD : (rand.nextFloat() < 0.5F ? FX_STAR_1 : FX_STAR_2);
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(node.center().x + ox, node.center().y + oy, node.center().z + oz))
                        .setScale(0.24F + rand.nextFloat() * 0.22F)
                        .setAlpha(0.92F)
                        .color(FXColorFunction.constant(col))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(
                                (rand.nextDouble() - 0.5) * 0.055,
                                0.035 + rand.nextDouble() * 0.075,
                                (rand.nextDouble() - 0.5) * 0.055))
                        .setMaxAge(26 + rand.nextInt(26));
            }
        }

        if (courtyardUnlocked) {
            Vec3 center = geo.courtyardCenter();
            for (int k = 0; k < 140; k++) {
                double ox = (rand.nextDouble() - 0.5) * (GuidingStarGeometry.COURTYARD_HALF * 2.0);
                double oz = (rand.nextDouble() - 0.5) * (GuidingStarGeometry.COURTYARD_HALF * 2.0);
                double oy = rand.nextDouble() * 1.4;
                ColorWrapper col = rand.nextFloat() < 0.28F ? FX_GOLD : (rand.nextFloat() < 0.55F ? FX_STAR_1 : FX_STAR_2);
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(center.x + ox, center.y + oy, center.z + oz))
                        .setScale(0.28F + rand.nextFloat() * 0.26F)
                        .setAlpha(0.95F)
                        .color(FXColorFunction.constant(col))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(
                                (rand.nextDouble() - 0.5) * 0.07,
                                0.04 + rand.nextDouble() * 0.09,
                                (rand.nextDouble() - 0.5) * 0.07))
                        .setMaxAge(30 + rand.nextInt(28));
            }
            for (int p = 0; p < GuidingStarGeometry.PILLAR_COUNT; p++) {
                Vec3 pillarBase = geo.pillarBase(p);
                for (int k = 0; k < 16; k++) {
                    EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                            .spawn(new Vector3(
                                    pillarBase.x + (rand.nextDouble() - 0.5) * 1.1,
                                    geo.summitY() + rand.nextDouble() * GuidingStarGeometry.PILLAR_HEIGHT,
                                    pillarBase.z + (rand.nextDouble() - 0.5) * 1.1))
                            .setScale(0.26F + rand.nextFloat() * 0.22F)
                            .setAlpha(0.92F)
                            .color(FXColorFunction.constant(rand.nextFloat() < 0.35F ? FX_GOLD : FX_STAR_2))
                            .alpha(FXAlphaFunction.FADE_OUT)
                            .setMotion(new Vector3((rand.nextDouble() - 0.5) * 0.06, 0.05 + rand.nextDouble() * 0.07, (rand.nextDouble() - 0.5) * 0.06))
                            .setMaxAge(28 + rand.nextInt(22));
                }
            }
            for (int k = 0; k < 32; k++) {
                double ang = (k / 32.0) * Math.PI * 2.0;
                double speed = 0.08 + rand.nextDouble() * 0.10;
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(center.x, center.y + 3.2, center.z))
                        .setScale(0.32F + rand.nextFloat() * 0.20F)
                        .setAlpha(0.98F)
                        .color(FXColorFunction.constant(k % 3 == 0 ? FX_GOLD : FX_STAR_1))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(Math.cos(ang) * speed, (rand.nextDouble() - 0.3) * 0.12, Math.sin(ang) * speed))
                        .setMaxAge(28 + rand.nextInt(18));
            }
        }
    }

    public static void spawnTouchdownRing(Vec3 pos) {
        spawnTouchdownRing(pos, 36, 1.0);
    }

    static void spawnTouchdownRing(Vec3 pos, int ringPoints, double spread) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        RandomSource rand = level.random;
        for (int i = 0; i < ringPoints; i++) {
            double ang = (i / (double) ringPoints) * Math.PI * 2.0;
            double cos = Math.cos(ang);
            double sin = Math.sin(ang);
            double speed = (0.14 + rand.nextDouble() * 0.04) * spread;
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(pos.x + cos * 0.35, pos.y + 0.12, pos.z + sin * 0.35))
                    .setScale(0.30F + rand.nextFloat() * 0.14F)
                    .setAlpha(0.94F)
                    .color(FXColorFunction.constant(i % 4 == 0 ? FX_GOLD : FX_STAR_2))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(cos * speed, 0.025 + rand.nextDouble() * 0.02, sin * speed))
                    .setMaxAge(22 + rand.nextInt(10));
            if ((i & 1) == 0) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(pos.x + cos * 0.28, pos.y + 0.15, pos.z + sin * 0.28))
                        .setScale(0.14F)
                        .setAlpha(0.98F)
                        .color(FXColorFunction.constant(FX_STAR_1))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(cos * (speed * 0.92), 0.035, sin * (speed * 0.92)))
                        .setMaxAge(18 + rand.nextInt(8));
            }
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (CourtyardCeremonyRegistry.shouldHideLocalPlayer(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        tryExitCourtyardOnRightClick(event.getEntity());
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide && tryExitCourtyardOnRightClick(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide && tryExitCourtyardOnRightClick(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (currentLevel != client.level) {
            clear();
            currentLevel = client.level;
        }
        if (currentLevel == null || client.isPaused()) return;

        long now = currentLevel.getGameTime();
        RandomSource rand = currentLevel.random;

        CourtyardCeremonyRegistry.tick(client.player == null ? null : GuidingStarRitual.clientSessionFor(client.player.getId()), now);

        prevRealmBlend = realmBlend;
        GuidingStarRitual.ClientSession local = client.player != null
                ? GuidingStarRitual.clientSessionFor(client.player.getId()) : null;
        if (local == null) {
            prevRealmBlend = 0F;
            realmBlend = 0F;
        } else {
            float targetBlend;
            if (local.phase == GuidingStarRitual.Phase.ASCENDING) {
                targetBlend = local.courtyardUnlocked
                        ? GuidingStarDomeRenderer.courtyardDomeTargetBlend(local.geometry, client.player.position())
                        : 0F;
            } else if (local.phase == GuidingStarRitual.Phase.IN_COURTYARD) {
                targetBlend = GuidingStarDomeRenderer.courtyardDomeTargetBlend(local.geometry, client.player.position());
            } else if (local.phase == GuidingStarRitual.Phase.RETURNING) {
                long age = now - local.clientPhaseTick;
                targetBlend = age >= GuidingStarRitual.RETURN_TELEPORT_TICK ? 0F : 1F;
            } else {
                targetBlend = 1F;
            }
            realmBlend = Mth.lerp(0.18F, realmBlend, targetBlend);
            if (targetBlend <= 0.001F && realmBlend < 0.008F) {
                realmBlend = 0F;
            } else if (targetBlend >= 0.999F && realmBlend > 0.992F) {
                realmBlend = 1F;
            }
        }

        for (GuidingStarRitual.ClientSession session : GuidingStarRitual.clientSessions()) {
            if (session.phase == GuidingStarRitual.Phase.RETURNING
                    && now - session.clientPhaseTick >= GuidingStarRitual.RETURN_TELEPORT_TICK) {
                continue;
            }
            GuidingStarGeometry geo = session.geometry;

            Vec3 targetStarPos;
            boolean wispConsumed = session.phase == GuidingStarRitual.Phase.CEREMONY_WAIT
                    || session.phase == GuidingStarRitual.Phase.CEREMONY_ACTIVE
                    || session.phase == GuidingStarRitual.Phase.COMPLETED
                    || session.phase == GuidingStarRitual.Phase.RETURNING;
            if (session.phase == GuidingStarRitual.Phase.FULFILLING) {
                long fulfillAge = Math.max(0L, now - session.clientPhaseTick);
                if (fulfillAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
                    wispConsumed = true;
                    targetStarPos = geo.courtyardCenter().add(0, 2.35, 0);
                } else if (fulfillAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 14) {
                    float dive = Mth.clamp((fulfillAge - (GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 14)) / 14F, 0F, 1F);
                    double hoverH = Mth.lerp(dive * dive, 4.4, 2.35);
                    targetStarPos = geo.courtyardCenter().add(0, hoverH, 0);
                } else {
                    targetStarPos = geo.courtyardCenter().add(0, 4.4 + 0.16 * Math.sin(now * 0.10), 0);
                }
            } else if (session.courtyardUnlocked || session.phase != GuidingStarRitual.Phase.ASCENDING) {
                targetStarPos = geo.courtyardCenter().add(0, 3.2 + 0.20 * Math.sin(now * 0.08), 0);
            } else {
                int leadIdx = Mth.clamp(session.guidingStarNode, 0, geo.nodeCount() - 1);
                targetStarPos = geo.nodes().get(leadIdx).guidingHoverPos().add(0, 0.16 * Math.sin(now * 0.10), 0);
            }

            session.prevStarPos = session.starPos;
            double distSq = session.starPos.distanceToSqr(targetStarPos);
            session.starPos = session.starPos.lerp(targetStarPos, distSq > 4.0 ? 0.18 : 0.14);
            if (!wispConsumed) {
                session.starTrail.add(session.starPos);
                if (session.starTrail.size() > MAX_STAR_TRAIL) {
                    session.starTrail.removeFirst();
                }
            } else if (!session.starTrail.isEmpty()) {
                session.starTrail.clear();
            }

            if (session.phase == GuidingStarRitual.Phase.FULFILLING) {
                GuidingStarWishRenderer.tickFulfillingWish(currentLevel, session, now, rand);
            }

            if (!wispConsumed && (now & 1L) == 0L) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(
                                session.starPos.x + (rand.nextDouble() - 0.5) * 0.35,
                                session.starPos.y + (rand.nextDouble() - 0.5) * 0.35,
                                session.starPos.z + (rand.nextDouble() - 0.5) * 0.35))
                        .setScale(0.16F + rand.nextFloat() * 0.10F)
                        .setAlpha(0.88F)
                        .color(FXColorFunction.constant(rand.nextFloat() < 0.38F ? FX_GOLD : FX_STAR_2))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3((rand.nextDouble() - 0.5) * 0.015, -0.02 - rand.nextDouble() * 0.02, (rand.nextDouble() - 0.5) * 0.015))
                        .setMaxAge(18 + rand.nextInt(12));
            }

            tickStepParticles(session, geo, now, rand);
            tickCourtyardParticles(session, geo, now, rand);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (GuidingStarRitual.clientSessions().isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        long now = client.level.getGameTime();
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            Matrix4fStack modelView = RenderSystem.getModelViewStack();
            modelView.pushMatrix().mul(event.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            try {
                GuidingStarVoxelRenderer.renderSolidVoxelArchitecture(buffers, camPos, now, partial);
            } finally {
                modelView.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            // Render the cosmos dome before particle engines so additive beams and particles stay visible in front of it.
            Vec3 camRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
            Vec3 camUp = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
            GuidingStarDomeRenderer.renderCosmosBackdrop(buffers, camPos, camRight, camUp, now, partial);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            Vec3 camRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
            Vec3 camUp = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
            GuidingStarWishRenderer.renderStarlightAndCosmos(buffers, camPos, camRight, camUp, now, partial);
        }
    }

    static void drawCondensingStarlightOutline(VertexConsumer ribbons, VertexConsumer stars,
                                               AABB box, Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                               double yOff, float alpha, float phase) {
        GuidingStarWishRenderer.drawCondensingStarlightOutline(ribbons, stars, box, camPos, camRight, camUp,
                yOff, alpha, phase, false);
    }

    static void drawCondensingStarlightOutline(VertexConsumer ribbons, VertexConsumer stars,
                                               AABB box, Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                               double yOff, float alpha, float phase, boolean spectral) {
        GuidingStarWishRenderer.drawCondensingStarlightOutline(ribbons, stars, box, camPos, camRight, camUp,
                yOff, alpha, phase, spectral);
    }

    static void spawnAstralBeam(Vector3 from, Vector3 to, ColorWrapper color, double width, float alpha, int lifetime) {
        GuidingStarWishRenderer.spawnAstralBeam(from, to, color, width, alpha, lifetime);
    }

    static float stairDomeFade(Vec3 nodeCenter, Vec3 domeCenter, float blend) {
        if (blend <= 0.01F) return 1F;
        double dist = nodeCenter.distanceTo(domeCenter);
        float insideDome = 1F - smoothstep(26.5F, (float) GuidingStarGeometry.DOME_STAIR_KEEP_RADIUS, (float) dist);
        return Mth.lerp(blend, 1F, insideDome);
    }

    static float nodeDissolveProgress(GuidingStarRitual.ClientSession session, int idx, long now, float partial) {
        if (idx < 0 || idx >= session.nodeDissolveTicks.length) return 0F;
        long dissolveTick = session.nodeDissolveTicks[idx];
        if (dissolveTick < 0L) return 0F;
        if (dissolveTick == 0L) return 1F;
        return Mth.clamp((now - dissolveTick + partial) / (float) GuidingStarRitual.STEP_DISSOLVE_TICKS, 0F, 1F);
    }

    static float nodeTailAndDissolveAlpha(GuidingStarRitual.ClientSession session, int idx, long now, float partial) {
        if (idx < 0 || idx >= session.nodeDissolveTicks.length) return 0F;
        long dissolveTick = session.nodeDissolveTicks[idx];
        if (dissolveTick == 0L) return 0F;
        if (dissolveTick > 0L) {
            float prog = Mth.clamp((now - dissolveTick + partial) / (float) GuidingStarRitual.STEP_DISSOLVE_TICKS, 0F, 1F);
            if (prog >= 1F) return 0F;
            return session.nodeDissolveStartAlpha[idx] * (1F - smoothstep(0F, 1F, prog));
        }
        return GuidingStarRitual.ClientSession.tailTranslucency(session.minActiveNode, idx);
    }

    static float nodeCondenseProgress(GuidingStarRitual.ClientSession session, int idx, long now, float partial) {
        if (idx < 0 || idx >= session.nodeUnlockTicks.length) return 0F;
        long unlockTick = session.nodeUnlockTicks[idx];
        if (unlockTick < 0L) return 0F;
        return Mth.clamp((now - unlockTick + partial) / (float) GuidingStarRitual.STEP_CONDENSE_TICKS, 0F, 1F);
    }

    static float waveProgress(float elapsed, float delay, float duration) {
        return Mth.clamp((elapsed - delay) / duration, 0F, 1F);
    }

    static float smoothstep(float edge0, float edge1, float value) {
        float prog = Mth.clamp((value - edge0) / (edge1 - edge0), 0F, 1F);
        return prog * prog * (3F - 2F * prog);
    }

    static double riseOffset(float prog, double depth) {
        float inv = 1F - easeOutCubic(Mth.clamp(prog, 0F, 1F));
        return -depth * Math.pow(inv, 1.55);
    }

    static float sessionVisibility(GuidingStarRitual.ClientSession session, long now, float partial) {
        if (session.phase == GuidingStarRitual.Phase.RETURNING) {
            float age = now - session.clientPhaseTick + partial;
            if (age >= GuidingStarRitual.RETURN_TELEPORT_TICK) return 0F;
            return 1F;
        }
        return 1F;
    }

    static float easeOutCubic(float prog) {
        float inv = 1F - prog;
        return 1F - inv * inv * inv;
    }

    static int color(int rgb, float alpha) {
        return FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255),
                (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
    }

    static int shadeColor(int rgb, float mul, float alpha) {
        int red = Mth.clamp(Math.round(((rgb >> 16) & 0xFF) * mul), 0, 255);
        int green = Mth.clamp(Math.round(((rgb >> 8) & 0xFF) * mul), 0, 255);
        int blue = Mth.clamp(Math.round((rgb & 0xFF) * mul), 0, 255);
        return FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255), red, green, blue);
    }

    private static boolean tryExitCourtyardOnRightClick(Player player) {
        if (player == null) return false;
        GuidingStarRitual.ClientSession session = GuidingStarRitual.clientSessionFor(player.getId());
        if (session == null || session.phase != GuidingStarRitual.Phase.IN_COURTYARD) return false;

        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getViewVector(1.0F);
        Vec3 toStar = session.starPos.subtract(eye);
        double proj = toStar.dot(look);
        if (proj < 0.2 || proj > 15.0) return false;
        double perpDistSq = toStar.lengthSqr() - proj * proj;
        if (perpDistSq <= 1.35 * 1.35) {
            PacketDistributor.sendToServer(new GuidingStarActionPacket(GuidingStarActionPacket.ACTION_EXIT_COURTYARD));
            return true;
        }
        return false;
    }

    private static void tickStepParticles(GuidingStarRitual.ClientSession session, GuidingStarGeometry geo,
                                          long now, RandomSource rand) {
        int limit = Math.min(session.maxUnlockedNode, geo.nodeCount() - 1);
        for (int i = Math.max(0, limit - 9); i <= limit; i++) {
            long unlockTick = session.nodeUnlockTicks[i];
            if (unlockTick < 0L) continue;
            long nodeAge = now - unlockTick;
            if (nodeAge >= 0L && nodeAge < GuidingStarRitual.STEP_CONDENSE_TICKS) {
                PathNode node = geo.nodes().get(i);
                float prog = nodeAge / (float) GuidingStarRitual.STEP_CONDENSE_TICKS;
                double yOff = riseOffset(prog, 2.4);
                for (int m = 0; m < 2; m++) {
                    double ox = (rand.nextDouble() - 0.5) * 4.4;
                    double oz = (rand.nextDouble() - 0.5) * 4.4;
                    EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                            .spawn(new Vector3(node.center().x + ox, node.center().y + yOff - 0.35, node.center().z + oz))
                            .setScale(0.16F + rand.nextFloat() * 0.14F)
                            .setAlpha(0.85F)
                            .color(FXColorFunction.constant(rand.nextFloat() < 0.22F ? FX_GOLD : FX_STAR_2))
                            .alpha(FXAlphaFunction.FADE_OUT)
                            .setMotion(new Vector3(0, 0.085 + rand.nextDouble() * 0.055, 0))
                            .setMaxAge(16 + rand.nextInt(10));
                }
            }
        }

        int dissolveLimit = Math.min(session.minActiveNode, geo.nodeCount());
        for (int i = Math.max(0, dissolveLimit - 16); i < dissolveLimit; i++) {
            long dissolveTick = session.nodeDissolveTicks[i];
            if (dissolveTick <= 0L) continue;
            long dissolveAge = now - dissolveTick;
            if (dissolveAge >= 0L && dissolveAge < GuidingStarRitual.STEP_DISSOLVE_TICKS - 4 && (dissolveAge & 1L) == 0L) {
                PathNode node = geo.nodes().get(i);
                int moteCount = (node.kind() == NodeKind.LANDING || node.kind() == NodeKind.ENTRY) ? 3 : 2;
                for (int m = 0; m < moteCount; m++) {
                    double ox = (rand.nextDouble() - 0.5) * 4.4;
                    double oy = rand.nextDouble() * 0.85;
                    double oz = (rand.nextDouble() - 0.5) * 4.4;
                    ColorWrapper col = rand.nextFloat() < 0.22F ? FX_GOLD : (rand.nextFloat() < 0.5F ? FX_STAR_1 : FX_STAR_2);
                    EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                            .spawn(new Vector3(node.center().x + ox, node.center().y + oy, node.center().z + oz))
                            .setScale(0.18F + rand.nextFloat() * 0.14F)
                            .setAlpha(0.84F)
                            .color(FXColorFunction.constant(col))
                            .alpha(FXAlphaFunction.FADE_OUT)
                            .setMotion(new Vector3(
                                    (rand.nextDouble() - 0.5) * 0.028,
                                    0.042 + rand.nextDouble() * 0.048,
                                    (rand.nextDouble() - 0.5) * 0.028))
                            .setMaxAge(20 + rand.nextInt(14));
                }
            }
        }
    }

    private static void tickCourtyardParticles(GuidingStarRitual.ClientSession session, GuidingStarGeometry geo,
                                               long now, RandomSource rand) {
        if (!session.courtyardUnlocked) return;
        long courtyardAge = now - session.courtyardUnlockTick;
        Vec3 center = geo.courtyardCenter();
        if (courtyardAge >= 0L && courtyardAge < GuidingStarRitual.COURTYARD_CONDENSE_TICKS) {
            for (int m = 0; m < 4; m++) {
                double ox = (rand.nextDouble() - 0.5) * GuidingStarGeometry.COURTYARD_HALF * 2.0;
                double oz = (rand.nextDouble() - 0.5) * GuidingStarGeometry.COURTYARD_HALF * 2.0;
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(center.x + ox, geo.summitY() - 1.8, center.z + oz))
                        .setScale(0.18F + rand.nextFloat() * 0.14F)
                        .setAlpha(0.84F)
                        .color(FXColorFunction.constant(rand.nextFloat() < 0.26F ? FX_GOLD : FX_STAR_2))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(0, 0.095 + rand.nextDouble() * 0.05, 0))
                        .setMaxAge(20 + rand.nextInt(12));
            }
        }
        if (courtyardAge > 44L) {
            boolean fulfilling = session.phase == GuidingStarRitual.Phase.FULFILLING;
            int count = fulfilling ? 7 : 4;
            ColorWrapper primaryFx = session.wishPalette.primaryColor();
            ColorWrapper secondaryFx = session.wishPalette.secondaryColor();
            for (int i = 0; i < count; i++) {
                double ang = rand.nextDouble() * Math.TAU;
                double rad = Math.sqrt(rand.nextDouble()) * (GuidingStarGeometry.SANCTUARY_RADIUS + 0.35);
                Vector3 pos = new Vector3(
                        center.x + Math.cos(ang) * rad,
                        geo.summitY() + 0.06,
                        center.z + Math.sin(ang) * rad);
                float scale = (fulfilling ? 0.48F : 0.38F) + rand.nextFloat() * 0.46F;
                float gravity = (fulfilling ? 0.0014F : 0.0008F) + rand.nextFloat() * 0.00035F;
                int age = 32 + rand.nextInt(22);
                ColorWrapper outerCol = fulfilling
                        ? (rand.nextFloat() < 0.55F ? primaryFx : secondaryFx)
                        : randomStarlightColor(rand);

                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(pos)
                        .setScale(scale)
                        .setAlpha(0.82F)
                        .color(FXColorFunction.constant(outerCol))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setGravity(Vector3.y(gravity))
                        .setMaxAge(age);
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(pos)
                        .setScale(scale * 0.30F)
                        .setAlpha(0.86F)
                        .color(FXColorFunction.WHITE)
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setGravity(Vector3.y(gravity))
                        .setMaxAge(age);
            }
        }
    }

    private static ColorWrapper randomStarlightColor(RandomSource rand) {
        return switch (rand.nextInt(3)) {
            case 0 -> FX_STAR_1;
            case 1 -> FX_STAR_2;
            default -> FX_STAR_3;
        };
    }
}
