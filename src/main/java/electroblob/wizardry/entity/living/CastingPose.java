package electroblob.wizardry.entity.living;

import electroblob.wizardry.registry.Spells;
import electroblob.wizardry.spell.Spell;
import net.minecraft.entity.EntityLiving;
import net.minecraft.item.EnumAction;
import net.minecraft.network.datasync.DataParameter;

/**
 * Keeps track of the pose an {@link ISpellCaster} should be in while casting spells, so that its model can be animated.
 * Entities that want casting animations should store an instance of this class, return it from
 * {@link ISpellCaster#getCastingPose()}, start it from {@link ISpellCaster#playCastingAnimation(Spell)}, and call
 * {@link CastingPose#update()} each tick on both sides.
 * <p></p>
 * Which pose is used depends on {@link Spell#action}, just like it does for players.
 */
public class CastingPose {

	/** The number of ticks for which the pose is held after casting a non-continuous spell. */
	private static final int INSTANT_CAST_DURATION = 15;
	/** The number of ticks taken to move into or out of the pose. */
	private static final int TRANSITION_TIME = 4;

	private final EntityLiving caster;
	/** Data parameter for the registry name of the last non-continuous spell, for as long as its pose is held. */
	private final DataParameter<String> instantSpell;

	/** Server-side only; the number of ticks until the non-continuous spell pose ends. */
	private int timer;

	// Client-side only
	private EnumAction action = EnumAction.NONE;
	private int transition;
	private int prevTransition;

	/**
	 * @param caster The entity this pose belongs to, must be an {@link ISpellCaster}.
	 * @param instantSpell A data parameter registered by the entity with the 'none' spell's registry name as its default.
	 */
	public CastingPose(EntityLiving caster, DataParameter<String> instantSpell){
		this.caster = caster;
		this.instantSpell = instantSpell;
	}

	/** Starts the pose for the given non-continuous spell. Continuous spells are picked up automatically. Server-side only. */
	public void start(Spell spell){
		this.caster.getDataManager().set(instantSpell, spell.getRegistryName().toString());
		this.timer = INSTANT_CAST_DURATION;
	}

	/** Must be called once per tick, on both sides. */
	public void update(){

		if(!caster.world.isRemote){
			if(timer > 0 && --timer == 0){
				caster.getDataManager().set(instantSpell, Spells.none.getRegistryName().toString());
			}
			return;
		}

		EnumAction current = getCurrentAction();

		prevTransition = transition;

		if(current != EnumAction.NONE){
			action = current;
			if(transition < TRANSITION_TIME) transition++;
		}else if(transition > 0){
			transition--; // Keep the old action until the caster is back in its normal pose
		}
	}

	private EnumAction getCurrentAction(){
		Spell spell = ((ISpellCaster)caster).getContinuousSpell();
		if(spell == null || spell == Spells.none) spell = Spell.get(caster.getDataManager().get(instantSpell));
		return spell == null ? EnumAction.NONE : spell.action;
	}

	/** Returns the action that determines which pose to use. Client-side only. */
	public EnumAction getAction(){
		return action;
	}

	/** Returns how far into the pose the caster is, from 0 (normal pose) to 1 (casting pose). Client-side only. */
	public float getProgress(float partialTicks){
		return (prevTransition + (transition - prevTransition) * partialTicks) / TRANSITION_TIME;
	}

}
