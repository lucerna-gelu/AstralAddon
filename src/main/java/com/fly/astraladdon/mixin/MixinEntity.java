package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.fly.astraladdon.common.spectral.SpectralAuthority;
import com.fly.astraladdon.common.spectral.SpectralMovement;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

@Mixin(Entity.class)
public abstract class MixinEntity {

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

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralNoEntityPush(Entity other, CallbackInfo ci) {
        Entity self = MiscUtil.cast(this);
        if ((self instanceof Player player && SpectralAuthority.has(player))
                || (other instanceof Player target && SpectralAuthority.has(target))) {
            ci.cancel();
        }
    }

    @Inject(method = "canCollideWith", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralIgnoreHardEntityColliders(Entity other, CallbackInfoReturnable<Boolean> cir) {
        Entity self = MiscUtil.cast(this);
        if (self instanceof Player player && SpectralAuthority.has(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
    private void astraladdon$spectralNoWallSuffocation(CallbackInfoReturnable<Boolean> cir) {
        Entity self = MiscUtil.cast(this);
        if (self instanceof Player player && SpectralAuthority.has(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "makeStuckInBlock", at = @At("HEAD"), cancellable = true)
    private void astraladdon$ignoreStuckInBlock(BlockState state, Vec3 motionMultiplier, CallbackInfo ci) {
        Entity self = MiscUtil.cast(this);
        if (self instanceof Player player && StarblessedAnkhItem.isActive(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "getBlockSpeedFactor", at = @At("RETURN"), cancellable = true)
    private void astraladdon$clampSlowBlockFactor(CallbackInfoReturnable<Float> cir) {
        Entity self = MiscUtil.cast(this);
        if (cir.getReturnValueF() < 1.0F
                && self instanceof Player player && StarblessedAnkhItem.isActive(player)) {
            cir.setReturnValue(1.0F);
        }
    }
}
