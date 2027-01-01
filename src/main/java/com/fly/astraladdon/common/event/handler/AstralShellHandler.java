package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.config.CreativeEquipmentRules;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.item.AstralShellItem;
import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.mana.StellarMana;
import com.mojang.datafixers.util.Pair;
import hellfirepvp.astralsorcery.common.item.base.ItemStackEquipmentReference;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.util.thread.EffectiveSide;
import net.neoforged.neoforge.common.util.LogicalSidedProvider;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;

public class AstralShellHandler {

    private static final ResourceLocation ARMOR_MODIFIER_ID = AstralAddon.key("astral_shell_armor");
    private static final ResourceLocation TOUGHNESS_MODIFIER_ID = AstralAddon.key("astral_shell_toughness");
    private static final ResourceLocation KNOCKBACK_MODIFIER_ID = AstralAddon.key("astral_shell_knockback");
    private static final EquipmentSlot[] REPAIR_SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final int REPAIR_INTERVAL = 10;
    private static final int MAX_REPAIR_PER_ITEM = 5;
    private static final int ARMOR_UPKEEP_INTERVAL = 20;

    @Nullable
    private static volatile BiFunction<Level, UUID, Player> clientPlayerResolver;

    public static void setClientPlayerResolver(BiFunction<Level, UUID, Player> resolver) {
        clientPlayerResolver = resolver;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!player.isAlive()) return;
        boolean equipped = AstralShellItem.isEquipped(player);
        boolean armorActive = player instanceof ServerPlayer serverPlayer
                ? updateArmorPower(serverPlayer, equipped)
                : equipped && hasArmorPower(player);
        if (armorActive) {
            // ItemStack.isEnchantable() is false on already-enchanted items, so base reference ticking
            // skips them; tag worn armor on both sides so tooltips and combat stay synced.
            UUID playerId = player.getUUID();
            for (EquipmentSlot slot : AstralShellItem.ARMOR_SLOTS) {
                ItemStack worn = player.getItemBySlot(slot);
                if (!worn.isEmpty()) {
                    ItemStackEquipmentReference.setEquipmentReference(worn, playerId, slot);
                }
            }
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        syncAttributes(serverPlayer, armorActive);
        if (!equipped || serverPlayer.isSpectator() || serverPlayer.tickCount % REPAIR_INTERVAL != 0
                || !canUseManaAbilities(serverPlayer)) {
            return;
        }
        repairBlessedEquipment(serverPlayer);
    }

    public static boolean hasActiveArmor(Player player) {
        return AstralShellItem.isEquipped(player) && hasArmorPower(player);
    }

    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getSlot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR
                || !(event.getEntity() instanceof ServerPlayer player)
                || !player.isAlive() || player.tickCount <= 2
                || !hasActiveArmor(player)) {
            return;
        }
        ItemStack from = event.getFrom();
        ItemStack to = event.getTo();
        if (from.isEmpty() && to.isEmpty()) return;
        // Ignore durability repair or metadata updates on the same armor piece.
        if (!from.isEmpty() && !to.isEmpty() && ItemStack.isSameItem(from, to)) return;

        if (!to.isEmpty()) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getY() + 0.9, player.getZ(),
                    SoundsAA.ASTRAL_SHELL_ARMOR_INFUSE, SoundSource.PLAYERS,
                    0.72F, 0.96F + player.getRandom().nextFloat() * 0.08F);
        } else {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getY() + 0.9, player.getZ(),
                    SoundsAA.ASTRAL_SHELL_ARMOR_RELEASE, SoundSource.PLAYERS,
                    0.68F, 0.96F + player.getRandom().nextFloat() * 0.08F);
        }
    }

    public static SlotBonus slotBonus(Player player, EquipmentSlot slot) {
        double armor = AstralShellItem.armorBonus(slot);
        double toughness = AstralShellItem.toughnessBonus(slot);
        double knockback = 0.0;
        double wornMult = ModConfigAA.astralShellWornArmorBonusMultiplier();
        ItemStack worn = player.getItemBySlot(slot);
        if (!worn.isEmpty() && wornMult > 0.0) {
            double[] wornStats = wornArmorStats(worn, slot);
            armor += wornStats[0] * wornMult;
            toughness += wornStats[1] * wornMult;
            knockback += wornStats[2] * wornMult;
        }
        return new SlotBonus(armor, toughness, knockback);
    }

    public static void doubleArmorEnchantments(ItemEnchantments.Mutable enchants, ItemStack hostStack,
                                               Predicate<Holder<Enchantment>> filter) {
        if (!ModConfigAA.astralShellDoubleArmorEnchantments() || hostStack.isEmpty()) return;
        Pair<UUID, EquipmentSlot> reference = ItemStackEquipmentReference.getEquipmentReference(hostStack);
        if (reference == null) return;
        EquipmentSlot slot = reference.getSecond();
        if (slot == null || slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) return;

        Player player = resolvePlayer(reference.getFirst());
        if (player == null || !hasActiveArmor(player)) return;
        ItemStack equipped = player.getItemBySlot(slot);
        if (!ItemStack.isSameItemSameComponents(equipped, hostStack)) return;

        if (enchants.keySet().isEmpty()) return;
        for (Holder<Enchantment> ench : List.copyOf(enchants.keySet())) {
            if (!filter.test(ench) || ench.is(EnchantmentTags.CURSE) || ench.value().getMaxLevel() <= 1) continue;
            int level = enchants.getLevel(ench);
            if (level > 0) {
                enchants.set(ench, Math.min(255, level * 2));
            }
        }
    }

    public static int absorbDurabilityLoss(ServerPlayer player, ItemStack stack, int damage) {
        if (damage <= 0 || !AstralShellItem.isEquipped(player) || !canUseManaAbilities(player)
                || !isBlessedItem(player, stack)) {
            return damage;
        }
        double durPerGlimmer = ModConfigAA.astralShellDurabilityPerGlimmer();
        boolean free = !Double.isFinite(durPerGlimmer);
        int affordable = free ? Integer.MAX_VALUE
                : Mth.floor(StellarManaHandler.availableGlimmer(player) * durPerGlimmer + 1.0E-6);
        int prevented = Math.min(damage, affordable);
        if (prevented <= 0) return damage;
        double cost = free ? 0.0 : prevented / durPerGlimmer;
        if (StellarManaHandler.spendForShellGuard(player, cost)) {
            return damage - prevented;
        }
        return damage;
    }

    @Nullable
    public static EquipmentSlot equippedArmorSlot(Player player, ItemStack stack) {
        if (player == null || stack.isEmpty()) return null;
        for (EquipmentSlot slot : AstralShellItem.ARMOR_SLOTS) {
            if (player.getItemBySlot(slot) == stack) return slot;
        }
        return null;
    }

    public static boolean isBlessedHeld(Player player, ItemStack stack) {
        if (player == null || stack.isEmpty() || !stack.isDamageableItem()) return false;
        return player.getMainHandItem() == stack || player.getOffhandItem() == stack;
    }

    public static boolean isBlessedItem(Player player, ItemStack stack) {
        return equippedArmorSlot(player, stack) != null || isBlessedHeld(player, stack);
    }

    private static boolean hasArmorPower(Player player) {
        if (CreativeEquipmentRules.bypassesCosts(player)) return true;
        if (!canUseManaAbilities(player)) return false;
        if (ModConfigAA.astralShellUpkeepGlimmerPerSecond() <= 1.0E-6) return true;
        Long paidUntil = player.getExistingDataOrNull(AttachmentsAA.SHELL_ARMOR_PAID_UNTIL);
        if (paidUntil == null) return false;
        return player.level().isClientSide() || paidUntil > player.level().getGameTime();
    }

    private static boolean canUseManaAbilities(Player player) {
        return StellarMana.canUseEquipment(player);
    }

    private static boolean updateArmorPower(ServerPlayer player, boolean equipped) {
        double upkeepCost = ModConfigAA.astralShellUpkeepGlimmerPerSecond();
        boolean requiresPayment = !CreativeEquipmentRules.bypassesCosts(player) && upkeepCost > 1.0E-6;
        Long paidUntil = player.getExistingDataOrNull(AttachmentsAA.SHELL_ARMOR_PAID_UNTIL);
        if (!equipped || !requiresPayment || !canUseManaAbilities(player)) {
            if (paidUntil != null) {
                player.removeData(AttachmentsAA.SHELL_ARMOR_PAID_UNTIL);
            }
            return equipped && canUseManaAbilities(player) && !requiresPayment;
        }
        long now = player.level().getGameTime();
        if (paidUntil != null && paidUntil > now) return true;
        if (StellarManaHandler.spendForShellUpkeep(player, upkeepCost)) {
            player.setData(AttachmentsAA.SHELL_ARMOR_PAID_UNTIL, now + ARMOR_UPKEEP_INTERVAL);
            return true;
        }
        if (paidUntil != null) {
            player.removeData(AttachmentsAA.SHELL_ARMOR_PAID_UNTIL);
        }
        return false;
    }

    private static double[] wornArmorStats(ItemStack stack, EquipmentSlot slot) {
        double[] stats = {0.0, 0.0, 0.0};
        stack.forEachModifier(slot, (attribute, modifier) -> {
            if (modifier.operation() != AttributeModifier.Operation.ADD_VALUE) return;
            if (attribute.is(Attributes.ARMOR)) {
                stats[0] += modifier.amount();
            } else if (attribute.is(Attributes.ARMOR_TOUGHNESS)) {
                stats[1] += modifier.amount();
            } else if (attribute.is(Attributes.KNOCKBACK_RESISTANCE)) {
                stats[2] += modifier.amount();
            }
        });
        return stats;
    }

    private static void syncAttributes(ServerPlayer player, boolean equipped) {
        double totalArmor = 0.0;
        double totalToughness = 0.0;
        double totalKnockback = 0.0;
        if (equipped) {
            for (EquipmentSlot slot : AstralShellItem.ARMOR_SLOTS) {
                SlotBonus bonus = slotBonus(player, slot);
                totalArmor += bonus.armor();
                totalToughness += bonus.toughness();
                totalKnockback += bonus.knockbackResistance();
            }
        }
        syncModifier(player, Attributes.ARMOR, ARMOR_MODIFIER_ID, totalArmor);
        syncModifier(player, Attributes.ARMOR_TOUGHNESS, TOUGHNESS_MODIFIER_ID, totalToughness);
        syncModifier(player, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_MODIFIER_ID, totalKnockback);
    }

    private static void syncModifier(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        if (amount > 1.0E-6) {
            AttributeModifier existing = instance.getModifier(id);
            if (existing == null || Math.abs(existing.amount() - amount) > 1.0E-6) {
                instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
            }
        } else if (instance.hasModifier(id)) {
            instance.removeModifier(id);
        }
    }

    @Nullable
    private static Player resolvePlayer(UUID playerId) {
        if (EffectiveSide.get().isServer()) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null && server.isSameThread()) {
                return server.getPlayerList().getPlayer(playerId);
            }
            return null;
        }
        BiFunction<Level, UUID, Player> resolver = clientPlayerResolver;
        if (resolver == null) return null;
        Optional<Level> levelOpt = LogicalSidedProvider.CLIENTWORLD.get(LogicalSide.CLIENT);
        return levelOpt.isPresent() ? resolver.apply(levelOpt.get(), playerId) : null;
    }

    private static void repairBlessedEquipment(ServerPlayer player) {
        double durPerGlimmer = ModConfigAA.astralShellDurabilityPerGlimmer();
        boolean free = !Double.isFinite(durPerGlimmer);
        double availableMana = -1.0;
        boolean mendedAny = false;
        for (EquipmentSlot slot : REPAIR_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty() || !stack.isDamageableItem() || !stack.isDamaged()) continue;
            if (!free && availableMana < 0.0) {
                availableMana = StellarManaHandler.availableGlimmer(player);
            }
            int affordable = free ? Integer.MAX_VALUE : Mth.floor(availableMana * durPerGlimmer + 1.0E-6);
            int repair = Math.min(Math.min(stack.getDamageValue(), MAX_REPAIR_PER_ITEM), affordable);
            if (repair <= 0) {
                break;
            }
            double cost = free ? 0.0 : repair / durPerGlimmer;
            if (StellarManaHandler.spendForShellUpkeep(player, cost)) {
                if (!free) {
                    availableMana = Math.max(0.0, availableMana - cost);
                }
                int remaining = stack.getDamageValue() - repair;
                stack.setDamageValue(remaining);
                if (remaining <= 0) {
                    mendedAny = true;
                }
            }
        }
        if (mendedAny) {
            SoundsAA.playPersonal(player, SoundsAA.ASTRAL_SHELL_MENDED, SoundSource.PLAYERS,
                    0.56F, 0.96F + player.getRandom().nextFloat() * 0.10F);
        }
    }

    public record SlotBonus(double armor, double toughness, double knockbackResistance) {}
}
