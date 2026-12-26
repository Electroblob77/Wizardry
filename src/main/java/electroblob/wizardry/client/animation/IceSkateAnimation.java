package electroblob.wizardry.client.animation;

import electroblob.wizardry.registry.WizardryPotions;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;

public class IceSkateAnimation extends Animation {

	public IceSkateAnimation(){
		super("ice_skate");
	}

	@Override
	public boolean shouldDisplay(EntityPlayer player, boolean firstPerson){
		return !firstPerson && player.isPotionActive(WizardryPotions.ice_skate) && player.onGround
				&& !player.isRiding() && !player.capabilities.isFlying && !player.isElytraFlying()
				&& !player.isInWater() && !player.isInLava() && !player.isOnLadder()
				&& !player.isPotionActive(WizardryPotions.paralysis);
	}

	@Override
	public void setRotationAngles(EntityPlayer player, ModelBiped model, float partialTicks, boolean firstPerson){
		// Use the interpolated walk cycle at a slower cadence for long, alternating strokes.
		float phase = (player.limbSwing - player.limbSwingAmount * (1 - partialTicks)) * 0.28f;
		float speed = player.prevLimbSwingAmount + (player.limbSwingAmount - player.prevLimbSwingAmount) * partialTicks;
		float stroke = MathHelper.sin(phase) * speed;
		poseLeg(model.bipedLeftLeg, 1, stroke, player.isSneaking());
		poseLeg(model.bipedRightLeg, -1, -stroke, player.isSneaking());
	}

	private static void poseLeg(ModelRenderer leg, int side, float stroke, boolean braking){
		ModelRendererExtended skate = (ModelRendererExtended)leg;
		if(braking){
			// Snowplough stop with heels apart and toes angled inward.
			skate.setRotation(0, side * 0.28f, -side * 0.16f);
			return;
		}
		// Push backwards and out while the supporting skate stays almost flat.
		float push = Math.max(0, stroke);
		float glide = Math.max(0, -stroke);
		skate.setRotation(0.29f * push - 0.08f * glide, -side * (0.06f + 0.34f * push),
				-side * (0.04f + 0.32f * push));
	}
}
