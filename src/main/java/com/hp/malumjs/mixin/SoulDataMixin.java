package com.hp.malumjs.mixin;

import com.hp.malumjs.MalumEvents;
import com.sammy.malum.core.handlers.SoulDataHandler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SoulDataHandler.class, remap = false)
abstract class SoulDataMixin {
    @Inject(method = "exposeSoul(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("RETURN"))
    private static void malumjs$exposed(LivingEntity entity, CallbackInfo ci) {
        if (!entity.level().isClientSide && MalumEvents.EXPOSE.hasListeners()) {
            MalumEvents.EXPOSE.post(new MalumEvents.Exposed(entity));
        }
    }
}
