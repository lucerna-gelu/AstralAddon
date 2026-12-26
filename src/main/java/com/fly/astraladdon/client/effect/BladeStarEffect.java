package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.render.PixelStar;
import com.fly.astraladdon.client.render.StellarManaSky;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.EntityVisualFX;
import hellfirepvp.astralsorcery.client.util.Blending;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

public final class BladeStarEffect extends EntityVisualFX {
    private static final int TREASURE_LIFETIME = 18;
    private static final int TARGET_LIFETIME = 10;
    private static final double TREASURE_RADIUS = 0.48;
    private static final int DEFAULT_TARGET_TINT = 0xEAF3FF;
    private static final int LUCERNA_TINT = 0xFFE79A;
    private static final int TREASURE_TINT = 0xFFBC73;

    public static final EffectTemplate<BladeStarEffect> TREASURE = template("treasure_star", false);
    public static final EffectTemplate<BladeStarEffect> LUCERNA = template("lucerna_star", true);

    private final boolean throughWalls;
    private ClientLevel level;
    private int entityId;
    private int targetTint = DEFAULT_TARGET_TINT;

    private BladeStarEffect(Vector3 position, boolean throughWalls) {
        super(position);
        this.throughWalls = throughWalls;
        double radius = throughWalls ? 0.65 : TREASURE_RADIUS;
        setRenderBox(new AABB(-radius, -radius, -radius, radius, radius, radius));
        updateBoundingBox();
    }

    private static EffectTemplate<BladeStarEffect> template(String name, boolean throughWalls) {
        return new EffectTemplate<>(PixelStar.renderType(name, throughWalls, StellarManaSky.FOUR_POINT_STAR, Blending.ADDITIVE_ALPHA),
                true, position -> new BladeStarEffect(position, throughWalls));
    }

    static void spawnTreasure(ClientLevel level, int itemId, Vec3 origin) {
        var star = EffectHelper.of(TREASURE).spawn(new Vector3(origin));
        star.track(level, itemId);
        star.setMaxAge(TREASURE_LIFETIME);
    }

    static BladeStarEffect spawnTarget(ClientLevel level, int targetId, Vec3 origin, boolean lucerna) {
        var star = EffectHelper.of(LUCERNA).spawn(new Vector3(origin));
        star.track(level, targetId);
        star.refreshLock(lucerna);
        return star;
    }

    void refreshLock(boolean lucerna) {
        targetTint = lucerna ? LUCERNA_TINT : DEFAULT_TARGET_TINT;
        setMaxAge(getAge() + TARGET_LIFETIME);
    }

    private void track(ClientLevel level, int entityId) {
        this.level = level;
        this.entityId = entityId;
        position((fx, position, motion) -> trackedCenter(this.level == null ? null : this.level.getEntity(this.entityId), 1F, position));
    }

    private Vector3 trackedCenter(Entity entity, float partialTick, Vector3 fallback) {
        if (throughWalls && entity instanceof LivingEntity living && !living.isRemoved()) {
            return new Vector3(living.getBoundingBox().getCenter().add(
                    (living.xOld - living.getX()) * (1 - partialTick),
                    (living.yOld - living.getY()) * (1 - partialTick),
                    (living.zOld - living.getZ()) * (1 - partialTick)));
        }
        return !throughWalls && entity instanceof ItemEntity item && item.isAlive()
                ? itemRenderCenter(item, partialTick) : fallback;
    }

    private static Vector3 itemRenderCenter(ItemEntity item, float partialTick) {
        var stack = item.getItem();
        var model = Minecraft.getInstance().getItemRenderer().getModel(stack, item.level(), null, item.getId());
        var ground = model.getTransforms().getTransform(ItemDisplayContext.GROUND);
        // Match the item renderer's bobbing, ground transform and interpolated position.
        float bob = IClientItemExtensions.of(stack).shouldBobAsEntity(stack)
                ? Mth.sin((item.getAge() + partialTick) / 10F + item.bobOffs) * 0.1F + 0.1F
                : 0F;
        Vec3 offset = new Vec3(ground.translation.x(), ground.translation.y(), ground.translation.z())
                .yRot(item.getSpin(partialTick));
        return new Vector3(
                Mth.lerp((double) partialTick, item.xOld, item.getX()) + offset.x,
                Mth.lerp((double) partialTick, item.yOld, item.getY()) + offset.y + bob + 0.25F * ground.scale.y(),
                Mth.lerp((double) partialTick, item.zOld, item.getZ()) + offset.z);
    }

    @Override
    public void render(EffectTemplate<?> template, Camera camera, VertexConsumer vertices, float partialTick) {
        float age = getAge() + partialTick;
        float fade = throughWalls ? Mth.clamp((getMaxAge() - age) / 5F, 0F, 1F)
                : 1F - Mth.clamp((age - 8F) / (TREASURE_LIFETIME - 8F), 0F, 1F);
        Entity target = level != null ? level.getEntity(entityId) : null;
        double radius = throughWalls && target instanceof LivingEntity ? Mth.clamp(target.getBbHeight() * 0.22, 0.24, 0.65)
                : throughWalls ? 0.40 : TREASURE_RADIUS;
        radius *= Mth.lerp(Mth.clamp(age / 3F, 0F, 1F), 0.70, 1.0);
        Vector3 center = trackedCenter(target, partialTick, getInterpolatedPos(partialTick)).subtract(camera.getPosition());
        if (!throughWalls) {
            // Offset the flash in front of the item without shifting its projected center or size.
            double projectionScale = 1.0 - 0.24 / Math.max(center.length(), 0.96);
            center.multiply(projectionScale);
            radius *= projectionScale;
        }
        int tint = throughWalls ? targetTint : TREASURE_TINT;
        // Skip the transparent padding so the star stays centered in the same quad.
        PixelStar.draw(vertices, camera, center, radius, Math.round(255 * fade) << 24 | tint,
                2F * StellarManaSky.FOUR_POINT_STAR_ANCHOR);
    }
}
