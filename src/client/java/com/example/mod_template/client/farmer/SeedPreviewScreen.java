package com.example.mod_template.client.farmer;

import com.example.mod_template.farmer.GraftCrops;
import com.example.mod_template.farmer.SeedGenome;
import com.example.mod_template.net.SeedPreview;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;

import static com.example.mod_template.farmer.SeedBreeding.text;

/** Server supplies both possible results. Closing the window never spends an item. */
public final class SeedPreviewScreen extends Screen {
    private final SeedPreview plan;
    private final SeedGenome normal, promoted;
    private final ItemStack base, donor;
    private boolean upgrade;
    private Button cross, raise;
    private int x, y;
    private static final int PAPER = 0xfff3e7c8, INK = 0xff392919, FOREST = 0xff26493a, GOLD = 0xffffdc83;

    private SeedPreviewScreen(SeedPreview packet, ItemStack main, ItemStack off) {
        super(text("title"));
        plan = packet;
        base = main.copyWithCount(plan.cost());
        donor = off.isEmpty() ? ItemStack.EMPTY : off.copyWithCount(1);
        normal = SeedGenome.decode(plan.genome()).orElse(null);
        promoted = SeedGenome.decode(plan.upgrade()).orElse(null);
        upgrade = normal == null;
    }

    /** Visual regression fixture. Ticket zero never refers to a server transaction. */
    public static Screen example() {
        var seed = new ItemStack(net.minecraft.world.item.Items.CARROT);
        var main = new SeedGenome("minecraft:carrot",List.of("minecraft:carrot","minecraft:beetroot"),
            SeedGenome.FINE | SeedGenome.NEIGHBOUR,4);
        var screen = new SeedPreviewScreen(new SeedPreview(0,"",2,1,main.upgrade(3).encode()),seed,seed);
        return screen;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SeedPreview.TYPE, (packet, ctx) -> {
            var player = ctx.player();
            if (ctx.client().screen != null || player == null) return;
            var screen = new SeedPreviewScreen(packet,player.getMainHandItem(),player.getOffhandItem());
            if (screen.normal != null || screen.promoted != null) ctx.client().setScreen(screen);
        });
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        x = (width - 300) / 2;
        y = (height - 210) / 2;
        cross = addRenderableWidget(Button.builder(text("cross"), b -> select(false)).bounds(x+7,y+24,141,19).build());
        raise = addRenderableWidget(Button.builder(text("raise"), b -> select(true)).bounds(x+152,y+24,141,19).build());
        select(upgrade);
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(x+7,y+183,96,20).build());
        addRenderableWidget(Button.builder(text("accept"), b -> {
            b.active = false;
            ClientPlayNetworking.send(new SeedPreview.Confirm(plan.ticket(), upgrade));
            onClose();
        }).bounds(x+107,y+183,186,20).build());
    }

    private void select(boolean quality) {
        upgrade = quality;
        cross.active = normal != null;
        raise.active = promoted != null;
        cross.setMessage(Component.literal(quality ? "" : "✓ ").append(text("cross")));
        raise.setMessage(Component.literal(quality ? "✓ " : "").append(text("raise")));
    }

    private void line(GuiGraphics g, Component label, int left, int top, int span, int color) {
        float scale = Math.min(1f, span / (float) Math.max(1,font.width(label)));
        g.pose().pushPose();
        g.pose().translate(x+left,y+top,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,label,0,0,color,false);
        g.pose().popPose();
    }

    private ItemStack slot(GuiGraphics g, ItemStack item, int left, int mx, int my) {
        int sx = x+left, sy = y+63;
        g.fill(sx-2,sy-2,sx+18,sy+18,0xffac9064);
        g.fill(sx-1,sy-1,sx+17,sy+17,0xffeee0c0);
        g.renderItem(item,sx,sy);
        g.renderItemDecorations(font,item,sx,sy);
        return mx >= sx-2 && mx < sx+18 && my >= sy-2 && my < sy+18 ? item : ItemStack.EMPTY;
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        super.renderBackground(g,mx,my,delta);
        g.fill(x-3,y-3,x+303,y+213,0xff261e17);
        g.fill(x-1,y-1,x+301,y+211,0xffc7a263);
        g.fill(x,y,x+300,y+210,PAPER);
        g.fill(x,y,x+300,y+21,FOREST);
        line(g,title,9,6,205,GOLD);
        SeedGenome active = upgrade ? promoted : normal;
        if (active != null) {
            line(g,text("levelShort",active.level()),221,6,74,0xffffffff);
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g,mx,my,delta);
        SeedGenome result = upgrade ? promoted : normal;
        if (result == null) return;
        int start = upgrade ? 152 : 7;
        g.fill(x+start,y+43,x+start+141,y+45,0xff388960);
        line(g,text("spent"),11,50,80,INK);
        line(g,text("produce"),112,50,94,INK);
        line(g,text("after"),216,50,76,INK);
        ItemStack hovered = slot(g,base,14,mx,my);
        if (!donor.isEmpty()) {
            line(g,Component.literal("+"),39,67,10,INK);
            ItemStack item = slot(g,donor,55,mx,my);
            if (!item.isEmpty()) hovered = item;
        }
        line(g,Component.literal("→"),87,67,18,FOREST);
        for (int i = 0; i < result.crops().size(); i++) {
            ItemStack item = slot(g,GraftCrops.fruit(result.crops().get(i)),114 + i*23,mx,my);
            if (!item.isEmpty()) hovered = item;
        }
        int stars = upgrade ? result.targetGrade() : plan.stars();
        line(g,Component.literal("★".repeat(stars)),216,66,74,0xff935310);
        g.fill(x+7,y+86,x+293,y+105,FOREST);
        line(g,text("cycles",result.target()),12,91,178,0xffffffff);
        int n = result.target();
        for (int i=0;i<n;i++) g.fill(x+195+i*92/n,y+92,x+195+(i+1)*92/n-1,y+99,GOLD);
        List<Integer> traitBits = new ArrayList<>();
        for (int bit=1;bit<=32;bit*=2) if (result.has(bit)) traitBits.add(bit);
        Component traitTip = null;
        for (int i=0;i<traitBits.size();i++) {
            int bit = traitBits.get(i);
            int left = 9+(i%2)*144, top = 108+(i/2)*14;
            boolean over = mx >= x+left && mx < x+left+138 && my >= y+top && my < y+top+12;
            g.fill(x+left,y+top,x+left+138,y+top+12, over ? 0xffc6d79c : 0xffd5dfb6);
            line(g,text("short."+bit),left+3,top+2,132,FOREST);
            if (over) traitTip = text("gene."+bit);
        }
        line(g,text("careShort"),10,139,280,INK);
        line(g,text(result.rareTrial() || result.has(SeedGenome.SOIL) ? "rich" : "soilShort"),10,152,280,INK);
        line(g,text(result.has(SeedGenome.NEIGHBOUR) ? "near" : "risk"),10,165,280,0xff8c351c);
        if (!hovered.isEmpty()) g.renderTooltip(font,hovered,mx,my);
        else if (traitTip != null) g.renderTooltip(font,traitTip,mx,my);
        else if (raise.isHovered() && promoted == null) g.renderTooltip(font,text("raiseHelp"),mx,my);
        else if (cross.isHovered() && normal == null) g.renderTooltip(font,text("combineHelp"),mx,my);
    }
}
