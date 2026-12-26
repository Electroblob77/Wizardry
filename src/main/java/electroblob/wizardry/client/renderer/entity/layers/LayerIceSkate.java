package electroblob.wizardry.client.renderer.entity.layers;

import electroblob.wizardry.registry.WizardryPotions;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.util.ResourceLocation;

public class LayerIceSkate implements LayerRenderer<EntityPlayer> {

	private static final ResourceLocation ICE = new ResourceLocation("textures/blocks/ice_packed.png");
	private final RenderLivingBase<EntityPlayer> renderer;
	private final ModelRenderer skate;
	private final ModelRenderer armouredSkate;

	public LayerIceSkate(RenderLivingBase<EntityPlayer> renderer){
		this.renderer = renderer;
		ModelBase model = new ModelBase(){};
		skate = makeSkate(model, 0.35f);
		armouredSkate = makeSkate(model, 1.08f);
	}

	private static ModelRenderer makeSkate(ModelBase model, float padding){
		ModelRenderer skate = new ModelRenderer(model, 0, 0).setTextureSize(16, 16);
		// Leave the boot visible between the ankle band and sole.
		skate.addBox(-2, 7.5f, -2, 4, 1, 4, padding);
		skate.setTextureOffset(0, 5).addBox(-2, 11 - padding, -2, 4, 1, 4, padding);
		// Extend the runner beyond the heel and curl it up over the toe.
		skate.setTextureOffset(0, 7).addBox(-0.5f, 11.8f, -3.5f, 1, 1, 7);
		skate.setTextureOffset(4, 2).addBox(-0.5f, 10.5f, -4, 1, 2, 1, 0.05f);
		return skate;
	}

	@Override
	public void doRenderLayer(EntityPlayer player, float limbSwing, float limbSwingAmount, float partialTicks,
			float ageInTicks, float netHeadYaw, float headPitch, float scale){
		if(player.isInvisible() || !player.isPotionActive(WizardryPotions.ice_skate)
				|| !(renderer.getMainModel() instanceof ModelBiped)) return;

		ModelBiped model = (ModelBiped)renderer.getMainModel();
		ModelRenderer boot = player.getItemStackFromSlot(EntityEquipmentSlot.FEET).isEmpty() ? skate : armouredSkate;
		renderer.bindTexture(ICE);
		GlStateManager.pushMatrix();
		if(model.isChild){
			GlStateManager.scale(0.5f, 0.5f, 0.5f);
			GlStateManager.translate(0, 24 * scale, 0);
		}else if(player.isSneaking()){
			GlStateManager.translate(0, 0.2f, 0);
		}
		renderSkate(model.bipedLeftLeg, boot, scale);
		renderSkate(model.bipedRightLeg, boot, scale);
		GlStateManager.popMatrix();
	}

	private static void renderSkate(ModelRenderer leg, ModelRenderer boot, float scale){
		if(!leg.showModel || leg.isHidden) return;
		GlStateManager.pushMatrix();
		leg.postRender(scale);
		boot.render(scale);
		GlStateManager.popMatrix();
	}

	@Override
	public boolean shouldCombineTextures(){
		return false;
	}
}
