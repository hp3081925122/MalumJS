package com.hp.malumjs;

import com.sammy.malum.common.capability.MalumLivingEntityDataCapability;
import com.sammy.malum.common.capability.MalumPlayerDataCapability;
import com.sammy.malum.common.item.spirit.SpiritShardItem;
import com.sammy.malum.common.item.curiosities.weapons.staff.AbstractStaffItem;
import net.minecraft.resources.ResourceLocation;
import com.sammy.malum.registry.common.SpiritTypeRegistry;
import dev.latvian.mods.kubejs.typings.Info;
import com.sammy.malum.core.handlers.SoulDataHandler;
import com.sammy.malum.core.handlers.SpiritHarvestHandler;
import com.sammy.malum.registry.common.AttributeRegistry;
import com.sammy.malum.visual_effects.networked.data.ColorEffectData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class MalumApi {
    private MalumApi() {}

    @Info("用指定法杖沿施法者视线生成一发法术弹，不结算施法冷却和耐久。")
    public static boolean fireBolt(LivingEntity caster, ItemStack stack, String name) {
        server(caster.level());
        if (!(stack.getItem() instanceof AbstractStaffItem staff)) {
            throw new IllegalArgumentException("Expected a Malum staff");
        }
        return SpellBolts.require(ResourceLocation.parse(name).toString())
                .fire(caster, stack, staff.getProjectileSpawnPos(caster, caster.getUsedItemHand(), 0.5f, 0.5f), 0, 0);
    }

    @Info("在服务端播放灵灾特效，颜色取自指定精魂短名。")
    public static boolean effect(Level level, BlockPos pos, String name, String spirit) {
        server(level);
        return MalumEffects.play(level, pos, name, new ColorEffectData(MalumData.spiritType(spirit)));
    }

    @Info("在服务端播放双色特效，主色和副色均为 0xRRGGBB。")
    public static boolean coloredEffect(Level level, BlockPos pos, String name, int primary, int secondary) {
        server(level);
        return MalumEffects.play(level, pos, name, new ColorEffectData(new java.awt.Color(primary), new java.awt.Color(secondary)));
    }

    @Info("按仪式编号和等级创建仪式碎片。")
    public static ItemStack ritualShard(String id, int tier) {
        return PlinthRituals.shard(id, tier);
    }

    private static void server(Level level) {
        if (level.isClientSide) throw new IllegalStateException("Malum mutations require the server");
    }

    @Info("读取玩家当前灵魂护盾值。")
    public static double getSoulWard(Player player) {
        return MalumPlayerDataCapability.getCapability(player).soulWardHandler.soulWard;
    }

    @Info("读取玩家灵魂护盾容量。")
    public static double getMaxSoulWard(Player player) {
        var capacity = player.getAttribute(AttributeRegistry.SOUL_WARD_CAP.get());
        return capacity == null ? 0 : capacity.getValue();
    }

    @Info("在服务端设置护盾并同步，返回限制到容量范围后的值。")
    public static double setSoulWard(Player player, double amount) {
        server(player.level());
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("Invalid soul ward");
        var handler = MalumPlayerDataCapability.getCapability(player).soulWardHandler;
        double next = Math.max(0, Math.min(amount, getMaxSoulWard(player)));
        if (handler.soulWard != next) {
            handler.soulWard = next;
            MalumPlayerDataCapability.syncTrackingAndSelf(player);
        }
        return next;
    }

    @Info("在服务端增减护盾，返回变更后的值。")
    public static double addSoulWard(Player player, double delta) {
        return setSoulWard(player, getSoulWard(player) + delta);
    }

    @Info("在服务端使目标进入灵魂暴露状态。")
    public static void exposeSoul(LivingEntity target) {
        server(target.level());
        SoulDataHandler.exposeSoul(target);
    }

    @Info("读取灵魂暴露剩余刻数。")
    public static float getExposureTicks(LivingEntity target) {
        return MalumLivingEntityDataCapability.getCapability(target).soulData.exposedSoulDuration;
    }

    @Info("读取目标的原始精魂掉落列表。")
    public static List<ItemStack> getSpirits(LivingEntity target) {
        return SpiritHarvestHandler.getSpiritDropsRaw(target);
    }

    @Info("列出已注册的精魂短名，包含原生精魂和脚本精魂。物品注册完成后调用。")
    public static List<String> spiritTypes() {
        return List.copyOf(SpiritTypeRegistry.SPIRITS.keySet());
    }

    @Info("检查精魂短名是否已注册，例如 frost。")
    public static boolean hasSpirit(String name) {
        return SpiritTypeRegistry.SPIRITS.containsKey(name);
    }

    @Info("判断物品是否为原生或脚本注册的精魂。")
    public static boolean isSpirit(ItemStack stack) {
        return stack.getItem() instanceof SpiritShardItem;
    }

    @Info("获取精魂短名，非精魂物品返回空字符串。")
    public static String getSpiritType(ItemStack stack) {
        return stack.getItem() instanceof SpiritShardItem shard ? shard.type.identifier : "";
    }

    @Info("按精魂短名获取主色，返回 0xRRGGBB。")
    public static int getSpiritColor(String name) {
        return MalumData.spiritType(name).getPrimaryColor().getRGB() & 0xFFFFFF;
    }

    @Info("按精魂短名创建物品堆，数量必须大于零。")
    public static ItemStack spirit(String name, int count) {
        if (count <= 0) throw new IllegalArgumentException("Spirit count must be positive");
        return new ItemStack(MalumData.spiritType(name).spiritShard.get(), count);
    }

    @Info("在服务端生成 1 至 256 个精魂，收集者必须与生成位置处于同一世界。")
    public static void spawnSpirit(Level level, Vec3 pos, String name, int count) {
        spawnSpirit(level, pos, name, count, null);
    }

    @Info("在服务端生成 1 至 256 个精魂，收集者必须与生成位置处于同一世界。")
    public static void spawnSpirit(Level level, Vec3 pos, String name, int count, LivingEntity collector) {
        server(level);
        if (count < 1 || count > 256) throw new IllegalArgumentException("Expected 1 to 256 spirits");
        if (collector != null && collector.level() != level) throw new IllegalArgumentException("Collector is in another level");
        // 灵灾关闭精魂动画时会把整组物品逐个生成，预先拆成单件以免数量翻倍。
        var stack = spirit(name, 1);
        List<ItemStack> stacks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) stacks.add(stack.copy());
        SpiritHarvestHandler.createSpiritEntities(level, stacks, pos, collector);
    }
}
