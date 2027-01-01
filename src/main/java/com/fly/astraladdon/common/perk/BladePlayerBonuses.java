package com.fly.astraladdon.common.perk;

import com.fly.astraladdon.mixin.AccessorLivingEntity;
import hellfirepvp.astralsorcery.common.event.AttributeEvent;
import hellfirepvp.astralsorcery.common.lib.PerksAS.AttributeTypes;
import hellfirepvp.astralsorcery.common.perk.PerkAttributeMap;
import hellfirepvp.astralsorcery.common.perk.PerkManager;
import hellfirepvp.astralsorcery.common.perk.type.base.ModifierType;
import hellfirepvp.astralsorcery.common.perk.type.base.VanillaAttributeType;
import hellfirepvp.astralsorcery.common.research.PlayerProgress;
import hellfirepvp.astralsorcery.common.research.ResearchManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.LogicalSide;

import java.util.HashSet;
import java.util.Set;

/** Player modifiers only. The blade supplies its own base damage and attacks per second. */
public record BladePlayerBonuses(Adjustment damage, Adjustment speed) {

    public static final BladePlayerBonuses NONE = new BladePlayerBonuses(Adjustment.NONE, Adjustment.NONE);

    public static BladePlayerBonuses capture(ServerPlayer player) {
        Set<ResourceLocation> excluded = new HashSet<>();
        excluded.add(Item.BASE_ATTACK_DAMAGE_ID);
        excluded.add(Item.BASE_ATTACK_SPEED_ID);
        excludeHand(player, EquipmentSlot.MAINHAND, excluded);
        excludeHand(player, EquipmentSlot.OFFHAND, excluded);
        PerkAttributeMap original = PerkManager.getOrCreateAttributes(player);
        PerkAttributeMap filtered = ((PerkView) original).astraladdon$withoutHands();
        return new BladePlayerBonuses(
                collect(player, AttributeTypes.ATTACK_DAMAGE.get(), excluded, original, filtered),
                collect(player, AttributeTypes.ATTACK_SPEED.get(), excluded, original, filtered));
    }

    // Roll once per impact, including each echo and each target in a chain.
    public static Hit rollHit(ServerPlayer owner) {
        PlayerProgress progress = ResearchManager.getProgress(owner, LogicalSide.SERVER);
        if (!progress.isValid()) return Hit.NORMAL;
        PerkAttributeMap map = ((PerkView) PerkManager.getOrCreateAttributes(owner)).astraladdon$withoutHands();
        float critical = 1F;
        if (map.hasModifiers(AttributeTypes.CRITICAL_HIT_CHANCE.get())) {
            float chance = map.modifyValue(owner, progress, AttributeTypes.CRITICAL_HIT_CHANCE, 0F);
            if (owner.getRandom().nextFloat() < AttributeEvent.postProcessModded(owner, AttributeTypes.CRITICAL_HIT_CHANCE, chance)) {
                float bonus = map.getModifier(owner, progress, AttributeTypes.CRITICAL_HIT_DAMAGE);
                critical = 1.5F * AttributeEvent.postProcessModded(owner, AttributeTypes.CRITICAL_HIT_DAMAGE, bonus);
            }
        }
        float leech = 0F;
        if (map.hasModifiers(AttributeTypes.LIFE_LEECH.get())) {
            leech = map.modifyValue(owner, progress, AttributeTypes.LIFE_LEECH, 0F);
            leech = AttributeEvent.postProcessModded(owner, AttributeTypes.LIFE_LEECH, leech);
        }
        return new Hit(critical, leech);
    }

    public static BladePlayerBonuses readTooltip(CompoundTag tag) {
        if (!tag.contains("damage_multiplier")) return NONE;
        return new BladePlayerBonuses(
                new Adjustment(tag.getDouble("damage_flat"), tag.getDouble("damage_multiplier")),
                new Adjustment(tag.getDouble("speed_flat"), tag.getDouble("speed_multiplier")));
    }

    // Display snapshot only. Combat always reads the server player's current modifiers.
    public void writeTooltip(CompoundTag tag) {
        tag.putDouble("damage_flat", this.damage.flat);
        tag.putDouble("damage_multiplier", this.damage.multiplier);
        tag.putDouble("speed_flat", this.speed.flat);
        tag.putDouble("speed_multiplier", this.speed.multiplier);
    }

    private static void excludeHand(ServerPlayer player, EquipmentSlot slot, Set<ResourceLocation> excluded) {
        ItemStack current = player.getItemBySlot(slot);
        if (!current.isEmpty()) {
            current.forEachModifier(slot, (type, mod) -> excluded.add(mod.id()));
        }
        // A hotbar change can precede the next vanilla equipment update.
        ItemStack applied = ((AccessorLivingEntity) player).astraladdon$getAppliedHandItem(slot);
        if (!applied.isEmpty() && !ItemStack.matches(current, applied)) {
            applied.forEachModifier(slot, (type, mod) -> excluded.add(mod.id()));
        }
    }

    private static Adjustment collect(ServerPlayer player, VanillaAttributeType type, Set<ResourceLocation> excluded,
                                      PerkAttributeMap original, PerkAttributeMap filtered) {
        AttributeInstance attribute = player.getAttribute(type.getAttribute());
        if (attribute == null) return Adjustment.NONE;
        double flat = 0.0D;
        double base = 1.0D;
        double total = 1.0D;
        // A held penalty can cancel an armor bonus, omitting the combined modifier. Rebuild all three modes even when absent.
        if (filtered != original && filtered.hasModifiers(type)) {
            PlayerProgress progress = ResearchManager.getProgress(player, LogicalSide.SERVER);
            flat = filtered.getModifier(player, progress, type, ModifierType.ADDITION) - 1.0D;
            base = filtered.getModifier(player, progress, type, ModifierType.ADDED_MULTIPLY);
            total = filtered.getModifier(player, progress, type, ModifierType.STACKING_MULTIPLY);
        }
        for (AttributeModifier mod : attribute.getModifiers()) {
            if (excluded.contains(mod.id())) continue;
            if (filtered != original && mod.id().getNamespace().equals("astralsorcery")
                    && mod.id().getPath().startsWith("dynamic_vanilla_modifier_")) {
                continue;
            }
            switch (mod.operation()) {
                case ADD_VALUE -> flat += mod.amount();
                case ADD_MULTIPLIED_BASE -> base += mod.amount();
                case ADD_MULTIPLIED_TOTAL -> total *= 1.0D + mod.amount();
            }
        }
        return new Adjustment(flat, base * total);
    }

    public interface PerkView {

        PerkAttributeMap astraladdon$withoutHands();
    }

    public record Hit(float criticalMultiplier, float leech) {

        private static final Hit NORMAL = new Hit(1F, 0F);
    }

    public record Adjustment(double flat, double multiplier) {

        private static final Adjustment NONE = new Adjustment(0.0D, 1.0D);

        public double apply(double value, double flatScale) {
            return Math.max(0.0D, (value + this.flat * flatScale) * this.multiplier);
        }
    }
}
