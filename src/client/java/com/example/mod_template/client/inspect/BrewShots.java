package com.example.mod_template.client.inspect;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.AlchemistData;
import com.example.mod_template.alchemy.brew.BrewParts;
import com.example.mod_template.alchemy.brew.BrewPlan;
import com.example.mod_template.alchemy.brew.HandBrew;
import com.example.mod_template.herb.HerbQuality;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.ledok.potions_ld.blocks.AlchemyTableBlock;
import net.ledok.potions_ld.blocks.entity.AlchemyTableBlockEntity;
import net.ledok.potions_ld.recipe.CountedIngredient;
import net.ledok.potions_ld.registry.BlockRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

/**
 * Dev-only, on with {@code FALLEN_EDEN_BREW}: a list of recipes («mod_template:alchemy/swiftness;…», a «!» before one brews
 * it badly) that a bot brews with the real use button at a real table, taking pictures into run/screenshots/brew.
 * A disposable world only.
 */
public final class BrewShots {

    private static final int Y = 200;
    private static final Deque<String> RECIPES = new ArrayDeque<>();
    private static final Set<String> SHOT = new HashSet<>();
    private static BlockPos table;
    private static String name;
    private static boolean badly;
    private static int ticks;
    private static int stage;
    private static int since;
    private static int click;
    private static BrewParts aim = BrewParts.POT;
    private static boolean aimRight = true;
    private static int brewed;

    private BrewShots() {
    }

    public static void register() {
        String list = System.getenv("FALLEN_EDEN_BREW");
        if (list == null || list.isEmpty()) {
            return;
        }
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (THIRD > 0 && mc.player != null) {
                mc.setCameraEntity(mc.player); // the work itself is aimed at with one's own eyes
            }
        });
        RECIPES.addAll(java.util.List.of(list.split(";")));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null || mc.player == null || mc.getOverlay() != null || ++ticks < 60) {
                return;
            }
            mc.options.pauseOnLostFocus = false; // not saved
            since++;
            film(mc);
            if (click > 0 && --click == 0) {
                press(mc, false);
            }
            mc.getToasts().clear();
            mc.gui.getChat().clearMessages(true);
            try {
                step(mc);
            } catch (RuntimeException e) {
                ModTemplate.LOGGER.error("BREW FAIL a step threw", e);
                Runtime.getRuntime().halt(1);
            }
        });
    }

    private static void go(int to) {
        stage = to;
        since = 0;
    }

    private static void step(Minecraft mc) {
        switch (stage) {
            case 0 -> {
                mc.setScreen(null);
                mc.getWindow().setWindowed(1280, 720);
                mc.options.guiScale().set(3);
                mc.resizeDisplay();
                mc.options.hideGui = false;
                server(mc, BrewShots::room);
                go(1);
            }
            case 1 -> {
                if (since == 40) {
                    next(mc);
                }
            }
            case 2 -> { // the book, then the recipe chosen in it
                look(mc, BrewParts.TRAY, true);
                if (since == 20) {
                    shot(mc, "0_empty");
                    look(mc, BrewParts.BOOK, true);
                } else if (since > 20 && since < 30) {
                    look(mc, BrewParts.BOOK, true);
                } else if (since == 30) {
                    look(mc, BrewParts.BOOK, true);
                    press(mc, true);
                } else if (since > 30 && since < 45) {
                    look(mc, BrewParts.BOOK, true);
                    press(mc, false);
                } else if (since == 45) {
                    ModTemplate.LOGGER.info("BREW {} the book: {}", mc.screen == null ? "FAIL" : "ok  ", mc.screen);
                    shot(mc, "0_book");
                } else if (since == 50) {
                    mc.setScreen(null);
                    net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                        new com.example.mod_template.alchemy.brew.BrewNet.LayOut(table, ResourceLocation.parse(name), false));
                } else if (since == 62) {
                    shot(mc, "1_laid_out");
                    go(3);
                }
            }
            case 3 -> brew(mc);
            case 5 -> StationShots.step(mc, since);
            case 6 -> book(mc);
            case 7 -> wisp(mc);
            case 8 -> pages(mc);
            case 10 -> oil(mc);
            case 11 -> things(mc);
            case 12 -> trail(mc);
            case 4 -> {
                look(mc, BrewParts.TRAY, true);
                if (since == 14) {
                    shot(mc, "9_done");
                    AlchemyTableBlockEntity be = be(mc);
                    ItemStack out = be == null ? ItemStack.EMPTY : be.getItem(4);
                    ModTemplate.LOGGER.info("BREW {} {} -> {} × {} in {} ticks", out.isEmpty() ? "FAIL" : "ok  ", name, out.getCount(),
                        com.example.mod_template.alchemy.PotionGrade.read(out).starText(), brewed);
                } else if (since == 24 || since == 36) {
                    shot(mc, since == 24 ? "9_stamp0" : "9_stamp1");
                } else if (since == 50) {
                    next(mc);
                }
            }
            default -> {
                if (since == 10) {
                    ModTemplate.LOGGER.info("BREW end");
                    Runtime.getRuntime().halt(0);
                }
            }
        }
    }

    /** The book's tabs, its stars and its small notes, then the things of the table as they are looked at. */
    private static void book(Minecraft mc) {
        if (since < 34) {
            look(mc, BrewParts.BOOK, true);
            if (since == 30) {
                tap(mc);
            }
            return;
        }
        var s = mc.screen;
        if (since < 98 && s == null) {
            if (since == 60) {
                ModTemplate.LOGGER.error("BREW FAIL the book did not open");
                next(mc);
            }
            return;
        }
        int x = s == null ? 0 : (s.width - 304) / 2;
        int y = s == null ? 0 : (s.height - 190) / 2;
        switch (since) {
            case 40 -> point(mc, x + 23, y + 38);
            case 46 -> shot(mc, "b0_all");
            case 48 -> {
                s.mouseClicked(x + 23, y + 38, 1);
                s.mouseClicked(x + 23 + 63, y + 38 + 21, 1);
                point(mc, x + 152 + 14 + 118, y + 68);
            }
            case 54 -> shot(mc, "b1_jug");
            case 56 -> s.mouseClicked(x + 12 + 72 + 8, y - 8, 0);
            case 58 -> point(mc, x + 152 + 14 + 30, y + 168);
            case 64 -> shot(mc, "b2_ready");
            case 66 -> s.mouseClicked(x + 12 + 96 + 8, y - 8, 0);
            case 68 -> point(mc, x + 40, y + 160);
            case 74 -> shot(mc, "b3_pinned");
            case 76 -> s.mouseClicked(x + 12 + 144 + 8, y - 8, 0);
            case 78 -> s.mouseClicked(x + 23, y + 38, 0);
            case 80 -> point(mc, x + 12 + 144 + 8, y - 8);
            case 86 -> shot(mc, "b4_bases");
            case 87 -> s.mouseClicked(x + 12 + 168 + 8, y - 8, 0);
            case 88 -> point(mc, x + 12 + 168 + 8, y - 8);
            case 94 -> shot(mc, "b5_stand");
            case 96 -> { // the stars are taken off again: they are kept for good
                s.mouseClicked(x + 12 + 8, y - 8, 0);
                s.mouseClicked(x + 23, y + 38, 1);
                s.mouseClicked(x + 23 + 63, y + 38 + 21, 1);
            }
            case 98 -> mc.setScreen(null);
            default -> { }
        }
        if (since > 100 && since < 130) {
            look(mc, BrewParts.JUG, true);
            if (since == 128) {
                shot(mc, "c0_jug");
            }
        } else if (since >= 130 && since < 158) {
            face(mc, BrewParts.toWorld(BrewParts.medal(1), 14, 0, table, Direction.NORTH));
            if (since == 156) {
                shot(mc, "c1_medal");
            }
        } else if (since >= 158 && since < 188) {
            look(mc, BrewParts.POT, true);
            if (since == 186) {
                shot(mc, "c2_pot");
            }
        } else if (since == 190) {
            next(mc);
        }
    }

    /** «pages»: the pages of elixirs and of secret formulas. */
    private static void pages(Minecraft mc) {
        if (since < 34) {
            look(mc, BrewParts.BOOK, true);
            if (since == 30) {
                tap(mc);
            }
            return;
        }
        var s = mc.screen;
        if (s == null) {
            if (since == 60) {
                ModTemplate.LOGGER.error("BREW FAIL the book did not open");
            }
            if (since >= 60) {
                next(mc);
            }
            return;
        }
        int x = (s.width - 304) / 2;
        int y = (s.height - 190) / 2;
        switch (since) {
            case 40 -> s.mouseClicked(x + 12 + 24 + 8, y - 8, 0);
            case 41 -> point(mc, 4, 4);
            case 48 -> shot(mc, "e0_start");
            case 50 -> {
                s.mouseClicked(x + 12 + 5 * 14 + 5, y + 15, 0); // an ether, a powder, two catalysts
                s.mouseClicked(x + 12 + 4 * 21 + 5, y + 33, 0);
                s.mouseClicked(x + 12 + 18 + 5, y + 46 + 5, 0);
                s.mouseClicked(x + 12 + 3 * 18 + 5, y + 46 + 23, 0);
            }
            case 58 -> shot(mc, "e1_two");
            case 60 -> point(mc, x + 12 + 5, y + 15);
            case 66 -> shot(mc, "e2_ether");
            case 68 -> point(mc, x + 12 + 2 * 18 + 5, y + 46 + 18 + 5);
            case 74 -> shot(mc, "e3_catalyst");
            case 76 -> s.mouseClicked(x + 12 + 48 + 8, y - 8, 0);
            case 77 -> point(mc, 4, 4);
            case 84 -> shot(mc, "s0_secrets");
            case 86 -> s.mouseClicked(x + 30 + 5, y + 25 + 15 + 5, 0);
            case 92 -> shot(mc, "s1_tries");
            case 94 -> s.mouseClicked(x + 30 + 5, y + 25 + 5, 0);
            case 100 -> shot(mc, "s2_found");
            case 102 -> s.mouseClicked(x + 30 + 36 + 5, y + 25 + 30 + 5, 0);
            case 104 -> point(mc, x + 152 + 14 + 30, y + 168);
            case 110 -> shot(mc, "s3_new");
            case 112 -> {
                s.mouseClicked(x + 12 + 8, y - 8, 0);
                mc.setScreen(null);
                next(mc);
            }
            default -> { }
        }
    }

    /** Something found, something half known. */
    private static void searched(ServerPlayer p) {
        var search = AlchemistData.of(p).search();
        var secrets = com.example.mod_template.alchemy.formula.Secrets.get(p.server);
        for (int n : new int[] {0, 3, 6, 9}) {
            if (!search.solved().contains(n)) {
                search.solve(n);
            }
        }
        for (var ether : com.example.mod_template.alchemy.ether.Ether.values()) { // an atlas filled more and more, the last ether whole
            var stuffs = com.example.mod_template.alchemy.formula.Catalyst.present();
            for (int i = 0; i < stuffs.size() * (ether.ordinal() + 1) / 9; i++) {
                AlchemistData.of(p).atlas().add(com.example.mod_template.alchemy.formula.Atlas.pair(ether, stuffs.get(i)));
            }
        }
        search.seek(1);
        search.hint(1, 0);
        search.hint(1, 2);
        var secret = secrets.formula(1);
        var all = com.example.mod_template.alchemy.formula.Catalyst.present();
        for (int i = 0; i < 7; i++) {
            var f = new com.example.mod_template.alchemy.formula.Formula(secret.ether(), com.example.mod_template.alchemy.formula.Formula.POWDER_KINDS.get(i % 6),
                i > 3 ? secret.first() : all.get(i), all.get(i + 9) == secret.first() ? all.get(i + 1) : all.get(i + 9));
            search.tried(f.id() + "|" + com.example.mod_template.alchemy.formula.Secrets.compare(secret, f).pack());
        }
    }

    private static com.example.mod_template.alchemy.ether.EtherWisp wisp;

    /** «wisp:fire»: a wisp in the open, the lamp in hand; the eye follows it a little late, as a player's does. */
    private static void wisp(Minecraft mc) {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).getItem() instanceof com.example.mod_template.alchemy.ether.EtherLamp) {
                mc.player.getInventory().selected = i;
            }
        }
        if (since == 1) {
            server(mc, BrewShots::open);
        }
        if (since < 60) {
            return;
        }
        if (wisp == null || wisp.isRemoved()) {
            wisp = null;
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof com.example.mod_template.alchemy.ether.EtherWisp w && (wisp == null || w.distanceTo(mc.player) < wisp.distanceTo(mc.player))) {
                    wisp = w;
                }
            }
        }
        int got = mc.player.getInventory().countItem(com.example.mod_template.alchemy.ether.EtherContent.flask(
            com.example.mod_template.alchemy.ether.Ether.byId(name.substring(5))));
        if (wisp != null && since < 700) {
            Vec3 d = wisp.heart().subtract(mc.player.getEyePosition());
            float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
            float pitch = (float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
            mc.player.setYRot(Mth.approachDegrees(mc.player.getYRot(), yaw, badly ? 1.5f : 9f));
            mc.player.setXRot(Mth.approachDegrees(mc.player.getXRot(), pitch, badly ? 1.5f : 9f));
            boolean far = d.length() > 6;
            KeyMapping.set(InputConstants.getKey(mc.options.keyUp.saveString()), far);
            if (since == 66) {
                shot(mc, "w0_seen");
            }
            if (far && since % 40 == 0) {
                shot(mc, "w1_way" + since);
            }
            if (!far) {
                press(mc, true);
                shot(mc, "w2_near");
            }
            if (wisp.fill() > 0.55f) {
                shot(mc, "w3_drawn" + got);
            }
            if (got > 0) {
                shot(mc, "w4_caught" + got);
            }
        }
        if (got >= 3 || since == 760) {
            KeyMapping.set(InputConstants.getKey(mc.options.keyUp.saveString()), false);
            press(mc, false);
            ModTemplate.LOGGER.info("BREW {} {} -> {} bottles in {} ticks", got >= 2 ? "ok  " : "FAIL", name, got, since);
            next(mc);
        }
    }

    /** «trail:life»: an elder wisp is drawn to the last bottle, then followed on foot to the spring it leads to. */
    private static void trail(Minecraft mc) {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).getItem() instanceof com.example.mod_template.alchemy.ether.EtherLamp) {
                mc.player.getInventory().selected = i;
            }
        }
        if (since == 1) {
            server(mc, BrewShots::open);
        }
        if (since < 60) {
            return;
        }
        if (wisp == null || wisp.isRemoved()) {
            wisp = null;
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof com.example.mod_template.alchemy.ether.EtherWisp w && w.elder()) {
                    wisp = w;
                }
            }
        }
        boolean spring = wisp != null && wisp.spring();
        boolean over = wisp == null || since > 2400 || spring && wisp.been(0) > 90;
        if (wisp != null && !over) {
            Vec3 d = wisp.heart().add(0, spring ? 0.9 : 0, 0).subtract(mc.player.getEyePosition());
            float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
            float pitch = (float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
            mc.player.setYRot(Mth.approachDegrees(mc.player.getYRot(), yaw, 9f));
            mc.player.setXRot(Mth.approachDegrees(mc.player.getXRot(), pitch, 9f));
            boolean on = d.horizontalDistance() > (spring ? 6 : 5);
            KeyMapping.set(InputConstants.getKey(mc.options.keyUp.saveString()), on);
            KeyMapping.set(InputConstants.getKey(mc.options.keyJump.saveString()), on && (mc.player.horizontalCollision || mc.player.isInWater()));
            press(mc, wisp.free() && !on);
            if (wisp.leads() && wisp.been(0) > 12) {
                shot(mc, "t0_calls");
            }
            if (wisp.leads() && wisp.been(0) > 60 && d.length() > 9) {
                shot(mc, "t1_leads");
            }
            if (spring && wisp.been(0) > 12) {
                shot(mc, "t2_opens");
            }
            if (spring && wisp.been(0) > 70) {
                shot(mc, "t3_spring");
            }
        }
        if (over) {
            for (var key : new KeyMapping[] {mc.options.keyUp, mc.options.keyJump}) {
                KeyMapping.set(InputConstants.getKey(key.saveString()), false);
            }
            press(mc, false);
            ModTemplate.LOGGER.info("BREW {} {} -> {} in {} ticks", spring ? "ok  " : "FAIL", name, spring ? "a spring" : "no spring", since);
            next(mc);
        }
    }

    /** «oil:fire»: the oil rubbed into a sword, the blade dripping, a blow on a zombie. */
    private static void oil(Minecraft mc) {
        if (since == 1) {
            mc.player.getInventory().selected = 0;
            server(mc, p -> {
                BlockPos at = meadow(p.serverLevel());
                p.serverLevel().setDayTime(6000);
                p.connection.teleport(at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, 0f, 12f);
                p.getInventory().clearContent();
                p.removeAllEffects();
                ItemStack oil = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ModTemplate.id(name.substring(4) + "_oil")), 2);
                com.example.mod_template.alchemy.PotionGrade.write(oil, com.example.mod_template.alchemy.PotionGrade.PERFECT);
                p.getInventory().selected = 0;
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, oil);
                p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            });
        } else if (since == 60) {
            press(mc, true);
        } else if (since == 76) {
            shot(mc, "o0_rub");
        } else if (since == 100) {
            press(mc, false);
            server(mc, p -> {
                ItemStack sword = p.getOffhandItem();
                p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
                p.server.setDifficulty(net.minecraft.world.Difficulty.EASY, true);
                p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(24)).forEach(e -> e.discard());
                var husk = net.minecraft.world.entity.EntityType.HUSK.create(p.serverLevel());
                husk.setNoAi(true);
                husk.moveTo(p.getX(), p.getY(), p.getZ() + 2.4, 180f, 0f);
                husk.setYHeadRot(180f);
                p.serverLevel().addFreshEntity(husk);
            });
        } else if (since == 130) {
            shot(mc, "o1_drips");
            KeyMapping.click(InputConstants.getKey(mc.options.keyAttack.saveString()));
        } else if (since > 130 && since < 160) {
            if (since % 3 == 0) {
                shot(mc, "o2_blow" + since);
            }
        } else if (since == 170) {
            server(mc, p -> ModTemplate.LOGGER.info("BREW ok   {} coat {}", name, com.example.mod_template.alchemy.WeaponOil.coat(p.getMainHandItem())));
            next(mc);
        }
    }

    /** The new things' own words: each is pointed at in the bag. */
    private static void things(Minecraft mc) {
        if (since == 1) {
            server(mc, p -> {
                p.getInventory().clearContent();
                var fire = com.example.mod_template.alchemy.ether.Ether.FIRE;
                var f = new com.example.mod_template.alchemy.formula.Formula(fire, com.example.mod_template.gather.GatherKind.HERB,
                    com.example.mod_template.alchemy.formula.Catalyst.BLAZE, com.example.mod_template.alchemy.formula.Catalyst.PRISMARINE);
                ItemStack elixir = com.example.mod_template.alchemy.formula.ElixirItem.make(f, 3, 1.6f);
                com.example.mod_template.alchemy.PotionGrade.write(elixir, com.example.mod_template.alchemy.PotionGrade.PERFECT);
                var hidden = com.example.mod_template.alchemy.formula.Secrets.get(p.server).formula(4);
                ItemStack secret = com.example.mod_template.alchemy.formula.Secrets.reveal(p.server, hidden.id(),
                    com.example.mod_template.alchemy.formula.ElixirItem.make(hidden, 1, 1f));
                ItemStack sword = new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
                ItemStack oil = new ItemStack(com.example.mod_template.alchemy.AlchemyContent.oils().get(1));
                com.example.mod_template.alchemy.PotionGrade.write(oil, com.example.mod_template.alchemy.PotionGrade.PERFECT);
                p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, sword);
                p.getInventory().selected = 0;
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, oil.copy());
                com.example.mod_template.alchemy.WeaponOil.rub(p, net.minecraft.world.InteractionHand.MAIN_HAND);
                ItemStack coated = p.getOffhandItem().copy();
                p.getInventory().clearContent();
                ItemStack[] row = {new ItemStack(com.example.mod_template.alchemy.ether.EtherContent.LAMP),
                    com.example.mod_template.alchemy.ether.EtherContent.flask(fire, 3), elixir, secret, oil, coated,
                    new ItemStack(net.minecraft.world.item.Items.PRISMARINE_SHARD)};
                for (int i = 0; i < row.length; i++) {
                    p.getInventory().setItem(9 + i, row[i]);
                }
                int i = 18;
                for (var item : com.example.mod_template.alchemy.AlchemyContent.oils()) {
                    p.getInventory().setItem(i++, new ItemStack(item));
                }
            });
        } else if (since == 20) {
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        } else if (since > 24 && since < 24 + 7 * 8 && mc.screen != null) {
            int i = (since - 25) / 8;
            point(mc, (mc.screen.width - 176) / 2.0 + 8 + 18 * i + 8, (mc.screen.height - 166) / 2.0 + 84 + 8);
            if ((since - 25) % 8 == 7) {
                shot(mc, "t" + i);
            }
        } else if (since == 90) {
            mc.setScreen(null);
            server(mc, p -> com.example.mod_template.alchemy.formula.ElixirItem.make(com.example.mod_template.alchemy.formula.Secrets.get(p.server).formula(4), 3, 1f)
                .finishUsingItem(p.level(), p));
        } else if (since == 100) {
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            point(mc, 2, 2);
        } else if (since == 110) {
            shot(mc, "t8_effects");
            mc.setScreen(null);
            next(mc);
        }
    }

    /** Dry ground with a clear way of a dozen steps to the south. */
    private static BlockPos meadow(ServerLevel level) {
        var top = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING;
        for (int i = 0; i < 80; i++) {
            BlockPos at = level.getHeightmapPos(top, table.offset((int) (Math.cos(i * 0.9) * (60 + i * 12)), 0, (int) (Math.sin(i * 0.9) * (60 + i * 12))));
            boolean good = true;
            for (int z = 0; good && z <= 14; z += 2) {
                BlockPos step = level.getHeightmapPos(top, at.offset(z / 6, 0, z));
                good = Math.abs(step.getY() - at.getY()) <= 1 && level.getFluidState(step.below()).isEmpty()
                    && level.getBlockState(step.below()).isSolid() && !level.getBlockState(step.below()).is(net.minecraft.tags.BlockTags.LEAVES);
            }
            if (good) {
                return at;
            }
        }
        throw new IllegalStateException("no meadow");
    }

    /** Out of doors, a wisp some steps ahead. */
    private static void open(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        var ether = com.example.mod_template.alchemy.ether.Ether.byId(name.substring(name.indexOf(':') + 1));
        com.example.mod_template.profession.ProfessionService.get(p).setLevel(com.example.mod_template.profession.Profession.ALCHEMIST, 100);
        com.example.mod_template.profession.ProfessionService.changed(p);
        boolean night = ether == com.example.mod_template.alchemy.ether.Ether.ARCANE || ether == com.example.mod_template.alchemy.ether.Ether.SOUL;
        level.getEntitiesOfClass(com.example.mod_template.alchemy.ether.EtherWisp.class, p.getBoundingBox().inflate(300)).forEach(e -> e.discard());
        p.server.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
        p.setHealth(p.getMaxHealth());
        level.setDayTime(night ? 18000 : ether == com.example.mod_template.alchemy.ether.Ether.STORM ? 12800 : 6000);
        BlockPos at = meadow(level);
        p.connection.teleport(at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, 0f, 5f);
        p.getInventory().clearContent();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(com.example.mod_template.alchemy.ether.EtherContent.LAMP));
        p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE, 8));
        BlockPos there = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.offset(2, 0, 11));
        com.example.mod_template.alchemy.ether.EtherWorld.call(level, there.above(), ether, 100, name.startsWith("trail:") || number("FALLEN_EDEN_BREW_ELDER") > 0);
    }

    /** The mouse, as the screen sees it. */
    private static void point(Minecraft mc, double x, double y) {
        try {
            double scale = mc.getWindow().getGuiScale();
            for (String axis : new String[] {"xpos", "ypos"}) {
                var f = net.minecraft.client.MouseHandler.class.getDeclaredField(axis);
                f.setAccessible(true);
                f.setDouble(mc.mouseHandler, (axis.equals("xpos") ? x : y) * scale);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** FALLEN_EDEN_BREW_BASE=wine: with every upgrade on the table, that base in the jug and a chest of supplies beside it. */
    private static void rich(ServerPlayer p) {
        String base = System.getenv("FALLEN_EDEN_BREW_BASE");
        if (base == null || base.isEmpty() || !(p.level().getBlockEntity(table) instanceof AlchemyTableBlockEntity be)) {
            return;
        }
        ServerLevel level = p.serverLevel();
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(table).inflate(12)).forEach(e -> e.discard());
        BlockPos chest = table.offset(-1, 0, 0);
        level.setBlock(chest, Blocks.BARREL.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(chest) instanceof net.minecraft.world.Container c) {
            c.clearContent();
            int i = 0;
            for (var kind : com.example.mod_template.gather.GatherKind.values()) {
                if (com.example.mod_template.alchemy.AlchemyContent.powder(kind) == null) {
                    continue;
                }
                ItemStack powder = new ItemStack(com.example.mod_template.alchemy.AlchemyContent.powder(kind), 32);
                HerbQuality.writeToStack(powder, HerbQuality.PRISTINE);
                c.setItem(i++, powder);
            }
            for (var item : new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.NETHER_WART, net.minecraft.world.item.Items.GLASS_BOTTLE,
                net.minecraft.world.item.Items.SUGAR, net.minecraft.world.item.Items.HONEY_BOTTLE, net.minecraft.world.item.Items.REDSTONE}) {
                c.setItem(i++, new ItemStack(item, new ItemStack(item).getMaxStackSize()));
            }
        }
        for (var up : new net.minecraft.world.item.Item[] {net.ledok.potions_ld.registry.ItemRegistry.SPEED_UPGRADE,
            net.ledok.potions_ld.registry.ItemRegistry.EFFICIENCY_UPGRADE, net.ledok.potions_ld.registry.ItemRegistry.FORTUNE_UPGRADE}) {
            be.touch(p, BrewParts.TABLE, Vec3.ZERO, new ItemStack(up), true, false);
        }
        for (int n = 0; n < 3; n++) {
            ItemStack bottle = new ItemStack(com.example.mod_template.alchemy.brew.BrewBase.valueOf(base.toUpperCase(java.util.Locale.ROOT)).item());
            com.example.mod_template.alchemy.PotionGrade.write(bottle, com.example.mod_template.alchemy.PotionGrade.PERFECT);
            be.touch(p, BrewParts.TABLE, Vec3.ZERO, bottle, true, false);
        }
        p.getInventory().clearOrCountMatchingItems(s -> s.is(net.minecraft.world.item.Items.GLASS_BOTTLE), 3, p.inventoryMenu.getCraftSlots());
    }

    /** Back to the table; FALLEN_EDEN_BREW_SEALS=n: with so many recipes sealed already. */
    private static void home(ServerPlayer p) {
        ProfessionService.get(p).setLevel(Profession.ALCHEMIST, 100); // the stations are shown at a lower one
        ProfessionService.changed(p);
        var clean = com.example.mod_template.alchemy.AlchemistData.of(p).flawless();
        clean.clear();
        var all = com.example.mod_template.alchemy.brew.BrewSteps.all(p.level());
        for (int i = 0; i < Math.min(number("FALLEN_EDEN_BREW_SEALS"), all.size()); i++) {
            String id = all.get(i).id().toString();
            if (!id.equals(name)) {
                clean.put(id, i % 7 == 0 ? 15 : i % 3 == 0 ? 5 : 1);
            }
        }
        Vec3 at = BrewParts.toWorld(17, 0, -11, table, Direction.NORTH);
        p.connection.teleport(at.x, Y, at.z, 0f, 40f);
    }

    /** To the small blocks, at the room's other end. */
    private static void station(ServerPlayer p) {
        StationShots.begin(p, table.offset(-2, 0, -2), name, badly);
    }

    static void next(Minecraft mc) {
        String r = RECIPES.poll();
        if (r == null) {
            go(9);
            return;
        }
        badly = r.startsWith("!");
        name = badly ? r.substring(1) : r;
        SHOT.clear();
        press(mc, false);
        if (name.startsWith("grind:") || name.startsWith("rack") || name.startsWith("shelf") || name.startsWith("distill") || name.startsWith("blend") || name.startsWith("runes")) {
            server(mc, BrewShots::station);
            go(5);
            return;
        }
        if (name.startsWith("wisp:")) {
            wisp = null;
            go(7);
            return;
        }
        if (name.startsWith("trail:")) {
            wisp = null;
            go(12);
            return;
        }
        if (name.startsWith("oil:")) {
            go(10);
            return;
        }
        if (name.equals("things")) {
            go(11);
            return;
        }
        if (name.equals("pages")) {
            name = "mod_template:formula/earth/resin/iron/blaze";
            server(mc, BrewShots::home);
            server(mc, BrewShots::pockets);
            server(mc, BrewShots::searched);
            go(8);
            return;
        }
        if (name.equals("book")) {
            name = "mod_template:alchemy/swiftness";
            server(mc, BrewShots::home);
            server(mc, BrewShots::pockets);
            server(mc, BrewShots::rich);
            go(6);
            return;
        }
        server(mc, BrewShots::home);
        server(mc, BrewShots::pockets);
        server(mc, BrewShots::rich);
        go(2);
    }

    // ------------------------------------------------------------------------------------------------------- the bot

    private static void brew(Minecraft mc) {
        AlchemyTableBlockEntity be = be(mc);
        HandBrew h = be == null ? null : be.hand();
        brewed = since;
        if (h == null) {
            if (since == 6) {
                look(mc, BrewParts.POT, true);
            } else if (since == 10) {
                press(mc, true);
            } else if (since == 12) {
                press(mc, false);
            } else if (since > 60) {
                press(mc, false);
                go(4);
            }
            return;
        }
        int age = h.time() - h.since();
        if (h.time() == 20 && number("FALLEN_EDEN_BREW_GOLD") > 0) { // sure to come: not left to luck
            server(mc, p -> {
                if (p.level().getBlockEntity(table) instanceof AlchemyTableBlockEntity t && t.hand() != null) {
                    t.hand().golden(0.2f);
                }
            });
        }
        if (h.goldAge() >= 0.5f && !badly) {
            look(mc, BrewParts.POT, true);
            shot(mc, "4_golden");
            if (h.goldAge() > 0.6f && click == 0) {
                tap(mc);
            }
            return;
        }
        switch (h.phase()) {
            case FILL -> {
                look(mc, BrewParts.POT, true);
                if (h.time() == 9) {
                    shot(mc, "2_jug");
                }
                if (h.time() - h.thrownAt() == 5) {
                    shot(mc, "2_throw");
                }
                if (h.time() > 24 && h.time() % 14 == 0) {
                    tap(mc);
                }
            }
            case START, TURN -> {
                look(mc, BrewParts.GLASS, true);
                if (age == 14) {
                    shot(mc, h.phase() == HandBrew.Phase.START ? "3_start" : "5_turn");
                }
                if (age == (badly ? 80 : 16)) {
                    tap(mc);
                }
            }
            case RUN -> run(mc, h);
            case LIFT -> {
                look(mc, BrewParts.POT, true);
                if (age == 8) {
                    shot(mc, "6_lift");
                }
                if (age == 10) {
                    tap(mc);
                }
            }
            case POUR -> {
                look(mc, BrewParts.TRAY, true);
                if (h.pouring()) {
                    if (h.fill() > 0.5f) {
                        shot(mc, "7_pour" + h.bottle());
                    }
                    if (!badly && h.fill() > 0.88f) {
                        press(mc, false);
                    }
                } else if (age > 16 && (h.time() - h.wordAt()) % 16 == 15) {
                    press(mc, false);
                    look(mc, BrewParts.POT, true);
                    press(mc, true);
                }
            }
            default -> { }
        }
    }

    private static void run(Minecraft mc, HandBrew h) {
        if (h.time() - h.turnedAt() == 5) {
            shot(mc, "3_turning");
        }
        BrewPlan.Task open = h.open();
        if (open == null) {
            if (h.wantsAir() || badly && h.heat() < 0.95f) {
                look(mc, BrewParts.BELLOWS, true);
                if (h.time() - h.pumpAt() == 3) {
                    shot(mc, "4_bellows");
                }
                if (h.time() - h.pumpAt() > 10 && click == 0 && h.time() % 4 == 0) {
                    tap(mc);
                }
                return;
            }
            look(mc, BrewParts.POT, true);
            if (h.foam() > 0.7f) {
                shot(mc, "4_foam");
            }
            if (h.time() - h.turnedAt() > 30) {
                shot(mc, h.vigorous() ? "4_boil" : "4_simmer");
            }
            return;
        }
        if (open.kind() == BrewPlan.Kind.THROW) {
            look(mc, BrewParts.POT, true);
            if (h.time() - h.asked() == 8) {
                shot(mc, "4_throw_now");
                tap(mc);
            }
            return;
        }
        boolean right = open.clockwise(h.strokeIndex()) != (badly && h.strokeIndex() == 0);
        look(mc, BrewParts.POT, right);
        int left = h.beat(h.strokeIndex()) - h.time();
        if (left == 5) {
            shot(mc, "4_ring_" + (right ? "right" : "left"));
        }
        if (left == 1) {
            tap(mc);
        }
        if (h.time() - h.strokeAt() == 3 && h.word() != null) {
            shot(mc, "4_word_" + h.word().name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static AlchemyTableBlockEntity be(Minecraft mc) {
        return mc.level.getBlockEntity(table) instanceof AlchemyTableBlockEntity t ? t : null;
    }

    static void tap(Minecraft mc) {
        press(mc, true);
        click = 2;
    }

    static void press(Minecraft mc, boolean down) {
        InputConstants.Key key = InputConstants.getKey(mc.options.keyUse.saveString());
        KeyMapping.set(key, down);
        if (down) {
            KeyMapping.click(key);
        }
    }

    private static void look(Minecraft mc, BrewParts part, boolean right) {
        aim = part;
        aimRight = right;
        Vec3 at = switch (part) {
            case POT -> BrewParts.toWorld(BrewParts.POT_X + (right ? -2.4 : 2.4), 20, BrewParts.POT_Z, table, Direction.NORTH);
            case GLASS -> BrewParts.toWorld(9.8, 20, 12.2, table, Direction.NORTH);
            case BOOK -> BrewParts.toWorld(6.6, 17, 4.1, table, Direction.NORTH);
            case TRAY -> BrewParts.toWorld(18, 16, 1.6, table, Direction.NORTH);
            case BOWLS -> BrewParts.toWorld(26, 16, 5, table, Direction.NORTH);
            case BELLOWS -> BrewParts.toWorld(20, 6, -3, table, Direction.NORTH);
            case JUG -> BrewParts.toWorld(29.3, 18, 12, table, Direction.NORTH);
            case UPGRADES -> BrewParts.toWorld(18, 14, 0, table, Direction.NORTH);
            case TABLE -> BrewParts.toWorld(16, 16, 8, table, Direction.NORTH);
        };
        face(mc, at);
    }

    static void face(Minecraft mc, Vec3 at) {
        Vec3 d = at.subtract(mc.player.getEyePosition());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
        mc.player.setYRot(Mth.approachDegrees(mc.player.getYRot(), yaw, 40f));
        mc.player.setXRot(Mth.approachDegrees(mc.player.getXRot(), pitch, 40f));
    }

    /** FALLEN_EDEN_BREW_FILM=n: every n-th tick is photographed, to see how things move; FALLEN_EDEN_BREW_FOV: a closer look. */
    private static final int FILM = number("FALLEN_EDEN_BREW_FILM");
    private static final int FOV = number("FALLEN_EDEN_BREW_FOV");
    private static final int THIRD = number("FALLEN_EDEN_BREW_THIRD");
    private static int frame;

    private static int number(String env) {
        String s = System.getenv(env);
        return s == null || s.isEmpty() ? 0 : Integer.parseInt(s);
    }

    private static void film(Minecraft mc) {
        if (FOV > 0) {
            mc.options.fov().set(FOV); // not saved
            mc.options.fovEffectScale().set(0.0);
        }
        if (THIRD > 0 && stage >= 3) { // from here to the next tick a bystander looks on
            Vec3 at = stage == 5 ? StationShots.place().add(0, -0.35, -0.45) : BrewParts.toWorld(18, 15, 0, table, Direction.NORTH);
            Vec3 from = stage == 5 ? at.add(THIRD == 1 ? 1.9 : -1.5, 0.95, -0.9) : at.add(THIRD == 1 ? -2.2 : 2.3, 0.9, -1.5);
            var stand = new net.minecraft.world.entity.decoration.ArmorStand(mc.level, from.x, from.y - 1.7, from.z);
            Vec3 d = at.subtract(from);
            stand.setYRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f);
            stand.setXRot((float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
            stand.yRotO = stand.yHeadRot = stand.yHeadRotO = stand.getYRot();
            stand.xRotO = stand.getXRot();
            stand.xo = stand.xOld = stand.getX();
            stand.yo = stand.yOld = stand.getY();
            stand.zo = stand.zOld = stand.getZ();
            mc.setCameraEntity(stand);
        }
        if (FILM > 0 && stage >= 3 && since % FILM == 0) {
            shot(mc, "f" + String.format("%04d", frame++));
        }
    }

    static void shot(Minecraft mc, String what) {
        if (!SHOT.add(what)) {
            return;
        }
        new java.io.File(mc.gameDirectory, "screenshots/brew").mkdirs();
        String of = (badly ? "bad_" : "") + name.substring(name.indexOf(':') + 1).replace('/', '_');
        Screenshot.grab(mc.gameDirectory, "brew/" + of + "_" + what + ".png", mc.getMainRenderTarget(), m -> { });
    }

    // ------------------------------------------------------------------------------------------------------ the world

    private static void server(Minecraft mc, java.util.function.Consumer<ServerPlayer> what) {
        var s = mc.getSingleplayerServer();
        s.submit(() -> what.accept(s.getPlayerList().getPlayer(mc.player.getUUID()))).join();
    }

    /** An alchemist's corner in the sky: a floor, two walls, shelves, lanterns and the table. */
    private static void room(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        table = new BlockPos(p.getBlockX(), Y, p.getBlockZ());
        for (int x = -4; x <= 5; x++) {
            for (int z = -4; z <= 2; z++) {
                for (int y = -1; y <= 4; y++) {
                    Block b = y == -1 ? Blocks.SPRUCE_PLANKS : z == 2 ? (y == 1 || y == 2) && x % 3 != 0 ? Blocks.BOOKSHELF : Blocks.STONE_BRICKS
                        : x == -4 || x == 5 ? Blocks.STONE_BRICKS : y == 4 ? Blocks.DARK_OAK_PLANKS : Blocks.AIR;
                    level.setBlock(table.offset(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        for (int x : new int[] {-3, 0, 4}) {
            level.setBlock(table.offset(x, 3, 0), Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                Block.UPDATE_ALL);
        }
        table(level);
        level.setDayTime(6000);
        level.setWeatherParameters(100000, 0, false, false);
        p.setGameMode(GameType.SURVIVAL);
        p.removeAllEffects();
        p.removeEffect(net.ledok.potions_ld.registry.EffectRegistry.POTION_SICKNESS); // it outlasts milk, and this world came with it
        Vec3 at = BrewParts.toWorld(17, 0, -11, table, Direction.NORTH);
        p.connection.teleport(at.x, Y, at.z, 0f, 40f);
        var data = ProfessionService.get(p);
        for (Profession other : data.chosenProfessions()) {
            if (other != Profession.ALCHEMIST) {
                data.abandon(other);
            }
        }
        data.choose(Profession.ALCHEMIST);
        data.setLevel(Profession.ALCHEMIST, 100);
        ProfessionService.sync(p);
        AlchemistData.of(p).record("mod_template:alchemy/swiftness");
    }

    /** A table nothing has been brewed at yet. */
    private static void table(ServerLevel level) {
        if (level.getBlockEntity(table) instanceof AlchemyTableBlockEntity old) {
            old.clearContent();
        }
        level.setBlock(table, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        var left = BlockRegistry.ALCHEMY_TABLE.defaultBlockState().setValue(AlchemyTableBlock.FACING, Direction.NORTH)
            .setValue(AlchemyTableBlock.CHEST_TYPE, ChestType.LEFT);
        level.setBlock(table, left, Block.UPDATE_ALL);
        level.setBlock(table.relative(Direction.NORTH.getClockWise()), left.setValue(AlchemyTableBlock.CHEST_TYPE, ChestType.RIGHT), Block.UPDATE_ALL);
    }

    private static void pockets(ServerPlayer p) {
        p.getInventory().clearContent();
        table(p.serverLevel());
        var formula = com.example.mod_template.alchemy.formula.Formula.of(ResourceLocation.parse(name));
        for (var r : formula != null ? java.util.List.of(formula.recipe()) : com.example.mod_template.alchemy.brew.BrewSteps.all(p.level())) {
            if (!r.id().toString().equals(name)) {
                continue;
            }
            for (CountedIngredient c : r.value().ingredients()) {
                ItemStack one = c.ingredient().getItems()[0].copy();
                for (int n = 0; n < c.count(); n++) {
                    ItemStack s = one.copyWithCount(1);
                    if (com.example.mod_template.alchemy.Alchemy.qualityIngredient(s)) {
                        HerbQuality.writeToStack(s, HerbQuality.PRISTINE);
                    }
                    p.getInventory().add(s);
                }
            }
            return;
        }
        throw new IllegalStateException("no recipe " + name);
    }
}
