package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.ConstellationRenderer;
import com.fly.astraladdon.common.starlight.StarShield;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.EntityVisualFX;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class StarShieldOrbit extends EntityVisualFX {

    public static final EffectTemplate<StarShieldOrbit> TEMPLATE = new EffectTemplate<>(
            RenderTypesAA.TRIANGLES_DEPTH, true, StarShieldOrbit::new);

    private static final int STARS = 7;
    private static final int TINT = 0xC6E8FF;

    private final long[] hiddenUntil = new long[STARS];
    private final Path[] paths = new Path[STARS];
    private Player player;
    private long startedAt;

    private StarShieldOrbit(Vector3 center) {
        super(center);

        this.setRenderBox(new AABB(-1.6D, -0.5D, -1.6D, 1.6D, 2.8D, 1.6D));
    }

    static StarShieldOrbit spawn(Player player) {
        StarShieldOrbit orbit = EffectHelper.of(TEMPLATE).spawn(new Vector3(player.position()));
        orbit.player = player;
        orbit.startedAt = player.level().getGameTime();
        RandomSource random = RandomSource.create(player.getUUID().getLeastSignificantBits() ^ orbit.startedAt);
        for (int i = 0; i < STARS; i++) {
            double speed = 0.026D + random.nextDouble() * 0.040D;
            orbit.paths[i] = new Path(
                    random.nextDouble() * Math.TAU,
                    random.nextBoolean() ? speed : -speed,
                    0.36D + random.nextDouble() * 0.47D,
                    0.24D + random.nextDouble() * 0.51D,
                    random.nextDouble() * Math.TAU,
                    0.032D + random.nextDouble() * 0.051D,
                    0.062D + random.nextDouble() * 0.078D);
        }
        orbit.position((fx, position, motion) -> new Vector3(player.position()));
        orbit.setMaxAge(Integer.MAX_VALUE);
        return orbit;
    }

    static int count(Player player, float shield) {
        if (shield <= 0.0F) return 0;
        return Mth.clamp(Mth.ceil(STARS * shield / player.getMaxHealth()), 1, STARS);
    }

    @Override
    public void render(EffectTemplate<?> template, Camera camera, VertexConsumer vertices, float partialTick) {
        if (this.player == null || !this.player.isAlive() || this.isRemovalRequested()) return;
        float shield = StarShield.amount(this.player);
        float strength = Mth.clamp(shield / this.player.getMaxHealth(), 0.0F, 1.0F);
        int count = count(this.player, shield);
        long now = this.player.level().getGameTime();
        double elapsed = now - this.startedAt + partialTick;
        Vec3 origin = this.player.getPosition(partialTick).subtract(camera.getPosition());
        Vec3 right = new Vector3(1.0D, 0.0D, 0.0D).rotate(camera.rotation()).toVector3d();
        Vec3 up = new Vector3(0.0D, 1.0D, 0.0D).rotate(camera.rotation()).toVector3d();
        for (int i = 0; i < count; i++) {
            if (!this.visible(i, now)) continue;
            Vec3 center = origin.add(this.offset(i, partialTick));
            if (center.lengthSqr() < 0.24D) continue;
            Path path = this.paths[i];
            float flare = 0.5F + 0.5F * Mth.sin((float) (elapsed * path.driftSpeed() * 2.4D + path.driftPhase()));
            float reform = Mth.clamp((now - this.hiddenUntil[i] + partialTick) / 4.0F, 0.0F, 1.0F);
            float alpha = Mth.lerp(strength, 0.68F, 1.0F) * reform;
            ConstellationRenderer.star(vertices, center, right, up, path.size(), TINT, alpha, flare);
        }
    }

    Vec3 offset(int index, float partialTick) {
        Path path = this.paths[index];
        double elapsed = this.player.level().getGameTime() - this.startedAt + partialTick;
        double drift = elapsed * path.driftSpeed() + path.driftPhase();
        double angle = path.angle() + elapsed * path.speed() + 0.21D * Math.sin(drift);
        double radius = this.player.getBbWidth() * 0.5D + path.radius() + 0.13D * Math.sin(drift * 0.77D);
        double y = this.player.getBbHeight() * (path.height() + 0.16D * Math.sin(drift));
        return new Vec3(radius * Math.cos(angle), y, radius * Math.sin(angle));
    }

    void hide(int index, long now) {
        this.hiddenUntil[index] = now + 9;
    }

    boolean visible(int index, long now) {
        return now >= this.hiddenUntil[index];
    }

    private record Path(double angle, double speed, double radius, double height, double driftPhase,
                        double driftSpeed, double size) {}
}
