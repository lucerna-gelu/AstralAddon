package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.item.GuidingStarItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Places a guaranteed Stage-0 Dimmed Star inside a Glow Item Frame mounted on the front face
 * of the End Ship's central purpur mast (2 blocks above the obsidian-lined deck, facing back
 * toward the Elytra treasure room) in every newly generated End Ship.
 *
 * Exact local coordinates in {@code end_city/ship.nbt}:
 * - Elytra marker: {@code (6, 5, 7)}, facing {@code SOUTH} (+Z)
 * - Central mast block: {@code (6, 4, 14)} ({@code purpur_pillar})
 * - Frame air cell: {@code (6, 4, 13)}, offset {@code (0, -1, +6)} from Elytra, facing {@code NORTH} (-Z)
 */
@Mixin(EndCityPieces.EndCityPiece.class)
abstract class EndShipDimmedStarMixin {
    @Inject(method = "handleDataMarker", at = @At("TAIL"))
    private void astraladdon$spawnDimmedStarInEndShip(String name, BlockPos pos, ServerLevelAccessor level,
                                                      RandomSource random, BoundingBox box, CallbackInfo ci) {
        if (!"Elytra".equals(name)) return;
        TemplateStructurePiece self = (TemplateStructurePiece) (Object) this;
        Direction towardMast = self.placeSettings().getRotation().rotate(Direction.SOUTH);
        BlockPos framePos = pos.below().relative(towardMast, 6);
        if (!box.isInside(framePos) || !level.getBlockState(framePos).isAir()) return;
        Direction frameFacing = towardMast.getOpposite();

        GlowItemFrame frame = new GlowItemFrame(level.getLevel(), framePos, frameFacing);
        if (!frame.survives()) return;
        frame.setItem(GuidingStarItem.createStageStack(GuidingStarItem.STAGE_DIM), false);
        level.addFreshEntity(frame);
    }
}
