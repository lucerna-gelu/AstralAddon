package com.fly.astraladdon.common.command;

import com.fly.astraladdon.common.entity.DimmedStarItemEntity;
import com.fly.astraladdon.common.item.GuidingStarItem;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import hellfirepvp.astralsorcery.AstralSorcery;
import hellfirepvp.astralsorcery.common.artifact.ArtifactStability;
import hellfirepvp.astralsorcery.common.artifact.ArtifactType;
import hellfirepvp.astralsorcery.common.component.ArtifactComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.entity.item.ItemEntityArtifact;
import hellfirepvp.astralsorcery.common.focal.FocalPointManager;
import hellfirepvp.astralsorcery.common.focal.node.BasicFocalPointNode;
import hellfirepvp.astralsorcery.common.item.ArtifactItem;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.linking.Linkable;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenNetworkHelper;
import hellfirepvp.astralsorcery.common.lumen.transfer.LumenNode;
import hellfirepvp.astralsorcery.common.tile.TileLumenArray;
import hellfirepvp.astralsorcery.common.tile.TileStarlightFocusCrystal;
import hellfirepvp.astralsorcery.common.util.data.ColumnPos;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Unified debug helpers under {@code /astraladdon debug guiding_star ...}:
 * <ul>
 *   <li>{@code stable_artifact <type>} — grants a stable Astral Sorcery Artifact.</li>
 *   <li>{@code stabilize_artifact} — forces the nearest dropped Artifact (or held Artifact) into
 *       {@link ArtifactStability#STABLE} and triggers Stage-0 → Stage-1 Dimmed Star awakening.</li>
 *   <li>{@code lumen_ring} — places 14 pre-filled (4000 mB) Lumen Arrays in a ring around you.</li>
 *   <li>{@code focus_ring} — places a central marble pedestal + 5 linked Bright Constellation Focus Crystals.</li>
 * </ul>
 */
public final class CommandGuidingStar {
    private static final List<String> TYPES = List.of(
            "axiomatic", "sidereal", "luminous", "chronal", "astriform", "spectral");

    private CommandGuidingStar() {}

    public static LiteralArgumentBuilder<CommandSourceStack> debug() {
        return Commands.literal("guiding_star")
                .then(stableArtifactSub())
                .then(stabilizeArtifactSub())
                .then(lumenRingSub())
                .then(focusRingSub());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> stableArtifactSub() {
        return Commands.literal("stable_artifact")
                .then(Commands.argument("type", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(TYPES, builder))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            String raw = StringArgumentType.getString(ctx, "type");
                            ResourceLocation id = raw.contains(":")
                                    ? ResourceLocation.parse(raw)
                                    : AstralSorcery.key(raw);
                            ArtifactType type = RegistriesAS.REGISTRY_ARTIFACT_TYPES.get(id);
                            if (type == null) {
                                ctx.getSource().sendFailure(Component.literal("Unknown artifact type: " + id));
                                return 0;
                            }
                            ItemStack stack = ArtifactItem.create(type);
                            ArtifactComponent cmp = stack.get(DataComponentsAS.ARTIFACT);
                            if (cmp != null) {
                                stack.set(DataComponentsAS.ARTIFACT, cmp.changeStability(ArtifactStability.STABLE));
                            }
                            if (!player.getInventory().add(stack)) {
                                player.drop(stack, false);
                            }
                            ctx.getSource().sendSuccess(() -> stack.getHoverName(), false);
                            return 1;
                        }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> stabilizeArtifactSub() {
        return Commands.literal("stabilize_artifact").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            ServerLevel level = player.serverLevel();

            // 1. Prefer nearest dropped unstable Artifact within 24 blocks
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
                    ctx.getSource().sendSuccess(() -> Component.literal("Stabilized nearby dropped Artifact."), true);
                    return 1;
                }
            }

            // 2. Fallback: stabilize an unstable Artifact held in main hand
            ItemStack held = player.getMainHandItem();
            ArtifactComponent heldCmp = held.get(DataComponentsAS.ARTIFACT);
            if (heldCmp != null && heldCmp.stability() != ArtifactStability.STABLE) {
                held.set(DataComponentsAS.ARTIFACT, heldCmp.changeStability(ArtifactStability.STABLE));
                GuidingStarItem.awakenDimmedStarInInventory(level, player);
                ctx.getSource().sendSuccess(() -> Component.literal("Stabilized held Artifact."), true);
                return 1;
            }

            ctx.getSource().sendFailure(Component.literal(
                    "No unstable Artifact found nearby (24 blocks) or in main hand."));
            return 0;
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> lumenRingSub() {
        return Commands.literal("lumen_ring").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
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

            int finalPlaced = placed;
            ctx.getSource().sendSuccess(() -> Component.literal(
                    "Placed " + finalPlaced + " pre-filled Lumen Arrays (4000 mB each) in a ring around you."), true);
            return placed;
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> focusRingSub() {
        int[][] offsets = {
                {15, 0},
                {4, 14},
                {-12, 9},
                {-12, -9},
                {4, -14}
        };
        return Commands.literal("focus_ring").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            ServerLevel level = player.serverLevel();
            BlockPos center = player.blockPosition();

            level.setBlock(center, BlocksAS.MARBLE_CHISELED.get().defaultBlockState(), 3);
            player.teleportTo(level, center.getX() + 0.5, center.getY() + 1.05, center.getZ() + 0.5,
                    player.getYRot(), player.getXRot());

            int linked = 0;
            for (int i = 0; i < DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.size(); i++) {
                BaseConstellation cst = DimmedStarItemEntity.BRIGHT_CONSTELLATIONS.get(i).get();
                BlockPos pos = center.offset(offsets[i][0], 1, offsets[i][1]);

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

            int finalLinked = linked;
            ctx.getSource().sendSuccess(() -> Component.literal(
                    "Placed 5 Bright Constellation Focus Crystals (" + finalLinked
                            + " linked) aimed at the central marble pedestal. Use /time set 18000 if daytime."), true);
            return linked;
        });
    }
}
