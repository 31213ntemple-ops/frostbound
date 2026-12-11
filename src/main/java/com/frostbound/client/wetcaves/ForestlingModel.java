package com.frostbound.client.wetcaves;

import com.frostbound.Frostbound;
import com.frostbound.client.blockbench.BlockbenchEntityModel;
import com.frostbound.wetcaves.WetCaves;
import com.frostbound.wetcaves.mobs.ForestlingEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * The Forestling: a moss-backed frog of the forest floor with a bud growing from its back. It crawls, legs in
 * diagonal pairs; before a hop it squats with its haunches coiled and its eyes narrowed, then flies stretched out,
 * hind legs kicked back; before spitting it rears back as its throat sac swells and the bud opens, then snaps
 * forward with its jaw flung wide. Its throat pulses and it blinks while it waits. All of it is the project's
 * animations ({@code tools/WetCaveMobModels.java}), played by its synced action.
 */
public class ForestlingModel extends BlockbenchEntityModel<ForestlingEntity> {
	public static final Identifier ID = Frostbound.id("forestling");
	/** Ticks the hop's tell, and the spit, take (as the entity times them). */
	static final float HOP_TELL_TICKS = 8, SPIT_TICKS = 8;
	private final ModelPart head;
	private float tickDelta;

	public ForestlingModel(ModelPart root) {
		super(root, ID);
		this.head = part("head");
	}

	@Override
	public void animateModel(ForestlingEntity entity, float limbAngle, float limbDistance, float tickDelta) {
		this.tickDelta = tickDelta;
		super.animateModel(entity, limbAngle, limbDistance, tickDelta);
	}

	@Override
	protected void pose(ForestlingEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
		this.head.yaw = headYaw * MathHelper.RADIANS_PER_DEGREE * 0.5f;
		this.head.pitch = headPitch * MathHelper.RADIANS_PER_DEGREE * 0.4f;
		int action = e.action();
		float t = Math.max(0, e.actionAge + this.tickDelta);
		// The idle and the crawl stay under everything but the hop (its legs are the hop's own).
		if (action != ForestlingEntity.HOP) {
			playAt("idle", age / 20f, 1);
			float walk = MathHelper.clamp(limbDistance * 1.6f, 0, 1);
			playAt("walk", limbAngle / 6f * animation("walk").lengthInSeconds(), walk);
		}
		switch (action) {
			case ForestlingEntity.HOP_TELL -> playAt("hop_tell", seconds("hop_tell", t / HOP_TELL_TICKS), 1);
			case ForestlingEntity.HOP -> playAt("hop", Math.min(t / 20f, animation("hop").lengthInSeconds()), 1);
			case ForestlingEntity.SPIT_TELL -> playAt("spit_tell", seconds("spit_tell", t / Math.max(1, WetCaves.options().forestlingSpitTellTicks)), 1);
			case ForestlingEntity.SPIT -> playAt("spit", seconds("spit", t / SPIT_TICKS), 1);
			default -> {
			}
		}
	}

	/** {@code progress} (0 to 1) of an animation's length, in seconds. */
	private float seconds(String name, float progress) {
		return MathHelper.clamp(progress, 0, 1) * animation(name).lengthInSeconds();
	}
}
