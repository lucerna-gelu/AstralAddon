package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.block.BladeLightBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class BlocksAA {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AstralAddon.MODID);
    public static final DeferredBlock<BladeLightBlock> BLADE_LIGHT = BLOCKS.registerBlock(
            "blade_light", BladeLightBlock::new, BlockBehaviour.Properties.of().noCollission().noOcclusion()
                    .replaceable().noLootTable().randomTicks().lightLevel(state -> 12));

    private BlocksAA() {}
}
