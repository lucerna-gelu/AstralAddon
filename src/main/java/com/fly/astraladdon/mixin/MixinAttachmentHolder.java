package com.fly.astraladdon.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = AttachmentHolder.class, remap = false)
public abstract class MixinAttachmentHolder {

    @ModifyVariable(method = "deserializeAttachments", at = @At("HEAD"), argsOnly = true)
    private CompoundTag astraladdon$moveOldProtection(CompoundTag attachments) {
        if (!attachments.contains("astraladdon:stellar_mana", Tag.TAG_COMPOUND)) {
            return attachments;
        }
        CompoundTag old = attachments.getCompound("astraladdon:stellar_mana");
        if (!old.contains("shield", Tag.TAG_ANY_NUMERIC) && !old.contains("veil_until", Tag.TAG_ANY_NUMERIC)) {
            return attachments;
        }
        CompoundTag migrated = attachments.copy();
        if (!migrated.contains("astraladdon:star_shield") && old.getFloat("shield") > 0F) {
            migrated.put("astraladdon:star_shield", FloatTag.valueOf(old.getFloat("shield")));
        }
        if (!migrated.contains("astraladdon:astral_veil") && old.getLong("veil_until") > 0L) {
            migrated.put("astraladdon:astral_veil", LongTag.valueOf(old.getLong("veil_until")));
        }
        return migrated;
    }
}
