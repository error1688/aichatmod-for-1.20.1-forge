package io.github.error1688.dsassistant.chat;

import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.ai.AiChatService;
import io.github.error1688.dsassistant.ai.AiResult;
import io.github.error1688.dsassistant.config.ClientConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

/**
 * 统一的回复投递出口：整个模组只有这一个地方决定"把 AI 回复发到公屏
 * 还是以本地提示展示"，替代旧版散落在三个类里的重复逻辑。
 */
public final class AiReplySender {

    public static final String CHAT_TAG = "[DS助手] ";

    private AiReplySender() {
    }

    /**
     * 将请求结果投递到游戏：成功 → 以本地玩家身份发到聊天栏；
     * 失败 → 仅向本地玩家显示红色错误提示。
     */
    public static void deliver(AiResult result) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (result.isSuccess()) {
            String content = result.content();
            if (content == null || content.isBlank()) {
                showError(mc, "AI 返回内容为空");
                return;
            }
            mc.player.connection.sendChat(content);
        } else {
            showError(mc, result.error());
        }
    }

    public static void showError(Minecraft mc, String message) {
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal(CHAT_TAG + message).withStyle(ChatFormatting.RED), false);
        }
    }

    /** 为聊天消息追加可点击的"[AI回复]"组件。 */
    public static Component appendClickableReply(Component original, String playerName, String content) {
        Component clickable = Component.literal(" [AI回复]")
                .setStyle(Style.EMPTY
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                "/dsassistant reply " + playerName + " " + content))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal("点击获取 AI 回复"))));
        return original.copy().append(clickable);
    }

    /** 自动回复入口：带开关检查与调试日志。 */
    public static void requestAutoReply(String playerName, String content) {
        if (!ClientConfig.get().autoReplyEnabled()) {
            return;
        }
        if (ClientConfig.get().debug()) {
            DsAssistantMod.LOGGER.info("自动回复玩家 {}: {}", playerName, content);
        }
        AiChatService.request(playerName, content, AiReplySender::deliver);
    }
}
