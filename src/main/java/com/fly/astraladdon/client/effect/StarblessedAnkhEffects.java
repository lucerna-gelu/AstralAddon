package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.fly.astraladdon.common.visual.StarblessedAnkhEffect;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.function.FXAlphaFunction;
import hellfirepvp.astralsorcery.client.effect.function.FXColorFunction;
import hellfirepvp.astralsorcery.client.effect.vfx.VFXFacingParticle;
import hellfirepvp.astralsorcery.client.lib.EffectTemplatesAS;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class StarblessedAnkhEffects {

    private static final ColorWrapper EMERALD = ColorWrapper.of(107, 242, 190);
    private static final ColorWrapper WIND_CYAN = ColorWrapper.of(124, 230, 255);
    private static final ColorWrapper STAR_MINT = ColorWrapper.of(226, 255, 244);
    private static final int SPIRAL_TICKS = 14;

    public static void transmute(StarblessedAnkhEffect effect, RandomSource random) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !(client.level.getEntity(effect.playerId()) instanceof Player player)) {
            return;
        }

        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH);
        int motes = 10 + Math.min(4, Math.max(0, effect.count()) * 2);
        double baseRadius = Math.max(0.56D, player.getBbWidth() * 0.92D);
        double startPhase = random.nextDouble() * Mth.TWO_PI;

        for (int i = 0; i < motes; i++) {
            boolean strandA = (i & 1) == 0;
            double angleStart = startPhase + (strandA ? 0.0D : Math.PI) + (i * 0.55D);
            double heightStart = -0.35D + (i / (double) motes) * 0.45D;
            double heightSpan = 1.05D + random.nextDouble() * 0.35D;
            double radiusJitter = baseRadius + (random.nextDouble() - 0.5D) * 0.16D;
            double angularSpeed = (strandA ? 1.0D : -1.0D) * (3.2D + random.nextDouble() * 0.8D);
            int maxAge = SPIRAL_TICKS + random.nextInt(4);

            Vec3 spawnPos = player.getBoundingBox().getCenter().add(
                    Math.cos(angleStart) * radiusJitter, heightStart, Math.sin(angleStart) * radiusJitter);
            VFXFacingParticle mote = particles.spawn(new Vector3(spawnPos));
            mote.position((fx, pos, motion) -> {
                float t = Mth.clamp(fx.getAge() / (float) maxAge, 0.0F, 1.0F);
                double ease = 1.0D - (1.0D - t) * (1.0D - t);
                double angle = angleStart + angularSpeed * ease;
                double radius = radiusJitter * (1.0D - 0.18D * t);
                double y = heightStart + heightSpan * ease;
                Vec3 center = player.getBoundingBox().getCenter();
                return new Vector3(center.x + Math.cos(angle) * radius, center.y + y, center.z + Math.sin(angle) * radius);
            });
            ColorWrapper color;
            if (i % 5 == 0) {
                color = STAR_MINT;
            } else if (strandA) {
                color = EMERALD;
            } else {
                color = WIND_CYAN;
            }
            mote.setScale(0.08F + random.nextFloat() * 0.06F)
                    .setAlpha(0.85F)
                    .color(FXColorFunction.constant(color))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMaxAge(maxAge);
        }
    }

    public static void tick(ClientLevel level, long now) {
        Minecraft client = Minecraft.getInstance();
        Player local = client.player;
        if (local == null || local.tickCount % 3 != 0) return;

        for (Player player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            if (player.distanceToSqr(local) > 24.0D * 24.0D) continue;
            if (!StarblessedAnkhItem.isActive(player)) continue;

            double horizSq = player.getDeltaMovement().horizontalDistanceSqr();
            if (horizSq < 0.0018D) continue;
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
        EffectHelper.Builder<EffectTemplate<VFXFacingParticle>, VFXFacingParticle> particles =
                EffectHelper.of(EffectTemplatesAS.GENERIC_PARTICLE_DEPTH);
        Vec3 vel = player.getDeltaMovement();
        for (int i = 0; i < 2; i++) {
            double ox = (random.nextDouble() - 0.5D) * 0.45D;
            double oz = (random.nextDouble() - 0.5D) * 0.45D;
            double oy = 0.06D + random.nextDouble() * 0.16D;
            VFXFacingParticle mote = particles.spawn(new Vector3(player.getX() + ox, player.getY() + oy, player.getZ() + oz));
            mote.setScale(0.055F + random.nextFloat() * 0.035F)
                    .setAlpha(0.62F)
                    .color(FXColorFunction.constant(i == 0 ? WIND_CYAN : EMERALD))
                    .alpha(FXAlphaFunction.FADE_OUT)
                    .setMotion(new Vector3(-vel.x * 0.18D, 0.025D + random.nextDouble() * 0.02D, -vel.z * 0.18D))
                    .setMaxAge(7 + random.nextInt(3));
        }
    }
}
