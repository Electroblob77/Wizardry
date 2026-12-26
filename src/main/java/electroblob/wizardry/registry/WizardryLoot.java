package electroblob.wizardry.registry;

import electroblob.wizardry.Wizardry;
import electroblob.wizardry.constants.Element;
import electroblob.wizardry.loot.DiscoveryModeCondition;
import electroblob.wizardry.loot.EvilWizardSpellBookCondition;
import electroblob.wizardry.loot.RandomSpell;
import electroblob.wizardry.loot.UndiscoveredArtefactCondition;
import electroblob.wizardry.loot.WizardSpell;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootEntry;
import net.minecraft.world.storage.loot.LootEntryItem;
import net.minecraft.world.storage.loot.LootEntryTable;
import net.minecraft.world.storage.loot.LootPool;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraft.world.storage.loot.RandomValueRange;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraft.world.storage.loot.conditions.LootConditionManager;
import net.minecraft.world.storage.loot.functions.LootFunction;
import net.minecraft.world.storage.loot.functions.LootFunctionManager;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.apache.commons.lang3.ArrayUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Class responsible for registering wizardry's loot functions and loot tables. Also handles loot injection and the
 * standard weighting.
 *
 * @author Electroblob
 * @since Wizardry 1.0
 */
@Mod.EventBusSubscriber
public final class WizardryLoot {

	//public static final String FROM_SPAWNER_NBT_FLAG = "fromSpawner";

	public static final ResourceLocation[] RUINED_SPELL_BOOK_LOOT_TABLES = Arrays.stream(Element.values())
			.filter(e -> e != Element.MAGIC)
			.map(e -> new ResourceLocation(Wizardry.MODID, "gameplay/imbuement_altar/ruined_spell_book_" + e.getName()))
			.toArray(ResourceLocation[]::new);

	public static final ResourceLocation ICE_WRAITH_LOOT_TABLE = new ResourceLocation(Wizardry.MODID, "entities/ice_wraith");
	private static final ResourceLocation MOB_ADDITIONS_LOOT_TABLE = new ResourceLocation(Wizardry.MODID, "entities/mob_additions");
	private static final ResourceLocation EVIL_WIZARD_LOOT_TABLE = new ResourceLocation(Wizardry.MODID, "entities/evil_wizard");

	private static final ResourceLocation UNCOMMON_ARTEFACTS_TABLE = new ResourceLocation(Wizardry.MODID, "subsets/uncommon_artefacts");
	private static final ResourceLocation RARE_ARTEFACTS_TABLE = new ResourceLocation(Wizardry.MODID, "subsets/rare_artefacts");
	private static final ResourceLocation EPIC_ARTEFACTS_TABLE = new ResourceLocation(Wizardry.MODID, "subsets/epic_artefacts");

	/** Every item that has an entry in one of wizardry's artefact subset loot tables, including those injected by
	 * addons; filled in as the tables load (which happens before the server starting event). */
	private static final Map<String, Set<Item>> ARTEFACT_LOOT_ITEMS = new LinkedHashMap<>();

	private WizardryLoot(){} // No instances!

	/** Returns every item found in wizardry's artefact subset loot tables the last time they were loaded, whether
	 * or not it extends {@link electroblob.wizardry.item.ItemArtefact} (addons may use their own artefact classes). */
	public static Set<Item> getArtefactLootItems(){
		Set<Item> items = new LinkedHashSet<>();
		ARTEFACT_LOOT_ITEMS.values().forEach(items::addAll);
		return Collections.unmodifiableSet(items);
	}

	/** Called from the preInit method in the main mod class to register the custom dungeon loot. */
	public static void register(){

		/* Loot tables work as follows: Minecraft goes through each pool in turn. For each pool, it does a certain
		 * number of rolls, which can either be set to always be one number or a random number from a range. Each roll,
		 * it generates one stack of a single random entry in that pool, weighted according to the weights of the
		 * entries. Functions allow properties of that stack (stack size, damage, nbt) to be set, and even allow it to
		 * be replaced dynamically with a completely different item (though there's very little point in doing that as
		 * it could be achieved just as easily with more entries, which makes me think it would be bad practice). You
		 * can also use conditions to control whether an entry or pool is used at all, which is mostly for mob drops
		 * under specific conditions, but one of them is simply a random chance, meaning you could use it to make a pool
		 * that only gets rolled sometimes. All in all, this can get rather confusing, because stackable items can have
		 * 5 stages of randomness applied to them at once: a random chance for the pool, a random number of rolls for
		 * the pool, the weighted random chance of choosing that particular entry, a random chance for that entry, and a
		 * random stack size, and that's before you take functions into account.
		 *
		 * ...oh, and entries can be entire loot tables in themselves, allowing for potentially infinite levels of
		 * randomness. Yeah. */

		// Always registers the loot tables, but only injects the additions into vanilla if the appropriate option is
		// enabled in the config (see WizardryEventHandler).
		LootFunctionManager.registerFunction(new RandomSpell.Serializer());
		LootFunctionManager.registerFunction(new WizardSpell.Serializer());
		LootConditionManager.registerCondition(new DiscoveryModeCondition.Serializer());
		LootConditionManager.registerCondition(new EvilWizardSpellBookCondition.Serializer());
		LootConditionManager.registerCondition(new UndiscoveredArtefactCondition.Serializer());
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "chests/wizard_tower"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "chests/obelisk"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "chests/shrine"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "chests/dungeon_additions"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "chests/jungle_dispenser_additions"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "subsets/elemental_crystals"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "subsets/wizard_armour"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "subsets/arcane_tomes"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "subsets/wand_upgrades"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "subsets/uncommon_artefacts"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "subsets/rare_artefacts"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "subsets/epic_artefacts"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "entities/evil_wizard"));
		LootTableList.register(ICE_WRAITH_LOOT_TABLE);
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "entities/mob_additions"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "gameplay/fishing/junk_additions"));
		LootTableList.register(new ResourceLocation(Wizardry.MODID, "gameplay/fishing/treasure_additions"));
		for(ResourceLocation location : RUINED_SPELL_BOOK_LOOT_TABLES) LootTableList.register(location);

	}

	@SubscribeEvent
	public static void onLootTableLoadEvent(LootTableLoadEvent event){
		// General dungeon loot
		if(Arrays.asList(Wizardry.settings.lootInjectionLocations).contains(event.getName())){
			event.getTable().addPool(getAdditive(Wizardry.MODID + ":chests/dungeon_additions", Wizardry.MODID + "_additional_dungeon_loot"));
		}
		// Jungle temple dispensers
		if(event.getName().toString().matches("minecraft:chests/jungle_temple_dispenser")){
			event.getTable().addPool(getAdditive(Wizardry.MODID + ":chests/jungle_dispenser_additions", Wizardry.MODID + "_additional_dispenser_loot"));
		}
		// Mob drops
		if (Wizardry.settings.injectMobDrops) {
			// Let's hope mods will play nice and store their entity loot tables under 'entities' or 'entity'
			// If not, packmakers will have to sort it out themselves using the whitelist/blacklist
			if (Arrays.asList(Wizardry.settings.mobLootTableWhitelist).contains(event.getName())) {
				event.getTable().addPool(getAdditive(Wizardry.MODID + ":entities/mob_additions", Wizardry.MODID + "_additional_mob_drops"));
				Wizardry.logger.info("Added wizardry mob drops to loot table {} (explicitly whitelisted)", event.getName());

			// Note the parentheses here - without them, a loot table path containing "entity" (but not "entities")
			// would always match regardless of the blacklist, due to operator precedence
			} else if (!Arrays.asList(Wizardry.settings.mobLootTableBlacklist).contains(event.getName())
					&& (event.getName().getPath().contains("entities") || event.getName().getPath().contains("entity"))) {
				// Get the filename of the loot table json, for well-behaved mods this will be the entity name
				String[] split = event.getName().getPath().split("/");
				String entityName = split[split.length - 1];

				EntityEntry entry = ForgeRegistries.ENTITIES.getValue(new ResourceLocation(entityName));
				if (entry == null) {
					return; // If this is true it didn't work :(
				}
				Class entityClass = entry.getEntityClass();

				if (EnumCreatureType.MONSTER.getCreatureClass().isAssignableFrom(entityClass)) {
					event.getTable().addPool(getAdditive(Wizardry.MODID + ":entities/mob_additions", Wizardry.MODID + "_additional_mob_drops"));
					Wizardry.logger.info("Added wizardry mob drops to loot table {} (auto-detected as a hostile mob)", event.getName());
				}
			}
		}
		// Fishing loot
		// This works slightly differently in that it modifies the existing pools rather than adding new ones
		// This is because you are supposed to only catch one item at a time!
		if(event.getName().toString().matches("minecraft:gameplay/fishing/junk")){
			// The first (and in this case, only) vanilla loot pool is named "main"
			event.getTable().getPool("main").addEntry(getAdditiveEntry(Wizardry.MODID + ":gameplay/fishing/junk_additions", 4));
		}else if(event.getName().toString().matches("minecraft:gameplay/fishing/treasure")){
			event.getTable().getPool("main").addEntry(getAdditiveEntry(Wizardry.MODID + ":gameplay/fishing/treasure_additions", 1));
		}
		// Addon spell book items (see Settings#additionalSpellBookItems) - these piggyback on wizardry's own spell
		// book drop pools, so they're automatically subject to the same whitelist/blacklist and toggles
		if(event.getName().equals(MOB_ADDITIONS_LOOT_TABLE)){
			addAdditionalSpellBookEntries(event.getTable().getPool("wizardry"));
		}else if(event.getName().equals(EVIL_WIZARD_LOOT_TABLE)){
			addAdditionalSpellBookEntries(event.getTable().getPool("rare"));
		}
	}

	/** Adds an {@link UndiscoveredArtefactCondition} to every item entry in wizardry's three artefact subset
	 * loot tables, biasing them away from artefacts the player already has (by the amount set with the
	 * {@code artefactUndiscoveredBias} config option). Runs at {@link EventPriority#LOWEST}
	 * so that it fires after addons (AncientSpellcraft, WizardryUtils, etc.) have injected their own artefact
	 * entries into the same pools, meaning this covers addon artefacts too without them having to do anything. */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onArtefactPoolLoaded(LootTableLoadEvent event){

		String poolName;

		if(event.getName().equals(UNCOMMON_ARTEFACTS_TABLE)) poolName = "uncommon_artefacts";
		else if(event.getName().equals(RARE_ARTEFACTS_TABLE)) poolName = "rare_artefacts";
		else if(event.getName().equals(EPIC_ARTEFACTS_TABLE)) poolName = "epic_artefacts";
		else return;

		// Replace this pool's previous entries even if the pool was removed on reload.
		Set<Item> items = new LinkedHashSet<>();
		ARTEFACT_LOOT_ITEMS.put(poolName, items);
		LootPool pool = event.getTable().getPool(poolName);
		if(pool == null) return;

		List<LootEntry> entries = ObfuscationReflectionHelper.getPrivateValue(LootPool.class, pool, "field_186453_a");

		for(int i = 0; i < entries.size(); i++){

			LootEntry entry = entries.get(i);
			if(!(entry instanceof LootEntryItem)) continue;

			LootCondition[] conditions = ObfuscationReflectionHelper.getPrivateValue(LootEntry.class, entry, "field_186366_e");
			Item item = ObfuscationReflectionHelper.getPrivateValue(LootEntryItem.class, (LootEntryItem)entry, "field_186368_a");

			// Remembered so ArtefactAdvancementExtender can track these too, whatever class they are
			items.add(item);

			// Don't stack another one on if this entry already has one (e.g. a resource reload, or an addon that
			// opted in by hand in its own loot table)
			if(Arrays.stream(conditions).anyMatch(c -> c instanceof UndiscoveredArtefactCondition)) continue;

			LootFunction[] functions = ObfuscationReflectionHelper.getPrivateValue(LootEntryItem.class, (LootEntryItem)entry, "field_186369_b");
			int weight = ObfuscationReflectionHelper.getPrivateValue(LootEntry.class, entry, "field_186364_c");
			int quality = ObfuscationReflectionHelper.getPrivateValue(LootEntry.class, entry, "field_186365_d");

			LootCondition[] newConditions = (LootCondition[])ArrayUtils.add(conditions,
					new UndiscoveredArtefactCondition(item)); // Bias comes from the config

			entries.set(i, new LootEntryItem(item, weight, quality, functions, newConditions, entry.getEntryName()));
		}
	}

	/** Adds a weighted {@link LootEntryItem} to the given pool for each entry in
	 * {@link electroblob.wizardry.Settings#additionalSpellBookItems} whose item is actually registered (i.e.
	 * belongs to a mod that is installed); entries for items that cannot be found are silently skipped. */
	private static void addAdditionalSpellBookEntries(LootPool pool){
		if(pool == null) return;
		for(Map.Entry<ResourceLocation, Integer> entry : Wizardry.settings.additionalSpellBookItems.entrySet()){
			Item item = ForgeRegistries.ITEMS.getValue(entry.getKey());
			if(item == null){
				Wizardry.logger.warn("Configured additional spell book item {} could not be found, skipping (is the mod it belongs to installed?)", entry.getKey());
				continue;
			}
			pool.addEntry(new LootEntryItem(item, entry.getValue(), 0, new LootFunction[0], new LootCondition[0],
					Wizardry.MODID + "_additional_spell_book_" + entry.getKey().getPath()));
		}
	}

	private static LootPool getAdditive(String entryName, String poolName){
		return new LootPool(new LootEntry[]{getAdditiveEntry(entryName, 1)}, new LootCondition[0],
				new RandomValueRange(1), new RandomValueRange(0, 1), Wizardry.MODID + "_" + poolName);
	}

	private static LootEntryTable getAdditiveEntry(String name, int weight){
		return new LootEntryTable(new ResourceLocation(name), weight, 0, new LootCondition[0],
				Wizardry.MODID + "_additive_entry");
	}

//	@SubscribeEvent
//	public static void onLivingSpawnEvent(LivingSpawnEvent.SpecialSpawn event){
//		if(event.getSpawner() != null) event.getEntityLiving().getEntityData().setBoolean(FROM_SPAWNER_NBT_FLAG, true);
//	}

}
