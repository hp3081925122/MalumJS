package com.hp.malumjs.mixin;

import com.hp.malumjs.MalumEvents;
import com.sammy.malum.common.block.curiosities.spirit_altar.SpiritAltarBlockEntity;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SpiritAltarBlockEntity.class, remap = false)
abstract class SpiritAltarMixin {
    @Unique private ResourceLocation malumjs$active;
    @Unique private MalumEvents.Infusion malumjs$completion;

    @Inject(method = "recalculateRecipes", at = @At("RETURN"))
    private void malumjs$selected(CallbackInfo ci) {
        malumjs$checkRecipe();
    }

    @Unique
    private void malumjs$checkRecipe() {
        var altar = (SpiritAltarBlockEntity) (Object) this;
        if (altar.getLevel() == null || altar.getLevel().isClientSide || malumjs$completion != null) return;
        if (altar.recipe == null) {
            malumjs$active = null;
        } else if (!altar.recipe.getId().equals(malumjs$active)) {
            malumjs$active = altar.recipe.getId();
            if (MalumEvents.START.hasListeners()) MalumEvents.START.post(new MalumEvents.Infusion(altar));
        }
    }

    @Inject(method = "craft", at = @At("HEAD"))
    private void malumjs$capture(CallbackInfo ci) {
        var altar = (SpiritAltarBlockEntity) (Object) this;
        if (altar.getLevel().isClientSide) return;
        if (MalumEvents.COMPLETE.hasListeners() || MalumEvents.START.hasListeners()) {
            malumjs$completion = new MalumEvents.Infusion(altar);
        }
    }

    @Inject(method = "craft", at = @At("RETURN"))
    private void malumjs$completed(CallbackInfo ci) {
        var event = malumjs$completion;
        malumjs$completion = null;
        malumjs$active = null;
        if (event == null) return;
        if (MalumEvents.COMPLETE.hasListeners()) MalumEvents.COMPLETE.post(event);
        // 合成末尾灵灾已经重新选好下一个配方，连续灌注也要触发下一轮开始。
        malumjs$checkRecipe();
    }
}
