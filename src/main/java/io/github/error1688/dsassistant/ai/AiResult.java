package io.github.error1688.dsassistant.ai;

import javax.annotation.Nullable;

/**
 * 一次 AI 请求的最终结果：成功时带 {@code content}，失败时带
 * 用户可读的 {@code error} 文案。二者的 null 与否互斥。
 */
public record AiResult(@Nullable String content, @Nullable String error) {

    public static AiResult ok(String content) {
        return new AiResult(content, null);
    }

    public static AiResult fail(String error) {
        return new AiResult(null, error);
    }

    public boolean isSuccess() {
        return error == null;
    }
}
