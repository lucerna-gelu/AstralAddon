package com.fly.astraladdon.common.lib;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.entity.LibraCombat;
import com.fly.astraladdon.common.entity.NightHunterCombat;
import com.fly.astraladdon.common.libra.LibraDebt;
import com.fly.astraladdon.common.mana.StellarMana;
import com.fly.astraladdon.common.entity.RadiancePrismCombat;
import com.fly.astraladdon.common.entity.RainySeasonCombat;
import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class AttachmentsAA {
    public static final DeferredRegister<AttachmentType<?>> REGISTER =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, AstralAddon.MODID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<StellarMana>> STELLAR_MANA =
            REGISTER.register("stellar_mana", () -> AttachmentType.builder(() -> StellarMana.INITIAL)
                    .serialize(StellarMana.CODEC).copyOnDeath()
                    .sync((holder, player) -> holder == player, StellarMana.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> CREATIVE_EQUIPMENT_REQUIREMENTS =
            REGISTER.register("creative_equipment_requirements", () -> AttachmentType.builder(() -> false)
                    .serialize(Codec.BOOL, required -> required).copyOnDeath()
                    .sync((holder, player) -> holder instanceof ServerPlayer, ByteBufCodecs.BOOL)
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> SHELL_ARMOR_PAID_UNTIL =
            REGISTER.register("shell_armor_paid_until", () -> AttachmentType.builder(() -> 0L)
                    .sync(ByteBufCodecs.VAR_LONG).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Float>> STAR_SHIELD =
            REGISTER.register("star_shield", () -> AttachmentType.builder(() -> 0F)
                    .serialize(Codec.FLOAT.xmap(v -> Float.isFinite(v) ? Math.max(0F, v) : 0F, v -> v)).copyOnDeath()
                    .sync(ByteBufCodecs.FLOAT)
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> ASTRAL_VEIL =
            REGISTER.register("astral_veil", () -> AttachmentType.builder(() -> 0L)
                    .serialize(Codec.LONG).copyOnDeath()
                    .sync(ByteBufCodecs.VAR_LONG)
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> BLADE_RECALL_UNTIL =
            REGISTER.register("blade_recall_until", () -> AttachmentType.builder(() -> 0L).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<RadiancePrismCombat.CastState>> RADIANCE_PRISM =
            REGISTER.register("radiance_prism", () -> AttachmentType.builder(RadiancePrismCombat.CastState::new).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<RainySeasonCombat.CastState>> RAINY_SEASON =
            REGISTER.register("rainy_season", () -> AttachmentType.builder(RainySeasonCombat.CastState::new).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<NightHunterCombat.CastState>> NIGHT_HUNTER =
            REGISTER.register("night_hunter", () -> AttachmentType.builder(NightHunterCombat.CastState::new).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<LibraDebt>> LIBRA_DEBT =
            REGISTER.register("libra_debt", () -> AttachmentType.builder(() -> LibraDebt.EMPTY)
                    .serialize(LibraDebt.CODEC).copyOnDeath()
                    .sync((holder, player) -> holder == player, LibraDebt.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<LibraCombat.CastState>> LIBRA_CAST =
            REGISTER.register("libra_cast", () -> AttachmentType.builder(LibraCombat.CastState::new).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Double>> LIBRA_FATE_LOSS =
            REGISTER.register("libra_fate_loss", () -> AttachmentType.builder(() -> 0.0D)
                    .serialize(Codec.DOUBLE.xmap(v -> Double.isFinite(v) ? Math.max(0.0D, Math.min(1.0D, v)) : 0.0D, v -> v))
                    .build());

    private AttachmentsAA() {}
}
