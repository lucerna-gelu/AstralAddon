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
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Deterministic 1.0-block / 0.5-slab voxel-aligned 50-block-high winding cardinal (N/S/E/W) stairway
 * and 25x25 summit Astral Courtyard, reconstructed identically on server and client from
 * {@code (origin, startFacing, pathSeed)}.
 */
public final class GuidingStarGeometry {
    public static final int TOTAL_STEPS = 100;
    public static final double STEP_RISE = 0.50;
    public static final double TOTAL_RISE = TOTAL_STEPS * STEP_RISE; // 50.0 blocks
    public static final double STEP_RUN = 1.00;
    public static final double WALK_HALF_WIDTH = 1.50;  // 3 walkable blocks (-1, 0, +1)
    public static final double TOTAL_HALF_WIDTH = 2.50; // 5 blocks including left/right balustrades (-2, +2)
    public static final double LANDING_HALF = 2.50;     // 5x5 blocks
    public static final double GUARD_WALL_HEIGHT = 5.60;

    public static final double COURTYARD_HALF = 12.50;  // 25x25 blocks (-12 .. +12)
    public static final double COURTYARD_THICKNESS = 1.00;
    public static final double SANCTUARY_RADIUS = 3.50; // Central 7x7 starlight meadow
    public static final double PILLAR_HEIGHT = 7.00;
    public static final double DOME_RADIUS = 42.0;
    /** Outer radius from domeCenter within which stairway steps remain intact inside the Astral Cosmos Dome. */
    public static final double DOME_STAIR_KEEP_RADIUS = DOME_RADIUS - 3.5;
    /** Distance behind the player's farthest climb at which passed steps dissolve into starlight (matches dome wrap). */
    public static final double STAIR_DISSOLVE_TRAIL_DISTANCE = DOME_STAIR_KEEP_RADIUS - COURTYARD_HALF;

    // Spacious symmetric dodecagon (radius ~9.5-9.9, 4.5-6.0 blocks between pillars) with 6-block clear entrance corridor.
    private static final int[][] PILLAR_OFFSETS = {
            {9, 3}, {7, 7}, {3, 9}, {-3, 9}, {-7, 7}, {-9, 3},
            {-9, -3}, {-7, -7}, {-3, -9}, {3, -9}, {7, -7}, {9, -3}
    };
    public static final int PILLAR_COUNT = PILLAR_OFFSETS.length;

    public enum NodeKind {
        ENTRY,
        STEP,
        LANDING
    }

    public record PathNode(
            int index,
            NodeKind kind,
            Vec3 center,          // exact block-center X/Z and top-surface Y (0.5-aligned)
            Direction inDir,
            Direction outDir,
            int stepNumber,       // 0 at entry, 1..100 along climb
            AABB floorBox,
            List<AABB> railBoxes) {
        public Vec3 guidingHoverPos() {
            return center.add(0, 1.90, 0);
        }
    }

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

    private static final int MAX_PLAN_FLIGHTS = 12;
    private static final int MAX_CLEAR_PATH_ATTEMPTS = 48;

    public GuidingStarGeometry(Vec3 rawOrigin, Direction startFacing, long pathSeed) {
        // Snap origin strictly to integer block center X/Z and 0.5-block Y so EVERY voxel is integer-aligned!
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
        // Entry landing sits +0.5 blocks above ground so its top surface NEVER Z-fights with grass/stone blocks!
        // (0.5 <= player auto-step height 0.6, so stepping onto Node 0 is effortless.)
        double cx = origin.x + dir.getStepX() * 3.0;
        double cz = origin.z + dir.getStepZ() * 3.0;
        double topY = origin.y + STEP_RISE;

        AABB entryFloor = boxAround(cx, cz, origin.y, topY, WALK_HALF_WIDTH, 1.5, dir);
        List<AABB> entryRails = sideRailsForSegment(cx, cz, topY, 1.5, dir);
        built.add(new PathNode(0, NodeKind.ENTRY, new Vec3(cx, topY, cz), dir, dir, 0, entryFloor, entryRails));
        occupied2D.add(flatBox(cx, cz, 3.0));

        // Cursor sits at the exact integer far edge of the entry landing (e.g. X.0 / Z.0!)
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
                flightLen = 8 + rng.nextInt(5); // 8..12 steps per cardinal flight
                if (remaining - flightLen < 7) {
                    flightLen = remaining / 2;
                }
            }

            // Build `flightLen` exact 1.0-block steps along `dir`
            for (int s = 0; s < flightLen; s++) {
                stepsDone++;
                topY = origin.y + STEP_RISE + stepsDone * STEP_RISE;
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
                // Exact 5x5 integer square Corner Landing + 90-degree cardinal turn (N/S/E/W)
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
        double summitY = origin.y + STEP_RISE + TOTAL_RISE;
        // Courtyard begins immediately at the integer far edge of Step 100 (`curX, curZ`);
        // center sits 8.5 blocks past `curX/Z` -> exact integer block center!
        this.archCenter = new Vec3(curX + dir.getStepX() * 0.5, summitY, curZ + dir.getStepZ() * 0.5);
        double courtX = curX + dir.getStepX() * COURTYARD_HALF;
        double courtZ = curZ + dir.getStepZ() * COURTYARD_HALF;
        this.courtyardCenter = new Vec3(courtX, summitY, courtZ);

        this.courtyardFloorBox = new AABB(
                courtX - COURTYARD_HALF, summitY - COURTYARD_THICKNESS, courtZ - COURTYARD_HALF,
                courtX + COURTYARD_HALF, summitY, courtZ + COURTYARD_HALF);
        this.courtyardRailBoxes = buildCourtyardRails(courtX, courtZ, summitY, dir);
        List<AABB> pillars = new ArrayList<>(PILLAR_OFFSETS.length);
        for (int k = 0; k < PILLAR_OFFSETS.length; k++) {
            Vec3 pb = pillarBase(k);
            pillars.add(new AABB(pb.x - 0.5, summitY, pb.z - 0.5,
                    pb.x + 0.5, summitY + PILLAR_HEIGHT, pb.z + 0.5));
        }
        this.courtyardPillarBoxes = Collections.unmodifiableList(pillars);
        this.overallBounds = computeOverallBounds();
    }

    /**
     * Searches up to {@value #MAX_CLEAR_PATH_ATTEMPTS} obstacle-aware candidate paths on the server:
     * at every 90-degree corner landing it scores left vs right against both self-overlap and existing
     * world blocks/buildings, then verifies full stairway & 17x17 courtyard clearance.
     * Encodes the winning flight sequence into a 64-bit {@code pathSeed} so Client and Server build
     * the exact same obstacle-free path without changing packet format!
     * Returns {@code null} if no completely unobstructed path exists around the player.
     */
    @Nullable
    public static GuidingStarGeometry findClearPath(Level level, Vec3 rawOrigin, Direction startFacing, RandomSource rng) {
        Direction baseFacing = startFacing.getAxis().isVertical() ? Direction.NORTH : startFacing;
        Vec3 snapped = new Vec3(
                Math.floor(rawOrigin.x) + 0.5,
                Math.floor(rawOrigin.y * 2.0) * 0.5,
                Math.floor(rawOrigin.z) + 0.5);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        // Quick reject if the entry landing directly ahead of the player is already blocked by a building/hill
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
                    // Fallback half of retries: try shorter first flights (5..8) to turn earlier around nearby buildings!
                    flightLen = 5 + rng.nextInt(4);
                } else {
                    flightLen = 8 + rng.nextInt(5); // 8..12
                    if (remaining - flightLen < 7) {
                        flightLen = remaining / 2;
                    }
                }
                lengths[flightCount] = flightLen;

                // Verify this flight has zero world obstacles along its ascending corridor
                if (countFlightWorldObstacles(level, cursor, curX, curZ, topY, dir, flightLen, true) > 0) {
                    attemptBlocked = true;
                    break;
                }

                double startX = curX, startZ = curZ;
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

            // Verify summit 17x17 Astral Courtyard (floor through tall pillars & archway) is completely clear!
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

    private static int countFlightWorldObstacles(Level level, BlockPos.MutableBlockPos cursor,
                                                 double startX, double startZ, double baseY,
                                                 Direction dir, int steps, boolean stopAtFirst) {
        int hits = 0;
        double rx = -dir.getStepZ();
        double rz = dir.getStepX();
        for (int s = 1; s <= steps; s++) {
            double scx = startX + dir.getStepX() * (s - 0.5);
            double scz = startZ + dir.getStepZ() * (s - 0.5);
            double stepTopY = baseY + s * STEP_RISE;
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

    /** Treats solid/collidable world blocks & fluids as obstacles while ignoring air, tall grass, flowers, and snow layers. */
    private static boolean isWorldObstacle(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.canBeReplaced()) {
            return !state.getFluidState().isEmpty();
        }
        return !state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty();
    }

    private static long encodePlan(int flightCount, int[] lengths, boolean[] turns) {
        long bits = (long) (flightCount & 0xF);
        for (int i = 0; i < flightCount; i++) {
            long entry = ((long) (lengths[i] & 0xF)) | (turns[i] ? 16L : 0L);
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

    /** Exact 1.0-block-wide balustrade walls at side = -2 and side = +2 (centers at ±2.0 blocks from stair axis!). */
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
            // Exact outer 1-block rim of the 5x5 landing (center offset = 2.0 blocks)
            double px = lx + side.getStepX() * 2.0;
            double pz = lz + side.getStepZ() * 2.0;
            Direction along = side.getClockWise();
            rails.add(boxAround(px, pz, topY, topY + 1.0, 0.5, LANDING_HALF, along));
        }
        // Solid 1x1 inner-corner pillar block joining the incoming & outgoing inner balustrades cleanly!
        double innerX = lx + (openEntry.getStepX() + openExit.getStepX()) * 2.0;
        double innerZ = lz + (openEntry.getStepZ() + openExit.getStepZ()) * 2.0;
        rails.add(new AABB(innerX - 0.5, topY, innerZ - 0.5, innerX + 0.5, topY + 2.0, innerZ + 0.5));
        return rails;
    }

    private static List<AABB> buildCourtyardRails(double cx, double cz, double topY, Direction entranceDir) {
        Direction entranceSide = entranceDir.getOpposite();
        List<AABB> rails = new ArrayList<>(5);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            // Exact outer 1-block perimeter ring (`|gx| == 8` or `|gz| == 8`, center offset = 8.0)
            double edgeOff = COURTYARD_HALF - 0.5; // 8.0
            Direction along = side.getClockWise();
            if (side != entranceSide) {
                double px = cx + side.getStepX() * edgeOff;
                double pz = cz + side.getStepZ() * edgeOff;
                rails.add(boxAround(px, pz, topY, topY + 1.5, 0.5, COURTYARD_HALF, along));
            } else {
                // Entrance wall with exact 3-block open central doorway (-1, 0, +1 -> ±1.5)
                double wingLen = (COURTYARD_HALF - WALK_HALF_WIDTH) * 0.5; // 3.5 blocks (7 blocks on each wing? 8.5-1.5=7 -> half=3.5)
                double wingCenterOff = WALK_HALF_WIDTH + wingLen;         // 5.0
                for (int sign : new int[]{-1, 1}) {
                    double px = cx + side.getStepX() * edgeOff + along.getStepX() * (sign * wingCenterOff);
                    double pz = cz + side.getStepZ() * edgeOff + along.getStepZ() * (sign * wingCenterOff);
                    rails.add(boxAround(px, pz, topY, topY + 1.5, 0.5, wingLen, along));
                }
            }
        }
        return rails;
    }

    private AABB computeOverallBounds() {
        double minX = courtyardFloorBox.minX - 2, minY = origin.y - 3, minZ = courtyardFloorBox.minZ - 2;
        double maxX = courtyardFloorBox.maxX + 2, maxY = origin.y + TOTAL_RISE + PILLAR_HEIGHT + 4, maxZ = courtyardFloorBox.maxZ + 2;
        for (PathNode n : nodes) {
            minX = Math.min(minX, n.floorBox.minX - 2.0);
            minZ = Math.min(minZ, n.floorBox.minZ - 2.0);
            maxX = Math.max(maxX, n.floorBox.maxX + 2.0);
            maxZ = Math.max(maxZ, n.floorBox.maxZ + 2.0);
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static AABB flatBox(double x, double z, double half) {
        return new AABB(x - half, 0, z - half, x + half, 1, z + half);
    }

    private static AABB flatFlightBox(double x0, double z0, double x1, double z1, double pad) {
        return new AABB(
                Math.min(x0, x1) - pad, 0, Math.min(z0, z1) - pad,
                Math.max(x0, x1) + pad, 1, Math.max(z0, z1) + pad);
    }

    public Vec3 origin() { return origin; }
    public Direction startFacing() { return startFacing; }
    public long pathSeed() { return pathSeed; }
    public List<PathNode> nodes() { return nodes; }
    public int nodeCount() { return nodes.size(); }
    public Direction courtyardFacing() { return courtyardFacing; }
    public Vec3 archCenter() { return archCenter; }
    public Vec3 courtyardCenter() { return courtyardCenter; }
    public Vec3 domeCenter() { return courtyardCenter.add(0, 2.0, 0); }
    public double summitY() { return origin.y + STEP_RISE + TOTAL_RISE; }
    public AABB courtyardFloorBox() { return courtyardFloorBox; }
    public AABB overallBounds() { return overallBounds; }

    /** Signed distance past the courtyard archway along {@link #courtyardFacing} (&gt; 0 inside courtyard, &lt; 0 on stairs). */
    public double pastArch(Vec3 pos) {
        return (pos.x - archCenter.x) * courtyardFacing.getStepX()
                + (pos.z - archCenter.z) * courtyardFacing.getStepZ();
    }

    /**
     * Computes the first stairway node index that should remain intact behind {@code farthestPlayerNode}.
     * Trailing nodes beyond {@link #STAIR_DISSOLVE_TRAIL_DISTANCE} dissolve into starlight, and once the
     * courtyard is unlocked/entered every node outside {@link #DOME_STAIR_KEEP_RADIUS} of the dome center
     * is also guaranteed dissolved so zero steps remain outside the black cosmos sphere.
     */
    public int computeMinActiveNode(int farthestPlayerNode, boolean clipToCourtyardDome) {
        int minActive = 0;
        if (farthestPlayerNode >= 0) {
            int clamped = Math.min(farthestPlayerNode, nodes.size() - 1);
            Vec3 anchor = nodes.get(clamped).center();
            double maxTrailSqr = STAIR_DISSOLVE_TRAIL_DISTANCE * STAIR_DISSOLVE_TRAIL_DISTANCE;
            for (int i = clamped - 3; i >= 0; i--) {
                if (nodes.get(i).center().distanceToSqr(anchor) > maxTrailSqr) {
                    minActive = i + 1;
                    break;
                }
            }
        }
        if (clipToCourtyardDome) {
            Vec3 dome = domeCenter();
            double domeKeepSqr = DOME_STAIR_KEEP_RADIUS * DOME_STAIR_KEEP_RADIUS;
            for (int i = nodes.size() - 1; i >= minActive; i--) {
                if (nodes.get(i).center().distanceToSqr(dome) > domeKeepSqr) {
                    minActive = i + 1;
                    break;
                }
            }
        }
        return Math.min(minActive, Math.max(0, nodes.size() - 1));
    }

    /** Exact integer block center for each of the twelve Courtyard Relic Colonade Pillars. */
    public Vec3 pillarBase(int index) {
        int[] off = PILLAR_OFFSETS[Math.floorMod(index, PILLAR_OFFSETS.length)];
        double fx = courtyardFacing.getStepX();
        double fz = courtyardFacing.getStepZ();
        double rx = -fz;
        double rz = fx;
        return new Vec3(
                courtyardCenter.x + fx * off[0] + rx * off[1],
                summitY(),
                courtyardCenter.z + fz * off[0] + rz * off[1]);
    }

    public int nearestUnlockedNode(Vec3 pos, int minActiveNode, int maxUnlockedNode) {
        int start = Math.max(0, minActiveNode);
        int limit = Math.min(maxUnlockedNode, nodes.size() - 1);
        int bestIdx = -1;
        double bestDistSq = 18.0;
        for (int i = start; i <= limit; i++) {
            PathNode n = nodes.get(i);
            double dx = pos.x - n.center.x;
            double dy = (pos.y - n.center.y) * 1.4;
            double dz = pos.z - n.center.z;
            double dSq = dx * dx + dy * dy + dz * dz;
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    public boolean isInCourtyard(Vec3 pos) {
        return Math.abs(pos.x - courtyardCenter.x) <= COURTYARD_HALF + 0.5
                && Math.abs(pos.z - courtyardCenter.z) <= COURTYARD_HALF + 0.5
                && pos.y >= summitY() - 1.4 && pos.y <= summitY() + 10.0;
    }

    public boolean isCleanlyInsideCourtyard(Vec3 pos) {
        return isInCourtyard(pos) && pastArch(pos) >= 1.20;
    }

    public AABB frontFrontierBox(int nodeIdx) {
        PathNode node = nodes.get(Mth.clamp(nodeIdx, 0, nodes.size() - 1));
        AABB f = node.floorBox;
        double y0 = f.maxY - 0.25;
        double y1 = f.maxY + GUARD_WALL_HEIGHT;
        double thick = 0.36;
        return switch (node.outDir) {
            case EAST -> new AABB(f.maxX, y0, f.minZ - 0.5, f.maxX + thick, y1, f.maxZ + 0.5);
            case WEST -> new AABB(f.minX - thick, y0, f.minZ - 0.5, f.minX, y1, f.maxZ + 0.5);
            case SOUTH -> new AABB(f.minX - 0.5, y0, f.maxZ, f.maxX + 0.5, y1, f.maxZ + thick);
            default -> new AABB(f.minX - 0.5, y0, f.minZ - thick, f.maxX + 0.5, y1, f.minZ);
        };
    }

    public AABB courtyardEntranceSealBox() {
        double y0 = summitY() - 0.25;
        double y1 = summitY() + GUARD_WALL_HEIGHT + 0.4;
        double span = WALK_HALF_WIDTH + 0.3;
        double thick = 0.22;
        if (courtyardFacing.getStepX() != 0) {
            return new AABB(archCenter.x - thick, y0, archCenter.z - span,
                    archCenter.x + thick, y1, archCenter.z + span);
        }
        return new AABB(archCenter.x - span, y0, archCenter.z - thick,
                archCenter.x + span, y1, archCenter.z + thick);
    }

    public boolean isNearUnlockedPath(Vec3 pos, int minActiveNode, int maxUnlockedNode, double margin) {
        if (isInCourtyard(pos)) return true;
        int start = Math.max(0, minActiveNode);
        int limit = Math.min(maxUnlockedNode, nodes.size() - 1);
        double maxSq = margin * margin;
        for (int i = start; i <= limit; i++) {
            if (nodes.get(i).center.distanceToSqr(pos) <= maxSq) {
                return true;
            }
        }
        return start == 0 && origin.distanceToSqr(pos) <= maxSq;
    }

    public float climbProgress(Vec3 pos) {
        return (float) Mth.clamp((pos.y - origin.y) / TOTAL_RISE, 0.0, 1.0);
    }

    public void collectColliders(AABB query, int minActiveNode, int maxUnlockedNode,
                                 boolean courtyardUnlocked, boolean sealCourtyardEntrance,
                                 List<VoxelShape> out) {
        if (!overallBounds.intersects(query)) return;

        int start = Math.max(0, minActiveNode);
        int limit = Math.min(maxUnlockedNode, nodes.size() - 1);
        for (int i = start; i <= limit; i++) {
            PathNode node = nodes.get(i);
            if (node.floorBox.intersects(query)) {
                out.add(Shapes.create(node.floorBox));
            }
            for (AABB rail : node.railBoxes) {
                // Keep the solid 1-block marble balustrade to prevent accidental slips, while allowing
                // players to intentionally jump over the railing to dissolve the stairway and exit.
                if (rail.intersects(query)) {
                    out.add(Shapes.create(rail));
                }
            }
        }

        if (!courtyardUnlocked && limit >= start) {
            AABB frontGuard = frontFrontierBox(limit);
            if (frontGuard.intersects(query)) {
                out.add(Shapes.create(frontGuard));
            }
        }

        if (courtyardUnlocked) {
            if (courtyardFloorBox.intersects(query)) {
                out.add(Shapes.create(courtyardFloorBox));
            }
            for (AABB rail : courtyardRailBoxes) {
                AABB tallGuard = new AABB(rail.minX, rail.minY, rail.minZ,
                        rail.maxX, rail.minY + GUARD_WALL_HEIGHT, rail.maxZ);
                if (tallGuard.intersects(query)) {
                    out.add(Shapes.create(tallGuard));
                }
            }
            for (AABB pillar : courtyardPillarBoxes) {
                if (pillar.intersects(query)) {
                    out.add(Shapes.create(pillar));
                }
            }
            if (sealCourtyardEntrance) {
                AABB archSeal = courtyardEntranceSealBox();
                if (archSeal.intersects(query)) {
                    out.add(Shapes.create(archSeal));
                }
            }
        }
    }
}
