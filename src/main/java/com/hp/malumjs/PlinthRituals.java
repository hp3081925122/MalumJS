package com.hp.malumjs;

import dev.latvian.mods.kubejs.typings.Info;

import com.sammy.malum.common.block.curiosities.ritual_plinth.RitualPlinthBlockEntity;
import com.sammy.malum.core.systems.ritual.MalumRitualRecipeData;
import com.sammy.malum.core.systems.ritual.MalumRitualTier;
import com.sammy.malum.core.systems.ritual.MalumRitualType;
import com.sammy.malum.registry.common.RitualRegistry;
import com.sammy.malum.registry.common.item.ItemRegistry;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import team.lodestar.lodestone.helpers.BlockHelper;
import team.lodestar.lodestone.systems.recipe.IngredientWithCount;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class PlinthRituals {
    public interface Clock {
        long malumjs$elapsed();
        void malumjs$elapsed(long ticks);
    }

    static ItemStack shard(String name, int tier) {
        var ritual = RitualRegistry.get(ResourceLocation.parse(name));
        if (ritual == null) throw new IllegalArgumentException("Unknown ritual: " + name);
        var level = MalumRitualTier.TIERS.stream().filter(t -> t.potency == tier).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown ritual tier: " + tier));
        var stack = new ItemStack(ItemRegistry.RITUAL_SHARD.get());
        stack.setTag(ritual.createShardNBT(level));
        return stack;
    }

    public static final class Registration extends EventJS {
        private final List<Builder> entries = new ArrayList<>();

        @Info("创建祭坛仪式。")
        public Builder create(String name) {
            var builder = new Builder(ResourceLocation.parse(name));
            entries.add(builder);
            return builder;
        }

        void install() {
            for (var builder : entries) {
                try {
                    builder.install();
                } catch (RuntimeException error) {
                    ConsoleJS.STARTUP.error("Cannot register ritual " + builder.id, error);
                }
            }
        }
    }

    public static final class Builder {
        private final ResourceLocation id;
        private String spirit;
        private IngredientWithCount input;
        private final List<IngredientWithCount> extras = new ArrayList<>();
        private int interval = 20;
        private int duration;
        private int radius = 4;
        private ResourceLocation icon = ResourceLocation.parse("malum:textures/vfx/ritual/idle_mending.png");
        private Predicate<Context> condition;
        private Consumer<Context> start, tick, finish, interrupt;

        Builder(ResourceLocation id) { this.id = id; }

        @Info("指定仪式对应的精魂短名。")
        public Builder spirit(String name) { spirit = name; return this; }
        public Builder input(Object material) { input = MalumData.Rituals.counted(material); return this; }
        public Builder extraItem(Object material) {
            if (extras.size() >= 8) throw new IllegalArgumentException("Ritual plinth has eight extra slots");
            extras.add(MalumData.Rituals.counted(material));
            return this;
        }

        @Info("设置仪式持续的游戏刻数。")
        public Builder duration(int ticks) {
            if (ticks < 0) throw new IllegalArgumentException("Expected a non-negative duration");
            duration = ticks;
            return this;
        }

        @Info("设置周期回调间隔，单位为游戏刻。")
        public Builder interval(int ticks) {
            if (ticks <= 0) throw new IllegalArgumentException("Expected a positive interval");
            interval = ticks;
            return this;
        }

        public Builder radius(int blocks) {
            if (blocks < 0 || blocks > 32) throw new IllegalArgumentException("Expected radius in [0,32]");
            radius = blocks;
            return this;
        }

        public Builder icon(String texture) { icon = ResourceLocation.parse(texture); return this; }
        @Info("返回是否允许开始仪式。")
        public Builder canStart(Predicate<Context> test) { condition = test; return this; }
        public Builder onStart(Consumer<Context> fn) { start = fn; return this; }
        @Info("仪式进行时按指定间隔触发。")
        public Builder onTick(Consumer<Context> fn) { tick = fn; return this; }
        @Info("仪式正常完成时触发。")
        public Builder onFinish(Consumer<Context> fn) { finish = fn; return this; }
        @Info("仪式中断时触发。")
        public Builder onInterrupt(Consumer<Context> fn) { interrupt = fn; return this; }

        private void install() {
            if (RitualRegistry.get(id) != null) throw new IllegalArgumentException("Duplicate ritual ID: " + id);
            if (input == null || spirit == null) throw new IllegalArgumentException("Missing ritual input or spirit");
            for (var other : RitualRegistry.RITUALS) {
                var recipe = other.getRecipeData();
                if (recipe != null && input.ingredient.toJson().equals(recipe.input.ingredient.toJson())) {
                    throw new IllegalArgumentException("Primary input already used by " + other.identifier);
                }
            }
            var type = new ScriptRitual(this);
            type.setRecipeData(new MalumRitualRecipeData(type, input, new ArrayList<>(extras)));
            RitualRegistry.create(type);
        }
    }

    public static final class Context extends EventJS {
        public final RitualPlinthBlockEntity plinth;
        public final ServerLevel level;
        public final BlockPos pos;
        public final ResourceLocation id;
        public final int tier;
        public final int spirits;
        public final long elapsed;
        public final int duration;
        public final int radius;
        private List<LivingEntity> nearby;

        private Context(RitualPlinthBlockEntity plinth, Builder definition, long elapsed) {
            this.plinth = plinth;
            level = (ServerLevel) plinth.getLevel();
            pos = plinth.getBlockPos();
            id = definition.id;
            tier = plinth.ritualTier == null ? 0 : plinth.ritualTier.potency;
            spirits = plinth.spiritAmount;
            this.elapsed = elapsed;
            duration = definition.duration;
            radius = definition.radius;
        }

        public List<LivingEntity> getLivingEntities() {
            if (nearby == null) {
                nearby = level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(radius), LivingEntity::isAlive);
            }
            return nearby;
        }
    }

    public static final class ScriptRitual extends MalumRitualType {
        private final Builder definition;

        private ScriptRitual(Builder definition) {
            super(definition.id, MalumData.spiritType(definition.spirit));
            this.definition = definition;
        }

        @Override
        public ResourceLocation getIcon() { return definition.icon; }

        public boolean canBegin(RitualPlinthBlockEntity plinth) {
            if (definition.condition == null) return true;
            try {
                return definition.condition.test(new Context(plinth, definition, 0));
            } catch (RuntimeException error) {
                ConsoleJS.STARTUP.error("Ritual condition failed: " + identifier, error);
                return false;
            }
        }

        private void invoke(Consumer<Context> action, Context context) {
            if (action == null) return;
            try {
                action.accept(context);
            } catch (RuntimeException error) {
                ConsoleJS.STARTUP.error("Ritual callback failed: " + identifier, error);
            }
        }

        public void interrupted(RitualPlinthBlockEntity plinth) {
            var context = new Context(plinth, definition, ((Clock) plinth).malumjs$elapsed());
            invoke(definition.interrupt, context);
            if (MalumPlugin.INTERRUPT.hasListeners()) MalumPlugin.INTERRUPT.post(context);
        }

        @Override
        public void triggerRitualEffect(RitualPlinthBlockEntity plinth) {
            if (!(plinth.getLevel() instanceof ServerLevel level) || !plinth.setupComplete || plinth.ritualTier == null) return;
            var clock = (Clock) plinth;
            long elapsed = clock.malumjs$elapsed() == Long.MAX_VALUE ? Long.MAX_VALUE : clock.malumjs$elapsed() + 1;
            clock.malumjs$elapsed(elapsed);
            level.getChunkAt(plinth.getBlockPos()).setUnsaved(true);
            boolean run = definition.tick != null && elapsed % definition.interval == 0;
            boolean end = definition.duration > 0 && elapsed >= definition.duration;
            if (elapsed != 1 && !run && !end) return;
            var context = new Context(plinth, definition, elapsed);
            if (elapsed == 1) {
                invoke(definition.start, context);
                if (MalumPlugin.START.hasListeners()) MalumPlugin.START.post(context);
            }
            if (plinth.isRemoved() || plinth.ritualType != this) return;
            if (run) invoke(definition.tick, context);
            if (!end || plinth.isRemoved() || plinth.ritualType != this) return;

            // 先结束本轮，避免完成回调拆除基座时再次掉落可复用的碎片。
            clock.malumjs$elapsed(0);
            plinth.ritualType = null;
            plinth.ritualTier = null;
            plinth.ritualRecipe = null;
            plinth.setupComplete = false;
            plinth.spiritAmount = 0;
            plinth.activeDuration = 0;
            plinth.progress = 0;
            plinth.init();
            BlockHelper.updateAndNotifyState(level, plinth.getBlockPos());
            invoke(definition.finish, context);
            if (MalumPlugin.FINISH.hasListeners()) MalumPlugin.FINISH.post(context);
        }
    }
}
