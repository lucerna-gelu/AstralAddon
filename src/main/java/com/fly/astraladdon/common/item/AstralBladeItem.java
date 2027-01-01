package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.attunement.BladeCombatStats;
import com.fly.astraladdon.common.attunement.BladeSocket;
import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import com.fly.astraladdon.common.util.tooltip.BladeAttunementsTooltip;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class AstralBladeItem extends Item {

    public AstralBladeItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(UUID ownerId, String ownerName, UUID itemId, List<BladeSocket> slots,
                                   CrystalAttributesComponent attributes, int capacity, BladePlayerBonuses bonuses) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("owner", ownerId);
        tag.putString("owner_name", ownerName);
        tag.putUUID("stowed_item", itemId);
        BladeSocket.write(tag, slots);
        tag.putInt("capacity", capacity);
        bonuses.writeTooltip(tag);
        ItemStack stack = ItemsAA.ASTRAL_BLADE.toStack();
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, attributes);
        return stack;
    }

    public static boolean crowned(ItemStack stack) {
        return stack.is(ItemsAA.ASTRAL_BLADE) && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag().contains("crown_mask");
    }

    public static void markCrowned(ItemStack stack, int mask) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (mask == 0) {
                tag.remove("crown_mask");
            } else {
                tag.putInt("crown_mask", mask);
            }
        });
    }

    public static boolean isBoundTo(ItemStack stack, ServerLevel level, UUID ownerId) {
        StoredBlade blade = currentBlade(stack, level);
        return blade != null && ownerId.equals(blade.owner());
    }

    public static boolean release(ItemStack stack, ServerPlayer player) {
        StoredBlade blade = readStowedBlade(stack);
        return blade != null && player.getUUID().equals(blade.owner())
                && AstralBladeBindings.get(player.serverLevel().getServer()).release(blade.owner(), blade.token());
    }

    public static boolean isUnbound(ItemStack stack) {
        return stack.is(ItemsAA.ASTRAL_BLADE) && !stack.has(DataComponents.CUSTOM_DATA)
                && !stack.has(DataComponentsAS.CRYSTAL_ATTRIBUTES);
    }

    @Override
    public Component getName(ItemStack stack) {
        return crowned(stack) ? Component.translatable("item.astraladdon.sovereign") : super.getName(stack);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        if (!(player instanceof ServerPlayer owner)
                || !AstralBladeHandler.throwBlade(owner, stack, owner.getEyePosition().add(0.0D, -0.3D, 0.0D))) {
            return InteractionResultHolder.fail(stack);
        }
        // A stow token is single-use even in creative. Only consume it after the server accepts it.
        stack.shrink(1);
        return InteractionResultHolder.consume(stack);
    }

    // Also cover direct interactions initiated by other mods outside the normal client input path.
    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity target) {
        this.use(player.level(), player, InteractionHand.MAIN_HAND);
        return true;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        return player == null ? InteractionResult.FAIL : this.use(context.getLevel(), player, context.getHand()).getResult();
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        // Crystal property lines are inserted directly after the item name.
        CrystalAttributesComponent attributes = stack.get(DataComponentsAS.CRYSTAL_ATTRIBUTES);
        if (attributes != null && !attributes.isEmpty()) {
            tooltip.add(Component.empty());
        }
        BladeAttunementsTooltip details = bladeTooltip(stack, tag);
        details.appendStats(tooltip);
        tooltip.add(Component.empty());
        if (tag.contains("capacity")) {
            int remaining = tag.getInt("capacity") - BladeSocket.focusedCount(details.slots());
            tooltip.add(Component.translatable("item.astraladdon.astral_blade.remaining_slots", remaining)
                    .withStyle(remaining < 0 ? ChatFormatting.RED : ChatFormatting.GOLD));
            tooltip.add(Component.empty());
        }
        if (isUnbound(stack)) {
            tooltip.add(Component.translatable("item.astraladdon.astral_blade.unbound").withStyle(ChatFormatting.GRAY));
        } else {
            String name = tag.getString("owner_name");
            MutableComponent line = name.isBlank()
                    ? Component.translatable("item.astraladdon.astral_blade.soulbound")
                    : Component.translatable("item.astraladdon.astral_blade.owner", name);
            tooltip.add(line.withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("item.astraladdon.astral_blade.release",
                Component.keybind("key.attack"), Component.keybind("key.use"), Component.keybind("key.drop"))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.astraladdon.astral_blade.recall",
                Component.keybind(AstralBladeHandler.RECALL_KEY), Component.keybind("key.use"))
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return Optional.empty();
        BladeAttunementsTooltip tooltip = bladeTooltip(stack, data.copyTag());
        return tooltip.slots().isEmpty() && tooltip.stats().mask() == 0 ? Optional.empty() : Optional.of(tooltip);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(level instanceof ServerLevel serverLevel) || isUnbound(stack)) return;
        StoredBlade blade = currentBlade(stack, serverLevel);
        if (blade == null) {
            stack.setCount(0);
        } else if (entity instanceof ServerPlayer player && player.getUUID().equals(blade.owner())
                && player.tickCount % 10 == 0) {
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null) return;
            @SuppressWarnings("deprecation")
            CompoundTag unsafe = data.getUnsafe();
            int capacity = BladeAttunementPerks.capacity(player);
            BladePlayerBonuses bonuses = BladePlayerBonuses.capture(player);
            AstralBladeBindings bindings = AstralBladeBindings.get(serverLevel.getServer());
            if (bindings.isCrowned(blade.owner()) != unsafe.contains("crown_mask")
                    || unsafe.getInt("crown_mask") != bindings.bonus(blade.owner())) {
                markCrowned(stack, bindings.bonus(blade.owner()));
            }
            if (!unsafe.contains("capacity") || unsafe.getInt("capacity") != capacity
                    || !bonuses.equals(BladePlayerBonuses.readTooltip(unsafe))) {
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                    tag.putInt("capacity", capacity);
                    bonuses.writeTooltip(tag);
                });
            }
        }
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!(entity.level() instanceof ServerLevel level) || isUnbound(stack)) return false;
        StoredBlade blade = currentBlade(stack, level);
        if (blade == null) {
            entity.discard();
            return true;
        }
        // A broken container or a death drop cannot choose a new owner.
        entity.setTarget(blade.owner());
        return false;
    }

    private static BladeAttunementsTooltip bladeTooltip(ItemStack stack, CompoundTag tag) {
        List<BladeSocket> stored = BladeSocket.read(tag);
        CrystalAttributesComponent attributes = stack.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES,
                CrystalAttributesComponent.defaultEmpty());
        List<BladeSocket> available = tag.contains("capacity")
                ? BladeSocket.available(stored, tag.getInt("capacity")) : stored;
        return new BladeAttunementsTooltip(stored,
                new BladeCombatStats(attributes, available, BladePlayerBonuses.readTooltip(tag), tag.getInt("crown_mask")));
    }

    @Nullable
    private static StoredBlade currentBlade(ItemStack stack, ServerLevel level) {
        StoredBlade blade = readStowedBlade(stack);
        return blade != null && AstralBladeBindings.get(level.getServer()).isCurrentItem(blade.owner(), blade.token())
                ? blade : null;
    }

    @Nullable
    private static StoredBlade readStowedBlade(ItemStack stack) {
        if (!stack.is(ItemsAA.ASTRAL_BLADE)) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        @SuppressWarnings("deprecation")
        CompoundTag tag = data.getUnsafe();
        if (!tag.hasUUID("owner") || !tag.hasUUID("stowed_item")) return null;
        return new StoredBlade(tag.getUUID("owner"), tag.getUUID("stowed_item"));
    }

    private record StoredBlade(UUID owner, UUID token) {}
}
