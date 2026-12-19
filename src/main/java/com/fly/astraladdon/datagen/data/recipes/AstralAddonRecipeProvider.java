package com.fly.astraladdon.datagen.data.recipes;

import com.fly.astraladdon.datagen.data.recipes.altar.AltarRecipeProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;

import java.util.concurrent.CompletableFuture;

public final class AstralAddonRecipeProvider extends RecipeProvider {

    public AstralAddonRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    protected void buildRecipes(RecipeOutput output, HolderLookup.Provider registries) {
        AltarRecipeProvider.registerRecipes(output);
    }
}
