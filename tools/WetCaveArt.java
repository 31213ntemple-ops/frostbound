import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Item, block and screen art of the Wet Forested Caves (run from the project root):
 *
 * <pre>
 *   java tools/WetCaveArt.java
 * </pre>
 *
 * Items are 16×16 pixel grids with a palette each (one character a colour, '.' clear), outlined and lit from the
 * upper left; the rest is worked out in code:
 *
 *  - Enchanted Vines: a coiling vine with three leaves and violet sparks that twinkle (animated).
 *  - Ritual Residue: a stone dish of violet ash, teal and gold motes rising from it (animated).
 *  - Commander's Pauldron: a slanted blackstone shoulder plate, rimmed in gold, three iron spikes.
 *  - Spiked Gloves: a leather glove with iron spikes over the knuckles and a gold cuff.
 *  - Entrapping Seed: a Forestling's seed pod, a glowing eye in its husk, a tendril.
 *  - Duplex Crystal: a double-ended crystal grown in two halves, teal and violet, a seam of light between them, two
 *    small shards floating beside it; a glint sweeps along it (animated).
 *  - Blocks: the Ancient Glyph (carved runestone, a glowing teal rune) and the Glyph Line, dim and active.
 *  - The Entrapment effect's icon, and the vines that close in round the screen while entrapped
 *    (textures/misc/entrapment_outline.png).
 *  - The Copper Shield (textures/entity/copper_shield.png, the vanilla shield's layout): copper plates, rivets, a
 *    verdigris leaf emblem.
 *
 * Deterministic: running it again gives the same files.
 */
public class WetCaveArt {
	static final Path OUT = Path.of("src/main/resources/assets/frostbound/textures");

	public static void main(String[] args) throws Exception {
		vines();
		residue();
		pauldron();
		gloves();
		seed();
		duplex();
		glyphBlocks();
		effectIcon();
		outline();
		copperShield();
		rainDrop();
		System.out.println("done");
	}

	// ---- Items ----

	static void vines() throws Exception {
		Map<Character, Integer> p = pal("k=1A2610", "s=3D6127", "S=66943E", "d=2E521F", "g=4F7A31", "l=82AE52", "p=8A5CD8", "P=E2D4FF");
		String[] rows = {
				"................",
				".........kkk....",
				"........kllgk...",
				"...P...klggdk...",
				".......kgddk....",
				"....kk..kks.....",
				"...klgk..kSk....",
				"..klggdk.kSk....",
				"..kgddkSkSsk.p..",
				"...kkk.kSsk.....",
				"......kSsk.kkk..",
				".....kSsk.klgdk.",
				".p..kSsk.klggdk.",
				"...kSsk...kddk..",
				"..kSk......kk...",
				"...k............"};
		BufferedImage still = grid(p, rows);
		// The sparks twinkle in turn: each frame lights one and dims the rest.
		int[][] sparks = {{3, 3}, {13, 8}, {1, 12}, {14, 1}};
		List<BufferedImage> frames = new ArrayList<>();
		for (int f = 0; f < sparks.length; f++) {
			BufferedImage img = copy(still);
			for (int i = 0; i < sparks.length; i++) {
				int[] s = sparks[i];
				img.setRGB(s[0], s[1], 0);
				if (i == f) {
					img.setRGB(s[0], s[1], argb(p.get('P')));
					plus(img, s[0], s[1], argb(p.get('p')));
				} else if (i == (f + 1) % sparks.length) {
					img.setRGB(s[0], s[1], argb(p.get('p')));
				}
			}
			frames.add(img);
		}
		animated(frames, "item/enchanted_vines", new int[][] {{0, 8}, {1, 8}, {2, 8}, {3, 8}});
	}

	static void residue() throws Exception {
		Map<Character, Integer> p = pal("k=1A1620", "a=3A3446", "b=5A4E6A", "c=8A7AA8", "C=B2A4CC", "t=6FF0E0", "y=F2D872",
				"B=4B5158", "D=2A2E33", "L=737B84", "H=9AA2AA");
		String[] rows = {
				"................",
				"................",
				"................",
				"................",
				"................",
				"......kkkk......",
				".....kCcbck.....",
				"....kCcbbabk....",
				"...kCcbtbbabk...",
				"..kccbbbabaaak..",
				".kHLLLLLLLLLLDk.",
				".kLBBBBBBBBBBDk.",
				"..kBBBBBBBBBDk..",
				"...kDBBBBBDDk...",
				"....kkkkkkkk....",
				"................"};
		BufferedImage base = grid(p, rows);
		// Motes rise from the ash and fade: x, start row, colour.
		int[][] motes = {{7, 4, 't'}, {10, 2, 'y'}, {5, 0, 't'}, {9, 5, 't'}, {6, 3, 'y'}};
		List<BufferedImage> frames = new ArrayList<>();
		int[][] order = new int[8][];
		for (int f = 0; f < 8; f++) {
			BufferedImage img = copy(base);
			for (int[] m : motes) {
				int y = Math.floorMod(m[1] - f, 6);
				if (y < 5 && (img.getRGB(m[0], y) >>> 24) == 0) {
					int c = p.get((char) m[2]);
					img.setRGB(m[0], y, y <= 1 ? argb(blend(c, 0x5A4E6A, 0.4)) : argb(c));
				}
			}
			frames.add(img);
			order[f] = new int[] {f, 4};
		}
		animated(frames, "item/ritual_residue", order);
	}

	static void pauldron() throws Exception {
		Map<Character, Integer> p = pal("k=0E0B10", "1=1C181D", "2=28232A", "3=353037", "4=433D46", "5=524B55", "6=6A6270",
				"g=7A5A16", "G=C09A30", "w=F2D872", "s=8C8C96", "S=E0E0E8");
		String[] rows = {
				"................",
				"......S.........",
				"......sk..S.....",
				".....ksk..sk..S.",
				"....kGwGkksk.sk.",
				"...kG6554Gwkksk.",
				"..kG6554433GGwGk",
				".kG65544332221Gk",
				".kw6544332221gk.",
				"kG654433222111gk",
				"kG54433221111gk.",
				"kgG4332111gggk..",
				".kggG21ggkkkk...",
				"..kkgggkk.......",
				"....kkk.........",
				"................"};
		write(grid(p, rows), "item/commander_pauldron.png");
	}

	static void gloves() throws Exception {
		Map<Character, Integer> p = pal("k=1A110C", "1=3B281E", "2=4C3427", "3=5D4131", "4=6F4F3C", "5=8A6A52", "s=8C8C96", "S=E0E0E8",
				"g=9C7A22", "G=DEBB45", "w=F2D872");
		String[] rows = {
				"................",
				"....kk.kk.kk....",
				"...k54kk4kk43k..",
				"...k43kk3kk32k..",
				"...k43kk3kk32kk.",
				"...k43kk3kk32k4k",
				"...k43k43k432k3k",
				"..Sk5S4kS4kS2k3k",
				"..sksskssksssk2k",
				"..k5444433332k1k",
				"..k4443333222k1k",
				"...k44332221kk..",
				"...kwGGGGGGggk..",
				"...kGGGGGGgggk..",
				"....kkkkkkkkk...",
				"................"};
		write(grid(p, rows), "item/spiked_gloves.png");
	}

	static void seed() throws Exception {
		Map<Character, Integer> p = pal("k=17240E", "d=2E521F", "g=4F7A31", "l=6AAA44", "L=A8D46A", "v=3B2A1C", "y=F4E86A", "Y=FFFBD0");
		String[] rows = {
				"................",
				"................",
				"................",
				"......kkkk......",
				".....kLllgk.....",
				"....kLllgggk....",
				"...kLlgykggdk...",
				"...klgyYykgdk...",
				"...klgkyggddk...",
				"...kggggggddk...",
				"....kdgggddk....",
				".....kdddvk.....",
				"......kkkkvk....",
				"...........vk...",
				"............v...",
				"................"};
		write(grid(p, rows), "item/entrapping_seed.png");
	}

	/** A double-ended crystal in two halves (teal left, violet right), a seam of light, two shards at its foot. */
	static void duplex() throws Exception {
		int k = 0x0E0C18;
		int[] teal = {0x0E3E5A, 0x167A96, 0x2EB8D0, 0x8AF0F6};
		int[] violet = {0x34145A, 0x5A2A96, 0x8A56CC, 0xC8A8F4};
		int seam = 0xF4F8FF;
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		// Main crystal: tips at rows 1 and 14, three wide each side of the seam (between columns 7 and 8).
		for (int y = 1; y <= 14; y++) {
			int half = Math.min(Math.min(y - 1, 14 - y) + 1, 3);
			for (int x = 8 - half; x < 8 + half; x++) {
				boolean left = x < 8;
				int from = left ? 8 - half : 7 + half;
				int depth = Math.abs(x - from);
				int c;
				if (x == 7) {
					c = seam;
				} else if (left) {
					c = teal[Math.max(0, Math.min(3, 3 - depth - (y > 8 ? 1 : 0)))];
				} else {
					c = violet[Math.max(0, Math.min(3, 1 + (depth > 0 ? 1 : 0) - (y > 8 ? 1 : 0)))];
				}
				img.setRGB(x, y, argb(c));
			}
		}
		// Two small shards floating beside it: teal upper left, violet lower right.
		int[][] shards = {{2, 4, 3}, {2, 5, 2}, {3, 5, 2}, {2, 6, 1}, {13, 10, 2}, {13, 11, 2}, {12, 11, 1}, {13, 12, 0}};
		for (int[] s : shards) {
			img.setRGB(s[0], s[1], argb(s[0] < 8 ? teal[s[2]] : violet[s[2] + 1 > 3 ? 3 : s[2] + 1]));
		}
		outline(img, k);
		BufferedImage still = img;
		List<BufferedImage> frames = new ArrayList<>();
		frames.add(still);
		for (int band = 0; band <= 26; band += 2) {
			BufferedImage f = copy(still);
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					int c = f.getRGB(x, y);
					if ((c >>> 24) == 0 || (c & 0xFFFFFF) == k) {
						continue;
					}
					int d = x + (15 - y) - band;
					if (d == 0 || d == 1) {
						f.setRGB(x, y, argb(blend(c & 0xFFFFFF, 0xFFFFFF, 0.55)));
					}
				}
			}
			frames.add(f);
		}
		int[][] order = new int[frames.size()][];
		order[0] = new int[] {0, 40};
		for (int i = 1; i < frames.size(); i++) {
			order[i] = new int[] {i, 1};
		}
		animated(frames, "item/duplex_crystal", order);
	}

	// ---- Blocks ----

	static void glyphBlocks() throws Exception {
		int[] stone = {0x22262B, 0x2A2E33, 0x3A3F45, 0x4B5158, 0x5E656D};
		// The Ancient Glyph: carved runestone, a rune in the middle, chiselled border.
		BufferedImage glyph = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				boolean edge = x == 0 || y == 0 || x == 15 || y == 15;
				int level = edge ? (x == 0 || y == 0 ? 3 : 1) : 2 + noise(x, y, 3);
				glyph.setRGB(x, y, argb(stone[Math.max(0, Math.min(4, level))]));
			}
		}
		int rune = 0x5FE0D0, runeDim = 0x2E8A80;
		int[][] runeLines = {{8, 3, 8, 12}, {5, 5, 11, 5}, {5, 5, 5, 8}, {11, 9, 11, 12}, {6, 12, 11, 12}, {4, 9, 8, 9}};
		for (int[] l : runeLines) {
			line(glyph, l[0], l[1], l[2], l[3], rune);
		}
		for (int y = 1; y < 15; y++) {
			for (int x = 1; x < 15; x++) {
				if ((glyph.getRGB(x, y) & 0xFFFFFF) == rune && (glyph.getRGB(x + 1, y + 1) & 0xFFFFFF) != rune) {
					glyph.setRGB(x + 1, y + 1, argb(runeDim));
				}
			}
		}
		write(glyph, "block/ancient_glyph.png");
		// Glyph lines: dark tiles with a channel; dim at rest, bright when the glyph is about to strike.
		for (boolean active : new boolean[] {false, true}) {
			BufferedImage tile = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
			int core = active ? 0xB8FFF6 : 0x2E8A80, glow = active ? 0x5FE0D0 : 0x1E5A56;
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					int cx = Math.abs(x * 2 - 15), cy = Math.abs(y * 2 - 15);
					int c;
					if (cx <= 1 || cy <= 1) {
						c = core;
					} else if (cx <= 3 || cy <= 3) {
						c = glow;
					} else {
						boolean seam = x % 8 == 0 || y % 8 == 0;
						c = stone[seam ? 0 : 1 + (noise(x, y, 9) + 1) / 2];
					}
					tile.setRGB(x, y, argb(c));
				}
			}
			write(tile, "block/glyph_line" + (active ? "_active" : "") + ".png");
		}
	}

	// ---- The effect and the overlay ----

	static void effectIcon() throws Exception {
		Map<Character, Integer> p = pal("k=1A2610", "s=3D6127", "S=66943E", "d=2E521F", "g=4F7A31", "l=82AE52");
		String[] rows = {
				"..................",
				"......kkkkkk......",
				"....kkSSssSSkk....",
				"...kSsk....ksSk...",
				"..kSk.kk....kSsk..",
				"..kSk.klk....kSk..",
				".kSk..kgk.....kSk.",
				".kSk...k......kSk.",
				".kSsk........ksSk.",
				".kSk......kk..kSk.",
				".kSk.....klgk.kSk.",
				"..kSk....kggk.kSk.",
				"..kSsk....kk.ksk..",
				"...kSsk....kssk...",
				"....kkSSssSSkk....",
				"......kkkkkk......",
				"..................",
				".................."};
		write(grid(p, rows), "mob_effect/entrapment.png");
	}

	/** The cave rain's drop: a thin streak, faint at its tail and brightest at its head (the bottom), pale blue. */
	static void rainDrop() throws Exception {
		BufferedImage img = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 8; y++) {
			int alpha = 40 + y * 30;
			int rgb = y >= 6 ? 0xE4F0FF : 0xB8CCE8;
			img.setRGB(3, y, (Math.min(255, alpha) << 24) | rgb);
			if (y >= 5) {
				img.setRGB(4, y, ((alpha / 3) << 24) | 0xB8CCE8);
			}
		}
		write(img, "particle/cave_rain.png");
	}

	/** Vines creeping in from the screen's edge, thickest in the corners, leaves on them; clear in the middle. */
	static void outline() throws Exception {
		int n = 256;
		BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
		int[] leaf = {0x223D17, 0x2E521F, 0x3B6828, 0x4C7F33, 0x62983F};
		int[] stem = {0x2B1F14, 0x3A2A1B, 0x4A3623};
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				double edge = Math.min(Math.min(x, y), Math.min(n - 1 - x, n - 1 - y)) / (double) n;
				double corner = Math.min(Math.hypot(x, y), Math.min(Math.hypot(n - x, y), Math.min(Math.hypot(x, n - y), Math.hypot(n - x, n - y)))) / n;
				double wobble = 0.03 * Math.sin(x * 0.11) + 0.03 * Math.sin(y * 0.13) + 0.025 * Math.sin((x + y) * 0.07);
				double reach = 0.07 + wobble + Math.max(0, 0.22 - corner) * 0.8;
				if (edge < reach) {
					double depth = edge / Math.max(0.01, reach);
					int h = hash(x / 3, y / 3, 7);
					int c = depth < 0.5 ? leaf[1 + Math.floorMod(h, 3)] : (Math.floorMod(h, 5) == 0 ? stem[1] : leaf[Math.floorMod(h, 4)]);
					int alpha = depth > 0.85 ? (int) (255 * (1 - depth) / 0.15) : 255;
					if (depth > 0.6 && Math.floorMod(hash(x / 2, y / 2, 3), 4) == 0) {
						continue;
					}
					img.setRGB(x, y, (Math.max(0, Math.min(255, alpha)) << 24) | c);
				}
			}
		}
		// Tendrils curling further in.
		for (int t = 0; t < 28; t++) {
			int side = t % 4, at = 20 + Math.floorMod(hash(t, 1, 5), n - 40);
			double len = 26 + Math.floorMod(hash(t, 2, 5), 30);
			for (int s = 0; s < len; s++) {
				double curl = Math.sin(s * 0.18 + t) * 5;
				int x, y;
				switch (side) {
					case 0 -> { x = at + (int) curl; y = 12 + s; }
					case 1 -> { x = n - 13 - s; y = at + (int) curl; }
					case 2 -> { x = at + (int) curl; y = n - 13 - s; }
					default -> { x = 12 + s; y = at + (int) curl; }
				}
				for (int dx = 0; dx < 2; dx++) {
					if (x + dx >= 0 && x + dx < n && y >= 0 && y < n) {
						img.setRGB(x + dx, y, argb(stem[s % 3 == 0 ? 2 : 1]));
					}
				}
				if (s % 9 == 4) {
					for (int dy = -2; dy <= 2; dy++) {
						for (int dx = -2; dx <= 2; dx++) {
							if (Math.abs(dx) + Math.abs(dy) <= 2 && x + dx + 2 >= 0 && x + dx + 2 < n && y + dy >= 0 && y + dy < n) {
								img.setRGB(x + dx + 2, y + dy, argb(leaf[2 + (dx < 0 ? 1 : 0)]));
							}
						}
					}
				}
			}
		}
		write(img, "misc/entrapment_outline.png");
	}

	// ---- The copper shield ----

	/** In the vanilla shield's layout: the plate a 12×22×1 box at (0, 0), the handle 2×6×6 at (26, 0). */
	static void copperShield() throws Exception {
		BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
		int[] copper = {0x6D3A22, 0x8C4A2C, 0xB4643C, 0xD27F52, 0xE89C70};
		int[] verdigris = {0x2F6B5E, 0x3E8A78, 0x5AAE98};
		box(img, 0, 0, 12, 22, 1, (face, x, y, w, h) -> {
			if (face == 3) {
				// The front: a rim, rivets, a verdigris leaf down the middle.
				boolean rim = x == 0 || y == 0 || x == w - 1 || y == h - 1;
				if (rim) {
					return copper[x == 0 || y == 0 ? 4 : 1];
				}
				if ((x == 1 || x == w - 2) && (y == 1 || y == h - 2 || y == h / 2)) {
					return copper[4];
				}
				int cx = w / 2;
				int mid = h / 2;
				int half = (int) Math.round(3.4 * Math.sin(Math.PI * (y - 2) / (h - 4.0)));
				if (y >= 2 && y <= h - 3 && Math.abs(x * 2 + 1 - w) <= half * 2) {
					if (x == cx || x == cx - 1) {
						return verdigris[2];
					}
					return verdigris[(x + y) % 4 == 0 ? 0 : 1];
				}
				int level = 2 + (y < mid ? 1 : 0) + noise(x, y, 4) - (x > w * 2 / 3 ? 1 : 0);
				if (noise(x, y, 8) > 0 && noise(x + 3, y, 2) > 0) {
					return verdigris[0];
				}
				return copper[Math.max(0, Math.min(4, level))];
			}
			if (face == 5) {
				// The back: planks of darker copper.
				return copper[(y % 6 == 0 ? 0 : 1) + (noise(x, y, 6) > 0 ? 1 : 0)];
			}
			return copper[1 + (face == 0 ? 2 : 0)];
		});
		box(img, 26, 0, 2, 6, 6, (face, x, y, w, h) -> face == 3 || face == 5 ? 0x3B281E : (y % 2 == 0 ? 0x4C3427 : 0x5D4131));
		write(img, "entity/copper_shield.png");
	}

	interface Face {
		int colour(int face, int x, int y, int w, int h);
	}

	/** Paints a box-UV box of w × h × d at (u, v); faces 0 top, 1 bottom, 2 right side, 3 front, 4 left side, 5 back. */
	static void box(BufferedImage img, int u, int v, int w, int h, int d, Face painter) {
		int[][] rects = {{u + d, v, w, d}, {u + d + w, v, w, d}, {u, v + d, d, h}, {u + d, v + d, w, h}, {u + d + w, v + d, d, h},
				{u + d + w + d, v + d, w, h}};
		for (int f = 0; f < 6; f++) {
			int[] r = rects[f];
			for (int y = 0; y < r[3]; y++) {
				for (int x = 0; x < r[2]; x++) {
					img.setRGB(r[0] + x, r[1] + y, argb(painter.colour(f, x, y, r[2], r[3])));
				}
			}
		}
	}

	// ---- Helpers ----

	static int argb(int rgb) {
		return 0xFF000000 | rgb;
	}

	static int blend(int a, int b, double t) {
		int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
		return r << 16 | g << 8 | bl;
	}

	static int hash(int x, int y, int salt) {
		int h = x * 73856093 ^ y * 19349663 ^ salt * 83492791;
		h ^= h >>> 13;
		h *= 0x5bd1e995;
		return h ^ (h >>> 15);
	}

	static int noise(int x, int y, int salt) {
		int r = Math.floorMod(hash(x, y, salt), 10);
		return r < 2 ? -1 : r > 7 ? 1 : 0;
	}

	static void plus(BufferedImage img, int x, int y, int c) {
		int[][] arms = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int[] a : arms) {
			int px = x + a[0], py = y + a[1];
			if (px >= 0 && py >= 0 && px < img.getWidth() && py < img.getHeight() && (img.getRGB(px, py) >>> 24) == 0) {
				img.setRGB(px, py, c);
			}
		}
	}

	static void line(BufferedImage img, int x0, int y0, int x1, int y1, int c) {
		int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
		for (int i = 0; i <= steps; i++) {
			int x = x0 + (steps == 0 ? 0 : (x1 - x0) * i / steps), y = y0 + (steps == 0 ? 0 : (y1 - y0) * i / steps);
			img.setRGB(x, y, argb(c));
		}
	}

	/** An outline round everything drawn (clear pixels next to drawn ones). */
	static void outline(BufferedImage img, int colour) {
		int w = img.getWidth(), h = img.getHeight();
		boolean[][] drawn = new boolean[w][h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				drawn[x][y] = (img.getRGB(x, y) >>> 24) != 0;
			}
		}
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				if (drawn[x][y]) {
					continue;
				}
				boolean next = (x > 0 && drawn[x - 1][y]) || (x < w - 1 && drawn[x + 1][y]) || (y > 0 && drawn[x][y - 1]) || (y < h - 1 && drawn[x][y + 1]);
				if (next) {
					img.setRGB(x, y, argb(colour));
				}
			}
		}
	}

	static Map<Character, Integer> pal(String... entries) {
		Map<Character, Integer> p = new HashMap<>();
		for (String e : entries) {
			p.put(e.charAt(0), Integer.parseInt(e.substring(2), 16));
		}
		return p;
	}

	static BufferedImage grid(Map<Character, Integer> pal, String... rows) {
		int w = rows[0].length();
		BufferedImage img = new BufferedImage(w, rows.length, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < rows.length; y++) {
			if (rows[y].length() != w) {
				throw new IllegalArgumentException("Row " + y + " is " + rows[y].length() + " wide, not " + w + ": " + rows[y]);
			}
			for (int x = 0; x < w; x++) {
				char c = rows[y].charAt(x);
				if (c == '.') {
					continue;
				}
				Integer colour = pal.get(c);
				if (colour == null) {
					throw new IllegalArgumentException("No colour for '" + c + "' in row " + y);
				}
				img.setRGB(x, y, argb(colour));
			}
		}
		return img;
	}

	static BufferedImage copy(BufferedImage img) {
		BufferedImage c = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
		c.setData(img.getData());
		return c;
	}

	/** A vertical strip of {@code frames} and its .mcmeta: {@code order} is {frame, ticks} pairs. */
	static void animated(List<BufferedImage> frames, String path, int[][] order) throws Exception {
		BufferedImage strip = new BufferedImage(16, 16 * frames.size(), BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < frames.size(); i++) {
			strip.getGraphics().drawImage(frames.get(i), 0, 16 * i, null);
		}
		write(strip, path + ".png");
		StringBuilder json = new StringBuilder("{\n\t\"animation\": {\n\t\t\"frames\": [");
		for (int i = 0; i < order.length; i++) {
			json.append(i == 0 ? "" : ", ").append("{\"index\": ").append(order[i][0]).append(", \"time\": ").append(order[i][1]).append("}");
		}
		json.append("]\n\t}\n}\n");
		Files.writeString(OUT.resolve(path + ".png.mcmeta"), json.toString());
	}

	static void write(BufferedImage image, String path) throws Exception {
		Path file = OUT.resolve(path);
		Files.createDirectories(file.getParent());
		ImageIO.write(image, "png", file.toFile());
	}
}
