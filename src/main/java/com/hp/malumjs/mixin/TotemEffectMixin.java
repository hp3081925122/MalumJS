package com.hp.malumjs.mixin;

import com.hp.malumjs.TotemRites;
import com.sammy.malum.common.block.curiosities.totem.TotemBaseBlockEntity;
import com.sammy.malum.common.spiritrite.TotemicRiteType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TotemicRiteType.class, remap = false)
abstract class TotemEffectMixin {
    @Inject(method = "executeRite", at = @At("HEAD"), cancellable = true)
    private void malumjs$beforeEffect(TotemBaseBlockEntity totem, CallbackInfo ci) {
        if (TotemRites.beforeEffect((TotemicRiteType) (Object) this, totem)) ci.cancel();
    }
}
