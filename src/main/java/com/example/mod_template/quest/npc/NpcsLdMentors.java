package com.example.mod_template.quest.npc;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.example.mod_template.quest.Mentors;
import com.example.mod_template.quest.Quest;
import com.example.mod_template.quest.QuestLog;
import com.example.mod_template.quest.QuestService;
import com.example.mod_template.quest.Quests;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.ledok.npcsld.api.DialogEvents;
import net.ledok.npcsld.api.NpcsLdAddon;
import net.ledok.npcsld.dialog.DialogContext;
import net.ledok.npcsld.dialog.DialogManager;
import net.ledok.npcsld.dialog.action.Action;
import net.ledok.npcsld.dialog.action.ActionType;
import net.ledok.npcsld.dialog.action.ActionTypes;
import net.ledok.npcsld.dialog.condition.Condition;
import net.ledok.npcsld.dialog.condition.ConditionType;
import net.ledok.npcsld.dialog.condition.ConditionTypes;
import net.ledok.npcsld.npc.NpcData;
import net.ledok.npcsld.npc.NpcEntity;
import net.ledok.npcsld.npc.NpcPreset;
import net.ledok.npcsld.npc.NpcPresetManager;
import net.ledok.npcsld.npc.NpcPresets;
import net.ledok.npcsld.npc.NpcsLdEntities;
import net.ledok.npcsld.npc.SkinSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The mentors inside NPCs_LD: what its dialogs may ask of the quests and tell them. Loaded only through that mod's own
 * entrypoint ({@code npcs_ld}) and {@link MentorNpcs}, so the mod stands on its own without it.
 *
 * <p>In the dialog editor these are {@code mod_template:quest}, {@code mod_template:profession} and
 * {@code mod_template:quest_choice} (conditions), {@code mod_template:quest}, {@code mod_template:quest_task} and
 * {@code mod_template:coins} (actions). Rewards are NPCs_LD's own actions, so the owner changes them in its editor.
 */
public final class NpcsLdMentors implements NpcsLdAddon {

    /** {@code state}: offer, active, ready, handed_in (at this very moment), done, later, full or lost; {@code part} counts from 1, 0 for any. */
    public record QuestIs(String quest, String state, int part) implements Condition {
        static final MapCodec<QuestIs> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("quest").forGetter(QuestIs::quest),
            Codec.STRING.fieldOf("state").forGetter(QuestIs::state),
            Codec.INT.optionalFieldOf("part", 0).forGetter(QuestIs::part)).apply(i, QuestIs::new));

        @Override
        public ConditionType<?> type() {
            return QUEST_IS;
        }

        @Override
        public boolean test(DialogContext c) {
            Quest q = Quests.get(quest);
            if (q == null || c.player() == null) {
                return false;
            }
            if (state.equals("handed_in")) {
                return QuestService.handedIn(c.player(), q);
            }
            if (state.equals("lost")) {
                return QuestService.lost(c.player(), q);
            }
            if (!QuestService.state(c.player(), q).name().toLowerCase(Locale.ROOT).equals(state)) {
                return false;
            }
            QuestLog.Active a = QuestLog.of(c.player()).active(quest);
            return part <= 0 || a != null && a.part() == part - 1;
        }
    }

    public record ProfessionIs(String profession, int level) implements Condition {
        static final MapCodec<ProfessionIs> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("profession").forGetter(ProfessionIs::profession),
            Codec.INT.optionalFieldOf("level", 0).forGetter(ProfessionIs::level)).apply(i, ProfessionIs::new));

        @Override
        public ConditionType<?> type() {
            return PROFESSION_IS;
        }

        @Override
        public boolean test(DialogContext c) {
            Profession p = Profession.byId(profession);
            return p != null && c.player() != null && ProfessionService.get(c.player()).isChosen(p)
                && ProfessionService.get(c.player()).level(p) >= level;
        }
    }

    public record ChoiceIs(String quest, String value) implements Condition {
        static final MapCodec<ChoiceIs> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("quest").forGetter(ChoiceIs::quest),
            Codec.STRING.fieldOf("value").forGetter(ChoiceIs::value)).apply(i, ChoiceIs::new));

        @Override
        public ConditionType<?> type() {
            return CHOICE_IS;
        }

        @Override
        public boolean test(DialogContext c) {
            return c.player() != null && QuestLog.of(c.player()).choice(quest).equals(value);
        }
    }

    /** {@code go}: accept, hand_in ({@code part} from 1, 0 for any), find_again or choose (with {@code value}). */
    public record QuestDo(String quest, String go, int part, String value) implements Action {
        static final MapCodec<QuestDo> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("quest").forGetter(QuestDo::quest),
            Codec.STRING.fieldOf("do").forGetter(QuestDo::go),
            Codec.INT.optionalFieldOf("part", 0).forGetter(QuestDo::part),
            Codec.STRING.optionalFieldOf("value", "").forGetter(QuestDo::value)).apply(i, QuestDo::new));

        @Override
        public ActionType<?> type() {
            return QUEST_DO;
        }

        @Override
        public void execute(DialogContext c) {
            Quest q = Quests.get(quest);
            if (q == null || c.player() == null) {
                return;
            }
            switch (go) {
                case "accept" -> QuestService.accept(c.player(), q);
                case "hand_in" -> QuestService.handIn(c.player(), q, part);
                case "find_again" -> QuestService.findAgain(c.player(), q);
                case "choose" -> QuestService.choose(c.player(), q, value);
                default -> ModTemplate.LOGGER.warn("A dialog asks the quest {} for an unknown «{}»", quest, go);
            }
        }
    }

    /** What a task (from 1) of the part just taken on is to be; stands right after «accept» or «hand_in». */
    public record QuestTask(String quest, int task, Quest.Change change) implements Action {
        static final MapCodec<QuestTask> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("quest").forGetter(QuestTask::quest),
            Codec.intRange(1, 99).optionalFieldOf("task", 1).forGetter(QuestTask::task),
            Quest.Change.CODEC.fieldOf("change").forGetter(QuestTask::change)).apply(i, QuestTask::new));

        @Override
        public ActionType<?> type() {
            return QUEST_TASK;
        }

        @Override
        public void execute(DialogContext c) {
            Quest q = Quests.get(quest);
            if (q != null && c.player() != null) {
                QuestService.change(c.player(), q, task, change);
            }
        }
    }

    /** Coins of Economy_LD. NPCs_LD has its own action for them, but a dialog with it cannot be read without that mod. */
    public record CoinsGift(int amount) implements Action {
        static final MapCodec<CoinsGift> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(0, 1_000_000).fieldOf("amount").forGetter(CoinsGift::amount)).apply(i, CoinsGift::new));

        @Override
        public ActionType<?> type() {
            return COINS;
        }

        @Override
        public void execute(DialogContext c) {
            if (c.player() != null) {
                QuestService.coins(c.player(), amount);
            }
        }
    }

    public static final ConditionType<QuestIs> QUEST_IS = new ConditionType<>(QuestIs.CODEC);
    public static final ConditionType<ProfessionIs> PROFESSION_IS = new ConditionType<>(ProfessionIs.CODEC);
    public static final ConditionType<ChoiceIs> CHOICE_IS = new ConditionType<>(ChoiceIs.CODEC);
    public static final ActionType<QuestDo> QUEST_DO = new ActionType<>(QuestDo.CODEC);
    public static final ActionType<QuestTask> QUEST_TASK = new ActionType<>(QuestTask.CODEC);
    public static final ActionType<CoinsGift> COINS = new ActionType<>(CoinsGift.CODEC);

    @Override
    public void register() {
        ConditionTypes.register(ModTemplate.id("quest"), QUEST_IS);
        ConditionTypes.register(ModTemplate.id("profession"), PROFESSION_IS);
        ConditionTypes.register(ModTemplate.id("quest_choice"), CHOICE_IS);
        ActionTypes.register(ModTemplate.id("quest"), QUEST_DO);
        ActionTypes.register(ModTemplate.id("quest_task"), QUEST_TASK);
        ActionTypes.register(ModTemplate.id("coins"), COINS);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof NpcEntity npc) {
                String mentor = Mentors.get(level.getServer()).of(npc.getUUID());
                if (mentor != null) {
                    dress(npc, mentor);
                }
            }
        });
        DialogEvents.STARTED.add((player, npc, dialog) -> {
            if (npc instanceof NpcEntity && dialog != null) {
                String mentor = Mentors.get(player.server).of(npc.getUUID());
                if (mentor == null && dialog.getNamespace().equals(ModTemplate.MOD_ID) && Quests.mentors().contains(dialog.getPath())) {
                    mentor = dialog.getPath(); // placed with NPCs_LD's own command
                }
                if (mentor != null) {
                    MentorNpcs.remember(player.server, mentor, npc, dialog.toString());
                }
            }
        });
    }

    /** What each holds: the first that the game has. */
    private static final Map<String, List<String>> HOLDS = Map.ofEntries(
        Map.entry("hordii", List.of("mod_template:forge_hammer")),
        Map.entry("zorian", List.of("mod_template:heavy_forge_hammer")),
        Map.entry("melaniia", List.of("mod_template:ether_lamp")),
        Map.entry("izolda", List.of("mod_template:elixir")),
        Map.entry("solomiia", List.of("mod_template:cut_ruby")),
        Map.entry("feofan", List.of("mod_template:cut_draconite")),
        Map.entry("hnat", List.of("minecraft:iron_pickaxe")),
        Map.entry("dubyn", List.of("minecraft:netherite_pickaxe")),
        Map.entry("ostap", List.of("farmersdelight:skillet", "minecraft:mushroom_stew")),
        Map.entry("kasian", List.of("minecraft:lantern")),
        Map.entry("paraska", List.of("mod_template:harvest_sickle")),
        Map.entry("zhyva", List.of("minecraft:wheat")),
        Map.entry("luka", List.of("mod_template:gatherer_satchel")),
        Map.entry("mavka", List.of("mod_template:moondew_lily_crown")));

    /** The faces the mentors were given before they had their own. */
    private static final Map<String, String> BORROWED = Map.ofEntries(Map.entry("melaniia", "efe"), Map.entry("izolda", "makena"),
        Map.entry("hordii", "noor"), Map.entry("zorian", "kai"), Map.entry("ostap", "steve"), Map.entry("kasian", "efe"),
        Map.entry("paraska", "kai"), Map.entry("zhyva", "makena"), Map.entry("luka", "sunny"), Map.entry("mavka", "alex"),
        Map.entry("solomiia", "ari"), Map.entry("feofan", "steve"), Map.entry("hnat", "steve"), Map.entry("dubyn", "noor"));

    /**
     * A mentor placed by an older version gets its own face, name and style, unless the owner has changed how it looks:
     * then it stays as it is.
     */
    private static void dress(NpcEntity npc, String mentor) {
        NpcData now = npc.data();
        NpcPreset preset = NpcPresetManager.get().all().get(ModTemplate.id(mentor));
        if (preset != null && now.skin() instanceof SkinSource.Default face && face.name().equals(BORROWED.get(mentor))
            && now.name().getStyle().getColor() != null && now.style().filter(s -> s.toString().equals("npcs_ld:parchment")).isPresent()) {
            npc.setData(now.withName(preset.npc().name()).withSkin(preset.npc().skin()).withStyle(preset.npc().style()));
            hold(npc, mentor);
        }
    }

    private static void hold(NpcEntity npc, String mentor) {
        if (!npc.getMainHandItem().isEmpty()) {
            return;
        }
        for (String id : HOLDS.getOrDefault(mentor, List.of())) {
            Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(null);
            if (item != null) {
                npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
                npc.setDropChance(EquipmentSlot.MAINHAND, 0);
                return;
            }
        }
    }

    static boolean is(Entity entity) {
        return entity instanceof NpcEntity npc && entity.getServer() != null
            && (Mentors.get(entity.getServer()).of(npc.getUUID()) != null
                || npc.data().dialog().filter(d -> Quests.mentors().contains(d.getPath())).isPresent());
    }

    /**
     * Places a mentor as the owner last saved them: an NPCs_LD preset with the mentor's name, or a dialog
     * {@code world:<mentor>} / {@code config:<mentor>}, stands before the mod's own.
     */
    @Nullable
    static Entity spawn(ServerLevel level, String mentor, Vec3 pos, float yaw) {
        NpcData data = data(level.getServer(), mentor);
        if (data == null) {
            return null;
        }
        NpcEntity npc = new NpcEntity(NpcsLdEntities.npc(), level);
        npc.setData(data);
        npc.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        npc.setYHeadRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setPersistenceRequired();
        hold(npc, mentor);
        if (!level.addFreshEntity(npc)) {
            return null;
        }
        MentorNpcs.remember(level.getServer(), mentor, npc, data.dialog().map(ResourceLocation::toString).orElse(""));
        return npc;
    }

    @Nullable
    private static NpcData data(MinecraftServer server, String mentor) {
        if (NpcPresets.list(server).containsKey(mentor)) {
            NpcPreset saved = NpcPresets.find(server, mentor).orElse(null);
            if (saved != null) {
                try {
                    return NpcPresets.resolveForSpawn(mentor, saved);
                } catch (IOException e) {
                    ModTemplate.LOGGER.error("The saved preset {} cannot be used, the mod's own is", mentor, e);
                }
            }
        }
        ResourceLocation id = ResourceLocation.tryBuild(ModTemplate.MOD_ID, mentor);
        NpcPreset preset = id == null ? null : NpcPresetManager.get().all().get(id);
        if (preset == null) {
            return null;
        }
        for (String mine : List.of(DialogManager.WORLD_NAMESPACE, DialogManager.CONFIG_NAMESPACE)) {
            ResourceLocation edited = ResourceLocation.fromNamespaceAndPath(mine, mentor);
            if (DialogManager.get().graphs().containsKey(edited)) {
                return preset.npc().withDialog(Optional.of(edited));
            }
        }
        return preset.npc().withDialog(Optional.of(id));
    }
}
