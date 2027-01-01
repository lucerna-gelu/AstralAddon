package com.fly.astraladdon.datagen.data.tags;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.ItemsAA;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

public class AstralAddonItemTagsProvider extends ItemTagsProvider {

    public AstralAddonItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
                                       ExistingFileHelper fileHelper) {
        super(output, lookupProvider, CompletableFuture.completedFuture(TagLookup.empty()), AstralAddon.MODID, fileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        this.tag(curiosTag("charm"))
                .add(ItemsAA.BOTTLED_STARS.get())
                .add(ItemsAA.ASTRAL_SHELL.get())
                .add(ItemsAA.WHERE_STARS_RETURN.get());
        this.tag(curiosTag("back"))
                .add(ItemsAA.CELESTIAL_MANTLE.get());
        this.tag(curiosTag("head"))
                .add(ItemsAA.NIGHT_HUNTER_CROWN.get());
        this.tag(curiosTag("necklace"))
                .add(ItemsAA.STARBLESSED_ANKH.get());
        this.tag(ItemTags.ARROWS).add(ItemsAA.STARLIGHT_ARROW.get());
    }

    private static TagKey<Item> curiosTag(String slot) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("curios", slot));
    }
}
