package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.client.lib.RenderTypesAA;
import com.fly.astraladdon.client.render.PixelStar;
import com.mojang.blaze3d.vertex.VertexConsumer;
import hellfirepvp.astralsorcery.client.effect.EffectHelper;
import hellfirepvp.astralsorcery.client.effect.EffectTemplate;
import hellfirepvp.astralsorcery.client.effect.EntityVisualFX;
import hellfirepvp.astralsorcery.common.util.data.Vector3;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

public class BladeStarEffect extends EntityVisualFX {

    public static final EffectTemplate<BladeStarEffect> TREASURE = template("treasure_star", false);
    public static final EffectTemplate<BladeStarEffect> LUCERNA = template("lucerna_star", true);

    private static final int TREASURE_LIFETIME = 18;
    private static final int TARGET_LIFETIME = 10;
    private static final double TREASURE_RADIUS = 0.48;
    private static final int DEFAULT_TARGET_TINT = 0xEAF3FF;
    private static final int LUCERNA_TINT = 0xFFE79A;
    private static final int TREASURE_TINT = 0xFFBC73;

    private final boolean throughWalls;
    private ClientLevel level;
    private int entityId;
    private int targetTint = DEFAULT_TARGET_TINT;

    private BladeStarEffect(Vector3 position, boolean throughWalls) {
        super(position);

        this.throughWalls = throughWalls;
        double radius = throughWalls ? 0.65 : TREASURE_RADIUS;
        this.setRenderBox(new AABB(-radius, -radius, -radius, radius, radius, radius));
        this.updateBoundingBox();
    }

    @Override
    public void render(EffectTemplate<?> template, Camera camera, VertexConsumer vertices, float partialTick) {
        float age = this.getAge() + partialTick;
        float fade = this.throughWalls
                ? Mth.clamp((this.getMaxAge() - age) / 5F, 0F, 1F)
                : 1F - Mth.clamp((age - 8F) / (TREASURE_LIFETIME - 8F), 0F, 1F);
        Entity target = this.level != null ? this.level.getEntity(this.entityId) : null;
        double radius;
        if (this.throughWalls) {
            radius = target instanceof LivingEntity ? Mth.clamp(target.getBbHeight() * 0.22, 0.24, 0.65) : 0.40;
        } else {
            radius = TREASURE_RADIUS;
        }
        radius *= Mth.lerp(Mth.clamp(age / 3F, 0F, 1F), 0.70, 1.0);
        Vector3 center = this.trackedCenter(target, partialTick, this.getInterpolatedPos(partialTick))
                .subtract(camera.getPosition());
        if (!this.throughWalls) {
            // Pull the flash slightly in front of the item without shifting its projected center or size.
            double projectionScale = 1.0 - 0.24 / Math.max(center.length(), 0.96);
            center.multiply(projectionScale);
            radius *= projectionScale;
        }
        int tint = this.throughWalls ? this.targetTint : TREASURE_TINT;
        PixelStar.draw(vertices, camera, center, radius, Math.round(255 * fade) << 24 | tint);
    }

    static void spawnTreasure(ClientLevel level, int itemId, Vec3 origin) {
        BladeStarEffect star = EffectHelper.of(TREASURE).spawn(new Vector3(origin));
        star.track(level, itemId);
        star.setMaxAge(TREASURE_LIFETIME);
    }

    static BladeStarEffect spawnTarget(ClientLevel level, int targetId, Vec3 origin, boolean lucerna) {
        BladeStarEffect star = EffectHelper.of(LUCERNA).spawn(new Vector3(origin));
        star.track(level, targetId);
        star.refreshLock(lucerna);
        return star;
    }

    void refreshLock(boolean lucerna) {
        this.targetTint = lucerna ? LUCERNA_TINT : DEFAULT_TARGET_TINT;
        this.setMaxAge(this.getAge() + TARGET_LIFETIME);
    }

    private void track(ClientLevel level, int entityId) {
        this.level = level;
        this.entityId = entityId;
        this.position((fx, position, motion) -> this.trackedCenter(
                this.level == null ? null : this.level.getEntity(this.entityId), 1F, position));
    }

    private Vector3 trackedCenter(Entity entity, float partialTick, Vector3 fallback) {
        if (this.throughWalls && entity instanceof LivingEntity living && !living.isRemoved()) {
            return new Vector3(living.getBoundingBox().getCenter().add(
                    (living.xOld - living.getX()) * (1 - partialTick),
                    (living.yOld - living.getY()) * (1 - partialTick),
                    (living.zOld - living.getZ()) * (1 - partialTick)));
        }
        return !this.throughWalls && entity instanceof ItemEntity item && item.isAlive()
                ? itemRenderCenter(item, partialTick) : fallback;
    }

    private static EffectTemplate<BladeStarEffect> template(String name, boolean throughWalls) {
        return new EffectTemplate<>(throughWalls ? RenderTypesAA.PIXEL_STAR_XRAY : RenderTypesAA.PIXEL_STAR_DEPTH,
                true, position -> new BladeStarEffect(position, throughWalls));
    }

    private static Vector3 itemRenderCenter(ItemEntity item, float partialTick) {
        ItemStack stack = item.getItem();
        BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(stack, item.level(), null, item.getId());
        ItemTransform ground = model.getTransforms().getTransform(ItemDisplayContext.GROUND);
        // Match the item renderer's bobbing, ground transform, and interpolated position.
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
}
