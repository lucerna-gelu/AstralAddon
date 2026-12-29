package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.spectral.SpectralMovement;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Dual-side collision filter &amp; ghost-footing injector for the Spectral Artifact authority ("星界虚影").
 */
@Mixin(Entity.class)
abstract class SpectralCollisionMixin {
    @Inject(method = "collectColliders", at = @At("RETURN"), cancellable = true)
    private static void astraladdon$spectralMovementColliders(@Nullable Entity entity, Level level,
                                                              List<VoxelShape> collisions, AABB boundingBox,
                                                              CallbackInfoReturnable<List<VoxelShape>> cir) {
        if (!(entity instanceof Player player)) return;
        List<VoxelShape> base = cir.getReturnValue();
        List<VoxelShape> adjusted = SpectralMovement.adjustColliders(player, level, boundingBox, base);
        if (adjusted != base) {
            cir.setReturnValue(adjusted);
        }
    }
}
