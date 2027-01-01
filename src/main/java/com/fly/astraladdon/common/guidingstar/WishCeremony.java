package com.fly.astraladdon.common.guidingstar;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

public interface WishCeremony {

    ResourceLocation getId();

    default void onOfferingAccepted(ServerLevel level, ServerPlayer owner, GuidingStarSession session) {
    }

    boolean tickFulfill(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                        long now, long age, Vec3 poolCenter);

    boolean tickWait(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                     long now, Vec3 poolCenter);

    boolean tickActive(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                       long now, long age, Vec3 poolCenter);

    default void collectColliders(GuidingStarGeometry geometry, long age, AABB query, List<VoxelShape> out) {
    }

    default void onReleaseOffering(ServerLevel level, GuidingStarSession session, ItemEntity item) {
    }

    default long completedHoldTicks() {
        return 36L;
    }
}
