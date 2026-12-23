package com.fly.astraladdon.datagen.data.entity;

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

public final class AstralAddonEntityTagsProvider extends EntityTypeTagsProvider {

    private static final TagKey<EntityType<?>> CARRY_ON_ENTITY_BLACKLIST =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("carryon", "entity_blacklist"));

    public AstralAddonEntityTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries,
                                        ExistingFileHelper existingFiles) {
        super(output, registries, AstralAddon.MODID, existingFiles);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        tag(CARRY_ON_ENTITY_BLACKLIST).add(EntitiesAA.ASTRAL_BLADE.get());
    }
}
