package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.lib.AltarRecipesAA;
import com.fly.astraladdon.common.recipe.altar.AltarOutputBlade;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import hellfirepvp.astralsorcery.common.recipe.altar.ActiveAltarRecipe;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = ActiveAltarRecipe.class, remap = false)
abstract class ActiveAltarRecipeMixin {
    @Inject(method = "matches", at = @At("RETURN"), cancellable = true)
    private void astraladdon$checkBlade(ServerLevel level, TileAltar altar, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && !AltarOutputBlade.canCraft((ActiveAltarRecipe) (Object) this, level, altar)) {
            result.setReturnValue(false);
        }
    }

    // The upstream capture loop takes one stack from every distinct group of items.
    @WrapOperation(method = "tickTrackAdditionalInputs", at = @At(value = "INVOKE",
            target = "Lhellfirepvp/astralsorcery/common/util/ItemUtil;collectMergeableItems(Ljava/util/List;)Ljava/util/List;"))
    private List<List<ItemEntity>> astraladdon$oneDonor(List<ItemEntity> items, Operation<List<List<ItemEntity>>> original) {
        if (AltarRecipesAA.REFORGE.equals(((ActiveAltarRecipe) (Object) this).getRecipeId()) && !items.isEmpty()) {
            return original.call(List.of(items.getFirst()));
        }
        return original.call(items);
    }
}
