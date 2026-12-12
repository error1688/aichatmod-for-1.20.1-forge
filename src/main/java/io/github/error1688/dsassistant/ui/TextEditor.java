package io.github.error1688.dsassistant.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.function.Consumer;

final class TextEditor extends Screen {
    private final Screen parent;
    private final Consumer<String> save;
    private String value;

    TextEditor(Screen parent, String title, String value, Consumer<String> save) {
        super(Component.literal(title));
        this.parent = parent;
        this.save = save;
        this.value = value;
    }
    @Override protected void init() {
        int w = Math.min(420, width - 28);
        var box = addRenderableWidget(new MultiLineEditBox(font, (width - w) / 2, 32, w, height - 75, Component.empty(), title));
        box.setCharacterLimit(Math.max(value.length(), 8192));
        box.setValue(value);
        box.setValueListener(s -> value = s);
        setInitialFocus(box);
        if (save != null) addRenderableWidget(Button.builder(Component.literal("确定"), button -> {
            if (!value.isBlank()) { save.accept(value); onClose(); }
        }).bounds(width / 2 - 105, height - 32, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("返回"), button -> onClose())
                .bounds(width / 2 + (save == null ? -50 : 5), height - 32, 100, 20).build());
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 12, 0x88E8DC);
        super.render(g, mx, my, delta);
    }
}
