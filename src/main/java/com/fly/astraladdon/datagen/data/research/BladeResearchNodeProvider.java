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

public final class BladeResearchNodeProvider extends ResearchNodeDataProvider {
    public BladeResearchNodeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    public void registerResearchNodes(HolderLookup.Provider registries, Consumer<ResearchNode> registrar) {
        ResearchNodeBuilder.create(AstralAddon.key("celestial_forging"), ResearchTier.RESONANCE, 3, 3)
                .addDisplayItem(ItemsAA.ASTRAL_BLADE)
                .addLookupIndexItem(ItemsAA.ASTRAL_BLADE)
                .addPage(text("celestial_forging", 0))
                .addPage(altar(AltarRecipesAA.ASTRAL_BLADE))
                .addPage(text("celestial_forging", 1))
                .addPage(altar(AltarRecipesAA.REFORGE))
                .addPage(text("celestial_forging", 2))
                .addPage(altar(AltarRecipesAA.RECALL))
                .build(registrar);

        ResearchNodeBuilder.create(AstralAddon.key("resonant_blade"), ResearchTier.LUMINANCE, 4, 1)
                .addDisplayItem(ItemsAA.ASTRAL_BLADE)
                .addPage(text("resonant_blade", 0))
                .addPage(altar(AltarRecipesAA.focus(BladeAttunement.DISCIDIA)))
                .addPage(text("resonant_blade", 1))
                .addPage(text("resonant_blade", 2))
                .addPage(text("resonant_blade", 3))
                .addPage(text("resonant_blade", 4))
                .build(registrar);
    }

    private static TomePageText text(String node, int index) {
        return new TomePageText("tome.research.node.astraladdon." + node + ".text." + index);
    }

    private static TomePageRecipe altar(ResourceLocation recipe) {
        return TomePageRecipe.of(RecipeTypesAS.ALTAR_CRAFTING_TYPE.getKey(), recipe);
    }

    @Override
    public String getName() {
        return "Astral Blade Research";
    }
}
