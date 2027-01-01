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
            INITIAL_CAPACITY, INITIAL_CAPACITY, INITIAL_STARS, INITIAL_STARS, true, 0L, 0L, 0L, 0L, false);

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
        mana = Double.isFinite(mana) ? Mth.clamp(mana, 0.0D, capacity) : 0.0D;
        starCapacity = Math.max(1, starCapacity);
        stars = Double.isFinite(stars) ? Mth.clamp(stars, 0.0D, starCapacity) : 0.0D;
    }

    public static boolean isUnlocked(Player player) {
        LogicalSide side = player.level().isClientSide() ? LogicalSide.CLIENT : LogicalSide.SERVER;
        return ResearchManager.getProgress(player, side).wasOnceAttuned();
    }

    public static boolean canUseEquipment(Player player) {
        return CreativeEquipmentRules.bypassesCosts(player) || isUnlocked(player);
    }

    public int displayedStars() {
        return Math.min(MAX_DISPLAY_STARS, this.starCapacity);
    }

    public double displayStarUnit() {
        return Math.max(1.0D, this.starCapacity / (double) MAX_DISPLAY_STARS);
    }

    public float starCharge(double displayedStars, int rank) {
        double step = this.displayStarUnit();
        double start = rank * step;
        double size = Math.min(step, this.starCapacity - start);
        return size > 0.0D ? (float) Mth.clamp((displayedStars - start) / size, 0.0D, 1.0D) : 0F;
    }

    public float starLoss(double before, double after, int rank) {
        return Math.max(0F, this.starCharge(before, rank) - this.starCharge(after, rank));
    }

    public double litBackgroundStars(double displayedMana, int backgroundCount) {
        return this.capacity <= backgroundCount ? displayedMana : displayedMana * backgroundCount / this.capacity;
    }

    public double scaledGlimmerStars(double displayedMana, int visualCount) {
        return this.capacity > 0 ? Mth.clamp(displayedMana * visualCount / this.capacity, 0.0D, visualCount) : 0.0D;
    }

    public StellarMana delayRecovery(long now) {
        long target = now + ModConfigAA.manaRecoveryDelayTicks();
        if (this.recoverAfter >= target) {
            return this;
        }
        return new StellarMana(this.mana, this.capacity, this.stars, this.starCapacity, this.showNumbers,
                target, this.starsRecoverAfter, this.skyOrderSeed, this.glimmerOrderSeed, this.capacityOverridden);
    }

    public StellarMana delayStarsRecovery(long now) {
        long target = now + ModConfigAA.manaRecoveryDelayTicks();
        if (this.starsRecoverAfter >= target) {
            return this;
        }
        return new StellarMana(this.mana, this.capacity, this.stars, this.starCapacity, this.showNumbers,
                this.recoverAfter, target, this.skyOrderSeed, this.glimmerOrderSeed, this.capacityOverridden);
    }

    public StellarMana withMana(double amount, RandomSource random) {
        StellarMana state = this.mana == this.capacity && amount < this.mana
                ? this.randomizeGlimmerOrder(random) : this;
        return state.withManaInCurrentOrder(amount);
    }

    public StellarMana withManaInCurrentOrder(double amount) {
        return new StellarMana(amount, this.capacity, this.stars, this.starCapacity, this.showNumbers,
                this.recoverAfter, this.starsRecoverAfter, this.skyOrderSeed, this.glimmerOrderSeed, this.capacityOverridden);
    }

    public StellarMana withStars(double amount, RandomSource random) {
        StellarMana state = this.stars == this.starCapacity && amount < this.stars
                ? this.randomizeSkyOrder(random) : this;
        return state.withStarsInCurrentOrder(amount);
    }

    public StellarMana withStarsInCurrentOrder(double amount) {
        return new StellarMana(this.mana, this.capacity, amount, this.starCapacity, this.showNumbers,
                this.recoverAfter, this.starsRecoverAfter, this.skyOrderSeed, this.glimmerOrderSeed, this.capacityOverridden);
    }

    public StellarMana withStarCapacity(int newStarCapacity, boolean overridden) {
        int clamped = Mth.clamp(newStarCapacity, 1, MAX_STAR_CAPACITY);
        return this.withCapacities(clamped * MANA_PER_STAR, clamped, overridden);
    }

    public StellarMana withCapacities(int newCapacity, int newStarCapacity, boolean overridden) {
        return new StellarMana(this.mana, newCapacity, this.stars, newStarCapacity, this.showNumbers,
                this.recoverAfter, this.starsRecoverAfter, this.skyOrderSeed, this.glimmerOrderSeed, overridden);
    }

    public StellarMana showNumbers(boolean visible) {
        return new StellarMana(this.mana, this.capacity, this.stars, this.starCapacity, visible,
                this.recoverAfter, this.starsRecoverAfter, this.skyOrderSeed, this.glimmerOrderSeed, this.capacityOverridden);
    }

    private StellarMana randomizeGlimmerOrder(RandomSource random) {
        long seed = nextNonZeroSeed(random);
        return new StellarMana(this.mana, this.capacity, this.stars, this.starCapacity, this.showNumbers,
                this.recoverAfter, this.starsRecoverAfter, this.skyOrderSeed, seed, this.capacityOverridden);
    }

    private StellarMana randomizeSkyOrder(RandomSource random) {
        long seed = nextNonZeroSeed(random);
        return new StellarMana(this.mana, this.capacity, this.stars, this.starCapacity, this.showNumbers,
                this.recoverAfter, this.starsRecoverAfter, seed, this.glimmerOrderSeed, this.capacityOverridden);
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

    private static long nextNonZeroSeed(RandomSource random) {
        long seed = random.nextLong();
        return seed == 0L ? 1L : seed;
    }
}
