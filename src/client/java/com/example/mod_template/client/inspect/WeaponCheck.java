package com.example.mod_template.client.inspect;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.weapon.RpgWeapons;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.bettercombat.api.AttackHand;
import net.bettercombat.api.EntityPlayer_BetterCombat;
import net.bettercombat.logic.WeaponRegistry;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.compat.MeleeCompat;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.SpellTriggers;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.impact.SpellImpacts;
import net.spell_engine.internals.target.SpellTarget;
import net.spell_power.api.SpellPower;

/**
 * Dev-only, on with the environment variable {@code FALLEN_EDEN_WEAPONS=1} (or {@code new} for the second and third packs, {@code third} for the third, {@code hold} or {@code hold:id,id} for pictures in the hand, {@code block} for pictures of every raised shield, {@code swings} for the second part alone, or the weapons' ids with commas): strikes with every weapon that has a passive
 * of its own, then swings one weapon of each type through Better Combat; watches what the passive does to the target, the one next to it and the wielder, shoots each and writes
 * {@code run/mod_template/weapon_selftest.txt}. Changes the player and the world: a disposable world only.
 */
public final class WeaponCheck {
    private static final int HITS = 7;
    private static final int LENGTH = 64;
    private static final int SWINGS = 260;
    /** One weapon of every type, swung by the client's own attack key through Better Combat. */
    private static final List<String> SWUNG = List.of("ward_greatsword", "ornate_blade", "fae_council_dagger", "scar_of_the_jungle_god", "krell_axe",
        "ward_spear", "riven", "scrap_battlestaff", "crystal_staff", "world_breaker", "ward_flail");
    private static final List<String> SWUNG_2 = List.of("old_ruler_axe", "rusty_anchor", "black_steel_twins", "captain_standard", "ghost_glaive", "outlaw_shotel", "arena_star", "beast_paw",
        "dancer_blade", "serpent_spine", "duelist_flexible_sword", "bone_bow");

    private static final List<String> SWUNG_3 = List.of("winter_comet_staff", "inferno_crozier", "rune_breaker_hammer", "night_claws", "dry_leaf_wraps");

    /** One weapon under test; the notes are what was seen happening. */
    private static final class Case {
        final Item item;
        final List<Holder.Reference<Spell>> spells = new ArrayList<>();
        final Set<String> onTarget = new TreeSet<>();
        final Set<String> onOther = new TreeSet<>();
        final Set<String> onPlayer = new TreeSet<>();
        final Set<String> entities = new TreeSet<>();
        final Map<String, Integer> damage = new TreeMap<>();
        int blows;
        final Set<String> swings = new TreeSet<>();
        final List<String> clouds = new ArrayList<>();
        final Map<String, Integer> cooldowns = new TreeMap<>();
        boolean real;
        float healed;
        boolean burning;
        double moved;
        double near = 99;
        double far;
        double up;

        Case(Item item) {
            this.item = item;
        }
    }

    private static final List<Case> CASES = new ArrayList<>();
    private static final List<String> LINES = new ArrayList<>();
    private static int wait = 240; // long enough for the server to catch up after the world loads
    private static int at = -1;
    private static int tick;
    private static int fails;
    private static int after;
    private static BlockPos base;
    private static Monster target;
    private static Monster other;
    private static Vec3 stood;
    private static boolean combo;
    private static int fov;
    private static Function<net.minecraft.world.entity.player.Player, MeleeCompat.Attack> realAttack;
    private static float health;

    private WeaponCheck() {
    }

    public static void register() {
        if (System.getenv("FALLEN_EDEN_WEAPONS") == null) {
            return;
        }
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (at >= 0 && at < CASES.size() && (entity == target || entity == other) && source.getEntity() instanceof ServerPlayer) {
                CASES.get(at).damage.merge((entity == target ? "" : "other:") + source.getMsgId(), 1, Integer::sum);
            }
            return true;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getPlayerList().getPlayers().isEmpty() || Minecraft.getInstance().getOverlay() != null || --wait > 0 || after < 0) {
                return;
            }
            try {
                step(server, server.getPlayerList().getPlayers().get(0));
            } catch (RuntimeException | LinkageError e) {
                ModTemplate.LOGGER.error("WEAPONS FAIL a step threw", e);
                LINES.add("FAIL a step threw " + e + " at " + (at >= 0 && at < CASES.size() ? name(CASES.get(at).item) : at));
                fails++;
                tick = SWINGS;
            }
        });
    }

    private static String name(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    private static void client(Runnable run) {
        Minecraft.getInstance().execute(run);
    }

    private static void shot(String name) {
        client(() -> Screenshot.grab(Minecraft.getInstance().gameDirectory, "weapon_" + name + ".png", Minecraft.getInstance().getMainRenderTarget(), m -> { }));
    }

    private static void prepare(MinecraftServer server, ServerPlayer p) {
        client(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.getWindow().setWindowed(1280, 720);
            mc.options.guiScale().set(3);
            mc.options.pauseOnLostFocus = false;
            mc.resizeDisplay();
            mc.setScreen(null);
        });
        ServerLevel level = p.serverLevel();
        server.setDifficulty(net.minecraft.world.Difficulty.EASY, true); // in a peaceful world the targets vanish
        server.tickRateManager().setTickRate(40);
        level.setDayTime(6000L);
        level.setWeatherParameters(120000, 0, false, false); // rain puts fires out
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerable(false);
        p.getInventory().clearContent();
        base = new BlockPos(p.getBlockX(), 240, p.getBlockZ());
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-9, -1, -9), base.offset(9, -1, 9))) {
            level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
        }
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-9, 0, -9), base.offset(9, 7, 9))) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()); // walls left by other checks hide the targets
        }
        realAttack = (Function) MeleeCompat.attackProperties;
        MeleeCompat.attackProperties = (Function) (player -> {
            Case c = at >= 0 && at < CASES.size() ? CASES.get(at) : null;
            if (c == null || !c.real) {
                return new MeleeCompat.Attack(combo, false);
            }
            AttackHand hand = ((EntityPlayer_BetterCombat) player).getCurrentAttack();
            c.swings.add(hand == null ? "none" : hand.combo().current() + "/" + hand.combo().total() + " " + hand.attack().animation().replace("bettercombat:", ""));
            return realAttack.apply((net.minecraft.world.entity.player.Player) player);
        });

        SpellRegistry.from(level);
        Set<String> seen = new TreeSet<>();
        List<Item> all = new ArrayList<>();
        RpgWeapons.SERIES.forEach(e -> all.add(e.item()));
        RpgWeapons.NAMED.forEach(e -> all.add(e.item()));
        int first = all.size();
        RpgWeapons.NEW_SERIES.forEach(e -> all.add(e.item()));
        RpgWeapons.NEW_NAMED.forEach(e -> all.add(e.item()));
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("ranged_weapon_api")) {
            for (String bow : List.of("outlaw_bow", "bone_bow", "red_bough_bow")) {
                all.add(BuiltInRegistries.ITEM.get(ModTemplate.id(bow)));
            }
        }
        boolean third = "third".equals(System.getenv("FALLEN_EDEN_WEAPONS"));
        if (third) {
            first = all.size();
        }
        com.example.mod_template.weapon.RpgShields.ALL.forEach(e -> all.add(BuiltInRegistries.ITEM.get(e.id())));
        RpgWeapons.STAVES.forEach(e -> all.add(e.item()));
        RpgWeapons.HEAVY.forEach(e -> all.add(e.item()));
        boolean raised = "block".equals(System.getenv("FALLEN_EDEN_WEAPONS"));
        boolean pictures = raised || System.getenv("FALLEN_EDEN_WEAPONS").startsWith("hold");
        boolean fresh = third || "new".equals(System.getenv("FALLEN_EDEN_WEAPONS"));
        for (Item item : all) {
            ItemStack stack = new ItemStack(item);
            SpellContainer container = SpellContainerHelper.containerFromItemStack(stack);
            Case c = new Case(item);
            List<String> ids = container == null ? List.of() : container.spell_ids();
            for (String id : ids) {
                Holder.Reference<Spell> spell = SpellRegistry.from(level).getHolder(ResourceLocation.parse(id)).orElse(null);
                if (spell == null) {
                    fail(name(item) + ": spell " + id + " does not exist");
                } else if (id.startsWith(ModTemplate.MOD_ID)) {
                    c.spells.add(spell);
                }
            }
            if (c.spells.isEmpty()) {
                fail(name(item) + " has no passive: " + ids);
            }
            LINES.add("item " + name(item) + " " + ids + " tooltip: " + String.join(" / ", stack.getTooltipLines(Item.TooltipContext.of(level), p, TooltipFlag.NORMAL)
                .stream().map(t -> t.getString()).filter(t -> !t.isBlank()).toList()));
            if ((seen.add(c.spells.toString() + (item instanceof BowItem)) || pictures) && (!fresh || all.indexOf(item) >= first)) {
                CASES.add(c);
            }
        }
        int passives = CASES.size();
        if ("swings".equals(System.getenv("FALLEN_EDEN_WEAPONS"))) {
            CASES.clear();
        }
        List<String> swung = new ArrayList<>(fresh || pictures ? List.of() : SWUNG);
        swung.addAll(pictures ? List.of() : SWUNG_3);
        swung.addAll(pictures || third ? List.of() : SWUNG_2); // the bow goes last: it leaves the use key down
        for (String id : swung) {
            Case c = new Case(BuiltInRegistries.ITEM.get(ModTemplate.id(id)));
            c.real = true;
            for (String spell : SpellContainerHelper.containerFromItemStack(new ItemStack(c.item)).spell_ids()) {
                if (spell.startsWith(ModTemplate.MOD_ID)) {
                    c.spells.add(SpellRegistry.from(level).getHolder(ResourceLocation.parse(spell)).orElseThrow());
                }
            }
            CASES.add(c);
        }
        String only = System.getenv("FALLEN_EDEN_WEAPONS").replace("hold:", "");
        if (!only.equals("1") && !only.equals("swings") && !only.equals("hold") && !raised && !fresh) {
            CASES.removeIf(c -> !List.of(only.split(",")).contains(name(c.item)));
        }
        if (raised) {
            CASES.removeIf(c -> !(c.item instanceof net.minecraft.world.item.ShieldItem));
            for (String theirs : List.of("arsenal:unique_shield_1", "paladins:iron_kite_shield")) { // to compare with
                BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(theirs)).ifPresent(i -> CASES.add(new Case(i)));
            }
        }
        LINES.add("weapons " + all.size() + ", different passives to try " + passives);
    }

    private static void fail(String what) {
        fails++;
        LINES.add("FAIL " + what);
    }

    private static Monster husk(ServerLevel level, Case c, double dx, double dz) {
        Monster husk = c.spells.stream().anyMatch(s -> s.value().impacts.stream().anyMatch(i -> i.action.status_effect != null && "minecraft:poison".equals(i.action.status_effect.effect_id)))
            ? EntityType.VINDICATOR.create(level) : EntityType.HUSK.create(level); // the undead know no poison
        if (husk instanceof net.minecraft.world.entity.monster.Zombie zombie) {
            zombie.setBaby(false);
        }
        boolean pushed = !c.real && c.spells.stream().anyMatch(s -> s.value().impacts.stream().anyMatch(i -> i.action.type == Spell.Impact.Action.Type.VELOCITY));
        husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(pushed ? 0 : 1);
        husk.moveTo(base.getX() + 0.5 + dx, base.getY(), base.getZ() + 0.5 + dz, 180, 0);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
        husk.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        husk.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        husk.setHealth(400);
        husk.setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            husk.setItemSlot(slot, ItemStack.EMPTY);
        }
        level.addFreshEntity(husk);
        return husk;
    }

    private static boolean has(Case c, Predicate<Spell.Trigger> test) {
        return c.spells.stream().anyMatch(s -> s.value().passive != null && s.value().passive.triggers.stream().anyMatch(test));
    }

    private static boolean onKill(Case c) {
        return has(c, t -> t.target_conditions != null && t.target_conditions.stream().anyMatch(x -> x.health_percent_below == 0f)) || is(c, "blood_hex");
    }

    private static boolean third(Case c) {
        return RpgWeapons.STAVES.stream().anyMatch(e -> e.item() == c.item);
    }

    private static boolean is(Case c, String passive) {
        return c.spells.stream().anyMatch(s -> s.key().location().getPath().equals(passive));
    }

    private static void begin(ServerPlayer p, Case c) {
        ServerLevel level = p.serverLevel();
        for (Entity e : level.getEntities(p, new AABB(base).inflate(30))) {
            e.discard();
        }
        p.removeAllEffects();
        p.clearFire();
        p.teleportTo(level, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0, 12);
        p.setDeltaMovement(Vec3.ZERO);
        p.getFoodData().setFoodLevel(12);
        p.setHealth(10);
        health = 10;
        boolean shield = c.item instanceof net.minecraft.world.item.ShieldItem;
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(shield ? BuiltInRegistries.ITEM.get(ModTemplate.id("ornate_blade")) : c.item));
        p.setItemSlot(EquipmentSlot.OFFHAND, shield ? new ItemStack(c.item) : ItemStack.EMPTY);
        level.setDayTime(is(c, "night_watch") ? 18000L : 6000L);
        target = husk(level, c, 0, is(c, "hound_dash") || is(c, "ghost_trace") || is(c, "thorns") || is(c, "leaf_flow") ? 1.6 : 2.6);
        other = husk(level, c, 1.3, 3.4);
        stood = null;
        if (onKill(c) && !is(c, "blood_hex")) {
            target.setHealth(0.5f);
        }
        if (is(c, "blood_scent")) {
            target.setHealth(60);
        }
        if (is(c, "execution")) {
            target.setHealth(70);
        }
        if (is(c, "stone_heart")) {
            p.setHealth(6);
            health = 6;
        }
        if (c.item instanceof BowItem) {
            p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.ARROW, 64));
        }
        for (Holder.Reference<Spell> spell : c.spells) { // a passive shared with the weapon before must not still be waiting
            ((SpellCaster.Player) p).getCooldownManager().reset(spell.key().location());
        }
        client(() -> Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_FRONT));
    }

    private static void strike(ServerPlayer p, Case c, int n) {
        ServerLevel level = p.serverLevel();
        stood = p.position();
        health = p.getHealth();
        if (is(c, "council_verdict")) {
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
        }
        if (has(c, t -> t.type == Spell.Trigger.Type.SPELL_CAST)) {
            SpellTriggers.onSpellCast(p, SpellRegistry.from(level).holders().filter(s -> s.value().type == Spell.Type.ACTIVE && !s.value().impacts.isEmpty()).findFirst().orElseThrow(), List.of(target));
        }
        if (is(c, "from_above")) {
            p.setOnGround(false);
        }
        if (c.item instanceof BowItem) {
            if (target.isAlive()) {
                ItemStack arrow = new ItemStack(net.minecraft.world.item.Items.ARROW);
                var shot = new net.minecraft.world.entity.projectile.Arrow(level, p, arrow, p.getMainHandItem());
                shot.shootFromRotation(p, 10, 0, 0, 2.5f, 0);
                target.invulnerableTime = 0;
                level.addFreshEntity(shot);
                c.blows++;
            }
            return;
        }
        if (is(c, "furnace_heat") && n >= 3) {
            target.igniteForSeconds(5);
        }
        if (has(c, t -> t.type == Spell.Trigger.Type.DAMAGE_TAKEN) && n % 2 == 0) {
            p.invulnerableTime = 0;
            p.hurt(level.damageSources().mobAttack(target), 1);
            health = p.getHealth();
        }
        if (n % 2 == 0 && has(c, t -> t.type == Spell.Trigger.Type.DAMAGE_TAKEN)) {
            return; // struck this time, strikes back the next
        }
        if (has(c, t -> t.type == Spell.Trigger.Type.ROLL)) {
            SpellTriggers.onRoll(p);
        }
        if (has(c, t -> t.type == Spell.Trigger.Type.SHIELD_BLOCK)) {
            if (n % 2 == 0) {
                SpellTriggers.onShieldBlock(p, level.damageSources().mobAttack(target), 4);
            } else if (is(c, "riposte")) {
                target.invulnerableTime = 0;
                c.blows++;
                p.attack(target);
            }
            return;
        }
        for (Spell.Impact.Action.Type wanted : new Spell.Impact.Action.Type[] {Spell.Impact.Action.Type.DAMAGE, Spell.Impact.Action.Type.HEAL}) {
            if ((n == 0 || n % 2 == 0 && third(c)) && has(c, t -> t.type == Spell.Trigger.Type.SPELL_IMPACT_SPECIFIC && t.impact != null && wanted.name().equals(t.impact.impact_type))) {
                Holder.Reference<Spell> active = SpellRegistry.from(level).holders().filter(s -> s.value().type == Spell.Type.ACTIVE
                    && !s.value().impacts.isEmpty() && s.value().impacts.get(0).action.type == wanted).findFirst().orElseThrow();
                if (third(c) && onKill(c)) { // a true spell, a true death
                    SpellImpacts.performImpacts(level, p, target, p, active, active.value().impacts, new SpellExecution.ImpactContext()
                        .power(SpellPower.getSpellPower(active.value().school, p)).position(p.position()).target(SpellTarget.FocusMode.DIRECT));
                    continue;
                }
                for (Spell.Trigger.Stage stage : Spell.Trigger.Stage.values()) {
                    SpellTriggers.onSpellImpactSpecific(p, wanted == Spell.Impact.Action.Type.HEAL ? p : target, active, active.value().impacts.get(0), true, stage);
                }
            }
        }
        if (has(c, t -> t.type == Spell.Trigger.Type.MELEE_IMPACT || t.type == Spell.Trigger.Type.ROLL || t.type == Spell.Trigger.Type.SPELL_CAST)) {
            if (!target.isAlive()) {
                return;
            }
            if (is(c, "blood_hex") && n == HITS - 1) {
                target.setHealth(0.5f);
            }
            combo = n % 3 == 2 || onKill(c);
            if (combo && is(c, "ruler_storm")) {
                target.setDeltaMovement(Vec3.ZERO);
                target.teleportTo(base.getX() + 0.5, base.getY(), base.getZ() + 3.1); // the blows before threw it out of reach
            }
            target.invulnerableTime = 0;
            other.invulnerableTime = 0;
            c.blows++;
            p.attack(target);
        }
    }

    private static void watch(ServerPlayer p, Case c) {
        effects(target, c.onTarget);
        effects(other, c.onOther);
        effects(p, c.onPlayer);
        var cooling = ((SpellCaster.Player) p).getCooldownManager();
        for (Holder.Reference<Spell> spell : c.spells) {
            if (cooling.isCoolingDown(spell)) {
                c.cooldowns.merge(spell.key().location().getPath(), cooling.getCooldownDuration(spell), Math::max); // it counts down: the most is the whole
            }
        }
        c.burning |= target.getRemainingFireTicks() > 0 || other.getRemainingFireTicks() > 0;
        c.healed = Math.max(c.healed, p.getHealth() - health);
        c.moved = Math.max(c.moved, stood == null ? 0 : p.position().distanceTo(stood));
        for (Monster h : List.of(target, other)) {
            if (h.isAlive()) {
                c.near = Math.min(c.near, h.distanceTo(p));
                c.far = Math.max(c.far, h.distanceTo(p));
                c.up = Math.max(c.up, h.getY() - base.getY());
            }
        }
        for (Entity e : p.serverLevel().getEntities(p, new AABB(base).inflate(30))) {
            if (e != target && e != other) {
                c.entities.add(e instanceof com.example.mod_template.weapon.SummonedCreatures.Creature ? BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath() : e.getClass().getSimpleName());
                if (e instanceof net.spell_engine.entity.SpellCloud && (e.tickCount == 1 || e.tickCount == 10) && c.clouds.size() < 10) {
                    c.clouds.add(String.format(java.util.Locale.ROOT, "%d@%d %.2f %.2f %.2f", e.getId(), e.tickCount, e.getX() - p.getX(), e.getY() - base.getY(), e.getZ() - p.getZ()));
                }
            }
        }
    }

    private static void effects(LivingEntity entity, Set<String> into) {
        for (MobEffectInstance e : entity.getActiveEffects()) {
            String id = e.getEffect().unwrapKey().orElseThrow().location().toString();
            for (int i = 0; i <= Math.min(9, e.getAmplifier()); i++) {
                into.add(id + (i == 0 ? "" : "x" + (i + 1)));
            }
        }
    }

    private static void judge(Case c) {
        List<String> missing = new ArrayList<>();
        int all = c.damage.values().stream().mapToInt(Integer::intValue).sum();
        int spellHits = c.real ? all - c.damage.getOrDefault("player", 0) - c.damage.getOrDefault("other:player", 0) + 1 : all - c.blows;
        for (Holder.Reference<Spell> spell : c.spells) {
            String id = spell.key().location().getPath();
            for (Spell.Impact impact : spell.value().impacts) {
                boolean ok = switch (impact.action.type) {
                    case DAMAGE -> spellHits > 0;
                    case HEAL -> c.healed > 0.05f;
                    case SUMMON -> c.entities.contains(ResourceLocation.parse(impact.action.summon.entity_type_id).getPath());
                    case FIRE -> c.burning;
                    case TELEPORT -> c.moved > 0.5;
                    case CUSTOM -> !"mod_template:step_back".equals(impact.action.custom.handler) || c.moved > 0.5;
                    case STATUS_EFFECT -> {
                        String effect = impact.action.status_effect.effect_id;
                        yield c.onTarget.contains(effect) || c.onOther.contains(effect) || c.onPlayer.contains(effect);
                    }
                    default -> true;
                };
                if (!ok) {
                    missing.add(id + ":" + impact.action.type + (impact.action.status_effect == null ? "" : " " + impact.action.status_effect.effect_id));
                }
            }
        }
        for (Holder.Reference<Spell> spell : c.spells) { // what the description promises: once every so many seconds, whatever the haste
            var cost = spell.value().cost;
            if (cost != null && cost.cooldown != null && cost.cooldown.duration > 0) {
                String id = spell.key().location().getPath();
                if (cost.cooldown.haste_affected) {
                    if (!c.real && !c.cooldowns.containsKey(id)) {
                        missing.add(id + ": its cooldown never starts");
                    }
                    continue;
                }
                int wanted = Math.round(cost.cooldown.duration * 20);
                if (Math.abs(c.cooldowns.getOrDefault(id, 0) - wanted) > 1) { // looked at once a tick
                    missing.add(id + ": cooldown " + c.cooldowns.get(id) + " ticks, not " + wanted);
                }
            }
        }
        if (c.real && c.item instanceof BowItem) {
            if (c.damage.getOrDefault("arrow", 0) == 0) {
                missing.add("no arrow hit");
            }
            LINES.add("bow  " + name(c.item) + " damage " + c.damage);
        } else if (c.real) {
            var attributes = WeaponRegistry.getAttributes(new ItemStack(c.item));
            int total = attributes == null ? 0 : attributes.attacks().length;
            if (third(c) || has(c, t -> t.type == Spell.Trigger.Type.DAMAGE_TAKEN)) {
                missing.clear(); // nobody strikes the wielder here and nobody casts
            }
            boolean dealt = c.damage.getOrDefault("player", 0) > 0;
            if (attributes == null || !dealt || c.swings.contains("none") || c.swings.stream().noneMatch(x -> x.matches("(\\d+)/\\1 .*"))) {
                missing.add("Better Combat: attacks " + total + " swings " + c.swings);
            }
            LINES.add("bc   " + name(c.item) + " range " + (attributes == null ? "?" : attributes.rangeBonus()) + " two-handed " + (attributes != null && attributes.isTwoHanded()) + " attacks " + total + " swings " + c.swings);
        } else if (is(c, "blood_hex") && !c.onOther.contains("mod_template:blood_hex")) {
            missing.add("the hex did not jump to the next one");
        }
        String seen = String.format(java.util.Locale.ROOT, "%s %s | blows %d damage %s | target %s | other %s | me %s heal %.1f moved %.1f | dist %.1f..%.1f up %.1f fire %s | %s",
            name(c.item), c.spells.stream().map(s -> s.key().location().getPath()).toList(), c.blows, c.damage, c.onTarget, c.onOther, c.onPlayer, c.healed, c.moved,
            c.near, c.far, c.up, c.burning, (c.clouds.isEmpty() ? c.entities : c.entities + " " + c.clouds) + " cooldowns " + c.cooldowns);
        if (missing.isEmpty()) {
            LINES.add("ok   " + seen);
        } else {
            fail("missing " + missing + " :: " + seen);
        }
    }

    private static void step(MinecraftServer server, ServerPlayer p) {
        if (at < 0) {
            prepare(server, p);
            at = 0;
            tick = 0;
            return;
        }
        if (at >= CASES.size()) {
            tabs(server, p);
            return;
        }
        Case c = CASES.get(at);
        if (System.getenv("FALLEN_EDEN_WEAPONS").startsWith("hold")) {
            hold(p, c);
            return;
        }
        if (System.getenv("FALLEN_EDEN_WEAPONS").equals("block")) {
            raise(p, c);
            return;
        }
        if (tick == 0) {
            begin(p, c);
        } else if (tick == 10) {
            shot("hold_" + name(c.item));
        } else if (tick == 11) {
            client(() -> Minecraft.getInstance().options.setCameraType(c.real ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON));
        } else if (c.real && c.item instanceof BowItem && tick >= 14 && tick < SWINGS - 20) {
            stood = stood == null ? p.position() : stood;
            int phase = (tick - 14) % 50;
            if (phase == 0 || phase == 40) {
                client(() -> Minecraft.getInstance().options.keyUse.setDown(phase == 0));
            } else if (tick < 64 && (phase == 5 || phase == 17 || phase == 35)) {
                shot("draw_" + name(c.item) + "_" + phase);
            }
        } else if (c.real && tick >= 14 && tick < SWINGS - 20) {
            if (is(c, "council_verdict")) {
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));
            }
            stood = stood == null ? p.position() : stood;
            client(() -> {
                Minecraft mc = Minecraft.getInstance();
                KeyMapping.click(KeyBindingHelper.getBoundKeyOf(mc.options.keyAttack));
            });
        } else if (!c.real && tick >= 14 && tick < 14 + HITS * 3 && (tick - 14) % 3 == 0) {
            strike(p, c, (tick - 14) / 3);
        }
        boolean summons = !c.real && c.spells.stream().anyMatch(x -> x.value().impacts.stream().anyMatch(i -> i.action.type == Spell.Impact.Action.Type.SUMMON));
        if (summons && tick == 60) { // a portrait of the creature
            p.serverLevel().getEntities(p, new AABB(base).inflate(12)).stream().filter(e -> e instanceof com.example.mod_template.weapon.SummonedCreatures.Creature).findFirst().ifPresent(e -> {
                e.setInvulnerable(true);
                target.discard();
                other.discard();
                Vec3 ahead = Vec3.directionFromRotation(0, e.getYRot() + 25).scale(3.2);
                p.teleportTo(p.serverLevel(), e.getX() + ahead.x, base.getY(), e.getZ() + ahead.z, e.getYRot() + 205, 12);
            });
            client(() -> {
                Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
                Minecraft.getInstance().options.hideGui = true;
            });
        } else if (summons && tick == 74) {
            shot("mob_" + name(c.item));
        } else if (summons && tick == 76) {
            client(() -> Minecraft.getInstance().options.hideGui = false);
        }
        int length = c.real ? SWINGS : summons ? 80 : LENGTH;
        if (tick > 0 && tick < length) {
            watch(p, c);
        }
        if (!c.real && (tick == 24 || tick == 38)) {
            shot((tick == 24 ? "fx1_" : "fx2_") + name(c.item));
        }
        if (!c.real && tick == 42) {
            client(() -> Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK));
        } else if (!c.real && tick == 56) {
            shot("self_" + name(c.item));
        }
        if (c.real && !(c.item instanceof BowItem) && tick >= 20 && tick <= 60 && tick % 10 == 0) {
            shot("swing_" + name(c.item) + "_" + tick);
        }
        if (++tick > length || c.real && c.swings.stream().anyMatch(x -> x.matches("(\\d+)/\\1 .*")) && tick > 130) {
            judge(c);
            at++;
            tick = 0;
        }
    }

    /** Just the pictures: the weapon in the hand from the front, from behind the arm and through the eyes. */
    private static void hold(ServerPlayer p, Case c) {
        if (tick == 0) {
            begin(p, c);
            target.discard();
            other.discard();
            p.serverLevel().setWeatherParameters(6000, 0, false, false);
            p.serverLevel().setDayTime(6000L);
            p.teleportTo(p.serverLevel(), base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 35, 5);
            client(() -> {
                fov = Minecraft.getInstance().options.fov().get();
                Minecraft.getInstance().options.fov().set(45); // a close-up
                Minecraft.getInstance().options.hideGui = true;
            });
        } else if (tick == 11 || tick == 32) { // a slow weapon takes that long to rise into view
            shot((tick == 11 ? "front_" : "eyes_") + name(c.item));
        } else if (tick == 13) {
            client(() -> {
                Minecraft.getInstance().options.fov().set(fov);
                Minecraft.getInstance().options.hideGui = false;
                Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
            });
        }
        if (++tick > 33) {
            at++;
            tick = 0;
        }
    }

    /** A shield raised in the left hand, then in the right: from the front and through the eyes. */
    private static void raise(ServerPlayer p, Case c) {
        int t = tick % 28;
        boolean left = tick < 28;
        String shot = (left ? "left_" : "right_") + name(c.item);
        if (t == 0) {
            if (left) {
                begin(p, c);
                target.discard();
                other.discard();
                p.teleportTo(p.serverLevel(), base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 35, 5);
            }
            p.setItemSlot(EquipmentSlot.MAINHAND, left ? ItemStack.EMPTY : new ItemStack(c.item));
            p.setItemSlot(EquipmentSlot.OFFHAND, left ? new ItemStack(c.item) : ItemStack.EMPTY);
            client(() -> {
                Minecraft.getInstance().options.hideGui = true;
                Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            });
        } else if (t == 4) {
            client(() -> Minecraft.getInstance().options.keyUse.setDown(true));
        } else if (t == 17) {
            if (!p.isBlocking()) {
                fail(shot + " is not raised");
            }
            shot("block_" + shot);
        } else if (t == 18) {
            client(() -> {
                Minecraft.getInstance().options.hideGui = false; // it would hide the hand as well
                Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
            });
        } else if (t == 25) {
            shot("block_eyes_" + shot);
        } else if (t == 26) {
            client(() -> Minecraft.getInstance().options.keyUse.setDown(false));
        }
        if (++tick >= 56) {
            at++;
            tick = 0;
        }
    }

    /** The creative tabs, then the report. */
    private static void tabs(MinecraftServer server, ServerPlayer p) {
        after++;
        if (after == 1) {
            p.setGameMode(GameType.CREATIVE);
        } else if (after > 0 && after < 30 * RpgWeapons.TABS.size() && after % 30 == 20) {
            var key = RpgWeapons.TABS.get(after / 30);
            client(() -> {
                Minecraft mc = Minecraft.getInstance();
                CreativeModeInventoryScreen screen = new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false);
                mc.setScreen(screen);
                try { // the pointer out of the way, so that no tooltip hides the tab
                    for (String axis : List.of("xpos", "ypos")) {
                        var field = net.minecraft.client.MouseHandler.class.getDeclaredField(axis);
                        field.setAccessible(true);
                        field.setDouble(mc.mouseHandler, 1);
                    }
                } catch (ReflectiveOperationException e) {
                    ModTemplate.LOGGER.warn("The pointer stays", e);
                }
                CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(key);
                ((net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen) screen).setSelectedItemGroup(tab);
                LINES.add("tab " + key.location().getPath() + ": " + String.join(" ", tab.getDisplayItems().stream().map(s -> name(s.getItem())).toList()));
            });
        } else if (after >= 40 && after < 30 * RpgWeapons.TABS.size() + 30 && after % 30 == 10) {
            shot("tab_" + RpgWeapons.TABS.get(after / 30 - 1).location().getPath().replace("rpg_weapon_", ""));
        } else if (after == 230) {
            after = -1;
            server.tickRateManager().setTickRate(20);
            LINES.add("FAIL lines: " + fails);
            Path file = Minecraft.getInstance().gameDirectory.toPath().resolve(ModTemplate.MOD_ID).resolve("weapon_selftest.txt");
            try {
                Files.createDirectories(file.getParent());
                Files.write(file, LINES, StandardCharsets.UTF_8);
            } catch (IOException e) {
                ModTemplate.LOGGER.error("Could not write the weapon report", e);
            }
            ModTemplate.LOGGER.info("WEAPONS done, fails {}", fails);
        }
    }
}
