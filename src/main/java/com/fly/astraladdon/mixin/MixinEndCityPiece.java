package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.item.GuidingStarItem;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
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

@Mixin(EndCityPieces.EndCityPiece.class)
public abstract class MixinEndCityPiece {

    @Inject(method = "handleDataMarker", at = @At("TAIL"))
    private void astraladdon$spawnDimmedStarInEndShip(String name, BlockPos pos, ServerLevelAccessor level,
                                                      RandomSource random, BoundingBox box, CallbackInfo ci) {
        if (!"Elytra".equals(name)) return;
        TemplateStructurePiece self = MiscUtil.cast(this);
        // Mount on the central purpur mast face, offset (0, -1, +6) from the Elytra marker in end_city/ship.nbt.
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
