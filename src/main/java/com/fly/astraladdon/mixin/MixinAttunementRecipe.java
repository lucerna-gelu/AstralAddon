package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.recipe.attunement.BladeAttunementRecipe;
import hellfirepvp.astralsorcery.common.recipe.attunement.AttunementRecipe;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(value = AttunementRecipe.class, remap = false)
public abstract class MixinAttunementRecipe {

    @Shadow @Final private static Map<ResourceLocation, AttunementRecipe<?>> RECIPES;

    @Inject(method = "initRecipes", at = @At("TAIL"))
    private static void astraladdon$registerBladeRecipe(CallbackInfo ci) {
        RECIPES.put(BladeAttunementRecipe.INSTANCE.getIdentifier(), BladeAttunementRecipe.INSTANCE);
    }
}
