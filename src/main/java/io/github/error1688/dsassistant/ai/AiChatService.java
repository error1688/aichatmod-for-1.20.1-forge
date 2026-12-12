package io.github.error1688.dsassistant.ai;

import com.google.gson.*;
import io.github.error1688.dsassistant.config.ClientConfig;
import io.github.error1688.dsassistant.usage.UsageTracker;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** 同步网络边界，由后台执行器调用。请求不持有游戏对象或可变配置。 */
public final class AiChatService {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final UsageTracker usage;

    public AiChatService(UsageTracker usage) {
        this.usage = usage;
    }

    public record Endpoint(URI url, URI models, String key, String model, int maxTokens,
                           double temperature, int dailyLimit, boolean official) {
        public static Endpoint of(ClientConfig settings, ClientConfig.Rules rules) {
            var service = settings.service(rules);
            return new Endpoint(service.endpoint(), service.modelsEndpoint(), service.apiKey.strip(),
                    rules.model.strip(), rules.maxTokens, rules.temperature, settings.dailyLimit, service.official());
        }

        @Override public String toString() {
            return url.getHost() + " / " + model;
        }

        HttpRequest.Builder builder(URI target) {
            var builder = HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(20));
            if (!key.isBlank()) builder.header("Authorization", "Bearer " + key);
            return builder;
        }
    }

    public record Request(Endpoint endpoint, String system, List<ChatMessage> messages, boolean automatic) {}

    public List<String> models(Endpoint endpoint) throws IOException, InterruptedException {
        HttpRequest request = endpoint.builder(endpoint.models()).GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
        JsonArray data = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("data");
        List<String> models = new ArrayList<>();
        for (var item : data) {
            String id = item.getAsJsonObject().get("id").getAsString();
            if (!id.isBlank() && id.length() <= 256) models.add(id);
            if (models.size() == 256) break;
        }
        return List.copyOf(models);
    }

    private HttpRequest build(Request request) {
        Endpoint endpoint = request.endpoint();
        JsonObject body = new JsonObject();
        body.addProperty("model", endpoint.model());
        body.addProperty("max_tokens", endpoint.maxTokens());
        body.addProperty("temperature", endpoint.temperature());
        if (endpoint.official() && endpoint.model().equals("deepseek-flash")) {
            JsonObject thinking = new JsonObject();
            thinking.addProperty("type", "disabled");
            body.add("thinking", thinking);
        }
        JsonArray messages = new JsonArray();
        JsonObject system = new JsonObject();
        system.addProperty("role", "system");
        system.addProperty("content", request.system());
        messages.add(system);
        request.messages().forEach(message -> messages.add(message.toJson()));
        body.add("messages", messages);
        return endpoint.builder(endpoint.url()).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
    }

    public AiResult complete(Request request) {
        Endpoint endpoint = request.endpoint();
        if (endpoint.key().isBlank() && endpoint.official()) return AiResult.fail("请按 J 设置 API 密钥");
        HttpRequest http;
        try {
            http = build(request);
        } catch (IllegalArgumentException ex) {
            return AiResult.fail("请检查接口地址与密钥格式");
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            if (Thread.currentThread().isInterrupted()) return AiResult.fail("已取消");
            if (!usage.begin(request.automatic(), endpoint.dailyLimit(), attempt > 0)) {
                return AiResult.fail("自动请求已达每日上限或用量文件不可用");
            }
            long delay = 500;
            try {
                HttpResponse<String> response = client.send(http, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status == 200) return parse(response.body());
                usage.finish(false, 0);
                delay = retryDelay(response.headers());
                if (attempt > 0 || delay > 15000 || (status != 408 && status != 429 && status < 500)) {
                    return AiResult.fail("请求失败，HTTP " + status + (status == 429 ? "，请稍后再试" : ""));
                }
            } catch (IOException e) {
                usage.finish(false, 0);
                if (attempt > 0) return AiResult.fail("网络异常或请求超时");
            } catch (InterruptedException e) {
                usage.finish(false, 0);
                Thread.currentThread().interrupt();
                return AiResult.fail("已取消");
            }
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return AiResult.fail("已取消");
            }
        }
        return AiResult.fail("请求失败");
    }

    private static long retryDelay(HttpHeaders headers) {
        String retry = headers.firstValue("Retry-After").orElse("");
        if (retry.isBlank()) return 500;
        try {
            return Math.max(0, Math.multiplyExact(1000L, Long.parseLong(retry)));
        } catch (NumberFormatException | ArithmeticException e) {
            try {
                var date = ZonedDateTime.parse(retry, DateTimeFormatter.RFC_1123_DATE_TIME);
                return Math.max(0, Duration.between(ZonedDateTime.now(), date).toMillis());
            } catch (RuntimeException invalid) {
                return 500;
            }
        }
    }

    private AiResult parse(String body) {
        long tokens = 0;
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            if (root.has("usage") && root.get("usage").isJsonObject()) {
                JsonElement total = root.getAsJsonObject("usage").get("total_tokens");
                if (total instanceof JsonPrimitive p && p.isNumber()) tokens = p.getAsLong();
            }
            var content = root.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content");
            if (content instanceof JsonPrimitive text && text.isString() && !text.getAsString().isBlank()) {
                usage.finish(true, tokens);
                return AiResult.ok(text.getAsString());
            }
        } catch (RuntimeException malformed) {
            // 对外只显示本地提示，响应正文可能包含玩家信息。
        }
        usage.finish(false, tokens);
        return AiResult.fail("接口返回了空内容或不支持的格式");
    }
}
