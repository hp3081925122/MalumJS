package com.hp.malumjs;

import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.recipe.schema.RegisterRecipeSchemasEvent;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.util.ClassFilter;

public final class MalumPlugin extends KubeJSPlugin {
    static final EventGroup GROUP = EventGroup.of("MalumEvents");
    static final EventHandler SPIRITS = GROUP.server("spiritDrops", () -> MalumData.Spirits.class);
    static final EventHandler REAPING = GROUP.server("reaping", () -> MalumData.Reaping.class);
    static final EventHandler CONVERSION = GROUP.server("malignantConversion", () -> MalumData.Conversions.class);
    static final EventHandler RITUAL = GROUP.server("ritualRecipes", () -> MalumData.Rituals.class);
    static final EventHandler RITES = GROUP.startup("totemicRites", () -> TotemRites.Registration.class);
    static final EventHandler RITUALS = GROUP.startup("rituals", () -> PlinthRituals.Registration.class);
    static final EventHandler ACTIVATE = GROUP.server("riteActivate", () -> TotemRites.Context.class);
    static final EventHandler EXECUTE = GROUP.server("riteExecute", () -> TotemRites.Context.class).hasResult();
    static final EventHandler START = GROUP.server("ritualStart", () -> PlinthRituals.Context.class);
    static final EventHandler FINISH = GROUP.server("ritualComplete", () -> PlinthRituals.Context.class);
    static final EventHandler INTERRUPT = GROUP.server("ritualInterrupt", () -> PlinthRituals.Context.class);

    @Override
    public void afterInit() {
        SpiritBuilder.resolveEffects();
        if (MalumEvents.BOLTS.hasListeners()) MalumEvents.BOLTS.post(new SpellBolts.Registration());
        StaffBuilder.resolveBolts();
        // 此时原版、模组及脚本注册的物品均已就绪。
        if (RITES.hasListeners()) {
            var rites = new TotemRites.Registration();
            RITES.post(rites);
            rites.install();
        }
        if (RITUALS.hasListeners()) {
            var rituals = new PlinthRituals.Registration();
            RITUALS.post(rituals);
            rituals.install();
        }
    }

    @Override
    public void init() {
        EquipmentBuilders.register();
        dev.latvian.mods.kubejs.registry.RegistryInfo.ENCHANTMENT.addType("malum:soul", SoulEnchantmentBuilder.class, SoulEnchantmentBuilder::new);
        dev.latvian.mods.kubejs.registry.RegistryInfo.ITEM.addType("malum:spirit", SpiritBuilder.class, SpiritBuilder::new);
    }

    @Override
    public void registerEvents() {
        MalumEvents.register();
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient()) {
            com.hp.malumjs.client.CodexEvent.register();
        }
    }

    @Override
    public void registerBindings(BindingsEvent event) {
        event.add("Malum", MalumApi.class);
    }

    @Override
    public void registerRecipeSchemas(RegisterRecipeSchemasEvent event) {
        MalumRecipes.register(event.namespace("malum"));
    }

    @Override
    public void registerClasses(ScriptType type, ClassFilter filter) {
        filter.allow("com.hp.malumjs");
    }
}
