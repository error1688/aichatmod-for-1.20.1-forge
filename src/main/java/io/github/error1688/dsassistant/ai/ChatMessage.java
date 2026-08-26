package io.github.error1688.dsassistant.ai;

import com.google.gson.JsonObject;

/**
 * 对话历史中的一条消息（结构化存储，替代旧的 "role:content" 字符串拼接）。
 *
 * @param role    OpenAI 兼容接口的角色名："user" 或 "assistant"
 * @param content 消息内容
 */
public record ChatMessage(Role role, String content) {

    public enum Role {
        USER("user"), ASSISTANT("assistant");

        private final String wireName;

        Role(String wireName) {
            this.wireName = wireName;
        }

        public String wireName() {
            return wireName;
        }
    }

    public static ChatMessage user(String content) {
        return new ChatMessage(Role.USER, content);
    }

    public static ChatMessage assistant(String content) {
        return new ChatMessage(Role.ASSISTANT, content);
    }

    /** 序列化为请求 JSON 中的一个 message 对象。 */
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("role", role.wireName());
        json.addProperty("content", content);
        return json;
    }
}
