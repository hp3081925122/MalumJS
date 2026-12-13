package com.hp.malumjs;

import dev.latvian.mods.kubejs.typings.Info;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.sammy.malum.common.item.curiosities.curios.AbstractMalumCurioItem.MalumTrinketType;
import com.sammy.malum.common.item.curiosities.curios.MalumCurioItem;
import com.sammy.malum.common.item.curiosities.curios.runes.AbstractRuneCurioItem;
import com.sammy.malum.common.item.curiosities.weapons.scythe.MalumScytheItem;
import dev.latvian.mods.kubejs.item.ItemBuilder;
import dev.latvian.mods.kubejs.item.custom.HandheldItemBuilder;
import dev.latvian.mods.kubejs.registry.RegistryInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.Locale;
import java.util.function.Consumer;

import static com.hp.malumjs.EquipmentHooks.Kind.*;

public final class EquipmentBuilders {
    static void register() {
        RegistryInfo.ITEM.addType("malum:staff", StaffBuilder.class, StaffBuilder::new);
        RegistryInfo.ITEM.addType("malum:scythe", Scythe.class, Scythe::new);
        for (String slot : new String[]{"rune", "ring", "necklace", "belt", "brooch", "charm"}) {
            RegistryInfo.ITEM.addType("malum:" + slot, Curio.class, id -> new Curio(id, slot));
        }
    }

    static void attributes(ItemBuilder builder, Multimap<Attribute, AttributeModifier> map) {
        builder.attributes.forEach((key, modifier) -> {
            Attribute attribute = RegistryInfo.ATTRIBUTE.getValue(key);
            if (attribute != null) map.put(attribute, modifier);
        });
    }

    public static final class Scythe extends HandheldItemBuilder {
        private final EquipmentHooks hooks = new EquipmentHooks(false);
        private int skillCooldown;

        @Info("潜行右键触发镰刀技能，冷却单位为游戏刻。普通右键保留原有附魔行为。")
        public Scythe sneakSkill(int ticks, Consumer<EquipmentHooks.Context> fn) {
            if (ticks < 1) throw new IllegalArgumentException("Skill cooldown must be positive");
            skillCooldown = ticks;
            hooks.add(SKILL, fn);
            return this;
        }

        public Scythe(ResourceLocation id) {
            super(id, 3, -3.2f);
            tag(ResourceLocation.parse("malum:scythe"));
            tag(ResourceLocation.parse("malum:magic_capable_weapon"));
        }

        @Info("设置非负的额外精魂收益。")
        public Scythe spiritBonus(int count) {
            if (count < 0) throw new IllegalArgumentException("Spirit bonus must be non-negative");
            modifyAttribute(ResourceLocation.parse("malum:spirit_spoils"), id + "/spirit_bonus",
                    count, AttributeModifier.Operation.ADDITION);
            return this;
        }

        @Info("攻击目标时触发。")
        public Scythe onAttack(Consumer<EquipmentHooks.Context> fn) { hooks.add(ATTACK, fn); return this; }
        @Info("击杀目标时触发。")
        public Scythe onKill(Consumer<EquipmentHooks.Context> fn) { hooks.add(KILL, fn); return this; }
        @Info("收割精魂时触发。")
        public Scythe onSpiritHarvest(Consumer<EquipmentHooks.Context> fn) { hooks.add(HARVEST, fn); return this; }

        @Override
        public Item createObject() {
            if (maxDamage > 0) toolTier.setUses(maxDamage);
            return new ScriptScythe(this);
        }
    }

    public static final class ScriptScythe extends MalumScytheItem {
        final Scythe builder;

        ScriptScythe(Scythe builder) {
            // 灵灾构造函数自行加上材料伤害、基础伤害和攻速偏移。
            super(builder.toolTier, builder.attackDamageBaseline - 3, builder.speedBaseline + 3.2f,
                    builder.createItemProperties());
            this.builder = builder;
        }

        @Override
        public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            var original = super.getDefaultAttributeModifiers(slot);
            if (slot != EquipmentSlot.MAINHAND || builder == null || builder.attributes.isEmpty()) return original;
            var modifiers = ArrayListMultimap.create(original);
            attributes(builder, modifiers);
            return modifiers;
        }

        EquipmentHooks hooks() { return builder.hooks; }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (builder.skillCooldown == 0 || !player.isShiftKeyDown()) return super.use(level, player, hand);
            var stack = player.getItemInHand(hand);
            if (!level.isClientSide && !player.getCooldowns().isOnCooldown(this)) {
                player.getCooldowns().addCooldown(this, builder.skillCooldown);
                builder.hooks.skill(player, stack);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
    }

    public static final class Curio extends ItemBuilder {
        private final EquipmentHooks hooks = new EquipmentHooks(true);
        private final String slot;
        private String spirit = "arcane";
        private MalumTrinketType sound;
        private int interval;

        public Curio(ResourceLocation id, String slot) {
            super(id);
            this.slot = slot;
            unstackable();
            tag(ResourceLocation.parse("curios:" + slot));
            sound = slot.equals("belt") ? MalumTrinketType.CLOTH : MalumTrinketType.METALLIC;
        }

        @Info("为符文指定精魂短名，仅适用于符文。")
        public Curio spirit(String type) {
            if (!slot.equals("rune")) throw new IllegalArgumentException("Only runes have a spirit type");
            spirit = type;
            return this;
        }

        @Info("设置饰品佩戴音效类型，符文使用固定音效。")
        public Curio equipSound(String type) {
            if (slot.equals("rune")) throw new IllegalArgumentException("Runes use the Malum rune sound");
            sound = MalumTrinketType.valueOf(type.toUpperCase(Locale.ROOT));
            return this;
        }

        @Info("佩戴时触发。")
        public Curio onEquip(Consumer<EquipmentHooks.Context> fn) { hooks.add(EQUIP, fn); return this; }
        @Info("卸下时触发。")
        public Curio onUnequip(Consumer<EquipmentHooks.Context> fn) { hooks.add(UNEQUIP, fn); return this; }
        @Info("攻击目标时触发。")
        public Curio onAttack(Consumer<EquipmentHooks.Context> fn) { hooks.add(ATTACK, fn); return this; }
        @Info("受到伤害时触发。")
        public Curio onHurt(Consumer<EquipmentHooks.Context> fn) { hooks.add(HURT, fn); return this; }
        @Info("击杀目标时触发。")
        public Curio onKill(Consumer<EquipmentHooks.Context> fn) { hooks.add(KILL, fn); return this; }
        @Info("收割精魂时触发。")
        public Curio onSpiritHarvest(Consumer<EquipmentHooks.Context> fn) { hooks.add(HARVEST, fn); return this; }
        @Info("收集精魂时触发。")
        public Curio onSpiritCollected(Consumer<EquipmentHooks.Context> fn) { hooks.add(COLLECT, fn); return this; }
        @Info("灵魂护盾受损时触发。")
        public Curio onSoulWardDamage(Consumer<EquipmentHooks.Context> fn) { hooks.add(WARD_DAMAGE, fn); return this; }
        @Info("灵魂护盾破裂时触发。")
        public Curio onSoulWardBreak(Consumer<EquipmentHooks.Context> fn) { hooks.add(WARD_BREAK, fn); return this; }
        @Info("灵魂护盾恢复时触发。")
        public Curio onSoulWardRestore(Consumer<EquipmentHooks.Context> fn) { hooks.add(WARD_RESTORE, fn); return this; }

        @Info("佩戴期间按指定游戏刻间隔触发。")
        public Curio onTick(int ticks, Consumer<EquipmentHooks.Context> fn) {
            if (ticks < 1) throw new IllegalArgumentException("Tick interval must be positive");
            interval = ticks;
            hooks.add(TICK, fn);
            return this;
        }

        @Override
        public Item createObject() {
            return slot.equals("rune") ? new Rune(this) : new Trinket(this);
        }
    }

    public interface Wearable extends ICurioItem {
        Curio builder();

        @Override
        default void onEquip(SlotContext slot, ItemStack previous, ItemStack stack) {
            builder().hooks.slot(EQUIP, slot, stack);
        }

        @Override
        default void onUnequip(SlotContext slot, ItemStack next, ItemStack stack) {
            builder().hooks.slot(UNEQUIP, slot, stack);
        }

        @Override
        default void curioTick(SlotContext slot, ItemStack stack) {
            int interval = builder().interval;
            if (interval > 0 && slot.entity().tickCount % interval == 0) builder().hooks.slot(TICK, slot, stack);
        }

        default EquipmentHooks hooks() { return builder().hooks; }
    }

    public static final class Rune extends AbstractRuneCurioItem implements Wearable {
        private final Curio builder;

        Rune(Curio builder) {
            super(builder.createItemProperties(), MalumData.spiritType(builder.spirit));
            this.builder = builder;
        }

        public Curio builder() { return builder; }

        @Override
        public void addAttributeModifiers(Multimap<Attribute, AttributeModifier> map, SlotContext slot, ItemStack stack) {
            attributes(builder, map);
        }
    }

    public static final class Trinket extends MalumCurioItem implements Wearable {
        private final Curio builder;

        Trinket(Curio builder) {
            super(builder.createItemProperties(), builder.sound);
            this.builder = builder;
        }

        public Curio builder() { return builder; }

        @Override
        public void addAttributeModifiers(Multimap<Attribute, AttributeModifier> map, SlotContext slot, ItemStack stack) {
            attributes(builder, map);
        }
    }
}
