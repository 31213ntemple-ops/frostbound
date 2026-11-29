import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Hand-drawn (and some animated) item art of the cave progression (run from the project root):
 *
 * <pre>
 *   java tools/CaveItemArt.java
 * </pre>
 *
 * Each sprite is a 16×16 pixel grid with its own palette ({@link #pal}: one character a colour, '.' clear). Animated ones
 * are vertical strips of frames with a .png.mcmeta beside them: palette swaps (the heart's beat, the tome's rune) or
 * frames worked out in code (the duplex crystal's shimmer, the condensation's swirl, the concentrate's bubbles). It
 * draws:
 *
 *  - Heart of the Safari: an anatomical heart under a cap of dirt and savanna grass, an acacia growing out of the top.
 *    It beats twice, then the pulse climbs the trunk and lights the canopy.
 *  - Duplex Crystal: a cyan and a magenta crystal grown together on a rock, a glint sweeping across.
 *  - Hallucinogenic Condensation: a round flask of swirling dream colours.
 *  - Luminescence: three glowing motes that twinkle in turn.
 *  - Silk: a spool of shimmering thread, a loose end curling off.
 *  - Ancient Tome: a mossy leather tome with brass corners and a glowing rune that breathes; a living-wood vine.
 *  - Ancient Fragment: a broken stone tablet with a glowing carved glyph.
 *  - Compressed Coal: a pressed, faceted block of coal with strata, glints and an ember in a crack.
 *  - Concentrate: a slim test tube (the glass and a copper stopper) and its liquid (white, tinted in game) with bubbles
 *    rising.
 *  - Fireglade: the headband (a band of embers round a head, a flame on the front, tails), the robes and the sandals.
 *  - Nether Blade: two looks. Empty, only the hilt (a nether brick guard, a blaze-rod grip, a cold soot-black mouth);
 *    fuelled (nether_blade_fueled), the mouth glows and a flame burns out of it in the shape of a blade, flickering
 *    (animated). The item model picks one by whether it has charges.
 *  - Mushroom Scythe and Chopper, five of each: the tool, then spots, mycelium, sprouts and at the top milestone a
 *    drift of glowing spores (animated). The item model picks one by the Fungi Milestone.
 *
 * Deterministic: running it again gives the same files.
 */
public class CaveItemArt {
	static final Path OUT = Path.of("src/main/resources/assets/frostbound/textures");

	public static void main(String[] args) throws Exception {
		heart();
		duplex();
		condensation();
		luminescence();
		silk();
		tome();
		fragment();
		compressedCoal();
		concentrate();
		fireglade();
		mushroomTools();
		netherBlade();
		System.out.println("done");
	}

	// ---- Heart of the Safari ----

	static void heart() throws Exception {
		Map<Character, Integer> base = pal(
				"k=1C0808",
				// Canopy: dark edge, mid, light
				"s=3E561C", "a=678A2C", "A=9CBA48",
				// Trunk, by height (p in the dirt, q, r, x the forked branches); upper case is the lit side
				"p=5E4A3A", "P=8E7660", "q=5E4A3A", "Q=8E7660", "r=5E4A3A", "R=8E7660", "x=5E4A3A", "X=8E7660",
				// Savanna grass and dirt
				"g=D4C862", "G=96903A", "d=86562E", "D=58381E", "e=A8743E",
				// The heart: dark to light, a vein, the artery's rim
				"1=3E0A12", "2=6E1620", "3=9E2228", "4=C83A34", "5=EE7062", "w=F4B8A8",
				// Veins: the vena cava's tube and rim, and the coronary vessel on the heart
				"B=4E3E8E", "b=8A7CD0");
		String[] rows = heartRows();
		int glow = 0xF6D86A, glowSoft = 0xC8A456;
		Map<Character, Integer> beat1 = with(base, "2=8A1C26", "3=BC2E30", "4=E0503E", "5=FA8A74", "b=A496E4");
		Map<Character, Integer> beat2 = with(base, "2=A8242C", "3=D63A38", "4=F26A50", "5=FFB09A", "b=C4B8FF", "w=FFE0D4");
		List<BufferedImage> frames = new ArrayList<>();
		frames.add(grid(base, rows));                                                            // 0 rest
		frames.add(grid(beat1, rows));                                                           // 1
		frames.add(grid(beat2, rows));                                                           // 2
		frames.add(grid(with(beat1, hex("p", glow), hex("P", glow)), rows));                     // 3 the pulse leaves the heart
		frames.add(grid(with(base, hex("p", glowSoft), hex("P", glowSoft), hex("q", glow), hex("Q", glow)), rows));
		frames.add(grid(with(base, hex("q", glowSoft), hex("Q", glowSoft), hex("r", glow), hex("R", glow)), rows));
		frames.add(grid(with(base, hex("r", glowSoft), hex("R", glowSoft), hex("x", glow), hex("X", glow)), rows));
		frames.add(grid(with(base, hex("x", glowSoft), hex("X", glowSoft), "A=CCE870", "a=8EB040"), rows)); // 7 the canopy lights
		frames.add(grid(with(base, "A=E0F890", "a=A4C452", "s=56742A"), rows));                   // 8
		frames.add(grid(with(base, "A=B8D45C"), rows));                                          // 9 fading
		animated(frames, "item/heart_of_the_safari", new int[][] {
				{0, 24}, {1, 1}, {2, 2}, {1, 1}, {0, 2}, {1, 1}, {2, 2}, {3, 2}, {4, 2}, {5, 2}, {6, 2}, {7, 2}, {8, 3}, {9, 3}});
	}

	/**
	 * The heart, taller than it's wide (an egg 11 down and about 8 across, the apex leaning left like a real one), shaded
	 * from the upper left, a coronary vessel down its front and a vessel stub on its right shoulder; a cap of savanna grass
	 * and dirt on top, and the acacia growing out of it: trunk segments p (in the dirt), q (the grass), r and the fork x, so the
	 * pulse can climb them one by one.
	 */
	static String[] heartRows() {
		char[][] g = new char[16][16];
		for (char[] row : g) {
			java.util.Arrays.fill(row, '.');
		}
		// An egg tilted so the apex leans down and left: wider at the top, 11 tall and 8 or 9 across.
		double tilt = 0.38, cx = 7.4, cy = 10.2, halfHeight = 5.6, halfWidth = 3.9;
		for (int y = 5; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				double dx = x - cx, dy = y - cy;
				double v = -dx * Math.sin(tilt) + dy * Math.cos(tilt), u = dx * Math.cos(tilt) + dy * Math.sin(tilt);
				double a = halfWidth * (1 - 0.4 * v / halfHeight);
				if ((u / a) * (u / a) + (v / halfHeight) * (v / halfHeight) <= 1.0) {
					g[y][x] = '3';
				}
			}
		}
		// Outline: heart pixels with an empty side.
		char[][] shape = new char[16][];
		for (int y = 0; y < 16; y++) {
			shape[y] = g[y].clone();
		}
		for (int y = 5; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				if (shape[y][x] == '.') {
					continue;
				}
				boolean edge = y == 15 || x == 0 || x == 15 || shape[y - 1][x] == '.' || shape[y + 1][x] == '.'
						|| shape[y][x - 1] == '.' || shape[y][x + 1] == '.';
				if (edge) {
					g[y][x] = 'k';
				} else {
					// Light from the upper left: 5 nearest, then 4, 3, 2 towards the lower right.
					double d = Math.hypot(x - 5.0, y - 8.0);
					g[y][x] = d < 1.6 ? '5' : d < 3.6 ? '4' : d < 5.6 ? '3' : '2';
				}
			}
		}
		g[8][5] = 'w';                                             // a wet glint
		int[][] vessel = {{10, 8}, {9, 9}, {9, 10}, {8, 11}, {7, 12}, {6, 13}};
		for (int[] v : vessel) {
			if (g[v[1]][v[0]] != 'k') {
				g[v[1]][v[0]] = 'b';
			}
		}
		// Grass and dirt on top of the heart, the trunk through them, the acacia above.
		String[] top = {
				"....sAAs.sAAs...",
				"...saAAaaAAaAs..",
				"....ssaassaas...",
				"......x..X......",
				"......grRg..ww..",
				".....GgqQgGk43k.",
				"......DpPDk32k..",
				"................"};
		for (int y = 0; y < top.length; y++) {
			for (int x = 0; x < 16; x++) {
				char c = top[y].charAt(x);
				if (c != '.') {
					g[y][x] = c;
				}
			}
		}
		String[] rows = new String[16];
		for (int y = 0; y < 16; y++) {
			rows[y] = new String(g[y]);
		}
		return rows;
	}

	// ---- Duplex Crystal ----

	static void duplex() throws Exception {
		Map<Character, Integer> p = pal(
				"k=0C1018",
				"1=0E3E5A", "2=167A96", "3=2EB8D0", "4=8AF0F6",   // cyan, dark to light
				"5=4A0E46", "6=8E1C80", "7=C83CB4", "8=F48CE2",   // magenta
				"w=FFFFFF",
				"g=3A3E46", "G=5E626C", "h=7E8490");               // rock
		String[] rows = {
				"................",
				".....k..........",
				"....k4k.........",
				"...k432k........",
				"..k4432k..k.....",
				"..k4432k.k8k....",
				"..k44321k876k...",
				"..k44321k8876k..",
				"..k4w321k8876k..",
				"..k44321k8w65k..",
				"..k44321k8765k..",
				"..k44321k8765k..",
				"..k44321k8765k..",
				".kgk4321k765kgk.",
				".kGhGgGgGgGhGgk.",
				"..kkkkkkkkkkkk.."};
		BufferedImage still = grid(p, rows);
		// One step lighter, crystal colours only (rock and outline stay).
		Map<Integer, Integer> lighter = new HashMap<>();
		String[] up = {"1>2", "2>3", "3>4", "4>w", "5>6", "6>7", "7>8", "8>w"};
		for (String s : up) {
			lighter.put(p.get(s.charAt(0)), p.get(s.charAt(2)));
		}
		List<BufferedImage> frames = new ArrayList<>();
		frames.add(still);
		for (int band = 0; band <= 30; band += 2) {
			BufferedImage f = copy(still);
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					int d = x + (15 - y) - band;
					if (d == 0 || d == 1) {
						Integer to = lighter.get(f.getRGB(x, y));
						if (to != null) {
							f.setRGB(x, y, to);
						}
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

	// ---- Hallucinogenic Condensation ----

	static void condensation() throws Exception {
		Map<Character, Integer> p = pal(
				"k=241A30",
				"c=B07A4A", "C=7A4E2C",          // cork
				"g=DCEFF4", "G=8FA7B4", "w=FFFFFF",
				"L=FF00FF", "V=FF00FE");         // marks: liquid, vapour (replaced per frame)
		String[] rows = {
				"................",
				"......kkkk......",
				".....kcccck.....",
				".....kCCCCk.....",
				"......gVVG......",
				"......gVVG......",
				".....gVLLVG.....",
				"....gwLLLLLG....",
				"...gwLLLLLLLG...",
				"...gwLLLLLLLG...",
				"...gLLLLLLLLG...",
				"...gLLLLLLLLG...",
				"...gLLLLLLLLG...",
				"...gLLLLLLLLG...",
				"....GLLLLLLG....",
				".....GGGGGG....."};
		BufferedImage marks = grid(p, rows);
		int[] dream = {0x3A1E8C, 0x7A2EC8, 0xD04CC8, 0xF08AA8, 0x7EE8C8, 0x4AA8E0};
		List<BufferedImage> frames = new ArrayList<>();
		int n = 12;
		for (int t = 0; t < n; t++) {
			BufferedImage f = copy(marks);
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					int argb = f.getRGB(x, y);
					boolean liquid = (argb & 0xFFFFFF) == 0xFF00FF, vapour = (argb & 0xFFFFFF) == 0xFF00FE;
					if (!liquid && !vapour) {
						continue;
					}
					double dx = x - 7.5, dy = y - 11.0;
					double angle = Math.atan2(dy, dx) / (2 * Math.PI);
					double r = Math.sqrt(dx * dx + dy * dy);
					int band = Math.floorMod((int) Math.floor(angle * 3 + r * 0.45 - t * dream.length / (double) n), dream.length);
					int rgb = dream[band];
					if (vapour) {
						rgb = mix(rgb, 0xFFFFFF, 0.55);
						f.setRGB(x, y, 0xB0000000 | rgb);
						continue;
					}
					if (x + y > 20) {
						rgb = mix(rgb, 0x10081C, 0.3);
					} else if (x + y < 12) {
						rgb = mix(rgb, 0xFFFFFF, 0.2);
					}
					f.setRGB(x, y, 0xFF000000 | rgb);
				}
			}
			frames.add(f);
		}
		int[][] order = new int[n][];
		for (int i = 0; i < n; i++) {
			order[i] = new int[] {i, 2};
		}
		animated(frames, "item/hallucinogenic_condensation", order);
	}

	// ---- Luminescence ----

	static void luminescence() throws Exception {
		int outline = 0xFF1E3A30;
		int[] ramp = {0x4E9468, 0x8ED088, 0xCCF0B0, 0xFFFFE6};
		int[][] motes = {{6, 8, 3}, {11, 4, 2}, {11, 12, 2}};   // x, y (centre), radius
		BufferedImage base = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int[] m : motes) {
			disc(base, m[0], m[1], m[2], outline, ramp);
		}
		int halo = 0x58E8FFC8;
		List<BufferedImage> frames = new ArrayList<>();
		for (int[] lit : motes) {
			BufferedImage f = copy(base);
			// A soft halo and a four-point star on one mote at a time.
			int cx = lit[0], cy = lit[1], r = lit[2] + 2;
			for (int i = 1; i <= r; i++) {
				put(f, cx + i, cy, i == r ? halo : 0xFFFFFFE6, true);
				put(f, cx - i, cy, i == r ? halo : 0xFFFFFFE6, true);
				put(f, cx, cy + i, i == r ? halo : 0xFFFFFFE6, true);
				put(f, cx, cy - i, i == r ? halo : 0xFFFFFFE6, true);
			}
			f.setRGB(cx, cy, 0xFFFFFFFF);
			frames.add(f);
			frames.add(base);
		}
		animated(frames, "item/luminescence", new int[][] {{0, 4}, {1, 10}, {2, 4}, {3, 8}, {4, 4}, {5, 12}});
	}

	static void disc(BufferedImage img, int cx, int cy, int r, int outline, int[] ramp) {
		for (int y = cy - r - 1; y <= cy + r + 1; y++) {
			for (int x = cx - r - 1; x <= cx + r + 1; x++) {
				double d = Math.hypot(x - cx, y - cy);
				if (d <= r + 0.5) {
					// Lit from the upper left: the nearer that corner, the lighter.
					double light = 1.0 - Math.hypot(x - (cx - r * 0.45), y - (cy - r * 0.45)) / (r * 1.7);
					int i = Math.max(0, Math.min(ramp.length - 1, (int) Math.round(light * (ramp.length - 1) + 0.3)));
					put(img, x, y, 0xFF000000 | ramp[i], false);
				} else if (d <= r + 1.3) {
					put(img, x, y, outline, false);
				}
			}
		}
	}

	// ---- Silk ----

	static void silk() throws Exception {
		Map<Character, Integer> p = pal(
				"k=3A2418", "W=D2A672", "w=9A7048", "o=6E4C30",       // spool wood
				"1=FFFFFF", "2=ECE6F8", "3=C8BEE2", "4=9C90BE",       // silk
				"t=E2DAF4");                                          // the loose thread
		String[] rows = {
				"................",
				"..kkkkkkkkkk....",
				".kWWWWWWWWWWk...",
				".kwwwwwwwwwwk...",
				"..kooooooook....",
				"...k122334k.....",
				"...k211233kt....",
				"...k122334k.t...",
				"...k211233k..t..",
				"...k122334k..t..",
				"...k211233k.t...",
				"..kooooooook.t..",
				".kWWWWWWWWWWk.t.",
				".kwwwwwwwwwwk..t",
				"..kkkkkkkkkk...t",
				"................"};
		write(grid(p, rows), "item/silk.png");
	}

	// ---- Ancient Tome ----

	static void tome() throws Exception {
		Map<Character, Integer> base = pal(
				"k=0E1A14",
				"S=1A3424", "s=2A4C34",                 // spine and its bands
				"M=2E5E3E", "m=244A30", "n=3C7650",     // cover: mid, dark, light
				"y=E8C25A", "Y=A07C2A",                 // brass
				"P=EADCB8", "p=B8A47E",                 // pages
				"R=4AE8C8", "r=1E8A7A",                 // rune
				"v=5E9A3C", "V=8CC456");                // vine
		String[] rows = {
				"................",
				".kkkkkkkkkkkk...",
				"kSsnnnnnnnnyyk..",
				"kSsnMMMMMMMMykP.",
				"kSsnMMMrMMMMMkPk",
				"kssnMMrRrMMMMkpk",
				"kSsnMMMRMMMMMkPk",
				"kSsnMrRRRrMMMkpk",
				"kSsnMMMRMMMMMkPk",
				"kssnMMrMrMMMMkpk",
				"kSsnMMMMMMMMMkPk",
				"kVvnMMMMMMMMmkpk",
				"kSvVmmmmmmmmykPk",
				"kSsvVyyyyyyyykpk",
				".kkkkkkkkkkkkkkk",
				"................"};
		List<BufferedImage> frames = new ArrayList<>();
		frames.add(grid(base, rows));
		frames.add(grid(with(base, "R=7CF6DE", "r=2EB09C"), rows));
		frames.add(grid(with(base, "R=C4FFF2", "r=4AD8C0", "M=34684A"), rows));
		animated(frames, "item/ancient_tome", new int[][] {{0, 30}, {1, 4}, {2, 8}, {1, 4}}, true);
	}

	// ---- Ancient Fragment ----

	static void fragment() throws Exception {
		Map<Character, Integer> base = pal(
				"k=1A1C1E",
				"1=3C4044", "2=5A5F64", "3=7C8288", "4=A4AAB0",   // stone
				"m=4E7A34", "M=76A048",                           // moss
				"R=4AE8C8", "r=1E6E66");                          // the glyph (lit groove, its shadow)
		String[] rows = {
				"................",
				"....kkk.........",
				"...k443kk.......",
				"..k4433322k.....",
				"..k43R33322kk...",
				".k443rR33222k...",
				".k4333rRR3222k..",
				".k43333r3R2221k.",
				"k443R333rR3221k.",
				"k4333RRRR32221k.",
				"k33333r3332211k.",
				".k3MM3332221kk..",
				".kmMm322211k....",
				"..kmm2211kk.....",
				"...kkkkk........",
				"................"};
		List<BufferedImage> frames = new ArrayList<>();
		frames.add(grid(base, rows));
		frames.add(grid(with(base, "R=9CFFEC"), rows));
		animated(frames, "item/ancient_fragment", new int[][] {{0, 40}, {1, 6}}, true);
	}

	// ---- Compressed Coal ----

	static void compressedCoal() throws Exception {
		Map<Character, Integer> p = pal(
				"k=0A0A0C",
				"T=4A4A54", "t=3A3A42", "E=7E7E8C",      // top face, its grain, the lit front edges
				"L=2C2C34", "l=24242A",                  // left face, strata
				"R=1A1A1E", "r=141416",                  // right face, strata
				"w=B4B4C8",                              // glint
				"o=E8862E", "O=B4461A");                 // ember in the crack
		String[] rows = {
				".......kk.......",
				".....kkTwkk.....",
				"...kkTTtTTTkk...",
				".kkTtTTTTtTTTkk.",
				"kETTTTTtTTTTTTEk",
				"kLEETTTTTTTtEERk",
				"kLLLEETTTTEERRRk",
				"kLwLLLEEEERRRRRk",
				"klllllllrrrrrrrk",
				"kLLLLLLLRRORRRRk",
				"kLLwLLLLRROoRRRk",
				"klllllllrrrrOrrk",
				"kLLLLLLLRRRRRRRk",
				".kkLLLLLRRRRRkk.",
				"...kkLLLRRRkk...",
				".....kkkkkk....."};
		write(grid(p, rows), "item/compressed_coal.png");
	}

	// ---- Concentrate ----

	static void concentrate() throws Exception {
		Map<Character, Integer> glass = pal(
				"k=4A2A1A", "C=D8844E", "c=8A4A2A",      // copper stopper
				"g=D8EEF4", "G=94AEBA", "f=30FFFFFF", "h=90FFFFFF");
		String[] tube = {
				"................",
				"......kCCk......",
				"......kcck......",
				".....gggggg.....",
				".....gfffG......",
				".....gfffG......",
				".....ghffG......",
				".....gh..G......",
				".....gh..G......",
				".....gh..G......",
				".....g...G......",
				".....g...G......",
				".....g...G......",
				".....g...G......",
				"......GGG.......",
				"................"};
		write(grid(glass, tube), "item/concentrate.png");

		Map<Character, Integer> liquid = pal("L=FFFFFF", "l=D6D6D6", "m=A8A8A8", "b=FFFFFF");
		String[] fill = {
				"................",
				"................",
				"................",
				"................",
				"................",
				"................",
				"......LLl.......",
				"......Lll.......",
				"......lll.......",
				"......llm.......",
				"......llm.......",
				"......lmm.......",
				"......lmm.......",
				"......mmm.......",
				"................",
				"................"};
		BufferedImage still = grid(liquid, fill);
		// Bubbles rise up the middle and pop at the surface.
		List<BufferedImage> frames = new ArrayList<>();
		int[][] bubbles = {{7, 13}, {8, 10}};
		for (int t = 0; t < 8; t++) {
			BufferedImage f = copy(still);
			for (int[] b : bubbles) {
				int y = b[1] - t;
				while (y < 7) {
					y += 7;
				}
				f.setRGB(b[0], y, 0xFFFFFFFF);
			}
			frames.add(f);
		}
		int[][] order = new int[8][];
		for (int i = 0; i < 8; i++) {
			order[i] = new int[] {i, 3};
		}
		animated(frames, "item/concentrate_liquid", order);
	}

	// ---- Fireglade ----

	static void fireglade() throws Exception {
		Map<Character, Integer> p = pal(
				"k=2A0E08",
				"O=8E2E10", "o=C24A18", "e=EC7E2A", "E=F8B04E",    // embers, dark to light
				"y=F6D26E", "Y=B8860B",                            // gold
				"f=FFE890", "F=F08A20",                            // the flame emblem
				"b=8A4A22", "B=5A2C14", "n=B46A34");               // acacia soles
		write(grid(p,
				"................",
				"................",
				".....kkkkkk.....",
				"...kkOOOOOOkk...",
				"..kOOkkkkkkOOk..",
				".kOyk......kyOk.",
				".kOyk......kyOk.",
				"kOeyk......kyeOk",
				"kOeyyk....kyyeOk",
				"kOeeyykkkkyyeeOk",
				"kOoeeyyfyyyeeoOk",
				".kOoeeFfFeeooOkk",
				"..kkOooFooOOkyYk",
				"....kkkkkkkkkYyk",
				"............kyk.",
				".............k.."), "item/fireglade_headband.png");
		write(grid(p,
				"................",
				"....kkk..kkk....",
				"..kkoeykkyeokk..",
				".kOoeeyFFyeeoOk.",
				"kOooeeeyyeeeooOk",
				"kOoOeeeyyeeeOoOk",
				"kOOkoeeyyeeokOOk",
				".kk.koeyyeok.kk.",
				"....kYYyyYYk....",
				"....koyyyyok....",
				"....koeeeeok....",
				"...koeeeeeeok...",
				"...kooeeeeook...",
				"..kOooeeeeooOk..",
				"..kyYyYyYyYyYk..",
				"...kkkkkkkkkk..."), "item/fireglade_robes.png");
		String[] sandal = {
				"........",
				"........",
				".kkkkk..",
				"knnnnnk.",
				"knnynnk.",
				"knOnOnk.",
				"kOnnnOk.",
				".knnnk..",
				".knnnk..",
				".kOyOk..",
				".knbnk..",
				".kbbbk..",
				".kBBBk..",
				"..kkk...",
				"........",
				"........"};
		String[] pair = new String[16];
		for (int y = 0; y < 16; y++) {
			// The right sandal is the left one mirrored, a row lower.
			pair[y] = sandal[y] + new StringBuilder(sandal[Math.max(0, y - 1)]).reverse();
		}
		write(grid(p, pair), "item/fireglade_sandals.png");
	}

	// ---- Mushroom Scythe and Chopper ----

	static void mushroomTools() throws Exception {
		Map<Character, Integer> p = pal(
				"k=2A0A0C",
				"1=5E1012", "2=8E1C1A", "3=B52A22", "4=D8462E", "5=EE6A48",   // red cap
				"s=F4ECDC",                                                   // cap spots
				"h=6E5E4A", "H=A8987A", "j=D6C8A8", "J=EEE4CC",               // stem handle, dark to light
				"m=E8E4F0", "M=B0A8C8",                                       // mycelium threads
				"c=C49A6A", "C=8E6A44",                                       // little brown sprouts
				"g=A8FFE8", "G=5AE0C0");                                      // glowing spores
		String[] scythe = {
				"................",
				"...kkkkkkkk.....",
				"..k5544433kk....",
				".k5443kkk22k....",
				"k543k...kHJk....",
				"k43k....kjHk....",
				"k3k....kHjk.....",
				".k.....kJHk.....",
				".......kjHk.....",
				"......kHJk......",
				"......kjHkk.....",
				".....kHJkHHk....",
				".....kjHkkk.....",
				"....kHJk........",
				"....khk.........",
				".....k.........."};
		String[] chopper = {
				"................",
				"......kkkk......",
				"....kk5544k.....",
				"...k5544433k....",
				"..k544433322k...",
				"..k44kJk3322k...",
				".k443kjHk222k...",
				".k433kHjk21k....",
				".k33kkJHkkk.....",
				"..kk..kjHk......",
				"......kHjk......",
				".......kJHk.....",
				".......kjHk.....",
				"........kHJk....",
				"........khk.....",
				".........k......"};
		String[][] scytheStages = {null,
				{
						"................",
						"................",
						"...s.ss..s......",
						"..ss.s..........",
						".s..............",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................"},
				{
						"................",
						"................",
						"................",
						"................",
						"....mMm..m......",
						"....M.M...M.....",
						"........m.......",
						".........M......",
						"........m.......",
						".......M........",
						"........m.......",
						"......m.........",
						".......M........",
						".....m..........",
						"................",
						"................"},
				{
						"...cCc..cCc.....",
						"....J....J......",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................"}};
		String[][] chopperStages = {null,
				{
						"................",
						"................",
						"......ss........",
						"....s...ss......",
						"...ss......s....",
						"................",
						"..s.............",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................"},
				{
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"........m.......",
						".......M........",
						"...mMm..........",
						"...M.M..m.......",
						".......M........",
						"..........m.....",
						"........M.......",
						".........m......",
						"................",
						"................"},
				{
						"....cCc.cCc.....",
						".....J...J......",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................",
						"................"}};
		toolStages(p, scythe, scytheStages, "mushroom_scythe");
		toolStages(p, chopper, chopperStages, "mushroom_chopper");
	}

	/** Stage 0 the tool; each stage adds its overlay to the last; stage 4 adds drifting spores (animated). */
	static void toolStages(Map<Character, Integer> p, String[] base, String[][] overlays, String name) throws Exception {
		BufferedImage img = grid(p, base);
		write(img, "item/" + name + ".png");
		for (int stage = 1; stage <= 3; stage++) {
			img = overlay(img, p, overlays[stage]);
			write(img, "item/" + name + "_" + stage + ".png");
		}
		// Stage 4: the spots, threads and sprouts glow, and spores rise from the tool and fade, in a loop.
		Map<Integer, Integer> glow = new HashMap<>();
		glow.put(p.get('s'), 0xFFC8FFF0);
		glow.put(p.get('m'), 0xFF8AF4D8);
		glow.put(p.get('M'), 0xFF4AC8AC);
		glow.put(p.get('c'), 0xFF7AE8CC);
		glow.put(p.get('C'), 0xFF2E9A86);
		img = copy(img);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				Integer to = glow.get(img.getRGB(x, y));
				if (to != null) {
					img.setRGB(x, y, to);
				}
			}
		}
		int[][] spores = {{2, 12}, {12, 8}, {6, 7}, {10, 14}, {13, 4}, {3, 9}, {14, 11}, {1, 6}};
		List<BufferedImage> frames = new ArrayList<>();
		int n = 8;
		for (int t = 0; t < n; t++) {
			BufferedImage f = copy(img);
			for (int i = 0; i < spores.length; i++) {
				int phase = (t + i * 3) % n;
				int x = spores[i][0], y = spores[i][1] - phase;
				if (y < 0 || (f.getRGB(x, y) >>> 24) != 0) {
					continue;
				}
				int color = phase < 3 ? 0xFFA8FFE8 : phase < 6 ? 0xFF5AE0C0 : 0x805AE0C0;
				f.setRGB(x, y, color);
			}
			frames.add(f);
		}
		int[][] order = new int[n][];
		for (int i = 0; i < n; i++) {
			order[i] = new int[] {i, 3};
		}
		animated(frames, "item/" + name + "_4", order);
	}

	// ---- Nether Blade ----

	static void netherBlade() throws Exception {
		Map<Character, Integer> p = pal(
				"k=1A0808",
				"1=2A0C0E", "2=4A1618", "3=6E2224", "4=963430",                // nether brick, dark to light
				"y=F6D26E", "Y=D8A23A", "o=9A6614",                            // blaze-rod grip
				"c=2A1A16", "C=4A2A20",                                        // a cold mouth (soot)
				"e=F06A1A", "E=FFD25A");                                       // a lit mouth
		// A crossguard two pixels thick across the blade's line, the mouth cupped in its middle, a banded grip, a pommel;
		// the outline is added round it.
		String[] hilt = {
				"................",
				"................",
				"................",
				"................",
				"................",
				"................",
				"...4............",
				"....4...........",
				"....24CC........",
				".....23c........",
				"....Yy23........",
				"...yo..23.......",
				"..oY....12......",
				".43.............",
				".31.............",
				"................"};
		BufferedImage cold = outline(grid(p, hilt), p.get('k'));
		write(cold, "item/nether_blade.png");
		// Lit: the mouth glows, and a flame blade rises from it towards the upper right.
		BufferedImage lit = outline(grid(with(p, "c=F06A1A", "C=FFD25A"), hilt), p.get('k'));
		int n = 8;
		List<BufferedImage> frames = new ArrayList<>();
		for (int t = 0; t < n; t++) {
			frames.add(flameBlade(lit, t, n));
		}
		int[][] order = new int[n][];
		for (int i = 0; i < n; i++) {
			order[i] = new int[] {i, 2};
		}
		animated(frames, "item/nether_blade_fueled", order);
	}

	/**
	 * Frame {@code t} of {@code n} of the flame blade over {@code hilt}. Coordinates along the blade: s from the mouth
	 * (7, 8) towards the tip, one a diagonal step; q across it, half a step a pixel. The flame is about as wide as a blade,
	 * its edge waving up the blade, its length breathing, white-hot along the middle, then yellow, orange and a red rim, and
	 * a spark leaving the tip now and then.
	 */
	static BufferedImage flameBlade(BufferedImage hilt, int t, int n) {
		BufferedImage f = copy(hilt);
		double phase = 2 * Math.PI * t / n;
		double length = 8.3 + 0.7 * Math.sin(phase);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				if ((hilt.getRGB(x, y) >>> 24) != 0 && (hilt.getRGB(x, y) & 0xFFFFFF) != 0x1A0808) {
					continue;
				}
				double s = ((x - 7) - (y - 8)) / 2.0, q = ((x - 7) + (y - 8)) / 2.0;
				if (s < 0 || s > length) {
					continue;
				}
				double rise = Math.min(1.0, (s + 0.5) / 1.5);                        // grows out of the mouth
				double taper = s < length * 0.5 ? 1.0 : 1.0 - Math.pow((s - length * 0.5) / (length * 0.5), 1.3);
				double wave = 0.3 * Math.sin(s * 1.9 - phase * 2) + 0.12 * Math.sin(s * 3.3 + phase);
				double w = (1.2 + wave) * rise * taper;
				// The wave leans the flame a little to one side, then the other.
				double lean = 0.25 * Math.sin(s * 1.2 - phase);
				double edge = w - Math.abs(q - lean * (s / length));
				if (edge < -0.01) {
					continue;
				}
				// White-hot in the middle, then yellow, orange and a red rim; the tip burns cooler.
				int heat = edge >= 0.9 ? 3 : edge >= 0.45 ? 2 : edge >= 0.15 ? 1 : 0;
				if (s > length * 0.8) {
					heat = Math.max(0, heat - 1);
				}
				int rgb = new int[] {0xC63A14, 0xF6861E, 0xFFD24A, 0xFFF6C8}[heat];
				f.setRGB(x, y, 0xFF000000 | rgb);
			}
		}
		// Sparks drift off the tip, up and to the right.
		int spark = t % 4;
		int sx = 14 + (spark >= 2 ? 1 : 0), sy = 1 - spark / 2;
		if (t < 4 && sx < 16 && sy >= 0 && (f.getRGB(sx, sy) >>> 24) == 0) {
			f.setRGB(sx, sy, t < 2 ? 0xFFFFD24A : 0xC0F6861E);
		}
		if (t >= 4) {
			int ex = 12 + (t - 4) / 2, ey = 0;
			if ((f.getRGB(ex, ey) >>> 24) == 0) {
				f.setRGB(ex, ey, t < 6 ? 0xFFF6861E : 0x90C63A14);
			}
		}
		return f;
	}

	// ---- Helpers ----

	/** A palette from "c=RRGGBB" (opaque) or "c=AARRGGBB" entries. */
	static Map<Character, Integer> pal(String... entries) {
		Map<Character, Integer> map = new HashMap<>();
		for (String e : entries) {
			String hex = e.substring(2);
			map.put(e.charAt(0), hex.length() == 6 ? 0xFF000000 | Integer.parseInt(hex, 16) : (int) Long.parseLong(hex, 16));
		}
		return map;
	}

	/** {@code base} with some entries changed. */
	static Map<Character, Integer> with(Map<Character, Integer> base, String... entries) {
		Map<Character, Integer> map = new HashMap<>(base);
		map.putAll(pal(entries));
		return map;
	}

	static String hex(String c, int rgb) {
		return c + "=" + String.format("%06X", rgb);
	}

	static BufferedImage grid(Map<Character, Integer> pal, String... rows) {
		return overlay(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), pal, rows);
	}

	/** {@code rows} drawn over a copy of {@code base} ('.' leaves a pixel as it is). */
	static BufferedImage overlay(BufferedImage base, Map<Character, Integer> pal, String... rows) {
		if (rows.length != 16) {
			throw new IllegalArgumentException(rows.length + " rows");
		}
		BufferedImage img = copy(base);
		for (int y = 0; y < 16; y++) {
			if (rows[y].length() != 16) {
				throw new IllegalArgumentException("row " + y + " is " + rows[y].length() + " wide: " + rows[y]);
			}
			for (int x = 0; x < 16; x++) {
				char c = rows[y].charAt(x);
				if (c != '.') {
					Integer color = pal.get(c);
					if (color == null) {
						throw new IllegalArgumentException("no colour for '" + c + "'");
					}
					img.setRGB(x, y, color);
				}
			}
		}
		return img;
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

	/** {@code img} with every clear pixel beside an opaque one (not diagonally) filled with {@code argb}. */
	static BufferedImage outline(BufferedImage img, int argb) {
		BufferedImage out = copy(img);
		int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				if ((img.getRGB(x, y) >>> 24) != 0) {
					continue;
				}
				for (int[] d : sides) {
					int nx = x + d[0], ny = y + d[1];
					if (nx >= 0 && ny >= 0 && nx < 16 && ny < 16 && (img.getRGB(nx, ny) >>> 24) != 0) {
						out.setRGB(x, y, argb);
						break;
					}
				}
			}
		}
		return out;
	}

	static void put(BufferedImage img, int x, int y, int argb, boolean onlyIfClear) {
		if (x < 0 || y < 0 || x >= img.getWidth() || y >= img.getHeight()) {
			return;
		}
		if (onlyIfClear && (img.getRGB(x, y) >>> 24) == 0xFF) {
			// Over an opaque pixel the star brightens it instead.
			img.setRGB(x, y, 0xFF000000 | mix(img.getRGB(x, y) & 0xFFFFFF, argb & 0xFFFFFF, 0.6));
			return;
		}
		img.setRGB(x, y, argb);
	}

	static int mix(int a, int b, double t) {
		int r = (int) Math.round((a >> 16 & 0xFF) * (1 - t) + (b >> 16 & 0xFF) * t);
		int g = (int) Math.round((a >> 8 & 0xFF) * (1 - t) + (b >> 8 & 0xFF) * t);
		int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
		return r << 16 | g << 8 | bl;
	}

	static void animated(List<BufferedImage> frames, String path, int[][] order) throws Exception {
		animated(frames, path, order, false);
	}

	/** A vertical strip of {@code frames} and its .mcmeta: {@code order} is {frame, ticks} pairs. */
	static void animated(List<BufferedImage> frames, String path, int[][] order, boolean interpolate) throws Exception {
		BufferedImage strip = new BufferedImage(16, 16 * frames.size(), BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < frames.size(); i++) {
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					strip.setRGB(x, i * 16 + y, frames.get(i).getRGB(x, y));
				}
			}
		}
		write(strip, path + ".png");
		StringBuilder json = new StringBuilder("{\n\t\"animation\": {\n");
		if (interpolate) {
			json.append("\t\t\"interpolate\": true,\n");
		}
		json.append("\t\t\"frames\": [");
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
