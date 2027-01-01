package com.fly.astraladdon.datagen.assets;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.lib.BlocksAA;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

public class AstralAddonBlockStateProvider extends BlockStateProvider {

    public AstralAddonBlockStateProvider(PackOutput output, ExistingFileHelper fileHelper) {
        super(output, AstralAddon.MODID, fileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        this.simpleBlock(BlocksAA.BLADE_LIGHT.get(), this.models().getBuilder("blade_light"));
    }
}
