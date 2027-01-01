package com.fly.astraladdon.common.event.handler;

import com.fly.astraladdon.common.entity.NightHunterCombat;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.visual.StellarManaSpendEffect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public class NightHunterCrownHandler {

    public static void onGetProjectile(LivingGetProjectileEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || NightHunterCombat.availableMode(player, event.getProjectileWeaponItemStack()) != NightHunterCombat.Mode.FOCUS
                || !NightHunterCombat.hasGlimmer(player, NightHunterCombat.Mode.FOCUS)) {
            return;
        }
        ItemStack ammo = event.getProjectileItemStack();
        boolean creativeFallback = player.hasInfiniteMaterials() && ammo.is(Items.ARROW);
        if (!ammo.isEmpty() && !creativeFallback && !player.getInventory().contains(stack -> stack == ammo)) {
            return;
        }
        event.setProjectileItemStack(ItemsAA.STARLIGHT_ARROW.toStack());
    }

    public static boolean payForDraw(LivingEntity shooter, ItemStack weapon) {
        if (!(shooter instanceof ServerPlayer player)) return shooter.level().isClientSide();
        if (NightHunterCombat.availableMode(player, weapon) != NightHunterCombat.Mode.FOCUS) return false;
        if (StellarManaHandler.spend(player, NightHunterCombat.focusCost(), StellarManaSpendEffect.Style.STAR_DRIZZLE)) {
            return true;
        }
        SoundsAA.playInsufficient(player);
        return false;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            NightHunterCombat.tickVolley(player);
        }
    }
}
