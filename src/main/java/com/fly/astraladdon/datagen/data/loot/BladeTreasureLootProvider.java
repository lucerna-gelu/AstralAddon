package com.fly.astraladdon.datagen.data.loot;

import com.fly.astraladdon.common.lib.LootTablesAA;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

import java.util.concurrent.CompletableFuture;

public class BladeTreasureLootProvider implements DataProvider {

    private final PackOutput.PathProvider output;
    private final CompletableFuture<HolderLookup.Provider> registries;

    public BladeTreasureLootProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        this.output = output.createRegistryElementsPathProvider(Registries.LOOT_TABLE);
        this.registries = registries;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        return this.registries.thenCompose(lookup -> CompletableFuture.allOf(LootTablesAA.CHESTS.entrySet().stream().map(entry -> {
            LootPool.Builder pool = LootPool.lootPool().setRolls(ConstantValue.exactly(1F));
            entry.getValue().forEach(chest -> pool.add(NestedLootTable.lootTableReference(chest)));
            LootTable table = LootTable.lootTable().setParamSet(LootContextParamSets.CHEST).withPool(pool).build();
            return DataProvider.saveStable(cache, lookup, LootTable.DIRECT_CODEC, table,
                    this.output.json(LootTablesAA.bladeTreasure(entry.getKey()).location()));
        }).toArray(CompletableFuture[]::new)));
    }

    @Override
    public String getName() {
        return "Astral Blade Chest Loot";
    }
}
