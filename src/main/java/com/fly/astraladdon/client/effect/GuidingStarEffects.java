package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.client.render.StarRainTrail;
import com.fly.astraladdon.client.render.TrailCurve;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry.NodeKind;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry.PathNode;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.guidingstar.WishEffectPalette;
import com.fly.astraladdon.common.network.GuidingStarActionPacket;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXPersistenceFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Renders the Guiding Star stairway and 25x25 Astral Courtyard on an integer 1.0-block / 0.5-slab
 * voxel grid using Astral Sorcery's marble and pillar models at 1:1 pixel scale.
 */
@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class GuidingStarEffects {
    private static final ResourceLocation TEX_MARBLE_RAW = asBlock("marble_raw.png");
    private static final ResourceLocation TEX_MARBLE_BRICKS = asBlock("marble_bricks.png");
    private static final ResourceLocation TEX_MARBLE_ARCH = asBlock("marble_arch.png");
    private static final ResourceLocation TEX_MARBLE_CHISELED = asBlock("marble_chiseled.png");
    private static final ResourceLocation TEX_MARBLE_ENGRAVED = asBlock("marble_engraved.png");
    private static final ResourceLocation TEX_MARBLE_RUNED = asBlock("marble_runed.png");
    private static final ResourceLocation TEX_SOOTY_MARBLE_RAW = asBlock("sooty_marble_raw.png");
    private static final ResourceLocation TEX_PILLAR_MID = asBlock("marble_pillar.png");
    private static final ResourceLocation TEX_PILLAR_BOT = asBlock("marble_pillar_bottom.png");
    private static final ResourceLocation TEX_PILLAR_TOP = asBlock("marble_pillar_top.png");
    private static final ResourceLocation TEX_PILLAR_INNER = asBlock("marble_pillar_inner.png");
    private static final ResourceLocation TEX_PILLAR_UPDOWN = asBlock("marble_pillar_updown.png");
    private static final ResourceLocation TEX_BALUSTRADE_RAIL =
            AstralAddon.key("textures/effect/guiding_star/marble_balustrade_rail.png");
    private static final ResourceLocation TEX_BALUSTRADE_SPINDLE =
            AstralAddon.key("textures/effect/guiding_star/marble_balustrade_spindle.png");
    private static final ResourceLocation TEX_BALUSTRADE_ELBOW =
            AstralAddon.key("textures/effect/guiding_star/marble_balustrade_elbow.png");
    private static final ResourceLocation TEX_LIQUID_STARLIGHT = asBlock("liquid_starlight_still.png");

    private static final int STARLIGHT_FRAMES = 64;
    private static final int MAX_STAR_TRAIL = 14;
    private static final float UV_2PX = 2F / 16F;
    private static final float UV_4PX = 4F / 16F;
    private static final float UV_12PX = 12F / 16F;
    private static final float UV_14PX = 14F / 16F;

    private static final int COLOR_MOON_WHITE = 0xF8FCFF;
    private static final int COLOR_STARLIGHT_CYAN = 0xC6ECFF;
    private static final int COLOR_STARLIGHT_BLUE = 0x8FC7FF;
    private static final int COLOR_CHAMPAGNE_GOLD = 0xEED492;

    // Vivid-Spark-inspired starlight mote palette (outer soft aura paired with crisp WHITE 0.3x core)
    private static final ColorWrapper FX_STAR_1 = ColorWrapper.of(132, 206, 255);
    private static final ColorWrapper FX_STAR_2 = ColorWrapper.of(184, 232, 255);
    private static final ColorWrapper FX_STAR_3 = ColorWrapper.of(232, 246, 255);
    private static final ColorWrapper FX_GOLD = ColorWrapper.of(246, 224, 156);

    private static final RenderType MARBLE_RAW = solidVoxelType("guiding_marble_raw", TEX_MARBLE_RAW);
    private static final RenderType MARBLE_BRICKS = solidVoxelType("guiding_marble_bricks", TEX_MARBLE_BRICKS);
    private static final RenderType MARBLE_ARCH = solidVoxelType("guiding_marble_arch", TEX_MARBLE_ARCH);
    private static final RenderType MARBLE_CHISELED = solidVoxelType("guiding_marble_chiseled", TEX_MARBLE_CHISELED);
    private static final RenderType MARBLE_ENGRAVED = solidVoxelType("guiding_marble_engraved", TEX_MARBLE_ENGRAVED);
    private static final RenderType MARBLE_RUNED = solidVoxelType("guiding_marble_runed", TEX_MARBLE_RUNED);
    private static final RenderType SOOTY_MARBLE_RAW = solidVoxelType("guiding_sooty_marble_raw", TEX_SOOTY_MARBLE_RAW);
    private static final RenderType PILLAR_MID = solidVoxelType("guiding_pillar_mid", TEX_PILLAR_MID);
    private static final RenderType PILLAR_BOT = solidVoxelType("guiding_pillar_bot", TEX_PILLAR_BOT);
    private static final RenderType PILLAR_TOP = solidVoxelType("guiding_pillar_top", TEX_PILLAR_TOP);
    private static final RenderType PILLAR_INNER = solidVoxelType("guiding_pillar_inner", TEX_PILLAR_INNER);
    private static final RenderType PILLAR_UPDOWN = solidVoxelType("guiding_pillar_updown", TEX_PILLAR_UPDOWN);
    private static final RenderType BALUSTRADE_RAIL = solidVoxelType("guiding_balustrade_rail", TEX_BALUSTRADE_RAIL);
    private static final RenderType BALUSTRADE_SPINDLE = solidVoxelType("guiding_balustrade_spindle", TEX_BALUSTRADE_SPINDLE);
    private static final RenderType BALUSTRADE_ELBOW = solidVoxelType("guiding_balustrade_elbow", TEX_BALUSTRADE_ELBOW);

    private static final RenderType LIQUID_STARLIGHT = RenderType.create(
            AstralAddon.key("guiding_liquid_starlight").toString(),
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .atlasTexture(TEX_LIQUID_STARLIGHT)
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ALPHA)
                    .particleShaderTarget()
                    .build());

    private static final RenderType ASTRAL_DOME = RenderType.create(
            AstralAddon.key("guiding_astral_dome").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ALPHA)
                    .build());

    private static final RenderType ASTRAL_DOME_OPAQUE = RenderType.create(
            AstralAddon.key("guiding_astral_dome_opaque").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableCull()
                    .blend(Blending.ALPHA)
                    .build());

    static final RenderType STARLIGHT_STARS = RenderType.create(
            AstralAddon.key("guiding_starlight_stars").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 16384, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ADDITIVE_ALPHA)
                    .particleShaderTarget()
                    .build());

    static final RenderType STARLIGHT_RIBBONS = RenderType.create(
            AstralAddon.key("guiding_starlight_ribbons").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 32768, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture()
                    .disableDepthMask()
                    .disableCull()
                    .blend(Blending.ADDITIVE_ALPHA)
                    .particleShaderTarget()
                    .build());

    private static final int DOME_STAR_COUNT = 1600;
    private static final double DOME_RADIUS = GuidingStarGeometry.DOME_RADIUS;
    private static final DomeStar[] DOME_STARS = buildDomeStars();
    private static final int DOME_LAT = 16;
    private static final int DOME_LON = 32;
    private static final int RING_SIDES = 36;

    private static ClientLevel currentLevel;
    private static float prevRealmBlend;
    private static float realmBlend;

    private GuidingStarEffects() {}

    private static ResourceLocation asBlock(String name) {
        return ResourceLocation.fromNamespaceAndPath("astralsorcery", "textures/block/" + name);
    }

    private static RenderType solidVoxelType(String name, ResourceLocation texture) {
        return RenderType.create(
                AstralAddon.key(name).toString(),
                DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
                RenderTypeBuilder.builder()
                        .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .atlasTexture(texture)
                        .blend(Blending.ALPHA)
                        .build());
    }

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(MARBLE_RAW);
        event.registerRenderBuffer(MARBLE_BRICKS);
        event.registerRenderBuffer(MARBLE_ARCH);
        event.registerRenderBuffer(MARBLE_CHISELED);
        event.registerRenderBuffer(MARBLE_ENGRAVED);
        event.registerRenderBuffer(MARBLE_RUNED);
        event.registerRenderBuffer(SOOTY_MARBLE_RAW);
        event.registerRenderBuffer(PILLAR_MID);
        event.registerRenderBuffer(PILLAR_BOT);
        event.registerRenderBuffer(PILLAR_TOP);
        event.registerRenderBuffer(PILLAR_INNER);
        event.registerRenderBuffer(PILLAR_UPDOWN);
        event.registerRenderBuffer(BALUSTRADE_RAIL);
        event.registerRenderBuffer(BALUSTRADE_SPINDLE);
        event.registerRenderBuffer(BALUSTRADE_ELBOW);
        event.registerRenderBuffer(LIQUID_STARLIGHT);
        event.registerRenderBuffer(ASTRAL_DOME);
        event.registerRenderBuffer(ASTRAL_DOME_OPAQUE);
        event.registerRenderBuffer(STARLIGHT_STARS);
        event.registerRenderBuffer(STARLIGHT_RIBBONS);
        CoronationEffects.registerRenderBuffers(event);
    }

    public static void clear() {
        CoronationEffects.stop();
        currentLevel = null;
        prevRealmBlend = realmBlend = 0F;
        GuidingStarRitual.clearClientSessions();
    }

    public static float localRealmBlend(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, prevRealmBlend, realmBlend), 0F, 1F);
    }

    /** Dissolves the remaining visible Stairway / Astral Courtyard into billowing starlight motes on ritual exit. */
    public static void spawnStructureDissolve(Vec3 origin, Direction facing, long pathSeed,
                                              int minActiveNode, int maxUnlockedNode, boolean courtyardUnlocked) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        var rng = level.random;
        GuidingStarGeometry geo = new GuidingStarGeometry(origin, facing, pathSeed);

        int start = Math.max(0, minActiveNode);
        int limit = Math.min(maxUnlockedNode, geo.nodeCount() - 1);
        for (int i = start; i <= limit; i++) {
            PathNode node = geo.nodes().get(i);
            int count = (node.kind() == NodeKind.LANDING || node.kind() == NodeKind.ENTRY) ? 6 : 3;
            for (int m = 0; m < count; m++) {
                double ox = (rng.nextDouble() - 0.5) * 4.6;
                double oy = rng.nextDouble() * 1.1;
                double oz = (rng.nextDouble() - 0.5) * 4.6;
                ColorWrapper col = rng.nextFloat() < 0.24F ? FX_GOLD : (rng.nextFloat() < 0.5F ? FX_STAR_1 : FX_STAR_2);
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(node.center().x + ox, node.center().y + oy, node.center().z + oz))
                        .setScale(0.24F + rng.nextFloat() * 0.22F)
                        .setAlpha(0.92F)
                        .color(FXColorFunction.constant(col))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(
                                (rng.nextDouble() - 0.5) * 0.055,
                                0.035 + rng.nextDouble() * 0.075,
                                (rng.nextDouble() - 0.5) * 0.055))
                        .setMaxAge(26 + rng.nextInt(26));
            }
        }

        if (courtyardUnlocked) {
            Vec3 c = geo.courtyardCenter();
            // Courtyard floor & perimeter burst
            for (int k = 0; k < 140; k++) {
                double ox = (rng.nextDouble() - 0.5) * (GuidingStarGeometry.COURTYARD_HALF * 2.0);
                double oz = (rng.nextDouble() - 0.5) * (GuidingStarGeometry.COURTYARD_HALF * 2.0);
                double oy = rng.nextDouble() * 1.4;
                ColorWrapper col = rng.nextFloat() < 0.28F ? FX_GOLD : (rng.nextFloat() < 0.55F ? FX_STAR_1 : FX_STAR_2);
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(c.x + ox, c.y + oy, c.z + oz))
                        .setScale(0.28F + rng.nextFloat() * 0.26F)
                        .setAlpha(0.95F)
                        .color(FXColorFunction.constant(col))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(
                                (rng.nextDouble() - 0.5) * 0.07,
                                0.04 + rng.nextDouble() * 0.09,
                                (rng.nextDouble() - 0.5) * 0.07))
                        .setMaxAge(30 + rng.nextInt(28));
            }
            // 6 colonnade pillars & floating Guiding Star core burst
            for (int p = 0; p < GuidingStarGeometry.PILLAR_COUNT; p++) {
                Vec3 pb = geo.pillarBase(p);
                for (int k = 0; k < 16; k++) {
                    EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                            .spawn(new Vector3(
                                    pb.x + (rng.nextDouble() - 0.5) * 1.1,
                                    geo.summitY() + rng.nextDouble() * GuidingStarGeometry.PILLAR_HEIGHT,
                                    pb.z + (rng.nextDouble() - 0.5) * 1.1))
                            .setScale(0.26F + rng.nextFloat() * 0.22F)
                            .setAlpha(0.92F)
                            .color(FXColorFunction.constant(rng.nextFloat() < 0.35F ? FX_GOLD : FX_STAR_2))
                            .alpha(FXAlphaFunction.FADE_OUT)
                            .setMotion(new Vector3((rng.nextDouble() - 0.5) * 0.06, 0.05 + rng.nextDouble() * 0.07, (rng.nextDouble() - 0.5) * 0.06))
                            .setMaxAge(28 + rng.nextInt(22));
                }
            }
            for (int k = 0; k < 32; k++) {
                double a = (k / 32.0) * Math.PI * 2.0;
                double spd = 0.08 + rng.nextDouble() * 0.10;
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(c.x, c.y + 3.2, c.z))
                        .setScale(0.32F + rng.nextFloat() * 0.20F)
                        .setAlpha(0.98F)
                        .color(FXColorFunction.constant(k % 3 == 0 ? FX_GOLD : FX_STAR_1))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(Math.cos(a) * spd, (rng.nextDouble() - 0.3) * 0.12, Math.sin(a) * spd))
                        .setMaxAge(28 + rng.nextInt(18));
            }
        }
    }

    /** Spawns an expanding radial ring of luminous starlight motes around the player's feet upon safe touchdown. */
    public static void spawnTouchdownRing(Vec3 pos) {
        spawnTouchdownRing(pos, 36, 1.0);
    }

    static void spawnTouchdownRing(Vec3 pos, int ringPoints, double spread) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        var rng = level.random;
        for (int i = 0; i < ringPoints; i++) {
            double ang = (i / (double) ringPoints) * Math.PI * 2.0;
            double cos = Math.cos(ang);
            double sin = Math.sin(ang);
            double speed = (0.14 + rng.nextDouble() * 0.04) * spread;
            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                    .spawn(new Vector3(pos.x + cos * 0.35, pos.y + 0.12, pos.z + sin * 0.35))
                    .setScale(0.30F + rng.nextFloat() * 0.14F)
                    .setAlpha(0.94F)
                    .color(FXColorFunction.constant(i % 4 == 0 ? FX_GOLD : FX_STAR_2))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(cos * speed, 0.025 + rng.nextDouble() * 0.02, sin * speed))
                    .setMaxAge(22 + rng.nextInt(10));
            // Bright pure-white inner sparkle mote
            if ((i & 1) == 0) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(pos.x + cos * 0.28, pos.y + 0.15, pos.z + sin * 0.28))
                        .setScale(0.14F)
                        .setAlpha(0.98F)
                        .color(FXColorFunction.constant(FX_STAR_1))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3(cos * (speed * 0.92), 0.035, sin * (speed * 0.92)))
                        .setMaxAge(18 + rng.nextInt(8));
            }
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (CoronationEffects.shouldHideLocalPlayer(event.getEntity())) {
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

    private static boolean tryExitCourtyardOnRightClick(net.minecraft.world.entity.player.Player player) {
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

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (currentLevel != client.level) {
            clear();
            currentLevel = client.level;
        }
        if (currentLevel == null || client.isPaused()) return;

        long now = currentLevel.getGameTime();
        var rng = currentLevel.random;

        CoronationEffects.tick(client.player == null ? null : GuidingStarRitual.clientSessionFor(client.player.getId()), now);

        // 1. Astral Cosmos Dome fades smoothly in/out by proximity across the courtyard archway
        //    (inspired by Astral Sorcery's Celestial Gateway distance fade!).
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
                        ? courtyardDomeTargetBlend(local.geometry, client.player.position())
                        : 0F;
            } else if (local.phase == GuidingStarRitual.Phase.IN_COURTYARD) {
                targetBlend = courtyardDomeTargetBlend(local.geometry, client.player.position());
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

        // 2. Guiding Star glide, smooth artifact/reward interpolation, condensation & Vivid-Spark starlight field
        for (GuidingStarRitual.ClientSession s : GuidingStarRitual.clientSessions()) {
            if (s.phase == GuidingStarRitual.Phase.RETURNING && now - s.clientPhaseTick >= GuidingStarRitual.RETURN_TELEPORT_TICK) {
                continue;
            }
            GuidingStarGeometry g = s.geometry;

            Vec3 targetStarPos;
            boolean wispConsumed = s.phase == GuidingStarRitual.Phase.CORONATION_WAIT
                    || s.phase == GuidingStarRitual.Phase.CORONATION_CEREMONY
                    || s.phase == GuidingStarRitual.Phase.COMPLETED
                    || s.phase == GuidingStarRitual.Phase.RETURNING;
            if (s.phase == GuidingStarRitual.Phase.FULFILLING) {
                long fAge = Math.max(0L, now - s.clientPhaseTick);
                if (fAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
                    wispConsumed = true;
                    targetStarPos = g.courtyardCenter().add(0, 2.35, 0);
                } else if (fAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 14) {
                    float dive = Mth.clamp((fAge - (GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 14)) / 14F, 0F, 1F);
                    double hoverH = Mth.lerp(dive * dive, 4.4, 2.35);
                    targetStarPos = g.courtyardCenter().add(0, hoverH, 0);
                } else {
                    targetStarPos = g.courtyardCenter().add(0, 4.4 + 0.16 * Math.sin(now * 0.10), 0);
                }
            } else if (s.courtyardUnlocked || s.phase != GuidingStarRitual.Phase.ASCENDING) {
                targetStarPos = g.courtyardCenter().add(0, 3.2 + 0.20 * Math.sin(now * 0.08), 0);
            } else {
                int leadIdx = Mth.clamp(s.guidingStarNode, 0, g.nodeCount() - 1);
                targetStarPos = g.nodes().get(leadIdx).guidingHoverPos().add(0, 0.16 * Math.sin(now * 0.10), 0);
            }

            s.prevStarPos = s.starPos;
            double distSq = s.starPos.distanceToSqr(targetStarPos);
            s.starPos = s.starPos.lerp(targetStarPos, distSq > 4.0 ? 0.18 : 0.14);
            if (!wispConsumed) {
                s.starTrail.add(s.starPos);
                if (s.starTrail.size() > MAX_STAR_TRAIL) {
                    s.starTrail.removeFirst();
                }
            } else if (!s.starTrail.isEmpty()) {
                s.starTrail.clear();
            }

            // Silky-smooth 60+ FPS client-tick positioning & native Astral-style Wish Climax VFX
            if (s.phase == GuidingStarRitual.Phase.FULFILLING) {
                long fAge = Math.max(0L, now - s.clientPhaseTick);
                Vec3 poolCenter = g.courtyardCenter();
                WishEffectPalette palette = s.wishPalette;
                ColorWrapper primaryFx = palette.primaryColor();
                ColorWrapper secondaryFx = palette.secondaryColor();
                ColorWrapper coreFx = palette.coreColor();

                // Stage 1 (T-16): 12 Sanctuary Pillar native Astral beams + first slender zenith beam
                if (s.wishVfxStage < 1 && fAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 16) {
                    s.wishVfxStage = 1;
                    Vec3 focus = poolCenter.add(0, 2.35, 0);
                    for (int k = 0; k < GuidingStarGeometry.PILLAR_COUNT; k++) {
                        Vec3 crown = g.pillarBase(k).add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65, 0);
                        spawnAstralBeam(new Vector3(crown), new Vector3(focus), primaryFx, 0.16, 0.78F, 22);
                    }
                    spawnAstralBeam(new Vector3(poolCenter.add(0, 32.0, 0)),
                            new Vector3(poolCenter.add(0, 0.20, 0)), secondaryFx, 0.28, 0.72F, 34);
                }
                // Stage 2 (T-8): Escalating primary zenith beam + rising Astral twin-helix stardust
                if (s.wishVfxStage < 2 && fAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 8) {
                    s.wishVfxStage = 2;
                    spawnAstralBeam(new Vector3(poolCenter.add(0, 32.0, 0)),
                            new Vector3(poolCenter.add(0, 0.20, 0)), primaryFx, 0.54, 0.78F, 38);
                    spawnWishTwinHelix(poolCenter.add(0, 0.4, 0), secondaryFx, primaryFx, coreFx, rng);
                }
                // Stage 3 (Transmutation Climax): Wide native Astral zenith pillar + celestial lightning + soft dual-core bloom
                if (s.wishVfxStage < 3 && fAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
                    s.wishVfxStage = 3;
                    spawnAstralBeam(new Vector3(poolCenter.add(0, 34.0, 0)),
                            new Vector3(poolCenter.add(0, 0.12, 0)), coreFx, 0.92, 0.84F, 44);
                    spawnAstralBeam(new Vector3(poolCenter.add(0, 30.0, 0)),
                            new Vector3(poolCenter.add(0, 0.15, 0)), primaryFx, 0.44, 0.82F, 38);

                    Vector3 origin = new Vector3(poolCenter.add(0, 2.25, 0));
                    for (int i = 0; i < 6; i++) {
                        double ang = (i / 6.0) * Math.TAU + rng.nextDouble() * 0.35;
                        double dist = 2.8 + rng.nextDouble() * 2.4;
                        Vector3 target = origin.copy().add(Math.cos(ang) * dist,
                                0.3 + rng.nextDouble() * 2.6, Math.sin(ang) * dist);
                        EffectHelper.of(EffectTemplatesAS.LIGHTNING)
                                .spawn(origin.copy())
                                .makeDefault(target)
                                .setBuildTime(2)
                                .setAlpha(0.74F)
                                .color(FXColorFunction.constant(i % 2 == 0 ? primaryFx : secondaryFx))
                                .persistence(FXPersistenceFunction.ALWAYS_PERSIST);
                    }

                    // Soft volumetric Astral starlight burst motes driven purely by WishEffectPalette
                    for (int i = 0; i < 64; i++) {
                        Vector3 dir = Vector3.random(rng).normalize().multiply(0.045 + rng.nextDouble() * 0.115);
                        dir.setY(Math.abs(dir.getY()) * 0.75 + 0.02);
                        float scale = 0.22F + rng.nextFloat() * 0.24F;
                        int age = 28 + rng.nextInt(24);
                        ColorWrapper moteCol = i % 3 == 0 ? primaryFx : (i % 3 == 1 ? coreFx : secondaryFx);
                        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                                .spawn(origin.copy())
                                .setScale(scale)
                                .setAlpha(0.90F)
                                .color(FXColorFunction.constant(moteCol))
                                .alpha(FXAlphaFunction.FADE_OUT)
                                .setMotion(dir)
                                .setGravity(new Vector3(0, 0.0012, 0))
                                .setMaxAge(age);
                        if ((i & 1) == 0) {
                            EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                                    .spawn(origin.copy())
                                    .setScale(scale * 0.34F)
                                    .setAlpha(0.94F)
                                    .color(FXColorFunction.WHITE)
                                    .alpha(FXAlphaFunction.FADE_OUT)
                                    .setMotion(dir)
                                    .setGravity(new Vector3(0, 0.0012, 0))
                                    .setMaxAge(age);
                        }
                    }
                }

                if (fAge < GuidingStarRitual.FULFILL_TRANSMUTE_TICK && s.offeringEntityId >= 0) {
                    Entity raw = currentLevel.getEntity(s.offeringEntityId);
                    if (raw != null && raw.isAlive()) {
                        Vec3 nextPos = GuidingStarRitual.offeringSpiralPos(s.offeringStartPos, poolCenter, fAge + 1F);
                        raw.setNoGravity(true);
                        raw.setDeltaMovement(Vec3.ZERO);
                        raw.xo = raw.getX();
                        raw.yo = raw.getY();
                        raw.zo = raw.getZ();
                        raw.setPos(nextPos.x, nextPos.y, nextPos.z);
                    }
                } else if (fAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK && s.rewardEntityId >= 0
                        && !CoronationEffects.isSovereign(s)) {
                    Entity raw = currentLevel.getEntity(s.rewardEntityId);
                    if (raw != null && raw.isAlive()) {
                        Vec3 nextPos = GuidingStarRitual.rewardDescentPos(poolCenter, fAge + 1F);
                        raw.setNoGravity(true);
                        raw.setDeltaMovement(Vec3.ZERO);
                        raw.xo = raw.getX();
                        raw.yo = raw.getY();
                        raw.zo = raw.getZ();
                        raw.setPos(nextPos.x, nextPos.y, nextPos.z);
                    }
                }
            }

            if (!wispConsumed && (now & 1L) == 0L) {
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                        .spawn(new Vector3(
                                s.starPos.x + (rng.nextDouble() - 0.5) * 0.35,
                                s.starPos.y + (rng.nextDouble() - 0.5) * 0.35,
                                s.starPos.z + (rng.nextDouble() - 0.5) * 0.35))
                        .setScale(0.16F + rng.nextFloat() * 0.10F)
                        .setAlpha(0.88F)
                        .color(FXColorFunction.constant(rng.nextFloat() < 0.38F ? FX_GOLD : FX_STAR_2))
                        .alpha(FXAlphaFunction.FADE_OUT)
                        .setMotion(new Vector3((rng.nextDouble() - 0.5) * 0.015, -0.02 - rng.nextDouble() * 0.02, (rng.nextDouble() - 0.5) * 0.015))
                        .setMaxAge(18 + rng.nextInt(12));
            }

            // Rising starlight motes beneath actively condensing steps & drifting off dissolving trailing steps
            int limit = Math.min(s.maxUnlockedNode, g.nodeCount() - 1);
            for (int i = Math.max(0, limit - 9); i <= limit; i++) {
                long uTick = s.nodeUnlockTicks[i];
                if (uTick < 0L) continue;
                long nodeAge = now - uTick;
                if (nodeAge >= 0L && nodeAge < GuidingStarRitual.STEP_CONDENSE_TICKS) {
                    PathNode node = g.nodes().get(i);
                    float t = nodeAge / (float) GuidingStarRitual.STEP_CONDENSE_TICKS;
                    double yOff = riseOffset(t, 2.4);
                    for (int m = 0; m < 2; m++) {
                        double ox = (rng.nextDouble() - 0.5) * 4.4;
                        double oz = (rng.nextDouble() - 0.5) * 4.4;
                        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                                .spawn(new Vector3(node.center().x + ox, node.center().y + yOff - 0.35, node.center().z + oz))
                                .setScale(0.16F + rng.nextFloat() * 0.14F)
                                .setAlpha(0.85F)
                                .color(FXColorFunction.constant(rng.nextFloat() < 0.22F ? FX_GOLD : FX_STAR_2))
                                .alpha(FXAlphaFunction.FADE_OUT)
                                .setMotion(new Vector3(0, 0.085 + rng.nextDouble() * 0.055, 0))
                                .setMaxAge(16 + rng.nextInt(10));
                    }
                }
            }
            int dissolveLimit = Math.min(s.minActiveNode, g.nodeCount());
            for (int i = Math.max(0, dissolveLimit - 16); i < dissolveLimit; i++) {
                long dTick = s.nodeDissolveTicks[i];
                if (dTick <= 0L) continue;
                long dAge = now - dTick;
                if (dAge >= 0L && dAge < GuidingStarRitual.STEP_DISSOLVE_TICKS - 4 && (dAge & 1L) == 0L) {
                    PathNode node = g.nodes().get(i);
                    int moteCount = (node.kind() == NodeKind.LANDING || node.kind() == NodeKind.ENTRY) ? 3 : 2;
                    for (int m = 0; m < moteCount; m++) {
                        double ox = (rng.nextDouble() - 0.5) * 4.4;
                        double oy = rng.nextDouble() * 0.85;
                        double oz = (rng.nextDouble() - 0.5) * 4.4;
                        ColorWrapper col = rng.nextFloat() < 0.22F ? FX_GOLD : (rng.nextFloat() < 0.5F ? FX_STAR_1 : FX_STAR_2);
                        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                                .spawn(new Vector3(node.center().x + ox, node.center().y + oy, node.center().z + oz))
                                .setScale(0.18F + rng.nextFloat() * 0.14F)
                                .setAlpha(0.84F)
                                .color(FXColorFunction.constant(col))
                                .alpha(FXAlphaFunction.FADE_OUT)
                                .setMotion(new Vector3(
                                        (rng.nextDouble() - 0.5) * 0.028,
                                        0.042 + rng.nextDouble() * 0.048,
                                        (rng.nextDouble() - 0.5) * 0.028))
                                .setMaxAge(20 + rng.nextInt(14));
                    }
                }
            }

            // Courtyard condensation motes + Vivid-Spark ("生机粉") dual-core Starlight Field ("一片星光")!
            if (s.courtyardUnlocked) {
                long cAge = now - s.courtyardUnlockTick;
                Vec3 cc = g.courtyardCenter();
                if (cAge >= 0L && cAge < GuidingStarRitual.COURTYARD_CONDENSE_TICKS) {
                    for (int m = 0; m < 4; m++) {
                        double ox = (rng.nextDouble() - 0.5) * GuidingStarGeometry.COURTYARD_HALF * 2.0;
                        double oz = (rng.nextDouble() - 0.5) * GuidingStarGeometry.COURTYARD_HALF * 2.0;
                        EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE)
                                .spawn(new Vector3(cc.x + ox, g.summitY() - 1.8, cc.z + oz))
                                .setScale(0.18F + rng.nextFloat() * 0.14F)
                                .setAlpha(0.84F)
                                .color(FXColorFunction.constant(rng.nextFloat() < 0.26F ? FX_GOLD : FX_STAR_2))
                                .alpha(FXAlphaFunction.FADE_OUT)
                                .setMotion(new Vector3(0, 0.095 + rng.nextDouble() * 0.05, 0))
                                .setMaxAge(20 + rng.nextInt(12));
                    }
                }
                if (cAge > 44L) {
                    boolean fulfilling = s.phase == GuidingStarRitual.Phase.FULFILLING;
                    int count = fulfilling ? 7 : 4;
                    ColorWrapper primaryFx = s.wishPalette.primaryColor();
                    ColorWrapper secondaryFx = s.wishPalette.secondaryColor();
                    for (int i = 0; i < count; i++) {
                        double ang = rng.nextDouble() * Math.TAU;
                        double rad = Math.sqrt(rng.nextDouble()) * (GuidingStarGeometry.SANCTUARY_RADIUS + 0.35);
                        Vector3 pos = new Vector3(
                                cc.x + Math.cos(ang) * rad,
                                g.summitY() + 0.06,
                                cc.z + Math.sin(ang) * rad);
                        float scale = (fulfilling ? 0.48F : 0.38F) + rng.nextFloat() * 0.46F;
                        float gravity = (fulfilling ? 0.0014F : 0.0008F) + rng.nextFloat() * 0.00035F;
                        int age = 32 + rng.nextInt(22);
                        ColorWrapper outerCol = fulfilling
                                ? (rng.nextFloat() < 0.55F ? primaryFx : secondaryFx)
                                : randomStarlightColor(rng);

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
        }
    }

    private static ColorWrapper randomStarlightColor(net.minecraft.util.RandomSource rng) {
        return switch (rng.nextInt(3)) {
            case 0 -> FX_STAR_1;
            case 1 -> FX_STAR_2;
            default -> FX_STAR_3;
        };
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (GuidingStarRitual.clientSessions().isEmpty()) return;
        var client = Minecraft.getInstance();
        if (client.level == null) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        long now = client.level.getGameTime();
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            var modelView = RenderSystem.getModelViewStack();
            modelView.pushMatrix().mul(event.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            try {
                renderSolidVoxelArchitecture(buffers, camPos, now, partial);
            } finally {
                modelView.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            // Render the Astral Cosmos Dome, dome stars & sky constellations BEFORE ParticleEngine / AS EffectHandler
            // so native VFXLightBeam pillars & particles are never erased by the opaque black dome!
            Vec3 camRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
            Vec3 camUp = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
            renderCosmosBackdrop(buffers, camPos, camRight, camUp, now, partial);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            Vec3 camRight = new Vector3(1, 0, 0).rotate(camera.rotation()).toVector3d();
            Vec3 camUp = new Vector3(0, 1, 0).rotate(camera.rotation()).toVector3d();
            renderStarlightAndCosmos(buffers, camPos, camRight, camUp, now, partial);
        }
    }

    private record VoxelBuffers(
            VertexConsumer raw,
            VertexConsumer bricks,
            VertexConsumer arch,
            VertexConsumer chiseled,
            VertexConsumer engraved,
            VertexConsumer runed,
            VertexConsumer sootyRaw,
            VertexConsumer pillarMid,
            VertexConsumer pillarBot,
            VertexConsumer pillarTop,
            VertexConsumer pillarInner,
            VertexConsumer pillarUpdown,
            VertexConsumer balustradeRail,
            VertexConsumer balustradeSpindle,
            VertexConsumer balustradeElbow) {}

    /**
     * Renders every single stair step, 5x5 corner landing, balustrade, archway, pillar, and 25x25 courtyard
     * using exact 1.0x1.0x1.0 full blocks, 1.0x0.5x1.0 half-slabs, and native Astral Sorcery 3D pillar blocks!
     */
    private static void renderSolidVoxelArchitecture(MultiBufferSource.BufferSource buffers,
                                                     Vec3 camPos, long now, float partial) {
        VoxelBuffers vb = new VoxelBuffers(
                buffers.getBuffer(MARBLE_RAW),
                buffers.getBuffer(MARBLE_BRICKS),
                buffers.getBuffer(MARBLE_ARCH),
                buffers.getBuffer(MARBLE_CHISELED),
                buffers.getBuffer(MARBLE_ENGRAVED),
                buffers.getBuffer(MARBLE_RUNED),
                buffers.getBuffer(SOOTY_MARBLE_RAW),
                buffers.getBuffer(PILLAR_MID),
                buffers.getBuffer(PILLAR_BOT),
                buffers.getBuffer(PILLAR_TOP),
                buffers.getBuffer(PILLAR_INNER),
                buffers.getBuffer(PILLAR_UPDOWN),
                buffers.getBuffer(BALUSTRADE_RAIL),
                buffers.getBuffer(BALUSTRADE_SPINDLE),
                buffers.getBuffer(BALUSTRADE_ELBOW)
        );

        for (GuidingStarRitual.ClientSession s : GuidingStarRitual.clientSessions()) {
            float visibility = sessionVisibility(s, now, partial);
            if (visibility <= 0.02F) continue;

            GuidingStarGeometry g = s.geometry;
            float blend = localRealmBlend(partial);
            Vec3 domeCenterWorld = g.domeCenter();
            int limit = Math.min(s.maxUnlockedNode, g.nodeCount() - 1);
            for (int i = 0; i <= limit; i++) {
                float tailAndDissolve = nodeTailAndDissolveAlpha(s, i, now, partial);
                if (tailAndDissolve <= 0.015F) continue;
                float t = nodeCondenseProgress(s, i, now, partial);
                if (t < 0.22F) continue;
                float domeFade = stairDomeFade(g.nodes().get(i).center(), domeCenterWorld, blend);
                if (domeFade <= 0.02F) continue;
                float alpha = visibility * smoothstep(0.22F, 0.72F, t) * domeFade * tailAndDissolve;
                if (alpha <= 0.015F) continue;
                float dissolve = nodeDissolveProgress(s, i, now, partial);
                double yOff = riseOffset(t, 2.4) - 0.22 * dissolve * dissolve;
                drawNodeVoxels(vb, g, i, camPos, yOff, alpha);
            }

            if (s.courtyardUnlocked) {
                float cElapsed = Math.max(0F, now - s.courtyardUnlockTick + partial);
                drawCourtyardVoxelsStaged(vb, g, camPos, cElapsed, visibility);
            }
        }

        buffers.endBatch(MARBLE_RAW);
        buffers.endBatch(MARBLE_BRICKS);
        buffers.endBatch(MARBLE_ARCH);
        buffers.endBatch(MARBLE_CHISELED);
        buffers.endBatch(MARBLE_ENGRAVED);
        buffers.endBatch(MARBLE_RUNED);
        buffers.endBatch(SOOTY_MARBLE_RAW);
        buffers.endBatch(PILLAR_MID);
        buffers.endBatch(PILLAR_BOT);
        buffers.endBatch(PILLAR_TOP);
        buffers.endBatch(PILLAR_INNER);
        buffers.endBatch(PILLAR_UPDOWN);
        buffers.endBatch(BALUSTRADE_RAIL);
        buffers.endBatch(BALUSTRADE_SPINDLE);
        buffers.endBatch(BALUSTRADE_ELBOW);
    }

    private static void drawNodeVoxels(VoxelBuffers vb, GuidingStarGeometry g, int nodeIdx,
                                       Vec3 camPos, double yOff, float alpha) {
        PathNode node = g.nodes().get(nodeIdx);
        double topY = node.center().y + yOff;
        double cx = node.center().x;
        double cz = node.center().z;
        Direction dir = node.inDir();
        double fx = dir.getStepX(), fz = dir.getStepZ();
        double rx = -fz, rz = fx;
        boolean alongX = dir.getStepX() != 0;

        if (node.kind() == NodeKind.LANDING) {
            // Exact 5x5 integer block Corner Landing (`dx, dz in [-2..+2]`, 25 full 1x1x1 blocks!)
            Direction openEntry = node.inDir().getOpposite();
            Direction openExit = node.outDir();
            Direction closedA = node.inDir();                 // Wall running parallel to outDir -> leads into outgoing Step 1
            Direction closedB = node.outDir().getOpposite();  // Wall running parallel to inDir  -> meets incoming last step
            int cornerGx = closedA.getStepX() * 2 + closedB.getStepX() * 2;
            int cornerGz = closedA.getStepZ() * 2 + closedB.getStepZ() * 2;
            // Inner corner block where incoming & outgoing inner balustrades meet at 90°!
            int innerGx = openEntry.getStepX() * 2 + openExit.getStepX() * 2;
            int innerGz = openEntry.getStepZ() * 2 + openExit.getStepZ() * 2;
            // Exit end of closedA (outer side meeting the first ascending step of the next flight!)
            int exitEndGx = closedA.getStepX() * 2 + openExit.getStepX() * 2;
            int exitEndGz = closedA.getStepZ() * 2 + openExit.getStepZ() * 2;
            // Entry end of closedB (outer side meeting the last step of the incoming flight!)
            int entryEndGx = closedB.getStepX() * 2 + openEntry.getStepX() * 2;
            int entryEndGz = closedB.getStepZ() * 2 + openEntry.getStepZ() * 2;

            boolean prevOuterIsPillar = isStepPillar(g, nodeIdx - 1);
            boolean nextOuterIsPillar = isStepPillar(g, nodeIdx + 1);

            for (int gx = -2; gx <= 2; gx++) {
                for (int gz = -2; gz <= 2; gz++) {
                    double bx = cx + gx;
                    double bz = cz + gz;
                    int ring = Math.max(Math.abs(gx), Math.abs(gz));
                    VertexConsumer floorTex = ring == 0 ? vb.engraved : (ring == 1 ? vb.chiseled : vb.bricks);
                    drawCube(floorTex, camPos, bx, topY - 1.0, bz, 0xF8FCFF, alpha);

                    // 1. Inner 90° corner pillar joining the incoming & outgoing inner balustrades cleanly!
                    if (gx == innerGx && gz == innerGz) {
                        drawPillarBottom(vb, camPos, bx, topY, bz, alpha);
                        drawPillarTop(vb, camPos, bx, topY + 1.0, bz, alpha);
                        continue;
                    }

                    // 2. Outer 2 closed edges of the 5x5 landing
                    Direction closedSide = null;
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        if (side == openEntry || side == openExit) continue;
                        if ((side.getStepX() != 0 && gx == side.getStepX() * 2)
                                || (side.getStepZ() != 0 && gz == side.getStepZ() * 2)) {
                            closedSide = side;
                            break;
                        }
                    }
                    if (closedSide != null) {
                        if (gx == cornerGx && gz == cornerGz) {
                            drawPillarBottom(vb, camPos, bx, topY, bz, alpha);
                            drawPillarMiddle(vb, camPos, bx, topY + 1.0, bz, alpha);
                            drawPillarTop(vb, camPos, bx, topY + 2.0, bz, alpha);
                        } else {
                            boolean railAlongX = closedSide.getStepZ() != 0;
                            boolean mortiseNeg = railAlongX
                                    ? (gx - 1 == cornerGx && gz == cornerGz)
                                    : (gx == cornerGx && gz - 1 == cornerGz);
                            boolean mortisePos = railAlongX
                                    ? (gx + 1 == cornerGx && gz == cornerGz)
                                    : (gx == cornerGx && gz + 1 == cornerGz);
                            boolean stepUpNeg = false;
                            boolean stepUpPos = false;

                            // Outer side exiting into the next ascending flight (+0.5 higher): connect vertically or mortise into pillar!
                            if (gx == exitEndGx && gz == exitEndGz) {
                                boolean exitIsPos = railAlongX ? openExit.getStepX() > 0 : openExit.getStepZ() > 0;
                                if (nextOuterIsPillar) {
                                    if (exitIsPos) mortisePos = true; else mortiseNeg = true;
                                } else {
                                    if (exitIsPos) stepUpPos = true; else stepUpNeg = true;
                                }
                            }
                            // Outer side meeting incoming flight's last step if it happened to be a 4th-step pillar
                            if (gx == entryEndGx && gz == entryEndGz && prevOuterIsPillar) {
                                boolean entryIsPos = railAlongX ? openEntry.getStepX() > 0 : openEntry.getStepZ() > 0;
                                if (entryIsPos) mortisePos = true; else mortiseNeg = true;
                            }

                            drawBalustradeBlock(vb, camPos, bx, topY, bz, railAlongX,
                                    mortiseNeg, mortisePos, false, false, stepUpNeg, stepUpPos, alpha);
                        }
                    }
                }
            }
            return;
        }

        if (node.kind() == NodeKind.ENTRY) {
            for (int row = -1; row <= 1; row++) {
                double rowX = cx + fx * row;
                double rowZ = cz + fz * row;
                boolean isPillar = (row == -1);
                boolean prevIsPillar = (row == 0);
                boolean nextStepsUp = (row == 1);
                drawStepVoxelRow(vb, camPos, rowX, topY, rowZ, dir, rx, rz, alongX, true,
                        isPillar, prevIsPillar, prevIsPillar, false, false, nextStepsUp, nextStepsUp, alpha);
            }
            return;
        }

        // Standard ascending STEP: compute per-side (left = -2, right = +2) pillar mortise & step-up connections!
        boolean isNewel = isStepPillar(g, nodeIdx);
        boolean prevPillarLeft = false, prevPillarRight = false;
        if (nodeIdx > 0) {
            PathNode prev = g.nodes().get(nodeIdx - 1);
            if (isStepPillar(g, nodeIdx - 1) && prev.inDir() == dir) {
                prevPillarLeft = prevPillarRight = true;
            } else if (prev.kind() == NodeKind.LANDING) {
                // Inner corner pillar sits on the side pointing toward `prev.inDir().getOpposite()`!
                Direction innerDir = prev.inDir().getOpposite();
                if (-rx == innerDir.getStepX() && -rz == innerDir.getStepZ()) prevPillarLeft = true;
                if (rx == innerDir.getStepX() && rz == innerDir.getStepZ()) prevPillarRight = true;
            }
        }
        boolean nextPillarLeft = false, nextPillarRight = false;
        boolean nextUpLeft = false, nextUpRight = false;
        if (nodeIdx + 1 < g.nodeCount()) {
            PathNode next = g.nodes().get(nodeIdx + 1);
            if (next.kind() == NodeKind.STEP && next.inDir() == dir) {
                boolean p = isStepPillar(g, nodeIdx + 1);
                nextPillarLeft = nextPillarRight = p;
                nextUpLeft = nextUpRight = !p;
            } else if (next.kind() == NodeKind.LANDING) {
                // Inner corner pillar sits on the side pointing toward `next.outDir()`!
                Direction innerDir = next.outDir();
                if (-rx == innerDir.getStepX() && -rz == innerDir.getStepZ()) nextPillarLeft = true;
                if (rx == innerDir.getStepX() && rz == innerDir.getStepZ()) nextPillarRight = true;
            }
        } else {
            // Step 100 leads directly into the Courtyard Starlight Gate Archway columns at side = ±2!
            nextPillarLeft = nextPillarRight = true;
        }
        drawStepVoxelRow(vb, camPos, cx, topY, cz, dir, rx, rz, alongX, false,
                isNewel, prevPillarLeft, prevPillarRight, nextPillarLeft, nextPillarRight, nextUpLeft, nextUpRight, alpha);
    }

    /**
     * True iff {@code nodeIdx} is an ascending step that should hold a 2-block marble newel pillar.
     * Excludes steps immediately adjacent to a Corner Landing or the Courtyard Archway so two pillars never bunch together!
     */
    private static boolean isStepPillar(GuidingStarGeometry g, int nodeIdx) {
        if (nodeIdx <= 0 || nodeIdx >= g.nodeCount() - 1) return false;
        PathNode node = g.nodes().get(nodeIdx);
        if (node.kind() != NodeKind.STEP || node.stepNumber() % 4 != 0) return false;
        if (g.nodes().get(nodeIdx - 1).kind() != NodeKind.STEP) return false;
        if (g.nodes().get(nodeIdx + 1).kind() != NodeKind.STEP) return false;
        return true;
    }

    /** Draws one 1.0-block-deep x 5-block-wide stairway slice with per-side 3D balustrade pillar mortise & step-up joints! */
    private static void drawStepVoxelRow(VoxelBuffers vb, Vec3 camPos,
                                         double cx, double topY, double cz,
                                         Direction dir, double rx, double rz, boolean alongX, boolean isEntry,
                                         boolean isNewel,
                                         boolean prevPillarLeft, boolean prevPillarRight,
                                         boolean nextPillarLeft, boolean nextPillarRight,
                                         boolean nextUpLeft, boolean nextUpRight, float alpha) {
        // Entry sits cleanly +0.5 above the ground with zero underground lower half-slab intersecting dirt/grass!
        double entryLift = isEntry ? 0.004 : 0.0;
        for (int side : new int[]{-1, 1}) {
            double bx = cx + rx * side;
            double bz = cz + rz * side;
            if (!isEntry) {
                drawHalfSlab(vb.bricks, camPos, bx, topY - 1.0, bz, 0xF4F8FF, alpha, true);
            }
            drawHalfSlab(vb.bricks, camPos, bx, topY - 0.5 + entryLift, bz, 0xF9FCFF, alpha, false);
        }
        if (!isEntry) {
            drawHalfSlab(vb.bricks, camPos, cx, topY - 1.0, cz, 0xF4F8FF, alpha, true);
        }
        drawBoxPixelUV(vb.raw, camPos, cx - 0.5, topY - 0.5 + entryLift, cz - 0.5, cx + 0.5, topY - 0.125, cz + 0.5,
                0F, 0F, 1F, 1F, 0F, 10F / 16F, 1F, 1F, 0xEAF4FF, alpha);

        boolean dirIsPos = alongX ? dir.getStepX() > 0 : dir.getStepZ() > 0;
        for (int side : new int[]{-2, 2}) {
            boolean isLeft = side < 0;
            boolean prevIsPillar = isLeft ? prevPillarLeft : prevPillarRight;
            boolean nextIsPillar = isLeft ? nextPillarLeft : nextPillarRight;
            boolean nextStepsUp = isLeft ? nextUpLeft : nextUpRight;

            boolean mortiseNeg = dirIsPos ? prevIsPillar : nextIsPillar;
            boolean mortisePos = dirIsPos ? nextIsPillar : prevIsPillar;
            boolean plinthMortiseNeg = dirIsPos && prevIsPillar;
            boolean plinthMortisePos = !dirIsPos && prevIsPillar;
            boolean stepUpNeg = !dirIsPos && nextStepsUp;
            boolean stepUpPos = dirIsPos && nextStepsUp;

            double bx = cx + rx * side;
            double bz = cz + rz * side;
            if (isEntry) {
                drawHalfSlab(vb.bricks, camPos, bx, topY - 0.5 + entryLift, bz, 0xF6FAFF, alpha, true);
            } else {
                drawCube(isNewel ? vb.chiseled : vb.bricks, camPos, bx, topY - 1.0, bz, 0xF6FAFF, alpha);
            }
            if (isNewel) {
                drawPillarBottom(vb, camPos, bx, topY, bz, alpha);
                drawPillarTop(vb, camPos, bx, topY + 1.0, bz, alpha);
            } else {
                drawBalustradeBlock(vb, camPos, bx, topY, bz, alongX,
                        mortiseNeg, mortisePos, plinthMortiseNeg, plinthMortisePos, stepUpNeg, stepUpPos, alpha);
            }
        }
    }

    /**
     * Exact 17x17 integer-voxel summit Astral Courtyard assembling smoothly in 5 sequential waves!
     * Every single floor tile, wall block, archway block, and colonnade pillar sits on exact integer coordinates.
     */
    private static void drawCourtyardVoxelsStaged(VoxelBuffers vb, GuidingStarGeometry g,
                                                  Vec3 camPos, float cElapsed, float visibility) {
        Vec3 c = g.courtyardCenter();
        Vec3 arch = g.archCenter();
        Direction face = g.courtyardFacing();
        double fx = face.getStepX(), fz = face.getStepZ();
        double rx = -fz, rz = fx;
        double summitY = g.summitY();

        // === WAVE 1 (0..22 ticks): Grand Voxel Starlight Gate Archway (exact 1x1x1 blocks!) ===
        float w1 = waveProgress(cElapsed, 0F, 22F);
        if (w1 >= 0.22F) {
            float a1 = visibility * smoothstep(0.22F, 0.72F, w1);
            double y1 = summitY + riseOffset(w1, 3.0);
            for (int side : new int[]{-2, 2}) {
                double px = arch.x + rx * side;
                double pz = arch.z + rz * side;
                drawMarbleRuned(vb, camPos, px, y1, pz, 0xFFFFFF, a1);
                drawPillarBottom(vb, camPos, px, y1 + 1.0, pz, a1);
                drawPillarMiddle(vb, camPos, px, y1 + 2.0, pz, a1);
                drawPillarMiddle(vb, camPos, px, y1 + 3.0, pz, a1);
                drawPillarTop(vb, camPos, px, y1 + 4.0, pz, a1);
                drawCube(vb.engraved, camPos, px, y1 + 5.0, pz, 0xFFFFFF, a1);
            }
            // Overhead carved `marble_arch` lintel (cube_bottom_top: top/bottom = marble_raw, sides = marble_arch) + stepped crown!
            for (int side = -1; side <= 1; side++) {
                double lx = arch.x + rx * side;
                double lz = arch.z + rz * side;
                drawMarbleArch(vb, camPos, lx, y1 + 5.0, lz, 0xFFFFFF, a1);
                if (side == 0) {
                    drawCube(vb.chiseled, camPos, lx, y1 + 6.0, lz, 0xFFFFFF, a1);
                } else {
                    drawHalfSlab(vb.bricks, camPos, lx, y1 + 6.0, lz, 0xF9FCFF, a1, true);
                }
            }
        }

        // === WAVE 2 (10..56 ticks): 25x25 Astral Sorcery Multiblock-Style Courtyard Floor ===
        // Strictly 1x1x1 full blocks matching Astral Sorcery's exact block models (cube_all & cube_bottom_top).
        for (int gx = -12; gx <= 12; gx++) {
            for (int gz = -12; gz <= 12; gz++) {
                double bx = c.x + gx;
                double bz = c.z + gz;
                double distFromArch = Math.hypot(bx - arch.x, bz - arch.z);
                float wt = waveProgress(cElapsed, 10F + (float) (distFromArch * 1.15), 18F);
                if (wt < 0.22F) continue;
                float at = visibility * smoothstep(0.22F, 0.72F, wt);
                double yt = summitY + riseOffset(wt, 2.8);

                int ax = Math.abs(gx);
                int az = Math.abs(gz);
                int ring = Math.max(ax, az);
                if (ring == 12) {
                    // Authentic PatternAttunementAltar outer border: marble_arch (top/bottom = marble_raw, outer face = marble_arch)
                    drawMarbleArch(vb, camPos, bx, yt - 1.0, bz, 0xF7FBFF, at);
                    continue;
                }
                VertexConsumer tileTex;
                int tileTint = 0xF7FBFF;
                if (ring == 11) {
                    tileTex = vb.bricks;
                } else if (ring == 10) {
                    if (ax == 10 && az == 10 || gx == 0 || gz == 0) {
                        tileTex = vb.chiseled;
                    } else {
                        tileTex = vb.sootyRaw;
                        tileTint = 0xFFFFFF;
                    }
                } else if (ring == 4) {
                    if (ax == 4 && az == 4) {
                        tileTex = vb.engraved;
                    } else if (gx == 0 || gz == 0) {
                        tileTex = vb.chiseled;
                    } else {
                        tileTex = vb.sootyRaw;
                        tileTint = 0xFFFFFF;
                    }
                } else if (ring == 3 || ring == 0) {
                    tileTex = vb.engraved;
                } else if ((ax == 9 && az == 3) || (ax == 3 && az == 9) || (ax == 7 && az == 7)) {
                    tileTex = vb.engraved;
                } else if (gx == 0 || gz == 0) {
                    tileTex = vb.chiseled;
                } else {
                    tileTex = vb.raw;
                }
                drawCube(tileTex, camPos, bx, yt - 1.0, bz, tileTint, at);
            }
        }

        // === WAVE 3 (26..64 ticks): 3D Carved Marble Perimeter Balustrades mortised into Pillars & Archway! ===
        Direction entranceSide = face.getOpposite();
        for (int gx = -12; gx <= 12; gx++) {
            for (int gz = -12; gz <= 12; gz++) {
                if (Math.abs(gx) != 12 && Math.abs(gz) != 12) continue;
                double bx = c.x + gx;
                double bz = c.z + gz;
                // Keep the exact 3-block entrance doorway (`side = -1, 0, +1`) and archway columns (`side = ±2`) clear!
                boolean onEntrance = (entranceSide.getStepX() != 0 && gx == entranceSide.getStepX() * 12)
                        || (entranceSide.getStepZ() != 0 && gz == entranceSide.getStepZ() * 12);
                if (onEntrance) {
                    int sideCoord = (int) Math.round((bx - arch.x) * rx + (bz - arch.z) * rz);
                    if (Math.abs(sideCoord) <= 2) continue;
                }

                double d = Math.hypot(bx - arch.x, bz - arch.z);
                float w3 = waveProgress(cElapsed, 26F + (float) (d * 0.80), 18F);
                if (w3 < 0.22F) continue;
                float a3 = visibility * smoothstep(0.22F, 0.72F, w3);
                double y3 = summitY + riseOffset(w3, 2.5);

                if (isCourtyardPillarPost(gx, gz)) {
                    drawPillarBottom(vb, camPos, bx, y3, bz, a3);
                    drawPillarTop(vb, camPos, bx, y3 + 1.0, bz, a3);
                } else {
                    boolean railAlongX = Math.abs(gz) == 12;
                    boolean mortiseNeg = railAlongX
                            ? isCourtyardPillarOrArchColumn(gx - 1, gz, c, arch, entranceSide, rx, rz)
                            : isCourtyardPillarOrArchColumn(gx, gz - 1, c, arch, entranceSide, rx, rz);
                    boolean mortisePos = railAlongX
                            ? isCourtyardPillarOrArchColumn(gx + 1, gz, c, arch, entranceSide, rx, rz)
                            : isCourtyardPillarOrArchColumn(gx, gz + 1, c, arch, entranceSide, rx, rz);
                    drawBalustradeBlock(vb, camPos, bx, y3, bz, railAlongX,
                            mortiseNeg, mortisePos, false, false, false, false, a3);
                }
            }
        }

        // === WAVE 4 (42..78 ticks): 12 Monumental Relic Sanctuary Pillars (exact 7-block Astral Sorcery columns!) ===
        for (int k = 0; k < GuidingStarGeometry.PILLAR_COUNT; k++) {
            float w4 = waveProgress(cElapsed, 42F + k * 2.2F, 20F);
            if (w4 < 0.22F) continue;
            float a4 = visibility * smoothstep(0.22F, 0.72F, w4);
            Vec3 pb = g.pillarBase(k);
            double py = summitY + riseOffset(w4, 3.2);
            drawMarbleRuned(vb, camPos, pb.x, py, pb.z, 0xFFFFFF, a4);
            drawPillarBottom(vb, camPos, pb.x, py + 1.0, pb.z, a4);
            drawPillarMiddle(vb, camPos, pb.x, py + 2.0, pb.z, a4);
            drawPillarMiddle(vb, camPos, pb.x, py + 3.0, pb.z, a4);
            drawPillarMiddle(vb, camPos, pb.x, py + 4.0, pb.z, a4);
            drawPillarTop(vb, camPos, pb.x, py + 5.0, pb.z, a4);
            drawCube(vb.engraved, camPos, pb.x, py + 6.0, pb.z, 0xFFFFFF, a4);
        }
    }

    private static boolean isCourtyardPillarPost(int gx, int gz) {
        int ax = Math.abs(gx);
        int az = Math.abs(gz);
        if (ax == 12 && az == 12) return true;
        return (ax == 12 && (az == 0 || az == 4 || az == 8))
                || (az == 12 && (ax == 0 || ax == 4 || ax == 8));
    }

    private static boolean isCourtyardPillarOrArchColumn(int gx, int gz, Vec3 c, Vec3 arch,
                                                         Direction entranceSide, double rx, double rz) {
        if (isCourtyardPillarPost(gx, gz)) return true;
        boolean onEntrance = (entranceSide.getStepX() != 0 && gx == entranceSide.getStepX() * 12)
                || (entranceSide.getStepZ() != 0 && gz == entranceSide.getStepZ() * 12);
        if (!onEntrance) return false;
        int sideCoord = (int) Math.round(((c.x + gx) - arch.x) * rx + ((c.z + gz) - arch.z) * rz);
        return Math.abs(sideCoord) == 2;
    }

    // === Custom 16x16 Astral-Style 3D Carved Marble Balustrade with Pillar Mortise Joinery ===

    /**
     * Renders a closed 3D carved marble balustrade segment on exact 1/16th pixel increments:
     * - 4px carved base plinth (matching {@code marble_pillar_bottom}'s 4px base flange height)
     * - 4px carved upper handrail (extending +2px seamlessly into any adjacent Marble Pillar's [2..14] shaft!)
     * - 2px central carved horizontal tie-bar (extending +2px seamlessly into adjacent pillars!)
     * - Twin closed 4x8x4px fluted 3D marble balusters with subtle starlight inlay
     * - Optional stepped 4x8x8px stone vertical knee on ascending stairs to join smoothly into the next step's rail!
     */
    private static void drawBalustradeBlock(VoxelBuffers vb, Vec3 camPos, double cx, double y0, double cz,
                                            boolean alongX, boolean mortiseNeg, boolean mortisePos,
                                            boolean plinthMortiseNeg, boolean plinthMortisePos,
                                            boolean stepUpNeg, boolean stepUpPos, float alpha) {
        double p = 1.0 / 16.0;
        double extNeg = mortiseNeg ? 2.0 * p : 0.0;
        double extPos = mortisePos ? 2.0 * p : 0.0;
        double pExtNeg = plinthMortiseNeg ? 2.0 * p : 0.0;
        double pExtPos = plinthMortisePos ? 2.0 * p : 0.0;

        // 1. Carved marble base plinth (y = 0..4px, width = 10px, matches pillar_bottom 4px base seamlessly!)
        drawRailOrientedBox(vb.balustradeRail, camPos, cx, y0, cz, alongX,
                -0.5 - pExtNeg, 0.5 + pExtPos, 0.0, 4.0 * p, 5.0 * p,
                4F / 16F, 12F / 16F, 12F / 16F, 1.0F, alpha);

        // 2. Carved upper marble handrail cap (y = 12..16px, width = 8px):
        //    yields its 4px uphill corner to the seamless 4x12 mitered elbow when stepping up,
        //    or extends +2px seamlessly into an adjacent Marble Pillar's [2..14] fluted shaft!
        double railStart = stepUpNeg ? -4.0 * p : (-0.5 - extNeg);
        double railEnd = stepUpPos ? 4.0 * p : (0.5 + extPos);
        drawRailOrientedBox(vb.balustradeRail, camPos, cx, y0, cz, alongX,
                railStart, railEnd, 12.0 * p, 1.0, 4.0 * p,
                4F / 16F, 12F / 16F, 0.0F, 4F / 16F, alpha);

        // 3. Central carved horizontal tie-bar (y = 7..9px, width = 2px, mortises +2px into adjacent pillar shafts!)
        drawRailOrientedBox(vb.balustradeSpindle, camPos, cx, y0, cz, alongX,
                -0.5 - extNeg, 0.5 + extPos, 7.0 * p, 9.0 * p, 1.0 * p,
                7F / 16F, 9F / 16F, 7F / 16F, 9F / 16F, alpha);

        // 4. Twin sculpted closed 3D fluted marble balusters (4x8x4px spindles at -4px and +4px along the block!)
        for (double off : new double[]{-4.0 * p, 4.0 * p}) {
            double sx = alongX ? cx + off : cx;
            double sz = alongX ? cz : cz + off;
            drawBoxPixelUV(vb.balustradeSpindle, camPos,
                    sx - 2.0 * p, y0 + 4.0 * p, sz - 2.0 * p,
                    sx + 2.0 * p, y0 + 12.0 * p, sz + 2.0 * p,
                    6F / 16F, 6F / 16F, 10F / 16F, 10F / 16F,
                    6F / 16F, 4F / 16F, 10F / 16F, 12F / 16F, 0xFAFDFF, alpha);
        }

        // 5. Seamless 4x12x8px mitered marble elbow bridging lower handrail (y=12..16px) into upper handrail (y=20..24px)!
        if (stepUpPos) {
            drawMiteredElbow(vb.balustradeElbow, camPos, cx, y0, cz, alongX, true, alpha);
        }
        if (stepUpNeg) {
            drawMiteredElbow(vb.balustradeElbow, camPos, cx, y0, cz, alongX, false, alpha);
        }
    }

    /**
     * Renders a pixel-perfect 4x12x8px mitered marble handrail elbow using {@code marble_balustrade_elbow.png}:
     * - Side faces carry the bright outer bevel along top & downhill edges and dark molding along bottom & uphill inner edges.
     * - Front/back vertical faces carry vertical left/right gray borders continuing the horizontal rail's top borders seamlessly.
     */
    private static void drawMiteredElbow(VertexConsumer vc, Vec3 camPos, double cx, double baseY, double cz,
                                         boolean alongX, boolean climbPositive, float alpha) {
        if (alpha <= 0.01F) return;
        double p = 1.0 / 16.0;
        double l0 = climbPositive ? 4.0 * p : -0.5;
        double l1 = climbPositive ? 0.5 : -4.0 * p;
        double halfThick = 4.0 * p;

        double x0 = alongX ? cx + l0 : cx - halfThick;
        double x1 = alongX ? cx + l1 : cx + halfThick;
        double z0 = alongX ? cz - halfThick : cz + l0;
        double z1 = alongX ? cz + halfThick : cz + l1;
        double ax0 = x0 - camPos.x, ax1 = x1 - camPos.x;
        double ay0 = baseY + 12.0 * p - camPos.y, ay1 = baseY + 24.0 * p - camPos.y;
        double az0 = z0 - camPos.z, az1 = z1 - camPos.z;

        int cTop = color(0xFAFDFF, alpha);
        int cBot = shadeColor(0xF6FAFF, 0.72F, alpha);
        int cNS = shadeColor(0xF8FCFF, 0.92F, alpha);
        int cEW = shadeColor(0xF8FCFF, 0.86F, alpha);

        float suDown = 0F, suUp = 4F / 16F;
        float sv0 = 0F, sv1 = 12F / 16F;
        float fu0 = 8F / 16F, fu1 = 1F;
        float cu0 = 0F, cu1 = 8F / 16F;
        float cvDown = climbPositive ? 12F / 16F : 1F;
        float cvUp = climbPositive ? 1F : 12F / 16F;

        if (alongX) {
            float suAtX0 = climbPositive ? suDown : suUp;
            float suAtX1 = climbPositive ? suUp : suDown;
            // Top (+Y): thickness along Z -> U [cu0..cu1], downhill->uphill along X -> V [cvDown..cvUp]
            vc.addVertex((float) ax0, (float) ay1, (float) az0).setUv(cu0, cvDown).setColor(cTop);
            vc.addVertex((float) ax0, (float) ay1, (float) az1).setUv(cu1, cvDown).setColor(cTop);
            vc.addVertex((float) ax1, (float) ay1, (float) az1).setUv(cu1, cvUp).setColor(cTop);
            vc.addVertex((float) ax1, (float) ay1, (float) az0).setUv(cu0, cvUp).setColor(cTop);
            // Bottom (-Y)
            vc.addVertex((float) ax0, (float) ay0, (float) az0).setUv(cu0, cvDown).setColor(cBot);
            vc.addVertex((float) ax1, (float) ay0, (float) az0).setUv(cu0, cvUp).setColor(cBot);
            vc.addVertex((float) ax1, (float) ay0, (float) az1).setUv(cu1, cvUp).setColor(cBot);
            vc.addVertex((float) ax0, (float) ay0, (float) az1).setUv(cu1, cvDown).setColor(cBot);
            // Side faces (North -Z & South +Z): mitered 4x12 texture oriented strictly downhill -> uphill!
            texQuad(vc, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, suAtX1, sv0, suAtX0, sv1, cNS);
            texQuad(vc, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, suAtX0, sv0, suAtX1, sv1, cNS);
            // Front & Back vertical 8px-wide faces (West -X & East +X): vertical left/right gray borders!
            texQuad(vc, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, fu0, sv0, fu1, sv1, cEW);
            texQuad(vc, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, fu0, sv0, fu1, sv1, cEW);
        } else {
            float suAtZ0 = climbPositive ? suDown : suUp;
            float suAtZ1 = climbPositive ? suUp : suDown;
            // Top (+Y): thickness along X -> U [cu0..cu1], downhill->uphill along Z -> V [cvDown..cvUp]
            vc.addVertex((float) ax0, (float) ay1, (float) az0).setUv(cu0, cvDown).setColor(cTop);
            vc.addVertex((float) ax0, (float) ay1, (float) az1).setUv(cu0, cvUp).setColor(cTop);
            vc.addVertex((float) ax1, (float) ay1, (float) az1).setUv(cu1, cvUp).setColor(cTop);
            vc.addVertex((float) ax1, (float) ay1, (float) az0).setUv(cu1, cvDown).setColor(cTop);
            // Bottom (-Y)
            vc.addVertex((float) ax0, (float) ay0, (float) az0).setUv(cu0, cvDown).setColor(cBot);
            vc.addVertex((float) ax1, (float) ay0, (float) az0).setUv(cu1, cvDown).setColor(cBot);
            vc.addVertex((float) ax1, (float) ay0, (float) az1).setUv(cu1, cvUp).setColor(cBot);
            vc.addVertex((float) ax0, (float) ay0, (float) az1).setUv(cu0, cvUp).setColor(cBot);
            // Front & Back vertical 8px-wide faces (North -Z & South +Z): vertical left/right gray borders!
            texQuad(vc, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, fu0, sv0, fu1, sv1, cNS);
            texQuad(vc, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, fu0, sv0, fu1, sv1, cNS);
            // Side faces (West -X & East +X): mitered 4x12 texture oriented strictly downhill -> uphill!
            texQuad(vc, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, suAtZ0, sv0, suAtZ1, sv1, cEW);
            texQuad(vc, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, suAtZ1, sv0, suAtZ0, sv1, cEW);
        }
    }

    /** Oriented closed 3D box along either X or Z with exact 1:1 16px-per-block UV mapping (zero stretching!). */
    private static void drawRailOrientedBox(VertexConsumer vc, Vec3 camPos, double cx, double baseY, double cz,
                                            boolean alongX, double l0, double l1, double y0, double y1, double halfThick,
                                            float topV0, float topV1, float sideV0, float sideV1, float alpha) {
        if (alpha <= 0.01F) return;
        double x0 = alongX ? cx + l0 : cx - halfThick;
        double x1 = alongX ? cx + l1 : cx + halfThick;
        double z0 = alongX ? cz - halfThick : cz + l0;
        double z1 = alongX ? cz + halfThick : cz + l1;
        double ax0 = x0 - camPos.x, ax1 = x1 - camPos.x;
        double ay0 = baseY + y0 - camPos.y, ay1 = baseY + y1 - camPos.y;
        double az0 = z0 - camPos.z, az1 = z1 - camPos.z;

        float lenUv = (float) Math.max(0.0625, l1 - l0);
        float thickUv = (float) Math.max(0.0625, halfThick * 2.0);
        int cTop = color(0xFAFDFF, alpha);
        int cBot = shadeColor(0xF6FAFF, 0.72F, alpha);
        int cNS = shadeColor(0xF8FCFF, 0.92F, alpha);
        int cEW = shadeColor(0xF8FCFF, 0.86F, alpha);

        if (alongX) {
            // Top & Bottom (length along U, thickness along V)
            texQuad(vc, ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, 0F, topV0, lenUv, topV1, cTop);
            texQuad(vc, ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, 0F, topV0, lenUv, topV1, cBot);
            // Long sides (North & South)
            texQuad(vc, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, 0F, sideV0, lenUv, sideV1, cNS);
            texQuad(vc, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, 0F, sideV0, lenUv, sideV1, cNS);
            // Closed end caps (West & East)
            texQuad(vc, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, 0F, sideV0, thickUv, sideV1, cEW);
            texQuad(vc, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, 0F, sideV0, thickUv, sideV1, cEW);
        } else {
            // Top & Bottom (rotated 90° so grain runs cleanly along Z, strictly outward CCW!)
            texQuad(vc, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, ax0, ay1, az0, 0F, topV0, lenUv, topV1, cTop);
            texQuad(vc, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, ax0, ay0, az0, 0F, topV0, lenUv, topV1, cBot);
            // Closed end caps (North & South)
            texQuad(vc, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, 0F, sideV0, thickUv, sideV1, cNS);
            texQuad(vc, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, 0F, sideV0, thickUv, sideV1, cNS);
            // Long sides (West & East)
            texQuad(vc, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, 0F, sideV0, lenUv, sideV1, cEW);
            texQuad(vc, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, 0F, sideV0, lenUv, sideV1, cEW);
        }
    }

    // === Exact 1:1 Native Astral Sorcery 3D Pillar Block Models (`pillar*.json`) ===

    /** Exact {@code astralsorcery:block/pillar} model: 12x16x12 shaft sampling [2/16..14/16] opaque fluted pixels! */
    private static void drawPillarMiddle(VoxelBuffers vb, Vec3 camPos, double cx, double y0, double cz, float alpha) {
        double r = 6.0 / 16.0; // [2..14] = 12px wide
        drawPillarElement(vb.pillarMid, vb.pillarInner, vb.pillarInner, camPos,
                cx - r, y0, cz - r, cx + r, y0 + 1.0, cz + r,
                UV_2PX, 0F, UV_14PX, 1F, UV_2PX, UV_2PX, UV_14PX, UV_14PX, alpha);
    }

    /** Exact {@code astralsorcery:block/pillar_bottom} model: 16x4x16 base flange + 12x12x12 upper shaft! */
    private static void drawPillarBottom(VoxelBuffers vb, Vec3 camPos, double cx, double y0, double cz, float alpha) {
        double r = 6.0 / 16.0;
        // Base flange [0..16] x [0..4] x [0..16]
        drawPillarElement(vb.pillarBot, vb.pillarInner, vb.pillarUpdown, camPos,
                cx - 0.5, y0, cz - 0.5, cx + 0.5, y0 + 0.25, cz + 0.5,
                0F, UV_12PX, 1F, 1F, 0F, 0F, 1F, 1F, alpha);
        // Upper shaft [2..14] x [4..16] x [2..14]
        drawPillarElement(vb.pillarBot, vb.pillarInner, vb.pillarInner, camPos,
                cx - r, y0 + 0.25, cz - r, cx + r, y0 + 1.0, cz + r,
                UV_2PX, 0F, UV_14PX, UV_12PX, UV_2PX, UV_2PX, UV_14PX, UV_14PX, alpha);
    }

    /** Exact {@code astralsorcery:block/pillar_top} model: 12x12x12 lower shaft + 16x4x16 closed capital! */
    private static void drawPillarTop(VoxelBuffers vb, Vec3 camPos, double cx, double y0, double cz, float alpha) {
        double r = 6.0 / 16.0;
        // Lower shaft [2..14] x [0..12] x [2..14]
        drawPillarElement(vb.pillarTop, vb.pillarInner, vb.pillarInner, camPos,
                cx - r, y0, cz - r, cx + r, y0 + 0.75, cz + r,
                UV_2PX, UV_4PX, UV_14PX, 1F, UV_2PX, UV_2PX, UV_14PX, UV_14PX, alpha);
        // Top capital [0..16] x [12..16] x [0..16] closed with native marble_pillar_updown.png!
        drawPillarElement(vb.pillarTop, vb.pillarUpdown, vb.pillarInner, camPos,
                cx - 0.5, y0 + 0.75, cz - 0.5, cx + 0.5, y0 + 1.0, cz + 0.5,
                0F, 0F, 1F, UV_4PX, 0F, 0F, 1F, 1F, alpha);
    }

    private static void drawPillarElement(VertexConsumer sideVc, VertexConsumer topVc, VertexConsumer botVc,
                                          Vec3 camPos, double x0, double y0, double z0, double x1, double y1, double z1,
                                          float su0, float sv0, float su1, float sv1,
                                          float eu0, float ev0, float eu1, float ev1, float alpha) {
        double ax0 = x0 - camPos.x, ax1 = x1 - camPos.x;
        double ay0 = y0 - camPos.y, ay1 = y1 - camPos.y;
        double az0 = z0 - camPos.z, az1 = z1 - camPos.z;
        int cTop = color(0xFAFDFF, alpha);
        int cBot = shadeColor(0xF6FAFF, 0.72F, alpha);
        int cNS = shadeColor(0xF8FCFF, 0.92F, alpha);
        int cEW = shadeColor(0xF8FCFF, 0.86F, alpha);

        // Strictly outward CCW winding on all 6 faces
        texQuad(topVc, ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, eu0, ev0, eu1, ev1, cTop);
        texQuad(botVc, ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, eu0, ev0, eu1, ev1, cBot);
        texQuad(sideVc, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, su0, sv0, su1, sv1, cNS);
        texQuad(sideVc, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, su0, sv0, su1, sv1, cNS);
        texQuad(sideVc, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, su0, sv0, su1, sv1, cEW);
        texQuad(sideVc, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, su0, sv0, su1, sv1, cEW);
    }

    // === Exact 1:1 Voxel Cube & Half-Slab Primitives (Zero Scaling, Zero Cropping!) ===

    private static void drawCube(VertexConsumer vc, Vec3 camPos, double cx, double y0, double cz, int rgb, float alpha) {
        drawBoxPixelUV(vc, camPos, cx - 0.5, y0, cz - 0.5, cx + 0.5, y0 + 1.0, cz + 0.5,
                0F, 0F, 1F, 1F, 0F, 0F, 1F, 1F, rgb, alpha);
    }

    /** Exact {@code astralsorcery:block/marble_runed} ({@code cube_bottom_top}: top/bottom = marble_raw, sides = marble_runed). */
    private static void drawMarbleRuned(VoxelBuffers vb, Vec3 camPos, double cx, double y0, double cz, int rgb, float alpha) {
        drawBottomTopCube(vb.raw, vb.runed, camPos, cx, y0, cz, rgb, alpha);
    }

    /** Exact {@code astralsorcery:block/marble_arch} ({@code cube_bottom_top}: top/bottom = marble_raw, sides = marble_arch). */
    private static void drawMarbleArch(VoxelBuffers vb, Vec3 camPos, double cx, double y0, double cz, int rgb, float alpha) {
        drawBottomTopCube(vb.raw, vb.arch, camPos, cx, y0, cz, rgb, alpha);
    }

    private static void drawBottomTopCube(VertexConsumer endVc, VertexConsumer sideVc,
                                          Vec3 camPos, double cx, double y0, double cz, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        double ax0 = cx - 0.5 - camPos.x, ax1 = cx + 0.5 - camPos.x;
        double ay0 = y0 - camPos.y, ay1 = y0 + 1.0 - camPos.y;
        double az0 = cz - 0.5 - camPos.z, az1 = cz + 0.5 - camPos.z;
        int cTop = color(rgb, alpha);
        int cNS = shadeColor(rgb, 0.92F, alpha);
        int cEW = shadeColor(rgb, 0.86F, alpha);
        int cBot = shadeColor(rgb, 0.72F, alpha);

        texQuad(endVc, ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, 0F, 0F, 1F, 1F, cTop);
        texQuad(endVc, ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, 0F, 0F, 1F, 1F, cBot);
        texQuad(sideVc, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, 0F, 0F, 1F, 1F, cNS);
        texQuad(sideVc, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, 0F, 0F, 1F, 1F, cNS);
        texQuad(sideVc, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, 0F, 0F, 1F, 1F, cEW);
        texQuad(sideVc, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, 0F, 0F, 1F, 1F, cEW);
    }

    private static void drawHalfSlab(VertexConsumer vc, Vec3 camPos, double cx, double y0, double cz,
                                     int rgb, float alpha, boolean bottomHalf) {
        float sv0 = bottomHalf ? 0.5F : 0.0F;
        float sv1 = bottomHalf ? 1.0F : 0.5F;
        drawBoxPixelUV(vc, camPos, cx - 0.5, y0, cz - 0.5, cx + 0.5, y0 + 0.5, cz + 0.5,
                0F, 0F, 1F, 1F, 0F, sv0, 1F, sv1, rgb, alpha);
    }

    private static void drawBoxPixelUV(VertexConsumer vc, Vec3 camPos,
                                       double x0, double y0, double z0, double x1, double y1, double z1,
                                       float tu0, float tv0, float tu1, float tv1,
                                       float su0, float sv0, float su1, float sv1,
                                       int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        double ax0 = x0 - camPos.x, ax1 = x1 - camPos.x;
        double ay0 = y0 - camPos.y, ay1 = y1 - camPos.y;
        double az0 = z0 - camPos.z, az1 = z1 - camPos.z;
        int cTop = color(rgb, alpha);
        int cNS = shadeColor(rgb, 0.92F, alpha);
        int cEW = shadeColor(rgb, 0.86F, alpha);
        int cBot = shadeColor(rgb, 0.72F, alpha);

        texQuad(vc, ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, tu0, tv0, tu1, tv1, cTop);
        texQuad(vc, ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, tu0, tv0, tu1, tv1, cBot);
        texQuad(vc, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, su0, sv0, su1, sv1, cNS);
        texQuad(vc, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, su0, sv0, su1, sv1, cNS);
        texQuad(vc, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, su0, sv0, su1, sv1, cEW);
        texQuad(vc, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, su0, sv0, su1, sv1, cEW);
    }

    // === Translucent Starlight, Guiding Star Wisp & Courtyard-Only Astral Cosmos ===

    /**
     * Renders the Astral Cosmos Dome, 1400 dome stars, celestial sky rings & 12 sky constellations
     * in {@code AFTER_BLOCK_ENTITIES} (strictly after solid marble & entities, and strictly BEFORE
     * {@code ParticleEngine} / Astral Sorcery {@code EffectHandler} so light beams shine over the black sky!).
     */
    private static void renderCosmosBackdrop(MultiBufferSource.BufferSource buffers,
                                             Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                             long now, float partial) {
        var client = Minecraft.getInstance();
        float blend = localRealmBlend(partial);
        GuidingStarRitual.ClientSession localSession = client.player != null
                ? GuidingStarRitual.clientSessionFor(client.player.getId()) : null;
        if (blend <= 0.01F || localSession == null) return;

        float time = (now % 24000L) + partial;
        Vec3 domeCenter = localSession.geometry.courtyardCenter().add(0, 2.0, 0).subtract(camPos);

        // Once fully opaque, write depth at R=29.5 so distant overworld clouds/water are rejected behind the dome,
        // while every light beam, particle, constellation (R=25.0) and dome star (R=27.5) stays cleanly in front!
        RenderType domeType = blend >= 0.99F ? ASTRAL_DOME_OPAQUE : ASTRAL_DOME;
        VertexConsumer dome = buffers.getBuffer(domeType);
        drawAstralCosmosDome(dome, domeCenter, DOME_RADIUS, blend);
        buffers.endBatch(domeType);

        if (blend > 0.02F) {
            VertexConsumer ribbons = buffers.getBuffer(STARLIGHT_RIBBONS);
            VertexConsumer stars = buffers.getBuffer(STARLIGHT_STARS);
            renderAstralRealmSky(stars, ribbons, domeCenter, camRight, camUp, blend, time, localSession, now, partial);
            buffers.endBatch(STARLIGHT_RIBBONS);
            buffers.endBatch(STARLIGHT_STARS);

            if (localSession.courtyardUnlocked) {
                CoronationEffects.drawSkyConstellations(buffers, localSession, camPos, camRight, camUp,
                        now, partial, sessionVisibility(localSession, now, partial));
            }
        }
    }

    private static void renderStarlightAndCosmos(MultiBufferSource.BufferSource buffers,
                                                 Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                                 long now, float partial) {
        float time = (now % 24000L) + partial;
        int slFrame = Math.floorMod((int) (time * 0.5F), STARLIGHT_FRAMES);
        float sv0 = slFrame / (float) STARLIGHT_FRAMES;
        float sv1 = (slFrame + 1) / (float) STARLIGHT_FRAMES;
        float blend = localRealmBlend(partial);

        VertexConsumer starlight = buffers.getBuffer(LIQUID_STARLIGHT);
        VertexConsumer ribbons = buffers.getBuffer(STARLIGHT_RIBBONS);
        VertexConsumer stars = buffers.getBuffer(STARLIGHT_STARS);

        for (GuidingStarRitual.ClientSession s : GuidingStarRitual.clientSessions()) {
            float visibility = sessionVisibility(s, now, partial);
            if (visibility <= 0.01F) continue;

            GuidingStarGeometry g = s.geometry;
            Vec3 domeCenterWorld = g.domeCenter();
            int limit = Math.min(s.maxUnlockedNode, g.nodeCount() - 1);

            for (int i = 0; i <= limit; i++) {
                float tailAndDissolve = nodeTailAndDissolveAlpha(s, i, now, partial);
                float dissolve = nodeDissolveProgress(s, i, now, partial);
                if (tailAndDissolve <= 0.01F && (dissolve <= 0F || dissolve >= 1F)) continue;
                float t = nodeCondenseProgress(s, i, now, partial);
                if (t <= 0.005F) continue;
                PathNode node = g.nodes().get(i);
                float domeFade = stairDomeFade(node.center(), domeCenterWorld, blend);
                if (domeFade <= 0.01F) continue;
                double yOff = riseOffset(t, 2.4) - 0.22 * dissolve * dissolve;

                long uTick = s.nodeUnlockTicks[i];
                float shellAlpha = 0F;
                if (uTick >= 0L) {
                    float nodeAge = (now - uTick) + partial;
                    shellAlpha = visibility * outlineAlpha(nodeAge, 0F, GuidingStarRitual.STEP_CONDENSE_TICKS) * domeFade * tailAndDissolve;
                }
                if (dissolve > 0.02F && dissolve < 0.98F) {
                    // Translucent marble shimmers into a fading starlight outline as it disperses into motes!
                    float dissolveRim = Mth.sin(dissolve * Mth.PI) * 0.58F * s.nodeDissolveStartAlpha[i] * visibility * domeFade;
                    shellAlpha = Math.max(shellAlpha, dissolveRim);
                }
                if (shellAlpha > 0.01F) {
                    drawCondensingStarlightOutline(ribbons, stars, node.floorBox(), camPos, camRight, camUp,
                            yOff, shellAlpha, time + i * 0.7F);
                    drawNodePillarOutlines(ribbons, stars, g, i, camPos, camRight, camUp,
                            yOff, shellAlpha * 0.88F, time + i * 0.7F);
                }

                float detailAlpha = visibility * smoothstep(0.18F, 0.75F, t) * domeFade * tailAndDissolve;
                if (detailAlpha > 0.01F) {
                    drawNodeStarlightDetails(starlight, ribbons, stars, g, i, camPos, camRight, camUp,
                            yOff, detailAlpha, sv0, sv1, time);
                }
            }

            if (s.courtyardUnlocked) {
                float cElapsed = Math.max(0F, now - s.courtyardUnlockTick + partial);
                drawCourtyardStarlightAndWish(ribbons, stars, g, s, camPos, camRight, camUp,
                        cElapsed, visibility, time, now, partial);
            }

            // Floating Radiant 3D Guiding Star Wisp + Comet Ribbon Trail (dissolves when wish completes!)
            drawGuidingStarWisp(ribbons, stars, s, camPos, camRight, camUp, visibility, time, now, partial);
        }

        buffers.endBatch(LIQUID_STARLIGHT);
        buffers.endBatch(STARLIGHT_RIBBONS);
        buffers.endBatch(STARLIGHT_STARS);
        for (var session : GuidingStarRitual.clientSessions()) {
            if (session.courtyardUnlocked) {
                CoronationEffects.drawDescendingAndImprints(buffers, session, camPos, camRight, camUp,
                        now, partial, sessionVisibility(session, now, partial));
            }
        }
    }

    private static void drawNodeStarlightDetails(VertexConsumer starlight, VertexConsumer ribbons, VertexConsumer stars,
                                                 GuidingStarGeometry g, int nodeIdx, Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                                 double yOff, float alpha, float sv0, float sv1, float time) {
        if (alpha <= 0.01F) return;
        PathNode node = g.nodes().get(nodeIdx);
        double topY = node.center().y + yOff;
        double cx = node.center().x;
        double cz = node.center().z;
        Direction dir = node.inDir();
        double fx = dir.getStepX(), fz = dir.getStepZ();
        double rx = -fz, rz = fx;

        if (node.kind() == NodeKind.LANDING) {
            Direction closedA = node.inDir();
            Direction closedB = node.outDir().getOpposite();
            double cornerX = cx + (closedA.getStepX() + closedB.getStepX()) * 2.0;
            double cornerZ = cz + (closedA.getStepZ() + closedB.getStepZ()) * 2.0;
            Vec3 beacon = new Vec3(cornerX, topY + 3.45 + 0.06 * Mth.sin(time * 0.09F + node.index()), cornerZ).subtract(camPos);
            ConstellationRenderer.star(stars, beacon, camRight, camUp, 0.24, COLOR_CHAMPAGNE_GOLD, alpha, 0.65F);

            // Delicate starlight lantern above the inner 90° corner pillar as well!
            Direction openEntry = node.inDir().getOpposite();
            Direction openExit = node.outDir();
            double innerX = cx + (openEntry.getStepX() + openExit.getStepX()) * 2.0;
            double innerZ = cz + (openEntry.getStepZ() + openExit.getStepZ()) * 2.0;
            Vec3 innerLantern = new Vec3(innerX, topY + 2.45 + 0.05 * Mth.sin(time * 0.09F + node.index() + 1.5F), innerZ).subtract(camPos);
            ConstellationRenderer.star(stars, innerLantern, camRight, camUp, 0.16, COLOR_STARLIGHT_CYAN, alpha * 0.92F, 0.48F);
            return;
        }

        if (node.kind() == NodeKind.ENTRY) {
            for (int row = -1; row <= 1; row++) {
                double rowX = cx + fx * row;
                double rowZ = cz + fz * row;
                drawHorizontalTexQuad(starlight, camPos, rowX - 0.5, rowZ - 0.5, rowX + 0.5, rowZ + 0.5,
                        topY - 0.0625, 0F, sv0, 1F, sv1, 0xDCF4FF, alpha * 0.90F);
                if (row == -1) {
                    for (int side : new int[]{-2, 2}) {
                        Vec3 lantern = new Vec3(rowX + rx * side, topY + 2.45 + 0.05 * Mth.sin(time * 0.09F), rowZ + rz * side).subtract(camPos);
                        ConstellationRenderer.star(stars, lantern, camRight, camUp, 0.16, COLOR_STARLIGHT_CYAN, alpha * 0.92F, 0.48F);
                    }
                }
            }
            return;
        }

        // Standard STEP: exact 1.0x1.0 native Liquid Starlight tile in the central channel (zero stretching!)
        drawHorizontalTexQuad(starlight, camPos, cx - 0.5, cz - 0.5, cx + 0.5, cz + 0.5,
                topY - 0.0625, 0F, sv0, 1F, sv1, 0xDCF4FF, alpha * 0.90F);
        // Vertical 1x0.5 cascade connecting into the step below (exact half-frame UV, zero squashing!)
        float svMid = Mth.lerp(0.5F, sv0, sv1);
        boolean alongX = dir.getStepX() != 0;
        if (alongX) {
            double frontX = dir.getStepX() > 0 ? cx - 0.504 : cx + 0.504;
            drawVerticalXQuad(starlight, camPos, frontX, topY - 0.5625, topY - 0.0625,
                    cz - 0.5, cz + 0.5, 0F, sv0, 1F, svMid, 0xC6ECFF, alpha * 0.80F);
        } else {
            double frontZ = dir.getStepZ() > 0 ? cz - 0.504 : cz + 0.504;
            drawVerticalZQuad(starlight, camPos, frontZ, topY - 0.5625, topY - 0.0625,
                    cx - 0.5, cx + 0.5, 0F, sv0, 1F, svMid, 0xC6ECFF, alpha * 0.80F);
        }

        if (isStepPillar(g, nodeIdx)) {
            for (int side : new int[]{-2, 2}) {
                Vec3 lantern = new Vec3(cx + rx * side, topY + 2.45 + 0.05 * Mth.sin(time * 0.09F + node.index()),
                        cz + rz * side).subtract(camPos);
                ConstellationRenderer.star(stars, lantern, camRight, camUp, 0.16, COLOR_STARLIGHT_CYAN, alpha * 0.92F, 0.48F);
            }
        }
    }

    private static void drawCourtyardStarlightAndWish(VertexConsumer ribbons, VertexConsumer stars,
                                                      GuidingStarGeometry g, GuidingStarRitual.ClientSession s,
                                                      Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                                      float cElapsed, float visibility,
                                                      float time, long now, float partial) {
        Vec3 c = g.courtyardCenter();
        Vec3 arch = g.archCenter();
        double summitY = g.summitY();
        double zoneR = GuidingStarGeometry.SANCTUARY_RADIUS;

        // Wave 1: Archway crown star + 2x-duration starlight condensation outline
        Direction face = g.courtyardFacing();
        double rx = -face.getStepZ(), rz = face.getStepX();
        float w1 = waveProgress(cElapsed, 0F, 22F);
        if (w1 > 0.01F) {
            double yOff1 = riseOffset(w1, 3.0);
            double y1 = summitY + yOff1;
            float out1 = visibility * outlineAlpha(cElapsed, 0F, 22F) * 0.82F;
            if (out1 > 0.01F) {
                double halfX = face.getStepX() != 0 ? 0.55 : 2.5;
                double halfZ = face.getStepZ() != 0 ? 0.55 : 2.5;
                AABB archBox = new AABB(arch.x - halfX, summitY, arch.z - halfZ,
                        arch.x + halfX, summitY + 6.5, arch.z + halfZ);
                drawCondensingStarlightOutline(ribbons, stars, archBox, camPos, camRight, camUp,
                        yOff1, out1, time);
            }
            float a1 = visibility * smoothstep(0.25F, 0.80F, w1);
            Vec3 archStar = new Vec3(arch.x, y1 + 7.55 + 0.08 * Mth.sin(time * 0.07F), arch.z).subtract(camPos);
            ConstellationRenderer.star(stars, archStar, camRight, camUp, 0.32, COLOR_CHAMPAGNE_GOLD, a1, 0.72F);
        }

        // Wave 2: 2x-duration starlight condensation outlines across coffered panels of the 25x25 Courtyard floor!
        double[] floorBounds = {-12.5, -10.5, -4.5, 4.5, 10.5, 12.5};
        for (int ix = 0; ix < 5; ix++) {
            double x0 = c.x + floorBounds[ix];
            double x1 = c.x + floorBounds[ix + 1];
            double mx = (x0 + x1) * 0.5;
            for (int iz = 0; iz < 5; iz++) {
                double z0 = c.z + floorBounds[iz];
                double z1 = c.z + floorBounds[iz + 1];
                double mz = (z0 + z1) * 0.5;
                float delay = 10F + (float) (Math.hypot(mx - arch.x, mz - arch.z) * 1.15);
                float out2 = visibility * outlineAlpha(cElapsed, delay, 18F) * 0.76F;
                if (out2 <= 0.01F) continue;
                float w2 = waveProgress(cElapsed, delay, 18F);
                AABB panelBox = new AABB(x0, summitY - 1.0, z0, x1, summitY, z1);
                drawCondensingStarlightOutline(ribbons, stars, panelBox, camPos, camRight, camUp,
                        riseOffset(w2, 2.8), out2, time + ix * 0.9F + iz * 1.3F);
            }
        }

        // Wave 3: 2x-duration starlight outlines for Courtyard perimeter pillar posts & balustrade wall spans!
        Direction entranceSide = face.getOpposite();
        for (int gx = -12; gx <= 12; gx++) {
            for (int gz = -12; gz <= 12; gz++) {
                if (!isCourtyardPillarPost(gx, gz)) continue;
                double px = c.x + gx, pz = c.z + gz;
                float delay = 26F + (float) (Math.hypot(px - arch.x, pz - arch.z) * 0.80);
                float out3 = visibility * outlineAlpha(cElapsed, delay, 18F) * 0.78F;
                if (out3 > 0.01F) {
                    float w3 = waveProgress(cElapsed, delay, 18F);
                    AABB postBox = new AABB(px - 0.5, summitY, pz - 0.5, px + 0.5, summitY + 2.0, pz + 0.5);
                    drawCondensingStarlightOutline(ribbons, stars, postBox, camPos, camRight, camUp,
                            riseOffset(w3, 2.5), out3, time + gx * 0.4F + gz * 0.6F);
                }
            }
        }
        int[][] railSpans = {{-11, -9}, {-7, -5}, {-3, -1}, {1, 3}, {5, 7}, {9, 11}};
        for (int wallSign : new int[]{-12, 12}) {
            // North/South walls (gz = ±12, rail runs along X)
            for (int[] span : railSpans) {
                double midX = c.x + (span[0] + span[1]) * 0.5;
                double pz = c.z + wallSign;
                boolean isEntranceWall = entranceSide.getStepZ() != 0 && wallSign == entranceSide.getStepZ() * 12;
                if (isEntranceWall && Math.abs((midX - arch.x) * rx + (pz - arch.z) * rz) < 3.0) continue;
                float delay = 26F + (float) (Math.hypot(midX - arch.x, pz - arch.z) * 0.80);
                float out3 = visibility * outlineAlpha(cElapsed, delay, 18F) * 0.66F;
                if (out3 <= 0.01F) continue;
                float w3 = waveProgress(cElapsed, delay, 18F);
                AABB railBox = new AABB(c.x + span[0] - 0.5, summitY, pz - 0.35,
                        c.x + span[1] + 0.5, summitY + 1.0, pz + 0.35);
                drawCondensingStarlightOutline(ribbons, stars, railBox, camPos, camRight, camUp,
                        riseOffset(w3, 2.5), out3, time + span[0]);
            }
            // West/East walls (gx = ±12, rail runs along Z)
            for (int[] span : railSpans) {
                double px = c.x + wallSign;
                double midZ = c.z + (span[0] + span[1]) * 0.5;
                boolean isEntranceWall = entranceSide.getStepX() != 0 && wallSign == entranceSide.getStepX() * 12;
                if (isEntranceWall && Math.abs((px - arch.x) * rx + (midZ - arch.z) * rz) < 3.0) continue;
                float delay = 26F + (float) (Math.hypot(px - arch.x, midZ - arch.z) * 0.80);
                float out3 = visibility * outlineAlpha(cElapsed, delay, 18F) * 0.66F;
                if (out3 <= 0.01F) continue;
                float w3 = waveProgress(cElapsed, delay, 18F);
                AABB railBox = new AABB(px - 0.35, summitY, c.z + span[0] - 0.5,
                        px + 0.35, summitY + 1.0, c.z + span[1] + 0.5);
                drawCondensingStarlightOutline(ribbons, stars, railBox, camPos, camRight, camUp,
                        riseOffset(w3, 2.5), out3, time + span[0] + 2.0F);
            }
        }

        // Wave 3: 4 Courtyard corner pillar starlight beacons
        for (int sx : new int[]{-12, 12}) {
            for (int sz : new int[]{-12, 12}) {
                double px = c.x + sx, pz = c.z + sz;
                float w3 = waveProgress(cElapsed, 26F + (float) (Math.hypot(px - arch.x, pz - arch.z) * 0.80), 18F);
                if (w3 < 0.30F) continue;
                float a3 = visibility * smoothstep(0.30F, 0.85F, w3);
                Vec3 cornerStar = new Vec3(px, summitY + riseOffset(w3, 2.5) + 2.48 + 0.06 * Mth.sin(time * 0.08F + sx + sz), pz).subtract(camPos);
                ConstellationRenderer.star(stars, cornerStar, camRight, camUp, 0.22, COLOR_STARLIGHT_CYAN, a3, 0.50F);
            }
        }

        // Wave 5: Subtle radiant ground starlight halo rings framing the central "一片星光" Vivid-Spark meadow
        float w5 = waveProgress(cElapsed, 44F, 24F);
        Vec3 centerRel = new Vec3(c.x, summitY + 0.04, c.z).subtract(camPos);
        if (w5 > 0.01F) {
            float a5 = visibility * smoothstep(0.10F, 0.85F, w5);
            float breathe = 0.88F + 0.12F * Mth.sin(time * 0.07F);
            drawHorizontalAdditiveRing(ribbons, centerRel, zoneR + 0.12, 0.10, COLOR_STARLIGHT_CYAN, a5 * 0.56F * breathe);
            drawHorizontalAdditiveRing(ribbons, centerRel, zoneR * 0.55, 0.05, COLOR_MOON_WHITE, a5 * 0.38F * breathe);
        }

        // Wave 4: Twelve Relic Sanctuary Pillar crowns, 2x starlight outlines & Wish Fulfillment converging streams
        boolean fulfilling = s.phase == GuidingStarRitual.Phase.FULFILLING;
        float fulfillAge = fulfilling ? (now - s.clientPhaseTick + partial) : -1F;
        Vec3 focusTarget = centerRel.add(0, 2.25, 0);
        if (fulfilling && fulfillAge >= 0F && fulfillAge < GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
            focusTarget = GuidingStarRitual.offeringSpiralPos(s.offeringStartPos, c, fulfillAge)
                    .add(0, 0.35, 0).subtract(camPos);
        }

        for (int k = 0; k < GuidingStarGeometry.PILLAR_COUNT; k++) {
            float delay4 = 42F + k * 2.2F;
            float w4 = waveProgress(cElapsed, delay4, 20F);
            if (w4 <= 0.01F) continue;
            Vec3 pBase = g.pillarBase(k);
            double yOff4 = riseOffset(w4, 3.2);
            float out4 = visibility * outlineAlpha(cElapsed, delay4, 20F) * 0.82F;
            if (out4 > 0.01F) {
                AABB pBox = new AABB(pBase.x - 0.5, summitY, pBase.z - 0.5, pBase.x + 0.5, summitY + GuidingStarGeometry.PILLAR_HEIGHT, pBase.z + 0.5);
                drawCondensingStarlightOutline(ribbons, stars, pBox, camPos, camRight, camUp,
                        yOff4, out4, time + k);
            }
            float a4 = visibility * smoothstep(0.28F, 0.85F, w4);
            Vec3 crownPos = pBase.add(0, GuidingStarGeometry.PILLAR_HEIGHT + 0.65 + yOff4
                    + 0.07 * Mth.sin(time * 0.08F + k * 1.1F), 0).subtract(camPos);
            int baseColor = fulfilling ? FastColor.ARGB32.lerp(0.68F, COLOR_STARLIGHT_CYAN, s.wishPalette.primaryRgb()) : COLOR_STARLIGHT_CYAN;
            int pColor = CoronationEffects.pillarStarColor(s, k, baseColor, now, partial);
            double pRadius = CoronationEffects.pillarStarRadius(s, k, fulfilling ? 0.27 : 0.21, now, partial);
            float pFlare = CoronationEffects.pillarStarFlare(s, k, fulfilling ? 0.88F : 0.48F, now, partial);
            ConstellationRenderer.star(stars, crownPos, camRight, camUp, pRadius, pColor, a4, pFlare);

            if (fulfilling && fulfillAge >= 0F && fulfillAge <= GuidingStarRitual.FULFILL_TRANSMUTE_TICK + 6F) {
                float chargeT = Mth.clamp(fulfillAge / GuidingStarRitual.FULFILL_TRANSMUTE_TICK, 0F, 1F);
                float fade = fulfillAge > GuidingStarRitual.FULFILL_TRANSMUTE_TICK
                        ? 1F - (fulfillAge - GuidingStarRitual.FULFILL_TRANSMUTE_TICK) / 6F : easeOutCubic(chargeT);
                drawConvergingWishStream(ribbons, crownPos, focusTarget, camRight,
                        s.wishPalette.primaryRgb(), s.wishPalette.coreRgb(), fade * a4, time, k);
            }
        }

        // Coronation central beckoning rings, per-pillar impact shockwaves & finale Celestial Crown Ring
        CoronationEffects.drawAdditiveEffects(ribbons, stars, s, camPos, camRight, camUp, visibility, time, now, partial);

        // Wish Transmutation Climax: pure Astral-style feathered geometric expanding shockwave rings
        // (paired with native LIGHT_BEAM_TRANSFER zenith pillars, LIGHTNING arcs & dual-core GENERIC_PARTICLE bloom!)
        if (fulfilling && fulfillAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
            float bt = Mth.clamp((fulfillAge - GuidingStarRitual.FULFILL_TRANSMUTE_TICK) / 34F, 0F, 1F);
            float expand = 1F - (1F - bt) * (1F - bt);
            float bFade = (1F - bt) * (1F - bt);
            double outerR = Mth.lerp(expand, 0.45, 8.8);
            double innerR = Mth.lerp(expand, 0.25, 5.4);
            drawFeatheredWaveRing(ribbons, centerRel.add(0, 0.14, 0), outerR, 1.35, 0.42, 0.28, s.wishPalette.primaryRgb(), bFade * 0.88F);
            drawFeatheredWaveRing(ribbons, centerRel.add(0, 0.20, 0), innerR, 0.88, 0.28, 0.20, s.wishPalette.coreRgb(), bFade * 0.92F);
        }
    }

    // === Floating Radiant Guiding Star Wisp + Comet Ribbon Trail ===

    private static void drawGuidingStarWisp(VertexConsumer ribbons, VertexConsumer stars,
                                            GuidingStarRitual.ClientSession s,
                                            Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                            float visibility, float time, long now, float partial) {
        if (s.phase == GuidingStarRitual.Phase.CORONATION_WAIT
                || s.phase == GuidingStarRitual.Phase.CORONATION_CEREMONY
                || s.phase == GuidingStarRitual.Phase.COMPLETED
                || s.phase == GuidingStarRitual.Phase.RETURNING) {
            return;
        }
        float wispVis = visibility;
        if (s.phase == GuidingStarRitual.Phase.FULFILLING) {
            float fAge = Math.max(0F, now - s.clientPhaseTick + partial);
            if (fAge >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK) return;
            if (fAge > GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 10F) {
                wispVis *= 1F - (fAge - (GuidingStarRitual.FULFILL_TRANSMUTE_TICK - 10F)) / 10F;
            }
        }
        if (wispVis <= 0.01F) return;
        visibility = wispVis;
        Vec3 starWorld = s.prevStarPos.lerp(s.starPos, partial);
        Vec3 pos = starWorld.subtract(camPos);

        if (s.starTrail.size() >= 2) {
            List<Vec3> path = new ArrayList<>(s.starTrail.size() + 1);
            for (Vec3 pt : s.starTrail) path.add(pt.subtract(camPos));
            path.add(pos);
            List<Vec3> smooth = TrailCurve.smooth(path);
            if (smooth.size() >= 2) {
                Vec3 prev = smooth.getFirst();
                Vec3 prevSide = ribbonSide(prev, smooth.get(1).subtract(prev), camRight);
                int total = smooth.size() - 1;
                for (int i = 1; i <= total; i++) {
                    Vec3 cur = smooth.get(i);
                    if (cur.distanceToSqr(prev) < 1.0E-5) continue;
                    Vec3 next = i < total ? smooth.get(i + 1) : cur;
                    Vec3 side = ribbonSide(cur, next.subtract(prev), camRight);
                    if (side.dot(prevSide) < 0) side = side.scale(-1);
                    float u0 = (i - 1) / (float) total;
                    float u1 = i / (float) total;
                    float w0 = 0.02F + 0.14F * u0 * u0;
                    float w1 = 0.02F + 0.14F * u1 * u1;
                    StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(w0), side.scale(w1),
                            COLOR_STARLIGHT_CYAN, visibility * u0 * 0.55F, visibility * u1 * 0.55F);
                    StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(w0 * 0.40F), side.scale(w1 * 0.40F),
                            COLOR_MOON_WHITE, visibility * u0 * 0.90F, visibility * u1 * 0.90F);
                    prev = cur;
                    prevSide = side;
                }
            }
        }

        float pulse = 0.90F + 0.12F * Mth.sin(time * 0.14F);
        drawTiltedRing(ribbons, pos, 0.48 * pulse, 0.028, time * 0.055F, 0.52F, COLOR_STARLIGHT_CYAN, visibility * 0.82F);
        drawTiltedRing(ribbons, pos, 0.66 * pulse, 0.022, -time * 0.042F, -0.68F, COLOR_CHAMPAGNE_GOLD, visibility * 0.72F);

        float beckon = (time * 0.032F) % 1.0F;
        double beckonR = 0.35 + easeOutCubic(beckon) * 1.15;
        float beckonAlpha = visibility * (1F - beckon) * (1F - beckon) * 0.52F;
        drawHorizontalAdditiveRing(ribbons, pos.add(0, -0.55, 0), beckonR, 0.045, COLOR_STARLIGHT_CYAN, beckonAlpha);

        Vec3 diagRight = camRight.add(camUp).normalize();
        Vec3 diagUp = camUp.subtract(camRight).normalize();
        ConstellationRenderer.star(stars, pos, diagRight, diagUp, 0.24 * pulse, COLOR_CHAMPAGNE_GOLD, visibility * 0.88F, 0.55F);
        ConstellationRenderer.star(stars, pos, camRight, camUp, 0.36 * pulse, COLOR_MOON_WHITE, visibility, 0.95F);
    }

    static void drawCondensingStarlightOutline(VertexConsumer ribbons, VertexConsumer stars,
                                                       AABB box, Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                                       double yOff, float alpha, float phase) {
        drawCondensingStarlightOutline(ribbons, stars, box, camPos, camRight, camUp, yOff, alpha, phase, false);
    }

    static void drawCondensingStarlightOutline(VertexConsumer ribbons, VertexConsumer stars,
                                               AABB box, Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                               double yOff, float alpha, float phase, boolean spectral) {
        if (alpha <= 0.01F) return;
        double y = box.maxY + yOff;
        Vec3 c0 = new Vec3(box.minX, y, box.minZ).subtract(camPos);
        Vec3 c1 = new Vec3(box.maxX, y, box.minZ).subtract(camPos);
        Vec3 c2 = new Vec3(box.maxX, y, box.maxZ).subtract(camPos);
        Vec3 c3 = new Vec3(box.minX, y, box.maxZ).subtract(camPos);
        Vec3 up = new Vec3(0, 0.045, 0);

        Vec3[] corners = {c0, c1, c2, c3};
        for (int i = 0; i < 4; i++) {
            Vec3 top = corners[i];
            Vec3 next = corners[(i + 1) & 3];
            if (spectral) {
                boolean near = top.lengthSqr() < 16 * 16;
                ConstellationRenderer.spectralConnection(stars, top, next, COLOR_STARLIGHT_BLUE, alpha * 0.84f, near);
                ConstellationRenderer.spectralDrop(stars, top, camRight, COLOR_STARLIGHT_BLUE, alpha * 0.74f);
            } else {
                Vec3 bot = top.add(0, -1.35, 0);
                StarRainTrail.strip(ribbons, top, next, up, up, COLOR_STARLIGHT_CYAN, alpha * 0.80F, alpha * 0.80F);
                StarRainTrail.strip(ribbons, top, bot, camRight.scale(0.052), camRight.scale(0.015),
                        COLOR_STARLIGHT_BLUE, alpha * 0.52F, 0F);
            }
            ConstellationRenderer.star(stars, top, camRight, camUp, 0.10 + 0.03 * Mth.sin(phase + i),
                    COLOR_MOON_WHITE, alpha * 0.76F, 0.35F);
        }
    }

    /** Draws matching starlight condensation outlines around every stairway newel/corner pillar as it forms. */
    private static void drawNodePillarOutlines(VertexConsumer ribbons, VertexConsumer stars,
                                               GuidingStarGeometry g, int nodeIdx,
                                               Vec3 camPos, Vec3 camRight, Vec3 camUp,
                                               double yOff, float alpha, float phase) {
        PathNode node = g.nodes().get(nodeIdx);
        double topY = node.center().y;
        double cx = node.center().x;
        double cz = node.center().z;
        Direction dir = node.inDir();
        double fx = dir.getStepX(), fz = dir.getStepZ();
        double rx = -fz, rz = fx;

        if (node.kind() == NodeKind.LANDING) {
            Direction closedA = node.inDir();
            Direction closedB = node.outDir().getOpposite();
            double outerX = cx + (closedA.getStepX() + closedB.getStepX()) * 2.0;
            double outerZ = cz + (closedA.getStepZ() + closedB.getStepZ()) * 2.0;
            AABB outerPillar = new AABB(outerX - 0.5, topY, outerZ - 0.5, outerX + 0.5, topY + 3.0, outerZ + 0.5);
            drawCondensingStarlightOutline(ribbons, stars, outerPillar, camPos, camRight, camUp, yOff, alpha, phase + 0.5F);

            Direction openEntry = node.inDir().getOpposite();
            Direction openExit = node.outDir();
            double innerX = cx + (openEntry.getStepX() + openExit.getStepX()) * 2.0;
            double innerZ = cz + (openEntry.getStepZ() + openExit.getStepZ()) * 2.0;
            AABB innerPillar = new AABB(innerX - 0.5, topY, innerZ - 0.5, innerX + 0.5, topY + 2.0, innerZ + 0.5);
            drawCondensingStarlightOutline(ribbons, stars, innerPillar, camPos, camRight, camUp, yOff, alpha, phase + 1.1F);
            return;
        }

        if (node.kind() == NodeKind.ENTRY) {
            double rowX = cx - fx;
            double rowZ = cz - fz;
            for (int side : new int[]{-2, 2}) {
                double px = rowX + rx * side;
                double pz = rowZ + rz * side;
                AABB pillar = new AABB(px - 0.5, topY, pz - 0.5, px + 0.5, topY + 2.0, pz + 0.5);
                drawCondensingStarlightOutline(ribbons, stars, pillar, camPos, camRight, camUp, yOff, alpha, phase + side);
            }
            return;
        }

        if (isStepPillar(g, nodeIdx)) {
            for (int side : new int[]{-2, 2}) {
                double px = cx + rx * side;
                double pz = cz + rz * side;
                AABB pillar = new AABB(px - 0.5, topY, pz - 0.5, px + 0.5, topY + 2.0, pz + 0.5);
                drawCondensingStarlightOutline(ribbons, stars, pillar, camPos, camRight, camUp, yOff, alpha, phase + side);
            }
        }
    }

    /** 1.25x-duration outline alpha: shines cleanly during rise (0..riseDuration), then softly fades over a 0.25x tail. */
    private static float outlineAlpha(float elapsed, float delay, float riseDuration) {
        float u = (elapsed - delay) / (riseDuration * 1.25F);
        if (u <= 0F || u >= 1F) return 0F;
        if (u < 0.25F) {
            return smoothstep(0F, 0.25F, u);
        }
        if (u < 0.65F) {
            return 1F;
        }
        float fade = 1F - (u - 0.65F) / 0.35F;
        return fade * fade;
    }

    static void spawnAstralBeam(Vector3 from, Vector3 to, ColorWrapper color, double width, float alpha, int lifetime) {
        EffectHelper.of(EffectTemplatesAS.LIGHT_BEAM_TRANSFER)
                .spawn(from)
                .setup(to, width, width)
                .color(FXColorFunction.constant(color))
                .setAlpha(alpha)
                .alpha(FXAlphaFunction.FADE_OUT)
                .setMaxAge(lifetime);
    }

    private static void spawnWishTwinHelix(Vec3 center, ColorWrapper colorA, ColorWrapper colorB,
                                           ColorWrapper coreColor, net.minecraft.util.RandomSource rng) {
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH);
        double startPhase = rng.nextDouble() * Math.TAU;
        int motes = 28;
        for (int i = 0; i < motes; i++) {
            boolean strandA = (i & 1) == 0;
            double angle0 = startPhase + (strandA ? 0.0 : Math.PI) + i * 0.48;
            double y0 = 0.05 + (i / (double) motes) * 0.55;
            double r0 = 1.15 + (rng.nextDouble() - 0.5) * 0.18;
            double angVel = (strandA ? 1.0 : -1.0) * (4.0 + rng.nextDouble() * 0.7);
            int maxAge = 24 + rng.nextInt(8);

            Vec3 spawnPos = center.add(Math.cos(angle0) * r0, y0, Math.sin(angle0) * r0);
            var mote = particles.spawn(new Vector3(spawnPos));
            mote.position((fx, p, motion) -> {
                float t = Mth.clamp(fx.getAge() / (float) maxAge, 0F, 1F);
                double ease = 1.0 - (1.0 - t) * (1.0 - t);
                double ang = angle0 + angVel * ease;
                double r = r0 * (1.0 - 0.72 * t);
                double y = y0 + 2.35 * ease;
                return new Vector3(center.x + Math.cos(ang) * r, center.y + y, center.z + Math.sin(ang) * r);
            });
            mote.setScale(0.11F + rng.nextFloat() * 0.07F)
                    .setAlpha(0.90F)
                    .color(FXColorFunction.constant(i % 5 == 0 ? coreColor : (strandA ? colorA : colorB)))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(maxAge);
        }
    }

    static void drawFeatheredWaveRing(VertexConsumer vc, Vec3 center, double radius,
                                              double innerTrail, double outerTrail, double crestHeight,
                                              int rgb, float peakAlpha) {
        if (peakAlpha <= 0.01F) return;
        double inner = Math.max(0.06, radius - innerTrail);
        double outer = radius + outerTrail;
        float r = ((rgb >> 16) & 0xFF) / 255F;
        float g = ((rgb >> 8) & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;
        int segs = 64;
        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.TAU;
            double a1 = ((i + 1) / (double) segs) * Math.TAU;
            double c0 = Math.cos(a0), s0 = Math.sin(a0);
            double c1 = Math.cos(a1), s1 = Math.sin(a1);
            // Inner fade 0 -> crest peak
            vc.addVertex((float) (center.x + c0 * inner), (float) (center.y + 0.04), (float) (center.z + s0 * inner)).setColor(r, g, b, 0F);
            vc.addVertex((float) (center.x + c1 * inner), (float) (center.y + 0.04), (float) (center.z + s1 * inner)).setColor(r, g, b, 0F);
            vc.addVertex((float) (center.x + c1 * radius), (float) (center.y + crestHeight), (float) (center.z + s1 * radius)).setColor(r, g, b, peakAlpha);
            vc.addVertex((float) (center.x + c0 * radius), (float) (center.y + crestHeight), (float) (center.z + s0 * radius)).setColor(r, g, b, peakAlpha);
            // Crest peak -> outer fade 0
            vc.addVertex((float) (center.x + c0 * radius), (float) (center.y + crestHeight), (float) (center.z + s0 * radius)).setColor(r, g, b, peakAlpha);
            vc.addVertex((float) (center.x + c1 * radius), (float) (center.y + crestHeight), (float) (center.z + s1 * radius)).setColor(r, g, b, peakAlpha);
            vc.addVertex((float) (center.x + c1 * outer), (float) (center.y + 0.06), (float) (center.z + s1 * outer)).setColor(r, g, b, 0F);
            vc.addVertex((float) (center.x + c0 * outer), (float) (center.y + 0.06), (float) (center.z + s0 * outer)).setColor(r, g, b, 0F);
        }
    }

    // === Seamless Spherical Astral Realm Cosmos Dome (Strictly Courtyard-Only!) ===

    private static void drawAstralCosmosDome(VertexConsumer vc, Vec3 center, double radius, float blend) {
        // Deep velvet obsidian cosmic black so the 1400 stars & white marble Courtyard shine in stark contrast!
        int cZenith = color(0x010104, blend);
        int cHorizon = color(0x02040B, blend);
        int cNadir = color(0x010103, blend);

        for (int lat = 0; lat < DOME_LAT; lat++) {
            double phi0 = -Math.PI * 0.5 + (lat / (double) DOME_LAT) * Math.PI;
            double phi1 = -Math.PI * 0.5 + ((lat + 1) / (double) DOME_LAT) * Math.PI;
            int col0 = domeBandColor(phi0, cZenith, cHorizon, cNadir);
            int col1 = domeBandColor(phi1, cZenith, cHorizon, cNadir);

            double y0 = Math.sin(phi0) * radius;
            double r0 = Math.cos(phi0) * radius;
            double y1 = Math.sin(phi1) * radius;
            double r1 = Math.cos(phi1) * radius;

            for (int lon = 0; lon < DOME_LON; lon++) {
                double th0 = (lon / (double) DOME_LON) * Math.TAU;
                double th1 = ((lon + 1) / (double) DOME_LON) * Math.TAU;
                Vec3 p00 = center.add(Math.cos(th0) * r0, y0, Math.sin(th0) * r0);
                Vec3 p10 = center.add(Math.cos(th1) * r0, y0, Math.sin(th1) * r0);
                Vec3 p11 = center.add(Math.cos(th1) * r1, y1, Math.sin(th1) * r1);
                Vec3 p01 = center.add(Math.cos(th0) * r1, y1, Math.sin(th0) * r1);

                addTri(vc, p00, p10, p11, col0, col0, col1);
                addTri(vc, p00, p11, p01, col0, col1, col1);
            }
        }
    }

    private static int domeBandColor(double phi, int zenith, int horizon, int nadir) {
        float norm = (float) (phi / (Math.PI * 0.5));
        if (norm >= 0F) {
            return FastColor.ARGB32.lerp(Mth.clamp(norm * 1.15F, 0F, 1F), horizon, zenith);
        }
        return FastColor.ARGB32.lerp(Mth.clamp(-norm * 1.15F, 0F, 1F), horizon, nadir);
    }

    private static void renderAstralRealmSky(VertexConsumer stars, VertexConsumer ribbons,
                                             Vec3 domeCenter, Vec3 camRight, Vec3 camUp,
                                             float blend, float time, GuidingStarRitual.ClientSession s, long now, float partial) {
        float pulse = CoronationEffects.skyPulse(s, now, partial);
        double starRadius = 39.5;
        double slowSpin = time * 0.0014;
        double cosS = Math.cos(slowSpin);
        double sinS = Math.sin(slowSpin);

        int particleStride = switch (Minecraft.getInstance().options.particles().get()) {
            case MINIMAL -> 4;
            case DECREASED -> 2;
            case ALL -> 1;
        };
        int configStride = Math.max(1, (int) Math.round(1.0 / Math.max(0.25, com.fly.astraladdon.common.config.ModConfigAA.starfieldDensity())));
        int stride = Math.max(particleStride, configStride);
        for (int i = 0; i < DOME_STARS.length; i += stride) {
            DomeStar ds = DOME_STARS[i];
            double rx = ds.dx * cosS - ds.dz * sinS;
            double rz = ds.dx * sinS + ds.dz * cosS;
            Vec3 pos = domeCenter.add(rx * starRadius, ds.dy * starRadius, rz * starRadius);
            float twinkle = 0.56F + 0.44F * Mth.sin(time * ds.speed + ds.phase);
            float starAlpha = blend * Mth.lerp(pulse, twinkle * (ds.bright ? 0.98F : 0.78F), 1F);
            double size = ds.size * 1.35 * (1 + pulse * 1.15);
            float flare = Math.max(pulse * 0.85F, ds.bright ? 0.40F : 0F);
            drawLightweightStar(stars, pos, camRight, camUp, size, ds.color, starAlpha, flare);
        }

        drawHorizontalAdditiveRing(ribbons, domeCenter.add(0, -1.8, 0), 25.5, 0.24, COLOR_STARLIGHT_BLUE, blend * 0.24F);
        drawHorizontalAdditiveRing(ribbons, domeCenter.add(0, 11.5, 0), 29.5, 0.18, COLOR_CHAMPAGNE_GOLD, blend * 0.22F);

        boolean fulfilling = s.phase == GuidingStarRitual.Phase.FULFILLING
                || s.phase == GuidingStarRitual.Phase.CORONATION_WAIT
                || s.phase == GuidingStarRitual.Phase.CORONATION_CEREMONY
                || s.phase == GuidingStarRitual.Phase.COMPLETED;
        float zenithAlpha = blend * (fulfilling ? 0.82F : 0.44F);
        Vec3 zenith = domeCenter.add(0, 22.5, 0);
        int crownRgb = fulfilling ? FastColor.ARGB32.lerp(0.65F, COLOR_MOON_WHITE, s.wishPalette.primaryRgb()) : COLOR_STARLIGHT_CYAN;
        int crownInnerRgb = fulfilling ? s.wishPalette.secondaryRgb() : COLOR_CHAMPAGNE_GOLD;
        int crownCoreRgb = fulfilling ? s.wishPalette.coreRgb() : COLOR_MOON_WHITE;
        drawHorizontalAdditiveRing(ribbons, zenith, 7.6, 0.14, crownRgb, zenithAlpha * 0.65F);
        drawHorizontalAdditiveRing(ribbons, zenith.add(0, 0.2, 0), 4.6, 0.10, crownCoreRgb, zenithAlpha * 0.78F);
        drawHorizontalAdditiveRing(ribbons, zenith.add(0, 0.4, 0), 2.1, 0.08, crownInnerRgb, zenithAlpha * 0.62F);
        ConstellationRenderer.star(stars, zenith.add(0, 0.5, 0), camRight, camUp,
                fulfilling ? 0.42 : 0.28, crownCoreRgb, zenithAlpha, fulfilling ? 0.85F : 0.45F);
        for (int k = 0; k < 12; k++) {
            double ang = slowSpin * 2.0 + k * (Math.TAU / 12.0);
            double r = (k % 2 == 0) ? 7.6 : 4.6;
            Vec3 pt = zenith.add(Math.cos(ang) * r, 0.1, Math.sin(ang) * r);
            ConstellationRenderer.star(stars, pt, camRight, camUp,
                    (k % 2 == 0) ? 0.18 : 0.12, (k % 2 == 0) ? crownRgb : crownCoreRgb,
                    zenithAlpha * 0.92F, fulfilling ? 0.55F : 0.25F);
        }
    }

    /** Compact 2-triangle diamond (+ optional cross-ray pair) into TRIANGLES for high-count starfields. */
    private static void drawLightweightStar(VertexConsumer vc, Vec3 center, Vec3 right, Vec3 up,
                                            double radius, int rgb, float alpha, float flare) {
        if (alpha <= 0.01F || radius <= 1.0E-4) return;
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int coreA = Mth.clamp(Math.round(alpha * 255F), 0, 255);
        int coreCol = FastColor.ARGB32.color(coreA,
                Math.min(255, r + 60), Math.min(255, g + 60), Math.min(255, b + 60));
        int edgeCol = FastColor.ARGB32.color(0, r, g, b);

        float cx = (float) center.x, cy = (float) center.y, cz = (float) center.z;
        float rx = (float) (right.x * radius), ry = (float) (right.y * radius), rz = (float) (right.z * radius);
        float ux = (float) (up.x * radius), uy = (float) (up.y * radius), uz = (float) (up.z * radius);

        // Diamond core (4 fan triangles from bright center to feathered tips)
        vc.addVertex(cx, cy, cz).setColor(coreCol);
        vc.addVertex(cx + rx, cy + ry, cz + rz).setColor(edgeCol);
        vc.addVertex(cx + ux, cy + uy, cz + uz).setColor(edgeCol);

        vc.addVertex(cx, cy, cz).setColor(coreCol);
        vc.addVertex(cx + ux, cy + uy, cz + uz).setColor(edgeCol);
        vc.addVertex(cx - rx, cy - ry, cz - rz).setColor(edgeCol);

        vc.addVertex(cx, cy, cz).setColor(coreCol);
        vc.addVertex(cx - rx, cy - ry, cz - rz).setColor(edgeCol);
        vc.addVertex(cx - ux, cy - uy, cz - uz).setColor(edgeCol);

        vc.addVertex(cx, cy, cz).setColor(coreCol);
        vc.addVertex(cx - ux, cy - uy, cz - uz).setColor(edgeCol);
        vc.addVertex(cx + rx, cy + ry, cz + rz).setColor(edgeCol);

        if (flare > 0.15F) {
            float spikeLen = (float) (radius * (1.8 + flare * 2.1));
            float spikeHalf = (float) (radius * 0.24);
            int spikeCol = FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * flare * 210F), 0, 255), r, g, b);
            float sx = (float) (right.x * spikeLen), sy = (float) (right.y * spikeLen), sz = (float) (right.z * spikeLen);
            float shx = (float) (up.x * spikeHalf), shy = (float) (up.y * spikeHalf), shz = (float) (up.z * spikeHalf);
            vc.addVertex(cx, cy, cz).setColor(spikeCol);
            vc.addVertex(cx + sx, cy + sy, cz + sz).setColor(edgeCol);
            vc.addVertex(cx + shx, cy + shy, cz + shz).setColor(edgeCol);
            vc.addVertex(cx, cy, cz).setColor(spikeCol);
            vc.addVertex(cx - shx, cy - shy, cz - shz).setColor(edgeCol);
            vc.addVertex(cx + sx, cy + sy, cz + sz).setColor(edgeCol);
            vc.addVertex(cx, cy, cz).setColor(spikeCol);
            vc.addVertex(cx - sx, cy - sy, cz - sz).setColor(edgeCol);
            vc.addVertex(cx - shx, cy - shy, cz - shz).setColor(edgeCol);
            vc.addVertex(cx, cy, cz).setColor(spikeCol);
            vc.addVertex(cx + shx, cy + shy, cz + shz).setColor(edgeCol);
            vc.addVertex(cx - sx, cy - sy, cz - sz).setColor(edgeCol);

            float vx = (float) (up.x * spikeLen), vy = (float) (up.y * spikeLen), vz = (float) (up.z * spikeLen);
            float vhx = (float) (right.x * spikeHalf), vhy = (float) (right.y * spikeHalf), vhz = (float) (right.z * spikeHalf);
            vc.addVertex(cx, cy, cz).setColor(spikeCol);
            vc.addVertex(cx + vx, cy + vy, cz + vz).setColor(edgeCol);
            vc.addVertex(cx + vhx, cy + vhy, cz + vhz).setColor(edgeCol);
            vc.addVertex(cx, cy, cz).setColor(spikeCol);
            vc.addVertex(cx - vhx, cy - vhy, cz - vhz).setColor(edgeCol);
            vc.addVertex(cx + vx, cy + vy, cz + vz).setColor(edgeCol);
            vc.addVertex(cx, cy, cz).setColor(spikeCol);
            vc.addVertex(cx - vx, cy - vy, cz - vz).setColor(edgeCol);
            vc.addVertex(cx - vhx, cy - vhy, cz - vhz).setColor(edgeCol);
            vc.addVertex(cx, cy, cz).setColor(spikeCol);
            vc.addVertex(cx + vhx, cy + vhy, cz + vhz).setColor(edgeCol);
            vc.addVertex(cx - vx, cy - vy, cz - vz).setColor(edgeCol);
        }
    }

    private static void drawConvergingWishStream(VertexConsumer ribbons, Vec3 start, Vec3 end, Vec3 camRight,
                                                 int primaryRgb, int coreRgb, float alpha, float time, int index) {
        if (alpha <= 0.01F) return;
        Vec3 mid = start.lerp(end, 0.5).add(0, 1.45 + 0.25 * Mth.sin(time * 0.12F + index), 0);
        int steps = 14;
        Vec3 prev = start;
        Vec3 prevSide = ribbonSide(prev, bezier(start, mid, end, 1F / steps).subtract(prev), camRight);
        for (int i = 1; i <= steps; i++) {
            float u = i / (float) steps;
            Vec3 cur = bezier(start, mid, end, u);
            Vec3 next = i < steps ? bezier(start, mid, end, (i + 1) / (float) steps) : cur;
            Vec3 side = ribbonSide(cur, next.subtract(prev), camRight);
            if (side.dot(prevSide) < 0) side = side.scale(-1);
            float prof = 0.45F + 0.55F * Mth.sin(u * Mth.PI);
            StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(0.11 * prof), side.scale(0.11 * prof),
                    primaryRgb, alpha * 0.45F, alpha * 0.45F);
            StarRainTrail.strip(ribbons, prev, cur, prevSide.scale(0.036 * prof), side.scale(0.036 * prof),
                    coreRgb, alpha * 0.92F, alpha * 0.92F);
            prev = cur;
            prevSide = side;
        }
    }

    private static void drawHorizontalAdditiveRing(VertexConsumer ribbons, Vec3 center,
                                                   double radius, double halfWidth, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        for (int i = 0; i < RING_SIDES; i++) {
            double a0 = (i / (double) RING_SIDES) * Math.TAU;
            double a1 = ((i + 1) / (double) RING_SIDES) * Math.TAU;
            Vec3 n0 = new Vec3(Math.cos(a0), 0, Math.sin(a0));
            Vec3 n1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
            StarRainTrail.strip(ribbons, center.add(n0.scale(radius)), center.add(n1.scale(radius)),
                    n0.scale(halfWidth), n1.scale(halfWidth), rgb, alpha, alpha);
        }
    }

    private static void drawTiltedRing(VertexConsumer ribbons, Vec3 center, double radius, double halfWidth,
                                       float yaw, float tilt, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        double cosY = Math.cos(yaw), sinY = Math.sin(yaw);
        double cosT = Math.cos(tilt), sinT = Math.sin(tilt);
        Vec3 basisU = new Vec3(cosY, 0, sinY);
        Vec3 basisV = new Vec3(-sinY * cosT, sinT, cosY * cosT);
        int segs = 28;
        for (int i = 0; i < segs; i++) {
            double a0 = (i / (double) segs) * Math.TAU;
            double a1 = ((i + 1) / (double) segs) * Math.TAU;
            Vec3 n0 = basisU.scale(Math.cos(a0)).add(basisV.scale(Math.sin(a0)));
            Vec3 n1 = basisU.scale(Math.cos(a1)).add(basisV.scale(Math.sin(a1)));
            StarRainTrail.strip(ribbons, center.add(n0.scale(radius)), center.add(n1.scale(radius)),
                    n0.scale(halfWidth), n1.scale(halfWidth), rgb, alpha, alpha);
        }
    }

    private static void drawHorizontalTexQuad(VertexConsumer vc, Vec3 camPos,
                                              double x0, double z0, double x1, double z1, double y,
                                              float u0, float v0, float u1, float v1, int rgb, float alpha) {
        double ay = y - camPos.y;
        texQuad(vc, x0 - camPos.x, ay, z0 - camPos.z,
                x0 - camPos.x, ay, z1 - camPos.z,
                x1 - camPos.x, ay, z1 - camPos.z,
                x1 - camPos.x, ay, z0 - camPos.z, u0, v0, u1, v1, color(rgb, alpha));
    }

    private static void drawVerticalXQuad(VertexConsumer vc, Vec3 camPos, double x,
                                          double y0, double y1, double z0, double z1,
                                          float u0, float v0, float u1, float v1, int rgb, float alpha) {
        double ax = x - camPos.x;
        texQuad(vc, ax, y1 - camPos.y, z0 - camPos.z,
                ax, y0 - camPos.y, z0 - camPos.z,
                ax, y0 - camPos.y, z1 - camPos.z,
                ax, y1 - camPos.y, z1 - camPos.z, u0, v0, u1, v1, color(rgb, alpha));
    }

    private static void drawVerticalZQuad(VertexConsumer vc, Vec3 camPos, double z,
                                          double y0, double y1, double x0, double x1,
                                          float u0, float v0, float u1, float v1, int rgb, float alpha) {
        double az = z - camPos.z;
        texQuad(vc, x0 - camPos.x, y1 - camPos.y, az,
                x0 - camPos.x, y0 - camPos.y, az,
                x1 - camPos.x, y0 - camPos.y, az,
                x1 - camPos.x, y1 - camPos.y, az, u0, v0, u1, v1, color(rgb, alpha));
    }

    private static void texQuad(VertexConsumer vc,
                                double ax, double ay, double az,
                                double bx, double by, double bz,
                                double cx, double cy, double cz,
                                double dx, double dy, double dz,
                                float u0, float v0, float u1, float v1, int argb) {
        vc.addVertex((float) ax, (float) ay, (float) az).setUv(u0, v0).setColor(argb);
        vc.addVertex((float) bx, (float) by, (float) bz).setUv(u0, v1).setColor(argb);
        vc.addVertex((float) cx, (float) cy, (float) cz).setUv(u1, v1).setColor(argb);
        vc.addVertex((float) dx, (float) dy, (float) dz).setUv(u1, v0).setColor(argb);
    }

    private static void addTri(VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, int ca, int cb, int cc) {
        vc.addVertex((float) a.x, (float) a.y, (float) a.z).setColor(ca);
        vc.addVertex((float) b.x, (float) b.y, (float) b.z).setColor(cb);
        vc.addVertex((float) c.x, (float) c.y, (float) c.z).setColor(cc);
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, float t) {
        float inv = 1F - t;
        return a.scale(inv * inv).add(b.scale(2F * inv * t)).add(c.scale(t * t));
    }

    private static Vec3 ribbonSide(Vec3 point, Vec3 tangent, Vec3 camRight) {
        Vec3 dir = tangent.lengthSqr() > 1.0E-6 ? tangent.normalize() : new Vec3(0, 1, 0);
        Vec3 toCam = point.lengthSqr() > 1.0E-6 ? point.normalize().scale(-1) : new Vec3(0, 0, 1);
        Vec3 side = dir.cross(toCam);
        if (side.lengthSqr() < 1.0E-5) side = camRight;
        return side.normalize();
    }

    /**
     * Smoothly fades out stairway nodes (both marble and starlight/lanterns together!) as they approach
     * the Astral Cosmos Dome boundary once inside the Courtyard, preventing distant liquid starlight strips
     * from bleeding over the black cosmos without their marble stairs.
     */
    /**
     * Celestial-Gateway-style continuous spatial fade for the Astral Cosmos Dome:
     * smoothly fades in from 0 -> 1 as the player crosses through the archway into the courtyard,
     * and smoothly fades out from 1 -> 0 when walking back out onto the stairs or leaving the courtyard.
     */
    private static float courtyardDomeTargetBlend(GuidingStarGeometry g, Vec3 pos) {
        float archFade = smoothstep(-2.0F, 1.8F, (float) g.pastArch(pos));
        if (archFade <= 0F) return 0F;
        double dx = Math.max(0.0, Math.abs(pos.x - g.courtyardCenter().x) - GuidingStarGeometry.COURTYARD_HALF);
        double dz = Math.max(0.0, Math.abs(pos.z - g.courtyardCenter().z) - GuidingStarGeometry.COURTYARD_HALF);
        double dy = Math.max(0.0, g.summitY() - 0.5 - pos.y);
        double outside = Math.sqrt(dx * dx + dz * dz + dy * dy);
        float boundsFade = 1F - smoothstep(0.5F, 3.5F, (float) outside);
        return archFade * boundsFade;
    }

    private static float stairDomeFade(Vec3 nodeCenter, Vec3 domeCenter, float blend) {
        if (blend <= 0.01F) return 1F;
        double dist = nodeCenter.distanceTo(domeCenter);
        float insideDome = 1F - smoothstep(26.5F, (float) GuidingStarGeometry.DOME_STAIR_KEEP_RADIUS, (float) dist);
        return Mth.lerp(blend, 1F, insideDome);
    }

    private static float nodeDissolveProgress(GuidingStarRitual.ClientSession s, int idx, long now, float partial) {
        if (idx < 0 || idx >= s.nodeDissolveTicks.length) return 0F;
        long dTick = s.nodeDissolveTicks[idx];
        if (dTick < 0L) return 0F;
        if (dTick == 0L) return 1F;
        return Mth.clamp((now - dTick + partial) / (float) GuidingStarRitual.STEP_DISSOLVE_TICKS, 0F, 1F);
    }

    /**
     * Combines the gentle translucent tail gradient at the rear of the active staircase with the smooth
     * translucent-to-zero fadeout once a passed node begins dissolving into starlight.
     */
    private static float nodeTailAndDissolveAlpha(GuidingStarRitual.ClientSession s, int idx, long now, float partial) {
        if (idx < 0 || idx >= s.nodeDissolveTicks.length) return 0F;
        long dTick = s.nodeDissolveTicks[idx];
        if (dTick == 0L) return 0F;
        if (dTick > 0L) {
            float d = Mth.clamp((now - dTick + partial) / (float) GuidingStarRitual.STEP_DISSOLVE_TICKS, 0F, 1F);
            if (d >= 1F) return 0F;
            return s.nodeDissolveStartAlpha[idx] * (1F - smoothstep(0F, 1F, d));
        }
        return GuidingStarRitual.ClientSession.tailTranslucency(s.minActiveNode, idx);
    }

    private static float nodeCondenseProgress(GuidingStarRitual.ClientSession s, int idx, long now, float partial) {
        if (idx < 0 || idx >= s.nodeUnlockTicks.length) return 0F;
        long uTick = s.nodeUnlockTicks[idx];
        if (uTick < 0L) return 0F;
        return Mth.clamp((now - uTick + partial) / (float) GuidingStarRitual.STEP_CONDENSE_TICKS, 0F, 1F);
    }

    private static float waveProgress(float elapsed, float delay, float duration) {
        return Mth.clamp((elapsed - delay) / duration, 0F, 1F);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0F, 1F);
        return t * t * (3F - 2F * t);
    }

    private static double riseOffset(float t, double depth) {
        float inv = 1F - easeOutCubic(Mth.clamp(t, 0F, 1F));
        return -depth * Math.pow(inv, 1.55);
    }

    private static float sessionVisibility(GuidingStarRitual.ClientSession s, long now, float partial) {
        if (s.phase == GuidingStarRitual.Phase.RETURNING) {
            float age = now - s.clientPhaseTick + partial;
            if (age >= GuidingStarRitual.RETURN_TELEPORT_TICK) return 0F;
            return 1F;
        }
        return 1F;
    }

    private static float easeOutCubic(float t) {
        float inv = 1F - t;
        return 1F - inv * inv * inv;
    }

    private static int color(int rgb, float alpha) {
        return FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255),
                (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
    }

    private static int shadeColor(int rgb, float mul, float alpha) {
        int r = Mth.clamp(Math.round(((rgb >> 16) & 0xFF) * mul), 0, 255);
        int g = Mth.clamp(Math.round(((rgb >> 8) & 0xFF) * mul), 0, 255);
        int b = Mth.clamp(Math.round((rgb & 0xFF) * mul), 0, 255);
        return FastColor.ARGB32.color(Mth.clamp(Math.round(alpha * 255F), 0, 255), r, g, b);
    }

    private static DomeStar[] buildDomeStars() {
        Random rng = new Random(0x57A25CA7E5L);
        int[] palette = {0xFFFFFF, 0xEDF6FF, 0xCFE6FF, 0xFFF3D6, 0xDDD8FF, 0xD2F4FF};
        DomeStar[] arr = new DomeStar[DOME_STAR_COUNT];
        for (int i = 0; i < DOME_STAR_COUNT; i++) {
            double dx, dy, dz;
            // ~32% of stars form a subtle tilted celestial Milky-Way starband; the rest fill the whole dark sphere!
            if (i < DOME_STAR_COUNT * 32 / 100) {
                double th = rng.nextDouble() * Math.TAU;
                double band = (rng.nextGaussian()) * 0.22;
                double tilt = 0.58;
                double lx = Math.cos(th);
                double ly = band;
                double lz = Math.sin(th);
                double len = Math.sqrt(lx * lx + ly * ly + lz * lz);
                lx /= len; ly /= len; lz /= len;
                dx = lx;
                dy = ly * Math.cos(tilt) - lz * Math.sin(tilt);
                dz = ly * Math.sin(tilt) + lz * Math.cos(tilt);
            } else {
                double u = rng.nextDouble() * 2.0 - 1.0;
                double th = rng.nextDouble() * Math.TAU;
                double s = Math.sqrt(Math.max(0.0, 1.0 - u * u));
                dx = Math.cos(th) * s;
                dy = u;
                dz = Math.sin(th) * s;
            }
            float roll = rng.nextFloat();
            boolean bright = roll < 0.09F;
            double size = bright
                    ? (0.16 + rng.nextDouble() * 0.10)
                    : (roll < 0.30F ? (0.095 + rng.nextDouble() * 0.055) : (0.048 + rng.nextDouble() * 0.045));
            int col = palette[rng.nextInt(palette.length)];
            arr[i] = new DomeStar(dx, dy, dz, size, col,
                    0.04F + rng.nextFloat() * 0.09F, rng.nextFloat() * Mth.TWO_PI, bright);
        }
        return arr;
    }

    private record DomeStar(double dx, double dy, double dz, double size, int color,
                            float speed, float phase, boolean bright) {}
}
