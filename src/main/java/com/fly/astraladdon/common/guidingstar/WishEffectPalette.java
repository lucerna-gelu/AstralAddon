package com.fly.astraladdon.common.guidingstar;

import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import net.minecraft.util.FastColor;

/**
 * Reusable color-theme interface for Astral Courtyard Artifact wish-fulfillment VFX.
 * <p>
 * When registering a new Artifact wish in {@link AstralWishRegistry}, simply supply a
 * {@link WishEffectPalette} (either via a single signature RGB {@link #of(int)}, a 3-tone
 * {@link #of(int, int, int)}, or a custom implementation) — every converging pillar stream,
 * sanctuary beam, zenith sky pillar, twin-helix stardust, lightning arc, shockwave ring,
 * starlight meadow tint, and zenith sky crown will automatically adopt that Artifact's colors.
 */
@FunctionalInterface
public interface WishEffectPalette {
    WishEffectPalette DEFAULT = of(0xEED492);

    /** Primary signature RGB color (0xRRGGBB): converging beams/streams, outer shockwave, main zenith pillar & crown. */
    int primaryRgb();

    /** Secondary companion RGB color (0xRRGGBB): twin-helix second strand, alternating arcs & mid-tone stardust. */
    default int secondaryRgb() {
        return FastColor.ARGB32.lerp(0.45F, primaryRgb(), 0xDCEFFF) & 0xFFFFFF;
    }

    /** Incandescent highlight RGB color (0xRRGGBB): climax beam core, inner shockwave ring & starlight highlights. */
    default int coreRgb() {
        return FastColor.ARGB32.lerp(0.76F, primaryRgb(), 0xFFFFFF) & 0xFFFFFF;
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

    /** Convenience factory from Astral Sorcery's {@link ColorWrapper}. */
    static WishEffectPalette of(ColorWrapper primary) {
        return of(primary.getColor() & 0xFFFFFF);
    }

    /** Full 3-tone factory for explicit control over primary, secondary, and core highlight colors. */
    static WishEffectPalette of(int primaryRgb, int secondaryRgb, int coreRgb) {
        int p = primaryRgb & 0xFFFFFF;
        int s = secondaryRgb & 0xFFFFFF;
        int c = coreRgb & 0xFFFFFF;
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
        };
    }
}
