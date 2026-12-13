package com.hp.malumjs.mixin;

import com.sammy.malum.common.block.curiosities.mana_mote.SpiritMoteBlock;
import com.sammy.malum.common.block.curiosities.totem.TotemPoleBlock;
import com.sammy.malum.core.systems.spirit.SpiritTypeProperty;
import com.sammy.malum.registry.common.SpiritTypeRegistry;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {TotemPoleBlock.class, SpiritMoteBlock.class}, remap = false)
abstract class SpiritPropertyMixin {
    @Shadow(remap = false) @Final @Mutable public static SpiritTypeProperty SPIRIT_TYPE;

    // 兼容方块类在精魂注册之前已被其他模组初始化的情况。
    @Inject(method = {"createBlockStateDefinition", "m_7926_"}, at = @At("HEAD"), remap = false)
    private void malumjs$bindProperty(CallbackInfo ci) {
        if (SPIRIT_TYPE != SpiritTypeRegistry.SPIRIT_TYPE_PROPERTY) {
            SPIRIT_TYPE = SpiritTypeRegistry.SPIRIT_TYPE_PROPERTY;
        }
    }
}
