package com.fly.astraladdon.datagen.data.item;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.ItemsAA;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.ItemTags;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

public final class AstralAddonItemTagsProvider extends ItemTagsProvider {
    public AstralAddonItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries,
                                      ExistingFileHelper existingFiles) {
        super(output, registries, CompletableFuture.completedFuture(TagLookup.empty()), AstralAddon.MODID, existingFiles);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        tag(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("curios", "charm")))
                .add(ItemsAA.BOTTLED_STARS.get())
                .add(ItemsAA.ASTRAL_SHELL.get())
                .add(ItemsAA.WHERE_STARS_RETURN.get());
        tag(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("curios", "back")))
                .add(ItemsAA.CELESTIAL_MANTLE.get());
        tag(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("curios", "head")))
                .add(ItemsAA.NIGHT_HUNTER_CROWN.get());
        tag(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("curios", "necklace")))
                .add(ItemsAA.STARBLESSED_ANKH.get());
        tag(ItemTags.ARROWS).add(ItemsAA.STARLIGHT_ARROW.get());
    }
}
