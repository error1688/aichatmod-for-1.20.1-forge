package io.github.error1688.dsassistant.ui;

import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.chat.Assistant;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DsAssistantMod.MOD_ID, value = Dist.CLIENT)
public final class KeybindHandler {
    private KeybindHandler() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        var app = Assistant.INSTANCE;
        app.sync();
        if (mc.player == null) return;
        if (mc.screen == null) {
            while (KeyBindings.TOGGLE_MOD.consumeClick()) app.toggle();
            if (KeyBindings.OPEN_CONFIG.consumeClick()) mc.setScreen(new ConfigScreen(null));
        }
        app.queue.tick();
    }
}
