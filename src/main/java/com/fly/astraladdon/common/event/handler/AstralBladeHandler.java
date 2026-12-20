package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.config.CreativeEquipmentRules;
import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.entity.AstralBladeCombat;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.item.AstralBladeItem;
import com.fly.astraladdon.common.lib.AltarRecipesAA;
import com.fly.astraladdon.common.lib.EntitiesAA;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class AstralBladeHandler {

    private AstralBladeHandler() {}

    public static void onBladeTooltip(ItemTooltipEvent event) {
        if (!event.getItemStack().is(ItemsAA.ASTRAL_BLADE)) return;
        // Append after the other tooltip providers, including vanilla advanced details.
        var lines = event.getToolTip();
        lines.add(Component.empty());
        lines.add(Component.translatable("item.astraladdon.astral_blade.lore.0").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.astraladdon.astral_blade.lore.1").withStyle(ChatFormatting.GRAY));
    }

    public static void onAltarStart(RecipeEvent.Altar.Start event) {
        boolean recall = event.getRecipe().id().equals(AltarRecipesAA.RECALL);
        if (!recall && !event.getRecipe().id().equals(AltarRecipesAA.ASTRAL_BLADE)) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        UUID ownerId = event.getActiveRecipe().getPlayerUUID();
        if (server == null || ownerId == null) {
            event.setCanceled(true);
            return;
        }
        var bindings = AstralBladeBindings.get(server);
        if (recall ? bindings.getStowedItem(ownerId) == null : bindings.getBlade(ownerId) != null) {
            event.setCanceled(true);
            ServerPlayer player = server.getPlayerList().getPlayer(ownerId);
            if (player != null) {
                String reason = !recall ? "already_bound" : bindings.getBlade(ownerId) == null ? "no_blade" : "already_active";
                player.displayClientMessage(Component.translatable("message.astraladdon.astral_blade." + reason), true);
            }
        }
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        AstralBladeCombat.tickWard(player);
        if (!canUse(player)) return;
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        UUID ownerId = player.getUUID();
        UUID bladeId = bindings.getBlade(ownerId);
        if (bladeId != null && bindings.getStowedItem(ownerId) == null && level.getEntity(bladeId) == null) {
            if (spawnBlade(player, bladeId, null) && player.tickCount > 5) {
                SoundsAA.play(level, player.getX(), player.getEyeY(), player.getZ(),
                        SoundsAA.ASTRAL_BLADE_RELEASE, SoundSource.PLAYERS, 0.84F, 1.0F);
            }
        }
    }

    public static void onBladeToss(ItemTossEvent event) {
        var entity = event.getEntity();
        var stack = entity.getItem();
        // Only intentional throws carry a thrower. /give also creates a cosmetic, ownerless drop.
        if (!stack.is(ItemsAA.ASTRAL_BLADE) || !(event.getPlayer() instanceof ServerPlayer player)
                || entity.getOwner() != player || !player.isAlive() || player.isSpectator()) {
            return;
        }
        // Keep the existing Q-drop behavior: discard spare blanks, but leave another owner's
        // dropped token available for its owner to recover.
        if (canUse(player) && (throwBlade(player, stack, entity.position()) || AstralBladeItem.isUnbound(stack))) {
            event.setCanceled(true);
        }
    }

    public static boolean canUse(ServerPlayer player) {
        return !CreativeEquipmentRules.requiresCosts(player) || StellarMana.canUseEquipment(player);
    }

    public static boolean throwBlade(ServerPlayer player, ItemStack stack, Vec3 from) {
        if (!stack.is(ItemsAA.ASTRAL_BLADE) || !player.isAlive() || player.isSpectator()) return false;
        if (!canUse(player)) {
            player.displayClientMessage(Component.translatable("message.astraladdon.equipment.needs_attunement"), true);
            return false;
        }
        var bindings = AstralBladeBindings.get(player.serverLevel().getServer());
        UUID owner = player.getUUID();
        if (AstralBladeItem.isUnbound(stack)) {
            if (!bindings.bind(owner, CrystalAttributesComponent.defaultEmpty())) {
                player.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.already_bound"), true);
                return false;
            }
            player.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.bound"), true);
        } else if (!AstralBladeItem.release(stack, player)) {
            player.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.invalid_item"), true);
            return false;
        }
        // The binding is active now. onPlayerTick retries if the entity cannot spawn this tick.
        spawnBlade(player, bindings.getBlade(owner), from);
        SoundsAA.play(player.serverLevel(), from.x, from.y, from.z,
                SoundsAA.ASTRAL_BLADE_RELEASE, SoundSource.PLAYERS, 0.84F, 1.0F);
        return true;
    }

    public static boolean stowBlade(ServerPlayer player, AstralBladeEntity blade) {
        AstralBladeBindings bindings = AstralBladeBindings.get(player.serverLevel().getServer());
        UUID ownerId = player.getUUID();
        UUID activeBlade = bindings.getBlade(ownerId);
        if (blade.isRemoved() || blade.isAttuning() || !blade.getUUID().equals(activeBlade) || bindings.getStowedItem(ownerId) != null) {
            return false;
        }

        Inventory inventory = player.getInventory();
        int slot = player.getMainHandItem().isEmpty() ? inventory.selected : inventory.getFreeSlot();
        if (slot < 0) {
            player.displayClientMessage(Component.translatable("message.astraladdon.astral_blade.inventory_full"), true);
            return false;
        }

        UUID itemId = UUID.randomUUID();
        var stack = AstralBladeItem.create(ownerId, player.getGameProfile().getName(), itemId,
                bindings.getSlots(ownerId, activeBlade), bindings.getAttributes(ownerId, activeBlade),
                BladeAttunementPerks.capacity(player), BladePlayerBonuses.capture(player));
        if (!bindings.stow(ownerId, activeBlade, itemId)) {
            return false;
        }
        inventory.setItem(slot, stack);
        inventory.setChanged();
        SoundsAA.play(player.serverLevel(), blade.getX(), blade.getY(), blade.getZ(),
                SoundsAA.ASTRAL_BLADE_STOW, SoundSource.PLAYERS, 0.76F, 1.0F);
        blade.discard();
        return true;
    }

    public static boolean unbindBlade(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var bindings = AstralBladeBindings.get(level.getServer());
        UUID owner = player.getUUID();
        if (bindings.getStowedItem(owner) != null) {
            // Check the token before revoking it. Leave unbound creative items and other owners' blades alone.
            player.getInventory().clearOrCountMatchingItems(stack -> AstralBladeItem.isBoundTo(stack, level, owner),
                    -1, player.inventoryMenu.getCraftSlots());
            player.containerMenu.broadcastChanges();
            player.inventoryMenu.slotsChanged(player.getInventory());
        }
        UUID bladeId = bindings.unbind(owner);
        if (bladeId == null) return false;
        for (ServerLevel dimension : level.getServer().getAllLevels()) {
            if (dimension.getEntity(bladeId) instanceof AstralBladeEntity blade) blade.discard();
        }
        AstralBladeCombat.clearOwnerEffects(player);
        return true;
    }

    public static boolean summonBlade(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !canUse(player)) return false;
        var bindings = AstralBladeBindings.get(player.serverLevel().getServer());
        UUID owner = player.getUUID();
        if (bindings.getBlade(owner) == null) {
            bindings.bind(owner, CrystalAttributesComponent.defaultEmpty());
        } else {
            bindings.recall(owner);
        }
        UUID bladeId = bindings.getBlade(owner);
        boolean active = player.serverLevel().getEntity(bladeId) instanceof AstralBladeEntity || spawnBlade(player, bladeId, null);
        if (active) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                    SoundsAA.ASTRAL_BLADE_RELEASE, SoundSource.PLAYERS, 0.84F, 1.0F);
        }
        return active;
    }

    private static boolean spawnBlade(ServerPlayer player, UUID bladeId, @Nullable Vec3 from) {
        ServerLevel level = player.serverLevel();
        AstralBladeEntity blade = EntitiesAA.ASTRAL_BLADE.get().create(level);
        if (blade == null) {
            return false;
        }
        blade.initialize(player, bladeId);
        if (from != null) {
            blade.setPos(from);
        }
        return level.addFreshEntity(blade);
    }
}
