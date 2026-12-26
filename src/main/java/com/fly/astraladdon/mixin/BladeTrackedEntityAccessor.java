package com.fly.astraladdon.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;
import java.util.Set;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface BladeTrackedEntityAccessor {
    @Accessor("seenBy")
    Set<ServerPlayerConnection> astraladdon$getSeenBy();

    @Invoker("updatePlayers")
    void astraladdon$updatePlayers(List<ServerPlayer> players);
}
