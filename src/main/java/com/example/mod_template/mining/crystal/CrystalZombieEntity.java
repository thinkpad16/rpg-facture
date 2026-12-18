package com.example.mod_template.mining.crystal;

import com.example.mod_template.ore.RpgOreTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jetbrains.annotations.Nullable;

/**
 * Minecraft-faithful crystalline cave zombie ({@code mod_template:crystal_zombie} — «Кристальний зомбі») encrusted
 * with the exact RPG ore tier (Sunbrass → Draconite). Spawns naturally in deep caves AND marches toward noisy
 * ore-vein miss-clicks from 9–16 blocks away! Stronger ore tiers yield tougher zombies and richer {@code ★–★★★★} drops.
 */
public final class CrystalZombieEntity extends Zombie {

    private static final EntityDataAccessor<Integer> DATA_TIER =
        SynchedEntityData.defineId(CrystalZombieEntity.class, EntityDataSerializers.INT);

    private boolean noiseSpawned;
    private float pickaxeDamage;
    private float otherDamage;
    private int playerHitsTaken;

    public CrystalZombieEntity(EntityType<? extends Zombie> type, Level level) {
        super(type, level);
        this.xpReward = 10;
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            setDropChance(slot, 0.0f);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Zombie.createAttributes()
            .add(Attributes.MAX_HEALTH, 40.0)
            .add(Attributes.ATTACK_DAMAGE, 7.0)
            .add(Attributes.MOVEMENT_SPEED, 0.25)
            .add(Attributes.ARMOR, 5.0)
            .add(Attributes.ARMOR_TOUGHNESS, 1.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.20)
            .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    public static boolean checkCaveSpawnRules(EntityType<CrystalZombieEntity> type, ServerLevelAccessor level,
                                              MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        return pos.getY() <= 56 && !level.canSeeSky(pos)
            && Monster.checkMonsterSpawnRules(type, level, spawnType, pos, random);
    }

    @Override
    protected net.minecraft.network.chat.Component getTypeName() {
        return CrystalCaveMobs.tieredName("entity.mod_template.crystal_zombie", getOreTier());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_TIER, 0);
    }

    public RpgOreTier getOreTier() {
        RpgOreTier[] vals = RpgOreTier.values();
        return vals[Mth.clamp(entityData.get(DATA_TIER), 0, vals.length - 1)];
    }

    public void setOreTier(RpgOreTier tier) {
        entityData.set(DATA_TIER, tier.ordinal());
        applyTierAttributes(tier);
    }

    public boolean isNoiseSpawned() {
        return noiseSpawned;
    }

    public void setNoiseSpawned(boolean noiseSpawned) {
        this.noiseSpawned = noiseSpawned;
    }

    private void applyTierAttributes(RpgOreTier tier) {
        double maxHp = switch (tier) {
            case SUNBRASS -> 40.0;
            case GLACITE -> 65.0;
            case VERDANTITE -> 95.0;
            case ASTRALITE -> 140.0;
            case DRACONITE -> 200.0;
        };
        double dmg = switch (tier) {
            case SUNBRASS -> 7.0;
            case GLACITE -> 10.5;
            case VERDANTITE -> 14.5;
            case ASTRALITE -> 19.5;
            case DRACONITE -> 26.0;
        };
        double armor = switch (tier) {
            case SUNBRASS -> 5.0;
            case GLACITE -> 8.0;
            case VERDANTITE -> 11.0;
            case ASTRALITE -> 15.0;
            case DRACONITE -> 19.0;
        };
        double toughness = switch (tier) {
            case SUNBRASS -> 1.0;
            case GLACITE -> 2.0;
            case VERDANTITE -> 3.0;
            case ASTRALITE -> 5.0;
            case DRACONITE -> 7.0;
        };
        double speed = 0.25 + tier.ordinal() * 0.015;
        double kbRes = 0.20 + tier.ordinal() * 0.13;

        setAttr(Attributes.MAX_HEALTH, maxHp);
        setAttr(Attributes.ATTACK_DAMAGE, dmg);
        setAttr(Attributes.ARMOR, armor);
        setAttr(Attributes.ARMOR_TOUGHNESS, toughness);
        setAttr(Attributes.MOVEMENT_SPEED, speed);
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
        setBaby(false); // adult ore-encrusted silhouette so crystal armor reads clearly
        if (spawnType == MobSpawnType.SPAWN_EGG) {
            setOreTier(CrystalCaveMobs.nextEggTier("zombie"));
        } else if (spawnType != MobSpawnType.EVENT) {
            setOreTier(CrystalCaveMobs.tierForCaveDepth(blockPosition().getY(), level.getRandom()));
        } else {
            applyTierAttributes(getOreTier());
        }
        return data;
    }

    @Override
    protected boolean isSunSensitive() {
        return getY() >= 56.0;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        boolean withPick = attacker instanceof Player p && p.getMainHandItem().is(ItemTags.PICKAXES);
        float effective = withPick ? amount * 1.35f : amount;
        boolean ok = super.hurt(source, effective);
        if (ok && !level().isClientSide) {
            if (withPick) {
                pickaxeDamage += effective;
                if (level() instanceof ServerLevel sl) {
                    sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.HOSTILE, 0.65f, 1.25f);
                    sl.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.1, getZ(), 5, 0.25, 0.35, 0.25, 0.08);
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
            if (target instanceof LivingEntity living) {
                switch (getOreTier()) {
                    case SUNBRASS -> living.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 0));
                    case GLACITE -> living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 75, 1));
                    case VERDANTITE -> living.addEffect(new MobEffectInstance(MobEffects.POISON, 85, 1));
                    case ASTRALITE -> {
                        living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 85, 1));
                        living.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                    }
                    case DRACONITE -> {
                        living.igniteForSeconds(4.5f);
                        living.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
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
        // Crystalline cave monsters drop zero items (ores & cores come strictly from mining veins & crystals!)
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ZOMBIE_AMBIENT;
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
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Tier", getOreTier().ordinal());
        tag.putBoolean("NoiseSpawned", noiseSpawned);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Tier")) {
            RpgOreTier[] vals = RpgOreTier.values();
            setOreTier(vals[Mth.clamp(tag.getInt("Tier"), 0, vals.length - 1)]);
        }
        noiseSpawned = tag.getBoolean("NoiseSpawned");
    }
}
