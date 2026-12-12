package io.github.error1688.dsassistant;

import io.github.error1688.dsassistant.ui.ConfigScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(DsAssistantMod.MOD_ID)
public class DsAssistantMod {
    public static final String MOD_ID = "dsassistant";
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    public DsAssistantMod(FMLJavaModLoadingContext context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Client.register(context));
    }

    private static final class Client {
        static void register(FMLJavaModLoadingContext context) {
            context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory(ConfigScreen::new));
            LOGGER.info("DS 助手已加载");
        }
    }
}
