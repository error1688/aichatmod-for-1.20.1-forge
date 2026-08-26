package io.github.error1688.dsassistant.ui;

import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.config.ClientConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 游戏内快捷键按下处理（客户端 tick 中消费点击）。
 */
@Mod.EventBusSubscriber(modid = DsAssistantMod.MOD_ID, value = Dist.CLIENT)
public final class KeybindHandler {

    private KeybindHandler() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }

        while (KeyBindings.TOGGLE_MOD.consumeClick()) {
            boolean newState = !ClientConfig.get().enabled();
            ClientConfig.get().enabledValue().set(newState);
            ClientConfig.get().save(); // 落盘，重启后保留开关状态
            mc.player.displayClientMessage(
                    Component.literal(DsAssistantMod.MOD_ID + ": " + (newState ? "已启用" : "已禁用"))
                            .withStyle(newState ? ChatFormatting.GREEN : ChatFormatting.RED),
                    false);
        }

        while (KeyBindings.OPEN_CONFIG.consumeClick()) {
            mc.setScreen(new ConfigScreen(mc.screen));
        }
    }
}
