package com.fly.astraladdon.common.recipe.attunement;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BladeAttunementEffects;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.attunement.BladeSocket;
import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.perk.BladeAttunementPerks;
import com.fly.astraladdon.common.visual.BladeAttunementFinish;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.recipe.attunement.AttunementRecipe;
import hellfirepvp.astralsorcery.common.tile.TileAttunementAltar;
import hellfirepvp.astralsorcery.common.util.ClientObject;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

public class BladeAttunementRecipe extends AttunementRecipe<BladeAttunementRecipe.Active> {

    public static final BladeAttunementRecipe INSTANCE = new BladeAttunementRecipe();

    private BladeAttunementRecipe() {
        super(AstralAddon.key("blade_attunement"));
    }

    public static InteractionResult tryStart(ServerPlayer owner, AstralBladeEntity blade) {
        ServerLevel level = owner.serverLevel();
        if (!DayTimeHelper.isNight(level)) {
            return InteractionResult.PASS;
        }
        BlockPos altarPos = BlockPos.findClosestMatch(owner.blockPosition(), 6, 3,
                pos -> pos.distToCenterSqr(owner.getX(), owner.getY(), owner.getZ()) <= 36.0D
                        && level.hasChunkAt(pos)
                        && level.getBlockEntity(pos) instanceof TileAttunementAltar altar
                        && altar.getTileData().getActiveConstellation().isPresent()
                        && level.clip(new ClipContext(owner.getEyePosition(), Vec3.atBottomCenterOf(pos).add(0.0D, 1.15D, 0.0D),
                                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS)
                .orElse(null);
        if (altarPos == null || !(level.getBlockEntity(altarPos) instanceof TileAttunementAltar altar)) {
            return InteractionResult.PASS;
        }

        BaseConstellation constellation = altar.getTileData().getActiveConstellation().orElseThrow();
        BladeAttunement star = BladeAttunement.forConstellation(constellation);
        if (star == null) {
            return deny(owner, "unsupported");
        }
        if (altar.getTileData().getActiveRecipe().isPresent()) {
            return deny(owner, "busy");
        }
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        if (!blade.getUUID().equals(bindings.getBlade(owner.getUUID()))) {
            return deny(owner, "unbound");
        }
        if (!bindings.canAttune(owner, star)) {
            List<BladeSocket> slots = bindings.getSlots(owner.getUUID(), blade.getUUID());
            if (slots.stream().noneMatch(slot -> slot.star() == star)) {
                return deny(owner, "unfocused");
            }
            return deny(owner, slots.stream().anyMatch(slot -> slot.star() == star && !slot.filled()) ? "full" : "duplicate");
        }

        Active active = new Active(0, constellation, blade.getUUID(), owner.getUUID(), blade.position());
        RecipeEvent.Attunement.Start start = new RecipeEvent.Attunement.Start(INSTANCE, active);
        NeoForge.EVENT_BUS.post(start);
        if (start.isCanceled()) {
            return InteractionResult.FAIL;
        }
        altar.getTileData().setActiveRecipe(active);
        blade.startAttunement(altarPos);
        active.startCrafting(altar);
        altar.getTileData().markForUpdate();
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean canStartCrafting(TileAttunementAltar altar) {
        return false;
    }

    @Override
    @Nullable
    public Active createActiveRecipe(TileAttunementAltar altar) {
        return null;
    }

    @Override
    public MapCodec<Active> codec() {
        return Active.CODEC;
    }

    private static InteractionResult deny(ServerPlayer player, String reason) {
        player.displayClientMessage(Component.translatable("message.astraladdon.blade_attunement." + reason), true);
        return InteractionResult.FAIL;
    }

    public static class Active extends AttunementRecipe.Active<BladeAttunementRecipe, Active> {

        public static final int THROW_TICKS = 16;
        public static final int ORBIT_END = 172;
        public static final int SETTLE_END = 192;
        public static final int DURATION = 240;
        public static final double FINISH_HEIGHT = 3.05D;

        private static final MapCodec<Active> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.INT.fieldOf("tick").forGetter(Active::getTick),
                RegistriesAS.REGISTRY_CONSTELLATIONS.byNameCodec().fieldOf("constellation").forGetter(Active::getConstellation),
                UUIDUtil.CODEC.fieldOf("blade").forGetter(active -> active.bladeId),
                UUIDUtil.CODEC.fieldOf("owner").forGetter(active -> active.ownerId),
                Vec3.CODEC.fieldOf("origin").forGetter(active -> active.origin)
        ).apply(instance, Active::new));

        private final UUID bladeId;
        private final UUID ownerId;
        private final Vec3 origin;
        private final ClientObject<BladeAttunementEffects> effects = new ClientObject<>();

        private Active(int tick, BaseConstellation constellation, UUID bladeId, UUID ownerId, Vec3 origin) {
            super(INSTANCE, tick, constellation);

            this.bladeId = bladeId;
            this.ownerId = ownerId;
            this.origin = origin;
        }

        public boolean isFor(UUID blade) {
            return this.bladeId.equals(blade);
        }

        public float ritualTime(float partialTick) {
            return Math.clamp(this.getTick() + partialTick, 0F, DURATION);
        }

        public float progress(float partialTick) {
            return this.ritualTime(partialTick) / DURATION;
        }

        public Vec3 bladePosition(BlockPos altarPos, double time) {
            double clampedTime = Math.clamp(time, 0.0D, DURATION);
            Vec3 base = Vec3.atBottomCenterOf(altarPos);
            double startAngle = Math.atan2(this.origin.z - base.z, this.origin.x - base.x);
            if (clampedTime < THROW_TICKS) {
                double throwProgress = clampedTime / THROW_TICKS;
                double throwEase = smoothstep(throwProgress);
                Vec3 entry = orbitOffset(startAngle, 0.0D).add(base);
                return this.origin.lerp(entry, throwEase).add(0.0D, Math.sin(Math.PI * throwProgress) * 0.75D, 0.0D);
            }
            if (clampedTime < ORBIT_END) {
                double orbitProgress = (clampedTime - THROW_TICKS) / (ORBIT_END - THROW_TICKS);
                return base.add(orbitOffset(startAngle, orbitProgress));
            }
            if (clampedTime < SETTLE_END) {
                double settleProgress = (clampedTime - ORBIT_END) / (SETTLE_END - ORBIT_END);
                double settleEase = smoothstep(settleProgress);
                double theta = startAngle + 2.5D * Math.TAU + 0.65D * settleProgress * (1.0D - 0.5D * settleProgress);
                double radius = 0.55D * (1.0D - settleEase);
                double height = 2.70D + 0.15D * settleEase;
                return base.add(Math.cos(theta) * radius, height, Math.sin(theta) * radius);
            }
            double riseProgress = (clampedTime - SETTLE_END) / (DURATION - SETTLE_END);
            double riseEase = smoothstep(riseProgress);
            double height = 2.85D + (FINISH_HEIGHT - 2.85D) * riseEase + Math.sin((clampedTime - SETTLE_END) * 0.14D) * 0.03D;
            return base.add(0.0D, height, 0.0D);
        }

        public Vec3 bladeTangent(BlockPos altarPos, double time) {
            Vec3 before = this.bladePosition(altarPos, Math.max(0.0D, time - 0.25D));
            Vec3 after = this.bladePosition(altarPos, Math.min(DURATION, time + 0.25D));
            Vec3 delta = after.subtract(before);
            return delta.lengthSqr() > 1.0E-6D ? delta.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
        }

        @Override
        public boolean matches(TileAttunementAltar altar) {
            if (!(altar.getLevel() instanceof ServerLevel level) || !DayTimeHelper.isNight(level)
                    || altar.getTileData().getActiveConstellation().orElse(null) != this.getConstellation()
                    || !(level.getEntity(this.bladeId) instanceof AstralBladeEntity blade)
                    || !blade.isAttuningAt(altar.getBlockPos())) {
                return false;
            }
            ServerPlayer owner = this.owner(level);
            return owner != null && owner.isAlive() && owner.serverLevel() == level
                    && owner.distanceToSqr(Vec3.atCenterOf(altar.getBlockPos())) <= 14.0D * 14.0D
                    && AstralBladeBindings.get(level.getServer()).canAttune(owner, BladeAttunement.forConstellation(this.getConstellation()));
        }

        @Override
        public void startCrafting(TileAttunementAltar altar) {}

        @Override
        public void doTick(LogicalSide side, TileAttunementAltar altar) {
            if (side.isClient()) {
                if (!this.isFinished(altar)) {
                    this.tickEffects(altar);
                }
                return;
            }
            if (!(altar.getLevel() instanceof ServerLevel level)
                    || !(level.getEntity(this.bladeId) instanceof AstralBladeEntity blade)) {
                return;
            }
            blade.setPos(this.bladePosition(altar.getBlockPos(), this.getTick()));
        }

        @Override
        public boolean isFinished(TileAttunementAltar altar) {
            return this.getTick() >= DURATION;
        }

        @Override
        public void finishRecipe(TileAttunementAltar altar) {
            if (!(altar.getLevel() instanceof ServerLevel level)) {
                return;
            }
            ServerPlayer owner = this.owner(level);
            BladeAttunement star = BladeAttunement.forConstellation(this.getConstellation());
            if (owner == null || star == null) {
                return;
            }
            AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
            List<BladeSocket> pending = bindings.availableSlots(owner).stream()
                    .filter(slot -> slot.star() == star && !slot.filled()).toList();
            if (bindings.attune(owner, star)) {
                owner.displayClientMessage(pending.stream().anyMatch(BladeSocket::granted)
                        ? Component.translatable("message.astraladdon.blade_attunement.granted", star.displayName(), pending.size())
                        : Component.translatable("message.astraladdon.blade_attunement.complete",
                        star.displayName(), bindings.getSlots(this.ownerId, this.bladeId).stream()
                                .filter(slot -> !slot.granted()).limit(BladeAttunementPerks.capacity(owner))
                                .filter(BladeSocket::filled).count(),
                        BladeAttunementPerks.capacity(owner)), true);
                new BladeAttunementFinish(altar.getBlockPos(), star.id()).sendToNearby(level, altar.getBlockPos());
            }
        }

        @Override
        public void stopCrafting(TileAttunementAltar altar) {
            if (altar.getLevel() instanceof ServerLevel level && level.getEntity(this.bladeId) instanceof AstralBladeEntity blade) {
                blade.stopAttunement();
            }
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void stopEffects(TileAttunementAltar altar) {
            if (!this.effects.isNull()) {
                this.effects.get().stopEffects(altar);
            }
            this.effects.set(null);
        }

        @Override
        public void copyEffectDataTo(Active other) {
            if (other.isFor(this.bladeId) && other.getConstellation() == this.getConstellation()) {
                other.effects.set(this.effects.get());
            }
        }

        @OnlyIn(Dist.CLIENT)
        private void tickEffects(TileAttunementAltar altar) {
            if (this.effects.isNull()) {
                this.effects.set(new BladeAttunementEffects(this.getConstellation()));
            }
            this.effects.get().play(altar, this.getTick(), this.bladePosition(altar.getBlockPos(), this.getTick()));
        }

        @Nullable
        private ServerPlayer owner(ServerLevel level) {
            return level.getServer().getPlayerList().getPlayer(this.ownerId);
        }

        private static Vec3 orbitOffset(double startAngle, double progress) {
            double eased = smoothstep(progress);
            double theta = startAngle + 2.5D * Math.TAU * (0.72D * progress + 0.28D * progress * progress);
            double radius = 2.25D + (0.55D - 2.25D) * eased;
            double height = 1.65D + 1.05D * eased + 0.22D * Math.sin(progress * Math.TAU * 2.0D);
            return new Vec3(Math.cos(theta) * radius, height, Math.sin(theta) * radius);
        }

        private static double smoothstep(double value) {
            return value * value * (3.0D - 2.0D * value);
        }
    }
}
