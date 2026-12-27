package com.example.mod_template.cook;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.farmer.CropQuality;
import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jetbrains.annotations.Nullable;

/**
 * A starred dish put on the table (cake, pie, feast) keeps its stars as a block: they are kept on the chunk, and every
 * slice, bowl or serving taken from it — and the dish itself when picked up again — gets them back. With the cook's
 * perk «Бенкет» a serving may come one star better; with «Майстер бенкету» the dish a cook put down gives one or two
 * servings more (when its last serving is taken, it comes back with one left).
 */
public final class DishMarks {

    private static final Codec<Map<String, CompoundTag>> CODEC = Codec.unboundedMap(Codec.STRING, CompoundTag.CODEC)
        .xmap(HashMap::new, m -> m);

    public static final AttachmentType<Map<String, CompoundTag>> ATTACHMENT = AttachmentRegistry.create(
        ModTemplate.id("dish_marks"), builder -> builder.persistent(CODEC));

    static final int[] FEAST_PERCENT = {0, 25, 50};

    private DishMarks() {
    }

    public static void init() {
        // touching the class registers the attachment
    }

    /** A starred dish was placed at pos by this player. */
    public static void placed(ServerLevel level, BlockPos pos, ItemStack dish, @Nullable Player placer) {
        if (!CropQuality.isGraded(dish) && CookBonus.read(dish).isEmpty()) {
            remove(level, pos); // a plain dish never takes the stars of whatever stood here before
            return;
        }
        CompoundTag t = new CompoundTag();
        t.putInt("stars", CropQuality.readFromStack(dish).level());
        t.put("bonus", CookBonus.read(dish).toTag());
        t.putString("block", net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString());
        t.putString("cook", MealSynergy.cookOf(dish));
        if (placer instanceof net.minecraft.server.level.ServerPlayer sp && CookRules.isCook(sp)) {
            t.putInt("feast", CookRules.at(FEAST_PERCENT, CookRules.rank(sp, "feast")));
            t.putInt("extra", Math.min(2, CookRules.rank(sp, "feast_master")));
        }
        ChunkAccess chunk = level.getChunk(pos);
        Map<String, CompoundTag> marks = new HashMap<>(chunk.getAttachedOrElse(ATTACHMENT, Map.of()));
        marks.put(Long.toString(pos.asLong()), t);
        chunk.setAttached(ATTACHMENT, marks);
        chunk.setUnsaved(true);
    }

    /** The mark of the dish standing at pos; a mark left by a dish that is gone (pushed, blown up) does not count. */
    @Nullable
    private static CompoundTag get(Level level, BlockPos pos) {
        Map<String, CompoundTag> marks = level.getChunk(pos).getAttached(ATTACHMENT);
        CompoundTag t = marks == null ? null : marks.get(Long.toString(pos.asLong()));
        if (t == null) {
            return null;
        }
        String now = blockId(level, pos);
        String was = t.getString("block");
        if (now.equals(was)) {
            return t;
        }
        if (now.equals(was.replace("unripe_", ""))) {
            t.putString("block", now); // a cheese wheel ripened on the shelf: still the same dish
            return t;
        }
        return null;
    }

    private static String blockId(Level level, BlockPos pos) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
    }

    private static void remove(ServerLevel level, BlockPos pos) {
        ChunkAccess chunk = level.getChunk(pos);
        Map<String, CompoundTag> marks = chunk.getAttached(ATTACHMENT);
        if (marks == null || !marks.containsKey(Long.toString(pos.asLong()))) {
            return;
        }
        Map<String, CompoundTag> left = new HashMap<>(marks);
        left.remove(Long.toString(pos.asLong()));
        if (left.isEmpty()) {
            chunk.removeAttached(ATTACHMENT);
        } else {
            chunk.setAttached(ATTACHMENT, left);
        }
        chunk.setUnsaved(true);
    }

    /** The dish being served right now: where it stands and how it looked before the serving. */
    @Nullable
    private static BlockState servingBefore;

    /** A player uses the block: if it is a starred dish, servings that come out get its stars. */
    public static boolean beginServing(Level level, BlockPos pos, Player player) {
        if (level.isClientSide()) {
            return false;
        }
        CompoundTag t = get(level, pos);
        if (t == null) {
            return false;
        }
        boolean began = CarryWork.begin(CropQuality.byLevel(t.getInt("stars")), CookBonus.fromTag(t.getCompound("bonus")), player,
            0, t.getInt("feast"));
        if (began) {
            CarryWork.signed(t.getString("cook"));
            servingBefore = level.getBlockState(pos);
        }
        return began;
    }

    /** After a use: the dish was eaten up or taken away — its mark goes too. */
    public static void endServing(Level level, BlockPos pos) {
        CarryWork.end();
        BlockState before = servingBefore;
        servingBefore = null;
        if (before != null && level instanceof ServerLevel sl) {
            moreServings(sl, pos, before);
        }
        cleanUp(level, pos);
    }

    /** «Майстер бенкету»: the last serving was just taken — put the dish back with one serving left. */
    private static void moreServings(ServerLevel level, BlockPos pos, BlockState before) {
        CompoundTag t = get(level, pos, before.getBlock());
        if (t == null || t.getInt("extra") <= 0) {
            return;
        }
        BlockState now = level.getBlockState(pos);
        boolean gone = now.getBlock() != before.getBlock();
        for (net.minecraft.world.level.block.state.properties.Property<?> p : before.getProperties()) {
            if (!(p instanceof net.minecraft.world.level.block.state.properties.IntegerProperty ip)) {
                continue;
            }
            int was = before.getValue(ip);
            BlockState restored = null;
            if (ip.getName().equals("servings") && was > 0 && (gone || now.getValue(ip) == 0)) {
                restored = before.setValue(ip, 1);
            } else if (ip.getName().equals("bites") && gone && was == java.util.Collections.max(ip.getPossibleValues())) {
                restored = before;
            }
            if (restored != null) {
                t.putInt("extra", t.getInt("extra") - 1);
                level.setBlock(pos, restored, 3);
                ChunkAccess chunk = level.getChunk(pos);
                chunk.setUnsaved(true);
                return;
            }
        }
    }

    @Nullable
    private static CompoundTag get(Level level, BlockPos pos, net.minecraft.world.level.block.Block block) {
        Map<String, CompoundTag> marks = level.getChunk(pos).getAttached(ATTACHMENT);
        CompoundTag t = marks == null ? null : marks.get(Long.toString(pos.asLong()));
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).toString();
        return t != null && id.equals(t.getString("block").replace("unripe_", "")) || t != null && id.equals(t.getString("block")) ? t : null;
    }

    private static void cleanUp(Level level, BlockPos pos) {
        if (level instanceof ServerLevel sl && get(level, pos) == null) {
            remove(sl, pos);
        }
    }

    /** The dish block broken: what drops from it (the dish itself, its leftovers) gets the stars back. */
    public static List<ItemStack> onDrops(List<ItemStack> drops, ServerLevel level, BlockPos pos) {
        CompoundTag t = get(level, pos);
        if (t == null) {
            return drops;
        }
        remove(level, pos);
        CropQuality stars = CropQuality.byLevel(t.getInt("stars"));
        CookBonus bonus = CookBonus.fromTag(t.getCompound("bonus"));
        for (ItemStack drop : drops) {
            if (CookRules.isRatedResult(drop) && !CropQuality.isGraded(drop)) {
                CropQuality.writeToStack(drop, stars);
                CookBonus.write(drop, bonus);
            }
        }
        return drops;
    }

    public static boolean isMarked(Level level, BlockPos pos) {
        return get(level, pos) != null;
    }

}
