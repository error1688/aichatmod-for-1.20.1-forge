package io.github.error1688.dsassistant.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.ai.AiChatService;
import io.github.error1688.dsassistant.chat.AiReplySender;
import io.github.error1688.dsassistant.config.ClientConfig;
import io.github.error1688.dsassistant.usage.UsageTracker;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端命令（仅本地解析，不会发送到服务器）：
 * <ul>
 *   <li>{@code /dsassistant reply <player> <message>} —— 为指定玩家的消息请求 AI 回复</li>
 *   <li>{@code /dsassistant usage} —— 查看 API 用量统计</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = DsAssistantMod.MOD_ID, value = Dist.CLIENT)
public final class DsAssistantCommand {

    private DsAssistantCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(literal("dsassistant")
                .then(literal("reply")
                        .then(argument("player", StringArgumentType.word())
                                .then(argument("message", StringArgumentType.greedyString())
                                        .executes(context -> {
                                            String player = StringArgumentType.getString(context, "player");
                                            String message = StringArgumentType.getString(context, "message");
                                            AiChatService.request(player, message, AiReplySender::deliver);
                                            return 1;
                                        }))))
                .then(literal("usage")
                        .executes(context -> {
                            context.getSource().sendSuccess(() -> Component.literal(
                                    AiReplySender.CHAT_TAG + UsageTracker.get().formatSummary()), false);
                            return 1;
                        }))
        );
        if (ClientConfig.get().debug()) {
            DsAssistantMod.LOGGER.info("客户端命令 /dsassistant 已注册");
        }
    }

    private static LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> argument(String name, ArgumentType<String> type) {
        return RequiredArgumentBuilder.argument(name, type);
    }
}
