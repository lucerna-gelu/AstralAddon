package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.item.GuidingStarItem;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.network.ClientPacketBridge;
import com.fly.astraladdon.common.network.GuidingStarFeedbackPacket;
import com.fly.astraladdon.common.network.GuidingStarSyncPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Coordinates Guiding Star midnight stairway and Astral Courtyard ceremonies across server and client.
 */
public class GuidingStarRitual {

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

    private static final int MAX_IDLE_TICKS = 20 * 300;
    private static final Map<ServerLevel, Map<UUID, GuidingStarSession>> SERVER_SESSIONS = new HashMap<>();
    private static final Map<Integer, ClientSession> CLIENT_SESSIONS = new HashMap<>();
    private static final Map<UUID, Long> SAFE_FALL_UNTIL = new HashMap<>();

    public static boolean isMidnightClearSky(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!level.dimensionType().hasSkyLight()) return false;
        BlockPos pos = player.blockPosition();
        if (level.isRainingAt(pos) || level.isThundering()) return false;
        if (!level.canSeeSky(pos.above())) return false;
        long dayTime = Math.floorMod(level.getDayTime(), 24000L);
        return dayTime >= MIDNIGHT_START && dayTime <= MIDNIGHT_END;
    }

    public static boolean tryBeginFromUse(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        if (!GuidingStarItem.isAwakened(stack)) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        Map<UUID, GuidingStarSession> levelSessions = SERVER_SESSIONS.computeIfAbsent(level, ignored -> new HashMap<>());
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
        if (facing.getAxis().isVertical()) {
            facing = Direction.NORTH;
        }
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

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Sovereign.refreshSky(level);
        long now = level.getGameTime();

        tickSafeFallTokens(level, now);

        Map<UUID, GuidingStarSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null || sessions.isEmpty()) return;

        Iterator<Map.Entry<UUID, GuidingStarSession>> it = sessions.entrySet().iterator();
        while (it.hasNext()) {
            GuidingStarSession session = it.next().getValue();
            if (!tickServerSession(level, session, now)) {
                session.broadcastInactive(level);
                it.remove();
            }
        }
        if (sessions.isEmpty()) {
            SERVER_SESSIONS.remove(level);
        }
    }

    @Nullable
    public static Vec3 coronationPosition(ServerPlayer owner) {
        return courtyardBladePosition(owner, false);
    }

    @Nullable
    public static Vec3 courtyardBladePosition(ServerPlayer owner, boolean darkTwin) {
        ServerLevel level = owner.serverLevel();
        GuidingStarSession session = getServerSession(level, owner.getUUID());
        return GuidingStarCoronationHelper.courtyardBladePosition(level, owner, session, darkTwin);
    }

    public static boolean isCourtyardBladeFastOrbit(ServerPlayer owner, boolean darkTwin) {
        ServerLevel level = owner.serverLevel();
        GuidingStarSession session = getServerSession(level, owner.getUUID());
        return GuidingStarCoronationHelper.isCourtyardBladeFastOrbit(level, owner, session);
    }

    public static boolean isCoronationBladeFastOrbit(ServerPlayer owner) {
        return isCourtyardBladeFastOrbit(owner, false);
    }

    public static boolean isCoronationBladeUpright(ServerPlayer owner) {
        ServerLevel level = owner.serverLevel();
        GuidingStarSession session = getServerSession(level, owner.getUUID());
        return GuidingStarCoronationHelper.isCoronationBladeUpright(level, session);
    }

    public static void tryExitCourtyard(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Map<UUID, GuidingStarSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null) return;
        GuidingStarSession session = sessions.get(player.getUUID());
        if (session == null || session.phase != Phase.IN_COURTYARD) return;

        dissolveAndExitSession(level, player, session);
        sessions.remove(player.getUUID());
        session.broadcastInactive(level);
    }

    public static Vec3 offeringSpiralPos(Vec3 startPos, Vec3 poolCenter, float age) {
        return GuidingStarWishHelper.offeringSpiralPos(startPos, poolCenter, age);
    }

    public static Vec3 rewardDescentPos(Vec3 poolCenter, float age) {
        return GuidingStarWishHelper.rewardDescentPos(poolCenter, age);
    }

    public static boolean hasActiveSessions(Level level) {
        if (level.isClientSide) {
            return !CLIENT_SESSIONS.isEmpty();
        }
        Map<UUID, GuidingStarSession> sessions = SERVER_SESSIONS.get(level);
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
                        && session.phase == Phase.CEREMONY_ACTIVE) {
                    WishCeremony ceremony = WishCeremonyRegistry.get(session.ceremonyId);
                    if (ceremony != null) {
                        ceremony.collectColliders(session.geometry, now - session.clientPhaseTick, query, out);
                    }
                }
            }
            return;
        }
        Map<UUID, GuidingStarSession> sessions = SERVER_SESSIONS.get(level);
        if (sessions == null) return;
        long now = level.getGameTime();
        for (GuidingStarSession session : sessions.values()) {
            boolean sealEntrance = session.phase != Phase.ASCENDING && session.phase != Phase.IN_COURTYARD;
            session.geometry.collectColliders(query, session.minActiveNode, session.maxUnlockedNode,
                    session.courtyardUnlocked, sealEntrance, out);
            if (entity instanceof Player player && player.getUUID().equals(session.ownerUuid)
                    && session.phase == Phase.CEREMONY_ACTIVE) {
                WishCeremony ceremony = session.activeCeremony();
                if (ceremony != null) {
                    ceremony.collectColliders(session.geometry, now - session.phaseTick, query, out);
                }
            }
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

        GuidingStarSession session = getServerSession(level, player.getUUID());
        if (session == null) return;
        if (session.phase != Phase.ASCENDING
                || session.geometry.nearestUnlockedNode(player.position(), session.minActiveNode, session.maxUnlockedNode) >= 0) {
            event.setCanceled(true);
        }
    }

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
        if (event.getEntity() instanceof ServerPlayer player) {
            cancelForPlayer(player);
        }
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

    static void dissolveAndExitSession(ServerLevel level, ServerPlayer owner, GuidingStarSession session) {
        session.releaseCapturedOffering(level);
        session.refundGuidingStar(owner);

        SAFE_FALL_UNTIL.put(owner.getUUID(), level.getGameTime() + 240L);
        owner.resetFallDistance();

        GuidingStarFeedbackPacket dissolvePacket = GuidingStarFeedbackPacket.dissolve(
                session.geometry, session.minActiveNode, session.maxUnlockedNode, session.courtyardUnlocked);
        Vec3 mid = session.geometry.origin().lerp(session.geometry.courtyardCenter(), 0.5);
        PacketDistributor.sendToPlayersNear(level, owner, mid.x, mid.y, mid.z, 180.0, dissolvePacket);
        PacketDistributor.sendToPlayer(owner, dissolvePacket);

        SoundsAA.play(level, owner.getX(), owner.getY(), owner.getZ(),
                SoundsAA.GUIDING_STAR_DISSOLVE, SoundSource.PLAYERS, 0.85F, 1.0F);
    }

    @Nullable
    private static GuidingStarSession getServerSession(ServerLevel level, UUID ownerId) {
        Map<UUID, GuidingStarSession> sessions = SERVER_SESSIONS.get(level);
        return sessions != null ? sessions.get(ownerId) : null;
    }

    private static void startSession(ServerPlayer player, ServerLevel level,
                                     Map<UUID, GuidingStarSession> levelSessions,
                                     GuidingStarGeometry geometry, boolean consumed) {
        long now = level.getGameTime();
        GuidingStarSession session = new GuidingStarSession(
                player.getUUID(), player.getId(), geometry, now,
                player.position(), player.getYRot(), player.getXRot(), consumed);
        levelSessions.put(player.getUUID(), session);

        SoundsAA.play(level, player.getX(), player.getEyeY(), player.getZ(),
                SoundsAA.GUIDING_STAR_SUMMON, SoundSource.PLAYERS, 0.90F, 1.0F);
        session.sync(level);
    }

    private static void tickSafeFallTokens(ServerLevel level, long now) {
        if (SAFE_FALL_UNTIL.isEmpty()) return;
        Iterator<Map.Entry<UUID, Long>> it = SAFE_FALL_UNTIL.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entry = it.next();
            if (now > entry.getValue()) {
                it.remove();
                continue;
            }
            ServerPlayer sPlayer = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (sPlayer != null && sPlayer.serverLevel() == level && sPlayer.onGround() && now >= entry.getValue() - 228L) {
                it.remove();
                sPlayer.resetFallDistance();
                GuidingStarFeedbackPacket ring = GuidingStarFeedbackPacket.touchdown(sPlayer.position());
                PacketDistributor.sendToPlayersNear(level, null, sPlayer.getX(), sPlayer.getY(), sPlayer.getZ(), 64.0, ring);
                PacketDistributor.sendToPlayer(sPlayer, ring);
            }
        }
    }

    private static boolean tickServerSession(ServerLevel level, GuidingStarSession session, long now) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(session.ownerUuid);
        if (owner == null || owner.serverLevel() != level || !owner.isAlive() || owner.isSpectator()) {
            session.refundIfUnspent(owner);
            session.releaseCapturedOffering(level);
            return false;
        }

        long elapsed = now - session.startTick;
        if (elapsed > MAX_IDLE_TICKS && session.phase != Phase.FULFILLING
                && session.phase != Phase.CEREMONY_ACTIVE && session.phase != Phase.RETURNING) {
            session.refundIfUnspent(owner);
            session.releaseCapturedOffering(level);
            return false;
        }

        Vec3 ownerPos = owner.position();
        int playerNode = session.geometry.nearestUnlockedNode(ownerPos, session.minActiveNode, session.maxUnlockedNode);
        boolean inCourtyard = session.courtyardUnlocked && session.geometry.isInCourtyard(ownerPos);
        boolean cleanlyInCourtyard = session.courtyardUnlocked && session.geometry.isCleanlyInsideCourtyard(ownerPos);

        if (playerNode >= 0 || inCourtyard || session.phase != Phase.ASCENDING) {
            owner.resetFallDistance();
        }

        switch (session.phase) {
            case ASCENDING -> {
                if (!tickAscending(level, owner, session, now, elapsed, ownerPos, playerNode, inCourtyard, cleanlyInCourtyard)) {
                    return false;
                }
            }
            case IN_COURTYARD -> {
                int refIdx = playerNode >= 0 ? playerNode : session.geometry.nodeCount() - 1;
                Vec3 refCenter = session.geometry.nodes().get(Mth.clamp(refIdx, 0, session.geometry.nodeCount() - 1)).center();
                boolean jumpedOff = (!inCourtyard && ownerPos.y < refCenter.y - 2.6)
                        || (!inCourtyard && playerNode < 0 && ownerPos.distanceToSqr(refCenter) > 42.0);
                if (jumpedOff) {
                    dissolveAndExitSession(level, owner, session);
                    return false;
                }
                if ((now & 1L) == 0L) {
                    GuidingStarWishHelper.scanCourtyardForArtifact(level, owner, session, now);
                }
            }
            case FULFILLING -> {
                long age = now - session.phaseTick;
                Vec3 poolCenter = session.geometry.courtyardCenter();
                WishCeremony ceremony = session.activeCeremony();
                if (ceremony != null) {
                    return ceremony.tickFulfill(level, owner, session, now, age, poolCenter);
                }
                GuidingStarWishHelper.tickStandardFulfill(level, owner, session, now, age, poolCenter);
            }
            case CEREMONY_WAIT -> {
                if (!inCourtyard || ownerPos.y < session.geometry.summitY() - 2.0) {
                    Vec3 safe = session.geometry.archCenter().add(
                            session.geometry.courtyardFacing().getStepX() * 2.2, 0.2,
                            session.geometry.courtyardFacing().getStepZ() * 2.2);
                    owner.teleportTo(level, safe.x, safe.y, safe.z, owner.getYRot(), owner.getXRot());
                    owner.setDeltaMovement(Vec3.ZERO);
                    owner.resetFallDistance();
                }
                WishCeremony ceremony = session.activeCeremony();
                return ceremony != null && ceremony.tickWait(level, owner, session, now, session.geometry.courtyardCenter());
            }
            case CEREMONY_ACTIVE -> {
                long age = now - session.phaseTick;
                WishCeremony ceremony = session.activeCeremony();
                return ceremony != null && ceremony.tickActive(level, owner, session, now, age, session.geometry.courtyardCenter());
            }
            case COMPLETED -> GuidingStarWishHelper.tickCompleted(level, owner, session, now);
            case RETURNING -> {
                long age = now - session.phaseTick;
                if (age == RETURN_TELEPORT_TICK) {
                    owner.teleportTo(level, session.returnPos.x, session.returnPos.y, session.returnPos.z,
                            session.returnYaw, session.returnPitch);
                    owner.setDeltaMovement(Vec3.ZERO);
                    owner.resetFallDistance();
                }
                if (age >= RETURN_TOTAL_TICKS) {
                    return false;
                }
            }
        }

        if (elapsed % 20L == 0L) {
            session.sync(level);
        }
        return true;
    }

    private static boolean tickAscending(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                                         long now, long elapsed, Vec3 ownerPos, int playerNode,
                                         boolean inCourtyard, boolean cleanlyInCourtyard) {
        if (elapsed > 60L && session.farthestPlayerNode < 2
                && !session.geometry.isNearUnlockedPath(ownerPos, session.minActiveNode, session.maxUnlockedNode, 18.0)) {
            session.refundIfUnspent(owner);
            return false;
        }

        boolean dirty = false;
        if (playerNode > session.farthestPlayerNode) {
            session.farthestPlayerNode = playerNode;
        }

        int targetHorizon = Math.min(session.geometry.nodeCount() - 1,
                Math.max(INITIAL_UNLOCK_NODES, Math.max(0, session.farthestPlayerNode) + LEAD_NODES_AHEAD));
        long stepInterval = session.maxUnlockedNode < INITIAL_UNLOCK_NODES ? 5L : 3L;
        if (session.maxUnlockedNode < targetHorizon && now - session.lastUnlockAdvanceTick >= stepInterval) {
            session.maxUnlockedNode++;
            session.guidingStarNode = session.maxUnlockedNode;
            session.lastUnlockAdvanceTick = now;
            dirty = true;

            if (session.maxUnlockedNode % 3 == 0) {
                Vec3 nodePos = session.geometry.nodes().get(session.maxUnlockedNode).center();
                SoundsAA.play(level, nodePos.x, nodePos.y, nodePos.z,
                        SoundsAA.GUIDING_STAR_STEP, SoundSource.PLAYERS, 0.35F,
                        1.05F + (session.maxUnlockedNode / (float) session.geometry.nodeCount()) * 0.45F);
            }
        }
        if (session.maxUnlockedNode >= session.geometry.nodeCount() - 1 && !session.courtyardUnlocked
                && session.farthestPlayerNode >= session.geometry.nodeCount() - 5) {
            session.courtyardUnlocked = true;
            session.courtyardUnlockTick = now;
            dirty = true;
            Vec3 center = session.geometry.courtyardCenter();
            SoundsAA.play(level, center.x, center.y, center.z,
                    SoundsAA.GUIDING_STAR_COURTYARD, SoundSource.PLAYERS, 0.85F, 1.0F);
        }

        int desiredMinActive = session.geometry.computeMinActiveNode(session.farthestPlayerNode, session.courtyardUnlocked);
        if (desiredMinActive > session.minActiveNode) {
            session.minActiveNode = Math.min(desiredMinActive, session.maxUnlockedNode);
            dirty = true;
        }

        if (session.farthestPlayerNode < 2 && elapsed >= FEAR_HESITATION_TICKS
                && now - session.lastFearWhisperTick >= 150L) {
            session.lastFearWhisperTick = now;
            session.whisperKey = "guiding_star.astraladdon.whisper.do_not_fear";
            session.whisperTick = now;
            SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_WHISPER, SoundSource.PLAYERS, 0.65F, 1.05F);
            dirty = true;
        } else if (!session.greetedAscent && session.farthestPlayerNode >= 2) {
            session.greetedAscent = true;
            session.whisperKey = "guiding_star.astraladdon.whisper.come_forward";
            session.whisperTick = now;
            SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_WHISPER, SoundSource.PLAYERS, 0.65F, 1.15F);
            dirty = true;
        }

        int refIdx = playerNode >= 0 ? playerNode : Math.max(session.minActiveNode, session.farthestPlayerNode);
        Vec3 refCenter = session.geometry.nodes().get(Mth.clamp(refIdx, 0, session.geometry.nodeCount() - 1)).center();
        boolean jumpedOff = (session.farthestPlayerNode >= 1 && ownerPos.y < refCenter.y - 2.6 && !inCourtyard)
                || (session.farthestPlayerNode >= 2 && playerNode < 0 && !inCourtyard
                && ownerPos.distanceToSqr(refCenter) > 42.0);
        if (jumpedOff) {
            dissolveAndExitSession(level, owner, session);
            return false;
        }

        if (cleanlyInCourtyard) {
            session.phase = Phase.IN_COURTYARD;
            session.phaseTick = now;
            int domeMin = session.geometry.computeMinActiveNode(session.geometry.nodeCount() - 1, true);
            if (domeMin > session.minActiveNode) {
                session.minActiveNode = Math.min(domeMin, session.maxUnlockedNode);
            }
            session.whisperKey = "guiding_star.astraladdon.whisper.speak_wish";
            session.whisperTick = now;
            SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_REALM, SoundSource.PLAYERS, 0.85F, 1.0F);
            dirty = true;
        }

        if (dirty) {
            session.sync(level);
        }
        return true;
    }

    private static void cancelForPlayer(ServerPlayer player) {
        UUID uuid = player.getUUID();
        Iterator<Map.Entry<ServerLevel, Map<UUID, GuidingStarSession>>> levelIt = SERVER_SESSIONS.entrySet().iterator();
        while (levelIt.hasNext()) {
            Map.Entry<ServerLevel, Map<UUID, GuidingStarSession>> entry = levelIt.next();
            ServerLevel level = entry.getKey();
            Map<UUID, GuidingStarSession> sessions = entry.getValue();
            GuidingStarSession session = sessions.remove(uuid);
            if (session != null) {
                session.refundIfUnspent(player);
                session.releaseCapturedOffering(level);
                session.broadcastInactive(level);
                if (sessions.isEmpty()) {
                    levelIt.remove();
                }
            }
        }
    }

    private static void cleanupLevelSessions(ServerLevel level) {
        Map<UUID, GuidingStarSession> sessions = SERVER_SESSIONS.remove(level);
        if (sessions == null || sessions.isEmpty()) return;
        for (GuidingStarSession session : sessions.values()) {
            session.releaseCapturedOffering(level);
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(session.ownerUuid);
            if (owner != null) {
                session.refundIfUnspent(owner);
            }
        }
    }

    public enum Phase {

        ASCENDING,
        IN_COURTYARD,
        FULFILLING,
        CEREMONY_WAIT,
        CEREMONY_ACTIVE,
        COMPLETED,
        RETURNING;

        public static Phase byOrdinal(int ord) {
            Phase[] vals = values();
            return ord >= 0 && ord < vals.length ? vals[ord] : ASCENDING;
        }
    }

    public static class ClientSession {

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
        public WishEffectPalette wishPalette;
        @Nullable
        public ResourceLocation ceremonyId;
        public int offeringEntityId;
        public Vec3 offeringStartPos;
        public int rewardEntityId;
        public long clientPhaseTick;
        // Client-local monotonic per-node timestamps so steps animate sequentially regardless of sync cadence.
        public final long[] nodeUnlockTicks;
        public final long[] nodeDissolveTicks;
        public final float[] nodeDissolveStartAlpha;
        public Vec3 prevStarPos;
        public Vec3 starPos;
        public final List<Vec3> starTrail = new ArrayList<>(16);
        public int wishVfxStage = 0;

        private long lastServerWhisperTick;
        private Phase lastPhase;
        private long lastClientUnlockTick;
        private long lastClientDissolveTick;

        ClientSession(GuidingStarSyncPacket packet) {
            this.ownerId = packet.ownerId();
            this.geometry = packet.buildGeometry();
            this.phase = Phase.byOrdinal(packet.phaseOrdinal());
            this.startTick = packet.startTick();
            this.phaseTick = packet.phaseTick();
            this.maxUnlockedNode = packet.maxUnlockedNode();
            this.guidingStarNode = packet.guidingStarNode();
            this.minActiveNode = Math.max(0, packet.minActiveNode());
            this.courtyardUnlocked = packet.courtyardUnlocked();
            this.courtyardUnlockTick = packet.courtyardUnlockTick();
            this.whisperKey = packet.whisperKey();
            this.lastServerWhisperTick = packet.whisperTick();
            this.wishPalette = packet.buildWishPalette();
            this.ceremonyId = packet.ceremonyId();
            this.offeringEntityId = packet.offeringEntityId();
            this.offeringStartPos = new Vec3(packet.offeringStartX(), packet.offeringStartY(), packet.offeringStartZ());
            this.rewardEntityId = packet.rewardEntityId();

            long clientNow = ClientPacketBridge.clientGameTime(packet.startTick());
            this.whisperChangedTick = packet.whisperKey().isEmpty() ? -1000L : clientNow;
            this.clientPhaseTick = clientNow;
            this.lastPhase = this.phase;
            int count = this.geometry.nodeCount();
            this.nodeUnlockTicks = new long[count];
            this.nodeDissolveTicks = new long[count];
            this.nodeDissolveStartAlpha = new float[count];
            Arrays.fill(this.nodeUnlockTicks, -1L);
            Arrays.fill(this.nodeDissolveTicks, -1L);
            Arrays.fill(this.nodeDissolveStartAlpha, 1.0F);
            this.lastClientUnlockTick = clientNow - 3L;
            this.lastClientDissolveTick = clientNow - 2L;
            for (int i = 0; i <= Math.min(this.maxUnlockedNode, count - 1); i++) {
                this.lastClientUnlockTick = Math.max(clientNow, this.lastClientUnlockTick + 3L);
                this.nodeUnlockTicks[i] = this.lastClientUnlockTick;
            }
            for (int i = 0; i < Math.min(this.minActiveNode, count); i++) {
                this.nodeDissolveTicks[i] = 0L;
                this.nodeDissolveStartAlpha[i] = 0.0F;
            }
            if (this.courtyardUnlocked && this.courtyardUnlockTick < 0L) {
                this.courtyardUnlockTick = clientNow;
            }
            Vec3 startPos = this.geometry.origin().add(0.0, 1.4, 0.0);
            this.prevStarPos = startPos;
            this.starPos = startPos;
        }

        public static float tailTranslucency(int minActiveNode, int idx) {
            if (minActiveNode <= 0 || idx >= minActiveNode + 5) return 1.0F;
            int distFromTail = Math.max(0, idx - minActiveNode);
            float u = distFromTail / 5.0F;
            return Mth.lerp(u * u * (3.0F - 2.0F * u), 0.62F, 1.0F);
        }

        void updateFrom(GuidingStarSyncPacket packet) {
            this.phase = Phase.byOrdinal(packet.phaseOrdinal());
            this.startTick = packet.startTick();
            this.phaseTick = packet.phaseTick();
            int oldMax = this.maxUnlockedNode;
            int oldMin = this.minActiveNode;
            this.maxUnlockedNode = Math.max(this.maxUnlockedNode, packet.maxUnlockedNode());
            this.guidingStarNode = Math.max(this.guidingStarNode, packet.guidingStarNode());
            this.minActiveNode = Math.max(this.minActiveNode, Math.max(0, packet.minActiveNode()));
            long now = ClientPacketBridge.clientGameTime(packet.phaseTick());
            for (int i = oldMax + 1; i <= Math.min(this.maxUnlockedNode, this.nodeUnlockTicks.length - 1); i++) {
                if (this.nodeUnlockTicks[i] < 0L) {
                    this.lastClientUnlockTick = Math.max(now, this.lastClientUnlockTick + 3L);
                    this.nodeUnlockTicks[i] = this.lastClientUnlockTick;
                }
            }
            for (int i = oldMin; i < Math.min(this.minActiveNode, this.nodeDissolveTicks.length); i++) {
                if (this.nodeDissolveTicks[i] < 0L) {
                    this.lastClientDissolveTick = Math.max(now, this.lastClientDissolveTick + 2L);
                    this.nodeDissolveTicks[i] = this.lastClientDissolveTick;
                    this.nodeDissolveStartAlpha[i] = tailTranslucency(oldMin, i);
                }
            }
            if (packet.courtyardUnlocked() && !this.courtyardUnlocked) {
                this.courtyardUnlocked = true;
                this.courtyardUnlockTick = now;
            }
            if (!packet.whisperKey().equals(this.whisperKey) || packet.whisperTick() != this.lastServerWhisperTick) {
                this.whisperKey = packet.whisperKey();
                this.lastServerWhisperTick = packet.whisperTick();
                this.whisperChangedTick = packet.whisperKey().isEmpty() ? -1000L : now;
            }
            this.wishPalette = packet.buildWishPalette();
            this.ceremonyId = packet.ceremonyId();
            this.offeringEntityId = packet.offeringEntityId();
            this.offeringStartPos = new Vec3(packet.offeringStartX(), packet.offeringStartY(), packet.offeringStartZ());
            this.rewardEntityId = packet.rewardEntityId();
            if (this.phase != this.lastPhase) {
                this.lastPhase = this.phase;
                this.clientPhaseTick = now;
                this.wishVfxStage = 0;
            }
        }
    }
}
