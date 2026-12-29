package com.fly.astraladdon.common.guidingstar;

import com.fly.astraladdon.common.entity.DimmedStarItemEntity;
import com.fly.astraladdon.common.item.GuidingStarItem;
import hellfirepvp.astralsorcery.common.artifact.ArtifactStability;
import hellfirepvp.astralsorcery.common.component.ArtifactComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.entity.item.ItemEntityArtifact;
import hellfirepvp.astralsorcery.common.focal.FocalPointManager;
import hellfirepvp.astralsorcery.common.focal.node.BasicFocalPointNode;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import hellfirepvp.astralsorcery.common.linking.Linkable;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenNetworkHelper;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenNode;
import hellfirepvp.astralsorcery.common.tile.TileLumenArray;
import hellfirepvp.astralsorcery.common.tile.TileStarlightFocusCrystal;
import hellfirepvp.astralsorcery.common.util.data.ColumnPos;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Domain helpers backing {@code /astraladdon debug guiding_star} commands so command classes stay thin.
 */
public final class GuidingStarDebugHelper {
    private static final int[][] FOCUS_RING_OFFSETS = {
            {15, 0},
            {4, 14},
            {-12, 9},
            {-12, -9},
            {4, -14}
    };

    public enum StabilizeResult {
        DROPPED,
        HELD,
        NONE
    }

    private GuidingStarDebugHelper() {}

    public static StabilizeResult stabilizeNearestOrHeldArtifact(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        AABB box = player.getBoundingBox().inflate(24.0);
        ItemEntityArtifact nearest = level.getEntitiesOfClass(ItemEntityArtifact.class, box,
                        e -> e.isAlive() && e.getArtifactComponent()
                                .map(c -> c.stability() != ArtifactStability.STABLE)
                                .orElse(false))
                .stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(player)))
                .orElse(null);

        if (nearest != null) {
            ArtifactComponent cmp = nearest.getArtifactComponent().orElse(null);
            if (cmp != null) {
                nearest.setArtifactComponent(cmp.changeStability(ArtifactStability.STABLE));
                GuidingStarItem.onArtifactStabilized(level, nearest);
                return StabilizeResult.DROPPED;
            }
        }

        ItemStack held = player.getMainHandItem();
        ArtifactComponent heldCmp = held.get(DataComponentsAS.ARTIFACT);
        if (heldCmp != null && heldCmp.stability() != ArtifactStability.STABLE) {
            held.set(DataComponentsAS.ARTIFACT, heldCmp.changeStability(ArtifactStability.STABLE));
            GuidingStarItem.awakenDimmedStarInInventory(level, player);
            return StabilizeResult.HELD;
        }
        return StabilizeResult.NONE;
    }

    public static int placeLumenRing(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos center = player.blockPosition();
        List<LumenAS.DeferredLumen<?>> lumens = GuidingStarItem.REQUIRED_LUMENS;
        int n = lumens.size();
        double radius = 5.0;

        int placed = 0;
        for (int i = 0; i < n; i++) {
            double ang = (i / (double) n) * Math.PI * 2.0;
            int dx = (int) Math.round(Math.cos(ang) * radius);
            int dz = (int) Math.round(Math.sin(ang) * radius);
            BlockPos pos = center.offset(dx, 0, dz);

            level.setBlock(pos, BlocksAS.LUMEN_ARRAY.get().defaultBlockState(), 3);
            if (level.getBlockEntity(pos) instanceof TileLumenArray array) {
                Lumen lumen = lumens.get(i).get();
                array.getTileData().getLumenHandler()
                        .fill(lumen.stack(TileLumenArray.Data.LUMEN_TANK_CAPACITY), ILumenHandler.Action.EXECUTE);
                LumenNode node = LumenNetworkHelper.getNode(level, pos)
                        .orElseGet(() -> LumenNetworkHelper.createNode(level, pos, pos.getCenter(),
                                LumenNode.ConnectionType.SOURCE).orElse(null));
                if (node != null) {
                    LumenNetworkHelper.setNodeProvidedLumenTypes(level, node, Set.of(lumen));
                }
                array.getTileData().markForUpdate();
                placed++;
            }
        }
        return placed;
    }

    public static int placeFocusRing(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos center = player.blockPosition();

        level.setBlock(center, BlocksAS.MARBLE_CHISELED.get().defaultBlockState(), 3);
        player.teleportTo(level, center.getX() + 0.5, center.getY() + 1.05, center.getZ() + 0.5,
                player.getYRot(), player.getXRot());

        int linked = 0;
        for (int i = 0; i < DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.size(); i++) {
            BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(i).get();
            BlockPos pos = center.offset(FOCUS_RING_OFFSETS[i][0], 1, FOCUS_RING_OFFSETS[i][1]);

            BasicFocalPointNode fpNode = new BasicFocalPointNode(ColumnPos.of(pos), cst);
            FocalPointManager.getInstance().addNewNode(level, fpNode, true);

            level.setBlock(pos, BlocksAS.STARLIGHT_FOCUS_CELESTIAL_CRYSTAL.get().defaultBlockState(), 3);
            if (level.getBlockEntity(pos) instanceof TileStarlightFocusCrystal tile) {
                tile.getTileData().setConstellation(cst);
                tile.getTileData().setCrystalAttributes(CrystalAttributesComponent.defaultEmpty());
                tile.getTileData().markForUpdate();
                tile.getNetworkNode().ifPresent(node -> {
                    node.setConstellation(cst);
                    node.setCrystalProperties(CrystalAttributesComponent.defaultEmpty());
                    node.tryLinkTo(level, center, Linkable.LinkAction.EXECUTE);
                    node.updateLinkStateChange(level, center, true);
                    node.markDirty(level);
                });
                linked++;
            }
        }
        return linked;
    }
}
