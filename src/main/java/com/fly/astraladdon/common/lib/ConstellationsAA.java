package com.fly.astraladdon.common.lib;

import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.star.StarLocation;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;

// Intentionally unregistered so Libra never appears in the night sky, tome, papers, or crystal properties.
public class ConstellationsAA {

    public static final ColorWrapper LIBRA_THEME_COLOR = ColorWrapper.opaque(0xEED492);
    public static final BaseConstellation LIBRA = buildLibra();

    private static BaseConstellation buildLibra() {
        BaseConstellation.Builder<BaseConstellation> builder = BaseConstellation.<BaseConstellation>builder(LIBRA_THEME_COLOR)
                .tier(BaseConstellation.Tier.HIDDEN);

        StarLocation zenith = builder.addStar(16, 4);
        StarLocation fulcrum = builder.addStar(16, 12);
        StarLocation anchor = builder.addStar(16, 27);
        StarLocation leftTip = builder.addStar(6, 12);
        StarLocation rightTip = builder.addStar(26, 12);

        StarLocation leftOut = builder.addStar(3, 20);
        StarLocation leftLow = builder.addStar(6, 23);
        StarLocation leftIn = builder.addStar(10, 20);

        StarLocation rightIn = builder.addStar(22, 20);
        StarLocation rightLow = builder.addStar(26, 23);
        StarLocation rightOut = builder.addStar(29, 20);

        builder.addConnection(zenith, fulcrum);
        builder.addConnection(fulcrum, anchor);
        builder.addConnection(leftTip, fulcrum);
        builder.addConnection(fulcrum, rightTip);
        builder.addConnection(leftTip, leftOut);
        builder.addConnection(leftOut, leftLow);
        builder.addConnection(leftLow, leftIn);
        builder.addConnection(leftIn, leftTip);
        builder.addConnection(rightTip, rightIn);
        builder.addConnection(rightIn, rightLow);
        builder.addConnection(rightLow, rightOut);
        builder.addConnection(rightOut, rightTip);

        return builder.build(BaseConstellation::new).get();
    }
}
