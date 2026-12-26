package electroblob.wizardry.potion;

import electroblob.wizardry.Wizardry;
import net.minecraft.util.ResourceLocation;

public class PotionIceSkate extends PotionMagicEffect implements ISyncedPotion {

	public PotionIceSkate(){
		super(false, 0, new ResourceLocation(Wizardry.MODID, "textures/spells/ice_skate.png"));
	}
}
