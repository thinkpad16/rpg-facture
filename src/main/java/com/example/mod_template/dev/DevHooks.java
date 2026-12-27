package com.example.mod_template.dev;

import com.example.mod_template.ModTemplate;

/**
 * The door to the self-tests, showcases and {@code /testground}. They are named here only as text: the released jar is
 * built without them (see {@code gradle/dev-classes.txt}) and then this does nothing.
 */
public final class DevHooks {

    private DevHooks() {
    }

    public static void common() {
        start("com.example.mod_template.dev.DevTools");
    }

    public static void client() {
        start("com.example.mod_template.client.dev.ClientDevTools");
    }

    private static void start(String tools) {
        Runnable all;
        try {
            all = (Runnable) Class.forName(tools).getDeclaredConstructor().newInstance();
        } catch (ClassNotFoundException e) {
            return; // a released jar
        } catch (ReflectiveOperationException e) {
            ModTemplate.LOGGER.warn("The test tools {} did not start", tools, e);
            return;
        }
        all.run();
    }
}
