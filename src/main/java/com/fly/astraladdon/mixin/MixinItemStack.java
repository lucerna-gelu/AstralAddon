package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.event.handler.AstralShellHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import javax.annotation.Nullable;
import java.util.function.Consumer;

@Mixin(ItemStack.class)
public abstract class MixinItemStack {

    @ModifyExpressionValue(
            method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processDurabilityChange(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"))
    private int astraladdon$absorbDurabilityWithGlimmer(int damage, int originalDamage, ServerLevel level,
                                                        @Nullable LivingEntity entity, Consumer<Item> onBreak) {
        if (damage <= 0 || !(entity instanceof ServerPlayer player)) return damage;
        ItemStack self = MiscUtil.cast(this);
        return AstralShellHandler.absorbDurabilityLoss(player, self, damage);
    }
}
