package com.radin6262.backrooms.stuff.entity;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public class Bacteria extends PathfinderMob implements GeoEntity {

    private static final double CHASE_RANGE_SQR = 144.0D; // 12 blocks
    private static final double MOVEMENT_SPEED = 0.34D;
    private static final double ATTACK_DAMAGE = 10.0D;

    private final AnimatableInstanceCache geoCache =
            GeckoLibUtil.createInstanceCache(this);

    public Bacteria(
            EntityType<? extends Bacteria> type,
            Level level
    ) {
        super(type, level);

        this.setPersistenceRequired();
    }

    /**
     * Players can never hurt the bacteria, whether by hand or with a projectile.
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

        // Continuous chase & melee attack without vanilla recalculation delays
        this.goalSelector.addGoal(2, new BacteriaAttackGoal(this, 1.65D, true));

        // Continuous wandering when there is no target
        this.goalSelector.addGoal(
                7,
                new ContinuousStrollGoal(this, 1.35D)
        );

        // Randomly look around ONLY when idle (no target)
//        this.goalSelector.addGoal(
//                9,
//                new RandomLookAroundGoal(this) {
//                    @Override
//                    public boolean canUse() {
//                        return Bacteria.this.getTarget() == null && super.canUse();
//                    }
//
//                    @Override
//                    public boolean canContinueToUse() {
//                        return Bacteria.this.getTarget() == null && super.canContinueToUse();
//                    }
//                }
//        );

        // Target the nearest player
        this.targetSelector.addGoal(
                1,
                new NearestAttackableTargetGoal<>(this, Player.class, true)
        );
    }

    /**
     * Custom Attack Goal that overrides vanilla's heavy pathfinding delay penalty.
     */
    private static class BacteriaAttackGoal extends MeleeAttackGoal {

        private final Bacteria bacteria;

        public BacteriaAttackGoal(
                Bacteria bacteria,
                double speedModifier,
                boolean followingTargetEvenIfNotSeen
        ) {
            super(bacteria, speedModifier, followingTargetEvenIfNotSeen);
            this.bacteria = bacteria;
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.bacteria.getTarget();

            if (target == null || !target.isAlive()) {
                return false;
            }

            return super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = this.bacteria.getTarget();

            if (target == null || !target.isAlive()) {
                return false;
            }

            if (this.bacteria.distanceToSqr(target) > CHASE_RANGE_SQR) {
                this.bacteria.setTarget(null);
                return false;
            }

            return super.canContinueToUse();
        }

        @Override
        public void start() {
            super.start();
        }

        @Override
        public void tick() {
            LivingEntity target = this.bacteria.getTarget();

            if (target == null) {
                return;
            }

            this.bacteria.getLookControl().setLookAt(
                    target,
                    30.0F,
                    30.0F
            );

            super.tick();
        }
    }

    private static class ContinuousStrollGoal extends Goal {

        private static final double MIN_DISTANCE_SQR = 36.0D; // 6 blocks
        private static final double MAX_DISTANCE_SQR = 144.0D; // 12 blocks

        private static final double REACHED_DISTANCE_SQR = 9.0D; // 3 blocks

        private static final int RANDOM_HORIZONTAL_RANGE = 16;
        private static final int RANDOM_VERTICAL_RANGE = 7;

        private static final int MAX_POSITION_ATTEMPTS = 24;
        private static final int STUCK_TICKS_BEFORE_REROUTE = 5;

        private static final int RECENT_DESTINATION_COUNT = 4;

        private final PathfinderMob mob;
        private final double speedModifier;

        private final Deque<Vec3> recentDestinations = new ArrayDeque<>();

        private Vec3 destination;
        private int stuckTicks;

        private ContinuousStrollGoal(
                PathfinderMob mob,
                double speedModifier
        ) {
            this.mob = mob;
            this.speedModifier = speedModifier;

            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        private boolean hasTarget() {
            return this.mob.getTarget() != null;
        }

        /**
         * Chooses a valid destination that is as different as possible
         * from the last few successful destinations.
         */
        private boolean chooseDestination() {
            this.destination = null;

            Vec3 bestCandidate = null;
            double bestScore = -1.0D;

            for (int i = 0; i < MAX_POSITION_ATTEMPTS; i++) {
                Vec3 candidate = DefaultRandomPos.getPos(
                        this.mob,
                        RANDOM_HORIZONTAL_RANGE,
                        RANDOM_VERTICAL_RANGE
                );

                if (candidate == null) {
                    continue;
                }

                double distanceSqr =
                        this.mob.position().distanceToSqr(candidate);

                if (distanceSqr < MIN_DISTANCE_SQR ||
                        distanceSqr > MAX_DISTANCE_SQR) {
                    continue;
                }

                /*
                 * No history yet, so any valid position is acceptable.
                 */
                if (this.recentDestinations.isEmpty()) {
                    bestCandidate = candidate;
                    break;
                }

                /*
                 * Score the candidate by its distance from the
                 * closest previous destination.
                 *
                 * Higher = more different.
                 */
                double minimumDistanceFromHistory = Double.MAX_VALUE;

                for (Vec3 previous : this.recentDestinations) {
                    double previousDistanceSqr =
                            candidate.distanceToSqr(previous);

                    minimumDistanceFromHistory = Math.min(
                            minimumDistanceFromHistory,
                            previousDistanceSqr
                    );
                }

                if (minimumDistanceFromHistory > bestScore) {
                    bestScore = minimumDistanceFromHistory;
                    bestCandidate = candidate;
                }
            }

            this.destination = bestCandidate;
            return this.destination != null;
        }

        /**
         * Attempts to pathfind to the selected destination.
         * Only successful path targets are added to the history.
         */
        private boolean moveToDestination() {
            if (this.destination == null) {
                return false;
            }

            boolean pathAccepted = this.mob.getNavigation().moveTo(
                    this.destination.x,
                    this.destination.y,
                    this.destination.z,
                    this.speedModifier
            );

            if (!pathAccepted) {
                this.destination = null;
                return false;
            }

            this.recentDestinations.addLast(this.destination);

            while (this.recentDestinations.size() >
                    RECENT_DESTINATION_COUNT) {

                this.recentDestinations.removeFirst();
            }

            return true;
        }

        @Override
        public boolean canUse() {
            return !hasTarget() && chooseDestination();
        }

        @Override
        public boolean canContinueToUse() {
            return !hasTarget() && this.destination != null;
        }

        @Override
        public void start() {
            this.stuckTicks = 0;

            if (!moveToDestination()) {
                this.mob.getNavigation().stop();
            }
        }

        @Override
        public void tick() {
            if (hasTarget() || this.destination == null) {
                return;
            }

            double distanceSqr =
                    this.mob.position().distanceToSqr(this.destination);

            if (distanceSqr <= REACHED_DISTANCE_SQR ||
                    this.mob.getNavigation().isDone()) {

                if (chooseDestination()) {
                    moveToDestination();
                }

                return;
            }

            if (this.mob.getNavigation().isStuck()) {
                this.stuckTicks++;

                if (this.stuckTicks >= STUCK_TICKS_BEFORE_REROUTE) {
                    this.stuckTicks = 0;

                    if (chooseDestination()) {
                        moveToDestination();
                    }
                }
            } else {
                this.stuckTicks = 0;
            }
        }

        @Override
        public void stop() {
            this.destination = null;
            this.stuckTicks = 0;
            this.mob.getNavigation().stop();

            // Intentionally keep recentDestinations.
            // This lets the mob remember previous wandering locations
            // even after it stops wandering to chase a player.
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
                .add(Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE)
                .add(Attributes.FOLLOW_RANGE, 16.0D); // Increased from 16 to prevent target drop flickering
    }

    @Override
    public void registerControllers(
            AnimatableManager.ControllerRegistrar controllers
    ) {
        controllers.add(new AnimationController<>(
                this,
                "controller",
                5,
                event -> {
                    if (event.isMoving()) {
                        return event.setAndContinue(
                                RawAnimation.begin().thenLoop("walk")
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
}