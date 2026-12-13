package com.hp.malumjs;

import dev.latvian.mods.kubejs.typings.Info;

import com.sammy.malum.common.block.curiosities.spirit_altar.SpiritAltarBlockEntity;
import com.sammy.malum.config.CommonConfig;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventJS;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

import static com.hp.malumjs.MalumPlugin.GROUP;

public final class MalumEvents {
    public static final EventHandler BOLTS = GROUP.startup("spellBolts", () -> SpellBolts.Registration.class);
    public static final EventHandler BEFORE_CAST = GROUP.server("beforeStaffCast", () -> StaffBuilder.Cast.class).hasResult();
    public static final EventHandler CAST = GROUP.server("staffCast", () -> StaffBuilder.Cast.class);
    public static final EventHandler LAUNCH = GROUP.server("boltLaunch", () -> SpellBolts.Context.class);
    public static final EventHandler BOLT_HIT = GROUP.server("boltHit", () -> SpellBolts.Context.class);
    public static final EventHandler BLOCK_HIT = GROUP.server("boltBlockHit", () -> SpellBolts.Context.class);
    public static final EventHandler BEFORE = GROUP.server("beforeSpiritHarvest", () -> BeforeHarvest.class).hasResult();
    public static final EventHandler HARVEST = GROUP.server("spiritHarvest", () -> Harvest.class);
    public static final EventHandler COLLECT = GROUP.server("spiritCollected", () -> Collected.class);
    public static final EventHandler EXPOSE = GROUP.server("soulExposed", () -> Exposed.class);
    public static final EventHandler REAP = GROUP.server("reapingDrop", () -> Reaped.class);
    public static final EventHandler DAMAGE = GROUP.server("soulWardDamage", () -> WardDamage.class);
    public static final EventHandler BREAK = GROUP.server("soulWardBreak", () -> Ward.class);
    public static final EventHandler RESTORE = GROUP.server("soulWardRestore", () -> Ward.class);
    public static final EventHandler START = GROUP.server("infusionStart", () -> Infusion.class);
    public static final EventHandler COMPLETE = GROUP.server("infusionComplete", () -> Infusion.class);

    static void register() {
        GROUP.register();
    }

    public static class Exposed extends EventJS {
        public final LivingEntity entity;
        public final Level level;

        public Exposed(LivingEntity entity) {
            this.entity = entity;
            level = entity.level();
        }
    }

    public static class Target extends EventJS {
        public final Level level;
        public final LivingEntity target;
        public final LivingEntity attacker;

        Target(LivingEntity target, LivingEntity attacker) {
            this.target = target;
            this.attacker = attacker;
            level = target.level();
        }
    }

    public static final class BeforeHarvest extends Target {
        public final ItemStack weapon;

        public BeforeHarvest(LivingEntity target, LivingEntity attacker, ItemStack weapon) {
            super(target, attacker);
            this.weapon = weapon.copy();
        }
    }

    public static final class Harvest extends Target {
        private final List<ItemStack> drops = new ArrayList<>();
        private boolean changed;

        public Harvest(LivingEntity target, LivingEntity attacker, List<ItemStack> original) {
            super(target, attacker);
            drops.addAll(original);
        }

        public List<ItemStack> getSpirits() {
            return drops.stream().map(ItemStack::copy).toList();
        }

        public int getSpiritCount() {
            return drops.stream().mapToInt(ItemStack::getCount).sum();
        }

        @Info("统计指定短名的精魂数量。")
        public int count(String type) {
            return drops.stream().filter(s -> MalumApi.getSpiritType(s).equals(type)).mapToInt(ItemStack::getCount).sum();
        }

        @Info("清空本次精魂掉落。")
        public void clear() {
            changed = true;
            drops.clear();
        }

        @Info("移除本次掉落中指定短名的全部精魂。")
        public void remove(String type) {
            changed |= drops.removeIf(s -> MalumApi.getSpiritType(s).equals(type));
        }

        @Info("向本次掉落添加指定数量的精魂。")
        public void add(String type, int count) {
            if (count > 256) throw new IllegalArgumentException("Cannot add more than 256 spirits at once");
            drops.add(MalumApi.spirit(type, count));
            changed = true;
        }

        public List<ItemStack> result(List<ItemStack> original) {
            if (!changed) return original;
            // 关闭特效时灵灾按数量循环生成整组物品，脚本变更的掉落需要拆分。
            boolean plain = (attacker == null ? CommonConfig.NO_FANCY_SPIRITS_FOR_TOTEMS
                    : CommonConfig.NO_FANCY_SPIRITS).getConfigValue();
            if (!plain) return new ArrayList<>(drops);
            List<ItemStack> singles = new ArrayList<>();
            for (var stack : drops) {
                for (int i = 0; i < stack.getCount(); i++) singles.add(stack.copyWithCount(1));
            }
            return singles;
        }

        @Info("按倍率调整该类精魂并四舍五入，结果不可超过 256。")
        public void multiply(String type, double factor) {
            if (!Double.isFinite(factor) || factor < 0) throw new IllegalArgumentException("Invalid multiplier");
            long total = Math.round(count(type) * factor);
            if (total > 256) throw new IllegalArgumentException("Multiplied spirit count exceeds 256");
            remove(type);
            if (total > 0) add(type, (int) total);
        }
    }

    public static final class Collected extends Exposed {
        public final ItemStack item;

        public Collected(LivingEntity entity, ItemStack stack) {
            super(entity);
            item = stack.copy();
        }
    }

    public static final class Reaped extends Target {
        private ItemStack item;

        public Reaped(LivingEntity target, LivingEntity attacker, ItemStack stack) {
            super(target, attacker);
            item = stack.copy();
        }

        public ItemStack getItem() { return item; }

        public void setItem(ItemStack value) {
            if (value.isEmpty()) throw new IllegalArgumentException("Reaping drop cannot be empty");
            item = value.copy();
        }
    }

    public static class Ward extends EventJS {
        public final Player player;
        public final double ward;
        public final double capacity;

        public Ward(Player player) {
            this.player = player;
            capacity = MalumApi.getMaxSoulWard(player);
            ward = Math.min(capacity, MalumApi.getSoulWard(player));
        }
    }

    public static final class WardDamage extends Ward {
        public final DamageSource source;
        public final float damage;
        private float absorbed;

        public WardDamage(Player player, DamageSource source, float damage, float absorbed) {
            super(player);
            this.source = source;
            this.damage = damage;
            this.absorbed = absorbed;
        }

        public float getAbsorbed() { return absorbed; }

        @Info("修改本次护盾吸收量，限制在零与本次伤害之间。")
        public void setAbsorbed(float value) {
            if (!Float.isFinite(value)) throw new IllegalArgumentException("Invalid absorption");
            absorbed = Math.max(0, Math.min(value, damage));
        }
    }

    public static final class Infusion extends EventJS {
        public final Level level;
        public final BlockPos pos;
        public final ResourceLocation recipeId;
        public final ItemStack input;
        public final ItemStack output;

        public Infusion(SpiritAltarBlockEntity altar) {
            level = altar.getLevel();
            pos = altar.getBlockPos();
            recipeId = altar.recipe.getId();
            input = altar.inventory.getStackInSlot(0).copy();
            output = altar.recipe.output.copy();
            if (altar.recipe.useNbtFromInput && input.hasTag()) output.setTag(input.getTag().copy());
        }
    }
}
