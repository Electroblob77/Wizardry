package electroblob.wizardry.client.gui;

import electroblob.wizardry.Wizardry;
import electroblob.wizardry.client.DrawingUtils;
import electroblob.wizardry.data.WizardData;
import electroblob.wizardry.item.ItemSpellBook;
import electroblob.wizardry.registry.WizardryItems;
import electroblob.wizardry.spell.Spell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMerchant;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ContainerMerchant;
import net.minecraft.inventory.InventoryMerchant;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.village.MerchantRecipe;
import net.minecraft.village.MerchantRecipeList;
import net.minecraftforge.client.event.GuiContainerEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@EventBusSubscriber(Side.CLIENT)
public class WizardTradeTweaksHandler {

	private static final ResourceLocation NEW_SPELL_ICON = new ResourceLocation(Wizardry.MODID, "textures/gui/container/new_spell_indicator.png");

	private static final int ICON_WIDTH = 8;
	private static final int ICON_HEIGHT = 8;

	private static final int ANIMATION_FRAMES = 4;
	private static final int ANIMATION_FRAME_TIME = 2; // In ticks
	private static final int ANIMATION_PERIOD = 40; // In frame durations

	/** Reflected into {@link InventoryMerchant}{@code #currentRecipeIndex}, which trade GUIs that replace GuiMerchant
	 * also set, unlike its next/previous buttons. */
	private static final Field currentRecipeIndex = ObfuscationReflectionHelper.findField(InventoryMerchant.class, "field_70473_e");

	private static final Map<Class<?>, Optional<Method>> offerPositionMethods = new HashMap<>();

	// Brute-force fix for crystals not showing up when a wizard is given a spell book in the trade GUI.
	@SubscribeEvent
	public static void onGuiDrawForegroundEvent(GuiContainerEvent.DrawForeground event){

		if(event.getGuiContainer() instanceof GuiMerchant){

			GuiMerchant gui = (GuiMerchant)event.getGuiContainer();
			// Note that gui.getMerchant() returns an NpcMerchant, not an EntityWizard.
			MerchantRecipeList trades = gui.getMerchant().getRecipes(Minecraft.getMinecraft().player);

			if(trades == null) return;

			// Using == the specific item rather than instanceof because that's how trades do it.
			if(gui.inventorySlots.getSlot(0).getStack().getItem() == WizardryItems.spell_book
					|| gui.inventorySlots.getSlot(1).getStack().getItem() == WizardryItems.spell_book){

				for(MerchantRecipe trade : trades){
					if(trade.getItemToBuy().getItem() == WizardryItems.spell_book && trade.getSecondItemToBuy().isEmpty()){
						Slot slot = gui.inventorySlots.getSlot(2);
						// It still doesn't look quite right because the slot highlight is behind the item, but it'll do
						// until/unless I find a better solution.
						DrawingUtils.drawItemAndTooltip(gui, trade.getItemToSell(), slot.xPos, slot.yPos, event.getMouseX(), event.getMouseY(),
								gui.getSlotUnderMouse() == slot);
					}
				}
			}

			// New spell indicators
			if(gui.inventorySlots instanceof ContainerMerchant){

				EntityPlayer player = Minecraft.getMinecraft().player;
				int tradeIndex = getTradeIndex((ContainerMerchant)gui.inventorySlots);

				// Can't use getCurrentRecipe because that only gets updated when the correct items are given
				if(tradeIndex >= 0 && tradeIndex < trades.size() // Seems to happen with certain mods' GUIs
						&& isUndiscoveredSpell(player, trades.get(tradeIndex).getItemToSell())){
					Slot result = gui.inventorySlots.getSlot(2);
					// GuiMerchant's preview of the trade sits above the result slot; replacement GUIs get the result slot's corner
					if(gui.getClass() == GuiMerchant.class){
						drawNewSpellIcon(player, result.xPos + 14, result.yPos - 17);
					}else{
						// Nothing to mark while the result slot is empty, as those GUIs show no preview
						if(result.getHasStack()) drawNewSpellIcon(player, result.xPos + 11, result.yPos - 3);
					}
				}

				// Trade GUIs that list every offer, such as Sisyphus Backport's, can say where each offer's result is drawn
				Method offerPosition = getOfferPositionMethod(gui.getClass());
				if(offerPosition != null){
					for(int i = 0; i < trades.size(); i++){
						if(isUndiscoveredSpell(player, trades.get(i).getItemToSell())){
							int[] position = getOfferPosition(offerPosition, gui, i);
							if(position != null) drawNewSpellIcon(player, position[0] + 10, position[1]);
						}
					}
				}
			}
		}
	}

	private static boolean isUndiscoveredSpell(EntityPlayer player, ItemStack stack){
		if(!(stack.getItem() instanceof ItemSpellBook)) return false;
		Spell spell = Spell.byMetadata(stack.getMetadata());
		return Wizardry.settings.discoveryMode && !player.isCreative() && Wizardry.proxy.shouldDisplayDiscovered(spell, stack)
				&& WizardData.get(player) != null && !WizardData.get(player).hasSpellBeenDiscovered(spell);
	}

	private static void drawNewSpellIcon(EntityPlayer player, int x, int y){

		RenderHelper.enableGUIStandardItemLighting();
		GlStateManager.color(1, 1, 1);
		Minecraft.getMinecraft().renderEngine.bindTexture(NEW_SPELL_ICON);
		GlStateManager.pushMatrix();
		GlStateManager.translate(0, 0, 200); // In front of the items, behind tooltips

		int frame = Math.max(player.ticksExisted / ANIMATION_FRAME_TIME % ANIMATION_PERIOD - (ANIMATION_PERIOD - ANIMATION_FRAMES), 0);
		DrawingUtils.drawTexturedRect(x, y, 0, frame * ICON_HEIGHT, ICON_WIDTH, ICON_HEIGHT, ICON_WIDTH, ICON_HEIGHT * ANIMATION_FRAMES);

		GlStateManager.popMatrix();
		RenderHelper.disableStandardItemLighting();
	}

	@Nullable
	private static Method getOfferPositionMethod(Class<?> guiClass){
		return offerPositionMethods.computeIfAbsent(guiClass, c -> {
			try{
				Method method = c.getMethod("getOfferResultPosition", int.class);
				return Optional.ofNullable(method.getReturnType() == int[].class ? method : null);
			}catch(NoSuchMethodException e){
				return Optional.empty();
			}
		}).orElse(null);
	}

	@Nullable
	private static int[] getOfferPosition(Method method, GuiMerchant gui, int index){
		try{
			return (int[])method.invoke(gui, index);
		}catch(ReflectiveOperationException e){
			return null;
		}
	}

	private static int getTradeIndex(ContainerMerchant container){
		try{
			return currentRecipeIndex.getInt(container.getMerchantInventory());
		}catch(IllegalAccessException e){
			return -1;
		}
	}

}
