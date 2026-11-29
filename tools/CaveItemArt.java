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
		String[] rows = {
				"...sAAAs.sAAs...",
				"..saAAaaAAsaAAs.",
				"...ssassaaasss..",
				"......x..X......",
				"..ww...rR.......",
				".k43k.gqQg.kkk..",
				".k43kGDpPDGk455k",
				"k3445dDDDd45554k",
				"k34555544554443k",
				"k3445554b444432k",
				"k344554b4444322k",
				".k34444b444332k.",
				".k3344b4443322k.",
				"..k334b44322k...",
				"...k33b4322k....",
				"....kk221k......"};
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
				"...ggLLLLLLGG...",
				"..gwLLLLLLLLLG..",
				".gwLLLLLLLLLLLG.",
				".gwLLLLLLLLLLLG.",
				".gLLLLLLLLLLLLG.",
				".gLLLLLLLLLLLLG.",
				"..GLLLLLLLLLLG..",
				"...GGLLLLLLGG...",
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
					double dx = x - 7.5, dy = y - 10.5;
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
