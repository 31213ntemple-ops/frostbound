package com.frostbound.alpha.den;

import com.frostbound.Frostbound;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryCodecs;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.gen.chunk.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.gen.chunk.placement.StructurePlacement;
import net.minecraft.world.gen.chunk.placement.StructurePlacementType;
import net.minecraft.world.gen.noise.NoiseConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Where wolf dens go ({@code frostbound:den_rings}, used by {@code worldgen/structure_set/wolf_dens.json}): in bands
 * round the world's spawn, so the first Alpha is a short trip away but never on the doorstep, and they thin out with
 * distance. The first band runs from {@code inner_min} to {@code inner_max} blocks from spawn, each after it
 * {@code ring_width} wider; band {@code i} holds {@code ring_counts[i]} dens (the last number repeats), spread round it
 * at about even angles. With the defaults: one den 500-1000 blocks out, two 1000-2000 out, then four in every 1000
 * blocks after that, out to {@code rings} bands.
 *
 * <p>Each den is placed in a {@code preferred_biomes} biome: if its spot isn't one, it tries round its slot of the band,
 * then anywhere in the band (at least {@link #MIN_GAP} from the band's other dens), so a sea at one side of spawn
 * doesn't cost the band a den. It's kept far enough inside its band that the den shifting to level ground
 * ({@link WolfDenStructure#MAX_SHIFT}) never takes it out.
 *
 * <p>It's a kind of concentric-rings placement, so vanilla works its positions out once per world (in the background,
 * like strongholds; {@code mixin.alpha.StructurePlacementCalculatorMixin} hands it these) and {@code /locate} and
 * structure checks treat it like strongholds.
 */
public class DenRingsPlacement extends ConcentricRingsStructurePlacement {
	public static final MapCodec<DenRingsPlacement> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.INT.fieldOf("salt").forGetter(DenRingsPlacement::salt),
			RegistryCodecs.entryList(RegistryKeys.BIOME).fieldOf("preferred_biomes").forGetter(ConcentricRingsStructurePlacement::getPreferredBiomes),
			Codec.intRange(0, 100000).fieldOf("inner_min").forGetter(p -> p.innerMin),
			Codec.intRange(1, 100000).fieldOf("inner_max").forGetter(p -> p.innerMax),
			Codec.intRange(1, 100000).fieldOf("ring_width").forGetter(p -> p.ringWidth),
			Codec.intRange(0, 64).listOf().fieldOf("ring_counts").forGetter(p -> p.ringCounts),
			Codec.intRange(1, 200).fieldOf("rings").forGetter(p -> p.rings)
	).apply(instance, DenRingsPlacement::new));

	public static final StructurePlacementType<DenRingsPlacement> TYPE = Registry.register(Registries.STRUCTURE_PLACEMENT,
			Frostbound.id("den_rings"), () -> CODEC);

	/** Room kept between a den's chunk and its band's edges: how far it may shift, plus the chunk. */
	static final int MARGIN = WolfDenStructure.MAX_SHIFT + 12;
	/** Tries at a preferred biome per den: in its own slot of the band, then anywhere in the band. */
	static final int SLOT_TRIES = 12;
	static final int BAND_TRIES = 24;
	/** Dens in one band are kept at least this far apart when one has to leave its slot. */
	static final int MIN_GAP = 400;

	private final int innerMin;
	private final int innerMax;
	private final int ringWidth;
	private final List<Integer> ringCounts;
	private final int rings;

	public DenRingsPlacement(int salt, RegistryEntryList<Biome> preferredBiomes, int innerMin, int innerMax, int ringWidth,
			List<Integer> ringCounts, int rings) {
		super(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0f, salt, Optional.empty(), 0, 1,
				Math.max(1, total(ringCounts, rings)), preferredBiomes);
		this.innerMin = innerMin;
		this.innerMax = Math.max(innerMax, innerMin + 1);
		this.ringWidth = ringWidth;
		this.ringCounts = List.copyOf(ringCounts.isEmpty() ? List.of(1) : ringCounts);
		this.rings = rings;
	}

	private int salt() {
		return this.getSalt();
	}

	private static int total(List<Integer> counts, int rings) {
		int total = 0;
		for (int i = 0; i < rings; i++) {
			total += counts.isEmpty() ? 1 : counts.get(Math.min(i, counts.size() - 1));
		}
		return total;
	}

	/** Band {@code i}'s inner and outer distance from spawn, in blocks. */
	public int[] band(int i) {
		return i == 0 ? new int[] {this.innerMin, this.innerMax}
				: new int[] {this.innerMax + (i - 1) * this.ringWidth, this.innerMax + i * this.ringWidth};
	}

	public int count(int band) {
		return this.ringCounts.get(Math.min(band, this.ringCounts.size() - 1));
	}

	public int rings() {
		return this.rings;
	}

	/** Whether a spot suits a den (its biome); the placement tries a few spots for each. */
	@FunctionalInterface
	public interface SpotCheck {
		boolean suits(int x, int z);
	}

	/** The dens of a world: round its spawn (the spot vanilla picks spawn from), in preferred biomes where it can. */
	public List<ChunkPos> positions(NoiseConfig noise, BiomeSource biomes, long seed) {
		BlockPos spawn = noise.getMultiNoiseSampler().findBestSpawnPosition();
		RegistryEntryList<Biome> preferred = this.getPreferredBiomes();
		// A few heights, so high ground isn't read as the caves under it.
		return layout(spawn.getX(), spawn.getZ(), seed, (x, z) -> {
			for (int y : new int[] {64, 96, 128, 160}) {
				RegistryEntry<Biome> biome = biomes.getBiome(BiomeCoords.fromBlock(x), BiomeCoords.fromBlock(y), BiomeCoords.fromBlock(z),
						noise.getMultiNoiseSampler());
				if (preferred.contains(biome)) {
					return true;
				}
			}
			return false;
		});
	}

	/** The den chunks round (centerX, centerZ), band by band (see the class comment). */
	public List<ChunkPos> layout(int centerX, int centerZ, long seed, SpotCheck check) {
		Random random = Random.create(seed ^ (this.getSalt() * 0x9E3779B97F4A7C15L));
		List<ChunkPos> dens = new ArrayList<>();
		for (int band = 0; band < this.rings; band++) {
			int[] edges = band(band);
			int lo = edges[0] + MARGIN, hi = Math.max(lo, edges[1] - MARGIN);
			int n = count(band);
			double start = random.nextDouble() * Math.PI * 2;
			List<int[]> placed = new ArrayList<>();
			for (int j = 0; j < n; j++) {
				double slot = Math.PI * 2 / n;
				double angle = start + j * slot + (random.nextDouble() - 0.5) * slot * 0.5;
				int[] spot = spot(centerX, centerZ, angle, MathHelper.lerp(random.nextDouble(), lo, hi));
				// Not a preferred biome: look round its slot, then anywhere in the band clear of its other dens.
				if (!check.suits(spot[0], spot[1])) {
					for (int t = 0; t < SLOT_TRIES + BAND_TRIES; t++) {
						double a = t < SLOT_TRIES ? angle + (random.nextDouble() - 0.5) * slot * 0.9 : random.nextDouble() * Math.PI * 2;
						int[] tried = spot(centerX, centerZ, a, MathHelper.lerp(random.nextDouble(), lo, hi));
						if (check.suits(tried[0], tried[1]) && clear(placed, tried)) {
							spot = tried;
							break;
						}
					}
				}
				placed.add(spot);
				dens.add(new ChunkPos(spot[0] >> 4, spot[1] >> 4));
			}
		}
		return List.copyOf(dens);
	}

	private static int[] spot(int centerX, int centerZ, double angle, double r) {
		return new int[] {centerX + (int) Math.round(Math.cos(angle) * r), centerZ + (int) Math.round(Math.sin(angle) * r)};
	}

	/** Whether a den at {@code spot} keeps {@link #MIN_GAP} from the band's dens placed so far. */
	private static boolean clear(List<int[]> placed, int[] spot) {
		for (int[] other : placed) {
			if (Math.hypot(other[0] - spot[0], other[1] - spot[1]) < MIN_GAP) {
				return false;
			}
		}
		return true;
	}

	@Override
	public StructurePlacementType<?> getType() {
		return TYPE;
	}

	public static void init() {
		// The static field registers the type.
	}
}
