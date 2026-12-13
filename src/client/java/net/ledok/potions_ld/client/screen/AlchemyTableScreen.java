package net.ledok.potions_ld.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.ledok.potions_ld.PotionsLdMod;
import net.ledok.potions_ld.screen.AlchemyTableScreenHandler;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class AlchemyTableScreen extends AbstractContainerScreen<AlchemyTableScreenHandler> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(PotionsLdMod.MOD_ID, "textures/gui/alchemy_table.png");

    public AlchemyTableScreen(AlchemyTableScreenHandler handler, Inventory inventory, Component title) {
        super(handler, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderTexture(0, TEXTURE);
        int x = (width - imageWidth) / 2;
        int y = (height - imageHeight) / 2;
        guiGraphics.blit(TEXTURE, x, y, 0, 0, imageWidth, imageHeight);

        // Draw the empty arrow background
        guiGraphics.blit(TEXTURE, x + 80, y + 31, 176, 16, 25, 16);

        if(menu.isCrafting()) {
            // Draw the filled progress arrow
            guiGraphics.blit(TEXTURE, x + 80, y + 31, 176, 0, menu.getScaledProgress(), 16);
        }
        int stir = menu.stirState();
        if (stir > 0) {
            net.minecraft.network.chat.Component line = stir == 1
                ? net.minecraft.network.chat.Component.translatable("screen.mod_template.table.stir")
                : net.minecraft.network.chat.Component.translatable("screen.mod_template.table.stirred",
                    net.minecraft.network.chat.Component.translatable("message.mod_template.stir.grade." + (stir - 2)));
            guiGraphics.drawCenteredString(font, line, x + 92, y + 58, stir == 1 ? 0xC890FF : 0x9AE6A0);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
        renderBackground(guiGraphics, mouseX, mouseY, delta);
        super.render(guiGraphics, mouseX, mouseY, delta);
        renderTooltip(guiGraphics, mouseX, mouseY);
    }
}
