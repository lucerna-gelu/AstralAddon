package com.fly.astraladdon.common.attunement;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS;
import net.minecraft.util.RandomSource;

import java.util.List;

import static com.fly.astraladdon.common.attunement.BladeAttunement.*;

public final class BladeCombatStats {
    public static final float BASE_DAMAGE = 6F;
    private static final float DAMAGE_PER_CUT = 0.5F;
    // One cut tier corresponds to Sharpness I (+1 damage in Java 1.21.1).
    private static final double PLAYER_FLAT_DAMAGE_SCALE = DAMAGE_PER_CUT;
    private static final double PLAYER_FLAT_ATTACK_SPEED_SCALE = 0.5;
    public static final int BASE_ATTACK_COOLDOWN = 24;
    public static final double BASE_TARGET_RANGE = 12.0;
    private static final double BASE_ECHO_TARGET_RANGE = 8.0;
    public static final int FORNAX_DESCENT_TICKS = 6;
    private static final int BASE_BURN_INTERVAL_TICKS = 10;
    private static final int BASE_BURN_DURATION_TICKS = 80;
    public static final int STARFIRE_REFRESH_TICKS = 10;
    public static final int HOROLOGIUM_TICKS = 40;

    private static final BladeAttunement[] ATTUNEMENTS = BladeAttunement.values();
    private final double[] strengths = new double[ATTUNEMENTS.length];
    private final int[] counts = new int[ATTUNEMENTS.length];
    private final float baseDamage;
    private final BladePlayerBonuses bonuses;
    private int mask;

    public BladeCombatStats(CrystalAttributesComponent attributes, List<BladeSocket> available, BladePlayerBonuses bonuses) {
        this(attributes, available, bonuses, 0);
    }

    public BladeCombatStats(CrystalAttributesComponent attributes, List<BladeSocket> available,
                            BladePlayerBonuses bonuses, int bonusMask) {
        this(attributes, bonuses, countsFromSockets(available, bonusMask));
    }

    public static BladeCombatStats forDarkTwin(CrystalAttributesComponent attributes,
                                               BladePlayerBonuses bonuses, int activeSkyMask,
                                               int whiteLucernaCount) {
        int[] skyCounts = new int[ATTUNEMENTS.length];
        for (var star : ATTUNEMENTS) {
            if (((activeSkyMask >> star.ordinal()) & 1) != 0) {
                skyCounts[star.ordinal()] = 3;
            }
        }
        // Hidden rule: Dark Twin always inherits the White Sword's Lucerna attunement layers
        // (guaranteed wall-piercing sense & range baseline for rifts) and stacks sky Lucerna on top.
        skyCounts[LUCERNA.ordinal()] += Math.max(0, whiteLucernaCount);
        return new BladeCombatStats(attributes, bonuses, skyCounts);
    }

    private static int[] countsFromSockets(List<BladeSocket> available, int bonusMask) {
        int[] result = new int[ATTUNEMENTS.length];
        for (var star : ATTUNEMENTS) result[star.ordinal()] = (bonusMask >> star.ordinal()) & 1;
        for (var slot : available) {
            if (slot.filled()) result[slot.star().ordinal()]++;
        }
        return result;
    }

    private BladeCombatStats(CrystalAttributesComponent attributes, BladePlayerBonuses bonuses, int[] attunementCounts) {
        System.arraycopy(attunementCounts, 0, counts, 0, ATTUNEMENTS.length);
        this.bonuses = bonuses;
        baseDamage = ModConfigAA.astralBladeBaseDamage() + DAMAGE_PER_CUT * attributes.getAttributeTier(CrystalPropertiesAS.CUT);
        int focus = attributes.getAttributeTier(CrystalPropertiesAS.STARLIGHT_FOCUS);
        for (var star : ATTUNEMENTS) {
            int n = count(star);
            if (n == 0) continue;
            mask |= 1 << star.ordinal();
            int specific = CrystalPropertiesAS.getProperty(star.constellation())
                    .map(property -> attributes.getAttributeTier(property.get())).orElse(0);
            strengths[star.ordinal()] = (1 + 0.025 * focus) * Math.pow(1.2, specific) * (4.0 * n / (n + 3.0));
        }
    }

    public int mask() { return mask; }
    public int count(BladeAttunement star) { return counts[star.ordinal()]; }
    public double strength(BladeAttunement star) { return strengths[star.ordinal()]; }
    public double attackMultiplier() { return count(DISCIDIA) == 0 ? 1 : 2 * strength(DISCIDIA); }
    public BladePlayerBonuses bonuses() { return bonuses; }
    public float damage() {
        return ModConfigAA.scaleDamage(bonuses.damage().apply(baseDamage * attackMultiplier(), PLAYER_FLAT_DAMAGE_SCALE));
    }
    public double cooldownMultiplier() { return 1 / (1 + strength(VICIO)); }
    public double cooldown() {
        int baseCooldown = ModConfigAA.astralBladeBaseCooldownTicks();
        double attacksPerSecond = bonuses.speed().apply(20.0 / baseCooldown / cooldownMultiplier(),
                PLAYER_FLAT_ATTACK_SPEED_SCALE);
        return attacksPerSecond > 0 ? 20.0 / attacksPerSecond : Double.POSITIVE_INFINITY;
    }
    private double targetRangeMultiplier() { return 1 + strength(LUCERNA); }
    public double targetRange() { return ModConfigAA.astralBladeBaseTargetRange() * targetRangeMultiplier(); }
    public double echoTargetRange() {
        return ModConfigAA.astralBladeBaseTargetRange() * (BASE_ECHO_TARGET_RANGE / BASE_TARGET_RANGE) * targetRangeMultiplier();
    }
    public double armorRemaining() { return count(EVORSIO) == 0 ? 1 : 0.5 / strength(EVORSIO); }
    public double wardRatio() { return 0.25 * strength(ARMARA); }
    public float wardCapacity(float health) { return (float) (health * strength(ARMARA)); }
    public double leechRatio() { return 0.20 * strength(AEVITAS); }
    public int burnInterval() {
        double scale = Math.sqrt(strength(FORNAX));
        return scale == 0 ? 0 : Math.max(1, (int) Math.round(BASE_BURN_INTERVAL_TICKS / scale));
    }
    public int burnTicks() { return (int) Math.round(BASE_BURN_DURATION_TICKS * Math.sqrt(strength(FORNAX))); }
    public float burnDamage() { return (float) (damage() * 0.18 * strength(FORNAX)); }
    public double echoes() { return strength(PELOTRIO); }
    public double echoRatio() { return echoes() == 0 ? 0 : 0.45 + 0.10 * (echoes() - 1); }
    public int slowLevel() { return (int) Math.floor(2 * strength(OCTANS) + 1E-9); }
    public int slowTicks() { return (int) Math.round(80 * strength(OCTANS)); }
    public float freezeRadius() { return (float) (4 * strength(HOROLOGIUM)); }
    public double targets() { return 1 + 2 * strength(BOOTES); }
    public double linkRange() { return 4 + 2 * strength(BOOTES); }
    public double caches() { return 0.5 * strength(MINERALIS); }

    // Roll the fractional part once per attack, chain or kill, never once per candidate.
    public static int roll(double expected, RandomSource random) {
        int whole = (int) expected;
        return whole + (expected > whole && random.nextDouble() < expected - whole ? 1 : 0);
    }
}
