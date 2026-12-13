package com.hp.malumjs;

import com.sammy.malum.common.entity.scythe.ScytheBoomerangEntity;
import com.sammy.malum.common.entity.bolt.AbstractBoltProjectileEntity;
import com.sammy.malum.core.handlers.SoulDataHandler;
import com.sammy.malum.registry.common.DamageTypeTagRegistry;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import dev.latvian.mods.kubejs.misc.BasicEnchantment;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = "malumjs")
public final class EquipmentHooks {
    public enum Kind {
        EQUIP, UNEQUIP, TICK, ATTACK, HURT, KILL, HARVEST, COLLECT, WARD_DAMAGE, WARD_BREAK, WARD_RESTORE, SKILL
    }

    private static final EnumSet<Kind> ACTIVE = EnumSet.noneOf(Kind.class);
    private static final EnumSet<Kind> WORN = EnumSet.noneOf(Kind.class);
    private static final EnumSet<Kind> ENCHANTED = EnumSet.noneOf(Kind.class);
    private final EnumMap<Kind, Consumer<Context>> callbacks = new EnumMap<>(Kind.class);
    private final boolean wearable;
    private final EnumSet<Kind> running = EnumSet.noneOf(Kind.class);

    EquipmentHooks(boolean wearable) {
        this.wearable = wearable;
    }

    void add(Kind kind, Consumer<Context> callback) {
        callbacks.put(kind, callback);
        ACTIVE.add(kind);
        if (wearable) WORN.add(kind);
    }

    public static boolean active(Kind kind) { return ACTIVE.contains(kind); }

    public static final class Context {
        public final LivingEntity entity;
        public final ItemStack stack;
        public final SlotContext slot;
        public final LivingEntity target;
        public final DamageSource source;
        public final float damage;
        public final Object event;
        public final int enchantmentLevel;

        private Context(LivingEntity entity, ItemStack stack, SlotContext slot, LivingEntity target,
                        DamageSource source, float damage, Object event) {
            this(entity, stack, slot, target, source, damage, event, 0);
        }

        private Context(LivingEntity entity, ItemStack stack, SlotContext slot, LivingEntity target,
                        DamageSource source, float damage, Object event, int enchantmentLevel) {
            this.enchantmentLevel = enchantmentLevel;
            this.entity = entity;
            this.stack = stack;
            this.slot = slot;
            this.target = target;
            this.source = source;
            this.damage = damage;
            this.event = event;
        }
    }

    void slot(Kind kind, SlotContext slot, ItemStack stack) {
        if (!slot.cosmetic() && !slot.entity().level().isClientSide && callbacks.containsKey(kind)) {
            invoke(kind, new Context(slot.entity(), stack, slot, null, null, 0, null));
        }
    }

    void addEnchantment(Kind kind, Consumer<Context> callback) {
        add(kind, callback);
        ENCHANTED.add(kind);
    }

    void skill(LivingEntity player, ItemStack stack) {
        invoke(Kind.SKILL, new Context(player, stack, null, null, null, 0, null));
    }

    private void invoke(Kind kind, Context context) {
        var callback = callbacks.get(kind);
        // 只阻止同类回调递归，攻击回调造成击杀时仍可触发击杀回调。
        if (callback == null || !running.add(kind)) return;
        try {
            callback.accept(context);
        } catch (RuntimeException error) {
            ConsoleJS.STARTUP.error("MalumJS callback failed for " + context.stack + " (" + kind + ")", error);
        } finally {
            running.remove(kind);
        }
    }

    private static void dispatch(Kind kind, LivingEntity entity, ItemStack weapon, LivingEntity target,
                                 DamageSource source, float damage, Object event) {
        if (!active(kind) || entity == null || entity.level().isClientSide) return;
        if (weapon.getItem() instanceof EquipmentBuilders.ScriptScythe scythe) {
            scythe.hooks().invoke(kind, new Context(entity, weapon, null, target, source, damage, event));
        }
        if (ENCHANTED.contains(kind) && !weapon.isEmpty()) {
            weapon.getAllEnchantments().forEach((enchantment, level) -> {
                if (level > 0 && enchantment instanceof BasicEnchantment basic
                        && basic.enchantmentBuilder instanceof SoulEnchantmentBuilder builder
                        && builder.hooks.callbacks.containsKey(kind)) {
                    builder.hooks.invoke(kind, new Context(entity, weapon, null, target, source, damage, event, level));
                }
            });
        }
        if (!WORN.contains(kind)) return;
        CuriosApi.getCuriosInventory(entity).ifPresent(inventory -> {
            var equipped = inventory.findCurios(stack -> stack.getItem() instanceof EquipmentBuilders.Wearable item
                    && item.hooks().callbacks.containsKey(kind));
            for (var result : equipped) {
                if (result.slotContext().cosmetic()) continue;
                var item = (EquipmentBuilders.Wearable) result.stack().getItem();
                item.hooks().invoke(kind, new Context(entity, result.stack(), result.slotContext(), target, source, damage, event));
            }
        });
    }

    private static ItemStack weapon(LivingEntity entity, DamageSource source) {
        var direct = source.getDirectEntity();
        if (direct instanceof AbstractBoltProjectileEntity bolt) return bolt.getItem();
        if (direct instanceof ScytheBoomerangEntity boomerang) return boomerang.getItem();
        // 灵灾近战镰刀与横扫通过 DamageTypeHelper 构造伤害源时直接实体为空，需按镰刀伤害标签放行。
        if (direct != entity && !(direct == null && source.is(DamageTypeTagRegistry.IS_SCYTHE))) {
            return ItemStack.EMPTY;
        }
        return SoulDataHandler.getSoulHunterWeapon(source, entity);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurt(LivingHurtEvent event) {
        if ((!active(Kind.ATTACK) && !active(Kind.HURT)) || event.getAmount() <= 0 || event.getEntity().level().isClientSide) return;
        var victim = event.getEntity();
        var source = event.getSource();
        var attacker = source.getEntity() instanceof LivingEntity living ? living : null;
        if (attacker != null && active(Kind.ATTACK)) {
            dispatch(Kind.ATTACK, attacker, weapon(attacker, source), victim, source, event.getAmount(), null);
        }
        dispatch(Kind.HURT, victim, ItemStack.EMPTY, attacker, source, event.getAmount(), null);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void kill(LivingDeathEvent event) {
        if (!active(Kind.KILL) || event.getEntity().level().isClientSide) return;
        var source = event.getSource();
        if (source.getEntity() instanceof LivingEntity attacker) {
            dispatch(Kind.KILL, attacker, weapon(attacker, source), event.getEntity(), source, 0, null);
        }
    }

    public static void harvest(MalumEvents.Harvest event, ItemStack weapon) {
        dispatch(Kind.HARVEST, event.attacker, weapon, event.target, null, 0, event);
    }

    public static void collected(MalumEvents.Collected event) {
        SpiritBuilder.collect(event);
        dispatch(Kind.COLLECT, event.entity, ItemStack.EMPTY, null, null, 0, event);
    }

    static void enableCollection() {
        ACTIVE.add(Kind.COLLECT);
    }

    public static void ward(Kind kind, MalumEvents.Ward event) {
        var hit = event instanceof MalumEvents.WardDamage damage ? damage : null;
        dispatch(kind, event.player, ItemStack.EMPTY, null, hit == null ? null : hit.source, hit == null ? 0 : hit.damage, event);
    }
}
