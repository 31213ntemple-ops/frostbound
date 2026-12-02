import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * Generates the living trees' block textures (run from the project root):
 *
 * <pre>
 *   java tools/LivingTreeTextures.java
 * </pre>
 *
 *  - block/living_bark_{young,mature,old}.png: the bark at three ages, grown rather than drawn ({@link #GRAINS}): a
 *    tileable noise stretched along the grain and gently twisted, lit from the upper left, ranked into five pale greige
 *    tones that sit close together. Like pale oak's wood (a reference, not a copy): soft interlocking patches a few
 *    pixels across with stepped edges, no long straight lines. Young bark (thin limbs) is smooth and light, mature
 *    bark (the trunk, the big limbs) longer streaks with a few wandering crevices, old bark (the trunk's foot) darker
 *    round raised plates. Which one a block gets follows the tree (how thick the wood is there), never chance. While
 *    the bark is protected a muted blue light runs in one or two veins, each following the grain's lowest valley so it
 *    wanders like a crack, and shows only where it runs deep, in broken lengths; animated, a pulse climbs it.
 *  - block/living_bark_*_soft.png: the same, drained once the node breaks: greyer and darker, the crevices dead.
 *  - block/living_wood{,_veined,_top}.png: the flesh inside the bark, grown the same way ({@link #WOOD}): soft mossy
 *    green patches along the grain, gently waving; the veined one has a faint vein of sap climbing it (a pulse rising
 *    through it) that meets itself top to bottom, so a line of veined blocks along a limb makes one long vein (which
 *    blocks are veined follows the tree: LivingTreeShape); the same greens without a grain on the ends.
 *  - block/living_leaves.png: vanilla's oak leaves (read out of the 1.21.1 client jar: Loom's copy in the Gradle
 *    cache, or the jar given as the first argument), every grey moved to the same place on a soft blue ramp, so the
 *    leaf shapes are kept. Not tinted by the biome.
 *
 * The node is an entity: its model and texture come from tools/LivingNodeModel.java.
 */
public class LivingTreeTextures {
	static final Path OUT = Path.of("src/main/resources/assets/frostbound/textures");
	static final int FRAMES = 8;

	/** The veins' light, dim to bright: a muted, greyish blue. */
	static final int VEIN_DIM = 0x8F95A3, VEIN_BRIGHT = 0x9FADC8;
	/** Leaves, darkest to lightest: blue, but softer and closer together than before. */
	static final int[] LEAVES = {0x34498F, 0x4361AD, 0x5277C2, 0x6A8FD3, 0x8AABE3};
	/**
	 * How one age of bark is grown: its five tones (crevice to highlight, close together like pale oak's), how much of
	 * the texture each tone takes, the grain's noise (octaves of cells {@code w} × {@code h}
	 * pixels, taller than wide so it runs along the limb), how far it twists and how much relief the light gives it.
	 * {@code veins}: how many veins run through it, each along the lowest valley of the grain.
	 */
	record Grain(String name, int[] tones, double[] shares, int veins, int[][] octaves, double twist, double relief, long seed,
			double veinDepth) {}

	static final List<Grain> GRAINS = List.of(
			// Smooth and light: broad soft patches, hardly any crevice.
			new Grain("young", new int[] {0xA59D95, 0xB5AEA6, 0xC2BCB4, 0xCDC7C0, 0xD7D2CB},
					new double[] {0.04, 0.16, 0.36, 0.29, 0.15}, 1, new int[][] {{8, 8}, {4, 8}, {2, 4}, {2, 2}}, 0.0, 0.35, 149, 0.3),
			// Longer streaks, a few wandering crevices.
			new Grain("mature", new int[] {0x968E86, 0xA8A098, 0xB6AFA7, 0xC2BCB4, 0xCDC7C0},
					new double[] {0.08, 0.19, 0.33, 0.25, 0.15}, 1, new int[][] {{8, 16}, {4, 16}, {2, 8}, {2, 4}}, 0.0, 0.5, 142, 0.3),
			// Darker, deeper crevices round raised plates.
			new Grain("old", new int[] {0x867E76, 0x9B938B, 0xABA49C, 0xB8B1A9, 0xC4BEB7},
					new double[] {0.12, 0.2, 0.3, 0.23, 0.15}, 2, new int[][] {{8, 8}, {4, 8}, {2, 4}, {2, 2}}, 0.0, 0.7, 170, 0.3));

	/**
	 * Living wood's side: like mature bark, soft patches stretched along the grain, in close mossy greens (it stands out
	 * from the pale bark without being loud), and (veined) a faint vein of sap climbing it, lit only where it runs deep so
	 * it breaks into wandering lengths (a little more of it showing than the bark's: veinDepth).
	 */
	static final Grain WOOD = new Grain("wood", new int[] {0x3E5C44, 0x47664B, 0x4F6F52, 0x587858, 0x60805F},
			new double[] {0.1, 0.2, 0.33, 0.24, 0.13}, 1, new int[][] {{8, 16}, {4, 16}, {2, 8}, {2, 4}},
			0.25, 0.45, 305, 0.32);
	/** Living wood's ends (cut across the grain): the same greens, no direction to the patches, no veins. */
	static final Grain WOOD_END = new Grain("wood_end", WOOD.tones, WOOD.shares, 0, new int[][] {{8, 8}, {4, 4}, {2, 2}}, 0.0, 0.45,
			57, 0.0);
	/** The sap in living wood's veins: a soft fresh green, dim to bright. */
	static final int SAP_DIM = 0x638961, SAP_BRIGHT = 0x84AE78;

	public static void main(String[] args) throws Exception {
		for (Grain g : GRAINS) {
			int[][] level = levels(g);
			BufferedImage strip = new BufferedImage(16, 16 * FRAMES, BufferedImage.TYPE_INT_ARGB);
			for (int f = 0; f < FRAMES; f++) {
				paste(strip, bark(level, g.tones, f), f);
			}
			write(strip, "block/living_bark_" + g.name + ".png");
			animate("block/living_bark_" + g.name + ".png", 5);
			int[] drained = new int[g.tones.length];
			for (int i = 0; i < drained.length; i++) {
				drained[i] = darken(mix(g.tones[i], 0x8E8A85, 0.45), 0.86);
			}
			write(bark(level, drained, -1), "block/living_bark_" + g.name + "_soft.png");
		}
		int[][] grain = levels(WOOD);
		BufferedImage veined = new BufferedImage(16, 16 * FRAMES, BufferedImage.TYPE_INT_ARGB);
		for (int f = 0; f < FRAMES; f++) {
			paste(veined, bark(grain, WOOD.tones, f, SAP_DIM, SAP_BRIGHT), f);
		}
		write(veined, "block/living_wood_veined.png");
		animate("block/living_wood_veined.png", 6);
		Grain plain = new Grain(WOOD.name(), WOOD.tones(), WOOD.shares(), 0, WOOD.octaves(), WOOD.twist(), WOOD.relief(), WOOD.seed(), 0);
		write(bark(levels(plain), WOOD.tones, -1), "block/living_wood.png");
		write(bark(levels(WOOD_END), WOOD_END.tones, -1), "block/living_wood_top.png");
		Path jar = args.length > 0 ? Path.of(args[0])
				: Path.of(System.getProperty("user.home"), ".gradle/caches/fabric-loom/1.21.1/minecraft-client.jar");
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			write(recolour(vanilla(zip, "oak_leaves"), LEAVES), "block/living_leaves.png");
		}
		System.out.println("done");
	}

	/**
	 * The grain: tileable value noise (each octave a lattice that wraps every 16 pixels, smoothly blended), the rows
	 * shifted by a gentle sine so it twists, lit from the upper left, then ranked into tones by {@code shares}, so every
	 * texture has the same balance of light and shade whatever the noise does. Tone 0 is the crevice.
	 */
	static int[][] levels(Grain g) {
		double[][] v = new double[16][16];
		double amp = 1.0;
		for (int o = 0; o < g.octaves.length; o++) {
			int cw = g.octaves[o][0], ch = g.octaves[o][1];
			int gx = 16 / cw, gy = 16 / ch;
			java.util.Random rng = new java.util.Random(g.seed * 31 + o);
			double[][] lattice = new double[gx][gy];
			for (int i = 0; i < gx; i++) {
				for (int j = 0; j < gy; j++) {
					lattice[i][j] = rng.nextDouble();
				}
			}
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					double sx = x + g.twist * Math.sin(2 * Math.PI * y / 16.0);
					double fx = sx / cw, fy = y / (double) ch;
					int i0 = (int) Math.floor(fx), j0 = (int) Math.floor(fy);
					double tx = smooth(fx - i0), ty = smooth(fy - j0);
					double a = lattice[Math.floorMod(i0, gx)][Math.floorMod(j0, gy)], b = lattice[Math.floorMod(i0 + 1, gx)][Math.floorMod(j0, gy)];
					double c = lattice[Math.floorMod(i0, gx)][Math.floorMod(j0 + 1, gy)], d = lattice[Math.floorMod(i0 + 1, gx)][Math.floorMod(j0 + 1, gy)];
					v[y][x] += amp * ((a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty);
				}
			}
			amp *= 0.62;
		}
		// Relief: a pixel lower than its neighbour up and to the left is in shadow, higher is lit.
		double[][] lit = new double[16][16];
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				lit[y][x] = v[y][x] + g.relief * (v[y][x] - v[Math.floorMod(y - 1, 16)][Math.floorMod(x - 1, 16)]);
			}
		}
		// Rank into tones by share.
		Integer[] order = new Integer[256];
		for (int i = 0; i < 256; i++) {
			order[i] = i;
		}
		java.util.Arrays.sort(order, Comparator.comparingDouble(i -> lit[i / 16][i % 16]));
		int[][] level = new int[16][16];
		double cumulative = 0;
		int rank = 0;
		for (int t = 0; t < g.shares.length; t++) {
			cumulative += g.shares[t];
			int until = t == g.shares.length - 1 ? 256 : (int) Math.round(cumulative * 256);
			for (; rank < until; rank++) {
				level[order[rank] / 16][order[rank] % 16] = t;
			}
		}
		// The veins (marked -1): each the lowest path down the grain, one pixel a row, drifting at most one pixel
		// sideways a row and meeting itself across the tile's top and bottom; a second keeps 5+ pixels from the first.
		List<int[]> veins = new ArrayList<>();
		for (int n = 0; n < g.veins; n++) {
			int[] best = null;
			double bestCost = Double.MAX_VALUE;
			for (int start = 0; start < 16; start++) {
				double[][] cost = new double[16][16];
				int[][] from = new int[16][16];
				for (double[] row : cost) {
					java.util.Arrays.fill(row, Double.MAX_VALUE);
				}
				cost[0][start] = lit[0][start] + away(veins, 0, start);
				for (int y = 1; y < 16; y++) {
					for (int x = 0; x < 16; x++) {
						for (int dx = -1; dx <= 1; dx++) {
							int px = Math.floorMod(x + dx, 16);
							if (cost[y - 1][px] == Double.MAX_VALUE) {
								continue;
							}
							double c = cost[y - 1][px] + lit[y][x] + away(veins, y, x);
							if (c < cost[y][x]) {
								cost[y][x] = c;
								from[y][x] = px;
							}
						}
					}
				}
				for (int x = 0; x < 16; x++) {
					int gap = Math.abs(x - start);
					if (Math.min(gap, 16 - gap) <= 1 && cost[15][x] < bestCost) {
						bestCost = cost[15][x];
						best = new int[16];
						best[15] = x;
						for (int y = 15; y > 0; y--) {
							best[y - 1] = from[y][best[y]];
						}
					}
				}
			}
			veins.add(best);
		}
		// Only where a vein runs through deep crevice does the light show, so each breaks into wandering lengths.
		double[] sorted = new double[256];
		for (int i = 0; i < 256; i++) {
			sorted[i] = lit[i / 16][i % 16];
		}
		java.util.Arrays.sort(sorted);
		double deep = sorted[(int) (256 * g.veinDepth)];
		for (int[] vein : veins) {
			for (int y = 0; y < 16; y++) {
				if (lit[y][vein[y]] <= deep) {
					level[y][vein[y]] = -1;
				}
			}
		}
		return level;
	}

	/** A cost for running within 5 pixels of a vein already drawn, so a second keeps its distance. */
	static double away(List<int[]> veins, int y, int x) {
		double c = 0;
		for (int[] v : veins) {
			int gap = Math.abs(v[y] - x);
			if (Math.min(gap, 16 - gap) < 5) {
				c += 10;
			}
		}
		return c;
	}

	static double smooth(double t) {
		return t * t * (3 - 2 * t);
	}

	/**
	 * Bark from {@code level} in {@code tones}; frame {@code f} of the veins' pulse (light in the crevices, climbing), or
	 * -1 for drained bark, whose veins are just crevice.
	 */
	static BufferedImage bark(int[][] level, int[] tones, int f) {
		return bark(level, tones, f, VEIN_DIM, VEIN_BRIGHT);
	}

	/** The same with veins of other colours ({@code dim} to {@code bright}). */
	static BufferedImage bark(int[][] level, int[] tones, int f, int dim, int bright) {
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				int t = level[y][x];
				int colour = tones[Math.max(0, t)];
				if (t < 0) {
					if (f >= 0) {
						double pulse = 0.5 + 0.5 * Math.cos(2 * Math.PI * ((15 - y) / 16.0 - f / (double) FRAMES));
						colour = mix(dim, bright, 0.15 + 0.85 * pulse * pulse);
					} else {
						colour = tones[0];
					}
				}
				img.setRGB(x, y, 0xFF000000 | colour);
			}
		}
		return img;
	}

	static int darken(int rgb, double k) {
		return (int) ((rgb >> 16 & 0xFF) * k) << 16 | (int) ((rgb >> 8 & 0xFF) * k) << 8 | (int) ((rgb & 0xFF) * k);
	}

	/** Every colour of {@code source}, darkest to lightest, spread over {@code ramp}; clear pixels stay clear. */
	static BufferedImage recolour(BufferedImage source, int[] ramp) {
		LinkedHashSet<Integer> seen = new LinkedHashSet<>();
		for (int y = 0; y < source.getHeight(); y++) {
			for (int x = 0; x < source.getWidth(); x++) {
				int argb = source.getRGB(x, y);
				if ((argb >>> 24) != 0) {
					seen.add(argb & 0xFFFFFF);
				}
			}
		}
		List<Integer> colours = new ArrayList<>(seen);
		colours.sort(Comparator.comparingDouble(LivingTreeTextures::luminance));
		BufferedImage out = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < source.getHeight(); y++) {
			for (int x = 0; x < source.getWidth(); x++) {
				int argb = source.getRGB(x, y);
				if ((argb >>> 24) == 0) {
					continue;
				}
				int i = colours.indexOf(argb & 0xFFFFFF);
				int to = ramp[(int) Math.round(i * (ramp.length - 1.0) / Math.max(1, colours.size() - 1))];
				out.setRGB(x, y, (argb & 0xFF000000) | to);
			}
		}
		return out;
	}

	static BufferedImage vanilla(ZipFile zip, String name) throws Exception {
		var entry = zip.getEntry("assets/minecraft/textures/block/" + name + ".png");
		if (entry == null) {
			throw new IllegalArgumentException("no " + name + " in " + zip.getName());
		}
		try (var in = zip.getInputStream(entry)) {
			return ImageIO.read(in);
		}
	}

	static double luminance(int rgb) {
		return 0.299 * (rgb >> 16 & 0xFF) + 0.587 * (rgb >> 8 & 0xFF) + 0.114 * (rgb & 0xFF);
	}

	static int mix(int a, int b, double t) {
		int r = (int) Math.round((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
		int g = (int) Math.round((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
		int bl = (int) Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
		return r << 16 | g << 8 | bl;
	}

	static void paste(BufferedImage strip, BufferedImage frame, int f) {
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				strip.setRGB(x, f * 16 + y, frame.getRGB(x, y));
			}
		}
	}

	static void animate(String path, int frametime) throws Exception {
		Files.writeString(OUT.resolve(path + ".mcmeta"), "{\n\t\"animation\": {\n\t\t\"frametime\": " + frametime + ",\n\t\t\"interpolate\": true\n\t}\n}\n");
	}

	static void write(BufferedImage image, String path) throws Exception {
		Path file = OUT.resolve(path);
		Files.createDirectories(file.getParent());
		ImageIO.write(image, "png", file.toFile());
	}
}
