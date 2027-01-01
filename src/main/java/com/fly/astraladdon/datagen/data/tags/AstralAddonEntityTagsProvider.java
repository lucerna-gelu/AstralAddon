package com.fly.astraladdon.datagen.data.tags;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.EntitiesAA;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.EntityTypeTagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

public class AstralAddonEntityTagsProvider extends EntityTypeTagsProvider {

    private static final TagKey<EntityType<?>> CARRY_ON_ENTITY_BLACKLIST =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("carryon", "entity_blacklist"));

    public AstralAddonEntityTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
                                         ExistingFileHelper fileHelper) {
        super(output, lookupProvider, AstralAddon.MODID, fileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        this.tag(CARRY_ON_ENTITY_BLACKLIST).add(EntitiesAA.ASTRAL_BLADE.get());
    }
}
