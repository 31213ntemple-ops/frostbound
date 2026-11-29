import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.zip.ZipFile;

/**
 * Generates the recoloured textures of the cave progression (run from the project root; the hand-drawn items are in
 * CaveItemArt.java):
 *
 * <pre>
 *   java tools/CaveGearTextures.java [path/to/minecraft-client-1.21.1.jar]
 * </pre>
 *
 * Most are vanilla 1.21.1 textures recoloured (read from Loom's copy of the client jar in the Gradle cache, or the jar
 * given): each colour moves to the same place on a new ramp, so the grain is kept.
 *
 *  - Fireglade's armour layer: leather's, in embers and gold; only a band of the helmet (the headband) and the soles
 *    and a strap of the boots (the sandals) are left.
 *  - Nether Blade: the iron sword in nether brick with a molten edge and a blaze-rod grip; animated, a glow running up
 *    the edge.
 *  - Savanna Bow: the bow (and its pulling frames) in acacia.
 *  - The alchemy station's icon: the brewing stand on spruce.
 *  - The Vision Dash scroll (a pixel grid, animated: the sigil wakes now and then), the ability scroll slot icon and the
 *    scroll's recharge sprites next to the hotbar.
 *  - The Distillation Machine (cut and chiseled copper with a window, a pipe and a mouth) and its screen
 *    (gui/container/distillation_machine.png; keep the layout in step with DistillationScreenHandler).
 *  - Living Wood: the oak log in green, its lightest grain glowing.
 *  - Effect icons: Fireglade (fire resistance's, in gold) and Ice Bound (slowness's, in ice).
 */
public class CaveGearTextures {
	static final Path OUT = Path.of("src/main/resources/assets/frostbound/textures");

	static final int[] EMBER = {0x4A160C, 0x7A2810, 0xA83C14, 0xD25A1C, 0xEC8A2E, 0xF8B24E};
	static final int[] GOLD = {0x7A5410, 0xB8860B, 0xE0B03A, 0xF6D26E};
	static final int[] BRICK = {0x220A0C, 0x3A1214, 0x561C1C, 0x732828, 0x913628};
	static final int[] MOLTEN = {0xF06A1A, 0xFFB04A};
	static final int[] ACACIA = {0x4E2210, 0x7A3818, 0xA24E22, 0xC7652C, 0xE2803C, 0xF09E58};
	static final int[] SPRUCE = {0x3A2614, 0x553A20, 0x6E4E2C, 0x86623A};
	static final int[] ICE = {0x2A5A8A, 0x4F8FC4, 0x86C2E8, 0xC2E6F8, 0xF2FBFF};
	static final int[] LIVING_BARK = {0x172A14, 0x24401C, 0x345A26, 0x4A7432, 0x8EE8A0};
	static final int[] LIVING_RINGS = {0x1E3A1A, 0x2E5424, 0x4E7A34, 0x76A04A, 0x9CC468, 0xC4E290};

	static final Map<Character, Integer> PALETTE = Map.ofEntries(
			// The scroll
			Map.entry('w', 0xFF3A2614), // rod ends
			Map.entry('W', 0xFF6E4E2C), // rod
			Map.entry('d', 0xFF86623A), // rod, light
			Map.entry('p', 0xFFC9B48A), // parchment edge
			Map.entry('P', 0xFFEADCB8), // parchment
			Map.entry('v', 0xFF8E5CC8), // sigil
			Map.entry('V', 0xFF5E3896), // sigil, dark
			Map.entry('E', 0xFFF2E6FF)); // sigil's eye

	static final String[] SCROLL = {
			"................",
			"..wWWWWWWWWWWw..",
			"..WddddddddddW..",
			"...pPPPPPPPPp...",
			"...pPPPPPPPPp...",
			"...pPPvvvvPPp...",
			"...pPvVEEVvPp...",
			"...pPPvvvvPPp...",
			"...pPPPPPPPPp...",
			"...pPvPvPvPPp...",
			"...pPPPPPPPPp...",
			"...pPvPvPPPPp...",
			"..WddddddddddW..",
			"..wWWWWWWWWWWw..",
			"................",
			"................"};

	public static void main(String[] args) throws Exception {
		Path jar = args.length > 0 ? Path.of(args[0])
				: Path.of(System.getProperty("user.home"), ".gradle/caches/fabric-loom/1.21.1/minecraft-client.jar");
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			// ---- Fireglade ----
			write(firegladeLayer(tex(zip, "models/armor/leather_layer_1")), "models/armor/fireglade_layer_1.png");

			// ---- Tools and weapons ----
			moltenBlade(netherBlade(tex(zip, "item/iron_sword")));
			write(recolor(tex(zip, "item/bow"), wood(), ACACIA), "item/savanna_bow.png");
			for (int i = 0; i < 3; i++) {
				write(recolor(tex(zip, "item/bow_pulling_" + i), wood(), ACACIA), "item/savanna_bow_pulling_" + i + ".png");
			}

			// ---- Alchemy ----
			write(recolor(tex(zip, "item/brewing_stand"), metal(), SPRUCE), "item/alchemy_station.png");
			write(distillerFront(tex(zip, "block/cut_copper")), "block/distillation_machine_front.png");
			write(distillerSide(tex(zip, "block/cut_copper")), "block/distillation_machine_side.png");
			write(distillerTop(tex(zip, "block/chiseled_copper")), "block/distillation_machine_top.png");

			// ---- Living Wood ----
			write(recolor(tex(zip, "block/oak_log"), any(), LIVING_BARK), "block/living_wood.png");
			write(recolor(tex(zip, "block/oak_log_top"), any(), LIVING_RINGS), "block/living_wood_top.png");

			// ---- Effects ----
			write(recolor(tex(zip, "mob_effect/fire_resistance"), any(), EMBER), "mob_effect/fireglade.png");
			write(recolor(tex(zip, "mob_effect/slowness"), any(), ICE), "mob_effect/ice_bound.png");
		}

		BufferedImage scroll = grid(SCROLL);
		// The sigil wakes: the eye opens bright and the marks glow, then it rests.
		animated(List.of(scroll,
				grid(Map.of('v', 0xFFB088F0, 'E', 0xFFFFFFFF), SCROLL),
				grid(Map.of('v', 0xFFD8B8FF, 'V', 0xFF8E5CC8, 'E', 0xFFFFFFFF), SCROLL)),
				"item/vision_dash_scroll", new int[][] {{0, 40}, {1, 3}, {2, 6}, {1, 3}});
		write(silhouette(scroll, 0x8B8B8B, 0xFF), "gui/slots/ability_scroll.png");
		write(pad(silhouette(scroll, 0x2A2A2A, 0xC0)), "gui/sprites/hud/vision_dash_background.png");
		write(pad(scroll), "gui/sprites/hud/vision_dash_progress.png");

		write(distillerGui(), "gui/container/distillation_machine.png");
		System.out.println("done");
	}



	/** Leather's layer in embers, cut down to a headband (a band round the head) and sandals (soles and a strap), robes kept whole. */
	static BufferedImage firegladeLayer(BufferedImage leather) {
		BufferedImage out = recolor(leather, any(), EMBER);
		for (int y = 0; y < 32; y++) {
			for (int x = 0; x < 64; x++) {
				boolean head = y < 16;
				boolean leg = y >= 16 && x < 16;
				if (head) {
					// The band: two rows a third of the way down the head's four sides (rows 10–11), gold on the upper one.
					boolean band = x < 32 && (y == 10 || y == 11);
					if (!band) {
						out.setRGB(x, y, 0);
					} else if (y == 10 && (out.getRGB(x, y) >>> 24) != 0) {
						out.setRGB(x, y, 0xFF000000 | GOLD[2 + (x % 2)]);
					}
				} else if (leg) {
					// Sandals: the sole (the leg's bottom face) and the last two rows and one strap row of its sides.
					boolean sole = x >= 8 && x < 12 && y >= 16 && y < 20;
					boolean side = y >= 20 && (y >= 30 || y == 27);
					if (!sole && !side) {
						out.setRGB(x, y, 0);
					} else if (y == 27 && (out.getRGB(x, y) >>> 24) != 0) {
						out.setRGB(x, y, 0xFF000000 | GOLD[1 + (x % 2)]);
					}
				} else if (x >= 16 && x < 40 && (y == 20 || y == 21)) {
					// A gold sash across the robes.
					if ((out.getRGB(x, y) >>> 24) != 0) {
						out.setRGB(x, y, 0xFF000000 | GOLD[y == 20 ? 3 : 1]);
					}
				}
			}
		}
		return out;
	}

	// ---- The Nether Blade ----

	static BufferedImage netherBlade(BufferedImage sword) {
		BufferedImage out = recolor(sword, wood(), GOLD);
		// The blade: nether brick, its two lightest shades (the edge) molten.
		List<Integer> shades = shades(sword, metal());
		Map<Integer, Integer> to = new HashMap<>();
		int n = shades.size();
		for (int i = 0; i < n; i++) {
			int rgb = i >= n - 2 ? MOLTEN[i - (n - 2)] : BRICK[(int) Math.round(i * (BRICK.length - 1.0) / Math.max(1, n - 3))];
			to.put(shades.get(i), rgb);
		}
		apply(sword, out, metal(), to);
		return out;
	}

	/** The blade's molten edge with a glow running up it from the hilt to the tip, again and again. */
	static void moltenBlade(BufferedImage blade) throws Exception {
		int period = 10;
		List<BufferedImage> frames = new ArrayList<>();
		for (int t = 0; t < period; t++) {
			BufferedImage f = copy(blade);
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					int rgb = blade.getRGB(x, y) & 0xFFFFFF;
					if ((blade.getRGB(x, y) >>> 24) == 0 || (rgb != MOLTEN[0] && rgb != MOLTEN[1])) {
						continue;
					}
					int phase = Math.floorMod(x - y - t, period);
					int to = phase == 0 ? 0xFFF4B8 : phase <= 2 ? MOLTEN[1] : phase <= 5 ? MOLTEN[0] : 0xC24A14;
					f.setRGB(x, y, 0xFF000000 | to);
				}
			}
			frames.add(f);
		}
		int[][] order = new int[period][];
		for (int i = 0; i < period; i++) {
			order[i] = new int[] {i, 2};
		}
		animated(frames, "item/nether_blade", order);
	}

	/** A vertical strip of {@code frames} and its .mcmeta ({@code order} is {frame, ticks} pairs). */
	static void animated(List<BufferedImage> frames, String path, int[][] order) throws Exception {
		BufferedImage strip = new BufferedImage(16, 16 * frames.size(), BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < frames.size(); i++) {
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					strip.setRGB(x, i * 16 + y, frames.get(i).getRGB(x, y));
				}
			}
		}
		write(strip, path + ".png");
		StringBuilder json = new StringBuilder("{\n\t\"animation\": {\n\t\t\"frames\": [");
		for (int i = 0; i < order.length; i++) {
			json.append(i == 0 ? "" : ", ").append("{\"index\": ").append(order[i][0]).append(", \"time\": ").append(order[i][1]).append("}");
		}
		json.append("]\n\t}\n}\n");
		Files.writeString(OUT.resolve(path + ".png.mcmeta"), json.toString());
	}

	// ---- The Distillation Machine ----

	static BufferedImage distillerFront(BufferedImage copper) {
		BufferedImage out = copy(copper);
		for (int y = 3; y <= 12; y++) {
			for (int x = 4; x <= 11; x++) {
				boolean frame = x == 4 || x == 11 || y == 3 || y == 12;
				int rgb;
				if (frame) {
					rgb = 0x5A2E1A;
				} else if (y <= 6) {
					rgb = (x + y) % 5 == 0 ? 0xF2FBFF : 0xB8DCE6;
				} else {
					rgb = y == 7 ? 0x9BE07A : (x == 7 && y == 10) || (x == 9 && y == 8) ? 0xC8F2A8 : y >= 10 ? 0x2E7A3A : 0x4FAA52;
				}
				out.setRGB(x, y, 0xFF000000 | rgb);
			}
		}
		return out;
	}

	static BufferedImage distillerSide(BufferedImage copper) {
		BufferedImage out = copy(copper);
		for (int y = 1; y <= 14; y++) {
			for (int x = 6; x <= 9; x++) {
				boolean ring = y % 4 == 1;
				int rgb = ring ? 0x5A2E1A : x == 6 ? 0x8A4A2A : x == 9 ? 0x6D3A22 : 0xC06A3A;
				out.setRGB(x, y, 0xFF000000 | rgb);
			}
		}
		return out;
	}

	static BufferedImage distillerTop(BufferedImage copper) {
		BufferedImage out = copy(copper);
		for (int y = 5; y <= 10; y++) {
			for (int x = 5; x <= 10; x++) {
				boolean rim = x == 5 || x == 10 || y == 5 || y == 10;
				out.setRGB(x, y, 0xFF000000 | (rim ? 0x6D3A22 : (x + y) % 3 == 0 ? 0x3E8E4A : 0x22140E));
			}
		}
		return out;
	}

	/** The screen: vanilla's grey panel, the 3×3 grid (the centre framed in copper), the samples slot, an arrow, the result. */
	static BufferedImage distillerGui() {
		BufferedImage img = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		int w = 176, h = 186;
		// Panel with vanilla's bevel.
		fill(img, 0, 0, w, h, 0xFFC6C6C6);
		fill(img, 0, 0, w, 1, 0xFF000000);
		fill(img, 0, h - 1, w, 1, 0xFF000000);
		fill(img, 0, 0, 1, h, 0xFF000000);
		fill(img, w - 1, 0, 1, h, 0xFF000000);
		fill(img, 1, 1, w - 3, 2, 0xFFFFFFFF);
		fill(img, 1, 1, 2, h - 3, 0xFFFFFFFF);
		fill(img, 3, h - 3, w - 4, 2, 0xFF555555);
		fill(img, w - 3, 3, 2, h - 4, 0xFF555555);
		// The grid.
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				int x = 44 + (col - 1) * 20, y = 38 + (row - 1) * 20;
				slot(img, x - 1, y - 1, 18);
				if (row == 1 && col == 1) {
					frame(img, x - 2, y - 2, 20, 0xFFB86A3A);
				}
			}
		}
		// Samples.
		slot(img, 98 - 1, 58 - 1, 18);
		// Arrow from the grid to the result.
		for (int i = 0; i < 22; i++) {
			int x = 96 + i;
			if (i < 15) {
				fill(img, x, 44, 1, 3, 0xFF8B8B8B);
			} else {
				int half = 22 - i;
				fill(img, x, 45 - half, 1, half * 2 + 1, 0xFF8B8B8B);
			}
		}
		// The result: a big slot like a crafting table's.
		slot(img, 134 - 5, 38 - 5, 26);
		// The player's inventory.
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				slot(img, 7 + col * 18, 103 + row * 18, 18);
			}
		}
		for (int col = 0; col < 9; col++) {
			slot(img, 7 + col * 18, 161, 18);
		}
		return img;
	}

	static void slot(BufferedImage img, int x, int y, int size) {
		fill(img, x, y, size, size, 0xFF8B8B8B);
		fill(img, x, y, size - 1, 1, 0xFF373737);
		fill(img, x, y, 1, size - 1, 0xFF373737);
		fill(img, x + 1, y + size - 1, size - 1, 1, 0xFFFFFFFF);
		fill(img, x + size - 1, y + 1, 1, size - 1, 0xFFFFFFFF);
	}

	static void frame(BufferedImage img, int x, int y, int size, int argb) {
		fill(img, x, y, size, 1, argb);
		fill(img, x, y + size - 1, size, 1, argb);
		fill(img, x, y, 1, size, argb);
		fill(img, x + size - 1, y, 1, size, argb);
	}

	static void fill(BufferedImage img, int x, int y, int w, int h, int argb) {
		for (int j = y; j < y + h; j++) {
			for (int i = x; i < x + w; i++) {
				img.setRGB(i, j, argb);
			}
		}
	}

	// ---- Recolouring ----

	static BufferedImage tex(ZipFile zip, String path) throws Exception {
		var entry = zip.getEntry("assets/minecraft/textures/" + path + ".png");
		if (entry == null) {
			throw new IllegalArgumentException("no " + path + " in " + zip.getName());
		}
		try (var in = zip.getInputStream(entry)) {
			BufferedImage read = ImageIO.read(in);
			BufferedImage argb = new BufferedImage(read.getWidth(), read.getHeight(), BufferedImage.TYPE_INT_ARGB);
			argb.getGraphics().drawImage(read, 0, 0, null);
			return argb;
		}
	}

	static double luminance(int argb) {
		return 0.299 * (argb >> 16 & 0xFF) + 0.587 * (argb >> 8 & 0xFF) + 0.114 * (argb & 0xFF);
	}

	static double saturation(int argb) {
		int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
		int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		return max == 0 ? 0 : (max - min) / (double) max;
	}

	static IntPredicate any() {
		return argb -> true;
	}

	/** Grey pixels: a tool's metal head, a bow's string. */
	static IntPredicate metal() {
		return argb -> saturation(argb) < 0.25;
	}

	/** Coloured pixels: a stick, a bow's wood. */
	static IntPredicate wood() {
		return argb -> saturation(argb) >= 0.25;
	}

	/** The distinct opaque colours of {@code source} that {@code which} picks, darkest first. */
	static List<Integer> shades(BufferedImage source, IntPredicate which) {
		Set<Integer> seen = new LinkedHashSet<>();
		for (int y = 0; y < source.getHeight(); y++) {
			for (int x = 0; x < source.getWidth(); x++) {
				int argb = source.getRGB(x, y);
				if ((argb >>> 24) != 0 && which.test(argb)) {
					seen.add(argb & 0xFFFFFF);
				}
			}
		}
		List<Integer> list = new ArrayList<>(seen);
		list.sort(Comparator.comparingDouble(CaveGearTextures::luminance));
		return list;
	}

	/** The pixels {@code which} picks, their colours spread darkest to lightest over {@code ramp}; alpha kept. */
	static BufferedImage recolor(BufferedImage source, IntPredicate which, int[] ramp) {
		List<Integer> shades = shades(source, which);
		Map<Integer, Integer> to = new HashMap<>();
		for (int i = 0; i < shades.size(); i++) {
			to.put(shades.get(i), ramp[(int) Math.round(i * (ramp.length - 1.0) / Math.max(1, shades.size() - 1))]);
		}
		BufferedImage out = copy(source);
		apply(source, out, which, to);
		return out;
	}

	/** A tool's metal head on {@code head} and its stick on {@code handle}, both worked out from the original. */
	static BufferedImage twoTone(BufferedImage tool, int[] head, int[] handle) {
		BufferedImage out = recolor(tool, metal(), head);
		BufferedImage stick = recolor(tool, wood(), handle);
		for (int y = 0; y < tool.getHeight(); y++) {
			for (int x = 0; x < tool.getWidth(); x++) {
				int argb = tool.getRGB(x, y);
				if ((argb >>> 24) != 0 && wood().test(argb)) {
					out.setRGB(x, y, stick.getRGB(x, y));
				}
			}
		}
		return out;
	}

	static void apply(BufferedImage source, BufferedImage out, IntPredicate which, Map<Integer, Integer> to) {
		for (int y = 0; y < source.getHeight(); y++) {
			for (int x = 0; x < source.getWidth(); x++) {
				int argb = source.getRGB(x, y);
				Integer rgb = (argb >>> 24) != 0 && which.test(argb) ? to.get(argb & 0xFFFFFF) : null;
				if (rgb != null) {
					out.setRGB(x, y, (argb & 0xFF000000) | rgb);
				}
			}
		}
	}

	static BufferedImage copy(BufferedImage source) {
		BufferedImage out = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < source.getHeight(); y++) {
			for (int x = 0; x < source.getWidth(); x++) {
				out.setRGB(x, y, source.getRGB(x, y));
			}
		}
		return out;
	}

	/** Every opaque pixel in one colour. */
	static BufferedImage silhouette(BufferedImage source, int rgb, int alpha) {
		BufferedImage out = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < source.getHeight(); y++) {
			for (int x = 0; x < source.getWidth(); x++) {
				if ((source.getRGB(x, y) >>> 24) != 0) {
					out.setRGB(x, y, alpha << 24 | rgb);
				}
			}
		}
		return out;
	}

	/** A 16×16 icon centred in an 18×18 sprite. */
	static BufferedImage pad(BufferedImage icon) {
		BufferedImage out = new BufferedImage(18, 18, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				out.setRGB(x + 1, y + 1, icon.getRGB(x, y));
			}
		}
		return out;
	}

	static BufferedImage grid(String... rows) {
		return grid(Map.of(), rows);
	}

	/** A pixel grid in {@link #PALETTE}, some colours swapped for {@code swaps}. */
	static BufferedImage grid(Map<Character, Integer> swaps, String... rows) {
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		if (rows.length != 16) {
			throw new IllegalArgumentException(rows.length + " rows");
		}
		for (int y = 0; y < 16; y++) {
			if (rows[y].length() != 16) {
				throw new IllegalArgumentException("row " + y + " is " + rows[y].length() + " wide: " + rows[y]);
			}
			for (int x = 0; x < 16; x++) {
				char c = rows[y].charAt(x);
				if (c != '.') {
					Integer color = swaps.getOrDefault(c, PALETTE.get(c));
					if (color == null) {
						throw new IllegalArgumentException("no colour for '" + c + "'");
					}
					img.setRGB(x, y, color);
				}
			}
		}
		return img;
	}

	static void write(BufferedImage image, String path) throws Exception {
		Path file = OUT.resolve(path);
		Files.createDirectories(file.getParent());
		ImageIO.write(image, "png", file.toFile());
	}
}
