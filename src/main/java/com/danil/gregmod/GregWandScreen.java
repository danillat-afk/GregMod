package com.danil.gregmod;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class GregWandScreen extends Screen {

    private static final int PANEL_W = 292;
    private static final int PANEL_H = 228;

    private GregWandPayloads.WandStateS2C state;

    public GregWandScreen(GregWandPayloads.WandStateS2C state) {
        super(Component.literal("Жезл Грега"));
        this.state = state;
    }

    public void updateState(GregWandPayloads.WandStateS2C newState) {
        this.state = newState;
        this.clearWidgets();
        this.init();
    }

    @Override
    protected void init() {
        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        int x0 = left + 10;
        int w4 = 66;
        int w3 = 89;
        int w2 = 134;
        int g = 3;
        int y = top + 78;

        // Ряд 1: Режимы
        addActionBtn(x0, y, w4, "За мной", "FOLLOW");
        addActionBtn(x0 + (w4 + g), y, w4, "Стой", "STAY");
        addActionBtn(x0 + (w4 + g) * 2, y, w4, "Охрана", "GUARD");
        addActionBtn(x0 + (w4 + g) * 3, y, w4, "Домой", "HOME");
        y += 22;

        // Ряд 2: Доставка
        String dm = this.state.deliveryMode();
        addActionBtn(x0, y, w4, mark("Спрос", "ASK".equals(dm)), "DEL_ASK");
        addActionBtn(x0 + (w4 + g), y, w4, mark("Мне", "TO_OWNER".equals(dm)), "DEL_OWNER");
        addActionBtn(x0 + (w4 + g) * 2, y, w4, mark("Сундук", "TO_CHEST".equals(dm)), "DEL_CHEST");
        addActionBtn(x0 + (w4 + g) * 3, y, w4, mark("Себе", "KEEP".equals(dm)), "DEL_KEEP");
        y += 22;

        // Ряд 3: Профессии
        addActionBtn(x0, y, w4, "Дерево", "CHOP");
        addActionBtn(x0 + (w4 + g), y, w4, "Рыбалка", "FISH");
        addActionBtn(x0 + (w4 + g) * 2, y, w4, "Шахта", "MINE");
        addActionBtn(x0 + (w4 + g) * 3, y, w4, "Еда", "HUNT");
        y += 22;

        // Ряд 4: Печь, факелы, ТП
        addActionBtn(x0, y, w3, "Переплавить", "SMELT");
        String torchLabel = this.state.autoTorches() ? "Факелы: ВКЛ" : "Факелы: ВЫКЛ";
        addActionBtn(x0 + (w3 + g), y, w3, torchLabel, "TOGGLE_TORCHES");
        addActionBtn(x0 + (w3 + g) * 2, y, w3, "Ко мне (ТП)", "TP");
        y += 22;

        // Ряд 5: Строитель по зоне
        addActionBtn(x0, y, w4, "Выровнять", "BUILD_FLATTEN");
        addActionBtn(x0 + (w4 + g), y, w4, "Пол", "BUILD_FLOOR");
        addActionBtn(x0 + (w4 + g) * 2, y, w4, "Стены 3", "BUILD_WALLS");
        addActionBtn(x0 + (w4 + g) * 3, y, w4, "Забор", "BUILD_FENCE");
        y += 24;

        // Ряд 6: Сброс зоны и закрытие
        addActionBtn(x0, y, w2, "Сбросить зону", "CLEAR_ZONE");
        this.addRenderableWidget(
                Button.builder(Component.literal("Закрыть"), btn -> this.onClose())
                        .bounds(x0 + w2 + 4, y, w2, 20)
                        .build()
        );
    }

    private String mark(String label, boolean active) {
        return active ? "• " + label + " •" : label;
    }

    private void addActionBtn(int x, int y, int w, String label, String actionId) {
        Button btn = Button.builder(Component.literal(label), b -> sendAction(actionId))
                .bounds(x, y, w, 20)
                .build();
        btn.active = this.state.hasGreg();
        this.addRenderableWidget(btn);
    }

    private void sendAction(String actionId) {
        ClientPlayNetworking.send(new GregWandPayloads.WandActionC2S(actionId));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);

        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        // Внешняя панель
        g.fill(left, top, left + PANEL_W, top + PANEL_H, 0xF01C222B);
        // Золотистая/бирюзовая рамка
        g.fill(left, top, left + PANEL_W, top + 2, 0xFF3AE0F0);
        g.fill(left, top + PANEL_H - 2, left + PANEL_W, top + PANEL_H, 0xFFD4A22A);
        g.fill(left, top, left + 2, top + PANEL_H, 0xFF3AE0F0);
        g.fill(left + PANEL_W - 2, top, left + PANEL_W, top + PANEL_H, 0xFFD4A22A);

        // Заголовок
        g.drawCenteredString(this.font, "§bЖезл Грега §7— пульт управления", left + PANEL_W / 2, top + 8, 0xFFFFFF);
        g.fill(left + 10, top + 20, left + PANEL_W - 10, top + 21, 0xFF445060);

        if (!this.state.hasGreg()) {
            g.drawCenteredString(this.font, "§cГрег не призван! Используй /greg summon", left + PANEL_W / 2, top + 40, 0xFF7777);
        } else {
            g.drawString(this.font, trim(this.state.statusLine(), 46), left + 12, top + 26, 0xFFE8D5A3, false);
            g.drawString(this.font, "Сундук: §f" + trim(this.state.chestText(), 22), left + 12, top + 40, 0xFFAEC2D6, false);
            g.drawString(this.font, "Печь: §f" + trim(this.state.furnaceText(), 22), left + 150, top + 40, 0xFFAEC2D6, false);
            g.drawString(this.font, "Дом: §f" + trim(this.state.homeText(), 24), left + 12, top + 52, 0xFFAEC2D6, false);
            g.drawString(this.font, "Зона: §e" + trim(this.state.zoneText(), 24), left + 150, top + 52, 0xFFAEC2D6, false);
            g.drawCenteredString(this.font, "§7ПКМ: сундук/печь/кровать • Shift+ПКМ: зона (1→2)", left + PANEL_W / 2, top + 65, 0x8899AA);
        }

        g.drawCenteredString(this.font, "§7Режим • Доставка • Задачи • Печь • Стройка", left + PANEL_W / 2, top + PANEL_H - 12, 0x888888);
    }

    private String trim(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
