package com.fly.astraladdon.common.authority;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

public interface PlayerAuthority {

    ResourceLocation getId();

    boolean has(@Nullable Player player);

    @Nullable
    default Component getGrantFailureReason(ServerPlayer player) {
        return this.has(player) ? Component.translatable(this.getAlreadyGrantedKey()) : null;
    }

    boolean grant(ServerPlayer player);

    boolean revoke(ServerPlayer player);

    String getAlreadyGrantedKey();

    String getGrantedMessageKey();

    String getNotGrantedKey();

    String getRevokedMessageKey();
}
