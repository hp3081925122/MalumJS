package com.hp.malumjs;

import dev.latvian.mods.kubejs.typings.Info;

import com.sammy.malum.common.block.curiosities.totem.TotemBaseBlockEntity;
import com.sammy.malum.common.spiritrite.TotemicRiteEffect;
import com.sammy.malum.common.spiritrite.TotemicRiteEffect.MalumRiteEffectCategory;
import com.sammy.malum.common.spiritrite.TotemicRiteType;
import com.sammy.malum.core.systems.spirit.MalumSpiritType;
import com.sammy.malum.registry.common.SpiritRiteRegistry;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

public final class TotemRites {
    public static final class Registration extends EventJS {
        private final List<Builder> entries = new ArrayList<>();

        @Info("创建图腾仪式，需设置精魂序列和两种效果。")
        public Builder create(String id) {
            var builder = new Builder(ResourceLocation.parse(id));
            entries.add(builder);
            return builder;
        }

        void install() {
            for (var builder : entries) {
                try {
                    builder.install();
                } catch (RuntimeException error) {
                    ConsoleJS.STARTUP.error("Cannot register totemic rite " + builder.id, error);
                }
            }
        }
    }

    public static final class Builder {
        private final ResourceLocation id;
        private MalumSpiritType[] sequence;
        private int horizontal = 4;
        private int vertical = 4;
        private int interval = 40;
        private boolean once;
        private ResourceLocation icon = ResourceLocation.parse("malum:textures/vfx/rite/arcane.png");
        private Consumer<Context> natural;
        private Consumer<Context> corrupted;

        Builder(ResourceLocation id) { this.id = id; }

        @Info("依次传入图腾所需的精魂短名。")
        public Builder spirits(String... names) {
            sequence = Arrays.stream(names).map(MalumData::spiritType).toArray(MalumSpiritType[]::new);
            return this;
        }

        public Builder radius(int radius) { return radius(radius, radius); }

        public Builder radius(int width, int height) {
            if (width < 0 || height < 0 || width > 32 || height > 32) throw new IllegalArgumentException("Expected radii in [0,32]");
            horizontal = width;
            vertical = height;
            return this;
        }

        @Info("设置图腾效果的间隔刻数。")
        public Builder interval(int ticks) {
            if (ticks < 1) throw new IllegalArgumentException("Expected a positive interval");
            interval = ticks;
            return this;
        }

        @Info("仅执行一次图腾效果。")
        public Builder oneTime() { once = true; return this; }
        public Builder icon(String texture) { icon = ResourceLocation.parse(texture); return this; }
        @Info("设置普通图腾效果。")
        public Builder natural(Consumer<Context> action) { natural = action; return this; }
        @Info("设置腐化图腾效果。")
        public Builder corrupted(Consumer<Context> action) { corrupted = action; return this; }

        private void install() {
            if (sequence == null || sequence.length == 0 || natural == null || corrupted == null) {
                throw new IllegalArgumentException("A spirit sequence and both rite effects are required");
            }
            if (SpiritRiteRegistry.getRite(id.toString()) != null) throw new IllegalArgumentException("Duplicate rite ID " + id);
            var other = SpiritRiteRegistry.getRite(Arrays.asList(sequence));
            if (other != null) throw new IllegalArgumentException("Spirit sequence already used by " + other.identifier);
            // 原生构造器会立刻请求两种效果，因此从外层构建器取得参数。
            SpiritRiteRegistry.create(new TotemicRiteType(id.toString(), sequence) {
                @Override
                protected TotemicRiteEffect getNaturalRiteEffect() { return new Effect(Builder.this, false); }

                @Override
                protected TotemicRiteEffect getCorruptedEffect() { return new Effect(Builder.this, true); }

                @Override
                public ResourceLocation getIcon() { return icon; }

                @Override
                public String translationIdentifier(boolean corrupt) {
                    return id.getNamespace() + ".gui.rite." + (corrupt ? "corrupted_" : "") + id.getPath();
                }
            });
        }
    }

    private static final class Effect extends TotemicRiteEffect {
        private final Builder definition;
        private final boolean corrupt;

        Effect(Builder definition, boolean corrupt) {
            super(definition.once ? MalumRiteEffectCategory.ONE_TIME_EFFECT : MalumRiteEffectCategory.LIVING_ENTITY_EFFECT);
            this.definition = definition;
            this.corrupt = corrupt;
        }

        @Override
        public int getRiteEffectHorizontalRadius() { return definition.horizontal; }

        @Override
        public int getRiteEffectVerticalRadius() { return definition.vertical; }

        @Override
        public int getRiteEffectTickRate() { return definition.interval; }

        @Override
        protected void doRiteEffect(TotemBaseBlockEntity totem, ServerLevel level) {
            var ctx = new Context(this, totem, level, definition.id);
            try {
                (corrupt ? definition.corrupted : definition.natural).accept(ctx);
            } catch (RuntimeException error) {
                ConsoleJS.STARTUP.error("Totemic rite failed: " + definition.id, error);
            }
        }
    }

    public static boolean beforeEffect(TotemicRiteType rite, TotemBaseBlockEntity totem) {
        if (!(totem.getLevel() instanceof ServerLevel level)) return false;
        boolean activation = totem.state == TotemBaseBlockEntity.TotemRiteState.ASSEMBLING && MalumPlugin.ACTIVATE.hasListeners();
        if (!activation && !MalumPlugin.EXECUTE.hasListeners()) return false;
        String name = rite.identifier;
        var id = ResourceLocation.tryParse(name.contains(":") ? name : "malum:" + name);
        if (id == null) return false;
        var context = new Context(rite.getRiteEffect(totem.isSoulwood), totem, level, id);
        if (activation) MalumPlugin.ACTIVATE.post(context);
        return MalumPlugin.EXECUTE.hasListeners() && MalumPlugin.EXECUTE.post(context).interruptFalse();
    }

    public static final class Context extends EventJS {
        private final TotemicRiteEffect effect;
        private List<LivingEntity> nearby;
        public final TotemBaseBlockEntity totem;
        public final ServerLevel level;
        public final BlockPos pos;
        public final ResourceLocation id;
        public final boolean corrupted;
        public final boolean first;

        private Context(TotemicRiteEffect effect, TotemBaseBlockEntity totem, ServerLevel level, ResourceLocation id) {
            this.effect = effect;
            this.totem = totem;
            this.level = level;
            pos = effect.getRiteEffectCenter(totem);
            this.id = id;
            corrupted = totem.isSoulwood;
            first = totem.state == TotemBaseBlockEntity.TotemRiteState.ASSEMBLING;
        }

        public List<LivingEntity> getLivingEntities() {
            if (nearby == null) nearby = effect.getNearbyEntities(totem, LivingEntity.class, LivingEntity::isAlive).toList();
            return nearby;
        }
    }
}
