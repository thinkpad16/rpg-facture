package com.example.mod_template.mining.crystal;

import com.example.mod_template.mining.MinerData;
import com.example.mod_template.mining.Mining;
import com.example.mod_template.mining.OreQuality;
import com.example.mod_template.ore.RpgOreTier;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Disguised cave ambush arachnid ({@code mod_template:crystal_spider} — «Кристальний павучок») across all 5 RPG
 * mineral tiers (Sunbrass → Draconite).
 * <p>
 * While {@link #isDisguised()}, it tucks its 8 crystal-clawed legs beneath its crystal-spired carapace and poses
 * silently as a wild cave crystal (either solo or nestled in a group of 2–3 alongside real {@link RpgCrystalBlock}s).
 * Trying to mine it, breaking a nearby crystal, or stepping too close springs the ambush!
 * <p>
 * <b>Star-Quality Combat Loot ({@code ★–★★★★}):</b> Pickaxes deal {@code 1.45×} shatter damage; defeating a spider
 * cleanly with a pickaxe &amp; Miner skill earns {@code ★★★}–{@code ★★★★} starred crystal cores &amp; raw minerals!
 */
public final class CrystalSpiderEntity extends Spider {

    private static final EntityDataAccessor<Integer> DATA_TIER =
        SynchedEntityData.defineId(CrystalSpiderEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_DISGUISED =
        SynchedEntityData.defineId(CrystalSpiderEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_DISGUISE_SIZE =
        SynchedEntityData.defineId(CrystalSpiderEntity.class, EntityDataSerializers.INT);

    private float pickaxeDamage;
    private float otherDamage;
    private int playerHitsTaken;
    private int calmTicks;
    private int delayedWakeTicks;
    @Nullable
    private Player delayedWakeTarget;

    // Smooth client-side unfurl blend (0.0 = tucked disguised crystal, 1.0 = full arachnid combat stance)
    private float unfurlAnim;
    private float unfurlAnimO;

    public CrystalSpiderEntity(EntityType<? extends Spider> type, Level level) {
        super(type, level);
        this.xpReward = 8;
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            setDropChance(slot, 0.0f);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Spider.createAttributes()
            .add(Attributes.MAX_HEALTH, 38.0)
            .add(Attributes.ATTACK_DAMAGE, 7.5)
            .add(Attributes.MOVEMENT_SPEED, 0.34)
            .add(Attributes.ARMOR, 4.0)
            .add(Attributes.ARMOR_TOUGHNESS, 1.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.10)
            .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    public static boolean checkCaveSpawnRules(EntityType<CrystalSpiderEntity> type, ServerLevelAccessor level,
                                              MobSpawnType spawnType, BlockPos pos, net.minecraft.util.RandomSource random) {
        return pos.getY() <= 56 && !level.canSeeSky(pos)
            && net.minecraft.world.entity.monster.Monster.checkMonsterSpawnRules(type, level, spawnType, pos, random);
    }

    @Override
    protected Component getTypeName() {
        return CrystalCaveMobs.tieredName("entity.mod_template.crystal_spider", getOreTier());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_TIER, 0);
        builder.define(DATA_DISGUISED, true);
        builder.define(DATA_DISGUISE_SIZE, 3);
    }

    public int getDisguiseSize() {
        return Mth.clamp(entityData.get(DATA_DISGUISE_SIZE), 1, 3);
    }

    public void setDisguiseSize(int size) {
        entityData.set(DATA_DISGUISE_SIZE, Mth.clamp(size, 1, 3));
    }

    public RpgOreTier getOreTier() {
        RpgOreTier[] vals = RpgOreTier.values();
        return vals[Mth.clamp(entityData.get(DATA_TIER), 0, vals.length - 1)];
    }

    public void setOreTier(RpgOreTier tier) {
        entityData.set(DATA_TIER, tier.ordinal());
        applyTierAttributes(tier);
    }

    public boolean isDisguised() {
        return entityData.get(DATA_DISGUISED);
    }

    public void setDisguised(boolean disguised) {
        entityData.set(DATA_DISGUISED, disguised);
    }

    public float unfurlProgress(float partialTick) {
        return Mth.lerp(partialTick, unfurlAnimO, unfurlAnim);
    }

    private void applyTierAttributes(RpgOreTier tier) {
        // Formidable RPG cave ambush predators scaling steeply from Sunbrass -> Draconite!
        double maxHp = switch (tier) {
            case SUNBRASS -> 38.0;
            case GLACITE -> 60.0;
            case VERDANTITE -> 88.0;
            case ASTRALITE -> 125.0;
            case DRACONITE -> 175.0;
        };
        double dmg = switch (tier) {
            case SUNBRASS -> 7.5;
            case GLACITE -> 11.0;
            case VERDANTITE -> 15.0;
            case ASTRALITE -> 20.0;
            case DRACONITE -> 26.5;
        };
        double speed = 0.34 + tier.ordinal() * 0.015;
        double armor = switch (tier) {
            case SUNBRASS -> 4.0;
            case GLACITE -> 7.0;
            case VERDANTITE -> 10.0;
            case ASTRALITE -> 13.0;
            case DRACONITE -> 16.0;
        };
        double toughness = switch (tier) {
            case SUNBRASS -> 1.0;
            case GLACITE -> 2.0;
            case VERDANTITE -> 3.0;
            case ASTRALITE -> 4.0;
            case DRACONITE -> 6.0;
        };
        double kbRes = 0.10 + tier.ordinal() * 0.11;

        setAttr(Attributes.MAX_HEALTH, maxHp);
        setAttr(Attributes.ATTACK_DAMAGE, dmg);
        setAttr(Attributes.MOVEMENT_SPEED, speed);
        setAttr(Attributes.ARMOR, armor);
        setAttr(Attributes.ARMOR_TOUGHNESS, toughness);
        setAttr(Attributes.KNOCKBACK_RESISTANCE, kbRes);
        setHealth((float) maxHp);
        this.xpReward = 12 + tier.ordinal() * 7;
    }

    private void setAttr(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, double val) {
        AttributeInstance inst = getAttribute(attr);
        if (inst != null) {
            inst.setBaseValue(val);
        }
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, groupData);
        if (spawnType == MobSpawnType.SPAWN_EGG) {
            setOreTier(CrystalCaveMobs.nextEggTier("spider"));
        } else if (spawnType != MobSpawnType.CHUNK_GENERATION && spawnType != MobSpawnType.STRUCTURE) {
            setOreTier(CrystalCaveMobs.tierForCaveDepth(blockPosition().getY(), level.getRandom()));
        } else {
            applyTierAttributes(getOreTier());
        }
        // Natural patrolling cave spiders split ~55% ambush disguise / ~45% active stalker; cluster spiders always disguise 1:1
        boolean disguised = spawnType != MobSpawnType.NATURAL || level.getRandom().nextFloat() < 0.55f;
        setDisguised(disguised);
        setDisguiseSize(1 + level.getRandom().nextInt(3));
        return data;
    }

    public static RpgOreTier tierForDepth(int y) {
        return CrystalCaveMobs.tierForDepth(y);
    }

    /** Springs out of crystal disguise into combat and alerts any sibling spiders hiding within 6 blocks! */
    public void wakeUp(@Nullable Player target) {
        if (!isDisguised()) {
            if (target != null && !target.isCreative() && !target.isSpectator() && getTarget() == null) {
                setTarget(target);
            }
            return;
        }
        setDisguised(false);
        calmTicks = 0;
        delayedWakeTicks = 0;
        if (target != null && !target.isCreative() && !target.isSpectator()) {
            setTarget(target);
        }
        if (level() instanceof ServerLevel sl) {
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 0.85f, 1.35f);
            sl.playSound(null, blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 0.75f, 1.45f);
            int rgb = RpgCrystalBlock.tierColorRgb(getOreTier());
            Vector3f c = new Vector3f(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
            sl.sendParticles(new DustParticleOptions(c, 1.05f), getX(), getY() + 0.45, getZ(), 14, 0.3, 0.25, 0.3, 0.04);

            // Pack ambush: alert nearby disguised crystal spiders with a tiny creepy staggered delay (6..14 ticks)
            AABB packBox = getBoundingBox().inflate(6.0);
            for (CrystalSpiderEntity ally : sl.getEntitiesOfClass(CrystalSpiderEntity.class, packBox)) {
                if (ally != this && ally.isDisguised() && ally.delayedWakeTicks <= 0) {
                    ally.delayedWakeTicks = 6 + sl.random.nextInt(9);
                    ally.delayedWakeTarget = target;
                }
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            unfurlAnimO = unfurlAnim;
            float target = isDisguised() ? 0.0f : 1.0f;
            unfurlAnim = Mth.approach(unfurlAnim, target, 0.16f);
            // Very subtle tell for observant miners: occasional faint crystal dust glint while disguised
            if (isDisguised() && random.nextInt(85) == 0) {
                int rgb = RpgCrystalBlock.tierColorRgb(getOreTier());
                Vector3f c = new Vector3f(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
                level().addParticle(new DustParticleOptions(c, 0.55f),
                    getX() + (random.nextDouble() - 0.5) * 0.45, getY() + 0.5, getZ() + (random.nextDouble() - 0.5) * 0.45,
                    0, 0.02, 0);
            }
            return;
        }

        if (isDisguised()) {
            // Snap cleanly to voxel block center & stay motionless so the 1:1 crystal disguise is indistinguishable!
            setTarget(null);
            getNavigation().stop();
            Vec3 vel = getDeltaMovement();
            setDeltaMovement(0.0, Math.min(0.0, vel.y), 0.0);
            double cx = Math.floor(getX()) + 0.5;
            double cz = Math.floor(getZ()) + 0.5;
            if (Math.abs(getX() - cx) > 0.02 || Math.abs(getZ() - cz) > 0.02) {
                setPos(cx, getY(), cz);
            }

            if (delayedWakeTicks > 0) {
                if (--delayedWakeTicks == 0) {
                    wakeUp(delayedWakeTarget);
                    delayedWakeTarget = null;
                    return;
                }
            }
            if (tickCount % 5 == 0) {
                Player near = level().getNearestPlayer(this, 2.8);
                if (near != null && !near.isCreative() && !near.isSpectator()) {
                    double triggerDist = near.isShiftKeyDown() ? 1.55 : 2.65;
                    if (distanceToSqr(near) <= triggerDist * triggerDist) {
                        wakeUp(near);
                    }
                }
            }
        } else {
            // Re-disguise cleanly if no valid player stays nearby for 10 seconds
            Player near = level().getNearestPlayer(this, 14.0);
            boolean activeThreat = near != null && !near.isCreative() && !near.isSpectator();
            if (!activeThreat && getTarget() == null) {
                if (++calmTicks >= 200) {
                    setDisguised(true);
                    calmTicks = 0;
                    pickaxeDamage = 0f;
                    otherDamage = 0f;
                    playerHitsTaken = 0;
                }
            } else {
                calmTicks = 0;
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        // Trying to chisel/interact with a disguised Crystal Spider immediately springs the ambush!
        if (isDisguised()) {
            if (!level().isClientSide) {
                wakeUp(player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (isDisguised()) {
            wakeUp(attacker instanceof Player p ? p : null);
        }
        boolean withPick = attacker instanceof Player p && p.getMainHandItem().is(ItemTags.PICKAXES);
        float effective = withPick ? amount * 1.45f : amount;
        boolean ok = super.hurt(source, effective);
        if (ok && !level().isClientSide) {
            if (withPick) {
                pickaxeDamage += effective;
                if (level() instanceof ServerLevel sl) {
                    sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.HOSTILE, 0.7f, 1.3f);
                    sl.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.45, getZ(), 6, 0.25, 0.25, 0.25, 0.08);
                }
            } else {
                otherDamage += effective;
            }
        }
        return ok;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            if (target instanceof Player) {
                playerHitsTaken++;
            }
            if (target instanceof net.minecraft.world.entity.LivingEntity living) {
                switch (getOreTier()) {
                    case SUNBRASS -> living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN, 60, 0));
                    case GLACITE -> living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 75, 1));
                    case VERDANTITE -> living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.POISON, 85, 1));
                    case ASTRALITE -> {
                        living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.DARKNESS, 65, 0));
                        living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.WEAKNESS, 85, 1));
                    }
                    case DRACONITE -> {
                        living.igniteForSeconds(4.5f);
                        living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.WITHER, 60, 0));
                    }
                }
            }
        }
        return hit;
    }

    @Override
    public boolean shouldDropLoot() {
        return false;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        // Cave ambush monsters drop zero items (ore & gem cores come strictly from mining veins & wild crystals!)
    }

    @Override
    public boolean isPushable() {
        return !isDisguised();
    }

    @Override
    protected void doPush(Entity entity) {
        if (!isDisguised()) {
            super.doPush(entity);
        }
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return isDisguised() ? null : SoundEvents.AMETHYST_BLOCK_CHIME;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_CLUSTER_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.AMETHYST_CLUSTER_BREAK;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        // Disguised cave ambush spiders stay persisted until discovered & defeated (despawn only if very far away when awake)
        return !isDisguised() && distanceToClosestPlayer > 96.0 * 96.0;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Tier", getOreTier().ordinal());
        tag.putBoolean("Disguised", isDisguised());
        tag.putInt("DisguiseSize", getDisguiseSize());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Tier")) {
            RpgOreTier[] vals = RpgOreTier.values();
            setOreTier(vals[Mth.clamp(tag.getInt("Tier"), 0, vals.length - 1)]);
        }
        if (tag.contains("Disguised")) {
            setDisguised(tag.getBoolean("Disguised"));
        }
        if (tag.contains("DisguiseSize")) {
            setDisguiseSize(tag.getInt("DisguiseSize"));
        }
    }
}
