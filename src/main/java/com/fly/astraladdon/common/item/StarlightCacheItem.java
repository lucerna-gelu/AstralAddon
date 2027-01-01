package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.LootTablesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.List;

public class StarlightCacheItem extends Item {

    public StarlightCacheItem(Properties properties) {
        super(properties);
    }

    // Only the dimension belongs on the stack; per-drop seed or chest data would prevent stacking.
    public static ItemStack create(ResourceKey<Level> dimension) {
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", dimension.location().toString());
        ItemStack stack = ItemsAA.STARLIGHT_CACHE.toStack();
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server)) return InteractionResultHolder.success(held);
        // Old saves already contain the exact items promised at drop time.
        ItemContainerContents sealed = held.get(DataComponents.CONTAINER);
        List<ItemStack> loot = sealed != null
                ? sealed.nonEmptyStream().map(ItemStack::copy).toList()
                : roll(server, player, held);
        if (loot.isEmpty() && sealed == null) {
            player.displayClientMessage(Component.translatable("item.astraladdon.starlight_cache.unavailable"), true);
            return InteractionResultHolder.fail(held);
        }
        held.shrink(1);
        for (ItemStack item : loot) {
            player.getInventory().placeItemBackInInventory(item);
        }
        SoundsAA.play(level, player.getX(), player.getY() + 0.8D, player.getZ(),
                SoundsAA.STARLIGHT_CACHE_OPEN, SoundSource.PLAYERS,
                0.88F, 0.98F + level.random.nextFloat() * 0.06F);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            boolean legacy = tag.contains("source");
            String id = tag.getString(legacy ? "source" : "dimension");
            String prefix = "item.astraladdon.starlight_cache." + (legacy ? "" : "dimension.");
            MutableComponent source = Component.translatableWithFallback(
                    prefix + id.replace(':', '.').replace('/', '.'), id);
            tooltip.add(source.withStyle(ChatFormatting.GOLD));
        }
    }

    private static List<ItemStack> roll(ServerLevel level, Player player, ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        // Unmarked creative copies use the opening dimension.
        ResourceLocation id = data == null ? level.dimension().location()
                : ResourceLocation.tryParse(data.copyTag().getString("dimension"));
        if (id == null) return List.of();
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, id);
        List<ResourceKey<LootTable>> chests = LootTablesAA.CHESTS.getOrDefault(dimension, List.of());
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, player.position())
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .withLuck(player.getLuck())
                .create(LootContextParamSets.CHEST);
        for (int attempt = 0; attempt < 3; attempt++) {
            ResourceKey<LootTable> key = chests.isEmpty()
                    ? LootTablesAA.bladeTreasure(dimension)
                    : chests.get(level.random.nextInt(chests.size()));
            LootTable table = level.getServer().reloadableRegistries().getLootTable(key);
            if (table == LootTable.EMPTY) continue;
            List<ItemStack> loot = table.getRandomItems(params);
            if (!loot.isEmpty()) return loot;
        }
        return List.of();
    }
}
