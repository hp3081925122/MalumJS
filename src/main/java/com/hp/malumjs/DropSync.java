package com.hp.malumjs;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sammy.malum.config.CommonConfig;
import com.sammy.malum.core.listeners.ReapingDataReloadListener;
import com.sammy.malum.core.listeners.SpiritDataReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.InterModComms;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Supplier;

@Mod.EventBusSubscriber(modid = "malumjs")
public final class DropSync {
    private static final int PART = 24000;
    private static final int MAX_SIZE = 8 * 1024 * 1024;
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.parse("malumjs:drops"), () -> "1",
            NetworkRegistry.acceptMissingOr("1"), NetworkRegistry.acceptMissingOr("1"));
    private static volatile String cached;
    private static volatile JsonObject current;
    private static final StringBuilder pending = new StringBuilder();

    private record Part(boolean first, boolean last, String text) {}

    static void init() {
        CHANNEL.messageBuilder(Part.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((part, buf) -> {
                    buf.writeBoolean(part.first);
                    buf.writeBoolean(part.last);
                    buf.writeUtf(part.text, PART);
                })
                .decoder(buf -> new Part(buf.readBoolean(), buf.readBoolean(), buf.readUtf(PART)))
                .consumerMainThread((part, context) -> receive(part))
                .add();
    }

    static void invalidate() { cached = null; }

    private static String snapshot() {
        var root = new JsonObject();
        root.addProperty("defaults", CommonConfig.USE_DEFAULT_SPIRIT_VALUES.getConfigValue());
        var spirits = new JsonObject();
        SpiritDataReloadListener.SPIRIT_DATA.forEach((entity, data) -> {
            var drops = new JsonObject();
            for (var spirit : data.droppedSpirits) {
                String key = spirit.type instanceof SpiritBuilder.ScriptSpirit custom
                        ? custom.dropKey : spirit.type.identifier;
                int previous = drops.has(key) ? drops.get(key).getAsInt() : 0;
                drops.addProperty(key, previous + spirit.count);
            }
            spirits.add(entity.toString(), drops);
        });
        // 空表显式禁止分类回退，不能被当作未知生物。
        SpiritDataReloadListener.HAS_NO_DATA.forEach(entity -> spirits.add(entity.toString(), new JsonObject()));
        root.add("spirits", spirits);
        var reaping = new JsonObject();
        ReapingDataReloadListener.REAPING_DATA.forEach((entity, data) -> {
            var drops = new JsonArray();
            for (var rule : data) {
                var choices = rule.drop.getItems();
                for (var stack : choices) {
                    if (stack.isEmpty()) continue;
                    var row = new JsonObject();
                    row.addProperty("item", ForgeRegistries.ITEMS.getKey(stack.getItem()).toString());
                    row.addProperty("chance", rule.chance / choices.length);
                    row.addProperty("min", rule.min);
                    row.addProperty("max", rule.max);
                    drops.add(row);
                }
            }
            reaping.add(entity.toString(), drops);
        });
        root.add("reaping", reaping);
        String text = root.toString();
        if (text.length() <= MAX_SIZE) return text;
        com.mojang.logging.LogUtils.getLogger().warn("MalumJS drop snapshot exceeds the size limit");
        return "{}";
    }

    @SubscribeEvent
    public static void sync(OnDatapackSyncEvent event) {
        var players = event.getPlayer() == null ? event.getPlayerList().getPlayers() : List.of(event.getPlayer());
        if (event.getPlayer() == null) invalidate();
        for (var player : players) {
            if (!CHANNEL.isRemotePresent(player.connection.connection)) continue;
            if (cached == null) cached = snapshot();
            String text = cached;
            var destination = PacketDistributor.PLAYER.with(() -> player);
            for (int i = 0; i < text.length(); i += PART) {
                int end = Math.min(text.length(), i + PART);
                CHANNEL.send(destination, new Part(i == 0, end == text.length(), text.substring(i, end)));
            }
        }
    }

    private static void receive(Part part) {
        if (part.first) pending.setLength(0);
        if (pending.length() + part.text.length() > MAX_SIZE) {
            pending.setLength(0);
            return;
        }
        pending.append(part.text);
        if (!part.last) return;
        try {
            var snapshot = JsonParser.parseString(pending.toString()).getAsJsonObject();
            current = snapshot.has("spirits") && snapshot.has("reaping") ? snapshot : null;
        } catch (RuntimeException error) {
            current = null;
            com.mojang.logging.LogUtils.getLogger().warn("Invalid MalumJS drop snapshot", error);
        } finally {
            pending.setLength(0);
        }
    }

    @Mod.EventBusSubscriber(modid = "malumjs", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Integration {
        @SubscribeEvent
        public static void publish(InterModEnqueueEvent event) {
            InterModComms.sendTo("jei_malum", "malumjs_drops_v1", () -> (Supplier<JsonObject>) () -> current);
        }
    }

    @Mod.EventBusSubscriber(modid = "malumjs", value = Dist.CLIENT)
    public static final class Client {
        @SubscribeEvent
        public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
            current = null;
            pending.setLength(0);
        }
    }
}
