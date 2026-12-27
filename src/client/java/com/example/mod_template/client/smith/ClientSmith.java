package com.example.mod_template.client.smith;

import com.example.mod_template.farmer.CropQuality;
import com.example.mod_template.net.ForgePayloads;
import com.example.mod_template.smith.AnvilWork;
import com.example.mod_template.smith.ForgeWork;
import com.example.mod_template.smith.ForgeStagePlan;
import com.example.mod_template.forge.ForgeMetalLogic;
import com.example.mod_template.forge.ForgeTongsItem;
import com.example.mod_template.smith.ForgingRecipe;
import com.example.mod_template.smith.ForgingRecipes;
import com.example.mod_template.unlock.Unlocks;
import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Client side of the forge: the recipe book from the server, the strike game, the tooltips of forged pieces. */
public final class ClientSmith {

    private static long lastHammer = -100;
    private static float tongsDip;
    private static float tongsDipPrev;

    private ClientSmith() {
    }

    /** Smooth 0..1 downward quench-plunge arc for first-person {@code ForgeTongsItem}. */
    public static float tongsDip(float partial) {
        return net.minecraft.util.Mth.lerp(partial, tongsDipPrev, tongsDip);
    }

    /** Triggers a crisp plunge-and-lift animation when dipping hot metal into the Quench Barrel. */
    public static void triggerTongsDip() {
        tongsDip = 1.0f;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ForgePayloads.Book.TYPE,
            (payload, context) -> {
                ForgingRecipes.CLIENT.loadJson(payload.recipes());
                if (com.example.mod_template.client.compat.RecipeViewer.PRESENT) {
                    com.example.mod_template.client.compat.emi.EmiUnlocks.reload(); // the forging pages come from the book
                }
            });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ForgingRecipes.CLIENT.loadJson(List.of());
            SmithWorldSession.clear();
        });
        ClientPlayNetworking.registerGlobalReceiver(ForgePayloads.Start.TYPE, (payload, context) -> ForgeSession.begin(payload));
        ClientPlayNetworking.registerGlobalReceiver(ForgePayloads.State.TYPE, (payload, context) -> ForgeSession.update(payload));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(ForgeSession::tick);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(SmithWorldSession::tick);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            tongsDipPrev = tongsDip;
            tongsDip = Math.max(0f, tongsDip - 0.10f);
        });
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES.register(
            com.example.mod_template.client.render.SmithWorldRenderer::render);
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES.register(
            com.example.mod_template.client.render.GraftRenderer::render);
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, counter) -> {
            float partial = counter.getGameTimeDeltaPartialTick(false);
            ForgeSession s = ForgeSession.current();
            SeatSession seat = SeatSession.current();
            SmithWorldSession world = SmithWorldSession.current();
            com.example.mod_template.client.mining.MinerWorldSession minerWorld = com.example.mod_template.client.mining.MinerWorldSession.current();
            if (Minecraft.getInstance().screen != null) {
                return;
            }
            if (s != null) {
                s.renderHud(g, partial);
            } else if (world != null) {
                world.renderHud(g, partial);
            } else if (minerWorld != null) {
                minerWorld.renderHud(g, partial);
            } else if (!ForgeInspectHud.render(g, partial)) {
                com.example.mod_template.client.profession.ProfessionInspectHud.render(g, partial);
            }
        });
        // left click on the anvil with the hammer: a blow in the strike game, or else the hammer's work (forge, begin)
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (world.isClientSide && SmithWorldSession.isActive()) {
                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
                    SmithWorldSession.onAttackCallback(Minecraft.getInstance());
                }
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            if (!world.isClientSide || hand != net.minecraft.world.InteractionHand.MAIN_HAND
                || !(AnvilWork.strikingHammer(player).getItem() instanceof com.example.mod_template.forge.ForgeHammerItem)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            net.minecraft.world.level.block.state.BlockState state = world.getBlockState(pos);
            if (!(state.getBlock() instanceof com.example.mod_template.forge.ForgeAnvilBlock)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            net.minecraft.core.BlockPos work = com.example.mod_template.forge.ForgeAnvilBlock.workPos(pos, state);
            ForgeSession session = ForgeSession.at(work);
            Minecraft mc = Minecraft.getInstance();
            if (session != null) {
                if (!session.matchesHeldHammer(mc)) {
                    ClientPlayNetworking.send(new ForgePayloads.Hammer(work));
                    return net.minecraft.world.InteractionResult.SUCCESS;
                }
                if (session.usesCharge()) {
                    session.beginCharge(mc);
                } else {
                    session.strike(mc);
                }
            } else if (world.getGameTime() - lastHammer >= 8) {
                lastHammer = world.getGameTime();
                ClientPlayNetworking.send(new ForgePayloads.Hammer(work));
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
            return net.minecraft.world.InteractionResult.SUCCESS;
        });
        // right click on the anvil with the hammer while flipping is requested: flip the blank cleanly
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide && SmithWorldSession.isActive()) {
                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
                    SmithWorldSession.onUseCallback(Minecraft.getInstance());
                }
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            if (world.isClientSide) {
                ItemStack held = player.getItemInHand(hand);
                if (held.getItem() instanceof com.example.mod_template.forge.ForgeTongsItem
                    && com.example.mod_template.forge.ForgeTongsItem.hasHeldMetal(held)
                    && world.getBlockState(hit.getBlockPos()).getBlock() instanceof com.example.mod_template.forge.QuenchBarrelBlock) {
                    triggerTongsDip();
                }
            }
            if (!world.isClientSide || hand != net.minecraft.world.InteractionHand.MAIN_HAND
                || !(AnvilWork.strikingHammer(player).getItem() instanceof com.example.mod_template.forge.ForgeHammerItem)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            net.minecraft.world.level.block.state.BlockState state = world.getBlockState(hit.getBlockPos());
            if (!(state.getBlock() instanceof com.example.mod_template.forge.ForgeAnvilBlock)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            net.minecraft.core.BlockPos work = com.example.mod_template.forge.ForgeAnvilBlock.workPos(hit.getBlockPos(), state);
            ForgeSession session = ForgeSession.at(work);
            if (session != null) {
                if (session.needsFlip()) {
                    session.flip(Minecraft.getInstance());
                }
                // Consume accidental RMB during an active forging/tempering/Seal of Legend session (CONSUME sends no packet!).
                return net.minecraft.world.InteractionResult.CONSUME;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClientSide && SmithWorldSession.isActive()) {
                if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
                    SmithWorldSession.onUseCallback(Minecraft.getInstance());
                }
                return net.minecraft.world.InteractionResultHolder.success(player.getItemInHand(hand));
            }
            return net.minecraft.world.InteractionResultHolder.pass(player.getItemInHand(hand));
        });
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (!lines.isEmpty()) {
                String maker = com.example.mod_template.craft.Maker.nameOf(stack);
                if (maker.isEmpty()) {
                    maker = com.example.mod_template.craft.MadeBy.nameOf(stack);
                }
                if (!maker.isEmpty()) {
                    var brand = com.example.mod_template.craft.Maker.brand(com.example.mod_template.craft.Maker.signatureOf(stack));
                    if (brand != null) {
                        lines.add(1, com.example.mod_template.royal.Mastery.brandLine(brand));
                    }
                    lines.add(1, Component.translatable("tooltip.mod_template.maker", maker).withStyle(ChatFormatting.GRAY));
                }
                addLines(stack, lines);
                guideHint(stack, lines);
            }
        });
    }

    private static final java.util.Set<net.minecraft.world.item.Item> CRAFTED = new java.util.HashSet<>();
    private static long craftedAt = Long.MIN_VALUE;

    /** Whether any recipe known here makes this item of the mod: a pack may add one to a weapon that has none by itself. */
    private static boolean hasRecipe(net.minecraft.world.item.Item item) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return false;
        }
        long now = net.minecraft.Util.getMillis();
        if (craftedAt == Long.MIN_VALUE || now - craftedAt > 10_000L) { // recipes change on /reload
            craftedAt = now;
            CRAFTED.clear();
            for (var holder : mc.level.getRecipeManager().getRecipes()) {
                ItemStack made = holder.value().getResultItem(mc.level.registryAccess());
                if (made != null && com.example.mod_template.weapon.ModArms.ALL.contains(made.getItem())) {
                    CRAFTED.add(made.getItem());
                }
            }
        }
        return CRAFTED.contains(item);
    }

    private static void addLines(ItemStack stack, List<Component> lines) {
        if (ForgeWork.isUnsettled(stack)) {
            lines.add(1, Component.translatable("tooltip.mod_template.forge.unsettled").withStyle(ChatFormatting.GOLD));
            return;
        }
        ForgingRecipe r = ForgingRecipes.CLIENT.forResult(stack.getItem());
        if (r == null) {
            if (com.example.mod_template.weapon.ModArms.ALL.contains(stack.getItem()) && !hasRecipe(stack.getItem())) {
                lines.add(1, Component.translatable("tooltip.mod_template.forge.found_only").withStyle(ChatFormatting.DARK_GRAY));
            }
            return;
        }
        int at = 1;
        CropQuality q = CropQuality.readFromStack(stack);
        boolean rough = q.level() == 0 && ForgeWork.isRough(stack);
        if (q.level() > 0 || rough) {
            int pct = (int) Math.round((ForgeWork.multiplier(q.level()) - 1) * 100);
            lines.add(at++, Component.translatable("tooltip.mod_template.forge.quality." + q.level(),
                (pct >= 0 ? "+" : "") + pct + "%").withStyle(rough ? ChatFormatting.GRAY : q.formatting()));
        }
        Minecraft mc = Minecraft.getInstance();
        boolean open = mc.player != null && Unlocks.canForge(mc.player, stack.getItem());
        boolean creative = mc.player != null && mc.player.getAbilities().instabuild;
        if (r.level() <= 0) {
            lines.add(at, Component.translatable("tooltip.mod_template.forge.everyone").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            lines.add(at, Component.translatable(open ? "tooltip.mod_template.forge.open" : "tooltip.mod_template.forge.locked",
                r.level()).withStyle(open ? ChatFormatting.GREEN : ChatFormatting.RED)
                .append(creative && Unlocks.level(mc.player, com.example.mod_template.profession.Profession.BLACKSMITH) < r.level()
                    ? Component.translatable("tooltip.mod_template.unlock.creative").withStyle(ChatFormatting.DARK_GRAY)
                    : Component.empty()));
        }
    }

    private static void guideHint(ItemStack stack, java.util.List<Component> lines) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = mc.level.getGameTime();
        boolean tongs = stack.getItem() instanceof ForgeTongsItem && ForgeTongsItem.hasHeldMetal(stack);
        ItemStack blank = tongs ? ForgeTongsItem.getHeldMetal(stack, mc.level.registryAccess()) : stack;
        if (!ForgeWork.isBlank(blank) || ForgeWork.isRuined(blank)) return;
        ForgingRecipe recipe = ForgeWork.recipeOf(ForgeWork.read(blank), ForgingRecipes.CLIENT);
        if (recipe == null) return;
        if (!com.example.mod_template.unlock.Unlocks.canForge(mc.player, recipe.result())) {
            lines.add(Component.translatable("emi.mod_template.path.locked", recipe.level()).withStyle(ChatFormatting.RED));
            return;
        }
        float temp = tongs ? ForgeTongsItem.getHeldTemperature(stack, now) : ForgeMetalLogic.readStackTemperature(blank, now);
        var step = ForgeStagePlan.current(blank, temp);
        var steps = ForgeStagePlan.stepsFor(recipe, ForgingRecipes.CLIENT);
        int idx = steps.indexOf(step);
        if (idx >= 0) {
            lines.add(Component.translatable("tooltip.mod_template.forge_blank.step", idx + 1, steps.size(),
                Component.translatable("emi.mod_template.path.step." + step.key + ".name"),
                Component.translatable("emi.mod_template.path.step." + step.key + ".do")).withStyle(ChatFormatting.GREEN));
        }
        if (com.example.mod_template.client.compat.RecipeViewer.PRESENT) {
            lines.add(Component.translatable("tooltip.mod_template.forge_blank.emi_hint",
                com.example.mod_template.client.profession.ProfessionKeybinds.FORGE_GUIDE.getTranslatedKeyMessage())
                .withStyle(ChatFormatting.YELLOW));
        }
    }
}
