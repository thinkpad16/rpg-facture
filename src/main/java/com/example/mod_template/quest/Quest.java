package com.example.mod_template.quest;

import com.example.mod_template.craft.Stars;
import com.example.mod_template.profession.Deed;
import com.example.mod_template.profession.Profession;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;

/**
 * A mentor's quest, from {@code data/<namespace>/profession_quest/<profession>/<name>.json}. Its id is
 * {@code <profession>/<name>}, whatever the namespace, so a datapack replaces a quest by the same path.
 *
 * <p>A quest has parts, done in order; every part ends with a talk to its mentor (which may be somebody else's mentor).
 * What is said, what is given for it and the numbers of the tasks stand in the mentor's NPCs_LD dialog.
 */
public record Quest(Profession profession, Kind kind, int number, String mentor, List<Part> parts) {

    public enum Kind {
        /** The trial before taking up the profession. */
        ENTRY,
        /** Opens the levels after a gate; the number is the chapter. */
        GATE,
        /** Before a rank of mastery; the number is the rank. */
        RANK,
        /** The high master's own story after level 100, in order. */
        MASTER;

        static final Codec<Kind> CODEC = Codec.STRING.comapFlatMap(s -> {
            try {
                return DataResult.success(valueOf(s.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return DataResult.error(() -> "unknown kind of quest " + s);
            }
        }, k -> k.name().toLowerCase(Locale.ROOT));
    }

    public enum TaskType {
        /** Do something of the craft so many times. */
        DEED,
        /** Bring things to the mentor; they are taken. */
        BRING,
        /** Find the quest's own thing: in a hiding place only this player sees, or during work. */
        FIND,
        /** Be somewhere. */
        VISIT,
        /** Beat monsters. */
        KILL;

        static final Codec<TaskType> CODEC = Codec.STRING.comapFlatMap(s -> {
            try {
                return DataResult.success(valueOf(s.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return DataResult.error(() -> "unknown task " + s);
            }
        }, k -> k.name().toLowerCase(Locale.ROOT));
    }

    /**
     * @param deed  what is counted (DEED, and FIND during work)
     * @param items ids or {@code #tags}, any of them counts (BRING)
     * @param stars the least quality (BRING)
     * @param mobs  ids or {@code #tags} (KILL); empty for any monster
     * @param find  the quest item (FIND)
     * @param look  its picture (custom model data)
     * @param where where and when it counts
     */
    public record Task(TaskType type, int count, Optional<Deed> deed, List<String> items, int stars, List<String> mobs,
                       String find, int look, Place where) {
        static final Codec<Task> CODEC = RecordCodecBuilder.create(i -> i.group(
            TaskType.CODEC.fieldOf("type").forGetter(Task::type),
            Codec.intRange(1, 100_000).optionalFieldOf("count", 1).forGetter(Task::count),
            Deed.CODEC.optionalFieldOf("deed").forGetter(Task::deed),
            Codec.STRING.listOf().optionalFieldOf("items", List.of()).forGetter(Task::items),
            Codec.intRange(0, 4).optionalFieldOf("stars", 0).forGetter(Task::stars),
            Codec.STRING.listOf().optionalFieldOf("mobs", List.of()).forGetter(Task::mobs),
            Codec.STRING.optionalFieldOf("find", "").forGetter(Task::find),
            Codec.INT.optionalFieldOf("look", 0).forGetter(Task::look),
            Place.CODEC.optionalFieldOf("where", Place.ANYWHERE).forGetter(Task::where)
        ).apply(i, Task::new));

        /** Found in a hiding place, not during work. */
        public boolean hidden() {
            return type == TaskType.FIND && deed.isEmpty();
        }

        public boolean accepts(ItemStack stack) {
            if (stack.isEmpty() || stars > 0 && Stars.of(stack) < stars) {
                return false;
            }
            for (String s : items) {
                if (s.startsWith("#")) {
                    ResourceLocation tag = ResourceLocation.tryParse(s.substring(1));
                    if (tag != null && stack.is(TagKey.create(Registries.ITEM, tag))) {
                        return true;
                    }
                } else if (BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(s)) {
                    return true;
                }
            }
            return false;
        }

        public boolean counts(EntityType<?> mob) {
            if (mobs.isEmpty()) {
                return mob.getCategory() == net.minecraft.world.entity.MobCategory.MONSTER;
            }
            for (String s : mobs) {
                if (s.startsWith("#")) {
                    ResourceLocation tag = ResourceLocation.tryParse(s.substring(1));
                    if (tag != null && mob.is(TagKey.create(Registries.ENTITY_TYPE, tag))) {
                        return true;
                    }
                } else if (EntityType.getKey(mob).toString().equals(s)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** @param mentor who hears the end of this part; empty for the quest's own mentor */
    public record Part(List<Task> tasks, String mentor) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
            Task.CODEC.listOf().fieldOf("tasks").forGetter(Part::tasks),
            Codec.STRING.optionalFieldOf("mentor", "").forGetter(Part::mentor)
        ).apply(i, Part::new));
    }

    /**
     * What a mentor's dialog says otherwise than the datapack: the numbers and things of one task, for whoever takes the
     * quest from that dialog. Whatever is left empty (or 0) stays as the datapack has it.
     *
     * @param text a lang key or plain words
     */
    public record Change(int count, int stars, List<String> items, List<String> mobs, String text) {
        public static final Codec<Change> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 100_000).optionalFieldOf("count", 0).forGetter(Change::count),
            Codec.intRange(0, 4).optionalFieldOf("stars", 0).forGetter(Change::stars),
            Codec.STRING.listOf().optionalFieldOf("items", List.of()).forGetter(Change::items),
            Codec.STRING.listOf().optionalFieldOf("mobs", List.of()).forGetter(Change::mobs),
            Codec.STRING.optionalFieldOf("text", "").forGetter(Change::text)
        ).apply(i, Change::new));

        Task on(Task t) {
            return new Task(t.type, count > 0 ? count : t.count, t.deed, items.isEmpty() ? t.items : items, stars > 0 ? stars : t.stars,
                mobs.isEmpty() ? t.mobs : mobs, t.find, t.look, t.where);
        }
    }

    private static final Codec<Profession> PROFESSION = Codec.STRING.comapFlatMap(s -> {
        Profession p = Profession.byId(s);
        return p == null ? DataResult.error(() -> "unknown profession " + s) : DataResult.success(p);
    }, Profession::id);

    public static final Codec<Quest> CODEC = RecordCodecBuilder.create(i -> i.group(
        PROFESSION.fieldOf("profession").forGetter(Quest::profession),
        Kind.CODEC.fieldOf("kind").forGetter(Quest::kind),
        Codec.intRange(0, 99).optionalFieldOf("number", 0).forGetter(Quest::number),
        Codec.STRING.fieldOf("mentor").forGetter(Quest::mentor),
        Part.CODEC.listOf().fieldOf("parts").forGetter(Quest::parts)
    ).apply(i, Quest::new));

    /** {@code entry}, {@code gate_1}, {@code rank_3}, {@code master_2}. */
    public static String name(Kind kind, int number) {
        return kind == Kind.ENTRY ? "entry" : kind.name().toLowerCase(Locale.ROOT) + "_" + number;
    }

    public static String id(Profession profession, Kind kind, int number) {
        return profession.id() + "/" + name(kind, number);
    }

    public String id() {
        return id(profession, kind, number);
    }

    private String key() {
        return "quest.mod_template." + profession.id() + "." + name(kind, number);
    }

    public MutableComponent title() {
        return Component.translatable(key());
    }

    /** What the player is to do, in the story's own words. */
    public MutableComponent taskText(int part, int task) {
        return Component.translatable(key() + "." + (part + 1) + "." + (task + 1));
    }

    public String mentorOf(int part) {
        String other = part < parts.size() ? parts.get(part).mentor() : "";
        return other.isEmpty() ? mentor : other;
    }

    public static MutableComponent mentorName(String mentor) {
        return Component.translatable("npc.mod_template." + mentor);
    }
}
