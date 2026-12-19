package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.AstralAddon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;

public record RadianceBeamPath(Vec3 origin, Vec3 aim, float age) {
    public static final TagKey<Block> PASSABLE = TagKey.create(Registries.BLOCK, AstralAddon.key("radiance_beam_passable"));
    public static final int CHARGE_TICKS = 40;
    public static final int EARLY_DAMAGE_TICK = 6;
    private static final int CHANNEL_RAYS = 6;
    private static final double INITIAL_HALF_ANGLE = Math.toRadians(45);
    private static final double ROTATION_PER_TICK = 0.46;
    private static final double MAX_RANGE = 72;

    public static Vec3 muzzle(Player player, Vec3 aim, Vec3 eye) {
        Vec3 side = side(aim);
        return eye.add(aim.scale(0.76))
                .add(side.scale(player.getMainArm() == HumanoidArm.RIGHT ? 0.24 : -0.24))
                .add(0, -0.16, 0);
    }

    public boolean focused() {
        return age >= CHARGE_TICKS;
    }

    public int rays() {
        return focused() ? 1 : CHANNEL_RAYS;
    }

    public float chargeProgress() {
        return Mth.clamp(age / CHARGE_TICKS, 0, 1);
    }

    public double range() {
        return MAX_RANGE;
    }

    public Vec3 point(int ray, double progress) {
        if (focused()) return origin.add(aim.scale(range() * progress));
        double remaining = 1 - chargeProgress();
        double halfAngle = INITIAL_HALF_ANGLE * remaining;
        double phase = age * ROTATION_PER_TICK + ray * Math.TAU / CHANNEL_RAYS;
        Vec3 sideways = side(aim);
        Vec3 vertical = sideways.cross(aim);
        Vec3 outward = sideways.scale(Math.cos(phase)).add(vertical.scale(Math.sin(phase)));
        Vec3 direction = aim.scale(Math.cos(halfAngle)).add(outward.scale(Math.sin(halfAngle)));
        return origin.add(direction.scale(range() * progress));
    }

    private static Vec3 side(Vec3 aim) {
        double horizontal = Math.hypot(aim.x, aim.z);
        return horizontal < 1E-12 ? new Vec3(-1, 0, 0) : new Vec3(-aim.z / horizontal, 0, aim.x / horizontal);
    }

    public static boolean blocked(Player player, Vec3 from, Vec3 to) {
        return trace(player, from, to).getType() == HitResult.Type.BLOCK;
    }

    public float clippedReach(Player player, int ray) {
        return traceEnd(player, ray).reach();
    }

    public RayEnd traceEnd(Player player, int ray) {
        Vec3 fullEnd = point(ray, 1);
        var collision = trace(player, origin, fullEnd);
        return collision.getType() == HitResult.Type.BLOCK
                ? new RayEnd((float) Mth.clamp(origin.distanceTo(collision.getLocation()) / range(), 0, 1),
                        collision.getLocation(), collision)
                : new RayEnd(1F, fullEnd, null);
    }

    public record RayEnd(float reach, Vec3 end, @org.jetbrains.annotations.Nullable BlockHitResult block) {}

    public static BlockHitResult trace(Player player, Vec3 from, Vec3 to) {
        Level level = player.level();
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player) {
            @Override
            public VoxelShape getBlockShape(BlockState state, BlockGetter blocks, BlockPos pos) {
                return state.is(PASSABLE) && !state.is(Tags.Blocks.GLASS_BLOCKS_TINTED)
                        ? Shapes.empty() : super.getBlockShape(state, blocks, pos);
            }
        });
    }
}
