package com.example.mod_template.farmer;

import com.example.mod_template.compat.Claims;
import com.example.mod_template.ModTemplate;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionService;
import com.mojang.serialization.Codec;
import java.util.Comparator;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;

/** Voluntary care uses each animal's own food rules. No scanning or ticking outside player interactions. */
public final class HerdCare {
    private static final AttachmentType<Long> FED_UNTIL = timer("fed_until");
    private static final AttachmentType<Long> PRODUCT_READY = timer("product_ready");
    private static final AttachmentType<Integer> FEED = AttachmentRegistry.create(
        ModTemplate.id("feed_quality"), builder -> builder.persistent(Codec.INT));

    private HerdCare() {}

    static void init() {}

    private static AttachmentType<Long> timer(String name) {
        return AttachmentRegistry.create(ModTemplate.id(name), builder -> builder.persistent(Codec.LONG));
    }

    static int care(Animal animal) {
        return remaining(animal) > 0 ? animal.getAttachedOrElse(FEED, 0) : 0;
    }

    private static long remaining(Animal animal) {
        return Math.max(0, animal.getAttachedOrElse(FED_UNTIL, 0L) - animal.level().getGameTime());
    }

    static boolean ready(Animal animal) {
        return animal.level().getGameTime() >= animal.getAttachedOrElse(PRODUCT_READY, 0L);
    }

    static void collected(Animal animal) {
        // Unlimited milk and stew stay available, but one animal earns quality and XP only once a minute.
        animal.setAttached(PRODUCT_READY, animal.level().getGameTime() + 1200L);
    }

    private static boolean allowed(ServerPlayer farmer, Animal animal) {
        return animal.isAlive() && (!(animal instanceof OwnableEntity pet) || pet.getOwnerUUID() == null
            || farmer.getUUID().equals(pet.getOwnerUUID()));
    }

    public static boolean interact(ServerPlayer farmer, Animal target, InteractionHand hand) {
        if (!farmer.isShiftKeyDown() || hand != InteractionHand.MAIN_HAND || !FarmerRules.isFarmer(farmer)
            || farmer.isSpectator() || FarmerRules.isFakePlayer(farmer) || !allowed(farmer, target)) {
            return false;
        }
        ItemStack feed = farmer.getItemInHand(hand);
        if (feed.isEmpty() && farmer.getOffhandItem().isEmpty()) {
            if (target instanceof OwnableEntity) {
                return false; // preserve horse inventories and pet commands
            }
            farmer.displayClientMessage(Component.translatable("ranch.mod_template.inspect",
                target.getDisplayName(), Component.translatable("ranch.mod_template.blood." + Pedigree.of(target)),
                describe(target), Math.max(0, (target.getAttachedOrElse(PRODUCT_READY, 0L)
                    - target.level().getGameTime() + 19) / 20)), true);
            return true;
        }
        if (!feed.isEmpty() && target.isFood(feed) && SeedBreeding.read(feed) != null) {
            farmer.displayClientMessage(Component.translatable("ranch.mod_template.seed"), true);
            return true;
        }
        if (feed.isEmpty() || !target.isFood(feed) || feed.isDamageableItem() || feed.getItem().hasCraftingRemainingItem()) {
            return false;
        }
        boolean drover = ProfessionService.get(farmer).get(Profession.FARMER).rank("drover") > 0;
        int radius = drover ? 8 : 5;
        int better = CropQuality.readFromStack(feed).level() + 1; // better feed takes the place of a poorer one
        var nearby = farmer.serverLevel().getEntitiesOfClass(Animal.class, farmer.getBoundingBox().inflate(radius),
            a -> a.getType() == target.getType() && allowed(farmer, a) && (remaining(a) == 0 || care(a) < better)
                && a.distanceToSqr(farmer) <= radius * radius && a.isFood(feed) && farmer.hasLineOfSight(a) && Claims.mayTouch(farmer, a));
        nearby.sort(Comparator.comparingDouble(a -> a.distanceToSqr(target)));
        int count = 0;
        Animal lastFed = null;
        for (Animal animal : nearby) {
            if (feed.isEmpty() || count >= (drover ? 16 : 8)) {
                break;
            }
            fed(farmer, animal, feed);
            lastFed = animal;
            feed.consume(1, farmer);
            count++;
        }
        if (count > 0) {
            farmer.serverLevel().playSound(null, target.blockPosition(), SoundEvents.GENERIC_EAT,
                SoundSource.NEUTRAL, 0.6f, 1.1f);
        }
        farmer.displayClientMessage(lastFed == null ? Component.translatable("ranch.mod_template.full", describe(target)) :
            Component.translatable("ranch.mod_template.fed", count, describe(lastFed)), true);
        return true;
    }

    private static Component describe(Animal animal) {
        int amount = care(animal);
        if (amount == 1) return Component.translatable("ranch.mod_template.plain", (remaining(animal) + 1199) / 1200);
        return amount == 0 ? Component.translatable("ranch.mod_template.hungry")
            : Component.translatable("ranch.mod_template.food", (remaining(animal) + 1199) / 1200,
                "★".repeat(Math.max(0, Math.min(4, amount - 1))));
    }

    public static void fed(ServerPlayer farmer, Animal animal, ItemStack feed) {
        if (!allowed(farmer, animal) || FarmerRules.isFakePlayer(farmer) || !FarmerRules.isFarmer(farmer)
            || care(animal) > CropQuality.readFromStack(feed).level()) {
            return;
        }
        int quality = CropQuality.readFromStack(feed).level();
        animal.setAttached(FED_UNTIL, animal.level().getGameTime() + 24_000L);
        animal.setAttached(FEED, quality + 1);
        if (animal.getHealth() < animal.getMaxHealth()) {
            animal.heal(1 + quality);
        }
        farmer.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, animal.getX(), animal.getY(0.9),
            animal.getZ(), 4, 0.2, 0.12, 0.2, 0.0);
    }
}
