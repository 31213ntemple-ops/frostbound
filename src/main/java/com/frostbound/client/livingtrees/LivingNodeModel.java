package com.frostbound.client.livingtrees;

import com.frostbound.Frostbound;
import com.frostbound.client.blockbench.BlockbenchEntityModel;
import com.frostbound.livingtrees.LivingNodeEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * The living node's model (src/main/blockbench/entity/living_node.bbmodel, made by tools/LivingNodeModel.java),
 * posed in code: the eye breathes and turns to look at whoever is nearest, the motes circle it, the shards sway; while
 * it ruptures the motes whirl, the shards splay out and the eye stares straight ahead.
 */
public class LivingNodeModel extends BlockbenchEntityModel<LivingNodeEntity> {
	public static final Identifier ID = Frostbound.id("living_node");

	private final ModelPart eye;
	private final ModelPart motes;
	private final ModelPart shards;
	/** Set by the renderer each frame: where to look (tilts of the eye, radians) and how far through the rupture. */
	float lookPitch, lookRoll, rupture;

	public LivingNodeModel(ModelPart root) {
		super(root, ID);
		this.eye = part("eye");
		this.motes = part("motes");
		this.shards = part("shards");
	}

	@Override
	protected void pose(LivingNodeEntity node, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
		float breathe = 1.0f + 0.07f * MathHelper.sin(age * 0.16f);
		this.eye.xScale = this.eye.yScale = this.eye.zScale = breathe + this.rupture * 0.25f;
		float settle = 1.0f - this.rupture;
		this.eye.pitch = this.lookPitch * settle;
		this.eye.roll = this.lookRoll * settle;
		this.motes.yaw = age * (0.05f + this.rupture * 0.5f);
		this.motes.pivotY -= MathHelper.sin(age * 0.1f) * 0.6f;
		this.shards.yaw = MathHelper.sin(age * 0.05f) * 0.08f;
		this.shards.xScale = this.shards.zScale = 1.0f + this.rupture * 0.6f;
	}
}
