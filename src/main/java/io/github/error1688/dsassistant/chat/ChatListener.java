package io.github.error1688.dsassistant.chat;

import io.github.error1688.dsassistant.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 监听客户端收到的聊天消息：
 * <ul>
 *   <li>AUTO_REPLY —— 命中名单时直接发起 AI 自动回复</li>
 *   <li>CLICKABLE_REPLY —— 在消息后追加"[AI回复]"点击组件</li>
 * </ul>
 * 自己发出的消息回显通过本地玩家名过滤（不再依赖旧版全局静态标志位）。
 */
@Mod.EventBusSubscriber(modid = io.github.error1688.dsassistant.DsAssistantMod.MOD_ID, value = Dist.CLIENT)
public final class ChatListener {

    /** 匹配 "<玩家名> 内容" 形式的原版风格聊天行。 */
    private static final Pattern PLAYER_CHAT_PATTERN = Pattern.compile("^<(.+?)> (.*)$");

    @SubscribeEvent
    public static void onClientChatReceived(ClientChatReceivedEvent event) {
        if (!ClientConfig.get().enabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }

        Matcher matcher = PLAYER_CHAT_PATTERN.matcher(event.getMessage().getString());
        if (!matcher.matches()) {
            return;
        }
        String playerName = matcher.group(1);
        String content = matcher.group(2);

        // 忽略自己发言的回显，避免自我循环
        if (playerName.equals(mc.player.getGameProfile().getName())) {
            return;
        }
        if (!ClientConfig.get().isPlayerAllowed(playerName)) {
            return;
        }

        ReplyMode mode = ClientConfig.get().mode();
        if (mode.isAutoReply()) {
            AiReplySender.requestAutoReply(playerName, content);
        } else {
            event.setMessage(AiReplySender.appendClickableReply(event.getMessage(), playerName, content));
        }
    }
}
