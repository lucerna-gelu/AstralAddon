package com.fly.astraladdon.common.network;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.RadiancePrismCombat;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record RadiancePrismShot() implements CustomPacketPayload {

    public static final RadiancePrismShot INSTANCE = new RadiancePrismShot();

    private static final Type<RadiancePrismShot> TYPE = new Type<>(AstralAddon.key("radiance_prism_shot"));
    private static final StreamCodec<RegistryFriendlyByteBuf, RadiancePrismShot> CODEC = StreamCodec.unit(INSTANCE);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                RadiancePrismCombat.shoot(player);
            }
        });
    }

    @Override
    public Type<RadiancePrismShot> type() {
        return TYPE;
    }
}
