package com.fly.astraladdon.client.render;

import com.fly.astraladdon.client.effect.RadiancePrismEffects;
import com.fly.astraladdon.client.event.handler.RadiancePrismInputHandler;
import com.fly.astraladdon.common.entity.RadianceBeamPath;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

public final class RadiancePrismHandAnimation implements IClientItemExtensions {
    public static final RadiancePrismHandAnimation INSTANCE = new RadiancePrismHandAnimation();
    // Exact translation from minecraft:item/generated firstperson display ([1.13, 3.2, 1.13] / 16).
    private static final float ITEM_PIVOT_X = 1.13F / 16F;
    private static final float ITEM_PIVOT_Y = 3.20F / 16F;
    private static final float ITEM_PIVOT_Z = 1.13F / 16F;
    private static final float MIRROR_SCALE = 0.56F;

    private RadiancePrismHandAnimation() {}

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        if (entity.isUsingItem() && entity.getUsedItemHand() == hand) {
            return HumanoidModel.ArmPose.BOW_AND_ARROW;
        }
        return null;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack poseStack, LocalPlayer player, HumanoidArm arm,
                                           ItemStack itemInHand, float partialTick, float equipProcess, float swingProcess) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        boolean mainArm = arm == player.getMainArm();
        float time = player.tickCount + partialTick;
        float idleBob = Mth.sin(time * 0.085F) * 0.008F;

        // Right-click beam channeling state (compact lower-right spin + focus lock pulse).
        float rawChannel = mainArm ? RadiancePrismInputHandler.channelBlend(player, partialTick) : 0F;
        float channel = rawChannel * rawChannel * (3F - 2F * rawChannel);
        boolean usingNow = mainArm && RadiancePrismInputHandler.channeling(player);
        float useAge = usingNow ? player.getTicksUsingItem() + partialTick : 0F;
        float charge = usingNow ? Mth.clamp(useAge / RadianceBeamPath.CHARGE_TICKS, 0F, 1F) : 0F;
        boolean focused = usingNow && RadiancePrismEffects.isFocused(player);

        // Left-click homing-mote shot state (matching compact size + crisp 60-degree hexagonal turn).
        float shotAge = mainArm ? RadiancePrismInputHandler.shotAge(player, partialTick) : RadiancePrismInputHandler.SHOT_ANIM_TICKS;
        float shotArc = 0F;
        float shotFlick = 0F;
        float shotSpin = mainArm ? RadiancePrismInputHandler.shotCount() * 60F : 0F;
        if (mainArm && shotAge >= 0F && shotAge < RadiancePrismInputHandler.SHOT_ANIM_TICKS && channel < 0.65F) {
            float p = shotAge / RadiancePrismInputHandler.SHOT_ANIM_TICKS;
            if (p < 0.28F) {
                float u = p / 0.28F;
                shotArc = 1F - (1F - u) * (1F - u);
            } else {
                float u = (p - 0.28F) / 0.72F;
                shotArc = (1F - u) * (1F - u);
            }
            shotArc *= (1F - channel);
            float easeSpin = 1F - (1F - p) * (1F - p) * (1F - p);
            shotSpin = (RadiancePrismInputHandler.shotCount() - 1 + easeSpin) * 60F;
            shotFlick = shotArc * ((RadiancePrismInputHandler.shotCount() & 1) == 0 ? 1F : -1F);
        }

        // Keep the mirror neatly in the lower-right corner in both attacks so aiming stays unobstructed.
        float x = Mth.lerp(channel, side * 0.56F, side * 0.48F);
        float y = Mth.lerp(channel, -0.52F + idleBob, -0.45F + idleBob * 0.35F) - equipProcess * 0.6F;
        float z = Mth.lerp(channel, -0.82F, -0.84F);

        // Subtle left-click forward pulse (same scale & lower-right zone as right-click).
        x -= side * 0.045F * shotArc;
        y += 0.035F * shotArc;
        z -= 0.040F * shotArc;

        // Crisp focus lock-in recoil pulse when the beam reaches full charge.
        float lockAge = mainArm ? RadiancePrismInputHandler.focusLockAge(player, partialTick) : 100F;
        if (lockAge >= 0F && lockAge < 8F) {
            float lp = lockAge / 8F;
            float kick = Mth.sin(lp * Mth.PI) * (1F - lp);
            z += kick * 0.075F;
            y += kick * 0.015F;
        }

        // Fine resonance tremor while channeling near or at full focus.
        if (usingNow) {
            float energy = focused ? 1F : Mth.clamp((charge - 0.55F) / 0.45F, 0F, 1F);
            if (energy > 0.01F) {
                float tremor = energy * (focused ? 0.0042F : 0.0028F);
                x += Mth.sin(useAge * 2.9F) * tremor;
                y += Mth.cos(useAge * 3.5F) * tremor;
            }
        }

        poseStack.translate(x, y, z);

        // Pivot strictly around the item/generated display translation so spinning has zero orbital wobble.
        float pivotX = side * ITEM_PIVOT_X;
        poseStack.translate(pivotX, ITEM_PIVOT_Y, ITEM_PIVOT_Z);

        float faceBlend = Math.max(channel, shotArc);
        float yawDeg = side * Mth.lerp(faceBlend, 66F, 88F);
        float pitchTilt = -4F * (1F - faceBlend) + 3F * shotFlick;
        poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg));
        poseStack.mulPose(Axis.ZP.rotationDegrees(side * pitchTilt));

        // +25 deg cancels item/generated's built-in 25 deg Z tilt so the hexagon sits level and spins dead-center.
        float channelSpin = mainArm ? RadiancePrismInputHandler.channelSpin(player, partialTick) : 0F;
        float totalSpin = shotSpin + channelSpin;
        poseStack.mulPose(Axis.XP.rotationDegrees(25F + side * totalSpin));

        // Uniform compact mirror scale across idle, left-click, and right-click.
        poseStack.scale(MIRROR_SCALE, MIRROR_SCALE, MIRROR_SCALE);

        poseStack.translate(-pivotX, -ITEM_PIVOT_Y, -ITEM_PIVOT_Z);
        return true;
    }
}
