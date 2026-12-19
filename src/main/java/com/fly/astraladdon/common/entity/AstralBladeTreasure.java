package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.attunement.BladeCombatStats;
import com.fly.astraladdon.common.item.StarlightCacheItem;
import com.fly.astraladdon.common.lib.LootTablesAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.visual.BladeVisualEffect;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

public final class AstralBladeTreasure {
    private static final String LEGACY_GLOW_UNTIL = "astraladdon:treasure_glow_until";

    private AstralBladeTreasure() {}

    public static void drop(ServerLevel level, LivingEntity victim, BladeCombatStats stats) {
        int count = BladeCombatStats.roll(stats.caches(), level.random);
        if (count == 0 || !LootTablesAA.hasTreasure(level)) return;
        var stack = StarlightCacheItem.create(level.dimension());
        boolean droppedAny = false;
        while (count > 0) {
            int amount = Math.min(stack.getMaxStackSize(), count);
            if (spawn(level, victim, stack.copyWithCount(amount))) {
                droppedAny = true;
            }
            count -= amount;
        }
        if (droppedAny) {
            SoundsAA.play(level, victim.getX(), victim.getY() + 0.5, victim.getZ(),
                    SoundsAA.ASTRAL_BLADE_MINERALIS, SoundSource.PLAYERS,
                    0.78F, 0.96F + level.random.nextFloat() * 0.10F);
        }
    }

    private static boolean spawn(ServerLevel level, LivingEntity victim, ItemStack stack) {
        if (stack.isEmpty()) return false;
        ItemEntity loot = victim.spawnAtLocation(stack);
        if (loot != null) {
            BladeVisualEffect.send(level, BladeVisualEffect.Kind.TREASURE_SPARKLE, loot);
            return true;
        }
        return false;
    }

    public static void clearLegacyGlow(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof ItemEntity item
                && item.getPersistentData().contains(LEGACY_GLOW_UNTIL)) {
            item.getPersistentData().remove(LEGACY_GLOW_UNTIL);
            item.setGlowingTag(false);
        }
    }
}
