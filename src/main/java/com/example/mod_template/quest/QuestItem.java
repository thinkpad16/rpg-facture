package com.example.mod_template.quest;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;

/**
 * A thing out of a mentor's story. It belongs to one player and one task: in anybody else's bag, or once the mentor has
 * no more use for it, it is gone. Nothing can be made of it and nothing is lost with it: the mentor lets it be found again.
 */
public class QuestItem extends Item {

    private static final String KEY = "mod_template_quest";

    public QuestItem(Properties properties) {
        super(properties);
    }

    static ItemStack look(Quest q, int part, int task) {
        ItemStack s = new ItemStack(QuestContent.QUEST_ITEM);
        Quest.Task t = q.parts().get(part).tasks().get(task);
        s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(t.look()));
        CompoundTag tag = new CompoundTag();
        tag.putString("find", t.find());
        CompoundTag root = new CompoundTag();
        root.put(KEY, tag);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        return s;
    }

    static ItemStack make(ServerPlayer p, Quest q, QuestLog.Active a, int task) {
        ItemStack s = look(q, a.part(), task);
        CompoundTag root = s.get(DataComponents.CUSTOM_DATA).copyTag();
        CompoundTag tag = root.getCompound(KEY);
        tag.putUUID("owner", p.getUUID());
        tag.putString("quest", q.id());
        tag.putInt("part", a.part());
        tag.putInt("task", task);
        tag.putInt("mark", a.mark(task));
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        return s;
    }

    /** Into the bag; with no room, at the player's feet, where only they can pick it up. */
    static void give(ServerPlayer p, Quest q, QuestLog.Active a, int task) {
        ItemStack s = make(p, q, a, task);
        Component name = s.getHoverName();
        if (!p.getInventory().add(s) && !s.isEmpty()) {
            ItemEntity e = p.drop(s, false);
            if (e != null) {
                e.setTarget(p.getUUID());
                e.setNoPickUpDelay();
                e.setUnlimitedLifetime();
            }
        }
        p.sendSystemMessage(Component.translatable("message.mod_template.quest.found", name.copy().withStyle(ChatFormatting.AQUA))
            .withStyle(ChatFormatting.YELLOW));
    }

    private static CompoundTag tag(ItemStack s) {
        if (!s.is(QuestContent.QUEST_ITEM)) {
            return null;
        }
        CustomData data = s.get(DataComponents.CUSTOM_DATA);
        return data == null || !data.contains(KEY) ? null : data.copyTag().getCompound(KEY);
    }

    static boolean is(ItemStack s, UUID owner, Quest q, QuestLog.Active a, int task) {
        CompoundTag t = tag(s);
        return t != null && t.hasUUID("owner") && t.getUUID("owner").equals(owner) && t.getString("quest").equals(q.id())
            && t.getInt("part") == a.part() && t.getInt("task") == task && t.getInt("mark") == a.mark(task);
    }

    static boolean has(ServerPlayer p, Quest q, QuestLog.Active a, int task) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (is(p.getInventory().getItem(i), p.getUUID(), q, a, task)) {
                return true;
            }
        }
        return is(p.containerMenu.getCarried(), p.getUUID(), q, a, task);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!(holder instanceof ServerPlayer p) || p.tickCount % 20 != 0 || p.isCreative()) {
            return;
        }
        CompoundTag t = tag(stack);
        if (t == null || !t.hasUUID("owner")) {
            return;
        }
        Quest q = Quests.get(t.getString("quest"));
        QuestLog.Active a = QuestLog.of(p).active(t.getString("quest"));
        if (q != null && a != null && is(stack, p.getUUID(), q, a, t.getInt("task"))) {
            return;
        }
        if (!t.getUUID("owner").equals(p.getUUID())) {
            p.displayClientMessage(Component.translatable("message.mod_template.quest.not_yours", stack.getHoverName())
                .withStyle(ChatFormatting.GRAY), true);
        }
        stack.setCount(0);
    }

    @Override
    public Component getName(ItemStack stack) {
        CompoundTag t = tag(stack);
        return t == null || t.getString("find").isEmpty() ? super.getName(stack)
            : Component.translatable("item.mod_template.quest." + t.getString("find"));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        CompoundTag t = tag(stack);
        if (t != null && !t.getString("find").isEmpty()) {
            lines.add(Component.translatable("item.mod_template.quest." + t.getString("find") + ".desc")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            lines.add(Component.translatable("tooltip.mod_template.quest_item").withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }
}
