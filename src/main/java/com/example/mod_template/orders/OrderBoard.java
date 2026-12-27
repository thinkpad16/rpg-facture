package com.example.mod_template.orders;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.craft.Stars;
import com.example.mod_template.mixin.PlayerListSave;
import com.example.mod_template.orders.OrderPayloads.Create;
import com.example.mod_template.orders.OrderPayloads.Do;
import com.example.mod_template.orders.OrderPayloads.Open;
import com.example.mod_template.orders.OrderPayloads.Paid;
import com.example.mod_template.orders.OrderPayloads.Part;
import com.example.mod_template.orders.OrderPayloads.Royal;
import com.example.mod_template.orders.OrderPayloads.View;
import com.example.mod_template.profession.PlayerProfessions;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.royal.Coins;
import com.example.mod_template.royal.Masterwork;
import com.example.mod_template.royal.MastersConfig;
import com.example.mod_template.royal.Parcels;
import com.example.mod_template.royal.RoyalContent;
import com.example.mod_template.royal.Stock;
import com.example.mod_template.station.StationRecipe;
import com.example.mod_template.station.StationRecipes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jetbrains.annotations.Nullable;

/**
 * The order board: players ask each other's crafts for a payment that waits on the board, and the king asks everybody.
 * The window only shows copies. Every deed is one step here: a payment leaves the bag before the order appears, the
 * delivered thing leaves the bag before the payment is handed over, and what does not fit waits in {@link Parcels}.
 */
public final class OrderBoard {

    /** A stack with more written on it than this does not go on the board: everybody who opens it would download it. */
    private static final int MAX_DATA = 8192;
    private static final long DAY = 24L * 60 * 60 * 1000;
    /** Players whose coins the bank is still moving. */
    private static final Set<UUID> PAYING = new HashSet<>();

    private OrderBoard() {
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Open.TYPE, Open.CODEC);
        PayloadTypeRegistry.playS2C().register(Part.TYPE, Part.CODEC);
        PayloadTypeRegistry.playC2S().register(Do.TYPE, Do.CODEC);
        PayloadTypeRegistry.playC2S().register(Create.TYPE, Create.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Do.TYPE, (payload, context) -> context.server().execute(() -> {
            ServerPlayer p = context.player();
            if (!Masterwork.near(p, payload.pos(), RoyalContent.ORDER_BOARD)) {
                return;
            }
            Component no = switch (payload.what()) {
                case DELIVER -> deliver(p, payload.id());
                case CANCEL -> cancel(p, payload.id());
                case ROYAL -> royal(p, payload.recipe());
                case COLLECT -> {
                    yield Parcels.get(p.server).collect(p) ? null : Component.translatable("message.mod_template.parcels.full");
                }
            };
            tell(p, no);
            open(p, payload.pos());
        }));
        ServerPlayNetworking.registerGlobalReceiver(Create.TYPE, (payload, context) -> context.server().execute(() -> {
            ServerPlayer p = context.player();
            if (Masterwork.near(p, payload.pos(), RoyalContent.ORDER_BOARD)) {
                create(p, payload, () -> open(p, payload.pos()));
            }
        }));
        ServerLifecycleEvents.SERVER_STARTING.register(server -> MastersConfig.load());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PAYING.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 1200 == 0) {
                expire(server);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Parcels.get(server).readNotes(handler.getPlayer());
            if (!Parcels.get(server).of(handler.getPlayer().getUUID()).isEmpty()) {
                handler.getPlayer().sendSystemMessage(Component.translatable("message.mod_template.parcels.waiting").withStyle(ChatFormatting.GOLD));
            }
        });
    }

    public static void open(ServerPlayer p, BlockPos pos) {
        expire(p.server);
        if (!coinsAllowed()) {
            send(p, pos, -1);
        } else {
            Coins.balance(p, coins -> send(p, pos, coins));
        }
    }

    private static boolean coinsAllowed() {
        return MastersConfig.get().orders.coins && Coins.exist();
    }

    private static void send(ServerPlayer p, BlockPos pos, long coins) {
        if (p.hasDisconnected()) {
            return;
        }
        Orders orders = Orders.get(p.server);
        Set<String> done = orders.royalDone(p.getUUID());
        PlayerProfessions data = ProfessionService.get(p);
        List<Royal> royals = new ArrayList<>();
        for (RecipeHolder<StationRecipe> h : RoyalOrders.today(data)) {
            royals.add(new Royal(h.id(), royalClosed(h, done)));
        }
        // icons only: the things themselves wait on the server
        List<ItemStack> parcels = Parcels.get(p.server).of(p.getUUID()).stream().limit(27)
            .map(s -> new ItemStack(s.getItem(), Math.min(s.getCount(), 99))).toList();
        MastersConfig.Orders rules = MastersConfig.get().orders;
        ServerPlayNetworking.send(p, new Open(pos, royals, parcels, coins, rules.openPerPlayer, rules.days));
        List<View> batch = new ArrayList<>();
        for (Order o : orders.open()) {
            batch.add(new View(o.id(), o.ownerName(), o.owner().equals(p.getUUID()), o.want(), o.count(), o.stars(), o.pay(), o.coins(),
                o.only(), o.until()));
            if (batch.size() == 3) {
                ServerPlayNetworking.send(p, new Part(List.copyOf(batch)));
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            ServerPlayNetworking.send(p, new Part(List.copyOf(batch)));
        }
    }

    // ---------------------------------------------------------------- players' orders

    private static void create(ServerPlayer p, Create ask, Runnable after) {
        MastersConfig.Orders rules = MastersConfig.get().orders;
        Orders orders = Orders.get(p.server);
        String only = ask.only().trim();
        Component no = null;
        if (PAYING.contains(p.getUUID())) {
            return;
        } else if (ask.want().isEmpty() || ask.count() < 1 || ask.count() > OrderPayloads.COUNT || ask.stars() < 0 || ask.stars() > 4
            || ask.coins() < 0 || ask.coins() > 0 && !coinsAllowed()) {
            no = line("bad");
        } else if (orders.count(p.getUUID()) >= rules.openPerPlayer) {
            no = line("limit", rules.openPerPlayer);
        } else if (orders.open().size() >= rules.total) {
            no = line("full");
        } else if (only.equalsIgnoreCase(p.getGameProfile().getName())) {
            no = line("self");
        }
        List<ItemStack> pay = no == null ? takePayment(p, ask.pay()) : null;
        if (pay == null) {
            tell(p, no != null ? no : line("payment"));
            after.run();
            return;
        }
        MinecraftServer server = p.server;
        UUID who = p.getUUID();
        String name = p.getGameProfile().getName();
        ItemStack want = Order.plain(ask.want());
        PAYING.add(who);
        Coins.take(p, ask.coins(), "order", paid -> {
            PAYING.remove(who);
            if (!paid) {
                Parcels.give(server, who, pay);
                tell(p, line("coins", ask.coins()));
            } else {
                orders.add(new Order(orders.newId(), who, name, want, ask.count(), ask.stars(), pay, ask.coins(), only,
                    System.currentTimeMillis() + rules.days * DAY));
                keep(p);
                if (!only.isEmpty() && server.getPlayerList().getPlayerByName(only) == null) {
                    p.sendSystemMessage(Component.translatable("message.mod_template.orders.only_away", only).withStyle(ChatFormatting.YELLOW));
                }
                p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
            }
            after.run();
        });
    }

    /** Takes the chosen stacks out of the bag, all or (when anything is not what the player saw) none: null. */
    @Nullable
    private static List<ItemStack> takePayment(ServerPlayer p, List<Paid> chosen) {
        Inventory bag = p.getInventory();
        Set<Integer> slots = new HashSet<>();
        for (Paid c : chosen) {
            if (c.slot() < 0 || c.slot() >= bag.items.size() || !slots.add(c.slot())) {
                return null;
            }
            ItemStack s = bag.items.get(c.slot());
            if (s.isEmpty() || !ItemStack.matches(s, c.seen()) || !s.getItem().canFitInsideContainerItems()
                || s.save(p.registryAccess()).toString().length() > MAX_DATA) {
                return null;
            }
        }
        List<ItemStack> out = new ArrayList<>();
        for (Paid c : chosen) {
            out.add(bag.items.get(c.slot()).copyAndClear());
        }
        bag.setChanged();
        return out;
    }

    /** Whether this stack may go to somebody else's order as it is. */
    static boolean good(Order o, ItemStack s) {
        return Order.same(o.want(), s) && Stock.fit(s, o.stars()) && !EnchantmentHelper.hasTag(s, EnchantmentTags.CURSE);
    }

    /** A thing with more in it than the order asks: enchanted, with gems or with a trace. */
    static boolean special(ItemStack s) {
        return s.isEnchanted() || com.example.mod_template.jeweler.GemLink.on() && com.example.mod_template.jeweler.GemLink.filled(s) > 0
            || com.example.mod_template.royal.WeaponTrace.of(s) != null;
    }

    /** A delivery that would take a special thing, waiting for the second press: which order, and until when. */
    private record Sure(int order, long until) {
    }

    private static final java.util.Map<UUID, Sure> SURE = new java.util.HashMap<>();

    /** What an order asks for, out of the bag, plain things first and the poorest stars first; null (and nothing taken) when it is not all there. */
    @Nullable
    static List<ItemStack> takeWanted(List<ItemStack> bag, Order o) {
        List<ItemStack> fit = new ArrayList<>(bag.stream().filter(s -> good(o, s)).toList());
        if (fit.stream().mapToInt(ItemStack::getCount).sum() < o.count()) {
            return null;
        }
        fit.sort(Comparator.comparing(OrderBoard::special).thenComparingInt(Stars::of));
        List<ItemStack> out = new ArrayList<>();
        int need = o.count();
        for (ItemStack s : fit) {
            if (need <= 0) {
                break;
            }
            ItemStack part = s.split(Math.min(need, s.getCount()));
            need -= part.getCount();
            out.add(part);
        }
        return out;
    }

    /** Null when it is done, otherwise why not. */
    @Nullable
    private static Component deliver(ServerPlayer p, int id) {
        Orders orders = Orders.get(p.server);
        Order o = orders.byId(id);
        if (o == null) {
            return line("gone");
        }
        String name = p.getGameProfile().getName();
        if (o.owner().equals(p.getUUID())) {
            return line("own");
        }
        if (!o.mayTake(name)) {
            return line("only", o.only());
        }
        List<ItemStack> bag = p.getInventory().items;
        int plain = bag.stream().filter(s -> good(o, s) && !special(s)).mapToInt(ItemStack::getCount).sum();
        int all = bag.stream().filter(s -> good(o, s)).mapToInt(ItemStack::getCount).sum();
        long now = p.serverLevel().getGameTime();
        Sure sure = SURE.remove(p.getUUID());
        if (all >= o.count() && plain < o.count() && (sure == null || sure.order() != id || now > sure.until())) {
            SURE.put(p.getUUID(), new Sure(id, now + 200));
            return line("special");
        }
        List<ItemStack> goods = takeWanted(bag, o);
        if (goods == null) {
            return whyNot(p, o);
        }
        p.getInventory().setChanged();
        orders.remove(o);
        Parcels.give(p.server, o.owner(), goods);
        Parcels.give(p.server, p.getUUID(), o.pay());
        Coins.give(p.server, p.getUUID(), name, o.coins(), "order of " + o.ownerName());
        com.example.mod_template.profession.Deed.ORDERS.done(p);
        MutableComponent what = title(o);
        p.sendSystemMessage(Component.translatable("message.mod_template.orders.paid", what, o.ownerName()).withStyle(ChatFormatting.GREEN));
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.2f);
        ServerPlayer owner = p.server.getPlayerList().getPlayer(o.owner());
        Parcels.tell(p.server, o.owner(), Component.translatable("message.mod_template.orders.ready", what, name).withStyle(ChatFormatting.GOLD));
        if (owner != null) {
            owner.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1f, 1.2f);
            keep(owner);
        }
        keep(p);
        return null;
    }

    /** The clearest reason the bag does not hold what the order wants. */
    private static Component whyNot(ServerPlayer p, Order o) {
        int same = 0;
        int best = 0;
        int fit = 0;
        for (ItemStack s : p.getInventory().items) {
            if (Order.same(o.want(), s)) {
                same += s.getCount();
                best = Math.max(best, Stars.of(s));
                fit += good(o, s) ? s.getCount() : 0;
            }
        }
        if (same < o.count()) {
            return line("few", title(o), same, o.count());
        }
        return best < o.stars() ? line("stars", Stars.text(o.stars()), best == 0 ? "—" : Stars.text(best))
            : line("whole", fit, o.count());
    }

    @Nullable
    private static Component cancel(ServerPlayer p, int id) {
        Orders orders = Orders.get(p.server);
        Order o = orders.byId(id);
        if (o == null) {
            return line("gone");
        }
        if (!o.owner().equals(p.getUUID())) {
            return line("bad");
        }
        orders.remove(o);
        refund(p.server, o);
        keep(p);
        return null;
    }

    private static void refund(MinecraftServer server, Order o) {
        Parcels.give(server, o.owner(), o.pay());
        Coins.give(server, o.owner(), o.ownerName(), o.coins(), "order back");
    }

    private static void expire(MinecraftServer server) {
        for (Order o : Orders.get(server).takeExpired(System.currentTimeMillis())) {
            refund(server, o);
            Parcels.tell(server, o.owner(), Component.translatable("message.mod_template.orders.expired", title(o)).withStyle(ChatFormatting.GRAY));
        }
    }

    // ---------------------------------------------------------------- the king's

    /** Done today, or its profession has had its share (a level gained in between brings no extra orders). */
    private static boolean royalClosed(RecipeHolder<StationRecipe> h, Set<String> done) {
        if (done.contains(h.id().toString())) {
            return true;
        }
        long same = StationRecipes.of(StationRecipe.Kind.ROYAL_ORDER).stream().filter(x -> done.contains(x.id().toString())
            && x.value().numbers().profession().equals(h.value().numbers().profession())).count();
        return same >= MastersConfig.get().orders.royalPerProfession;
    }

    @Nullable
    private static Component royal(ServerPlayer p, ResourceLocation id) {
        Orders orders = Orders.get(p.server);
        Set<String> done = orders.royalDone(p.getUUID());
        for (RecipeHolder<StationRecipe> h : RoyalOrders.today(ProfessionService.get(p))) {
            if (!h.id().equals(id)) {
                continue;
            }
            if (royalClosed(h, done)) {
                return line("royal_done");
            }
            StationRecipe r = h.value();
            if (Stock.take(p.getInventory(), r.parts(), r.numbers().quality()) == null) {
                return r.numbers().quality() > 0 ? line("royal_need_stars", Stars.text(r.numbers().quality())) : line("royal_need");
            }
            orders.markRoyal(p.getUUID(), id.toString());
            Parcels.give(p.server, p.getUUID(), List.of(r.result().copy()));
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.3f);
            keep(p);
            return null;
        }
        return line("royal_gone");
    }

    // ---------------------------------------------------------------- words and safety

    /** «Діамантовий меч ★★★☆ ×2». */
    private static MutableComponent title(Order o) {
        MutableComponent name = o.want().is(Items.PAPER) && o.until() == 0 ? Component.literal("?") : o.want().getHoverName().copy();
        if (o.stars() > 0) {
            name.append(" " + Stars.text(o.stars()));
        }
        return o.count() > 1 ? name.append(" ×" + o.count()) : name;
    }

    private static Component line(String key, Object... args) {
        return Component.translatable("message.mod_template.orders." + key, args);
    }

    private static void tell(ServerPlayer p, @Nullable Component no) {
        if (no != null && !p.hasDisconnected()) {
            p.sendSystemMessage(no.copy().withStyle(ChatFormatting.RED));
            p.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7f, 1f);
        }
    }

    /** Writes the player and the board together, so a crash cannot keep one half of an exchange. */
    private static void keep(ServerPlayer p) {
        try {
            ((PlayerListSave) p.server.getPlayerList()).mod_template$save(p);
            p.server.overworld().getDataStorage().save();
        } catch (RuntimeException e) {
            ModTemplate.LOGGER.warn("The order board could not be saved at once; the world's next save will do it", e);
        }
    }
}
