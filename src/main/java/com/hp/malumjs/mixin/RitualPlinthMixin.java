package com.hp.malumjs.mixin;

import com.hp.malumjs.PlinthRituals;
import com.sammy.malum.common.block.curiosities.ritual_plinth.RitualPlinthBlockEntity;
import com.sammy.malum.common.item.spirit.RitualShardItem;
import com.sammy.malum.core.systems.ritual.MalumRitualTier;
import com.sammy.malum.core.systems.ritual.MalumRitualType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RitualPlinthBlockEntity.class, remap = false)
abstract class RitualPlinthMixin implements PlinthRituals.Clock {
    @Unique private static final String MALUMJS_TIME = "malumjs_elapsed";
    @Unique private long malumjs$time;

    @Override
    public long malumjs$elapsed() { return malumjs$time; }

    @Override
    public void malumjs$elapsed(long ticks) { malumjs$time = ticks; }

    // 基座没有调用父类的存档方法，分别匹配开发和发布环境的方法名。
    @Inject(method = {"saveAdditional", "m_183515_"}, at = @At("RETURN"))
    private void malumjs$save(CompoundTag tag, CallbackInfo ci) {
        if (malumjs$time > 0) tag.putLong(MALUMJS_TIME, malumjs$time);
    }

    @Inject(method = {"load", "m_142466_"}, at = @At("RETURN"))
    private void malumjs$load(CompoundTag tag, CallbackInfo ci) {
        var plinth = (RitualPlinthBlockEntity) (Object) this;
        malumjs$time = plinth.ritualType instanceof PlinthRituals.ScriptRitual ? Math.max(0, tag.getLong(MALUMJS_TIME)) : 0;
        if (plinth.ritualType == null && tag.contains("ritualType")) {
            plinth.setupComplete = false;
            plinth.ritualTier = null;
            plinth.spiritAmount = 0;
            plinth.progress = 0;
            plinth.activeDuration = 0;
        }
    }

    @Inject(method = "consume", at = @At("HEAD"), cancellable = true)
    private void malumjs$condition(CallbackInfoReturnable<Boolean> cir) {
        var plinth = (RitualPlinthBlockEntity) (Object) this;
        if (plinth.ritualRecipe != null && plinth.ritualRecipe.ritualType instanceof PlinthRituals.ScriptRitual ritual
                && !plinth.getLevel().isClientSide && !ritual.canBegin(plinth)) cir.setReturnValue(false);
    }

    @Inject(method = "onBreak", at = @At("HEAD"))
    private void malumjs$interrupt(Player player, CallbackInfo ci) {
        var plinth = (RitualPlinthBlockEntity) (Object) this;
        if (!plinth.getLevel().isClientSide && plinth.ritualType instanceof PlinthRituals.ScriptRitual ritual) {
            ritual.interrupted(plinth);
        }
    }

    @Redirect(method = "onBreak", at = @At(value = "INVOKE",
            target = "Lcom/sammy/malum/core/systems/ritual/MalumRitualType;createShardNBT(Lcom/sammy/malum/core/systems/ritual/MalumRitualTier;)Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag malumjs$saveShard(MalumRitualType type, MalumRitualTier tier) {
        var tag = type.createShardNBT(tier);
        if (type instanceof PlinthRituals.ScriptRitual && malumjs$time > 0) tag.putLong(MALUMJS_TIME, malumjs$time);
        return tag;
    }

    @Inject(method = "onUse", cancellable = true, at = @At(value = "INVOKE",
            target = "Lcom/sammy/malum/common/item/spirit/RitualShardItem;getRitualType(Lnet/minecraft/world/item/ItemStack;)Lcom/sammy/malum/core/systems/ritual/MalumRitualType;"))
    private void malumjs$resume(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        var stack = player.getItemInHand(hand);
        if (!stack.hasTag() || ResourceLocation.tryParse(stack.getTag().getString(RitualShardItem.RITUAL_TYPE)) == null) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        var type = RitualShardItem.getRitualType(stack);
        if (type == null || RitualShardItem.getRitualTier(stack) == null) {
            cir.setReturnValue(InteractionResult.FAIL);
            return;
        }
        malumjs$time = type instanceof PlinthRituals.ScriptRitual ? Math.max(0, stack.getTag().getLong(MALUMJS_TIME)) : 0;
    }
}
