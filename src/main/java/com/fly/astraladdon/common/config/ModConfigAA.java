package com.fly.astraladdon.common.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

public class ModConfigAA {

    public static final ModConfigSpec CLIENT_SPEC;
    public static final Client CLIENT;

    public static final ModConfigSpec SERVER_SPEC;
    public static final Server SERVER;

    static {
        Pair<Client, ModConfigSpec> clientPair = new ModConfigSpec.Builder().configure(Client::new);
        CLIENT_SPEC = clientPair.getRight();
        CLIENT = clientPair.getLeft();

        Pair<Server, ModConfigSpec> serverPair = new ModConfigSpec.Builder().configure(Server::new);
        SERVER_SPEC = serverPair.getRight();
        SERVER = serverPair.getLeft();
    }

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC);
        container.registerConfig(ModConfig.Type.SERVER, SERVER_SPEC);
    }

    // Client

    public static boolean showManaNumbers() {
        return !CLIENT_SPEC.isLoaded() || CLIENT.showManaNumbers.get();
    }

    public static double starfieldDensity() {
        return CLIENT_SPEC.isLoaded() ? CLIENT.starfieldDensity.get() : 1.0D;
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

    // Global combat multipliers

    public static double globalDamageMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.globalDamageMultiplier.get() : 1.0D;
    }

    public static double globalGlimmerCostMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.globalGlimmerCostMultiplier.get() : 1.0D;
    }

    public static float scaleDamage(double baseDamage) {
        return (float) Math.max(0.0D, baseDamage * globalDamageMultiplier());
    }

    public static double scaleGlimmerCost(double baseCost) {
        return Math.max(0.0D, baseCost * globalGlimmerCostMultiplier());
    }

    // Stellar Mana

    public static double glimmerBaseRecoveryPerPulse() {
        double perSec = SERVER_SPEC.isLoaded() ? SERVER.glimmerRecoveryPerSecond.get() : 1.0D;
        return perSec * 0.25D;
    }

    public static double glimmerNightRecoveryPerPulse() {
        double mult = SERVER_SPEC.isLoaded() ? SERVER.nightSkyRecoveryMultiplier.get() : 3.0D;
        return glimmerBaseRecoveryPerPulse() * mult;
    }

    public static int manaRecoveryDelayTicks() {
        return SERVER_SPEC.isLoaded() ? SERVER.manaRecoveryDelayTicks.get() : 200;
    }

    // Weapons

    public static float astralBladeBaseDamage() {
        return (float) (SERVER_SPEC.isLoaded() ? SERVER.astralBladeBaseDamage.get() : 6.0D);
    }

    public static int astralBladeBaseCooldownTicks() {
        return SERVER_SPEC.isLoaded() ? SERVER.astralBladeBaseCooldownTicks.get() : 24;
    }

    public static double astralBladeBaseTargetRange() {
        return SERVER_SPEC.isLoaded() ? SERVER.astralBladeBaseTargetRange.get() : 12.0D;
    }

    public static double astralBladeStrikeGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.astralBladeStrikeGlimmerCost.get() : 1.0D);
    }

    public static float sovereignCleaveDamageMultiplier() {
        return (float) (SERVER_SPEC.isLoaded() ? SERVER.sovereignCleaveDamageMultiplier.get() : 1.8D);
    }

    public static float radiancePrismBoltDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBoltDamage.get() : 10.0D);
    }

    public static double radiancePrismBoltGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBoltGlimmerCost.get() : 3.0D);
    }

    public static float radiancePrismBeamDamagePerTick() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBeamDamagePerTick.get() : 3.0D);
    }

    public static double radiancePrismBeamGlimmerCostPerHalfSec() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBeamGlimmerCostPerHalfSec.get() : 3.0D);
    }

    public static double radiancePrismBeamMaxRange() {
        return SERVER_SPEC.isLoaded() ? SERVER.radiancePrismBeamMaxRange.get() : 72.0D;
    }

    public static float rainySeasonRainDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.rainySeasonRainDamage.get() : 4.5D);
    }

    public static float rainySeasonMeteorDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.rainySeasonMeteorDamage.get() : 40.0D);
    }

    public static float rainySeasonDownpourDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.rainySeasonDownpourDamage.get() : 5.0D);
    }

    public static double rainySeasonRainGlimmerCostPerHalfSec() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.rainySeasonRainGlimmerCostPerHalfSec.get() : 4.0D);
    }

    public static int rainySeasonMeteorStarCost() {
        return SERVER_SPEC.isLoaded() ? SERVER.rainySeasonMeteorStarCost.get() : 1;
    }

    public static double libraSingleGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.libraSingleGlimmerCost.get() : 35.0D);
    }

    public static int libraGrandStarCost() {
        return SERVER_SPEC.isLoaded() ? SERVER.libraGrandStarCost.get() : 1;
    }

    public static double libraCastRange() {
        return SERVER_SPEC.isLoaded() ? SERVER.libraCastRange.get() : 48.0D;
    }

    public static double libraAfterlifeRange() {
        return SERVER_SPEC.isLoaded() ? SERVER.libraAfterlifeRange.get() : 24.0D;
    }

    // Curios

    public static int bottledStarsRescueStarCost() {
        return SERVER_SPEC.isLoaded() ? SERVER.bottledStarsRescueStarCost.get() : 1;
    }

    public static int bottledStarsVeilDurationTicks() {
        return SERVER_SPEC.isLoaded() ? SERVER.bottledStarsVeilDurationTicks.get() : 200;
    }

    public static float bottledStarsBoltDamage() {
        return scaleDamage(SERVER_SPEC.isLoaded() ? SERVER.bottledStarsBoltDamage.get() : 3.0D);
    }

    public static float celestialMantleShieldChargePerSecond() {
        return (float) (SERVER_SPEC.isLoaded() ? SERVER.celestialMantleShieldChargePerSecond.get() : 1.0D);
    }

    public static double celestialMantleShieldChargeGlimmerPerPoint() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.celestialMantleShieldChargeGlimmerPerPoint.get() : 1.0D);
    }

    public static float celestialMantleDamageReductionRatio() {
        return (float) (SERVER_SPEC.isLoaded() ? SERVER.celestialMantleDamageReductionRatio.get() : 0.5D);
    }

    public static double celestialMantleDamageGuardGlimmerPerPoint() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.celestialMantleDamageGuardGlimmerPerPoint.get() : 1.0D);
    }

    public static double astralShellUpkeepGlimmerPerSecond() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.astralShellUpkeepGlimmerPerSecond.get() : 1.0D);
    }

    public static double astralShellVirtualArmorMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.astralShellVirtualArmorMultiplier.get() : 1.0D;
    }

    public static double astralShellWornArmorBonusMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.astralShellWornArmorBonusMultiplier.get() : 1.0D;
    }

    public static boolean astralShellDoubleArmorEnchantments() {
        return !SERVER_SPEC.isLoaded() || SERVER.astralShellDoubleArmorEnchantments.get();
    }

    public static double astralShellDurabilityPerGlimmer() {
        double base = SERVER_SPEC.isLoaded() ? SERVER.astralShellDurabilityPerGlimmer.get() : 5.0D;
        double costMult = globalGlimmerCostMultiplier();
        return costMult <= 1.0E-6D ? Double.POSITIVE_INFINITY : base / costMult;
    }

    public static double nightHunterFocusGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.nightHunterFocusGlimmerCost.get() : 4.0D);
    }

    public static double nightHunterVolleyGlimmerPerTick() {
        double perSec = SERVER_SPEC.isLoaded() ? SERVER.nightHunterVolleyGlimmerCostPerSecond.get() : 8.0D;
        return scaleGlimmerCost(perSec / 20.0D);
    }

    public static double nightHunterVolleyArrowBaseDamage() {
        double base = SERVER_SPEC.isLoaded() ? SERVER.nightHunterVolleyArrowBaseDamage.get() : 1.45D;
        return Math.max(0.0D, base * globalDamageMultiplier());
    }

    public static double whereStarsReturnGlimmerMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.whereStarsReturnGlimmerMultiplier.get() : 1.0D;
    }

    public static double whereStarsReturnStarMultiplier() {
        return SERVER_SPEC.isLoaded() ? SERVER.whereStarsReturnStarMultiplier.get() : 1.0D;
    }

    public static double whereStarsReturnAbsorbRadius() {
        return SERVER_SPEC.isLoaded() ? SERVER.whereStarsReturnAbsorbRadius.get() : 32.0D;
    }

    public static double starblessedAnkhTransmuteGlimmerCost() {
        return scaleGlimmerCost(SERVER_SPEC.isLoaded() ? SERVER.starblessedAnkhTransmuteGlimmerCost.get() : 3.0D);
    }

    // Authority

    public static int spectralMaxPhaseThickness() {
        return SERVER_SPEC.isLoaded() ? SERVER.spectralMaxPhaseThickness.get() : 4;
    }

    public static int spectralMaxAdaptationStages() {
        return SERVER_SPEC.isLoaded() ? SERVER.spectralMaxAdaptationStages.get() : 5;
    }

    public static int spectralRetainedAdaptationSlots() {
        return SERVER_SPEC.isLoaded() ? SERVER.spectralRetainedAdaptationSlots.get() : 5;
    }

    public static class Client {

        public final ModConfigSpec.BooleanValue showManaNumbers;
        public final ModConfigSpec.DoubleValue starfieldDensity;
        public final ModConfigSpec.BooleanValue enableEquipmentTooltips;
        public final ModConfigSpec.BooleanValue enableEquipmentLore;
        public final ModConfigSpec.BooleanValue soundsEnabled;

        Client(ModConfigSpec.Builder builder) {
            builder.comment("Client-side HUD settings for Astral Addon.").push("hud");
            this.showManaNumbers = builder
                    .comment("Show numeric Bright Stars and Glimmer values beneath the miniature sky HUD.")
                    .define("showManaNumbers", true);
            builder.pop();

            builder.comment("Client-side visual and tooltip rendering settings.").push("rendering");
            this.starfieldDensity = builder
                    .comment("Density multiplier (0.25 - 1.0) for high-count starfields (Astral Courtyard dome & Libra canopy). Lower this on integrated GPUs.")
                    .defineInRange("starfieldDensity", 1.0D, 0.25D, 1.0D);
            this.enableEquipmentTooltips = builder
                    .comment("Enable animated starfield and divine title shaders on equipment tooltips.")
                    .define("enableEquipmentTooltips", true);
            this.enableEquipmentLore = builder
                    .comment("Show poetic epigraph lines at the bottom of equipment tooltips.")
                    .define("enableEquipmentLore", true);
            builder.pop();

            builder.comment("Client-side audio settings.").push("audio");
            this.soundsEnabled = builder
                    .comment("Master toggle for Astral Addon sound effects on this client.")
                    .define("soundsEnabled", true);
            builder.pop();
        }
    }

    public static class Server {

        public final ModConfigSpec.DoubleValue globalDamageMultiplier;
        public final ModConfigSpec.DoubleValue globalGlimmerCostMultiplier;

        public final ModConfigSpec.DoubleValue glimmerRecoveryPerSecond;
        public final ModConfigSpec.DoubleValue nightSkyRecoveryMultiplier;
        public final ModConfigSpec.IntValue manaRecoveryDelayTicks;

        public final ModConfigSpec.DoubleValue astralBladeBaseDamage;
        public final ModConfigSpec.IntValue astralBladeBaseCooldownTicks;
        public final ModConfigSpec.DoubleValue astralBladeBaseTargetRange;
        public final ModConfigSpec.DoubleValue astralBladeStrikeGlimmerCost;
        public final ModConfigSpec.DoubleValue sovereignCleaveDamageMultiplier;

        public final ModConfigSpec.DoubleValue radiancePrismBoltDamage;
        public final ModConfigSpec.DoubleValue radiancePrismBoltGlimmerCost;
        public final ModConfigSpec.DoubleValue radiancePrismBeamDamagePerTick;
        public final ModConfigSpec.DoubleValue radiancePrismBeamGlimmerCostPerHalfSec;
        public final ModConfigSpec.DoubleValue radiancePrismBeamMaxRange;

        public final ModConfigSpec.DoubleValue rainySeasonRainDamage;
        public final ModConfigSpec.DoubleValue rainySeasonMeteorDamage;
        public final ModConfigSpec.DoubleValue rainySeasonDownpourDamage;
        public final ModConfigSpec.DoubleValue rainySeasonRainGlimmerCostPerHalfSec;
        public final ModConfigSpec.IntValue rainySeasonMeteorStarCost;

        public final ModConfigSpec.DoubleValue libraSingleGlimmerCost;
        public final ModConfigSpec.IntValue libraGrandStarCost;
        public final ModConfigSpec.DoubleValue libraCastRange;
        public final ModConfigSpec.DoubleValue libraAfterlifeRange;

        public final ModConfigSpec.IntValue bottledStarsRescueStarCost;
        public final ModConfigSpec.IntValue bottledStarsVeilDurationTicks;
        public final ModConfigSpec.DoubleValue bottledStarsBoltDamage;

        public final ModConfigSpec.DoubleValue celestialMantleShieldChargePerSecond;
        public final ModConfigSpec.DoubleValue celestialMantleShieldChargeGlimmerPerPoint;
        public final ModConfigSpec.DoubleValue celestialMantleDamageReductionRatio;
        public final ModConfigSpec.DoubleValue celestialMantleDamageGuardGlimmerPerPoint;

        public final ModConfigSpec.DoubleValue astralShellUpkeepGlimmerPerSecond;
        public final ModConfigSpec.DoubleValue astralShellVirtualArmorMultiplier;
        public final ModConfigSpec.DoubleValue astralShellWornArmorBonusMultiplier;
        public final ModConfigSpec.BooleanValue astralShellDoubleArmorEnchantments;
        public final ModConfigSpec.DoubleValue astralShellDurabilityPerGlimmer;

        public final ModConfigSpec.DoubleValue nightHunterFocusGlimmerCost;
        public final ModConfigSpec.DoubleValue nightHunterVolleyGlimmerCostPerSecond;
        public final ModConfigSpec.DoubleValue nightHunterVolleyArrowBaseDamage;

        public final ModConfigSpec.DoubleValue whereStarsReturnGlimmerMultiplier;
        public final ModConfigSpec.DoubleValue whereStarsReturnStarMultiplier;
        public final ModConfigSpec.DoubleValue whereStarsReturnAbsorbRadius;

        public final ModConfigSpec.DoubleValue starblessedAnkhTransmuteGlimmerCost;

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
            this.globalDamageMultiplier = builder
                    .comment("Global multiplier applied to all flat weapon and ability damage in Astral Addon.")
                    .defineInRange("globalDamageMultiplier", 1.0D, 0.05D, 20.0D);
            this.globalGlimmerCostMultiplier = builder
                    .comment("Global multiplier applied to all Glimmer costs (set to 0.0 for free Glimmer usage).")
                    .defineInRange("globalGlimmerCostMultiplier", 1.0D, 0.0D, 10.0D);
            builder.pop();

            builder.comment("Stellar Mana passive recovery settings.").push("stellar_mana");
            this.glimmerRecoveryPerSecond = builder
                    .comment("Base Glimmer restored per second out of combat (daytime or indoors). Bright Stars recover proportionally at 1/100 of this rate.")
                    .defineInRange("glimmerRecoveryPerSecond", 1.0D, 0.0D, 400.0D);
            this.nightSkyRecoveryMultiplier = builder
                    .comment("Recovery speed multiplier while standing under a clear night sky.")
                    .defineInRange("nightSkyRecoveryMultiplier", 3.0D, 1.0D, 20.0D);
            this.manaRecoveryDelayTicks = builder
                    .comment("Ticks (20 ticks = 1 second) after combat or mana consumption before passive recovery resumes.")
                    .defineInRange("manaRecoveryDelayTicks", 200, 0, 2400);
            builder.pop();

            builder.comment("Per-weapon balance settings.").push("weapons");

            builder.comment(
                    "Fated Star (Astral Blade) & King of Constellations.",
                    "All 12 constellation attunements, Fornax starfire, Pelotrio echoes, and Sovereign abilities scale multiplicatively from these base stats."
            ).push("astral_blade");
            this.astralBladeBaseDamage = builder
                    .comment("Base attack damage before Cut tiers, Discidia attunements, Perks, and globalDamageMultiplier.")
                    .defineInRange("baseDamage", 6.0D, 0.5D, 500.0D);
            this.astralBladeBaseCooldownTicks = builder
                    .comment("Base attack interval in ticks (20 ticks = 1 second) before Vicio attunements and Perks.")
                    .defineInRange("baseAttackCooldownTicks", 24, 2, 200);
            this.astralBladeBaseTargetRange = builder
                    .comment("Base targeting range in blocks before Lucerna attunements (echo targeting scales proportionally at 2/3 of this value).")
                    .defineInRange("baseTargetRange", 12.0D, 2.0D, 128.0D);
            this.astralBladeStrikeGlimmerCost = builder
                    .comment("Glimmer consumed per blade strike (scaled by globalGlimmerCostMultiplier; crowned Sovereign blades remain free).")
                    .defineInRange("strikeGlimmerCost", 1.0D, 0.0D, 100.0D);
            this.sovereignCleaveDamageMultiplier = builder
                    .comment("Damage multiplier for the Sovereign white blade's aerial cleave relative to a standard blade strike.")
                    .defineInRange("sovereignCleaveDamageMultiplier", 1.8D, 0.2D, 20.0D);
            builder.pop();

            builder.comment("Afterglow (Radiance Prism).").push("radiance_prism");
            this.radiancePrismBoltDamage = builder
                    .comment("Left-click homing bolt damage (scaled by globalDamageMultiplier).")
                    .defineInRange("boltDamage", 10.0D, 0.5D, 500.0D);
            this.radiancePrismBoltGlimmerCost = builder
                    .comment("Glimmer consumed per left-click homing bolt (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("boltGlimmerCost", 3.0D, 0.0D, 100.0D);
            this.radiancePrismBeamDamagePerTick = builder
                    .comment("Right-click continuous beam damage dealt per tick (20 ticks = 1 second; scaled by globalDamageMultiplier).")
                    .defineInRange("beamDamagePerTick", 3.0D, 0.1D, 200.0D);
            this.radiancePrismBeamGlimmerCostPerHalfSec = builder
                    .comment("Glimmer consumed every 10 ticks (0.5 seconds) while charging and firing the beam (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("beamGlimmerCostPerHalfSec", 3.0D, 0.0D, 100.0D);
            this.radiancePrismBeamMaxRange = builder
                    .comment("Maximum lock-on and beam reach in blocks.")
                    .defineInRange("beamMaxRange", 72.0D, 8.0D, 256.0D);
            builder.pop();

            builder.comment("Rainy Season.").push("rainy_season");
            this.rainySeasonRainDamage = builder
                    .comment("Left-click umbrella star rain damage per hit (hits every 6 ticks; scaled by globalDamageMultiplier).")
                    .defineInRange("rainDamage", 4.5D, 0.5D, 500.0D);
            this.rainySeasonMeteorDamage = builder
                    .comment("Right-click falling meteor impact damage across its 10-block radius (scaled by globalDamageMultiplier).")
                    .defineInRange("meteorDamage", 40.0D, 1.0D, 2000.0D);
            this.rainySeasonDownpourDamage = builder
                    .comment("Post-meteor downpour damage per hit (hits every 4 ticks; scaled by globalDamageMultiplier).")
                    .defineInRange("downpourDamage", 5.0D, 0.5D, 500.0D);
            this.rainySeasonRainGlimmerCostPerHalfSec = builder
                    .comment("Glimmer consumed every 10 ticks (0.5 seconds) while holding the umbrella open (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("rainGlimmerCostPerHalfSec", 4.0D, 0.0D, 100.0D);
            this.rainySeasonMeteorStarCost = builder
                    .comment("Bright Stars consumed to call down a meteor and downpour (integer cost, unaffected by globalGlimmerCostMultiplier).")
                    .defineInRange("meteorStarCost", 1, 0, 10);
            builder.pop();

            builder.comment("Libra. Judgment scales proportionally with attacker damage vs. your max health.").push("libra");
            this.libraSingleGlimmerCost = builder
                    .comment("Glimmer consumed for left-click single-target Judgment (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("singleGlimmerCost", 35.0D, 0.0D, 500.0D);
            this.libraGrandStarCost = builder
                    .comment("Bright Stars consumed for right-click area Judgment (integer cost).")
                    .defineInRange("grandStarCost", 1, 0, 10);
            this.libraCastRange = builder
                    .comment("Maximum targeting and area radius in blocks for single and grand Judgment.")
                    .defineInRange("castRange", 48.0D, 8.0D, 160.0D);
            this.libraAfterlifeRange = builder
                    .comment("Automatic judgment radius in blocks for settling overflow (>100%) species debt.")
                    .defineInRange("afterlifeRange", 24.0D, 4.0D, 128.0D);
            builder.pop();

            builder.pop();

            builder.comment("Per-curio balance settings.").push("curios");

            builder.comment("Bottled Stars.").push("bottled_stars");
            this.bottledStarsRescueStarCost = builder
                    .comment("Bright Stars consumed to prevent fatal damage (integer cost).")
                    .defineInRange("rescueStarCost", 1, 0, 10);
            this.bottledStarsVeilDurationTicks = builder
                    .comment("Duration of Astral Veil granted on rescue in ticks (20 ticks = 1 second).")
                    .defineInRange("veilDurationTicks", 200, 0, 2400);
            this.bottledStarsBoltDamage = builder
                    .comment("Damage dealt by each retaliatory homing starlight bolt (scaled by globalDamageMultiplier).")
                    .defineInRange("boltDamage", 3.0D, 0.0D, 200.0D);
            builder.pop();

            builder.comment("Celestial Gossamer.").push("celestial_mantle");
            this.celestialMantleShieldChargePerSecond = builder
                    .comment("Star Shield points restored per second while below max health.")
                    .defineInRange("shieldChargePerSecond", 1.0D, 0.0D, 100.0D);
            this.celestialMantleShieldChargeGlimmerPerPoint = builder
                    .comment("Glimmer spent per 1 point of Star Shield restored (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("shieldChargeGlimmerPerPoint", 1.0D, 0.0D, 50.0D);
            this.celestialMantleDamageReductionRatio = builder
                    .comment("Fraction of remaining post-armor/post-shield damage absorbed by Celestial Gossamer (0.5 = 50%).")
                    .defineInRange("damageReductionRatio", 0.5D, 0.0D, 1.0D);
            this.celestialMantleDamageGuardGlimmerPerPoint = builder
                    .comment("Glimmer spent per 1 point of remaining damage absorbed (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("damageGuardGlimmerPerPoint", 1.0D, 0.0D, 50.0D);
            builder.pop();

            builder.comment("Astral Shell.").push("astral_shell");
            this.astralShellUpkeepGlimmerPerSecond = builder
                    .comment("Glimmer consumed per second to sustain Astral Armor (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("upkeepGlimmerPerSecond", 1.0D, 0.0D, 100.0D);
            this.astralShellVirtualArmorMultiplier = builder
                    .comment("Multiplier applied uniformly to all 4 virtual Astral Armor slots (default 1.0 = 15 total armor, 8 total toughness).")
                    .defineInRange("virtualArmorMultiplier", 1.0D, 0.0D, 10.0D);
            this.astralShellWornArmorBonusMultiplier = builder
                    .comment("Extra stat multiplier copied from worn armor (1.0 = +100% / doubled stats, 0.5 = +50%, 0.0 = disabled).")
                    .defineInRange("wornArmorBonusMultiplier", 1.0D, 0.0D, 10.0D);
            this.astralShellDoubleArmorEnchantments = builder
                    .comment("Whether Astral Shell doubles the effective enchantment levels on worn armor.")
                    .define("doubleArmorEnchantments", true);
            this.astralShellDurabilityPerGlimmer = builder
                    .comment("Base durability points prevented or repaired per 1 Glimmer (effective cost scales with globalGlimmerCostMultiplier).")
                    .defineInRange("durabilityPerGlimmer", 5.0D, 0.1D, 200.0D);
            builder.pop();

            builder.comment(
                    "Night Hunter's Diadem.",
                    "Both Focus and Volley modes inherit bow enchantments (Power, Flame, Punch, and modded arrow enchantments)."
            ).push("night_hunter_crown");
            this.nightHunterFocusGlimmerCost = builder
                    .comment("Glimmer consumed per Focus-mode Starlight Arrow shot (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("focusGlimmerCost", 4.0D, 0.0D, 100.0D);
            this.nightHunterVolleyGlimmerCostPerSecond = builder
                    .comment("Glimmer consumed per second while channeling Volley arrow rain (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("volleyGlimmerCostPerSecond", 8.0D, 0.0D, 200.0D);
            this.nightHunterVolleyArrowBaseDamage = builder
                    .comment("Base arrow damage parameter for Volley arrows before bow enchantments, velocity scaling, and globalDamageMultiplier.")
                    .defineInRange("volleyArrowBaseDamage", 1.45D, 0.1D, 100.0D);
            builder.pop();

            builder.comment("Where Stars Return.").push("where_stars_return");
            this.whereStarsReturnGlimmerMultiplier = builder
                    .comment("Multiplier applied to Glimmer restored from slain creatures.")
                    .defineInRange("glimmerRestoreMultiplier", 1.0D, 0.0D, 20.0D);
            this.whereStarsReturnStarMultiplier = builder
                    .comment("Multiplier applied to Bright Stars restored from slain creatures.")
                    .defineInRange("starRestoreMultiplier", 1.0D, 0.0D, 20.0D);
            this.whereStarsReturnAbsorbRadius = builder
                    .comment("Radius in blocks within which a wearer can absorb motes from another player's kills.")
                    .defineInRange("absorbRadius", 32.0D, 4.0D, 128.0D);
            builder.pop();

            builder.comment("Starblessed Ankh.").push("starblessed_ankh");
            this.starblessedAnkhTransmuteGlimmerCost = builder
                    .comment("Glimmer consumed to transmute a blocked harmful status effect into a beneficial blessing (scaled by globalGlimmerCostMultiplier).")
                    .defineInRange("transmuteGlimmerCost", 3.0D, 0.0D, 100.0D);
            builder.pop();

            builder.pop();

            builder.comment("Astral Phantasm (Spectral Artifact authority) settings.").push("authority").push("spectral");
            this.spectralMaxPhaseThickness = builder
                    .comment("Maximum solid wall thickness in blocks that Astral Phantasm can phase through.")
                    .defineInRange("maxPhaseThickness", 4, 1, 16);
            this.spectralMaxAdaptationStages = builder
                    .comment("Number of adaptation stages required for full immunity against a damage source (each stage reduces damage by 1/N).")
                    .defineInRange("maxAdaptationStages", 5, 1, 20);
            this.spectralRetainedAdaptationSlots = builder
                    .comment("Number of highest-damage adaptation memories retained after leaving combat.")
                    .defineInRange("retainedAdaptationSlots", 5, 1, 32);
            builder.pop(2);
        }
    }
}
