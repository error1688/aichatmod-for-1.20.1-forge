package io.github.error1688.dsassistant.config;

import com.google.gson.Gson;
import io.github.error1688.dsassistant.ai.Personality;
import io.github.error1688.dsassistant.chat.ReplyMode;
import io.github.error1688.dsassistant.config.ApiCredentialsStore.Credentials;

import java.util.*;
import java.util.regex.Pattern;

/** 编辑时复制一份配置，保存成功后一次性替换当前版本。 */
public final class ClientConfig {
    public static final String DEFAULT = "默认";
    public boolean enabled = true;
    public boolean debug;
    public int dailyLimit;
    public int parallel = 2;
    public int queueSize = 8;
    public Rules global = new Rules();
    public Map<String, Rules> servers = new LinkedHashMap<>();
    public Map<String, String> personas = new LinkedHashMap<>();
    public Map<String, Credentials> services = new LinkedHashMap<>();
    public Map<String, Map<String, String>> notes = new LinkedHashMap<>();

    public ClientConfig() {
        services.put(DEFAULT, new Credentials());
        for (Personality value : Personality.values()) {
            personas.put(value.name(), value.isCustom() ? "你是一个友好的助手。" : value.systemPrompt());
        }
    }

    public ClientConfig copy() {
        Gson gson = new Gson();
        return gson.fromJson(gson.toJson(this), ClientConfig.class);
    }

    public Rules rules(String server) {
        return servers.getOrDefault(server, global);
    }

    public Rules override(String server) {
        return servers.computeIfAbsent(server, key -> {
            Gson gson = new Gson();
            return gson.fromJson(gson.toJson(global), Rules.class);
        });
    }

    public Credentials service(Rules rules) {
        return Objects.requireNonNull(services.get(rules.service), "找不到服务配置");
    }

    public String prompt(Rules rules, String player) {
        return personas.get(rules.persona(player));
    }

    public String note(String server, String player) {
        return notes.getOrDefault(server, Map.of()).getOrDefault(player.toLowerCase(Locale.ROOT), "");
    }

    public void validate() {
        range(parallel, 1, 6, "同时请求数");
        range(queueSize, 1, 64, "队列长度");
        range(dailyLimit, 0, 100000, "每日自动请求上限");
        for (Credentials credential : services.values()) credential.endpoint();
        if (!services.containsKey(DEFAULT) || personas.values().stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("服务或人格数据缺失");
        }
        check(global);
        servers.values().forEach(this::check);
    }

    private void check(Rules rules) {
        service(rules);
        if (rules.mode == null || rules.trigger == null || rules.model.isBlank() || rules.playerList == null
                || !personas.containsKey(rules.personality) || !personas.keySet().containsAll(rules.bindings.values())) {
            throw new IllegalArgumentException("请检查规则、模型和人格");
        }
        range(rules.mergeSeconds, 0, 20, "合并时间");
        range(rules.cooldown, 0, 3600, "冷却时间");
        range(rules.maxTokens, 1, 8192, "最大 Token 数");
        if (!Double.isFinite(rules.temperature) || rules.temperature < 0 || rules.temperature > 2) {
            throw new IllegalArgumentException("温度应在 0 到 2 之间");
        }
    }

    private static void range(int n, int min, int max, String title) {
        if (n < min || n > max) throw new IllegalArgumentException(title + "应在 " + min + " 到 " + max + " 之间");
    }

    public enum Trigger { ALL, MENTION, KEYWORD, EITHER }

    public static final class Rules {
        public ReplyMode mode = ReplyMode.PREVIEW;
        public boolean autoReplyEnabled = true;
        public boolean listIsWhitelist;
        public List<String> playerList = new ArrayList<>();
        public String service = DEFAULT;
        public String model = "deepseek-flash";
        public String personality = Personality.PROFESSIONAL_MC.name();
        public Map<String, String> bindings = new LinkedHashMap<>();
        public Trigger trigger = Trigger.ALL;
        public String keywords = "";
        public String template = "";
        public String language = "简体中文";
        public int maxTokens = 200;
        public double temperature = 0.7;
        public int mergeSeconds = 2;
        public int cooldown = 10;

        public String persona(String player) {
            return bindings.getOrDefault(player.toLowerCase(Locale.ROOT), personality);
        }

        public boolean allowed(String player) {
            return listIsWhitelist == playerList.stream().anyMatch(player::equalsIgnoreCase);
        }

        public boolean matches(String self, String message) {
            if (trigger == Trigger.ALL) return true;
            boolean mentioned = !self.isBlank() && Pattern.compile("(?i)(?<![a-z0-9_])" + Pattern.quote(self)
                    + "(?![a-z0-9_])").matcher(message).find();
            String folded = message.toLowerCase(Locale.ROOT);
            boolean keyword = Arrays.stream(keywords.split("[,，]")).map(String::strip).filter(s -> !s.isEmpty())
                    .anyMatch(s -> folded.contains(s.toLowerCase(Locale.ROOT)));
            return switch (trigger) {
                case KEYWORD -> keyword;
                case MENTION -> mentioned;
                case EITHER -> keyword || mentioned;
                case ALL -> true;
            };
        }
    }
}
