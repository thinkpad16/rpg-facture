package com.example.mod_template.smith;

import com.example.mod_template.registry.ModSounds;
import com.example.mod_template.craft.CraftGame;
import com.example.mod_template.jeweler.Gems;
import com.example.mod_template.jeweler.Jewel;
import com.example.mod_template.jeweler.RoyalCrownItem;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.unlock.Unlocks;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Blocks;

/**
 * The smith away from the forge: sharpening on a grindstone («Заточка»), melting a worn-out piece back into metal
 * («Переплавка»), mending an ally's armour on the road, and inlaying the jeweler's gems at the forge anvil.
 */
public final class SmithWorld {

    private SmithWorld() {
    }

    public static void init() {
        SmithData.ATTACHMENT.identifier();
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) ->
            !(player instanceof ServerPlayer sp && CraftGame.playingAny(sp)));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            InteractionResult hearthSneak = com.example.mod_template.forge.ForgeHearthBlock.handleSneakUse(player, level, hand, hit);
            if (hearthSneak != InteractionResult.PASS) {
                return hearthSneak;
            }
            InteractionResult barrelSneak = com.example.mod_template.forge.QuenchBarrelBlock.handleSneakUse(player, level, hand, hit);
            if (barrelSneak != InteractionResult.PASS) {
                return barrelSneak;
            }
            InteractionResult anvilSneak = com.example.mod_template.forge.ForgeAnvilBlock.handleSneakUse(player, level, hand, hit);
            if (anvilSneak != InteractionResult.PASS) {
                return anvilSneak;
            }
            InteractionResult placed = com.example.mod_template.forge.IngotPileBlock.tryPlaceOnFloor(player, level, hand, hit);
            if (placed != InteractionResult.PASS) {
                return placed;
            }
            if (level.isClientSide || !(player instanceof ServerPlayer sp) || !level.getBlockState(hit.getBlockPos()).is(Blocks.GRINDSTONE)) {
                return InteractionResult.PASS;
            }
            if (CraftGame.playing(sp, hit.getBlockPos())) {
                return InteractionResult.SUCCESS;
            }
            ItemStack held = sp.getItemInHand(hand);
            if (sp.isShiftKeyDown() && resmeltable(held)) {
                return resmelt(sp, hand, held, false) ? InteractionResult.SUCCESS : InteractionResult.PASS;
            }
            if (sharpenable(held)) {
                startSharpen(sp, hand, held, hit.getBlockPos());
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!level.isClientSide && player instanceof ServerPlayer sp && entity instanceof ServerPlayer ally && hand == InteractionHand.MAIN_HAND
                && sp.isShiftKeyDown() && sp.getMainHandItem().is(Items.IRON_INGOT) && SmithPerks.rank(sp, "armor_field_repair") > 0) {
                fieldRepair(sp, ally);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int ticks = server.getTickCount();
            if (ticks % 40 == 0) {
                SmithCombat.aura(server);
            }
            if (ticks % 20 == 0) {
                burnHeldHotMetal(server);
            }
        });
    }

    /** Sears Survival players who keep carrying glowing-hot metal bare-handed instead of in Forge Tongs. */
    private static void burnHeldHotMetal(net.minecraft.server.MinecraftServer server) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (!sp.isAlive() || sp.getAbilities().instabuild || sp.isSpectator()) {
                continue;
            }
            long now = sp.level().getGameTime();
            float hottest = 0.0f;
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack held = sp.getItemInHand(hand);
                if (!held.isEmpty() && !(held.getItem() instanceof com.example.mod_template.forge.ForgeTongsItem)) {
                    float t = com.example.mod_template.forge.ForgeMetalLogic.readStackTemperature(held, now);
                    if (t > hottest) {
                        hottest = t;
                    }
                }
            }
            if (hottest >= com.example.mod_template.forge.ForgeMetalLogic.BURN_HAZARD_TEMP_C) {
                com.example.mod_template.forge.ForgeMetalLogic.burnBareHand(
                    sp, sp.level(), sp.blockPosition(), hottest, 0.65f);
            }
        }
    }

    public static boolean practises(ServerPlayer p) {
        return p.getAbilities().instabuild || ProfessionXp.practises(p, Profession.BLACKSMITH);
    }

    /** A melee weapon: something with its own attack damage in the main hand. */
    static boolean weapon(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) {
            return false;
        }
        for (ItemAttributeModifiers.Entry e : SmithPerks.modifiers(stack).modifiers()) {
            if (e.attribute().is(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) && e.modifier().amount() > 0) {
                return true;
            }
        }
        return false;
    }

    static boolean sharpenable(ItemStack stack) {
        return ForgeWork.needsSharpen(stack) || weapon(stack);
    }

    /** Writes the active combat sharpening edge buff (+2/+3/+4% damage for 100/140/180 hits; Stage 7.3 cap <= +5%). */
    static void applySharpBuff(ItemStack weapon, int grade) {
        int g = Math.max(1, Math.min(3, grade));
        float bonus = g >= 3 ? 0.04f : g == 2 ? 0.03f : 0.02f;
        int hits = 60 + 40 * g;
        CompoundTag s = new CompoundTag();
        s.putFloat("bonus", bonus);
        s.putInt("hits", hits);
        CustomData.update(DataComponents.CUSTOM_DATA, weapon, t -> t.put(SmithCombat.SHARP, s));
    }

    // ------------------------------------------------------------------ sharpening

    static void startSharpen(ServerPlayer p, InteractionHand hand, ItemStack held, BlockPos pos) {
        if (!com.example.mod_template.forge.ForgeMetalLogic.isWithinReach(p, pos, 0.20)) {
            p.displayClientMessage(Component.translatable("message.mod_template.forge.too_far").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        boolean mandatory = ForgeWork.needsSharpen(held);
        if (!mandatory && !practises(p)) {
            com.example.mod_template.profession.Refuse.profession(p, "message.mod_template.sharpen.not_smith");
            return;
        }
        var target = ForgeWork.targetItem(held);
        ForgingRecipe rec = ForgingRecipes.SERVER.forResult(target);
        int tier = rec != null ? rec.tier() : 2;
        int comp = rec != null ? ForgeWork.complexityOf(rec).level() : 2;
        float matDiff = ForgeWork.materialDifficulty(held);
        // Scale sharpening zones by tier, complexity, and Legendary metal quality (3..5 zones, 2x duration each!)
        int passes = Math.max(3, Math.min(5, 2 + Math.max(1, tier - 2)
            + (comp >= 3 && tier >= 4 ? 1 : 0) + (matDiff >= 0.70f ? 1 : 0)));
        float baseEase = CraftGame.ease(Unlocks.effectiveLevel(p, Profession.BLACKSMITH));
        float tierPenalty = tier >= 5 ? 0.14f : tier == 4 ? 0.09f : tier == 3 ? 0.04f : 0f;
        float matPenalty = 0.15f * matDiff;
        int itemId = BuiltInRegistries.ITEM.getId(target);
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.SHARPEN, passes, Math.max(-0.22f, baseEase - tierPenalty - matPenalty),
            itemId, new CraftGame.Host() {
                @Override
                public void played(ServerPlayer sp, int grade) {
                    sharpened(sp, hand, grade);
                }

                @Override
                public boolean waiting(int t) {
                    if (p.isRemoved()) {
                        return false;
                    }
                    ItemStack cur = p.getItemInHand(hand);
                    return t == token[0] && sharpenable(cur) && ForgeWork.targetItem(cur) == target;
                }
            });
        p.level().playSound(null, pos, ModSounds.FORGE_SHARPEN, SoundSource.BLOCKS, 0.7f, 1.0f);
    }

    /** A sharpened edge: advances mandatory unsharpened blades to oiling, or refreshes +2/3/4% dmg & 10% repair. */
    static void sharpened(ServerPlayer p, InteractionHand hand, int grade) {
        ItemStack w = p.getItemInHand(hand);
        if (!sharpenable(w)) {
            return;
        }
        if (grade <= 0) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.55f, 1.35f);
            p.displayClientMessage(Component.translatable("message.mod_template.sharpen.dull").withStyle(ChatFormatting.RED), true);
            ProfessionXp.award(p, Profession.BLACKSMITH, 1);
            return;
        }
        if (ForgeWork.needsSharpen(w)) {
            int t = Math.max(2, ForgeWork.tier(w));
            boolean oilNext = ForgeWork.requiresOil(w);
            ForgeWork.completeSharpen(w, grade);
            if (practises(p)) {
                ProfessionXp.award(p, Profession.BLACKSMITH, (100 + 60 * grade) * t / 2);
            }
            p.level().playSound(null, p.blockPosition(), ModSounds.FORGE_SHARPEN, SoundSource.BLOCKS, 0.85f, 1.35f + 0.1f * grade);
            p.level().playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.34f, 1.52f);
            p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.16f, 1.95f);
            if (oilNext) {
                p.displayClientMessage(Component.translatable("message.mod_template.sharpen.next_oil", grade)
                    .withStyle(ChatFormatting.GOLD), true);
            } else {
                ItemStack finished = ForgeWork.finalizePiece(w, 0, p.level().registryAccess());
                p.setItemInHand(hand, finished);
                int stars = com.example.mod_template.farmer.CropQuality.readFromStack(finished).level();
                p.displayClientMessage(Component.translatable(
                    stars > 0 ? "message.mod_template.oil.finalized" : "message.mod_template.oil.finalized_rough",
                    finished.getHoverName(), stars).withStyle(ChatFormatting.GOLD), true);
                ForgeWork.broadcastLegendary(p, finished);
            }
            return;
        }
        int prevHits = SmithCombat.sharpHits(w);
        int prevDmg = w.getDamageValue();
        applySharpBuff(w, grade);
        p.inventoryMenu.broadcastChanges();
        float bonus = grade >= 3 ? 0.04f : grade == 2 ? 0.03f : 0.02f;
        int hits = 60 + 40 * grade;
        int mend = Math.round(w.getMaxDamage() * 0.10f * (1 + 0.25f * SmithPerks.rank(p, "field_repair")));
        w.setDamageValue(Math.max(0, w.getDamageValue() - mend));
        // Anti-macro server XP guard: repeat grindstone sharpening awards XP only when restoring real wear or an expired edge!
        if (prevDmg > 0 || prevHits < 30) {
            ProfessionXp.award(p, Profession.BLACKSMITH, 120 + 60 * grade);
            com.example.mod_template.profession.Deed.SHARPENED.done(p);
        }
        p.level().playSound(null, p.blockPosition(), ModSounds.FORGE_SHARPEN, SoundSource.BLOCKS, 0.85f, 1.25f + 0.1f * grade);
        if (ForgeWork.finishStage(w, grade) > 0f) {
            // legacy finished weapon: unlocks the last third of its stars
            p.level().playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.34f, 1.52f);
            p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.15f, 1.95f);
            p.displayClientMessage(Component.translatable("message.mod_template.stage.sharpened", grade).withStyle(ChatFormatting.GOLD), false);
        }
        p.displayClientMessage(Component.translatable("message.mod_template.sharpen.done", Math.round(bonus * 100), hits)
            .withStyle(ChatFormatting.GOLD), true);
    }

    // ------------------------------------------------------------------ resmelting

    static boolean resmeltable(ItemStack stack) {
        return stack.isDamageableItem() && stack.getDamageValue() >= stack.getMaxDamage() * 0.75f;
    }

    /** The piece a smith was warned about, by the player object itself: leaving the game ends the offer. */
    private record Melt(ItemStack piece, long shown, long lastClick) {
    }

    private static final java.util.Map<ServerPlayer, Melt> MELTS = new java.util.WeakHashMap<>();

    /** Melting ends the piece with its enchantments and gems, so it takes a second press; a held button is not one. */
    private static boolean confirmed(ServerPlayer p, ItemStack held) {
        long now = p.level().getGameTime();
        Melt m = MELTS.get(p);
        boolean same = m != null && m.piece() == held && now - m.shown() <= 100;
        if (same && now - m.lastClick() >= 8) {
            MELTS.remove(p);
            return true;
        }
        MELTS.put(p, new Melt(held, same ? m.shown() : now, now));
        return false;
    }

    /** «Переплавка»: a piece worn to a quarter melts back into half its metal. */
    static boolean resmelt(ServerPlayer p, InteractionHand hand, ItemStack held, boolean sure) {
        if (SmithPerks.rank(p, "resmelting") <= 0) {
            return false;
        }
        ForgingRecipe recipe = ForgingRecipes.SERVER.forResult(held.getItem());
        net.minecraft.world.item.Item metal = recipe != null ? recipe.metal() : null;
        int count = recipe != null ? recipe.metalCount() : 0;
        if (metal == null) {
            for (var r : p.level().getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)) {
                if (!r.value().getResultItem(p.level().registryAccess()).is(held.getItem())) {
                    continue;
                }
                for (var ing : r.value().getIngredients()) {
                    for (ItemStack option : ing.getItems()) {
                        if (option.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags.INGOTS)
                            || BuiltInRegistries.ITEM.getKey(option.getItem()).getPath().endsWith("_ingot")) {
                            metal = metal == null ? option.getItem() : metal;
                            count += option.is(metal) ? 1 : 0;
                            break;
                        }
                    }
                }
                break;
            }
        }
        // Server anti-loop: 1-ingot items return 4 nuggets instead of a full 100% ingot refund + XP loop!
        ItemStack out;
        if (count == 1) {
            if (metal == Items.IRON_INGOT) {
                out = new ItemStack(Items.IRON_NUGGET, 4);
            } else if (metal == Items.GOLD_INGOT) {
                out = new ItemStack(Items.GOLD_NUGGET, 4);
            } else {
                p.displayClientMessage(Component.translatable("message.mod_template.resmelt.none"), true);
                return true;
            }
        } else {
            int back = count / 2;
            if (metal == null || back <= 0) {
                p.displayClientMessage(Component.translatable("message.mod_template.resmelt.none"), true);
                return true;
            }
            out = new ItemStack(metal, back);
        }
        if (!sure && !confirmed(p, held)) {
            p.displayClientMessage(Component.translatable("message.mod_template.resmelt.confirm", out.getCount(), out.getHoverName())
                .withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        p.setItemInHand(hand, ItemStack.EMPTY);
        if (!p.getInventory().add(out)) {
            p.drop(out, false);
        }
        ProfessionXp.award(p, Profession.BLACKSMITH, 120 + 70 * Math.max(1, count / 2));
        p.level().playSound(null, p.blockPosition(), SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.7f, 1.2f);
        p.displayClientMessage(Component.translatable("message.mod_template.resmelt.done", out.getCount(), out.getHoverName()), true);
        return true;
    }

    // ------------------------------------------------------------------ field repair

    /** «Ремонт у поході»: an iron ingot mends 30% of each piece an ally wears, 2/4 times an hour. */
    static void fieldRepair(ServerPlayer smith, ServerPlayer ally) {
        int r = SmithPerks.rank(smith, "armor_field_repair");
        EquipmentSlot[] armor = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        boolean damaged = false;
        for (EquipmentSlot slot : armor) {
            if (ally.getItemBySlot(slot).isDamaged()) {
                damaged = true;
                break;
            }
        }
        if (!damaged) {
            smith.displayClientMessage(Component.translatable("message.mod_template.field_repair.full"), true);
            return;
        }
        if (!SmithData.of(smith).takeRepair(smith.level().getGameTime(), r * 2)) {
            smith.displayClientMessage(Component.translatable("message.mod_template.field_repair.wait"), true);
            return;
        }
        float share = SmithPerks.fieldRepairShare(SmithPerks.rank(smith, "spikes"));
        for (EquipmentSlot slot : armor) {
            ItemStack a = ally.getItemBySlot(slot);
            if (a.isDamageableItem()) {
                a.setDamageValue(Math.max(0, a.getDamageValue() - Math.max(1, Math.round(a.getMaxDamage() * share))));
            }
        }
        if (!smith.getAbilities().instabuild) {
            smith.getMainHandItem().shrink(1);
        }
        ProfessionXp.award(smith, Profession.BLACKSMITH, 300);
        smith.level().playSound(null, ally.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 1.5f);
        smith.displayClientMessage(Component.translatable("message.mod_template.field_repair.done", ally.getDisplayName()), true);
        ally.displayClientMessage(Component.translatable("message.mod_template.field_repair.got", smith.getDisplayName()), true);
    }

    // ------------------------------------------------------------------ inlay

    /** A piece a gem can be inlaid in at the forge anvil: a weapon, armour or jewelry with an empty Jewelry socket. */
    static boolean inlayable(ItemStack stack) {
        return com.example.mod_template.jeweler.Jewel.socketable(stack)
            && com.example.mod_template.jeweler.GemLink.sockets(stack) > com.example.mod_template.jeweler.GemLink.filled(stack);
    }

    /**
     * Right click on the forge anvil with a cut gem, the piece in the other hand: the smith seats it (as anyone can at
     * an anvil, with the smith's experience for it); true when the inlay took it.
     */
    public static boolean inlay(ServerPlayer p, InteractionHand hand, ItemStack gem, BlockPos pos) {
        if (!com.example.mod_template.jeweler.GemLink.isCut(gem)) {
            return false;
        }
        if (!com.example.mod_template.forge.ForgeMetalLogic.isWithinReach(p, pos, 0.45)) {
            p.displayClientMessage(Component.translatable("message.mod_template.forge.too_far").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        InteractionHand pieceHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack piece = p.getItemInHand(pieceHand);
        if (!inlayable(piece)) {
            p.displayClientMessage(Component.translatable(com.example.mod_template.jeweler.Jewel.socketable(piece)
                ? "message.mod_template.jeweler.no_socket" : "message.mod_template.inlay.hint"), true);
            return true;
        }
        boolean fresh = !com.example.mod_template.jeweler.GemLink.inlaid(gem);
        if (!com.example.mod_template.jeweler.GemLink.insert(piece, gem.copyWithCount(1))) {
            return true;
        }
        if (!p.getAbilities().instabuild) {
            gem.shrink(1);
        }
        if (fresh && practises(p)) {
            // only a gem's first inlay pays; one a jeweler took out (marked) pays nothing when set again
            ProfessionXp.award(p, Profession.BLACKSMITH, 250);
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6f, 1.6f);
        p.displayClientMessage(Component.translatable("message.mod_template.inlay.done").withStyle(ChatFormatting.AQUA), true);
        return true;
    }
}