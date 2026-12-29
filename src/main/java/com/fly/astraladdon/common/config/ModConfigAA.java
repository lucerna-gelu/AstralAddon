package com.fly.astraladdon.common.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * NeoForge configuration specs for Astral Addon (client &amp; server).
 * All getters fall back safely to their defaults whenever a spec is not yet loaded (e.g., datagen).
 */
public final class ModConfigAA {
    public static final ModConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    public static final ModConfigSpec SERVER_SPEC;
    public static final Server SERVER;

    static {
        var clientPair = new ModConfigSpec.Builder().configure(Client::new);
        CLIENT_SPEC = clientPair.getRight();
        CLIENT = clientPair.getLeft();

        var serverPair = new ModConfigSpec.Builder().configure(Server::new);
        SERVER_SPEC = serverPair.getRight();
        SERVER = serverPair.getLeft();
    }

    private ModConfigAA() {}

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC);
        container.registerConfig(ModConfig.Type.SERVER, SERVER_SPEC);
    }

    // =========================================================================
    // Client accessors
    // =========================================================================

    public static boolean showManaNumbers() {
        return !CLIENT_SPEC.isLoaded() || CLIENT.showManaNumbers.get();
    }

    public static double starfieldDensity() {
        return CLIENT_SPEC.isLoaded() ? CLIENT.starfieldDensity.get() : 1.0;
    }

    public static boolean enableEquipmentTooltips() {
        return !CLIENT_SPEC.isLoaded() || CLIENT.enableEquipmentTooltips.get();
    }

    public static boolean enableEquipmentLore() {
        return !CLIENT_SPEC.isLoaded() || CLIENT.enableEquipmentLore.get();
    }

    public static boolean soundsEnabled() {
        return !CLIENT_SPEC.isLoaded() || CLIENT.soundsEnabled.get();
    }

    // =========================================================================
    // Global combat multipliers & helpers
    // =========================================================================

    public static double globalDamageMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.globalDamageMultiplier.get() : 1.0;
    }

    public static double globalGlimmerCostMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.globalGlimmerCostMultiplier.get() : 1.0;
    }

    public static float scaleDamage(double baseDamage) {
        return (float) Math.max(0.0, baseDamage * globalDamageMultiplier());
    }

    public static double scaleGlimmerCost(double baseCost) {
        return Math.max(0.0, baseCost * globalGlimmerCostMultiplier());
    }

    // =========================================================================
    // Stellar Mana accessors
    // =========================================================================

    /** Glimmer restored per 5-tick recovery pulse out of combat (converted from per-second config). */
    public static double glimmerBaseRecoveryPerPulse() {
        double perSec = SERVER_SPEC.isLoaded() ? SERVER.glimmerRecoveryPerSecond.get() : 1.0;
        return perSec * 0.25; // 5 ticks = 0.25 seconds
    }

    /** Glimmer restored per 5-tick recovery pulse under a clear night sky. */
    public static double glimmerNightRecoveryPerPulse() {
        double mult = SERVER_SPEC.isLoaded() ? SERVER.nightSkyRecoveryMultiplier.get() : 3.0;
        return glimmerBaseRecoveryPerPulse() * mult;
    }

    public static int manaRecoveryDelayTicks() {
        return SERVER_SPEC.isLoaded() ? SERVER.manaRecoveryDelayTicks.get() : 200;
    }

    // =========================================================================
    // Weapon accessors
    // =========================================================================

    public static float astralBladeBaseDamage() {
        return (float) (SERVER_SPEC.isLoaded() ? SERVER.astralBladeBaseDamage.get() : 6.0);
    }

    public static int astralBladeBaseCooldownTicks() {
        return SERVER_SPEC.isLoaded() ? SERVER.astralBladeBaseCooldownTicks.get() : 24;
    }

    public static double astralBladeBaseTargetRange() {
        return SERVER_SPEC.isLoaded() ? SERVER.astralBladeBaseTargetRange.get() : 12.0;
    }

    public static double astralBladeStrikeGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.astralBladeStrikeGlimmerCost.get() : 1.0);
    }

    public static float sovereignCleaveDamageMultiplier() {
        return (float) (SERVER_SPEC.isLoaded() ? SERVER.sovereignCleaveDamageMultiplier.get() : 1.8);
    }

    public static float radiancePrismBoltDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBoltDamage.get() : 10.0);
    }

    public static double radiancePrismBoltGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBoltGlimmerCost.get() : 3.0);
    }

    public static float radiancePrismBeamDamagePerTick() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBeamDamagePerTick.get() : 3.0);
    }

    public static double radiancePrismBeamGlimmerCostPerHalfSec() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBeamGlimmerCostPerHalfSec.get() : 3.0);
    }

    public static double radiancePrismBeamMaxRange() {
        return SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBeamMaxRange.get() : 72.0;
    }

    public static float rainySeasonRainDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.rainySeasonRainDamage.get() : 4.5);
    }

    public static float rainySeasonMeteorDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.rainySeasonMeteorDamage.get() : 40.0);
    }

    public static float rainySeasonDownpourDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.rainySeasonDownpourDamage.get() : 5.0);
    }

    public static double rainySeasonRainGlimmerCostPerHalfSec() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.rainySeasonRainGlimmerCostPerHalfSec.get() : 4.0);
    }

    public static int rainySeasonMeteorStarCost() {
        return SERVER_SPEC.isLoaded() ? SERVER.rainySeasonMeteorStarCost.get() : 1;
    }

    public static double libraSingleGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.libraSingleGlimmerCost.get() : 35.0);
    }

    public static int libraGrandStarCost() {
        return SERVER_SPEC.isLoaded() ? SERVER.libraGrandStarCost.get() : 1;
    }

    public static double libraCastRange() {
        return SERVER_SPEC.isLoaded() ? SERVER.libraCastRange.get() : 48.0;
    }

    public static double libraAfterlifeRange() {
        return SERVER_SPEC.isLoaded() ? SERVER.libraAfterlifeRange.get() : 24.0;
    }

    // =========================================================================
    // Curio accessors
    // =========================================================================

    public static int bottledStarsRescueStarCost() {
        return SERVER_SPEC.isLoaded() ? SERVER.bottledStarsRescueStarCost.get() : 1;
    }

    public static int bottledStarsVeilDurationTicks() {
        return SERVER_SPEC.isLoaded() ? SERVER.bottledStarsVeilDurationTicks.get() : 200;
    }

    public static float bottledStarsBoltDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.bottledStarsBoltDamage.get() : 3.0);
    }

    public static float celestialMantleShieldChargePerSecond() {
        return (float) (SERVER_SPEC.isLoaded() ? SERVER.celestialMantleShieldChargePerSecond.get() : 1.0);
    }

    public static double celestialMantleShieldChargeGlimmerPerPoint() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.celestialMantleShieldChargeGlimmerPerPoint.get() : 1.0);
    }

    public static float celestialMantleDamageReductionRatio() {
        return (float) (SERVER_SPEC.isLoaded() ? SERVER.celestialMantleDamageReductionRatio.get() : 0.5);
    }

    public static double celestialMantleDamageGuardGlimmerPerPoint() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.celestialMantleDamageGuardGlimmerPerPoint.get() : 1.0);
    }

    public static double astralShellUpkeepGlimmerPerSecond() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.astralShellUpkeepGlimmerPerSecond.get() : 1.0);
    }

    public static double astralShellVirtualArmorMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.astralShellVirtualArmorMultiplier.get() : 1.0;
    }

    public static double astralShellWornArmorBonusMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.astralShellWornArmorBonusMultiplier.get() : 1.0;
    }

    public static boolean astralShellDoubleArmorEnchantments() {
        return !SERVER_SPEC.isLoaded() || SERVER.astralShellDoubleArmorEnchantments.get();
    }

    public static double astralShellDurabilityPerGlimmer() {
        double base = SERVER_SPEC.isLoaded() ? SERVER.astralShellDurabilityPerGlimmer.get() : 5.0;
        double costMult = globalGlimmerCostMultiplier();
        return costMult <= 1.0E-6 ? Double.POSITIVE_INFINITY : base / costMult;
    }

    public static double nightHunterFocusGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.nightHunterFocusGlimmerCost.get() : 4.0);
    }

    public static double nightHunterVolleyGlimmerPerTick() {
        double perSec = SERVER_SPEC.isLoaded() ? SERVER.nightHunterVolleyGlimmerCostPerSecond.get() : 8.0;
        return scaleGlimmerCost(perSec / 20.0);
    }

    public static double nightHunterVolleyArrowBaseDamage() {
        double base = SERVER_SPEC.isLoaded() ? SERVER.nightHunterVolleyArrowBaseDamage.get() : 1.45;
        return Math.max(0.0, base * globalDamageMultiplier());
    }

    public static double whereStarsReturnGlimmerMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.whereStarsReturnGlimmerMultiplier.get() : 1.0;
    }

    public static double whereStarsReturnStarMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.whereStarsReturnStarMultiplier.get() : 1.0;
    }

    public static double whereStarsReturnAbsorbRadius() {
        return SERVER_SPEC.isLoaded() ? SERVER.whereStarsReturnAbsorbRadius.get() : 32.0;
    }

    public static double starblessedAnkhTransmuteGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.starblessedAnkhTransmuteGlimmerCost.get() : 3.0);
    }

    // =========================================================================
    // Authority accessors
    // =========================================================================

    public static int spectralMaxPhaseThickness() {
        return SERVER_SPEC.isLoaded() ? SERVER.spectralMaxPhaseThickness.get() : 4;
    }

    public static int spectralMaxAdaptationStages() {
        return SERVER_SPEC.isLoaded() ? SERVER.spectralMaxAdaptationStages.get() : 5;
    }

    public static int spectralRetainedAdaptationSlots() {
        return SERVER_SPEC.isLoaded() ? SERVER.spectralRetainedAdaptationSlots.get() : 5;
    }

    // =========================================================================
    // Client Spec
    // =========================================================================

    public static final class Client {
        public final ModConfigSpec.BooleanValue showManaNumbers;
        public final ModConfigSpec.DoubleValue starfieldDensity;
        public final ModConfigSpec.BooleanValue enableEquipmentTooltips;
        public final ModConfigSpec.BooleanValue enableEquipmentLore;
        public final ModConfigSpec.BooleanValue soundsEnabled;

        Client(ModConfigSpec.Builder builder) {
            builder.comment("Client-side HUD settings for Astral Addon.").push("hud");
            showManaNumbers = builder
                    .comment("Show numeric Bright Stars and Glimmer values beneath the miniature sky HUD.")
                    .define("showManaNumbers", true);
            builder.pop();

            builder.comment("Client-side visual and tooltip rendering settings.").push("rendering");
            starfieldDensity = builder
                    .comment("Density multiplier (0.25 - 1.0) for high-count starfields (Astral Courtyard dome & Libra canopy). Lower this on integrated GPUs.")
                    .defineInRange("starfieldDensity", 1.0, 0.25, 1.0);
            enableEquipmentTooltips = builder
                    .comment("Enable animated starfield and divine title shaders on equipment tooltips.")
                    .define("enableEquipmentTooltips", true);
            enableEquipmentLore = builder
                    .comment("Show poetic epigraph lines at the bottom of equipment tooltips.")
                    .define("enableEquipmentLore", true);
            builder.pop();

            builder.comment("Client-side audio settings.").push("audio");
            soundsEnabled = builder
                    .comment("Master toggle for Astral Addon sound effects on this client.")
                    .define("soundsEnabled", true);
            builder.pop();
        }
    }

    // =========================================================================
    // Server Spec
    // =========================================================================

    public static final class Server {
        // Global combat multipliers
        public final ModConfigSpec.DoubleValue globalDamageMultiplier;
        public final ModConfigSpec.DoubleValue globalGlimmerCostMultiplier;

        // Stellar Mana
        public final ModConfigSpec.DoubleValue glimmerRecoveryPerSecond;
        public final ModConfigSpec.DoubleValue nightSkyRecoveryMultiplier;
        public final ModConfigSpec.IntValue manaRecoveryDelayTicks;

        // Weapons - Astral Blade (Fated Star & Sovereign)
        public final ModConfigSpec.DoubleValue astralBladeBaseDamage;
        public final ModConfigSpec.IntValue astralBladeBaseCooldownTicks;
        public final ModConfigSpec.DoubleValue astralBladeBaseTargetRange;
        public final ModConfigSpec.DoubleValue astralBladeStrikeGlimmerCost;
        public final ModConfigSpec.DoubleValue sovereignCleaveDamageMultiplier;

        // Weapons - Radiance Prism (Afterglow)
        public final ModConfigSpec.DoubleValue radiancePrismBoltDamage;
        public final ModConfigSpec.DoubleValue radiancePrismBoltGlimmerCost;
        public final ModConfigSpec.DoubleValue radiancePrismBeamDamagePerTick;
        public final ModConfigSpec.DoubleValue radiancePrismBeamGlimmerCostPerHalfSec;
        public final ModConfigSpec.DoubleValue radiancePrismBeamMaxRange;

        // Weapons - Rainy Season
        public final ModConfigSpec.DoubleValue rainySeasonRainDamage;
        public final ModConfigSpec.DoubleValue rainySeasonMeteorDamage;
        public final ModConfigSpec.DoubleValue rainySeasonDownpourDamage;
        public final ModConfigSpec.DoubleValue rainySeasonRainGlimmerCostPerHalfSec;
        public final ModConfigSpec.IntValue rainySeasonMeteorStarCost;

        // Weapons - Libra
        public final ModConfigSpec.DoubleValue libraSingleGlimmerCost;
        public final ModConfigSpec.IntValue libraGrandStarCost;
        public final ModConfigSpec.DoubleValue libraCastRange;
        public final ModConfigSpec.DoubleValue libraAfterlifeRange;

        // Curios - Bottled Stars
        public final ModConfigSpec.IntValue bottledStarsRescueStarCost;
        public final ModConfigSpec.IntValue bottledStarsVeilDurationTicks;
        public final ModConfigSpec.DoubleValue bottledStarsBoltDamage;

        // Curios - Celestial Gossamer
        public final ModConfigSpec.DoubleValue celestialMantleShieldChargePerSecond;
        public final ModConfigSpec.DoubleValue celestialMantleShieldChargeGlimmerPerPoint;
        public final ModConfigSpec.DoubleValue celestialMantleDamageReductionRatio;
        public final ModConfigSpec.DoubleValue celestialMantleDamageGuardGlimmerPerPoint;

        // Curios - Astral Shell
        public final ModConfigSpec.DoubleValue astralShellUpkeepGlimmerPerSecond;
        public final ModConfigSpec.DoubleValue astralShellVirtualArmorMultiplier;
        public final ModConfigSpec.DoubleValue astralShellWornArmorBonusMultiplier;
        public final ModConfigSpec.BooleanValue astralShellDoubleArmorEnchantments;
        public final ModConfigSpec.DoubleValue astralShellDurabilityPerGlimmer;

        // Curios - Night Hunter's Diadem
        public final ModConfigSpec.DoubleValue nightHunterFocusGlimmerCost;
        public final ModConfigSpec.DoubleValue nightHunterVolleyGlimmerCostPerSecond;
        public final ModConfigSpec.DoubleValue nightHunterVolleyArrowBaseDamage;

        // Curios - Where Stars Return
        public final ModConfigSpec.DoubleValue whereStarsReturnGlimmerMultiplier;
        public final ModConfigSpec.DoubleValue whereStarsReturnStarMultiplier;
        public final ModConfigSpec.DoubleValue whereStarsReturnAbsorbRadius;

        // Curios - Starblessed Ankh
        public final ModConfigSpec.DoubleValue starblessedAnkhTransmuteGlimmerCost;

        // Authority - Astral Phantasm (Spectral)
        public final ModConfigSpec.IntValue spectralMaxPhaseThickness;
        public final ModConfigSpec.IntValue spectralMaxAdaptationStages;
        public final ModConfigSpec.IntValue spectralRetainedAdaptationSlots;

        Server(ModConfigSpec.Builder builder) {
            builder.comment(
                    "Global combat scaling multipliers applied multiplicatively on top of per-item settings.",
                    "Final value = per-item value * global multiplier.",
                    "Note: Libra's proportional max-health judgment does not scale with globalDamageMultiplier,",
                    "and integer Bright Star costs do not scale with globalGlimmerCostMultiplier."
            ).push("combat");
            globalDamageMultiplier = builder
                    .comment("Global multiplier applied to all flat weapon and ability damage in Astral Addon.")
                    .defineInRange("globalDamageMultiplier", 1.0, 0.05, 20.0);
            globalGlimmerCostMultiplier = builder
                    .comment("Global multiplier applied to all Glimmer costs (set to 0.0 for free Glimmer usage).")
                    .defineInRange("globalGlimmerCostMultiplier", 1.0, 0.0, 10.0);
            builder.pop();

            builder.comment("Stellar Mana passive recovery settings.").push("stellar_mana");
            glimmerRecoveryPerSecond = builder
                    .comment("Base Glimmer restored per second out of combat (daytime or indoors). Bright Stars recover proportionally at 1/100 of this rate.")
                    .defineInRange("glimmerRecoveryPerSecond", 1.0, 0.0, 400.0);
            nightSkyRecoveryMultiplier = builder
                    .comment("Recovery speed multiplier while standing under a clear night sky.")
                    .defineInRange("nightSkyRecoveryMultiplier", 3.0, 1.0, 20.0);
            manaRecoveryDelayTicks = builder
                    .comment("Ticks (20 ticks = 1 second) after combat or mana consumption before passive recovery resumes.")
                    .defineInRange("manaRecoveryDelayTicks", 200, 0, 2400);
            builder.pop();

            builder.comment("Per-weapon balance settings.").push("weapons");

            builder.comment(
                    "Fated Star (Astral Blade) & King of Constellations.",
                    "All 12 constellation attunements, Fornax starfire, Pelotrio echoes, and Sovereign abilities scale multiplicatively from these base stats."
            ).push("astral_blade");
            astralBladeBaseDamage = builder
                    .comment("Base attack damage before Cut tiers, Discidia attunements, Perks, and globalDamageMultiplier.")
                    .defineInRange("baseDamage", 6.0, 0.5, 500.0);
            astralBladeBaseCooldownTicks = builder
                    .comment("Base attack interval in ticks (20 ticks = 1 second) before Vicio attunements and Perks.")
                    .defineInRange("baseAttackCooldownTicks", 24, 2, 200);
            astralBladeBaseTargetRange = builder
                    .comment("Base targeting range in blocks before Lucerna attunements (echo targeting scales proportionally at 2/3 of this value).")
                    .defineInRange("baseTargetRange", 12.0, 2.0, 128.0);
            astralBladeStrikeGlimmerCost = builder
                    .comment("Glimmer consumed per blade strike (scaled by globalGlimmerCostMultiplier; crowned Sovereign blades remain free).")
                    .defineInRange("strikeGlimmerCost", 1.0, 0.0, 100.0);
            sovereignCleaveDamageMultiplier = builder
                    .comment("Damage multiplier for the Sovereign white blade's aerial cleave relative to a standard blade strike.")
                    .defineInRange("sovereignCleaveDamageMultiplier", 1.8, 0.2, 20.0);
            builder.pop();

            builder.comment("Afterglow (Radiance Prism).").push("radiance_prism");
            radiancePrismBoltDamage = builder
                    .comment("Left-click homing bolt damage (scaled by globalDamageMultiplier).")
                    .defineInRange("boltDamage", 10.0, 0.5, 500.0);
            radiancePrismBoltGlimmerCost = builder
                    .comment("Glimmer consumed per left-click homing bolt (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("boltGlimmerCost", 3.0, 0.0, 100.0);
            radiancePrismBeamDamagePerTick = builder
                    .comment("Right-click continuous beam damage dealt per tick (20 ticks = 1 second; scaled by globalDamageMultiplier).")
                    .defineInRange("beamDamagePerTick", 3.0, 0.1, 200.0);
            radiancePrismBeamGlimmerCostPerHalfSec = builder
                    .comment("Glimmer consumed every 10 ticks (0.5 seconds) while charging and firing the beam (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("beamGlimmerCostPerHalfSec", 3.0, 0.0, 100.0);
            radiancePrismBeamMaxRange = builder
                    .comment("Maximum lock-on and beam reach in blocks.")
                    .defineInRange("beamMaxRange", 72.0, 8.0, 256.0);
            builder.pop();

            builder.comment("Rainy Season.").push("rainy_season");
            rainySeasonRainDamage = builder
                    .comment("Left-click umbrella star rain damage per hit (hits every 6 ticks; scaled by globalDamageMultiplier).")
                    .defineInRange("rainDamage", 4.5, 0.5, 500.0);
            rainySeasonMeteorDamage = builder
                    .comment("Right-click falling meteor impact damage across its 10-block radius (scaled by globalDamageMultiplier).")
                    .defineInRange("meteorDamage", 40.0, 1.0, 2000.0);
            rainySeasonDownpourDamage = builder
                    .comment("Post-meteor downpour damage per hit (hits every 4 ticks; scaled by globalDamageMultiplier).")
                    .defineInRange("downpourDamage", 5.0, 0.5, 500.0);
            rainySeasonRainGlimmerCostPerHalfSec = builder
                    .comment("Glimmer consumed every 10 ticks (0.5 seconds) while holding the umbrella open (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("rainGlimmerCostPerHalfSec", 4.0, 0.0, 100.0);
            rainySeasonMeteorStarCost = builder
                    .comment("Bright Stars consumed to call down a meteor and downpour (integer cost, unaffected by globalGlimmerCostMultiplier).")
                    .defineInRange("meteorStarCost", 1, 0, 10);
            builder.pop();

            builder.comment("Libra. Judgment scales proportionally with attacker damage vs. your max health.").push("libra");
            libraSingleGlimmerCost = builder
                    .comment("Glimmer consumed for left-click single-target Judgment (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("singleGlimmerCost", 35.0, 0.0, 500.0);
            libraGrandStarCost = builder
                    .comment("Bright Stars consumed for right-click area Judgment (integer cost).")
                    .defineInRange("grandStarCost", 1, 0, 10);
            libraCastRange = builder
                    .comment("Maximum targeting and area radius in blocks for single and grand Judgment.")
                    .defineInRange("castRange", 48.0, 8.0, 160.0);
            libraAfterlifeRange = builder
                    .comment("Automatic judgment radius in blocks for settling overflow (>100%) species debt.")
                    .defineInRange("afterlifeRange", 24.0, 4.0, 128.0);
            builder.pop();

            builder.pop(); // weapons

            builder.comment("Per-curio balance settings.").push("curios");

            builder.comment("Bottled Stars.").push("bottled_stars");
            bottledStarsRescueStarCost = builder
                    .comment("Bright Stars consumed to prevent fatal damage (integer cost).")
                    .defineInRange("rescueStarCost", 1, 0, 10);
            bottledStarsVeilDurationTicks = builder
                    .comment("Duration of Astral Veil granted on rescue in ticks (20 ticks = 1 second).")
                    .defineInRange("veilDurationTicks", 200, 0, 2400);
            bottledStarsBoltDamage = builder
                    .comment("Damage dealt by each retaliatory homing starlight bolt (scaled by globalDamageMultiplier).")
                    .defineInRange("boltDamage", 3.0, 0.0, 200.0);
            builder.pop();

            builder.comment("Celestial Gossamer.").push("celestial_mantle");
            celestialMantleShieldChargePerSecond = builder
                    .comment("Star Shield points restored per second while below max health.")
                    .defineInRange("shieldChargePerSecond", 1.0, 0.0, 100.0);
            celestialMantleShieldChargeGlimmerPerPoint = builder
                    .comment("Glimmer spent per 1 point of Star Shield restored (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("shieldChargeGlimmerPerPoint", 1.0, 0.0, 50.0);
            celestialMantleDamageReductionRatio = builder
                    .comment("Fraction of remaining post-armor/post-shield damage absorbed by Celestial Gossamer (0.5 = 50%).")
                    .defineInRange("damageReductionRatio", 0.5, 0.0, 1.0);
            celestialMantleDamageGuardGlimmerPerPoint = builder
                    .comment("Glimmer spent per 1 point of remaining damage absorbed (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("damageGuardGlimmerPerPoint", 1.0, 0.0, 50.0);
            builder.pop();

            builder.comment("Astral Shell.").push("astral_shell");
            astralShellUpkeepGlimmerPerSecond = builder
                    .comment("Glimmer consumed per second to sustain Astral Armor (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("upkeepGlimmerPerSecond", 1.0, 0.0, 100.0);
            astralShellVirtualArmorMultiplier = builder
                    .comment("Multiplier applied uniformly to all 4 virtual Astral Armor slots (default 1.0 = 15 total armor, 8 total toughness).")
                    .defineInRange("virtualArmorMultiplier", 1.0, 0.0, 10.0);
            astralShellWornArmorBonusMultiplier = builder
                    .comment("Extra stat multiplier copied from worn armor (1.0 = +100% / doubled stats, 0.5 = +50%, 0.0 = disabled).")
                    .defineInRange("wornArmorBonusMultiplier", 1.0, 0.0, 10.0);
            astralShellDoubleArmorEnchantments = builder
                    .comment("Whether Astral Shell doubles the effective enchantment levels on worn armor.")
                    .define("doubleArmorEnchantments", true);
            astralShellDurabilityPerGlimmer = builder
                    .comment("Base durability points prevented or repaired per 1 Glimmer (effective cost scales with globalGlimmerCostMultiplier).")
                    .defineInRange("durabilityPerGlimmer", 5.0, 0.1, 200.0);
            builder.pop();

            builder.comment(
                    "Night Hunter's Diadem.",
                    "Both Focus and Volley modes inherit bow enchantments (Power, Flame, Punch, and modded arrow enchantments)."
            ).push("night_hunter_crown");
            nightHunterFocusGlimmerCost = builder
                    .comment("Glimmer consumed per Focus-mode Starlight Arrow shot (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("focusGlimmerCost", 4.0, 0.0, 100.0);
            nightHunterVolleyGlimmerCostPerSecond = builder
                    .comment("Glimmer consumed per second while channeling Volley arrow rain (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("volleyGlimmerCostPerSecond", 8.0, 0.0, 200.0);
            nightHunterVolleyArrowBaseDamage = builder
                    .comment("Base arrow damage parameter for Volley arrows before bow enchantments, velocity scaling, and globalDamageMultiplier.")
                    .defineInRange("volleyArrowBaseDamage", 1.45, 0.1, 100.0);
            builder.pop();

            builder.comment("Where Stars Return.").push("where_stars_return");
            whereStarsReturnGlimmerMultiplier = builder
                    .comment("Multiplier applied to Glimmer restored from slain creatures.")
                    .defineInRange("glimmerRestoreMultiplier", 1.0, 0.0, 20.0);
            whereStarsReturnStarMultiplier = builder
                    .comment("Multiplier applied to Bright Stars restored from slain creatures.")
                    .defineInRange("starRestoreMultiplier", 1.0, 0.0, 20.0);
            whereStarsReturnAbsorbRadius = builder
                    .comment("Radius in blocks within which a wearer can absorb motes from another player's kills.")
                    .defineInRange("absorbRadius", 32.0, 4.0, 128.0);
            builder.pop();

            builder.comment("Starblessed Ankh.").push("starblessed_ankh");
            starblessedAnkhTransmuteGlimmerCost = builder
                    .comment("Glimmer consumed to transmute a blocked harmful status effect into a beneficial blessing (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("transmuteGlimmerCost", 3.0, 0.0, 100.0);
            builder.pop();

            builder.pop(); // curios

            builder.comment("Astral Phantasm (Spectral Artifact authority) settings.").push("authority").push("spectral");
            spectralMaxPhaseThickness = builder
                    .comment("Maximum solid wall thickness in blocks that Astral Phantasm can phase through.")
                    .defineInRange("maxPhaseThickness", 4, 1, 16);
            spectralMaxAdaptationStages = builder
                    .comment("Number of adaptation stages required for full immunity against a damage source (each stage reduces damage by 1/N).")
                    .defineInRange("maxAdaptationStages", 5, 1, 20);
            spectralRetainedAdaptationSlots = builder
                    .comment("Number of highest-damage adaptation memories retained after leaving combat.")
                    .defineInRange("retainedAdaptationSlots", 5, 1, 32);
            builder.pop(2);
        }
    }
}
