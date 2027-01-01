package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.config.ModConfigAA;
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
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;

public record RadianceBeamPath(Vec3 origin, Vec3 aim, float age, float limit) {

    public static final TagKey<Block> PASSABLE = TagKey.create(Registries.BLOCK, AstralAddon.key("radiance_beam_passable"));
    public static final int CHARGE_TICKS = 20;
    public static final double MAX_RANGE = 72;

    private static final int CHANNEL_RAYS = 6;
    private static final double INITIAL_HALF_ANGLE = Math.toRadians(45);
    private static final double ROTATION_PER_TICK = 0.46;
    private static final double REST_OFFSET = Math.tan(Math.toRadians(14));

    public static Vec3 muzzle(Player player, Vec3 aim, Vec3 eye) {
        Vec3 side = side(aim);
        return eye.add(aim.scale(0.76))
                .add(side.scale(player.getMainArm() == HumanoidArm.RIGHT ? 0.24 : -0.24))
                .add(0, -0.16, 0);
    }

    public static RadianceBeamPath directed(Player player, Vec3 eye, Vec3 guide, double distance, float age,
                                            float offsetProgress, Vec2 restSide, boolean freeAim) {
        double forward = Math.min(1.55, distance * 0.43);
        double handSide = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        double proximity = Mth.clamp(distance / 3.2, 0, 1);
        // Soften the lateral basis near vertical to avoid flipping sides at the zenith.
        Vec3 across = new Vec3(-guide.z, 0, guide.x).scale(1 / Math.max(0.20, Math.hypot(guide.x, guide.z)));
        Vec3 up = across.cross(guide);
        double restOffset = forward * REST_OFFSET;
        Vec3 floating = eye.add(guide.scale(forward))
                .add(across.scale(Mth.lerp(offsetProgress, restSide.x * restOffset, handSide * 0.32 * proximity)))
                .add(up.scale(Mth.lerp(offsetProgress, restSide.y * restOffset, -0.53 * proximity)));
        Vec3 desired = muzzle(player, guide, eye).lerp(floating, hoverProgress(age));
        Vec3 origin = unobstructedOrigin(player, eye, desired);
        Vec3 focus = eye.add(guide.scale(distance));
        if (freeAim && age >= CHARGE_TICKS) {
            focus = trace(player, eye, focus).getLocation();
        }
        Vec3 direction = focus.subtract(origin);
        double length = direction.length();
        double maxRange = maxRange();
        return new RadianceBeamPath(origin, length < 1E-4 ? guide : direction.scale(1 / length),
                age, (float) Math.min(1, length / maxRange));
    }

    public static float hoverProgress(float age) {
        float progress = Mth.clamp((age - 2F) / (CHARGE_TICKS - 2F), 0F, 1F);
        return progress * progress * (3F - 2F * progress);
    }

    public static double maxRange() {
        return ModConfigAA.radiancePrismBeamMaxRange();
    }

    public static boolean blocked(Player player, Vec3 from, Vec3 to) {
        return trace(player, from, to).getType() == HitResult.Type.BLOCK;
    }

    public static boolean passesThrough(BlockState state) {
        return state.is(PASSABLE) && !state.is(Tags.Blocks.GLASS_BLOCKS_TINTED);
    }

    public static BlockHitResult trace(Player player, Vec3 from, Vec3 to) {
        Level level = player.level();
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player) {

            @Override
            public VoxelShape getBlockShape(BlockState state, BlockGetter blocks, BlockPos pos) {
                return passesThrough(state) ? Shapes.empty() : super.getBlockShape(state, blocks, pos);
            }
        });
    }

    public boolean focused() {
        return this.age >= CHARGE_TICKS;
    }

    public int rays() {
        return this.focused() ? 1 : CHANNEL_RAYS;
    }

    public float chargeProgress() {
        return Mth.clamp(this.age / CHARGE_TICKS, 0F, 1F);
    }

    public double range() {
        return maxRange();
    }

    public Vec3 point(int ray, double progress) {
        if (this.focused()) return this.origin.add(this.aim.scale(this.range() * progress));
        double remaining = 1 - this.chargeProgress();
        double halfAngle = INITIAL_HALF_ANGLE * remaining;
        double phase = this.age * ROTATION_PER_TICK + ray * Math.TAU / CHANNEL_RAYS;
        Vec3 sideways = side(this.aim);
        Vec3 vertical = sideways.cross(this.aim);
        Vec3 outward = sideways.scale(Math.cos(phase)).add(vertical.scale(Math.sin(phase)));
        Vec3 direction = this.aim.scale(Math.cos(halfAngle)).add(outward.scale(Math.sin(halfAngle)));
        return this.origin.add(direction.scale(this.range() * progress));
    }

    public float clippedReach(Player player, int ray) {
        return this.traceEnd(player, ray).reach();
    }

    public RayEnd traceEnd(Player player, int ray) {
        return this.traceEnd(player, ray, false);
    }

    public RayEnd traceEnd(Player player, int ray, boolean piercing) {
        Vec3 fullEnd = this.point(ray, this.limit);
        if (piercing && this.focused()) return new RayEnd(this.limit, fullEnd, null);
        BlockHitResult collision = trace(player, this.origin, fullEnd);
        return collision.getType() == HitResult.Type.BLOCK
                ? new RayEnd((float) Mth.clamp(this.origin.distanceTo(collision.getLocation()) / this.range(), 0, this.limit),
                        collision.getLocation(), collision)
                : new RayEnd(this.limit, fullEnd, null);
    }

    private static Vec3 unobstructedOrigin(Player player, Vec3 eye, Vec3 desired) {
        BlockHitResult collision = trace(player, eye, desired);
        if (collision.getType() != HitResult.Type.BLOCK) return desired;
        return eye.add(desired.subtract(eye).normalize().scale(Math.max(0, eye.distanceTo(collision.getLocation()) - 0.10)));
    }

    private static Vec3 side(Vec3 aim) {
        double horizontal = Math.hypot(aim.x, aim.z);
        return horizontal < 1E-12 ? new Vec3(-1, 0, 0) : new Vec3(-aim.z / horizontal, 0, aim.x / horizontal);
    }

    public record RayEnd(float reach, Vec3 end, @Nullable BlockHitResult block) {}
}
