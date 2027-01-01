package com.fly.astraladdon.common.starlight;

import com.fly.astraladdon.common.lib.AttachmentsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.visual.StarShieldImpact;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class StarShield {

    public static float amount(Player player) {
        return player.getExistingData(AttachmentsAA.STAR_SHIELD).orElse(0F);
    }

    public static void fill(ServerPlayer player) {
        setAmount(player, player.getMaxHealth());
    }

    public static void add(ServerPlayer player, float amount) {
        setAmount(player, Math.min(player.getMaxHealth(), amount(player) + amount));
    }

    public static void clampToMaxHealth(ServerPlayer player) {
        if (amount(player) > player.getMaxHealth()) {
            fill(player);
        }
    }

    public static float absorb(ServerPlayer player, float damage, Vec3 direction) {
        float before = amount(player);
        float absorbed = Math.min(damage, before);
        if (absorbed > 0F) {
            float after = before - absorbed;
            setAmount(player, after);
            new StarShieldImpact(player.getId(), direction, before, after)
                    .sendToNearby(player.serverLevel(), player.blockPosition());
            if (after <= 0F) {
                SoundsAA.play(player.serverLevel(), player.getX(), player.getY() + 0.9D, player.getZ(),
                        SoundsAA.STAR_SHIELD_BREAK, SoundSource.PLAYERS, 0.92F, 1.0F);
            } else {
                float vol = Mth.lerp(Mth.clamp(absorbed / 10F, 0F, 1F), 0.64F, 0.88F);
                SoundsAA.play(player.serverLevel(), player.getX(), player.getY() + 0.9D, player.getZ(),
                        SoundsAA.STAR_SHIELD_HIT, SoundSource.PLAYERS,
                        vol, 0.94F + player.getRandom().nextFloat() * 0.14F);
            }
        }
        return absorbed;
    }

    private static void setAmount(ServerPlayer player, float amount) {
        if (amount == amount(player)) return;
        if (amount > 0F) {
            player.setData(AttachmentsAA.STAR_SHIELD, amount);
        } else {
            player.removeData(AttachmentsAA.STAR_SHIELD);
        }
    }
}
