package com.example.mod_template.orders;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.royal.MastersConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/** All open orders of the world and today's royal orders each player has done. Every board shows the same. */
public final class Orders extends SavedData {

    private static final Factory<Orders> FACTORY = new Factory<>(Orders::new, Orders::load, null);

    private record Done(long day, Set<String> recipes) {
    }

    private final List<Order> open = new ArrayList<>();
    /** Payments of orders whose wanted thing no longer exists: given back to their owners at the first chance. */
    private final List<Order> orphans = new ArrayList<>();
    private final Map<UUID, Done> royal = new HashMap<>();
    private int nextId = 1;

    public static Orders get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "mod_template_orders");
    }

    public List<Order> open() {
        return open;
    }

    @Nullable
    public Order byId(int id) {
        for (Order o : open) {
            if (o.id() == id) {
                return o;
            }
        }
        return null;
    }

    public long count(UUID owner) {
        return open.stream().filter(o -> o.owner().equals(owner)).count();
    }

    public int newId() {
        setDirty();
        return nextId++;
    }

    public void add(Order order) {
        open.add(order);
        setDirty();
    }

    /** Takes the order off the board; false when it is no longer there. */
    public boolean remove(Order order) {
        boolean was = open.removeIf(o -> o.id() == order.id());
        setDirty();
        return was;
    }

    /** Orders past their day (and those nobody can ever fill), taken off the board. */
    public List<Order> takeExpired(long now) {
        List<Order> out = new ArrayList<>(orphans);
        for (Order o : open) {
            if (o.until() <= now) {
                out.add(o);
            }
        }
        if (!out.isEmpty()) {
            orphans.clear();
            open.removeAll(out);
            setDirty();
        }
        return out;
    }

    public Set<String> royalDone(UUID who) {
        Done d = royal.get(who);
        return d == null || d.day() != MastersConfig.today() ? Set.of() : d.recipes();
    }

    public void markRoyal(UUID who, String recipe) {
        Set<String> done = new HashSet<>(royalDone(who));
        done.add(recipe);
        royal.put(who, new Done(MastersConfig.today(), done));
        setDirty();
    }

    private static Orders load(CompoundTag tag, HolderLookup.Provider registries) {
        Orders all = new Orders();
        all.nextId = Math.max(1, tag.getInt("next"));
        for (Tag t : tag.getList("orders", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            Order o = Order.load(one, registries);
            if (o != null) {
                all.open.add(o);
            } else {
                ModTemplate.LOGGER.warn("An order of {} asks for a thing that no longer exists: its payment goes back", one.getString("name"));
                all.orphans.add(new Order(one.getInt("id"), one.getUUID("owner"), one.getString("name"),
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER), 1, 0, Order.payOf(one, registries),
                    one.getLong("coins"), "", 0));
            }
        }
        for (Tag t : tag.getList("royal", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            Set<String> done = new HashSet<>();
            one.getList("done", Tag.TAG_STRING).forEach(s -> done.add(s.getAsString()));
            all.royal.put(one.getUUID("id"), new Done(one.getLong("day"), done));
        }
        return all;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("next", nextId);
        ListTag list = new ListTag();
        open.forEach(o -> list.add(o.save(registries)));
        orphans.forEach(o -> list.add(o.save(registries)));
        tag.put("orders", list);
        ListTag days = new ListTag();
        long today = MastersConfig.today();
        royal.forEach((id, d) -> {
            if (d.day() == today) {
                CompoundTag one = new CompoundTag();
                one.putUUID("id", id);
                one.putLong("day", d.day());
                ListTag done = new ListTag();
                d.recipes().forEach(r -> done.add(StringTag.valueOf(r)));
                one.put("done", done);
                days.add(one);
            }
        });
        tag.put("royal", days);
        return tag;
    }
}
