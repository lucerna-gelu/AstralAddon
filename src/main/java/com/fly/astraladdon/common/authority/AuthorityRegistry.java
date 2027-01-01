package com.fly.astraladdon.common.authority;

import com.fly.astraladdon.AstralAddon;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AuthorityRegistry {

    private static final Map<ResourceLocation, PlayerAuthority> AUTHORITIES = new ConcurrentHashMap<>();

    public static void register(PlayerAuthority authority) {
        AUTHORITIES.put(authority.getId(), authority);
    }

    @Nullable
    public static PlayerAuthority get(ResourceLocation id) {
        return AUTHORITIES.get(id);
    }

    @Nullable
    public static PlayerAuthority resolve(String raw) {
        ResourceLocation id = raw.contains(":")
                ? ResourceLocation.tryParse(raw)
                : ResourceLocation.tryBuild(AstralAddon.MODID, raw);
        return id == null ? null : AUTHORITIES.get(id);
    }

    public static Collection<PlayerAuthority> all() {
        return Collections.unmodifiableCollection(AUTHORITIES.values());
    }

    public static List<String> commandNames() {
        return AUTHORITIES.keySet().stream()
                .map(id -> AstralAddon.MODID.equals(id.getNamespace()) ? id.getPath() : id.toString())
                .sorted()
                .toList();
    }

    public static boolean has(ResourceLocation id, @Nullable Player player) {
        PlayerAuthority authority = AUTHORITIES.get(id);
        return authority != null && authority.has(player);
    }

    public static boolean grant(ResourceLocation id, ServerPlayer player) {
        PlayerAuthority authority = AUTHORITIES.get(id);
        return authority != null && authority.grant(player);
    }

    public static boolean revoke(ResourceLocation id, ServerPlayer player) {
        PlayerAuthority authority = AUTHORITIES.get(id);
        return authority != null && authority.revoke(player);
    }
}
