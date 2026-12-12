package io.github.error1688.dsassistant.ui;

import io.github.error1688.dsassistant.ai.AiChatService;
import io.github.error1688.dsassistant.ai.Personality;
import io.github.error1688.dsassistant.chat.*;
import io.github.error1688.dsassistant.chat.ReplyCoordinator.Target;
import io.github.error1688.dsassistant.config.*;
import io.github.error1688.dsassistant.config.ApiCredentialsStore.Credentials;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;

public final class ConfigScreen extends Screen {
    private static final String[] TABS = {"回复规则", "模型", "人格", "记忆", "用量"};
    private static final String[] TRIGGERS = {"全部消息", "提及我", "关键词", "提及或关键词"};
    private final Screen parent;
    private final Assistant app = Assistant.INSTANCE;
    private final ClientConfig config = app.config().copy();
    private final String server = app.server();
    private final List<Runnable> rows = new ArrayList<>();
    private final List<Runnable> labels = new ArrayList<>();
    private final Map<String, String> invalid = new HashMap<>();
    private final List<EditBox> fields = new ArrayList<>();
    private int tab, page, left, span, y, turn;
    private String status = "";
    private String newName = "";
    private String player = "";
    private Target selected = Target.SELF;
    private String answer = "";
    private String question = "";
    private String selectedPersona = config.rules(server).personality;
    private List<String> models = List.of();
    private boolean loading;
    private GuiGraphics canvas;

    public ConfigScreen(Screen parent) {
        super(Component.literal("DS Assistant"));
        this.parent = parent;
        loadTurn();
    }
    private ClientConfig.Rules rules() { return config.rules(server); }
    private static Component text(String s) { return Component.literal(s); }
    private String on(boolean value) { return value ? "开启" : "关闭"; }
    private String personaName(String id) {
        for (var p : Personality.values()) if (id.equals(p.name())) return p.displayName();
        return id;
    }
    private <T> T next(Collection<T> choices, T current) {
        List<T> values = List.copyOf(choices);
        return values.get((values.indexOf(current) + 1) % values.size());
    }
    private void refresh() { rebuildWidgets(); }
    private void change(Runnable action) {
        if (!invalid.isEmpty()) { status = "请修正数值后继续"; return; }
        status = "";
        action.run();
        refresh();
    }
    private Button button(int x, int top, int w, String name, Runnable action) {
        var button = Button.builder(text(font.plainSubstrByWidth(name, w - 8)), b -> action.run())
                .bounds(x, top, w, 20).build();
        if (font.width(name) > w - 8) button.setTooltip(Tooltip.create(text(name)));
        return addRenderableWidget(button);
    }
    private void label(String title, int x, int top, int w) {
        String clipped = font.plainSubstrByWidth(title, w);
        labels.add(() -> canvas.drawString(font, clipped, x, top + 6, 0xE0E6EC));
    }
    private void line(String title) { rows.add(() -> label(title, left, y, span)); }
    private void pair(String first, Runnable a, String second, Runnable b) {
        rows.add(() -> {
            button(left, y, span / 2 - 2, first, () -> change(a));
            button(left + span / 2 + 2, y, span / 2 - 2, second, () -> change(b));
        });
    }
    private void action(String name, Runnable task) {
        rows.add(() -> button(left, y, span, name, () -> change(task)));
    }
    private void input(String title, String value, int limit, Consumer<String> setter) {
        rows.add(() -> {
            int offset = Math.min(112, span / 3);
            label(title, left, y, offset - 4);
            var box = new EditBox(font, left + offset, y + 1, span - offset - 1, 18, text(title));
            box.setMaxLength(Math.max(value.length(), limit));
            if (title.equals("API 密钥")) box.setFormatter((s, start) -> FormattedCharSequence.forward("*".repeat(s.length()), Style.EMPTY));
            box.setValue(invalid.getOrDefault(title, value));
            box.setResponder(s -> {
                try {
                    setter.accept(s);
                    invalid.remove(title);
                    box.setTextColor(0xFFFFFF);
                } catch (NumberFormatException e) {
                    invalid.put(title, s);
                    box.setTextColor(0xFF8080);
                }
            });
            fields.add(addRenderableWidget(box));
        });
    }
    private void number(String title, int value, IntConsumer update) {
        input(title, Integer.toString(value), 7, s -> update.accept(Integer.parseInt(s)));
    }

    @Override protected void init() {
        rows.clear();
        fields.clear();
        labels.clear();
        span = Math.min(420, width - 20);
        left = (width - span) / 2;
        int cell = span / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            button(left + i * cell, 25, cell - 2, TABS[i], () -> change(() -> {
                tab = index;
                page = 0;
                newName = "";
            })).active = i != tab;
        }
        switch (tab) {
            case 0 -> replyRules();
            case 1 -> modelSettings();
            case 2 -> personas();
            case 3 -> memory();
            case 4 -> usage();
        }
        int perPage = Math.max(1, (height - 102) / 24);
        int pages = Math.max(1, (rows.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);
        y = 52;
        for (int i = page * perPage; i < Math.min(rows.size(), (page + 1) * perPage); i++) {
            rows.get(i).run();
            y += 24;
        }
        int bottom = height - 27;
        button(left, bottom, 25, "<", () -> change(() -> page--)).active = page > 0;
        label((page + 1) + " / " + pages, left + 33, bottom, 44);
        button(left + 78, bottom, 25, ">", () -> change(() -> page++)).active = page + 1 < pages;
        int w = (span - 116) / 2;
        button(left + span - w * 2 - 4, bottom, w, "取消", this::onClose);
        button(left + span - w, bottom, w, "保存", this::save).active = !app.loadFailed();
    }
    private void replyRules() {
        var r = rules();
        pair("助手 · " + on(config.enabled), () -> config.enabled = !config.enabled,
                "模式 · " + r.mode.displayName(), () -> r.mode = next(List.of(ReplyMode.values()), r.mode));
        if (!server.isBlank()) action(config.servers.containsKey(server) ? "使用本服规则 · 点击恢复全局" : "使用全局规则 · 点击为本服单独设置", () -> {
            if (config.servers.containsKey(server)) config.servers.remove(server);
            else config.override(server);
            models = List.of();
            selectedPersona = rules().personality;
        });
        pair("自动回复 · " + on(r.autoReplyEnabled), () -> r.autoReplyEnabled = !r.autoReplyEnabled,
                TRIGGERS[r.trigger.ordinal()], () -> r.trigger = next(List.of(ClientConfig.Trigger.values()), r.trigger));
        input("关键词（逗号）", r.keywords, 512, s -> r.keywords = s);
        action(r.listIsWhitelist ? "白名单 · 仅允许列表内的玩家" : "黑名单 · 忽略列表内的玩家", () -> r.listIsWhitelist = !r.listIsWhitelist);
        input("玩家（逗号）", String.join(",", r.playerList), 2048,
                s -> r.playerList = Arrays.stream(s.split("[,，]")).map(String::strip).filter(v -> !v.isBlank()).toList());
        input("插件聊天格式", r.template, 256, s -> r.template = s);
        line("示例  [VIP] {player}: {message}   留空仅处理原生聊天");
        input("翻译目标语言", r.language, 48, s -> r.language = s);
        number("合并秒数", r.mergeSeconds, n -> r.mergeSeconds = n);
        number("冷却秒数", r.cooldown, n -> r.cooldown = n);
        number("同时请求数", config.parallel, n -> config.parallel = n);
        number("排队上限", config.queueSize, n -> config.queueSize = n);
        action("调试日志 · " + on(config.debug), () -> config.debug = !config.debug);
    }
    private void modelSettings() {
        var r = rules();
        var credentials = config.service(r);
        action("服务 · " + r.service + "  >", () -> {
            r.service = next(config.services.keySet(), r.service);
            models = List.of();
        });
        input("接口完整地址", credentials.apiUrl, 2048, s -> { credentials.apiUrl = s; models = List.of(); });
        input("API 密钥", credentials.apiKey, 4096, s -> credentials.apiKey = s);
        input("模型名称", r.model, 256, s -> r.model = s);
        pair(loading ? "正在获取…" : "获取模型列表", this::fetchModels,
                "下一个模型 (" + models.size() + ")", () -> {
                    if (!models.isEmpty()) r.model = next(models, r.model);
                    else status = "请先获取模型列表";
                });
        number("最大 Token", r.maxTokens, n -> r.maxTokens = n);
        input("温度 0~2", Double.toString(r.temperature), 8, s -> r.temperature = Double.parseDouble(s));
        input("新服务名", newName, 48, s -> newName = s);
        action("新建并切换服务", () -> {
            String name = newName.strip();
            if (name.isBlank() || config.services.putIfAbsent(name, new Credentials()) != null) {
                status = "请填写未使用的服务名";
                return;
            }
            r.service = name;
            r.model = "deepseek-flash";
            models = List.of();
            newName = "";
            page = 0;
        });
    }
    private void fetchModels() {
        if (loading) return;
        AiChatService.Endpoint endpoint;
        try { endpoint = AiChatService.Endpoint.of(config, rules()); }
        catch (IllegalArgumentException e) { status = "请检查接口地址"; return; }
        loading = true;
        CompletableFuture.supplyAsync(() -> {
            try { return app.service.models(endpoint); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return List.<String>of(); }
            catch (IOException | RuntimeException e) { return List.<String>of(); }
        }).thenAcceptAsync(result -> {
            loading = false;
            if (minecraft.screen != this) return;
            var credentials = config.service(rules());
            if (credentials.apiUrl.strip().equals(endpoint.url().toString()) && credentials.apiKey.strip().equals(endpoint.key())) {
                models = result;
                status = result.isEmpty() ? "获取失败或列表为空，请检查接口和密钥" : "已获取 " + result.size() + " 个模型，点击下一个模型切换";
            }
            refresh();
        }, minecraft);
    }
    private void personas() {
        var r = rules();
        action("编辑人格 · " + personaName(selectedPersona) + "  >", () -> selectedPersona = next(config.personas.keySet(), selectedPersona));
        pair("使用此人格", () -> r.personality = selectedPersona, "编辑提示词", () -> openEditor("提示词", config.personas.get(selectedPersona),
                s -> config.personas.put(selectedPersona, s)));
        line("当前使用  " + personaName(r.personality));
        input("新人格名", newName, 48, s -> newName = s);
        pair("新建", () -> createPersona("你是一个友好的助手。"), "复制当前人格", () -> createPersona(config.personas.get(selectedPersona)));
        pair("导入人格文件", () -> {
            try { selectedPersona = app.exchange.importPersona(config); status = "已导入，保存后生效"; }
            catch (IOException | RuntimeException e) { status = "请检查人格文件和名称是否重复"; }
        }, "导出当前人格", () -> {
            try { app.exchange.exportPersona(config, selectedPersona); status = "已导出当前人格"; }
            catch (IOException e) { status = "导出失败"; }
        });
        line("导入和导出  config/dsassistant_persona.json");
        input("绑定玩家名", player, 16, s -> player = s);
        pair("绑定此人格", () -> {
            if (player.isBlank()) status = "请输入玩家名";
            else r.bindings.put(player.strip().toLowerCase(Locale.ROOT), selectedPersona);
        }, "解除绑定", () -> r.bindings.remove(player.strip().toLowerCase(Locale.ROOT)));
        r.bindings.forEach((key, value) -> line(key + "  ·  " + personaName(value)));
    }
    private void createPersona(String prompt) {
        String name = newName.strip();
        if (name.isBlank() || config.personas.putIfAbsent(name, prompt) != null) { status = "请填写未使用的人格名"; return; }
        selectedPersona = name;
        newName = "";
        page = 0;
    }
    private void openEditor(String title, String original, Consumer<String> save) {
        minecraft.setScreen(new TextEditor(this, title, original, save));
    }
    private void loadTurn() {
        var history = app.queue.history(selected);
        turn = Math.min(Math.max(0, turn), Math.max(0, history.size() / 2 - 1));
        question = history.isEmpty() ? "" : history.get(turn * 2).content();
        answer = history.isEmpty() ? "" : history.get(turn * 2 + 1).content();
    }
    private void memory() {
        input("空白为自己", player, 16, s -> player = s);
        action("读取会话 · 当前为 " + selected.name(), () -> {
            selected = app.target(player.strip());
            turn = 0;
            loadTurn();
        });
        if (!selected.equals(Target.SELF)) {
            input("玩家备注", config.note(server, selected.name()), 512, value -> config.notes.computeIfAbsent(server, k -> new LinkedHashMap<>())
                    .put(selected.name().toLowerCase(Locale.ROOT), value));
        }
        if (question.isEmpty()) { line("此会话暂无记录"); return; }
        pair("上一轮", () -> { turn--; loadTurn(); }, "下一轮", () -> { turn++; loadTurn(); });
        action("第 " + (turn + 1) + " 轮 · 查看原文", () -> openEditor("原文", question, null));
        action("查看或修改回答", () -> openEditor("回答 · 确认后立即生效", answer, value -> {
            var history = app.queue.history(selected);
            if (history.size() > turn * 2 + 1 && question.equals(history.get(turn * 2).content())
                    && answer.equals(history.get(turn * 2 + 1).content())) {
                app.queue.edit(selected, turn, value);
                answer = value;
            } else status = "会话已更新，请重新读取";
        }));
        action("立即清除该会话", () -> { app.queue.clear(selected); loadTurn(); });
    }
    private void usage() {
        line(app.usage.formatSummary());
        line("待处理请求  " + app.queue.pending());
        number("每日自动上限", config.dailyLimit, n -> config.dailyLimit = n);
        line("0 表示不限，自动重试也计入次数");
        action("立即取消全部请求和草稿", app.queue::cancel);
    }
    private void save() {
        if (!invalid.isEmpty()) { status = "请检查填写的数字"; return; }
        if (!server.equals(app.server())) { status = "世界已切换，请重新打开设置"; return; }
        try {
            app.save(config);
            onClose();
        } catch (IllegalArgumentException e) { status = e.getMessage(); }
        catch (IOException | RuntimeException e) { status = "保存失败，请检查配置内容和目录权限"; }
    }
    @Override public void tick() { fields.forEach(EditBox::tick); }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        renderBackground(g);
        g.fill(left - 7, 3, left + span + 7, height - 2, 0xD0111922);
        String scope = server.isBlank() ? "全局" : server + (config.servers.containsKey(server) ? " · 独立规则" : " · 全局规则");
        g.drawCenteredString(font, font.plainSubstrByWidth("DS Assistant   /   " + scope, span), width / 2, 10, 0x88E8DC);
        canvas = g;
        labels.forEach(Runnable::run);
        canvas = null;
        String message = app.loadFailed() ? "配置读取失败，请修复文件并重启" : status;
        g.drawCenteredString(font, font.plainSubstrByWidth(message, span), width / 2, height - 41, 0xFFE29B);
        super.render(g, mx, my, delta);
    }
}
