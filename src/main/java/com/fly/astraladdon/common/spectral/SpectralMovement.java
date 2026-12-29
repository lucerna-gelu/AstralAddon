package com.fly.astraladdon.common.spectral;

import com.fly.astraladdon.common.config.ModConfigAA;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic dual-side (client + server) movement physics for「星界虚影」(Astral Phantasm):
 * <ul>
 *   <li><b>Smart Micro-Phasing (≤ 4 blocks)</b>: automatically filters standing-body horizontal obstacles
 *       that are natural foliage/clutter OR ≤ 4 blocks thick with open headroom behind them, while
 *       preserving all floors, virtual Guiding Star colliders, bedrock/barriers, and ≥ 5-block mountains.</li>
 *   <li><b>Smart Ghost Footing (zero extra keybinds)</b>: walks seamlessly across water/lava surfaces,
 *       deep pits/ravines/End void (drop ≥ 3), and shallow craters like creeper holes (drop 1–2 where
 *       ground returns to original height within 6 blocks), while letting gentle hills &amp; stairs descend
 *       naturally. Holding {@code Shift} pauses both micro-phasing and ghost footing.</li>
 * </ul>
 */
public final class SpectralMovement {
    public static final int MAX_PHASE_THICKNESS = 4;
    private static final double STANDING_HEIGHT = 1.8;
    private static final int PIT_RIM_PROBE_BLOCKS = 6;
    private static final int ABYSS_DEPTH_THRESHOLD = 3;
    private static final double[][] CARDINALS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private SpectralMovement() {}

    public static boolean isMovementActive(Player player) {
        return SpectralAuthority.has(player)
                && player.isAlive()
                && !player.isSpectator()
                && !player.isPassenger()
                && !player.isFallFlying()
                && !player.getAbilities().flying
                && !player.isShiftKeyDown();
    }

    public static List<VoxelShape> adjustColliders(Player player, Level level, AABB queryBox,
                                                   List<VoxelShape> baseShapes) {
        if (!isMovementActive(player)) {
            return baseShapes;
        }

        AABB bb = player.getBoundingBox();
        double feetY = player.getY();
        int footBlockY = Mth.floor(feetY + 0.05);

        double[] dir = resolveHorizontalDir(player, bb, queryBox);
        double ux = dir[0];
        double uz = dir[1];

        // Always use full standing height (1.8) so a block at y + 1 (1-block overhang) is never
        // misclassified as an overhead ceiling even if the player briefly crouched or crawled.
        double headTopY = feetY + Math.max(STANDING_HEIGHT, player.getBbHeight());

        boolean modified = false;
        List<VoxelShape> filtered = new ArrayList<>(baseShapes.size() + 1);
        boolean hasRealFloorSupport = false;
        boolean skippedInternalWallFloor = false;
        double surfaceY = Math.floor(feetY + 0.08);
        boolean airborne = !player.onGround();
        double stepHeight = Math.max(0.6, player.maxUpStep());

        for (VoxelShape shape : baseShapes) {
            if (shape.isEmpty()) continue;
            AABB bounds = shape.bounds();
            if (bounds.maxY <= feetY + 0.05) {
                // Option B: while airborne (e.g. sprint-jumping inside a ≤ 4-block wall), don't let
                // internal wall layers catch/lift the player into a solid wall; only land on real
                // floors or ledges whose space above is air or a light obstacle (leaves/fences/etc.).
                if (airborne && isInternalWallFloor(level, bounds, ux, uz)) {
                    skippedInternalWallFloor = true;
                    modified = true;
                    continue;
                }
                filtered.add(shape);
                if (bounds.maxY >= surfaceY - 0.08 && bounds.maxX > bb.minX && bounds.minX < bb.maxX
                        && bounds.maxZ > bb.minZ && bounds.minZ < bb.maxZ) {
                    hasRealFloorSupport = true;
                }
                continue;
            }
            if (bounds.minY >= headTopY - 0.05) {
                if (bounds.minY < headTopY + 1.4
                        && shouldPhaseOverheadShape(level, bounds, ux, uz, footBlockY)) {
                    modified = true;
                    continue;
                }
                filtered.add(shape);
                continue;
            }
            boolean alreadyInside = isActuallyInsideShape(shape, bb);
            if (!alreadyInside && isSteppableSurface(level, bounds, feetY, stepHeight, ux, uz)) {
                filtered.add(shape);
                continue;
            }
            if (shouldPhaseHorizontalShape(level, bounds, ux, uz, footBlockY, alreadyInside)) {
                modified = true;
                continue;
            }
            filtered.add(shape);
        }

        // Part B: Smart Ghost Footing across liquids, ravines/End void, and creeper craters (hills descend naturally!).
        if (!hasRealFloorSupport && !skippedInternalWallFloor
                && player.getDeltaMovement().y <= 0.12 && feetY >= surfaceY - 0.18) {
            int belowY = (int) Math.round(surfaceY) - 1;
            if (shouldProvideGhostFooting(level, bb, player.getX(), player.getZ(), belowY, ux, uz)) {
                VoxelShape ghostSlab = Shapes.create(
                        bb.minX - 0.45, surfaceY - 0.125, bb.minZ - 0.45,
                        bb.maxX + 0.45, surfaceY, bb.maxZ + 0.45);
                filtered.add(ghostSlab);
                modified = true;
            }
        }

        return modified ? filtered : baseShapes;
    }

    /**
     * Used by {@code SpectralPlayerMixin} so walking under a 1-block overhang or through a ≤ 4-block
     * obstacle keeps the player upright ({@link Pose#STANDING}) instead of forcing crawl/swimming pose.
     */
    public static boolean canStandWhilePhasing(Player player) {
        if (!isMovementActive(player)) return false;
        AABB standingBox = player.getDimensions(Pose.STANDING).makeBoundingBox(player.position()).deflate(1.0E-5);
        return areAllOverlappingBlocksPhaseable(player, standingBox);
    }

    /**
     * Used by {@code SpectralServerMovementMixin} so the server's anti-clipping check accepts valid
     * micro-phasing moves instead of rubberbanding the player back to the wall edge.
     */
    public static boolean isMoveTargetPhaseable(Player player, double targetX, double targetY, double targetZ) {
        if (!isMovementActive(player)) return false;
        AABB standingBox = player.getDimensions(Pose.STANDING)
                .makeBoundingBox(new Vec3(targetX, targetY, targetZ)).deflate(1.0E-5);
        return areAllOverlappingBlocksPhaseable(player, standingBox);
    }

    private static boolean areAllOverlappingBlocksPhaseable(Player player, AABB standingBox) {
        Level level = player.level();
        int footBlockY = Mth.floor(standingBox.minY + 0.05);
        double[] dir = resolveHorizontalDir(player, player.getBoundingBox(), standingBox);
        double ux = dir[0];
        double uz = dir[1];

        int minX = Mth.floor(standingBox.minX);
        int maxX = Mth.floor(standingBox.maxX);
        int minY = Mth.floor(standingBox.minY + 0.05);
        int maxY = Mth.floor(standingBox.maxY - 0.05);
        int minZ = Mth.floor(standingBox.minZ);
        int maxZ = Mth.floor(standingBox.maxZ);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);
                    BlockState state = level.getBlockState(cursor);
                    VoxelShape shape = state.getCollisionShape(level, cursor);
                    if (shape.isEmpty()) continue;
                    AABB worldBox = shape.bounds().move(x, y, z);
                    if (!worldBox.intersects(standingBox)) continue;
                    if (!isBlockPhaseable(level, cursor, state, ux, uz, footBlockY, true)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static double[] resolveHorizontalDir(Player player, AABB bb, AABB queryBox) {
        double moveX = 0.0;
        if (queryBox.minX < bb.minX - 1.0E-5) moveX += queryBox.minX - bb.minX;
        if (queryBox.maxX > bb.maxX + 1.0E-5) moveX += queryBox.maxX - bb.maxX;
        double moveZ = 0.0;
        if (queryBox.minZ < bb.minZ - 1.0E-5) moveZ += queryBox.minZ - bb.minZ;
        if (queryBox.maxZ > bb.maxZ + 1.0E-5) moveZ += queryBox.maxZ - bb.maxZ;
        double horizLen = Math.hypot(moveX, moveZ);
        if (horizLen < 1.0E-4) {
            Vec3 vel = player.getDeltaMovement();
            moveX = vel.x;
            moveZ = vel.z;
            horizLen = Math.hypot(moveX, moveZ);
        }
        if (horizLen >= 1.0E-4) {
            return new double[]{moveX / horizLen, moveZ / horizLen};
        }
        double yawRad = Math.toRadians(player.getYRot());
        return new double[]{-Math.sin(yawRad), Math.cos(yawRad)};
    }

    /**
     * Checks whether the player's deflated AABB actually intersects any solid sub-box of {@code shape},
     * rather than its outer merged {@link VoxelShape#bounds()}. Crucial for compound L-shaped blocks
     * like stairs, where standing on the lower 0.5 tread sits inside the 1×1×1 outer bounds without
     * intersecting the stair's solid geometry.
     */
    private static boolean isActuallyInsideShape(VoxelShape shape, AABB bb) {
        AABB deflated = bb.deflate(0.01);
        if (!deflated.intersects(shape.bounds())) {
            return false;
        }
        for (AABB part : shape.toAabbs()) {
            if (deflated.intersects(part)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Preserves natural vanilla step-up on stairs, bottom slabs, and low steps (≤ {@code maxUpStep})
     * whose space above is open (or a light obstacle / carpet), so players smoothly walk up stairs
     * and slab staircases instead of micro-phasing into them. Approaching the flat 1-block-tall back
     * face of a straight staircase still micro-phases normally.
     */
    private static boolean isSteppableSurface(Level level, AABB bounds, double feetY, double stepHeight,
                                              double ux, double uz) {
        BlockPos bPos = BlockPos.containing(
                (bounds.minX + bounds.maxX) * 0.5,
                (bounds.minY + bounds.maxY) * 0.5,
                (bounds.minZ + bounds.maxZ) * 0.5);
        BlockState state = level.getBlockState(bPos);
        if (state.isAir() || state.getCollisionShape(level, bPos).isEmpty() || isLightObstacle(state)) {
            return false;
        }
        // Must have walkable space directly above the step (air, carpet/snow ≤ 0.25, or light foliage).
        BlockPos abovePos = bPos.above();
        BlockState aboveState = level.getBlockState(abovePos);
        VoxelShape aboveShape = aboveState.getCollisionShape(level, abovePos);
        if (!aboveShape.isEmpty() && !isLightObstacle(aboveState)
                && aboveShape.max(Direction.Axis.Y) > 0.25) {
            return false;
        }

        // Case 1: Any low block / slab / full block rising ≤ stepHeight above feetY (handles slab staircases!).
        if (bounds.maxY <= feetY + stepHeight + 1.0E-4) {
            return true;
        }

        // Case 2: Upright stairs (Half.BOTTOM) have a 0.5-high front tread hidden inside a 1.0-tall compound bounds.
        if (state.getBlock() instanceof StairBlock
                && state.hasProperty(StairBlock.HALF) && state.getValue(StairBlock.HALF) == Half.BOTTOM
                && bounds.minY <= feetY + stepHeight + 0.05) {
            Direction facing = state.getValue(StairBlock.FACING);
            StairsShape stairShape = state.getValue(StairBlock.SHAPE);
            if (stairShape == StairsShape.OUTER_LEFT || stairShape == StairsShape.OUTER_RIGHT) {
                return true;
            }
            double dot = ux * facing.getStepX() + uz * facing.getStepZ();
            if (dot >= -0.25) {
                return true;
            }
            if (stairShape == StairsShape.INNER_LEFT || stairShape == StairsShape.INNER_RIGHT) {
                Direction secondary = stairShape == StairsShape.INNER_LEFT
                        ? facing.getCounterClockWise()
                        : facing.getClockWise();
                return ux * secondary.getStepX() + uz * secondary.getStepZ() >= -0.25;
            }
        }
        return false;
    }

    private static boolean shouldPhaseHorizontalShape(Level level, AABB bounds, double ux, double uz,
                                                      int footBlockY, boolean alreadyInside) {
        BlockPos bPos = BlockPos.containing(
                (bounds.minX + bounds.maxX) * 0.5,
                (bounds.minY + bounds.maxY) * 0.5,
                (bounds.minZ + bounds.maxZ) * 0.5);
        BlockState state = level.getBlockState(bPos);
        // Never filter virtual colliders (Guiding Star stairway/courtyard/coronation cage occupy air blocks).
        if (state.isAir() || state.getCollisionShape(level, bPos).isEmpty()) {
            return false;
        }
        return isBlockPhaseable(level, bPos, state, ux, uz, footBlockY, alreadyInside);
    }

    private static boolean shouldPhaseOverheadShape(Level level, AABB bounds, double ux, double uz,
                                                    int footBlockY) {
        BlockPos bPos = BlockPos.containing(
                (bounds.minX + bounds.maxX) * 0.5,
                (bounds.minY + bounds.maxY) * 0.5,
                (bounds.minZ + bounds.maxZ) * 0.5);
        BlockState state = level.getBlockState(bPos);
        // Never filter air/virtual colliders (e.g. Guiding Star / Coronation cage roof).
        if (state.isAir() || state.getCollisionShape(level, bPos).isEmpty()) {
            return false;
        }
        return isBlockPhaseable(level, bPos, state, ux, uz, footBlockY, true);
    }

    /**
     * Returns true when a block beneath an airborne player's feet is an interior layer of a
     * ≤ 4-block-thick solid wall (solid phaseable wall block directly above AND solid support
     * directly below), rather than a true floor, bridge, or step beneath air/leaves.
     */
    private static boolean isInternalWallFloor(Level level, AABB bounds, double ux, double uz) {
        BlockPos bPos = BlockPos.containing(
                (bounds.minX + bounds.maxX) * 0.5,
                (bounds.minY + bounds.maxY) * 0.5,
                (bounds.minZ + bounds.maxZ) * 0.5);
        BlockState state = level.getBlockState(bPos);
        if (state.isAir() || state.getCollisionShape(level, bPos).isEmpty()
                || state.getDestroySpeed(level, bPos) < 0.0F) {
            return false;
        }
        BlockPos abovePos = bPos.above();
        BlockState aboveState = level.getBlockState(abovePos);
        // If space above is open air, a stair tread, or a light obstacle (leaves/fences/etc.), this is a real step/ledge!
        if (aboveState.getCollisionShape(level, abovePos).isEmpty()
                || isLightObstacle(aboveState)
                || aboveState.getBlock() instanceof StairBlock) {
            return false;
        }
        // Never drop through a floating bridge or thin platform with air directly underneath.
        BlockPos belowPos = bPos.below();
        if (level.getBlockState(belowPos).getCollisionShape(level, belowPos).isEmpty()) {
            return false;
        }
        return isBlockPhaseable(level, bPos, state, ux, uz, bPos.getY(), true)
                && isBlockPhaseable(level, abovePos, aboveState, ux, uz, abovePos.getY(), true);
    }

    private static boolean isBlockPhaseable(Level level, BlockPos bPos, BlockState state,
                                            double ux, double uz, int footBlockY, boolean allowEscapeDirections) {
        if (state.getDestroySpeed(level, bPos) < 0.0F) {
            return false;
        }
        if (isLightObstacle(state)) {
            return true;
        }
        if (hasExitAlong(level, bPos, ux, uz, footBlockY)) {
            return true;
        }
        // If the player is already overlapping or checking standing pose inside a thin obstacle,
        // also check reverse & cardinal exits within 4 blocks so strafing/reversing can never get stuck!
        if (allowEscapeDirections) {
            if (hasExitAlong(level, bPos, -ux, -uz, footBlockY)) {
                return true;
            }
            for (double[] c : CARDINALS) {
                if (hasExitAlong(level, bPos, c[0], c[1], footBlockY)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasExitAlong(Level level, BlockPos bPos, double ux, double uz, int footBlockY) {
        double dom = Math.max(Math.abs(ux), Math.abs(uz));
        if (dom < 1.0E-4) return false;
        // Chebyshev normalization: every step advances at least 1 full voxel grid cell even on 45° diagonals.
        double sx = ux / dom;
        double sz = uz / dom;
        double startX = bPos.getX() + 0.5;
        double startZ = bPos.getZ() + 0.5;
        // For overhead blocks (y >= footBlockY + 2), verify the overhead block's own layer has an exit
        // within 4 blocks so solid underground cave/room ceilings are never falsely phased.
        int probeBaseY = Math.max(footBlockY, bPos.getY() - 1);
        int maxThickness = ModConfigAA.spectralMaxPhaseThickness();
        for (int step = 1; step <= maxThickness; step++) {
            BlockPos probe = BlockPos.containing(startX + sx * step, probeBaseY, startZ + sz * step);
            if (isPassableForPhase(level, probe) && isPassableForPhase(level, probe.above())) {
                return true;
            }
        }
        return false;
    }

    private static boolean shouldProvideGhostFooting(Level level, AABB bb, double cx, double cz,
                                                     int belowY, double ux, double uz) {
        // 1. Liquid surface (Water / Lava lakes): always walk cleanly atop the surface.
        if (isLiquidSurfaceUnderFeet(level, bb, belowY)) {
            return true;
        }
        if (hasSolidBlockAt(level, cx, belowY, cz)) {
            return false;
        }
        // 2. Abyss / Ravine / Deep Pit / End Outer-Island Void (drop >= 3 blocks of pure air): walk freely across!
        boolean abyss = true;
        for (int d = 0; d < ABYSS_DEPTH_THRESHOLD; d++) {
            BlockPos check = BlockPos.containing(cx, belowY - d, cz);
            if (!level.getBlockState(check).getCollisionShape(level, check).isEmpty()
                    || !level.getFluidState(check).isEmpty()) {
                abyss = false;
                break;
            }
        }
        if (abyss) {
            return true;
        }
        // 3. Shallow pit (1-2 blocks deep, e.g., creeper crater) vs gentle hill descent.
        for (int step = 1; step <= PIT_RIM_PROBE_BLOCKS; step++) {
            double px = cx + ux * step;
            double pz = cz + uz * step;
            if (hasSolidBlockAt(level, px, belowY, pz)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLiquidSurfaceUnderFeet(Level level, AABB bb, int belowY) {
        double[] xs = {bb.minX + 0.08, bb.maxX - 0.08};
        double[] zs = {bb.minZ + 0.08, bb.maxZ - 0.08};
        for (double x : xs) {
            for (double z : zs) {
                BlockPos under = BlockPos.containing(x, belowY, z);
                if (!level.getFluidState(under).isEmpty() && level.getFluidState(under.above()).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasSolidBlockAt(Level level, double x, int y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    public static boolean isLightObstacle(BlockState state) {
        return state.is(BlockTags.LEAVES)
                || state.is(BlockTags.LOGS)
                || state.is(BlockTags.FENCES)
                || state.is(BlockTags.FENCE_GATES)
                || state.is(BlockTags.WALLS)
                || state.is(Blocks.BAMBOO)
                || state.is(Blocks.CACTUS)
                || state.is(Blocks.COBWEB)
                || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.VINE)
                || state.is(Blocks.SUGAR_CANE);
    }

    private static boolean isPassableForPhase(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() || isLightObstacle(state);
    }

    /** Height of the visible seam, relative to the feet. Only used for client effects. */
    public static double phaseHeight(Player player) {
        if (!isMovementActive(player)) return 0;
        double height = 0;
        Level level = player.level();
        AABB inner = player.getBoundingBox().deflate(0.06, 0.12, 0.06);
        int minX = Mth.floor(inner.minX), maxX = Mth.floor(inner.maxX);
        int minY = Mth.floor(inner.minY) - 1, maxY = Mth.floor(inner.maxY);
        int minZ = Mth.floor(inner.minZ), maxZ = Mth.floor(inner.maxZ);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);
                    BlockState st = level.getBlockState(cursor);
                    if (st.isAir()) continue;
                    VoxelShape shape = st.getCollisionShape(level, cursor);
                    if (shape.isEmpty()) continue;
                    AABB bounds = shape.bounds().move(x, y, z);
                    if (bounds.intersects(inner)) {
                        height = Math.max(height, bounds.maxY - player.getY());
                    }
                }
            }
        }
        return Math.min(height, player.getBbHeight());
    }

    /** Client visual helper: true while the player is walking/standing atop invisible ghost footing. */
    public static boolean isGhostFootingNow(Player player) {
        if (!isMovementActive(player) || !player.onGround()) return false;
        Level level = player.level();
        AABB bb = player.getBoundingBox();
        int belowY = Mth.floor(player.getY() - 0.08);
        double[] xs = {bb.minX + 0.05, bb.maxX - 0.05};
        double[] zs = {bb.minZ + 0.05, bb.maxZ - 0.05};
        for (double x : xs) {
            for (double z : zs) {
                BlockPos pos = BlockPos.containing(x, belowY, z);
                if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }
}
