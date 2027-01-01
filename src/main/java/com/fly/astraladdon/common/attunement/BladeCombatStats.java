package com.fly.astraladdon.common.attunement;

import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.perk.BladePlayerBonuses;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS;
import net.minecraft.util.RandomSource;

import java.util.List;

import static com.fly.astraladdon.common.attunement.BladeAttunement.*;

public class BladeCombatStats {

    public static final float BASE_DAMAGE = 6F;
    public static final int BASE_ATTACK_COOLDOWN = 24;
    public static final double BASE_TARGET_RANGE = 12.0D;
    public static final int FORNAX_DESCENT_TICKS = 6;
    public static final int STARFIRE_REFRESH_TICKS = 10;
    public static final int HOROLOGIUM_TICKS = 40;

    private static final float DAMAGE_PER_CUT = 0.5F;
    // One cut tier corresponds to Sharpness I (+1 damage in Java 1.21.1).
    private static final double PLAYER_FLAT_DAMAGE_SCALE = DAMAGE_PER_CUT;
    private static final double PLAYER_FLAT_ATTACK_SPEED_SCALE = 0.5D;
    private static final double BASE_ECHO_TARGET_RANGE = 8.0D;
    private static final int BASE_BURN_INTERVAL_TICKS = 10;
    private static final int BASE_BURN_DURATION_TICKS = 80;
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

    private BladeCombatStats(CrystalAttributesComponent attributes, BladePlayerBonuses bonuses, int[] attunementCounts) {
        System.arraycopy(attunementCounts, 0, this.counts, 0, ATTUNEMENTS.length);
        this.bonuses = bonuses;
        this.baseDamage = ModConfigAA.astralBladeBaseDamage()
                + DAMAGE_PER_CUT * attributes.getAttributeTier(CrystalPropertiesAS.CUT);
        int focus = attributes.getAttributeTier(CrystalPropertiesAS.STARLIGHT_FOCUS);
        for (BladeAttunement star : ATTUNEMENTS) {
            int count = this.count(star);
            if (count == 0) continue;
            this.mask |= 1 << star.ordinal();
            int specific = CrystalPropertiesAS.getProperty(star.constellation())
                    .map(property -> attributes.getAttributeTier(property.get())).orElse(0);
            this.strengths[star.ordinal()] = (1.0D + 0.025D * focus) * Math.pow(1.2D, specific) * (4.0D * count / (count + 3.0D));
        }
    }

    public static BladeCombatStats forDarkTwin(CrystalAttributesComponent attributes,
                                               BladePlayerBonuses bonuses, int activeSkyMask,
                                               int whiteLucernaCount) {
        int[] skyCounts = new int[ATTUNEMENTS.length];
        for (BladeAttunement star : ATTUNEMENTS) {
            if (((activeSkyMask >> star.ordinal()) & 1) != 0) {
                skyCounts[star.ordinal()] = 3;
            }
        }
        // Dark Twin inherits the White Sword's Lucerna layers for baseline rift sensing and stacks sky Lucerna on top.
        skyCounts[LUCERNA.ordinal()] += Math.max(0, whiteLucernaCount);
        return new BladeCombatStats(attributes, bonuses, skyCounts);
    }

    // Roll the fractional part once per attack, chain, or kill, never once per candidate.
    public static int roll(double expected, RandomSource random) {
        int whole = (int) expected;
        return whole + (expected > whole && random.nextDouble() < expected - whole ? 1 : 0);
    }

    public int mask() {
        return this.mask;
    }

    public int count(BladeAttunement star) {
        return this.counts[star.ordinal()];
    }

    public double strength(BladeAttunement star) {
        return this.strengths[star.ordinal()];
    }

    public double attackMultiplier() {
        return this.count(DISCIDIA) == 0 ? 1.0D : 2.0D * this.strength(DISCIDIA);
    }

    public BladePlayerBonuses bonuses() {
        return this.bonuses;
    }

    public float damage() {
        return ModConfigAA.scaleDamage(
                this.bonuses.damage().apply(this.baseDamage * this.attackMultiplier(), PLAYER_FLAT_DAMAGE_SCALE));
    }

    public double cooldownMultiplier() {
        return 1.0D / (1.0D + this.strength(VICIO));
    }

    public double cooldown() {
        int baseCooldown = ModConfigAA.astralBladeBaseCooldownTicks();
        double attacksPerSecond = this.bonuses.speed().apply(
                20.0D / baseCooldown / this.cooldownMultiplier(),
                PLAYER_FLAT_ATTACK_SPEED_SCALE);
        return attacksPerSecond > 0.0D ? 20.0D / attacksPerSecond : Double.POSITIVE_INFINITY;
    }

    public double targetRange() {
        return ModConfigAA.astralBladeBaseTargetRange() * this.targetRangeMultiplier();
    }

    public double echoTargetRange() {
        return ModConfigAA.astralBladeBaseTargetRange()
                * (BASE_ECHO_TARGET_RANGE / BASE_TARGET_RANGE) * this.targetRangeMultiplier();
    }

    public double armorRemaining() {
        return this.count(EVORSIO) == 0 ? 1.0D : 0.5D / this.strength(EVORSIO);
    }

    public double wardRatio() {
        return 0.25D * this.strength(ARMARA);
    }

    public float wardCapacity(float health) {
        return (float) (health * this.strength(ARMARA));
    }

    public double leechRatio() {
        return 0.20D * this.strength(AEVITAS);
    }

    public int burnInterval() {
        double scale = Math.sqrt(this.strength(FORNAX));
        return scale == 0.0D ? 0 : Math.max(1, (int) Math.round(BASE_BURN_INTERVAL_TICKS / scale));
    }

    public int burnTicks() {
        return (int) Math.round(BASE_BURN_DURATION_TICKS * Math.sqrt(this.strength(FORNAX)));
    }

    public float burnDamage() {
        return (float) (this.damage() * 0.18D * this.strength(FORNAX));
    }

    public double echoes() {
        return this.strength(PELOTRIO);
    }

    public double echoRatio() {
        return this.echoes() == 0.0D ? 0.0D : 0.45D + 0.10D * (this.echoes() - 1.0D);
    }

    public int slowLevel() {
        return (int) Math.floor(2.0D * this.strength(OCTANS) + 1.0E-9D);
    }

    public int slowTicks() {
        return (int) Math.round(80.0D * this.strength(OCTANS));
    }

    public float freezeRadius() {
        return (float) (4.0D * this.strength(HOROLOGIUM));
    }

    public double targets() {
        return 1.0D + 2.0D * this.strength(BOOTES);
    }

    public double linkRange() {
        return 4.0D + 2.0D * this.strength(BOOTES);
    }

    public double caches() {
        return 0.5D * this.strength(MINERALIS);
    }

    private double targetRangeMultiplier() {
        return 1.0D + this.strength(LUCERNA);
    }

    private static int[] countsFromSockets(List<BladeSocket> available, int bonusMask) {
        int[] result = new int[ATTUNEMENTS.length];
        for (BladeAttunement star : ATTUNEMENTS) {
            result[star.ordinal()] = (bonusMask >> star.ordinal()) & 1;
        }
        for (BladeSocket slot : available) {
            if (slot.filled()) {
                result[slot.star().ordinal()]++;
            }
        }
        return result;
    }
}
