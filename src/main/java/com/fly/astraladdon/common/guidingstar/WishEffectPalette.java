package com.fly.astraladdon.common.guidingstar;

import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import net.minecraft.util.FastColor;

/**
 * Color palette and whisper motif descriptor for Astral Courtyard wish-fulfillment visuals.
 */
@FunctionalInterface
public interface WishEffectPalette {

    WishEffectPalette DEFAULT = of(0xEED492, WhisperMotif.STAR_FLARE);

    int primaryRgb();

    default int secondaryRgb() {
        return FastColor.ARGB32.lerp(0.45F, this.primaryRgb(), 0xDCEFFF) & 0xFFFFFF;
    }

    default int coreRgb() {
        return FastColor.ARGB32.lerp(0.76F, this.primaryRgb(), 0xFFFFFF) & 0xFFFFFF;
    }

    default WhisperMotif whisperMotif() {
        return WhisperMotif.STAR_FLARE;
    }

    default ColorWrapper primaryColor() {
        return toColorWrapper(this.primaryRgb());
    }

    default ColorWrapper secondaryColor() {
        return toColorWrapper(this.secondaryRgb());
    }

    default ColorWrapper coreColor() {
        return toColorWrapper(this.coreRgb());
    }

    static WishEffectPalette of(int primaryRgb) {
        int primary = primaryRgb & 0xFFFFFF;
        return () -> primary;
    }

    static WishEffectPalette of(int primaryRgb, WhisperMotif motif) {
        int primary = primaryRgb & 0xFFFFFF;
        WhisperMotif resolvedMotif = motif != null ? motif : WhisperMotif.STAR_FLARE;
        return new WishEffectPalette() {
            @Override
            public int primaryRgb() {
                return primary;
            }

            @Override
            public WhisperMotif whisperMotif() {
                return resolvedMotif;
            }
        };
    }

    static WishEffectPalette of(ColorWrapper primary) {
        return of(primary.getColor() & 0xFFFFFF);
    }

    static WishEffectPalette of(ColorWrapper primary, WhisperMotif motif) {
        return of(primary.getColor() & 0xFFFFFF, motif);
    }

    static WishEffectPalette of(int primaryRgb, int secondaryRgb, int coreRgb) {
        return of(primaryRgb, secondaryRgb, coreRgb, WhisperMotif.STAR_FLARE);
    }

    static WishEffectPalette of(int primaryRgb, int secondaryRgb, int coreRgb, WhisperMotif motif) {
        int primary = primaryRgb & 0xFFFFFF;
        int secondary = secondaryRgb & 0xFFFFFF;
        int core = coreRgb & 0xFFFFFF;
        WhisperMotif resolvedMotif = motif != null ? motif : WhisperMotif.STAR_FLARE;
        return new WishEffectPalette() {
            @Override
            public int primaryRgb() {
                return primary;
            }

            @Override
            public int secondaryRgb() {
                return secondary;
            }

            @Override
            public int coreRgb() {
                return core;
            }

            @Override
            public WhisperMotif whisperMotif() {
                return resolvedMotif;
            }
        };
    }

    private static ColorWrapper toColorWrapper(int rgb) {
        return ColorWrapper.of((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
    }

    enum WhisperMotif {

        NONE,
        STAR_FLARE,
        EQUINOX_SCALES,
        SOVEREIGN,
        SPECTRAL;

        public static WhisperMotif byOrdinal(int ord) {
            WhisperMotif[] vals = values();
            return ord >= 0 && ord < vals.length ? vals[ord] : STAR_FLARE;
        }
    }
}
