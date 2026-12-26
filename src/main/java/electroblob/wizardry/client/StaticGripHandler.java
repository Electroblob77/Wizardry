package electroblob.wizardry.client;

import electroblob.wizardry.Wizardry;
import electroblob.wizardry.potion.PotionStaticGrip;
import electroblob.wizardry.registry.WizardryPotions;
import electroblob.wizardry.util.ParticleBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovementInput;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(Side.CLIENT)
public final class StaticGripHandler {

	private static final Map<EntityPlayer, Grip> grips = new WeakHashMap<>();

	private static class Grip {
		EnumFacing wall;
		int jumpDelay;
		Vec3d previous = Vec3d.ZERO, tilt = Vec3d.ZERO, start = Vec3d.ZERO, target = Vec3d.ZERO;
		int ticks;

		void animate(){
			previous = tilt;
			Vec3d next = wall == null ? Vec3d.ZERO : new Vec3d(wall.getDirectionVec());
			if(!next.equals(target)){
				start = tilt;
				target = next;
				ticks = 0;
			}
			if(ticks < 8){
				double t = ++ticks / 8.0;
				tilt = start.add(target.subtract(start).scale(t * t * (3 - 2 * t)));
			}
		}

		Vec3d sample(double partial){
			return previous.add(tilt.subtract(previous).scale(partial));
		}
	}

	@SubscribeEvent(priority = EventPriority.LOW)
	public static void onInput(InputUpdateEvent event){
		EntityPlayer player = event.getEntityPlayer();
		if(player != Minecraft.getMinecraft().player || !PotionStaticGrip.canGrip(player)) return;
		Grip grip = grips.computeIfAbsent(player, p -> new Grip());
		if(grip.jumpDelay > 0){
			grip.jumpDelay--;
			return;
		}

		MovementInput input = event.getMovementInput();
		double yaw = Math.toRadians(player.rotationYaw);
		double x = input.moveStrafe * Math.cos(yaw) - input.moveForward * Math.sin(yaw);
		double z = input.moveForward * Math.cos(yaw) + input.moveStrafe * Math.sin(yaw);
		double speed = (0.18 + 0.03 * Math.min(4, player.getActivePotionEffect(WizardryPotions.static_grip).getAmplifier()))
				/ Math.max(1, Math.hypot(x, z));

		if(grip.wall != null && !PotionStaticGrip.touching(player, grip.wall)){
			// Let vanilla movement carry us over the lip instead of snapping back down.
			grip.wall = null;
			return;
		}
		if(grip.wall == null){
			if(input.jump) return;
			double best = 0.05;
			for(EnumFacing side : EnumFacing.Plane.HORIZONTAL){
				double into = x * side.getXOffset() + z * side.getZOffset();
				if(into > best && PotionStaticGrip.touching(player, side)){
					grip.wall = side;
					best = into;
				}
			}
		}
		if(grip.wall == null) return;

		int nx = grip.wall.getXOffset(), nz = grip.wall.getZOffset();
		double up = x * nx + z * nz;
		if(player.onGround && up <= 0 && !input.jump){
			grip.wall = null;
			return;
		}
		player.fallDistance = 0;
		if(input.jump){
			player.motionX = -nx * 0.32;
			player.motionZ = -nz * 0.32;
			player.motionY = 0.36;
			grip.wall = null;
			grip.jumpDelay = 6;
			input.jump = false;
		}else{
			// Rotate the component into the wall upwards, preserving sideways movement.
			player.motionX = input.sneak ? 0 : (x - nx * up) * speed;
			player.motionZ = input.sneak ? 0 : (z - nz * up) * speed;
			player.motionY = input.sneak ? 0 : x == 0 && z == 0 ? -0.06 : up * speed;
		}
		// Travel still handles gravity and block collisions, but must not add input twice.
		input.moveForward = input.moveStrafe = 0;
	}

	@SubscribeEvent
	public static void onTick(TickEvent.PlayerTickEvent event){
		EntityPlayer player = event.player;
		if(!player.world.isRemote || event.phase != TickEvent.Phase.END) return;
		boolean active = PotionStaticGrip.canGrip(player);
		if(!active && !grips.containsKey(player)) return;
		Grip grip = grips.computeIfAbsent(player, p -> new Grip());
		double dy = player.posY - player.prevPosY;
		if(!active){
			grip.wall = null;
			grip.jumpDelay = 0;
		}else if(player != Minecraft.getMinecraft().player){
			// Observers only have interpolated positions and the synced potion.
			if(player.onGround || grip.wall != null && !PotionStaticGrip.touching(player, grip.wall)) grip.wall = null;
			if(!player.onGround && grip.wall == null && (player.isSneaking() || dy > 0.01)){
				for(EnumFacing side : EnumFacing.Plane.HORIZONTAL){
					if(PotionStaticGrip.touching(player, side)){
						grip.wall = side;
						break;
					}
				}
			}
		}
		grip.animate();
		if(!active && grip.previous.equals(Vec3d.ZERO) && grip.tilt.equals(Vec3d.ZERO)) grips.remove(player);
		if(grip.wall == null) return;

		// Vanilla limb swing only measures horizontal displacement.
		float vertical = (float)Math.min(1, Math.abs(dy) * 4);
		if(vertical > player.limbSwingAmount){
			float extra = (vertical - player.limbSwingAmount) * 0.4f;
			player.limbSwingAmount += extra;
			player.limbSwing += extra;
		}
		if(!player.isInvisible() && player.ticksExisted % 2 == 0){
			int x = grip.wall.getXOffset(), z = grip.wall.getZOffset();
			double side = player.ticksExisted % 4 == 0 ? 0.17 : -0.17;
			Vec3d contact = player.getPositionVector().add(x * 0.29 + z * side, 0.6, z * 0.29 - x * side);
			ParticleBuilder.create(ParticleBuilder.Type.LIGHTNING).pos(contact)
					.target(contact.add(-x * 0.12, 0.22, -z * 0.12)).time(3).spawn(player.world);
			ParticleBuilder.create(ParticleBuilder.Type.SPARK).pos(contact).spawn(player.world);
		}
	}

	// At 90 degrees the player's local up points away from the wall. Move the
	// feet to the collision box edge and raise them clear of the ground.
	private static void rotate(Vec3d tilt, int sign){
		double amount = tilt.length();
		if(amount > 0.00001){
			GlStateManager.rotate((float)(sign * 90 * amount), (float)(-tilt.z / amount), 0, (float)(tilt.x / amount));
		}
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onCamera(EntityViewRenderEvent.CameraSetup event){
		Minecraft mc = Minecraft.getMinecraft();
		if(!Wizardry.settings.staticGripCamera || event.getEntity() != mc.player) return;
		Grip grip = grips.get(mc.player);
		if(grip == null) return;
		Vec3d tilt = grip.sample(event.getRenderPartialTicks());
		if(tilt.lengthSquared() == 0) return;

		// Apply Forge's view angles first, then the inverse player transform in
		// world space. Vanilla subtracts eye height immediately after this event.
		GlStateManager.rotate(event.getRoll(), 0, 0, 1);
		GlStateManager.rotate(event.getPitch(), 1, 0, 0);
		GlStateManager.rotate(event.getYaw(), 0, 1, 0);
		event.setRoll(0);
		event.setPitch(0);
		event.setYaw(0);
		double eye = mc.player.getEyeHeight();
		GlStateManager.translate(0, -eye, 0);
		rotate(tilt, -1);
		double radius = mc.player.width / 2;
		GlStateManager.translate(-radius * tilt.x, eye - 0.6 * tilt.length(), -radius * tilt.z);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void beforeRender(RenderPlayerEvent.Pre event){
		EntityPlayer player = event.getEntityPlayer();
		Grip grip = grips.get(player);
		if(grip == null) return;
		Vec3d tilt = grip.sample(event.getPartialRenderTick());
		double radius = player.width / 2;
		GlStateManager.pushMatrix();
		GlStateManager.translate(event.getX() + radius * tilt.x, event.getY() + 0.6 * tilt.length(), event.getZ() + radius * tilt.z);
		rotate(tilt, 1);
		GlStateManager.translate(-event.getX(), -event.getY(), -event.getZ());
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void afterRender(RenderPlayerEvent.Post event){
		if(grips.containsKey(event.getEntityPlayer())) GlStateManager.popMatrix();
	}
}
