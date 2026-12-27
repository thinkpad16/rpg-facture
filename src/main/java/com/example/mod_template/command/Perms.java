package com.example.mod_template.command;

import com.example.mod_template.ModTemplate;
import java.lang.reflect.Method;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;

/**
 * LuckPerms and its like through fabric-permissions-api, asked by name: {@code mod_template.command.<what>}. Where nobody
 * manages permissions (or the node is not set) the operator level decides, as before.
 */
public final class Perms {

    private static Method check;
    private static boolean looked;

    private Perms() {
    }

    public static Predicate<CommandSourceStack> node(String what, int level) {
        return src -> has(src, what, level);
    }

    public static boolean has(CommandSourceStack src, String what, int level) {
        if (!looked) {
            looked = true;
            if (FabricLoader.getInstance().isModLoaded("fabric-permissions-api-v0")) {
                try {
                    for (Method m : Class.forName("me.lucko.fabric.api.permissions.v0.Permissions").getMethods()) {
                        Class<?>[] t = m.getParameterTypes();
                        if (m.getName().equals("check") && t.length == 3 && t[0].isAssignableFrom(CommandSourceStack.class)
                            && t[1] == String.class && t[2] == int.class) {
                            check = m;
                        }
                    }
                } catch (ReflectiveOperationException | LinkageError e) {
                    ModTemplate.LOGGER.warn("The permissions cannot be asked: operators decide", e);
                }
            }
        }
        if (check != null) {
            try {
                return (boolean) check.invoke(null, src, "mod_template.command." + what, level);
            } catch (ReflectiveOperationException e) {
                ModTemplate.LOGGER.warn("The permissions stopped answering: operators decide", e);
                check = null;
            }
        }
        return src.hasPermission(level);
    }
}
