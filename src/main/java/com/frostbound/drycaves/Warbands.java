package com.frostbound.drycaves;

import com.frostbound.advancement.FrostboundEvents;
import com.frostbound.config.FrostboundConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Wither warbands: a Wither Mage and the Soldiers and Archers that come with it ({@code bandSoldiers},
 * {@code bandArchers}), fighting as one unit round the Nether ruins.
 *
 * <ul>
 *   <li><b>Formation:</b> the Soldiers, shields up, hold a line between the Mage and its target ({@link #guardSpot})
 *   and only break it to charge someone who comes close; arrows barely hurt them while the Mage lives. The Archers
 *   stand behind. The Mage keeps back while it has Soldiers, healing and summoning (see {@link WitherMageEntity}).</li>
 *   <li><b>Volleys:</b> the Mage sounds a horn, the Archers stop and draw together (the tell), loose
 *   {@code volleyArrows} each at once, and stand a moment (the recovery, an opening).</li>
 *   <li><b>One target:</b> what one member fights, the band fights.</li>
 *   <li><b>Kill the Mage first:</b> the band breaks. Its summoned minions crumble, the rest are staggered (Slowness
 *   II and Weakness for {@code leaderlessTicks}), the Soldiers lose their shields' cover and nobody calls volleys.</li>
 *   <li><b>Spoils:</b> a boss bar shows the band's health to players near it. When the last member falls (all of them
 *   killed, a player among the killers), the spoils ({@code loot_table/gameplay/warband_spoils.json}) and a burst of
 *   experience drop where it fell, and the players near get the "Broken Ranks" advancement.</li>
 * </ul>
 * A band's id is its Mage's UUID, saved on each member; the bar and the count are rebuilt from the members if the
 * server restarts.
 */
public final class Warbands {
	public static final RegistryKey<LootTable> SPOILS = RegistryKey.of(RegistryKeys.LOOT_TABLE,
			com.frostbound.Frostbound.id("gameplay/warband_spoils"));
	/** How far round a band its members are looked for, and players shown its bar. */
	static final double REACH = 40.0;
	/** Experience the spoils come with. */
	public static final int SPOILS_XP = 60;

	private static final Map<UUID, Band> BANDS = new HashMap<>();

	private Warbands() {}

	static FrostboundConfig.DryCavesOptions options() {
		return DryCaves.options();
	}

	/** One band's running state. */
	public static final class Band {
		final UUID id;
		final RegistryKey<World> world;
		final ServerBossBar bar = new ServerBossBar(Text.translatable("entity.frostbound.warband"), BossBar.Color.PURPLE,
				BossBar.Style.NOTCHED_6);
		/** Members it started with (or had when it was rebuilt), their health together, deaths so far. */
		int size;
		float maxHealth;
		int deaths;
		boolean playerKilled;
		boolean leaderless;
		Vec3d center;
		Vec3d lastDeath;
		int missingTicks;

		Band(UUID id, RegistryKey<World> world, Vec3d center) {
			this.id = id;
			this.world = world;
			this.center = center;
		}

		public int size() {
			return this.size;
		}

		public int deaths() {
			return this.deaths;
		}

		public boolean isLeaderless() {
			return this.leaderless;
		}

		public ServerBossBar bar() {
			return this.bar;
		}
	}

	public static void init() {
		ServerTickEvents.END_WORLD_TICK.register(world -> {
			if (world.getTime() % 10 == 0) {
				tick(world);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			BANDS.values().forEach(b -> b.bar.clearPlayers());
			BANDS.clear();
		});
	}

	@Nullable
	public static Band band(@Nullable UUID id) {
		return id == null ? null : BANDS.get(id);
	}

	/** A new band of these members (its Mage first). */
	public static Band form(WitherMageEntity mage, List<CaveWitherSkeleton> members) {
		Band band = new Band(mage.getUuid(), mage.getWorld().getRegistryKey(), mage.getPos());
		for (CaveWitherSkeleton m : members) {
			m.setWarband(band.id);
			band.size++;
			band.maxHealth += m.getMaxHealth();
		}
		BANDS.put(band.id, band);
		return band;
	}

	/** A member is about: make sure its band is known (after a restart it's rebuilt from whoever's there). */
	static void seen(CaveWitherSkeleton member) {
		UUID id = member.warband();
		if (id == null || BANDS.containsKey(id) || !(member.getWorld() instanceof ServerWorld world)) {
			return;
		}
		Band band = new Band(id, world.getRegistryKey(), member.getPos());
		for (CaveWitherSkeleton m : members(world, id, member.getPos())) {
			band.size++;
			band.maxHealth += m.getMaxHealth();
		}
		band.leaderless = !(world.getEntity(id) instanceof WitherMageEntity mage && mage.isAlive());
		BANDS.put(id, band);
	}

	/** The living members of band {@code id} round {@code center}. */
	public static List<CaveWitherSkeleton> members(ServerWorld world, UUID id, Vec3d center) {
		return world.getEntitiesByClass(CaveWitherSkeleton.class, Box.of(center, REACH * 2, REACH, REACH * 2),
				m -> m.isAlive() && id.equals(m.warband()));
	}

	/** A member fell. The Mage's fall breaks the band. */
	static void died(CaveWitherSkeleton member, DamageSource source) {
		Band band = band(member.warband());
		if (band == null || !(member.getWorld() instanceof ServerWorld world)) {
			return;
		}
		band.deaths++;
		band.lastDeath = member.getPos();
		if (source.getAttacker() instanceof PlayerEntity) {
			band.playerKilled = true;
		}
		if (member instanceof WitherMageEntity) {
			breakBand(world, band, member);
		}
		tick(world, band);
	}

	/** The Mage fell: its minions crumble, the rest stagger. */
	static void breakBand(ServerWorld world, Band band, LivingEntity mage) {
		band.leaderless = true;
		for (CaveWitherSkeleton.Minion minion : world.getEntitiesByClass(CaveWitherSkeleton.Minion.class, mage.getBoundingBox().expand(24),
				m -> m.isAlive() && m.isSummoned())) {
			world.spawnParticles(ParticleTypes.SOUL, minion.getX(), minion.getBodyY(0.5), minion.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
			minion.discard();
		}
		int ticks = options().leaderlessTicks;
		for (CaveWitherSkeleton m : members(world, band.id, mage.getPos())) {
			m.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks, 1));
			m.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, ticks, 0));
			world.spawnParticles(ParticleTypes.SMOKE, m.getX(), m.getBodyY(1.0), m.getZ(), 10, 0.3, 0.3, 0.3, 0.02);
		}
		world.playSound(null, mage.getBlockPos(), SoundEvents.ENTITY_WITHER_SKELETON_DEATH, SoundCategory.HOSTILE, 1.5f, 0.5f);
		band.bar.setName(Text.translatable("entity.frostbound.warband.leaderless"));
		band.bar.setColor(BossBar.Color.RED);
	}

	/** Whether {@code member}'s Mage is alive (the band isn't broken). */
	public static boolean ledBy(CaveWitherSkeleton member) {
		Band band = band(member.warband());
		return band != null && !band.leaderless && member.getWorld() instanceof ServerWorld world
				&& world.getEntity(band.id) instanceof WitherMageEntity mage && mage.isAlive();
	}

	@Nullable
	public static WitherMageEntity leader(CaveWitherSkeleton member) {
		Band band = band(member.warband());
		if (band == null || band.leaderless || !(member.getWorld() instanceof ServerWorld world)) {
			return null;
		}
		return world.getEntity(band.id) instanceof WitherMageEntity mage && mage.isAlive() ? mage : null;
	}

	static void tick(ServerWorld world) {
		for (Iterator<Band> it = new ArrayList<>(BANDS.values()).iterator(); it.hasNext(); ) {
			Band band = it.next();
			if (band.world == world.getRegistryKey()) {
				tick(world, band);
			}
		}
	}

	private static void tick(ServerWorld world, Band band) {
		List<CaveWitherSkeleton> members = members(world, band.id, band.center);
		if (members.isEmpty()) {
			band.bar.clearPlayers();
			if (band.deaths >= band.size) {
				BANDS.remove(band.id);
				if (band.playerKilled && band.lastDeath != null) {
					spoils(world, band);
				}
			} else if ((band.missingTicks += 10) > 1200) {
				// Gone (unloaded, or wandered off): forget it; it's rebuilt if its members turn up.
				BANDS.remove(band.id);
			}
			return;
		}
		band.missingTicks = 0;
		// Where it is, and how it's doing.
		double x = 0, y = 0, z = 0;
		float health = 0;
		LivingEntity target = null;
		for (CaveWitherSkeleton m : members) {
			x += m.getX();
			y += m.getY();
			z += m.getZ();
			health += m.getHealth();
			if (target == null && m.getTarget() instanceof PlayerEntity p && p.isAlive() && !p.isSpectator()) {
				target = p;
			}
		}
		band.center = new Vec3d(x / members.size(), y / members.size(), z / members.size());
		band.bar.setPercent(MathHelper.clamp(health / Math.max(1.0f, band.maxHealth), 0.0f, 1.0f));
		// One target for all.
		if (target != null) {
			for (CaveWitherSkeleton m : members) {
				if (m.getTarget() == null && m.squaredDistanceTo(target) < REACH * REACH) {
					m.setTarget(target);
				}
			}
		}
		// The bar for players near.
		for (ServerPlayerEntity player : new ArrayList<>(band.bar.getPlayers())) {
			if (player.isRemoved() || player.getWorld() != world || player.squaredDistanceTo(band.center) > REACH * REACH) {
				band.bar.removePlayer(player);
			}
		}
		if (target != null) {
			for (ServerPlayerEntity player : world.getPlayers(p -> p.squaredDistanceTo(band.center) <= REACH * REACH && !p.isSpectator())) {
				band.bar.addPlayer(player);
			}
		}
	}

	/** The whole band is dead: its spoils, experience and the advancement for the players near. */
	static void spoils(ServerWorld world, Band band) {
		Vec3d at = band.lastDeath;
		List<ServerPlayerEntity> near = world.getPlayers(p -> p.squaredDistanceTo(at) <= REACH * REACH && !p.isSpectator());
		LootContextParameterSet.Builder params = new LootContextParameterSet.Builder(world).add(LootContextParameters.ORIGIN, at);
		near.stream().min(Comparator.comparingDouble(p -> p.squaredDistanceTo(at))).ifPresent(p -> params.add(LootContextParameters.THIS_ENTITY, p));
		LootTable table = world.getServer().getReloadableRegistries().getLootTable(SPOILS);
		for (ItemStack stack : table.generateLoot(params.build(LootContextTypes.CHEST))) {
			ItemEntity item = new ItemEntity(world, at.x, at.y + 0.5, at.z, stack);
			item.setToDefaultPickupDelay();
			world.spawnEntity(item);
		}
		ExperienceOrbEntity.spawn(world, at, SPOILS_XP);
		world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y + 0.5, at.z, 40, 0.6, 0.6, 0.6, 0.06);
		for (ServerPlayerEntity player : near) {
			player.sendMessage(Text.translatable("entity.frostbound.warband.broken").formatted(Formatting.GOLD), true);
			player.playSoundToPlayer(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.8f, 1.0f);
			FrostboundEvents.trigger(player, FrostboundEvents.WARBAND);
		}
	}

	/**
	 * Where Soldier number {@code slot} (of {@code count}) stands: {@code lineDistance} from the Mage towards the
	 * target, spread across the line 1.6 blocks apart.
	 */
	public static Vec3d guardSpot(Vec3d mage, Vec3d target, int slot, int count) {
		Vec3d toward = new Vec3d(target.x - mage.x, 0, target.z - mage.z);
		if (toward.lengthSquared() < 1.0e-4) {
			toward = new Vec3d(1, 0, 0);
		}
		toward = toward.normalize();
		Vec3d across = new Vec3d(-toward.z, 0, toward.x);
		double offset = (slot - (count - 1) / 2.0) * 1.6;
		return mage.add(toward.multiply(options().lineDistance)).add(across.multiply(offset));
	}
}
