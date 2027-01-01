package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.authority.PlayerAuthority;
import com.fly.astraladdon.common.entity.AstralBladeBindings;
import com.fly.astraladdon.common.network.GuidingStarFeedbackPacket;
import com.fly.astraladdon.common.network.SovereignPacket;
import hellfirepvp.astralsorcery.common.component.ConstellationPaperComponent;
import hellfirepvp.astralsorcery.common.config.server.GeneralConfig;
import hellfirepvp.astralsorcery.common.constellation.level.LevelSkyContext;
import hellfirepvp.astralsorcery.common.constellation.level.LevelSkyHandler;
import hellfirepvp.astralsorcery.common.constellation.property.AttunePlayerProperty;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.perk.PerkLevelManager;
import hellfirepvp.astralsorcery.common.research.PlayerProgress;
import hellfirepvp.astralsorcery.common.research.ResearchHelper;
import hellfirepvp.astralsorcery.common.research.ResearchManager;
import hellfirepvp.astralsorcery.common.research.perk.PerkAllocation;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

public class Sovereign {

    public static final ResourceLocation AUTHORITY_ID = AstralAddon.key("sovereign");
    public static final int ALL = (1 << Coronation.COUNT) - 1;
    public static final PlayerAuthority AUTHORITY = new PlayerAuthority() {
        @Override
        public ResourceLocation getId() {
            return AUTHORITY_ID;
        }

        @Override
        public boolean has(@Nullable Player player) {
            return crowned(player);
        }

        @Override
        @Nullable
        public Component getGrantFailureReason(ServerPlayer player) {
            AstralBladeBindings bindings = AstralBladeBindings.get(player.serverLevel().getServer());
            if (bindings.isCrowned(player.getUUID())) {
                return Component.translatable(this.getAlreadyGrantedKey());
            }
            if (bindings.getBlade(player.getUUID()) == null) {
                return Component.translatable("message.astraladdon.crown.requires_blade");
            }
            return null;
        }

        @Override
        public boolean grant(ServerPlayer player) {
            return Sovereign.grant(player);
        }

        @Override
        public boolean revoke(ServerPlayer player) {
            return Sovereign.revoke(player);
        }

        @Override
        public String getAlreadyGrantedKey() {
            return "command.astraladdon.authority.sovereign.already_granted";
        }

        @Override
        public String getGrantedMessageKey() {
            return "command.astraladdon.authority.sovereign.granted";
        }

        @Override
        public String getNotGrantedKey() {
            return "command.astraladdon.uncrown.not_crowned";
        }

        @Override
        public String getRevokedMessageKey() {
            return "command.astraladdon.uncrown.success";
        }
    };

    private static final UUID GRANT = UUID.fromString("6ed824e8-0a62-41da-80c2-985b5e53b4c3");
    private static final Map<ServerPlayer, SovereignPacket> SENT = new WeakHashMap<>();
    private static final Map<Level, Sky> SKIES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Set<UUID> CLIENT_CROWNED = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public static void clearClient() {
        CLIENT_CROWNED.clear();
        SKIES.clear();
    }

    public static void clearServer() {
        SENT.clear();
        SKIES.clear();
    }

    public static boolean grant(ServerPlayer player) {
        AstralBladeBindings bindings = AstralBladeBindings.get(player.serverLevel().getServer());
        if (bindings.isCrowned(player.getUUID()) || bindings.getBlade(player.getUUID()) == null) {
            return false;
        }
        bindings.crown(player.getUUID());
        onCrownGranted(player);
        return true;
    }

    public static boolean revoke(ServerPlayer player) {
        return AstralBladeBindings.get(player.serverLevel().getServer()).uncrown(player);
    }

    public static boolean crowned(@Nullable Player player) {
        if (player instanceof ServerPlayer sPlayer) {
            return AstralBladeBindings.get(sPlayer.serverLevel().getServer()).isCrowned(player.getUUID());
        }
        return player != null && CLIENT_CROWNED.contains(player.getUUID());
    }

    public static void roots(ServerPlayer player, boolean grant) {
        PlayerProgress progress = ResearchManager.getProgress(player, LogicalSide.SERVER);
        if (!progress.isValid() || (grant && !progress.isAttuned())) return;
        for (BladeAttunement star : BladeAttunement.values()) {
            AttunePlayerProperty.getRootPerk(star.constellation(), LogicalSide.SERVER).ifPresent(root -> {
                PerkAllocation allocation = PerkAllocation.grantedConnections(GRANT);
                if (!grant) {
                    ResearchHelper.removePerk(player, root, allocation);
                } else if (!progress.getPerkData().hasPerkAllocationGrantingConnections(root)) {
                    ResearchHelper.applyPerk(player, root, allocation);
                }
            });
        }
    }

    /**
     * Resets spent perks upon crowning while preserving perk EXP and primary attunement,
     * restores the primary root, and grants all bright roots.
     */
    public static void onCrownGranted(ServerPlayer player) {
        syncState(player, true);
        PlayerProgress progress = ResearchManager.getProgress(player, LogicalSide.SERVER);
        if (!progress.isValid() || !progress.isAttuned()) return;
        ResearchHelper.resetPerks(player);
        progress.getAttunedConstellation()
                .flatMap(cst -> AttunePlayerProperty.getRootPerk(cst, LogicalSide.SERVER))
                .ifPresent(root -> ResearchHelper.applyPerk(player, root, PerkAllocation.unlock()));
        roots(player, true);
    }

    /**
     * Strips granted roots upon uncrowning, resets the perk tree, clamps excess EXP back to the
     * vanilla level cap, and restores only the primary attuned root.
     */
    public static void onCrownRevoked(ServerPlayer player) {
        syncState(player, false);
        PlayerProgress progress = ResearchManager.getProgress(player, LogicalSide.SERVER);
        if (!progress.isValid()) return;
        roots(player, false);
        ResearchHelper.resetPerks(player);

        PerkLevelManager levelManager = PerkLevelManager.getInstance();
        int vanillaMax = levelManager.getMaxLevel(LogicalSide.SERVER, player);
        long maxExp = levelManager.getExpForLevel(vanillaMax, player, LogicalSide.SERVER);
        if (progress.getPerkData().getPerkExp() > maxExp) {
            ResearchHelper.setPerkExp(player, maxExp);
        }

        progress.getAttunedConstellation()
                .flatMap(cst -> AttunePlayerProperty.getRootPerk(cst, LogicalSide.SERVER))
                .ifPresent(root -> ResearchHelper.applyPerk(player, root, PerkAllocation.unlock()));
    }

    public static void tick(ServerPlayer player, AstralBladeBindings bindings) {
        boolean crowned = bindings.isCrowned(player.getUUID());
        if (crowned && player.tickCount % 40 == 0) {
            roots(player, true);
        }
        syncState(player, crowned);
    }

    public static void receive(Player player, SovereignPacket packet) {
        if (!packet.dimension().equals(player.level().dimension().location())) return;
        CLIENT_CROWNED.clear();
        CLIENT_CROWNED.addAll(packet.crownedPlayers());
        if (packet.crowned()) {
            CLIENT_CROWNED.add(player.getUUID());
        }
        setSky(player.level(), packet.rise());
    }

    public static void refreshSky(Level level) {
        if (level instanceof ServerLevel sLevel) {
            Sky sky = getServerSky(sLevel);
            if (sky.rise == 0) return;
            if (sky.day != currentDay(sLevel)) {
                setSky(sLevel, 0);
            } else {
                applySky(sLevel, sky.rise);
            }
            return;
        }
        Sky sky = SKIES.get(level);
        if (sky == null) return;
        applySky(level, sky.rise);
    }

    @Nullable
    public static BladeAttunement paper(ItemStack stack) {
        if (!stack.is(ItemsAS.CONSTELLATION_PAPER)) return null;
        return stack.getOrDefault(DataComponentsAS.CONSTELLATION_PAPER, ConstellationPaperComponent.EMPTY)
                .getConstellation().map(BladeAttunement::forConstellation).orElse(null);
    }

    public static void cancelSummonWhisper(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, GuidingStarFeedbackPacket.whisper("", ""));
    }

    public static void beginSummon(ServerPlayer player, ItemStack stack) {
        if (!crowned(player) || !player.isAlive() || player.isSpectator()) return;
        BladeAttunement star = paper(stack);
        ServerLevel level = player.serverLevel();
        Optional<LevelSkyContext> context = LevelSkyHandler.getContext(level);
        if (star == null || context.isEmpty()) return;
        if (context.get().getConstellationHandler().isCurrentlyActive(star.constellation())) return;
        PacketDistributor.sendToPlayer(player,
                GuidingStarFeedbackPacket.sovereignWhisper("guiding_star.astraladdon.whisper.summon", -1));
    }

    public static void summon(ServerPlayer player, ItemStack stack) {
        if (!crowned(player) || !player.isAlive() || player.isSpectator()
                || player.getItemInHand(player.getUsedItemHand()) != stack) {
            return;
        }
        BladeAttunement star = paper(stack);
        ServerLevel level = player.serverLevel();
        Optional<LevelSkyContext> context = LevelSkyHandler.getContext(level);
        if (star == null || context.isEmpty()) return;
        if (context.get().getConstellationHandler().isCurrentlyActive(star.constellation())) {
            player.displayClientMessage(Component.translatable("message.astraladdon.sovereign.already_up", star.displayName()), true);
            return;
        }
        Sky sky = getServerSky(level);
        setSky(level, sky.rise | (1 << star.ordinal()));
        stack.shrink(1);
        PacketDistributor.sendToPlayer(player,
                GuidingStarFeedbackPacket.sovereignWhisper("guiding_star.astraladdon.whisper.summon_answered", star.ordinal()));
    }

    private static void syncState(ServerPlayer player, boolean crowned) {
        ServerLevel level = player.serverLevel();
        Sky sky = getServerSky(level);
        AstralBladeBindings bindings = AstralBladeBindings.get(level.getServer());
        SovereignPacket state = new SovereignPacket(level.dimension().location(), crowned, sky.rise, bindings.crownedOwners());
        if (!state.equals(SENT.get(player))) {
            SENT.put(player, state);
            PacketDistributor.sendToPlayer(player, state);
        }
    }

    private static Sky getServerSky(ServerLevel level) {
        Sky cached = SKIES.get(level);
        if (cached != null) return cached;
        SkyData saved = SkyData.get(level);
        long today = currentDay(level);
        if (saved.rise != 0 && saved.day != today) {
            saved.update(0, today);
        }
        Sky loaded = new Sky(saved.rise, saved.day);
        SKIES.put(level, loaded);
        if (loaded.rise != 0) {
            applySky(level, loaded.rise);
        }
        return loaded;
    }

    private static long currentDay(Level level) {
        long dayLen = Math.max(1L, GeneralConfig.CONFIG.dayLength.get());
        return Math.floorDiv(level.getDayTime(), dayLen);
    }

    private static void setSky(Level level, int rise) {
        long today = currentDay(level);
        if (level instanceof ServerLevel sLevel) {
            SKIES.put(sLevel, new Sky(rise, today));
            SkyData.get(sLevel).update(rise, today);
        } else if (rise == 0) {
            SKIES.remove(level);
        } else {
            SKIES.put(level, new Sky(rise, today));
        }
        applySky(level, rise);
    }

    private static void applySky(Level level, int rise) {
        LevelSkyHandler.getContext(level).ifPresent(ctx ->
                ((SkyControl) ctx.getConstellationHandler()).astraladdon$setSky(rise));
    }

    public interface SkyControl {

        void astraladdon$setSky(int rise);
    }

    private record Sky(int rise, long day) {
    }

    private static class SkyData extends SavedData {

        private static final String NAME = "astraladdon_sovereign_sky";
        private static final Factory<SkyData> FACTORY = new Factory<>(SkyData::new, SkyData::load);

        private int rise;
        private long day;

        private SkyData() {
        }

        private SkyData(int rise, long day) {
            this.rise = rise;
            this.day = day;
        }

        static SkyData get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
        }

        void update(int rise, long day) {
            if (this.rise == rise && this.day == day) return;
            this.rise = rise;
            this.day = day;
            this.setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("rise", this.rise);
            tag.putLong("day", this.day);
            return tag;
        }

        private static SkyData load(CompoundTag tag, HolderLookup.Provider registries) {
            return new SkyData(tag.getInt("rise"), tag.getLong("day"));
        }
    }
}
