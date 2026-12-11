import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.zip.ZipFile;

/**
 * Paints the Altar of the Ancients' screen (run from the project root):
 *
 * <pre>
 *   java tools/AltarGuiTexture.java [path/to/minecraft-client-1.21.1.jar]
 * </pre>
 *
 * (Loom keeps the client jar at ~/.gradle/caches/fabric-loom/1.21.1/minecraft-client.jar, the default.) The stone,
 * moss, vines and glow lichen are vanilla's own block textures, the leaves the trees' blue living leaves, so the screen
 * looks like the altar's site rather than a new style. Writes two files, whose layout must match
 * client/altar/AltarScreen:
 *
 * <ul>
 *   <li>textures/gui/altar.png (256 × 256): the panel, 240 × 204 with its top edge at y 10 (leaves heaped on the top
 *       spill into the 10 rows above). An old stone tablet: a frame of stone bricks (cracked here and there, mossy
 *       toward the bottom), a stone face, a carved plaque for the title, and two carved recesses (the proficiency track
 *       at x 10–44, the offering at x 50–229, y 24–194). Blue leaves heap on both top corners and drape over the
 *       frame, vines hang down the sides, moss creeps up from the bottom left, glow lichen grows on the right.</li>
 *   <li>textures/gui/altar_sprites.png (128 × 160): the socket an offered item sits in (0, 0, 20 × 20), a soft glow
 *       (20, 0, 24 × 24), the vine bar empty (0, 24) and grown (0, 30), 100 × 6, the track's medallions dark (0, 40)
 *       and lit (16, 40), 16 × 16, their glow (32, 40, 28 × 28), three leaves (64/70/76, 40, 5 × 5), a mote (82, 40,
 *       3 × 3), a carved bullet (88, 40), a sprout (96, 40), 7 × 7, ritual residue (104, 40, 12 × 12), the track's
 *       stem dark (64, 48) and lit (70, 48), 5 × 16, and the offering button sealed (0, 72), ready (0, 96) and
 *       hovered (0, 120), 112 × 22.</li>
 * </ul>
 *
 * Deterministic (fixed seeds), so running it again gives the same files.
 */
public class AltarGuiTexture {
	static final Path ASSETS = Path.of("src/main/resources/assets/frostbound/textures");
	static final Path PANEL_OUT = ASSETS.resolve("gui/altar.png");
	static final Path SPRITES_OUT = ASSETS.resolve("gui/altar_sprites.png");

	// Layout (keep in step with AltarScreen).
	static final int W = 240, H = 204, OVER = 10;
	static final int TOP_BAND = 18, SIDE = 8;
	static final int[] TRACK = {10, 24, 44, 194};
	static final int[] MAIN = {50, 24, 229, 194};
	static final int[] PLAQUE = {62, 3, 177, 15};

	static final int OUTLINE = 0xFF1C1A17;
	static final int RECESS_TINT = 0xFF141B1D;
	static final int VINE_TINT = 0xFF4E7A35;
	static final int LIVING = 0xFF6A8FD3, LIVING_HI = 0xFF8AABE3, LIVING_LO = 0xFF43619D, LIVING_DEEP = 0xFF34498F, LIVING_PALE = 0xFFCFE0FA;

	static BufferedImage stone, bricks, cracked, mossyBricks, moss, vine, lichen, leaves;
	static BufferedImage img;
	static boolean[][] inside;

	public static void main(String[] args) throws Exception {
		Path jar = args.length > 0 ? Path.of(args[0])
				: Path.of(System.getProperty("user.home"), ".gradle/caches/fabric-loom/1.21.1/minecraft-client.jar");
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			stone = read(zip, "stone");
			bricks = read(zip, "stone_bricks");
			cracked = read(zip, "cracked_stone_bricks");
			mossyBricks = read(zip, "mossy_stone_bricks");
			moss = read(zip, "moss_block");
			vine = read(zip, "vine");
			lichen = read(zip, "glow_lichen");
		}
		leaves = ImageIO.read(ASSETS.resolve("block/living_leaves.png").toFile());

		img = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		panel();
		write(PANEL_OUT);

		img = new BufferedImage(128, 160, BufferedImage.TYPE_INT_ARGB);
		sprites();
		write(SPRITES_OUT);
	}

	// --- The panel ---

	static void panel() {
		Random random = new Random(20261205L);
		shape(random);
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				if (!inside[x][y]) {
					continue;
				}
				boolean frame = y < TOP_BAND || y >= H - SIDE || x < SIDE || x >= W - SIDE;
				int c = frame ? brick(x, y) : shade(tile(stone, x + 5, y + 3), 1.04);
				setP(x, y, c);
			}
		}
		frameBevel();
		plaque();
		recess(TRACK);
		recess(MAIN);
		cracks(random);
		mossCreep();
		lichenPatch(214, 120, 11, 9, 7);
		lichenPatch(222, 150, 9, 13, 11);
		lichenPatch(3, 40, 6, 8, 3);
		outline();
		vines(random);
		leafClump(-3, 58, 10, 15, 101);
		leafClump(184, 244, 11, 19, 202);
	}

	/** Which pixels are the tablet: a rectangle with chipped corners and the odd nick out of its edges. */
	static void shape(Random random) {
		inside = new boolean[W][H];
		for (int x = 0; x < W; x++) {
			for (int y = 0; y < H; y++) {
				inside[x][y] = true;
			}
		}
		// Corners worn round, each its own way (rows of how many pixels are gone).
		int[][] corners = {{4, 2, 1, 1}, {3, 2, 1}, {5, 3, 2, 1, 1}, {3, 1, 1}};
		for (int k = 0; k < 4; k++) {
			for (int row = 0; row < corners[k].length; row++) {
				for (int i = 0; i < corners[k][row]; i++) {
					int x = k % 2 == 0 ? i : W - 1 - i;
					int y = k < 2 ? row : H - 1 - row;
					inside[x][y] = false;
				}
			}
		}
		// Nicks: a pixel or two knocked off an edge.
		int[][] nicks = {{30, 0, 3}, {150, 0, 2}, {206, 0, 4}, {70, 1, 3}, {118, 1, 2}, {190, 1, 3}, {60, 2, 2}, {140, 3, 3}};
		for (int[] n : nicks) {
			for (int i = 0; i < n[2]; i++) {
				int depth = i == 0 || i == n[2] - 1 ? 1 : 2;
				for (int d = 0; d < depth; d++) {
					switch (n[1]) {
						case 0 -> inside[n[0] + i][d] = false;
						case 1 -> inside[n[0] + i][H - 1 - d] = false;
						case 2 -> inside[d][n[0] + i] = false;
						default -> inside[W - 1 - d][n[0] + i] = false;
					}
				}
			}
		}
	}

	/** The frame: stone bricks, a cracked one or a mossy one in some cells (more moss low down). */
	static int brick(int x, int y) {
		int cx = Math.floorDiv(x + 4, 16), cy = Math.floorDiv(y + 2, 16);
		int h = hash(cx, cy, 7);
		double low = y / (double) H;
		BufferedImage tile = (h % 100) < 12 + low * 45 ? mossyBricks : (h % 100) > 86 ? cracked : bricks;
		return shade(tile(tile, x + 4, y + 2), 0.94);
	}

	/** Raised frame, sunken face: light from the upper left. */
	static void frameBevel() {
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				if (!inside[x][y]) {
					continue;
				}
				boolean frame = y < TOP_BAND || y >= H - SIDE || x < SIDE || x >= W - SIDE;
				int c = getP(x, y);
				if (frame) {
					if (!in(x, y - 1) || !in(x - 1, y)) {
						c = shade(c, 1.22);
					} else if (!in(x, y + 1) || !in(x + 1, y)) {
						c = shade(c, 0.72);
					} else if (y == TOP_BAND - 1 && x >= SIDE && x < W - SIDE || x == SIDE - 1 && y >= TOP_BAND && y < H - SIDE) {
						c = shade(c, 0.74);
					} else if (y == H - SIDE && x >= SIDE && x < W - SIDE || x == W - SIDE && y >= TOP_BAND && y < H - SIDE) {
						c = shade(c, 1.2);
					}
				} else if (y == TOP_BAND || x == SIDE) {
					c = shade(c, 0.7);
				} else if (y == TOP_BAND + 1 || x == SIDE + 1) {
					c = shade(c, 0.88);
				}
				setP(x, y, c);
			}
		}
	}

	/** The title's plaque, carved into the top band: smoother, a shade darker, its edges cut in. */
	static void plaque() {
		int x0 = PLAQUE[0], y0 = PLAQUE[1], x1 = PLAQUE[2], y1 = PLAQUE[3];
		for (int y = y0; y <= y1; y++) {
			for (int x = x0; x <= x1; x++) {
				// Notched ends, like a carved cartouche.
				int fromEnd = Math.min(x - x0, x1 - x);
				int mid = (y0 + y1) / 2;
				if (fromEnd < Math.abs(y - mid) - 3) {
					continue;
				}
				int c = shade(tile(stone, x * 2 + 1, y * 2), 0.86);
				c = mix(c, 0xFF8C8A84, 0.35);
				boolean edgeTop = fromEnd < Math.abs(y - 1 - mid) - 3 || y == y0;
				boolean edgeBottom = fromEnd < Math.abs(y + 1 - mid) - 3 || y == y1;
				if (edgeTop || x == x0) {
					c = shade(c, 0.62);
				} else if (edgeBottom || x == x1) {
					c = shade(c, 1.18);
				}
				setP(x, y, c);
			}
		}
	}

	/** A recess carved into the face: dark, cooler, deepest under its top lip, its lower lip catching the light. */
	static void recess(int[] r) {
		for (int y = r[1]; y <= r[3]; y++) {
			double t = (y - r[1]) / (double) (r[3] - r[1]);
			for (int x = r[0]; x <= r[2]; x++) {
				int c = tile(stone, x + 9, y + 11);
				c = mix(shade(c, 0.34 + 0.1 * t), RECESS_TINT, 0.38);
				if (y == r[1] || x == r[0]) {
					c = shade(c, 0.45);
				} else if (y == r[1] + 1 || x == r[0] + 1) {
					c = shade(c, 0.72);
				}
				setP(x, y, c);
			}
		}
		for (int x = r[0]; x <= r[2] + 1; x++) {
			setP(x, r[3] + 1, shade(getP(x, r[3] + 1), 1.28));
		}
		for (int y = r[1]; y <= r[3] + 1; y++) {
			setP(r[2] + 1, y, shade(getP(r[2] + 1, y), 1.22));
		}
	}

	/** A few hairline cracks wandering in from the frame's edge: dark, with a lit lip under them. */
	static void cracks(Random random) {
		int[][] starts = {{0, 64, 1, 0}, {239, 96, -1, 0}, {98, 203, 0, -1}, {201, 203, 0, -1}, {150, 0, 0, 1}, {0, 170, 1, 0}};
		for (int[] s : starts) {
			int x = s[0], y = s[1];
			int length = 7 + random.nextInt(8);
			for (int i = 0; i < length; i++) {
				if (in(x, y) && !inRecess(x, y)) {
					setP(x, y, shade(getP(x, y), 0.48));
					if (in(x + 1, y + 1) && !inRecess(x + 1, y + 1)) {
						setP(x + 1, y + 1, shade(getP(x + 1, y + 1), 1.12));
					}
				}
				// Mostly onward, now and then a step aside: stepped, never a straight line.
				if (random.nextInt(3) == 0) {
					if (s[2] != 0) {
						y += random.nextBoolean() ? 1 : -1;
					} else {
						x += random.nextBoolean() ? 1 : -1;
					}
				} else {
					x += s[2];
					y += s[3];
				}
			}
		}
	}

	/** Moss creeping up from the bottom (most at the bottom left) and along the top band, never into the recesses. */
	static void mossCreep() {
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				if (!in(x, y) || inRecess(x, y)) {
					continue;
				}
				double fromBottom = (H - 1 - y) / 26.0;
				double fromLeft = x / 70.0;
				double grow = Math.max(0, 1.15 - fromBottom - fromLeft * 0.8);
				grow = Math.max(grow, Math.max(0, 0.95 - fromBottom * 1.6 - Math.abs(x - 150) / 140.0));
				grow = Math.max(grow, Math.max(0, 0.9 - (y / 6.0) - Math.min(x, W - x) / 70.0));
				grow = Math.max(grow, Math.max(0, 0.8 - x / 10.0 - Math.abs(y - 120) / 70.0));
				double n = noise(x / 5.0, y / 4.0, 11) * 0.7 + noise(x / 2.0, y / 2.0, 12) * 0.3;
				if (grow + n * 0.7 > 0.95) {
					int c = tile(moss, x + 3, y + 7);
					// A thin edge reads as a clump: darker where it's thinnest.
					if (grow + n * 0.7 < 1.03) {
						c = shade(c, 0.78);
					}
					setP(x, y, c);
				}
			}
		}
	}

	static void lichenPatch(int cx, int cy, int w, int h, int seed) {
		for (int y = cy - h / 2; y <= cy + h / 2; y++) {
			for (int x = cx - w / 2; x <= cx + w / 2; x++) {
				double dx = (x - cx) / (w / 2.0), dy = (y - cy) / (h / 2.0);
				if (!in(x, y) || inRecess(x, y) || dx * dx + dy * dy + noise(x / 2.0, y / 2.0, seed) * 0.6 > 1.0) {
					continue;
				}
				int c = tile(lichen, x + seed, y + seed * 3);
				if ((c >>> 24) > 0) {
					setP(x, y, shade(c, 1.08));
				}
			}
		}
	}

	static void outline() {
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				if (inside[x][y] && (!in(x - 1, y) || !in(x + 1, y) || !in(x, y - 1) || !in(x, y + 1))) {
					setP(x, y, OUTLINE);
				}
			}
		}
	}

	/** Vines hanging from the top band down the sides, a strand or two each, with leaves off them. */
	static void vines(Random random) {
		int[][] strands = {{4, 64}, {7, 38}, {13, 22}, {233, 88}, {229, 52}, {236, 30}, {57, 20}, {186, 26}};
		for (int[] s : strands) {
			int x = s[0];
			for (int y = 0; y < s[1]; y++) {
				if (y > 2 && random.nextInt(6) == 0) {
					x += random.nextBoolean() ? 1 : -1;
				}
				double end = (s[1] - y) / 6.0;
				for (int dx = 0; dx < 2; dx++) {
					paintVine(x + dx, y);
				}
				// A leaf off the strand every few pixels, thinning toward the end.
				if (y % 5 == 2 && end > 0.4) {
					int side = (y / 5) % 2 == 0 ? -1 : 2;
					paintVine(x + side, y);
					paintVine(x + side + (side < 0 ? -1 : 1), y);
					paintVine(x + side, y + 1);
				}
			}
		}
	}

	static void paintVine(int x, int y) {
		if (x < 0 || x >= W || y < 0 || y >= H + 0) {
			return;
		}
		int c = tile(vine, x * 3 + 1, y + 5);
		if ((c >>> 24) == 0) {
			c = 0xFF6B6B6B;
		}
		int v = multiply(c, VINE_TINT);
		setP(x, y, v);
		if (in(x + 1, y + 1) && !isVineAt(x + 1, y + 1)) {
			setP(x + 1, y + 1, shade(getP(x + 1, y + 1), 0.8));
		}
	}

	static boolean isVineAt(int x, int y) {
		int c = getP(x, y);
		int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
		return g > r + 10 && g > b + 10;
	}

	/**
	 * A clump of blue leaves heaped on the top edge between x0 and x1: up to {@code peak} rows above it and draping up to
	 * {@code drape} rows down over the frame, in lobes. Living leaves' own pixels, holes filled darker deep inside.
	 */
	static void leafClump(int x0, int x1, int peak, int drape, int seed) {
		double c = (x0 + x1) / 2.0, r = (x1 - x0) / 2.0;
		int[] topAt = new int[W], bottomAt = new int[W];
		for (int x = Math.max(0, x0); x <= Math.min(W - 1, x1); x++) {
			double d = (x - c) / r;
			double bump = Math.sqrt(Math.max(0, 1 - d * d));
			int up = (int) Math.round(peak * bump * (0.75 + 0.35 * noise(x / 3.0, 0.5, seed)));
			int down = (int) Math.round(drape * bump * (0.35 + 0.75 * noise(x / 4.0, 3.5, seed + 1)));
			topAt[x] = -up;
			bottomAt[x] = down;
			for (int y = -up; y <= down; y++) {
				int py = y + OVER;
				if (py < 0) {
					continue;
				}
				int fromEdge = Math.min(y + up, down - y);
				int leaf = tile(leaves, x + seed, y + seed * 2);
				if ((leaf >>> 24) == 0) {
					if (fromEdge < 2) {
						continue;
					}
					leaf = shade(LIVING_DEEP, 0.72);
				}
				// Lower leaves are in the heap's shadow.
				double depth = y > 0 ? 1.0 - Math.min(0.3, y / (double) Math.max(1, down) * 0.3) : 1.0;
				img.setRGB(x, py, shade(leaf, depth));
			}
		}
		// Their shadow on the stone under the drape.
		for (int x = Math.max(0, x0); x <= Math.min(W - 1, x1); x++) {
			if (topAt[x] == 0 && bottomAt[x] == 0) {
				continue;
			}
			for (int k = 1; k <= 2; k++) {
				int y = bottomAt[x] + k;
				if (in(x, y) && (img.getRGB(x, y + OVER) >>> 24) > 0) {
					setP(x, y, shade(getP(x, y), k == 1 ? 0.62 : 0.8));
				}
			}
		}
	}

	// --- Sprites ---

	static void sprites() {
		socket(0, 0);
		glow(20, 0, 24);
		bar(0, 24, false);
		bar(0, 30, true);
		medallion(0, 40, false);
		medallion(16, 40, true);
		glow(32, 40, 28);
		leaf(64, 40, LIVING_HI, LIVING_LO, 0);
		leaf(70, 40, 0xFF7FA35A, 0xFF4E7A35, 1);
		leaf(76, 40, LIVING, LIVING_DEEP, 2);
		mote(82, 40);
		bullet(88, 40);
		sprout(96, 40);
		residue(104, 40);
		stem(64, 48, false);
		stem(70, 48, true);
		button(0, 72, 0);
		button(0, 96, 1);
		button(0, 120, 2);
	}

	/** A stone socket: a raised rim lit from the upper left round a dark hollow, a tuft of moss in one corner. */
	static void socket(int ox, int oy) {
		for (int y = 0; y < 20; y++) {
			for (int x = 0; x < 20; x++) {
				boolean corner = (x == 0 || x == 19) && (y == 0 || y == 19);
				if (corner) {
					continue;
				}
				int c;
				boolean rim = x < 2 || y < 2 || x > 17 || y > 17;
				if (x == 0 || y == 0 || x == 19 || y == 19) {
					c = OUTLINE;
				} else if (rim) {
					c = shade(tile(stone, x + 3, y + 1), x == 1 || y == 1 ? 1.15 : 0.7);
				} else {
					double t = (y - 2) / 15.0;
					c = mix(shade(tile(stone, x, y + 4), 0.28 + t * 0.08), RECESS_TINT, 0.45);
					if (x == 2 || y == 2) {
						c = shade(c, 0.6);
					}
				}
				img.setRGB(ox + x, oy + y, c);
			}
		}
		int[][] tuft = {{1, 16}, {1, 17}, {2, 17}, {2, 18}, {3, 18}, {1, 15}, {4, 18}, {2, 16}};
		for (int[] p : tuft) {
			img.setRGB(ox + p[0], oy + p[1], tile(moss, p[0] + 5, p[1]));
		}
	}

	static void glow(int ox, int oy, int size) {
		double c = (size - 1) / 2.0;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				double d = Math.hypot(x - c, y - c) / (size / 2.0);
				double a = Math.max(0, 1 - d);
				a = a * a * (3 - 2 * a);
				img.setRGB(ox + x, oy + y, ((int) Math.round(a * 255) << 24) | 0xFFFFFF);
			}
		}
	}

	/** The vine bar: an empty carved groove, or a grown blue vine filling it, with leaf nubs. */
	static void bar(int ox, int oy, boolean grown) {
		for (int x = 0; x < 100; x++) {
			boolean end = x == 0 || x == 99;
			for (int y = 0; y < 6; y++) {
				if (end && (y == 0 || y == 5)) {
					continue;
				}
				int c;
				if (!grown) {
					c = y == 0 ? 0xFF0B0E0F : y == 5 ? 0xFF55534D : shade(mix(tile(stone, x, y), RECESS_TINT, 0.6), 0.32);
				} else {
					if (y == 0 || y == 5) {
						// Leaf nubs off the stem, alternating up and down.
						boolean nub = x % 9 == 4 && y == 0 || x % 9 == 0 && y == 5;
						if (!nub) {
							continue;
						}
						c = y == 0 ? LIVING_HI : LIVING_LO;
					} else {
						double n = noise(x / 2.5, y, 41);
						c = y == 1 ? LIVING_HI : y == 4 ? LIVING_DEEP : n > 0.62 ? LIVING_HI : n < 0.3 ? LIVING_LO : LIVING;
						if (x % 13 == 6 && y == 2) {
							c = LIVING_PALE;
						}
					}
				}
				img.setRGB(ox + x, oy + y, c);
			}
		}
	}

	/** A round stone medallion with an eye carved in it: closed and dark, or open, blue and glowing (the trees' nodes). */
	static void medallion(int ox, int oy, boolean lit) {
		double c = 7.5;
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				double d = Math.hypot(x - c, y - c);
				if (d > 7.6) {
					continue;
				}
				int col;
				if (d > 6.7) {
					col = OUTLINE;
				} else {
					col = shade(tile(stone, x + 2, y + 6), lit ? 1.05 : 0.72);
					// Lit from the upper left.
					double lightness = ((c - x) + (c - y)) / 14.0;
					if (d > 5.2) {
						col = shade(col, 1.0 + lightness * 0.35);
					}
				}
				img.setRGB(ox + x, oy + y, col);
			}
		}
		// The eye: an almond, closed (a carved line) or open with a glowing iris.
		for (int x = 3; x <= 12; x++) {
			int half = (int) Math.round(Math.sqrt(Math.max(0, 1 - Math.pow((x - 7.5) / 5.0, 2))) * 2.6);
			for (int y = 8 - half; y <= 7 + half; y++) {
				if (!lit) {
					if (y == 7 || y == 8 && (x == 3 || x == 12)) {
						img.setRGB(ox + x, oy + y, 0xFF26292A);
					}
					continue;
				}
				double di = Math.hypot(x - 7.5, y - 7.5);
				int col = di < 1.0 ? LIVING_PALE : di < 2.2 ? LIVING_HI : y == 8 - half || y == 7 + half ? 0xFF1E2A44 : LIVING_LO;
				img.setRGB(ox + x, oy + y, col);
			}
			if (!lit && x % 3 == 0) {
				img.setRGB(ox + x, oy + 8, 0xFF5B5A55);
			}
		}
	}

	static void leaf(int ox, int oy, int light, int dark, int variant) {
		String[][] shapes = {
				{"..#..", ".#x#.", "#xxx#", ".#x#.", "..#.."},
				{"...##", "..#x#", ".#x#.", "#x#..", "##..."},
				{".##..", "#xx#.", "#xxx#", ".#xx#", "..##."}};
		String[] s = shapes[variant];
		for (int y = 0; y < 5; y++) {
			for (int x = 0; x < 5; x++) {
				char ch = s[y].charAt(x);
				if (ch != '.') {
					img.setRGB(ox + x, oy + y, ch == 'x' ? light : dark);
				}
			}
		}
	}

	static void mote(int ox, int oy) {
		img.setRGB(ox + 1, oy + 1, 0xFFFFFFFF);
		int arm = 0x88FFFFFF;
		img.setRGB(ox, oy + 1, arm);
		img.setRGB(ox + 2, oy + 1, arm);
		img.setRGB(ox + 1, oy, arm);
		img.setRGB(ox + 1, oy + 2, arm);
	}

	static void bullet(int ox, int oy) {
		String[] s = {"...#...", "..#o#..", ".#o.o#.", "#o...o#", ".#o.o#.", "..#o#..", "...#..."};
		for (int y = 0; y < 7; y++) {
			for (int x = 0; x < 7; x++) {
				char ch = s[y].charAt(x);
				if (ch == '#') {
					img.setRGB(ox + x, oy + y, 0xFF8F897C);
				} else if (ch == 'o') {
					img.setRGB(ox + x, oy + y, LIVING_HI);
				}
			}
		}
	}

	static void sprout(int ox, int oy) {
		String[] s = {".hh.hh.", "hgg.ggh", ".gg.gg.", "...s...", "...s...", "..sss..", "......."};
		for (int y = 0; y < 7; y++) {
			for (int x = 0; x < 7; x++) {
				int c = switch (s[y].charAt(x)) {
					case 'h' -> 0xFFB6DC84;
					case 'g' -> 0xFF7FB04C;
					case 's' -> 0xFF4E7A35;
					default -> 0;
				};
				if (c != 0) {
					img.setRGB(ox + x, oy + y, c);
				}
			}
		}
	}

	/** Ritual residue: a little heap of glowing dust in a stone bowl. */
	static void residue(int ox, int oy) {
		String[] s = {
				"............",
				".....p......",
				"....php.....",
				"...phhlp....",
				"..phhlllp...",
				".#########..",
				".#sssssss#..",
				"..#sssss#...",
				"...#####....",
				"............",
				"............",
				"............"};
		for (int y = 0; y < 12; y++) {
			for (int x = 0; x < 12; x++) {
				int c = switch (s[y].charAt(x)) {
					case 'p' -> LIVING_LO;
					case 'h' -> LIVING_PALE;
					case 'l' -> LIVING_HI;
					case '#' -> OUTLINE;
					case 's' -> shade(tile(stone, x, y), y == 6 ? 1.1 : 0.8);
					default -> 0;
				};
				if (c != 0) {
					img.setRGB(ox + x, oy + 1 + y, c);
				}
			}
		}
	}

	/** The track's stem, a vertical tile: a woody grey-green vine, or the same grown blue and alive. */
	static void stem(int ox, int oy, boolean lit) {
		for (int y = 0; y < 16; y++) {
			int wobble = (y / 4) % 2;
			for (int x = 0; x < 5; x++) {
				boolean core = x >= 1 + wobble && x <= 2 + wobble;
				boolean nub = (y == 5 && x == 0) || (y == 12 && x == 4);
				if (!core && !nub) {
					continue;
				}
				int c = lit ? (x == 1 + wobble ? LIVING_HI : LIVING_LO) : (x == 1 + wobble ? 0xFF56604F : 0xFF384034);
				if (nub) {
					c = lit ? LIVING : 0xFF4A5444;
				}
				img.setRGB(ox + x, oy + y, c);
			}
		}
	}

	/**
	 * The offering button: a stone slab, sealed (dark, a vine across it), ready (an inlaid border glowing blue) or
	 * hovered (brighter).
	 */
	static void button(int ox, int oy, int state) {
		int w = 112, h = 22;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				boolean corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1);
				if (corner) {
					continue;
				}
				int c;
				if (x == 0 || y == 0 || x == w - 1 || y == h - 1) {
					c = OUTLINE;
				} else {
					double base = state == 0 ? 0.62 : state == 1 ? 0.86 : 1.0;
					c = shade(tile(stone, x + 7, y + 2), base);
					if (x == 1 || y == 1) {
						c = shade(c, 1.25);
					} else if (x == w - 2 || y == h - 2) {
						c = shade(c, 0.62);
					}
					// The inlay: a groove two pixels in, glowing when ready.
					boolean inlay = (x == 3 || x == w - 4) && y >= 3 && y <= h - 4 || (y == 3 || y == h - 4) && x >= 3 && x <= w - 4;
					if (inlay) {
						c = state == 0 ? shade(c, 0.6) : state == 1 ? LIVING : LIVING_PALE;
					}
				}
				img.setRGB(ox + x, oy + y, c);
			}
		}
		// Moss on the left end of every slab; a vine across the sealed one.
		int[][] tuft = {{1, 17}, {1, 18}, {2, 19}, {1, 19}, {2, 20}, {3, 20}, {4, 20}, {1, 16}, {2, 18}, {5, 20}};
		for (int[] p : tuft) {
			img.setRGB(ox + p[0], oy + p[1], tile(moss, p[0] + 9, p[1]));
		}
		if (state == 0) {
			int y = 6;
			for (int x = 8; x < w - 10; x++) {
				if (x % 7 == 0) {
					y += (x / 7) % 3 == 0 ? 1 : (x / 7) % 3 == 1 ? -1 : 0;
					y = Math.max(4, Math.min(h - 6, y));
				}
				int v = multiply(tile(vine, x, y + 3) >>> 24 == 0 ? 0xFF7A7A7A : tile(vine, x, y + 3), VINE_TINT);
				img.setRGB(ox + x, oy + y, v);
				img.setRGB(ox + x, oy + y + 1, shade(v, 0.75));
				if (x % 6 == 3) {
					img.setRGB(ox + x, oy + y - 1, shade(v, 1.2));
				}
			}
		}
	}

	// --- Helpers ---

	static boolean in(int x, int y) {
		return x >= 0 && y >= 0 && x < W && y < H && inside[x][y];
	}

	static boolean inRecess(int x, int y) {
		return within(TRACK, x, y) || within(MAIN, x, y);
	}

	static boolean within(int[] r, int x, int y) {
		return x >= r[0] && x <= r[2] + 1 && y >= r[1] && y <= r[3] + 1;
	}

	static void setP(int x, int y, int c) {
		img.setRGB(x, y + OVER, c);
	}

	static int getP(int x, int y) {
		return img.getRGB(x, y + OVER);
	}

	static int tile(BufferedImage t, int x, int y) {
		return t.getRGB(Math.floorMod(x, t.getWidth()), Math.floorMod(y, t.getHeight()));
	}

	static int shade(int c, double f) {
		int a = c >>> 24;
		int r = clamp((int) Math.round((c >> 16 & 0xFF) * f));
		int g = clamp((int) Math.round((c >> 8 & 0xFF) * f));
		int b = clamp((int) Math.round((c & 0xFF) * f));
		return a << 24 | r << 16 | g << 8 | b;
	}

	static int mix(int a, int b, double t) {
		int r = (int) Math.round((a >> 16 & 0xFF) * (1 - t) + (b >> 16 & 0xFF) * t);
		int g = (int) Math.round((a >> 8 & 0xFF) * (1 - t) + (b >> 8 & 0xFF) * t);
		int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
		return 0xFF000000 | r << 16 | g << 8 | bl;
	}

	/** {@code c} tinted by {@code tint}, the way the game tints grey foliage (each channel multiplied). */
	static int multiply(int c, int tint) {
		int r = (c >> 16 & 0xFF) * (tint >> 16 & 0xFF) / 255 * 2;
		int g = (c >> 8 & 0xFF) * (tint >> 8 & 0xFF) / 255 * 2;
		int b = (c & 0xFF) * (tint & 0xFF) / 255 * 2;
		return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
	}

	static int clamp(int v) {
		return Math.max(0, Math.min(255, v));
	}

	static int hash(int x, int y, int seed) {
		int h = x * 374761393 + y * 668265263 + seed * 982451653;
		h = (h ^ (h >>> 13)) * 1274126177;
		return (h ^ (h >>> 16)) & 0x7FFFFFFF;
	}

	/** Smooth value noise in [0, 1]. */
	static double noise(double x, double y, int seed) {
		int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
		double fx = x - x0, fy = y - y0;
		fx = fx * fx * (3 - 2 * fx);
		fy = fy * fy * (3 - 2 * fy);
		double a = hash(x0, y0, seed) / (double) 0x7FFFFFFF, b = hash(x0 + 1, y0, seed) / (double) 0x7FFFFFFF;
		double c = hash(x0, y0 + 1, seed) / (double) 0x7FFFFFFF, d = hash(x0 + 1, y0 + 1, seed) / (double) 0x7FFFFFFF;
		return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy;
	}

	static BufferedImage read(ZipFile zip, String block) throws Exception {
		try (InputStream in = zip.getInputStream(zip.getEntry("assets/minecraft/textures/block/" + block + ".png"))) {
			BufferedImage read = ImageIO.read(in);
			BufferedImage argb = new BufferedImage(read.getWidth(), read.getHeight(), BufferedImage.TYPE_INT_ARGB);
			argb.getGraphics().drawImage(read, 0, 0, null);
			return argb;
		}
	}

	static void write(Path out) throws Exception {
		Files.createDirectories(out.getParent());
		ImageIO.write(img, "png", new File(out.toString()));
		System.out.println("wrote " + out);
	}
}
