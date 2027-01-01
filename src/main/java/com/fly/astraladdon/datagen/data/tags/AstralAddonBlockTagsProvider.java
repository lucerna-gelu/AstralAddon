package com.fly.astraladdon.datagen.data.tags;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.RadianceBeamPath;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import java.util.concurrent.CompletableFuture;

public class AstralAddonBlockTagsProvider extends BlockTagsProvider {

    public AstralAddonBlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
                                        ExistingFileHelper fileHelper) {
        super(output, lookupProvider, AstralAddon.MODID, fileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        this.tag(RadianceBeamPath.PASSABLE)
                .add(Blocks.ICE, Blocks.FROSTED_ICE, Blocks.HONEY_BLOCK, Blocks.SLIME_BLOCK)
                .addTag(BlockTags.LEAVES)
                .addOptionalTag(Tags.Blocks.GLASS_BLOCKS.location())
                .addOptionalTag(Tags.Blocks.GLASS_PANES.location());
    }
}
