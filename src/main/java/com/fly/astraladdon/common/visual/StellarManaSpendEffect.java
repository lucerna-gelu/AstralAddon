package com.fly.astraladdon.common.visual;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.gui.StellarManaHud;
import hellfirepvp.astralsorcery.common.visual.VisualEffectTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.Locale;

public record StellarManaSpendEffect(Style style, double before, double after, int capacity, long orderSeed)
        implements VisualEffectTypes.Effect {

    private static final StreamCodec<RegistryFriendlyByteBuf, StellarManaSpendEffect> STREAM_CODEC = StreamCodec.of(
            StellarManaSpendEffect::write, StellarManaSpendEffect::read);
    public static final VisualEffectTypes.EffectType<StellarManaSpendEffect> TYPE =
            new VisualEffectTypes.EffectType<>(AstralAddon.key("stellar_mana_spend"), STREAM_CODEC);

    @Override
    @OnlyIn(Dist.CLIENT)
    public void playEffect(RandomSource random) {
        StellarManaHud.flashSpend(this, random);
    }

    @Override
    public VisualEffectTypes.EffectType<?> getType() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buf, StellarManaSpendEffect effect) {
        buf.writeVarInt(effect.style.ordinal());
        buf.writeDouble(effect.before);
        buf.writeDouble(effect.after);
        buf.writeVarInt(effect.capacity);
        buf.writeVarLong(effect.orderSeed);
    }

    private static StellarManaSpendEffect read(RegistryFriendlyByteBuf buf) {
        return new StellarManaSpendEffect(
                Style.byOrdinal(buf.readVarInt()),
                buf.readDouble(),
                buf.readDouble(),
                buf.readVarInt(),
                buf.readVarLong());
    }

    public enum Style {

        SPARK_SCATTER("spark_scatter", false),
        STREAM_SIPHON("stream_siphon", false),
        STAR_DRIZZLE("star_drizzle", false),
        SHIELD_WEAVE("shield_weave", false),
        PURIFY_BLOOM("purify_bloom", false),
        SCALE_EQUINOX("scale_equinox", false),
        QUIET_FADE("quiet_fade", false),
        STAR_COLLAPSE("star_collapse", true),
        STAR_SHATTER("star_shatter", true),
        STAR_RIPPLE("star_ripple", true),
        STAR_EQUINOX("star_equinox", true),
        GLIMMER_RETURN("glimmer_return", false),
        STAR_REKINDLE("star_rekindle", true);

        private static final Style[] VALUES = values();

        private final String serializedName;
        private final boolean starPool;

        Style(String serializedName, boolean starPool) {
            this.serializedName = serializedName;
            this.starPool = starPool;
        }

        public static Style byOrdinal(int ordinal) {
            return VALUES[Mth.clamp(ordinal, 0, VALUES.length - 1)];
        }

        @Nullable
        public static Style byName(@Nullable String name) {
            if (name == null) return null;
            String normalized = name.toLowerCase(Locale.ROOT);
            for (Style style : VALUES) {
                if (style.serializedName.equals(normalized)) return style;
            }
            return null;
        }

        public String serializedName() {
            return this.serializedName;
        }

        public boolean isStarPool() {
            return this.starPool;
        }
    }
}
