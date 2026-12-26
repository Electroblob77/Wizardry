package electroblob.wizardry.entity.construct;

import electroblob.wizardry.registry.Spells;
import electroblob.wizardry.spell.Spell;
import electroblob.wizardry.util.BlockUtils;
import electroblob.wizardry.util.EntityUtils;
import electroblob.wizardry.util.MagicDamage;
import electroblob.wizardry.util.MagicDamage.DamageType;
import electroblob.wizardry.util.ParticleBuilder;
import electroblob.wizardry.util.ParticleBuilder.Type;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.MobEffects;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** The origin stays fixed. Each strip of the widening front tracks its own ground height. */
public class EntityAvalanche extends EntityMagicConstruct {

	private static final double SPEED = 0.55;
	private static final int BLOCKED = Integer.MIN_VALUE;
	private final Set<UUID> struck = new HashSet<>();
	private Vec3d forward;
	private int[] floors;
	private Vec3d[] previousFront, front;
	private float radius;
	private int duration;

	public EntityAvalanche(World world){
		super(world);
		// The visible front moves away from the construct's fixed origin.
		ignoreFrustumCheck = true;
	}

	public Vec3d direction(){ return forward; }
	public int frontSize(){ return front == null ? 0 : front.length; }

	public Vec3d frontPoint(int index, float partial){
		Vec3d point = front[index];
		if(point == null || previousFront == null || previousFront[index] == null) return point;
		Vec3d from = previousFront[index];
		return from.add(point.subtract(from).scale(partial));
	}

	public double crestHeight(double lane, double age){
		double growth = Math.max(0, Math.min(1, Math.min(age / 6, (lifetime - age) / 4)));
		double roll = 0.88 + 0.12 * Math.cos(age * 0.42 + lane * 6) + 0.08 * Math.sin(lane * 17 - age * 0.29);
		return (2.55 - 1.15 * lane * lane) * growth * roll;
	}

	public void launch(float yaw, float range, float radius, int duration){
		double angle = Math.toRadians(yaw);
		forward = new Vec3d(-Math.sin(angle), 0, Math.cos(angle));
		this.radius = radius;
		this.duration = duration;
		lifetime = Math.max(1, (int)Math.ceil(range / SPEED));
		floors = new int[2 * Math.min(24, (int)Math.ceil(radius / 0.8)) + 1];
		Arrays.fill(floors, (int)Math.floor(posY + 0.5));
	}

	// A wave is transient. Never restart it from the beginning when a chunk reloads.
	@Override public boolean writeToNBTOptional(NBTTagCompound tag){ return false; }

	@Override
	public void writeSpawnData(ByteBuf data){
		super.writeSpawnData(data);
		data.writeDouble(forward.x).writeDouble(forward.z).writeFloat(radius).writeInt(ticksExisted);
		data.writeInt(floors.length);
		for(int floor : floors) data.writeInt(floor);
	}

	@Override
	public void readSpawnData(ByteBuf data){
		super.readSpawnData(data);
		forward = new Vec3d(data.readDouble(), 0, data.readDouble());
		radius = data.readFloat();
		ticksExisted = data.readInt();
		floors = new int[data.readInt()];
		for(int i = 0; i < floors.length; i++) floors[i] = data.readInt();
	}

	@Override
	public void onUpdate(){
		super.onUpdate();
		if(isDead || floors == null || (!world.isRemote && getCaster() == null)){
			setDead();
			return;
		}
		double width = radius * Math.min(1, ticksExisted * SPEED / 7);
		if(world.isRemote){
			previousFront = front;
			front = new Vec3d[floors.length];
		}
		Set<EntityLivingBase> contacts = new HashSet<>();
		boolean moving = false;
		for(int i = 0; i < floors.length; i++){
			if(floors[i] == BLOCKED) continue;
			double lane = floors.length == 1 ? 0 : 2.0 * i / (floors.length - 1) - 1;
			double offset = lane * width;
			double distance = ticksExisted * SPEED - Math.abs(offset) * 0.32;
			double x = posX + forward.x * distance + forward.z * offset;
			double z = posZ + forward.z * distance - forward.x * offset;
			BlockPos base = new BlockPos(x, floors[i] - 1, z);
			Integer floor = world.isBlockLoaded(base) ? BlockUtils.getNearestFloor(world, base, 1) : null;
			if(floor == null || world.getBlockState(new BlockPos(x, floor + 1, z)).getMaterial().blocksMovement()){
				if(world.isRemote) burst(x, floors[i], z);
				floors[i] = BLOCKED;
				continue;
			}
			floors[i] = floor;
			moving = true;
			if(world.isRemote){
				front[i] = new Vec3d(x - posX, floor - posY, z - posZ);
				if(ticksExisted == lifetime) burst(x, floor, z);
				if(ticksExisted >= 6 || i % 2 == 0) spray(x, floor, z, lane);
			}else{
				Vec3d crest = new Vec3d(x, floor + 0.9, z);
				AxisAlignedBB front = new AxisAlignedBB(x - 0.8, floor - 0.2, z - 0.8, x + 0.8, floor + 2.2, z + 0.8);
				for(EntityLivingBase target : world.getEntitiesWithinAABB(EntityLivingBase.class, front)){
					if(!contacts.contains(target) && world.rayTraceBlocks(crest, target.getEntityBoundingBox().getCenter(),
							false, true, false) == null) contacts.add(target);
				}
			}
		}
		if(!moving) setDead();
		for(EntityLivingBase target : contacts) sweep(target);
	}

	private void sweep(EntityLivingBase target){
		if(target == getCaster() || !isValidTarget(target) || MagicDamage.isEntityImmune(DamageType.FROST, target)) return;
		if(struck.add(target.getUniqueID())){
			float damage = Spells.avalanche.getProperty(Spell.DAMAGE).floatValue() * damageMultiplier;
			target.attackEntityFrom(MagicDamage.causeIndirectMagicDamage(this, getCaster(), DamageType.FROST), damage);
		}
		target.addPotionEffect(new PotionEffect(MobEffects.SLOWNESS, duration, 2));
		if(EntityUtils.canEntityBeMoved(getCaster(), target)){
			target.motionX = forward.x * SPEED;
			target.motionZ = forward.z * SPEED;
			if(target.onGround) target.motionY = 0.24;
			target.velocityChanged = true;
		}
	}

	private void burst(double x, double y, double z){
		for(int i = 0; i < 5; i++){
			Vec3d velocity = new Vec3d(world.rand.nextGaussian() * 0.14, world.rand.nextDouble() * 0.32,
					world.rand.nextGaussian() * 0.14);
			ParticleBuilder.create(i == 0 ? Type.CLOUD : Type.SNOW).pos(x, y + 0.5, z)
					.vel(velocity).scale(2).time(18 + world.rand.nextInt(10)).spawn(world);
		}
	}

	private void spray(double x, double y, double z, double lane){
		double height = crestHeight(lane, ticksExisted);
		Vec3d crest = new Vec3d(x, y + height, z);
		Vec3d drift = forward.scale(0.16);
		ParticleBuilder.create(Type.CLOUD).pos(crest).vel(drift.add(0, 0.05, 0))
				.clr(0.88f, 0.96f, 1f).scale(1.15f).time(10).spawn(world);
		if(ticksExisted % 2 == 0){
			Vec3d spray = new Vec3d(forward.z * lane, 0, -forward.x * lane).scale(0.18);
			ParticleBuilder.create(Type.CLOUD).pos(x, y + 0.35, z).vel(spray.add(forward.scale(-0.04)))
					.clr(0.7f, 0.87f, 1f).scale(1.5f).time(18).spawn(world);
		}
		ParticleBuilder.create(Type.SNOW).pos(x, y + 0.25, z).vel(forward.scale(0.35).add(0, 0.18 + world.rand.nextDouble() * 0.2, 0))
				.scale(2).time(16).spawn(world);
		if(world.rand.nextBoolean()){
			ParticleBuilder.create(Type.ICE).pos(crest).vel(drift.add(0, 0.15, 0)).scale(1.5f).time(12).spawn(world);
		}
		world.spawnParticle(EnumParticleTypes.BLOCK_CRACK, x, y + 0.4, z, drift.x, 0.18, drift.z, Block.getStateId(Blocks.SNOW.getDefaultState()));
	}
}
