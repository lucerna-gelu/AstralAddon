package com.fly.astraladdon.client.render.entity;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.client.effect.BladeEffects;
import com.fly.astraladdon.client.lib.CustomModelsAA;
import com.fly.astraladdon.common.attunement.BladeAttunement;
import com.fly.astraladdon.common.entity.AstralBladeEntity;
import com.fly.astraladdon.common.recipe.attunement.BladeAttunementRecipe;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.WeakHashMap;

public final class AstralBladeRenderer extends EntityRenderer<AstralBladeEntity> {

    public static final RenderType GLOW = RenderType.entityTranslucentEmissive(TextureAtlas.LOCATION_BLOCKS, false);
    private static final int OCCLUDED_WHITE_RGB = 0xF2F7FF;
    private static final double RECALL_PRESENT_DISTANCE = 1.35;

    private static final RenderType PHASE_OCCLUDED = RenderType.create(AstralAddon.key("blade_phase_occluded").toString(),
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 2048, false, true,
            RenderTypeBuilder.builder()
                    .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getRendertypeEntityTranslucentEmissiveShader))
                    .blockAtlasTexture().enableOverlay().disableDepth().disableDepthMask().disableCull()
                    .blend(Blending.ALPHA).build());

    private static final RenderType STAR_RING = RenderType.create(AstralAddon.key("blade_sovereign_ring").toString(),
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderTypeBuilder.builder()
                    .shader(RenderStateShard.POSITION_COLOR_SHADER)
                    .disableTexture().disableDepthMask().disableCull()
                    .blend(Blending.ADDITIVE_ALPHA).particleShaderTarget().build());

    private static final int OCCLUDED_DARK_RGB = 0x7E52FF;
    private static final int WHITE_EDGE_RGB = 0xFFF2C8;
    private static final int DARK_EDGE_RGB = 0x7A3CFF;
    private static final int WHITE_RING_RGB = 0xFFE8A8;
    private static final int DARK_RING_RGB = 0x8F5BFF;

    private static final RandomSource QUAD_RANDOM = RandomSource.create(0);
    private static final Quaternionf SCRATCH_ROT = new Quaternionf();
    private static final Quaternionf IDLE_ROT = new Quaternionf();
    private static final Quaternionf STRIKE_ROT = new Quaternionf();
    private static final Quaternionf TARGET_ROT = new Quaternionf();
    private static final Quaternionf PRESENT_ROT = new Quaternionf();
    private static final Quaternionf IDENTITY_ROT = new Quaternionf();
    private final ModelManager models;
    private final Map<AstralBladeEntity, VisualState> stateByBlade = new WeakHashMap<>();

    public AstralBladeRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getModelManager();
    }

    public static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(PHASE_OCCLUDED);
        event.registerRenderBuffer(STAR_RING);
    }

    @Override
    public void render(AstralBladeEntity blade, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int packedLight) {
        if (blade.isVoidHidden()) {
            return;
        }
        float time = blade.tickCount + partialTick;
        var ritual = blade.activeAttunement();
        VisualState visual = updateVisualState(blade, ritual == null && !blade.isEcho() && !blade.isRecalled() && blade.isStriking(),
                partialTick);
        float strikeBlend = visual.strikeBlend;
        poses.pushPose();
        if (ritual != null) {
            ritualPose(poses, blade, ritual, partialTick, time);
        } else if (blade.isEcho()) {
            poses.mulPose(Axis.YP.rotationDegrees(-blade.getViewYRot(partialTick)));
            poses.mulPose(Axis.XP.rotationDegrees(90.0F + blade.getViewXRot(partialTick)));
            poses.mulPose(Axis.YP.rotationDegrees(6.0F * Mth.sin(time * 0.3F)));
        } else if (blade.isRecalled()) {
            applyRecallPose(poses, blade, visual, yaw, partialTick);
        } else {
            applyFlightAndOrbitPose(poses, blade, visual, partialTick, time);
        }

        boolean echo = blade.isEcho();
        boolean darkTwin = blade.isDarkTwin();
        boolean sovereignWhite = blade.isSovereign() && !darkTwin;
        if (!echo && ritual == null && (sovereignWhite || darkTwin)) {
            drawSovereignRing(poses, buffers, time, darkTwin, strikeBlend);
        }

        swordPose(poses);
        BakedModel glowModel = models.getModel(CustomModelsAA.ASTRAL_BLADE_GLOW);
        if (ritual == null && isOccluded(blade, visual)) {
            boolean lucerna = blade.hasVisualAttunement(BladeAttunement.LUCERNA);
            int phaseColor = darkTwin ? OCCLUDED_DARK_RGB
                    : lucerna ? BladeEffects.rgb(BladeAttunement.LUCERNA) : OCCLUDED_WHITE_RGB;
            float opacity = lucerna
                    ? (echo ? 0.43F : Mth.lerp(strikeBlend, 0.58F, 0.72F))
                    : (echo ? 0.36F : Mth.lerp(strikeBlend, 0.48F, 0.64F));
            draw(poses, buffers, glowModel, PHASE_OCCLUDED, phaseColor, opacity);
            poses.popPose();
            super.render(blade, yaw, partialTick, poses, buffers, packedLight);
            return;
        }

        BakedModel baseModel = models.getModel(darkTwin ? CustomModelsAA.ASTRAL_BLADE_DARK
                : sovereignWhite ? CustomModelsAA.ASTRAL_BLADE_WHITE : CustomModelsAA.ASTRAL_BLADE);
        draw(poses, buffers, baseModel,
                echo ? Sheets.translucentCullBlockSheet() : Sheets.cutoutBlockSheet(),
                0xFFFFFF, echo ? (darkTwin ? 0.52F : 0.45F) : 1.0F);
        if (echo) {
            int echoGlow = darkTwin ? 0x9E42FF : BladeEffects.rgb(BladeAttunement.PELOTRIO);
            glow(poses, buffers, glowModel, echoGlow, 0.53F, 1.03F);
        }
        if (ritual != null) {
            float progress = ritual.progress(partialTick);
            float strength = progress * (0.66F + 0.09F * Mth.sin(time * 0.19F)) + 0.20F * progress * progress;
            glow(poses, buffers, glowModel, ritual.getConstellation().getConstellationColor().getColor() & 0xFFFFFF,
                    strength, 1.055F);
        } else {
            if (darkTwin && !echo) {
                glow(poses, buffers, models.getModel(CustomModelsAA.ASTRAL_BLADE_EDGE),
                        DARK_EDGE_RGB, Mth.lerp(strikeBlend, 0.40F, 0.72F), 1.052F);
            } else if (sovereignWhite && !echo) {
                glow(poses, buffers, models.getModel(CustomModelsAA.ASTRAL_BLADE_EDGE),
                        WHITE_EDGE_RGB, Mth.lerp(strikeBlend, 0.38F, 0.54F), 1.045F);
            }
            if (blade.hasVisualAttunement(BladeAttunement.DISCIDIA)) {
                float intensity = echo ? (blade.isStriking() ? 0.84F : 0.26F) * 0.7F
                        : Mth.lerp(strikeBlend, sovereignWhite || darkTwin ? 0.16F : 0.26F, 0.84F);
                glow(poses, buffers, models.getModel(CustomModelsAA.ASTRAL_BLADE_EDGE),
                        BladeEffects.rgb(BladeAttunement.DISCIDIA), intensity, 1.060F);
            }
        }
        float ward = blade.wardFlash(partialTick);
        if (ward > 0) {
            glow(poses, buffers, glowModel, 0xFFDC67, ward * 0.65F, 1.10F);
        }
        float leech = blade.leechFlash(partialTick);
        if (leech > 0) {
            glow(poses, buffers, glowModel, 0x67FF82, leech * 0.65F, 1.10F);
        }
        poses.popPose();
        super.render(blade, yaw, partialTick, poses, buffers, packedLight);
    }

    private void applyRecallPose(PoseStack poses, AstralBladeEntity blade, VisualState visual,
                                 float yaw, float partialTick) {
        Player owner = blade.level().getEntity(blade.visualOwner()) instanceof Player player ? player : null;
        float ownerYaw = owner != null ? owner.getViewYRot(partialTick) : yaw;
        float ownerPitch = owner != null ? owner.getViewXRot(partialTick) : blade.getViewXRot(partialTick);

        // Iconic upright presentation stance right in front of the player's crosshair.
        PRESENT_ROT.identity()
                .rotateY((float) Math.toRadians(-ownerYaw))
                .rotateX((float) Math.toRadians(ownerPitch))
                .rotateZ((float) Math.toRadians(-15.0F));

        float presentTarget = 1.0F;
        if (owner != null) {
            Vec3 presentPos = owner.getEyePosition(partialTick)
                    .add(owner.getViewVector(partialTick).scale(RECALL_PRESENT_DISTANCE));
            double dist = blade.getPosition(partialTick).distanceTo(presentPos);
            float raw = 1.0F - Mth.clamp((float) ((dist - 0.38) / 1.15), 0.0F, 1.0F);
            presentTarget = raw * raw * (3.0F - 2.0F * raw);
        }
        float presentStep = 1.0F - (float) Math.exp(-visual.dt * 16.0F);
        visual.recallPresentBlend = Mth.lerp(presentStep, visual.recallPresentBlend, presentTarget);

        // Swoop tip-first along the flight path while approaching; as the blade rises under the crosshair,
        // smoothly blend into the upright presentation stance facing the player.
        Vec3 dir = visual.smoothedMove;
        if (dir.lengthSqr() > 1.0E-4) {
            directionOrientation(STRIKE_ROT, dir, ownerYaw);
        } else {
            strikeOrientation(STRIKE_ROT, blade.getViewYRot(partialTick), blade.getViewXRot(partialTick));
        }
        TARGET_ROT.set(STRIKE_ROT).slerp(PRESENT_ROT, visual.recallPresentBlend);
        smoothAndApplyRotation(poses, visual, TARGET_ROT, 18.0F);
    }

    private void applyFlightAndOrbitPose(PoseStack poses, AstralBladeEntity blade, VisualState visual,
                                         float partialTick, float time) {
        visual.recallPresentBlend = 0.0F;
        float strikeBlend = visual.strikeBlend;

        // Compute how strongly the blade is gliding back from combat vs settled in its owner's orbit.
        float targetReturn = 0.0F;
        if (strikeBlend < 0.99F && blade.level().getEntity(blade.visualOwner()) instanceof Player owner) {
            Vec3 orbitPos = AstralBladeEntity.orbitPoint(owner, blade.orbitBaseY(owner, partialTick),
                    blade.isDarkTwin() ? Math.PI : 0.0);
            double distToOrbit = blade.getPosition(partialTick).distanceTo(orbitPos);
            double speed = visual.smoothedMove.length();
            if (distToOrbit > 0.85 && speed > 0.14) {
                float distFactor = Mth.clamp((float) ((distToOrbit - 0.85) / 1.45), 0.0F, 1.0F);
                float speedFactor = Mth.clamp((float) ((speed - 0.14) / 0.18), 0.0F, 1.0F);
                float combined = distFactor * speedFactor;
                targetReturn = combined * combined * (3.0F - 2.0F * combined);
            }
        }
        float returnRate = targetReturn > visual.returnGlideBlend ? 14.0F : 9.0F;
        visual.returnGlideBlend = Mth.lerp(1.0F - (float) Math.exp(-visual.dt * returnRate),
                visual.returnGlideBlend, targetReturn);

        // Base non-strike orientation: seamlessly blend between upright orbit idlePose and tip-first return glide.
        idlePose(IDLE_ROT, blade, time);
        float idleWobble = (1.0F - strikeBlend) * (1.0F - visual.returnGlideBlend) * 16.0F * Mth.sin(time * 0.09F);
        if (visual.returnGlideBlend > 0.005F && visual.smoothedMove.lengthSqr() > 1.0E-4) {
            directionOrientation(SCRATCH_ROT, visual.smoothedMove, blade.getViewYRot(partialTick));
            IDLE_ROT.slerp(SCRATCH_ROT, visual.returnGlideBlend);
        }

        if (strikeBlend <= 0.005F) {
            TARGET_ROT.set(IDLE_ROT);
        } else {
            strikeOrientation(STRIKE_ROT, blade.getViewYRot(partialTick), blade.getViewXRot(partialTick));
            TARGET_ROT.set(IDLE_ROT).slerp(STRIKE_ROT, strikeBlend);
        }
        TARGET_ROT.rotateY((float) Math.toRadians(visual.spinDeg + idleWobble));
        float followRate = strikeBlend > 0.95F ? 30.0F : 16.0F;
        smoothAndApplyRotation(poses, visual, TARGET_ROT, followRate);
    }

    private static void smoothAndApplyRotation(PoseStack poses, VisualState visual, Quaternionf target, float rate) {
        if (!visual.hasRotation) {
            visual.currentRot.set(target);
            visual.hasRotation = true;
        } else {
            float step = 1.0F - (float) Math.exp(-visual.dt * rate);
            visual.currentRot.slerp(target, step);
        }
        poses.mulPose(visual.currentRot);
    }

    public static void drawAfterimage(PoseStack poses, VertexConsumer vertices, BakedModel glowModel,
                                      float red, float green, float blue, Vec3 look, float time, float alpha) {
        float yRot = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float xRot = (float) Math.toDegrees(Math.atan2(-look.y, look.horizontalDistance()));
        strikePose(poses, yRot, xRot, time * 9.0F);
        swordPose(poses);
        drawQuads(poses, vertices, glowModel, red, green, blue, alpha);
    }

    private static void directionOrientation(Quaternionf out, Vec3 direction, float fallbackYRot) {
        double horiz = direction.horizontalDistance();
        float yRot = horiz > 0.04 ? (float) Math.toDegrees(Math.atan2(-direction.x, direction.z)) : fallbackYRot;
        float xRot = (float) Math.toDegrees(Math.atan2(-direction.y, horiz));
        strikeOrientation(out, yRot, xRot);
    }

    private static void strikeOrientation(Quaternionf out, float yRot, float xRot) {
        // Yaw/pitch quaternion avoids the 180-degree antiparallel singularity of rotationTo when diving straight down.
        out.identity()
                .rotateY((float) Math.toRadians(-yRot))
                .rotateX((float) Math.toRadians(90.0F + xRot));
    }

    private static void strikePose(PoseStack poses, float yRot, float xRot, float spinDeg) {
        strikeOrientation(STRIKE_ROT, yRot, xRot);
        poses.mulPose(STRIKE_ROT);
        poses.mulPose(Axis.YP.rotationDegrees(spinDeg));
    }

    private static void idlePose(Quaternionf out, AstralBladeEntity blade, float time) {
        Vec3 travel = blade.position().subtract(blade.getPosition(0.0F));
        double headingScale = 1.0 / Math.max(travel.horizontalDistance(), 0.12);
        double forwardX = travel.x * headingScale;
        double forwardZ = travel.z * headingScale;
        double lean = Math.tan(0.59F + 0.46F * Mth.sin(time * 0.08F));
        double bank = 0.22F * Mth.sin(time * 0.11F + 0.7F);
        Vec3 tip = new Vec3(forwardX * lean - forwardZ * bank, 1.0,
                forwardZ * lean + forwardX * bank).normalize();
        out.rotationTo(0.0F, 1.0F, 0.0F, (float) tip.x, (float) tip.y, (float) tip.z);
    }

    private static void ritualPose(PoseStack poses, AstralBladeEntity blade, BladeAttunementRecipe.Active ritual,
                                   float partialTick, float time) {
        float rt = ritual.ritualTime(partialTick);
        var altarPos = blade.attunementAltar();
        if (altarPos != null && rt < BladeAttunementRecipe.Active.SETTLE_END) {
            Vec3 tangent = ritual.bladeTangent(altarPos, rt);
            Vec3 flightTip = tangent.scale(0.82).add(0.0, 0.58, 0.0).normalize();
            SCRATCH_ROT.rotationTo(0.0F, 1.0F, 0.0F,
                    (float) flightTip.x, (float) flightTip.y, (float) flightTip.z);
            if (rt > BladeAttunementRecipe.Active.ORBIT_END) {
                float v = (rt - BladeAttunementRecipe.Active.ORBIT_END)
                        / (BladeAttunementRecipe.Active.SETTLE_END - BladeAttunementRecipe.Active.ORBIT_END);
                float vs = v * v * (3.0F - 2.0F * v);
                SCRATCH_ROT.slerp(IDENTITY_ROT, vs);
            }
            poses.mulPose(SCRATCH_ROT);
            poses.mulPose(Axis.YP.rotationDegrees(time * 3.0F));
        } else {
            float w = Math.clamp((rt - BladeAttunementRecipe.Active.SETTLE_END)
                    / (float) (BladeAttunementRecipe.Active.DURATION - BladeAttunementRecipe.Active.SETTLE_END), 0F, 1F);
            poses.mulPose(Axis.YP.rotationDegrees(time * 3.0F + w * w * 240.0F));
        }
    }

    private static void drawSovereignRing(PoseStack poses, MultiBufferSource buffers, float time,
                                          boolean darkTwin, float strikeBlend) {
        poses.pushPose();
        // Position the miniature celestial halo slightly below the blade center (near the hilt/guard).
        poses.translate(0.0F, -0.06F, 0.0F);
        float tilt = darkTwin ? -22.0F : 22.0F;
        poses.mulPose(Axis.XP.rotationDegrees(tilt));
        poses.mulPose(Axis.ZP.rotationDegrees(darkTwin ? 16.0F : -16.0F));
        float rotDeg = (time * (darkTwin ? -5.5F : 5.5F)) % 360.0F;
        poses.mulPose(Axis.YP.rotationDegrees(rotDeg));

        VertexConsumer verts = buffers.getBuffer(STAR_RING);
        var matrix = poses.last().pose();
        int rgb = darkTwin ? DARK_RING_RGB : WHITE_RING_RGB;
        float r = FastColor.ARGB32.red(rgb) / 255.0F;
        float g = FastColor.ARGB32.green(rgb) / 255.0F;
        float b = FastColor.ARGB32.blue(rgb) / 255.0F;
        float alpha = Mth.lerp(strikeBlend, 0.48F, 0.72F);

        int segments = 16;
        float innerR = 0.25F;
        float outerR = 0.285F;
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (i * Math.TAU / segments);
            float a1 = (float) ((i + 1) * Math.TAU / segments);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            verts.addVertex(matrix, c0 * innerR, 0.0F, s0 * innerR).setColor(r, g, b, alpha);
            verts.addVertex(matrix, c0 * outerR, 0.0F, s0 * outerR).setColor(r, g, b, alpha * 0.55F);
            verts.addVertex(matrix, c1 * outerR, 0.0F, s1 * outerR).setColor(r, g, b, alpha * 0.55F);
            verts.addVertex(matrix, c1 * innerR, 0.0F, s1 * innerR).setColor(r, g, b, alpha);
        }
        // Four crisp concave 4-point stars (四角星) orbiting on the cardinal points of the ring.
        float pipDist = 0.272F;
        float outerStarR = 0.064F;
        float coreStarR = 0.036F;
        float cr = darkTwin ? 0.82F : 1.0F;
        float cg = darkTwin ? 0.66F : 0.96F;
        float cb = 1.0F;
        float starAlpha = Math.min(1.0F, alpha * 1.15F);
        for (int i = 0; i < 4; i++) {
            float a = (float) (i * Math.PI * 0.5);
            float cosA = Mth.cos(a);
            float sinA = Mth.sin(a);
            float px = cosA * pipDist;
            float pz = sinA * pipDist;
            // Upright 4-point star facing tangentially + crossed horizontal 4-point star so it stays sharp from every angle.
            drawFourPointStar3D(verts, matrix, px, 0.0F, pz,
                    -sinA, 0.0F, cosA, 0.0F, 1.0F, 0.0F, outerStarR, cr, cg, cb, starAlpha * 0.72F);
            drawFourPointStar3D(verts, matrix, px, 0.0F, pz,
                    -sinA, 0.0F, cosA, 0.0F, 1.0F, 0.0F, coreStarR, 1.0F, 1.0F, 1.0F, starAlpha);
            drawFourPointStar3D(verts, matrix, px, 0.0F, pz,
                    cosA, 0.0F, sinA, -sinA, 0.0F, cosA, outerStarR * 0.92F, cr, cg, cb, starAlpha * 0.65F);
            drawFourPointStar3D(verts, matrix, px, 0.0F, pz,
                    cosA, 0.0F, sinA, -sinA, 0.0F, cosA, coreStarR * 0.92F, 1.0F, 1.0F, 1.0F, starAlpha * 0.92F);
        }
        poses.popPose();
    }

    /** Draws a true concave 4-point star (四角星) decomposed into 4 symmetric kite quads in the (u, v) plane. */
    private static void drawFourPointStar3D(VertexConsumer verts, org.joml.Matrix4f matrix,
                                            float cx, float cy, float cz,
                                            float ux, float uy, float uz,
                                            float vx, float vy, float vz,
                                            float radius, float r, float g, float b, float alpha) {
        float w = radius * 0.21F;
        float tipAlpha = alpha * 0.30F;
        float waistAlpha = alpha * 0.85F;

        float nx = cx + vx * radius, ny = cy + vy * radius, nz = cz + vz * radius;
        float sx = cx - vx * radius, sy = cy - vy * radius, sz = cz - vz * radius;
        float ex = cx + ux * radius, ey = cy + uy * radius, ez = cz + uz * radius;
        float wx = cx - ux * radius, wy = cy - uy * radius, wz = cz - uz * radius;

        float nex = cx + (ux + vx) * w, ney = cy + (uy + vy) * w, nez = cz + (uz + vz) * w;
        float nwx = cx + (-ux + vx) * w, nwy = cy + (-uy + vy) * w, nwz = cz + (-uz + vz) * w;
        float swx = cx + (-ux - vx) * w, swy = cy + (-uy - vy) * w, swz = cz + (-uz - vz) * w;
        float sex = cx + (ux - vx) * w, sey = cy + (uy - vy) * w, sez = cz + (uz - vz) * w;

        // 4 kite quads: center -> left-waist -> sharp needle tip -> right-waist
        putKite(verts, matrix, cx, cy, cz, nwx, nwy, nwz, nx, ny, nz, nex, ney, nez, r, g, b, alpha, waistAlpha, tipAlpha);
        putKite(verts, matrix, cx, cy, cz, nex, ney, nez, ex, ey, ez, sex, sey, sez, r, g, b, alpha, waistAlpha, tipAlpha);
        putKite(verts, matrix, cx, cy, cz, sex, sey, sez, sx, sy, sz, swx, swy, swz, r, g, b, alpha, waistAlpha, tipAlpha);
        putKite(verts, matrix, cx, cy, cz, swx, swy, swz, wx, wy, wz, nwx, nwy, nwz, r, g, b, alpha, waistAlpha, tipAlpha);
    }

    private static void putKite(VertexConsumer verts, org.joml.Matrix4f matrix,
                                float cx, float cy, float cz,
                                float ax, float ay, float az,
                                float tx, float ty, float tz,
                                float bx, float by, float bz,
                                float r, float g, float b, float cA, float wA, float tA) {
        verts.addVertex(matrix, cx, cy, cz).setColor(r, g, b, cA);
        verts.addVertex(matrix, ax, ay, az).setColor(r, g, b, wA);
        verts.addVertex(matrix, tx, ty, tz).setColor(r, g, b, tA);
        verts.addVertex(matrix, bx, by, bz).setColor(r, g, b, wA);
    }

    private static void swordPose(PoseStack poses) {
        // The diagonal sprite points along local +Y after this rotation.
        poses.mulPose(Axis.ZP.rotationDegrees(45.0F));
        poses.scale(0.5F, 0.5F, 0.5F);
        poses.translate(-0.5F, -0.5F, -0.5F);
    }

    private VisualState updateVisualState(AstralBladeEntity blade, boolean targetStriking, float partialTick) {
        VisualState state = stateByBlade.computeIfAbsent(blade, b -> new VisualState(targetStriking ? 1.0F : 0.0F));
        long now = System.nanoTime();
        float dt = state.lastNanos == 0L ? 0.016F : Mth.clamp((now - state.lastNanos) / 1.0E9F, 0.001F, 0.1F);
        state.lastNanos = now;
        state.dt = dt;

        float rate = targetStriking ? 18.0F : 9.0F;
        float step = 1.0F - (float) Math.exp(-dt * rate);
        state.strikeBlend = Mth.lerp(step, state.strikeBlend, targetStriking ? 1.0F : 0.0F);

        Vec3 rawMove = blade.position().subtract(blade.getPosition(0.0F));
        if (rawMove.lengthSqr() > 1.0E-5 && rawMove.lengthSqr() < 16.0) {
            float moveStep = 1.0F - (float) Math.exp(-dt * 18.0F);
            state.smoothedMove = state.smoothedMove.lengthSqr() < 1.0E-5
                    ? rawMove
                    : state.smoothedMove.lerp(rawMove, moveStep);
        } else if (rawMove.lengthSqr() <= 1.0E-5) {
            float decay = (float) Math.exp(-dt * 12.0F);
            state.smoothedMove = state.smoothedMove.scale(decay);
        }

        if (!Minecraft.getInstance().isPaused()) {
            float glideSpin = Mth.lerp(state.returnGlideBlend, 2.4F, 4.6F);
            float spinRateDegPerTick = Mth.lerp(state.strikeBlend, glideSpin, 9.0F);
            state.spinDeg = (state.spinDeg + spinRateDegPerTick * (dt * 20.0F)) % 360.0F;
        }
        return state;
    }

    private boolean isOccluded(AstralBladeEntity blade, VisualState state) {
        var viewer = Minecraft.getInstance().player;
        if (viewer == null || viewer.level() != blade.level()) return false;

        // Sample once per client tick from the active camera position (handles third-person angles accurately)
        // with 2-tick exit hysteresis to prevent 1-tick flickering when grazing a wall face.
        int tick = viewer.tickCount;
        if (state.occlusionTick == tick) return state.occluded;
        state.occlusionTick = tick;

        Vec3 camPos = entityRenderDispatcher.camera.getPosition();
        boolean blocked = viewer.level().clip(new ClipContext(camPos, blade.position(),
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer)).getType() == HitResult.Type.BLOCK;
        if (blocked) {
            state.occluded = true;
            state.clearTicks = 0;
        } else if (state.occluded) {
            if (++state.clearTicks >= 2) {
                state.occluded = false;
                state.clearTicks = 0;
            }
        }
        return state.occluded;
    }

    private static final class VisualState {
        private float strikeBlend;
        private float returnGlideBlend;
        private float recallPresentBlend;
        private float spinDeg;
        private float dt = 0.016F;
        private long lastNanos;
        private Vec3 smoothedMove = Vec3.ZERO;
        private final Quaternionf currentRot = new Quaternionf();
        private boolean hasRotation;
        private int occlusionTick = Integer.MIN_VALUE;
        private boolean occluded;
        private int clearTicks;

        private VisualState(float initialBlend) {
            this.strikeBlend = initialBlend;
        }
    }

    private static void glow(PoseStack poses, MultiBufferSource buffers, BakedModel model, int rgb, float alpha, float scale) {
        poses.pushPose();
        poses.translate(0.5F, 0.5F, 0.5F);
        poses.scale(scale, scale, scale);
        poses.translate(-0.5F, -0.5F, -0.5F);
        draw(poses, buffers, model, GLOW, rgb, alpha);
        poses.popPose();
    }

    private static void draw(PoseStack poses, MultiBufferSource buffers, BakedModel model, RenderType type, int rgb, float alpha) {
        drawQuads(poses, buffers.getBuffer(type), model,
                FastColor.ARGB32.red(rgb) / 255.0F,
                FastColor.ARGB32.green(rgb) / 255.0F,
                FastColor.ARGB32.blue(rgb) / 255.0F,
                alpha);
    }

    private static void drawQuads(PoseStack poses, VertexConsumer vertices, BakedModel model,
                                  float red, float green, float blue, float alpha) {
        QUAD_RANDOM.setSeed(0);
        for (BakedQuad quad : model.getQuads(null, null, QUAD_RANDOM)) {
            vertices.putBulkData(poses.last(), quad, red, green, blue, alpha, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(AstralBladeEntity blade) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
