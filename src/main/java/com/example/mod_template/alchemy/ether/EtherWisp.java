package com.example.mod_template.alchemy.ether;

import com.example.mod_template.alchemy.Alchemy;
import com.example.mod_template.alchemy.formula.Atlas;
import com.example.mod_template.alchemy.formula.Secrets;
import com.example.mod_template.profession.Deed;
import com.example.mod_template.profession.Profession;
import com.example.mod_template.profession.ProfessionXp;
import com.example.mod_template.royal.MastersConfig;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A wisp of ether. It drifts about the place it came out at, shies away from those who run at it, and wriggles while a
 * lamp draws it: kept in the eye it fills a bottle as good as itself, let slip it gives a worse one. An elder wisp knows
 * something of the secret formulas and says it when it is spent; then it leads the alchemist on, from place to place, and
 * where it stops the ether wells up out of the ground.
 */
public final class EtherWisp extends Entity {

    private static final EntityDataAccessor<Integer> ETHER = SynchedEntityData.defineId(EtherWisp.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> GRADE = SynchedEntityData.defineId(EtherWisp.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HOLDER = SynchedEntityData.defineId(EtherWisp.class, EntityDataSerializers.INT);
    /** How full the bottle is that is being filled, 0..100, and how many are left in the wisp. */
    private static final EntityDataAccessor<Integer> FILL = SynchedEntityData.defineId(EtherWisp.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LEFT = SynchedEntityData.defineId(EtherWisp.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ELDER = SynchedEntityData.defineId(EtherWisp.class, EntityDataSerializers.BOOLEAN);
    /** 0: it can be drawn; {@link #LEADS}: spent, it shows the way; {@link #SPRING}: it has become a spring. */
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(EtherWisp.class, EntityDataSerializers.INT);
    private static final int LEADS = 1;
    private static final int SPRING = 2;

    /** One bottle takes so long to fill. */
    public static final int BOTTLE_TICKS = 34;
    private static final int LIFE = 4 * 60 * 20;
    private static final int SHY = 4;
    /** So many ticks the thread stands without the eye on the wisp, and for one who knows its ether. */
    private static final int HOLDS = 14;
    private static final int HOLDS_FIRM = 28;
    /** An elder leads so many times on, and waits so long each time. */
    static final int LEGS = 3;
    private static final int WAITS = 90 * 20;
    /** So near one comes up before it goes on. */
    private static final double FOLLOWED = 7;
    /** How long a spring flows, and how soon it may dry up when nothing is left at it. */
    private static final int FLOWS = 2 * 60 * 20;
    private static final int DRY = 12 * 20;

    private Vec3 home = Vec3.ZERO;
    private Vec3 aim = Vec3.ZERO;
    private int turn;
    private int steady;
    private int lost;
    private int slipping;
    private int lastDrawn = -100;
    private int shied;
    private int rest;
    /** At a spring nothing frightens a wisp. */
    private boolean calm;
    /** Whom an elder leads, where to on the ground, which way, how many times more, and how long it has been waiting. */
    @Nullable
    private UUID guest;
    private Vec3 ground = Vec3.ZERO;
    private double way;
    private int legs;
    private int waited;
    /** On the client: when it became what it is now. */
    private int since;
    /** A step to go on the client between two words from the server. */
    private int steps;
    private Vec3 next = Vec3.ZERO;

    public EtherWisp(EntityType<? extends EtherWisp> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true; // a spring is wider than its heart
        setNoGravity(true);
    }

    /** How a wisp of each ether moves: how fast, how far to a side it breaks out, how often it turns, whether it blinks. */
    private record Temper(double speed, double swing, int turns, boolean blinks) {
    }

    private Temper temper() {
        return switch (ether()) {
            case WATER -> new Temper(0.075, 1.5, 26, false);
            case LIFE -> new Temper(0.07, 1.2, 28, false);
            case EARTH -> new Temper(0.06, 1.1, 30, false);
            case AIR -> new Temper(0.13, 2.2, 24, false);
            case FROST -> new Temper(0.08, 1.3, 22, false);
            case FIRE -> new Temper(0.14, 1.7, 16, false);
            case ARCANE -> new Temper(0.1, 1.6, 30, true);
            case STORM -> new Temper(0.2, 2.2, 14, false);
            case SOUL -> new Temper(0.1, 1.9, 24, true);
        };
    }

    void of(Ether ether, int grade, boolean elder) {
        home = position();
        aim = home;
        entityData.set(ETHER, ether.ordinal());
        entityData.set(GRADE, grade);
        entityData.set(LEFT, elder ? 3 : 2);
        entityData.set(ELDER, elder);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ETHER, 0);
        builder.define(GRADE, 1);
        builder.define(HOLDER, -1);
        builder.define(FILL, 0);
        builder.define(LEFT, 2);
        builder.define(ELDER, false);
        builder.define(STATE, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STATE.equals(key)) {
            since = tickCount;
        }
    }

    public Ether ether() {
        return Ether.of(entityData.get(ETHER));
    }

    public int grade() {
        return entityData.get(GRADE);
    }

    public boolean elder() {
        return entityData.get(ELDER);
    }

    /** Whether there is ether in it to be drawn. */
    public boolean free() {
        return entityData.get(STATE) == 0;
    }

    /** Whether it is an elder that shows the way. */
    public boolean leads() {
        return entityData.get(STATE) == LEADS;
    }

    /** Whether it is a spring now. */
    public boolean spring() {
        return entityData.get(STATE) == SPRING;
    }

    /** On the client: for how many ticks it has been what it is. */
    public float been(float partial) {
        return tickCount - since + partial;
    }

    public int left() {
        return entityData.get(LEFT);
    }

    /** How full the bottle at its thread is, 0..1. */
    public float fill() {
        return entityData.get(FILL) / 100f;
    }

    public int holder() {
        return entityData.get(HOLDER);
    }

    public boolean heldBy(Entity who) {
        return holder() == who.getId();
    }

    public Vec3 heart() {
        return position().add(0, getBbHeight() / 2, 0);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        next = new Vec3(x, y, z);
        this.steps = Math.max(1, steps);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (steps > 0) {
                setPos(position().add(next.subtract(position()).scale(1.0 / steps--)));
            }
            return;
        }
        ServerLevel level = (ServerLevel) level();
        if (leads()) {
            lead(level);
            return;
        }
        if (spring()) {
            flow(level);
            return;
        }
        if (tickCount > LIFE && holder() < 0 || home == Vec3.ZERO) {
            goOut(level, false);
            return;
        }
        if (holder() >= 0 && (tickCount - lastDrawn > 16 || !(level.getEntity(holder()) instanceof ServerPlayer p) || !p.isUsingItem())) {
            entityData.set(HOLDER, -1);
            entityData.set(FILL, 0);
            steady = lost = slipping = 0;
            dash(home, 1.5);
        }
        shy(level);
        if (isRemoved()) {
            return;
        }
        Temper t = temper();
        if (--turn <= 0) {
            boolean held = holder() >= 0;
            turn = (held ? t.turns : t.turns * 2) + random.nextInt(10);
            aim = held && level.getEntity(holder()) instanceof Player p ? aside(p, t.swing) : about(home, 2.2 + t.swing);
            if (t.blinks && held && random.nextInt(3) == 0) {
                puff(level, 12);
                setPos(aim);
                level.playSound(null, blockPosition(), SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.NEUTRAL, 0.25f, 1.8f);
            }
        }
        Vec3 to = aim.add(0, Math.sin((tickCount + getId() * 7) * 0.12) * 0.25, 0).subtract(position());
        double far = to.length();
        double most = rest > 0 ? 0.42 : holder() >= 0 ? t.speed : t.speed * 0.55;
        rest = Math.max(0, rest - 1);
        if (far > 0.01) {
            setPos(position().add(to.scale(Math.min(most, far * 0.3) / far)));
        }
        if (tickCount % 90 == getId() % 90) {
            level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.4f, 0.8f + 0.1f * ether().ordinal());
        }
    }

    /** Spent, an elder does not go out: it shows him who drew it the way. False when there is nowhere to go from here. */
    private boolean calls(ServerLevel level, ServerPlayer p) {
        guest = p.getUUID();
        legs = LEGS;
        way = Math.atan2(getZ() - p.getZ(), getX() - p.getX());
        if (!onward(level)) {
            return false;
        }
        entityData.set(HOLDER, -1);
        entityData.set(FILL, 0);
        entityData.set(STATE, LEADS);
        level.playSound(null, blockPosition(), SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, SoundSource.NEUTRAL, 1.2f, 1.2f);
        return true;
    }

    /** Picks the next place on the way; false when there is none. */
    private boolean onward(ServerLevel level) {
        BlockPos at = EtherWorld.ahead(level, this, way, legs == 1);
        if (at == null) {
            return false;
        }
        ground = Vec3.atBottomCenterOf(at);
        home = ground.add(0, 1.5, 0);
        way = Math.atan2(home.z - getZ(), home.x - getX());
        legs--;
        waited = 0;
        return true;
    }

    /** It flies to the next place, leaving a trail, and waits there for the one it leads. */
    private void lead(ServerLevel level) {
        ServerPlayer p = guest != null && level.getPlayerByUUID(guest) instanceof ServerPlayer s ? s : null;
        if (p == null || p.isSpectator() || ++waited > WAITS || p.distanceToSqr(this) > 100 * 100) {
            goOut(level, false);
            return;
        }
        if (waited == 40 && legs == LEGS - 1) { // when the word of the last bottle has been read
            p.displayClientMessage(Component.translatable("message.mod_template.ether.leads").withStyle(ether().style()), true);
        }
        Vec3 to = home.add(0, Math.sin((tickCount + getId() * 7) * 0.12) * 0.25, 0).subtract(position());
        double far = to.length();
        if (far > 0.01) {
            setPos(position().add(to.scale(Math.min(0.45, far * 0.2) / far)));
        }
        if (far > 2) {
            if (tickCount % 2 == 0) {
                Vec3 at = heart();
                level.sendParticles(SchoolPower.dust(ether().color(), 1.3f), at.x, at.y, at.z, 2, 0.08, 0.08, 0.08, 0);
            }
            return;
        }
        if (p.distanceTo(this) > FOLLOWED) {
            if (waited % 40 == 0) { // here I am
                puff(level, 8);
                level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 2.5f, 1.5f);
            }
            return;
        }
        if (legs > 0 && onward(level)) {
            level.playSound(null, blockPosition(), SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, SoundSource.NEUTRAL, 1.2f, 1.2f + 0.15f * (LEGS - legs));
            return;
        }
        entityData.set(STATE, SPRING);
        waited = 0;
        home = ground;
        EtherWorld.spring(level, p, ether(), ground);
    }

    /** The spring flows for a while, and dries up sooner when all that came out of it has been caught. */
    private void flow(ServerLevel level) {
        Vec3 to = home.subtract(position());
        if (to.lengthSqr() > 1e-4) {
            setPos(position().add(to.scale(0.2)));
        }
        if (waited++ % 70 == 0) {
            level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 1.3f, 0.6f);
        }
        if (waited > FLOWS || waited > DRY && waited % 20 == 0
            && level.getEntitiesOfClass(EtherWisp.class, getBoundingBox().inflate(14), EtherWisp::free).isEmpty()) {
            goOut(level, true);
        }
    }

    /** One of a spring's own: it circles there and fears nobody. */
    void circles(Vec3 place) {
        calm = true;
        home = open(place) ? place : position().add(0, 0.5, 0);
        dash(home, 0.6);
    }

    /** A point near this one that is in the open. */
    private Vec3 about(Vec3 from, double wide) {
        for (int i = 0; i < 6; i++) {
            Vec3 at = from.add((random.nextDouble() - 0.5) * 2 * wide, random.nextDouble() * 1.4 - 0.3, (random.nextDouble() - 0.5) * 2 * wide);
            if (open(at)) {
                return at;
            }
        }
        return from;
    }

    /** Off to one side of the one who draws it, so that the eye has to follow. */
    private Vec3 aside(Player p, double swing) {
        Vec3 look = heart().subtract(p.getEyePosition());
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        for (int i = 0; i < 5; i++) {
            double way = (random.nextBoolean() ? 1 : -1) * swing * (0.6 + 0.6 * random.nextDouble());
            Vec3 at = position().add(side.scale(way)).add(0, (random.nextDouble() - 0.45) * swing * 0.7, 0);
            if (open(at) && at.distanceTo(p.getEyePosition()) < EtherLamp.REACH - 0.5 && at.distanceTo(home) < 9) {
                return at;
            }
        }
        return about(home, 1.5);
    }

    private boolean open(Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty();
    }

    private void dash(Vec3 from, double wide) {
        aim = about(from, wide);
        turn = 20;
        rest = 12;
    }

    /** One who runs at it frightens it: it darts away, and after a few such scares it goes out. */
    private void shy(ServerLevel level) {
        if (calm || tickCount % 5 != 0 || rest > 0 || holder() >= 0) {
            return;
        }
        Player p = level.getNearestPlayer(this, 5.5);
        if (p == null || p.isSpectator() || !p.isSprinting()
            || p instanceof ServerPlayer known && Atlas.step(known, ether()) >= Atlas.FEARLESS) {
            return;
        }
        if (++shied >= SHY) {
            goOut(level, false);
            return;
        }
        Vec3 off = position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(5);
        Vec3 there = position().add(off);
        home = open(there) ? there : home;
        dash(home, 1.5);
        level.playSound(null, blockPosition(), SoundEvents.ALLAY_HURT, SoundSource.NEUTRAL, 0.5f, 1.7f);
        if (p instanceof ServerPlayer sp && EtherLamp.carried(sp)) {
            sp.displayClientMessage(Component.translatable("message.mod_template.ether.shy").withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** One tick of the lamp's pull with the eye on it. */
    void drawn(ServerPlayer p) {
        if (!free()) {
            return;
        }
        if (holder() < 0) {
            entityData.set(HOLDER, p.getId());
            steady = lost = 0;
            turn = 0;
        }
        lastDrawn = tickCount;
        slipping = 0;
        steady++;
        int fill = Math.min(100, Math.round(steady * 100f / BOTTLE_TICKS));
        entityData.set(FILL, fill);
        if (steady % 6 == 0) {
            level().playSound(null, blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.25f, 0.7f + fill / 100f);
        }
        if (fill >= 100) {
            bottled(p);
        }
    }

    /** A tick with the eye off it: the thread stretches, and breaks after a while. */
    void slips() {
        lost++;
        if (++slipping == 8) {
            dash(position(), 2.5);
        }
        boolean firm = level().getEntity(holder()) instanceof ServerPlayer p && Atlas.step(p, ether()) >= Atlas.FIRM;
        if (slipping < (firm ? HOLDS_FIRM : HOLDS)) {
            lastDrawn = tickCount;
        }
    }

    /** The stars of a bottle: the wisp's own, less one for an unsteady eye, less two for a wandering one. */
    public static int grade(int wisp, int steady, int lost) {
        float share = steady / (float) Math.max(1, steady + lost);
        return Math.max(0, wisp - (share < 0.8f ? 1 : 0) - (share < 0.5f ? 1 : 0));
    }

    private void bottled(ServerPlayer p) {
        ServerLevel level = (ServerLevel) level();
        if (!EtherLamp.bottle(p)) {
            p.displayClientMessage(Component.translatable("message.mod_template.ether.no_bottles").withStyle(ChatFormatting.YELLOW), true);
            entityData.set(HOLDER, -1);
            return;
        }
        int grade = grade(grade(), steady, lost);
        ItemStack flask = EtherContent.flask(ether(), grade);
        Component name = flask.getHoverName();
        p.getInventory().placeItemBackInInventory(flask);
        Deed.ETHERS.done(p);
        ProfessionXp.award(p, Profession.ALCHEMIST, xp(EtherContent.level(ether()), grade));
        level.playSound(null, p.blockPosition(), SoundEvents.BOTTLE_FILL_DRAGONBREATH, SoundSource.PLAYERS, 0.8f, 1.2f);
        level.playSound(null, p.blockPosition(), grade >= 3 ? SoundEvents.PLAYER_LEVELUP : SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5f, 1.6f);
        p.displayClientMessage(Component.translatable("message.mod_template.ether.caught", name,
            com.example.mod_template.alchemy.PotionGrade.of(grade).starText()).withStyle(ether().style()), true);
        puff(level, 14);
        steady = lost = 0;
        entityData.set(FILL, 0);
        entityData.set(LEFT, left() - 1);
        if (left() <= 0) {
            if (elder()) {
                Secrets.whisper(p);
                if (MastersConfig.get().elixirs.springs && calls(level, p)) {
                    return;
                }
            }
            goOut(level, true);
        }
    }

    /** Experience of one bottle: a fifth of a brew of that level. */
    public static int xp(int level, int grade) {
        return Math.max(4, Alchemy.brewXp(level, grade) / 5);
    }

    private void goOut(ServerLevel level, boolean spent) {
        puff(level, spent ? 26 : 14);
        SoundEvent sound = spent ? SoundEvents.AMETHYST_CLUSTER_BREAK : SoundEvents.CANDLE_EXTINGUISH;
        level.playSound(null, blockPosition(), sound, SoundSource.NEUTRAL, 0.7f, 1.3f);
        discard();
    }

    private void puff(ServerLevel level, int many) {
        Vec3 at = heart();
        level.sendParticles(SchoolPower.dust(ether().color(), 1.1f), at.x, at.y, at.z, many, 0.25, 0.25, 0.25, 0);
        level.sendParticles(SchoolPower.dust(ether().core(), 0.7f), at.x, at.y, at.z, many / 2, 0.15, 0.15, 0.15, 0);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) {
        return true;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < Mth.square(96);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
