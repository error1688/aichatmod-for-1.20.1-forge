package io.github.error1688.dsassistant.ui;

import io.github.error1688.dsassistant.DsAssistantMod;
import io.github.error1688.dsassistant.ai.Personality;
import io.github.error1688.dsassistant.chat.ReplyMode;
import io.github.error1688.dsassistant.config.ApiCredentialsStore;
import io.github.error1688.dsassistant.config.ClientConfig;
import io.github.error1688.dsassistant.usage.UsageTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 模组配置界面。
 *
 * <p>与旧版的关键差异：所有控件直接持有状态，保存时从
 * {@link CycleButton#getValue()} / {@link EditBox#getValue()} 等读取，
 * 不再解析按钮文字；新增了 maxTokens 与 temperature 的输入框；
 * 滚动范围按实际内容高度计算，不再硬编码。</p>
 */
public class ConfigScreen extends Screen {

    private static final int ROW_HEIGHT = 25;
    private static final int CONTROL_WIDTH = 400;
    private static final int TOP_MARGIN = 20;

    private final Screen parent;
    private final ClientConfig config = ClientConfig.get();

    /** 随滚动条平移的控件及其布局基准 Y（滚动时直接改写控件 Y，保证命中检测一致）。 */
    private final List<AbstractWidget> scrollables = new ArrayList<>();
    private final Map<AbstractWidget, Integer> baseY = new IdentityHashMap<>();

    /** init 期间逐行下移的游标；init 结束后即内容总高度。 */
    private int layoutY = TOP_MARGIN;
    private int contentHeight;
    private int scrollOffset;

    // 控件（init 中创建）
    private EditBox modelBox;
    private EditBox customPromptBox;
    private EditBox playerListBox;
    private EditBox maxTokensBox;
    private EditBox temperatureBox;
    private CycleButton<Boolean> enabledButton;
    private CycleButton<ReplyMode> modeButton;
    private CycleButton<Personality> personalityButton;
    private CycleButton<Boolean> listTypeButton;
    private CycleButton<Boolean> autoReplyButton;
    private Checkbox debugCheckbox;
    private StringWidget usageTextWidget;

    public ConfigScreen(Screen parent) {
        super(Component.literal("DS 助手配置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.layoutY = TOP_MARGIN;
        this.scrollables.clear();
        this.baseY.clear();
        this.scrollOffset = 0;
        int x = this.width / 2 - CONTROL_WIDTH / 2;

        enabledButton = addBooleanCycle(x, "模组状态", config.enabled());
        modeButton = addEnumCycle(x, "模式", ReplyMode.values(), config.mode(), ReplyMode::displayName);
        addInfoLine(x, describeCredentials());

        addButtonRow(x, "打开配置文件夹", () -> openConfigFolder());
        addHintLine(x, "提示：API Key 和 URL 请编辑 config/dsassistant_credentials.json");

        modelBox = addEditBox(x, "模型名称", config.model(), null);

        personalityButton = addCycleButton(x, "人格", Personality.values(), config.personality(),
                (Function<Personality, String>) Personality::displayName,
                (btn, personality) -> customPromptBox.setVisible(personality.isCustom()));
        customPromptBox = addEditBox(x, "自定义提示词（人格为“自定义”时生效）", config.customPrompt(), null);
        updateCustomPromptVisibility(config.personality());

        playerListBox = addEditBox(x, "玩家名单（用逗号分隔）",
                String.join(",", config.playerListValue().get()), null);

        listTypeButton = addBooleanCycle(x, "名单类型", config.listIsWhitelist());
        autoReplyButton = addBooleanCycle(x, "自动回复", config.autoReplyEnabled());

        maxTokensBox = addEditBox(x, "最大 Token 数 (1 - 2000)", String.valueOf(config.maxTokens()),
                box -> box.setFilter(s -> s.matches("\\d*")));
        temperatureBox = addEditBox(x, "温度 (0.0 - 2.0)", String.valueOf(config.temperature()),
                box -> box.setFilter(s -> s.matches("\\d*\\.?\\d*")));

        int checkboxY = takeRow();
        debugCheckbox = new Checkbox(x, checkboxY, 20, 20, Component.literal("调试模式"), config.debug());
        track(debugCheckbox, checkboxY);
        addRenderableWidget(debugCheckbox);

        int usageY = takeRow();
        usageTextWidget = new StringWidget(Component.literal(UsageTracker.get().formatSummary()), this.font);
        usageTextWidget.setPosition(x, usageY);
        track(usageTextWidget, usageY);
        usageTextWidget.setWidth(CONTROL_WIDTH);
        addRenderableWidget(usageTextWidget);

        // 底部：保存 / 取消（固定在屏幕底端，不随滚动平移）
        int bottomY = this.height - 28;
        addRenderableWidget(Button.builder(Component.literal("保存"), btn -> {
                save();
                onClose();
            }).bounds(x, bottomY, CONTROL_WIDTH / 2 - 5, 20).build());
        addRenderableWidget(Button.builder(Component.literal("取消"), btn -> onClose())
                .bounds(x + CONTROL_WIDTH / 2 + 5, bottomY, CONTROL_WIDTH / 2 - 5, 20).build());

        contentHeight = layoutY + 10;
        applyScroll();
    }

    // ------------------------------------------------------------------
    // 布局辅助
    // ------------------------------------------------------------------

    private int takeRow() {
        int y = layoutY;
        layoutY += ROW_HEIGHT;
        return y;
    }

    /** 登记一个随滚动平移的控件及其基准 Y。 */
    private void track(AbstractWidget widget, int y) {
        scrollables.add(widget);
        baseY.put(widget, y);
    }

    /** 按当前 scrollOffset 改写所有滚动控件的实际 Y，保证命中检测与渲染一致。 */
    private void applyScroll() {
        int offset = scrollOffset();
        for (AbstractWidget widget : scrollables) {
            int y = baseY.get(widget) - offset;
            widget.setY(y);
            // 滚出可视区的控件屏蔽输入（渲染由 scissor 裁剪）
            widget.active = y >= 16 - 2 && y + widget.getHeight() <= this.height - 32 + 2;
        }
    }

    private CycleButton<Boolean> addBooleanCycle(int x, String label, boolean initial) {
        Boolean[] values = initial ? new Boolean[]{true, false} : new Boolean[]{false, true};
        return addCycleButton(x, label, values, initial, value -> value ? "开启" : "关闭", null);
    }

    private <T extends Enum<T>> CycleButton<T> addEnumCycle(int x, String label, T[] values, T initial,
                                                            Function<T, String> text) {
        return addCycleButton(x, label, values, initial, text, null);
    }

    @SuppressWarnings("unchecked")
    private <T> CycleButton<T> addCycleButton(int x, String label, Object values, T initial,
                                              Function<T, String> text,
                                              BiConsumer<CycleButton<T>, T> onChange) {
        CycleButton.Builder<T> builder = CycleButton.<T>builder(value -> Component.literal(text.apply(value)))
                .withValues((T[]) values)
                .withInitialValue(initial)
                .displayOnlyValue();
        int y = takeRow();
        CycleButton<T> button = onChange == null
                ? builder.create(x, y, CONTROL_WIDTH, 20, Component.literal(label + ": "), (btn, value) -> { })
                : builder.create(x, y, CONTROL_WIDTH, 20, Component.literal(label + ": "), onChange::accept);
        track(button, y);
        addRenderableWidget(button);
        return button;
    }

    private EditBox addEditBox(int x, String hint, String initial, Consumer<EditBox> customizer) {
        int y = takeRow();
        EditBox box = new EditBox(this.font, x, y, CONTROL_WIDTH, 20, Component.literal(hint));
        track(box, y);
        box.setValue(initial);
        box.setMaxLength(Integer.MAX_VALUE);
        if (customizer != null) {
            customizer.accept(box);
        }
        addRenderableWidget(box);
        return box;
    }

    private void addInfoLine(int x, String text) {
        StringWidget widget = new StringWidget(Component.literal(text), this.font);
        int y = takeRow();
        widget.setPosition(x, y);
        track(widget, y);
        widget.setWidth(CONTROL_WIDTH);
        widget.setColor(0xFFAAAAAA);
        addRenderableWidget(widget);
    }

    private void addButtonRow(int x, String text, Runnable action) {
        int y = takeRow();
        Button button = Button.builder(Component.literal(text), btn -> action.run())
                .bounds(x, y, CONTROL_WIDTH, 20)
                .build();
        track(button, y);
        addRenderableWidget(button);
    }

    private void addHintLine(int x, String text) {
        StringWidget widget = new StringWidget(Component.literal(text).withStyle(ChatFormatting.GRAY), this.font);
        int y = takeRow();
        widget.setPosition(x, y);
        track(widget, y);
        widget.setWidth(CONTROL_WIDTH);
        addRenderableWidget(widget);
    }

    private void updateCustomPromptVisibility(Personality personality) {
        if (customPromptBox != null) {
            customPromptBox.setVisible(personality.isCustom());
        }
    }

    private String describeCredentials() {
        ApiCredentialsStore.Credentials credentials = ApiCredentialsStore.load();
        String key = credentials.apiKey();
        String keyDisplay = key.isEmpty()
                ? "（未设置）"
                : key.length() > 10 ? key.substring(0, 10) + "..." + key.substring(key.length() - 4) : key;
        String url = credentials.apiUrl();
        String urlDisplay = url.length() > 40 ? url.substring(0, 40) + "..." : url;
        return "API Key: " + keyDisplay + " | URL: " + urlDisplay;
    }

    // ------------------------------------------------------------------
    // 保存
    // ------------------------------------------------------------------

    private void save() {
        config.enabledValue().set(enabledButton.getValue());
        config.modeValue().set(modeButton.getValue());
        config.modelValue().set(modelBox.getValue().trim());
        config.personalityValue().set(personalityButton.getValue());
        config.customPromptValue().set(customPromptBox.getValue().trim());

        List<String> players = Arrays.stream(playerListBox.getValue().split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        config.playerListValue().set(players);
        config.listIsWhitelistValue().set(listTypeButton.getValue());
        config.autoReplyEnabledValue().set(autoReplyButton.getValue());

        config.maxTokensValue().set(parseInRange(maxTokensBox.getValue(), config.maxTokens(), 1, 2000));
        config.temperatureValue().set(parseDoubleInRange(temperatureBox.getValue(), config.temperature(), 0.0, 2.0));

        config.debugValue().set(debugCheckbox.selected());
        config.save();
        DsAssistantMod.LOGGER.info("DS 助手配置已保存");
    }

    /** 解析整数并夹取到 [min, max]；解析失败回退到 fallback。 */
    private static int parseInRange(String input, int fallback, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(input.trim())));
        } catch (NumberFormatException e) {
            DsAssistantMod.LOGGER.warn("无效的数值输入 \"{}\"，保留原值 {}", input, fallback);
            return Math.max(min, Math.min(max, fallback));
        }
    }

    /** 解析小数并夹取到 [min, max]；解析失败回退到 fallback。 */
    private static double parseDoubleInRange(String input, double fallback, double min, double max) {
        try {
            return Math.max(min, Math.min(max, Double.parseDouble(input.trim())));
        } catch (NumberFormatException e) {
            DsAssistantMod.LOGGER.warn("无效的小数输入 \"{}\"，保留原值 {}", input, fallback);
            return Math.max(min, Math.min(max, fallback));
        }
    }

    private void openConfigFolder() {
        File configDir = new File("config");
        if (!configDir.exists() && !configDir.mkdirs()) {
            DsAssistantMod.LOGGER.error("无法创建 config 文件夹");
            return;
        }
        Util.getPlatform().openFile(configDir);
    }

    // ------------------------------------------------------------------
    // 滚动与渲染
    // ------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        usageTextWidget.setMessage(Component.literal(UsageTracker.get().formatSummary()));
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - this.height);
    }

    private int scrollOffset() {
        return Math.max(0, Math.min(maxScroll(), scrollOffset));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scrollOffset = (int) Math.max(0, Math.min(maxScroll(), scrollOffset - delta * 10));
        applyScroll();
        return true;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(guiGraphics);
        int offset = scrollOffset();
        // 裁剪内容区：标题与底部按钮带不被滚动内容覆盖
        guiGraphics.enableScissor(0, 16, this.width, this.height - 32);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.disableScissor();
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 5, 0xFFFFFF);
        // 底部按钮区背景，避免滚动内容透出
        guiGraphics.fill(0, this.height - 32, this.width, this.height, 0xC0101010);
        renderFixedButtons(guiGraphics, mouseX, mouseY, partialTick);
        renderScrollBar(guiGraphics, offset);
    }

    /** 重绘固定在底部的保存/取消按钮（它们在 scissor 之外被裁剪掉了）。 */
    private void renderFixedButtons(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        for (var renderable : this.renderables) {
            if (renderable instanceof AbstractWidget widget && !scrollables.contains(widget)) {
                widget.render(guiGraphics, mouseX, mouseY, partialTick);
            }
        }
    }

    private void renderScrollBar(GuiGraphics guiGraphics, int offset) {
        int maxScroll = maxScroll();
        if (maxScroll <= 0) {
            return;
        }
        int trackHeight = this.height - 40;
        int barHeight = Math.max(10, (int) ((float) this.height / contentHeight * trackHeight));
        int barY = (int) ((float) offset / maxScroll * (trackHeight - barHeight));
        guiGraphics.fill(this.width - 6, 20 + barY, this.width - 2, 20 + barY + barHeight, 0xFFAAAAAA);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(parent);
    }
}
