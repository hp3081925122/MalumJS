package com.hp.malumjs;

import com.sammy.malum.common.entity.bolt.AbstractBoltProjectileEntity;
import com.sammy.malum.common.entity.bolt.AuricFlameBoltEntity;
import com.sammy.malum.common.entity.bolt.DrainingBoltEntity;
import com.sammy.malum.common.entity.bolt.HexBoltEntity;
import com.sammy.malum.common.item.curiosities.weapons.staff.AbstractStaffItem;
import com.sammy.malum.registry.common.item.ItemRegistry;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import team.lodestar.lodestone.registry.common.LodestoneAttributeRegistry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = "malumjs")
public final class SpellBolts {
    private static final String PROFILE = "malumjs_bolt";
    private static final Map<String, Builder> TYPES = new LinkedHashMap<>();
    private static boolean launching;
    private static boolean hasFlightCallbacks;

    static {
        for (String style : new String[]{"hex", "auric", "draining"}) {
            TYPES.put("malum:" + style, new Builder("malum:" + style).style(style));
        }
    }

    public static final class Registration extends EventJS {
        @Info("创建可供多把法杖共用的法术弹，编号应含命名空间。")
        public Builder create(String name) {
            String id = ResourceLocation.parse(name).toString();
            var builder = new Builder(id);
            if (TYPES.putIfAbsent(id, builder) != null) throw new IllegalArgumentException("Duplicate Malum bolt: " + id);
            return builder;
        }
    }

    static Builder require(String id) {
        var type = TYPES.get(id);
        if (type == null) throw new IllegalArgumentException("Unknown Malum bolt: " + id);
        return type;
    }

    public static final class Builder {
        private final String id;
        private String style = "hex";
        private float velocity = 3;
        private float inaccuracy;
        private float multiplier = 1;
        private Consumer<Context> launch, hit, block, flight;
        private int interval;

        private Builder(String id) { this.id = id; }

        @Info("选择灵灾原生弹体及其命中特性，可选 hex、auric、draining。")
        public Builder style(String name) {
            if (!name.equals("hex") && !name.equals("auric") && !name.equals("draining")) {
                throw new IllegalArgumentException("Unknown Malum bolt style: " + name);
            }
            style = name;
            return this;
        }

        @Info("设置发射速度，必须是正的有限数。")
        public Builder velocity(float value) {
            if (!Float.isFinite(value) || value <= 0) throw new IllegalArgumentException("Invalid bolt velocity");
            velocity = value;
            return this;
        }

        @Info("设置原版投射物随机偏移量，零为无偏移。")
        public Builder inaccuracy(float value) {
            if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid bolt inaccuracy");
            inaccuracy = value;
            return this;
        }

        @Info("按施法者实际魔法伤害属性计算每发伤害。")
        public Builder damageMultiplier(float value) {
            if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid bolt damage multiplier");
            multiplier = value;
            return this;
        }

        @Info("每个新弹体加入服务端世界时触发，区块重载时跳过。")
        public Builder onLaunch(Consumer<Context> fn) { launch = fn; return this; }
        @Info("每隔指定刻数执行飞行回调，延迟发射和消散阶段不执行。")
        public Builder onFlight(int ticks, Consumer<Context> fn) {
            if (ticks < 1) throw new IllegalArgumentException("Bolt flight interval must be positive");
            interval = ticks;
            flight = fn;
            hasFlightCallbacks = true;
            return this;
        }
        @Info("原生法术弹成功伤害生物后触发。")
        public Builder onHit(Consumer<Context> fn) { hit = fn; return this; }
        @Info("原生法术弹确认撞击方块后触发。")
        public Builder onBlockHit(Consumer<Context> fn) { block = fn; return this; }

        AbstractStaffItem visualStaff() {
            return (AbstractStaffItem) switch (style) {
                case "auric" -> ItemRegistry.STAFF_OF_THE_AURIC_FLAME.get();
                case "draining" -> ItemRegistry.EROSION_SCEPTER.get();
                default -> ItemRegistry.MNEMONIC_HEX_STAFF.get();
            };
        }

        boolean fire(LivingEntity caster, ItemStack stack, Vec3 pos, float offset, int delay) {
            var level = caster.level();
            if (level.isClientSide || launching) return false;
            float damage = (float) caster.getAttributeValue(LodestoneAttributeRegistry.MAGIC_DAMAGE.get()) * multiplier;
            if (!Float.isFinite(damage) || damage < 0) throw new IllegalArgumentException("Invalid Malum bolt damage");
            AbstractBoltProjectileEntity bolt = switch (style) {
                case "auric" -> new AuricFlameBoltEntity(level, pos.x, pos.y, pos.z);
                case "draining" -> new DrainingBoltEntity(level, pos.x, pos.y, pos.z);
                default -> new HexBoltEntity(level, pos.x, pos.y, pos.z);
            };
            bolt.setData(caster, damage, delay);
            bolt.setItem(stack);
            bolt.getPersistentData().putString(PROFILE, id);
            bolt.shootFromRotation(caster, caster.getXRot(), caster.getYRot() + offset, 0, velocity, inaccuracy);
            return level.addFreshEntity(bolt);
        }
    }

    public static final class Context extends EventJS {
        public final AbstractBoltProjectileEntity projectile;
        public final Level level;
        public final String type;
        public final LivingEntity caster;
        public final ItemStack stack;
        public final Vec3 position;
        public final LivingEntity target;
        public final BlockHitResult blockHit;

        private Context(AbstractBoltProjectileEntity bolt, String id, HitResult result) {
            projectile = bolt;
            level = bolt.level();
            type = id;
            caster = bolt.getOwner() instanceof LivingEntity owner ? owner : null;
            stack = bolt.getItem().copy();
            position = result == null ? bolt.position() : result.getLocation();
            target = result instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living ? living : null;
            blockHit = result instanceof BlockHitResult block ? block : null;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void join(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof AbstractBoltProjectileEntity bolt)
                || event.getLevel().isClientSide || event.loadedFromDisk() || launching) return;
        launching = true;
        try {
            dispatch(bolt, null);
        } finally {
            launching = false;
        }
    }

    public static void flight(AbstractBoltProjectileEntity bolt) {
        if (!hasFlightCallbacks || bolt.level().isClientSide || bolt.fadingAway || bolt.spawnDelay > 0
                || bolt.age <= 0 || bolt.isRemoved()) return;
        var type = TYPES.get(bolt.getPersistentData().getString(PROFILE));
        if (type == null || type.flight == null || bolt.age % type.interval != 0) return;
        invoke(type.flight, new Context(bolt, type.id, null));
    }

    private static void invoke(Consumer<Context> fn, Context context) {
        try {
            fn.accept(context);
        } catch (RuntimeException error) {
            ConsoleJS.STARTUP.error("MalumJS bolt callback failed for " + context.type, error);
        }
    }

    public static void dispatch(AbstractBoltProjectileEntity bolt, HitResult result) {
        if (bolt.level().isClientSide) return;
        String id = bolt.getPersistentData().getString(PROFILE);
        if (id.isEmpty()) {
            if (bolt instanceof AuricFlameBoltEntity) id = "malum:auric";
            else if (bolt instanceof DrainingBoltEntity) id = "malum:draining";
            else if (bolt instanceof HexBoltEntity) id = "malum:hex";
            else return;
        }
        var type = TYPES.get(id);
        boolean entity = result instanceof EntityHitResult;
        EventHandler event = result == null ? MalumEvents.LAUNCH : entity ? MalumEvents.BOLT_HIT : MalumEvents.BLOCK_HIT;
        Consumer<Context> fn = type == null ? null : result == null ? type.launch : entity ? type.hit : type.block;
        if (fn == null && !event.hasListeners()) return;
        var context = new Context(bolt, id, result);
        if (fn != null) invoke(fn, context);
        if (event.hasListeners()) event.post(context);
    }
}
