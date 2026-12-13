package com.hp.malumjs.mixin;

import com.hp.malumjs.MalumApi;
import com.hp.malumjs.EquipmentHooks;
import com.hp.malumjs.EquipmentHooks.Kind;
import com.hp.malumjs.MalumEvents;
import com.sammy.malum.core.handlers.SoulWardHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SoulWardHandler.class, remap = false)
abstract class SoulWardMixin {
    // 灵灾 1.6.7 的第六号局部变量是饰品调整后的剩余伤害，后续仍由灵灾计算护盾损耗。
    @ModifyVariable(method = "livingHurt", at = @At("STORE"), index = 6)
    private static float malumjs$damage(float remaining, LivingHurtEvent hurt) {
        if (!MalumEvents.DAMAGE.hasListeners() && !EquipmentHooks.active(Kind.WARD_DAMAGE)) return remaining;
        var player = (Player) hurt.getEntity();
        float damage = hurt.getAmount();
        float absorbed = damage - remaining;
        var event = new MalumEvents.WardDamage(player, hurt.getSource(), damage, absorbed);
        EquipmentHooks.ward(Kind.WARD_DAMAGE, event);
        if (MalumEvents.DAMAGE.hasListeners()) MalumEvents.DAMAGE.post(event);
        return event.getAbsorbed() == absorbed ? remaining : damage - event.getAbsorbed();
    }

    @Inject(method = "livingHurt", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/sammy/malum/common/capability/MalumPlayerDataCapability;syncTrackingAndSelf(Lnet/minecraft/world/entity/player/Player;)V"))
    private static void malumjs$broken(LivingHurtEvent hurt, CallbackInfo ci) {
        if ((MalumEvents.BREAK.hasListeners() || EquipmentHooks.active(Kind.WARD_BREAK))
                && hurt.getEntity() instanceof Player player && MalumApi.getSoulWard(player) == 0) {
            var event = new MalumEvents.Ward(player);
            EquipmentHooks.ward(Kind.WARD_BREAK, event);
            if (MalumEvents.BREAK.hasListeners()) MalumEvents.BREAK.post(event);
        }
    }

    @Inject(method = "recoverSoulWard", at = @At("RETURN"))
    private void malumjs$restore(Player player, CallbackInfo ci) {
        if (!player.level().isClientSide && (MalumEvents.RESTORE.hasListeners() || EquipmentHooks.active(Kind.WARD_RESTORE))) {
            var event = new MalumEvents.Ward(player);
            EquipmentHooks.ward(Kind.WARD_RESTORE, event);
            if (MalumEvents.RESTORE.hasListeners()) MalumEvents.RESTORE.post(event);
        }
    }
}
