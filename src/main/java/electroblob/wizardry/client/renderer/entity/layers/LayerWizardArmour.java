package electroblob.wizardry.client.renderer.entity.layers;

import electroblob.wizardry.client.animation.ModelRendererExtended;
import electroblob.wizardry.client.model.ModelWizard;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Armour layer for wizards. Armour models set their own rotation angles, so without this the sleeves of a wizard's robes
 * would stay in their normal position when the wizard raises its arms to cast a spell.
 */
public class LayerWizardArmour extends LayerBipedArmor {

	private final ModelWizard wizardModel;
	/** The armour models that were posed for the wizard currently being rendered. */
	private final List<ModelBiped> posedModels = new ArrayList<>();

	public LayerWizardArmour(RenderLivingBase<?> renderer, ModelWizard wizardModel){
		super(renderer);
		this.wizardModel = wizardModel;
	}

	@Override
	public void doRenderLayer(EntityLivingBase wizard, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, float scale){

		super.doRenderLayer(wizard, limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch, scale);

		// Armour models are shared with everything else that wears the same armour, so they must be reset afterwards
		for(ModelBiped model : posedModels){
			((ModelRendererExtended)model.bipedRightArm).resetRotation();
			((ModelRendererExtended)model.bipedLeftArm).resetRotation();
		}

		posedModels.clear();
	}

	@Override
	protected ModelBiped getArmorModelHook(EntityLivingBase wizard, ItemStack stack, EntityEquipmentSlot slot, ModelBiped defaultModel){

		ModelBiped model = super.getArmorModelHook(wizard, stack, slot, defaultModel);

		if(wizardModel.isCasting()){
			model.bipedRightArm = copyRotation(model, model.bipedRightArm, wizardModel.bipedRightArm);
			model.bipedLeftArm = copyRotation(model, model.bipedLeftArm, wizardModel.bipedLeftArm);
			posedModels.add(model);
		}

		return model;
	}

	private static ModelRenderer copyRotation(ModelBiped model, ModelRenderer box, ModelRenderer source){
		ModelRendererExtended wrapped = ModelRendererExtended.wrap(model, box);
		wrapped.setRotation(source.rotateAngleX, source.rotateAngleY, source.rotateAngleZ);
		return wrapped;
	}

}
