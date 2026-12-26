package electroblob.wizardry.spell;

import electroblob.wizardry.Settings;
import electroblob.wizardry.Wizardry;
import electroblob.wizardry.block.BlockCrystalOre;
import electroblob.wizardry.item.ItemArtefact;
import electroblob.wizardry.item.SpellActions;
import electroblob.wizardry.loot.CreatureLootSearch;
import electroblob.wizardry.registry.WizardryItems;
import electroblob.wizardry.util.BlockUtils;
import electroblob.wizardry.util.ParticleBuilder;
import electroblob.wizardry.util.RelativeFacing;
import electroblob.wizardry.util.SpellModifiers;
import net.minecraft.block.Block;
import net.minecraft.block.BlockOre;
import net.minecraft.block.BlockRedstoneOre;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public class Divination extends Spell {

	private static final float NUDGE_SPEED = 0.2f;
	private static final String TRACKING_RANGE = "tracking_range";
	private static final String SIGNAL = "divination_strength";
	private static final String DIRECTION = "divination_direction";

	public Divination(){
		super("divination", SpellActions.THRUST, false);
		addProperties(RANGE, TRACKING_RANGE);
	}

	/** A set of constants representing the different 'signal strengths' for the divination spell. In practical
	 * terms, this means different chat readouts and effects. */
	protected enum Strength {

		NOTHING("nothing", -1),
		WEAK("weak", 0),
		MODERATE("moderate", 0.25f),
		STRONG("strong", 0.5f),
		VERY_STRONG("very_strong", 0.75f);

		String key;
		float minWeight;

		Strength(String key, float minWeight){
			this.key = key;
			this.minWeight = minWeight;
		}

		protected static Strength forWeight(float weight){
			return Arrays.stream(values()).filter(s -> s.minWeight < weight).max(Comparator.naturalOrder()).orElse(NOTHING);
		}
	}

	// Packet-based casts return false on the client while waiting for the server. Consume the click
	// locally even during cooldown so Minecraft doesn't use the tracking sample in the other hand.
	public static boolean reservesOffhand(Spell spell, EntityPlayer player, EnumHand hand){
		return player.world.isRemote && spell instanceof Divination && hand == EnumHand.MAIN_HAND
				&& !player.getHeldItemOffhand().isEmpty()
				&& ItemArtefact.isArtefactActive(player, WizardryItems.charm_hounds_collar);
	}

	@Override
	public boolean cast(World world, EntityPlayer caster, EnumHand hand, int ticksInUse, SpellModifiers modifiers){

		// The cast packet carries the server's hint. Clients may not have the same mobs or loot tables loaded.
		if(world.isRemote){
			showHint(world, caster, Strength.values()[(int)modifiers.get(SIGNAL)], EnumFacing.byIndex((int)modifiers.get(DIRECTION)));
			return true;
		}

		double rangeMultiplier = modifiers.get(WizardryItems.range_upgrade);
		Vec3d target = null;
		Strength strength = Strength.NOTHING;
		if(ItemArtefact.isArtefactActive(caster, WizardryItems.charm_hounds_collar)){
			double radius = getProperty(TRACKING_RANGE).doubleValue() * rangeMultiplier * modifiers.get(SpellModifiers.POTENCY);
			EntityLiving mob = CreatureLootSearch.nearest(caster, radius, caster.getHeldItemOffhand());
			if(mob != null){
				target = mob.getEntityBoundingBox().getCenter();
				strength = Strength.forWeight((float)(1 - caster.getDistance(mob) / radius));
			}
		}else{
			double range = getProperty(RANGE).floatValue() * rangeMultiplier;
			BlockPos ore = findOre(world, caster, range, modifiers);
			if(ore != null){
				target = new Vec3d(ore).add(0.5, 0.5, 0.5);
				strength = Strength.forWeight(calculateWeight(world, caster, ore, range, modifiers));
			}
		}

		EnumFacing direction = target == null ? EnumFacing.DOWN : EnumFacing.getFacingFromVector(
				(float)(target.x - caster.posX), (float)(target.y - caster.posY - caster.getEyeHeight()), (float)(target.z - caster.posZ));
		modifiers.set(SIGNAL, strength.ordinal(), true);
		modifiers.set(DIRECTION, direction.getIndex(), true);
		caster.sendStatusMessage(new TextComponentTranslation("spell." + this.getUnlocalisedName() + "."
				+ strength.key, new TextComponentTranslation("spell." + this.getUnlocalisedName() + "."
				+ RelativeFacing.relativise(direction, caster).name)), false);
		return true;
	}

	private static BlockPos findOre(World world, EntityPlayer caster, double range, SpellModifiers modifiers){

		List<BlockPos> sphere = BlockUtils.getBlockSphere(caster.getPosition(), range);

		sphere.removeIf(b -> {
			Block block = world.getBlockState(b).getBlock();
			return !(block instanceof BlockOre
								|| block instanceof BlockRedstoneOre
								|| block instanceof BlockCrystalOre
								|| Settings.containsMetaBlock(Wizardry.settings.divinationOreWhitelist, world.getBlockState(b)));
		});

		return sphere.stream().max(Comparator.comparingDouble(b -> calculateWeight(world, caster, b, range, modifiers))).orElse(null);
	}

	private static void showHint(World world, EntityPlayer caster, Strength strength, EnumFacing direction){
		switch(strength){
			case MODERATE:
				spawnHintParticles(world, caster, 3, direction);
				break;
			case STRONG:
				spawnHintParticles(world, caster, 8, direction);
				break;
			case VERY_STRONG:
				spawnHintParticles(world, caster, 12, direction);
				caster.addVelocity(direction.getXOffset() * NUDGE_SPEED, direction.getYOffset() * NUDGE_SPEED,
						direction.getZOffset() * NUDGE_SPEED);
				break;
		}
	}

	private static void spawnHintParticles(World world, Entity caster, int count, EnumFacing direction){

		Vec3d vec = new Vec3d(caster.getPosition().offset(EnumFacing.UP).offset(direction, 2)).add(0.5, 0.5, 0.5);

		for(int i=0; i<count; i++){
			ParticleBuilder.create(ParticleBuilder.Type.FLASH, world.rand, vec.x, vec.y, vec.z, 0.7, false)
					.time(20 + world.rand.nextInt(5)).clr(0.6f + world.rand.nextFloat() * 0.4f,
					0.6f + world.rand.nextFloat() * 0.4f, 0.6f + world.rand.nextFloat() * 0.4f).scale(0.3f).spawn(world);
		}
	}

	protected static float calculateWeight(World world, EntityPlayer caster, BlockPos pos, double range, SpellModifiers modifiers){

		Block block = world.getBlockState(pos).getBlock();
		// On a non-sorcery wand, the value of the ore has no effect on its weight
		float weightModifier = modifiers.get(SpellModifiers.POTENCY) - 1;

		// xp is a decent way of determining the 'value' of a block
		// There is a degree of randomness associated with it though...
		float xp = block.getExpDrop(world.getBlockState(pos), world, pos, 0);
		// For some reason smelting gives a lot less than mining, hence the multiplying by 4
		if(xp == 0) xp = 4 * FurnaceRecipes.instance().getSmeltingExperience(new ItemStack(block));

		// By my (rather rough) calculations, this should mean that using a master sorcerer wand, an iron ore block
		// and a diamond ore block just under twice as far away as the iron ore should have about the same weight
		return (float)(1 - caster.getDistance(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)/range + 0.2 * weightModifier * xp);
	}

}
