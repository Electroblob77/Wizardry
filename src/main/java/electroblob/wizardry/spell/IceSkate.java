package electroblob.wizardry.spell;

import electroblob.wizardry.registry.WizardryPotions;
import electroblob.wizardry.util.ParticleBuilder;
import electroblob.wizardry.util.SpellModifiers;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;

public class IceSkate extends SpellBuff {

	public static final String GROUND_SPEED = "ground_speed_multiplier";
	public static final String ICE_SPEED = "ice_speed_multiplier";

	public IceSkate(){
		super("ice_skate", 0.5f, 0.9f, 1, () -> WizardryPotions.ice_skate);
		addProperties(GROUND_SPEED, ICE_SPEED);
		soundValues(0.7f, 1.2f, 0.4f);
	}

	@Override
	protected void spawnParticles(World world, EntityLivingBase caster, SpellModifiers modifiers){
		for(int i = 0; i < 20; i++){
			double angle = i * Math.PI / 10;
			double x = Math.cos(angle), z = Math.sin(angle);
			ParticleBuilder.create(ParticleBuilder.Type.SNOW).pos(caster.posX + x * 0.25, caster.posY + 0.08, caster.posZ + z * 0.25)
					.vel(x * 0.08, 0.04 + world.rand.nextDouble() * 0.08, z * 0.08).time(14).spawn(world);
		}
	}
}
