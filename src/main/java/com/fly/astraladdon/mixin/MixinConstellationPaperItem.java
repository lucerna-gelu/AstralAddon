package com.fly.astraladdon.mixin;

import com.fly.astraladdon.common.guidingstar.Sovereign;
import hellfirepvp.astralsorcery.common.item.ConstellationPaperItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ConstellationPaperItem.class, remap = false)
public abstract class MixinConstellationPaperItem extends Item {

    private MixinConstellationPaperItem(Properties properties) {
        super(properties);
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void astraladdon$channel(Level level, Player player, InteractionHand hand,
                                     CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack paper = player.getItemInHand(hand);
        if (player.isUsingItem() || !Sovereign.crowned(player) || Sovereign.paper(paper) == null) return;
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            Sovereign.beginSummon(serverPlayer, paper);
        }
        cir.setReturnValue(InteractionResultHolder.consume(paper));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity holder) {
        return 32;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity holder, int remaining) {
        // releaseUsing runs before stopUsingItem; re-enter the paper preview on a short click.
        if (remaining > 0 && holder instanceof ServerPlayer serverPlayer) {
            Sovereign.cancelSummonWhisper(serverPlayer);
        }
        if (level.isClientSide && remaining > 0 && holder instanceof Player player
                && player.isUsingItem() && player.getItemInHand(player.getUsedItemHand()) == stack) {
            stack.use(level, player, player.getUsedItemHand());
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity holder) {
        if (holder instanceof ServerPlayer player) {
            Sovereign.summon(player, stack);
        }
        return stack;
    }
}
