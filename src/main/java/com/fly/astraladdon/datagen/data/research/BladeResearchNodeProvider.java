package com.fly.astraladdon.datagen.data.research;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.lib.AltarRecipesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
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

public class BladeResearchNodeProvider extends ResearchNodeDataProvider {

    public BladeResearchNodeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    public void registerResearchNodes(HolderLookup.Provider registries, Consumer<ResearchNode> registrar) {
        ResearchNodeBuilder.create(AstralAddon.key("celestial_forging"), ResearchTier.RESONANCE, 3, 3)
                .addDisplayItem(ItemsAA.ASTRAL_BLADE)
                .addLookupIndexItem(ItemsAA.ASTRAL_BLADE)
                .addPage(this.text("celestial_forging", 0))
                .addPage(this.altar(AltarRecipesAA.ASTRAL_BLADE))
                .addPage(this.text("celestial_forging", 1))
                .addPage(this.altar(AltarRecipesAA.REFORGE))
                .addPage(this.text("celestial_forging", 2))
                .addPage(this.altar(AltarRecipesAA.RECALL))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("resonant_blade"), ResearchTier.LUMINANCE, 4, 1)
                .addDisplayItem(ItemsAA.ASTRAL_BLADE)
                .addPage(this.text("resonant_blade", 0))
                .addPage(this.altar(AltarRecipesAA.focus(BladeAttunement.DISCIDIA)))
                .addPage(this.text("resonant_blade", 1))
                .addPage(this.text("resonant_blade", 2))
                .addPage(this.text("resonant_blade", 3))
                .addPage(this.text("resonant_blade", 4))
                .build(registrar);
    }

    @Override
    public String getName() {
        return "Astral Blade Research";
    }

    private TomePageText text(String node, int page) {
        return new TomePageText("tome.research.node.astraladdon." + node + ".text." + page);
    }

    private TomePageRecipe altar(ResourceLocation recipe) {
        return TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), recipe);
    }
}
