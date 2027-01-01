package com.fly.astraladdon.datagen.data.perks;

import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.lib.types.PerkTypesAS;
import hellfirepvp.astralsorcery.common.perk.data.builder.PerkDataBuilder;
import hellfirepvp.astralsorcery.common.perk.data.builder.PerkDataProvider;
import hellfirepvp.astralsorcery.common.perk.tree.PerkCategory;
import hellfirepvp.astralsorcery.common.perk.tree.perk.MajorPerk;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public class BladeAttunementPerkProvider extends PerkDataProvider {

    public BladeAttunementPerkProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    public void registerPerks(HolderLookup.Provider registries, Consumer<BuiltPerk> registrar) {
        for (BladeAttunementPerks.Slot node : BladeAttunementPerks.NODES) {
            PerkDataBuilder<MajorPerk> builder = PerkDataBuilder.builder(PerkTypesAS.MAJOR_PERK)
                    .create(node.id(), node.x(), node.y())
                    .setCategory(PerkCategory.DEFAULT)
                    .setNameKey("perk.astraladdon.blade_attunement_slot");
            if (node.index() > 0) {
                builder.connect(AstralSorcery.key("travel_" + (node.index() - 1)));
            }
            builder.build(registrar);
        }
    }

    @Override
    public String getName() {
        return "Astral Blade Perks";
    }
}
