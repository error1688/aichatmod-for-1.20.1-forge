package io.github.error1688.dsassistant.chat;

import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.chat.ReplyCoordinator.Kind;
import io.github.error1688.dsassistant.ui.DraftScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DsAssistantMod.MOD_ID, value = Dist.CLIENT)
public final class ChatListener {
    private ChatListener() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void receive(ClientChatReceivedEvent event) {
        var mc = Minecraft.getInstance();
        var app = Assistant.INSTANCE;
        app.sync();
        if (!app.connected() || !app.config().enabled) return;
        var rules = app.rules();
        String name;
        String text;
        if (event instanceof ClientChatReceivedEvent.Player player) {
            var message = player.getPlayerChatMessage();
            if (!message.filterMask().isEmpty() || event.getSender().equals(mc.player.getUUID())) return;
            var info = mc.getConnection().getPlayerInfo(event.getSender());
            if (info == null) return;
            var registry = mc.level.registryAccess().registryOrThrow(Registries.CHAT_TYPE);
            if (registry.get(ChatType.CHAT) != event.getBoundChatType().chatType()) return;
            name = info.getProfile().getName();
            text = message.signedContent();
        } else {
            if (event instanceof ClientChatReceivedEvent.System system && system.isOverlay()) return;
            var parsed = ReplyPolicy.parse(event.getMessage().getString(), rules.template);
            if (parsed == null || mc.getConnection().getPlayerInfo(parsed.name()) == null) return;
            name = parsed.name();
            text = parsed.text();
        }
        String self = mc.player.getGameProfile().getName();
        if (name.equalsIgnoreCase(self) || text.isBlank() || !rules.allowed(name)) return;
        var target = app.target(name);
        boolean matches = rules.matches(self, text);
        var row = Component.empty().append(event.getMessage());
        String id = app.actions.add(target, text);
        if (matches && rules.mode.isAutoReply() && rules.autoReplyEnabled) {
            app.queue.submit(target, text, Kind.AUTO);
        } else if (matches) {
            boolean direct = rules.mode == ReplyMode.CLICKABLE_REPLY;
            row.append(AiReplySender.button(direct ? "点击即发" : "AI 草稿", "reply:" + id,
                    direct ? "生成后直接发到公屏" : "生成后预览并编辑"));
        }
        row.append(AiReplySender.button("译", "translate:" + id, "仅本机显示译文"));
        event.setMessage(row);
        if (app.config().debug) DsAssistantMod.LOGGER.debug("收到聊天事件，规则匹配 {}，待处理 {}", matches, app.queue.pending());
    }

    @SubscribeEvent
    public static void click(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof ChatScreen) || event.getButton() != 0) return;
        var mc = Minecraft.getInstance();
        var style = mc.gui.getChat().getClickedComponentStyleAt(event.getMouseX(), event.getMouseY());
        if (style == null || style.getClickEvent() == null) return;
        var click = style.getClickEvent();
        if (click.getAction() != ClickEvent.Action.SUGGEST_COMMAND || !click.getValue().startsWith(AiReplySender.PREFIX)) return;
        event.setCanceled(true);
        var app = Assistant.INSTANCE;
        app.sync();
        String[] parts = click.getValue().substring(AiReplySender.PREFIX.length()).split(":", 2);
        if (parts.length != 2) return;
        String id = parts[1];
        if (parts[0].equals("reply") || parts[0].equals("translate")) {
            boolean translate = parts[0].equals("translate");
            var message = app.actions.take(id, translate);
            if (message == null) { AiReplySender.notice("消息已处理或已失效"); return; }
            Kind kind = app.rules().mode == ReplyMode.CLICKABLE_REPLY ? Kind.DIRECT : Kind.PREVIEW;
            app.request(message.target(), message.text(), translate ? Kind.TRANSLATE : kind);
            return;
        }
        var draft = app.queue.draft(id);
        if (draft == null) { AiReplySender.notice("草稿已失效"); return; }
        switch (parts[0]) {
            case "send" -> {
                if (!app.queue.sendDraft(id, draft.answer())) AiReplySender.notice("请检查回复内容与玩家在线状态");
            }
            case "edit" -> mc.setScreen(new DraftScreen(event.getScreen(), draft));
            case "regen" -> app.queue.regenerate(id);
            case "drop" -> { app.queue.discard(id); AiReplySender.notice("已丢弃草稿"); }
        }
    }

    @SubscribeEvent public static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        Assistant.INSTANCE.disconnect();
    }
}
