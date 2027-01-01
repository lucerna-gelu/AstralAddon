package com.fly.astraladdon.client.effect;

import com.fly.astraladdon.AstralAddon;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry.NodeKind;
import com.fly.astraladdon.common.guidingstar.GuidingStarGeometry.PathNode;
import com.fly.astraladdon.common.guidingstar.GuidingStarRitual;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import hellfirepvp.astralsorcery.client.render.RenderTypeBuilder;
import hellfirepvp.astralsorcery.client.util.Blending;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

class GuidingStarVoxelRenderer {

    private static final ResourceLocation TEX_MARBLE_RAW = asBlock("marble_raw.png");
    private static final ResourceLocation TEX_MARBLE_BRICKS = asBlock("marble_bricks.png");
    private static final ResourceLocation TEX_MARBLE_ARCH = asBlock("marble_arch.png");
    private static final ResourceLocation TEX_MARBLE_CHISELED = asBlock("marble_chiseled.png");
    private static final ResourceLocation TEX_MARBLE_ENGRAVED = asBlock("marble_engraved.png");
    private static final ResourceLocation TEX_MARBLE_RUNED = asBlock("marble_runed.png");
    private static final ResourceLocation TEX_SOOTY_MARBLE_RAW = asBlock("sooty_marble_raw.png");
    private static final ResourceLocation TEX_PILLAR_MID = asBlock("marble_pillar.png");
    private static final ResourceLocation TEX_PILLAR_BOT = asBlock("marble_pillar_bottom.png");
    private static final ResourceLocation TEX_PILLAR_TOP = asBlock("marble_pillar_top.png");
    private static final ResourceLocation TEX_PILLAR_INNER = asBlock("marble_pillar_inner.png");
    private static final ResourceLocation TEX_PILLAR_UPDOWN = asBlock("marble_pillar_updown.png");
    private static final ResourceLocation TEX_BALUSTRADE_RAIL =
            AstralAddon.key("textures/effect/guiding_star/marble_balustrade_rail.png");
    private static final ResourceLocation TEX_BALUSTRADE_SPINDLE =
            AstralAddon.key("textures/effect/guiding_star/marble_balustrade_spindle.png");
    private static final ResourceLocation TEX_BALUSTRADE_ELBOW =
            AstralAddon.key("textures/effect/guiding_star/marble_balustrade_elbow.png");

    private static final float UV_2PX = 2F / 16F;
    private static final float UV_4PX = 4F / 16F;
    private static final float UV_12PX = 12F / 16F;
    private static final float UV_14PX = 14F / 16F;

    private static final RenderType MARBLE_RAW = solidVoxelType("guiding_marble_raw", TEX_MARBLE_RAW);
    private static final RenderType MARBLE_BRICKS = solidVoxelType("guiding_marble_bricks", TEX_MARBLE_BRICKS);
    private static final RenderType MARBLE_ARCH = solidVoxelType("guiding_marble_arch", TEX_MARBLE_ARCH);
    private static final RenderType MARBLE_CHISELED = solidVoxelType("guiding_marble_chiseled", TEX_MARBLE_CHISELED);
    private static final RenderType MARBLE_ENGRAVED = solidVoxelType("guiding_marble_engraved", TEX_MARBLE_ENGRAVED);
    private static final RenderType MARBLE_RUNED = solidVoxelType("guiding_marble_runed", TEX_MARBLE_RUNED);
    private static final RenderType SOOTY_MARBLE_RAW = solidVoxelType("guiding_sooty_marble_raw", TEX_SOOTY_MARBLE_RAW);
    private static final RenderType PILLAR_MID = solidVoxelType("guiding_pillar_mid", TEX_PILLAR_MID);
    private static final RenderType PILLAR_BOT = solidVoxelType("guiding_pillar_bot", TEX_PILLAR_BOT);
    private static final RenderType PILLAR_TOP = solidVoxelType("guiding_pillar_top", TEX_PILLAR_TOP);
    private static final RenderType PILLAR_INNER = solidVoxelType("guiding_pillar_inner", TEX_PILLAR_INNER);
    private static final RenderType PILLAR_UPDOWN = solidVoxelType("guiding_pillar_updown", TEX_PILLAR_UPDOWN);
    private static final RenderType BALUSTRADE_RAIL = solidVoxelType("guiding_balustrade_rail", TEX_BALUSTRADE_RAIL);
    private static final RenderType BALUSTRADE_SPINDLE = solidVoxelType("guiding_balustrade_spindle", TEX_BALUSTRADE_SPINDLE);
    private static final RenderType BALUSTRADE_ELBOW = solidVoxelType("guiding_balustrade_elbow", TEX_BALUSTRADE_ELBOW);

    static void registerRenderBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(MARBLE_RAW);
        event.registerRenderBuffer(MARBLE_BRICKS);
        event.registerRenderBuffer(MARBLE_ARCH);
        event.registerRenderBuffer(MARBLE_CHISELED);
        event.registerRenderBuffer(MARBLE_ENGRAVED);
        event.registerRenderBuffer(MARBLE_RUNED);
        event.registerRenderBuffer(SOOTY_MARBLE_RAW);
        event.registerRenderBuffer(PILLAR_MID);
        event.registerRenderBuffer(PILLAR_BOT);
        event.registerRenderBuffer(PILLAR_TOP);
        event.registerRenderBuffer(PILLAR_INNER);
        event.registerRenderBuffer(PILLAR_UPDOWN);
        event.registerRenderBuffer(BALUSTRADE_RAIL);
        event.registerRenderBuffer(BALUSTRADE_SPINDLE);
        event.registerRenderBuffer(BALUSTRADE_ELBOW);
    }

    static void renderSolidVoxelArchitecture(MultiBufferSource.BufferSource buffers,
                                             Vec3 camPos, long now, float partial) {
        VoxelBuffers voxelBuffers = new VoxelBuffers(
                buffers.getBuffer(MARBLE_RAW),
                buffers.getBuffer(MARBLE_BRICKS),
                buffers.getBuffer(MARBLE_ARCH),
                buffers.getBuffer(MARBLE_CHISELED),
                buffers.getBuffer(MARBLE_ENGRAVED),
                buffers.getBuffer(MARBLE_RUNED),
                buffers.getBuffer(SOOTY_MARBLE_RAW),
                buffers.getBuffer(PILLAR_MID),
                buffers.getBuffer(PILLAR_BOT),
                buffers.getBuffer(PILLAR_TOP),
                buffers.getBuffer(PILLAR_INNER),
                buffers.getBuffer(PILLAR_UPDOWN),
                buffers.getBuffer(BALUSTRADE_RAIL),
                buffers.getBuffer(BALUSTRADE_SPINDLE),
                buffers.getBuffer(BALUSTRADE_ELBOW)
        );

        for (GuidingStarRitual.ClientSession session : GuidingStarRitual.clientSessions()) {
            float visibility = GuidingStarEffects.sessionVisibility(session, now, partial);
            if (visibility <= 0.02F) continue;

            GuidingStarGeometry geo = session.geometry;
            float blend = GuidingStarEffects.localRealmBlend(partial);
            Vec3 domeCenterWorld = geo.domeCenter();
            int limit = Math.min(session.maxUnlockedNode, geo.nodeCount() - 1);
            for (int i = 0; i <= limit; i++) {
                float tailAndDissolve = GuidingStarEffects.nodeTailAndDissolveAlpha(session, i, now, partial);
                if (tailAndDissolve <= 0.015F) continue;
                float prog = GuidingStarEffects.nodeCondenseProgress(session, i, now, partial);
                if (prog < 0.22F) continue;
                float domeFade = GuidingStarEffects.stairDomeFade(geo.nodes().get(i).center(), domeCenterWorld, blend);
                if (domeFade <= 0.02F) continue;
                float alpha = visibility * GuidingStarEffects.smoothstep(0.22F, 0.72F, prog) * domeFade * tailAndDissolve;
                if (alpha <= 0.015F) continue;
                float dissolve = GuidingStarEffects.nodeDissolveProgress(session, i, now, partial);
                double yOff = GuidingStarEffects.riseOffset(prog, 2.4) - 0.22 * dissolve * dissolve;
                drawNodeVoxels(voxelBuffers, geo, i, camPos, yOff, alpha);
            }

            if (session.courtyardUnlocked) {
                float courtyardElapsed = Math.max(0F, now - session.courtyardUnlockTick + partial);
                drawCourtyardVoxelsStaged(voxelBuffers, geo, camPos, courtyardElapsed, visibility);
            }
        }

        buffers.endBatch(MARBLE_RAW);
        buffers.endBatch(MARBLE_BRICKS);
        buffers.endBatch(MARBLE_ARCH);
        buffers.endBatch(MARBLE_CHISELED);
        buffers.endBatch(MARBLE_ENGRAVED);
        buffers.endBatch(MARBLE_RUNED);
        buffers.endBatch(SOOTY_MARBLE_RAW);
        buffers.endBatch(PILLAR_MID);
        buffers.endBatch(PILLAR_BOT);
        buffers.endBatch(PILLAR_TOP);
        buffers.endBatch(PILLAR_INNER);
        buffers.endBatch(PILLAR_UPDOWN);
        buffers.endBatch(BALUSTRADE_RAIL);
        buffers.endBatch(BALUSTRADE_SPINDLE);
        buffers.endBatch(BALUSTRADE_ELBOW);
    }

    static boolean isStepPillar(GuidingStarGeometry geo, int nodeIdx) {
        if (nodeIdx <= 0 || nodeIdx >= geo.nodeCount() - 1) return false;
        PathNode node = geo.nodes().get(nodeIdx);
        if (node.kind() != NodeKind.STEP || node.stepNumber() % 4 != 0) return false;
        if (geo.nodes().get(nodeIdx - 1).kind() != NodeKind.STEP) return false;
        return geo.nodes().get(nodeIdx + 1).kind() == NodeKind.STEP;
    }

    static boolean isCourtyardPillarPost(int gx, int gz) {
        int ax = Math.abs(gx);
        int az = Math.abs(gz);
        if (ax == 12 && az == 12) return true;
        return (ax == 12 && (az == 0 || az == 4 || az == 8))
                || (az == 12 && (ax == 0 || ax == 4 || ax == 8));
    }

    static void texQuad(VertexConsumer consumer,
                        double ax, double ay, double az,
                        double bx, double by, double bz,
                        double cx, double cy, double cz,
                        double dx, double dy, double dz,
                        float u0, float v0, float u1, float v1, int argb) {
        consumer.addVertex((float) ax, (float) ay, (float) az).setUv(u0, v0).setColor(argb);
        consumer.addVertex((float) bx, (float) by, (float) bz).setUv(u0, v1).setColor(argb);
        consumer.addVertex((float) cx, (float) cy, (float) cz).setUv(u1, v1).setColor(argb);
        consumer.addVertex((float) dx, (float) dy, (float) dz).setUv(u1, v0).setColor(argb);
    }

    private static ResourceLocation asBlock(String name) {
        return ResourceLocation.fromNamespaceAndPath("astralsorcery", "textures/block/" + name);
    }

    private static RenderType solidVoxelType(String name, ResourceLocation texture) {
        return RenderType.create(
                AstralAddon.key(name).toString(),
                DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 16384, false, false,
                RenderTypeBuilder.builder()
                        .shader(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .atlasTexture(texture)
                        .blend(Blending.ALPHA)
                        .build());
    }

    private static void drawNodeVoxels(VoxelBuffers voxelBuffers, GuidingStarGeometry geo, int nodeIdx,
                                       Vec3 camPos, double yOff, float alpha) {
        PathNode node = geo.nodes().get(nodeIdx);
        double topY = node.center().y + yOff;
        double cx = node.center().x;
        double cz = node.center().z;
        Direction dir = node.inDir();
        double fx = dir.getStepX();
        double fz = dir.getStepZ();
        double rx = -fz;
        double rz = fx;
        boolean alongX = dir.getStepX() != 0;

        if (node.kind() == NodeKind.LANDING) {
            drawLandingVoxels(voxelBuffers, geo, node, nodeIdx, camPos, cx, topY, cz, alpha);
            return;
        }

        if (node.kind() == NodeKind.ENTRY) {
            for (int row = -1; row <= 1; row++) {
                double rowX = cx + fx * row;
                double rowZ = cz + fz * row;
                boolean isPillar = row == -1;
                boolean prevIsPillar = row == 0;
                boolean nextStepsUp = row == 1;
                drawStepVoxelRow(voxelBuffers, camPos, rowX, topY, rowZ, dir, rx, rz, alongX, true,
                        isPillar, prevIsPillar, prevIsPillar, false, false, nextStepsUp, nextStepsUp, alpha);
            }
            return;
        }

        boolean isNewel = isStepPillar(geo, nodeIdx);
        boolean prevPillarLeft = false;
        boolean prevPillarRight = false;
        if (nodeIdx > 0) {
            PathNode prev = geo.nodes().get(nodeIdx - 1);
            if (isStepPillar(geo, nodeIdx - 1) && prev.inDir() == dir) {
                prevPillarLeft = true;
                prevPillarRight = true;
            } else if (prev.kind() == NodeKind.LANDING) {
                Direction innerDir = prev.inDir().getOpposite();
                if (-rx == innerDir.getStepX() && -rz == innerDir.getStepZ()) {
                    prevPillarLeft = true;
                }
                if (rx == innerDir.getStepX() && rz == innerDir.getStepZ()) {
                    prevPillarRight = true;
                }
            }
        }
        boolean nextPillarLeft = false;
        boolean nextPillarRight = false;
        boolean nextUpLeft = false;
        boolean nextUpRight = false;
        if (nodeIdx + 1 < geo.nodeCount()) {
            PathNode next = geo.nodes().get(nodeIdx + 1);
            if (next.kind() == NodeKind.STEP && next.inDir() == dir) {
                boolean nextIsPillar = isStepPillar(geo, nodeIdx + 1);
                nextPillarLeft = nextIsPillar;
                nextPillarRight = nextIsPillar;
                nextUpLeft = !nextIsPillar;
                nextUpRight = !nextIsPillar;
            } else if (next.kind() == NodeKind.LANDING) {
                Direction innerDir = next.outDir();
                if (-rx == innerDir.getStepX() && -rz == innerDir.getStepZ()) {
                    nextPillarLeft = true;
                }
                if (rx == innerDir.getStepX() && rz == innerDir.getStepZ()) {
                    nextPillarRight = true;
                }
            }
        } else {
            nextPillarLeft = true;
            nextPillarRight = true;
        }
        drawStepVoxelRow(voxelBuffers, camPos, cx, topY, cz, dir, rx, rz, alongX, false,
                isNewel, prevPillarLeft, prevPillarRight, nextPillarLeft, nextPillarRight, nextUpLeft, nextUpRight, alpha);
    }

    private static void drawLandingVoxels(VoxelBuffers voxelBuffers, GuidingStarGeometry geo, PathNode node, int nodeIdx,
                                          Vec3 camPos, double cx, double topY, double cz, float alpha) {
        Direction openEntry = node.inDir().getOpposite();
        Direction openExit = node.outDir();
        Direction closedA = node.inDir();
        Direction closedB = node.outDir().getOpposite();
        int cornerGx = closedA.getStepX() * 2 + closedB.getStepX() * 2;
        int cornerGz = closedA.getStepZ() * 2 + closedB.getStepZ() * 2;
        int innerGx = openEntry.getStepX() * 2 + openExit.getStepX() * 2;
        int innerGz = openEntry.getStepZ() * 2 + openExit.getStepZ() * 2;
        int exitEndGx = closedA.getStepX() * 2 + openExit.getStepX() * 2;
        int exitEndGz = closedA.getStepZ() * 2 + openExit.getStepZ() * 2;
        int entryEndGx = closedB.getStepX() * 2 + openEntry.getStepX() * 2;
        int entryEndGz = closedB.getStepZ() * 2 + openEntry.getStepZ() * 2;

        boolean prevOuterIsPillar = isStepPillar(geo, nodeIdx - 1);
        boolean nextOuterIsPillar = isStepPillar(geo, nodeIdx + 1);

        for (int gx = -2; gx <= 2; gx++) {
            for (int gz = -2; gz <= 2; gz++) {
                double bx = cx + gx;
                double bz = cz + gz;
                int ring = Math.max(Math.abs(gx), Math.abs(gz));
                VertexConsumer floorTex = ring == 0 ? voxelBuffers.engraved : (ring == 1 ? voxelBuffers.chiseled : voxelBuffers.bricks);
                drawCube(floorTex, camPos, bx, topY - 1.0, bz, 0xF8FCFF, alpha);

                if (gx == innerGx && gz == innerGz) {
                    drawPillarBottom(voxelBuffers, camPos, bx, topY, bz, alpha);
                    drawPillarTop(voxelBuffers, camPos, bx, topY + 1.0, bz, alpha);
                    continue;
                }

                Direction closedSide = null;
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    if (side == openEntry || side == openExit) continue;
                    if ((side.getStepX() != 0 && gx == side.getStepX() * 2)
                            || (side.getStepZ() != 0 && gz == side.getStepZ() * 2)) {
                        closedSide = side;
                        break;
                    }
                }
                if (closedSide != null) {
                    if (gx == cornerGx && gz == cornerGz) {
                        drawPillarBottom(voxelBuffers, camPos, bx, topY, bz, alpha);
                        drawPillarMiddle(voxelBuffers, camPos, bx, topY + 1.0, bz, alpha);
                        drawPillarTop(voxelBuffers, camPos, bx, topY + 2.0, bz, alpha);
                    } else {
                        boolean railAlongX = closedSide.getStepZ() != 0;
                        boolean mortiseNeg = railAlongX
                                ? (gx - 1 == cornerGx && gz == cornerGz)
                                : (gx == cornerGx && gz - 1 == cornerGz);
                        boolean mortisePos = railAlongX
                                ? (gx + 1 == cornerGx && gz == cornerGz)
                                : (gx == cornerGx && gz + 1 == cornerGz);
                        boolean stepUpNeg = false;
                        boolean stepUpPos = false;

                        if (gx == exitEndGx && gz == exitEndGz) {
                            boolean exitIsPos = railAlongX ? openExit.getStepX() > 0 : openExit.getStepZ() > 0;
                            if (nextOuterIsPillar) {
                                if (exitIsPos) {
                                    mortisePos = true;
                                } else {
                                    mortiseNeg = true;
                                }
                            } else {
                                if (exitIsPos) {
                                    stepUpPos = true;
                                } else {
                                    stepUpNeg = true;
                                }
                            }
                        }
                        if (gx == entryEndGx && gz == entryEndGz && prevOuterIsPillar) {
                            boolean entryIsPos = railAlongX ? openEntry.getStepX() > 0 : openEntry.getStepZ() > 0;
                            if (entryIsPos) {
                                mortisePos = true;
                            } else {
                                mortiseNeg = true;
                            }
                        }

                        drawBalustradeBlock(voxelBuffers, camPos, bx, topY, bz, railAlongX,
                                mortiseNeg, mortisePos, false, false, stepUpNeg, stepUpPos, alpha);
                    }
                }
            }
        }
    }

    private static void drawStepVoxelRow(VoxelBuffers voxelBuffers, Vec3 camPos,
                                         double cx, double topY, double cz,
                                         Direction dir, double rx, double rz, boolean alongX, boolean isEntry,
                                         boolean isNewel,
                                         boolean prevPillarLeft, boolean prevPillarRight,
                                         boolean nextPillarLeft, boolean nextPillarRight,
                                         boolean nextUpLeft, boolean nextUpRight, float alpha) {
        // Small vertical bias on entry slabs avoids z-fighting against level terrain.
        double entryLift = isEntry ? 0.004 : 0.0;
        for (int side : new int[]{-1, 1}) {
            double bx = cx + rx * side;
            double bz = cz + rz * side;
            if (!isEntry) {
                drawHalfSlab(voxelBuffers.bricks, camPos, bx, topY - 1.0, bz, 0xF4F8FF, alpha, true);
            }
            drawHalfSlab(voxelBuffers.bricks, camPos, bx, topY - 0.5 + entryLift, bz, 0xF9FCFF, alpha, false);
        }
        if (!isEntry) {
            drawHalfSlab(voxelBuffers.bricks, camPos, cx, topY - 1.0, cz, 0xF4F8FF, alpha, true);
        }
        drawBoxPixelUV(voxelBuffers.raw, camPos, cx - 0.5, topY - 0.5 + entryLift, cz - 0.5, cx + 0.5, topY - 0.125, cz + 0.5,
                0F, 0F, 1F, 1F, 0F, 10F / 16F, 1F, 1F, 0xEAF4FF, alpha);

        boolean dirIsPos = alongX ? dir.getStepX() > 0 : dir.getStepZ() > 0;
        for (int side : new int[]{-2, 2}) {
            boolean isLeft = side < 0;
            boolean prevIsPillar = isLeft ? prevPillarLeft : prevPillarRight;
            boolean nextIsPillar = isLeft ? nextPillarLeft : nextPillarRight;
            boolean nextStepsUp = isLeft ? nextUpLeft : nextUpRight;

            boolean mortiseNeg = dirIsPos ? prevIsPillar : nextIsPillar;
            boolean mortisePos = dirIsPos ? nextIsPillar : prevIsPillar;
            boolean plinthMortiseNeg = dirIsPos && prevIsPillar;
            boolean plinthMortisePos = !dirIsPos && prevIsPillar;
            boolean stepUpNeg = !dirIsPos && nextStepsUp;
            boolean stepUpPos = dirIsPos && nextStepsUp;

            double bx = cx + rx * side;
            double bz = cz + rz * side;
            if (isEntry) {
                drawHalfSlab(voxelBuffers.bricks, camPos, bx, topY - 0.5 + entryLift, bz, 0xF6FAFF, alpha, true);
            } else {
                drawCube(isNewel ? voxelBuffers.chiseled : voxelBuffers.bricks, camPos, bx, topY - 1.0, bz, 0xF6FAFF, alpha);
            }
            if (isNewel) {
                drawPillarBottom(voxelBuffers, camPos, bx, topY, bz, alpha);
                drawPillarTop(voxelBuffers, camPos, bx, topY + 1.0, bz, alpha);
            } else {
                drawBalustradeBlock(voxelBuffers, camPos, bx, topY, bz, alongX,
                        mortiseNeg, mortisePos, plinthMortiseNeg, plinthMortisePos, stepUpNeg, stepUpPos, alpha);
            }
        }
    }

    private static void drawCourtyardVoxelsStaged(VoxelBuffers voxelBuffers, GuidingStarGeometry geo,
                                                  Vec3 camPos, float courtyardElapsed, float visibility) {
        Vec3 center = geo.courtyardCenter();
        Vec3 arch = geo.archCenter();
        Direction face = geo.courtyardFacing();
        double fx = face.getStepX();
        double fz = face.getStepZ();
        double rx = -fz;
        double rz = fx;
        double summitY = geo.summitY();

        float wave1 = GuidingStarEffects.waveProgress(courtyardElapsed, 0F, 22F);
        if (wave1 >= 0.22F) {
            float alpha1 = visibility * GuidingStarEffects.smoothstep(0.22F, 0.72F, wave1);
            double y1 = summitY + GuidingStarEffects.riseOffset(wave1, 3.0);
            for (int side : new int[]{-2, 2}) {
                double px = arch.x + rx * side;
                double pz = arch.z + rz * side;
                drawMarbleRuned(voxelBuffers, camPos, px, y1, pz, 0xFFFFFF, alpha1);
                drawPillarBottom(voxelBuffers, camPos, px, y1 + 1.0, pz, alpha1);
                drawPillarMiddle(voxelBuffers, camPos, px, y1 + 2.0, pz, alpha1);
                drawPillarMiddle(voxelBuffers, camPos, px, y1 + 3.0, pz, alpha1);
                drawPillarTop(voxelBuffers, camPos, px, y1 + 4.0, pz, alpha1);
                drawCube(voxelBuffers.engraved, camPos, px, y1 + 5.0, pz, 0xFFFFFF, alpha1);
            }
            for (int side = -1; side <= 1; side++) {
                double lx = arch.x + rx * side;
                double lz = arch.z + rz * side;
                drawMarbleArch(voxelBuffers, camPos, lx, y1 + 5.0, lz, 0xFFFFFF, alpha1);
                if (side == 0) {
                    drawCube(voxelBuffers.chiseled, camPos, lx, y1 + 6.0, lz, 0xFFFFFF, alpha1);
                } else {
                    drawHalfSlab(voxelBuffers.bricks, camPos, lx, y1 + 6.0, lz, 0xF9FCFF, alpha1, true);
                }
            }
        }

        for (int gx = -12; gx <= 12; gx++) {
            for (int gz = -12; gz <= 12; gz++) {
                double bx = center.x + gx;
                double bz = center.z + gz;
                double distFromArch = Math.hypot(bx - arch.x, bz - arch.z);
                float tileWave = GuidingStarEffects.waveProgress(courtyardElapsed, 10F + (float) (distFromArch * 1.15), 18F);
                if (tileWave < 0.22F) continue;
                float tileAlpha = visibility * GuidingStarEffects.smoothstep(0.22F, 0.72F, tileWave);
                double tileY = summitY + GuidingStarEffects.riseOffset(tileWave, 2.8);

                int ax = Math.abs(gx);
                int az = Math.abs(gz);
                int ring = Math.max(ax, az);
                if (ring == 12) {
                    drawMarbleArch(voxelBuffers, camPos, bx, tileY - 1.0, bz, 0xF7FBFF, tileAlpha);
                    continue;
                }
                VertexConsumer tileTex;
                int tileTint = 0xF7FBFF;
                if (ring == 11) {
                    tileTex = voxelBuffers.bricks;
                } else if (ring == 10) {
                    if (ax == 10 && az == 10 || gx == 0 || gz == 0) {
                        tileTex = voxelBuffers.chiseled;
                    } else {
                        tileTex = voxelBuffers.sootyRaw;
                        tileTint = 0xFFFFFF;
                    }
                } else if (ring == 4) {
                    if (ax == 4 && az == 4) {
                        tileTex = voxelBuffers.engraved;
                    } else if (gx == 0 || gz == 0) {
                        tileTex = voxelBuffers.chiseled;
                    } else {
                        tileTex = voxelBuffers.sootyRaw;
                        tileTint = 0xFFFFFF;
                    }
                } else if (ring == 3 || ring == 0) {
                    tileTex = voxelBuffers.engraved;
                } else if ((ax == 9 && az == 3) || (ax == 3 && az == 9) || (ax == 7 && az == 7)) {
                    tileTex = voxelBuffers.engraved;
                } else if (gx == 0 || gz == 0) {
                    tileTex = voxelBuffers.chiseled;
                } else {
                    tileTex = voxelBuffers.raw;
                }
                drawCube(tileTex, camPos, bx, tileY - 1.0, bz, tileTint, tileAlpha);
            }
        }

        Direction entranceSide = face.getOpposite();
        for (int gx = -12; gx <= 12; gx++) {
            for (int gz = -12; gz <= 12; gz++) {
                if (Math.abs(gx) != 12 && Math.abs(gz) != 12) continue;
                double bx = center.x + gx;
                double bz = center.z + gz;
                boolean onEntrance = (entranceSide.getStepX() != 0 && gx == entranceSide.getStepX() * 12)
                        || (entranceSide.getStepZ() != 0 && gz == entranceSide.getStepZ() * 12);
                if (onEntrance) {
                    int sideCoord = (int) Math.round((bx - arch.x) * rx + (bz - arch.z) * rz);
                    if (Math.abs(sideCoord) <= 2) continue;
                }

                double dist = Math.hypot(bx - arch.x, bz - arch.z);
                float wave3 = GuidingStarEffects.waveProgress(courtyardElapsed, 26F + (float) (dist * 0.80), 18F);
                if (wave3 < 0.22F) continue;
                float alpha3 = visibility * GuidingStarEffects.smoothstep(0.22F, 0.72F, wave3);
                double y3 = summitY + GuidingStarEffects.riseOffset(wave3, 2.5);

                if (isCourtyardPillarPost(gx, gz)) {
                    drawPillarBottom(voxelBuffers, camPos, bx, y3, bz, alpha3);
                    drawPillarTop(voxelBuffers, camPos, bx, y3 + 1.0, bz, alpha3);
                } else {
                    boolean railAlongX = Math.abs(gz) == 12;
                    boolean mortiseNeg = railAlongX
                            ? isCourtyardPillarOrArchColumn(gx - 1, gz, center, arch, entranceSide, rx, rz)
                            : isCourtyardPillarOrArchColumn(gx, gz - 1, center, arch, entranceSide, rx, rz);
                    boolean mortisePos = railAlongX
                            ? isCourtyardPillarOrArchColumn(gx + 1, gz, center, arch, entranceSide, rx, rz)
                            : isCourtyardPillarOrArchColumn(gx, gz + 1, center, arch, entranceSide, rx, rz);
                    drawBalustradeBlock(voxelBuffers, camPos, bx, y3, bz, railAlongX,
                            mortiseNeg, mortisePos, false, false, false, false, alpha3);
                }
            }
        }

        for (int k = 0; k < GuidingStarGeometry.PILLAR_COUNT; k++) {
            float wave4 = GuidingStarEffects.waveProgress(courtyardElapsed, 42F + k * 2.2F, 20F);
            if (wave4 < 0.22F) continue;
            float alpha4 = visibility * GuidingStarEffects.smoothstep(0.22F, 0.72F, wave4);
            Vec3 pillarBase = geo.pillarBase(k);
            double py = summitY + GuidingStarEffects.riseOffset(wave4, 3.2);
            drawMarbleRuned(voxelBuffers, camPos, pillarBase.x, py, pillarBase.z, 0xFFFFFF, alpha4);
            drawPillarBottom(voxelBuffers, camPos, pillarBase.x, py + 1.0, pillarBase.z, alpha4);
            drawPillarMiddle(voxelBuffers, camPos, pillarBase.x, py + 2.0, pillarBase.z, alpha4);
            drawPillarMiddle(voxelBuffers, camPos, pillarBase.x, py + 3.0, pillarBase.z, alpha4);
            drawPillarMiddle(voxelBuffers, camPos, pillarBase.x, py + 4.0, pillarBase.z, alpha4);
            drawPillarTop(voxelBuffers, camPos, pillarBase.x, py + 5.0, pillarBase.z, alpha4);
            drawCube(voxelBuffers.engraved, camPos, pillarBase.x, py + 6.0, pillarBase.z, 0xFFFFFF, alpha4);
        }
    }

    private static boolean isCourtyardPillarOrArchColumn(int gx, int gz, Vec3 center, Vec3 arch,
                                                         Direction entranceSide, double rx, double rz) {
        if (isCourtyardPillarPost(gx, gz)) return true;
        boolean onEntrance = (entranceSide.getStepX() != 0 && gx == entranceSide.getStepX() * 12)
                || (entranceSide.getStepZ() != 0 && gz == entranceSide.getStepZ() * 12);
        if (!onEntrance) return false;
        int sideCoord = (int) Math.round(((center.x + gx) - arch.x) * rx + ((center.z + gz) - arch.z) * rz);
        return Math.abs(sideCoord) == 2;
    }

    private static void drawBalustradeBlock(VoxelBuffers voxelBuffers, Vec3 camPos, double cx, double y0, double cz,
                                            boolean alongX, boolean mortiseNeg, boolean mortisePos,
                                            boolean plinthMortiseNeg, boolean plinthMortisePos,
                                            boolean stepUpNeg, boolean stepUpPos, float alpha) {
        double px = 1.0 / 16.0;
        double extNeg = mortiseNeg ? 2.0 * px : 0.0;
        double extPos = mortisePos ? 2.0 * px : 0.0;
        double plinthExtNeg = plinthMortiseNeg ? 2.0 * px : 0.0;
        double plinthExtPos = plinthMortisePos ? 2.0 * px : 0.0;

        drawRailOrientedBox(voxelBuffers.balustradeRail, camPos, cx, y0, cz, alongX,
                -0.5 - plinthExtNeg, 0.5 + plinthExtPos, 0.0, 4.0 * px, 5.0 * px,
                4F / 16F, 12F / 16F, 12F / 16F, 1.0F, alpha);

        double railStart = stepUpNeg ? -4.0 * px : (-0.5 - extNeg);
        double railEnd = stepUpPos ? 4.0 * px : (0.5 + extPos);
        drawRailOrientedBox(voxelBuffers.balustradeRail, camPos, cx, y0, cz, alongX,
                railStart, railEnd, 12.0 * px, 1.0, 4.0 * px,
                4F / 16F, 12F / 16F, 0.0F, 4F / 16F, alpha);

        drawRailOrientedBox(voxelBuffers.balustradeSpindle, camPos, cx, y0, cz, alongX,
                -0.5 - extNeg, 0.5 + extPos, 7.0 * px, 9.0 * px, 1.0 * px,
                7F / 16F, 9F / 16F, 7F / 16F, 9F / 16F, alpha);

        for (double off : new double[]{-4.0 * px, 4.0 * px}) {
            double sx = alongX ? cx + off : cx;
            double sz = alongX ? cz : cz + off;
            drawBoxPixelUV(voxelBuffers.balustradeSpindle, camPos,
                    sx - 2.0 * px, y0 + 4.0 * px, sz - 2.0 * px,
                    sx + 2.0 * px, y0 + 12.0 * px, sz + 2.0 * px,
                    6F / 16F, 6F / 16F, 10F / 16F, 10F / 16F,
                    6F / 16F, 4F / 16F, 10F / 16F, 12F / 16F, 0xFAFDFF, alpha);
        }

        if (stepUpPos) {
            drawMiteredElbow(voxelBuffers.balustradeElbow, camPos, cx, y0, cz, alongX, true, alpha);
        }
        if (stepUpNeg) {
            drawMiteredElbow(voxelBuffers.balustradeElbow, camPos, cx, y0, cz, alongX, false, alpha);
        }
    }

    private static void drawMiteredElbow(VertexConsumer consumer, Vec3 camPos, double cx, double baseY, double cz,
                                         boolean alongX, boolean climbPositive, float alpha) {
        if (alpha <= 0.01F) return;
        double px = 1.0 / 16.0;
        double l0 = climbPositive ? 4.0 * px : -0.5;
        double l1 = climbPositive ? 0.5 : -4.0 * px;
        double halfThick = 4.0 * px;

        double x0 = alongX ? cx + l0 : cx - halfThick;
        double x1 = alongX ? cx + l1 : cx + halfThick;
        double z0 = alongX ? cz - halfThick : cz + l0;
        double z1 = alongX ? cz + halfThick : cz + l1;
        double ax0 = x0 - camPos.x;
        double ax1 = x1 - camPos.x;
        double ay0 = baseY + 12.0 * px - camPos.y;
        double ay1 = baseY + 24.0 * px - camPos.y;
        double az0 = z0 - camPos.z;
        double az1 = z1 - camPos.z;

        int cTop = GuidingStarEffects.color(0xFAFDFF, alpha);
        int cBot = GuidingStarEffects.shadeColor(0xF6FAFF, 0.72F, alpha);
        int cNS = GuidingStarEffects.shadeColor(0xF8FCFF, 0.92F, alpha);
        int cEW = GuidingStarEffects.shadeColor(0xF8FCFF, 0.86F, alpha);

        float suDown = 0F;
        float suUp = 4F / 16F;
        float sv0 = 0F;
        float sv1 = 12F / 16F;
        float fu0 = 8F / 16F;
        float fu1 = 1F;
        float cu0 = 0F;
        float cu1 = 8F / 16F;
        float cvDown = climbPositive ? 12F / 16F : 1F;
        float cvUp = climbPositive ? 1F : 12F / 16F;

        if (alongX) {
            float suAtX0 = climbPositive ? suDown : suUp;
            float suAtX1 = climbPositive ? suUp : suDown;
            consumer.addVertex((float) ax0, (float) ay1, (float) az0).setUv(cu0, cvDown).setColor(cTop);
            consumer.addVertex((float) ax0, (float) ay1, (float) az1).setUv(cu1, cvDown).setColor(cTop);
            consumer.addVertex((float) ax1, (float) ay1, (float) az1).setUv(cu1, cvUp).setColor(cTop);
            consumer.addVertex((float) ax1, (float) ay1, (float) az0).setUv(cu0, cvUp).setColor(cTop);

            consumer.addVertex((float) ax0, (float) ay0, (float) az0).setUv(cu0, cvDown).setColor(cBot);
            consumer.addVertex((float) ax1, (float) ay0, (float) az0).setUv(cu0, cvUp).setColor(cBot);
            consumer.addVertex((float) ax1, (float) ay0, (float) az1).setUv(cu1, cvUp).setColor(cBot);
            consumer.addVertex((float) ax0, (float) ay0, (float) az1).setUv(cu1, cvDown).setColor(cBot);

            texQuad(consumer, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, suAtX1, sv0, suAtX0, sv1, cNS);
            texQuad(consumer, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, suAtX0, sv0, suAtX1, sv1, cNS);
            texQuad(consumer, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, fu0, sv0, fu1, sv1, cEW);
            texQuad(consumer, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, fu0, sv0, fu1, sv1, cEW);
        } else {
            float suAtZ0 = climbPositive ? suDown : suUp;
            float suAtZ1 = climbPositive ? suUp : suDown;
            consumer.addVertex((float) ax0, (float) ay1, (float) az0).setUv(cu0, cvDown).setColor(cTop);
            consumer.addVertex((float) ax0, (float) ay1, (float) az1).setUv(cu0, cvUp).setColor(cTop);
            consumer.addVertex((float) ax1, (float) ay1, (float) az1).setUv(cu1, cvUp).setColor(cTop);
            consumer.addVertex((float) ax1, (float) ay1, (float) az0).setUv(cu1, cvDown).setColor(cTop);

            consumer.addVertex((float) ax0, (float) ay0, (float) az0).setUv(cu0, cvDown).setColor(cBot);
            consumer.addVertex((float) ax1, (float) ay0, (float) az0).setUv(cu1, cvDown).setColor(cBot);
            consumer.addVertex((float) ax1, (float) ay0, (float) az1).setUv(cu1, cvUp).setColor(cBot);
            consumer.addVertex((float) ax0, (float) ay0, (float) az1).setUv(cu0, cvUp).setColor(cBot);

            texQuad(consumer, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, fu0, sv0, fu1, sv1, cNS);
            texQuad(consumer, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, fu0, sv0, fu1, sv1, cNS);
            texQuad(consumer, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, suAtZ0, sv0, suAtZ1, sv1, cEW);
            texQuad(consumer, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, suAtZ1, sv0, suAtZ0, sv1, cEW);
        }
    }

    private static void drawRailOrientedBox(VertexConsumer consumer, Vec3 camPos, double cx, double baseY, double cz,
                                            boolean alongX, double l0, double l1, double y0, double y1, double halfThick,
                                            float topV0, float topV1, float sideV0, float sideV1, float alpha) {
        if (alpha <= 0.01F) return;
        double x0 = alongX ? cx + l0 : cx - halfThick;
        double x1 = alongX ? cx + l1 : cx + halfThick;
        double z0 = alongX ? cz - halfThick : cz + l0;
        double z1 = alongX ? cz + halfThick : cz + l1;
        double ax0 = x0 - camPos.x;
        double ax1 = x1 - camPos.x;
        double ay0 = baseY + y0 - camPos.y;
        double ay1 = baseY + y1 - camPos.y;
        double az0 = z0 - camPos.z;
        double az1 = z1 - camPos.z;

        float lenUv = (float) Math.max(0.0625, l1 - l0);
        float thickUv = (float) Math.max(0.0625, halfThick * 2.0);
        int cTop = GuidingStarEffects.color(0xFAFDFF, alpha);
        int cBot = GuidingStarEffects.shadeColor(0xF6FAFF, 0.72F, alpha);
        int cNS = GuidingStarEffects.shadeColor(0xF8FCFF, 0.92F, alpha);
        int cEW = GuidingStarEffects.shadeColor(0xF8FCFF, 0.86F, alpha);

        if (alongX) {
            texQuad(consumer, ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, 0F, topV0, lenUv, topV1, cTop);
            texQuad(consumer, ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, 0F, topV0, lenUv, topV1, cBot);
            texQuad(consumer, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, 0F, sideV0, lenUv, sideV1, cNS);
            texQuad(consumer, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, 0F, sideV0, lenUv, sideV1, cNS);
            texQuad(consumer, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, 0F, sideV0, thickUv, sideV1, cEW);
            texQuad(consumer, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, 0F, sideV0, thickUv, sideV1, cEW);
        } else {
            texQuad(consumer, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, ax0, ay1, az0, 0F, topV0, lenUv, topV1, cTop);
            texQuad(consumer, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, ax0, ay0, az0, 0F, topV0, lenUv, topV1, cBot);
            texQuad(consumer, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, 0F, sideV0, thickUv, sideV1, cNS);
            texQuad(consumer, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, 0F, sideV0, thickUv, sideV1, cNS);
            texQuad(consumer, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, 0F, sideV0, lenUv, sideV1, cEW);
            texQuad(consumer, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, 0F, sideV0, lenUv, sideV1, cEW);
        }
    }

    private static void drawPillarMiddle(VoxelBuffers voxelBuffers, Vec3 camPos, double cx, double y0, double cz, float alpha) {
        double half = 6.0 / 16.0;
        drawPillarElement(voxelBuffers.pillarMid, voxelBuffers.pillarInner, voxelBuffers.pillarInner, camPos,
                cx - half, y0, cz - half, cx + half, y0 + 1.0, cz + half,
                UV_2PX, 0F, UV_14PX, 1F, UV_2PX, UV_2PX, UV_14PX, UV_14PX, alpha);
    }

    private static void drawPillarBottom(VoxelBuffers voxelBuffers, Vec3 camPos, double cx, double y0, double cz, float alpha) {
        double half = 6.0 / 16.0;
        drawPillarElement(voxelBuffers.pillarBot, voxelBuffers.pillarInner, voxelBuffers.pillarUpdown, camPos,
                cx - 0.5, y0, cz - 0.5, cx + 0.5, y0 + 0.25, cz + 0.5,
                0F, UV_12PX, 1F, 1F, 0F, 0F, 1F, 1F, alpha);
        drawPillarElement(voxelBuffers.pillarBot, voxelBuffers.pillarInner, voxelBuffers.pillarInner, camPos,
                cx - half, y0 + 0.25, cz - half, cx + half, y0 + 1.0, cz + half,
                UV_2PX, 0F, UV_14PX, UV_12PX, UV_2PX, UV_2PX, UV_14PX, UV_14PX, alpha);
    }

    private static void drawPillarTop(VoxelBuffers voxelBuffers, Vec3 camPos, double cx, double y0, double cz, float alpha) {
        double half = 6.0 / 16.0;
        drawPillarElement(voxelBuffers.pillarTop, voxelBuffers.pillarInner, voxelBuffers.pillarInner, camPos,
                cx - half, y0, cz - half, cx + half, y0 + 0.75, cz + half,
                UV_2PX, UV_4PX, UV_14PX, 1F, UV_2PX, UV_2PX, UV_14PX, UV_14PX, alpha);
        drawPillarElement(voxelBuffers.pillarTop, voxelBuffers.pillarUpdown, voxelBuffers.pillarInner, camPos,
                cx - 0.5, y0 + 0.75, cz - 0.5, cx + 0.5, y0 + 1.0, cz + 0.5,
                0F, 0F, 1F, UV_4PX, 0F, 0F, 1F, 1F, alpha);
    }

    private static void drawPillarElement(VertexConsumer sideConsumer, VertexConsumer topConsumer, VertexConsumer botConsumer,
                                          Vec3 camPos, double x0, double y0, double z0, double x1, double y1, double z1,
                                          float su0, float sv0, float su1, float sv1,
                                          float eu0, float ev0, float eu1, float ev1, float alpha) {
        double ax0 = x0 - camPos.x;
        double ax1 = x1 - camPos.x;
        double ay0 = y0 - camPos.y;
        double ay1 = y1 - camPos.y;
        double az0 = z0 - camPos.z;
        double az1 = z1 - camPos.z;
        int cTop = GuidingStarEffects.color(0xFAFDFF, alpha);
        int cBot = GuidingStarEffects.shadeColor(0xF6FAFF, 0.72F, alpha);
        int cNS = GuidingStarEffects.shadeColor(0xF8FCFF, 0.92F, alpha);
        int cEW = GuidingStarEffects.shadeColor(0xF8FCFF, 0.86F, alpha);

        texQuad(topConsumer, ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, eu0, ev0, eu1, ev1, cTop);
        texQuad(botConsumer, ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, eu0, ev0, eu1, ev1, cBot);
        texQuad(sideConsumer, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, su0, sv0, su1, sv1, cNS);
        texQuad(sideConsumer, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, su0, sv0, su1, sv1, cNS);
        texQuad(sideConsumer, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, su0, sv0, su1, sv1, cEW);
        texQuad(sideConsumer, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, su0, sv0, su1, sv1, cEW);
    }

    private static void drawCube(VertexConsumer consumer, Vec3 camPos, double cx, double y0, double cz, int rgb, float alpha) {
        drawBoxPixelUV(consumer, camPos, cx - 0.5, y0, cz - 0.5, cx + 0.5, y0 + 1.0, cz + 0.5,
                0F, 0F, 1F, 1F, 0F, 0F, 1F, 1F, rgb, alpha);
    }

    private static void drawMarbleRuned(VoxelBuffers voxelBuffers, Vec3 camPos, double cx, double y0, double cz, int rgb, float alpha) {
        drawBottomTopCube(voxelBuffers.raw, voxelBuffers.runed, camPos, cx, y0, cz, rgb, alpha);
    }

    private static void drawMarbleArch(VoxelBuffers voxelBuffers, Vec3 camPos, double cx, double y0, double cz, int rgb, float alpha) {
        drawBottomTopCube(voxelBuffers.raw, voxelBuffers.arch, camPos, cx, y0, cz, rgb, alpha);
    }

    private static void drawBottomTopCube(VertexConsumer endConsumer, VertexConsumer sideConsumer,
                                          Vec3 camPos, double cx, double y0, double cz, int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        double ax0 = cx - 0.5 - camPos.x;
        double ax1 = cx + 0.5 - camPos.x;
        double ay0 = y0 - camPos.y;
        double ay1 = y0 + 1.0 - camPos.y;
        double az0 = cz - 0.5 - camPos.z;
        double az1 = cz + 0.5 - camPos.z;
        int cTop = GuidingStarEffects.color(rgb, alpha);
        int cNS = GuidingStarEffects.shadeColor(rgb, 0.92F, alpha);
        int cEW = GuidingStarEffects.shadeColor(rgb, 0.86F, alpha);
        int cBot = GuidingStarEffects.shadeColor(rgb, 0.72F, alpha);

        texQuad(endConsumer, ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, 0F, 0F, 1F, 1F, cTop);
        texQuad(endConsumer, ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, 0F, 0F, 1F, 1F, cBot);
        texQuad(sideConsumer, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, 0F, 0F, 1F, 1F, cNS);
        texQuad(sideConsumer, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, 0F, 0F, 1F, 1F, cNS);
        texQuad(sideConsumer, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, 0F, 0F, 1F, 1F, cEW);
        texQuad(sideConsumer, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, 0F, 0F, 1F, 1F, cEW);
    }

    private static void drawHalfSlab(VertexConsumer consumer, Vec3 camPos, double cx, double y0, double cz,
                                     int rgb, float alpha, boolean bottomHalf) {
        float sv0 = bottomHalf ? 0.5F : 0.0F;
        float sv1 = bottomHalf ? 1.0F : 0.5F;
        drawBoxPixelUV(consumer, camPos, cx - 0.5, y0, cz - 0.5, cx + 0.5, y0 + 0.5, cz + 0.5,
                0F, 0F, 1F, 1F, 0F, sv0, 1F, sv1, rgb, alpha);
    }

    private static void drawBoxPixelUV(VertexConsumer consumer, Vec3 camPos,
                                       double x0, double y0, double z0, double x1, double y1, double z1,
                                       float tu0, float tv0, float tu1, float tv1,
                                       float su0, float sv0, float su1, float sv1,
                                       int rgb, float alpha) {
        if (alpha <= 0.01F) return;
        double ax0 = x0 - camPos.x;
        double ax1 = x1 - camPos.x;
        double ay0 = y0 - camPos.y;
        double ay1 = y1 - camPos.y;
        double az0 = z0 - camPos.z;
        double az1 = z1 - camPos.z;
        int cTop = GuidingStarEffects.color(rgb, alpha);
        int cNS = GuidingStarEffects.shadeColor(rgb, 0.92F, alpha);
        int cEW = GuidingStarEffects.shadeColor(rgb, 0.86F, alpha);
        int cBot = GuidingStarEffects.shadeColor(rgb, 0.72F, alpha);

        texQuad(consumer, ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, tu0, tv0, tu1, tv1, cTop);
        texQuad(consumer, ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, ax0, ay0, az1, tu0, tv0, tu1, tv1, cBot);
        texQuad(consumer, ax1, ay1, az0, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, su0, sv0, su1, sv1, cNS);
        texQuad(consumer, ax0, ay1, az1, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, su0, sv0, su1, sv1, cNS);
        texQuad(consumer, ax0, ay1, az0, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, su0, sv0, su1, sv1, cEW);
        texQuad(consumer, ax1, ay1, az1, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, su0, sv0, su1, sv1, cEW);
    }

    private record VoxelBuffers(
            VertexConsumer raw,
            VertexConsumer bricks,
            VertexConsumer arch,
            VertexConsumer chiseled,
            VertexConsumer engraved,
            VertexConsumer runed,
            VertexConsumer sootyRaw,
            VertexConsumer pillarMid,
            VertexConsumer pillarBot,
            VertexConsumer pillarTop,
            VertexConsumer pillarInner,
            VertexConsumer pillarUpdown,
            VertexConsumer balustradeRail,
            VertexConsumer balustradeSpindle,
            VertexConsumer balustradeElbow) {}
}
