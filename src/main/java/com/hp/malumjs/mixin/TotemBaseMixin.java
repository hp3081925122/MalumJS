package com.hp.malumjs.mixin;

import com.sammy.malum.common.block.curiosities.totem.TotemBaseBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TotemBaseBlockEntity.class, remap = false)
abstract class TotemBaseMixin {
    // 删除注册脚本后旧存档中的图腾仍可能是激活状态。
    @Inject(method = "tick", at = @At("HEAD"))
    private void malumjs$missingRite(CallbackInfo ci) {
        var totem = (TotemBaseBlockEntity) (Object) this;
        if (totem.state == TotemBaseBlockEntity.TotemRiteState.ACTIVE && totem.activeRite == null
                && !totem.getLevel().isClientSide) {
            totem.setState(TotemBaseBlockEntity.TotemRiteState.IDLE);
        }
    }
}
