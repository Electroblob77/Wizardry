package electroblob.wizardry.client.renderer.entity;

import electroblob.wizardry.entity.construct.EntityAvalanche;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

/** A single snow bank lofted along the terrain samples of the advancing wave. */
public class RenderSnowFront extends Render<EntityAvalanche> {

	private static final ResourceLocation SNOW = new ResourceLocation("textures/blocks/snow.png");

	// Cross-section from the leading foot, around the overhanging lip, down the trailing slope.
	// Forward offset, relative height, amount of white mixed into the shaded blue base.
	private static final double[][] PROFILE = {
			{0.42, -0.08, 0.42}, {0.27, 0.14, 0.26}, {-0.05, 0.37, 0.08},
			{-0.14, 0.57, 0.22}, {0.04, 0.72, 0.57}, {0.35, 0.73, 0.82},
			{0.49, 0.81, 0.95}, {0.32, 0.94, 1}, {0.02, 1, 1},
			{-0.42, 0.91, 0.86}, {-0.83, 0.65, 0.62}, {-1.14, 0.42, 0.44},
			{-1.62, 0.24, 0.58}, {-2.12, 0.09, 0.35}, {-2.45, -0.06, 0.18}
	};

	public RenderSnowFront(RenderManager manager){
		super(manager);
	}

	@Override
	protected ResourceLocation getEntityTexture(EntityAvalanche wave){
		return SNOW;
	}

	@Override
	public void doRender(EntityAvalanche wave, double x, double y, double z, float yaw, float partial){
		int count = wave.frontSize();
		double age = wave.ticksExisted - 1 + partial;
		if(count < 2 || age <= 0 || age >= wave.lifetime) return;

		bindEntityTexture(wave);
		GlStateManager.pushMatrix();
		GlStateManager.translate(x, y, z);
		GlStateManager.disableLighting();
		GlStateManager.disableCull();
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		Tessellator tess = Tessellator.getInstance();
		BufferBuilder buffer = tess.getBuffer();
		buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
		Vec3d previous = null;
		double previousHeight = 0;
		for(int i = 0; i < count; i++){
			Vec3d point = wave.frontPoint(i, partial);
			if(point == null){
				previous = null;
				continue;
			}
			double lane = 2.0 * i / (count - 1) - 1;
			double height = wave.crestHeight(lane, age);
			// Collapse the ends into the powder, including at breaks caused by walls.
			if(previous == null || i == count - 1 || wave.frontPoint(i + 1, partial) == null) height *= 0.18;
			if(previous != null){
				for(int j = 0; j < PROFILE.length - 1; j++){
					vertex(buffer, previous, wave.direction(), previousHeight, i - 1, j, age);
					vertex(buffer, point, wave.direction(), height, i, j, age);
					vertex(buffer, point, wave.direction(), height, i, j + 1, age);
					vertex(buffer, previous, wave.direction(), previousHeight, i - 1, j + 1, age);
				}
			}
			previous = point;
			previousHeight = height;
		}
		tess.draw();
		GlStateManager.shadeModel(GL11.GL_FLAT);
		GlStateManager.enableCull();
		GlStateManager.enableLighting();
		GlStateManager.popMatrix();
	}

	private void vertex(BufferBuilder buffer, Vec3d base, Vec3d forward, double height, int strip, int row, double age){
		double[] section = PROFILE[row];
		double depth = section[0] * height * 0.52;
		float white = (float)section[2];
		// Scroll one continuous snow texture up the back and over the crest.
		buffer.pos(base.x + forward.x * depth, base.y + section[1] * height, base.z + forward.z * depth)
				.tex(strip * 0.48, row * 0.21 + age * 0.075)
				.color(0.31f + white * 0.69f, 0.65f + white * 0.35f, 0.89f + white * 0.11f, 1f).endVertex();
	}
}
