package com.fly.astraladdon.datagen.data.recipes.altar;

import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.lib.AltarRecipesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.recipe.altar.AltarOutputBlade;
import hellfirepvp.astralsorcery.common.ingredient.IngredientBridge;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.ConstellationsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.constants.TagsAS;
import hellfirepvp.astralsorcery.common.lib.types.AltarEffectsAS;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipeGrid;
import hellfirepvp.astralsorcery.common.recipe.altar.effect.AltarEffect;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

public final class AltarRecipeProvider {
    private static final List<String> EMPTY_RELAYS = List.of("     ", "     ", "     ", "     ", "     ");

    private AltarRecipeProvider() {}

    public static void registerRecipes(RecipeOutput output) {
        output.accept(AltarRecipesAA.ASTRAL_BLADE, recipe(ItemsAS.CRYSTAL_SWORD.get(), Optional.empty(), List.of()), null);
        output.accept(AltarRecipesAA.REFORGE, recipe(ItemsAA.ASTRAL_BLADE.get(), Optional.empty(),
                List.of(new SizedIngredient(Ingredient.of(ItemsAS.CRYSTAL_SWORD.get()), 1))), null);
        output.accept(AltarRecipesAA.RECALL, recall(), null);
        output.accept(AltarRecipesAA.BOTTLED_STARS, bottledStars(), null);
        output.accept(AltarRecipesAA.CELESTIAL_MANTLE, celestialMantle(), null);
        output.accept(AltarRecipesAA.RADIANCE_PRISM, radiancePrism(), null);
        output.accept(AltarRecipesAA.ASTRAL_SHELL, astralShell(), null);
        output.accept(AltarRecipesAA.RAINY_SEASON, rainySeason(), null);
        output.accept(AltarRecipesAA.NIGHT_HUNTER_CROWN, nightHunterCrown(), null);
        output.accept(AltarRecipesAA.WHERE_STARS_RETURN, whereStarsReturn(), null);
        output.accept(AltarRecipesAA.STARBLESSED_ANKH, starblessedAnkh(), null);
        for (var star : BladeAttunement.values()) {
            output.accept(AltarRecipesAA.focus(star), recipe(ItemsAA.ASTRAL_BLADE.get(), Optional.of(star), List.of()), null);
        }
    }

    private static AltarRecipe recall() {
        var grid = AltarRecipeGrid.create(Map.of(
                'A', IngredientBridge.of(Ingredient.of(ItemsAS.AQUAMARINE.get())),
                'D', IngredientBridge.of(Ingredient.of(ItemsAS.STARDUST.get()))),
                List.of(" D ", " A ", " D "), EMPTY_RELAYS);
        return new AltarRecipe(TileAltar.AltarType.RESONANCE, grid, List.of(ItemsAA.ASTRAL_BLADE.toStack()),
                Optional.empty(), 0F, 60, true, false, Set.of(), List.of(), List.of(), List.of(),
                defaultEffects(), List.of(AltarOutputBlade.INSTANCE));
    }

    private static AltarRecipe bottledStars() {
        var grid = AltarRecipeGrid.create(Map.of(
                'L', IngredientBridge.of(Ingredient.of(ItemsAS.GLASS_LENS.get())),
                'D', IngredientBridge.of(Ingredient.of(ItemsAS.STARDUST.get()))),
                List.of("LLL", "L L", "LLL"), List.of("     ", " DDD ", " D D ", " DDD ", "     "));
        return new AltarRecipe(TileAltar.AltarType.RESONANCE, grid, List.of(ItemsAA.BOTTLED_STARS.toStack()),
                Optional.empty(), 0F, 100, true, false, Set.of(), List.of(), List.of(), List.of(),
                defaultEffects(), List.of());
    }

    private static AltarRecipe celestialMantle() {
        var grid = AltarRecipeGrid.create(Map.of(
                'N', IngredientBridge.of(Ingredient.of(Tags.Items.NUGGETS_GOLD)),
                'G', IngredientBridge.of(Ingredient.of(Tags.Items.INGOTS_GOLD)),
                'F', IngredientBridge.of(Ingredient.of(Tags.Items.FEATHERS)),
                'X', IngredientBridge.of(Ingredient.of(Items.NETHER_STAR)),
                'M', IngredientBridge.of(Ingredient.of(Items.PHANTOM_MEMBRANE)),
                'T', IngredientBridge.of(Ingredient.of(Tags.Items.STRINGS)),
                'D', IngredientBridge.of(Ingredient.of(ItemsAS.STARDUST.get())),
                'R', IngredientBridge.of(Ingredient.of(ItemsAS.RESONATING_GEM.get()))),
                List.of("NGN", "FXF", "MMM"),
                List.of("TDRDT", "DDTDD", "RT TR", "DDTDD", "TDRDT"));
        return new AltarRecipe(TileAltar.AltarType.LUMINANCE, grid, List.of(ItemsAA.CELESTIAL_MANTLE.toStack()),
                Optional.empty(), 0F, 100, true, false, Set.of(), List.of(),
                starlightBuckets(3), List.of(), defaultEffects(), List.of());
    }

    private static AltarRecipe radiancePrism() {
        var grid = AltarRecipeGrid.create(Map.of(
                'C', IngredientBridge.of(Ingredient.of(
                        BlocksAS.STARLIGHT_FOCUS_ROCK_CRYSTAL.get(),
                        BlocksAS.STARLIGHT_FOCUS_CELESTIAL_CRYSTAL.get())),
                'P', IngredientBridge.of(Ingredient.of(BlocksAS.PRISM.get())),
                'L', IngredientBridge.of(Ingredient.of(ItemsAS.GLASS_LENS.get())),
                'R', IngredientBridge.of(Ingredient.of(ItemsAS.RESONATING_GEM.get())),
                'G', IngredientBridge.of(Ingredient.of(Tags.Items.INGOTS_GOLD)),
                'M', IngredientBridge.of(Ingredient.of(BlocksAS.MARBLE_RUNED.get())),
                'A', IngredientBridge.of(Ingredient.of(BlocksAS.MARBLE_ARCH.get()))),
                List.of(" P ", "LCL", "   "),
                List.of("GMAMG", "MRLRM", "AL LA", "MRLRM", "GMAMG"));
        var stardust = new SizedIngredient(Ingredient.of(ItemsAS.STARDUST.get()), 1);
        var gem = new SizedIngredient(Ingredient.of(ItemsAS.RESONATING_GEM.get()), 1);
        return new AltarRecipe(TileAltar.AltarType.LUMINANCE, grid, List.of(ItemsAA.RADIANCE_PRISM.toStack()),
                Optional.empty(), 0F, 100, true, false, Set.of(), List.of(),
                starlightBuckets(2), List.of(stardust, gem, stardust, gem), defaultEffects(), List.of());
    }

    private static AltarRecipe astralShell() {
        var grid = AltarRecipeGrid.create(Map.of(
                'M', IngredientBridge.of(Ingredient.of(TagsAS.Items.INGOTS_STARMETAL)),
                'P', IngredientBridge.of(Ingredient.of(ItemsAS.ENCHANTMENT_AMULET.get())),
                'N', IngredientBridge.of(Ingredient.of(Tags.Items.INGOTS_NETHERITE)),
                'X', IngredientBridge.of(Ingredient.of(Items.NETHER_STAR)),
                'A', IngredientBridge.of(Ingredient.of(ItemsAS.SHIFTING_STAR_ARMARA.get())),
                'C', IngredientBridge.of(Ingredient.of(TagsAS.Items.CELESTIAL_CRYSTAL)),
                'R', IngredientBridge.of(Ingredient.of(ItemsAS.RESONATING_GEM.get())),
                'D', IngredientBridge.of(Ingredient.of(ItemsAS.STARDUST.get()))),
                List.of("MPM", "NXN", "MAM"),
                List.of("NDMDN", "DCRCD", "MR RM", "DCRCD", "NDMDN"));
        var stardust = new SizedIngredient(Ingredient.of(ItemsAS.STARDUST.get()), 1);
        var gem = new SizedIngredient(Ingredient.of(ItemsAS.RESONATING_GEM.get()), 1);
        var illumination = new SizedIngredient(Ingredient.of(ItemsAS.ILLUMINATION_POWDER.get()), 1);
        return new AltarRecipe(TileAltar.AltarType.LUMINANCE, grid, List.of(ItemsAA.ASTRAL_SHELL.toStack()),
                Optional.of(ConstellationsAS.ARMARA.get()), 0F, 100, true, false, Set.of(), List.of(),
                starlightBuckets(6), List.of(stardust, gem, illumination, stardust, gem, illumination),
                defaultEffects(), List.of());
    }

    private static AltarRecipe rainySeason() {
        var grid = AltarRecipeGrid.create(Map.of(
                'A', IngredientBridge.of(Ingredient.of(ItemsAS.AQUAMARINE.get())),
                'M', IngredientBridge.of(Ingredient.of(Items.PHANTOM_MEMBRANE)),
                'S', IngredientBridge.of(Ingredient.of(TagsAS.Items.INGOTS_STARMETAL)),
                'G', IngredientBridge.of(Ingredient.of(Tags.Items.INGOTS_GOLD)),
                'D', IngredientBridge.of(Ingredient.of(ItemsAS.STARDUST.get())),
                'R', IngredientBridge.of(Ingredient.of(ItemsAS.RESONATING_GEM.get()))),
                List.of("MAM", "MSM", " S "),
                List.of("GDRDG", "DMMMD", "RM MR", "DGSGD", "G   G"));
        var stardust = new SizedIngredient(Ingredient.of(ItemsAS.STARDUST.get()), 1);
        var aquamarine = new SizedIngredient(Ingredient.of(ItemsAS.AQUAMARINE.get()), 1);
        return new AltarRecipe(TileAltar.AltarType.LUMINANCE, grid, List.of(ItemsAA.RAINY_SEASON.toStack()),
                Optional.empty(), 0F, 100, true, false, Set.of(), List.of(),
                starlightBuckets(3), List.of(stardust, aquamarine, stardust, aquamarine),
                defaultEffects(), List.of());
    }

    private static AltarRecipe nightHunterCrown() {
        var grid = AltarRecipeGrid.create(Map.of(
                'F', IngredientBridge.of(Ingredient.of(Tags.Items.FEATHERS)),
                'A', IngredientBridge.of(Ingredient.of(ItemsAS.AQUAMARINE.get())),
                'M', IngredientBridge.of(Ingredient.of(TagsAS.Items.INGOTS_STARMETAL)),
                'D', IngredientBridge.of(Ingredient.of(ItemsAS.STARDUST.get()))),
                List.of("FAF", "MDM", " M "), EMPTY_RELAYS);
        return new AltarRecipe(TileAltar.AltarType.RESONANCE, grid, List.of(ItemsAA.NIGHT_HUNTER_CROWN.toStack()),
                Optional.empty(), 0F, 100, true, false, Set.of(), List.of(), List.of(), List.of(),
                defaultEffects(), List.of());
    }

    private static AltarRecipe whereStarsReturn() {
        var grid = AltarRecipeGrid.create(Map.of(
                'M', IngredientBridge.of(Ingredient.of(TagsAS.Items.INGOTS_STARMETAL)),
                'R', IngredientBridge.of(Ingredient.of(ItemsAS.RESONATING_GEM.get())),
                'L', IngredientBridge.of(Ingredient.of(ItemsAS.GLASS_LENS.get())),
                'A', IngredientBridge.of(Ingredient.of(ItemsAS.AQUAMARINE.get())),
                'G', IngredientBridge.of(Ingredient.of(Tags.Items.INGOTS_GOLD)),
                'D', IngredientBridge.of(Ingredient.of(ItemsAS.STARDUST.get()))),
                List.of("LML", "MRM", "AMA"),
                List.of("GDADG", "DMLMD", "AL LA", "DMLMD", "GDADG"));
        var stardust = new SizedIngredient(Ingredient.of(ItemsAS.STARDUST.get()), 1);
        var aquamarine = new SizedIngredient(Ingredient.of(ItemsAS.AQUAMARINE.get()), 1);
        return new AltarRecipe(TileAltar.AltarType.LUMINANCE, grid, List.of(ItemsAA.WHERE_STARS_RETURN.toStack()),
                Optional.empty(), 0F, 100, true, false, Set.of(), List.of(),
                starlightBuckets(2), List.of(stardust, aquamarine, stardust, aquamarine),
                defaultEffects(), List.of());
    }

    private static AltarRecipe starblessedAnkh() {
        var grid = AltarRecipeGrid.create(Map.of(
                'E', IngredientBridge.of(Ingredient.of(ItemsAS.SHIFTING_STAR_AEVITAS.get())),
                'V', IngredientBridge.of(Ingredient.of(ItemsAS.SHIFTING_STAR_VICIO.get())),
                'M', IngredientBridge.of(Ingredient.of(TagsAS.Items.INGOTS_STARMETAL)),
                'R', IngredientBridge.of(Ingredient.of(ItemsAS.RESONATING_GEM.get())),
                'A', IngredientBridge.of(Ingredient.of(ItemsAS.AQUAMARINE.get())),
                'G', IngredientBridge.of(Ingredient.of(Tags.Items.INGOTS_GOLD)),
                'D', IngredientBridge.of(Ingredient.of(ItemsAS.STARDUST.get()))),
                List.of("MGM", "ERV", "MAM"),
                List.of("GDADG", "DMRMD", "AG GA", "DMRMD", "GDADG"));
        var stardust = new SizedIngredient(Ingredient.of(ItemsAS.STARDUST.get()), 1);
        var gem = new SizedIngredient(Ingredient.of(ItemsAS.RESONATING_GEM.get()), 1);
        var aquamarine = new SizedIngredient(Ingredient.of(ItemsAS.AQUAMARINE.get()), 1);
        return new AltarRecipe(TileAltar.AltarType.LUMINANCE, grid, List.of(ItemsAA.STARBLESSED_ANKH.toStack()),
                Optional.empty(), 0F, 100, true, false, Set.of(), List.of(),
                starlightBuckets(4), List.of(stardust, gem, aquamarine, stardust, gem, aquamarine),
                defaultEffects(), List.of());
    }

    private static AltarRecipe recipe(Item center, Optional<BladeAttunement> focus, List<SizedIngredient> extra) {
        var keys = new HashMap<Character, IngredientBridge>();
        keys.put('S', IngredientBridge.of(Ingredient.of(center)));
        List<String> relays;
        if (!extra.isEmpty()) {
            relays = EMPTY_RELAYS;
        } else {
            keys.put('G', IngredientBridge.of(Ingredient.of(ItemsAS.RESONATING_GEM.get())));
            if (focus.isPresent()) {
                relays = List.of("     ", " GGG ", " G G ", " GGG ", "     ");
            } else {
                keys.put('D', IngredientBridge.of(Ingredient.of(ItemsAS.STARDUST.get())));
                relays = List.of("DDDDD", "DGGGD", "DG GD", "DGGGD", "DDDDD");
            }
        }
        var grid = AltarRecipeGrid.create(keys, List.of("   ", " S ", "   "), relays);
        return new AltarRecipe(focus.isPresent() ? TileAltar.AltarType.LUMINANCE : TileAltar.AltarType.RESONANCE,
                grid, List.of(ItemsAA.ASTRAL_BLADE.toStack()), focus.map(BladeAttunement::constellation),
                focus.isPresent() ? 1F : 0F, 100, true, false, Set.of(), List.of(),
                starlightBuckets(focus.isPresent() ? 5 : 16), extra, defaultEffects(),
                List.of(AltarOutputBlade.INSTANCE));
    }

    private static Set<AltarEffect> defaultEffects() {
        return Set.of(
                AltarEffectsAS.DEFAULT_ALTAR_SPARKLE.get(),
                AltarEffectsAS.DEFAULT_CENTRAL_BEAM.get(),
                AltarEffectsAS.DEFAULT_RELAY_INPUT.get(),
                AltarEffectsAS.DEFAULT_LUMEN_INPUT.get());
    }

    private static List<FluidStack> starlightBuckets(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> FluidsAS.LIQUID_STARLIGHT.stack(FluidType.BUCKET_VOLUME))
                .toList();
    }
}
