package com.elfmcys.ysm.client.gui;

import com.elfmcys.ysm.model.catalog.ModelCatalogSources;
import com.mojang.blaze3d.Blaze3D;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class OpenModelFolderScreen extends Screen {
    private final PlayerModelScreen screen;

    protected OpenModelFolderScreen(PlayerModelScreen screen) {
        super(Component.literal("Open Model Folder"));
        this.screen = screen;
    }

    @Override
    protected void init() {
        int x = (width - 310) / 2;
        int y = height / 2 + 60;
        this.clearWidgets();
        this.addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.open_model_folder.open"), b -> {
            Blaze3D.openPath(ModelCatalogSources.customPath());
        }).bounds(x, y, 150, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.model.return"), b -> {
            minecraft.gui.setScreen(this.screen);
        }).bounds(x + 160, y, 150, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int pMouseX = graphics.mouseX();
        int pMouseY = graphics.mouseY();
        float pPartialTick = graphics.partialTicks();
        graphics.textWithWordWrap(font, Component.translatable("gui.yes_steve_model.open_model_folder.tips"),
                (width - 400) / 2, height / 2 - 80, 400, 0XFFFFFF);
        super.extractRenderState(graphics);
    }
}
