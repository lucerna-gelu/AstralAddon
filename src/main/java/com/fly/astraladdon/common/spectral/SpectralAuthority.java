package com.fly.astraladdon.common.spectral;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.authority.PlayerAuthority;
import com.fly.astraladdon.common.config.ModConfigAA;
import com.fly.astraladdon.common.entity.LibraCombat;
import com.fly.astraladdon.common.lib.SoundsAA;
import com.fly.astraladdon.common.network.SpectralPacket;
import com.fly.astraladdon.common.visual.SpectralEffect;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Coordinates Astral Phantasm authority sync, projectile pass-through feedback,
 * knockback immunity, and progressive per-source damage adaptation.
 */
public class SpectralAuthority {

    public static final ResourceLocation AUTHORITY_ID = AstralAddon.key("spectral");
    public static final String WISH = "guiding_star.astraladdon.wish.spectral";
    public static final int MAX_STAGE = 5;
    public static final PlayerAuthority AUTHORITY = new PlayerAuthority() {
        @Override
        public ResourceLocation getId() {
            return AUTHORITY_ID;
        }

        @Override
        public boolean has(@Nullable Player player) {
            return SpectralAuthority.has(player);
        }

        @Override
        public boolean grant(ServerPlayer player) {
            return SpectralAuthority.grant(player);
        }

        @Override
        public boolean revoke(ServerPlayer player) {
            return SpectralAuthority.revoke(player);
        }

        @Override
        public String getAlreadyGrantedKey() {
            return "message.astraladdon.spectral.already_granted";
        }

        @Override
        public String getGrantedMessageKey() {
            return "command.astraladdon.authority.spectral.granted";
        }

        @Override
        public String getNotGrantedKey() {
            return "command.astraladdon.unspectral.not_granted";
        }

        @Override
        public String getRevokedMessageKey() {
            return "command.astraladdon.unspectral.success";
        }
    };

    private static final int ADAPT_STEP_COOLDOWN_TICKS = 10;
    private static final int COMBAT_EXIT_TICKS = 400;
    private static final int PHASE_FX_COOLDOWN_TICKS = 8;
    private static final String KEY_FIRE_LAVA = "env:fire_lava";

    private static final Set<UUID> CLIENT_GRANTED = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final Map<ServerPlayer, SpectralPacket> SENT = new WeakHashMap<>();
    private static final Map<UUID, Long> LAST_PHASE_FX_TICK = new HashMap<>();
    private static final Map<UUID, Long> LAST_SOUND_TICK = new HashMap<>();
    private static final Map<UUID, Long> LAST_PASS_FX_TICK = new HashMap<>();
    private static final Map<Long, Long> PASSED_PROJECTILES = new HashMap<>();

    public static int maxStage() {
        return ModConfigAA.spectralMaxAdaptationStages();
    }

    public static boolean has(@Nullable Player player) {
        if (player == null) return false;
        if (player instanceof ServerPlayer sPlayer) {
            return SpectralData.get(sPlayer.serverLevel().getServer()).has(player.getUUID());
        }
        return CLIENT_GRANTED.contains(player.getUUID());
    }

    public static boolean grant(ServerPlayer player) {
        SpectralData data = SpectralData.get(player.serverLevel().getServer());
        boolean added = data.grant(player.getUUID());
        broadcastAll(player.serverLevel().getServer(), data);
        if (added) {
            ServerLevel level = player.serverLevel();
            Vec3 center = player.getBoundingBox().getCenter();
            int maxStage = maxStage();
            SpectralEffect.send(level, SpectralEffect.Kind.GRANT, player.getId(), center, maxStage, maxStage);
            SoundsAA.play(level, center.x, center.y, center.z,
                    SoundsAA.SPECTRAL_ADAPT_COMPLETE, SoundSource.PLAYERS, 0.90F, 1.0F);
        }
        return added;
    }

    public static boolean revoke(ServerPlayer player) {
        SpectralData data = SpectralData.get(player.serverLevel().getServer());
        if (!data.revoke(player.getUUID())) return false;
        broadcastAll(player.serverLevel().getServer(), data);
        return true;
    }

    public static void receiveSync(SpectralPacket packet) {
        CLIENT_GRANTED.clear();
        CLIENT_GRANTED.addAll(packet.grantedPlayers());
    }

    public static void clearClientState() {
        CLIENT_GRANTED.clear();
    }

    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncTo(player, SpectralData.get(player.serverLevel().getServer()));
        }
    }

    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SENT.remove(player);
            LAST_SOUND_TICK.remove(player.getUUID());
            LAST_PASS_FX_TICK.remove(player.getUUID());
            LAST_PHASE_FX_TICK.remove(player.getUUID());
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        SENT.clear();
        LAST_SOUND_TICK.clear();
        LAST_PASS_FX_TICK.clear();
        LAST_PHASE_FX_TICK.clear();
        PASSED_PROJECTILES.clear();
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        ServerLevel level = player.serverLevel();
        SpectralData data = SpectralData.get(level.getServer());
        if (player.tickCount % 20 == 0) {
            syncTo(player, data);
        }
        UUID id = player.getUUID();
        if (!data.has(id)) return;

        if (player.isOnFire()) {
            SpectralData.AdaptationEntry fireEntry = data.existingEntries(id).get(KEY_FIRE_LAVA);
            if (fireEntry != null && fireEntry.stage >= maxStage()) {
                player.clearFire();
            }
        }

        if (player.tickCount % 20 == 0) {
            long now = level.getGameTime();
            long lastHit = data.lastCombatHit(id);
            if (lastHit >= 0L && now - lastHit >= COMBAT_EXIT_TICKS) {
                data.trimToTopRetained(id);
            }
        }
    }

    /**
     * Called from {@code MixinProjectile} when a projectile passes through a Spectral player.
     */
    public static void onProjectilePassThrough(Projectile projectile, Player player) {
        if (!(player instanceof ServerPlayer sPlayer) || !sPlayer.isAlive() || sPlayer.isSpectator()) return;
        ServerLevel level = sPlayer.serverLevel();
        long now = level.getGameTime();
        // canHitEntity also fires on near misses; only emit feedback when the motion segment intersects the body.
        Vec3 start = projectile.position();
        Vec3 motion = projectile.getDeltaMovement();
        AABB box = sPlayer.getBoundingBox();
        if (motion.lengthSqr() < 1.0E-8 || box.contains(start)) return;
        Vec3 entry = box.clip(start, start.add(motion)).orElse(null);
        if (entry == null) return;

        long pair = ((long) projectile.getId() << 32) | (sPlayer.getId() & 0xFFFFFFFFL);
        Long previous = PASSED_PROJECTILES.get(pair);
        if (previous != null && now - previous < 12L) return;

        // The entity filter can run even when a block stops the projectile before entry.
        if (!projectile.noPhysics && level.clip(new ClipContext(start, entry, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, projectile)).getType() != HitResult.Type.MISS) {
            return;
        }
        if (PASSED_PROJECTILES.size() > 128) {
            PASSED_PROJECTILES.values().removeIf(tick -> now - tick >= 20L);
        }
        PASSED_PROJECTILES.put(pair, now);

        Vec3 beyond = entry.add(motion.normalize().scale(box.getXsize() + box.getYsize() + box.getZsize() + 0.1));
        Vec3 exit = box.clip(beyond, start).orElse(entry);
        emitPhasePassFeedback(sPlayer, entry, exit.subtract(entry), now, true, 3);
    }

    public static void onKnockback(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof Player player && has(player)) {
            event.setCanceled(true);
        }
    }

    public static void onExplosionKnockback(ExplosionKnockbackEvent event) {
        if (event.getAffectedEntity() instanceof Player player && has(player)) {
            event.setKnockbackVelocity(Vec3.ZERO);
        }
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) return;
        ServerLevel level = player.serverLevel();
        SpectralData data = SpectralData.get(level.getServer());
        UUID ownerId = player.getUUID();
        if (!data.has(ownerId)) return;

        float raw = event.getAmount();
        if (raw <= 0.0F) return;

        DamageSource source = event.getSource();
        String key = classifySource(source);
        if (key == null) return;

        long now = level.getGameTime();
        data.markCombatHit(ownerId, now);

        Map<String, SpectralData.AdaptationEntry> entries = data.entriesFor(ownerId);
        SpectralData.AdaptationEntry entry = entries.get(key);
        boolean dirty = false;

        if (entry == null) {
            entry = new SpectralData.AdaptationEntry(0, raw, now, -100000L);
            entries.put(key, entry);
            dirty = true;
        } else {
            if (raw > entry.peakRawDamage) {
                entry.peakRawDamage = raw;
                dirty = true;
            }
            entry.lastHitTick = now;
        }

        int maxStage = maxStage();
        if (entry.stage >= maxStage) {
            event.setCanceled(true);
            // Libra's HIGH listener skips canceled hits, so forward raw damage explicitly on full phase immunity.
            LibraCombat.recordPhaseImmuneDamage(player, source, event.getOriginalAmount());
            if (KEY_FIRE_LAVA.equals(key)) {
                player.clearFire();
            }
            Vec3 origin = source.getSourcePosition();
            Vec3 incoming = origin == null ? Vec3.ZERO : player.position().subtract(origin).normalize();
            emitPhasePassFeedback(player, player.getBoundingBox().getCenter(), incoming, now, false,
                    source.getEntity() == null ? 16 : PHASE_FX_COOLDOWN_TICKS);
            if (dirty) {
                data.setDirty();
            }
            return;
        }

        if (entry.stage > 0) {
            float reduction = Math.min(1.0F, entry.stage / (float) maxStage);
            event.setAmount(raw * (1.0F - reduction));
        }

        if (now - entry.lastStepTick >= ADAPT_STEP_COOLDOWN_TICKS) {
            entry.stage = Math.min(maxStage, entry.stage + 1);
            entry.lastStepTick = now;
            dirty = true;

            Vec3 center = player.getBoundingBox().getCenter();
            if (entry.stage >= maxStage) {
                if (KEY_FIRE_LAVA.equals(key)) {
                    player.clearFire();
                }
                SpectralEffect.send(level, SpectralEffect.Kind.ADAPT_COMPLETE, player.getId(), center, maxStage, maxStage);
                SoundsAA.play(level, center.x, center.y, center.z,
                        SoundsAA.SPECTRAL_ADAPT_COMPLETE, SoundSource.PLAYERS, 0.85F, 1.0F);
            } else {
                float progress = entry.stage / (float) maxStage;
                SpectralEffect.send(level, SpectralEffect.Kind.ADAPT_STEP, player.getId(), center, entry.stage, maxStage);
                SoundsAA.play(level, center.x, center.y, center.z,
                        SoundsAA.SPECTRAL_ADAPT_STEP, SoundSource.PLAYERS,
                        0.68F, 0.90F + progress * 0.42F);
            }
        }

        if (dirty) {
            data.setDirty();
        }
    }

    @Nullable
    private static String classifySource(DamageSource source) {
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return null;
        }
        if (source.getEntity() != null) {
            return "entity:" + BuiltInRegistries.ENTITY_TYPE.getKey(source.getEntity().getType());
        }
        if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypes.LAVA) || source.is(DamageTypes.HOT_FLOOR)) {
            return KEY_FIRE_LAVA;
        }
        if (source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING)) {
            return "env:suffocation";
        }
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.FLY_INTO_WALL)
                || source.is(DamageTypes.STALAGMITE) || source.is(DamageTypes.FALLING_BLOCK)
                || source.is(DamageTypes.FALLING_ANVIL) || source.is(DamageTypes.FALLING_STALACTITE)) {
            return "env:fall_impact";
        }
        String typeId = source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("unknown");
        return "env:" + typeId;
    }

    private static void emitPhasePassFeedback(ServerPlayer player, Vec3 at, Vec3 direction, long now,
                                              boolean projectile, int cooldown) {
        Map<UUID, Long> times = projectile ? LAST_PASS_FX_TICK : LAST_PHASE_FX_TICK;
        UUID id = player.getUUID();
        Long last = times.get(id);
        if (last != null && now - last < cooldown) return;
        times.put(id, now);

        ServerLevel level = player.serverLevel();
        SpectralEffect.Kind kind = projectile ? SpectralEffect.Kind.PHASE_PASS : SpectralEffect.Kind.PHASE_SHIFT;
        int maxStage = maxStage();
        SpectralEffect.send(level, kind, player.getId(), at, maxStage, maxStage, direction);

        if (now - LAST_SOUND_TICK.getOrDefault(id, -1000L) < PHASE_FX_COOLDOWN_TICKS) return;
        LAST_SOUND_TICK.put(id, now);
        SoundsAA.play(level, at.x, at.y, at.z,
                SoundsAA.SPECTRAL_PHASE_PASS, SoundSource.PLAYERS,
                0.50F, 0.96F + level.random.nextFloat() * 0.14F);
    }

    private static void syncTo(ServerPlayer player, SpectralData data) {
        SpectralPacket state = new SpectralPacket(data.grantedOwners());
        if (!state.equals(SENT.get(player))) {
            SENT.put(player, state);
            PacketDistributor.sendToPlayer(player, state);
        }
    }

    private static void broadcastAll(MinecraftServer server, SpectralData data) {
        SpectralPacket state = new SpectralPacket(data.grantedOwners());
        for (ServerPlayer sPlayer : server.getPlayerList().getPlayers()) {
            SENT.put(sPlayer, state);
            PacketDistributor.sendToPlayer(sPlayer, state);
        }
    }
}
