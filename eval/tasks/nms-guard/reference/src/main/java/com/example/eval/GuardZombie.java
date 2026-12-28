package com.example.eval;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * A zombie that fights skeletons and nothing else.
 */
@SuppressWarnings("UnstableApiUsage")
final class GuardZombie extends Zombie {

    static final double MAX_HEALTH = 40.0D;
    private static final double ATTACK_DAMAGE = 10.0D;
    private static final double SIGHT_RANGE = 16.0D;

    GuardZombie(Level level) {
        super(EntityType.ZOMBIE, level);
        setBase(Attributes.MAX_HEALTH, MAX_HEALTH);
        setBase(Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE);
        setBase(Attributes.FOLLOW_RANGE, SIGHT_RANGE);
        setBase(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
        setHealth(getMaxHealth());
        setPersistenceRequired();
        setCanPickUpLoot(false); // a picked up weapon would change the attack damage

        // Added here rather than in registerGoals(), so that they see the attributes set above.
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, true));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new SkeletonTargetGoal(this));
    }

    private void setBase(Holder<Attribute> attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    /** No vanilla zombie goals: no attacks on players, villagers, golems or turtles, and no retaliation. */
    @Override
    protected void registerGoals() {
    }

    // Nearby vanilla zombies and other plugins can assign targets directly, so the goals alone are not enough.
    @Override
    public LivingEntity getTarget() {
        LivingEntity target = super.getTarget();
        return target instanceof AbstractSkeleton ? target : null;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return target instanceof AbstractSkeleton && super.canAttack(target);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        return target instanceof AbstractSkeleton && super.doHurtTarget(level, target);
    }

    /** Never despawns, neither far from players nor on peaceful difficulty. */
    @Override
    public void checkDespawn() {
    }

    /** A drowned would no longer be a guard. */
    @Override
    protected boolean convertsInWater() {
        return false;
    }

    private static final class SkeletonTargetGoal extends NearestAttackableTargetGoal<AbstractSkeleton> {

        SkeletonTargetGoal(GuardZombie guard) {
            super(guard, AbstractSkeleton.class, false);
            // Also notice skeletons that are behind a wall; the guard then paths around it.
            this.targetConditions.ignoreLineOfSight();
        }
    }
}
