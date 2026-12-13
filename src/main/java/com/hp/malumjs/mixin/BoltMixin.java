package com.hp.malumjs.mixin;

import com.hp.malumjs.SpellBolts;
import com.sammy.malum.common.entity.bolt.AbstractBoltProjectileEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AbstractBoltProjectileEntity.class, remap = false)
abstract class BoltMixin {
    @Inject(method = {"tick", "m_8119_"}, at = @At("TAIL"))
    private void malumjs$flight(CallbackInfo ci) {
        SpellBolts.flight((AbstractBoltProjectileEntity) (Object) this);
    }

    @Inject(method = {"onHitEntity", "m_5790_"}, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/sammy/malum/common/entity/bolt/AbstractBoltProjectileEntity;onDealDamage(Lnet/minecraft/world/entity/LivingEntity;)V"))
    private void malumjs$entity(EntityHitResult result, CallbackInfo ci) {
        SpellBolts.dispatch((AbstractBoltProjectileEntity) (Object) this, result);
    }

    @Inject(method = {"onHitBlock", "m_8060_"}, at = @At("TAIL"))
    private void malumjs$block(BlockHitResult result, CallbackInfo ci) {
        SpellBolts.dispatch((AbstractBoltProjectileEntity) (Object) this, result);
    }
}
