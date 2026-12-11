package com.frostbound.client.wetcaves;

import com.frostbound.client.blockbench.BlockbenchModels;
import com.frostbound.wetcaves.mobs.TreeMobEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.animation.Animation;
import net.minecraft.client.render.entity.animation.Keyframe;
import net.minecraft.client.render.entity.animation.Transformation;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The base of the Wet Caves' humanoid models: a Blockbench model built on the vanilla biped's parts
 * ({@code tools/WetCaveMobModels.java}), so armour, held items and the walk work as on any zombie, with each mob's
 * own pieces (moss, antlers, robes...) found by name ({@link #part}) and posed per action in {@link #pose}.
 *
 * Every frame all parts go back to how they were modelled, the biped poses its limbs (arms by what's in the hands:
 * an axe, a charged crossbow, a raised shield, a drawn bow), then {@link #pose} adds the mob's own moves. The moves
 * are the project's Blockbench animations (its Animate tab), played three ways:
 * <ul>
 *   <li>{@link #loop}: a looping animation added on top (the idle breathing, the overgrowth swaying);</li>
 *   <li>{@link #walkCycle}: a looping animation in step with the biped's legs, as strong as the walk is fast;</li>
 *   <li>{@link #move}: a move (a tell, an attack, a recovery) played over its length as the action runs, which takes
 *   the parts it keys over from the biped's pose (blending in over its first ticks), except the head, which it turns
 *   on top of where the mob is looking.</li>
 * </ul>
 */
public abstract class TreeMobModel<T extends HostileEntity> extends BipedEntityModel<T> {
	/** Ticks a move takes to blend in from (and back out to) the biped's pose. */
	protected static final float BLEND_TICKS = 3;
	private static final Set<String> LOOKING = Set.of("head", "hat");

	protected final ModelPart root;
	protected final Identifier id;
	protected float tickDelta;
	private final Map<String, ModelPart> parts = new HashMap<>();
	private final Vector3f vec = new Vector3f();

	protected TreeMobModel(ModelPart root, Identifier id) {
		super(root);
		this.root = root;
		this.id = id;
	}

	/** A bone by its Blockbench name, anywhere in the model. */
	protected ModelPart part(String name) {
		ModelPart found = this.parts.get(name);
		if (found == null) {
			found = this.root.hasChild(name) ? this.root.getChild(name) : this.root.traverse().filter(p -> p.hasChild(name)).findFirst()
					.map(p -> p.getChild(name)).orElseThrow(() -> new IllegalArgumentException(this.id + " has no bone called " + name));
			this.parts.put(name, found);
		}
		return found;
	}

	/** A bone that may not be there (null if not). */
	protected ModelPart optional(String name) {
		try {
			return part(name);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	@Override
	public void animateModel(T entity, float limbAngle, float limbDistance, float tickDelta) {
		this.tickDelta = tickDelta;
		this.rightArmPose = armPose(entity, Hand.MAIN_HAND);
		this.leftArmPose = armPose(entity, Hand.OFF_HAND);
		super.animateModel(entity, limbAngle, limbDistance, tickDelta);
	}

	/** The arm's pose from what's in that hand (the mobs are right-handed). */
	static ArmPose armPose(LivingEntity entity, Hand hand) {
		ItemStack stack = entity.getStackInHand(hand);
		if (stack.isEmpty()) {
			return ArmPose.EMPTY;
		}
		if (entity.isUsingItem() && entity.getActiveHand() == hand) {
			return switch (stack.getUseAction()) {
				case BLOCK -> ArmPose.BLOCK;
				case BOW -> ArmPose.BOW_AND_ARROW;
				case CROSSBOW -> ArmPose.CROSSBOW_CHARGE;
				case SPEAR -> ArmPose.THROW_SPEAR;
				case TOOT_HORN -> ArmPose.TOOT_HORN;
				default -> ArmPose.ITEM;
			};
		}
		if (stack.isOf(Items.CROSSBOW) && CrossbowItem.isCharged(stack)) {
			return ArmPose.CROSSBOW_HOLD;
		}
		return ArmPose.ITEM;
	}

	@Override
	public void setAngles(T entity, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
		this.root.traverse().forEach(p -> {
			p.resetTransform();
			p.xScale = 1;
			p.yScale = 1;
			p.zScale = 1;
		});
		super.setAngles(entity, limbAngle, limbDistance, age, headYaw, headPitch);
		this.pose(entity, limbAngle, limbDistance, age, headYaw, headPitch);
		this.hat.copyTransform(this.head);
	}

	/**
	 * What every mob does under its moves: its {@code stance} (always on), its {@code idle} (breathing, the overgrowth
	 * stirring) and its {@code walk}, in step with the legs.
	 */
	protected void base(float limbAngle, float limbDistance, float age) {
		if (has("stance")) {
			loop("stance", 0, 1);
		}
		if (has("idle")) {
			loop("idle", age / 20f, 1);
		}
		if (has("walk")) {
			walkCycle("walk", limbAngle, limbDistance);
		}
	}

	/** The {@code attack} animation, added on top while the mob swings its arm. */
	protected void attack() {
		if (this.handSwingProgress > 0 && has("attack")) {
			Animation attack = animation("attack");
			apply(attack, this.handSwingProgress * attack.lengthInSeconds(), 1);
		}
	}

	/** The mob's own posing, after the biped's. */
	protected abstract void pose(T entity, float limbAngle, float limbDistance, float age, float headYaw, float headPitch);

	protected static int action(LivingEntity entity) {
		return entity instanceof TreeMobEntity mob ? mob.action() : TreeMobEntity.IDLE;
	}

	/** Ticks (with the frame's fraction) since its action began. */
	protected float actionTicks(LivingEntity entity) {
		return entity instanceof TreeMobEntity mob ? mob.actionAge + this.tickDelta : 0;
	}

	/** How far into its current action it is, 0 to 1 over {@code ticks}. */
	protected float progress(LivingEntity entity, float ticks) {
		return MathHelper.clamp(actionTicks(entity) / Math.max(1, ticks), 0, 1);
	}

	/** Smooth in and out. */
	protected static float ease(float t) {
		return t * t * (3 - 2 * t);
	}

	protected static float lerp(float t, float from, float to) {
		return from + (to - from) * t;
	}

	// ---- Blockbench animations ----

	protected boolean has(String animation) {
		return BlockbenchModels.animations(this.id).containsKey(animation);
	}

	protected Animation animation(String name) {
		Animation animation = BlockbenchModels.animations(this.id).get(name);
		if (animation == null) {
			throw new IllegalArgumentException(this.id + " has no animation called " + name + " (it has "
					+ BlockbenchModels.animations(this.id).keySet() + ")");
		}
		return animation;
	}

	/** A looping animation added on top, at {@code seconds} into it, {@code weight} strong (1 as authored). */
	protected void loop(String name, float seconds, float weight) {
		if (weight > 0.001f) {
			apply(animation(name), seconds, weight);
		}
	}

	/**
	 * A looping walk added on top, in step with the biped's legs (one loop a stride: right leg back at the start, left
	 * leg back halfway), as strong as the mob is walking.
	 */
	protected void walkCycle(String name, float limbAngle, float limbDistance) {
		Animation walk = animation(name);
		float stride = MathHelper.TAU / 0.6662f;
		loop(name, limbAngle / stride * walk.lengthInSeconds(), MathHelper.clamp(limbDistance * 1.4f, 0, 1));
	}

	/**
	 * A move: {@code name} at {@code progress} (0 to 1) of its length, taking the parts it keys (all but the head)
	 * over from the biped's pose by {@code blend} (0 to 1).
	 */
	protected void move(String name, float progress, float blend) {
		Animation animation = animation(name);
		float seconds = MathHelper.clamp(progress, 0, 1) * animation.lengthInSeconds();
		if (blend <= 0.001f) {
			return;
		}
		for (Map.Entry<String, List<Transformation>> entry : animation.boneAnimations().entrySet()) {
			ModelPart part = part(entry.getKey());
			float px = part.pivotX, py = part.pivotY, pz = part.pivotZ, pitch = part.pitch, yaw = part.yaw, roll = part.roll;
			if (LOOKING.contains(entry.getKey())) {
				// Turned on top of where it's looking; placed (and scaled) as the move says.
				part.resetTransform();
				part.xScale = 1;
				part.yScale = 1;
				part.zScale = 1;
				animate(part, entry.getValue(), seconds, 1);
				part.pivotX = lerp(blend, px, part.pivotX);
				part.pivotY = lerp(blend, py, part.pivotY);
				part.pivotZ = lerp(blend, pz, part.pivotZ);
				part.pitch = pitch + blend * part.pitch;
				part.yaw = yaw + blend * part.yaw;
				part.roll = roll + blend * part.roll;
				continue;
			}
			float sx = part.xScale, sy = part.yScale, sz = part.zScale;
			part.resetTransform();
			part.xScale = 1;
			part.yScale = 1;
			part.zScale = 1;
			animate(part, entry.getValue(), seconds, 1);
			part.pivotX = lerp(blend, px, part.pivotX);
			part.pivotY = lerp(blend, py, part.pivotY);
			part.pivotZ = lerp(blend, pz, part.pivotZ);
			part.pitch = lerp(blend, pitch, part.pitch);
			part.yaw = lerp(blend, yaw, part.yaw);
			part.roll = lerp(blend, roll, part.roll);
			part.xScale = lerp(blend, sx, part.xScale);
			part.yScale = lerp(blend, sy, part.yScale);
			part.zScale = lerp(blend, sz, part.zScale);
		}
	}

	/**
	 * A move timed by its action: {@code name} played over {@code ticks} from the action's start, blending in over
	 * its first {@link #BLEND_TICKS} (and, when {@code blendOut}, back out over its last ones).
	 */
	protected void moveFor(LivingEntity entity, String name, float ticks, boolean blendOut) {
		float t = actionTicks(entity);
		float blend = MathHelper.clamp(t / BLEND_TICKS, 0, 1);
		if (blendOut) {
			blend = Math.min(blend, MathHelper.clamp((ticks - t) / BLEND_TICKS, 0, 1));
		}
		move(name, t / Math.max(1, ticks), ease(blend));
	}

	/** A looping move held for as long as its action lasts (a dash, a stagger, hanging from the roof), blending in. */
	protected void hold(LivingEntity entity, String name) {
		Animation animation = animation(name);
		float t = actionTicks(entity);
		float length = Math.max(0.05f, animation.lengthInSeconds());
		move(name, (t / 20f % length) / length, ease(MathHelper.clamp(t / BLEND_TICKS, 0, 1)));
	}

	/** Adds {@code animation} at {@code seconds} (wrapped if it loops), {@code weight} strong. */
	protected void apply(Animation animation, float seconds, float weight) {
		float t = animation.looping() && animation.lengthInSeconds() > 0 ? seconds % animation.lengthInSeconds() : seconds;
		if (t < 0) {
			t += animation.lengthInSeconds();
		}
		for (Map.Entry<String, List<Transformation>> entry : animation.boneAnimations().entrySet()) {
			ModelPart part = optional(entry.getKey());
			if (part != null) {
				animate(part, entry.getValue(), t, weight);
			}
		}
	}

	/** As vanilla's {@code AnimationHelper.animate}, for one part. */
	private void animate(ModelPart part, List<Transformation> transformations, float seconds, float weight) {
		for (Transformation transformation : transformations) {
			Keyframe[] keyframes = transformation.keyframes();
			int i = Math.max(0, MathHelper.binarySearch(0, keyframes.length, index -> seconds <= keyframes[index].timestamp()) - 1);
			int j = Math.min(keyframes.length - 1, i + 1);
			Keyframe from = keyframes[i], to = keyframes[j];
			float delta = j != i ? MathHelper.clamp((seconds - from.timestamp()) / (to.timestamp() - from.timestamp()), 0, 1) : 0;
			to.interpolation().apply(this.vec, delta, keyframes, i, j, weight);
			transformation.target().apply(part, this.vec);
		}
	}
}
