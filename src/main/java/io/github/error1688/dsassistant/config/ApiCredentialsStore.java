package io.github.error1688.dsassistant.config;

import com.google.gson.*;
import java.net.URI;
import java.util.*;

/** 默认服务沿用 v2 字段。其它服务的密钥与各自的接口一起存放。 */
public final class ApiCredentialsStore {
    private ApiCredentialsStore() {}

    public static final class Credentials {
        public String apiUrl = "https://api.deepseek.com/chat/completions";
        public String apiKey = "";

        public URI endpoint() {
            URI uri;
            try {
                uri = URI.create(apiUrl.strip());
            } catch (RuntimeException invalid) {
                throw new IllegalArgumentException("请填写完整接口地址");
            }
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null
                    || !Set.of("https", "http").contains(uri.getScheme()) || apiKey == null) {
                throw new IllegalArgumentException("请检查接口地址和密钥");
            }
            return uri;
        }

        public boolean official() {
            return "api.deepseek.com".equalsIgnoreCase(endpoint().getHost());
        }

        public URI modelsEndpoint() {
            URI uri = endpoint();
            String path = uri.getRawPath().replaceAll("/+$", "");
            String root = path.endsWith("/chat/completions")
                    ? path.substring(0, path.length() - "/chat/completions".length()) : path;
            return URI.create(uri.getScheme() + "://" + uri.getRawAuthority() + root + "/models");
        }
    }

    static void read(String data, ClientConfig target) {
        Gson gson = new Gson();
        JsonObject json = JsonParser.parseString(data).getAsJsonObject();
        Credentials defaults = gson.fromJson(json, Credentials.class);
        if (defaults.apiUrl == null || defaults.apiUrl.isBlank()) defaults.apiUrl = new Credentials().apiUrl;
        if (defaults.apiKey == null) defaults.apiKey = "";
        target.services.put(ClientConfig.DEFAULT, defaults);
        if (json.has("services")) {
            json.getAsJsonObject("services").entrySet().forEach(entry -> {
                if (ClientConfig.DEFAULT.equals(entry.getKey())) throw new IllegalArgumentException("服务名称重复");
                target.services.put(entry.getKey(), gson.fromJson(entry.getValue(), Credentials.class));
            });
        }
    }

    static String write(ClientConfig source) {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        Map<String, Credentials> others = new LinkedHashMap<>(source.services);
        JsonObject json = gson.toJsonTree(others.remove(ClientConfig.DEFAULT)).getAsJsonObject();
        json.add("services", gson.toJsonTree(others));
        return gson.toJson(json);
    }
}
