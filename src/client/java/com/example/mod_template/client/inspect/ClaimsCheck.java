package com.example.mod_template.client.inspect;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.compat.Claims;
import com.example.mod_template.farmer.FarmerSupplies;
import com.example.mod_template.mining.VeinMobBudget;
import com.example.mod_template.mining.crystal.CrystalCaveMobs;
import com.example.mod_template.mining.crystal.CrystalSkeletonEntity;
import com.example.mod_template.mining.crystal.CrystalZombieEntity;
import com.example.mod_template.net.CrystalStrikePayload;
import com.example.mod_template.net.HerbHarvestPayload;
import com.example.mod_template.net.LilyHarvestPayload;
import com.example.mod_template.net.MossHarvestPayload;
import com.example.mod_template.net.OreStrikePayload;
import com.example.mod_template.net.ReedHarvestPayload;
import com.example.mod_template.net.ResinHarvestPayload;
import com.example.mod_template.net.BambooHarvestPayload;
import com.example.mod_template.net.VitalityHarvestPayload;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.quest.HidingProbe;
import com.example.mod_template.registry.ModBlocks;
import com.example.mod_template.royal.RoyalContent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import xaero.pac.common.server.api.OpenPACServerAPI;

/**
 * Dev-only, on with {@code FALLEN_EDEN_QUESTS=6} and {@code -Pclaims}: a player at the edge of a stranger's claim does with
 * real packets and clicks what the mod lets one do, on the free side (it must work) and on the claimed one (it must not).
 * A disposable world only.
 */
public final class ClaimsCheck {

    private static final UUID STRANGER = UUID.fromString("00000000-0000-4000-8000-00000000abcd");
    private static final int Y = 220;
    private static final Deque<Runnable> STEPS = new ArrayDeque<>();
    private static int ticks;
    private static int wait;
    private static int x0; // the first block of the claimed chunk
    private static int z0;
    private static String before;
    private static String after;
    private static Entity mob;

    private ClaimsCheck() {
    }

    public static void register() {
        if (!"6".equals(System.getenv("FALLEN_EDEN_QUESTS"))) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null || mc.player == null || mc.getOverlay() != null || ++ticks < 60) {
                return;
            }
            mc.options.pauseOnLostFocus = false; // not saved
            if (ticks == 60) {
                mc.setScreen(null);
                plan(mc);
            }
            if (--wait > 0) {
                return;
            }
            Runnable next = STEPS.poll();
            if (next == null) {
                ModTemplate.LOGGER.info("CLAIM end");
                Runtime.getRuntime().halt(0);
            }
            wait = 5;
            try {
                next.run();
            } catch (RuntimeException e) {
                ModTemplate.LOGGER.error("CLAIM FAIL a step threw", e);
            }
        });
    }

    private static void rule(String what, boolean ok, Object seen) {
        ModTemplate.LOGGER.info("CLAIM {} {}: {}", ok ? "ok  " : "FAIL", what, seen);
    }

    private static <T> T server(Function<ServerPlayer, T> what) {
        Minecraft mc = Minecraft.getInstance();
        var s = mc.getSingleplayerServer();
        return s.submit(() -> what.apply(s.getPlayerList().getPlayer(mc.player.getUUID()))).join();
    }

    private static BlockPos at(int x, int z) {
        return new BlockPos(x0 + x, Y, z0 + z);
    }

    private static void put(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static void own(ServerPlayer p, int dx, int dz, UUID who) {
        var claims = OpenPACServerAPI.get(p.server).getServerClaimsManager();
        var dim = p.level().dimension().location();
        if (who == null) {
            claims.unclaim(dim, (x0 >> 4) + dx, (z0 >> 4) + dz);
        } else {
            claims.claim(dim, who, -1, (x0 >> 4) + dx, (z0 >> 4) + dz, false);
        }
    }

    private static void plan(Minecraft mc) {
        STEPS.add(() -> {
            server(p -> {
                x0 = (p.chunkPosition().x + 1) << 4;
                z0 = p.chunkPosition().z << 4;
                ServerLevel level = p.serverLevel();
                level.setDayTime(18000);
                for (BlockPos b : BlockPos.betweenClosed(x0 - 32, Y - 2, z0 - 16, x0 + 31, Y - 1, z0 + 31)) {
                    put(level, b.immutable(), Blocks.STONE.defaultBlockState());
                }
                p.setGameMode(GameType.CREATIVE);
                p.teleportTo(level, x0 - 1.5, Y, z0 + 8.5, -90, 30);
                own(p, 0, 0, STRANGER);
                rule("free land may be changed, a stranger's may not", Claims.mayChange(p, at(-1, 8)) && !Claims.mayChange(p, at(0, 8)),
                    Claims.mayChange(p, at(-1, 8)) + " " + Claims.mayChange(p, at(0, 8)));
                own(p, 0, 1, p.getUUID());
                rule("one's own claim may be changed", Claims.mayChange(p, at(0, 20)), Claims.mayChange(p, at(0, 20)));
                own(p, 0, 1, null);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
                return null;
            });
            wait = 160; // the world around still loads
        });
        var ore = ModBlocks.oreFor(RpgOreTier.SUNBRASS);
        harvest(mc, "ore", () -> ore.singleFaceState(Direction.UP), Blocks.STONE, b -> new OreStrikePayload(b, Direction.UP, 8, 8));
        harvest(mc, "crystal", () -> ModBlocks.crystalFor(RpgOreTier.SUNBRASS).defaultBlockState(), Blocks.STONE, b -> new CrystalStrikePayload(b, 0.5f, 0.5f, 0.5f));
        harvest(mc, "herb", () -> top(ModBlocks.herbFor(com.example.mod_template.herb.RpgHerbTier.values()[0])), Blocks.GRASS_BLOCK, b -> new HerbHarvestPayload(b, 0.5f, 0.5f, 0.5f));
        harvest(mc, "vitality", () -> top(net.ledok.potions_ld.registry.BlockRegistry.bushFor(net.ledok.potions_ld.vitality.RpgVitalityTier.values()[0])), Blocks.GRASS_BLOCK, b -> new VitalityHarvestPayload(b, 0.5f, 0.5f, 0.5f));
        harvest(mc, "moss", () -> ModBlocks.mossFor(com.example.mod_template.moss.RpgMossTier.values()[0]).singleFaceState(Direction.UP), Blocks.STONE, b -> new MossHarvestPayload(b, Direction.UP, 0.5f, 0.1f, 0.5f));
        harvest(mc, "bamboo", () -> ModBlocks.bambooFor(com.example.mod_template.bamboo.RpgBambooTier.values()[0]).defaultBlockState(), Blocks.GRASS_BLOCK, b -> new BambooHarvestPayload(b, 0.5f, 0.5f, 0.5f));
        harvest(mc, "resin", () -> ModBlocks.resinFor(com.example.mod_template.resin.RpgResinTier.values()[0]).defaultBlockState(), Blocks.STONE, b -> new ResinHarvestPayload(b, 0.5f, 0.5f, 0.5f));
        harvest(mc, "reed", () -> ModBlocks.reedFor(com.example.mod_template.reed.RpgReedTier.values()[0]).defaultBlockState(), Blocks.GRASS_BLOCK, b -> new ReedHarvestPayload(b, 0.5f, 0.5f, 0.5f));
        harvest(mc, "lily", () -> ModBlocks.lilyFor(com.example.mod_template.lily.RpgLilyTier.values()[0]).defaultBlockState(), Blocks.WATER, b -> new LilyHarvestPayload(b, 0.5f, 0.1f, 0.5f));

        // a vein across the border, struck on the free side
        STEPS.add(() -> server(p -> {
            for (int x = -2; x < 2; x++) {
                put(p.serverLevel(), at(x, 8), ore.singleFaceState(Direction.UP));
            }
            return null;
        }));
        STEPS.add(() -> before = nbt(at(-2, 8)) + nbt(at(-1, 8)));
        STEPS.add(() -> ClientPlayNetworking.send(new OreStrikePayload(at(-1, 8), Direction.UP, 8, 8)));
        STEPS.add(() -> {
            after = nbt(at(-2, 8)) + nbt(at(-1, 8));
            rule("a vein that runs into the claim is left alone", before.equals(after), before.equals(after));
            Screenshot.grab(mc.gameDirectory, "claims_vein.png", mc.getMainRenderTarget(), m -> { });
        });
        // the claims mod's own guard, so the claim is a real one
        STEPS.add(() -> mc.gameMode.startDestroyBlock(at(0, 8), Direction.UP));
        STEPS.add(() -> {
            rule("breaking in the claim is refused", server(p -> p.level().getBlockState(at(0, 8)).is(ore)), "");
            clear();
        });

        // the sickle along the border
        STEPS.add(() -> {
            server(p -> {
                HidingProbe.fresh(p, Profession.FARMER, 60);
                p.setGameMode(GameType.SURVIVAL);
                p.setInvulnerable(true);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FarmerSupplies.SICKLE));
                for (int x = -3; x < 2; x++) {
                    put(p.serverLevel(), at(x, 8).below(), Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
                    put(p.serverLevel(), at(x, 8), ((CropBlock) Blocks.WHEAT).getStateForAge(7));
                }
                return null;
            });
            wait = 20;
        });
        STEPS.add(() -> {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(at(-1, 8).getCenter(), Direction.UP, at(-1, 8), false));
            wait = 10;
        });
        STEPS.add(() -> {
            String ages = server(p -> {
                StringBuilder s = new StringBuilder();
                for (int x = -3; x < 2; x++) {
                    BlockState b = p.level().getBlockState(at(x, 8));
                    s.append(b.is(Blocks.WHEAT) ? b.getValue(CropBlock.AGE) : "-").append(' ');
                }
                return s.toString();
            });
            // ripe | reaped, struck || the stranger's, ripe
            rule("the sickle reaps the free side only", ages.matches("7 [0-] [0-] 7 7 "), ages);
            clear();
        });

        // animals
        STEPS.add(() -> server(p -> {
            Entity here = EntityType.COW.create(p.serverLevel());
            Entity there = EntityType.COW.create(p.serverLevel());
            here.moveTo(at(-3, 8).getBottomCenter());
            there.moveTo(at(3, 8).getBottomCenter());
            rule("a free cow may be led, a stranger's may not", Claims.mayTouch(p, here) && !Claims.mayTouch(p, there),
                Claims.mayTouch(p, here) + " " + Claims.mayTouch(p, there));
            return null;
        }));

        // called mobs: every chunk around is a stranger's
        STEPS.add(() -> server(p -> {
            for (int x = -3; x < 3; x++) {
                for (int z = -2; z < 3; z++) {
                    if (x != -1 || z != 0) {
                        own(p, x, z, STRANGER);
                    }
                }
            }
            p.teleportTo(p.serverLevel(), x0 - 14.5, Y, z0 + 1.5, 0, 0);
            p.server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            int in = 0;
            int out = 0;
            for (int i = 0; i < 30; i++) {
                CrystalCaveMobs.clearPlayer(p.getUUID());
                CrystalCaveMobs.triggerMissEcho(p.serverLevel(), at(-14, 1), RpgOreTier.DRACONITE, p, 3, new VeinMobBudget());
                List<Entity> all = new ArrayList<>();
                AABB box = p.getBoundingBox().inflate(40);
                all.addAll(p.level().getEntitiesOfClass(CrystalZombieEntity.class, box));
                all.addAll(p.level().getEntitiesOfClass(CrystalSkeletonEntity.class, box));
                for (Entity e : all) {
                    if (new ChunkPos(e.blockPosition()).equals(new ChunkPos((x0 >> 4) - 1, z0 >> 4))) {
                        in++;
                    } else {
                        out++;
                    }
                    e.discard();
                }
            }
            rule("the noise calls no mob into a claim", in > 0 && out == 0, in + " on free land, " + out + " in claims");
            for (int x = -3; x < 3; x++) {
                for (int z = -2; z < 3; z++) {
                    if (x != 0 || z != 0) {
                        own(p, x, z, null);
                    }
                }
            }
            p.teleportTo(p.serverLevel(), x0 - 1.5, Y, z0 + 8.5, -90, 30);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            return null;
        }));

        // hidden things
        STEPS.add(() -> server(p -> {
            rule("a hiding place claimed since is given up", HidingProbe.leavesClaim(p, "blacksmith/gate_2", at(1, 8)), "");
            return null;
        }));

        // what belongs to everybody
        click(mc, "a chest in the claim stays shut", Blocks.CHEST, false);
        click(mc, "the order board in the claim opens", RoyalContent.ORDER_BOARD, true);
        talk(mc, "a villager in the claim does not trade", false, p -> {
            var v = EntityType.WANDERING_TRADER.create(p.serverLevel());
            v.setNoAi(true);
            v.moveTo(at(1, 8).getBottomCenter());
            p.serverLevel().addFreshEntity(v);
            return v;
        });
        talk(mc, "a mentor in the claim talks", true, p -> com.example.mod_template.quest.npc.MentorNpcs.spawn(p.serverLevel(),
            "ostap", at(1, 8).getBottomCenter(), 90));

        // a star that lies on land claimed since
        STEPS.add(() -> server(p -> {
            star(p, "FALLEN");
            rule("a star is for all, whoever claims the land around it", Claims.mayChange(p, at(1, 8)), Claims.mayChange(p, at(1, 8)));
            star(p, "NONE");
            rule("and the claim holds again when it is over", !Claims.mayChange(p, at(1, 8)), Claims.mayChange(p, at(1, 8)));
            return null;
        }));
        STEPS.add(() -> wait = 10);
    }

    private static void star(ServerPlayer p, String stage) {
        try {
            Class<?> c = Class.forName("com.example.mod_template.starfall.StarfallState");
            var get = c.getDeclaredMethod("get", net.minecraft.server.MinecraftServer.class);
            get.setAccessible(true);
            Object s = get.invoke(null, p.server);
            for (Object[] f : new Object[][] {{"center", at(1, 8)}, {"radius", 128}, {"at", System.currentTimeMillis() + 600000}}) {
                var field = c.getDeclaredField((String) f[0]);
                field.setAccessible(true);
                field.set(s, f[1]);
            }
            var field = c.getDeclaredField("stage");
            field.setAccessible(true);
            for (Object one : field.getType().getEnumConstants()) {
                if (one.toString().equals(stage)) {
                    field.set(s, one);
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static BlockState top(Block plant) {
        BlockState s = plant.defaultBlockState();
        for (var prop : s.getProperties()) {
            if (prop.getName().equals("stage")) {
                s = s.setValue((net.minecraft.world.level.block.state.properties.IntegerProperty) prop, 2);
            }
        }
        return s;
    }

    private static String nbt(BlockPos pos) {
        return server(p -> {
            BlockEntity be = p.level().getBlockEntity(pos);
            return p.level().getBlockState(pos) + (be == null ? "none" : be.saveWithoutMetadata(p.registryAccess()).toString().replaceAll("Anim:\\d+L?", "")); // that one ticks by itself
        });
    }

    private static void clear() {
        server(p -> {
            for (int x = -3; x < 3; x++) {
                put(p.serverLevel(), at(x, 8), Blocks.AIR.defaultBlockState());
                put(p.serverLevel(), at(x, 8).below(), Blocks.STONE.defaultBlockState());
            }
            return null;
        });
    }

    private static void harvest(Minecraft mc, String name, Supplier<BlockState> plant, Block ground, Function<BlockPos, CustomPacketPayload> hit) {
        STEPS.add(() -> {
            server(p -> {
                for (int x : new int[] {-2, 1}) { // apart, so they are not one vein
                    put(p.serverLevel(), at(x, 8).below(), ground.defaultBlockState());
                    put(p.serverLevel(), at(x, 8), plant.get());
                }
                return null;
            });
            wait = 10;
        });
        for (int x : new int[] {-2, 1}) {
            BlockPos[] pos = new BlockPos[1];
            STEPS.add(() -> {
                pos[0] = at(x, 8);
                before = nbt(pos[0]);
                ClientPlayNetworking.send(hit.apply(pos[0]));
                wait = 3;
            });
            STEPS.add(() -> {
                after = nbt(pos[0]);
                boolean touched = !before.equals(after);
                rule(name + (x < 0 ? " on free land feels the hit" : " in the claim does not"), touched == (x < 0),
                    before.contains("none") ? "no block entity" : touched == (x < 0) ? touched ? "changed" : "same" : before + " -> " + after);
                if (x > 0) {
                    if (name.equals("ore")) {
                        Screenshot.grab(mc.gameDirectory, "claims_ore.png", mc.getMainRenderTarget(), m -> { });
                    }
                    clear();
                }
            });
        }
    }

    private static void click(Minecraft mc, String what, Block block, boolean opens) {
        STEPS.add(() -> {
            server(p -> {
                put(p.serverLevel(), at(1, 8), block.defaultBlockState());
                return null;
            });
            wait = 10;
        });
        STEPS.add(() -> {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(at(1, 8).getCenter(), Direction.WEST, at(1, 8), false));
            wait = 10;
        });
        STEPS.add(() -> {
            rule(what, mc.screen != null == opens, mc.screen == null ? "nothing" : mc.screen.getClass().getSimpleName());
            mc.setScreen(null);
            clear();
        });
    }

    private static void talk(Minecraft mc, String what, boolean opens, Function<ServerPlayer, Entity> who) {
        STEPS.add(() -> {
            mob = server(who);
            ModTemplate.LOGGER.info("CLAIM who {} {}", mob, com.example.mod_template.quest.Quests.mentors());
            wait = 20;
        });
        STEPS.add(() -> {
            Entity e = mob == null ? null : mc.level.getEntity(mob.getId());
            if (e == null) {
                rule(what, false, "not seen by the client");
                return;
            }
            Vec3 eye = e.getEyePosition();
            // both questions, as the game asks them
            if (!mc.gameMode.interactAt(mc.player, e, new EntityHitResult(e, eye), InteractionHand.MAIN_HAND).consumesAction()) {
                mc.gameMode.interact(mc.player, e, InteractionHand.MAIN_HAND);
            }
            wait = 15;
        });
        STEPS.add(() -> {
            rule(what, mc.screen != null == opens, mc.screen == null ? "nothing" : mc.screen.getClass().getSimpleName());
            mc.setScreen(null);
            server(p -> {
                if (mob != null) {
                    ((Mob) mob).discard();
                }
                return null;
            });
        });
    }
}
