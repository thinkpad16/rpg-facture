package com.example.mod_template.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * The mod's texts name the usual keys («ПКМ», «ЛКМ», «Shift»). For a player who bound use, attack or sneak to something
 * else they name that key instead. Texts of windows are left alone: there the mouse and Shift are always the real ones.
 */
public final class BoundKeys {

    private static final Pattern NAMES = Pattern.compile(
        "(ПКМ|\\bRMB\\b|\\b[Rr]ight[- ]click(?:ing)?\\b)|(ЛКМ|\\bLMB\\b|\\b[Ll]eft[- ]click(?:ing)?\\b)|(\\bShift\\b|\\b[Ss]neak\\b)");

    private BoundKeys() {
    }

    /** Called for every text the game looks up: nearly always returns at one of the first two checks. */
    public static String apply(String key, String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null
            || mc.options.keyUse.isDefault() && mc.options.keyAttack.isDefault() && mc.options.keyShift.isDefault()
            || !key.contains(".mod_template.") || window(key)) {
            return text;
        }
        return replace(text, name(mc.options.keyUse), name(mc.options.keyAttack), name(mc.options.keyShift));
    }

    /** Null for a key left as it is. */
    static String replace(String text, String use, String attack, String sneak) {
        Matcher m = NAMES.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String now = m.group(1) != null ? use : m.group(2) != null ? attack : sneak;
            m.appendReplacement(out, Matcher.quoteReplacement(now == null ? m.group() : "[" + now + "]"));
        }
        return m.appendTail(out).toString();
    }

    private static boolean window(String key) {
        return key.startsWith("screen.") && !key.equals("screen.mod_template.table.stir") || key.startsWith("ui.")
            || key.equals("message.mod_template.repair_kit.what") || key.equals("emi.mod_template.forging.flames_click");
    }

    private static String name(KeyMapping key) {
        return key.isDefault() ? null : key.getTranslatedKeyMessage().getString();
    }
}
