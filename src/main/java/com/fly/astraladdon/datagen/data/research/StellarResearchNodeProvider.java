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
import net.minecraft.resources.ResourceLocation;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public class StellarResearchNodeProvider extends ResearchNodeDataProvider {

    public StellarResearchNodeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    public void registerResearchNodes(HolderLookup.Provider registries, Consumer<ResearchNode> registrar) {
        ResearchNodeBuilder.create(AstralAddon.key("stellar_mana"), ResearchTier.RESONANCE, -3, 1.5F)
                .addDisplayItem(ItemsAS.CONSTELLATION_PAPER)
                .addConnectedNode(AstralAddon.key("bottled_stars"))
                .addConnectedNode(AstralAddon.key("night_hunter_crown"))
                .addPage(this.text("stellar_mana", 0))
                .addPage(this.text("stellar_mana", 1))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("bottled_stars"), ResearchTier.RESONANCE, -5, 2)
                .addDisplayItem(BottledStarsItem.tomeIcon())
                .addLookupIndexItem(ItemsAA.BOTTLED_STARS)
                .addPage(this.text("bottled_stars", 0))
                .addPage(this.altar(AltarRecipesAA.BOTTLED_STARS))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("night_hunter_crown"), ResearchTier.RESONANCE, -4.5F, 3.8F)
                .addDisplayItem(ItemsAA.NIGHT_HUNTER_CROWN)
                .addLookupIndexItem(ItemsAA.NIGHT_HUNTER_CROWN)
                .addPage(this.text("night_hunter_crown", 0))
                .addPage(this.altar(AltarRecipesAA.NIGHT_HUNTER_CROWN))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("celestial_mantle"), ResearchTier.LUMINANCE, 4, 3)
                .addDisplayItem(ItemsAA.CELESTIAL_MANTLE)
                .addLookupIndexItem(ItemsAA.CELESTIAL_MANTLE)
                .addPage(this.text("celestial_mantle", 0))
                .addPage(this.altar(AltarRecipesAA.CELESTIAL_MANTLE))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("radiance_prism"), ResearchTier.LUMINANCE, 5, -1)
                .addDisplayItem(ItemsAA.RADIANCE_PRISM)
                .addLookupIndexItem(ItemsAA.RADIANCE_PRISM)
                .addPage(this.text("radiance_prism", 0))
                .addPage(this.altar(AltarRecipesAA.RADIANCE_PRISM))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("astral_shell"), ResearchTier.LUMINANCE, 2, -4)
                .addDisplayItem(ItemsAA.ASTRAL_SHELL)
                .addLookupIndexItem(ItemsAA.ASTRAL_SHELL)
                .addPage(this.text("astral_shell", 0))
                .addPage(this.altar(AltarRecipesAA.ASTRAL_SHELL))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("rainy_season"), ResearchTier.LUMINANCE, 5, -3)
                .addDisplayItem(ItemsAA.RAINY_SEASON)
                .addLookupIndexItem(ItemsAA.RAINY_SEASON)
                .addPage(this.text("rainy_season", 0))
                .addPage(this.altar(AltarRecipesAA.RAINY_SEASON))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("where_stars_return"), ResearchTier.LUMINANCE, 2, 3.5F)
                .addDisplayItem(ItemsAA.WHERE_STARS_RETURN)
                .addLookupIndexItem(ItemsAA.WHERE_STARS_RETURN)
                .addPage(this.text("where_stars_return", 0))
                .addPage(this.altar(AltarRecipesAA.WHERE_STARS_RETURN))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("starblessed_ankh"), ResearchTier.LUMINANCE, 0, 1)
                .addDisplayItem(ItemsAA.STARBLESSED_ANKH)
                .addLookupIndexItem(ItemsAA.STARBLESSED_ANKH)
                .addPage(this.text("starblessed_ankh", 0))
                .addPage(this.altar(AltarRecipesAA.STARBLESSED_ANKH))
                .build(registrar);

        // Radiance chapter hub: Guiding Star at (5.0, -1.0) radiating to the 6 Artifact relic slots:
        //   Top-Right (6.8, -2.0): Axiomatic -> Libra
        //   Top       (5.0, -3.0): reserved
        //   Top-Left  (3.2, -2.0): reserved
        //   Bot-Left  (3.2,  0.0): reserved
        //   Bottom    (5.0,  1.0): Spectral  -> Astral Phantasm
        //   Bot-Right (6.8,  0.0): Astriform -> Sovereign
        ResearchNodeBuilder.create(AstralAddon.key("guiding_star"), ResearchTier.RADIANCE, 5.0F, -1.0F)
                .addDisplayItem(ItemsAA.GUIDING_STAR)
                .addLookupIndexItem(ItemsAA.GUIDING_STAR)
                .addConnectedNode(AstralAddon.key("libra"))
                .addConnectedNode(AstralAddon.key("sovereign"))
                .addConnectedNode(AstralAddon.key("spectral"))
                .addPage(this.text("guiding_star", 0))
                .addPage(this.text("guiding_star", 1))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("sovereign"), ResearchTier.RADIANCE, 6.8F, 0.0F)
                .addDisplayItem(ItemsAS.CONSTELLATION_PAPER)
                .addPage(this.text("sovereign", 0))
                .addPage(this.text("sovereign", 1))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("spectral"), ResearchTier.RADIANCE, 5.0F, 1.0F)
                .addDisplayItem(ItemsAS.CONSTELLATION_PAPER)
                .addPage(this.text("spectral", 0))
                .addPage(this.text("spectral", 1))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("libra"), ResearchTier.RADIANCE, 6.8F, -2.0F)
                .addDisplayItem(ItemsAA.LIBRA)
                .addLookupIndexItem(ItemsAA.LIBRA)
                .addPage(this.text("libra", 0))
                .addPage(this.text("libra", 1))
                .build(registrar);
    }

    @Override
    public String getName() {
        return "Stellar Mana Research";
    }

    private TomePageText text(String node, int page) {
        return new TomePageText("tome.research.node.astraladdon." + node + ".text." + page);
    }

    private TomePageRecipe altar(ResourceLocation recipe) {
        return TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), recipe);
    }
}
