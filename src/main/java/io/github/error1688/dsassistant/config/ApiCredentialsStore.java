package io.github.error1688.dsassistant.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.error1688.dsassistant.DsAssistantMod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * API 凭证存储：API Key 与接口地址统一保存在一个 JSON 文件中，
 * 替代旧版两个几乎相同的 txt 存储类。文件位于 {@code config/dsassistant_credentials.json}，
 * 不进版本库，请勿泄露。
 */
public final class ApiCredentialsStore {

    public static final String DEFAULT_API_URL = "https://api.deepseek.com/v1/chat/completions";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = Path.of("config", "dsassistant_credentials.json");

    /** 简单缓存：仅当文件修改时间变化时才重新读盘。 */
    private static Credentials cached;
    private static long cachedMtime = -1;

    private ApiCredentialsStore() {
    }

    /** 读取凭证；文件不存在时写入默认值并返回默认 URL + 空 Key。重复调用命中缓存。 */
    public static synchronized Credentials load() {
        try {
            long mtime = Files.exists(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : -1;
            if (cached != null && mtime == cachedMtime) {
                return cached;
            }
            Credentials credentials = loadFromDisk();
            cached = credentials;
            cachedMtime = Files.exists(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : -1;
            return credentials;
        } catch (IOException e) {
            DsAssistantMod.LOGGER.error("读取 API 凭证失败，使用默认值", e);
            return cached != null ? cached : new Credentials("", DEFAULT_API_URL);
        }
    }

    private static Credentials loadFromDisk() {
        try {
            if (!Files.exists(FILE)) {
                Credentials defaults = new Credentials("", DEFAULT_API_URL);
                save(defaults);
                return defaults;
            }
            Credentials credentials = GSON.fromJson(Files.readString(FILE), Credentials.class);
            if (credentials == null) {
                credentials = new Credentials("", DEFAULT_API_URL);
            }
            String url = credentials.apiUrl == null || credentials.apiUrl.isBlank()
                    ? DEFAULT_API_URL : credentials.apiUrl.trim();
            String key = credentials.apiKey == null ? "" : credentials.apiKey.trim();
            logDebug(key, url);
            return new Credentials(key, url);
        } catch (IOException | com.google.gson.JsonParseException e) {
            DsAssistantMod.LOGGER.error("读取 API 凭证失败，使用默认值", e);
            return new Credentials("", DEFAULT_API_URL);
        }
    }

    public static synchronized void save(Credentials credentials) {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(credentials));
            cached = credentials;
            cachedMtime = Files.exists(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : -1;
            if (ClientConfig.get().debug()) {
                DsAssistantMod.LOGGER.info("API 凭证已保存: key 长度={}, url={}",
                        credentials.apiKey.length(), credentials.apiUrl);
            }
        } catch (IOException e) {
            DsAssistantMod.LOGGER.error("保存 API 凭证失败", e);
        }
    }

    private static void logDebug(String key, String url) {
        if (ClientConfig.get().debug()) {
            DsAssistantMod.LOGGER.info("API 凭证已加载: key 长度={}, url={}", key.length(), url);
        }
    }

    /** 不可变凭证值对象。 */
    public record Credentials(String apiKey, String apiUrl) {

        public static Credentials of(String apiKey, String apiUrl) {
            return new Credentials(apiKey, apiUrl);
        }
    }
}
