package io.github.error1688.dsassistant.ui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.error1688.dsassistant.DsAssistantMod;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 快捷键注册（MOD 总线）。默认：H 开关模组，J 打开配置界面。
 * 按键的按下处理见 {@link KeybindHandler}。
 */
@Mod.EventBusSubscriber(modid = DsAssistantMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class KeyBindings {

    public static final String CATEGORY = "key.category.dsassistant";

    public static final KeyMapping TOGGLE_MOD = new KeyMapping(
            "key.dsassistant.toggle_mod",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            CATEGORY);

    public static final KeyMapping OPEN_CONFIG = new KeyMapping(
            "key.dsassistant.open_config",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_J,
            CATEGORY);

    private KeyBindings() {
    }

    @Mod.EventBusSubscriber(modid = DsAssistantMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(TOGGLE_MOD);
            event.register(OPEN_CONFIG);
        }
    }
}
