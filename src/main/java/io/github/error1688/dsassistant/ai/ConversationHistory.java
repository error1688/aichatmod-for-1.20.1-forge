package io.github.error1688.dsassistant.ai;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 有界、线程安全的对话历史。所有访问都经过同步，
 * 供后台 HTTP 工作线程读写。
 */
public final class ConversationHistory {

    private final int maxMessages;
    private final Deque<ChatMessage> messages = new ArrayDeque<>();

    public ConversationHistory(int maxMessages) {
        this.maxMessages = maxMessages;
    }

    public synchronized void addUser(String content) {
        add(ChatMessage.user(content));
    }

    public synchronized void addAssistant(String content) {
        add(ChatMessage.assistant(content));
    }

    public synchronized void clear() {
        messages.clear();
    }

    /** @return 历史快照；调用方若在快照前已 {@link #addUser}，快照会包含该新消息。 */
    public synchronized List<ChatMessage> snapshot() {
        return new ArrayList<>(messages);
    }

    private void add(ChatMessage message) {
        messages.addLast(message);
        while (messages.size() > maxMessages) {
            messages.removeFirst();
        }
    }
}
