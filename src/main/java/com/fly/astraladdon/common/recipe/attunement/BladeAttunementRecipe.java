package com.fly.astraladdon.common.recipe.attunement;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BladeAttunementEffects;
import com.fly.astraladdon.common.attunement.BladeAttunement;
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
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class BladeAttunementRecipe extends AttunementRecipe<BladeAttunementRecipe.Active> {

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
                pos -> pos.distToCenterSqr(owner.getX(), owner.getY(), owner.getZ()) <= 36.0
                        && level.hasChunkAt(pos)
                        && level.getBlockEntity(pos) instanceof TileAttunementAltar altar
                        && altar.getTileData().getActiveConstellation().isPresent()
                        && level.clip(new ClipContext(owner.getEyePosition(), Vec3.atBottomCenterOf(pos).add(0, 1.15, 0),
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
            var slots = bindings.getSlots(owner.getUUID(), blade.getUUID());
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

    private static InteractionResult deny(ServerPlayer player, String reason) {
        player.displayClientMessage(Component.translatable("message.astraladdon.blade_attunement." + reason), true);
        return InteractionResult.FAIL;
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

    public static final class Active extends AttunementRecipe.Active<BladeAttunementRecipe, Active> {

        public static final int THROW_TICKS = 16;
        public static final int ORBIT_END = 172;
        public static final int SETTLE_END = 192;
        public static final int DURATION = 240;
        public static final double FINISH_HEIGHT = 3.05;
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
            return bladeId.equals(blade);
        }

        public float ritualTime(float partialTick) {
            return Math.clamp(getTick() + partialTick, 0F, DURATION);
        }

        public float progress(float partialTick) {
            return ritualTime(partialTick) / DURATION;
        }

        public Vec3 bladePosition(BlockPos altarPos, double time) {
            double t = Math.clamp(time, 0.0, DURATION);
            Vec3 base = Vec3.atBottomCenterOf(altarPos);
            double startAngle = Math.atan2(origin.z - base.z, origin.x - base.x);
            if (t < THROW_TICKS) {
                double f = t / THROW_TICKS;
                double fs = smoothstep(f);
                Vec3 entry = orbitOffset(startAngle, 0.0).add(base);
                return origin.lerp(entry, fs).add(0.0, Math.sin(Math.PI * f) * 0.75, 0.0);
            }
            if (t < ORBIT_END) {
                double u = (t - THROW_TICKS) / (ORBIT_END - THROW_TICKS);
                return base.add(orbitOffset(startAngle, u));
            }
            if (t < SETTLE_END) {
                double v = (t - ORBIT_END) / (SETTLE_END - ORBIT_END);
                double vs = smoothstep(v);
                double theta = startAngle + 2.5 * Math.TAU + 0.65 * v * (1.0 - 0.5 * v);
                double radius = 0.55 * (1.0 - vs);
                double height = 2.70 + 0.15 * vs;
                return base.add(Math.cos(theta) * radius, height, Math.sin(theta) * radius);
            }
            double w = (t - SETTLE_END) / (DURATION - SETTLE_END);
            double ws = smoothstep(w);
            double height = 2.85 + (FINISH_HEIGHT - 2.85) * ws + Math.sin((t - SETTLE_END) * 0.14) * 0.03;
            return base.add(0.0, height, 0.0);
        }

        public Vec3 bladeTangent(BlockPos altarPos, double time) {
            Vec3 a = bladePosition(altarPos, Math.max(0.0, time - 0.25));
            Vec3 b = bladePosition(altarPos, Math.min(DURATION, time + 0.25));
            Vec3 delta = b.subtract(a);
            return delta.lengthSqr() > 1.0E-6 ? delta.normalize() : new Vec3(0.0, 1.0, 0.0);
        }

        private static Vec3 orbitOffset(double startAngle, double u) {
            double s = smoothstep(u);
            double theta = startAngle + 2.5 * Math.TAU * (0.72 * u + 0.28 * u * u);
            double radius = 2.25 + (0.55 - 2.25) * s;
            double height = 1.65 + 1.05 * s + 0.22 * Math.sin(u * Math.TAU * 2.0);
            return new Vec3(Math.cos(theta) * radius, height, Math.sin(theta) * radius);
        }

        private static double smoothstep(double x) {
            return x * x * (3.0 - 2.0 * x);
        }

        @Override
        public boolean matches(TileAttunementAltar altar) {
            if (!(altar.getLevel() instanceof ServerLevel level) || !DayTimeHelper.isNight(level)
                    || altar.getTileData().getActiveConstellation().orElse(null) != getConstellation()
                    || !(level.getEntity(bladeId) instanceof AstralBladeEntity blade)
                    || !blade.isAttuningAt(altar.getBlockPos())) {
                return false;
            }
            ServerPlayer owner = owner(level);
            return owner != null && owner.isAlive() && owner.serverLevel() == level
                    && owner.distanceToSqr(Vec3.atCenterOf(altar.getBlockPos())) <= 14.0 * 14.0
                    && AstralBladeBindings.get(level.getServer()).canAttune(owner, BladeAttunement.forConstellation(getConstellation()));
        }

        @Override
        public void startCrafting(TileAttunementAltar altar) {}

        @Override
        public void doTick(LogicalSide side, TileAttunementAltar altar) {
            if (side.isClient()) {
                if (!isFinished(altar)) tickEffects(altar);
                return;
            }
            if (!(altar.getLevel() instanceof ServerLevel level)
                    || !(level.getEntity(bladeId) instanceof AstralBladeEntity blade)) {
                return;
            }
            blade.setPos(bladePosition(altar.getBlockPos(), getTick()));
        }

        @OnlyIn(Dist.CLIENT)
        private void tickEffects(TileAttunementAltar altar) {
            if (effects.isNull()) effects.set(new BladeAttunementEffects(getConstellation()));
            effects.get().play(altar, getTick(), bladePosition(altar.getBlockPos(), getTick()));
        }

        @Override
        public boolean isFinished(TileAttunementAltar altar) {
            return getTick() >= DURATION;
        }

        @Override
        public void finishRecipe(TileAttunementAltar altar) {
            if (!(altar.getLevel() instanceof ServerLevel level)) {
                return;
            }
            ServerPlayer owner = owner(level);
            BladeAttunement star = BladeAttunement.forConstellation(getConstellation());
            if (owner == null || star == null) {
                return;
            }
            AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
            var pending = bindings.availableSlots(owner).stream()
                    .filter(slot -> slot.star() == star && !slot.filled()).toList();
            if (bindings.attune(owner, star)) {
                owner.displayClientMessage(pending.stream().anyMatch(slot -> slot.granted())
                        ? Component.translatable("message.astraladdon.blade_attunement.granted", star.displayName(), pending.size())
                        : Component.translatable("message.astraladdon.blade_attunement.complete",
                        star.displayName(), bindings.getSlots(ownerId, bladeId).stream()
                                .filter(slot -> !slot.granted()).limit(BladeAttunementPerks.capacity(owner)).filter(slot -> slot.filled()).count(),
                        BladeAttunementPerks.capacity(owner)), true);
                new BladeAttunementFinish(altar.getBlockPos(), star.id()).sendToNearby(level, altar.getBlockPos());
            }
        }

        @Override
        public void stopCrafting(TileAttunementAltar altar) {
            if (altar.getLevel() instanceof ServerLevel level && level.getEntity(bladeId) instanceof AstralBladeEntity blade) {
                blade.stopAttunement();
            }
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void stopEffects(TileAttunementAltar altar) {
            if (!effects.isNull()) {
                effects.get().stopEffects(altar);
            }
            effects.set(null);
        }

        @Override
        public void copyEffectDataTo(Active other) {
            if (other.isFor(bladeId) && other.getConstellation() == getConstellation()) {
                other.effects.set(effects.get());
            }
        }

        @Nullable
        private ServerPlayer owner(ServerLevel level) {
            return level.getServer().getPlayerList().getPlayer(ownerId);
        }
    }
}
