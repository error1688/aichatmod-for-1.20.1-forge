package io.github.error1688.dsassistant;

import io.github.error1688.dsassistant.config.ClientConfig;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * DS 助手主入口。
 *
 * <p>本模组是纯客户端模组：监听聊天栏消息，调用 OpenAI 兼容接口（默认 DeepSeek）
 * 生成回复。所有客户端逻辑通过 {@code @EventBusSubscriber(Dist.CLIENT)} 的静态
 * 订阅者挂载，主类只负责注册配置与日志，保持极简。</p>
 */
@Mod(DsAssistantMod.MOD_ID)
public class DsAssistantMod {

    public static final String MOD_ID = "dsassistant";
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    public DsAssistantMod() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.spec()));
        LOGGER.info("DS 助手已加载");
    }
}
