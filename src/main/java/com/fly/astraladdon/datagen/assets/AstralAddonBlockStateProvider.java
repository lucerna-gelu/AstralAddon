package com.fly.astraladdon.datagen.assets;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.BlocksAA;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public final class AstralAddonBlockStateProvider extends BlockStateProvider {

    public AstralAddonBlockStateProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, AstralAddon.MODID, existingFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        simpleBlock(BlocksAA.BLADE_LIGHT.get(), models().getBuilder("blade_light"));
    }
}
