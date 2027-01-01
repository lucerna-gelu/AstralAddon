package com.fly.astraladdon.datagen.data.recipes.altar;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.lib.AltarRecipesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.recipe.altar.AltarOutputBlade;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.ConstellationsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.constants.TagsAS;
import hellfirepvp.astralsorcery.common.recipe.builder.AltarRecipeBuilder;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.fluids.FluidType;

import javax.annotation.Nullable;

public class AltarRecipeProvider {

    public static void registerRecipes(RecipeOutput output) {
        RecipeOutput recipeOutput = withoutAdvancements(output);
        registerBladeRecipes(recipeOutput);
        registerResonanceRecipes(recipeOutput);
        registerLuminanceRecipes(recipeOutput);
    }

    private static void registerBladeRecipes(RecipeOutput output) {
        addStarlightBuckets(AltarRecipeBuilder.builder(TileAltar.AltarType.RESONANCE)
                .setRecipeId(recipeId(AltarRecipesAA.ASTRAL_BLADE))
                .addOutput(ItemsAA.ASTRAL_BLADE)
                .setGridLines(
                        "   ",
                        " S ",
                        "   ")
                .setRelayLines(
                        "DDDDD",
                        "DGGGD",
                        "DG GD",
                        "DGGGD",
                        "DDDDD")
                .addInput('S', ItemsAS.CRYSTAL_SWORD)
                .addInput('G', ItemsAS.RESONATING_GEM)
                .addInput('D', ItemsAS.STARDUST)
                .addOutputModifier(AltarOutputBlade.INSTANCE), 16)
                .save(output);

        addStarlightBuckets(AltarRecipeBuilder.builder(TileAltar.AltarType.RESONANCE)
                .setRecipeId(recipeId(AltarRecipesAA.REFORGE))
                .addOutput(ItemsAA.ASTRAL_BLADE)
                .setGridLines(
                        "   ",
                        " S ",
                        "   ")
                .addInput('S', ItemsAA.ASTRAL_BLADE)
                .addRequiredAdditionalInput(1, ItemsAS.CRYSTAL_SWORD)
                .addOutputModifier(AltarOutputBlade.INSTANCE), 16)
                .save(output);

        AltarRecipeBuilder.builder(TileAltar.AltarType.RESONANCE)
                .setRecipeId(recipeId(AltarRecipesAA.RECALL))
                .addOutput(ItemsAA.ASTRAL_BLADE)
                .setGridLines(
                        " D ",
                        " A ",
                        " D ")
                .addInput('A', ItemsAS.AQUAMARINE)
                .addInput('D', ItemsAS.STARDUST)
                .setDuration(60)
                .addOutputModifier(AltarOutputBlade.INSTANCE)
                .save(output);

        for (BladeAttunement star : BladeAttunement.values()) {
            addStarlightBuckets(AltarRecipeBuilder.builder(TileAltar.AltarType.LUMINANCE)
                    .setRecipeId(recipeId(AltarRecipesAA.focus(star)))
                    .addOutput(ItemsAA.ASTRAL_BLADE)
                    .setGridLines(
                            "   ",
                            " S ",
                            "   ")
                    .setRelayLines(
                            "     ",
                            " GGG ",
                            " G G ",
                            " GGG ",
                            "     ")
                    .addInput('S', ItemsAA.ASTRAL_BLADE)
                    .addInput('G', ItemsAS.RESONATING_GEM)
                    .addFocusConstellation(star.constellation())
                    .setBaseFocusShatterChance(1F)
                    .addOutputModifier(AltarOutputBlade.INSTANCE), 5)
                    .save(output);
        }
    }

    private static void registerResonanceRecipes(RecipeOutput output) {
        AltarRecipeBuilder.builder(TileAltar.AltarType.RESONANCE)
                .setRecipeId(recipeId(AltarRecipesAA.BOTTLED_STARS))
                .addOutput(ItemsAA.BOTTLED_STARS)
                .setGridLines(
                        "LLL",
                        "L L",
                        "LLL")
                .setRelayLines(
                        "     ",
                        " DDD ",
                        " D D ",
                        " DDD ",
                        "     ")
                .addInput('L', ItemsAS.GLASS_LENS)
                .addInput('D', ItemsAS.STARDUST)
                .save(output);

        AltarRecipeBuilder.builder(TileAltar.AltarType.RESONANCE)
                .setRecipeId(recipeId(AltarRecipesAA.NIGHT_HUNTER_CROWN))
                .addOutput(ItemsAA.NIGHT_HUNTER_CROWN)
                .setGridLines(
                        "FAF",
                        "MDM",
                        " M ")
                .addInput('F', Tags.Items.FEATHERS)
                .addInput('A', ItemsAS.AQUAMARINE)
                .addInput('M', TagsAS.Items.INGOTS_STARMETAL)
                .addInput('D', ItemsAS.STARDUST)
                .save(output);
    }

    private static void registerLuminanceRecipes(RecipeOutput output) {
        addStarlightBuckets(AltarRecipeBuilder.builder(TileAltar.AltarType.LUMINANCE)
                .setRecipeId(recipeId(AltarRecipesAA.CELESTIAL_MANTLE))
                .addOutput(ItemsAA.CELESTIAL_MANTLE)
                .setGridLines(
                        "NGN",
                        "FXF",
                        "MMM")
                .setRelayLines(
                        "TDRDT",
                        "DDTDD",
                        "RT TR",
                        "DDTDD",
                        "TDRDT")
                .addInput('N', Tags.Items.NUGGETS_GOLD)
                .addInput('G', Tags.Items.INGOTS_GOLD)
                .addInput('F', Tags.Items.FEATHERS)
                .addInput('X', Items.NETHER_STAR)
                .addInput('M', Items.PHANTOM_MEMBRANE)
                .addInput('T', Tags.Items.STRINGS)
                .addInput('D', ItemsAS.STARDUST)
                .addInput('R', ItemsAS.RESONATING_GEM), 3)
                .save(output);

        addStarlightBuckets(AltarRecipeBuilder.builder(TileAltar.AltarType.LUMINANCE)
                .setRecipeId(recipeId(AltarRecipesAA.RADIANCE_PRISM))
                .addOutput(ItemsAA.RADIANCE_PRISM)
                .setGridLines(
                        " P ",
                        "LCL",
                        "   ")
                .setRelayLines(
                        "GMAMG",
                        "MRLRM",
                        "AL LA",
                        "MRLRM",
                        "GMAMG")
                .addInput('C', Ingredient.of(
                        BlocksAS.STARLIGHT_FOCUS_ROCK_CRYSTAL.get(),
                        BlocksAS.STARLIGHT_FOCUS_CELESTIAL_CRYSTAL.get()))
                .addInput('P', BlocksAS.PRISM)
                .addInput('L', ItemsAS.GLASS_LENS)
                .addInput('R', ItemsAS.RESONATING_GEM)
                .addInput('G', Tags.Items.INGOTS_GOLD)
                .addInput('M', BlocksAS.MARBLE_RUNED)
                .addInput('A', BlocksAS.MARBLE_ARCH)
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.RESONATING_GEM)
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.RESONATING_GEM), 2)
                .save(output);

        addStarlightBuckets(AltarRecipeBuilder.builder(TileAltar.AltarType.LUMINANCE)
                .setRecipeId(recipeId(AltarRecipesAA.ASTRAL_SHELL))
                .addOutput(ItemsAA.ASTRAL_SHELL)
                .setGridLines(
                        "MPM",
                        "NXN",
                        "MAM")
                .setRelayLines(
                        "NDMDN",
                        "DCRCD",
                        "MR RM",
                        "DCRCD",
                        "NDMDN")
                .addInput('M', TagsAS.Items.INGOTS_STARMETAL)
                .addInput('P', ItemsAS.ENCHANTMENT_AMULET)
                .addInput('N', Tags.Items.INGOTS_NETHERITE)
                .addInput('X', Items.NETHER_STAR)
                .addInput('A', ItemsAS.SHIFTING_STAR_ARMARA)
                .addInput('C', TagsAS.Items.CELESTIAL_CRYSTAL)
                .addInput('R', ItemsAS.RESONATING_GEM)
                .addInput('D', ItemsAS.STARDUST)
                .addFocusConstellation(ConstellationsAS.ARMARA.get())
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.RESONATING_GEM)
                .addRequiredAdditionalInput(1, ItemsAS.ILLUMINATION_POWDER)
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.RESONATING_GEM)
                .addRequiredAdditionalInput(1, ItemsAS.ILLUMINATION_POWDER), 6)
                .save(output);

        addStarlightBuckets(AltarRecipeBuilder.builder(TileAltar.AltarType.LUMINANCE)
                .setRecipeId(recipeId(AltarRecipesAA.RAINY_SEASON))
                .addOutput(ItemsAA.RAINY_SEASON)
                .setGridLines(
                        "MAM",
                        "MSM",
                        " S ")
                .setRelayLines(
                        "GDRDG",
                        "DMMMD",
                        "RM MR",
                        "DGSGD",
                        "G   G")
                .addInput('A', ItemsAS.AQUAMARINE)
                .addInput('M', Items.PHANTOM_MEMBRANE)
                .addInput('S', TagsAS.Items.INGOTS_STARMETAL)
                .addInput('G', Tags.Items.INGOTS_GOLD)
                .addInput('D', ItemsAS.STARDUST)
                .addInput('R', ItemsAS.RESONATING_GEM)
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.AQUAMARINE)
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.AQUAMARINE), 3)
                .save(output);

        addStarlightBuckets(AltarRecipeBuilder.builder(TileAltar.AltarType.LUMINANCE)
                .setRecipeId(recipeId(AltarRecipesAA.WHERE_STARS_RETURN))
                .addOutput(ItemsAA.WHERE_STARS_RETURN)
                .setGridLines(
                        "LML",
                        "MRM",
                        "AMA")
                .setRelayLines(
                        "GDADG",
                        "DMLMD",
                        "AL LA",
                        "DMLMD",
                        "GDADG")
                .addInput('M', TagsAS.Items.INGOTS_STARMETAL)
                .addInput('R', ItemsAS.RESONATING_GEM)
                .addInput('L', ItemsAS.GLASS_LENS)
                .addInput('A', ItemsAS.AQUAMARINE)
                .addInput('G', Tags.Items.INGOTS_GOLD)
                .addInput('D', ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.AQUAMARINE)
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.AQUAMARINE), 2)
                .save(output);

        addStarlightBuckets(AltarRecipeBuilder.builder(TileAltar.AltarType.LUMINANCE)
                .setRecipeId(recipeId(AltarRecipesAA.STARBLESSED_ANKH))
                .addOutput(ItemsAA.STARBLESSED_ANKH)
                .setGridLines(
                        "MGM",
                        "ERV",
                        "MAM")
                .setRelayLines(
                        "GDADG",
                        "DMRMD",
                        "AG GA",
                        "DMRMD",
                        "GDADG")
                .addInput('E', ItemsAS.SHIFTING_STAR_AEVITAS)
                .addInput('V', ItemsAS.SHIFTING_STAR_VICIO)
                .addInput('M', TagsAS.Items.INGOTS_STARMETAL)
                .addInput('R', ItemsAS.RESONATING_GEM)
                .addInput('A', ItemsAS.AQUAMARINE)
                .addInput('G', Tags.Items.INGOTS_GOLD)
                .addInput('D', ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.RESONATING_GEM)
                .addRequiredAdditionalInput(1, ItemsAS.AQUAMARINE)
                .addRequiredAdditionalInput(1, ItemsAS.STARDUST)
                .addRequiredAdditionalInput(1, ItemsAS.RESONATING_GEM)
                .addRequiredAdditionalInput(1, ItemsAS.AQUAMARINE), 4)
                .save(output);
    }

    private static AltarRecipeBuilder addStarlightBuckets(AltarRecipeBuilder builder, int count) {
        for (int i = 0; i < count; i++) {
            builder.addRequiredFluid(FluidsAS.LIQUID_STARLIGHT.stack(FluidType.BUCKET_VOLUME));
        }
        return builder;
    }

    private static ResourceLocation recipeId(ResourceLocation altarRecipeId) {
        String path = altarRecipeId.getPath();
        if (!path.startsWith("altar/")) {
            throw new IllegalArgumentException("Expected altar/ prefix in recipe id: " + altarRecipeId);
        }
        return ResourceLocation.fromNamespaceAndPath(altarRecipeId.getNamespace(), path.substring("altar/".length()));
    }

    private static RecipeOutput withoutAdvancements(RecipeOutput delegate) {
        return new RecipeOutput() {

            @Override
            public void accept(ResourceLocation id, Recipe<?> recipe, @Nullable AdvancementHolder advancement,
                               ICondition... conditions) {
                delegate.accept(id, recipe, null, conditions);
            }

            @Override
            public Advancement.Builder advancement() {
                return delegate.advancement();
            }
        };
    }
}
