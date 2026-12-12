package io.github.error1688.dsassistant.ai;

import java.util.ArrayList;
import java.util.List;

/** 只在客户端线程提交完整的问答，工作线程读取不可变快照。 */
public final class ConversationHistory {
    private final int limit;
    private final List<ChatMessage> messages = new ArrayList<>();

    public ConversationHistory(int maxMessages) {
        limit = Math.max(2, maxMessages);
    }

    public void append(String question, String reply) {
        messages.add(ChatMessage.user(question));
        messages.add(ChatMessage.assistant(reply));
        if (messages.size() > limit) messages.subList(0, 2).clear();
    }

    public void replace(int turn, String answer) {
        messages.set(turn * 2 + 1, ChatMessage.assistant(answer));
    }

    public void clear() {
        messages.clear();
    }

    public List<ChatMessage> snapshot() {
        return List.copyOf(messages);
    }
}
