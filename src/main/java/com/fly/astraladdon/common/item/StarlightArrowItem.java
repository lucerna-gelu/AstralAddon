package com.fly.astraladdon.common.item;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.entity.NightHunterCombat;
import com.fly.astraladdon.common.entity.StarlightArrowProjectile;
import com.fly.astraladdon.common.lib.SoundsAA;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

public class StarlightArrowItem extends ArrowItem {

    public StarlightArrowItem(Properties properties) {
        super(properties);
    }

    @Override
    public AbstractArrow createArrow(Level level, ItemStack ammo, LivingEntity shooter, @Nullable ItemStack bow) {
        LivingEntity target = shooter instanceof ServerPlayer player && bow != null
                ? NightHunterCombat.focusTarget(player, bow) : null;
        if (shooter instanceof ServerPlayer player) {
            SoundsAA.play(player.serverLevel(), player.getX(), player.getEyeY(), player.getZ(),
                    SoundsAA.STARLIGHT_ARROW_SHOOT, SoundSource.PLAYERS,
                    0.62F, 0.95F + player.getRandom().nextFloat() * 0.12F);
        }
        StarlightArrowProjectile arrow = new StarlightArrowProjectile(level, shooter, ammo, bow, target);
        arrow.setBaseDamage(arrow.getBaseDamage() * ModConfigAA.globalDamageMultiplier());
        return arrow;
    }
}
