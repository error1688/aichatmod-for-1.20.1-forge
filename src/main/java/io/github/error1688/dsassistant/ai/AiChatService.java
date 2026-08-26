package io.github.error1688.dsassistant.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.config.ApiCredentialsStore;
import io.github.error1688.dsassistant.config.ClientConfig;
import io.github.error1688.dsassistant.usage.UsageTracker;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * AI 聊天服务：组装请求、调用 OpenAI 兼容接口（默认 DeepSeek）、
 * 解析响应并维护对话历史。
 *
 * <p>请求在后台守护线程执行，结果通过 {@code callback} 回传到主线程，
 * 修复了旧版回调从未被调用的问题。调用方只关心 {@link AiResult}。</p>
 */
public final class AiChatService {

    /** 对话历史保留的消息条数上限（user + assistant 各计一条）。 */
    private static final int MAX_HISTORY_MESSAGES = 20;
    /** 单次回复的最大字符数，超出则智能截断。 */
    private static final int MAX_RESPONSE_LENGTH = 256;
    /** 失败重试次数（首次尝试之外）。 */
    private static final int RETRIES = 1;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private static final ExecutorService WORKERS = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "dsassistant-ai-worker");
        thread.setDaemon(true);
        return thread;
    });

    private static final ConversationHistory HISTORY = new ConversationHistory(MAX_HISTORY_MESSAGES);
    private static volatile Personality lastPersonality;

    private AiChatService() {
    }

    /**
     * 发起一次 AI 请求。历史记录在后台线程维护；人格切换时自动清空历史。
     *
     * @param playerName 触发消息的玩家名（仅用于拼装上下文）
     * @param message    玩家消息
     * @param callback   主线程回调，永远会被调用一次（成功或失败）
     */
    public static void request(String playerName, String message, Consumer<AiResult> callback) {
        clearHistoryIfPersonalityChanged();
        WORKERS.submit(() -> Minecraft.getInstance().execute(() ->
                callback.accept(executeWithRetry(playerName, message))));
    }

    // ------------------------------------------------------------------
    // 请求流程
    // ------------------------------------------------------------------

    private static AiResult executeWithRetry(String playerName, String message) {
        ApiCredentialsStore.Credentials credentials = ApiCredentialsStore.load();
        if (credentials.apiKey().isEmpty()) {
            return AiResult.fail("请先在 config/dsassistant_credentials.json 中设置 API 密钥");
        }
        String apiKey = credentials.apiKey();
        String url = credentials.apiUrl();

        HISTORY.addUser("玩家 " + playerName + " 说：" + message);

        AtomicInteger attemptsLeft = new AtomicInteger(RETRIES);
        while (true) {
            try {
                HttpResponse<String> response = HTTP.send(buildRequest(url, apiKey), HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    DsAssistantMod.LOGGER.warn("API 返回错误码 {}: {}", response.statusCode(), response.body());
                    // 仅对可重试的错误码（限流/网关/服务端错误）重试，400/401/403 等直接失败
                    if (!isRetryable(response.statusCode()) || attemptsLeft.getAndDecrement() <= 0) {
                        return AiResult.fail("请求失败，HTTP 错误码 " + response.statusCode());
                    }
                    backoff();
                    continue;
                }
                return handleSuccess(response.body());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return AiResult.fail("请求被中断");
            } catch (IOException e) {
                DsAssistantMod.LOGGER.warn("API 请求 IO 异常: {}", e.toString());
                if (attemptsLeft.getAndDecrement() <= 0) {
                    return AiResult.fail("网络请求失败：" + e.getMessage());
                }
                try {
                    backoff();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return AiResult.fail("请求被中断");
                }
            }
        }
    }

    /** 408 超时、429 限流、5xx 服务端错误值得重试；其余客户端错误重试无意义。 */
    private static boolean isRetryable(int statusCode) {
        return statusCode == 408 || statusCode == 429 || statusCode >= 500;
    }

    private static void backoff() throws InterruptedException {
        Thread.sleep(500);
    }

    private static HttpRequest buildRequest(String url, String apiKey) {
        JsonObject root = new JsonObject();
        root.addProperty("model", ClientConfig.get().model());

        JsonArray messages = new JsonArray();

        JsonObject system = new JsonObject();
        system.addProperty("role", "system");
        system.addProperty("content", resolveSystemPrompt());
        messages.add(system);

        for (ChatMessage historyMessage : List.copyOf(HISTORY.snapshot())) {
            messages.add(historyMessage.toJson());
        }

        root.add("messages", messages);
        root.addProperty("max_tokens", ClientConfig.get().maxTokens());
        root.addProperty("temperature", ClientConfig.get().temperature());

        return HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(root.toString()))
                .build();
    }

    private static AiResult handleSuccess(String responseBody) {
        String content = parseContent(responseBody);
        if (content == null || content.isBlank()) {
            return AiResult.fail("AI 返回内容为空");
        }
        String cleaned = cleanResponse(content);
        HISTORY.addAssistant(cleaned);
        return AiResult.ok(cleaned);
    }

    // ------------------------------------------------------------------
    // 提示词 / 响应解析
    // ------------------------------------------------------------------

    private static String resolveSystemPrompt() {
        Personality personality = ClientConfig.get().personality();
        return personality.isCustom()
                ? ClientConfig.get().customPrompt()
                : personality.systemPrompt();
    }

    private static void clearHistoryIfPersonalityChanged() {
        Personality current = ClientConfig.get().personality();
        if (lastPersonality != current) {
            HISTORY.clear();
            lastPersonality = current;
            if (ClientConfig.get().debug()) {
                DsAssistantMod.LOGGER.info("人格切换为 {}，已清空对话历史", current);
            }
        }
    }

    /** 从响应 JSON 中提取回复内容，并顺带统计 token 用量；解析失败返回 null。 */
    private static String parseContent(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            trackUsage(root);
            JsonArray choices = root.getAsJsonArray("choices");
            if (choices != null && !choices.isEmpty()) {
                JsonObject message = choices.get(0).getAsJsonObject().getAsJsonObject("message");
                if (message != null && message.has("content")) {
                    return message.get("content").getAsString();
                }
            }
            return null;
        } catch (Exception e) {
            DsAssistantMod.LOGGER.error("解析 AI 响应失败", e);
            return null;
        }
    }

    private static void trackUsage(JsonObject root) {
        UsageTracker.get().incrementRequests();
        if (root.has("usage")) {
            try {
                int totalTokens = root.getAsJsonObject("usage").get("total_tokens").getAsInt();
                UsageTracker.get().addTokens(totalTokens);
            } catch (Exception e) {
                DsAssistantMod.LOGGER.debug("用量字段缺失或格式异常", e);
            }
        }
    }

    /**
     * 清理回复：移除控制字符；超过长度上限时优先按句尾（含中文标点）/换行截断，
     * 并保证附加上省略号后总长不超过 {@link #MAX_RESPONSE_LENGTH}（MC 聊天上限）。
     */
    private static String cleanResponse(String text) {
        String cleaned = text.replaceAll("[\\p{Cc}\\p{Cf}\\p{Co}\\p{Cn}]", "");
        if (cleaned.length() <= MAX_RESPONSE_LENGTH) {
            return cleaned;
        }
        // 预留 1 个字符给省略号 "…"
        int hardCut = MAX_RESPONSE_LENGTH - 1;
        int sentenceCut = -1;
        for (int i = hardCut - 1; i > hardCut - 56; i--) {
            char c = cleaned.charAt(i);
            if (c == '.' || c == '\n' || c == '。' || c == '！' || c == '？' || c == '!' || c == '?') {
                sentenceCut = i;
                break;
            }
        }
        int cut = sentenceCut > 0 ? sentenceCut + 1 : hardCut;
        // 避免切在代理对中间（emoji 等增补字符）
        if (cut > 0 && Character.isHighSurrogate(cleaned.charAt(cut - 1))) {
            cut--;
        }
        return cleaned.substring(0, cut) + "…";
    }

    /** 清空对话历史（换人格、退出世界时调用）。 */
    public static void clearHistory() {
        HISTORY.clear();
    }
}
