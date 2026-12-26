package electroblob.wizardry.loot;

import electroblob.wizardry.Wizardry;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.*;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Method;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Searches loaded death tables for possible drops without executing loot functions or rolling chances. */
public final class CreatureLootSearch {

	private static final Method GET_LOOT_TABLE = ObfuscationReflectionHelper.findMethod(EntityLiving.class,
			"func_184647_J", ResourceLocation.class);

	private CreatureLootSearch(){}

	public static EntityLiving nearest(EntityPlayer caster, double range, ItemStack sample){
		List<EntityLiving> mobs = caster.world.getEntitiesWithinAABB(EntityLiving.class,
				caster.getEntityBoundingBox().grow(range),
				mob -> mob.isEntityAlive() && mob.getDistanceSq(caster) < range * range);
		mobs.sort(Comparator.comparingDouble(mob -> mob.getDistanceSq(caster)));

		// Stop at the first match, so any table already exhausted by a nearer mob can be skipped.
		Set<ResourceLocation> visited = new HashSet<>();
		for(EntityLiving mob : mobs){
			if(sample.isEmpty()) return mob;
			try{
				ResourceLocation table = ObfuscationReflectionHelper.getPrivateValue(EntityLiving.class, mob, "field_184659_bA");
				if(table == null) table = (ResourceLocation)GET_LOOT_TABLE.invoke(mob);
				if(contains(caster.world.getLootTableManager(), table, sample.getItem(), visited)) return mob;
			}catch(ReflectiveOperationException e){
				Wizardry.logger.warn("Could not read loot table for " + mob.getClass().getName(), e);
			}
		}
		return null;
	}

	private static boolean contains(LootTableManager manager, ResourceLocation id, Item item, Set<ResourceLocation> visited){
		if(id == null || !visited.add(id)) return false;
		LootTable table = manager.getLootTableFromLocation(id);
		List<LootPool> pools = ObfuscationReflectionHelper.getPrivateValue(LootTable.class, table, "field_186466_c");
		for(LootPool pool : pools){
			List<LootEntry> entries = ObfuscationReflectionHelper.getPrivateValue(LootPool.class, pool, "field_186453_a");
			for(LootEntry entry : entries){
				if(entry instanceof LootEntryItem){
					Item drop = ObfuscationReflectionHelper.getPrivateValue(LootEntryItem.class, (LootEntryItem)entry, "field_186368_a");
					if(drop == item) return true;
				}else if(entry instanceof LootEntryTable){
					ResourceLocation child = ObfuscationReflectionHelper.getPrivateValue(LootEntryTable.class,
							(LootEntryTable)entry, "field_186371_a");
					if(contains(manager, child, item, visited)) return true;
				}
			}
		}
		return false;
	}
}
