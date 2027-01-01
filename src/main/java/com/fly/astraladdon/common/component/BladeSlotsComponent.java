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

// Missed prism rolls also count; only newly added enchantment modifiers roll again.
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
        if (this.slots > 0) {
            tooltipAdder.accept(BladeAttunementPerks.slotTooltip(this.slots));
        }
    }
}
