package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.lib.SoundsAA;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Handles courtyard Artifact scanning, offering spiral/descent trajectories,
 * standard wish transmutation, and reward claim completion.
 */
class GuidingStarWishHelper {

    static void scanCourtyardForArtifact(ServerLevel level, ServerPlayer owner, GuidingStarSession session, long now) {
        Vec3 center = session.geometry.courtyardCenter();
        AABB box = new AABB(
                center.x - GuidingStarGeometry.COURTYARD_HALF - 0.5,
                center.y - 1.5,
                center.z - GuidingStarGeometry.COURTYARD_HALF - 0.5,
                center.x + GuidingStarGeometry.COURTYARD_HALF + 0.5,
                center.y + 4.5,
                center.z + GuidingStarGeometry.COURTYARD_HALF + 0.5
        );
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, box, entity -> entity.isAlive() && entity.tickCount >= 5)) {
            Long cooldown = session.rejectedCooldowns.get(drop.getId());
            if (cooldown != null && now < cooldown) continue;

            AstralWishRegistry.Evaluation eval = AstralWishRegistry.evaluate(drop.getItem());
            switch (eval.kind()) {
                case NOT_ARTIFACT -> {
                }
                case UNSTABLE_ARTIFACT -> {
                    session.rejectedCooldowns.put(drop.getId(), now + 50L);
                    nudgeBack(drop, owner);
                    owner.displayClientMessage(Component.translatable("message.astraladdon.guiding_star.unstable_artifact"), true);
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_REJECT, SoundSource.PLAYERS, 0.70F, 0.78F);
                }
                case UNMAPPED_STABLE -> {
                    session.rejectedCooldowns.put(drop.getId(), now + 50L);
                    nudgeBack(drop, owner);
                    owner.displayClientMessage(Component.translatable("message.astraladdon.guiding_star.unmapped_artifact"), true);
                    SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_REJECT, SoundSource.PLAYERS, 0.75F, 0.95F);
                }
                case MATCHED -> {
                    AstralWishRegistry.WishOffering offering = eval.offering();
                    if (offering == null) continue;
                    Component rejection = offering.outcome().rejectionMessage(level, owner);
                    if (rejection != null) {
                        session.rejectedCooldowns.put(drop.getId(), now + 50L);
                        nudgeBack(drop, owner);
                        owner.displayClientMessage(rejection, true);
                        SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_REJECT, SoundSource.PLAYERS, 0.70F, 0.90F);
                        continue;
                    }
                    WishCeremony ceremony = WishCeremonyRegistry.get(offering.outcome().ceremonyId());
                    session.ceremonyId = ceremony != null ? ceremony.getId() : null;
                    if (ceremony != null) {
                        ceremony.onOfferingAccepted(level, owner, session);
                    }
                    drop.setPickUpDelay(32767);
                    drop.setNoGravity(true);
                    drop.setUnlimitedLifetime();
                    drop.setInvulnerable(true);
                    drop.setDeltaMovement(Vec3.ZERO);

                    session.phase = GuidingStarRitual.Phase.FULFILLING;
                    session.phaseTick = now;
                    session.offeringEntityId = drop.getId();
                    session.offeringStartPos = drop.position();
                    session.offering = offering;
                    session.whisperKey = offering.wishMessageKey();
                    session.whisperTick = now;
                    session.wishPalette = offering.effectPalette();

                    SoundsAA.play(level, center.x, center.y + 1.0, center.z,
                            offering.wishSound(), SoundSource.PLAYERS, 1.0F);
                    session.sync(level);
                    return;
                }
            }
        }
    }

    static void tickStandardFulfill(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                                    long now, long age, Vec3 poolCenter) {
        if (age < GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
            Entity raw = level.getEntity(session.offeringEntityId);
            if (raw instanceof ItemEntity item && item.isAlive()) {
                Vec3 targetPos = offeringSpiralPos(session.offeringStartPos, poolCenter, age);
                item.setPos(targetPos.x, targetPos.y, targetPos.z);
                item.setDeltaMovement(Vec3.ZERO);
                item.setPickUpDelay(32767);
            }
        } else if (age == GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
            Entity raw = level.getEntity(session.offeringEntityId);
            if (raw != null) {
                raw.discard();
            }
            session.offeringEntityId = -1;
            session.wishGranted = true;

            ItemStack reward = session.offering != null ? session.offering.grant(level, owner) : ItemStack.EMPTY;
            if (!reward.isEmpty()) {
                Vec3 spawnPos = poolCenter.add(0.0, 2.25, 0.0);
                ItemEntity rewardEntity = new ItemEntity(level, spawnPos.x, spawnPos.y, spawnPos.z, reward);
                rewardEntity.setNoGravity(true);
                rewardEntity.setDeltaMovement(Vec3.ZERO);
                rewardEntity.setPickUpDelay(16);
                rewardEntity.setUnlimitedLifetime();
                rewardEntity.setInvulnerable(true);
                level.addFreshEntity(rewardEntity);
                session.rewardEntityId = rewardEntity.getId();
            }
            SoundsAA.play(level, poolCenter.x, poolCenter.y + 1.5, poolCenter.z,
                    session.offering != null ? session.offering.grantSound() : SoundsAA.GUIDING_STAR_GRANT,
                    SoundSource.PLAYERS, 1.0F);
            session.sync(level);
        } else {
            Entity raw = level.getEntity(session.rewardEntityId);
            if (raw instanceof ItemEntity rewardItem && rewardItem.isAlive()) {
                Vec3 pos = rewardDescentPos(poolCenter, age);
                rewardItem.setPos(pos.x, pos.y, pos.z);
                rewardItem.setDeltaMovement(Vec3.ZERO);
                if (age >= GuidingStarRitual.FULFILL_TOTAL_TICKS - 1) {
                    rewardItem.setNoGravity(false);
                }
            }
            if (age >= GuidingStarRitual.FULFILL_TOTAL_TICKS) {
                session.phase = GuidingStarRitual.Phase.COMPLETED;
                session.phaseTick = now;
                session.sync(level);
            }
        }
    }

    static void tickCompleted(ServerLevel level, ServerPlayer owner, GuidingStarSession session, long now) {
        Entity raw = session.rewardEntityId >= 0 ? level.getEntity(session.rewardEntityId) : null;
        boolean claimed = raw == null || !raw.isAlive();
        if (claimed && session.claimedTick < 0L) {
            session.claimedTick = now;
        }
        long sinceClaim = session.claimedTick >= 0L ? now - session.claimedTick : -1L;
        long sinceComplete = now - session.phaseTick;
        WishCeremony ceremony = session.activeCeremony();
        long holdTicks = ceremony != null ? ceremony.completedHoldTicks() : 36L;
        if ((claimed && sinceClaim >= holdTicks) || sinceComplete >= 20L * 45L) {
            if (!claimed && raw instanceof ItemEntity item) {
                ItemStack left = item.getItem().copy();
                item.discard();
                if (!owner.getInventory().add(left)) {
                    owner.drop(left, false);
                }
            }
            session.phase = GuidingStarRitual.Phase.RETURNING;
            session.phaseTick = now;
            SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_RETURN, SoundSource.PLAYERS, 0.75F, 1.0F);
            session.sync(level);
        }
    }

    static Vec3 offeringSpiralPos(Vec3 startPos, Vec3 poolCenter, float age) {
        float t = Mth.clamp(age / (float) GuidingStarRitual.FULFILL_TRANSMUTE_TICK, 0.0F, 1.0F);
        float ease = t * t * (3.0F - 2.0F * t);
        double spiralRadius = 0.52 * (1.0 - ease);
        double theta = age * 0.22;
        return startPos.lerp(poolCenter.add(0.0, 2.35, 0.0), ease)
                .add(Math.cos(theta) * spiralRadius, 0.0, Math.sin(theta) * spiralRadius);
    }

    static Vec3 rewardDescentPos(Vec3 poolCenter, float age) {
        float progress = Mth.clamp((age - GuidingStarRitual.FULFILL_TRANSMUTE_TICK)
                / (float) (GuidingStarRitual.FULFILL_TOTAL_TICKS - GuidingStarRitual.FULFILL_TRANSMUTE_TICK), 0.0F, 1.0F);
        float ease = 1.0F - (1.0F - progress) * (1.0F - progress);
        double hoverY = Mth.lerp(ease, 2.25, 0.72);
        return poolCenter.add(0.0, hoverY, 0.0);
    }

    private static void nudgeBack(ItemEntity drop, ServerPlayer owner) {
        Vec3 back = owner.position().subtract(drop.position());
        Vec3 horiz = new Vec3(back.x, 0.0, back.z);
        Vec3 dir = horiz.lengthSqr() > 1.0E-4 ? horiz.normalize() : Vec3.ZERO;
        drop.setDeltaMovement(dir.scale(0.24).add(0.0, 0.22, 0.0));
        drop.setPickUpDelay(6);
        drop.hurtMarked = true;
    }
}
