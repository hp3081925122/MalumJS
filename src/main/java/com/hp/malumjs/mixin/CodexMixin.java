package com.hp.malumjs.mixin;

import com.hp.malumjs.client.CodexEvent;
import com.sammy.malum.client.screen.codex.screens.AbstractProgressionCodexScreen;
import com.sammy.malum.client.screen.codex.screens.ArcanaProgressionScreen;
import com.sammy.malum.client.screen.codex.screens.VoidProgressionScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {ArcanaProgressionScreen.class, VoidProgressionScreen.class}, remap = false)
abstract class CodexMixin {
    // 灵灾原生事件未传递当前书页，直接使用正在构造的界面，避免递归创建单例。
    @Inject(method = "setupEntries", at = @At("RETURN"))
    private void malumjs$entries(CallbackInfo ci) {
        CodexEvent.populate((AbstractProgressionCodexScreen) (Object) this);
    }
}
