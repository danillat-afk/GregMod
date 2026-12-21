package com.danil.gregmod;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class GregWandScreen extends Screen {

    private static final int PANEL_W = 292;
    private static final int PANEL_H = 248;

    private GregWandPayloads.WandStateS2C state;
    private int activeTab = 0; // 0 = Управление, 1 = Голос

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

        // Вкладки
        this.addRenderableWidget(
                Button.builder(Component.literal(mark("Управление", activeTab == 0)), b -> switchTab(0))
                        .bounds(x0, top + 24, w2, 18)
                        .build()
        );
        this.addRenderableWidget(
                Button.builder(Component.literal(mark("Голос", activeTab == 1)), b -> switchTab(1))
                        .bounds(x0 + w2 + 4, top + 24, w2, 18)
                        .build()
        );

        if (activeTab == 1) {
            initVoiceTab(x0, top, w2);
            return;
        }

        int y = top + 98;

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

        // Ряд 3: Профессии (5 кнопок по 52 пикс. + 4 зазора по 3 пикс. = 272)
        int w5 = 52;
        addActionBtn(x0, y, w5, "Дерево", "CHOP");
        addActionBtn(x0 + (w5 + g), y, w5, "Рыба", "FISH");
        addActionBtn(x0 + (w5 + g) * 2, y, w5, "Шахта", "MINE");
        addActionBtn(x0 + (w5 + g) * 3, y, w5, "Еда", "HUNT");
        addActionBtn(x0 + (w5 + g) * 4, y, w5, "Ферма", "FARM");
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

    private void initVoiceTab(int x0, int top, int w2) {
        int fullW = PANEL_W - 20;

        // 1. Субтитры — ВКЛ / ВЫКЛ
        String subLabel = this.state.voiceSubtitles() ? "Субтитры: ВКЛ" : "Субтитры: ВЫКЛ";
        this.addRenderableWidget(
                Button.builder(Component.literal(subLabel), b -> sendAction("VOICE_TOGGLE_SUBTITLES"))
                        .bounds(x0, top + 66, fullW, 20)
                        .build()
        );

        // 2. Остаток лимита (~) — рисуется в renderBackground (некликабельный индикатор)

        // 3. Выбор голоса
        String voiceLabel = "Голос: " + (this.state.voiceName() == null || this.state.voiceName().isBlank()
                ? "Puck"
                : this.state.voiceName());
        this.addRenderableWidget(
                Button.builder(Component.literal(voiceLabel), b -> sendAction("VOICE_CYCLE_VOICE"))
                        .bounds(x0, top + 148, fullW, 20)
                        .build()
        );

        // Кнопка закрытия (единая с основной вкладкой)
        this.addRenderableWidget(
                Button.builder(Component.literal("Закрыть"), btn -> this.onClose())
                        .bounds(x0 + (fullW - w2) / 2, top + 210, w2, 20)
                        .build()
        );
    }

    private void switchTab(int tab) {
        if (this.activeTab == tab) return;
        this.activeTab = tab;
        this.clearWidgets();
        this.init();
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

        if (activeTab == 1) {
            renderVoiceTab(g, left, top);
            return;
        }

        if (!this.state.hasGreg()) {
            g.drawCenteredString(this.font, "§cГрег не призван! Используй /greg summon", left + PANEL_W / 2, top + 60, 0xFF7777);
        } else {
            g.drawString(this.font, trim(this.state.statusLine(), 46), left + 12, top + 46, 0xFFE8D5A3, false);
            g.drawString(this.font, "Сундук: §f" + trim(this.state.chestText(), 22), left + 12, top + 60, 0xFFAEC2D6, false);
            g.drawString(this.font, "Печь: §f" + trim(this.state.furnaceText(), 22), left + 150, top + 60, 0xFFAEC2D6, false);
            g.drawString(this.font, "Дом: §f" + trim(this.state.homeText(), 24), left + 12, top + 72, 0xFFAEC2D6, false);
            g.drawString(this.font, "Зона: §e" + trim(this.state.zoneText(), 24), left + 150, top + 72, 0xFFAEC2D6, false);
            g.drawCenteredString(this.font, "§7ПКМ: сундук/печь/кровать • Shift+ПКМ: зона (1→2)", left + PANEL_W / 2, top + 85, 0x8899AA);
        }

        g.drawCenteredString(this.font, "§7Режим • Доставка • Задачи • Печь • Стройка", left + PANEL_W / 2, top + PANEL_H - 12, 0x888888);
    }

    private void renderVoiceTab(GuiGraphics g, int left, int top) {
        int x0 = left + 10;
        int fullW = PANEL_W - 20;

        g.drawCenteredString(this.font, "§7Отключает только текст голосовых ответов", left + PANEL_W / 2, top + 90, 0x8899AA);

        // 2. Индикатор примерного остатка минутного лимита входных токенов (только проценты)
        int boxY = top + 110;
        g.fill(x0, boxY, x0 + fullW, boxY + 24, 0xCC131820);
        g.fill(x0, boxY, x0 + fullW, boxY + 1, 0xFF445060);
        g.fill(x0, boxY + 23, x0 + fullW, boxY + 24, 0xFF445060);
        g.fill(x0, boxY, x0 + 1, boxY + 24, 0xFF445060);
        g.fill(x0 + fullW - 1, boxY, x0 + fullW, boxY + 24, 0xFF445060);

        int pct = this.state.voiceLimitPercent();
        String label = "Остаток лимита (~): ";
        String value;
        int color;
        if (pct < 0) {
            value = "—";
            color = 0xFFA0AAB4;
        } else if (pct >= 60) {
            value = pct + "%";
            color = 0xFF55FF55;
        } else if (pct >= 25) {
            value = pct + "%";
            color = 0xFFFFFF55;
        } else {
            value = pct + "%";
            color = 0xFFFF5555;
        }

        int totalW = this.font.width(label) + this.font.width(value);
        int textX = left + (PANEL_W - totalW) / 2;
        int textY = boxY + 8;
        g.drawString(this.font, label, textX, textY, 0xFFD0DCE8, false);
        g.drawString(this.font, value, textX + this.font.width(label), textY, color, false);

        // Подпись под выбором голоса
        g.drawCenteredString(this.font, "§7Применится при следующей голосовой сессии", left + PANEL_W / 2, top + 172, 0x8899AA);
        g.drawCenteredString(this.font, "§7Субтитры • Лимит • Голос", left + PANEL_W / 2, top + PANEL_H - 12, 0x888888);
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
