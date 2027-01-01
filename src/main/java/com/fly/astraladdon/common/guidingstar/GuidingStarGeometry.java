package com.fly.astraladdon.common.guidingstar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Deterministic voxel-aligned winding cardinal stairway and 25x25 summit Astral Courtyard,
 * reconstructed identically on server and client from {@code (origin, startFacing, pathSeed)}.
 */
public class GuidingStarGeometry {

    public static final int TOTAL_STEPS = 100;
    public static final double STEP_RISE = 0.50;
    public static final double TOTAL_RISE = TOTAL_STEPS * STEP_RISE;
    public static final double STEP_RUN = 1.00;
    public static final double WALK_HALF_WIDTH = 1.50;
    public static final double TOTAL_HALF_WIDTH = 2.50;
    public static final double LANDING_HALF = 2.50;
    public static final double GUARD_WALL_HEIGHT = 5.60;

    public static final double COURTYARD_HALF = 12.50;
    public static final double COURTYARD_THICKNESS = 1.00;
    public static final double SANCTUARY_RADIUS = 3.50;
    public static final double PILLAR_HEIGHT = 7.00;
    public static final double DOME_RADIUS = 42.0;
    public static final double DOME_STAIR_KEEP_RADIUS = DOME_RADIUS - 3.5;
    public static final double STAIR_DISSOLVE_TRAIL_DISTANCE = DOME_STAIR_KEEP_RADIUS - COURTYARD_HALF;

    private static final int[][] PILLAR_OFFSETS = {
            {9, 3}, {7, 7}, {3, 9}, {-3, 9}, {-7, 7}, {-9, 3},
            {-9, -3}, {-7, -7}, {-3, -9}, {3, -9}, {7, -7}, {9, -3}
    };
    public static final int PILLAR_COUNT = PILLAR_OFFSETS.length;

    private static final int MAX_PLAN_FLIGHTS = 12;
    private static final int MAX_CLEAR_PATH_ATTEMPTS = 48;

    private final Vec3 origin;
    private final Direction startFacing;
    private final long pathSeed;
    private final List<PathNode> nodes;
    private final Direction courtyardFacing;
    private final Vec3 archCenter;
    private final Vec3 courtyardCenter;
    private final AABB courtyardFloorBox;
    private final List<AABB> courtyardRailBoxes;
    private final List<AABB> courtyardPillarBoxes;
    private final AABB overallBounds;

    public GuidingStarGeometry(Vec3 rawOrigin, Direction startFacing, long pathSeed) {
        // Snap origin to block-center X/Z and half-block Y so every step stays voxel-aligned.
        this.origin = new Vec3(
                Math.floor(rawOrigin.x) + 0.5,
                Math.floor(rawOrigin.y * 2.0) * 0.5,
                Math.floor(rawOrigin.z) + 0.5);
        this.startFacing = startFacing.getAxis().isVertical() ? Direction.NORTH : startFacing;
        this.pathSeed = pathSeed;

        int[] decodedLengths = decodeFlightLengths(pathSeed);
        boolean[] decodedTurns = decodeFlightTurns(pathSeed);
        boolean useEncodedPlan = decodedLengths != null;

        Random rng = new Random(pathSeed ^ 0x5A17A57A2L);
        List<PathNode> built = new ArrayList<>(TOTAL_STEPS + 16);
        List<AABB> occupied2D = new ArrayList<>();

        Direction dir = this.startFacing;
        // Entry landing sits +0.5 above ground to avoid Z-fighting with terrain while remaining auto-steppable.
        double cx = this.origin.x + dir.getStepX() * 3.0;
        double cz = this.origin.z + dir.getStepZ() * 3.0;
        double topY = this.origin.y + STEP_RISE;

        AABB entryFloor = boxAround(cx, cz, this.origin.y, topY, WALK_HALF_WIDTH, 1.5, dir);
        List<AABB> entryRails = sideRailsForSegment(cx, cz, topY, 1.5, dir);
        built.add(new PathNode(0, NodeKind.ENTRY, new Vec3(cx, topY, cz), dir, dir, 0, entryFloor, entryRails));
        occupied2D.add(flatBox(cx, cz, 3.0));

        double curX = cx + dir.getStepX() * 1.5;
        double curZ = cz + dir.getStepZ() * 1.5;

        int stepsDone = 0;
        int flightIdx = 0;
        while (stepsDone < TOTAL_STEPS) {
            int remaining = TOTAL_STEPS - stepsDone;
            int flightLen;
            if (useEncodedPlan && flightIdx < decodedLengths.length) {
                flightLen = Math.min(remaining, decodedLengths[flightIdx]);
            } else if (remaining <= 13) {
                flightLen = remaining;
            } else {
                flightLen = 8 + rng.nextInt(5);
                if (remaining - flightLen < 7) {
                    flightLen = remaining / 2;
                }
            }

            for (int step = 0; step < flightLen; step++) {
                stepsDone++;
                topY = this.origin.y + STEP_RISE + stepsDone * STEP_RISE;
                double stepCenterX = curX + dir.getStepX() * 0.5;
                double stepCenterZ = curZ + dir.getStepZ() * 0.5;

                AABB floor = boxAround(stepCenterX, stepCenterZ, topY - 1.0, topY, WALK_HALF_WIDTH, 0.5, dir);
                List<AABB> rails = sideRailsForSegment(stepCenterX, stepCenterZ, topY, 0.5, dir);

                built.add(new PathNode(built.size(), NodeKind.STEP,
                        new Vec3(stepCenterX, topY, stepCenterZ), dir, dir, stepsDone, floor, rails));
                curX += dir.getStepX() * STEP_RUN;
                curZ += dir.getStepZ() * STEP_RUN;
            }
            occupied2D.add(flatFlightBox(curX - dir.getStepX() * (flightLen * STEP_RUN),
                    curZ - dir.getStepZ() * (flightLen * STEP_RUN), curX, curZ, 3.2));

            if (stepsDone < TOTAL_STEPS) {
                double landX = curX + dir.getStepX() * LANDING_HALF;
                double landZ = curZ + dir.getStepZ() * LANDING_HALF;

                Direction left = dir.getCounterClockWise();
                Direction right = dir.getClockWise();
                Direction nextDir = (useEncodedPlan && flightIdx < decodedTurns.length)
                        ? (decodedTurns[flightIdx] ? right : left)
                        : pickTurnDirection(rng, landX, landZ, left, right, occupied2D);

                AABB landFloor = new AABB(
                        landX - LANDING_HALF, topY - 1.0, landZ - LANDING_HALF,
                        landX + LANDING_HALF, topY, landZ + LANDING_HALF);
                List<AABB> landRails = landingRails(landX, landZ, topY, dir, nextDir);

                built.add(new PathNode(built.size(), NodeKind.LANDING,
                        new Vec3(landX, topY, landZ), dir, nextDir, stepsDone, landFloor, landRails));
                occupied2D.add(flatBox(landX, landZ, LANDING_HALF + 0.8));

                dir = nextDir;
                curX = landX + dir.getStepX() * LANDING_HALF;
                curZ = landZ + dir.getStepZ() * LANDING_HALF;
            }
            flightIdx++;
        }

        this.nodes = Collections.unmodifiableList(built);
        this.courtyardFacing = dir;
        double summitY = this.origin.y + STEP_RISE + TOTAL_RISE;
        this.archCenter = new Vec3(curX + dir.getStepX() * 0.5, summitY, curZ + dir.getStepZ() * 0.5);
        double courtX = curX + dir.getStepX() * COURTYARD_HALF;
        double courtZ = curZ + dir.getStepZ() * COURTYARD_HALF;
        this.courtyardCenter = new Vec3(courtX, summitY, courtZ);

        this.courtyardFloorBox = new AABB(
                courtX - COURTYARD_HALF, summitY - COURTYARD_THICKNESS, courtZ - COURTYARD_HALF,
                courtX + COURTYARD_HALF, summitY, courtZ + COURTYARD_HALF);
        this.courtyardRailBoxes = buildCourtyardRails(courtX, courtZ, summitY, dir);
        List<AABB> pillars = new ArrayList<>(PILLAR_OFFSETS.length);
        for (int i = 0; i < PILLAR_OFFSETS.length; i++) {
            Vec3 pillarBase = this.pillarBase(i);
            pillars.add(new AABB(pillarBase.x - 0.5, summitY, pillarBase.z - 0.5,
                    pillarBase.x + 0.5, summitY + PILLAR_HEIGHT, pillarBase.z + 0.5));
        }
        this.courtyardPillarBoxes = Collections.unmodifiableList(pillars);
        this.overallBounds = this.computeOverallBounds();
    }

    /**
     * Searches candidate obstacle-free paths and encodes the winning flight sequence into
     * a 64-bit {@code pathSeed} so client and server reconstruct the identical stairway.
     */
    @Nullable
    public static GuidingStarGeometry findClearPath(Level level, Vec3 rawOrigin, Direction startFacing, RandomSource rng) {
        Direction baseFacing = startFacing.getAxis().isVertical() ? Direction.NORTH : startFacing;
        Vec3 snapped = new Vec3(
                Math.floor(rawOrigin.x) + 0.5,
                Math.floor(rawOrigin.y * 2.0) * 0.5,
                Math.floor(rawOrigin.z) + 0.5);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        double entryCx = snapped.x + baseFacing.getStepX() * 3.0;
        double entryCz = snapped.z + baseFacing.getStepZ() * 3.0;
        if (hasWorldObstacleInRegion(level, cursor,
                entryCx - (baseFacing.getStepX() != 0 ? 1.5 : TOTAL_HALF_WIDTH),
                entryCz - (baseFacing.getStepZ() != 0 ? 1.5 : TOTAL_HALF_WIDTH),
                entryCx + (baseFacing.getStepX() != 0 ? 1.5 : TOTAL_HALF_WIDTH),
                entryCz + (baseFacing.getStepZ() != 0 ? 1.5 : TOTAL_HALF_WIDTH),
                Mth.floor(snapped.y), Mth.floor(snapped.y + 3.0))) {
            return null;
        }

        int[] lengths = new int[MAX_PLAN_FLIGHTS];
        boolean[] turns = new boolean[MAX_PLAN_FLIGHTS];

        for (int attempt = 0; attempt < MAX_CLEAR_PATH_ATTEMPTS; attempt++) {
            List<AABB> occupied2D = new ArrayList<>();
            occupied2D.add(flatBox(entryCx, entryCz, 3.0));
            Direction dir = baseFacing;
            double curX = entryCx + dir.getStepX() * 1.5;
            double curZ = entryCz + dir.getStepZ() * 1.5;
            double topY = snapped.y + STEP_RISE;

            int stepsDone = 0;
            int flightCount = 0;
            boolean attemptBlocked = false;

            while (stepsDone < TOTAL_STEPS && flightCount < MAX_PLAN_FLIGHTS) {
                int remaining = TOTAL_STEPS - stepsDone;
                int flightLen;
                if (remaining <= 13) {
                    flightLen = remaining;
                } else if (flightCount == MAX_PLAN_FLIGHTS - 1) {
                    flightLen = remaining;
                } else if (flightCount == 0 && attempt >= MAX_CLEAR_PATH_ATTEMPTS / 2) {
                    // Fallback retries try shorter first flights to turn earlier around nearby structures.
                    flightLen = 5 + rng.nextInt(4);
                } else {
                    flightLen = 8 + rng.nextInt(5);
                    if (remaining - flightLen < 7) {
                        flightLen = remaining / 2;
                    }
                }
                lengths[flightCount] = flightLen;

                if (countFlightWorldObstacles(level, cursor, curX, curZ, topY, dir, flightLen, true) > 0) {
                    attemptBlocked = true;
                    break;
                }

                double startX = curX;
                double startZ = curZ;
                curX += dir.getStepX() * (flightLen * STEP_RUN);
                curZ += dir.getStepZ() * (flightLen * STEP_RUN);
                stepsDone += flightLen;
                topY = snapped.y + STEP_RISE + stepsDone * STEP_RISE;
                occupied2D.add(flatFlightBox(startX, startZ, curX, curZ, 3.2));

                if (stepsDone < TOTAL_STEPS) {
                    double landX = curX + dir.getStepX() * LANDING_HALF;
                    double landZ = curZ + dir.getStepZ() * LANDING_HALF;
                    if (hasWorldObstacleInRegion(level, cursor,
                            landX - LANDING_HALF, landZ - LANDING_HALF,
                            landX + LANDING_HALF, landZ + LANDING_HALF,
                            Mth.floor(topY - 0.5), Mth.floor(topY + 3.0))) {
                        attemptBlocked = true;
                        break;
                    }

                    Direction left = dir.getCounterClockWise();
                    Direction right = dir.getClockWise();
                    int probeLen = Math.min(12, TOTAL_STEPS - stepsDone);
                    double leftScore = overlapPenalty(landX, landZ, left, occupied2D)
                            + 12.0 * countFlightWorldObstacles(level, cursor,
                                    landX + left.getStepX() * LANDING_HALF,
                                    landZ + left.getStepZ() * LANDING_HALF,
                                    topY, left, probeLen, false);
                    double rightScore = overlapPenalty(landX, landZ, right, occupied2D)
                            + 12.0 * countFlightWorldObstacles(level, cursor,
                                    landX + right.getStepX() * LANDING_HALF,
                                    landZ + right.getStepZ() * LANDING_HALF,
                                    topY, right, probeLen, false);

                    boolean chooseRight;
                    if (Math.abs(leftScore - rightScore) > 0.1) {
                        chooseRight = rightScore < leftScore;
                    } else {
                        chooseRight = rng.nextBoolean();
                    }
                    turns[flightCount] = chooseRight;
                    Direction nextDir = chooseRight ? right : left;
                    occupied2D.add(flatBox(landX, landZ, LANDING_HALF + 0.8));

                    dir = nextDir;
                    curX = landX + dir.getStepX() * LANDING_HALF;
                    curZ = landZ + dir.getStepZ() * LANDING_HALF;
                }
                flightCount++;
            }

            if (attemptBlocked || stepsDone != TOTAL_STEPS) continue;

            double summitY = snapped.y + STEP_RISE + TOTAL_RISE;
            double courtX = curX + dir.getStepX() * COURTYARD_HALF;
            double courtZ = curZ + dir.getStepZ() * COURTYARD_HALF;
            if (hasWorldObstacleInRegion(level, cursor,
                    courtX - COURTYARD_HALF, courtZ - COURTYARD_HALF,
                    courtX + COURTYARD_HALF, courtZ + COURTYARD_HALF,
                    Mth.floor(summitY - 1.0), Mth.floor(summitY + PILLAR_HEIGHT + 1.0))) {
                continue;
            }

            long encodedPlan = encodePlan(flightCount, lengths, turns);
            return new GuidingStarGeometry(snapped, baseFacing, encodedPlan);
        }
        return null;
    }

    public Vec3 origin() {
        return this.origin;
    }

    public Direction startFacing() {
        return this.startFacing;
    }

    public long pathSeed() {
        return this.pathSeed;
    }

    public List<PathNode> nodes() {
        return this.nodes;
    }

    public int nodeCount() {
        return this.nodes.size();
    }

    public Direction courtyardFacing() {
        return this.courtyardFacing;
    }

    public Vec3 archCenter() {
        return this.archCenter;
    }

    public Vec3 courtyardCenter() {
        return this.courtyardCenter;
    }

    public Vec3 domeCenter() {
        return this.courtyardCenter.add(0.0, 2.0, 0.0);
    }

    public double summitY() {
        return this.origin.y + STEP_RISE + TOTAL_RISE;
    }

    public AABB courtyardFloorBox() {
        return this.courtyardFloorBox;
    }

    public AABB overallBounds() {
        return this.overallBounds;
    }

    /** Signed distance past the courtyard archway along {@link #courtyardFacing}. */
    public double pastArch(Vec3 pos) {
        return (pos.x - this.archCenter.x) * this.courtyardFacing.getStepX()
                + (pos.z - this.archCenter.z) * this.courtyardFacing.getStepZ();
    }

    public int computeMinActiveNode(int farthestPlayerNode, boolean clipToCourtyardDome) {
        int minActive = 0;
        if (farthestPlayerNode >= 0) {
            int clamped = Math.min(farthestPlayerNode, this.nodes.size() - 1);
            Vec3 anchor = this.nodes.get(clamped).center();
            double maxTrailSqr = STAIR_DISSOLVE_TRAIL_DISTANCE * STAIR_DISSOLVE_TRAIL_DISTANCE;
            for (int i = clamped - 3; i >= 0; i--) {
                if (this.nodes.get(i).center().distanceToSqr(anchor) > maxTrailSqr) {
                    minActive = i + 1;
                    break;
                }
            }
        }
        if (clipToCourtyardDome) {
            Vec3 dome = this.domeCenter();
            double domeKeepSqr = DOME_STAIR_KEEP_RADIUS * DOME_STAIR_KEEP_RADIUS;
            for (int i = this.nodes.size() - 1; i >= minActive; i--) {
                if (this.nodes.get(i).center().distanceToSqr(dome) > domeKeepSqr) {
                    minActive = i + 1;
                    break;
                }
            }
        }
        return Math.min(minActive, Math.max(0, this.nodes.size() - 1));
    }

    public Vec3 pillarBase(int index) {
        int[] offset = PILLAR_OFFSETS[Math.floorMod(index, PILLAR_OFFSETS.length)];
        double fx = this.courtyardFacing.getStepX();
        double fz = this.courtyardFacing.getStepZ();
        double rx = -fz;
        double rz = fx;
        return new Vec3(
                this.courtyardCenter.x + fx * offset[0] + rx * offset[1],
                this.summitY(),
                this.courtyardCenter.z + fz * offset[0] + rz * offset[1]);
    }

    public int nearestUnlockedNode(Vec3 pos, int minActiveNode, int maxUnlockedNode) {
        int start = Math.max(0, minActiveNode);
        int limit = Math.min(maxUnlockedNode, this.nodes.size() - 1);
        int bestIdx = -1;
        double bestDistSq = 18.0;
        for (int i = start; i <= limit; i++) {
            PathNode node = this.nodes.get(i);
            double dx = pos.x - node.center.x;
            double dy = (pos.y - node.center.y) * 1.4;
            double dz = pos.z - node.center.z;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    public boolean isInCourtyard(Vec3 pos) {
        return Math.abs(pos.x - this.courtyardCenter.x) <= COURTYARD_HALF + 0.5
                && Math.abs(pos.z - this.courtyardCenter.z) <= COURTYARD_HALF + 0.5
                && pos.y >= this.summitY() - 1.4 && pos.y <= this.summitY() + 10.0;
    }

    public boolean isCleanlyInsideCourtyard(Vec3 pos) {
        return this.isInCourtyard(pos) && this.pastArch(pos) >= 1.20;
    }

    public AABB frontFrontierBox(int nodeIdx) {
        PathNode node = this.nodes.get(Mth.clamp(nodeIdx, 0, this.nodes.size() - 1));
        AABB floor = node.floorBox;
        double y0 = floor.maxY - 0.25;
        double y1 = floor.maxY + GUARD_WALL_HEIGHT;
        double thick = 0.36;
        return switch (node.outDir) {
            case EAST -> new AABB(floor.maxX, y0, floor.minZ - 0.5, floor.maxX + thick, y1, floor.maxZ + 0.5);
            case WEST -> new AABB(floor.minX - thick, y0, floor.minZ - 0.5, floor.minX, y1, floor.maxZ + 0.5);
            case SOUTH -> new AABB(floor.minX - 0.5, y0, floor.maxZ, floor.maxX + 0.5, y1, floor.maxZ + thick);
            default -> new AABB(floor.minX - 0.5, y0, floor.minZ - thick, floor.maxX + 0.5, y1, floor.minZ);
        };
    }

    public AABB courtyardEntranceSealBox() {
        double y0 = this.summitY() - 0.25;
        double y1 = this.summitY() + GUARD_WALL_HEIGHT + 0.4;
        double span = WALK_HALF_WIDTH + 0.3;
        double thick = 0.22;
        if (this.courtyardFacing.getStepX() != 0) {
            return new AABB(this.archCenter.x - thick, y0, this.archCenter.z - span,
                    this.archCenter.x + thick, y1, this.archCenter.z + span);
        }
        return new AABB(this.archCenter.x - span, y0, this.archCenter.z - thick,
                this.archCenter.x + span, y1, this.archCenter.z + thick);
    }

    public boolean isNearUnlockedPath(Vec3 pos, int minActiveNode, int maxUnlockedNode, double margin) {
        if (this.isInCourtyard(pos)) return true;
        int start = Math.max(0, minActiveNode);
        int limit = Math.min(maxUnlockedNode, this.nodes.size() - 1);
        double maxSq = margin * margin;
        for (int i = start; i <= limit; i++) {
            if (this.nodes.get(i).center.distanceToSqr(pos) <= maxSq) {
                return true;
            }
        }
        return start == 0 && this.origin.distanceToSqr(pos) <= maxSq;
    }

    public float climbProgress(Vec3 pos) {
        return (float) Mth.clamp((pos.y - this.origin.y) / TOTAL_RISE, 0.0, 1.0);
    }

    public void collectColliders(AABB query, int minActiveNode, int maxUnlockedNode,
                                 boolean courtyardUnlocked, boolean sealCourtyardEntrance,
                                 List<VoxelShape> out) {
        if (!this.overallBounds.intersects(query)) return;

        int start = Math.max(0, minActiveNode);
        int limit = Math.min(maxUnlockedNode, this.nodes.size() - 1);
        for (int i = start; i <= limit; i++) {
            PathNode node = this.nodes.get(i);
            if (node.floorBox.intersects(query)) {
                out.add(Shapes.create(node.floorBox));
            }
            for (AABB rail : node.railBoxes) {
                // Keep 1-block balustrades to prevent slips while allowing players to jump over and exit.
                if (rail.intersects(query)) {
                    out.add(Shapes.create(rail));
                }
            }
        }

        if (!courtyardUnlocked && limit >= start) {
            AABB frontGuard = this.frontFrontierBox(limit);
            if (frontGuard.intersects(query)) {
                out.add(Shapes.create(frontGuard));
            }
        }

        if (courtyardUnlocked) {
            if (this.courtyardFloorBox.intersects(query)) {
                out.add(Shapes.create(this.courtyardFloorBox));
            }
            for (AABB rail : this.courtyardRailBoxes) {
                AABB tallGuard = new AABB(rail.minX, rail.minY, rail.minZ,
                        rail.maxX, rail.minY + GUARD_WALL_HEIGHT, rail.maxZ);
                if (tallGuard.intersects(query)) {
                    out.add(Shapes.create(tallGuard));
                }
            }
            for (AABB pillar : this.courtyardPillarBoxes) {
                if (pillar.intersects(query)) {
                    out.add(Shapes.create(pillar));
                }
            }
            if (sealCourtyardEntrance) {
                AABB archSeal = this.courtyardEntranceSealBox();
                if (archSeal.intersects(query)) {
                    out.add(Shapes.create(archSeal));
                }
            }
        }
    }

    private AABB computeOverallBounds() {
        double minX = this.courtyardFloorBox.minX - 2.0;
        double minY = this.origin.y - 3.0;
        double minZ = this.courtyardFloorBox.minZ - 2.0;
        double maxX = this.courtyardFloorBox.maxX + 2.0;
        double maxY = this.origin.y + TOTAL_RISE + PILLAR_HEIGHT + 4.0;
        double maxZ = this.courtyardFloorBox.maxZ + 2.0;
        for (PathNode node : this.nodes) {
            minX = Math.min(minX, node.floorBox.minX - 2.0);
            minZ = Math.min(minZ, node.floorBox.minZ - 2.0);
            maxX = Math.max(maxX, node.floorBox.maxX + 2.0);
            maxZ = Math.max(maxZ, node.floorBox.maxZ + 2.0);
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static int countFlightWorldObstacles(Level level, BlockPos.MutableBlockPos cursor,
                                                 double startX, double startZ, double baseY,
                                                 Direction dir, int steps, boolean stopAtFirst) {
        int hits = 0;
        double rx = -dir.getStepZ();
        double rz = dir.getStepX();
        for (int step = 1; step <= steps; step++) {
            double scx = startX + dir.getStepX() * (step - 0.5);
            double scz = startZ + dir.getStepZ() * (step - 0.5);
            double stepTopY = baseY + step * STEP_RISE;
            int minY = Mth.floor(stepTopY - 0.5);
            int maxY = Mth.floor(stepTopY + 3.0);
            for (int side = -2; side <= 2; side++) {
                int bx = Mth.floor(scx + rx * side);
                int bz = Mth.floor(scz + rz * side);
                for (int by = minY; by <= maxY; by++) {
                    cursor.set(bx, by, bz);
                    if (isWorldObstacle(level, cursor)) {
                        hits++;
                        if (stopAtFirst) return hits;
                    }
                }
            }
        }
        return hits;
    }

    private static boolean hasWorldObstacleInRegion(Level level, BlockPos.MutableBlockPos cursor,
                                                    double minX, double minZ, double maxX, double maxZ,
                                                    int minY, int maxY) {
        int bx0 = Mth.floor(minX + 0.05);
        int bx1 = Mth.floor(maxX - 0.05);
        int bz0 = Mth.floor(minZ + 0.05);
        int bz1 = Mth.floor(maxZ - 0.05);
        for (int bx = bx0; bx <= bx1; bx++) {
            for (int bz = bz0; bz <= bz1; bz++) {
                for (int by = minY; by <= maxY; by++) {
                    cursor.set(bx, by, bz);
                    if (isWorldObstacle(level, cursor)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isWorldObstacle(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.canBeReplaced()) {
            return !state.getFluidState().isEmpty();
        }
        return !state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty();
    }

    private static long encodePlan(int flightCount, int[] lengths, boolean[] turns) {
        long bits = flightCount & 0xFL;
        for (int i = 0; i < flightCount; i++) {
            long entry = (lengths[i] & 0xFL) | (turns[i] ? 16L : 0L);
            bits |= (entry << (4 + i * 5));
        }
        return bits;
    }

    @Nullable
    private static int[] decodeFlightLengths(long plan) {
        int count = (int) (plan & 0xFL);
        if (count < 1 || count > MAX_PLAN_FLIGHTS) return null;
        int[] lengths = new int[count];
        int sum = 0;
        for (int i = 0; i < count; i++) {
            int len = (int) ((plan >>> (4 + i * 5)) & 0xFL);
            if (len < 1) return null;
            lengths[i] = len;
            sum += len;
        }
        return sum == TOTAL_STEPS ? lengths : null;
    }

    private static boolean[] decodeFlightTurns(long plan) {
        int count = Math.min(MAX_PLAN_FLIGHTS, (int) (plan & 0xFL));
        boolean[] turns = new boolean[Math.max(0, count)];
        for (int i = 0; i < turns.length; i++) {
            turns[i] = (((plan >>> (4 + i * 5)) >>> 4) & 1L) != 0L;
        }
        return turns;
    }

    private static Direction pickTurnDirection(Random rng, double landX, double landZ,
                                               Direction left, Direction right, List<AABB> occupied2D) {
        double leftScore = overlapPenalty(landX, landZ, left, occupied2D);
        double rightScore = overlapPenalty(landX, landZ, right, occupied2D);
        if (Math.abs(leftScore - rightScore) > 0.1) {
            return leftScore < rightScore ? left : right;
        }
        return rng.nextBoolean() ? left : right;
    }

    private static double overlapPenalty(double lx, double lz, Direction candidate, List<AABB> occupied) {
        double endX = lx + candidate.getStepX() * 16.0;
        double endZ = lz + candidate.getStepZ() * 16.0;
        AABB probe = flatFlightBox(lx + candidate.getStepX() * 3.5, lz + candidate.getStepZ() * 3.5,
                endX, endZ, 3.5);
        double penalty = 0.0;
        for (AABB box : occupied) {
            if (box.intersects(probe)) {
                penalty += 10.0;
            }
        }
        return penalty;
    }

    private static AABB boxAround(double cx, double cz, double y0, double y1,
                                  double halfWidth, double halfLength, Direction dir) {
        double hx = dir.getStepX() != 0 ? halfLength : halfWidth;
        double hz = dir.getStepZ() != 0 ? halfLength : halfWidth;
        return new AABB(cx - hx, y0, cz - hz, cx + hx, y1, cz + hz);
    }

    private static List<AABB> sideRailsForSegment(double cx, double cz, double topY, double halfLength, Direction dir) {
        double rx = -dir.getStepZ();
        double rz = dir.getStepX();
        List<AABB> rails = new ArrayList<>(2);
        for (int side : new int[]{-1, 1}) {
            double px = cx + rx * (side * 2.0);
            double pz = cz + rz * (side * 2.0);
            rails.add(boxAround(px, pz, topY, topY + 1.0, 0.5, halfLength, dir));
        }
        return rails;
    }

    private static List<AABB> landingRails(double lx, double lz, double topY, Direction inDir, Direction outDir) {
        Direction openEntry = inDir.getOpposite();
        Direction openExit = outDir;
        List<AABB> rails = new ArrayList<>(3);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (side == openEntry || side == openExit) continue;
            double px = lx + side.getStepX() * 2.0;
            double pz = lz + side.getStepZ() * 2.0;
            Direction along = side.getClockWise();
            rails.add(boxAround(px, pz, topY, topY + 1.0, 0.5, LANDING_HALF, along));
        }
        double innerX = lx + (openEntry.getStepX() + openExit.getStepX()) * 2.0;
        double innerZ = lz + (openEntry.getStepZ() + openExit.getStepZ()) * 2.0;
        rails.add(new AABB(innerX - 0.5, topY, innerZ - 0.5, innerX + 0.5, topY + 2.0, innerZ + 0.5));
        return rails;
    }

    private static List<AABB> buildCourtyardRails(double cx, double cz, double topY, Direction entranceDir) {
        Direction entranceSide = entranceDir.getOpposite();
        List<AABB> rails = new ArrayList<>(5);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            double edgeOffset = COURTYARD_HALF - 0.5;
            Direction along = side.getClockWise();
            if (side != entranceSide) {
                double px = cx + side.getStepX() * edgeOffset;
                double pz = cz + side.getStepZ() * edgeOffset;
                rails.add(boxAround(px, pz, topY, topY + 1.5, 0.5, COURTYARD_HALF, along));
            } else {
                double wingLen = (COURTYARD_HALF - WALK_HALF_WIDTH) * 0.5;
                double wingCenterOffset = WALK_HALF_WIDTH + wingLen;
                for (int sign : new int[]{-1, 1}) {
                    double px = cx + side.getStepX() * edgeOffset + along.getStepX() * (sign * wingCenterOffset);
                    double pz = cz + side.getStepZ() * edgeOffset + along.getStepZ() * (sign * wingCenterOffset);
                    rails.add(boxAround(px, pz, topY, topY + 1.5, 0.5, wingLen, along));
                }
            }
        }
        return rails;
    }

    private static AABB flatBox(double x, double z, double half) {
        return new AABB(x - half, 0.0, z - half, x + half, 1.0, z + half);
    }

    private static AABB flatFlightBox(double x0, double z0, double x1, double z1, double pad) {
        return new AABB(
                Math.min(x0, x1) - pad, 0.0, Math.min(z0, z1) - pad,
                Math.max(x0, x1) + pad, 1.0, Math.max(z0, z1) + pad);
    }

    public enum NodeKind {

        ENTRY,
        STEP,
        LANDING
    }

    public record PathNode(
            int index,
            NodeKind kind,
            Vec3 center,
            Direction inDir,
            Direction outDir,
            int stepNumber,
            AABB floorBox,
            List<AABB> railBoxes) {

        public Vec3 guidingHoverPos() {
            return this.center.add(0.0, 1.90, 0.0);
        }
    }
}
