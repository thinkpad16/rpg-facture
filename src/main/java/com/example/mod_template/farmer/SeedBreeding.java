package com.example.mod_template.farmer;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.ModTemplate;
import com.example.mod_template.net.SeedPreview;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.unlock.Unlocks;
import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

public final class SeedBreeding {
    private SeedBreeding() {}
    private static final String KEY = "mod_template_genome";
    private static final Codec<Map<Integer,String>> CODEC = Codec.unboundedMap(Codec.STRING, Codec.STRING)
        .xmap(raw -> {
            Map<Integer,String> map = new HashMap<>();
            raw.forEach((k,v) -> {
                try { if (SeedGenome.decode(v).isPresent()) map.put(Integer.parseInt(k), v); }
                catch (NumberFormatException ignored) {}
            });
            return Map.copyOf(map);
        }, map -> {
            Map<String,String> raw = new HashMap<>();
            map.forEach((k,v) -> raw.put(k.toString(), v));
            return raw;
        });
    private static final AttachmentType<Map<Integer,String>> PLANTS = AttachmentRegistry.create(
        ModTemplate.id("bred_plants"), b -> b.persistent(CODEC).syncWith(ByteBufCodecs.fromCodec(CODEC), AttachmentSyncPredicate.all()));

    public static void init() {
        PayloadTypeRegistry.playS2C().register(SeedPreview.TYPE, SeedPreview.CODEC);
        PayloadTypeRegistry.playC2S().register(SeedPreview.Confirm.TYPE, SeedPreview.Confirm.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SeedPreview.Confirm.TYPE, (request, ctx) ->
            confirm(ctx.player(), request.ticket(), request.upgrade()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PENDING.remove(handler.player));
        SeedRegistry.init();
        SeedStorage.init();
    }

    private static int key(BlockPos p) {
        return (p.getY() << 8) | ((p.getX() & 15) << 4) | (p.getZ() & 15);
    }
    public static Map<Integer,String> entries(LevelChunk chunk) {
        return chunk.getAttachedOrElse(PLANTS, Map.of());
    }
    public static SeedGenome at(Level world, BlockPos p) {
        if (!world.hasChunkAt(p)) return null;
        String raw = entries(world.getChunkAt(p)).get(key(p));
        return raw == null ? null : SeedGenome.decode(raw).orElse(null);
    }
    static void store(ServerLevel world, BlockPos p, SeedGenome g) {
        LevelChunk chunk = world.getChunkAt(p);
        var old = entries(chunk);
        String value = g == null ? null : g.encode();
        if (Objects.equals(value,old.get(key(p)))) return;
        var copy = new HashMap<>(old);
        if (g == null) copy.remove(key(p)); else copy.put(key(p), value);
        if (copy.isEmpty()) chunk.removeAttached(PLANTS); else chunk.setAttached(PLANTS, Map.copyOf(copy));
        chunk.setUnsaved(true);
    }
    public static SeedGenome read(ItemStack stack) {
        CustomData tag = stack.get(DataComponents.CUSTOM_DATA);
        if (stack.isEmpty() || tag == null || !tag.contains(KEY)) return null;
        return SeedGenome.decode(tag.copyTag().getString(KEY)).filter(g ->
            BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(g.seed())).orElse(null);
    }
    static void write(ItemStack stack, SeedGenome g) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(KEY, g.encode()));
    }
    public static Component text(String key, Object... args) {
        return Component.translatable("breeding.mod_template." + key, args);
    }
    public static boolean hasNeighbour(Level world, BlockPos pos, SeedGenome g) {
        var host = GraftCrops.crop(g.crops().getFirst());
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(side);
            if (!world.hasChunkAt(next)) continue;
            var state = world.getBlockState(next);
            var other = CropCatalog.identify(state);
            if (other != null && host != null && other.block() != host.block() && CropCatalog.isRipe(state)) return true;
        }
        return false;
    }

    /** The server and field overlay must agree before the farmer commits to a harvest. */
    public static String careProblem(SeedGenome g, int fertility, boolean forced, boolean neighbour) {
        if (forced) return "failed";
        if (fertility == 0) return "dry";
        if ((g.rareTrial() || g.has(SeedGenome.SOIL)) && fertility != 3) return "rich";
        if (g.has(SeedGenome.NEIGHBOUR) && !neighbour) return "noNeighbour";
        return null;
    }

    public static Component fruits(SeedGenome g) {
        var line = Component.empty();
        for (int i = 0; i < g.crops().size(); i++) {
            if (i > 0) line.append(" + ");
            line.append(GraftCrops.fruit(g.crops().get(i)).getHoverName());
        }
        return line;
    }
    public static void describe(SeedGenome g, List<Component> lines) {
        lines.add(fruits(g).copy().withStyle(ChatFormatting.GREEN));
        lines.add(text("status", g.level(), g.generation(), g.target()).copy().withStyle(ChatFormatting.GOLD));
        if (!g.stable()) lines.add(text("left", g.target() - g.generation()).copy().withStyle(ChatFormatting.YELLOW));
        for (int bit = 1; bit <= 32; bit *= 2) {
            if (g.has(bit)) lines.add(text("gene." + bit).copy().withStyle(ChatFormatting.AQUA));
        }
        lines.add(text(g.stable() ? "stable" : "care").copy().withStyle(ChatFormatting.GRAY));
        if (!g.stable() && g.has(8)) lines.add(text("near").copy().withStyle(ChatFormatting.YELLOW));
        if (!g.stable() && g.targetGrade() > 0) lines.add(text("target", "★".repeat(g.targetGrade())).copy().withStyle(ChatFormatting.GOLD));
        if (!g.stable() && (g.has(32) || g.rareTrial())) lines.add(text("rich").copy().withStyle(ChatFormatting.YELLOW));
    }
    private record Preview(int ticket, ResourceKey<Level> world, BlockPos pos, SeedSelection.Variety choice,
                           ItemStack main, ItemStack donor, SeedGenome standard, SeedGenome upgrade,
                           int stars, int cost, long expires) {}
    private static final Map<ServerPlayer,Preview> PENDING = new WeakHashMap<>();
    private static int sequence;

    static int ticket(ServerPlayer p) {
        Preview preview = PENDING.get(p);
        return preview == null ? 0 : preview.ticket;
    }

    static boolean confirm(ServerPlayer p, int ticket, boolean upgrade) {
        Preview plan = PENDING.get(p);
        if (plan == null || plan.ticket != ticket) return false;
        PENDING.remove(p);
        ServerLevel world = p.serverLevel();
        var main = p.getMainHandItem();
        var donor = p.getOffhandItem();
        var result = upgrade ? plan.upgrade : plan.standard;
        if (result == null || !p.isAlive() || p.isSpectator() || !p.mayBuild()
                || world.dimension() != plan.world || world.getGameTime() > plan.expires
                || !world.isLoaded(plan.pos) || !p.canInteractWithBlock(plan.pos, 0) || !Claims.mayChange(p, plan.pos)
                || !world.getBlockState(plan.pos).is(SeedSelection.TABLE)
                || SeedSelectionTableBlock.variety(world.getBlockState(plan.pos)) != plan.choice
                || !ItemStack.matches(main,plan.main) || !ItemStack.matches(donor,plan.donor)
                || !allowed(p,result) || !canKeep(p, main) || !canKeep(p, donor)) {
            warn(p,"expired");
            return false;
        }
        ItemStack out = main.copyWithCount(1);
        CropQuality.writeToStack(out,CropQuality.NONE);
        attach(out,result,plan.stars);
        if (!p.isCreative()) {
            main.shrink(plan.cost);
            if (!donor.isEmpty()) donor.shrink(1);
        }
        if (main.isEmpty()) p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,out);
        else p.getInventory().placeItemBackInInventory(out);
        world.playSound(null, plan.pos, SoundEvents.COMPOSTER_READY, SoundSource.BLOCKS, 0.8f, 1.1f);
        p.displayClientMessage(text("created"),true);
        return true;
    }

    public static boolean canKeep(ServerPlayer p, ItemStack stack) {
        SeedGenome g = read(stack);
        return g == null || allowed(p,g) && Unlocks.effectiveLevel(p,Profession.FARMER) >= SeedGenome.gradeLevel(SeedSelection.quality(stack));
    }

    private static void warn(ServerPlayer p, String k, Object... args) {
        PENDING.remove(p);
        p.displayClientMessage(text(k, args).copy().withStyle(ChatFormatting.YELLOW), true);
    }
    static boolean table(ServerPlayer p, BlockPos pos, ItemStack main, SeedSelection.Variety choice) {
        String id = GraftCrops.id(main);
        SeedGenome parent = read(main);
        if (id.isEmpty() && parent == null) return false;
        ItemStack donor = p.getOffhandItem();
        int level = Unlocks.effectiveLevel(p, Profession.FARMER);
        if (!p.mayBuild() || !SeedSelection.plantable(main) || id.isEmpty() || !FarmerRules.isFarmer(p) || !GraftCrops.canPlant(p,id)) {
            warn(p,"locked"); return true;
        }
        PENDING.remove(p);
        int stars = Math.max(1,SeedSelection.quality(main));
        int cost = parent == null ? 3 : 1;
        SeedGenome child = null;
        SeedGenome upgrade = null;
        if (parent == null) {
            if (!donor.isEmpty() || main.getCount() < cost) { warn(p,"start"); return true; }
            if (level < SeedGenome.gradeLevel(stars)) { warn(p,"level",SeedGenome.gradeLevel(stars)); return true; }
            child = new SeedGenome(BuiltInRegistries.ITEM.getKey(main.getItem()).toString(), List.of(id),
                1 << (choice.ordinal() - 1), 0);
        } else {
            if (!parent.stable()) { warn(p,"care"); return true; }
            if (!canKeep(p,main) || !canKeep(p,donor)) { warn(p,"locked"); return true; }
            String other = GraftCrops.id(donor);
            SeedGenome source = read(donor);
            if (source == null && !other.isEmpty() && !id.equals(other)) {
                if (parent.crops().size() >= 4 || parent.crops().stream().anyMatch(a -> !GraftCrops.compatible(a,other))) {
                    warn(p,"pair"); return true;
                }
                child = parent.graft(other);
            } else {
                if (parent.canCrossForGrade(source,stars,SeedSelection.quality(donor))) upgrade = parent.upgrade(stars + 1);
                int bit = 0;
                if (donor.is(Items.FLOWERING_AZALEA)) bit = SeedGenome.NEIGHBOUR;
                else if (donor.is(FarmerContent.HUMUS)) bit = SeedGenome.SOIL;
                else if (source != null && id.equals(other) && source.stable() && source.crops().size() == 1
                        && Integer.bitCount(source.traits()) == 1) bit = source.traits();
                if (bit != 0 && !parent.has(bit) && Integer.bitCount(parent.traits()) < 4)
                    child = new SeedGenome(parent.seed(),parent.crops(),parent.traits() | bit,0);
                if (child == null && upgrade == null) { warn(p,bit == 0 ? "donor" : "full"); return true; }
            }
        }
        int needed = Math.min(child == null ? Integer.MAX_VALUE : child.level(),upgrade == null ? Integer.MAX_VALUE : upgrade.level());
        if (level < needed) { warn(p,"level",needed); return true; }
        if (child != null && child.level() > level) child = null;
        if (upgrade != null && upgrade.level() > level) upgrade = null;
        if (child != null && !allowed(p,child)) { warn(p,"locked"); return true; }
        var preview = new Preview(++sequence,p.serverLevel().dimension(),pos.immutable(),choice,main.copy(),donor.copy(),
                child,upgrade,stars,cost,p.serverLevel().getGameTime()+1200);
        PENDING.put(p,preview);
        if (ServerPlayNetworking.canSend(p,SeedPreview.TYPE)) {
            ServerPlayNetworking.send(p,new SeedPreview(preview.ticket,child == null ? "" : child.encode(),
                stars,cost,upgrade == null ? "" : upgrade.encode()));
        }
        return true;
    }

    public static void attach(ItemStack seed, SeedGenome g, int stars) {
        SeedSelection.select(seed,SeedSelection.Variety.values()[Integer.numberOfTrailingZeros(g.traits())+1],stars);
        write(seed,g);
    }
    static boolean allowed(ServerPlayer player, SeedGenome g) {
        return !g.singleUse() && !FarmerRules.isFakePlayer(player) && FarmerRules.isFarmer(player)
            && Unlocks.effectiveLevel(player,Profession.FARMER) >= g.level()
            && g.crops().stream().allMatch(id -> GraftCrops.canPlant(player,id));
    }
}
