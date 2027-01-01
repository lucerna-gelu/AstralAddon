package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import hellfirepvp.astralsorcery.common.lib.LootTablesAS;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.List;
import java.util.Map;

import static net.minecraft.world.level.storage.loot.BuiltInLootTables.*;

public class LootTablesAA {

    public static final Map<ResourceKey<Level>, List<ResourceKey<LootTable>>> CHESTS = Map.of(
            Level.OVERWORLD, List.of(SIMPLE_DUNGEON, ABANDONED_MINESHAFT, DESERT_PYRAMID, JUNGLE_TEMPLE,
                    SHIPWRECK_TREASURE, BURIED_TREASURE, ANCIENT_CITY, STRONGHOLD_CORRIDOR, WOODLAND_MANSION,
                    TRIAL_CHAMBERS_INTERSECTION, LootTablesAS.SHRINE_CHEST, LootTablesAS.SHRINE_CHEST_SMALL),
            Level.NETHER, List.of(NETHER_BRIDGE, BASTION_OTHER, BASTION_BRIDGE, BASTION_HOGLIN_STABLE, BASTION_TREASURE),
            Level.END, List.of(END_CITY_TREASURE));

    public static boolean hasTreasure(ServerLevel level) {
        return CHESTS.containsKey(level.dimension()) || level.getServer().reloadableRegistries()
                .getLootTable(bladeTreasure(level.dimension())) != LootTable.EMPTY;
    }

    public static ResourceKey<LootTable> bladeTreasure(ResourceKey<Level> dimension) {
        ResourceLocation id = dimension.location();
        return ResourceKey.create(Registries.LOOT_TABLE,
                AstralAddon.key("gameplay/blade_treasure/" + id.getNamespace() + "/" + id.getPath()));
    }
}
