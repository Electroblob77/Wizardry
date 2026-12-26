package electroblob.wizardry.client;

import electroblob.wizardry.registry.Spells;
import electroblob.wizardry.registry.WizardryPotions;
import electroblob.wizardry.spell.IceSkate;
import electroblob.wizardry.util.ParticleBuilder;
import electroblob.wizardry.util.ParticleBuilder.Type;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(Side.CLIENT)
public final class IceSkateHandler {

	private static final Map<EntityPlayer, Vec3d> directions = new WeakHashMap<>();
	private static final double NORMAL_DRAG = 0.91 * 0.6;

	@SubscribeEvent
	public static void onPlayerTick(TickEvent.PlayerTickEvent event){
		EntityPlayer player = event.player;
		if(!player.world.isRemote || event.phase != TickEvent.Phase.END) return;

		PotionEffect effect = player.getActivePotionEffect(WizardryPotions.ice_skate);
		if(effect == null || !player.onGround || player.isRiding() || player.capabilities.isFlying
				|| player.isElytraFlying() || player.isInWater() || player.isInLava() || player.isOnLadder()
				|| player.isPotionActive(WizardryPotions.paralysis)){
			directions.remove(player);
			return;
		}

		// Only the controlling client simulates travel. Remote players use interpolated positions.
		if(player == Minecraft.getMinecraft().player){
			glide(player, effect.getAmplifier());
			player.cameraYaw = 0; // Skating glides, so there are no footsteps to bob the view
		}
		if(!player.isInvisible()) drawTracks(player);
	}

	private static void glide(EntityPlayer player, int amplifier){
		if(player.isSneaking()){
			player.motionX *= 0.25;
			player.motionZ *= 0.25;
			return;
		}

		// Vanilla has already applied friction for the block where this tick started.
		// Leave landing velocity alone until the first full tick on the ground.
		if(player.prevPosY > player.posY) return;
		BlockPos below = new BlockPos(player.prevPosX, player.prevPosY - 0.01, player.prevPosZ);
		IBlockState surface = player.world.getBlockState(below);
		double drag = 0.91 * surface.getBlock().getSlipperiness(surface, player.world, below, player);
		if(drag <= 0 || drag >= 1) return;

		boolean ice = surface.getBlock() == Blocks.ICE || surface.getBlock() == Blocks.PACKED_ICE
				|| surface.getBlock() == Blocks.FROSTED_ICE;
		double multiplier = Spells.ice_skate.getProperty(ice ? IceSkate.ICE_SPEED : IceSkate.GROUND_SPEED).doubleValue()
				+ 0.15 * amplifier;
		double acceleration = player.getAIMoveSpeed() * 0.98;
		double topSpeed = acceleration * multiplier / (1 - NORMAL_DRAG);
		// Travel adds acceleration before moving, scaled by inverse friction cubed.
		// Cap only the extra glide so external impulses such as knockback survive.
		double stride = acceleration * Math.pow(NORMAL_DRAG / drag, 3);
		double carry = topSpeed - stride;
		double speed = Math.hypot(player.motionX, player.motionZ);
		if(speed <= 0 || speed >= carry) return;
		boolean coasting = player.moveForward == 0 && player.moveStrafing == 0;
		double retention = ice ? 0.96 : 0.86;
		if(coasting) retention = ice ? 0.98 : 0.94;
		// Keep higher configured speeds reachable when friction would cancel out each stride.
		else retention = Math.max(retention, 1 - 0.9 * stride / topSpeed);
		double scale = Math.min(carry / speed, retention / drag);
		if(scale > 1){
			player.motionX *= scale;
			player.motionZ *= scale;
		}
	}

	private static void drawTracks(EntityPlayer player){
		double dx = player.posX - player.prevPosX, dz = player.posZ - player.prevPosZ;
		double speed = Math.hypot(dx, dz);
		if(speed > 1.5) return; // Teleport or network correction

		double yaw = Math.toRadians(player.rotationYaw);
		Vec3d direction = speed > 0.02 ? new Vec3d(dx / speed, 0, dz / speed)
				: new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3d previous = directions.put(player, direction);
		boolean spray = speed > 0.06 && (player.isSneaking() || previous != null && previous.dotProduct(direction) < 0.96);
		int steps = Math.max(1, (int)Math.ceil(speed / 0.14));

		for(int side = -1; side <= 1; side += 2){
			double x = player.posX + side * direction.z * 0.14;
			double z = player.posZ - side * direction.x * 0.14;
			double y = player.posY + 0.055;
			for(int i = 0; i < steps; i++){
				double t = (double)i / steps;
				ParticleBuilder.create(Type.SPARKLE).pos(x - dx * t, y, z - dz * t)
						.clr(0.55f, 0.91f, 1f).scale(0.8f).time(speed < 0.02 ? 4 : player.isSprinting() ? 22 : 15).spawn(player.world);
			}
			if(spray){
				for(int i = 0; i < 3; i++){
					double spread = side * (0.04 + player.getRNG().nextDouble() * 0.09);
					ParticleBuilder.create(Type.SNOW).pos(x, y, z)
							.vel(direction.z * spread - dx * 0.2, 0.05 + player.getRNG().nextDouble() * 0.09,
									-direction.x * spread - dz * 0.2).time(12).spawn(player.world);
				}
			}
		}
	}
}
