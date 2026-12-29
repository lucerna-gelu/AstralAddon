package com.fly.astraladdon.common.mana;

import com.fly.astraladdon.common.config.CreativeEquipmentRules;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import hellfirepvp.astralsorcery.common.research.ResearchManager;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.LogicalSide;

import java.util.Optional;

public record StellarMana(
        double mana,
        int capacity,
        double stars,
        int starCapacity,
        boolean showNumbers,
        long recoverAfter,
        long starsRecoverAfter,
        long skyOrderSeed,
        long glimmerOrderSeed,
        boolean capacityOverridden) {
    public static final int MANA_PER_STAR = 100;
    public static final int MAX_STAR_CAPACITY = Integer.MAX_VALUE / MANA_PER_STAR;
    public static final int INITIAL_STARS = 3;
    public static final int MAX_DISPLAY_STARS = 10;
    public static final int INITIAL_CAPACITY = INITIAL_STARS * MANA_PER_STAR;
    public static final int PROGRESSION_LIMIT = MAX_DISPLAY_STARS * MANA_PER_STAR;
    public static final int RECOVERY_DELAY = 200;
    public static final StellarMana INITIAL = new StellarMana(
            INITIAL_CAPACITY, INITIAL_CAPACITY, INITIAL_STARS, INITIAL_STARS, true, 0, 0, 0, 0, false);

    public static final Codec<StellarMana> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("mana").forGetter(StellarMana::mana),
            Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("capacity", INITIAL_CAPACITY).forGetter(StellarMana::capacity),
            Codec.DOUBLE.optionalFieldOf("stars").forGetter(state -> Optional.of(state.stars())),
            Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("star_capacity").forGetter(state -> Optional.of(state.starCapacity())),
            Codec.BOOL.optionalFieldOf("show_numbers", true).forGetter(StellarMana::showNumbers),
            Codec.LONG.optionalFieldOf("recover_after", 0L).forGetter(StellarMana::recoverAfter),
            Codec.LONG.optionalFieldOf("stars_recover_after").forGetter(state -> Optional.of(state.starsRecoverAfter())),
            Codec.LONG.optionalFieldOf("sky_order_seed", 0L).forGetter(StellarMana::skyOrderSeed),
            Codec.LONG.optionalFieldOf("glimmer_order_seed").forGetter(state -> Optional.of(state.glimmerOrderSeed())),
            Codec.BOOL.optionalFieldOf("capacity_overridden").forGetter(state -> Optional.of(state.capacityOverridden()))
    ).apply(instance, (mana, capacity, stars, starCapacity, showNumbers, recoverAfter, starsRecoverAfter,
                       skyOrderSeed, glimmerOrderSeed, overridden) -> {
        int resolvedStarCapacity = starCapacity.orElseGet(() -> defaultStarCapacity(capacity));
        double resolvedStars = stars.orElseGet(() -> Math.min(resolvedStarCapacity, mana / MANA_PER_STAR));
        // In older saves, only the admin command could change the starting capacity.
        return new StellarMana(mana, capacity, resolvedStars, resolvedStarCapacity, showNumbers,
                recoverAfter, starsRecoverAfter.orElse(recoverAfter),
                skyOrderSeed, glimmerOrderSeed.orElse(skyOrderSeed),
                overridden.orElse(capacity != INITIAL_CAPACITY));
    }));

    public static final StreamCodec<RegistryFriendlyByteBuf, StellarMana> STREAM_CODEC = StreamCodec.of(
            StellarMana::write, StellarMana::read);

    public StellarMana {
        capacity = Math.max(1, capacity);
        mana = Double.isFinite(mana) ? Mth.clamp(mana, 0, capacity) : 0;
        starCapacity = Math.max(1, starCapacity);
        stars = Double.isFinite(stars) ? Mth.clamp(stars, 0, starCapacity) : 0;
    }

    private static void write(RegistryFriendlyByteBuf buf, StellarMana state) {
        buf.writeDouble(state.mana);
        buf.writeVarInt(state.capacity);
        buf.writeDouble(state.stars);
        buf.writeVarInt(state.starCapacity);
        buf.writeBoolean(state.showNumbers);
        buf.writeVarLong(state.recoverAfter);
        buf.writeVarLong(state.starsRecoverAfter);
        buf.writeLong(state.skyOrderSeed);
        buf.writeLong(state.glimmerOrderSeed);
        buf.writeBoolean(state.capacityOverridden);
    }

    private static StellarMana read(RegistryFriendlyByteBuf buf) {
        return new StellarMana(
                buf.readDouble(),
                buf.readVarInt(),
                buf.readDouble(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readVarLong(),
                buf.readVarLong(),
                buf.readLong(),
                buf.readLong(),
                buf.readBoolean());
    }

    private static int defaultStarCapacity(int capacity) {
        return Math.max(1, (Math.max(1, capacity) - 1) / MANA_PER_STAR + 1);
    }

    public static boolean isUnlocked(Player player) {
        LogicalSide side = player.level().isClientSide() ? LogicalSide.CLIENT : LogicalSide.SERVER;
        return ResearchManager.getProgress(player, side).wasOnceAttuned();
    }

    public static boolean canUseEquipment(Player player) {
        return CreativeEquipmentRules.bypassesCosts(player) || isUnlocked(player);
    }

    public int displayedStars() {
        return Math.min(MAX_DISPLAY_STARS, starCapacity);
    }

    public double displayStarUnit() {
        return Math.max(1.0, starCapacity / (double) MAX_DISPLAY_STARS);
    }

    public float starCharge(double displayedStars, int rank) {
        double step = displayStarUnit();
        double start = rank * step;
        double size = Math.min(step, starCapacity - start);
        return size > 0 ? (float) Mth.clamp((displayedStars - start) / size, 0, 1) : 0;
    }

    public float starLoss(double before, double after, int rank) {
        return Math.max(0F, starCharge(before, rank) - starCharge(after, rank));
    }

    public double litBackgroundStars(double displayedMana, int backgroundCount) {
        return capacity <= backgroundCount ? displayedMana : displayedMana * backgroundCount / capacity;
    }

    public double scaledGlimmerStars(double displayedMana, int visualCount) {
        return capacity > 0 ? Mth.clamp(displayedMana * visualCount / capacity, 0.0, visualCount) : 0.0;
    }

    public StellarMana delayRecovery(long now) {
        long target = now + ModConfigAA.manaRecoveryDelayTicks();
        if (recoverAfter >= target) {
            return this;
        }
        return new StellarMana(mana, capacity, stars, starCapacity, showNumbers,
                target, starsRecoverAfter, skyOrderSeed, glimmerOrderSeed, capacityOverridden);
    }

    public StellarMana delayStarsRecovery(long now) {
        long target = now + ModConfigAA.manaRecoveryDelayTicks();
        if (starsRecoverAfter >= target) {
            return this;
        }
        return new StellarMana(mana, capacity, stars, starCapacity, showNumbers,
                recoverAfter, target, skyOrderSeed, glimmerOrderSeed, capacityOverridden);
    }

    public StellarMana withMana(double amount, RandomSource random) {
        StellarMana state = mana == capacity && amount < mana ? randomizeGlimmerOrder(random) : this;
        return state.withManaInCurrentOrder(amount);
    }

    private StellarMana randomizeGlimmerOrder(RandomSource random) {
        long seed = nextNonZeroSeed(random);
        return new StellarMana(mana, capacity, stars, starCapacity, showNumbers,
                recoverAfter, starsRecoverAfter, skyOrderSeed, seed, capacityOverridden);
    }

    public StellarMana withManaInCurrentOrder(double amount) {
        return new StellarMana(amount, capacity, stars, starCapacity, showNumbers,
                recoverAfter, starsRecoverAfter, skyOrderSeed, glimmerOrderSeed, capacityOverridden);
    }

    public StellarMana withStars(double amount, RandomSource random) {
        StellarMana state = stars == starCapacity && amount < stars ? randomizeSkyOrder(random) : this;
        return state.withStarsInCurrentOrder(amount);
    }

    private StellarMana randomizeSkyOrder(RandomSource random) {
        long seed = nextNonZeroSeed(random);
        return new StellarMana(mana, capacity, stars, starCapacity, showNumbers,
                recoverAfter, starsRecoverAfter, seed, glimmerOrderSeed, capacityOverridden);
    }

    public StellarMana withStarsInCurrentOrder(double amount) {
        return new StellarMana(mana, capacity, amount, starCapacity, showNumbers,
                recoverAfter, starsRecoverAfter, skyOrderSeed, glimmerOrderSeed, capacityOverridden);
    }

    public StellarMana withStarCapacity(int newStarCapacity, boolean overridden) {
        int clamped = Mth.clamp(newStarCapacity, 1, MAX_STAR_CAPACITY);
        return withCapacities(clamped * MANA_PER_STAR, clamped, overridden);
    }

    public StellarMana withCapacities(int newCapacity, int newStarCapacity, boolean overridden) {
        return new StellarMana(mana, newCapacity, stars, newStarCapacity, showNumbers,
                recoverAfter, starsRecoverAfter, skyOrderSeed, glimmerOrderSeed, overridden);
    }

    public StellarMana showNumbers(boolean visible) {
        return new StellarMana(mana, capacity, stars, starCapacity, visible,
                recoverAfter, starsRecoverAfter, skyOrderSeed, glimmerOrderSeed, capacityOverridden);
    }

    private static long nextNonZeroSeed(RandomSource random) {
        long seed = random.nextLong();
        return seed == 0 ? 1 : seed;
    }
}
