package com.example.mod_template.quest;

import com.example.mod_template.ModTemplate;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

/** The item and the entity of the mentors' quests. */
public final class QuestContent {

    public static final Item QUEST_ITEM = new QuestItem(new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.UNCOMMON));

    /** Not saved with the world: {@link Hiding} puts it out again whenever its player comes near. */
    public static final EntityType<HiddenFind> HIDDEN_FIND = EntityType.Builder.<HiddenFind>of(HiddenFind::new, MobCategory.MISC)
        .sized(0.7f, 0.7f).clientTrackingRange(4).updateInterval(20).noSave().build();

    private QuestContent() {
    }

    public static void init() {
        Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("quest_item"), QUEST_ITEM);
        Keepsake.init();
        Registry.register(BuiltInRegistries.ENTITY_TYPE, ModTemplate.id("hidden_find"), HIDDEN_FIND);
    }
}
