package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.item.GuidingStarItem;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.network.ClientPacketBridge;
import com.fly.astraladdon.common.network.GuidingStarFeedbackPacket;
import com.fly.astraladdon.common.network.GuidingStarSyncPacket;
import com.fly.astraladdon.common.spectral.SpectralAuthority;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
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
    public static final int FEAR_HESITATION_TICKS = 85;
    public static final int STEP_CONDENSE_TICKS = 16;
    public static final int STEP_DISSOLVE_TICKS = 28;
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
        CORONATION_WAIT,
        CORONATION_CEREMONY,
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
            SoundsAA.playPersonal(player, SoundsAA.GUIDING_STAR_REJECT, SoundSource.PLAYERS, 0.55F, 0.90F);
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
            SoundsAA.playPersonal(player, SoundsAA.GUIDING_STAR_REJECT, SoundSource.PLAYERS, 0.55F, 0.95F);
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

        SoundsAA.play(level, player.getX(), player.getEyeY(), player.getZ(),
                SoundsAA.GUIDING_STAR_SUMMON, SoundSource.PLAYERS, 0.90F, 1.0F);
        syncSession(level, session);
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Sovereign.refreshSky(level);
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
        if (elapsed > MAX_IDLE_TICKS && s.phase != Phase.FULFILLING
                && s.phase != Phase.CORONATION_CEREMONY && s.phase != Phase.RETURNING) {
            refundIfUnspent(owner, s);
            releaseCapturedOffering(level, s);
            return false;
        }

        Vec3 ownerPos = owner.position();
        int playerNode = s.geometry.nearestUnlockedNode(ownerPos, s.minActiveNode, s.maxUnlockedNode);
        boolean inCourtyard = s.courtyardUnlocked && s.geometry.isInCourtyard(ownerPos);
        boolean cleanlyInCourtyard = s.courtyardUnlocked && s.geometry.isCleanlyInsideCourtyard(ownerPos);

        if (playerNode >= 0 || inCourtyard || s.phase != Phase.ASCENDING) {
            owner.resetFallDistance();
        }

        switch (s.phase) {
            case ASCENDING -> {
                if (elapsed > 60 && s.farthestPlayerNode < 2
                        && !s.geometry.isNearUnlockedPath(ownerPos, s.minActiveNode, s.maxUnlockedNode, 18.0)) {
                    refundIfUnspent(owner, s);
                    return false;
                }

                boolean dirty = false;
                if (playerNode > s.farthestPlayerNode) {
                    s.farthestPlayerNode = playerNode;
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
                        SoundsAA.play(level, nodePos.x, nodePos.y, nodePos.z,
                                SoundsAA.GUIDING_STAR_STEP, SoundSource.PLAYERS, 0.35F,
                                1.05F + (s.maxUnlockedNode / (float) s.geometry.nodeCount()) * 0.45F);
                    }
                }
                if (s.maxUnlockedNode >= s.geometry.nodeCount() - 1 && !s.courtyardUnlocked
                        && s.farthestPlayerNode >= s.geometry.nodeCount() - 5) {
                    s.courtyardUnlocked = true;
                    s.courtyardUnlockTick = now;
                    dirty = true;
                    Vec3 c = s.geometry.courtyardCenter();
                    SoundsAA.play(level, c.x, c.y, c.z,
                            SoundsAA.GUIDING_STAR_COURTYARD, SoundSource.PLAYERS, 0.85F, 1.0F);
                }

                // Dissolve passed steps into starlight behind the player at the exact dome-wrap distance.
                int desiredMinActive = s.geometry.computeMinActiveNode(s.farthestPlayerNode, s.courtyardUnlocked);
                if (desiredMinActive > s.minActiveNode) {
                    s.minActiveNode = Math.min(desiredMinActive, s.maxUnlockedNode);
                    dirty = true;
                }

                // Divine whispers:
                // 1. Hesitation after summoning Guiding Star (before stepping onto the stairs) -> "别害怕"
                if (s.farthestPlayerNode < 2 && elapsed >= FEAR_HESITATION_TICKS
                        && now - s.lastFearWhisperTick >= 150L) {
                    s.lastFearWhisperTick = now;
                    s.whisperKey = "guiding_star.astraladdon.whisper.do_not_fear";
                    s.whisperTick = now;
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_WHISPER, SoundSource.PLAYERS, 0.65F, 1.05F);
                    dirty = true;
                }
                // 2. Stepping onto the stairs -> "孩子，上前"
                else if (!s.greetedAscent && s.farthestPlayerNode >= 2) {
                    s.greetedAscent = true;
                    s.whisperKey = "guiding_star.astraladdon.whisper.come_forward";
                    s.whisperTick = now;
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_WHISPER, SoundSource.PLAYERS, 0.65F, 1.15F);
                    dirty = true;
                }

                // Intentional jump-off or walking off the dissolved stairway tail: dissolve remaining steps & refund!
                int refIdx = playerNode >= 0 ? playerNode : Math.max(s.minActiveNode, s.farthestPlayerNode);
                Vec3 refCenter = s.geometry.nodes().get(Mth.clamp(refIdx, 0, s.geometry.nodeCount() - 1)).center();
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
                    int domeMin = s.geometry.computeMinActiveNode(s.geometry.nodeCount() - 1, true);
                    if (domeMin > s.minActiveNode) {
                        s.minActiveNode = Math.min(domeMin, s.maxUnlockedNode);
                    }
                    s.whisperKey = "guiding_star.astraladdon.whisper.speak_wish";
                    s.whisperTick = now;
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_REALM, SoundSource.PLAYERS, 0.85F, 1.0F);
                    dirty = true;
                }

                if (dirty) {
                    syncSession(level, s);
                }
            }
            case IN_COURTYARD -> {
                // Before making a wish, the courtyard archway stays open: the player may walk back onto the stairs
                // freely (and return into the courtyard), or jump off the stairs / dissolved tail to exit & refund.
                int refIdx = playerNode >= 0 ? playerNode : s.geometry.nodeCount() - 1;
                Vec3 refCenter = s.geometry.nodes().get(Mth.clamp(refIdx, 0, s.geometry.nodeCount() - 1)).center();
                boolean jumpedOff = (!inCourtyard && ownerPos.y < refCenter.y - 2.6)
                        || (!inCourtyard && playerNode < 0 && ownerPos.distanceToSqr(refCenter) > 42.0);
                if (jumpedOff) {
                    dissolveAndExitSession(level, owner, s);
                    return false;
                }

                if ((now & 1L) == 0L) {
                    scanCourtyardForArtifact(level, owner, s, now);
                }
            }
            case FULFILLING -> {
                long age = now - s.phaseTick;
                Vec3 poolCenter = s.geometry.courtyardCenter();
                if (s.crownBlade != null) {
                    return tickCoronationFulfill(level, owner, s, now, age, poolCenter);
                }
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

                    ItemStack reward = s.offering != null ? s.offering.grant(level, owner) : ItemStack.EMPTY;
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
            case CORONATION_WAIT -> {
                if (!inCourtyard || ownerPos.y < s.geometry.summitY() - 2.0) {
                    Vec3 safe = s.geometry.archCenter().add(
                            s.geometry.courtyardFacing().getStepX() * 2.2, 0.2,
                            s.geometry.courtyardFacing().getStepZ() * 2.2);
                    owner.teleportTo(level, safe.x, safe.y, safe.z, owner.getYRot(), owner.getXRot());
                    owner.setDeltaMovement(Vec3.ZERO);
                    owner.resetFallDistance();
                }
                return tickCoronationWait(level, owner, s, now, s.geometry.courtyardCenter());
            }
            case CORONATION_CEREMONY -> {
                long age = now - s.phaseTick;
                return tickCoronationCeremony(level, owner, s, now, age, s.geometry.courtyardCenter());
            }
            case COMPLETED -> {
                Entity raw = s.rewardEntityId >= 0 ? level.getEntity(s.rewardEntityId) : null;
                boolean claimed = raw == null || !raw.isAlive();
                if (claimed && s.claimedTick < 0L) {
                    s.claimedTick = now;
                }
                long sinceClaim = s.claimedTick >= 0L ? now - s.claimedTick : -1L;
                long sinceComplete = now - s.phaseTick;
                if ((claimed && sinceClaim >= (s.crownBlade != null ? 56L : 36L)) || sinceComplete >= 20L * 45L) {
                    if (!claimed && raw instanceof ItemEntity item) {
                        ItemStack left = item.getItem().copy();
                        item.discard();
                        if (!owner.getInventory().add(left)) {
                            owner.drop(left, false);
                        }
                    }
                    s.phase = Phase.RETURNING;
                    s.phaseTick = now;
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_RETURN, SoundSource.PLAYERS, 0.75F, 1.0F);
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

    @Nullable
    public static Vec3 coronationPosition(ServerPlayer owner) {
        return courtyardBladePosition(owner, false);
    }

    /**
     * Returns the choreographed courtyard orbit position for the player's bound Fated Star (and twin Dark Sword
     * when crowned):
     * <ul>
     *   <li>During Coronation {@code FULFILLING} (post-transmute) and {@code CORONATION_WAIT}: White Sword dances
     *       around the central starlight pillar inviting the player inside.</li>
     *   <li>During {@code CORONATION_CEREMONY}: follows the full Coronation choreography (and once crowned at
     *       {@code CLIMAX}, Dark Sword joins 180° opposite on the inner pillar ring!).</li>
     *   <li>During normal courtyard visits ({@code IN_COURTYARD}, non-coronation {@code FULFILLING}, {@code COMPLETED}):
     *       Fated Star (or twin White &amp; Dark Swords when crowned) gracefully orbits the courtyard inner pillar ring!</li>
     * </ul>
     */
    @Nullable
    public static Vec3 courtyardBladePosition(ServerPlayer owner, boolean darkTwin) {
        ServerLevel level = owner.serverLevel();
        var sessions = SERVER_SESSIONS.get(level);
        var s = sessions == null ? null : sessions.get(owner.getUUID());
        if (s == null) return null;
        long now = level.getGameTime();
        long age = now - s.phaseTick;
        Vec3 center = s.geometry.courtyardCenter();

        if (s.crownBlade != null) {
            switch (s.phase) {
                case FULFILLING -> {
                    if (age >= FULFILL_TRANSMUTE_TICK) {
                        return darkTwin ? null : Coronation.bladeWaitPos(center, age - FULFILL_TRANSMUTE_TICK);
                    }
                    // Before the Astriform merge climax, keep the ambient courtyard ring orbit active!
                    return AstralBladeHandler.isRecallHeld(owner) ? null
                            : Coronation.courtyardAmbientOrbitPos(center, now, darkTwin);
                }
                case CORONATION_WAIT -> {
                    return darkTwin ? null : Coronation.bladeWaitPos(center,
                            (Coronation.FULFILL_END - FULFILL_TRANSMUTE_TICK) + age);
                }
                case CORONATION_CEREMONY -> {
                    Vec3 whitePos = Coronation.bladeCeremonyPos(center, age);
                    if (!darkTwin) return whitePos;
                    return age >= Coronation.CLIMAX ? Coronation.mirrorAroundCenter(center, whitePos) : null;
                }
                case COMPLETED -> {
                    return AstralBladeHandler.isRecallHeld(owner) ? null
                            : Coronation.courtyardAmbientOrbitPos(center, now, darkTwin);
                }
                default -> {
                    return null;
                }
            }
        }

        // Non-coronation courtyard visits: permanent inner-ring orbit for White Sword (and Dark Sword if crowned).
        return switch (s.phase) {
            case IN_COURTYARD, FULFILLING, COMPLETED -> AstralBladeHandler.isRecallHeld(owner) ? null
                    : Coronation.courtyardAmbientOrbitPos(center, now, darkTwin);
            default -> null;
        };
    }

    public static boolean isCourtyardBladeFastOrbit(ServerPlayer owner, boolean darkTwin) {
        ServerLevel level = owner.serverLevel();
        var sessions = SERVER_SESSIONS.get(level);
        var s = sessions == null ? null : sessions.get(owner.getUUID());
        if (s == null) return false;
        if (s.crownBlade != null && s.phase == Phase.CORONATION_CEREMONY) {
            return Coronation.bladeFastOrbit(level.getGameTime() - s.phaseTick);
        }
        if (s.crownBlade != null && (s.phase == Phase.CORONATION_WAIT
                || (s.phase == Phase.FULFILLING && level.getGameTime() - s.phaseTick >= FULFILL_TRANSMUTE_TICK))) {
            return false;
        }
        return (s.phase == Phase.IN_COURTYARD || s.phase == Phase.FULFILLING || s.phase == Phase.COMPLETED)
                && !AstralBladeHandler.isRecallHeld(owner);
    }

    public static boolean isCoronationBladeFastOrbit(ServerPlayer owner) {
        return isCourtyardBladeFastOrbit(owner, false);
    }

    public static boolean isCoronationBladeUpright(ServerPlayer owner) {
        ServerLevel level = owner.serverLevel();
        var sessions = SERVER_SESSIONS.get(level);
        var s = sessions == null ? null : sessions.get(owner.getUUID());
        if (s == null || s.crownBlade == null || s.phase != Phase.CORONATION_CEREMONY) return false;
        return Coronation.bladeUpright(level.getGameTime() - s.phaseTick);
    }

    /** Phase 1 of Astriform wish: identical merge to Libra, but recalls Fated Star & raises the central pillar instead of spawning an item. */
    private static boolean tickCoronationFulfill(ServerLevel level, ServerPlayer owner, ServerSession s,
                                                 long now, long age, Vec3 center) {
        var bindings = AstralBladeBindings.get(level.getServer());
        Entity raw = level.getEntity(s.offeringEntityId);
        if (!(raw instanceof ItemEntity item) || !item.isAlive()
                || !s.crownBlade.equals(bindings.getBlade(s.ownerUuid))
                || AstralWishRegistry.evaluate(item.getItem()).offering() != s.offering
                || !AstralBladeHandler.canUse(owner)) {
            dissolveAndExitSession(level, owner, s);
            return false;
        }
        item.setDeltaMovement(Vec3.ZERO);
        item.setPickUpDelay(32767);
        if (age < FULFILL_TRANSMUTE_TICK) {
            Vec3 pos = offeringSpiralPos(s.offeringStartPos, center, age);
            item.setPos(pos.x, pos.y, pos.z);
            return true;
        }

        // Keep the offering hidden until crowning completes so logout/error can still refund safely.
        item.setInvisible(true);
        item.setPos(center.x, center.y - 0.5, center.z);

        if (age == FULFILL_TRANSMUTE_TICK) {
            if (!AstralBladeHandler.summonBlade(owner)) {
                dissolveAndExitSession(level, owner, s);
                return false;
            }
            if (!(level.getEntity(s.crownBlade) instanceof AstralBladeEntity sword) || sword.isRemoved()) {
                dissolveAndExitSession(level, owner, s);
                return false;
            }
            sword.beginCoronation(owner);
            s.rewardEntityId = sword.getId();
            SoundsAA.play(level, center.x, center.y + 1.5, center.z,
                    SoundsAA.GUIDING_STAR_GRANT, SoundSource.PLAYERS, 1.0F, 1.0F);
            syncSession(level, s);
        }

        if (!(level.getEntity(s.crownBlade) instanceof AstralBladeEntity sword) || sword.isRemoved()) {
            dissolveAndExitSession(level, owner, s);
            return false;
        }

        if (age >= Coronation.FULFILL_END) {
            s.phase = Phase.CORONATION_WAIT;
            s.phaseTick = now;
            s.whisperKey = Coronation.WHISPER_CROWN_HERE;
            s.whisperTick = now;
            SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_WHISPER, SoundSource.PLAYERS, 0.72F, 1.18F);
            syncSession(level, s);
        }
        return true;
    }

    /** Phase 2: Huge central starlight pillar & dancing Fated Star wait for the player to walk into the center. */
    private static boolean tickCoronationWait(ServerLevel level, ServerPlayer owner, ServerSession s,
                                              long now, Vec3 center) {
        var bindings = AstralBladeBindings.get(level.getServer());
        Entity raw = level.getEntity(s.offeringEntityId);
        if (!(raw instanceof ItemEntity item) || !item.isAlive()
                || !s.crownBlade.equals(bindings.getBlade(s.ownerUuid))
                || AstralWishRegistry.evaluate(item.getItem()).offering() != s.offering
                || !AstralBladeHandler.canUse(owner)
                || !(level.getEntity(s.crownBlade) instanceof AstralBladeEntity sword) || sword.isRemoved()) {
            dissolveAndExitSession(level, owner, s);
            return false;
        }
        item.setInvisible(true);
        item.setDeltaMovement(Vec3.ZERO);
        item.setPickUpDelay(32767);
        item.setPos(center.x, center.y - 0.5, center.z);

        double dx = owner.getX() - center.x;
        double dz = owner.getZ() - center.z;
        if (dx * dx + dz * dz <= Coronation.ENTRY_RADIUS * Coronation.ENTRY_RADIUS
                && owner.getY() >= s.geometry.summitY() - 0.6 && owner.getY() <= s.geometry.summitY() + 3.2) {
            if (owner.isPassenger()) owner.stopRiding();
            owner.setDeltaMovement(Vec3.ZERO);
            s.phase = Phase.CORONATION_CEREMONY;
            s.phaseTick = now;
            s.whisperKey = "";
            s.whisperTick = now;
            SoundsAA.play(level, center.x, center.y + 1.5, center.z,
                    SoundsAA.CORONATION_START, SoundSource.PLAYERS, 0.90F, 1.0F);
            syncSession(level, s);
        }
        return true;
    }

    /** Phase 3: Full 12-constellation summoning ceremony, convergence, crowning supernova & serene descent. */
    private static boolean tickCoronationCeremony(ServerLevel level, ServerPlayer owner, ServerSession s,
                                                  long now, long age, Vec3 center) {
        var bindings = AstralBladeBindings.get(level.getServer());
        if (!s.wishGranted) {
            Entity raw = level.getEntity(s.offeringEntityId);
            if (!(raw instanceof ItemEntity item) || !item.isAlive()
                    || !s.crownBlade.equals(bindings.getBlade(s.ownerUuid))
                    || AstralWishRegistry.evaluate(item.getItem()).offering() != s.offering
                    || !AstralBladeHandler.canUse(owner)) {
                dissolveAndExitSession(level, owner, s);
                return false;
            }
            item.setInvisible(true);
            item.setDeltaMovement(Vec3.ZERO);
            item.setPickUpDelay(32767);
            item.setPos(center.x, center.y - 0.5, center.z);
        }

        if (!(level.getEntity(s.crownBlade) instanceof AstralBladeEntity sword) || sword.isRemoved()) {
            if (!s.wishGranted) {
                dissolveAndExitSession(level, owner, s);
                return false;
            }
        }

        if (owner.isPassenger()) owner.stopRiding();
        double targetY = center.y + Coronation.playerLift(age);
        if (age < Coronation.FINALE) {
            // Free-look phase: player is contained smoothly by invisible starlight walls in collectColliders
            // (zero teleportTo rubberbanding and zero mouse/pitch resets!). Only rescue on extreme out-of-bounds glitches.
            double horizSqr = (owner.getX() - center.x) * (owner.getX() - center.x)
                    + (owner.getZ() - center.z) * (owner.getZ() - center.z);
            if (horizSqr > 5.0 * 5.0 || owner.getY() < center.y - 1.5 || owner.getY() > center.y + 5.0) {
                owner.teleportTo(level, center.x, center.y, center.z, owner.getYRot(), owner.getXRot());
                owner.setDeltaMovement(Vec3.ZERO);
            }
        } else {
            // Act 3-4: CeremonyCamera owns third-person view; smoothly glide horizontal position to center over 14 ticks.
            double blend = Mth.clamp((age - Coronation.FINALE) / 14.0, 0.0, 1.0);
            double gx = blend >= 1.0 ? center.x : Mth.lerp(0.28, owner.getX(), center.x);
            double gz = blend >= 1.0 ? center.z : Mth.lerp(0.28, owner.getZ(), center.z);
            Vec3 targetPos = new Vec3(gx, targetY, gz);
            if (owner.position().distanceToSqr(targetPos) > 0.0025) {
                owner.teleportTo(level, targetPos.x, targetPos.y, targetPos.z, owner.getYRot(), owner.getXRot());
                owner.setDeltaMovement(Vec3.ZERO);
            }
        }
        owner.resetFallDistance();

        // Ascending celestial chime each time a constellation seats onto its pillar.
        long beatElapsed = age - Coronation.OPEN;
        if (beatElapsed >= 0 && age < Coronation.FINALE && beatElapsed % Coronation.BEAT == Coronation.SUMMON) {
            int idx = (int) (beatElapsed / Coronation.BEAT);
            Vec3 pillar = s.geometry.pillarBase(idx);
            float pitch = 0.84F + 0.042F * idx;
            SoundsAA.play(level, pillar.x, pillar.y + GuidingStarGeometry.PILLAR_HEIGHT, pillar.z,
                    SoundsAA.CORONATION_PILLAR_SEAT, SoundSource.PLAYERS, 0.85F, pitch);
        }

        if (age == Coronation.FINALE) {
            SoundsAA.play(level, center.x, center.y + 2.5, center.z,
                    SoundsAA.CORONATION_CONVERGE, SoundSource.PLAYERS, 0.95F, 1.05F);
        } else if (age == Coronation.FINALE + 48) {
            SoundsAA.play(level, center.x, center.y + 3.2, center.z,
                    SoundsAA.CORONATION_CONVERGE, SoundSource.PLAYERS, 0.95F, 1.18F);
        } else if (age == Coronation.FINALE + 84 || age == Coronation.FINALE + 104) {
            float pitch = age == Coronation.FINALE + 84 ? 1.28F : 1.42F;
            SoundsAA.play(level, center.x, center.y + 3.8, center.z,
                    SoundsAA.CORONATION_CONVERGE, SoundSource.PLAYERS, 0.95F, pitch);
        }

        // Crowning Supernova! Grant Sovereign right at the visual climax & reset perk tree to 5 bright roots with full point refund.
        if (age == Coronation.CLIMAX && !s.wishGranted) {
            bindings.crown(s.ownerUuid);
            Sovereign.onCrownGranted(owner);
            Entity raw = level.getEntity(s.offeringEntityId);
            if (raw instanceof ItemEntity item && item.isAlive()) {
                item.getItem().shrink(1);
                if (item.getItem().isEmpty()) item.discard();
            }
            s.offeringEntityId = -1;
            s.wishGranted = true;
            s.whisperKey = Coronation.WHISPER_SOVEREIGN;
            s.whisperTick = now;
            SoundsAA.play(level, center.x, center.y + 2.5, center.z,
                    SoundsAA.CORONATION_CLIMAX, SoundSource.PLAYERS, 1.0F, 1.0F);
            syncSession(level, s);
        }

        if (age >= Coronation.END) {
            owner.teleportTo(level, center.x, center.y, center.z, owner.getYRot(), 0F);
            owner.setDeltaMovement(Vec3.ZERO);
            owner.resetFallDistance();
            s.rewardEntityId = -1;
            s.phase = Phase.COMPLETED;
            s.phaseTick = now;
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
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_REJECT, SoundSource.PLAYERS, 0.70F, 0.78F);
                }
                case UNMAPPED_STABLE -> {
                    s.rejectedCooldowns.put(drop.getId(), now + 50);
                    nudgeBack(drop, owner);
                    owner.displayClientMessage(Component.translatable("message.astraladdon.guiding_star.unmapped_artifact"), true);
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_REJECT, SoundSource.PLAYERS, 0.75F, 0.95F);
                }
                case MATCHED -> {
                    AstralWishRegistry.WishOffering offering = eval.offering();
                    if (offering == null) continue;
                    Component rejection = offering.outcome().rejectionMessage(level, owner);
                    if (rejection != null) {
                        s.rejectedCooldowns.put(drop.getId(), now + 50);
                        nudgeBack(drop, owner);
                        owner.displayClientMessage(rejection, true);
                        SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_REJECT, SoundSource.PLAYERS, 0.70F, 0.90F);
                        continue;
                    }
                    if (offering.outcome().startsCoronation()) {
                        s.crownBlade = AstralBladeBindings.get(level.getServer()).getBlade(s.ownerUuid);
                    }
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

                    SoundsAA.play(level, center.x, center.y + 1.0, center.z,
                            SoundsAA.GUIDING_STAR_WISH, SoundSource.PLAYERS, 0.95F, 1.0F);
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
                s.geometry, s.minActiveNode, s.maxUnlockedNode, s.courtyardUnlocked);
        Vec3 mid = s.geometry.origin().lerp(s.geometry.courtyardCenter(), 0.5);
        PacketDistributor.sendToPlayersNear(level, owner, mid.x, mid.y, mid.z, 180.0, dissolvePkt);
        PacketDistributor.sendToPlayer(owner, dissolvePkt);

        SoundsAA.play(level, owner.getX(), owner.getY(), owner.getZ(),
                SoundsAA.GUIDING_STAR_DISSOLVE, SoundSource.PLAYERS, 0.85F, 1.0F);
    }

    private static void releaseCapturedOffering(ServerLevel level, ServerSession s) {
        if (s.offeringEntityId < 0) return;
        Entity raw = level.getEntity(s.offeringEntityId);
        if (raw instanceof ItemEntity item && item.isAlive()) {
            if (s.crownBlade != null) item.setPos(s.geometry.courtyardCenter().add(0, 0.6, 0));
            item.setInvisible(false);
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
                s.minActiveNode,
                s.courtyardUnlocked,
                s.courtyardUnlockTick,
                s.whisperKey,
                s.whisperTick,
                s.wishPalette.primaryRgb(),
                s.wishPalette.secondaryRgb(),
                s.wishPalette.coreRgb(),
                s.wishPalette.whisperMotif().ordinal(),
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
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(s.ownerUuid);
        PacketDistributor.sendToPlayersNear(level, owner, mid.x, mid.y, mid.z, 180.0, packet);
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
            long now = level.getGameTime();
            for (ClientSession session : CLIENT_SESSIONS.values()) {
                boolean sealEntrance = session.phase != Phase.ASCENDING && session.phase != Phase.IN_COURTYARD;
                session.geometry.collectColliders(query, session.minActiveNode, session.maxUnlockedNode,
                        session.courtyardUnlocked, sealEntrance, out);
                if (entity instanceof Player player && player.getId() == session.ownerId
                        && session.phase == Phase.CORONATION_CEREMONY
                        && now - session.clientPhaseTick < Coronation.FINALE) {
                    collectCoronationCenterCage(session.geometry.courtyardCenter(), query, out);
                }
            }
            return;
        }
        Map<UUID, ServerSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null) return;
        long now = level.getGameTime();
        for (ServerSession session : sessions.values()) {
            boolean sealEntrance = session.phase != Phase.ASCENDING && session.phase != Phase.IN_COURTYARD;
            session.geometry.collectColliders(query, session.minActiveNode, session.maxUnlockedNode,
                    session.courtyardUnlocked, sealEntrance, out);
            if (entity instanceof Player player && player.getUUID().equals(session.ownerUuid)
                    && session.phase == Phase.CORONATION_CEREMONY
                    && now - session.phaseTick < Coronation.FINALE) {
                collectCoronationCenterCage(session.geometry.courtyardCenter(), query, out);
            }
        }
    }

    /**
     * Smooth invisible collision cage around the central starlight circle during Coronation Acts 1-2:
     * lets the player look around freely in 360° and walk gently inside the ring with zero teleportTo jerks!
     */
    private static void collectCoronationCenterCage(Vec3 center, AABB query, List<VoxelShape> out) {
        double inner = Coronation.ENTRY_RADIUS + 0.50; // 2.25 blocks: cleanly outside the 1.75 trigger radius + 0.30 player half-width
        double thick = 1.0;
        double y0 = center.y;
        double y1 = center.y + 4.4;
        addBoxIfIntersecting(query, out, center.x - inner - thick, y0, center.z - inner - thick, center.x - inner, y1, center.z + inner + thick);
        addBoxIfIntersecting(query, out, center.x + inner, y0, center.z - inner - thick, center.x + inner + thick, y1, center.z + inner + thick);
        addBoxIfIntersecting(query, out, center.x - inner, y0, center.z - inner - thick, center.x + inner, y1, center.z - inner);
        addBoxIfIntersecting(query, out, center.x - inner, y0, center.z + inner, center.x + inner, y1, center.z + inner + thick);
        // Invisible ceiling cap so jumping/flying cannot escape above the ring during Acts 1-2
        addBoxIfIntersecting(query, out, center.x - inner, center.y + 3.6, center.z - inner, center.x + inner, y1, center.z + inner);
    }

    private static void addBoxIfIntersecting(AABB query, List<VoxelShape> out,
                                             double x0, double y0, double z0, double x1, double y1, double z1) {
        if (query.maxX > x0 && query.minX < x1 && query.maxY > y0 && query.minY < y1 && query.maxZ > z0 && query.minZ < z1) {
            out.add(Shapes.create(x0, y0, z0, x1, y1, z1));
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
                    SoundsAA.play(level, player.getX(), player.getY(), player.getZ(),
                            SoundsAA.GUIDING_STAR_TOUCHDOWN, SoundSource.PLAYERS, 0.85F, 1.0F);
                    GuidingStarFeedbackPacket ring = GuidingStarFeedbackPacket.touchdown(player.position());
                    PacketDistributor.sendToPlayersNear(level, player, player.getX(), player.getY(), player.getZ(), 64.0, ring);
                    PacketDistributor.sendToPlayer(player, ring);
                    return;
                }
            }
        }

        Map<UUID, ServerSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null) return;
        ServerSession s = sessions.get(player.getUUID());
        if (s == null) return;
        if (s.phase != Phase.ASCENDING || s.geometry.nearestUnlockedNode(player.position(), s.minActiveNode, s.maxUnlockedNode) >= 0) {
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
        UUID uuid = player.getUUID();
        var levelIt = SERVER_SESSIONS.entrySet().iterator();
        while (levelIt.hasNext()) {
            var entry = levelIt.next();
            ServerLevel level = entry.getKey();
            Map<UUID, ServerSession> sessions = entry.getValue();
            ServerSession s = sessions.remove(uuid);
            if (s != null) {
                refundIfUnspent(player, s);
                releaseCapturedOffering(level, s);
                broadcastInactive(level, s);
                if (sessions.isEmpty()) {
                    levelIt.remove();
                }
            }
        }
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SAFE_FALL_UNTIL.remove(player.getUUID());
            cancelForPlayer(player);
        }
    }

    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SAFE_FALL_UNTIL.remove(player.getUUID());
            cancelForPlayer(player);
        }
    }

    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) cancelForPlayer(player);
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            cleanupLevelSessions(level);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        for (ServerLevel level : List.copyOf(SERVER_SESSIONS.keySet())) {
            cleanupLevelSessions(level);
        }
        SERVER_SESSIONS.clear();
        SAFE_FALL_UNTIL.clear();
    }

    private static void cleanupLevelSessions(ServerLevel level) {
        Map<UUID, ServerSession> sessions = SERVER_SESSIONS.remove(level);
        if (sessions == null || sessions.isEmpty()) return;
        for (ServerSession s : sessions.values()) {
            releaseCapturedOffering(level, s);
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(s.ownerUuid);
            if (owner != null) {
                refundIfUnspent(owner, s);
            }
        }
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
        @Nullable UUID crownBlade;
        boolean greetedAscent;
        Phase phase = Phase.ASCENDING;
        long phaseTick;
        int farthestPlayerNode = -1;
        int maxUnlockedNode = 0;
        int guidingStarNode = 0;
        int minActiveNode = 0;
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
        public int minActiveNode;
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
        // Client-local strictly monotonic per-node unlock & dissolve ticks so steps animate sequentially!
        public final long[] nodeUnlockTicks;
        public final long[] nodeDissolveTicks;
        public final float[] nodeDissolveStartAlpha;
        private long lastClientUnlockTick;
        private long lastClientDissolveTick;
        public Vec3 prevStarPos;
        public Vec3 starPos;
        public final List<Vec3> starTrail = new ArrayList<>(16);
        public int wishVfxStage = 0;

        ClientSession(GuidingStarSyncPacket p) {
            this.ownerId = p.ownerId();
            this.geometry = p.buildGeometry();
            this.phase = Phase.byOrdinal(p.phaseOrdinal());
            this.startTick = p.startTick();
            this.phaseTick = p.phaseTick();
            this.maxUnlockedNode = p.maxUnlockedNode();
            this.guidingStarNode = p.guidingStarNode();
            this.minActiveNode = Math.max(0, p.minActiveNode());
            this.courtyardUnlocked = p.courtyardUnlocked();
            this.courtyardUnlockTick = p.courtyardUnlockTick();
            this.whisperKey = p.whisperKey();
            this.lastServerWhisperTick = p.whisperTick();
            this.wishPalette = p.buildWishPalette();
            this.offeringEntityId = p.offeringEntityId();
            this.offeringStartPos = new Vec3(p.offeringStartX(), p.offeringStartY(), p.offeringStartZ());
            this.rewardEntityId = p.rewardEntityId();

            long clientNow = ClientPacketBridge.clientGameTime(p.startTick());
            this.whisperChangedTick = p.whisperKey().isEmpty() ? -1000L : clientNow;
            this.clientPhaseTick = clientNow;
            this.lastPhase = this.phase;
            int count = geometry.nodeCount();
            this.nodeUnlockTicks = new long[count];
            this.nodeDissolveTicks = new long[count];
            this.nodeDissolveStartAlpha = new float[count];
            Arrays.fill(this.nodeUnlockTicks, -1L);
            Arrays.fill(this.nodeDissolveTicks, -1L);
            Arrays.fill(this.nodeDissolveStartAlpha, 1.0F);
            this.lastClientUnlockTick = clientNow - 3L;
            this.lastClientDissolveTick = clientNow - 2L;
            for (int i = 0; i <= Math.min(maxUnlockedNode, count - 1); i++) {
                this.lastClientUnlockTick = Math.max(clientNow, this.lastClientUnlockTick + 3L);
                this.nodeUnlockTicks[i] = this.lastClientUnlockTick;
            }
            for (int i = 0; i < Math.min(this.minActiveNode, count); i++) {
                this.nodeDissolveTicks[i] = 0L; // Already dissolved before client observed this session
                this.nodeDissolveStartAlpha[i] = 0F;
            }
            if (this.courtyardUnlocked && this.courtyardUnlockTick < 0L) {
                this.courtyardUnlockTick = clientNow;
            }
            Vec3 startPos = geometry.origin().add(0, 1.4, 0);
            this.prevStarPos = startPos;
            this.starPos = startPos;
        }

        public static float tailTranslucency(int minActiveNode, int idx) {
            if (minActiveNode <= 0 || idx >= minActiveNode + 5) return 1.0F;
            int distFromTail = Math.max(0, idx - minActiveNode);
            float u = distFromTail / 5.0F;
            return Mth.lerp(u * u * (3F - 2F * u), 0.62F, 1.0F);
        }

        void updateFrom(GuidingStarSyncPacket p) {
            this.phase = Phase.byOrdinal(p.phaseOrdinal());
            this.startTick = p.startTick();
            this.phaseTick = p.phaseTick();
            int oldMax = this.maxUnlockedNode;
            int oldMin = this.minActiveNode;
            this.maxUnlockedNode = Math.max(this.maxUnlockedNode, p.maxUnlockedNode());
            this.guidingStarNode = Math.max(this.guidingStarNode, p.guidingStarNode());
            this.minActiveNode = Math.max(this.minActiveNode, Math.max(0, p.minActiveNode()));
            long now = ClientPacketBridge.clientGameTime(p.phaseTick());
            for (int i = oldMax + 1; i <= Math.min(this.maxUnlockedNode, nodeUnlockTicks.length - 1); i++) {
                if (nodeUnlockTicks[i] < 0L) {
                    this.lastClientUnlockTick = Math.max(now, this.lastClientUnlockTick + 3L);
                    nodeUnlockTicks[i] = this.lastClientUnlockTick;
                }
            }
            for (int i = oldMin; i < Math.min(this.minActiveNode, nodeDissolveTicks.length); i++) {
                if (nodeDissolveTicks[i] < 0L) {
                    this.lastClientDissolveTick = Math.max(now, this.lastClientDissolveTick + 2L);
                    nodeDissolveTicks[i] = this.lastClientDissolveTick;
                    nodeDissolveStartAlpha[i] = tailTranslucency(oldMin, i);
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
