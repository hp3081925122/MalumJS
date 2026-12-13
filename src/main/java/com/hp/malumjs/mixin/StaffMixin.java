package com.hp.malumjs.mixin;

import com.hp.malumjs.StaffBuilder;
import com.sammy.malum.common.item.curiosities.weapons.staff.AbstractStaffItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(value = AbstractStaffItem.class, remap = false)
abstract class StaffMixin {
    // 在服务端通过蓄力与魔法伤害判定后，仅首发之前允许取消。
    @Inject(method = {"releaseUsing", "m_5551_"}, cancellable = true, locals = LocalCapture.CAPTURE_FAILHARD,
            at = @At(value = "INVOKE", target = "Lcom/sammy/malum/common/item/curiosities/weapons/staff/AbstractStaffItem;fireProjectile(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/InteractionHand;FI)V"))
    private void malumjs$before(ItemStack stack, Level level, LivingEntity caster, int remaining, CallbackInfo ci,
                                float charge, int count, InteractionHand hand, float damage, int index) {
        if (index == 0 && !new StaffBuilder.Cast(caster, stack, hand, charge, damage, count).allowed()) ci.cancel();
    }

    @Inject(method = {"releaseUsing", "m_5551_"}, locals = LocalCapture.CAPTURE_FAILHARD,
            at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = "Lcom/sammy/malum/common/item/curiosities/weapons/staff/AbstractStaffItem;fireProjectile(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/InteractionHand;FI)V"))
    private void malumjs$after(ItemStack stack, Level level, LivingEntity caster, int remaining, CallbackInfo ci,
                               float charge, int count, InteractionHand hand, float damage, int index) {
        if (index == count - 1) new StaffBuilder.Cast(caster, stack, hand, charge, damage, count).complete();
    }
}
