package com.example.mod_template.client.compat.jade;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.client.alchemy.BrewClient;
import com.example.mod_template.client.alchemy.StationClient;
import com.example.mod_template.client.inspect.InspectEmbed;
import com.example.mod_template.client.inspect.InspectPanel;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.ui.Element;

/**
 * Jade's side of the profession cards (loaded only through its "jade" entrypoint). Jade draws its block tooltip at
 * the top of the screen, where our cards are; so a block's card (the hearth's heat, an ore's richness, a crop's
 * stars...) goes inside Jade's tooltip, under its name, and our own card of that block is left out. A card that is
 * not a block's (the metal in the tongs) goes under Jade's box. It can be turned off in Jade's settings
 * ("Professions: block cards"); our own card then comes back below Jade's box.
 */
@WailaPlugin
public final class JadeInspect implements IWailaPlugin {

    static final ResourceLocation UID = ModTemplate.id("inspect");

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Provider.INSTANCE, Block.class);
        registration.addAfterRenderCallback((box, rect, g, accessor) -> {
            Rect2i r = rect.rect;
            InspectEmbed.markBox(r.getY() + r.getHeight());
        });
        // the pot and the hourglass stand higher than the alchemy table's block: Jade's own ray sees the wall behind them
        registration.addRayTraceCallback((hit, accessor, original) -> {
            Minecraft mc = Minecraft.getInstance();
            if (StationClient.mine(mc, StationClient.aimed(mc))) {
                return null; // the same at the small stations
            }
            BrewClient.Aim aim = BrewClient.aim(mc, mc.hitResult);
            if (aim != null && mc.player != null && aim.table().hand() != null && mc.player.getUUID().equals(aim.table().brewerId())) {
                return null; // the brewer's eyes are on the pot: everything is said over it
            }
            if (aim == null || accessor instanceof BlockAccessor b && b.getBlock() instanceof AlchemyTableBlock) {
                return accessor;
            }
            BlockHitResult at = (BlockHitResult) mc.hitResult;
            return registration.blockAccessor().hit(at).blockState(mc.level.getBlockState(at.getBlockPos()))
                .blockEntity(mc.level.getBlockEntity(at.getBlockPos())).build();
        });
        InspectEmbed.setExternalActiveCheck(state -> {
            IWailaConfig cfg = IWailaConfig.get();
            if (!cfg.getGeneral().shouldDisplayTooltip()
                || !cfg.getGeneral().getDisplayBlocks()
                || !cfg.getPlugin().get(UID)) {
                return false;
            }
            if (cfg.getGeneral().getDisplayMode() == IWailaConfig.DisplayMode.HOLD_KEY) {
                return InspectEmbed.embedded();
            }
            return !registration.shouldHide(state);
        });
    }

    private enum Provider implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            InspectPanel panel = InspectEmbed.blockPanel(accessor.getHitResult(), 1f);
            if (panel != null) {
                tooltip.add(new PanelElement(panel));
            }
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }

        /** After the other lines of the block (its name first), before the mod's name at the bottom. */
        @Override
        public int getDefaultPriority() {
            return 5000;
        }
    }

    private static final class PanelElement extends Element {
        private final InspectPanel panel;

        PanelElement(InspectPanel panel) {
            this.panel = panel;
        }

        @Override
        public Vec2 getSize() {
            return new Vec2(panel.width(), panel.height() + 3);
        }

        @Override
        public void render(GuiGraphics g, float x, float y, float maxX, float maxY) {
            panel.draw(g, Math.round(x), Math.round(y) + 2);
            InspectEmbed.markEmbedded();
        }
    }
}
