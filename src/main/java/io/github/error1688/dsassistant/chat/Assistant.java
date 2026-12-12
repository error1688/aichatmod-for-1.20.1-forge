package io.github.error1688.dsassistant.chat;

import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.ai.AiChatService;
import io.github.error1688.dsassistant.chat.ReplyCoordinator.*;
import io.github.error1688.dsassistant.config.*;
import io.github.error1688.dsassistant.usage.UsageTracker;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.loading.FMLPaths;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

public final class Assistant {
    public static final Assistant INSTANCE = new Assistant();
    private final Minecraft mc = Minecraft.getInstance();
    private final Path dir = FMLPaths.CONFIGDIR.get();
    private final SettingsStore store = new SettingsStore(dir);
    public final PersonaFile exchange = new PersonaFile(dir);
    public final UsageTracker usage = new UsageTracker(dir);
    public final AiChatService service = new AiChatService(usage);
    public final MessageActions actions = new MessageActions();
    public final ReplyCoordinator queue = new ReplyCoordinator(service::complete, mc::execute, Util::getMillis, new AiReplySender());
    private ClientPacketListener connection;
    private ClientConfig config;
    private String server = "";
    private boolean loadFailed;
    private final Map<String, Target> known = new LinkedHashMap<>();

    private Assistant() {
        try {
            config = store.load();
        } catch (IOException | RuntimeException e) {
            config = new ClientConfig();
            config.enabled = false;
            loadFailed = true;
            DsAssistantMod.LOGGER.error("DS 助手配置读取失败，已停用。请检查 config 中的设置和凭据文件。错误类型 {}", e.getClass().getSimpleName());
        }
        queue.bind(config, server);
    }

    public ClientConfig config() { return config; }
    public ClientConfig.Rules rules() { return config.rules(server); }
    public String server() { return server; }
    public boolean loadFailed() { return loadFailed; }
    public boolean connected() { return connection != null && connection == mc.getConnection() && mc.player != null; }

    public void sync() {
        var current = mc.getConnection();
        if (current == connection) return;
        disconnect();
        if (current == null || mc.player == null) return;
        connection = current;
        var local = mc.getSingleplayerServer();
        if (local != null) server = "单人/" + local.getWorldPath(LevelResource.ROOT).normalize().getFileName();
        else if (mc.getCurrentServer() != null) server = mc.getCurrentServer().ip.toLowerCase(Locale.ROOT);
        else server = String.valueOf(current.getConnection().getRemoteAddress());
        queue.bind(config, server);
        if (loadFailed) AiReplySender.notice("配置读取失败，请检查 config 下的 dsassistant 文件并重启游戏");
    }

    public void disconnect() {
        connection = null;
        known.clear();
        actions.clear();
        server = "";
        queue.bind(config, server);
    }

    public void save(ClientConfig edited) throws IOException {
        if (loadFailed) throw new IOException("请先修复原配置并重启游戏");
        store.save(edited);
        config = edited;
        actions.clear();
        queue.bind(config, server);
    }

    public void toggle() {
        ClientConfig edited = config.copy();
        edited.enabled = !edited.enabled;
        try {
            save(edited);
            AiReplySender.notice(edited.enabled ? "已启用" : "已停用，待发回复已取消");
        } catch (IOException | RuntimeException e) {
            if (!edited.enabled) {
                config.enabled = false;
                actions.clear();
                queue.cancel();
                AiReplySender.notice("本次已停用，开关保存失败");
            } else AiReplySender.notice("配置不可用，启用失败");
        }
    }

    public Target target(String player) {
        if (player.isBlank() || player.equals("自己")) return Target.SELF;
        String key = player.toLowerCase(Locale.ROOT);
        var info = connected() ? connection.getPlayerInfo(player) : null;
        if (info != null) {
            var profile = info.getProfile();
            known.put(key, new Target(profile.getId().toString(), profile.getName()));
        }
        return known.getOrDefault(key, new Target("name/" + key, player));
    }

    public void request(Target target, String text, Kind kind) {
        sync();
        if (!config.enabled) AiReplySender.notice("助手已停用，按 H 启用");
        else if (!connected()) AiReplySender.notice("请先进入世界");
        else if (queue.submit(target, text, kind)) AiReplySender.notice("已提交，可用 /dsassistant cancel 取消");
        else if (text.isBlank()) AiReplySender.notice("请输入内容");
    }
}
