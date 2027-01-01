package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

public class DataMapsAA {

    public static final DataMapType<Item, Integer> BOW_DRAW_TICKS = createBowDrawTicks();

    public static void register(RegisterDataMapTypesEvent event) {
        event.register(BOW_DRAW_TICKS);
    }

    private static DataMapType<Item, Integer> createBowDrawTicks() {
        Codec<Integer> drawTicks = Codec.intRange(4, 200);
        return DataMapType.builder(AstralAddon.key("bow_draw_ticks"), Registries.ITEM, drawTicks)
                .synced(drawTicks, false)
                .build();
    }
}
