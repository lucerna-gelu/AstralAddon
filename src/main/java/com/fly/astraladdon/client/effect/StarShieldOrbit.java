package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.common.starlight.StarShield;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.EntityVisualFX;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class StarShieldOrbit extends EntityVisualFX {
    private static final int STARS = 7;
    private static final int TINT = 0xC6E8FF;
    public static final EffectTemplate<StarShieldOrbit> TEMPLATE = new EffectTemplate<>(
            PixelStar.renderType("star_shield_orbit", false, PixelStar.TEXTURE, Blending.ADDITIVE_ALPHA),
            true, StarShieldOrbit::new);

    private final long[] hiddenUntil = new long[STARS];
    private final Path[] paths = new Path[STARS];
    private Player player;
    private long startedAt;

    private StarShieldOrbit(Vector3 center) {
        super(center);
        setRenderBox(new AABB(-1.6, -0.5, -1.6, 1.6, 2.8, 1.6));
    }

    static StarShieldOrbit spawn(Player player) {
        var orbit = EffectHelper.of(TEMPLATE).spawn(new Vector3(player.position()));
        orbit.player = player;
        orbit.startedAt = player.level().getGameTime();
        var random = RandomSource.create(player.getUUID().getLeastSignificantBits() ^ orbit.startedAt);
        for (int i = 0; i < STARS; i++) {
            double speed = 0.026 + random.nextDouble() * 0.040;
            orbit.paths[i] = new Path(random.nextDouble() * Math.TAU, random.nextBoolean() ? speed : -speed,
                    0.36 + random.nextDouble() * 0.47, 0.24 + random.nextDouble() * 0.51,
                    random.nextDouble() * Math.TAU, 0.032 + random.nextDouble() * 0.051,
                    0.093 + random.nextDouble() * 0.116);
        }
        orbit.position((fx, position, motion) -> new Vector3(player.position()));
        orbit.setMaxAge(Integer.MAX_VALUE);
        return orbit;
    }

    static int count(Player player, float shield) {
        if (shield <= 0) return 0;
        return Mth.clamp(Mth.ceil(STARS * shield / player.getMaxHealth()), 1, STARS);
    }

    Vec3 offset(int index, float partialTick) {
        Path path = paths[index];
        double elapsed = player.level().getGameTime() - startedAt + partialTick;
        double drift = elapsed * path.driftSpeed() + path.driftPhase();
        double angle = path.angle() + elapsed * path.speed() + 0.21 * Math.sin(drift);
        double radius = player.getBbWidth() * 0.5 + path.radius() + 0.13 * Math.sin(drift * 0.77);
        double y = player.getBbHeight() * (path.height() + 0.16 * Math.sin(drift));
        return new Vec3(radius * Math.cos(angle), y, radius * Math.sin(angle));
    }

    void hide(int index, long now) {
        hiddenUntil[index] = now + 9;
    }

    boolean visible(int index, long now) {
        return now >= hiddenUntil[index];
    }

    @Override
    public void render(EffectTemplate<?> template, Camera camera, VertexConsumer vertices, float partialTick) {
        if (player == null || !player.isAlive() || isRemovalRequested()) return;
        float shield = StarShield.amount(player);
        float strength = Mth.clamp(shield / player.getMaxHealth(), 0, 1);
        int count = count(player, shield);
        long now = player.level().getGameTime();
        for (int i = 0; i < count; i++) {
            if (!visible(i, now)) continue;
            Vec3 center = player.getPosition(partialTick).add(offset(i, partialTick)).subtract(camera.getPosition());
            if (center.lengthSqr() < 0.24) continue;
            Path path = paths[i];
            float twinkle = 0.81F + 0.19F * Mth.sin((getAge() + partialTick) * (float) path.driftSpeed() * 2.4F
                    + (float) path.driftPhase());
            float reform = Mth.clamp((now + partialTick - hiddenUntil[i]) / 4F, 0, 1);
            int alpha = Math.round((174 + 81 * strength) * twinkle * reform);
            PixelStar.draw(vertices, camera, new Vector3(center), path.size() * twinkle, alpha << 24 | TINT);
        }
    }

    private record Path(double angle, double speed, double radius, double height, double driftPhase,
                        double driftSpeed, double size) {}
}
