package io.github.error1688.dsassistant.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.chat.*;
import io.github.error1688.dsassistant.chat.ReplyCoordinator.*;
import net.minecraft.commands.Commands;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.io.IOException;
import java.util.function.Consumer;
import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static io.github.error1688.dsassistant.chat.AiReplySender.notice;
import static net.minecraft.commands.Commands.literal;

@Mod.EventBusSubscriber(modid = DsAssistantMod.MOD_ID, value = Dist.CLIENT)
public final class DsAssistantCommand {
    private DsAssistantCommand() {}

    @SubscribeEvent public static void register(RegisterClientCommandsEvent event) {
        var app = Assistant.INSTANCE;
        var root = literal("dsassistant").executes(ctx -> {
            notice("ask <问题> | reply <玩家> <内容> | history | clear | cancel | model | usage | item | recipe [物品]");
            return 1;
        });
        root.then(literal("ask").then(Commands.argument("question", StringArgumentType.greedyString()).executes(ctx -> {
            app.request(Target.SELF, getString(ctx, "question"), Kind.ASK);
            return 1;
        })));
        root.then(literal("reply").then(Commands.argument("player", StringArgumentType.word())
                .then(Commands.argument("message", StringArgumentType.greedyString()).executes(ctx -> {
                    String player = getString(ctx, "player");
                    if (!player.matches("[a-zA-Z0-9_]{1,16}")) { notice("请输入玩家名"); return 0; }
                    Kind kind = app.rules().mode == ReplyMode.PREVIEW ? Kind.PREVIEW : Kind.DIRECT;
                    app.request(app.target(player), getString(ctx, "message"), kind);
                    return 1;
                }))));
        root.then(literal("usage").executes(ctx -> { notice(app.usage.formatSummary()); return 1; }));
        root.then(literal("cancel").executes(ctx -> {
            app.queue.cancel();
            notice("已取消请求并丢弃待发草稿");
            return 1;
        }));
        root.then(literal("item").executes(ctx -> { GameInfo.item(); return 1; }));
        optional(root, "recipe", GameInfo::recipe);
        optional(root, "history", name -> {
            var history = app.queue.history(app.target(name));
            if (history.isEmpty()) notice("当前会话暂无记录");
            for (var entry : history) notice((entry.role().wireName().equals("user") ? "问  " : "答  ") + entry.content());
        });
        optional(root, "clear", name -> {
            var target = app.target(name);
            app.queue.clear(target);
            notice("已清除会话 · " + target.name());
        });
        optional(root, "model", name -> {
            if (!name.isBlank()) {
                var config = app.config().copy();
                config.rules(app.server()).model = name.strip();
                try { app.save(config); }
                catch (IOException | RuntimeException ex) { notice("模型设置保存失败"); return; }
            }
            notice(app.rules().service + " · " + app.rules().model);
        });
        event.getDispatcher().register(root);
    }

    private static void optional(com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> root,
                                 String name, Consumer<String> action) {
        root.then(literal(name).executes(ctx -> { action.accept(""); return 1; })
                .then(Commands.argument("value", StringArgumentType.greedyString()).executes(ctx -> {
                    action.accept(getString(ctx, "value").strip());
                    return 1;
                })));
    }
}
