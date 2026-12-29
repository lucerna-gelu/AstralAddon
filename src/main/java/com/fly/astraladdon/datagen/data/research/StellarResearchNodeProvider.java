package com.fly.astraladdon.datagen.data.research;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.item.BottledStarsItem;
import com.fly.astraladdon.common.lib.AltarRecipesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.research.ResearchNode;
import hellfirepvp.astralsorcery.common.research.ResearchTier;
import hellfirepvp.astralsorcery.common.research.data.ResearchNodeBuilder;
import hellfirepvp.astralsorcery.common.research.data.ResearchNodeDataProvider;
import hellfirepvp.astralsorcery.common.research.tome.TomePageRecipe;
import hellfirepvp.astralsorcery.common.research.tome.TomePageText;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public final class StellarResearchNodeProvider extends ResearchNodeDataProvider {
    public StellarResearchNodeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    public void registerResearchNodes(HolderLookup.Provider registries, Consumer<ResearchNode> registrar) {
        ResearchNodeBuilder.create(AstralAddon.key("stellar_mana"), ResearchTier.RESONANCE, -3, 1.5F)
                .addDisplayItem(ItemsAS.CONSTELLATION_PAPER)
                .addConnectedNode(AstralAddon.key("bottled_stars"))
                .addConnectedNode(AstralAddon.key("night_hunter_crown"))
                .addPage(new TomePageText("tome.research.node.astraladdon.stellar_mana.text.0"))
                .addPage(new TomePageText("tome.research.node.astraladdon.stellar_mana.text.1"))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("bottled_stars"), ResearchTier.RESONANCE, -5, 2)
                .addDisplayItem(BottledStarsItem.tomeIcon())
                .addLookupIndexItem(ItemsAA.BOTTLED_STARS)
                .addPage(new TomePageText("tome.research.node.astraladdon.bottled_stars.text.0"))
                .addPage(TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), AltarRecipesAA.BOTTLED_STARS))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("night_hunter_crown"), ResearchTier.RESONANCE, -4.5F, 3.8F)
                .addDisplayItem(ItemsAA.NIGHT_HUNTER_CROWN)
                .addLookupIndexItem(ItemsAA.NIGHT_HUNTER_CROWN)
                .addPage(new TomePageText("tome.research.node.astraladdon.night_hunter_crown.text.0"))
                .addPage(TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), AltarRecipesAA.NIGHT_HUNTER_CROWN))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("celestial_mantle"), ResearchTier.LUMINANCE, 4, 3)
                .addDisplayItem(ItemsAA.CELESTIAL_MANTLE)
                .addLookupIndexItem(ItemsAA.CELESTIAL_MANTLE)
                .addPage(new TomePageText("tome.research.node.astraladdon.celestial_mantle.text.0"))
                .addPage(TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), AltarRecipesAA.CELESTIAL_MANTLE))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("radiance_prism"), ResearchTier.LUMINANCE, 5, -1)
                .addDisplayItem(ItemsAA.RADIANCE_PRISM)
                .addLookupIndexItem(ItemsAA.RADIANCE_PRISM)
                .addPage(new TomePageText("tome.research.node.astraladdon.radiance_prism.text.0"))
                .addPage(TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), AltarRecipesAA.RADIANCE_PRISM))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("astral_shell"), ResearchTier.LUMINANCE, 2, -4)
                .addDisplayItem(ItemsAA.ASTRAL_SHELL)
                .addLookupIndexItem(ItemsAA.ASTRAL_SHELL)
                .addPage(new TomePageText("tome.research.node.astraladdon.astral_shell.text.0"))
                .addPage(TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), AltarRecipesAA.ASTRAL_SHELL))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("rainy_season"), ResearchTier.LUMINANCE, 5, -3)
                .addDisplayItem(ItemsAA.RAINY_SEASON)
                .addLookupIndexItem(ItemsAA.RAINY_SEASON)
                .addPage(new TomePageText("tome.research.node.astraladdon.rainy_season.text.0"))
                .addPage(TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), AltarRecipesAA.RAINY_SEASON))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("where_stars_return"), ResearchTier.LUMINANCE, 2, 3.5F)
                .addDisplayItem(ItemsAA.WHERE_STARS_RETURN)
                .addLookupIndexItem(ItemsAA.WHERE_STARS_RETURN)
                .addPage(new TomePageText("tome.research.node.astraladdon.where_stars_return.text.0"))
                .addPage(TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), AltarRecipesAA.WHERE_STARS_RETURN))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("starblessed_ankh"), ResearchTier.LUMINANCE, 0, 1)
                .addDisplayItem(ItemsAA.STARBLESSED_ANKH)
                .addLookupIndexItem(ItemsAA.STARBLESSED_ANKH)
                .addPage(new TomePageText("tome.research.node.astraladdon.starblessed_ankh.text.0"))
                .addPage(TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), AltarRecipesAA.STARBLESSED_ANKH))
                .build(registrar);

        // Radiance (辉耀) chapter hub: Guiding Star at (5.0, -1.0) radiating to the 6 Artifact relic slots:
        //   Top-Right (6.8, -2.0): Axiomatic -> Libra (天秤座)
        //   Top       (5.0, -3.0): reserved
        //   Top-Left  (3.2, -2.0): reserved
        //   Bot-Left  (3.2,  0.0): reserved
        //   Bottom    (5.0,  1.0): Spectral  -> Astral Phantasm (星界虚影)
        //   Bot-Right (6.8,  0.0): Astriform -> Sovereign (群星的君王)
        ResearchNodeBuilder.create(AstralAddon.key("guiding_star"), ResearchTier.RADIANCE, 5.0F, -1.0F)
                .addDisplayItem(ItemsAA.GUIDING_STAR)
                .addLookupIndexItem(ItemsAA.GUIDING_STAR)
                .addConnectedNode(AstralAddon.key("libra"))
                .addConnectedNode(AstralAddon.key("sovereign"))
                .addConnectedNode(AstralAddon.key("spectral"))
                .addPage(new TomePageText("tome.research.node.astraladdon.guiding_star.text.0"))
                .addPage(new TomePageText("tome.research.node.astraladdon.guiding_star.text.1"))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("sovereign"), ResearchTier.RADIANCE, 6.8F, 0.0F)
                .addDisplayItem(ItemsAS.CONSTELLATION_PAPER)
                .addPage(new TomePageText("tome.research.node.astraladdon.sovereign.text.0"))
                .addPage(new TomePageText("tome.research.node.astraladdon.sovereign.text.1"))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("spectral"), ResearchTier.RADIANCE, 5.0F, 1.0F)
                .addDisplayItem(ItemsAS.CONSTELLATION_PAPER)
                .addPage(new TomePageText("tome.research.node.astraladdon.spectral.text.0"))
                .addPage(new TomePageText("tome.research.node.astraladdon.spectral.text.1"))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("libra"), ResearchTier.RADIANCE, 6.8F, -2.0F)
                .addDisplayItem(ItemsAA.LIBRA)
                .addLookupIndexItem(ItemsAA.LIBRA)
                .addPage(new TomePageText("tome.research.node.astraladdon.libra.text.0"))
                .addPage(new TomePageText("tome.research.node.astraladdon.libra.text.1"))
                .build(registrar);
    }

    @Override
    public String getName() {
        return "Stellar Mana Research";
    }
}
