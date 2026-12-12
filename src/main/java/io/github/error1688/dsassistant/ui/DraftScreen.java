package io.github.error1688.dsassistant.ui;

import io.github.error1688.dsassistant.chat.Assistant;
import io.github.error1688.dsassistant.chat.ReplyCoordinator.Draft;
import io.github.error1688.dsassistant.chat.ReplyPolicy;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class DraftScreen extends Screen {
    private final Screen parent;
    private final Draft draft;
    private String answer;
    private String error = "";

    public DraftScreen(Screen parent, Draft draft) {
        super(Component.literal("回复 " + draft.target().name()));
        this.draft = draft;
        this.parent = parent;
        answer = draft.answer();
    }

    @Override protected void init() {
        int w = Math.min(380, width - 24);
        int x = (width - w) / 2;
        var box = addRenderableWidget(new MultiLineEditBox(font, x, height / 2 - 30, w, 64,
                Component.literal("输入回复"), title));
        box.setCharacterLimit(256);
        box.setValue(answer);
        box.setValueListener(value -> answer = value);
        setInitialFocus(box);
        int y = height / 2 + 55;
        addRenderableWidget(Button.builder(Component.literal("发送到公屏"), button -> {
            if (Assistant.INSTANCE.queue.sendDraft(draft.id(), answer)) onClose();
            else error = "请检查内容、草稿和玩家在线状态";
        }).bounds(x, y, w / 2 - 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("返回"), button -> onClose())
                .bounds(x + w / 2 + 2, y, w / 2 - 2, 20).build());
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, height / 2 - 74, 0x90E8EA);
        String original = font.plainSubstrByWidth(ReplyPolicy.clean(draft.question(), 128), Math.min(380, width - 24));
        g.drawCenteredString(font, original, width / 2, height / 2 - 52, 0xEEEEEE);
        g.drawCenteredString(font, error, width / 2, height / 2 + 40, 0xFF8888);
        super.render(g, mx, my, delta);
    }
}
