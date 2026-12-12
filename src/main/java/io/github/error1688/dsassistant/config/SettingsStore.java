package io.github.error1688.dsassistant.config;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import com.google.gson.*;
import io.github.error1688.dsassistant.ai.Personality;
import io.github.error1688.dsassistant.chat.ReplyMode;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** TOML 保留通用字段，扩展设置按 JSON 字符串存储，避免服务器地址被当成 TOML 路径。 */
public final class SettingsStore {
    private static final Gson GSON = new Gson();
    private final Path config;
    private final Path keys;
    private final Path pending;

    public SettingsStore(Path dir) {
        config = dir.resolve("dsassistant-client.toml");
        keys = dir.resolve("dsassistant_credentials.json");
        pending = dir.resolve("dsassistant-client.toml.pending");
    }

    public ClientConfig load() throws IOException {
        Files.createDirectories(config.getParent());
        if (Files.exists(pending)) recover();
        boolean exists = Files.exists(config);
        Config toml = new TomlParser().parse(exists ? Files.readString(config) : "");
        boolean legacy = exists && !toml.contains("schema");
        if (exists && !toml.contains("general")) throw new IOException("缺少 general 设置");
        if (!legacy && exists && toml.getInt("schema") != 3) throw new IOException("配置版本不支持");
        ClientConfig c = new ClientConfig();
        if (Files.exists(keys)) ApiCredentialsStore.read(Files.readString(keys), c);
        if (exists) {
            Config general = toml.get("general");
            c.enabled = general.getOrElse("enabled", true);
            c.debug = general.getOrElse("debug", false);
            c.global = GSON.fromJson(GSON.toJsonTree(general.valueMap()), ClientConfig.Rules.class);
            if (legacy) {
                if (!general.contains("mode")) c.global.mode = ReplyMode.AUTO_REPLY;
                if (c.global.playerList.isEmpty()) c.global.listIsWhitelist = false;
                c.personas.put(Personality.CUSTOM.name(), general.getOrElse("customPrompt", "你是一个友好的助手。"));
            } else {
                String extra = toml.get("profiles");
                ClientConfig profiles = GSON.fromJson(extra, ClientConfig.class);
                c.servers = profiles.servers;
                c.personas = profiles.personas;
                c.notes = profiles.notes;
                c.global.bindings = profiles.global.bindings;
                c.parallel = profiles.parallel;
                c.queueSize = profiles.queueSize;
                c.dailyLimit = profiles.dailyLimit;
            }
        }
        c.validate();
        if (legacy || !exists || !Files.exists(keys)) {
            if (legacy) {
                backup(config);
                if (Files.exists(keys)) backup(keys);
            }
            save(c);
        }
        return c;
    }

    private static void backup(Path file) throws IOException {
        Path dest = file.resolveSibling(file.getFileName() + ".v2.bak");
        if (!Files.exists(dest)) Files.copy(file, dest);
    }

    public void save(ClientConfig c) throws IOException {
        c.validate();
        Config doc = Config.inMemory();
        doc.set("schema", 3);
        JsonObject profiles = GSON.toJsonTree(c).getAsJsonObject();
        profiles.remove("services");
        profiles.remove("enabled");
        profiles.remove("debug");
        JsonObject general = profiles.remove("global").getAsJsonObject();
        JsonObject bindings = new JsonObject();
        bindings.add("bindings", general.remove("bindings"));
        profiles.add("global", bindings);
        doc.set("profiles", GSON.toJson(profiles));
        doc.set("general.enabled", c.enabled);
        doc.set("general.debug", c.debug);
        for (var field : general.entrySet()) {
            JsonElement value = field.getValue();
            Object data;
            if (value.isJsonArray()) data = c.global.playerList;
            else if (value.getAsJsonPrimitive().isBoolean()) data = value.getAsBoolean();
            else if (!value.getAsJsonPrimitive().isNumber()) data = value.getAsString();
            else if (field.getKey().equals("temperature")) data = value.getAsDouble();
            else data = value.getAsInt();
            doc.set("general." + field.getKey(), data);
        }
        String data = new TomlWriter().writeToString(doc);
        new TomlParser().parse(data);
        String secret = ApiCredentialsStore.write(c);
        if (Files.exists(pending)) recover();
        if (Files.exists(keys) && Files.readString(keys).equals(secret)) {
            atomicWrite(config, data);
            return;
        }
        // 两个文件都准备好后写入提交标记，进程中断时继续完成同一次保存。
        atomicWrite(stagedKeys(), secret);
        atomicWrite(pending, data);
        recover();
    }

    private Path stagedKeys() {
        return keys.resolveSibling(keys.getFileName() + ".pending");
    }

    private void recover() throws IOException {
        if (Files.exists(stagedKeys())) replace(stagedKeys(), keys);
        replace(pending, config);
    }

    public static void atomicWrite(Path destination, String text) throws IOException {
        Path temp = Files.createTempFile(destination.getParent(), "dsassistant-", ".tmp");
        try {
            Files.writeString(temp, text);
            replace(temp, destination);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void replace(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
