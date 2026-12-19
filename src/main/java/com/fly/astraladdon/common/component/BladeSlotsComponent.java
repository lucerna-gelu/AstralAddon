package com.fly.astraladdon.common.component;

import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import hellfirepvp.astralsorcery.common.component.DynamicTooltipComponent;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.AttributeTooltipContext;

import java.util.function.Consumer;

// A missed prism roll also counts. Only newly added enchantment modifiers get another roll.
public record BladeSlotsComponent(int slots, int rolls) implements DynamicTooltipComponent {
    public static final Codec<BladeSlotsComponent> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.intRange(0, 3).fieldOf("slots").forGetter(BladeSlotsComponent::slots),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("rolls").forGetter(BladeSlotsComponent::rolls)
    ).apply(inst, BladeSlotsComponent::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, BladeSlotsComponent> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BladeSlotsComponent::slots,
            ByteBufCodecs.VAR_INT, BladeSlotsComponent::rolls,
            BladeSlotsComponent::new);

    @Override
    public void addTooltips(ItemStack stack, Consumer<Component> tooltipAdder, AttributeTooltipContext context) {
        if (slots > 0) {
            tooltipAdder.accept(BladeAttunementPerks.slotTooltip(slots));
        }
    }
}
