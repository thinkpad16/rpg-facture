package com.example.mod_template.jeweler;

import com.example.mod_template.ModTemplate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.fabricmc.loader.api.FabricLoader;
import net.jewelry.gems.GemComponents;
import net.jewelry.gems.GemCut;
import net.jewelry.gems.GemCutRegistry;
import net.jewelry.gems.GemSockets;
import net.jewelry.gems.SocketsComponent;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Everything that touches the Jewelry mod's gems: cut gems are its stones with a {@code jewelry:cut} component naming one
 * of our {@link GemCatalog} entries, sockets are its {@code jewelry:sockets} component (type {@code jewelry:mounted}).
 * Only used when Jewelry is loaded with its sockets on ({@link #on()}).
 */
public final class GemLink {

    public static final ResourceLocation MOUNTED = ResourceLocation.fromNamespaceAndPath("jewelry", "mounted");
    /** Set on a gem taken out of a socket (it keeps it through any number of re-settings). */
    public static final String INLAID_KEY = "mod_template_inlaid";

    private GemLink() {
    }

    private static Boolean loaded;

    public static boolean on() {
        if (loaded == null) {
            loaded = FabricLoader.getInstance().isModLoaded("jewelry");
        }
        return loaded && GemSockets.enabled();
    }

    // ------------------------------------------------------------------ cuts

    /** The registry holder of one of our entries, if it loaded (an entry of a mod the pack lacks does not). */
    public static Optional<Holder.Reference<GemCut>> holder(Level level, String path) {
        Registry<GemCut> reg = GemCutRegistry.from(level);
        return reg == null ? Optional.empty() : reg.getHolder(ResourceKey.create(GemCutRegistry.KEY, ModTemplate.id(path)));
    }

    /** The cuts of a stone that exist in this world, in the catalog's order. */
    public static List<GemCatalog.Cut> available(Level level, String stone) {
        List<GemCatalog.Cut> out = new ArrayList<>();
        for (GemCatalog.Cut c : GemCatalog.of(stone)) {
            if (holder(level, c.entry(0)).isPresent()) {
                out.add(c);
            }
        }
        return out;
    }

    /** A cut gem of this cut and grade (0..3), legendary or not; empty when the entry did not load. */
    public static ItemStack cutGem(Level level, GemCatalog.Cut cut, int grade, boolean legendary) {
        return holder(level, legendary ? cut.legendaryEntry() : cut.entry(grade)).map(GemCut::stack).orElse(ItemStack.EMPTY);
    }

    /** What one of our cut gems (or a socket's gem) is: its cut, grade and legendary; null for anything else. */
    @Nullable
    public static GemCatalog.Entry entryOf(Holder<GemCut> cut) {
        Optional<ResourceLocation> id = GemCut.idOf(cut);
        if (id.isEmpty() || !id.get().getNamespace().equals(ModTemplate.MOD_ID)) {
            return null;
        }
        return GemCatalog.parse(id.get().getPath());
    }

    @Nullable
    public static GemCatalog.Entry entryOf(ItemStack stack) {
        if (stack.isEmpty() || !on()) {
            return null;
        }
        Holder<GemCut> cut = stack.get(GemComponents.CUT);
        return cut == null ? null : entryOf(cut);
    }

    /** A cut stone (ours or Jewelry's own), as opposed to a raw one. */
    public static boolean isCut(ItemStack stack) {
        return on() && !stack.isEmpty() && stack.has(GemComponents.CUT);
    }

    // ------------------------------------------------------------------ sockets

    /** True for a gem that has already been inlaid once. */
    public static boolean inlaid(ItemStack gem) {
        var d = gem.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return d != null && d.copyTag().getBoolean(INLAID_KEY);
    }

    public static int sockets(ItemStack stack) {
        if (!on()) {
            return 0;
        }
        SocketsComponent s = stack.get(GemComponents.SOCKETS);
        return s == null ? 0 : s.count();
    }

    public static int filled(ItemStack stack) {
        if (!on()) {
            return 0;
        }
        SocketsComponent s = stack.get(GemComponents.SOCKETS);
        return s == null ? 0 : s.filled();
    }

    /** Gives the piece {@code n} more empty sockets. */
    public static void addSockets(ItemStack stack, int n) {
        if (!on() || n <= 0) {
            return;
        }
        SocketsComponent s = stack.get(GemComponents.SOCKETS);
        stack.set(GemComponents.SOCKETS, s == null ? SocketsComponent.empty(n, MOUNTED) : s.withAddedSockets(n, MOUNTED));
    }

    /** Sets a gem into the first empty socket; false when there is none. */
    public static boolean insert(ItemStack piece, ItemStack gem) {
        if (!on()) {
            return false;
        }
        SocketsComponent s = piece.get(GemComponents.SOCKETS);
        Holder<GemCut> cut = gem.get(GemComponents.CUT);
        if (s == null || cut == null || !s.hasEmptySocket()) {
            return false;
        }
        piece.set(GemComponents.SOCKETS, s.withGem(cut, SocketsComponent.Socket::isEmpty));
        return true;
    }

    /** Takes the last gem out of a piece: the gem, or empty when none is set. */
    public static ItemStack takeLast(ItemStack piece) {
        if (!on()) {
            return ItemStack.EMPTY;
        }
        SocketsComponent s = piece.get(GemComponents.SOCKETS);
        if (s == null) {
            return ItemStack.EMPTY;
        }
        List<SocketsComponent.Socket> list = new ArrayList<>(s.sockets());
        for (int i = list.size() - 1; i >= 0; i--) {
            Optional<Holder<GemCut>> g = list.get(i).gem();
            if (g.isPresent()) {
                list.set(i, list.get(i).cleared());
                piece.set(GemComponents.SOCKETS, new SocketsComponent(list));
                ItemStack out = GemCut.stack(g.get());
                // a gem that has sat in a socket is marked: setting it again pays no inlay experience
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, out, t -> t.putBoolean(INLAID_KEY, true));
                return out;
            }
        }
        return ItemStack.EMPTY;
    }

    /** The cuts set in a piece, socket by socket (empty sockets left out). */
    public static List<Holder<GemCut>> gems(ItemStack piece) {
        List<Holder<GemCut>> out = new ArrayList<>();
        if (!on()) {
            return out;
        }
        SocketsComponent s = piece.get(GemComponents.SOCKETS);
        if (s != null) {
            for (SocketsComponent.Socket socket : s.sockets()) {
                socket.gem().ifPresent(out::add);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ what a gem gives

    /** The modifier one value of a cut gives; the attribute may come from a mod that is not installed. */
    public static Optional<Holder.Reference<Attribute>> attribute(GemCatalog.Cut cut) {
        return BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(cut.attribute()));
    }

    public static AttributeModifier.Operation operation(GemCatalog.Cut cut) {
        return switch (cut.operation()) {
            case "add_value" -> AttributeModifier.Operation.ADD_VALUE;
            case "add_multiplied_total" -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
        };
    }

    /** A legendary gem's second face (its pair's ★★ value), for the socket at {@code index} under {@code base}. */
    public static void legendarySecond(Holder<GemCut> cut, ResourceLocation base, int index,
                                       BiConsumer<Holder<Attribute>, AttributeModifier> out) {
        GemCatalog.Entry e = entryOf(cut);
        if (e == null || !e.legendary()) {
            return;
        }
        GemCatalog.Cut second = GemCatalog.pair(e.cut());
        attribute(second).ifPresent(a -> out.accept(a, new AttributeModifier(base.withSuffix("/legendary_" + index),
            second.value(GemCatalog.LEGENDARY_SECOND_GRADE), operation(second))));
    }

    /**
     * Every modifier the gems in a piece give (the second face of legendary ones too), each with its own id under
     * {@code base}: for rings and necklaces, which Jewelry's own sockets do not reach in trinket slots.
     */
    public static void gemModifiers(ItemStack piece, ResourceLocation base, BiConsumer<Holder<Attribute>, AttributeModifier> out) {
        List<Holder<GemCut>> gems = gems(piece);
        for (int i = 0; i < gems.size(); i++) {
            Holder<GemCut> cut = gems.get(i);
            if (cut.value().bonus() instanceof net.jewelry.api.bonus.AttributeBonus b) {
                int index = i;
                b.resolveAttribute().ifPresent(a -> out.accept(a, b.modifier(base.withSuffix("/gem_" + index))));
            }
            legendarySecond(cut, base, i, out);
        }
    }
}
