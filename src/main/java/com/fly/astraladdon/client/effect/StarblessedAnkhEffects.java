package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.fly.astraladdon.common.visual.StarblessedAnkhEffect;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = AstralAddon.MODID, value = Dist.CLIENT)
public final class StarblessedAnkhEffects {
    private static final ColorWrapper EMERALD = ColorWrapper.of(107, 242, 190);
    private static final ColorWrapper WIND_CYAN = ColorWrapper.of(124, 230, 255);
    private static final ColorWrapper STAR_MINT = ColorWrapper.of(226, 255, 244);
    private static final int SPIRAL_TICKS = 14;

    private StarblessedAnkhEffects() {}

    public static void transmute(StarblessedAnkhEffect effect, RandomSource random) {
        var client = Minecraft.getInstance();
        if (client.level == null || !(client.level.getEntity(effect.playerId()) instanceof Player player)) return;

        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH);
        int motes = 10 + Math.min(4, Math.max(0, effect.count()) * 2);
        double baseRadius = Math.max(0.56, player.getBbWidth() * 0.92);
        double startPhase = random.nextDouble() * Mth.TWO_PI;

        for (int i = 0; i < motes; i++) {
            boolean strandA = (i & 1) == 0;
            double angle0 = startPhase + (strandA ? 0.0 : Math.PI) + (i * 0.55);
            double height0 = -0.35 + (i / (double) motes) * 0.45;
            double heightSpan = 1.05 + random.nextDouble() * 0.35;
            double radiusJitter = baseRadius + (random.nextDouble() - 0.5) * 0.16;
            double angularSpeed = (strandA ? 1.0 : -1.0) * (3.2 + random.nextDouble() * 0.8);
            int maxAge = SPIRAL_TICKS + random.nextInt(4);

            Vec3 spawnPos = player.getBoundingBox().getCenter().add(
                    Math.cos(angle0) * radiusJitter, height0, Math.sin(angle0) * radiusJitter);
            var mote = particles.spawn(new Vector3(spawnPos));
            mote.position((fx, pos, motion) -> {
                float t = Mth.clamp(fx.getAge() / (float) maxAge, 0F, 1F);
                double ease = 1.0 - (1.0 - t) * (1.0 - t);
                double angle = angle0 + angularSpeed * ease;
                double radius = radiusJitter * (1.0 - 0.18 * t);
                double y = height0 + heightSpan * ease;
                Vec3 center = player.getBoundingBox().getCenter();
                return new Vector3(center.x + Math.cos(angle) * radius, center.y + y, center.z + Math.sin(angle) * radius);
            });
            ColorWrapper color = i % 5 == 0 ? STAR_MINT : (strandA ? EMERALD : WIND_CYAN);
            mote.setScale(0.08F + random.nextFloat() * 0.06F)
                    .setAlpha(0.85F)
                    .color(FXColorFunction.constant(color))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(maxAge);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client.isPaused() || client.level == null || client.player == null) return;
        Level level = client.level;
        Player local = client.player;
        if (local.tickCount % 3 != 0) return;

        for (Player player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            if (player.distanceToSqr(local) > 24.0 * 24.0) continue;
            if (!StarblessedAnkhItem.isActive(player)) continue;

            double horizSq = player.getDeltaMovement().horizontalDistanceSqr();
            if (horizSq < 0.0018) continue;
            if (!isCounteringHindrance(level, player)) continue;

            spawnStrideDust(player, level.getRandom());
        }
    }

    private static boolean isCounteringHindrance(Level level, Player player) {
        if (player.isUsingItem() || player.isInWater() || player.isInLava()) {
            return true;
        }
        BlockPos feet = player.blockPosition();
        BlockState feetState = level.getBlockState(feet);
        if (isStuckBlock(feetState) || isStuckBlock(level.getBlockState(feet.above()))) {
            return true;
        }
        BlockState below = level.getBlockState(player.getBlockPosBelowThatAffectsMyMovement());
        return below.getBlock().getSpeedFactor() < 1.0F;
    }

    private static boolean isStuckBlock(BlockState state) {
        return state.is(Blocks.COBWEB) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.SWEET_BERRY_BUSH);
    }

    private static void spawnStrideDust(Player player, RandomSource random) {
        var particles = EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH);
        Vec3 vel = player.getDeltaMovement();
        for (int i = 0; i < 2; i++) {
            double ox = (random.nextDouble() - 0.5) * 0.45;
            double oz = (random.nextDouble() - 0.5) * 0.45;
            double oy = 0.06 + random.nextDouble() * 0.16;
            var mote = particles.spawn(new Vector3(player.getX() + ox, player.getY() + oy, player.getZ() + oz));
            mote.setScale(0.055F + random.nextFloat() * 0.035F)
                    .setAlpha(0.62F)
                    .color(FXColorFunction.constant(i == 0 ? WIND_CYAN : EMERALD))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(-vel.x * 0.18, 0.025 + random.nextDouble() * 0.02, -vel.z * 0.18))
                    .setMaxAge(7 + random.nextInt(3));
        }
    }
}
