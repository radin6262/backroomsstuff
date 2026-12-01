package com.radin6262.backrooms.stuff.entity;

import java.util.EnumSet;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A floating smile that never stops following the closest player.
 *
 * <p>The model hovers above the entity's feet, so all pathfinding, light and
 * lodestone checks are done with regular ground positions.</p>
 *
 * <p>Two things can stop it: a room whose block light is bright enough to
 * count as "lit" ({@value #BRIGHT_LIGHT_THRESHOLD}+), and lodestone blocks.
 * Lodestone is only checked under the very block it is about to step on, so
 * the smiler walks at full speed until it is right at the edge and then
 * simply refuses to step onto it.</p>
 */
public class TheChaseSmiler extends PathfinderMob implements GeoEntity {

    /** Block light of this level or higher is treated as a bright room. */
    public static final int BRIGHT_LIGHT_THRESHOLD = 8;

    /**
     * Between a walking player and a sprinting one: it closes in on a player
     * that only walks, but a sprinting player can still get away.
     */
    private static final double MOVEMENT_SPEED = 0.46D;

    /** Path speed multiplier; kept at 1.0 so the attribute is the real speed. */
    private static final double CHASE_SPEED = 1.0D;

    /** Speed used while aimlessly wandering after losing the player. */
    private static final double WANDER_SPEED = 0.4D;

    /** Touching the player costs this much health per hit. */
    private static final double CONTACT_DAMAGE = 6.0D;

    /** Ticks between two contact hits while the smiler keeps touching a player. */
    private static final int CONTACT_DAMAGE_INTERVAL = 20;

    /**
     * How far ahead of its own motion the smiler looks for a block it may not
     * walk into. Short on purpose: it should only stop at the edge of it.
     */
    private static final double GUARD_LOOKAHEAD = 1.5D;

    /** Ticks of being held up by lodestone before the player is given up on. */
    private static final int LODESTONE_GIVE_UP_TICKS = 15;

    /** How long (in ticks) the smiler ignores players after giving up on one. */
    private static final int CHASE_COOLDOWN_TICKS = 120;

    private final AnimatableInstanceCache geoCache =
            GeckoLibUtil.createInstanceCache(this);

    private int contactDamageCooldown;
    private int chaseCooldownTicks;

    public TheChaseSmiler(
            EntityType<? extends TheChaseSmiler> type,
            Level level
    ) {
        super(type, level);

        this.setPersistenceRequired();
    }

    /**
     * Players can never hurt the smiler, whether by hand or with a projectile.
     */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.getEntity() instanceof Player
                || source.getDirectEntity() instanceof Projectile projectile
                        && projectile.getOwner() instanceof Player
                || super.isInvulnerableTo(source);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();

        this.goalSelector.addGoal(0, new FloatGoal(this));

        // The chase is the only real thing this entity does.
        this.goalSelector.addGoal(1, new FollowPlayerForeverGoal(this, CHASE_SPEED));

        // After losing a player it has to go and drift around somewhere else.
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, WANDER_SPEED));
        this.goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
                .add(Attributes.ATTACK_DAMAGE, CONTACT_DAMAGE)
                .add(Attributes.FOLLOW_RANGE, 128.0D)
                // Walk up single blocks instead of jumping, which keeps a chase smooth.
                .add(Attributes.STEP_HEIGHT, 1.0D);
    }

    /**
     * Bright-room detection is temporarily disabled. (temporary removal patch)
     */
    public boolean isBrightRoom(BlockPos feet) {
        return false;
    }

    /**
     * @return true when the smiler would be standing on (or inside) lodestone
     *         at the given feet position. Only the column right under that
     *         position is checked, so lodestone never slows it down early.
     */
    public boolean isOnLodestone(BlockPos feet) {
        Level level = this.level();

        return level.getBlockState(feet).is(Blocks.LODESTONE)
                || level.getBlockState(feet.below()).is(Blocks.LODESTONE)
                || level.getBlockState(feet.below(2)).is(Blocks.LODESTONE);
    }

    /**
     * Line-of-sight style scan towards a point, used to notice that the player
     * is only reachable across a lodestone floor.
     */
    public boolean isLodestoneBetween(Vec3 point, double distance) {
        double dx = point.x - this.getX();
        double dz = point.z - this.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);

        if (length < 1.0E-4D) {
            return false;
        }

        dx /= length;
        dz /= length;

        for (double step = 0.5D; step <= Math.min(distance, length); step += 0.5D) {
            BlockPos pos = BlockPos.containing(
                    this.getX() + dx * step,
                    this.getY(),
                    this.getZ() + dz * step
            );

            if (this.isOnLodestone(pos)) {
                return true;
            }
        }

        return false;
    }

    /**
     * @return true when the smiler is allowed to stand at the given feet
     *         position.
     */
    public boolean canEnter(BlockPos feet) {
        return !this.isBrightRoom(feet) && !this.isOnLodestone(feet);
    }

    /**
     * @return true while the smiler is allowed to chase players at all.
     */
    public boolean canStartChase() {
        return this.chaseCooldownTicks <= 0;
    }

    /**
     * Drops the current player: whatever route it had is thrown away and it
     * spends a while drifting around somewhere else instead.
     */
    public void giveUpChase() {
        this.chaseCooldownTicks = CHASE_COOLDOWN_TICKS;
        this.getNavigation().stop();
    }

    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide()) {
            return;
        }

        if (this.chaseCooldownTicks > 0) {
            this.chaseCooldownTicks--;
        }

        this.tickContactDamage();
        this.tickMovementGuard();
    }

    /**
     * The chase smiler hurts whatever player it is currently touching.
     */
    private void tickContactDamage() {
        if (this.contactDamageCooldown > 0) {
            this.contactDamageCooldown--;
            return;
        }

        List<Player> touching = this.level().getEntitiesOfClass(
                Player.class,
                this.getBoundingBox().inflate(0.2D),
                player -> player.isAlive() && !player.isSpectator()
        );

        for (Player player : touching) {
            if (this.doHurtTarget(player)) {
                this.contactDamageCooldown = CONTACT_DAMAGE_INTERVAL;
                return;
            }
        }
    }

    private void tickMovementGuard() {
        Vec3 motion = this.getDeltaMovement();
        double horizontalSqr = motion.x * motion.x + motion.z * motion.z;

        if (horizontalSqr < 1.0E-4D) {
            return;
        }

        /*
         * Look one and a half blocks ahead of the current direction of travel.
         * That is close enough to stop right at the edge of a lit room or a
         * lodestone floor instead of crawling towards it from far away.
         */
        double length = Math.sqrt(horizontalSqr);
        BlockPos ahead = BlockPos.containing(
                this.getX() + motion.x / length * GUARD_LOOKAHEAD,
                this.getY(),
                this.getZ() + motion.z / length * GUARD_LOOKAHEAD
        );

        if (this.canEnter(ahead)) {
            return;
        }

        this.getNavigation().stop();
        this.setDeltaMovement(0.0D, motion.y, 0.0D);
    }

    @Override
    public void registerControllers(
            AnimatableManager.ControllerRegistrar controllers
    ) {
        controllers.add(new AnimationController<>(
                this,
                "controller",
                4,
                event -> {
                    if (event.isMoving()) {
                        return event.setAndContinue(
                                RawAnimation.begin().thenLoop("chase")
                        );
                    }

                    return event.setAndContinue(
                            RawAnimation.begin().thenLoop("idle")
                    );
                }
        ));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    /**
     * Walks the shortest path straight at the closest player and keeps that
     * path instead of picking a new spot every few ticks. Repathing only
     * happens when the old path is finished, the player left it behind, or the
     * smiler got stuck, so it does not shuffle back and forth.
     *
     * <p>When lodestone keeps it from getting to the player for long enough it
     * gives up on that player and wanders off for a while.</p>
     */
    private static class FollowPlayerForeverGoal extends Goal {

        private static final double SEARCH_RANGE = 128.0D;
        private static final double SEARCH_RANGE_SQR = SEARCH_RANGE * SEARCH_RANGE;
        private static final double LOST_DISTANCE_SQR = SEARCH_RANGE_SQR * 4.0D;

        /** Close enough to be touching the player; stop pushing into them. */
        private static final double STOP_DISTANCE_SQR = 2.25D; // 1.5 blocks

        /** Repath once the player walked this far away from the current path end. */
        private static final double REPATH_DISTANCE_SQR = 1.0D; // 1 block

        private static final int MIN_REPATH_INTERVAL = 4;
        private static final int STUCK_TICKS_BEFORE_REPATH = 8;

        /** Below this the smiler is not getting anywhere at all. */
        private static final double STANDING_STILL_SQR = 0.01D;

        private final TheChaseSmiler smiler;
        private final double speedModifier;

        private Player target;
        private Vec3 lastPathTarget;
        private int repathCooldown;
        private int stuckTicks;
        private int lodestoneBlockedTicks;
        private boolean gaveUp;

        private FollowPlayerForeverGoal(
                TheChaseSmiler smiler,
                double speedModifier
        ) {
            this.smiler = smiler;
            this.speedModifier = speedModifier;

            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!this.smiler.canStartChase()) {
                return false;
            }

            this.target = this.smiler.level()
                    .getNearestPlayer(this.smiler, SEARCH_RANGE);

            return this.target != null
                    && this.target.isAlive()
                    && !this.target.isSpectator();
        }

        @Override
        public boolean canContinueToUse() {
            if (this.gaveUp
                    || this.target == null
                    || !this.target.isAlive()
                    || this.target.isSpectator()) {
                return false;
            }

            return this.smiler.distanceToSqr(this.target) <= LOST_DISTANCE_SQR;
        }

        @Override
        public void start() {
            this.repathCooldown = 0;
            this.stuckTicks = 0;
            this.lodestoneBlockedTicks = 0;
            this.gaveUp = false;
            this.lastPathTarget = null;

            // Cross water instead of walking around it.
            this.smiler.getNavigation().setCanFloat(true);
        }

        @Override
        public void stop() {
            this.target = null;
            this.lastPathTarget = null;
            this.repathCooldown = 0;
            this.stuckTicks = 0;
            this.lodestoneBlockedTicks = 0;

            this.smiler.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (this.target == null) {
                return;
            }

            this.smiler.getLookControl().setLookAt(
                    this.target,
                    30.0F,
                    30.0F
            );

            if (this.tickLodestoneGivingUp()) {
                return;
            }

            if (this.repathCooldown > 0) {
                this.repathCooldown--;
            }

            if (this.smiler.distanceToSqr(this.target) <= STOP_DISTANCE_SQR) {
                this.smiler.getNavigation().stop();
                this.stuckTicks = 0;
                return;
            }

            if (this.smiler.getNavigation().isStuck()) {
                this.stuckTicks++;
            } else {
                this.stuckTicks = 0;
            }

            boolean pathFinished = this.smiler.getNavigation().isDone();
            boolean playerLeft = this.lastPathTarget == null
                    || this.lastPathTarget.distanceToSqr(this.target.position())
                            > REPATH_DISTANCE_SQR;
            boolean stuck = this.stuckTicks >= STUCK_TICKS_BEFORE_REPATH;

            if (this.repathCooldown > 0
                    || !(pathFinished || playerLeft || stuck)) {
                return;
            }

            this.stuckTicks = 0;

            if (this.smiler.getNavigation().moveTo(this.target, this.speedModifier)) {
                this.lastPathTarget = this.target.position();
                this.repathCooldown = MIN_REPATH_INTERVAL;
            } else {
                // No route right now (wall, unloaded chunk...): retry shortly.
                this.repathCooldown = 2;
            }
        }

        /**
         * Counts the ticks the smiler is pinned in place right in front of
         * lodestone. After a moment of that it decides the player is out of
         * reach and goes looking for something else to do.
         *
         * @return true when the player was dropped this tick.
         */
        private boolean tickLodestoneGivingUp() {
            boolean pinned = this.smiler.getDeltaMovement()
                    .horizontalDistanceSqr() < STANDING_STILL_SQR
                    && this.smiler.isLodestoneBetween(
                            this.target.position(),
                            GUARD_LOOKAHEAD + 0.5D
                    );

            if (!pinned) {
                this.lodestoneBlockedTicks = 0;
                return false;
            }

            this.lodestoneBlockedTicks++;

            if (this.lodestoneBlockedTicks < LODESTONE_GIVE_UP_TICKS) {
                return false;
            }

            this.gaveUp = true;
            this.smiler.giveUpChase();

            return true;
        }
    }
}
