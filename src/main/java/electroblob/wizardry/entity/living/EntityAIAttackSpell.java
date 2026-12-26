package electroblob.wizardry.entity.living;

import electroblob.wizardry.event.SpellCastEvent;
import electroblob.wizardry.event.SpellCastEvent.Source;
import electroblob.wizardry.packet.PacketNPCCastSpell;
import electroblob.wizardry.packet.WizardryPacketHandler;
import electroblob.wizardry.registry.Spells;
import electroblob.wizardry.spell.Spell;
import electroblob.wizardry.util.SpellModifiers;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.pathfinding.NodeProcessor;
import net.minecraft.pathfinding.PathNodeType;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

import java.util.ArrayList;
import java.util.List;

/**
 * Entity AI class for use by instances of {@link ISpellCaster}. This deals with pathing, the spell casting itself and
 * the attack cooldown. Also provides an automatic implementation of continuous spell casting using the methods
 * specified in {@code ISpellCaster}; all the entity class needs to do is implement those methods.
 * @param <T> The type of entity that this AI belongs to; must both extend EntityLiving <i>and</i> implement ISpellCaster
 */
// Mmmm generics...
public class EntityAIAttackSpell<T extends EntityLiving & ISpellCaster> extends EntityAIBase {

	/** The entity the AI instance has been applied to. Thanks to type parameters, methods from both EntityLiving and
	 * ISummonedCreature may be invoked on this field. */
	private final T attacker;
	private EntityLivingBase target;
	/**
	 * Decremented each tick while greater than 0. When a spell is cast, this is set to that spell's cooldown plus the
	 * base cooldown.
	 */
	private int cooldown;
	/**
	 * The number of ticks between the entity finding a new target and when it first starts attacking, and also the
	 * amount that is added to the spell's cooldown between casting spells.
	 */
	private final int baseCooldown;
	/**
	 * Decremented each tick while greater than 0. When a continuous spell is first cast, this is set to the value of
	 * {@link EntityAIAttackSpell#continuousSpellDuration}.
	 */
	// I think that in this case this is only necessary on the server side. If any inconsistent behaviour
	// occurs, look into syncing this as well.
	private int continuousSpellTimer;
	/** The number of ticks that continuous spells will be cast for before cooling down. */
	private final int continuousSpellDuration;
	/** The speed that the entity should move when attacking. Only used when passed into the navigator. */
	private final double speed;
	private int seeTime;
	private final float maxAttackDistance;
	/** Whether the entity circles its target while attacking, rather than standing still. */
	private boolean strafing;
	private boolean strafingClockwise;
	private boolean strafingBackwards;
	/** The number of ticks since the entity last chose a strafing direction, or -1 if it is not strafing. */
	private int strafingTime = -1;

	/**
	 * Creates a new spell attack AI with the given parameters.
	 * 
	 * @param attacker The entity that that uses this AI.
	 * @param speed The speed that the entity should move when attacking. Only used when passed into the navigator.
	 * @param maxDistance The maximum distance the entity should be from its target.
	 * @param baseCooldown The number of ticks between the entity finding a new target and when it first starts
	 *        attacking, and also the amount that is added to the cooldown of the spell that has just been cast.
	 * @param continuousSpellDuration The number of ticks that continuous spells will be cast for before cooling down.
	 */
	public EntityAIAttackSpell(T attacker, double speed, float maxDistance, int baseCooldown, int continuousSpellDuration){
		this.cooldown = -1;
		this.attacker = attacker;
		this.baseCooldown = baseCooldown;
		this.continuousSpellDuration = continuousSpellDuration;
		this.speed = speed;
		this.maxAttackDistance = maxDistance * maxDistance;
		this.setMutexBits(3);
	}

	/**
	 * Sets whether the entity circles its target while attacking, backing away if it gets too close, in the same way
	 * skeletons do. If false (the default), the entity stands still once its target is within range. Only suitable for
	 * entities that walk.
	 * @return This AI instance, allowing this method to be chained onto the constructor.
	 */
	public EntityAIAttackSpell<T> setStrafing(boolean strafing){
		this.strafing = strafing;
		return this;
	}

	@Override
	public boolean shouldExecute(){

		EntityLivingBase entitylivingbase = this.attacker.getAttackTarget();

		if(entitylivingbase == null){
			return false;
		}else{
			this.target = entitylivingbase;
			return true;
		}
	}

	@Override
	public boolean shouldContinueExecuting(){
		return this.shouldExecute() || !this.attacker.getNavigator().noPath();
	}

	@Override
	public void resetTask(){
		this.target = null;
		this.seeTime = 0;
		this.cooldown = -1;
		this.setContinuousSpellAndNotify(Spells.none, new SpellModifiers());
		this.continuousSpellTimer = 0;
		this.stopStrafing();
	}

	private void stopStrafing(){
		if(this.strafingTime > -1){
			this.strafingTime = -1;
			// The move helper only resets forward movement by itself, so without this the entity would keep drifting
			this.attacker.setMoveForward(0);
			this.attacker.setMoveStrafing(0);
		}
	}

	/** Makes the entity circle its target. Based on {@link net.minecraft.entity.ai.EntityAIAttackRangedBow}. */
	private void updateStrafing(double distanceSq){

		if(++this.strafingTime >= 20){
			if(this.attacker.getRNG().nextFloat() < 0.3f) this.strafingClockwise = !this.strafingClockwise;
			if(this.attacker.getRNG().nextFloat() < 0.3f) this.strafingBackwards = !this.strafingBackwards;
			this.strafingTime = 0;
		}

		if(distanceSq > this.maxAttackDistance * 0.75f){
			this.strafingBackwards = false;
		}else if(distanceSq < this.maxAttackDistance * 0.25f){
			this.strafingBackwards = true;
		}

		float forward = this.strafingBackwards ? -0.45f : 0.45f;
		float strafe = this.strafingClockwise ? 0.3f : -0.3f;

		// Vanilla only checks the block the entity is standing in, which doesn't stop it walking off ledges (wizard
		// towers, for example), so the ground is checked a little way ahead and another direction is tried if necessary
		if(!isSafeToMove(forward, strafe)){
			if(isSafeToMove(forward, -strafe)){
				this.strafingClockwise = !this.strafingClockwise;
				strafe = -strafe;
			}else if(isSafeToMove(0, strafe)){
				forward = 0;
			}else if(isSafeToMove(0, -strafe)){
				this.strafingClockwise = !this.strafingClockwise;
				strafe = -strafe;
				forward = 0;
			}else if(isSafeToMove(forward, 0)){
				strafe = 0;
			}else{
				forward = 0;
				strafe = 0;
			}
		}

		if(forward == 0 && strafe == 0){
			this.attacker.setMoveForward(0);
			this.attacker.setMoveStrafing(0);
		}else{
			this.attacker.getMoveHelper().strafe(forward, strafe);
		}
		// Strafing is relative to the direction the entity is facing, so it needs to turn its body towards the target
		this.attacker.faceEntity(this.target, 30, 30);
	}

	/**
	 * Returns true if the entity can move in the given direction relative to its target without walking off a ledge
	 * or into something harmful.
	 */
	private boolean isSafeToMove(float forward, float strafe){

		double dx = this.target.posX - this.attacker.posX;
		double dz = this.target.posZ - this.attacker.posZ;
		double distance = Math.sqrt(dx * dx + dz * dz);
		if(distance < 0.01) return true;
		dx /= distance;
		dz /= distance;

		// Positive strafe is to the entity's left
		double x = forward * dx + strafe * dz;
		double z = forward * dz - strafe * dx;
		double length = Math.sqrt(x * x + z * z);
		x /= length;
		z /= length;

		return isSafeGround(this.attacker.posX + x * 0.6, this.attacker.posZ + z * 0.6)
				&& isSafeGround(this.attacker.posX + x * 1.2, this.attacker.posZ + z * 1.2);
	}

	/** Returns true if the entity can stand at the given position, either at its current height or one block lower. */
	private boolean isSafeGround(double x, double z){

		NodeProcessor processor = this.attacker.getNavigator().getNodeProcessor();
		int bx = MathHelper.floor(x);
		int by = MathHelper.floor(this.attacker.posY + 0.5);
		int bz = MathHelper.floor(z);

		PathNodeType type = processor.getPathNodeType(this.attacker.world, bx, by, bz);
		if(type == PathNodeType.WALKABLE) return true;
		return type == PathNodeType.OPEN && processor.getPathNodeType(this.attacker.world, bx, by - 1, bz) == PathNodeType.WALKABLE;
	}

	private void setContinuousSpellAndNotify(Spell spell, SpellModifiers modifiers){
		attacker.setContinuousSpell(spell);
		WizardryPacketHandler.net.sendToAllAround(
				new PacketNPCCastSpell.Message(attacker.getEntityId(), target == null ? -1 : target.getEntityId(),
						EnumHand.MAIN_HAND, spell, modifiers),
				// Particles are usually only visible from 16 blocks away, so 128 is more than far enough.
				// TODO: Why is this one a 128 block radius, whilst the other one is all in dimension?
				new TargetPoint(attacker.dimension, attacker.posX, attacker.posY, attacker.posZ, 128));
	}

	@Override
	public void updateTask(){

		// Only executed server side.

		double distanceSq = this.attacker.getDistanceSq(this.target.posX, this.target.posY,
				this.target.posZ);
		boolean targetIsVisible = this.attacker.getEntitySenses().canSee(this.target);

		if(targetIsVisible){
			++this.seeTime;
		}else{
			this.seeTime = 0;
		}

		if(distanceSq <= (double)this.maxAttackDistance && this.seeTime >= 20){
			this.attacker.getNavigator().clearPath();
			if(this.strafing) this.updateStrafing(distanceSq);
		}else{
			this.stopStrafing();
			this.attacker.getNavigator().tryMoveToEntityLiving(this.target, this.speed);
		}

		this.attacker.getLookHelper().setLookPositionWithEntity(this.target, 30.0F, 30.0F);

		if(this.continuousSpellTimer > 0){

			this.continuousSpellTimer--;

			// If the target goes out of range or out of sight...
			if(distanceSq > (double)this.maxAttackDistance || !targetIsVisible
			// ...or the spell is cancelled via events...
					|| MinecraftForge.EVENT_BUS
							.post(new SpellCastEvent.Tick(Source.NPC, attacker.getContinuousSpell(), attacker,
									attacker.getModifiers(), this.continuousSpellDuration - this.continuousSpellTimer))
					// ...or the spell no longer succeeds...
					|| !attacker.getContinuousSpell().cast(attacker.world, attacker, EnumHand.MAIN_HAND,
							this.continuousSpellDuration - this.continuousSpellTimer, target, attacker.getModifiers())
					// ...or the time has elapsed...
					|| this.continuousSpellTimer == 0){

				// ...reset the continuous spell timer and start the cooldown.
				this.continuousSpellTimer = 0;
				this.cooldown = attacker.getContinuousSpell().getCooldown() + this.baseCooldown;
				setContinuousSpellAndNotify(Spells.none, new SpellModifiers());
				return;

			}else if(this.continuousSpellDuration - this.continuousSpellTimer == 1){
				// On the first tick, if the spell did succeed, fire SpellCastEvent.Post.
				MinecraftForge.EVENT_BUS.post(new SpellCastEvent.Post(Source.NPC, attacker.getContinuousSpell(),
						attacker, attacker.getModifiers()));
			}

		}else if(--this.cooldown == 0){

			if(distanceSq > (double)this.maxAttackDistance || !targetIsVisible){
				return;
			}

			double dx = target.posX - attacker.posX;
			double dz = target.posZ - attacker.posZ;

			List<Spell> spells = new ArrayList<Spell>(attacker.getSpells());

			if(spells.size() > 0){

				if(!attacker.world.isRemote){

					// New way of choosing a spell; keeps trying until one works or all have been tried

					Spell spell;

					while(!spells.isEmpty()){

						spell = spells.get(attacker.world.rand.nextInt(spells.size()));

						SpellModifiers modifiers = attacker.getModifiers();

						if(spell != null && attemptCastSpell(spell, modifiers)){
							// The spell worked, so we're done!
							attacker.rotationYaw = (float)(Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
							return;
						}else{
							spells.remove(spell);
						}
					}
				}
			}

		}else if(this.cooldown < 0){
			// This should only be reached when the entity first starts attacking. Stops it attacking instantly.
			this.cooldown = this.baseCooldown;
		}
	}

	/** Attempts to cast the given spell (including event firing) and returns true if it succeeded. */
	private boolean attemptCastSpell(Spell spell, SpellModifiers modifiers){

		// If anything stops the spell working at this point, nothing else happens.
		if(MinecraftForge.EVENT_BUS.post(new SpellCastEvent.Pre(Source.NPC, spell, attacker, modifiers))){
			return false;
		}

		// This is only called when spell casting starts so ticksInUse is always zero
		if(spell.cast(attacker.world, attacker, EnumHand.MAIN_HAND, 0, target, modifiers)){

			if(spell.isContinuous){
				// -1 because the spell has been cast once already!
				this.continuousSpellTimer = this.continuousSpellDuration - 1;
				setContinuousSpellAndNotify(spell, modifiers);

			}else{

				MinecraftForge.EVENT_BUS.post(new SpellCastEvent.Post(Source.NPC, spell, attacker, modifiers));

				// Many spells already swing the caster's arm, in which case there's no need for another animation
				if(!attacker.isSwingInProgress) attacker.playCastingAnimation(spell);

				// For now, the cooldown is just added to the constant base cooldown. I think this
				// is a reasonable way of doing things; it's certainly better than before.
				this.cooldown = this.baseCooldown + spell.getCooldown();

				if(spell.requiresPacket()){
					// Sends a packet to all players in dimension to tell them to spawn particles.
					IMessage msg = new PacketNPCCastSpell.Message(attacker.getEntityId(), target.getEntityId(),
							EnumHand.MAIN_HAND, spell, modifiers);
					WizardryPacketHandler.net.sendToDimension(msg, attacker.world.provider.getDimension());
				}
			}

			return true;
		}

		return false;
	}
}
