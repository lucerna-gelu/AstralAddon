package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.item.GuidingStarItem;
import com.fly.astraladdon.common.network.GuidingStarSyncPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side state and lifecycle helpers for an active Guiding Star ritual session.
 */
class GuidingStarSession {

    final UUID ownerUuid;
    final int ownerNetId;
    final GuidingStarGeometry geometry;
    final long startTick;
    final Vec3 returnPos;
    final float returnYaw;
    final float returnPitch;
    final Map<Integer, Long> rejectedCooldowns = new HashMap<>();

    boolean consumedItem;
    boolean wishGranted;
    @Nullable
    ResourceLocation ceremonyId;
    @Nullable
    UUID crownBlade;
    boolean greetedAscent;
    GuidingStarRitual.Phase phase = GuidingStarRitual.Phase.ASCENDING;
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
    @Nullable
    AstralWishRegistry.WishOffering offering;
    int rewardEntityId = -1;
    long claimedTick = -1L;

    GuidingStarSession(UUID ownerUuid, int ownerNetId, GuidingStarGeometry geometry, long startTick,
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

    void refundIfUnspent(@Nullable ServerPlayer owner) {
        if (owner == null || !this.consumedItem || this.wishGranted) return;
        this.refundGuidingStar(owner);
    }

    void refundGuidingStar(@Nullable ServerPlayer owner) {
        if (owner == null || !this.consumedItem) return;
        this.consumedItem = false;
        ItemStack refund = GuidingStarItem.createStageStack(GuidingStarItem.STAGE_RADIANT);
        if (!owner.getInventory().add(refund)) {
            owner.drop(refund, false);
        }
    }

    @Nullable
    WishCeremony activeCeremony() {
        return WishCeremonyRegistry.get(this.ceremonyId);
    }

    void releaseCapturedOffering(ServerLevel level) {
        if (this.offeringEntityId < 0) return;
        Entity raw = level.getEntity(this.offeringEntityId);
        if (raw instanceof ItemEntity item && item.isAlive()) {
            WishCeremony ceremony = this.activeCeremony();
            if (ceremony != null) {
                ceremony.onReleaseOffering(level, this, item);
            }
            item.setInvisible(false);
            item.setNoGravity(false);
            item.setPickUpDelay(0);
        }
        this.offeringEntityId = -1;
    }

    void sync(ServerLevel level) {
        GuidingStarSyncPacket packet = new GuidingStarSyncPacket(
                true,
                this.ownerNetId,
                this.geometry.origin().x,
                this.geometry.origin().y,
                this.geometry.origin().z,
                this.geometry.startFacing().get2DDataValue(),
                this.geometry.pathSeed(),
                this.phase.ordinal(),
                this.startTick,
                this.phaseTick,
                this.maxUnlockedNode,
                this.guidingStarNode,
                this.minActiveNode,
                this.courtyardUnlocked,
                this.courtyardUnlockTick,
                this.whisperKey,
                this.whisperTick,
                this.wishPalette.primaryRgb(),
                this.wishPalette.secondaryRgb(),
                this.wishPalette.coreRgb(),
                this.wishPalette.whisperMotif().ordinal(),
                this.ceremonyId,
                this.offeringEntityId,
                this.offeringStartPos.x,
                this.offeringStartPos.y,
                this.offeringStartPos.z,
                this.rewardEntityId
        );
        Vec3 mid = this.geometry.origin().lerp(this.geometry.courtyardCenter(), 0.5);
        PacketDistributor.sendToPlayersNear(level, null, mid.x, mid.y, mid.z, 160.0, packet);
    }

    void broadcastInactive(ServerLevel level) {
        GuidingStarSyncPacket packet = GuidingStarSyncPacket.inactive(this.ownerNetId);
        Vec3 mid = this.geometry.origin().lerp(this.geometry.courtyardCenter(), 0.5);
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(this.ownerUuid);
        PacketDistributor.sendToPlayersNear(level, owner, mid.x, mid.y, mid.z, 180.0, packet);
        if (owner != null) {
            PacketDistributor.sendToPlayer(owner, packet);
        }
    }
}
