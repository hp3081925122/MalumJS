package com.hp.malumjs;

import com.google.gson.JsonObject;
import com.sammy.malum.common.item.spirit.SpiritShardItem;
import com.sammy.malum.core.systems.spirit.MalumSpiritType;
import com.sammy.malum.core.systems.spirit.SpiritTypeProperty;
import com.sammy.malum.core.systems.spirit.SpiritVisualMotif;
import com.sammy.malum.registry.common.SpiritTypeRegistry;
import dev.latvian.mods.kubejs.client.LangEventJS;
import dev.latvian.mods.kubejs.generator.AssetJsonGenerator;
import dev.latvian.mods.kubejs.item.ItemBuilder;
import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.registries.ForgeRegistries;
import dev.latvian.mods.rhino.mod.util.color.SimpleColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.NewRegistryEvent;
import team.lodestar.lodestone.systems.easing.Easing;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = "malumjs", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SpiritBuilder extends ItemBuilder {
    private static final Map<String, SpiritBuilder> BUILDERS = new TreeMap<>();
    private static final Set<String> STYLES = Set.of("sacred", "wicked", "arcane", "eldritch",
            "aerial", "aqueous", "earthen", "infernal");
    private final String key;
    private int primary = 0xA277FF;
    private int secondary = 0x57E8FF;
    private String style = "arcane";
    private String flavour;
    private MalumSpiritType type;
    private final Map<ResourceLocation, Effect> effects = new TreeMap<>();
    private Consumer<MalumEvents.Collected> collected;
    private boolean collecting;

    private record Effect(int ticks, int amplifier, MobEffect value) {}

    @Info("收集时给予状态效果，持续时间按刻计算，等级从零开始。同编号重复设置会覆盖。")
    public SpiritBuilder collectionEffect(ResourceLocation effect, int ticks, int amplifier) {
        if (ticks < 1 || amplifier < 0 || amplifier > 255) {
            throw new IllegalArgumentException("Expected positive duration and amplifier 0..255 for " + effect);
        }
        effects.put(effect, new Effect(ticks, amplifier, null));
        return this;
    }

    @Info("灵灾收集该类精魂时触发一次，item 是本次物品堆的副本。")
    public SpiritBuilder onCollected(Consumer<MalumEvents.Collected> fn) {
        collected = fn;
        return this;
    }

    static void resolveEffects() {
        for (var builder : BUILDERS.values()) {
            builder.effects.replaceAll((id, effect) -> {
                var value = ForgeRegistries.MOB_EFFECTS.getValue(id);
                if (value == null) throw new IllegalArgumentException("Unknown effect " + id + " for " + builder.id);
                return new Effect(effect.ticks, effect.amplifier, value);
            });
        }
    }

    static void collect(MalumEvents.Collected event) {
        if (!(event.item.getItem() instanceof SpiritShardItem shard) || !(shard.type instanceof ScriptSpirit)) return;
        var builder = BUILDERS.get(shard.type.identifier);
        if (builder.collecting) return;
        builder.collecting = true;
        try {
            for (var effect : builder.effects.values()) {
                event.entity.addEffect(new MobEffectInstance(effect.value, effect.ticks, effect.amplifier));
            }
            if (builder.collected != null) builder.collected.accept(event);
        } catch (RuntimeException error) {
            ConsoleJS.STARTUP.error("MalumJS collection callback failed for " + builder.id, error);
        } finally {
            builder.collecting = false;
        }
    }

    public SpiritBuilder(ResourceLocation id) {
        super(id);
        if (!id.getPath().matches("[a-z0-9_]+_spirit")) {
            throw new IllegalArgumentException("Expected <name>_spirit with lowercase letters, digits or underscores: " + id);
        }
        key = id.getPath().substring(0, id.getPath().length() - "_spirit".length());
        texture("malum:item/spirit_shard");
        tag(ResourceLocation.parse("malum:aspected_spirits"));
        color(0, (stack, index) -> tintColor);
    }

    private SimpleColor tintColor = new SimpleColor(primary);

    @Info("精魂粒子、物品和文字主色，使用 0xRRGGBB。")
    public SpiritBuilder primaryColor(int rgb) {
        primary = rgb & 0xFFFFFF;
        tintColor = new SimpleColor(primary);
        return this;
    }

    @Info("精魂粒子的渐变副色，使用 0xRRGGBB。")
    public SpiritBuilder secondaryColor(int rgb) { secondary = rgb & 0xFFFFFF; return this; }

    @Info("图腾模型与发光纹理使用的原生精魂名称，默认为 arcane。")
    public SpiritBuilder totemStyle(String name) {
        if (!STYLES.contains(name)) throw new IllegalArgumentException("Unknown Malum totem style: " + name);
        style = name;
        return this;
    }

    @Info("设置精魂物品的风味文本，默认使用精魂短名。")
    public SpiritBuilder flavour(String text) { flavour = text; return this; }

    @Override
    public void createAdditionalObjects() {
        var previous = BUILDERS.putIfAbsent(key, this);
        if (previous != null && previous != this) {
            throw new IllegalArgumentException("Duplicate Malum spirit: " + previous.id + " and " + id);
        }
    }

    // 此时启动脚本已执行，灵灾尚未创建图腾和精魂微粒的方块状态。
    @SubscribeEvent
    public static void install(NewRegistryEvent event) {
        if (BUILDERS.isEmpty()) return;
        var registry = SpiritTypeRegistry.SPIRITS;
        var values = new ArrayList<MalumSpiritType>();
        for (String name : SpiritTypeRegistry.SPIRIT_TYPE_PROPERTY.getPossibleValues()) {
            values.add(registry.get(name));
        }
        for (var builder : BUILDERS.values()) {
            if (registry.containsKey(builder.key)) {
                throw new IllegalArgumentException("Malum spirit already registered: " + builder.id);
            }
            if (builder.collected != null || !builder.effects.isEmpty()) EquipmentHooks.enableCollection();
            builder.type = new ScriptSpirit(builder);
            values.add(builder.type);
        }
        var property = new SpiritTypeProperty("spirit_type", values);
        BUILDERS.values().forEach(builder -> SpiritTypeRegistry.register(builder.type));
        SpiritTypeRegistry.SPIRIT_TYPE_PROPERTY = property;
    }

    @Override
    public Item createObject() {
        if (type == null) throw new IllegalStateException("Malum spirit was not registered: " + id);
        return new SpiritShardItem(createItemProperties(), type);
    }

    static final class ScriptSpirit extends MalumSpiritType {
        final String dropKey;
        private final ResourceLocation glow;

        ScriptSpirit(SpiritBuilder builder) {
            super(builder.key, new SpiritVisualMotif(new Color(builder.primary), new Color(builder.secondary),
                    0.8f, Easing.LINEAR), () -> (SpiritShardItem) builder.get(), new Color(builder.primary));
            dropKey = builder.id.getNamespace() + ":" + identifier;
            glow = ResourceLocation.parse("malum:textures/vfx/totem_poles/" + builder.style + "_glow.png");
        }

        @Override
        public ResourceLocation getTotemGlowTexture() { return glow; }
    }

    @Override
    public void generateLang(LangEventJS lang) {
        super.generateLang(lang);
        lang.add("malum", type.getSpiritDescription(), displayName == null ? key : displayName.getString());
        lang.add("malum", type.getSpiritFlavourText(), flavour == null ? key : flavour);
    }

    @Override
    public void generateAssetJsons(AssetJsonGenerator generator) {
        super.generateAssetJsons(generator);
        // 同一方块的所有新增变体一次写入，保留其他资源包中的原生变体。
        if (BUILDERS.values().iterator().next() != this) return;
        for (String wood : new String[]{"runewood", "soulwood"}) {
            String block = wood + "_totem_pole";
            var variants = new JsonObject();
            for (var builder : BUILDERS.values()) {
                int angle = 0;
                for (String facing : new String[]{"north", "east", "south", "west"}) {
                    var model = new JsonObject();
                    model.addProperty("model", "malum:block/" + block + "_" + builder.style);
                    if (angle != 0) model.addProperty("y", angle);
                    variants.add("facing=" + facing + ",spirit_type=" + builder.key, model);
                    angle += 90;
                }
            }
            var state = new JsonObject();
            state.add("variants", variants);
            generator.json(ResourceLocation.parse("malum:blockstates/" + block), state);
        }
    }
}
