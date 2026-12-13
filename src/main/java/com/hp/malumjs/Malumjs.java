package com.hp.malumjs;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod("malumjs")
@Mod.EventBusSubscriber(modid = "malumjs")
public final class Malumjs {
    public Malumjs() {
        DropSync.init();
    }

    // 灵灾不会主动清空旧的仪式材料，先撤回上一轮脚本修改。
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void beforeReload(AddReloadListenerEvent event) {
        event.addListener((ResourceManagerReloadListener) manager -> MalumData.restoreRituals());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterReload(AddReloadListenerEvent event) {
        event.addListener((ResourceManagerReloadListener) manager -> {
            MalumPlugin.SPIRITS.post(new MalumData.Spirits(event.getConditionContext()));
            MalumPlugin.REAPING.post(new MalumData.Reaping(event.getConditionContext()));
            MalumPlugin.CONVERSION.post(new MalumData.Conversions());
            MalumPlugin.RITUAL.post(new MalumData.Rituals());
            DropSync.invalidate();
        });
    }
}
