package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.item.StarblessedAnkhItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class StarblessedLivingMixin {
    @Shadow
    public abstract float getSpeed();

    @WrapOperation(method = "travel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"))
    private void astraladdon$unhinderedLavaAccel(LivingEntity self, float amount, Vec3 travelVector,
                                                 Operation<Void> original) {
        if (self instanceof Player player && StarblessedAnkhItem.isActive(player)
                && self.isInLava() && !self.isInWater() && amount <= 0.021F) {
            float boosted = Math.max(amount, this.getSpeed() * (self.onGround() ? 1.0F : 0.72F));
            original.call(self, boosted, travelVector);
            return;
        }
        original.call(self, amount, travelVector);
    }

    @WrapOperation(method = "travel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;multiply(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 astraladdon$unhinderedLavaShallowDrag(Vec3 vec, double x, double y, double z,
                                                       Operation<Vec3> original) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof Player player && StarblessedAnkhItem.isActive(player)
                && self.isInLava() && !self.isInWater() && x == 0.5 && z == 0.5) {
            return original.call(vec, 0.54600006, y, 0.54600006);
        }
        return original.call(vec, x, y, z);
    }

    @WrapOperation(method = "travel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 astraladdon$unhinderedLavaDeepDrag(Vec3 vec, double factor, Operation<Vec3> original) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof Player player && StarblessedAnkhItem.isActive(player)
                && self.isInLava() && !self.isInWater() && factor == 0.5) {
            return vec.multiply(0.54600006, 0.8, 0.54600006);
        }
        return original.call(vec, factor);
    }
}
