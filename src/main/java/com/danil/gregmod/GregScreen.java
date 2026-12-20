package com.danil.gregmod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class GregScreen extends AbstractContainerScreen<GregMenu> {

    public GregScreen(GregMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 200;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 107;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // Основной фон окна в стиле ванильного интерфейса
        g.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFFC6C6C6);
        // Светлая верхняя/левая рамка
        g.fill(x, y, x + this.imageWidth, y + 2, 0xFFFFFFFF);
        g.fill(x, y, x + 2, y + this.imageHeight, 0xFFFFFFFF);
        // Тёмная нижняя/правая рамка
        g.fill(x, y + this.imageHeight - 2, x + this.imageWidth, y + this.imageHeight, 0xFF555555);
        g.fill(x + this.imageWidth - 2, y, x + this.imageWidth, y + this.imageHeight, 0xFF555555);

        // Рисуем рамки для всех слотов из меню
        for (var slot : this.menu.slots) {
            drawSlotBg(g, x + slot.x - 1, y + slot.y - 1);
        }

        // Небольшие подсказки над слотами брони и рук
        g.drawString(this.font, "Броня", x + 8, y + 39, 0x404040, false);
        g.drawString(this.font, "Руки", x + 116, y + 39, 0x404040, false);
    }

    private void drawSlotBg(GuiGraphics g, int sx, int sy) {
        g.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
        g.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
        g.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
        g.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
        g.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
    }
}