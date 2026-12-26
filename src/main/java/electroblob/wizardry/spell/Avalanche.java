package electroblob.wizardry.spell;

import electroblob.wizardry.entity.construct.EntityAvalanche;
import electroblob.wizardry.item.SpellActions;
import electroblob.wizardry.registry.WizardryItems;
import electroblob.wizardry.util.SpellModifiers;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;

public class Avalanche extends Spell {

	public Avalanche(){
		super("avalanche", SpellActions.POINT_DOWN, false);
		addProperties(RANGE, EFFECT_RADIUS, DAMAGE, EFFECT_DURATION);
		soundValues(1.6f, 0.9f, 0.1f);
	}

	@Override public boolean requiresPacket(){ return false; }

	@Override
	public boolean cast(World world, EntityPlayer caster, EnumHand hand, int ticksInUse, SpellModifiers modifiers){
		if(!caster.onGround) return false;
		if(!world.isRemote){
			EntityAvalanche wave = new EntityAvalanche(world);
			wave.setPosition(caster.posX, caster.posY, caster.posZ);
			wave.setCaster(caster);
			wave.damageMultiplier = modifiers.get(SpellModifiers.POTENCY);
			wave.launch(caster.rotationYaw, getProperty(RANGE).floatValue() * modifiers.get(WizardryItems.range_upgrade),
					getProperty(EFFECT_RADIUS).floatValue() * modifiers.get(WizardryItems.blast_upgrade),
					(int)(getProperty(EFFECT_DURATION).floatValue() * modifiers.get(WizardryItems.duration_upgrade)));
			if(!world.spawnEntity(wave)) return false;
		}
		playSound(world, caster, ticksInUse, -1, modifiers);
		return true;
	}
}
