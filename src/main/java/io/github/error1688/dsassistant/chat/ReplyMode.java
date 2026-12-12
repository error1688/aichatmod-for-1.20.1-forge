package io.github.error1688.dsassistant.chat;

/**
 * 模组工作模式。
 */
public enum ReplyMode {

    AUTO_REPLY("自动回复"),
    CLICKABLE_REPLY("点击即发"),
    PREVIEW("点击预览");

    private final String displayName;

    ReplyMode(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isAutoReply() {
        return this == AUTO_REPLY;
    }
}
