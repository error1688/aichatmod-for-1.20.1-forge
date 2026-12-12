package io.github.error1688.dsassistant.chat;

import java.util.LinkedHashMap;
import java.util.UUID;
import io.github.error1688.dsassistant.chat.ReplyCoordinator.Target;

/** 每个聊天按钮只消费一次，消息正文只保存在当前连接内。 */
public final class MessageActions {
    public record Message(Target target, String text) {}
    private final LinkedHashMap<String, Message> actions = new LinkedHashMap<>();

    public String add(Target target, String text) {
        String id = UUID.randomUUID().toString();
        var message = new Message(target, text);
        actions.put("reply:" + id, message);
        actions.put("translate:" + id, message);
        while (actions.size() > 256) actions.remove(actions.keySet().iterator().next());
        return id;
    }

    public Message take(String id, boolean translate) {
        return actions.remove((translate ? "translate:" : "reply:") + id);
    }

    public void clear() { actions.clear(); }
}
