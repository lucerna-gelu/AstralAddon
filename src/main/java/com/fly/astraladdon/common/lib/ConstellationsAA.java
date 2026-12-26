package com.fly.astraladdon.common.lib;

import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;

/**
 * Standalone symbolic Libra constellation motif (theme color + 32x32 Astral Sorcery star grid).
 * Intentionally NOT registered into Astral Sorcery's constellation registry so it never leaks into
 * the night sky, Astral Tome, constellation papers, focal points, or crystal properties.
 */
public final class ConstellationsAA {
    public static final ColorWrapper LIBRA_THEME_COLOR = ColorWrapper.opaque(0xEED492);

    public static final BaseConstellation LIBRA = buildLibra();

    private ConstellationsAA() {}

    private static BaseConstellation buildLibra() {
        var builder = BaseConstellation.builder(LIBRA_THEME_COLOR)
                .tier(BaseConstellation.Tier.HIDDEN);

        // Poetic Astral-Sorcery-style balance motif on the standard 32x32 constellation grid
        StarLocation zenith   = builder.addStar(16, 4);
        StarLocation fulcrum  = builder.addStar(16, 12);
        StarLocation anchor   = builder.addStar(16, 27);
        StarLocation leftTip  = builder.addStar(6, 12);
        StarLocation rightTip = builder.addStar(26, 12);

        StarLocation leftOut  = builder.addStar(3, 20);
        StarLocation leftLow  = builder.addStar(6, 23);
        StarLocation leftIn   = builder.addStar(10, 20);

        StarLocation rightIn  = builder.addStar(22, 20);
        StarLocation rightLow = builder.addStar(26, 23);
        StarLocation rightOut = builder.addStar(29, 20);

        // Central axis spine
        builder.addConnection(zenith, fulcrum);
        builder.addConnection(fulcrum, anchor);
        // Balance beam
        builder.addConnection(leftTip, fulcrum);
        builder.addConnection(fulcrum, rightTip);
        // Left hanging scale pan
        builder.addConnection(leftTip, leftOut);
        builder.addConnection(leftOut, leftLow);
        builder.addConnection(leftLow, leftIn);
        builder.addConnection(leftIn, leftTip);
        // Right hanging scale pan
        builder.addConnection(rightTip, rightIn);
        builder.addConnection(rightIn, rightLow);
        builder.addConnection(rightLow, rightOut);
        builder.addConnection(rightOut, rightTip);

        return builder.build(BaseConstellation::new).get();
    }
}
