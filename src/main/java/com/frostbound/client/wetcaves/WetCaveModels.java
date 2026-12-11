package com.frostbound.client.wetcaves;

import com.frostbound.Frostbound;
import com.frostbound.config.FrostboundConfig;
import com.frostbound.wetcaves.WetCaves;
import com.frostbound.wetcaves.mobs.AncientDiscipleEntity;
import com.frostbound.wetcaves.mobs.ArchaicCryptidEntity;
import com.frostbound.wetcaves.mobs.CrypticHuskEntity;
import com.frostbound.wetcaves.mobs.CryptidEchoEntity;
import com.frostbound.wetcaves.mobs.ExaltedCryptidEntity;
import com.frostbound.wetcaves.mobs.OvergrownZombieEntity;
import com.frostbound.wetcaves.mobs.ReclaimedSkeletonEntity;
import com.frostbound.wetcaves.mobs.SonOfTheForestEntity;
import com.frostbound.wetcaves.monolith.PiglinCommanderEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.CrossbowPosing;
import net.minecraft.entity.mob.HostileEntity;

/**
 * How each of the Wet Caves' humanoids moves. Every model plays its project's animations
 * ({@code tools/WetCaveMobModels.java}): its stance, idle and walk always ({@link TreeMobModel#base}), and one
 * animation per move by the mob's synced action, timed by the same config the move is (tell → action → recovery).
 */
public final class WetCaveModels {
	private WetCaveModels() {}

	static FrostboundConfig.WetCavesOptions options() {
		return WetCaves.options();
	}

	/**
	 * Overgrown Zombie: a zombie's reach; for the throw it claws the glyph out of its own chest, rears back with it
	 * high and twisted round, then flings it and staggers through the follow-through.
	 */
	public static class OvergrownZombie extends TreeMobModel<OvergrownZombieEntity> {
		/** How far into the tell its hand reaches its chest and comes away holding the glyph. */
		static final float GRABS_AT = 0.42f;
		private final ModelPart held, chip;

		public OvergrownZombie(ModelPart root) {
			super(root, Frostbound.id("overgrown_zombie"));
			this.held = part("held_glyph");
			this.chip = part("glyph_chip");
		}

		@Override
		protected void pose(OvergrownZombieEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
			CrossbowPosing.meleeAttack(this.leftArm, this.rightArm, e.isAttacking(), this.handSwingProgress, age);
			base(limbAngle, limbDistance, age);
			attack();
			int action = action(e);
			boolean holding = false;
			if (action == OvergrownZombieEntity.THROW_TELL) {
				moveFor(e, "throw_tell", options().glyphTellTicks, false);
				holding = progress(e, options().glyphTellTicks) >= GRABS_AT;
			} else if (action == OvergrownZombieEntity.THROW) {
				moveFor(e, "throw", options().glyphRecoveryTicks, true);
				holding = actionTicks(e) < 2;
			}
			this.held.visible = holding;
			this.chip.visible = !holding && action != OvergrownZombieEntity.THROW;
		}
	}

	/** Reclaimed Skeleton: a skeleton's bow and stiff gait; the branch in its skull and the roots stir. */
	public static class ReclaimedSkeleton extends TreeMobModel<ReclaimedSkeletonEntity> {
		public ReclaimedSkeleton(ModelPart root) {
			super(root, Frostbound.id("reclaimed_skeleton"));
		}

		@Override
		protected void pose(ReclaimedSkeletonEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
			if (e.isAttacking() && e.getMainHandStack().isEmpty()) {
				CrossbowPosing.meleeAttack(this.leftArm, this.rightArm, true, this.handSwingProgress, age);
			}
			base(limbAngle, limbDistance, age);
			if (this.rightArmPose != ArmPose.BOW_AND_ARROW) {
				attack();
			}
		}
	}

	/** Cryptic Husk: twitching and dragging a leg; for the split it convulses with its arms flung out, then bursts. */
	public static class CrypticHusk extends TreeMobModel<CrypticHuskEntity> {
		private final ModelPart pendant;

		public CrypticHusk(ModelPart root) {
			super(root, Frostbound.id("cryptic_husk"));
			this.pendant = part("pendant");
		}

		@Override
		protected void pose(CrypticHuskEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
			CrossbowPosing.meleeAttack(this.leftArm, this.rightArm, e.isAttacking(), this.handSwingProgress, age);
			base(limbAngle, limbDistance, age);
			attack();
			this.pendant.visible = !e.isVision();
			switch (action(e)) {
				case CrypticHuskEntity.SPLIT_TELL -> moveFor(e, "split_tell", options().huskSplitTellTicks, false);
				case CrypticHuskEntity.SPLIT -> moveFor(e, "split", 8, true);
				default -> {
				}
			}
		}
	}

	/**
	 * The cryptids (Archaic and Exalted, and the Exalted's echoes): hunched, long arms swinging low; the dash's tell is
	 * a low crouch, skull and antlers down, arms swept back, jaw open; the dash flat out, claws first; the recovery a
	 * skid and a stagger. The Archaic's ambush: a crouch looking up, a spring, hanging overhead, a flailing fall.
	 */
	public static class Cryptid<T extends HostileEntity> extends TreeMobModel<T> {
		public Cryptid(ModelPart root, String name) {
			super(root, Frostbound.id(name));
		}

		@Override
		protected void pose(T e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
			base(limbAngle, limbDistance, age);
			attack();
			boolean exalted = e instanceof ExaltedCryptidEntity || e instanceof CryptidEchoEntity;
			switch (action(e)) {
				case ArchaicCryptidEntity.DASH_TELL -> moveFor(e, "dash_tell", exalted ? options().exaltedDashTellTicks : options().cryptidDashTellTicks, false);
				case ArchaicCryptidEntity.DASH -> hold(e, "dash");
				case ArchaicCryptidEntity.DASH_RECOVER -> moveFor(e, "dash_recover",
						exalted ? options().exaltedDashRecoveryTicks : options().cryptidDashRecoveryTicks, true);
				case ArchaicCryptidEntity.AMBUSH_TELL -> {
					if (has("ambush_tell")) {
						moveFor(e, "ambush_tell", options().cryptidAmbushTellTicks, false);
					}
				}
				case ArchaicCryptidEntity.HANG -> {
					if (has("hang")) {
						hold(e, "hang");
					}
				}
				case ArchaicCryptidEntity.FALL -> {
					if (has("fall")) {
						hold(e, "fall");
					}
				}
				default -> {
				}
			}
		}
	}

	/**
	 * Son of the Forest: axe, crossbow and shield posed by the biped, under a heavy rolling stride; its own moves are
	 * the overhead chop, the weapon swap, winding the crossbow, the shedding (it braces, shudders, and throws its arms
	 * out as the bark armour bursts), the rush's tell (crouched behind the shield, pawing), the rush and the stagger.
	 */
	public static class SonOfTheForest extends TreeMobModel<SonOfTheForestEntity> {
		public SonOfTheForest(ModelPart root) {
			super(root, Frostbound.id("son_of_the_forest"));
		}

		@Override
		protected void pose(SonOfTheForestEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
			base(limbAngle, limbDistance, age);
			switch (action(e)) {
				case SonOfTheForestEntity.SWAP -> moveFor(e, "swap", 10, true);
				case SonOfTheForestEntity.CHARGE -> moveFor(e, "charge", options().sonCrossbowChargeTicks, false);
				case SonOfTheForestEntity.SHED -> moveFor(e, "shed", options().sonShedTellTicks + 16, true);
				case SonOfTheForestEntity.RUSH_TELL -> moveFor(e, "rush_tell", options().sonRushTellTicks, false);
				case SonOfTheForestEntity.RUSH -> hold(e, "rush");
				case SonOfTheForestEntity.STUNNED -> hold(e, "stunned");
				case SonOfTheForestEntity.SWING -> moveFor(e, "swing", 10, true);
				default -> {
				}
			}
		}
	}

	/**
	 * Ancient Disciple: serene and gliding; parries with its sword across its body; rises with its arms opening, raises
	 * both arms trembling for the glyph's tell, brings them down for the strike, slumps on its knees drained and rises
	 * again. Its halo turns slowly.
	 */
	public static class AncientDisciple extends TreeMobModel<AncientDiscipleEntity> {
		private final ModelPart halo;

		public AncientDisciple(ModelPart root) {
			super(root, Frostbound.id("ancient_disciple"));
			this.halo = part("halo");
		}

		@Override
		protected void pose(AncientDiscipleEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
			// The robe covers the legs: keep their stride short.
			this.rightLeg.pitch *= 0.5f;
			this.leftLeg.pitch *= 0.5f;
			base(limbAngle, limbDistance, age);
			this.halo.roll += age * 0.02f;
			switch (action(e)) {
				case AncientDiscipleEntity.PARRY -> moveFor(e, "parry", 8, true);
				case AncientDiscipleEntity.ASCEND -> moveFor(e, "ascend", 20, false);
				case AncientDiscipleEntity.GLYPH_TELL -> moveFor(e, "glyph_tell", options().discipleGlyphTellTicks, false);
				case AncientDiscipleEntity.STRIKE -> moveFor(e, "strike", 12, false);
				case AncientDiscipleEntity.DRAINED -> hold(e, "drained");
				case AncientDiscipleEntity.RECHARGE -> moveFor(e, "recharge", options().discipleRechargeTicks, false);
				default -> {
				}
			}
		}
	}

	/**
	 * Piglin Commander: hunched and heavy, a lumbering swagger, ears twitching; the rally is a war cry (chest out, head
	 * back, fists up), the chop an overhead smash with its whole weight.
	 */
	public static class PiglinCommander extends TreeMobModel<PiglinCommanderEntity> {
		public PiglinCommander(ModelPart root) {
			super(root, Frostbound.id("piglin_commander"));
		}

		@Override
		protected void pose(PiglinCommanderEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
			base(limbAngle, limbDistance, age);
			switch (action(e)) {
				case PiglinCommanderEntity.RALLY -> moveFor(e, "rally", options().commanderRallyTellTicks, false);
				case PiglinCommanderEntity.SWING -> moveFor(e, "swing", 10, true);
				case PiglinCommanderEntity.SWAP -> moveFor(e, "swap", 10, true);
				default -> {
				}
			}
		}
	}
}
