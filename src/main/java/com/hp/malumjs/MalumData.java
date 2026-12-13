package com.hp.malumjs;

import dev.latvian.mods.kubejs.typings.Info;

import com.mojang.datafixers.util.Pair;
import com.sammy.malum.core.listeners.MalignantConversionReloadListener.MalignantConversionData;
import com.sammy.malum.core.listeners.ReapingDataReloadListener.MalumReapingDropsData;
import com.sammy.malum.core.systems.recipe.SpiritWithCount;
import com.sammy.malum.core.systems.ritual.MalumRitualRecipeData;
import com.sammy.malum.core.systems.ritual.MalumRitualType;
import com.sammy.malum.core.systems.spirit.EntitySpiritDropData;
import com.sammy.malum.core.systems.spirit.MalumSpiritType;
import com.sammy.malum.registry.common.RitualRegistry;
import com.sammy.malum.registry.common.SpiritTypeRegistry;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.item.InputItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.registries.ForgeRegistries;
import team.lodestar.lodestone.systems.recipe.IngredientWithCount;

import java.util.*;

import static com.sammy.malum.core.listeners.MalignantConversionReloadListener.CONVERSION_DATA;
import static com.sammy.malum.core.listeners.ReapingDataReloadListener.REAPING_DATA;
import static com.sammy.malum.core.listeners.SpiritDataReloadListener.HAS_NO_DATA;
import static com.sammy.malum.core.listeners.SpiritDataReloadListener.SPIRIT_DATA;

public final class MalumData {
    private static final Map<MalumRitualType, MalumRitualRecipeData> ORIGINAL = new IdentityHashMap<>();

    static void restoreRituals() {
        ORIGINAL.forEach(MalumRitualType::setRecipeData);
        ORIGINAL.clear();
    }

    static MalumSpiritType spiritType(String name) {
        var type = SpiritTypeRegistry.SPIRITS.get(name);
        if (type == null) throw new IllegalArgumentException("Unknown Malum spirit: " + name);
        return type;
    }

    static InputItem input(Object value) {
        var item = InputItem.of(value);
        if (item.count < 1 || item.ingredient == Ingredient.EMPTY) throw new IllegalArgumentException("Invalid ingredient: " + value);
        return item;
    }

    public abstract static class Entities extends EventJS {
        private final ICondition.IContext context;

        Entities(ICondition.IContext context) {
            this.context = context;
        }

        List<ResourceLocation> select(String selector) {
            if (selector.startsWith("#")) {
                var tag = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(selector.substring(1)));
                return context.getTag(tag).stream().map(h -> ForgeRegistries.ENTITY_TYPES.getKey(h.value())).toList();
            }
            if (selector.startsWith("@")) {
                String mod = selector.substring(1);
                return ForgeRegistries.ENTITY_TYPES.getKeys().stream().filter(k -> k.getNamespace().equals(mod)).toList();
            }
            var id = ResourceLocation.parse(selector);
            if (!ForgeRegistries.ENTITY_TYPES.containsKey(id)) throw new IllegalArgumentException("Unknown entity: " + id);
            return List.of(id);
        }
    }

    public static final class Spirits extends Entities {
        Spirits(ICondition.IContext context) { super(context); }

        @Info("覆盖指定实体的掉落规则，支持实体编号或带井号的实体标签。")
        public SpiritRule entity(String selector) { return new SpiritRule(select(selector), false); }
        @Info("在现有掉落上追加，支持实体编号或带井号的实体标签。")
        public SpiritRule append(String selector) { return new SpiritRule(select(selector), true); }

        public void remove(String selector) {
            for (var id : select(selector)) {
                SPIRIT_DATA.remove(id);
                HAS_NO_DATA.add(id);
            }
        }
    }

    public static final class SpiritRule {
        private final List<ResourceLocation> ids;
        private final Map<ResourceLocation, EntitySpiritDropData> base = new HashMap<>();
        private final List<SpiritWithCount> drops = new ArrayList<>();
        private MalumSpiritType primary;
        private Ingredient item;

        SpiritRule(List<ResourceLocation> ids, boolean append) {
            this.ids = ids;
            if (append) ids.forEach(id -> base.put(id, SPIRIT_DATA.get(id)));
        }

        @Info("设置主要精魂，使用短名。")
        public SpiritRule primary(String name) {
            primary = spiritType(name);
            return update();
        }

        @Info("按精魂短名添加掉落，数量必须大于零。")
        public SpiritRule spirit(String name, int count) {
            if (count < 1) throw new IllegalArgumentException("Spirit count must be positive");
            drops.add(new SpiritWithCount(spiritType(name), count));
            return update();
        }

        @Info("指定精魂载体材料。")
        public SpiritRule spiritItem(Object value) {
            item = input(value).ingredient;
            return update();
        }

        private SpiritRule update() {
            for (var id : ids) {
                var old = base.get(id);
                if (old == null && drops.isEmpty()) continue;
                var all = old == null ? new ArrayList<SpiritWithCount>() : new ArrayList<>(old.droppedSpirits);
                all.addAll(drops);
                var type = primary != null ? primary : old != null ? old.primaryType : drops.get(0).type;
                var carrier = item != null || old == null ? item : old.spiritItem;
                SPIRIT_DATA.put(id, new EntitySpiritDropData(type, all, carrier));
                HAS_NO_DATA.remove(id);
            }
            return this;
        }
    }

    public static final class Reaping extends Entities {
        Reaping(ICondition.IContext context) { super(context); }

        @Info("覆盖指定实体的掉落规则，支持实体编号或带井号的实体标签。")
        public ReapingRule entity(String selector) { return new ReapingRule(select(selector), false); }
        @Info("在现有掉落上追加，支持实体编号或带井号的实体标签。")
        public ReapingRule append(String selector) { return new ReapingRule(select(selector), true); }
        public void remove(String selector) { select(selector).forEach(REAPING_DATA::remove); }
    }

    public static final class ReapingRule {
        private final List<ResourceLocation> ids;
        private boolean append;

        ReapingRule(List<ResourceLocation> ids, boolean append) {
            this.ids = ids;
            this.append = append;
        }

        @Info("添加收割掉落，依次传入物品、概率、最小和最大数量。")
        public ReapingRule drop(Object value, float chance, int min, int max) {
            if (!Float.isFinite(chance) || chance < 0 || chance > 1 || min < 1 || min > max) {
                throw new IllegalArgumentException("Expected chance in [0,1] and 1 <= min <= max");
            }
            var drop = new MalumReapingDropsData(input(value).ingredient, chance, min, max);
            for (var id : ids) {
                if (!append) REAPING_DATA.remove(id);
                REAPING_DATA.computeIfAbsent(id, key -> new ArrayList<>()).add(drop);
            }
            append = true;
            return this;
        }
    }

    private static Attribute attribute(ResourceLocation id) {
        if (!ForgeRegistries.ATTRIBUTES.containsKey(id)) throw new IllegalArgumentException("Unknown attribute: " + id);
        return ForgeRegistries.ATTRIBUTES.getValue(id);
    }

    public static final class Conversions extends EventJS {
        @Info("按来源编号创建恶性转化规则。")
        public Conversion convert(String source) { return new Conversion(ResourceLocation.parse(source)); }
        public void remove(String source) { CONVERSION_DATA.remove(ResourceLocation.parse(source)); }
    }

    public static final class Conversion {
        private final ResourceLocation id;
        private final Attribute source;
        private final List<Pair<Attribute, Double>> targets = new ArrayList<>();
        private double consumption = 1;
        private boolean ignoreBase;

        Conversion(ResourceLocation id) {
            this.id = id;
            source = attribute(id);
        }

        public Conversion consumption(double ratio) {
            if (!Double.isFinite(ratio) || ratio < 0) throw new IllegalArgumentException("Invalid consumption ratio");
            consumption = ratio;
            return update();
        }

        public Conversion ignoreBaseValue(boolean ignore) {
            ignoreBase = ignore;
            return update();
        }

        public Conversion target(String name, double ratio) {
            if (!Double.isFinite(ratio)) throw new IllegalArgumentException("Invalid target ratio");
            targets.add(Pair.of(attribute(ResourceLocation.parse(name)), ratio));
            return update();
        }

        private Conversion update() {
            if (!targets.isEmpty()) {
                CONVERSION_DATA.put(id, new MalignantConversionData(source, consumption, ignoreBase, List.copyOf(targets)));
            }
            return this;
        }
    }

    public static final class Rituals extends EventJS {
        @Info("更新已有仪式的主材料与额外材料。")
        public void set(String name, Object main, Object[] extras) {
            var type = RitualRegistry.get(ResourceLocation.parse(name));
            if (type == null) throw new IllegalArgumentException("Unknown ritual: " + name);
            var materials = new ArrayList<IngredientWithCount>();
            for (var extra : extras) materials.add(counted(extra));
            var data = new MalumRitualRecipeData(type, counted(main), materials);
            if (!ORIGINAL.containsKey(type)) ORIGINAL.put(type, type.getRecipeData());
            type.setRecipeData(data);
        }

        static IngredientWithCount counted(Object value) {
            var item = input(value);
            return new IngredientWithCount(item.ingredient, item.count);
        }
    }
}
