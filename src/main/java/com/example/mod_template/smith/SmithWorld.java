package com.example.mod_template.smith;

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
                return resmelt(sp, hand, held) ? InteractionResult.SUCCESS : InteractionResult.PASS;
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

    static boolean practises(ServerPlayer p) {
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

    /** Writes the active combat sharpening edge buff (+3/+5/+8% damage for 100/140/180 hits) onto a finished weapon. */
    static void applySharpBuff(ItemStack weapon, int grade) {
        int g = Math.max(1, Math.min(3, grade));
        float bonus = g >= 3 ? 0.08f : g == 2 ? 0.05f : 0.03f;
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
            p.displayClientMessage(Component.translatable("message.mod_template.sharpen.not_smith"), true);
            return;
        }
        var target = ForgeWork.targetItem(held);
        ForgingRecipe rec = ForgingRecipes.SERVER.forResult(target);
        int tier = rec != null ? rec.tier() : 2;
        int comp = rec != null ? ForgeWork.complexityOf(rec).level() : 2;
        // Pack complexity + tier into pass count (3..6 sharpening zones along the blade edge)
        int passes = Math.max(3, Math.min(6, comp + Math.max(1, tier - 2)));
        float baseEase = CraftGame.ease(Unlocks.effectiveLevel(p, Profession.BLACKSMITH));
        float tierPenalty = (tier >= 5 ? 0.24f : tier == 4 ? 0.14f : tier == 3 ? 0.06f : 0f) + (comp >= 3 ? 0.08f : 0f);
        int itemId = BuiltInRegistries.ITEM.getId(target);
        int[] token = new int[1];
        token[0] = CraftGame.start(p, pos, CraftGame.SHARPEN, passes, Math.max(0f, baseEase - tierPenalty),
            itemId, new CraftGame.Host() {
                @Override
                public void played(ServerPlayer sp, int grade) {
                    sharpened(sp, hand, grade);
                }

                @Override
                public boolean waiting(int t) {
                    return t == token[0] && sharpenable(p.getItemInHand(hand));
                }
            });
        p.level().playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.7f, 1.0f);
    }

    /** A sharpened edge: advances mandatory unsharpened blades to oiling, or refreshes +3/5/8% dmg & 10% repair. */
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
            ForgeWork.completeSharpen(w, grade);
            if (practises(p)) {
                ProfessionXp.award(p, Profession.BLACKSMITH, 4 + 2 * grade);
            }
            p.level().playSound(null, p.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.85f, 1.35f + 0.1f * grade);
            p.level().playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.34f, 1.52f);
            p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.16f, 1.95f);
            p.displayClientMessage(Component.translatable("message.mod_template.sharpen.next_oil", grade)
                .withStyle(ChatFormatting.GOLD), true);
            return;
        }
        applySharpBuff(w, grade);
        float bonus = grade >= 3 ? 0.08f : grade == 2 ? 0.05f : 0.03f;
        int hits = 60 + 40 * grade;
        int mend = Math.round(w.getMaxDamage() * 0.10f * (1 + 0.2f * SmithPerks.rank(p, "field_repair")));
        w.setDamageValue(Math.max(0, w.getDamageValue() - mend));
        ProfessionXp.award(p, Profession.BLACKSMITH, 3 + 2 * grade);
        p.level().playSound(null, p.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.85f, 1.25f + 0.1f * grade);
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

    /** «Переплавка»: a piece worn to a quarter melts back into half its metal. */
    static boolean resmelt(ServerPlayer p, InteractionHand hand, ItemStack held) {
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
        int back = Math.max(count > 0 ? 1 : 0, count / 2);
        if (metal == null || back <= 0) {
            p.displayClientMessage(Component.translatable("message.mod_template.resmelt.none"), true);
            return true;
        }
        p.setItemInHand(hand, ItemStack.EMPTY);
        ItemStack out = new ItemStack(metal, back);
        if (!p.getInventory().add(out)) {
            p.drop(out, false);
        }
        ProfessionXp.award(p, Profession.BLACKSMITH, 2 + back);
        p.level().playSound(null, p.blockPosition(), SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.7f, 1.2f);
        p.displayClientMessage(Component.translatable("message.mod_template.resmelt.done", back, metal.getDescription()), true);
        return true;
    }

    // ------------------------------------------------------------------ field repair

    /** «Ремонт у поході»: an iron ingot mends a quarter of each piece an ally wears, 1/2 times an hour. */
    static void fieldRepair(ServerPlayer smith, ServerPlayer ally) {
        int r = SmithPerks.rank(smith, "armor_field_repair");
        if (!SmithData.of(smith).takeRepair(smith.level().getGameTime(), r)) {
            smith.displayClientMessage(Component.translatable("message.mod_template.field_repair.wait"), true);
            return;
        }
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack a = ally.getItemBySlot(slot);
            if (a.isDamageableItem()) {
                a.setDamageValue(Math.max(0, a.getDamageValue() - a.getMaxDamage() / 4));
            }
        }
        if (!smith.getAbilities().instabuild) {
            smith.getMainHandItem().shrink(1);
        }
        ProfessionXp.award(smith, Profession.BLACKSMITH, 5);
        smith.level().playSound(null, ally.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 1.5f);
        smith.displayClientMessage(Component.translatable("message.mod_template.field_repair.done", ally.getDisplayName()), true);
        ally.displayClientMessage(Component.translatable("message.mod_template.field_repair.got", smith.getDisplayName()), true);
    }

    // ------------------------------------------------------------------ inlay

    /** A piece a gem can be inlaid in at the forge anvil: a weapon or armour (not the jeweler's jewelry). */
    static boolean inlayable(ItemStack stack) {
        return Jewel.gear(stack) && Jewel.sockets(stack) > 0;
    }

    /** Right click on the forge anvil with a cut gem; true when the inlay took it. */
    public static boolean inlay(ServerPlayer p, InteractionHand hand, ItemStack gem, BlockPos pos) {
        com.example.mod_template.jeweler.GemKind tier = Gems.cutKind(gem);
        if (tier == null) {
            return false;
        }
        if (!com.example.mod_template.forge.ForgeMetalLogic.isWithinReach(p, pos, 0.45)) {
            p.displayClientMessage(Component.translatable("message.mod_template.forge.too_far").withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        InteractionHand pieceHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack piece = p.getItemInHand(pieceHand);
        if (!inlayable(piece)) {
            p.displayClientMessage(Component.translatable(Jewel.gear(piece) ? "message.mod_template.jeweler.no_socket"
                : "message.mod_template.inlay.hint"), true);
            return true;
        }
        if (!practises(p)) {
            p.displayClientMessage(Component.translatable("message.mod_template.inlay.not_smith"), true);
            return true;
        }
        int need = tier.level();
        if (Unlocks.effectiveLevel(p, Profession.BLACKSMITH) < need) {
            p.displayClientMessage(Component.translatable("message.mod_template.inlay.locked", need).withStyle(ChatFormatting.RED), true);
            return true;
        }
        if (Jewel.full(piece)) {
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.full"), true);
            return true;
        }
        int[] token = new int[1];
        int prongs = tier.weight() >= 3 ? 4 : 3;
        token[0] = CraftGame.start(p, pos, CraftGame.SET, prongs, CraftGame.ease(Unlocks.effectiveLevel(p, Profession.BLACKSMITH)) * 0.85f,
            tier.color(), new CraftGame.Host() {
                @Override
                public void played(ServerPlayer sp, int grade) {
                    inlaid(sp, hand, pieceHand, tier, grade);
                }

                @Override
                public boolean waiting(int t) {
                    return t == token[0] && Gems.cutKind(p.getItemInHand(hand)) == tier && inlayable(p.getItemInHand(pieceHand));
                }
            });
        return true;
    }

    static void inlaid(ServerPlayer p, InteractionHand hand, InteractionHand pieceHand, RpgOreTier tier, int grade) {
        inlaid(p, hand, pieceHand, com.example.mod_template.jeweler.GemKind.of(tier), grade);
    }

    static void inlaid(ServerPlayer p, InteractionHand hand, InteractionHand pieceHand, com.example.mod_template.jeweler.GemKind tier,
                       int grade) {
        ItemStack gem = p.getItemInHand(hand);
        ItemStack piece = p.getItemInHand(pieceHand);
        if (Gems.cutKind(gem) != tier || !inlayable(piece) || Jewel.full(piece)) {
            return;
        }
        if (grade <= 0) {
            p.level().playSound(null, p.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1f, 1.4f);
            p.displayClientMessage(Component.translatable("message.mod_template.jeweler.slipped").withStyle(ChatFormatting.RED), true);
            return;
        }
        double v = Gems.strength(gem) * (grade == 3 ? 1.1 : grade == 2 ? 1.0 : 0.9) * Jewel.nextSocketWeight(piece);
        Jewel.add(piece, new Jewel.Setting(tier, OreQuality.read(gem), Math.round(v * 10000) / 10000.0));
        if (!p.getAbilities().instabuild) {
            gem.shrink(1);
        }
        ProfessionXp.award(p, Profession.BLACKSMITH, 5 + 3 * tier.weight() + 2 * grade);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6f, 1.6f);
        p.displayClientMessage(Component.translatable("message.mod_template.inlay.done").withStyle(ChatFormatting.AQUA), true);
    }
}
