package electroblob.wizardry.potion;

import electroblob.wizardry.Wizardry;
import electroblob.wizardry.registry.WizardryPotions;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

@Mod.EventBusSubscriber
public class PotionStaticGrip extends PotionMagicEffect implements ISyncedPotion {

	public PotionStaticGrip(){
		super(false, 0, new ResourceLocation(Wizardry.MODID, "textures/spells/static_grip.png"));
	}

	public static boolean canGrip(EntityPlayer player){
		return player.isEntityAlive() && player.isPotionActive(WizardryPotions.static_grip)
				&& !player.capabilities.isFlying && !player.isRiding() && !player.isElytraFlying()
				&& !player.isPlayerSleeping() && !player.isInWater() && !player.isInLava()
				&& !player.isPotionActive(WizardryPotions.paralysis);
	}

	public static boolean touching(EntityPlayer player, EnumFacing wall){
		// Shrink vertically so floors and ceilings never count as a wall.
		AxisAlignedBB body = player.getEntityBoundingBox().grow(0, -0.02, 0);
		return !player.world.getCollisionBoxes(player, body.offset(wall.getXOffset() * 0.045, 0,
				wall.getZOffset() * 0.045)).isEmpty();
	}

	@SubscribeEvent
	public static void onPlayerTick(TickEvent.PlayerTickEvent event){
		EntityPlayer player = event.player;
		if(player.world.isRemote || event.phase != TickEvent.Phase.START || !canGrip(player)) return;
		if(!player.isSneaking() && player.posY <= player.prevPosY) return;
		for(EnumFacing wall : EnumFacing.Plane.HORIZONTAL){
			if(touching(player, wall)){
				player.fallDistance = 0;
				return;
			}
		}
	}
}
