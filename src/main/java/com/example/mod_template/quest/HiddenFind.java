package com.example.mod_template.quest;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A hidden thing out of one player's quest. The server tells nobody else of it, so nobody else sees it or can take it. */
public class HiddenFind extends Entity {

    private static final EntityDataAccessor<ItemStack> SHOWN = SynchedEntityData.defineId(HiddenFind.class, EntityDataSerializers.ITEM_STACK);

    private UUID owner;
    private String quest = "";
    private int task;

    public HiddenFind(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    void of(UUID owner, String quest, int task, ItemStack shown) {
        this.owner = owner;
        this.quest = quest;
        this.task = task;
        entityData.set(SHOWN, shown);
    }

    public ItemStack shown() {
        return entityData.get(SHOWN);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SHOWN, ItemStack.EMPTY);
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return player.getUUID().equals(owner);
    }

    @Override
    public void tick() {
        baseTick();
        if (!level().isClientSide && owner == null) {
            discard();
        }
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        take(attacker); // a hit opens it as well as a click
        return true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        take(player);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void take(Entity who) {
        if (who instanceof ServerPlayer p && p.getUUID().equals(owner) && !isRemoved()) {
            discard();
            QuestService.found(p, quest, task);
        }
    }

    @Override
    public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
