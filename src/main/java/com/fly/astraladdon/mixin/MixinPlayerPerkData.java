package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.guidingstar.Sovereign;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import hellfirepvp.astralsorcery.common.perk.PerkLevelManager;
import hellfirepvp.astralsorcery.common.research.PlayerPerkData;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.LogicalSide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PlayerPerkData.class, remap = false)
public abstract class MixinPlayerPerkData {

    @WrapOperation(method = "modifyExp", at = @At(value = "INVOKE",
            target = "Lhellfirepvp/astralsorcery/common/perk/PerkLevelManager;getMaxLevel(Lnet/neoforged/fml/LogicalSide;Lnet/minecraft/world/entity/player/Player;)I"))
    private int astraladdon$cap(PerkLevelManager manager, LogicalSide side, Player player, Operation<Integer> original) {
        return Sovereign.crowned(player) ? Integer.MAX_VALUE : original.call(manager, side, player);
    }
}
