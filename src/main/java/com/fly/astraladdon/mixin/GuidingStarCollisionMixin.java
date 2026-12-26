package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Injects zero-block-modification walkable collision for the Guiding Star's Stairway to the
 * Astral Realm and summit Astral Sanctuary Terrace on both Server and Client.
 */
@Mixin(Entity.class)
abstract class GuidingStarCollisionMixin {
    @Inject(method = "collectColliders", at = @At("RETURN"), cancellable = true)
    private static void astraladdon$addGuidingStarStairway(@Nullable Entity entity, Level level,
                                                           List<VoxelShape> collisions, AABB boundingBox,
                                                           CallbackInfoReturnable<List<VoxelShape>> cir) {
        if (!GuidingStarRitual.hasActiveSessions(level)) return;
        List<VoxelShape> extra = new ArrayList<>();
        GuidingStarRitual.collectColliders(entity, level, boundingBox, extra);
        if (extra.isEmpty()) return;

        List<VoxelShape> base = cir.getReturnValue();
        List<VoxelShape> merged = new ArrayList<>(base.size() + extra.size());
        merged.addAll(base);
        merged.addAll(extra);
        cir.setReturnValue(merged);
    }
}
