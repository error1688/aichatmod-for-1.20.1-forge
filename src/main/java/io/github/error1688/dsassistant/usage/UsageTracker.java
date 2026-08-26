package io.github.error1688.dsassistant.usage;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 线程安全的 API 用量统计（请求次数与 token 消耗）。
 * 替代旧版非原子的 int 自增实现。单例访问：{@link #get()}。
 */
public final class UsageTracker {

    private static final UsageTracker INSTANCE = new UsageTracker();

    private final AtomicLong totalRequests = new AtomicLong();
    private final AtomicLong totalTokens = new AtomicLong();

    private UsageTracker() {
    }

    public static UsageTracker get() {
        return INSTANCE;
    }

    public void incrementRequests() {
        totalRequests.incrementAndGet();
    }

    public void addTokens(long tokens) {
        totalTokens.addAndGet(tokens);
    }

    public long totalRequests() {
        return totalRequests.get();
    }

    public long totalTokens() {
        return totalTokens.get();
    }

    public void reset() {
        totalRequests.set(0);
        totalTokens.set(0);
    }

    /** 生成一行可展示的统计文本。 */
    public String formatSummary() {
        return "请求次数: " + totalRequests() + " | Token 消耗: " + totalTokens();
    }
}
