package com.hp.malumjs.mixin;

import com.hp.malumjs.MalumEvents;
import com.sammy.malum.core.handlers.EsotericReapingHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = EsotericReapingHandler.class, remap = false)
abstract class ReapingMixin {
    @ModifyVariable(method = "onDeath", at = @At("STORE"), ordinal = 0)
    private static ItemStack malumjs$reap(ItemStack stack, LivingDeathEvent death) {
        var target = death.getEntity();
        if (target.level().isClientSide || !MalumEvents.REAP.hasListeners()) return stack;
        var attacker = death.getSource().getEntity() instanceof LivingEntity living ? living : target.getLastHurtByMob();
        var event = new MalumEvents.Reaped(target, attacker, stack);
        MalumEvents.REAP.post(event);
        return event.getItem().isEmpty() ? stack : event.getItem();
    }
}
