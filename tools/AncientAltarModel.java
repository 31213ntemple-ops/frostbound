import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Generates the Altar of the Ancients' Blockbench project (run from the project root):
 *
 * <pre>
 *   java tools/AncientAltarModel.java
 * </pre>
 *
 * src/main/blockbench/block/ancient_altar.bbmodel, a Java Block project facing north: a stone pedestal after the
 * user's reference (a wide base slab and a step, a square column with an inset panel on each face, a T bracket down
 * the middle of each face from the capital, a ledge, a banded top slab), aged and overgrown: the top slab's back
 * corner broken off, cracks and worn edges, moss on the base and the top and creeping up a corner of the column, blue
 * living leaves draped over the top and down the left side, a leafy tuft at its foot, hanging roots off the front.
 * The panels carry a carved eye like a living node's. 1.4 blocks tall.
 *
 * Textures: ancient_altar.png (the stone, painted here, embedded), ancient_altar_leaves.png (a copy of the living
 * leaves, embedded so the project stands alone), and vanilla's moss block and hanging roots (referred to).
 *
 * Edit the cubes ({@link #main}) or the painting and re-run rather than editing the project; the build imports it.
 */
public class AncientAltarModel {
	static final Path PROJECT = Path.of("src/main/blockbench/block/ancient_altar.bbmodel");
	static final Path LEAVES = Path.of("src/main/resources/assets/frostbound/textures/block/living_leaves.png");

	// Pale, cool stone (the reference's), highlight to the deepest groove; the base a few steps darker.
	static final int HI = 0xE4E4E8, LIGHT = 0xD0D0D6, MID = 0xB9B9C1, SHADE = 0xA1A1AB, GROOVE = 0x75757F, DEEP = 0x5B5B66;
	static final int B_LIGHT = 0x9E9EA7, B_MID = 0x8C8C95, B_SHADE = 0x7A7A83, B_DEEP = 0x63636C;
	/** Age: moss specks and a greenish lichen stain. */
	static final int MOSS = 0x5E7A3C, MOSS_LIGHT = 0x738F46, LICHEN = 0xAEB3A2;

	static final int S = 64;
	/** How far short of the block's edge faces stop (pixels), so they're lit from the altar's own block. */
	static final double E = 0.05;
	static final Random RNG = new Random(1912);

	record Face(String texture, double u0, double v0, double u1, double v1) {}

	record Cube(String name, double[] from, double[] to, Map<String, Face> faces) {}

	static final String STONE = "stone", LEAF = "leaves", MOSS_TEX = "moss", ROOTS = "roots";
	static final List<Cube> CUBES = new ArrayList<>();

	public static void main(String[] args) throws Exception {
		BufferedImage stone = paint();

		// ---- The pedestal (stone) ----
		// Base slab and its step.
		// Faces on the block's own edge are lit from the block beside it (dark when that's solid), so the slabs that
		// reach the edge stop a hair short of it (E).
		box("base", E, 0, E, 16 - E, 2, 16 - E, side(0, 20, 16, 2), top(32, 0), top(32, 0));
		box("step", 1, 2, 1, 15, 3, 15, side(0, 23, 14, 1), region(32, 16, 14, 14), region(32, 16, 14, 14));
		// The column: an inset panel on each face.
		box("column", 2, 3, 2, 14, 17, 14, side(0, 0, 12, 14), region(32, 16, 12, 12), region(32, 16, 12, 12));
		// The capital: a ledge, and a T bracket down the middle of each face.
		box("ledge", 1, 17, 1, 15, 19, 15, side(0, 25, 14, 2), region(48, 16, 14, 14), region(48, 16, 14, 14));
		// Standing half a pixel proud of the ledge, so their faces never share its plane (that flickers).
		bracket("bracket_n", 6, 12, 0.5, 10, 19, 2);
		bracket("bracket_s", 6, 12, 14, 10, 19, 15.5);
		bracket("bracket_w", 0.5, 12, 6, 2, 19, 10);
		bracket("bracket_e", 14, 12, 6, 15.5, 19, 10);
		// The top slab, its back-right corner broken off (a stub of it left a pixel high).
		box("top_front", E, 19, E, 16 - E, 22, 11, side(0, 16, 16, 3), region(16, 0, 16, 11), region(16, 16, 16, 11));
		box("top_back", E, 19, 11, 11, 22, 16 - E, side(0, 16, 11, 3), region(16, 11, 11, 5), region(16, 16, 11, 5));
		box("top_stub", 11, 19, 11, 16 - E, 20, 16 - E, side(0, 18, 5, 1), region(27, 11, 5, 5), region(16, 16, 5, 5));

		// ---- Overgrowth ----
		// Moss: over the front of the base and up its left side, a patch creeping up the column's front-left corner,
		// a pad on top running over the front edge.
		moss("moss_base_front", E, 2, E, 16 - E, 2.5, 2);
		moss("moss_base_left", E, 2, 2, 2, 2.5, 12);
		moss("moss_column_front", 1.75, 3, 1.75, 6, 6.5, 2);
		moss("moss_column_left", 1.75, 3, 2, 2, 9, 7);
		moss("moss_top", E, 22, E, 9, 22.5, 8);
		moss("moss_top_drip", E, 19.5, -0.25, 4, 22.5, 0);
		// Blue leaves: a clump over the top's back-left, spilling down the left side; a tuft at the front-right foot.
		leaves("leaves_top", -1, 21, 6, 8, 25, 17);
		leaves("leaves_spill", -1.5, 12, 9, 0.5, 21, 16);
		leaves("leaves_foot", 11, 0.01, -1.5, 17, 5, 4);
		// Hanging roots off the front edge and the left side.
		roots("roots_front", 9, 13, -0.5, 13, 19, -0.5, "north");
		roots("roots_left", -0.5, 11, 3, -0.5, 19, 7, "west");

		write(stone);
		System.out.println("wrote " + PROJECT + " (" + CUBES.size() + " cubes)");
	}

	// ---- Geometry helpers ----

	/** A stone box; {@code sides} for its four sides, {@code up} and {@code down} for the top and bottom. */
	static void box(String name, double x0, double y0, double z0, double x1, double y1, double z1, double[] sides, double[] up, double[] down) {
		Map<String, Face> f = new LinkedHashMap<>();
		double w = x1 - x0, d = z1 - z0;
		for (String side : List.of("north", "south", "east", "west")) {
			double across = side.equals("north") || side.equals("south") ? w : d;
			// Wider faces than the painted strip take the left part of it (the strip is as wide as the widest face).
			f.put(side, new Face(STONE, sides[0], sides[1], sides[0] + Math.min(across, sides[2]), sides[1] + sides[3]));
		}
		f.put("up", new Face(STONE, up[0], up[1], up[0] + Math.min(w, up[2]), up[1] + Math.min(d, up[3])));
		f.put("down", new Face(STONE, down[0], down[1], down[0] + Math.min(w, down[2]), down[1] + Math.min(d, down[3])));
		CUBES.add(new Cube(name, new double[] {x0, y0, z0}, new double[] {x1, y1, z1}, f));
	}

	static void bracket(String name, double x0, double y0, double z0, double x1, double y1, double z1) {
		Map<String, Face> f = new LinkedHashMap<>();
		boolean ns = z1 - z0 < x1 - x0;
		Face front = new Face(STONE, 48, 0, 52, 7), edge = new Face(STONE, 52, 0, 53, 7), end = new Face(STONE, 53, 0, 57, 1);
		f.put("north", ns ? front : edge);
		f.put("south", ns ? front : edge);
		f.put("east", ns ? edge : front);
		f.put("west", ns ? edge : front);
		f.put("up", end);
		f.put("down", end);
		CUBES.add(new Cube(name, new double[] {x0, y0, z0}, new double[] {x1, y1, z1}, f));
	}

	static void moss(String name, double x0, double y0, double z0, double x1, double y1, double z1) {
		tiled(name, MOSS_TEX, x0, y0, z0, x1, y1, z1);
	}

	static void leaves(String name, double x0, double y0, double z0, double x1, double y1, double z1) {
		tiled(name, LEAF, x0, y0, z0, x1, y1, z1);
	}

	/** A box whose faces each take as much of a 16×16 texture as they are big. */
	static void tiled(String name, String texture, double x0, double y0, double z0, double x1, double y1, double z1) {
		double w = x1 - x0, h = y1 - y0, d = z1 - z0;
		Map<String, Face> f = new LinkedHashMap<>();
		f.put("north", new Face(texture, 0, 0, Math.min(16, w), Math.min(16, h)));
		f.put("south", new Face(texture, 0, 0, Math.min(16, w), Math.min(16, h)));
		f.put("east", new Face(texture, 0, 0, Math.min(16, d), Math.min(16, h)));
		f.put("west", new Face(texture, 0, 0, Math.min(16, d), Math.min(16, h)));
		f.put("up", new Face(texture, 0, 0, Math.min(16, w), Math.min(16, d)));
		f.put("down", new Face(texture, 0, 0, Math.min(16, w), Math.min(16, d)));
		CUBES.add(new Cube(name, new double[] {x0, y0, z0}, new double[] {x1, y1, z1}, f));
	}

	/** A flat sheet of hanging roots, seen from {@code facing} and the side opposite. */
	static void roots(String name, double x0, double y0, double z0, double x1, double y1, double z1, String facing) {
		double across = facing.equals("north") ? x1 - x0 : z1 - z0, h = y1 - y0;
		Face face = new Face(ROOTS, 8 - across / 2, 16 - h, 8 + across / 2, 16);
		Map<String, Face> f = new LinkedHashMap<>();
		if (facing.equals("north")) {
			f.put("north", face);
			f.put("south", face);
		} else {
			f.put("west", face);
			f.put("east", face);
		}
		CUBES.add(new Cube(name, new double[] {x0, y0, z0}, new double[] {x1, y1, z1}, f));
	}

	static double[] side(double u, double v, double w, double h) {
		return new double[] {u, v, w, h};
	}

	static double[] top(double u, double v) {
		return new double[] {u, v, 16, 16};
	}

	static double[] region(double u, double v, double w, double h) {
		return new double[] {u, v, w, h};
	}

	// ---- Painting (the stone atlas, 64×64; see where each part goes in main) ----

	static BufferedImage paint() {
		BufferedImage img = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
		// Column face, 12×14 at (0, 0): a light frame, a dark groove round an inset panel, a carved eye in the panel.
		worn(img, 0, 0, 12, 14, LIGHT, MID, HI);
		for (int x = 2; x <= 9; x++) {
			set(img, x, 2, DEEP);
			set(img, x, 11, GROOVE);
		}
		for (int y = 2; y <= 11; y++) {
			set(img, 2, y, DEEP);
			set(img, 9, y, GROOVE);
		}
		worn(img, 3, 3, 6, 8, HI, LIGHT, HI);
		for (int x = 3; x <= 8; x++) {
			set(img, x, 10, SHADE);
		}
		String[] eye = {
				"......",
				"..##..",
				".#..#.",
				"#.##.#",
				".#..#.",
				"..##..",
				"......"};
		grid(img, 3, 3, eye, GROOVE);
		crack(img, 11, 0, 8, 3, 5);
		specks(img, 0, 11, 12, 3, 0.35);
		stain(img, 0, 8, 12, 6, 0.18);

		// Top slab's side, 16×3 at (0, 16): a pale band between darker edges, chipped.
		for (int x = 0; x < 16; x++) {
			set(img, x, 16, vary(MID, SHADE));
			set(img, x, 17, vary(HI, LIGHT));
			set(img, x, 18, vary(SHADE, GROOVE));
		}
		chips(img, 0, 16, 16, 3, 5);
		// Top slab's top, 16×16 at (16, 0): worn stone, a carved offering ring, cracks, a little moss in the ring.
		worn(img, 16, 0, 16, 16, LIGHT, MID, HI);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				double r = Math.hypot(x - 7.5, y - 7.5);
				if (Math.abs(r - 4.6) < 0.6) {
					set(img, 16 + x, y, x + y < 15 ? DEEP : GROOVE);
				} else if (r < 4.0) {
					set(img, 16 + x, y, vary(MID, SHADE));
				}
			}
		}
		set(img, 23, 7, GROOVE);
		set(img, 24, 8, GROOVE);
		crack(img, 30, 1, 5, 6, 7);
		specks(img, 20, 8, 6, 5, 0.12);
		// Top slab's underside, 16×16 at (16, 16).
		worn(img, 16, 16, 16, 16, SHADE, MID, SHADE);

		// Base side, 16×2 at (0, 20); step side, 14×1 at (0, 23); ledge side, 14×2 at (0, 25).
		for (int x = 0; x < 16; x++) {
			set(img, x, 20, vary(B_LIGHT, B_MID));
			set(img, x, 21, vary(B_SHADE, B_DEEP));
		}
		specks(img, 0, 20, 16, 2, 0.25);
		for (int x = 0; x < 14; x++) {
			set(img, x, 23, vary(B_LIGHT, B_MID));
			set(img, x, 25, vary(LIGHT, HI));
			set(img, x, 26, vary(SHADE, GROOVE));
		}
		chips(img, 0, 25, 14, 2, 3);
		// Base top, 16×16 at (32, 0): darker worn stone, moss creeping in, a crack.
		worn(img, 32, 0, 16, 16, B_LIGHT, B_MID, B_LIGHT);
		specks(img, 32, 0, 16, 16, 0.18);
		crack(img, 47, 15, 9, -4, -6);
		// Step and column tops, 14×14 at (32, 16); ledge top and bottom, 14×14 at (48, 16).
		worn(img, 32, 16, 14, 14, B_LIGHT, B_MID, B_LIGHT);
		worn(img, 48, 16, 14, 14, MID, SHADE, LIGHT);
		// Bracket: front 4×7 at (48, 0), dark-edged light bar; its edge 1×7 at (52, 0); its ends 4×1 at (53, 0).
		for (int y = 0; y < 7; y++) {
			set(img, 48, y, GROOVE);
			set(img, 49, y, vary(HI, LIGHT));
			set(img, 50, y, vary(LIGHT, MID));
			set(img, 51, y, GROOVE);
			set(img, 52, y, vary(SHADE, GROOVE));
		}
		for (int x = 49; x <= 50; x++) {
			set(img, x, 6, GROOVE);
		}
		for (int x = 53; x < 57; x++) {
			set(img, x, 0, GROOVE);
		}
		return img;
	}

	/**
	 * Worn stone: soft patches (random values smoothed over their neighbours, so they clump a few pixels across, like
	 * vanilla's stone) of {@code base}, with {@code dark} in the low spots and the odd {@code light} high spot.
	 */
	static void worn(BufferedImage img, int x0, int y0, int w, int h, int base, int dark, int light) {
		double[][] raw = new double[h + 2][w + 2];
		for (double[] row : raw) {
			for (int x = 0; x < row.length; x++) {
				row[x] = RNG.nextDouble();
			}
		}
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				double v = 0;
				for (int dy = 0; dy <= 2; dy++) {
					for (int dx = 0; dx <= 2; dx++) {
						v += raw[y + dy][x + dx] * (dx == 1 && dy == 1 ? 2 : 1);
					}
				}
				v /= 10;
				set(img, x0 + x, y0 + y, v < 0.42 ? dark : v > 0.6 ? light : base);
			}
		}
	}

	static int vary(int a, int b) {
		return RNG.nextDouble() < 0.75 ? a : b;
	}

	/** A crack: a wandering dark line {@code length} long from (x, y), heading (dx, dy) overall. */
	static void crack(BufferedImage img, int x, int y, int length, int dx, int dy) {
		double fx = x, fy = y, sx = dx / (double) length, sy = dy / (double) length;
		for (int i = 0; i < length; i++) {
			set(img, (int) Math.round(fx), (int) Math.round(fy), i % 3 == 2 ? GROOVE : DEEP);
			fx += sx + (RNG.nextDouble() - 0.5) * 0.6;
			fy += sy + (RNG.nextDouble() - 0.5) * 0.6;
		}
	}

	/** Chipped edges: a few pixels knocked dark along the top and bottom rows. */
	static void chips(BufferedImage img, int x0, int y0, int w, int h, int count) {
		for (int i = 0; i < count; i++) {
			int x = x0 + RNG.nextInt(w), y = RNG.nextBoolean() ? y0 : y0 + h - 1;
			set(img, x, y, GROOVE);
		}
	}

	/**
	 * Moss creeping in: clumps of 3-7 pixels grown from seeds, more of them low down (the bottom of the area), each lit on
	 * its upper left. {@code share}: roughly how much of the area it covers.
	 */
	static void specks(BufferedImage img, int x0, int y0, int w, int h, double share) {
		int clumps = Math.max(1, (int) Math.round(w * h * share / 5));
		java.util.Set<Long> moss = new java.util.HashSet<>();
		for (int i = 0; i < clumps; i++) {
			int x = RNG.nextInt(w), y = h - 1 - (int) (Math.pow(RNG.nextDouble(), 2) * h);
			int size = 3 + RNG.nextInt(5);
			for (int k = 0; k < size; k++) {
				moss.add((long) x << 32 | y);
				switch (RNG.nextInt(4)) {
					case 0 -> x = Math.min(w - 1, x + 1);
					case 1 -> x = Math.max(0, x - 1);
					case 2 -> y = Math.min(h - 1, y + 1);
					default -> y = Math.max(0, y - 1);
				}
			}
		}
		for (long key : moss) {
			int x = (int) (key >> 32), y = (int) key;
			boolean lit = !moss.contains((long) (x - 1) << 32 | y) || !moss.contains((long) x << 32 | (y - 1));
			set(img, x0 + x, y0 + y, lit ? MOSS_LIGHT : MOSS);
		}
	}

	/** A greenish lichen stain over a share of the pixels. */
	static void stain(BufferedImage img, int x0, int y0, int w, int h, double share) {
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int px = x0 + x, py = y0 + y;
				int c = img.getRGB(px, py) & 0xFFFFFF;
				if (RNG.nextDouble() < share && c != MOSS && c != MOSS_LIGHT && c != DEEP && c != GROOVE) {
					set(img, px, py, LICHEN);
				}
			}
		}
	}

	static void grid(BufferedImage img, int x0, int y0, String[] rows, int colour) {
		for (int y = 0; y < rows.length; y++) {
			for (int x = 0; x < rows[y].length(); x++) {
				if (rows[y].charAt(x) == '#') {
					set(img, x0 + x, y0 + y, colour);
				}
			}
		}
	}

	static void set(BufferedImage img, int x, int y, int rgb) {
		if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) {
			img.setRGB(x, y, 0xFF000000 | rgb);
		}
	}

	// ---- The project file ----

	static void write(BufferedImage stone) throws Exception {
		Map<String, String> ids = Map.of(STONE, uuid("tex_stone"), LEAF, uuid("tex_leaves"), MOSS_TEX, uuid("tex_moss"), ROOTS, uuid("tex_roots"));
		StringBuilder json = new StringBuilder();
		json.append("{\n\t\"meta\": {\"format_version\": \"4.10\", \"model_format\": \"java_block\", \"box_uv\": false},\n");
		json.append("\t\"name\": \"ancient_altar\",\n\t\"parent\": \"\",\n\t\"ambientocclusion\": true,\n\t\"front_gui_light\": false,\n");
		json.append("\t\"resolution\": {\"width\": 16, \"height\": 16},\n\t\"elements\": [\n");
		for (int i = 0; i < CUBES.size(); i++) {
			Cube c = CUBES.get(i);
			json.append("\t\t{\"name\": \"").append(c.name).append("\", \"type\": \"cube\", \"uuid\": \"").append(uuid(c.name))
					.append("\", \"from\": ").append(vec(c.from)).append(", \"to\": ").append(vec(c.to))
					.append(", \"origin\": [8, 0, 8], \"rotation\": [0, 0, 0], \"export\": true, \"box_uv\": false, \"faces\": {");
			int n = 0;
			for (Map.Entry<String, Face> e : c.faces.entrySet()) {
				Face f = e.getValue();
				json.append(n++ > 0 ? ", " : "").append("\"").append(e.getKey()).append("\": {\"uv\": [")
						.append(num(f.u0)).append(", ").append(num(f.v0)).append(", ").append(num(f.u1)).append(", ").append(num(f.v1))
						.append("], \"texture\": \"").append(ids.get(f.texture)).append("\"}");
			}
			json.append("}}").append(i < CUBES.size() - 1 ? ",\n" : "\n");
		}
		json.append("\t],\n\t\"outliner\": [");
		for (int i = 0; i < CUBES.size(); i++) {
			json.append(i > 0 ? ", " : "").append("\"").append(uuid(CUBES.get(i).name)).append("\"");
		}
		json.append("],\n\t\"textures\": [\n");
		json.append(embedded("ancient_altar.png", "0", ids.get(STONE), stone, S, true)).append(",\n");
		json.append(embedded("ancient_altar_leaves.png", "1", ids.get(LEAF), ImageIO.read(LEAVES.toFile()), 16, false)).append(",\n");
		json.append(vanilla("moss_block.png", "2", ids.get(MOSS_TEX))).append(",\n");
		json.append(vanilla("hanging_roots.png", "3", ids.get(ROOTS))).append("\n");
		json.append("\t],\n\t\"display\": {\n");
		json.append("\t\t\"gui\": {\"rotation\": [30, 225, 0], \"translation\": [0, -2, 0], \"scale\": [0.5, 0.5, 0.5]},\n");
		json.append("\t\t\"ground\": {\"rotation\": [0, 0, 0], \"translation\": [0, 3, 0], \"scale\": [0.25, 0.25, 0.25]},\n");
		json.append("\t\t\"fixed\": {\"rotation\": [0, 0, 0], \"translation\": [0, -2, 0], \"scale\": [0.5, 0.5, 0.5]},\n");
		json.append("\t\t\"thirdperson_righthand\": {\"rotation\": [75, 45, 0], \"translation\": [0, 2.5, 0], \"scale\": [0.3, 0.3, 0.3]},\n");
		json.append("\t\t\"firstperson_righthand\": {\"rotation\": [0, 45, 0], \"translation\": [0, 0, 0], \"scale\": [0.3, 0.3, 0.3]}\n");
		json.append("\t}\n}\n");
		Files.createDirectories(PROJECT.getParent());
		Files.writeString(PROJECT, json.toString());
	}

	static String embedded(String name, String id, String uuid, BufferedImage img, int size, boolean particle) throws Exception {
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(img, "png", png);
		return "\t\t{\"name\": \"" + name + "\", \"id\": \"" + id + "\", \"uuid\": \"" + uuid + "\", \"folder\": \"block\", \"namespace\": \"frostbound\", "
				+ "\"particle\": " + particle + ", \"width\": " + size + ", \"height\": " + img.getHeight() + ", \"uv_width\": " + size
				+ ", \"uv_height\": " + img.getHeight() + ", \"internal\": true, \"source\": \"data:image/png;base64,"
				+ Base64.getEncoder().encodeToString(png.toByteArray()) + "\"}";
	}

	static String vanilla(String name, String id, String uuid) {
		return "\t\t{\"name\": \"" + name + "\", \"id\": \"" + id + "\", \"uuid\": \"" + uuid + "\", \"folder\": \"block\", \"namespace\": \"minecraft\", "
				+ "\"particle\": false, \"width\": 16, \"height\": 16, \"uv_width\": 16, \"uv_height\": 16, \"internal\": false}";
	}

	static String uuid(String name) {
		return UUID.nameUUIDFromBytes(("ancient_altar/" + name).getBytes()).toString();
	}

	static String vec(double[] v) {
		return "[" + num(v[0]) + ", " + num(v[1]) + ", " + num(v[2]) + "]";
	}

	static String num(double d) {
		return d == Math.rint(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.3f", d).replaceAll("0+$", "");
	}
}
