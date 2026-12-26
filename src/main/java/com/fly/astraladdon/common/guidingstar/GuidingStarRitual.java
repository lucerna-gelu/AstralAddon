package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.item.GuidingStarItem;
import com.fly.astraladdon.common.lib.ItemsAA;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.network.GuidingStarFeedbackPacket;
import com.fly.astraladdon.common.network.GuidingStarSyncPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages Guiding Star ceremonies on Server & Client:
 * - Throw (Q) or right-click Guiding Star under the clear midnight sky -> Guiding Star floats ahead!
 * - As the player walks forward, cardinal 90-degree-turning steps condense out of starlight below
 *   and rise into place ahead of their feet.
 * - Walking backward never pulls the Guiding Star back: it hovers patiently ahead waiting for you.
 * - After ascending 50 blocks (100 steps), the summit Astral Courtyard condenses for the Artifact wish.
 */
public final class GuidingStarRitual {
    public static final long MIDNIGHT_START = 16500L;
    public static final long MIDNIGHT_END = 19500L;
    public static final int INITIAL_UNLOCK_NODES = 6;
    public static final int LEAD_NODES_AHEAD = 7;
    public static final int RETREAT_BUFFER_NODES = 8;
    public static final int FEAR_RETREAT_TRIGGER_NODES = 4;
    public static final int FEAR_HESITATION_TICKS = 85;
    public static final int STEP_CONDENSE_TICKS = 16;
    public static final int COURTYARD_CONDENSE_TICKS = 88;
    public static final int FULFILL_TRANSMUTE_TICK = 46;
    public static final int FULFILL_TOTAL_TICKS = 82;
    public static final int RETURN_ECLIPSE_IN_TICKS = 22;
    public static final int RETURN_TELEPORT_TICK = 36;
    public static final int RETURN_ECLIPSE_HOLD_END = 52;
    public static final int RETURN_ECLIPSE_OUT_END = 74;
    public static final int RETURN_TOTAL_TICKS = 96;
    private static final int MAX_IDLE_TICKS = 20 * 300; // 5 minutes safety timeout

    public enum Phase {
        ASCENDING,
        IN_COURTYARD,
        FULFILLING,
        COMPLETED,
        RETURNING;

        public static Phase byOrdinal(int ord) {
            Phase[] vals = values();
            return ord >= 0 && ord < vals.length ? vals[ord] : ASCENDING;
        }
    }

    private static final Map<ServerLevel, Map<UUID, ServerSession>> SERVER_SESSIONS = new HashMap<>();
    private static final Map<Integer, ClientSession> CLIENT_SESSIONS = new HashMap<>();
    /** Temporary fall-damage immunity granted after exiting a stairway/courtyard ritual by dropping down. */
    private static final Map<UUID, Long> SAFE_FALL_UNTIL = new HashMap<>();

    private GuidingStarRitual() {}

    public static boolean isMidnightClearSky(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!level.dimensionType().hasSkyLight()) return false;
        BlockPos pos = player.blockPosition();
        if (level.isRainingAt(pos) || level.isThundering()) return false;
        if (!level.canSeeSky(pos.above())) return false;
        long dayTime = Math.floorMod(level.getDayTime(), 24000L);
        return dayTime >= MIDNIGHT_START && dayTime <= MIDNIGHT_END;
    }

    /** Launches the Guiding Star midnight stairway ceremony via Right-Click only. */
    public static boolean tryBeginFromUse(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        if (!GuidingStarItem.isAwakened(stack)) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        Map<UUID, ServerSession> levelSessions = SERVER_SESSIONS.computeIfAbsent(level, ignored -> new HashMap<>());
        if (levelSessions.containsKey(player.getUUID())) {
            return false;
        }
        if (!isMidnightClearSky(player)) {
            player.displayClientMessage(Component.translatable("message.astraladdon.guiding_star.needs_midnight"), true);
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.55F, 0.72F);
            return false;
        }
        double peakY = player.getY() + GuidingStarGeometry.TOTAL_RISE + 10.0;
        if (peakY >= level.getMaxBuildHeight()) {
            player.displayClientMessage(Component.translatable("message.astraladdon.guiding_star.too_high"), true);
            return false;
        }

        Direction facing = player.getDirection();
        if (facing.getAxis().isVertical()) facing = Direction.NORTH;
        Vec3 origin = new Vec3(player.getX(), Math.floor(player.getY() * 2.0) * 0.5, player.getZ());
        GuidingStarGeometry geometry = GuidingStarGeometry.findClearPath(level, origin, facing, level.random);
        if (geometry == null) {
            player.displayClientMessage(Component.translatable("message.astraladdon.guiding_star.path_blocked"), true);
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.55F, 0.76F);
            return false;
        }

        boolean consumed = false;
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
            consumed = true;
        }
        startSession(player, level, levelSessions, geometry, consumed);
        return true;
    }

    private static void startSession(ServerPlayer player, ServerLevel level,
                                     Map<UUID, ServerSession> levelSessions,
                                     GuidingStarGeometry geometry, boolean consumed) {
        long now = level.getGameTime();

        ServerSession session = new ServerSession(
                player.getUUID(), player.getId(), geometry, now,
                player.position(), player.getYRot(), player.getXRot(), consumed);
        levelSessions.put(player.getUUID(), session);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.85F, 1.35F);
        SoundsAA.play(level, player.getX(), player.getEyeY(), player.getZ(),
                SoundsAA.GUIDING_STAR_SUMMON, SoundSource.PLAYERS, 0.90F, 1.0F);
        syncSession(level, session);
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        long now = level.getGameTime();

        // Expire stale safe-fall tokens (and trigger a gentle starlight touchdown ring if landed softly)
        if (!SAFE_FALL_UNTIL.isEmpty()) {
            Iterator<Map.Entry<UUID, Long>> sfIt = SAFE_FALL_UNTIL.entrySet().iterator();
            while (sfIt.hasNext()) {
                Map.Entry<UUID, Long> entry = sfIt.next();
                if (now > entry.getValue()) {
                    sfIt.remove();
                    continue;
                }
                ServerPlayer sp = level.getServer().getPlayerList().getPlayer(entry.getKey());
                if (sp != null && sp.serverLevel() == level && sp.onGround() && now >= entry.getValue() - 228L) {
                    sfIt.remove();
                    sp.resetFallDistance();
                    GuidingStarFeedbackPacket ring = GuidingStarFeedbackPacket.touchdown(sp.position());
                    PacketDistributor.sendToPlayersNear(level, null, sp.getX(), sp.getY(), sp.getZ(), 64.0, ring);
                    PacketDistributor.sendToPlayer(sp, ring);
                }
            }
        }

        Map<UUID, ServerSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null || sessions.isEmpty()) return;

        Iterator<Map.Entry<UUID, ServerSession>> it = sessions.entrySet().iterator();
        while (it.hasNext()) {
            ServerSession session = it.next().getValue();
            if (!tickServerSession(level, session, now)) {
                broadcastInactive(level, session);
                it.remove();
            }
        }
        if (sessions.isEmpty()) {
            SERVER_SESSIONS.remove(level);
        }
    }

    private static boolean tickServerSession(ServerLevel level, ServerSession s, long now) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(s.ownerUuid);
        if (owner == null || owner.serverLevel() != level || !owner.isAlive() || owner.isSpectator()) {
            refundIfUnspent(owner, s);
            releaseCapturedOffering(level, s);
            return false;
        }

        long elapsed = now - s.startTick;
        if (elapsed > MAX_IDLE_TICKS && s.phase != Phase.FULFILLING && s.phase != Phase.RETURNING) {
            refundIfUnspent(owner, s);
            return false;
        }

        Vec3 ownerPos = owner.position();
        int playerNode = s.geometry.nearestUnlockedNode(ownerPos, s.maxUnlockedNode);
        boolean inCourtyard = s.courtyardUnlocked && s.geometry.isInCourtyard(ownerPos);
        boolean cleanlyInCourtyard = s.courtyardUnlocked && s.geometry.isCleanlyInsideCourtyard(ownerPos);

        if (playerNode >= 0 || inCourtyard || s.phase != Phase.ASCENDING) {
            owner.resetFallDistance();
        }

        switch (s.phase) {
            case ASCENDING -> {
                if (elapsed > 60 && s.farthestPlayerNode < 2
                        && !s.geometry.isNearUnlockedPath(ownerPos, s.maxUnlockedNode, 18.0)) {
                    refundIfUnspent(owner, s);
                    return false;
                }

                boolean dirty = false;
                if (playerNode > s.farthestPlayerNode) {
                    s.farthestPlayerNode = playerNode;
                }

                // Anti-retreat barrier follows monotonically 8 nodes behind farthest climb (never pushes player forward)
                if (s.farthestPlayerNode >= RETREAT_BUFFER_NODES) {
                    int desiredBarrier = s.farthestPlayerNode - RETREAT_BUFFER_NODES;
                    if (desiredBarrier > s.backBarrierNode) {
                        s.backBarrierNode = desiredBarrier;
                        dirty = true;
                    }
                }

                // STRICTLY sequential step-by-step generation (+1 node at a time, never jumping ahead!)
                int targetHorizon = Math.min(s.geometry.nodeCount() - 1,
                        Math.max(INITIAL_UNLOCK_NODES, Math.max(0, s.farthestPlayerNode) + LEAD_NODES_AHEAD));
                long stepInterval = s.maxUnlockedNode < INITIAL_UNLOCK_NODES ? 5L : 3L;
                if (s.maxUnlockedNode < targetHorizon && now - s.lastUnlockAdvanceTick >= stepInterval) {
                    s.maxUnlockedNode++;
                    s.guidingStarNode = s.maxUnlockedNode;
                    s.lastUnlockAdvanceTick = now;
                    dirty = true;

                    if (s.maxUnlockedNode % 3 == 0) {
                        Vec3 nodePos = s.geometry.nodes().get(s.maxUnlockedNode).center();
                        level.playSound(null, nodePos.x, nodePos.y, nodePos.z,
                                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.35F,
                                1.05F + (s.maxUnlockedNode / (float) s.geometry.nodeCount()) * 0.45F);
                    }
                }
                if (s.maxUnlockedNode >= s.geometry.nodeCount() - 1 && !s.courtyardUnlocked
                        && s.farthestPlayerNode >= s.geometry.nodeCount() - 5) {
                    s.courtyardUnlocked = true;
                    s.courtyardUnlockTick = now;
                    dirty = true;
                    Vec3 c = s.geometry.courtyardCenter();
                    level.playSound(null, c.x, c.y, c.z,
                            SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.85F, 1.20F);
                }

                // Divine whispers:
                // 1. Hesitation after throwing Guiding Star (not following it) -> "别害怕"
                if (s.farthestPlayerNode < 2 && elapsed >= FEAR_HESITATION_TICKS
                        && now - s.lastFearWhisperTick >= 150L) {
                    s.lastFearWhisperTick = now;
                    s.whisperKey = "guiding_star.astraladdon.whisper.do_not_fear";
                    s.whisperTick = now;
                    owner.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.65F, 1.05F);
                    dirty = true;
                }
                // 2. Stepping onto the stairs -> "孩子，上前"
                else if (!s.greetedAscent && s.farthestPlayerNode >= 2) {
                    s.greetedAscent = true;
                    s.whisperKey = "guiding_star.astraladdon.whisper.come_forward";
                    s.whisperTick = now;
                    owner.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.65F, 1.15F);
                    dirty = true;
                }
                // 3. Retreating noticeably down the stairway while ascending -> "别害怕"
                else if (s.farthestPlayerNode >= FEAR_RETREAT_TRIGGER_NODES && playerNode >= 0
                        && (s.farthestPlayerNode - playerNode) >= FEAR_RETREAT_TRIGGER_NODES
                        && now - s.lastFearWhisperTick >= 120L) {
                    s.lastFearWhisperTick = now;
                    s.whisperKey = "guiding_star.astraladdon.whisper.do_not_fear";
                    s.whisperTick = now;
                    owner.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.65F, 1.05F);
                    dirty = true;
                }

                // Intentional jump-off exit: if the player vaults over the 1-block marble balustrade and drops
                // below the stairway, dissolve all steps into swirling starlight and return the Guiding Star!
                int refIdx = playerNode >= 0 ? playerNode : Math.max(0, s.farthestPlayerNode);
                Vec3 refCenter = s.geometry.nodes().get(refIdx).center();
                boolean jumpedOff = (s.farthestPlayerNode >= 1 && ownerPos.y < refCenter.y - 2.6 && !inCourtyard)
                        || (s.farthestPlayerNode >= 2 && playerNode < 0 && !inCourtyard
                            && ownerPos.distanceToSqr(refCenter) > 42.0);
                if (jumpedOff) {
                    dissolveAndExitSession(level, owner, s);
                    return false;
                }

                if (cleanlyInCourtyard) {
                    s.phase = Phase.IN_COURTYARD;
                    s.phaseTick = now;
                    s.whisperKey = "guiding_star.astraladdon.whisper.speak_wish";
                    s.whisperTick = now;
                    owner.playNotifySound(SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.85F, 1.25F);
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_REALM, SoundSource.PLAYERS, 0.85F, 1.0F);
                    dirty = true;
                }

                if (dirty) {
                    syncSession(level, s);
                }
            }
            case IN_COURTYARD -> {
                // Hard anti-fall & anti-retreat safeguard once sealed inside the Astral Courtyard
                if (!inCourtyard || ownerPos.y < s.geometry.summitY() - 2.0) {
                    Vec3 safe = s.geometry.archCenter().add(
                            s.geometry.courtyardFacing().getStepX() * 2.2, 0.2,
                            s.geometry.courtyardFacing().getStepZ() * 2.2);
                    owner.teleportTo(level, safe.x, safe.y, safe.z, owner.getYRot(), owner.getXRot());
                    owner.setDeltaMovement(Vec3.ZERO);
                    owner.resetFallDistance();
                }

                if ((now & 1L) == 0L) {
                    scanCourtyardForArtifact(level, owner, s, now);
                }
            }
            case FULFILLING -> {
                long age = now - s.phaseTick;
                Vec3 poolCenter = s.geometry.courtyardCenter();
                if (age < FULFILL_TRANSMUTE_TICK) {
                    Entity raw = level.getEntity(s.offeringEntityId);
                    if (raw instanceof ItemEntity item && item.isAlive()) {
                        Vec3 targetPos = offeringSpiralPos(s.offeringStartPos, poolCenter, age);
                        item.setPos(targetPos.x, targetPos.y, targetPos.z);
                        item.setDeltaMovement(Vec3.ZERO);
                        item.setPickUpDelay(32767);
                    }
                } else if (age == FULFILL_TRANSMUTE_TICK) {
                    Entity raw = level.getEntity(s.offeringEntityId);
                    if (raw != null) raw.discard();
                    s.offeringEntityId = -1;
                    s.wishGranted = true;

                    ItemStack reward = s.offering != null ? s.offering.rewardFactory().get() : ItemStack.EMPTY;
                    if (!reward.isEmpty()) {
                        Vec3 spawnPos = poolCenter.add(0, 2.25, 0);
                        ItemEntity rewardEntity = new ItemEntity(level, spawnPos.x, spawnPos.y, spawnPos.z, reward);
                        rewardEntity.setNoGravity(true);
                        rewardEntity.setDeltaMovement(Vec3.ZERO);
                        rewardEntity.setPickUpDelay(16);
                        rewardEntity.setUnlimitedLifetime();
                        rewardEntity.setInvulnerable(true);
                        level.addFreshEntity(rewardEntity);
                        s.rewardEntityId = rewardEntity.getId();
                    }
                    level.playSound(null, poolCenter.x, poolCenter.y + 1.5, poolCenter.z,
                            SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.55F, 1.45F);
                    level.playSound(null, poolCenter.x, poolCenter.y + 1.5, poolCenter.z,
                            SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.0F, 0.85F);
                    SoundsAA.play(level, poolCenter.x, poolCenter.y + 1.5, poolCenter.z,
                            SoundsAA.GUIDING_STAR_GRANT, SoundSource.PLAYERS, 1.0F, 1.0F);
                    syncSession(level, s);
                } else {
                    Entity raw = level.getEntity(s.rewardEntityId);
                    if (raw instanceof ItemEntity rewardItem && rewardItem.isAlive()) {
                        Vec3 pos = rewardDescentPos(poolCenter, age);
                        rewardItem.setPos(pos.x, pos.y, pos.z);
                        rewardItem.setDeltaMovement(Vec3.ZERO);
                        if (age >= FULFILL_TOTAL_TICKS - 1) {
                            rewardItem.setNoGravity(false);
                        }
                    }
                    if (age >= FULFILL_TOTAL_TICKS) {
                        s.phase = Phase.COMPLETED;
                        s.phaseTick = now;
                        syncSession(level, s);
                    }
                }
            }
            case COMPLETED -> {
                Entity raw = s.rewardEntityId >= 0 ? level.getEntity(s.rewardEntityId) : null;
                boolean claimed = raw == null || !raw.isAlive();
                if (claimed && s.claimedTick < 0L) {
                    s.claimedTick = now;
                }
                long sinceClaim = s.claimedTick >= 0L ? now - s.claimedTick : -1L;
                long sinceComplete = now - s.phaseTick;
                if ((claimed && sinceClaim >= 36L) || sinceComplete >= 20L * 45L) {
                    if (!claimed && raw instanceof ItemEntity item) {
                        ItemStack left = item.getItem().copy();
                        item.discard();
                        if (!owner.getInventory().add(left)) {
                            owner.drop(left, false);
                        }
                    }
                    s.phase = Phase.RETURNING;
                    s.phaseTick = now;
                    owner.playNotifySound(SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.75F, 1.30F);
                    syncSession(level, s);
                }
            }
            case RETURNING -> {
                long age = now - s.phaseTick;
                if (age == RETURN_TELEPORT_TICK) {
                    owner.teleportTo(level, s.returnPos.x, s.returnPos.y, s.returnPos.z, s.returnYaw, s.returnPitch);
                    owner.setDeltaMovement(Vec3.ZERO);
                    owner.resetFallDistance();
                }
                if (age >= RETURN_TOTAL_TICKS) {
                    return false;
                }
            }
        }

        if (elapsed % 20 == 0) {
            syncSession(level, s);
        }
        return true;
    }

    private static void scanCourtyardForArtifact(ServerLevel level, ServerPlayer owner, ServerSession s, long now) {
        Vec3 center = s.geometry.courtyardCenter();
        AABB box = new AABB(
                center.x - GuidingStarGeometry.COURTYARD_HALF - 0.5,
                center.y - 1.5,
                center.z - GuidingStarGeometry.COURTYARD_HALF - 0.5,
                center.x + GuidingStarGeometry.COURTYARD_HALF + 0.5,
                center.y + 4.5,
                center.z + GuidingStarGeometry.COURTYARD_HALF + 0.5
        );
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive() && e.tickCount >= 5)) {
            Long cooldown = s.rejectedCooldowns.get(drop.getId());
            if (cooldown != null && now < cooldown) continue;

            AstralWishRegistry.Evaluation eval = AstralWishRegistry.evaluate(drop.getItem());
            switch (eval.kind()) {
                case NOT_ARTIFACT -> {}
                case UNSTABLE_ARTIFACT -> {
                    s.rejectedCooldowns.put(drop.getId(), now + 50);
                    nudgeBack(drop, owner);
                    owner.displayClientMessage(Component.translatable("message.astraladdon.guiding_star.unstable_artifact"), true);
                    owner.playNotifySound(SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.70F, 0.75F);
                }
                case UNMAPPED_STABLE -> {
                    s.rejectedCooldowns.put(drop.getId(), now + 50);
                    nudgeBack(drop, owner);
                    owner.displayClientMessage(Component.translatable("message.astraladdon.guiding_star.unmapped_artifact"), true);
                    owner.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.75F, 0.90F);
                }
                case MATCHED -> {
                    AstralWishRegistry.WishOffering offering = eval.offering();
                    if (offering == null) continue;
                    drop.setPickUpDelay(32767);
                    drop.setNoGravity(true);
                    drop.setUnlimitedLifetime();
                    drop.setInvulnerable(true);
                    drop.setDeltaMovement(Vec3.ZERO);

                    s.phase = Phase.FULFILLING;
                    s.phaseTick = now;
                    s.offeringEntityId = drop.getId();
                    s.offeringStartPos = drop.position();
                    s.offering = offering;
                    s.whisperKey = offering.wishMessageKey();
                    s.whisperTick = now;
                    s.wishPalette = offering.effectPalette();

                    level.playSound(null, drop.getX(), drop.getY(), drop.getZ(),
                            SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.85F, 1.35F);
                    level.playSound(null, center.x, center.y + 1.0, center.z,
                            SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.95F, 1.15F);
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_WISH, SoundSource.PLAYERS, 0.95F, 1.0F);
                    syncSession(level, s);
                    return;
                }
            }
        }
    }

    private static void nudgeBack(ItemEntity drop, ServerPlayer owner) {
        Vec3 back = owner.position().subtract(drop.position());
        Vec3 horiz = new Vec3(back.x, 0, back.z);
        Vec3 dir = horiz.lengthSqr() > 1.0E-4 ? horiz.normalize() : Vec3.ZERO;
        drop.setDeltaMovement(dir.scale(0.24).add(0, 0.22, 0));
        drop.setPickUpDelay(6);
        drop.hurtMarked = true;
    }

    private static void refundIfUnspent(@Nullable ServerPlayer owner, ServerSession s) {
        if (owner == null || !s.consumedItem || s.wishGranted) return;
        refundGuidingStar(owner, s);
    }

    private static void refundGuidingStar(@Nullable ServerPlayer owner, ServerSession s) {
        if (owner == null || !s.consumedItem) return;
        s.consumedItem = false;
        ItemStack refund = GuidingStarItem.createStageStack(GuidingStarItem.STAGE_RADIANT);
        if (!owner.getInventory().add(refund)) {
            owner.drop(refund, false);
        }
    }

    /** Called via GuidingStarActionPacket when the player right-clicks the floating Guiding Star inside IN_COURTYARD. */
    public static void tryExitCourtyard(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Map<UUID, ServerSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null) return;
        ServerSession s = sessions.get(player.getUUID());
        if (s == null || s.phase != Phase.IN_COURTYARD) return;

        dissolveAndExitSession(level, player, s);
        sessions.remove(player.getUUID());
        broadcastInactive(level, s);
    }

    private static void dissolveAndExitSession(ServerLevel level, ServerPlayer owner, ServerSession s) {
        releaseCapturedOffering(level, s);
        refundGuidingStar(owner, s);

        // Grant temporary fall-damage protection + touchdown starlight cushion until safe landing
        SAFE_FALL_UNTIL.put(owner.getUUID(), level.getGameTime() + 240L);
        owner.resetFallDistance();

        GuidingStarFeedbackPacket dissolvePkt = GuidingStarFeedbackPacket.dissolve(
                s.geometry, s.maxUnlockedNode, s.courtyardUnlocked);
        Vec3 mid = s.geometry.origin().lerp(s.geometry.courtyardCenter(), 0.5);
        PacketDistributor.sendToPlayersNear(level, null, mid.x, mid.y, mid.z, 180.0, dissolvePkt);
        PacketDistributor.sendToPlayer(owner, dissolvePkt);

        level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.75F, 1.35F);
        level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.85F, 1.25F);
    }

    private static void releaseCapturedOffering(ServerLevel level, ServerSession s) {
        if (s.offeringEntityId < 0) return;
        Entity raw = level.getEntity(s.offeringEntityId);
        if (raw instanceof ItemEntity item && item.isAlive()) {
            item.setNoGravity(false);
            item.setPickUpDelay(0);
        }
        s.offeringEntityId = -1;
    }

    private static void syncSession(ServerLevel level, ServerSession s) {
        GuidingStarSyncPacket packet = new GuidingStarSyncPacket(
                true,
                s.ownerNetId,
                s.geometry.origin().x,
                s.geometry.origin().y,
                s.geometry.origin().z,
                s.geometry.startFacing().get2DDataValue(),
                s.geometry.pathSeed(),
                s.phase.ordinal(),
                s.startTick,
                s.phaseTick,
                s.maxUnlockedNode,
                s.guidingStarNode,
                s.backBarrierNode,
                s.courtyardUnlocked,
                s.courtyardUnlockTick,
                s.whisperKey,
                s.whisperTick,
                s.wishPalette.primaryRgb(),
                s.wishPalette.secondaryRgb(),
                s.wishPalette.coreRgb(),
                s.offeringEntityId,
                s.offeringStartPos.x,
                s.offeringStartPos.y,
                s.offeringStartPos.z,
                s.rewardEntityId
        );
        Vec3 mid = s.geometry.origin().lerp(s.geometry.courtyardCenter(), 0.5);
        PacketDistributor.sendToPlayersNear(level, null, mid.x, mid.y, mid.z, 160.0, packet);
    }

    private static void broadcastInactive(ServerLevel level, ServerSession s) {
        GuidingStarSyncPacket packet = GuidingStarSyncPacket.inactive(s.ownerNetId);
        Vec3 mid = s.geometry.origin().lerp(s.geometry.courtyardCenter(), 0.5);
        PacketDistributor.sendToPlayersNear(level, null, mid.x, mid.y, mid.z, 180.0, packet);
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(s.ownerUuid);
        if (owner != null) {
            PacketDistributor.sendToPlayer(owner, packet);
        }
    }

    /** Shared deterministic ascending spiral path for the offered Stable Artifact (eliminates client twitching!). */
    public static Vec3 offeringSpiralPos(Vec3 startPos, Vec3 poolCenter, float age) {
        float t = Mth.clamp(age / (float) FULFILL_TRANSMUTE_TICK, 0F, 1F);
        float ease = t * t * (3F - 2F * t);
        double spiralR = 0.52 * (1.0 - ease);
        double theta = age * 0.22;
        return startPos.lerp(poolCenter.add(0, 2.35, 0), ease)
                .add(Math.cos(theta) * spiralR, 0, Math.sin(theta) * spiralR);
    }

    /** Shared deterministic gentle descent path for the manifested celestial reward above the Wishing Pool. */
    public static Vec3 rewardDescentPos(Vec3 poolCenter, float age) {
        float u = Mth.clamp((age - FULFILL_TRANSMUTE_TICK)
                / (float) (FULFILL_TOTAL_TICKS - FULFILL_TRANSMUTE_TICK), 0F, 1F);
        float ease = 1F - (1F - u) * (1F - u);
        double hoverY = Mth.lerp(ease, 2.25, 0.72);
        return poolCenter.add(0, hoverY, 0);
    }

    // === Shared Collision Bridge ===

    public static boolean hasActiveSessions(Level level) {
        if (level.isClientSide) {
            return !CLIENT_SESSIONS.isEmpty();
        }
        Map<UUID, ServerSession> sessions = SERVER_SESSIONS.get(level);
        return sessions != null && !sessions.isEmpty();
    }

    public static void collectColliders(@Nullable Entity entity, Level level, AABB query, List<VoxelShape> out) {
        if (entity != null && !(entity instanceof Player) && !(entity instanceof ItemEntity)) {
            return;
        }
        if (level.isClientSide) {
            for (ClientSession session : CLIENT_SESSIONS.values()) {
                boolean sealEntrance = session.phase != Phase.ASCENDING;
                session.geometry.collectColliders(query, session.maxUnlockedNode, session.backBarrierNode,
                        session.courtyardUnlocked, sealEntrance, out);
            }
            return;
        }
        Map<UUID, ServerSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null) return;
        for (ServerSession session : sessions.values()) {
            boolean sealEntrance = session.phase != Phase.ASCENDING;
            session.geometry.collectColliders(query, session.maxUnlockedNode, session.backBarrierNode,
                    session.courtyardUnlocked, sealEntrance, out);
        }
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();

        if (event.getSource().is(DamageTypes.FALL)) {
            Long safeUntil = SAFE_FALL_UNTIL.get(player.getUUID());
            if (safeUntil != null) {
                SAFE_FALL_UNTIL.remove(player.getUUID());
                if (level.getGameTime() <= safeUntil) {
                    event.setCanceled(true);
                    player.resetFallDistance();
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.30F);
                    GuidingStarFeedbackPacket ring = GuidingStarFeedbackPacket.touchdown(player.position());
                    PacketDistributor.sendToPlayersNear(level, null, player.getX(), player.getY(), player.getZ(), 64.0, ring);
                    PacketDistributor.sendToPlayer(player, ring);
                    return;
                }
            }
        }

        Map<UUID, ServerSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null) return;
        ServerSession s = sessions.get(player.getUUID());
        if (s == null) return;
        if (s.phase != Phase.ASCENDING || s.geometry.nearestUnlockedNode(player.position(), s.maxUnlockedNode) >= 0) {
            event.setCanceled(true);
        }
    }

    // === Client Sync ===

    public static void handleClientSync(GuidingStarSyncPacket packet) {
        if (!packet.active()) {
            CLIENT_SESSIONS.remove(packet.ownerId());
            return;
        }
        ClientSession existing = CLIENT_SESSIONS.get(packet.ownerId());
        if (existing != null && existing.geometry.pathSeed() == packet.pathSeed()) {
            existing.updateFrom(packet);
        } else {
            CLIENT_SESSIONS.put(packet.ownerId(), new ClientSession(packet));
        }
    }

    public static Collection<ClientSession> clientSessions() {
        return CLIENT_SESSIONS.values();
    }

    @Nullable
    public static ClientSession clientSessionFor(int playerId) {
        return CLIENT_SESSIONS.get(playerId);
    }

    public static void clearClientSessions() {
        CLIENT_SESSIONS.clear();
    }

    // === Cleanup ===

    private static void cancelForPlayer(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Map<UUID, ServerSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null) return;
        ServerSession s = sessions.remove(player.getUUID());
        if (s != null) {
            refundIfUnspent(player, s);
            releaseCapturedOffering(level, s);
            broadcastInactive(level, s);
        }
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SAFE_FALL_UNTIL.remove(player.getUUID());
            cancelForPlayer(player);
        }
    }

    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancelForPlayer(player);
    }

    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancelForPlayer(player);
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            SERVER_SESSIONS.remove(level);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        SERVER_SESSIONS.clear();
        SAFE_FALL_UNTIL.clear();
    }

    private static final class ServerSession {
        final UUID ownerUuid;
        final int ownerNetId;
        final GuidingStarGeometry geometry;
        final long startTick;
        final Vec3 returnPos;
        final float returnYaw;
        final float returnPitch;
        boolean consumedItem;
        boolean wishGranted;
        boolean greetedAscent;
        Phase phase = Phase.ASCENDING;
        long phaseTick;
        int farthestPlayerNode = -1;
        int maxUnlockedNode = 0;
        int guidingStarNode = 0;
        int backBarrierNode = -1;
        long lastUnlockAdvanceTick;
        long lastFearWhisperTick = -1000L;
        boolean courtyardUnlocked;
        long courtyardUnlockTick = -1L;
        String whisperKey = "";
        long whisperTick = -1000L;
        WishEffectPalette wishPalette = WishEffectPalette.DEFAULT;
        int offeringEntityId = -1;
        Vec3 offeringStartPos = Vec3.ZERO;
        @Nullable AstralWishRegistry.WishOffering offering;
        int rewardEntityId = -1;
        long claimedTick = -1L;
        final Map<Integer, Long> rejectedCooldowns = new HashMap<>();

        ServerSession(UUID ownerUuid, int ownerNetId, GuidingStarGeometry geometry, long startTick,
                      Vec3 returnPos, float returnYaw, float returnPitch, boolean consumedItem) {
            this.ownerUuid = ownerUuid;
            this.ownerNetId = ownerNetId;
            this.geometry = geometry;
            this.startTick = startTick;
            this.phaseTick = startTick;
            this.lastUnlockAdvanceTick = startTick;
            this.returnPos = returnPos;
            this.returnYaw = returnYaw;
            this.returnPitch = returnPitch;
            this.consumedItem = consumedItem;
        }
    }

    public static final class ClientSession {
        public final int ownerId;
        public final GuidingStarGeometry geometry;
        public Phase phase;
        public long startTick;
        public long phaseTick;
        public int maxUnlockedNode;
        public int guidingStarNode;
        public int backBarrierNode;
        public boolean courtyardUnlocked;
        public long courtyardUnlockTick;
        public String whisperKey;
        public long whisperChangedTick;
        private long lastServerWhisperTick;
        public WishEffectPalette wishPalette;
        public int offeringEntityId;
        public Vec3 offeringStartPos;
        public int rewardEntityId;
        public long clientPhaseTick;
        private Phase lastPhase;
        // Client-local strictly monotonic per-node unlock tick so steps NEVER generate out of order!
        public final long[] nodeUnlockTicks;
        private long lastClientUnlockTick;
        public Vec3 prevStarPos;
        public Vec3 starPos;
        public final List<Vec3> starTrail = new java.util.ArrayList<>(16);
        public int wishVfxStage = 0;

        ClientSession(GuidingStarSyncPacket p) {
            this.ownerId = p.ownerId();
            this.geometry = p.buildGeometry();
            this.phase = Phase.byOrdinal(p.phaseOrdinal());
            this.startTick = p.startTick();
            this.phaseTick = p.phaseTick();
            this.maxUnlockedNode = p.maxUnlockedNode();
            this.guidingStarNode = p.guidingStarNode();
            this.backBarrierNode = p.backBarrierNode();
            this.courtyardUnlocked = p.courtyardUnlocked();
            this.courtyardUnlockTick = p.courtyardUnlockTick();
            this.whisperKey = p.whisperKey();
            this.lastServerWhisperTick = p.whisperTick();
            this.wishPalette = p.buildWishPalette();
            this.offeringEntityId = p.offeringEntityId();
            this.offeringStartPos = new Vec3(p.offeringStartX(), p.offeringStartY(), p.offeringStartZ());
            this.rewardEntityId = p.rewardEntityId();

            long clientNow = net.minecraft.client.Minecraft.getInstance().level != null
                    ? net.minecraft.client.Minecraft.getInstance().level.getGameTime() : p.startTick();
            this.whisperChangedTick = p.whisperKey().isEmpty() ? -1000L : clientNow;
            this.clientPhaseTick = clientNow;
            this.lastPhase = this.phase;
            this.nodeUnlockTicks = new long[geometry.nodeCount()];
            java.util.Arrays.fill(this.nodeUnlockTicks, -1L);
            this.lastClientUnlockTick = clientNow - 3L;
            for (int i = 0; i <= Math.min(maxUnlockedNode, nodeUnlockTicks.length - 1); i++) {
                this.lastClientUnlockTick = Math.max(clientNow, this.lastClientUnlockTick + 3L);
                this.nodeUnlockTicks[i] = this.lastClientUnlockTick;
            }
            if (this.courtyardUnlocked && this.courtyardUnlockTick < 0L) {
                this.courtyardUnlockTick = clientNow;
            }
            Vec3 startPos = geometry.origin().add(0, 1.4, 0);
            this.prevStarPos = startPos;
            this.starPos = startPos;
        }

        void updateFrom(GuidingStarSyncPacket p) {
            this.phase = Phase.byOrdinal(p.phaseOrdinal());
            this.startTick = p.startTick();
            this.phaseTick = p.phaseTick();
            int oldMax = this.maxUnlockedNode;
            this.maxUnlockedNode = Math.max(this.maxUnlockedNode, p.maxUnlockedNode());
            this.guidingStarNode = Math.max(this.guidingStarNode, p.guidingStarNode());
            this.backBarrierNode = Math.max(this.backBarrierNode, p.backBarrierNode());
            long now = net.minecraft.client.Minecraft.getInstance().level != null
                    ? net.minecraft.client.Minecraft.getInstance().level.getGameTime() : p.phaseTick();
            for (int i = oldMax + 1; i <= Math.min(this.maxUnlockedNode, nodeUnlockTicks.length - 1); i++) {
                if (nodeUnlockTicks[i] < 0L) {
                    this.lastClientUnlockTick = Math.max(now, this.lastClientUnlockTick + 3L);
                    nodeUnlockTicks[i] = this.lastClientUnlockTick;
                }
            }
            if (p.courtyardUnlocked() && !this.courtyardUnlocked) {
                this.courtyardUnlocked = true;
                this.courtyardUnlockTick = now;
            }
            if (!p.whisperKey().equals(this.whisperKey) || p.whisperTick() != this.lastServerWhisperTick) {
                this.whisperKey = p.whisperKey();
                this.lastServerWhisperTick = p.whisperTick();
                this.whisperChangedTick = p.whisperKey().isEmpty() ? -1000L : now;
            }
            this.wishPalette = p.buildWishPalette();
            this.offeringEntityId = p.offeringEntityId();
            this.offeringStartPos = new Vec3(p.offeringStartX(), p.offeringStartY(), p.offeringStartZ());
            this.rewardEntityId = p.rewardEntityId();
            if (this.phase != this.lastPhase) {
                this.lastPhase = this.phase;
                this.clientPhaseTick = now;
                this.wishVfxStage = 0;
            }
        }
    }
}
