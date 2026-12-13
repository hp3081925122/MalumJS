package com.hp.malumjs;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.sammy.malum.common.item.curiosities.weapons.staff.AbstractStaffItem;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.item.custom.HandheldItemBuilder;
import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class StaffBuilder extends HandheldItemBuilder {
    private static final List<StaffBuilder> STAFFS = new ArrayList<>();
    private String profile = "malum:hex";
    private SpellBolts.Builder bolt;
    private int duration = 15, cooldown = 80, count = 1, delay;
    private float damage = 5, minimum = 1, spread;
    private Predicate<Cast> condition;
    private Consumer<Cast> cast;

    public StaffBuilder(ResourceLocation id) {
        super(id, 1, -2.8f);
        texture("malum:item/mnemonic_hex_staff");
        tag(ResourceLocation.parse("malum:staff"));
        tag(ResourceLocation.parse("malum:magic_capable_weapon"));
    }

    @Info("指定法术弹编号，默认 malum:hex。")
    public StaffBuilder bolt(String name) {
        profile = ResourceLocation.parse(name).toString();
        return this;
    }

    @Info("法杖持有时增加的魔法伤害属性，默认 5。")
    public StaffBuilder magicDamage(float value) {
        if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid staff magic damage");
        damage = value;
        return this;
    }

    @Info("满蓄力需要的游戏刻数，默认 15。")
    public StaffBuilder chargeTicks(int ticks) {
        if (ticks < 1 || ticks >= 72000) throw new IllegalArgumentException("Charge must be 1..71999 ticks");
        duration = ticks;
        return this;
    }

    @Info("允许释放的最低蓄力比例，大于零且不超过 1。")
    public StaffBuilder minCharge(float ratio) {
        if (!(ratio > 0 && ratio <= 1)) throw new IllegalArgumentException("Invalid minimum charge");
        minimum = ratio;
        return this;
    }

    @Info("没有储备充能时的冷却刻数，默认 80。")
    public StaffBuilder cooldownTicks(int ticks) {
        if (ticks < 1) throw new IllegalArgumentException("Expected positive cooldown");
        cooldown = ticks;
        return this;
    }

    @Info("设置齐射数量、水平总夹角和相邻两发的延迟刻数。")
    public StaffBuilder volley(int shots, float degrees, int interval) {
        if (shots < 1 || shots > 32 || !Float.isFinite(degrees) || degrees < 0 || degrees > 360
                || interval < 0 || interval > 200 || (shots - 1) * interval > 200) {
            throw new IllegalArgumentException("Expected 1..32 bolts, 0..360 degrees and at most 200 ticks total delay");
        }
        count = shots;
        spread = degrees;
        delay = interval;
        return this;
    }

    @Info("返回假时取消整轮发射，不消耗耐久或储备充能。")
    public StaffBuilder canCast(Predicate<Cast> fn) { condition = fn; return this; }
    @Info("一轮法术弹全部创建后执行一次，在灵灾结算耐久和冷却之前触发。")
    public StaffBuilder onCast(Consumer<Cast> fn) { cast = fn; return this; }

    @Override
    public Item createObject() {
        if (maxDamage > 0) toolTier.setUses(maxDamage);
        STAFFS.add(this);
        return new Staff(this);
    }

    static void resolveBolts() {
        for (var builder : STAFFS) builder.bolt = SpellBolts.require(builder.profile);
    }

    public static final class Staff extends AbstractStaffItem {
        private final StaffBuilder builder;

        Staff(StaffBuilder builder) {
            super(builder.toolTier, builder.speedBaseline + 2.8f, builder.duration, builder.damage, builder.createItemProperties());
            this.builder = builder;
        }

        @Override
        public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            var original = super.getDefaultAttributeModifiers(slot);
            if (slot != EquipmentSlot.MAINHAND || builder == null) return original;
            if (builder.attributes.isEmpty() && builder.attackDamageBaseline == 1) return original;
            var modifiers = ArrayListMultimap.create(original);
            if (builder.attackDamageBaseline != 1) {
                modifiers.removeAll(Attributes.ATTACK_DAMAGE);
                modifiers.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID,
                        "Weapon modifier", builder.attackDamageBaseline, AttributeModifier.Operation.ADDITION));
            }
            EquipmentBuilders.attributes(builder, modifiers);
            return modifiers;
        }

        @Override
        public int getCooldownDuration(Level level, LivingEntity caster) { return builder.cooldown; }

        @Override
        public int getProjectileCount(Level level, LivingEntity caster, float charge) {
            return charge >= builder.minimum ? builder.count : 0;
        }

        @Override
        public void fireProjectile(LivingEntity caster, ItemStack stack, Level level, InteractionHand hand, float charge, int index) {
            float step = builder.spread == 360 ? 360f / builder.count : builder.spread / Math.max(1, builder.count - 1);
            float offset = (index - (builder.count - 1) / 2f) * step;
            builder.bolt.fire(caster, stack, getProjectileSpawnPos(caster, hand, 0.5f, 0.5f), offset, index * builder.delay);
        }

        @Override
        @OnlyIn(Dist.CLIENT)
        public void spawnChargeParticles(Level level, LivingEntity caster, Vec3 position, ItemStack stack, float charge) {
            builder.bolt.visualStaff().spawnChargeParticles(level, caster, position, stack, charge);
        }
    }

    public static final class Cast extends EventJS {
        public final LivingEntity caster;
        public final Level level;
        public final ItemStack stack;
        public final InteractionHand hand;
        public final float charge, magicDamage;
        public final int count;

        public Cast(LivingEntity caster, ItemStack stack, InteractionHand hand, float charge, float damage, int count) {
            this.caster = caster;
            level = caster.level();
            this.stack = stack.copy();
            this.hand = hand;
            this.charge = charge;
            magicDamage = damage;
            this.count = count;
        }

        public boolean allowed() {
            if (stack.getItem() instanceof Staff staff && staff.builder.condition != null) {
                try {
                    if (!staff.builder.condition.test(this)) return false;
                } catch (RuntimeException error) {
                    ConsoleJS.STARTUP.error("MalumJS staff condition failed for " + stack, error);
                    return false;
                }
            }
            return !MalumEvents.BEFORE_CAST.hasListeners() || !MalumEvents.BEFORE_CAST.post(this).interruptFalse();
        }

        public void complete() {
            if (stack.getItem() instanceof Staff staff && staff.builder.cast != null) {
                try {
                    staff.builder.cast.accept(this);
                } catch (RuntimeException error) {
                    ConsoleJS.STARTUP.error("MalumJS staff callback failed for " + stack, error);
                }
            }
            if (MalumEvents.CAST.hasListeners()) MalumEvents.CAST.post(this);
        }
    }
}
