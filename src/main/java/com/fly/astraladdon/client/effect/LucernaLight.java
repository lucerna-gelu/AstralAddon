package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.entity.RadianceBoltProjectile;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class LucernaLight {

    private static final int MAX_LIGHTS = 16;
    private static final double BLADE_RADIUS = 7.5;
    private static final double BOLT_RADIUS = 6.5;
    private static final double BLADE_MIN_MOVEMENT_SQR = 0.20 * 0.20;
    private static final double BOLT_MIN_MOVEMENT_SQR = 0.40 * 0.40;
    private static final List<Entity> TRACKED = new ArrayList<>();
    private static final LongOpenHashSet DIRTY = new LongOpenHashSet();
    private static final Source[] NONE = new Source[0];

    // Chunk compilation runs on worker threads, so publish only immutable value snapshots.
    private static volatile Source[] lights = NONE;

    public static boolean hasLights() {
        return lights.length > 0;
    }

    public static void clear() {
        TRACKED.clear();
        DIRTY.clear();
        lights = NONE;
    }

    public static void track(AstralBladeEntity blade) {
        if (!blade.isEcho() && !blade.isVoidHidden()
                && blade.hasVisualAttunement(BladeAttunement.LUCERNA) && !TRACKED.contains(blade)) {
            TRACKED.add(blade);
        }
    }

    public static void track(RadianceBoltProjectile bolt) {
        if (!bolt.isRemoved() && !TRACKED.contains(bolt)) {
            TRACKED.add(bolt);
        }
    }

    public static void tick(@Nullable ClientLevel level) {
        if (TRACKED.isEmpty() && lights.length == 0) return;
        Minecraft client = Minecraft.getInstance();
        Entity camera = client.getCameraEntity();
        if (level == null || camera == null) {
            TRACKED.clear();
        } else {
            TRACKED.removeIf(entity -> !isValid(entity, level, camera));
            if (TRACKED.size() > MAX_LIGHTS) {
                TRACKED.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(camera)));
            }
        }

        Source[] previous = lights;
        int count = Math.min(MAX_LIGHTS, TRACKED.size());
        Source[] next = count == 0 ? NONE : new Source[count];
        DIRTY.clear();
        for (int i = 0; i < count; i++) {
            Entity entity = TRACKED.get(i);
            double radius = radiusFor(entity);
            Source old = findById(previous, entity.getId());
            if (old != null && old.radius == radius
                    && old.distSqr(entity.getX(), entity.getY(), entity.getZ()) < minMoveSqrFor(entity)) {
                next[i] = old;
            } else {
                Source fresh = Source.of(entity, radius);
                next[i] = fresh;
                if (old != null) {
                    markSections(old);
                }
                markSections(fresh);
            }
        }
        for (Source old : previous) {
            if (findById(next, old.id) == null) {
                markSections(old);
            }
        }
        lights = next;
        if (level == null) return;
        for (LongIterator it = DIRTY.iterator(); it.hasNext(); ) {
            long section = it.nextLong();
            int y = SectionPos.y(section);
            if (y >= level.getMinSection() && y < level.getMaxSection()) {
                client.levelRenderer.setSectionDirty(SectionPos.x(section), y, SectionPos.z(section));
            }
        }
    }

    public static int apply(int packed, BlockPos pos) {
        Source[] sources = lights;
        int block = packed & 0xFFFF;
        if (sources.length == 0 || block >= 15 * 16) return packed;
        double px = pos.getX() + 0.5;
        double py = pos.getY() + 0.5;
        double pz = pos.getZ() + 0.5;
        int best = block;
        for (Source source : sources) {
            double distSqr = source.distSqr(px, py, pz);
            if (distSqr >= source.radiusSqr) continue;
            // Keep fractional block light in the low four bits for vanilla vertex light interpolation.
            int dynamic = (int) Math.round(15 * 16 * (1.0 - Math.sqrt(distSqr) * source.invRadius));
            if (dynamic > best) {
                best = dynamic;
            }
        }
        return best > block ? (packed & 0xFFFF0000) | best : packed;
    }

    private static boolean isValid(Entity entity, ClientLevel level, Entity camera) {
        if (entity.level() != level || entity.isRemoved() || entity.distanceToSqr(camera) > 64 * 64) {
            return false;
        }
        if (entity instanceof AstralBladeEntity blade) {
            return !blade.isEcho() && !blade.isVoidHidden() && blade.hasVisualAttunement(BladeAttunement.LUCERNA);
        }
        return entity instanceof RadianceBoltProjectile;
    }

    private static double radiusFor(Entity entity) {
        return entity instanceof RadianceBoltProjectile ? BOLT_RADIUS : BLADE_RADIUS;
    }

    private static double minMoveSqrFor(Entity entity) {
        return entity instanceof RadianceBoltProjectile ? BOLT_MIN_MOVEMENT_SQR : BLADE_MIN_MOVEMENT_SQR;
    }

    @Nullable
    private static Source findById(Source[] sources, int id) {
        for (Source source : sources) {
            if (source.id == id) return source;
        }
        return null;
    }

    private static void markSections(Source source) {
        // Include neighbor-sampling faces; the resulting span covers at most 2 sections per axis.
        double extent = source.radius + 0.5;
        int maxX = SectionPos.blockToSectionCoord(Mth.ceil(source.x + extent) - 1);
        int maxY = SectionPos.blockToSectionCoord(Mth.ceil(source.y + extent) - 1);
        int maxZ = SectionPos.blockToSectionCoord(Mth.ceil(source.z + extent) - 1);
        for (int x = SectionPos.blockToSectionCoord(source.x - extent); x <= maxX; x++) {
            for (int y = SectionPos.blockToSectionCoord(source.y - extent); y <= maxY; y++) {
                for (int z = SectionPos.blockToSectionCoord(source.z - extent); z <= maxZ; z++) {
                    DIRTY.add(SectionPos.asLong(x, y, z));
                }
            }
        }
    }

    private record Source(int id, double x, double y, double z, double radius, double radiusSqr, double invRadius) {

        private static Source of(Entity entity, double radius) {
            return new Source(entity.getId(), entity.getX(), entity.getY(), entity.getZ(),
                    radius, radius * radius, 1.0 / radius);
        }

        private double distSqr(double ox, double oy, double oz) {
            double dx = this.x - ox;
            double dy = this.y - oy;
            double dz = this.z - oz;
            return dx * dx + dy * dy + dz * dz;
        }
    }
}
