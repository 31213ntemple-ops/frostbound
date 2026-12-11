import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The locators' item art and models (run from the project root):
 *
 * <pre>
 *   java tools/LocatorItemArt.java
 * </pre>
 *
 *  - Wayward Spores, six growth stages (wayward_spores_0 to _5): three mushrooms (a brown one, a tall red one, a red one)
 *    grown out of one knot, bound with copper wire, a spider eye peering out of the knot between the wires. They grow
 *    with the stage (caps wider and higher, stems longer, small ones sprouting at the foot) and the eye opens; the last
 *    stage sheds spores (animated). The item model picks the stage by {@code frostbound:growth}.
 *  - Bone Compass, 32 frames (bone_compass_00 to _31) like vanilla's compass: a dial of pale bone with knuckles at the
 *    four points, a dark marrow face, and a needle of splintered bone with a blood-red point. Frame k points k × 11.25°
 *    anticlockwise from straight up (vanilla's order), and the model uses vanilla's {@code angle} overrides.
 *
 * Shapes are worked out in code (ellipses, lines), lit from the upper left in three or four close shades. Deterministic:
 * running it again gives the same files.
 */
public class LocatorItemArt {
	static final Path TEXTURES = Path.of("src/main/resources/assets/frostbound/textures/item");
	static final Path MODELS = Path.of("src/main/resources/assets/frostbound/models/item");

	public static void main(String[] args) throws Exception {
		waywardSpores();
		boneCompass();
		System.out.println("done");
	}

	// ---- Wayward Spores ----

	// Red cap: rim (underside), dark, mid, light, highlight; spots.
	static final int[] RED = {0x6E0E14, 0xA9121A, 0xD41A1E, 0xF0362E, 0xFF7A64};
	static final int RED_SPOT = 0xF2EADA, RED_SPOT_SHADE = 0xC9BFB0;
	static final int[] BROWN = {0x4A3426, 0x6A4E3B, 0x916D55, 0xB48464, 0xD8A886};
	// Stem: outline, dark, mid, light.
	static final int[] STEM = {0x7A6E48, 0xA9A065, 0xCFC47F, 0xEDE8CA};
	// Copper wire: dark, mid, light, verdigris.
	static final int[] COPPER = {0x6A3420, 0xB4643C, 0xE8A070, 0x5FA88E};
	// Spider eye: socket, iris, pupil, glint.
	static final int[] EYE = {0x3A0418, 0x9D1E2D, 0x22000C, 0xF0D8DA};
	static final int SPORE = 0xE6E8B0, SPORE_DIM = 0xB8C088;

	static void waywardSpores() throws Exception {
		for (int stage = 0; stage <= 5; stage++) {
			if (stage < 5) {
				write(spores(stage, -1), "wayward_spores_" + stage);
			} else {
				List<int[][]> frames = new ArrayList<>();
				for (int f = 0; f < 6; f++) {
					frames.add(spores(stage, f));
				}
				animated(frames, "wayward_spores_5", 4);
			}
		}
		// Models: the base is stage 0, overrides for 1 to 5 (growth = stage / 5).
		StringBuilder json = new StringBuilder("{\n\t\"parent\": \"minecraft:item/generated\",\n\t\"textures\": {\n\t\t\"layer0\": \"frostbound:item/wayward_spores_0\"\n\t},\n\t\"overrides\": [\n");
		for (int stage = 1; stage <= 5; stage++) {
			json.append("\t\t{\"predicate\": {\"frostbound:growth\": ").append(String.format("%.1f", stage / 5.0 - 0.1))
					.append("}, \"model\": \"frostbound:item/wayward_spores_").append(stage).append("\"}").append(stage < 5 ? ",\n" : "\n");
			Files.writeString(MODELS.resolve("wayward_spores_" + stage + ".json"),
					"{\n\t\"parent\": \"minecraft:item/generated\",\n\t\"textures\": {\n\t\t\"layer0\": \"frostbound:item/wayward_spores_" + stage + "\"\n\t}\n}\n");
		}
		json.append("\t]\n}\n");
		Files.writeString(MODELS.resolve("wayward_spores.json"), json.toString());
	}

	/** One stage (and, for the last, animation frame {@code frame}; -1 for none). */
	static int[][] spores(int stage, int frame) {
		int[][] c = new int[16][16];
		double s = stage / 5.0;
		// The tall red one at the back, the brown one leaning left, the red one leaning right.
		double midBottom = 8.0 - 4.2 * s;
		cap(c, 7.5, midBottom, 2.6 + 4.6 * s, 1.6 + 2.0 * s, RED, true, 11);
		stem(c, 7.5, 10.5, 7.5, midBottom + 0.5, s > 0.3 ? 2 : 1);
		double leftBottom = 9.5 - 2.6 * s, rightBottom = 10.0 - 2.4 * s;
		stem(c, 7.0, 11.0, 4.6 - 0.6 * s, leftBottom + 0.5, s > 0.5 ? 2 : 1);
		stem(c, 8.0, 11.0, 11.2 + 0.3 * s, rightBottom + 0.5, s > 0.5 ? 2 : 1);
		cap(c, 4.6 - 0.6 * s, leftBottom, 2.6 + 3.2 * s, 1.4 + 1.6 * s, BROWN, false, 23);
		cap(c, 11.2 + 0.3 * s, rightBottom, 2.6 + 2.8 * s, 1.4 + 1.5 * s, RED, true, 37);
		// Small ones sprouting at the foot as it grows.
		if (stage >= 3) {
			stem(c, 12.0, 13.5, 12.0, 12.0, 1);
			cap(c, 12.0, 11.6, 2.6, 1.3, BROWN, false, 41);
		}
		if (stage >= 4) {
			stem(c, 3.0, 13.5, 3.0, 12.5, 1);
			cap(c, 3.0, 12.2, 2.4, 1.2, RED, true, 53);
		}
		knot(c, stage);
		if (frame >= 0) {
			spores(c, frame);
		}
		return c;
	}

	/**
	 * A cap: a dome on (cx, bottom), {@code width} across and {@code height} tall, its underside the darkest, lit from the
	 * upper left; white spots on a red one (placed by {@code seed}).
	 */
	static void cap(int[][] c, double cx, double bottom, double width, double height, int[] shades, boolean spots, int seed) {
		double rx = width / 2.0, ry = height;
		boolean[][] in = new boolean[16][16];
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				double u = (x + 0.5 - cx) / rx, v = (bottom - (y + 0.5)) / ry;
				in[y][x] = v >= -0.5 / ry && u * u + Math.max(v, 0) * Math.max(v, 0) <= 1.0;
			}
		}
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				if (!in[y][x]) {
					continue;
				}
				boolean under = y + 1 >= 16 || !in[y + 1][x];
				boolean edge = y == 0 || !in[y - 1][x] || x == 0 || !in[y][x - 1] || x == 15 || !in[y][x + 1];
				double u = (x + 0.5 - cx) / rx, v = (bottom - (y + 0.5)) / ry;
				// Light from the upper left.
				double light = -0.55 * u + 0.6 * v;
				int shade;
				if (under) {
					shade = 0;
				} else if (edge && u > 0.2) {
					shade = 1;
				} else if (light > 0.45) {
					shade = 4;
				} else if (light > 0.05) {
					shade = 3;
				} else if (light > -0.35) {
					shade = 2;
				} else {
					shade = 1;
				}
				c[y][x] = opaque(shades[shade]);
			}
		}
		if (spots && width >= 3.5) {
			// A few spots, never on the rim or edge, not touching each other.
			int placed = 0, wanted = width >= 6 ? 3 : width >= 4.5 ? 2 : 1;
			for (int i = 0; i < 40 && placed < wanted; i++) {
				int h = hash(seed, i);
				int x = (int) Math.floor(cx - rx + 1 + Math.floorMod(h, Math.max(1, (int) (2 * rx) - 1)));
				int y = (int) Math.floor(bottom - 1 - Math.floorMod(h >> 8, Math.max(1, (int) ry)));
				if (x < 1 || x > 14 || y < 1 || y > 14 || !in[y][x] || !in[y + 1][x] || !in[y - 1][x] || !in[y][x - 1] || !in[y][x + 1]) {
					continue;
				}
				if (c[y][x] == opaque(RED_SPOT) || c[y][x - 1] == opaque(RED_SPOT) || c[y][x + 1] == opaque(RED_SPOT)
						|| c[y - 1][x] == opaque(RED_SPOT) || c[y + 1][x] == opaque(RED_SPOT)) {
					continue;
				}
				double u = (x + 0.5 - cx) / rx;
				c[y][x] = opaque(u > 0.3 ? RED_SPOT_SHADE : RED_SPOT);
				placed++;
			}
		}
	}

	/** A stem from (x0, y0) up to (x1, y1), {@code width} wide: lit on the left, dark on the right. */
	static void stem(int[][] c, double x0, double y0, double x1, double y1, int width) {
		int steps = 40;
		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			double x = x0 + (x1 - x0) * t, y = y0 + (y1 - y0) * t;
			int px = (int) Math.floor(x - (width - 1) / 2.0), py = (int) Math.floor(y);
			for (int w = 0; w < width; w++) {
				int shade = width == 1 ? 2 : w == 0 ? 3 : 1;
				set(c, px + w, py, STEM[shade]);
			}
		}
	}

	/** The knot the stems grow from: wrapped in two turns of copper wire, the spider eye peering between them. */
	static void knot(int[][] c, int stage) {
		// The knot itself.
		for (int y = 11; y <= 14; y++) {
			for (int x = 5; x <= 10; x++) {
				boolean edge = y == 14 || x == 5 || x == 10;
				set(c, x, y, edge ? STEM[0] : x <= 6 ? STEM[3] : x >= 9 ? STEM[1] : STEM[2]);
			}
		}
		set(c, 5, 11, 0);
		set(c, 10, 11, 0);
		set(c, 5, 14, 0);
		set(c, 10, 14, 0);
		// Two turns of wire, lit on the left, a fleck of verdigris.
		for (int x = 4; x <= 11; x++) {
			int shade = x <= 5 ? 2 : x >= 10 ? 0 : 1;
			set(c, x, 11, COPPER[shade]);
			set(c, x, 13, COPPER[(x + 1) % 3 == 0 ? Math.max(0, shade - 1) : shade]);
		}
		set(c, 9, 13, COPPER[3]);
		set(c, 4, 11, COPPER[0]);
		set(c, 11, 13, COPPER[0]);
		// The eye between the turns: a slit at first, opening as the spores grow.
		if (stage <= 1) {
			set(c, 7, 12, EYE[0]);
			set(c, 8, 12, EYE[0]);
		} else if (stage <= 3) {
			set(c, 6, 12, EYE[0]);
			set(c, 7, 12, EYE[1]);
			set(c, 8, 12, EYE[2]);
			set(c, 9, 12, EYE[0]);
		} else {
			set(c, 6, 12, EYE[1]);
			set(c, 7, 12, EYE[3]);
			set(c, 8, 12, EYE[2]);
			set(c, 9, 12, EYE[1]);
		}
	}

	/** Spores rising off the caps, frame {@code f} of 6: each mote climbs a pixel a frame and fades at the top. */
	static void spores(int[][] c, int f) {
		int[][] motes = {{2, 6, 0}, {13, 5, 2}, {9, 3, 4}, {5, 4, 3}, {11, 2, 1}};
		for (int[] m : motes) {
			int y = m[1] - ((f + m[2]) % 6);
			if (y < 0) {
				continue;
			}
			int x = m[0] + (((f + m[2]) % 6) >= 3 ? 1 : 0);
			if (x > 15 || c[y][x] != 0) {
				continue;
			}
			c[y][x] = opaque(y <= 1 ? SPORE_DIM : SPORE);
		}
	}

	// ---- Bone Compass ----

	// Bone: outline, shadow, dark, mid, light.
	static final int[] BONE = {0x4E4A3C, 0x7B7E6B, 0xCBC6A5, 0xE8E5D2, 0xFCFBED};
	// The marrow face: dark, mid, light.
	static final int[] FACE = {0x2A1412, 0x3E201C, 0x55302A};
	// The needle: point (blood) dark and light, tail (bone), pivot.
	static final int NEEDLE_DARK = 0x8E1A1E, NEEDLE_LIGHT = 0xD8423A, NEEDLE_TAIL = 0xE8E5D2, PIVOT = 0x1A0C0A;

	static void boneCompass() throws Exception {
		for (int k = 0; k < 32; k++) {
			write(compass(k), String.format("bone_compass_%02d", k));
			Files.writeString(MODELS.resolve(String.format("bone_compass_%02d.json", k)),
					"{\n\t\"parent\": \"minecraft:item/generated\",\n\t\"textures\": {\n\t\t\"layer0\": \"frostbound:item/"
							+ String.format("bone_compass_%02d", k) + "\"\n\t}\n}\n");
		}
		// Vanilla's compass overrides: angle 0 shows frame 16, then every 1/32 the next frame, round to 16 again.
		StringBuilder json = new StringBuilder("{\n\t\"parent\": \"minecraft:item/generated\",\n\t\"textures\": {\n\t\t\"layer0\": \"frostbound:item/bone_compass_16\"\n\t},\n\t\"overrides\": [\n");
		json.append("\t\t{\"predicate\": {\"angle\": 0.000000}, \"model\": \"frostbound:item/bone_compass_16\"},\n");
		for (int i = 0; i < 32; i++) {
			double angle = (2 * i + 1) / 64.0;
			int frame = (i + 17) % 32;
			json.append(String.format("\t\t{\"predicate\": {\"angle\": %.6f}, \"model\": \"frostbound:item/bone_compass_%02d\"}%s\n", angle, frame,
					i < 31 ? "," : ""));
		}
		json.append("\t]\n}\n");
		Files.writeString(MODELS.resolve("bone_compass.json"), json.toString());
	}

	static int[][] compass(int k) {
		int[][] c = new int[16][16];
		double cx = 7.5, cy = 7.5, outer = 6.6;
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				double dx = x - cx, dy = y - cy, d = Math.hypot(dx, dy);
				boolean knob = knuckle(dx, dy);
				if (d > outer && !knob) {
					continue;
				}
				// Light from the upper left: -1 lit, 1 in shadow (smooth round the ring).
				double lit = d < 1e-6 ? 0 : (dx + dy) / (d * Math.sqrt(2));
				if (knob) {
					c[y][x] = opaque(d > outer + 0.6 ? BONE[lit > 0.3 ? 0 : 1] : BONE[lit < 0 ? 4 : 3]);
				} else if (d > outer - 0.75) {
					c[y][x] = opaque(lit > 0.2 ? BONE[0] : BONE[1]);
				} else if (d > 4.4) {
					c[y][x] = opaque(BONE[lit < -0.35 ? 4 : lit < 0.35 ? 3 : 2]);
				} else if (d > 3.7) {
					c[y][x] = opaque(lit < -0.2 ? BONE[1] : BONE[0]);
				} else {
					double g = (dx + dy) / 7.0;
					c[y][x] = opaque(g < -0.45 ? FACE[2] : g < 0.25 ? FACE[1] : FACE[0]);
				}
			}
		}
		// A crack across the rim, lower right.
		set(c, 12, 10, BONE[1]);
		set(c, 11, 11, BONE[1]);
		// The needle: k × 11.25° anticlockwise from straight up.
		double theta = k * Math.PI * 2 / 32;
		double ux = -Math.sin(theta), uy = -Math.cos(theta);
		for (double t = 2.4; t >= 0; t -= 0.05) {
			set(c, (int) Math.floor(cx + 0.5 - ux * t), (int) Math.floor(cy + 0.5 - uy * t), NEEDLE_TAIL);
		}
		for (double t = 3.4; t >= 0; t -= 0.05) {
			set(c, (int) Math.floor(cx + 0.5 + ux * t), (int) Math.floor(cy + 0.5 + uy * t), t > 2.2 ? NEEDLE_LIGHT : NEEDLE_DARK);
		}
		set(c, (int) Math.floor(cx + 0.5), (int) Math.floor(cy + 0.5), PIVOT);
		return c;
	}

	/** A knuckle of bone at each of the four points: a knob two pixels wide standing a pixel out of the rim. */
	static boolean knuckle(double dx, double dy) {
		for (double[] a : new double[][] {{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) {
			double along = dx * a[0] + dy * a[1], across = Math.abs(dx * a[1] - dy * a[0]);
			if (along > 5.5 && along < 7.6 && across < 1.0) {
				return true;
			}
		}
		return false;
	}

	// ---- Helpers ----

	static int opaque(int rgb) {
		return 0xFF000000 | rgb;
	}

	static void set(int[][] c, int x, int y, int rgb) {
		if (x >= 0 && x < 16 && y >= 0 && y < 16) {
			c[y][x] = rgb == 0 ? 0 : opaque(rgb);
		}
	}

	static int hash(int seed, int i) {
		int h = seed * 0x9E3779B1 + i * 0x85EBCA6B;
		h ^= h >>> 15;
		h *= 0x2C1B3C6D;
		h ^= h >>> 12;
		return h & 0x7FFFFFFF;
	}

	static BufferedImage image(int[][] c) {
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				img.setRGB(x, y, c[y][x]);
			}
		}
		return img;
	}

	static void write(int[][] c, String name) throws Exception {
		Files.createDirectories(TEXTURES);
		ImageIO.write(image(c), "png", TEXTURES.resolve(name + ".png").toFile());
	}

	/** A vertical strip of frames, each shown {@code ticks}, and its .mcmeta. */
	static void animated(List<int[][]> frames, String name, int ticks) throws Exception {
		BufferedImage strip = new BufferedImage(16, 16 * frames.size(), BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < frames.size(); i++) {
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					strip.setRGB(x, i * 16 + y, frames.get(i)[y][x]);
				}
			}
		}
		Files.createDirectories(TEXTURES);
		ImageIO.write(strip, "png", TEXTURES.resolve(name + ".png").toFile());
		Files.writeString(TEXTURES.resolve(name + ".png.mcmeta"), "{\n\t\"animation\": {\n\t\t\"frametime\": " + ticks + "\n\t}\n}\n");
	}
}
