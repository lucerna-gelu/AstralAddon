package com.fly.astraladdon.common.entity;

import com.fly.astraladdon.common.item.GuidingStarItem;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.network.DimmedStarEffectPacket;
import com.fly.astraladdon.mixin.LumenTransferEffectInvoker;
import com.fly.astraladdon.mixin.StarlightTransmissionHandlerAccessor;
import com.mojang.datafixers.util.Pair;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.lib.ConstellationsAS;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.lumen.LumenStack;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenNode;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenRequestChain;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenRequestHelper;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenTransferNotifiable;
import hellfirepvp.astralsorcery.common.starlight.api.TransmissionReceiverNode;
import hellfirepvp.astralsorcery.common.starlight.api.TransmissionSourceNode;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionChain;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionLevelHandler;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionLevelHelper;
import hellfirepvp.astralsorcery.common.tile.TileStarlightFocusCrystal;
import hellfirepvp.astralsorcery.common.tile.network.FocusCrystalSourceNode;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Indestructible, calmly hovering world entity for unawakened stages (0, 1, 2) of 「黯淡之星」:
 * <ul>
 *   <li>Stage 1 (微光): draws all 14 Astral Lumens in measured 100 mB pulses (22 ticks/pulse, 28 ticks
 *       pause between completed types) and performs a 64-tick ceremonial ascension to Stage 2 (清辉).</li>
 *   <li>Stage 2 (清辉): calls each of the 5 Bright Constellations ONE BY ONE at a 28-tick cadence whenever
 *       their Focus Crystal beams illuminate this spot at night, then performs a 90-tick celestial awakening
 *       ceremony (pickup-locked until completion) to manifest 「引导之星（明耀）」.</li>
 * </ul>
 */
public final class DimmedStarItemEntity extends ItemEntity {
    public static final int LUMEN_COST_PER_TYPE = 500;
    public static final int LUMEN_PULL_STEP = 100;
    public static final int LUMEN_PULL_INTERVAL = 22;
    public static final int LUMEN_TYPE_PAUSE = 28;

    public static final int CONSTELLATION_CALL_INTERVAL = 28;
    public static final int ALL_BRIGHT_MASK = 0b11111;

    public static final int CEREMONY_NONE = 0;
    public static final int CEREMONY_LUMEN_MERGE = 1;
    public static final int CEREMONY_FIVE_STAR_AWAKEN = 2;

    public static final int LUMEN_MERGE_LIFT_TICKS = 144;
    public static final int LUMEN_MERGE_TRANSMUTE_TICK = 184;
    public static final int LUMEN_MERGE_TOTAL_TICKS = 256;

    public static final int FIVE_STAR_LIFT_TICKS = 152;
    public static final int FIVE_STAR_TRANSMUTE_TICK = 232;
    public static final int FIVE_STAR_TOTAL_TICKS = 360;

    // Pentatonic ascending pitches for calling the 5 Bright Constellations one by one
    private static final float[] PENTATONIC_PITCHES = {0.89F, 1.00F, 1.12F, 1.33F, 1.50F};

    public static final List<DeferredHolder<BaseConstellation, BaseConstellation>> BRIGHT_CONSTELLATIONS = List.of(
            ConstellationsAS.AEVITAS,
            ConstellationsAS.ARMARA,
            ConstellationsAS.DISCIDIA,
            ConstellationsAS.EVORSIO,
            ConstellationsAS.VICIO
    );

    private static final EntityDataAccessor<Integer> DATA_LIT_CONSTELLATIONS =
            SynchedEntityData.defineId(DimmedStarItemEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CEREMONY_KIND =
            SynchedEntityData.defineId(DimmedStarItemEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CEREMONY_TICK =
            SynchedEntityData.defineId(DimmedStarItemEntity.class, EntityDataSerializers.INT);

    @Nullable
    private ItemEntity replacedEntity;
    private int lumenPullCooldown = 16;
    private int constellationCallCooldown = 12;
    private double ceremonyBaseY = Double.NaN;
    // Client-local strictly monotonic ceremony start tick (eliminates network SetEntityData jitter during inward orbits!)
    private int lastClientCeremonyKind = CEREMONY_NONE;
    private long clientCeremonyStartTick = -1L;

    public DimmedStarItemEntity(EntityType<? extends DimmedStarItemEntity> type, Level level) {
        super(type, level);
        this.lifespan = Integer.MAX_VALUE;
        this.setInvulnerable(true);
    }

    public void setReplacedEntity(@Nullable ItemEntity replacedEntity) {
        this.replacedEntity = replacedEntity;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_LIT_CONSTELLATIONS, 0);
        builder.define(DATA_CEREMONY_KIND, CEREMONY_NONE);
        builder.define(DATA_CEREMONY_TICK, 0);
    }

    public int getLitConstellationMask() {
        return this.entityData.get(DATA_LIT_CONSTELLATIONS);
    }

    public int getCeremonyKind() {
        return this.entityData.get(DATA_CEREMONY_KIND);
    }

    public int getCeremonyTick() {
        return this.entityData.get(DATA_CEREMONY_TICK);
    }

    /**
     * Strictly monotonic client-side ceremony clock (ticks + partialTick) anchored once when
     * {@link #DATA_CEREMONY_KIND} activates, preventing 20Hz network-sync jitter from making
     * high-speed spiraling Lumen icons and Constellation charts stutter.
     */
    public float getClientCeremonyAge(float partialTick) {
        int kind = getCeremonyKind();
        if (kind == CEREMONY_NONE) {
            this.lastClientCeremonyKind = CEREMONY_NONE;
            this.clientCeremonyStartTick = -1L;
            return 0F;
        }
        long now = this.level().getGameTime();
        if (this.lastClientCeremonyKind != kind || this.clientCeremonyStartTick < 0L) {
            this.lastClientCeremonyKind = kind;
            this.clientCeremonyStartTick = now - Math.max(0, getCeremonyTick());
        }
        return Math.max(0F, (now - this.clientCeremonyStartTick) + partialTick);
    }

    public long getClientCeremonyStartTick() {
        int kind = getCeremonyKind();
        if (kind == CEREMONY_NONE) {
            this.lastClientCeremonyKind = CEREMONY_NONE;
            this.clientCeremonyStartTick = -1L;
            return -1L;
        }
        if (this.lastClientCeremonyKind != kind || this.clientCeremonyStartTick < 0L) {
            this.lastClientCeremonyKind = kind;
            this.clientCeremonyStartTick = this.level().getGameTime() - Math.max(0, getCeremonyTick());
        }
        return this.clientCeremonyStartTick;
    }

    public boolean isConstellationLit(int index) {
        return index >= 0 && index < 5 && ((getLitConstellationMask() & (1 << index)) != 0);
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        // Discard immediately if NeoForge replaced a cosmetic /give fake ItemEntity
        if (this.replacedEntity != null && this.tickCount < 5
                && !this.replacedEntity.isAlive()
                && this.replacedEntity.getAge() >= this.replacedEntity.lifespan - 2) {
            this.discard();
            return;
        }
        ServerLevel serverLevel = (ServerLevel) this.level();

        // Rescue from void so the unique End Ship Dimmed Star can never be lost
        if (this.getY() < serverLevel.getMinBuildHeight() + 1.0) {
            this.setPos(this.getX(), serverLevel.getMinBuildHeight() + 2.0, this.getZ());
            this.setDeltaMovement(0, 0.35, 0);
            this.setNoGravity(true);
        }

        int ceremony = getCeremonyKind();
        if (ceremony != CEREMONY_NONE) {
            tickCeremony(serverLevel, ceremony);
            return;
        }

        // Settle into a calm hover ~0.42 blocks above the supporting block once landed
        BlockPos below = BlockPos.containing(this.getX(), this.getY() - 0.52, this.getZ());
        boolean hasSupport = !serverLevel.getBlockState(below).getCollisionShape(serverLevel, below).isEmpty();
        if (hasSupport && (this.onGround() || this.isNoGravity())) {
            double targetY = below.getY() + 1.42;
            if (!this.isNoGravity()) {
                this.setNoGravity(true);
            }
            double dy = (targetY - this.getY()) * 0.16;
            Vec3 vel = this.getDeltaMovement();
            this.setDeltaMovement(vel.x * 0.72, Math.abs(dy) < 0.004 ? 0.0 : dy, vel.z * 0.72);
        } else if (!hasSupport && this.isNoGravity() && this.getY() > serverLevel.getMinBuildHeight() + 4.0) {
            this.setNoGravity(false);
        }

        ItemStack stack = this.getItem();
        if (stack.isEmpty()) return;
        int stage = GuidingStarItem.getStage(stack);

        if (stage == GuidingStarItem.STAGE_GLIMMER) {
            if (getLitConstellationMask() != 0) this.entityData.set(DATA_LIT_CONSTELLATIONS, 0);
            tickLumenGathering(serverLevel, stack);
        } else if (stage == GuidingStarItem.STAGE_LUSTRE) {
            tickFiveConstellationBeams(serverLevel, stack);
        } else {
            if (getLitConstellationMask() != 0) this.entityData.set(DATA_LIT_CONSTELLATIONS, 0);
        }
    }

    private void tickCeremony(ServerLevel level, int ceremony) {
        int t = getCeremonyTick() + 1;
        this.entityData.set(DATA_CEREMONY_TICK, t);
        this.setNoGravity(true);

        if (Double.isNaN(this.ceremonyBaseY)) {
            this.ceremonyBaseY = this.getY();
        }

        if (ceremony == CEREMONY_LUMEN_MERGE) {
            double targetY;
            if (t <= LUMEN_MERGE_LIFT_TICKS) {
                float u = Mth.clamp(t / (float) LUMEN_MERGE_LIFT_TICKS, 0F, 1F);
                float ease = u * u * (3F - 2F * u);
                targetY = this.ceremonyBaseY + 0.75 * ease;
            } else if (t <= LUMEN_MERGE_TRANSMUTE_TICK) {
                targetY = this.ceremonyBaseY + 0.75;
            } else {
                float u = Mth.clamp((t - LUMEN_MERGE_TRANSMUTE_TICK)
                        / (float) (LUMEN_MERGE_TOTAL_TICKS - LUMEN_MERGE_TRANSMUTE_TICK), 0F, 1F);
                float ease = u * u * (3F - 2F * u);
                targetY = this.ceremonyBaseY + 0.75 * (1.0 - ease);
            }
            this.setDeltaMovement(0, (targetY - this.getY()) * 0.35, 0);

            if (t == LUMEN_MERGE_TRANSMUTE_TICK) {
                ItemStack upgraded = GuidingStarItem.withStage(this.getItem(), GuidingStarItem.STAGE_LUSTRE);
                this.setItem(upgraded);
                sendEffect(level, DimmedStarEffectPacket.lumenMergeBurst(this.position().add(0, 0.35, 0)));
            }
            if (t >= LUMEN_MERGE_TOTAL_TICKS) {
                finishCeremony();
            }
        } else if (ceremony == CEREMONY_FIVE_STAR_AWAKEN) {
            double targetY;
            if (t <= FIVE_STAR_LIFT_TICKS) {
                float u = Mth.clamp(t / (float) FIVE_STAR_LIFT_TICKS, 0F, 1F);
                float ease = u * u * (3F - 2F * u);
                targetY = this.ceremonyBaseY + 1.40 * ease;
            } else if (t <= FIVE_STAR_TRANSMUTE_TICK) {
                targetY = this.ceremonyBaseY + 1.40;
            } else {
                float u = Mth.clamp((t - FIVE_STAR_TRANSMUTE_TICK)
                        / (float) (FIVE_STAR_TOTAL_TICKS - FIVE_STAR_TRANSMUTE_TICK), 0F, 1F);
                float ease = u * u * (3F - 2F * u);
                targetY = this.ceremonyBaseY + 1.40 * (1.0 - ease);
            }
            this.setDeltaMovement(0, (targetY - this.getY()) * 0.35, 0);

            if (t == FIVE_STAR_TRANSMUTE_TICK) {
                ItemStack upgraded = GuidingStarItem.withStage(this.getItem(), GuidingStarItem.STAGE_RADIANT);
                this.setItem(upgraded);
                this.entityData.set(DATA_LIT_CONSTELLATIONS, 0);
                SoundsAA.play(level, this.getX(), this.getY(), this.getZ(),
                        SoundsAA.GUIDING_STAR_GRANT, SoundSource.PLAYERS, 0.95F, 1.05F);
                sendEffect(level, DimmedStarEffectPacket.fiveStarBurst(this.position().add(0, 0.35, 0)));
            }
            if (t >= FIVE_STAR_TOTAL_TICKS) {
                finishCeremony();
            }
        }
    }

    private void finishCeremony() {
        this.entityData.set(DATA_CEREMONY_KIND, CEREMONY_NONE);
        this.entityData.set(DATA_CEREMONY_TICK, 0);
        this.ceremonyBaseY = Double.NaN;
        this.setPickUpDelay(0);
    }

    private void tickLumenGathering(ServerLevel level, ItemStack stack) {
        if (this.lumenPullCooldown > 0) {
            this.lumenPullCooldown--;
            return;
        }
        if (GuidingStarItem.countCompletedLumens(stack, LUMEN_COST_PER_TYPE) >= GuidingStarItem.REQUIRED_LUMENS.size()) {
            beginLumenMergeCeremony(level);
            return;
        }

        BlockPos selfPos = this.blockPosition();
        BlockPos belowPos = BlockPos.containing(this.getX(), this.getY() - 0.55, this.getZ());

        List<LumenAS.DeferredLumen<?>> lumens = GuidingStarItem.REQUIRED_LUMENS;
        for (int idx = 0; idx < lumens.size(); idx++) {
            LumenAS.DeferredLumen<?> holder = lumens.get(idx);
            ResourceLocation id = holder.getId();
            int current = GuidingStarItem.getAbsorbedLumenAmount(stack, id);
            if (current >= LUMEN_COST_PER_TYPE) continue;

            int pullAmount = Math.min(LUMEN_PULL_STEP, LUMEN_COST_PER_TYPE - current);
            Lumen lumen = holder.get();
            LumenStack cost = lumen.stack(pullAmount);
            Optional<LumenRequestChain> chainOpt = requestWithFullAmount(level, selfPos, cost);
            if (chainOpt.isEmpty() && !belowPos.equals(selfPos)) {
                chainOpt = requestWithFullAmount(level, belowPos, cost);
            }
            if (chainOpt.isEmpty()) continue;

            LumenRequestChain chain = chainOpt.get();
            LumenNode source = chain.getEndNode();
            ILumenHandler handler = level.getCapability(ILumenHandler.BLOCK, source.getPos(), null);
            if (handler == null) continue;

            LumenStack drained = handler.drain(cost, ILumenHandler.Action.EXECUTE);
            if (drained.getAmount() <= 0) continue;

            playCenteredLumenTransfer(level, chain, lumen);

            ItemStack updated = stack.copy();
            int newAmount = GuidingStarItem.addAbsorbedLumen(updated, id, drained.getAmount(), LUMEN_COST_PER_TYPE);
            this.setItem(updated);

            int completed = GuidingStarItem.countCompletedLumens(updated, LUMEN_COST_PER_TYPE);
            boolean finishedThisType = newAmount >= LUMEN_COST_PER_TYPE;
            this.lumenPullCooldown = finishedThisType ? LUMEN_TYPE_PAUSE : LUMEN_PULL_INTERVAL;

            sendEffect(level, DimmedStarEffectPacket.lumenPulse(
                    this.getId(), this.position().add(0, 0.42, 0), idx, finishedThisType));

            float basePitch = 0.82F + (completed / (float) lumens.size()) * 0.62F;
            if (finishedThisType) {
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.72F, basePitch + 0.12F);
            } else {
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.AMETHYST_BLOCK_STEP, SoundSource.PLAYERS, 0.32F,
                        basePitch + (newAmount / (float) LUMEN_COST_PER_TYPE) * 0.18F);
            }

            if (completed >= lumens.size()) {
                beginLumenMergeCeremony(level);
            }
            return;
        }

        this.lumenPullCooldown = 20;
    }

    private void playCenteredLumenTransfer(ServerLevel level, LumenRequestChain chain, Lumen lumen) {
        if (!chain.isValid()) return;
        List<Vector3> path = new ArrayList<>(chain.getNodeChain().size() + 1);
        var it = chain.getNodeChain().descendingIterator();
        while (it.hasNext()) {
            LumenNode node = it.next();
            path.add(new Vector3(node.getLineOfSightPos()));
            node.getTile(level, LumenTransferNotifiable.class, false)
                    .ifPresent(tile -> tile.onTransfer(level, lumen));
        }
        // End precisely at the floating Dimmed Star's visual center instead of the integer BlockPos center!
        path.add(new Vector3(this.getX(), this.getY() + 0.42, this.getZ()));
        LumenTransferEffectInvoker.astraladdon$create(lumen, path).sendToNearby(level, BlockPos.ZERO);
    }

    private void beginLumenMergeCeremony(ServerLevel level) {
        this.ceremonyBaseY = this.getY();
        this.entityData.set(DATA_CEREMONY_KIND, CEREMONY_LUMEN_MERGE);
        this.entityData.set(DATA_CEREMONY_TICK, 0);
        this.setPickUpDelay(LUMEN_MERGE_TOTAL_TICKS + 10);
        sendEffect(level, DimmedStarEffectPacket.lumenMergeStart(this.getId(), this.position().add(0, 0.35, 0)));
    }

    private static Optional<LumenRequestChain> requestWithFullAmount(ServerLevel level, BlockPos pos, LumenStack cost) {
        return LumenRequestHelper.requestRelayed(level, pos, cost, node -> {
            ILumenHandler handler = level.getCapability(ILumenHandler.BLOCK, node.getPos(), null);
            if (handler == null) return false;
            return handler.drain(cost, ILumenHandler.Action.SIMULATE).getAmount() >= cost.getAmount();
        });
    }

    private void tickFiveConstellationBeams(ServerLevel level, ItemStack stack) {
        if (this.constellationCallCooldown > 0) {
            this.constellationCallCooldown--;
        }

        // Scan available illuminating Bright Constellation Focus Crystals every 4 ticks
        if ((this.tickCount & 3) != 0) return;

        BlockPos[] crystalPositions = new BlockPos[BRIGHT_CONSTELLATIONS.size()];
        int availableMask = scanAvailableConstellations(level, crystalPositions);

        // Gently extinguish any previously lit constellation whose beam was broken or daylight arrived
        int litMask = getLitConstellationMask();
        int prunedMask = litMask & availableMask;
        if (prunedMask != litMask) {
            litMask = prunedMask;
            this.entityData.set(DATA_LIT_CONSTELLATIONS, litMask);
        }

        // Ordered one-by-one constellation calling (even when all 5 beams are already pointing here!)
        int pendingMask = availableMask & ~litMask;
        if (pendingMask != 0 && this.constellationCallCooldown <= 0) {
            for (int i = 0; i < BRIGHT_CONSTELLATIONS.size(); i++) {
                if ((pendingMask & (1 << i)) == 0) continue;
                litMask |= (1 << i);
                this.entityData.set(DATA_LIT_CONSTELLATIONS, litMask);
                this.constellationCallCooldown = CONSTELLATION_CALL_INTERVAL;

                int litCount = Integer.bitCount(litMask);
                float pitch = PENTATONIC_PITCHES[Math.min(litCount - 1, PENTATONIC_PITCHES.length - 1)];
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.78F, pitch);

                if (crystalPositions[i] != null) {
                    sendEffect(level, DimmedStarEffectPacket.constellationCall(
                            this.getId(), crystalPositions[i], this.position().add(0, 0.42, 0), i));
                }
                break;
            }
        }

        // Once all 5 have been called one-by-one and remain aligned, launch the grand Awakening Ceremony!
        if (litMask == ALL_BRIGHT_MASK && this.constellationCallCooldown <= 8) {
            List<BlockPos> list = new ArrayList<>(5);
            for (BlockPos bp : crystalPositions) {
                if (bp != null) list.add(bp);
            }
            beginFiveStarAwakenCeremony(level, list);
        }
    }

    private void beginFiveStarAwakenCeremony(ServerLevel level, List<BlockPos> emitterPositions) {
        this.ceremonyBaseY = this.getY();
        this.entityData.set(DATA_CEREMONY_KIND, CEREMONY_FIVE_STAR_AWAKEN);
        this.entityData.set(DATA_CEREMONY_TICK, 0);
        this.setPickUpDelay(FIVE_STAR_TOTAL_TICKS + 12);
        sendEffect(level, DimmedStarEffectPacket.fiveStarStart(
                this.getId(), this.position().add(0, 0.42, 0), emitterPositions));
    }

    private int scanAvailableConstellations(ServerLevel level, BlockPos[] outEmitterPositions) {
        if (DayTimeHelper.getCurrentDaytimeDistribution(level) <= 0.05F) return 0;

        Optional<StarlightTransmissionLevelHandler> handlerOpt =
                StarlightTransmissionLevelHelper.getInstance().getHandler(level);
        if (handlerOpt.isEmpty()) return 0;

        Map<TransmissionSourceNode, StarlightTransmissionChain> chains =
                ((StarlightTransmissionHandlerAccessor) handlerOpt.get()).astraladdon$getSourceChains();
        if (chains == null || chains.isEmpty()) return 0;

        BlockPos selfPos = this.blockPosition();
        BlockPos belowPos = BlockPos.containing(this.getX(), this.getY() - 0.55, this.getZ());
        BlockPos pedestalPos = selfPos.below();

        int mask = 0;
        for (Map.Entry<TransmissionSourceNode, StarlightTransmissionChain> entry : chains.entrySet()) {
            if (!(entry.getKey() instanceof FocusCrystalSourceNode focusNode)) continue;
            Optional<BaseConstellation> cstOpt = focusNode.getConstellation();
            if (cstOpt.isEmpty()) continue;

            int bit = constellationBit(cstOpt.get());
            if (bit < 0 || (mask & (1 << bit)) != 0) continue;

            StarlightTransmissionChain chain = entry.getValue();
            if (chain == null) continue;
            if (!chainHitsAny(chain, selfPos, belowPos, pedestalPos)) continue;

            BlockPos crystalPos = focusNode.getNodePos();
            if (!(level.getBlockEntity(crystalPos) instanceof TileStarlightFocusCrystal tile)
                    || !tile.doesSeeSky()) {
                continue;
            }

            mask |= (1 << bit);
            // Resolve the actual final beam emitter (relay Lens / Prism, or direct Focus Crystal) pointing here!
            outEmitterPositions[bit] = resolveBeamEmitter(chain, crystalPos, selfPos, belowPos, pedestalPos);
            if (mask == ALL_BRIGHT_MASK) break;
        }
        return mask;
    }

    private BlockPos resolveBeamEmitter(StarlightTransmissionChain chain, BlockPos fallbackSource,
                                        BlockPos a, BlockPos b, BlockPos c) {
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (Pair<BlockPos, BlockPos> link : chain.getLightConnections()) {
            BlockPos to = link.getSecond();
            if (!to.equals(a) && !to.equals(b) && !to.equals(c)) continue;
            BlockPos from = link.getFirst();
            double dSq = from.distToCenterSqr(this.getX(), this.getY() + 0.42, this.getZ());
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                best = from;
            }
        }
        return best != null ? best : fallbackSource;
    }

    private static boolean chainHitsAny(StarlightTransmissionChain chain, BlockPos a, BlockPos b, BlockPos c) {
        Map<BlockPos, Float> blockEndpoints = chain.getBlockEndpoints();
        if (blockEndpoints.getOrDefault(a, 0F) > 1.0E-3F
                || blockEndpoints.getOrDefault(b, 0F) > 1.0E-3F
                || blockEndpoints.getOrDefault(c, 0F) > 1.0E-3F) {
            return true;
        }
        Map<BlockPos, Float> lossMap = chain.getInvolvedStepLossMap();
        for (TransmissionReceiverNode receiver : chain.getReceiverEndpoints()) {
            BlockPos rPos = receiver.getNodePos();
            if ((rPos.equals(a) || rPos.equals(b) || rPos.equals(c))
                    && lossMap.getOrDefault(rPos, 0F) > 1.0E-3F) {
                return true;
            }
        }
        return false;
    }

    private static int constellationBit(BaseConstellation cst) {
        for (int i = 0; i < BRIGHT_CONSTELLATIONS.size(); i++) {
            if (BRIGHT_CONSTELLATIONS.get(i).get().equals(cst)) {
                return i;
            }
        }
        return -1;
    }

    private void sendEffect(ServerLevel level, DimmedStarEffectPacket packet) {
        PacketDistributor.sendToPlayersNear(level, null, this.getX(), this.getY(), this.getZ(), 96.0, packet);
    }
}
