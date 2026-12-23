package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class StarblessedEntityMixin {
    @Inject(method = "makeStuckInBlock", at = @At("HEAD"), cancellable = true)
    private void astraladdon$ignoreStuckInBlock(BlockState state, Vec3 motionMultiplier, CallbackInfo ci) {
        if ((Object) this instanceof Player player && StarblessedAnkhItem.isActive(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "getBlockSpeedFactor", at = @At("RETURN"), cancellable = true)
    private void astraladdon$clampSlowBlockFactor(CallbackInfoReturnable<Float> cir) {
        if (cir.getReturnValueF() < 1.0F
                && (Object) this instanceof Player player && StarblessedAnkhItem.isActive(player)) {
            cir.setReturnValue(1.0F);
        }
    }

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void astraladdon$preventMobSwarmPush(Entity other, CallbackInfo ci) {
        if (((Object) this instanceof Player self && StarblessedAnkhItem.isActive(self))
                || (other instanceof Player target && StarblessedAnkhItem.isActive(target))) {
            ci.cancel();
        }
    }
}
