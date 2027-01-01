package com.fly.astraladdon.common.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import hellfirepvp.astralsorcery.common.component.DynamicTooltipComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.AttributeTooltipContext;

import java.util.function.Consumer;

public record PrismStarsComponent(int stars, int rolls) implements DynamicTooltipComponent {

    public static final PrismStarsComponent EMPTY = new PrismStarsComponent(0, 0);

    public static final Codec<PrismStarsComponent> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("stars").forGetter(PrismStarsComponent::stars),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("rolls").forGetter(PrismStarsComponent::rolls)
    ).apply(inst, PrismStarsComponent::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, PrismStarsComponent> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PrismStarsComponent::stars,
            ByteBufCodecs.VAR_INT, PrismStarsComponent::rolls,
            PrismStarsComponent::new);

    @Override
    public void addTooltips(ItemStack stack, Consumer<Component> tooltipAdder, AttributeTooltipContext context) {
        if (this.stars > 0) {
            String key = this.stars == 1 ? "item.astraladdon.prism_stars.single" : "item.astraladdon.prism_stars";
            tooltipAdder.accept(Component.translatable(key, this.stars)
                    .withStyle(style -> style.withColor(ChatFormatting.GOLD).withItalic(false)));
        }
    }
}
