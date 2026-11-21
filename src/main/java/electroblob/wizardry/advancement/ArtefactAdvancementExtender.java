package electroblob.wizardry.advancement;

import electroblob.wizardry.Wizardry;
import electroblob.wizardry.item.ItemArtefact;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.EnchantmentPredicate;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.NBTPredicate;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * Automatically extends the {@code ebwizardry:all_artefacts} advancement with a criterion for every registered
 * artefact that doesn't already have one, so that artefacts added by addons (which all extend {@link ItemArtefact})
 * are tracked by it too, without addons having to do anything themselves - the advancement's JSON only lists
 * wizardry's own artefacts, since there's no way for addons to contribute criteria to it via resources alone.
 * <p></p>
 * This only ever adds criteria, keyed by the artefact's full registry name (wizardry's own criteria, keyed by bare
 * path, are left untouched) - it never touches the advancement's requirements, so completing the "Collect them
 * all!" challenge still only requires wizardry's own artefacts, exactly as before. The main purpose of this is to
 * let {@link electroblob.wizardry.loot.UndiscoveredArtefactCondition} work out whether an addon artefact has
 * already been obtained, the same way it already can for wizardry's own artefacts.
 * <p></p>
 * This must run before any player logs in this server session, since per-player advancement progress and trigger
 * listeners are both derived from the advancement's criteria map at that point; {@link FMLServerStartingEvent} is
 * early enough (it fires after all items are registered, and before any player joins).
 *
 * @author WinDanesz
 * @since Wizardry 4.3.20
 */
public final class ArtefactAdvancementExtender {

	private ArtefactAdvancementExtender(){} // No instances!

	public static void extend(FMLServerStartingEvent event){

		if(!Wizardry.settings.autoExtendArtefactAdvancement) return;

		Advancement advancement = event.getServer().getAdvancementManager()
				.getAdvancement(new ResourceLocation(Wizardry.MODID, "all_artefacts"));

		if(advancement == null) return;

		Map<String, Criterion> criteria = new HashMap<>(advancement.getCriteria());
		boolean changed = false;

		for(Item item : Item.REGISTRY){

			if(!(item instanceof ItemArtefact)) continue;

			String path = item.getRegistryName().getPath();
			String fullName = item.getRegistryName().toString();

			// Wizardry's own artefacts already have a criterion keyed by their bare path; don't touch those, and
			// don't add a duplicate if this item somehow already has one keyed by its full name
			if(criteria.containsKey(path) || criteria.containsKey(fullName)) continue;

			criteria.put(fullName, criterionFor(item));
			changed = true;
		}

		if(changed){
			ObfuscationReflectionHelper.setPrivateValue(Advancement.class, advancement, criteria, "field_192080_e");
			Wizardry.logger.info("Extended the all_artefacts advancement with criteria for addon artefacts");
		}
	}

	private static Criterion criterionFor(Item item){

		ItemPredicate predicate = new ItemPredicate(item, null, MinMaxBounds.UNBOUNDED, MinMaxBounds.UNBOUNDED,
				new EnchantmentPredicate[0], null, NBTPredicate.ANY);

		InventoryChangeTrigger.Instance instance = new InventoryChangeTrigger.Instance(MinMaxBounds.UNBOUNDED,
				MinMaxBounds.UNBOUNDED, MinMaxBounds.UNBOUNDED, new ItemPredicate[]{predicate});

		return new Criterion(instance);
	}

}
