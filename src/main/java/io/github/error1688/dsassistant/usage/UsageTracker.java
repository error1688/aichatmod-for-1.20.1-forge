package io.github.error1688.dsassistant.usage;

import com.google.gson.Gson;
import io.github.error1688.dsassistant.config.SettingsStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.TreeMap;

/** 所有持久化操作由请求工作线程执行。按本地日期统计实际 HTTP 尝试。 */
public final class UsageTracker {
    private final Path file;
    private final Gson gson = new Gson();
    private final Ledger ledger;
    private volatile String summary = "今日暂无请求";
    private volatile boolean writeFailed;

    public static final class Day {
        public long requests, automatic, tokens, failures, retries;
    }

    private static final class Ledger {
        TreeMap<String, Day> days = new TreeMap<>();
    }

    public UsageTracker(Path dir) {
        file = dir.resolve("dsassistant_usage.json");
        Ledger saved;
        try {
            saved = Files.exists(file) ? gson.fromJson(Files.readString(file), Ledger.class) : new Ledger();
            if (saved == null || saved.days == null || saved.days.containsValue(null)) throw new IOException();
        } catch (IOException | RuntimeException e) {
            saved = new Ledger();
            writeFailed = true;
        }
        ledger = saved;
        updateSummary();
    }

    public synchronized Day today() {
        return ledger.days.computeIfAbsent(LocalDate.now().toString(), key -> new Day());
    }

    public synchronized boolean begin(boolean automatic, int dailyLimit, boolean retry) {
        Day current = today();
        if (automatic && dailyLimit > 0 && (writeFailed || current.automatic >= dailyLimit)) return false;
        current.requests++;
        if (automatic) current.automatic++;
        if (retry) current.retries++;
        persist();
        return true;
    }

    public synchronized void finish(boolean success, long tokens) {
        Day current = today();
        if (!success) current.failures++;
        current.tokens += Math.max(0L, tokens);
        persist();
    }

    private void persist() {
        while (ledger.days.size() > 31) ledger.days.pollFirstEntry();
        if (!writeFailed) {
            try {
                SettingsStore.atomicWrite(file, gson.toJson(ledger));
            } catch (IOException e) {
                writeFailed = true;
            }
        }
        updateSummary();
    }

    private void updateSummary() {
        Day d = today();
        summary = "今日请求 " + d.requests + "，自动 " + d.automatic + "，重试 " + d.retries
                + "，失败 " + d.failures + "，已知 Token " + d.tokens;
    }

    public String formatSummary() {
        return summary + (writeFailed ? "（用量文件异常）" : "");
    }
}
