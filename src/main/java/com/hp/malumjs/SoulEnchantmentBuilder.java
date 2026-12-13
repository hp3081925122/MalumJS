package com.hp.malumjs;

import com.sammy.malum.registry.common.item.EnchantmentRegistry;
import dev.latvian.mods.kubejs.misc.EnchantmentBuilder;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;

import java.util.function.Consumer;

import static com.hp.malumjs.EquipmentHooks.Kind.*;

public final class SoulEnchantmentBuilder extends EnchantmentBuilder {
    final EquipmentHooks hooks = new EquipmentHooks(false);
    private String family = "soul_hunter";

    public SoulEnchantmentBuilder(ResourceLocation id) {
        super(id);
        slots(new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND});
    }

    @Info("选择灵灾附魔类别，可用 soul_hunter、scythe、staff 或 magic。")
    public SoulEnchantmentBuilder malumCategory(String name) {
        family = name;
        return this;
    }

    @Override
    public SoulEnchantmentBuilder category(EnchantmentCategory value) {
        family = null;
        super.category(value);
        return this;
    }

    @Info("直接命中、回旋镰刀或灵灾法术弹命中时触发，enchantmentLevel 为实际附魔等级。")
    public SoulEnchantmentBuilder onAttack(Consumer<EquipmentHooks.Context> fn) {
        hooks.addEnchantment(ATTACK, fn);
        return this;
    }

    @Info("直接击杀、回旋镰刀或灵灾法术弹击杀时触发。")
    public SoulEnchantmentBuilder onKill(Consumer<EquipmentHooks.Context> fn) {
        hooks.addEnchantment(KILL, fn);
        return this;
    }

    @Info("灵灾计算出非空精魂掉落后触发，使用 event 修改本次收割。")
    public SoulEnchantmentBuilder onSpiritHarvest(Consumer<EquipmentHooks.Context> fn) {
        hooks.addEnchantment(HARVEST, fn);
        return this;
    }

    @Override
    public Enchantment createObject() {
        // 等到注册阶段再引用灵灾附魔，避免在启动脚本执行时初始化上游注册表。
        if (family == null) return super.createObject();
        category = switch (family) {
            case "soul_hunter" -> EnchantmentRegistry.SOUL_SHATTER_CAPABLE_WEAPON;
            case "scythe" -> EnchantmentRegistry.SCYTHE_ONLY;
            case "staff" -> EnchantmentRegistry.STAFF_ONLY;
            case "magic" -> EnchantmentRegistry.MAGIC_CAPABLE_WEAPON;
            default -> throw new IllegalArgumentException("Unknown Malum enchantment category: " + family);
        };
        return super.createObject();
    }
}
