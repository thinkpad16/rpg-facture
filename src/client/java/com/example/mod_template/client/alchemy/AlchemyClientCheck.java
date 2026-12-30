package com.example.mod_template.client.alchemy;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.alchemy.AlchemyContent;
import com.example.mod_template.alchemy.BrewedDrinks;
import com.example.mod_template.alchemy.PotionGrade;
import com.example.mod_template.alchemy.ProfessionEffects;
import com.example.mod_template.alchemy.WeaponOil;
import com.example.mod_template.client.quality.SlotQuality;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;

/**
 * The dev test client's check of what the alchemist's items look like ({@code -PfarmerSelfTest}): their tooltips as the
 * game draws them (stars, the real time of a drink, never Loot n Explore's ticks read as seconds) and the art each one
 * resolves to. Writes {@code run/mod_template/alchemy_client_selftest.txt}.
 */
public final class AlchemyClientCheck {

    private static final boolean ENABLED = Boolean.getBoolean("mod_template.farmerSelfTest");
    private static int ticks;

    private AlchemyClientCheck() {
    }

    public static void register() {
        if (!ENABLED) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level != null && mc.player != null && ++ticks == 160) {
                run(mc);
            }
        });
    }

    private static void run(Minecraft mc) {
        List<String> out = new ArrayList<>();
        boolean ok = true;

        // a text of the world names the key «use» is bound to, a window's text keeps the mouse button
        String line = "message.mod_template.oil.no_weapon";
        String window = "screen.mod_template.jewelcraft.footer_guide";
        var use = mc.options.keyUse;
        var bound = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(use);
        use.setKey(use.getDefaultKey());
        String before = Component.translatable(line).getString();
        String windowBefore = Component.translatable(window).getString();
        use.setKey(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.k"));
        String after = Component.translatable(line).getString();
        String named = "[" + use.getTranslatedKeyMessage().getString() + "]"; // a Ukrainian keyboard says «Л» for K
        boolean keys = !after.equals(before) && after.contains(named) && Component.translatable(window).getString().equals(windowBefore);
        use.setKey(bound);
        ok &= keys;
        out.add("bound keys: «" + before + "» → «" + after + "»" + (keys ? " (ok)" : " (FAIL)"));
        Item.TooltipContext ctx = Item.TooltipContext.of(mc.level);
        float tps = ctx.tickRate();

        // the pack's case: Svablod's Brew, brewed plain with «Печать Зіллєвара» — 4 min × 1.15 is 04:36, not 01:20:00
        var svablod = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("loot_n_explore:svablods_brew"));
        if (svablod.isPresent()) {
            ItemStack s = new ItemStack(svablod.get());
            PotionGrade.write(s, PotionGrade.PLAIN);
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putFloat(PotionGrade.DRINK_TIME, 1.15f));
            List<String> lines = text(mc, s, ctx);
            List<MobEffectInstance> real = BrewedDrinks.brewedEffects(s);
            boolean b = !real.isEmpty() && real.get(0).getDuration() == 5520 && lines.stream().anyMatch(l -> l.startsWith("★★☆☆"))
                && shows(lines, real.get(0), tps) && lines.stream().noneMatch(l -> l.contains("01:20:00"))
                && (real.size() < 2 || shows(lines, real.get(1), tps)) && SlotQuality.stars(s) == 2;
            ok &= b;
            out.add("svablods_brew (plain, +15%): " + String.join(" | ", lines) + (b ? " ok" : " FAIL"));
        } else {
            out.add("svablods_brew: no loot_n_explore");
        }

        // a Loot n Explore drink nobody brewed: still its real time (one minute), no stars
        var juice = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("loot_n_explore:apple_juice"));
        if (juice.isPresent()) {
            ItemStack s = new ItemStack(juice.get());
            List<String> lines = text(mc, s, ctx);
            List<MobEffectInstance> real = BrewedDrinks.brewedEffects(s);
            boolean b = !real.isEmpty() && shows(lines, real.get(0), tps) && lines.stream().noneMatch(l -> l.contains("★"))
                && SlotQuality.stars(s) == 0;
            ok &= b;
            out.add("apple_juice (not brewed): " + String.join(" | ", lines) + (b ? " ok" : " FAIL"));
        }

        // a perfect swiftness from the table: ★★★★, its lengthened time, the vanilla bottle
        ItemStack swift = PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS);
        Alchemy.bake(swift, PotionGrade.PERFECT, Alchemy.Brewer.NONE, RandomSource.create(1));
        List<String> swiftLines = text(mc, swift, ctx);
        MobEffectInstance swiftEffect = swift.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getAllEffects()
            .iterator().next();
        boolean swiftOk = swiftLines.stream().anyMatch(l -> l.startsWith("★★★★")) && shows(swiftLines, swiftEffect, tps)
            && SlotQuality.stars(swift) == 4 && sprites(mc, swift).stream().noneMatch(n -> n.startsWith("mod_template:item/brew/"));
        ok &= swiftOk;
        out.add("swiftness (perfect): " + String.join(" | ", swiftLines) + (swiftOk ? " ok" : " FAIL"));

        // every profession potion and Grand Elixir: its own flask, also once the table has written it out as effects
        int looks = 0;
        List<String> wrong = new ArrayList<>();
        for (var potion : ProfessionEffects.allPotions()) {
            String path = potion.unwrapKey().orElseThrow().location().getPath();
            ItemStack plain = PotionContents.createItemStack(Items.POTION, potion);
            ItemStack brewed = plain.copy();
            Alchemy.bake(brewed, PotionGrade.CLEAR, Alchemy.Brewer.NONE, RandomSource.create(2));
            String want = ModTemplate.MOD_ID + ":item/brew/" + path;
            if (sprites(mc, plain).contains(want) && sprites(mc, brewed).contains(want)) {
                looks++;
            } else {
                wrong.add(path + " " + sprites(mc, brewed));
            }
        }
        boolean looksOk = looks == 14 && wrong.isEmpty();
        ok &= looksOk;
        out.add("brew looks: " + looks + "/14" + (wrong.isEmpty() ? "" : " wrong " + wrong) + (looksOk ? " ok" : " FAIL"));

        // the oils: their own art and the line of what a blow does
        StringBuilder oils = new StringBuilder();
        boolean oilsOk = true;
        for (Item oil : AlchemyContent.oils()) {
            int kind = ((WeaponOil) oil).kind();
            String id = WeaponOil.id(kind);
            ItemStack s = new ItemStack(oil);
            List<String> lines = text(mc, s, ctx);
            Object amount = WeaponOil.amount(kind, 1);
            String says = Component.translatable("tooltip.mod_template.oil." + id, amount).getString();
            boolean b = sprites(mc, s).contains(ModTemplate.MOD_ID + ":item/" + id + "_oil") && lines.contains(says);
            oilsOk &= b;
            oils.append(id).append(b ? " ok " : " FAIL ");
        }
        ok &= oilsOk;
        out.add("oils: " + oils.toString().trim());

        out.add(ok ? "(ok)" : "(FAIL)");
        ModTemplate.LOGGER.info("Alchemy client check: {}", String.join("; ", out));
        Path file = FabricLoader.getInstance().getGameDir().resolve(ModTemplate.MOD_ID).resolve("alchemy_client_selftest.txt");
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, out, StandardCharsets.UTF_8);
        } catch (IOException e) {
            ModTemplate.LOGGER.warn("Could not write the alchemy client check", e);
        }
    }

    private static List<String> text(Minecraft mc, ItemStack stack, Item.TooltipContext ctx) {
        List<String> lines = new ArrayList<>();
        for (Component c : stack.getTooltipLines(ctx, mc.player, TooltipFlag.NORMAL)) {
            lines.add(c.getString());
        }
        return lines;
    }

    /** A line ends with the effect's time as the HUD counts it. */
    private static boolean shows(List<String> lines, MobEffectInstance effect, float tps) {
        String time = "(" + MobEffectUtil.formatDuration(effect, 1f, tps).getString() + ")";
        String name = Component.translatable(effect.getDescriptionId()).getString();
        return lines.stream().anyMatch(l -> l.startsWith(name) && l.endsWith(time));
    }

    /** The textures of the model the item is drawn with. */
    private static Set<String> sprites(Minecraft mc, ItemStack stack) {
        BakedModel model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
        Set<String> names = new HashSet<>();
        for (BakedQuad q : model.getQuads(null, null, RandomSource.create(0))) {
            names.add(q.getSprite().contents().name().toString());
        }
        return names;
    }
}
