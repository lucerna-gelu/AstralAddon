package com.fly.astraladdon.common.guidingstar;

import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import net.minecraft.util.FastColor;

/**
 * Reusable color-theme and divine-whisper signature interface for Astral Courtyard Artifact wish-fulfillment VFX.
 * <p>
 * When registering a new Artifact wish in {@link AstralWishRegistry}, supply a {@link WishEffectPalette}
 * with the relic's theme colors AND its matching {@link WhisperMotif} — both the 3D courtyard transmutation
 * VFX and the post-wish divine whisper cinematic reveal (horizontal star flare, themed sigil ornament,
 * shader highlight tint, and chromatic stardust) will automatically match that Artifact and its ultimate item.
 */
@FunctionalInterface
public interface WishEffectPalette {
    WishEffectPalette DEFAULT = of(0xEED492, WhisperMotif.STAR_FLARE);

    /**
     * Relic-specific visual motif for the divine whisper granted upon completing an Artifact wish.
     * Neutral whispers ("孩子，上前", "说出你的愿望", trial prompts) use {@link #NONE}.
     */
    enum WhisperMotif {
        /** Neutral sacred white/silver celestial whisper (no relic signature flare). */
        NONE,
        /** Generic themed horizontal star flare & diamond crest in the relic's palette. */
        STAR_FLARE,
        /** Axiomatic Artifact -> Libra ("你渴望公正"): horizontal star flare + leveling equinox scales & fulcrum crest. */
        EQUINOX_SCALES,
        /** Astriform Artifact -> King of Constellations: twelve-constellation crown arc above center. */
        SOVEREIGN,
        /**
         * Spectral Artifact -> Astral Phantasm ("虚实之交"): reserved slot for its dedicated whisper motif.
         * Currently falls back to the themed star-flare crest in {@code GuidingStarHud} until its bespoke animation lands.
         */
        SPECTRAL;

        public static WhisperMotif byOrdinal(int ord) {
            WhisperMotif[] vals = values();
            return ord >= 0 && ord < vals.length ? vals[ord] : STAR_FLARE;
        }
    }

    /** Primary signature RGB color (0xRRGGBB): converging beams/streams, outer shockwave, main zenith pillar & whisper flare. */
    int primaryRgb();

    /** Secondary companion RGB color (0xRRGGBB): twin-helix second strand, alternating arcs & mid-tone stardust. */
    default int secondaryRgb() {
        return FastColor.ARGB32.lerp(0.45F, primaryRgb(), 0xDCEFFF) & 0xFFFFFF;
    }

    /** Incandescent highlight RGB color (0xRRGGBB): climax beam core, inner shockwave ring & whisper specular highlights. */
    default int coreRgb() {
        return FastColor.ARGB32.lerp(0.76F, primaryRgb(), 0xFFFFFF) & 0xFFFFFF;
    }

    /** Relic-specific divine whisper reveal motif displayed when this Artifact's wish is granted. */
    default WhisperMotif whisperMotif() {
        return WhisperMotif.STAR_FLARE;
    }

    default ColorWrapper primaryColor() {
        return toColorWrapper(primaryRgb());
    }

    default ColorWrapper secondaryColor() {
        return toColorWrapper(secondaryRgb());
    }

    default ColorWrapper coreColor() {
        return toColorWrapper(coreRgb());
    }

    private static ColorWrapper toColorWrapper(int rgb) {
        return ColorWrapper.of((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
    }

    /** Single-color convenience factory: automatically derives harmonious secondary & luminous core tints. */
    static WishEffectPalette of(int primaryRgb) {
        int p = primaryRgb & 0xFFFFFF;
        return () -> p;
    }

    /** Single-color factory with an explicit relic whisper motif. */
    static WishEffectPalette of(int primaryRgb, WhisperMotif motif) {
        int p = primaryRgb & 0xFFFFFF;
        WhisperMotif m = motif != null ? motif : WhisperMotif.STAR_FLARE;
        return new WishEffectPalette() {
            @Override
            public int primaryRgb() {
                return p;
            }

            @Override
            public WhisperMotif whisperMotif() {
                return m;
            }
        };
    }

    /** Convenience factory from Astral Sorcery's {@link ColorWrapper}. */
    static WishEffectPalette of(ColorWrapper primary) {
        return of(primary.getColor() & 0xFFFFFF);
    }

    /** Convenience factory from Astral Sorcery's {@link ColorWrapper} with an explicit relic whisper motif. */
    static WishEffectPalette of(ColorWrapper primary, WhisperMotif motif) {
        return of(primary.getColor() & 0xFFFFFF, motif);
    }

    /** Full 3-tone factory for explicit control over primary, secondary, and core highlight colors. */
    static WishEffectPalette of(int primaryRgb, int secondaryRgb, int coreRgb) {
        return of(primaryRgb, secondaryRgb, coreRgb, WhisperMotif.STAR_FLARE);
    }

    /** Full 3-tone factory with an explicit relic whisper motif. */
    static WishEffectPalette of(int primaryRgb, int secondaryRgb, int coreRgb, WhisperMotif motif) {
        int p = primaryRgb & 0xFFFFFF;
        int s = secondaryRgb & 0xFFFFFF;
        int c = coreRgb & 0xFFFFFF;
        WhisperMotif m = motif != null ? motif : WhisperMotif.STAR_FLARE;
        return new WishEffectPalette() {
            @Override
            public int primaryRgb() {
                return p;
            }

            @Override
            public int secondaryRgb() {
                return s;
            }

            @Override
            public int coreRgb() {
                return c;
            }

            @Override
            public WhisperMotif whisperMotif() {
                return m;
            }
        };
    }
}
