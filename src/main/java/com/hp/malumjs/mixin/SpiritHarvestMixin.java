package com.hp.malumjs.mixin;

import com.hp.malumjs.MalumEvents;
import com.hp.malumjs.EquipmentHooks;
import com.sammy.malum.core.handlers.SpiritHarvestHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = SpiritHarvestHandler.class, remap = false)
abstract class SpiritHarvestMixin {
    @Inject(method = "spawnSpirits(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("HEAD"), cancellable = true)
    private static void malumjs$unowned(LivingEntity target, CallbackInfo ci) {
        malumjs$check(target, null, ItemStack.EMPTY, ci);
    }

    @Inject(method = "spawnSpirits(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true)
    private static void malumjs$before(LivingEntity target, LivingEntity attacker, ItemStack weapon, CallbackInfo ci) {
        malumjs$check(target, attacker, weapon, ci);
    }

    @Unique
    private static void malumjs$check(LivingEntity target, LivingEntity attacker, ItemStack weapon, CallbackInfo ci) {
        if (!target.level().isClientSide && MalumEvents.BEFORE.hasListeners()
                && MalumEvents.BEFORE.post(new MalumEvents.BeforeHarvest(target, attacker, weapon)).interruptFalse()) {
            ci.cancel();
        }
    }

    @ModifyVariable(method = "spawnSpirits(Ljava/util/List;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("HEAD"), argsOnly = true, index = 0)
    private static List<ItemStack> malumjs$harvest(List<ItemStack> drops, List<ItemStack> original,
                                                   LivingEntity target, LivingEntity attacker) {
        if (target.level().isClientSide || drops.isEmpty() || !MalumEvents.HARVEST.hasListeners()) return drops;
        var event = new MalumEvents.Harvest(target, attacker, original);
        MalumEvents.HARVEST.post(event);
        return event.result(drops);
    }

    @Inject(method = "getSpawnedSpirits", at = @At("RETURN"), cancellable = true)
    private static void malumjs$gear(LivingEntity target, LivingEntity attacker, ItemStack weapon,
                                    CallbackInfoReturnable<List<ItemStack>> cir) {
        if (target.level().isClientSide || !EquipmentHooks.active(EquipmentHooks.Kind.HARVEST)) return;
        var original = cir.getReturnValue();
        if (original.isEmpty()) return;
        var event = new MalumEvents.Harvest(target, attacker, original);
        EquipmentHooks.harvest(event, weapon);
        cir.setReturnValue(event.result(original));
    }

    @Inject(method = "pickupSpirit", at = @At("HEAD"))
    private static void malumjs$collect(LivingEntity collector, ItemStack stack, CallbackInfo ci) {
        if (!collector.level().isClientSide && (MalumEvents.COLLECT.hasListeners() || EquipmentHooks.active(EquipmentHooks.Kind.COLLECT))) {
            var event = new MalumEvents.Collected(collector, stack);
            EquipmentHooks.collected(event);
            if (MalumEvents.COLLECT.hasListeners()) MalumEvents.COLLECT.post(event);
        }
    }
}
