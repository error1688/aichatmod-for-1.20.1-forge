package io.github.error1688.dsassistant.chat;

import io.github.error1688.dsassistant.chat.ReplyCoordinator.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.*;

public final class AiReplySender implements ReplyCoordinator.Output {
    public static final String PREFIX = "dsassistant-local:";

    public static MutableComponent button(String name, String action, String hint) {
        return Component.literal(" [" + name + "]").setStyle(Style.EMPTY.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, PREFIX + action))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hint))));
    }
    private static void display(Component message) {
        var mc = Minecraft.getInstance();
        if (mc.player != null) mc.gui.getChat().addMessage(Component.literal("[DS] ")
                .withStyle(ChatFormatting.GOLD).append(message));
    }
    public static void notice(String text) { display(Component.literal(text).withStyle(ChatFormatting.WHITE)); }
    @Override public void local(String text) { notice(text); }
    @Override public boolean valid(Target target, Kind kind) {
        var assistant = Assistant.INSTANCE;
        if (!assistant.connected() || !assistant.config().enabled) return false;
        if (kind == Kind.ASK || kind == Kind.TRANSLATE) return true;
        if (target.id().startsWith("name/")) return kind != Kind.AUTO;
        var player = Minecraft.getInstance().getConnection().getPlayerInfo(target.name());
        return player != null && player.getProfile().getId().toString().equals(target.id());
    }
    @Override public boolean send(String text) {
        var mc = Minecraft.getInstance();
        if (!Assistant.INSTANCE.connected()) return false;
        mc.player.connection.sendChat(text);
        return true;
    }
    @Override public void show(Draft draft) {
        display(Component.literal("回复 " + draft.target().name() + "  ·  " + ReplyPolicy.clean(draft.question(), 80))
                .withStyle(ChatFormatting.GRAY).append(Component.literal("\n" + draft.answer()).withStyle(ChatFormatting.WHITE))
                .append(button("发送到公屏", "send:" + draft.id(), "以你的身份公开发送"))
                .append(button("编辑", "edit:" + draft.id(), "修改草稿后确认发送"))
                .append(button("重新生成", "regen:" + draft.id(), "再次请求模型"))
                .append(button("丢弃", "drop:" + draft.id(), "丢弃草稿")));
    }
}
