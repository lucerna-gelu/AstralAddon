package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.event.handler.AstralBladeHandler;
import com.fly.astraladdon.common.lib.SoundsAA;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.List;

public class GuidingStarCoronationHelper {

    public static final WishCeremony CEREMONY = new WishCeremony() {
        @Override
        public ResourceLocation getId() {
            return Coronation.CEREMONY_ID;
        }

        @Override
        public void onOfferingAccepted(ServerLevel level, ServerPlayer owner, GuidingStarSession session) {
            session.crownBlade = AstralBladeBindings.get(level.getServer()).getBlade(session.ownerUuid);
        }

        @Override
        public boolean tickFulfill(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                                   long now, long age, Vec3 poolCenter) {
            return GuidingStarCoronationHelper.tickFulfill(level, owner, session, now, age, poolCenter);
        }

        @Override
        public boolean tickWait(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                                long now, Vec3 poolCenter) {
            return GuidingStarCoronationHelper.tickWait(level, owner, session, now, poolCenter);
        }

        @Override
        public boolean tickActive(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                                  long now, long age, Vec3 poolCenter) {
            return GuidingStarCoronationHelper.tickCeremony(level, owner, session, now, age, poolCenter);
        }

        @Override
        public void collectColliders(GuidingStarGeometry geometry, long age, AABB query, List<VoxelShape> out) {
            if (age < Coronation.FINALE) {
                collectCenterCage(geometry.courtyardCenter(), query, out);
            }
        }

        @Override
        public void onReleaseOffering(ServerLevel level, GuidingStarSession session, ItemEntity item) {
            item.setPos(session.geometry.courtyardCenter().add(0.0, 0.6, 0.0));
        }

        @Override
        public long completedHoldTicks() {
            return 56L;
        }
    };

    @Nullable
    static Vec3 courtyardBladePosition(ServerLevel level, ServerPlayer owner,
                                       @Nullable GuidingStarSession session, boolean darkTwin) {
        if (session == null) return null;
        long now = level.getGameTime();
        long age = now - session.phaseTick;
        Vec3 center = session.geometry.courtyardCenter();

        if (session.crownBlade != null) {
            return switch (session.phase) {
                case FULFILLING -> {
                    if (age >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
                        yield darkTwin ? null : Coronation.bladeWaitPos(center, age - GuidingStarRitual.FULFILL_TRANSMUTE_TICK);
                    }
                    yield AstralBladeHandler.isRecallHeld(owner) ? null
                            : Coronation.courtyardAmbientOrbitPos(center, now, darkTwin);
                }
                case CEREMONY_WAIT -> darkTwin ? null : Coronation.bladeWaitPos(center,
                        (Coronation.FULFILL_END - GuidingStarRitual.FULFILL_TRANSMUTE_TICK) + age);
                case CEREMONY_ACTIVE -> {
                    Vec3 whitePos = Coronation.bladeCeremonyPos(center, age);
                    if (!darkTwin) {
                        yield whitePos;
                    }
                    yield age >= Coronation.CLIMAX ? Coronation.mirrorAroundCenter(center, whitePos) : null;
                }
                case COMPLETED -> AstralBladeHandler.isRecallHeld(owner) ? null
                        : Coronation.courtyardAmbientOrbitPos(center, now, darkTwin);
                default -> null;
            };
        }

        return switch (session.phase) {
            case IN_COURTYARD, FULFILLING, COMPLETED -> AstralBladeHandler.isRecallHeld(owner) ? null
                    : Coronation.courtyardAmbientOrbitPos(center, now, darkTwin);
            default -> null;
        };
    }

    static boolean isCourtyardBladeFastOrbit(ServerLevel level, ServerPlayer owner,
                                             @Nullable GuidingStarSession session) {
        if (session == null) return false;
        if (session.crownBlade != null && session.phase == GuidingStarRitual.Phase.CEREMONY_ACTIVE) {
            return Coronation.bladeFastOrbit(level.getGameTime() - session.phaseTick);
        }
        if (session.crownBlade != null && (session.phase == GuidingStarRitual.Phase.CEREMONY_WAIT
                || (session.phase == GuidingStarRitual.Phase.FULFILLING
                && level.getGameTime() - session.phaseTick >= GuidingStarRitual.FULFILL_TRANSMUTE_TICK))) {
            return false;
        }
        return (session.phase == GuidingStarRitual.Phase.IN_COURTYARD
                || session.phase == GuidingStarRitual.Phase.FULFILLING
                || session.phase == GuidingStarRitual.Phase.COMPLETED)
                && !AstralBladeHandler.isRecallHeld(owner);
    }

    static boolean isCoronationBladeUpright(ServerLevel level, @Nullable GuidingStarSession session) {
        if (session == null || session.crownBlade == null
                || session.phase != GuidingStarRitual.Phase.CEREMONY_ACTIVE) {
            return false;
        }
        return Coronation.bladeUpright(level.getGameTime() - session.phaseTick);
    }

    static boolean tickFulfill(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                               long now, long age, Vec3 center) {
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        Entity raw = level.getEntity(session.offeringEntityId);
        if (!(raw instanceof ItemEntity item) || !item.isAlive()
                || !session.crownBlade.equals(bindings.getBlade(session.ownerUuid))
                || AstralWishRegistry.evaluate(item.getItem()).offering() != session.offering
                || !AstralBladeHandler.canUse(owner)) {
            GuidingStarRitual.dissolveAndExitSession(level, owner, session);
            return false;
        }
        item.setDeltaMovement(Vec3.ZERO);
        item.setPickUpDelay(32767);
        if (age < GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
            Vec3 pos = GuidingStarWishHelper.offeringSpiralPos(session.offeringStartPos, center, age);
            item.setPos(pos.x, pos.y, pos.z);
            return true;
        }

        // Keep the offering hidden until crowning completes so logout or errors refund safely.
        item.setInvisible(true);
        item.setPos(center.x, center.y - 0.5, center.z);

        if (age == GuidingStarRitual.FULFILL_TRANSMUTE_TICK) {
            if (!AstralBladeHandler.summonBlade(owner)) {
                GuidingStarRitual.dissolveAndExitSession(level, owner, session);
                return false;
            }
            if (!(level.getEntity(session.crownBlade) instanceof AstralBladeEntity sword) || sword.isRemoved()) {
                GuidingStarRitual.dissolveAndExitSession(level, owner, session);
                return false;
            }
            sword.beginCoronation(owner);
            session.rewardEntityId = sword.getId();
            SoundsAA.play(level, center.x, center.y + 1.5, center.z,
                    SoundsAA.GUIDING_STAR_GRANT, SoundSource.PLAYERS, 1.0F, 1.0F);
            session.sync(level);
        }

        if (!(level.getEntity(session.crownBlade) instanceof AstralBladeEntity sword) || sword.isRemoved()) {
            GuidingStarRitual.dissolveAndExitSession(level, owner, session);
            return false;
        }

        if (age >= Coronation.FULFILL_END) {
            session.phase = GuidingStarRitual.Phase.CEREMONY_WAIT;
            session.phaseTick = now;
            session.whisperKey = Coronation.WHISPER_CROWN_HERE;
            session.whisperTick = now;
            SoundsAA.playPersonal(owner, SoundsAA.GUIDING_STAR_WHISPER, SoundSource.PLAYERS, 0.72F, 1.18F);
            session.sync(level);
        }
        return true;
    }

    static boolean tickWait(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                            long now, Vec3 center) {
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        Entity raw = level.getEntity(session.offeringEntityId);
        if (!(raw instanceof ItemEntity item) || !item.isAlive()
                || !session.crownBlade.equals(bindings.getBlade(session.ownerUuid))
                || AstralWishRegistry.evaluate(item.getItem()).offering() != session.offering
                || !AstralBladeHandler.canUse(owner)
                || !(level.getEntity(session.crownBlade) instanceof AstralBladeEntity sword) || sword.isRemoved()) {
            GuidingStarRitual.dissolveAndExitSession(level, owner, session);
            return false;
        }
        item.setInvisible(true);
        item.setDeltaMovement(Vec3.ZERO);
        item.setPickUpDelay(32767);
        item.setPos(center.x, center.y - 0.5, center.z);

        double dx = owner.getX() - center.x;
        double dz = owner.getZ() - center.z;
        if (dx * dx + dz * dz <= Coronation.ENTRY_RADIUS * Coronation.ENTRY_RADIUS
                && owner.getY() >= session.geometry.summitY() - 0.6
                && owner.getY() <= session.geometry.summitY() + 3.2) {
            if (owner.isPassenger()) {
                owner.stopRiding();
            }
            owner.setDeltaMovement(Vec3.ZERO);
            session.phase = GuidingStarRitual.Phase.CEREMONY_ACTIVE;
            session.phaseTick = now;
            session.whisperKey = "";
            session.whisperTick = now;
            SoundsAA.play(level, center.x, center.y + 1.5, center.z,
                    SoundsAA.CORONATION_START, SoundSource.PLAYERS, 0.90F, 1.0F);
            session.sync(level);
        }
        return true;
    }

    static boolean tickCeremony(ServerLevel level, ServerPlayer owner, GuidingStarSession session,
                                long now, long age, Vec3 center) {
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        if (!session.wishGranted) {
            Entity raw = level.getEntity(session.offeringEntityId);
            if (!(raw instanceof ItemEntity item) || !item.isAlive()
                    || !session.crownBlade.equals(bindings.getBlade(session.ownerUuid))
                    || AstralWishRegistry.evaluate(item.getItem()).offering() != session.offering
                    || !AstralBladeHandler.canUse(owner)) {
                GuidingStarRitual.dissolveAndExitSession(level, owner, session);
                return false;
            }
            item.setInvisible(true);
            item.setDeltaMovement(Vec3.ZERO);
            item.setPickUpDelay(32767);
            item.setPos(center.x, center.y - 0.5, center.z);
        }

        if (!(level.getEntity(session.crownBlade) instanceof AstralBladeEntity sword) || sword.isRemoved()) {
            if (!session.wishGranted) {
                GuidingStarRitual.dissolveAndExitSession(level, owner, session);
                return false;
            }
        }

        if (owner.isPassenger()) {
            owner.stopRiding();
        }
        double targetY = center.y + Coronation.playerLift(age);
        if (age < Coronation.FINALE) {
            // Acts 1-2 use collision walls to avoid teleportTo camera resets; only rescue extreme glitches.
            double horizSqr = (owner.getX() - center.x) * (owner.getX() - center.x)
                    + (owner.getZ() - center.z) * (owner.getZ() - center.z);
            if (horizSqr > 5.0 * 5.0 || owner.getY() < center.y - 1.5 || owner.getY() > center.y + 5.0) {
                owner.teleportTo(level, center.x, center.y, center.z, owner.getYRot(), owner.getXRot());
                owner.setDeltaMovement(Vec3.ZERO);
            }
        } else {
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

        long beatElapsed = age - Coronation.OPEN;
        if (beatElapsed >= 0L && age < Coronation.FINALE && beatElapsed % Coronation.BEAT == Coronation.SUMMON) {
            int idx = (int) (beatElapsed / Coronation.BEAT);
            Vec3 pillar = session.geometry.pillarBase(idx);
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

        if (age == Coronation.CLIMAX && !session.wishGranted) {
            Sovereign.grant(owner);
            Entity raw = level.getEntity(session.offeringEntityId);
            if (raw instanceof ItemEntity item && item.isAlive()) {
                item.getItem().shrink(1);
                if (item.getItem().isEmpty()) {
                    item.discard();
                }
            }
            session.offeringEntityId = -1;
            session.wishGranted = true;
            session.whisperKey = Coronation.WHISPER_SOVEREIGN;
            session.whisperTick = now;
            SoundsAA.play(level, center.x, center.y + 2.5, center.z,
                    SoundsAA.CORONATION_CLIMAX, SoundSource.PLAYERS, 1.0F, 1.0F);
            session.sync(level);
        }

        if (age >= Coronation.END) {
            owner.teleportTo(level, center.x, center.y, center.z, owner.getYRot(), 0.0F);
            owner.setDeltaMovement(Vec3.ZERO);
            owner.resetFallDistance();
            session.rewardEntityId = -1;
            session.phase = GuidingStarRitual.Phase.COMPLETED;
            session.phaseTick = now;
            session.sync(level);
        }
        return true;
    }

    /**
     * Invisible containment cage around the central circle during Coronation Acts 1-2
     * so the player can look around freely without server teleportation snaps.
     */
    static void collectCenterCage(Vec3 center, AABB query, List<VoxelShape> out) {
        double inner = Coronation.ENTRY_RADIUS + 0.50;
        double thick = 1.0;
        double y0 = center.y;
        double y1 = center.y + 4.4;
        addBoxIfIntersecting(query, out, center.x - inner - thick, y0, center.z - inner - thick, center.x - inner, y1, center.z + inner + thick);
        addBoxIfIntersecting(query, out, center.x + inner, y0, center.z - inner - thick, center.x + inner + thick, y1, center.z + inner + thick);
        addBoxIfIntersecting(query, out, center.x - inner, y0, center.z - inner - thick, center.x + inner, y1, center.z - inner);
        addBoxIfIntersecting(query, out, center.x - inner, y0, center.z + inner, center.x + inner, y1, center.z + inner + thick);
        addBoxIfIntersecting(query, out, center.x - inner, center.y + 3.6, center.z - inner, center.x + inner, y1, center.z + inner);
    }

    private static void addBoxIfIntersecting(AABB query, List<VoxelShape> out,
                                             double x0, double y0, double z0, double x1, double y1, double z1) {
        if (query.maxX > x0 && query.minX < x1 && query.maxY > y0 && query.minY < y1 && query.maxZ > z0 && query.minZ < z1) {
            out.add(Shapes.create(x0, y0, z0, x1, y1, z1));
        }
    }
}
