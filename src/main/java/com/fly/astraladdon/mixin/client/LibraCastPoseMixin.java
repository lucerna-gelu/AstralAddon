package com.fly.astraladdon.mixin.client;

import com.fly.astraladdon.client.render.LibraItemRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies the Evoker-style dual-arm raised spellcasting pose in third-person whenever a player
 * casts or channels Libra (automatically synced to PlayerModel sleeves via super.setupAnim).
 */
@Mixin(HumanoidModel.class)
abstract class LibraCastPoseMixin<T extends LivingEntity> {
    @Unique
    private static final float ASTRALADDON$EVOKER_ARM_Z = 2.3561945F; // 135 degrees outward & upward

    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void astraladdon$applyLibraEvokerPose(T entity, float limbSwing, float limbSwingAmount,
                                                  float ageInTicks, float netHeadYaw, float headPitch,
                                                  CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        float blend = LibraItemRenderer.evokerCastPoseBlend(player);
        if (blend <= 0.001F) return;

        float waveWeight = LibraItemRenderer.evokerCastWaveWeight(player);
        float wave = Mth.cos(ageInTicks * 0.55F) * 0.20F * waveWeight;
        float targetX = -0.10F * (1F - waveWeight) + wave;
        this.rightArm.xRot = Mth.lerp(blend, this.rightArm.xRot, targetX);
        this.leftArm.xRot = Mth.lerp(blend, this.leftArm.xRot, targetX);
        this.rightArm.yRot = Mth.lerp(blend, this.rightArm.yRot, 0.0F);
        this.leftArm.yRot = Mth.lerp(blend, this.leftArm.yRot, 0.0F);
        this.rightArm.zRot = Mth.lerp(blend, this.rightArm.zRot, ASTRALADDON$EVOKER_ARM_Z);
        this.leftArm.zRot = Mth.lerp(blend, this.leftArm.zRot, -ASTRALADDON$EVOKER_ARM_Z);
    }
}
