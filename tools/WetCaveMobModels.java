import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Generates the Wet Forested Caves' mobs as Blockbench projects, with their textures and their animations (run from
 * the project root):
 *
 * <pre>
 *   java tools/WetCaveMobModels.java                     # writes the projects
 *   java tools/WetCaveMobModels.java --preview build/mob-previews   # and renders every model and animation there
 * </pre>
 *
 * Each mob is built on the vanilla mob it takes after, and leans into its name:
 * <ul>
 *   <li><b>Overgrown Zombie</b> (zombie): the vanilla zombie, its skin, torn shirt and trousers, half swallowed by the
 *   forest floor: a moss cap draping over its head with grass growing out of it, moss creeping over its shoulders and
 *   up from its feet, vines spiralling round an arm and a leg and hanging down its back, mushrooms on one shoulder and
 *   a flowering azalea on the other, a glowing glyph lodged in its chest.</li>
 *   <li><b>Reclaimed Skeleton</b> (skeleton): the vanilla skeleton taken back by a living tree: pale living-bark roots
 *   wound round its bones and grown through its ribs, a branch of blue living leaves growing out of its skull, roots
 *   hanging from its arm, the tree's teal light in its eyes.</li>
 *   <li><b>Forestling</b> (frog): a moss-backed frog of the forest floor, leaf-green and mottled, with glowing eyes, a
 *   throat sac that swells before it spits, and a pink bud growing from its back.</li>
 *   <li><b>Cryptic Husk</b> (husk): the vanilla husk bound in burial linen, glowing glyph script cut into its skin, a
 *   duplex crystal on a cord.</li>
 *   <li><b>Archaic Cryptid</b>: the forest's cryptid, a gaunt stalker with a deer's skull and long weathered antlers
 *   hung with moss, long arms ending in claws, ribs showing through slate-grey skin, old mint runes, a tattered
 *   shroud.</li>
 *   <li><b>Exalted Cryptid</b>: the cryptid made king: an obsidian skull, gilded antlers through a gold crown, a royal
 *   purple mantle with an ermine collar and a long gold-hemmed cape, gold runes. Its echoes use the same model with a
 *   spectral texture ({@code cryptid_echo.png}).</li>
 *   <li><b>Son of the Forest</b> (a knight, armour on): a carved oak face with amber eyes and a beard of leaves, great
 *   antlers through its helm hung with moss and leaves, leaf pauldrons and a cape of leaves over its armour.</li>
 *   <li><b>Ancient Disciple</b> (evoker): the evoker's shape in ancient ivory robes, hooded, a porcelain mask with
 *   glowing eyes over its face, prayer beads, a gold halo.</li>
 *   <li><b>Piglin Commander</b> (piglin brute): the brute made bigger and meaner: a horned blackstone war helm, an
 *   underbite of tusks, a breastplate and the slanted spiked pauldron (its drop), gold bracers, a hunched, heavy
 *   stance.</li>
 *   <li><b>Ward Shield</b>: a carved living-bark tablet with a teal glyph; {@code ward_shield_marked.png} is the one to
 *   break next (a gold glyph, a moss frame).</li>
 * </ul>
 *
 * The vanilla mobs' textures (and the moss, leaves, vines, grass and mushrooms grown on them) are read from the
 * official 1.21.1 client jar in Loom's cache, so the mobs look like the vanilla ones they're built on; the tree's own
 * materials from Frostbound's block textures. The humanoids keep the vanilla biped's part names and pivots, so their
 * model classes extend {@code BipedEntityModel}: armour, held items and the walk work as on any zombie.
 *
 * Every project carries its animations (Blockbench's Animate tab): a {@code stance} (always on), an {@code idle} and a
 * {@code walk} (in step with the legs) for every mob, and one per move (its tell, its action, its recovery), which the
 * model classes in {@code client/wetcaves} play by the mob's synced action. Rotations are in degrees on the game's axes
 * (x pitch, y yaw, z roll), positions in pixels (y up).
 *
 * Writes {@code src/main/blockbench/entity/<name>.bbmodel} (box UV, packed automatically, the texture embedded) and,
 * where a mob has glowing parts, {@code textures/entity/<name>_glow.png} (drawn full-bright over it). Edit the shapes,
 * the painting or the animations here and re-run rather than editing the projects. Deterministic.
 */
public class WetCaveMobModels {
	static final Path PROJECTS = Path.of("src/main/blockbench/entity");
	static final Path TEXTURES = Path.of("src/main/resources/assets/frostbound/textures/entity");
	static final Path OWN = Path.of("src/main/resources/assets/frostbound/textures");
	static final Path CLIENT_JAR = Path.of(System.getProperty("user.home"), ".gradle/caches/fabric-loom/1.21.1/minecraft-client.jar");

	/** Paint codes: an RGB colour, optionally with GLOW (also drawn in the glow texture). CLEAR is see-through, KEEP leaves it. */
	static final int GLOW = 0x01000000, CLEAR = 0x02000000, KEEP = -1;

	// ---- Palettes (dark to light) ----
	static final int[] RUNESTONE = {0x2A2E33, 0x3A3F45, 0x4B5158, 0x5E656D, 0x737B84};
	static final int[] ROT = {0x2F4A2A, 0x3B5C33, 0x4A6E3D, 0x5A8048, 0x6C9356};
	static final int[] LINEN = {0x8A8472, 0xA19B88, 0xB6B09D, 0xC9C4B2, 0xDAD6C6};
	static final int[] DUPLEX = {0x4A2F7A, 0x6646A0, 0x8462C2, 0xA888DC, 0xD0BCF2};
	static final int[] OLD_BONE = {0x7E7663, 0x958C76, 0xAAA28A, 0xBFB79F, 0xD2CBB4};
	static final int[] HORN = {0x1E1A16, 0x2C2620, 0x3B332A, 0x4C4236, 0x8A7E68};
	static final int[] SLATE = {0x25282B, 0x2F3337, 0x3A3F44, 0x464C52, 0x545B62};
	static final int[] LICHEN = {0x5E6A55, 0x707D63, 0x839072, 0x96A384, 0xA9B597};
	static final int[] SHROUD = {0x22302A, 0x2C3C35, 0x374A41, 0x43594E, 0x4F675B};
	static final int[] OBSIDIAN = {0x0F0D14, 0x18151F, 0x221E2B, 0x2D2838, 0x3A3446};
	static final int[] BLACK_BONE = {0x1A1720, 0x25212C, 0x302B39, 0x3C3646, 0x4A4355};
	static final int[] GOLD = {0x7A5A16, 0x9C7A22, 0xC09A30, 0xDEBB45, 0xF2D872};
	static final int[] ROYAL = {0x2A1030, 0x3A1742, 0x4C2056, 0x5F2A6A, 0x74367F};
	static final int[] ERMINE = {0xB9B4AA, 0xCDC8BE, 0xDDD9D0, 0xEAE7E0, 0xF6F4EF};
	static final int[] OAK = {0x2B1F14, 0x3A2A1B, 0x4A3623, 0x5B442C, 0x6D5336};
	static final int[] ANTLER = {0x5A4A36, 0x6F5D45, 0x857156, 0x9C8768, 0xB29D7C};
	static final int[] DARK_LEAF = {0x223D17, 0x2E521F, 0x3B6828, 0x4C7F33, 0x62983F};
	static final int[] ROBE = {0x9C9078, 0xB3A88E, 0xC9BFA4, 0xDDD5BC, 0xEEE8D3};
	static final int[] SASH = {0x1F4E4A, 0x2A635E, 0x377A73, 0x46918A, 0x5AAAA2};
	static final int[] PORCELAIN = {0x9A9286, 0xB0A99C, 0xC6BFB2, 0xD9D3C7, 0xE9E4DA};
	static final int[] BLACKSTONE = {0x1C181D, 0x28232A, 0x353037, 0x433D46, 0x524B55};
	static final int[] LEATHER = {0x2B1D16, 0x3B281E, 0x4C3427, 0x5D4131, 0x6F4F3C};
	static final int[] IVORY = {0x9C9480, 0xB3AB95, 0xC8C1AA, 0xDAD4BE, 0xEAE5D1};
	static final int[] FROG = {0x1C3A2E, 0x254B3A, 0x2F5E47, 0x3B7255, 0x4A8764};
	static final int[] BELLY = {0x8A9A5A, 0x9EAE68, 0xB2C078, 0xC4D08A, 0xD6DE9E};
	static final int[] PETAL = {0xA45A8A, 0xC277A8, 0xDA96C2, 0xECB8D8, 0xF8DCEC};
	static final int[] LIVING_BARK = {0x7E766F, 0x8C847D, 0x9D958D, 0xABA49C, 0xB8B1A9};

	static final int[] ROOTS = {0x2E2820, 0x3D352A, 0x4D4335, 0x5E5341, 0x70644F};
	static final int TEAL = 0x5FE0D0, MINT = 0x7FE8C2, AMBER = 0xFFB347;

	// ---- Textures borrowed: the vanilla mobs and plants, the tree's own blocks ----
	static ZipFile jar;
	static BufferedImage MOSS, AZALEA, FLOWERING, VINE, GRASS, HANGING_ROOTS, RED_CAP, LIVING_LEAVES, BARK;

	public static void main(String[] args) throws Exception {
		if (!Files.exists(CLIENT_JAR)) {
			throw new IllegalStateException("Needs the 1.21.1 client jar at " + CLIENT_JAR + " (run any gradle task once to fetch it)");
		}
		jar = new ZipFile(CLIENT_JAR.toFile());
		MOSS = vanilla("block/moss_block");
		AZALEA = vanilla("block/azalea_leaves");
		FLOWERING = vanilla("block/flowering_azalea_leaves");
		VINE = vanilla("block/vine");
		GRASS = vanilla("block/short_grass");
		HANGING_ROOTS = vanilla("block/hanging_roots");
		RED_CAP = vanilla("block/red_mushroom_block");
		LIVING_LEAVES = own("block/living_leaves");
		BARK = own("block/living_bark_mature");
		Files.createDirectories(PROJECTS);
		Files.createDirectories(TEXTURES);
		List<Model> all = new ArrayList<>();
		all.add(overgrownZombie());
		all.add(reclaimedSkeleton());
		all.add(forestling());
		all.add(crypticHusk());
		all.add(cryptid("archaic_cryptid", false));
		Model exalted = cryptid("exalted_cryptid", true);
		all.add(exalted);
		all.add(sonOfTheForest());
		all.add(ancientDisciple());
		all.add(piglinCommander());
		for (Model m : all) {
			write(m);
		}
		ImageIO.write(spectral(exalted.base), "png", TEXTURES.resolve("cryptid_echo.png").toFile());
		Model shield = wardShield(false);
		write(shield);
		Model marked = wardShield(true);
		marked.paint();
		ImageIO.write(marked.base, "png", TEXTURES.resolve("ward_shield_marked.png").toFile());
		ImageIO.write(marked.glow, "png", TEXTURES.resolve("ward_shield_marked_glow.png").toFile());
		for (int i = 0; i + 1 < args.length; i++) {
			if (args[i].equals("--preview")) {
				Path dir = Path.of(args[i + 1]);
				Files.createDirectories(dir);
				for (Model m : all) {
					Preview.sheet(m, dir.resolve(m.name + ".png").toFile());
					Preview.animations(m, dir.resolve(m.name + "_anims.png").toFile());
				}
			}
		}
		System.out.println("done");
	}

	static BufferedImage vanilla(String path) throws Exception {
		ZipEntry entry = jar.getEntry("assets/minecraft/textures/" + path + ".png");
		if (entry == null) {
			throw new IllegalArgumentException("No " + path + " in the client jar");
		}
		try (InputStream in = jar.getInputStream(entry)) {
			return ImageIO.read(in);
		}
	}

	static BufferedImage own(String path) throws Exception {
		return ImageIO.read(OWN.resolve(path + ".png").toFile());
	}

	// =============================================================================================
	// The mobs
	// =============================================================================================

	/**
	 * Overgrown Zombie. The vanilla zombie, overgrown: moss draped over its head (grass growing from it), creeping over
	 * its shoulders and back and up from its feet, vines round its left arm and right leg and hanging down its back,
	 * mushrooms on the left shoulder, a moss clump with flowering azalea on the right, a glowing glyph in its torn chest.
	 */
	static Model overgrownZombie() throws Exception {
		BufferedImage z = vanilla("entity/zombie/zombie");
		Model m = new Model("overgrown_zombie");
		Skin moss = tile(MOSS, 0, 0);
		m.head = m.root("head", 0, 0, 0);
		m.head.box("skull", -4, -8, -4, 8, 8, 8, sample(z, 0, 0, 8, 8, 8).with(creep(8, 8, moss, 3, 0.85, 2.2, 0.6)));
		m.hat = m.root("hat", 0, 0, 0);
		m.hat.box("moss_cap", -4, -8, -4, 8, 8, 8, 0.5f, drape(8, 8, moss, 5, 0.92, 3.4, 1.3));
		Bone grass = m.head.child("grass", 2, -8.5f, 1.5f, 0, 45, 0);
		grass.box("tuft", -2.5f, -3, 0, 5, 3, 0, sprite(GRASS, 5, 13, 0x7FA650));
		Bone grassB = grass.child("grass_b", 0, 0, 0, 0, 90, 0);
		grassB.box("tuft", -2, -3, 0, 4, 3, 0, sprite(GRASS, 2, 13, 0x7FA650));
		Bone tuft = m.head.child("grass_c", -2.5f, -8.5f, -1.5f, 0, 20, 0);
		tuft.box("tuft", -1.5f, -2, 0, 3, 2, 0, sprite(GRASS, 9, 14, 0x7FA650));

		m.body = m.root("body", 0, 0, 0);
		m.body.box("torso", -4, 0, -2, 8, 12, 4, sample(z, 16, 16, 8, 12, 4).with(tornChest(moss)));
		m.body.box("overgrowth", -4, 0, -2, 8, 12, 4, 0.35f, drape(8, 4, moss, 9, 0.8, 4.5, 1.2).with(vineRun(8, 4, 21, 2)));
		Bone chip = m.body.child("glyph_chip", 0, 0, 0);
		chip.box("chip", -1.5f, 3.5f, -2.8f, 3, 3, 1, glyphStone(RUNESTONE, TEAL));
		Bone vines = m.body.child("back_vines", 0, 0.5f, 2.4f);
		vines.box("left", 0.5f, 0, 0, 3, 14, 0, vineStrand(31));
		vines.box("right", -3.5f, 0, 0.05f, 3, 10, 0, vineStrand(37));

		m.rightArm = m.root("right_arm", -5, 2, 0);
		m.rightArm.box("arm", -3, -2, -2, 4, 12, 4, sample(z, 40, 16, 4, 12, 4).with(creep(4, 4, moss, 13, 0.9, 3.5, 2.0)));
		m.rightArm.box("sleeve", -3, -2, -2, 4, 12, 4, 0.3f, drape(4, 4, moss, 15, 0.95, 4.2, 3.0));
		Bone clump = m.rightArm.child("shoulder_moss", -1, -2.3f, 0);
		clump.box("moss", -3, -1, -2.5f, 5, 1, 5, moss);
		clump.box("azalea", -2, -3, -1.5f, 3, 2, 3, cutout(FLOWERING, 2, 5));
		clump.box("azalea_b", -0.2f, -2.4f, -2.3f, 2, 2, 2, cutout(AZALEA, 7, 3));
		Bone roots = m.rightArm.child("hanging_roots", -1, 9.5f, 0);
		roots.box("roots", -1.5f, 0, 0, 3, 5, 0, sprite(HANGING_ROOTS, 6, 0, -1));

		m.leftArm = m.root("left_arm", 5, 2, 0);
		m.leftArm.box("arm", -1, -2, -2, 4, 12, 4, sample(z, 40, 16, 4, 12, 4));
		m.leftArm.box("sleeve", -1, -2, -2, 4, 12, 4, 0.3f, spiral(4, 4, vineSkin(), 41, 1.3, 1.6).with(drape(4, 4, moss, 43, 0.6, 1.5, 0.8)));
		Bone mushrooms = m.leftArm.child("mushrooms", 1, -2.3f, 0);
		mushrooms.box("stem", -1, -2, -0.5f, 1, 2, 1, mushroomStem());
		mushrooms.box("cap", -2, -3.5f, -1.5f, 3, 2, 3, redCap());
		mushrooms.box("small_stem", 1, -1, 0.5f, 1, 1, 1, mushroomStem());
		mushrooms.box("small_cap", 0.5f, -2, 0, 2, 1, 2, brownCap());
		Bone armVine = m.leftArm.child("arm_vine", 3.35f, 1, 0);
		armVine.box("strand", 0, 0, -1.5f, 0, 11, 3, vineStrand(47));

		m.rightLeg = m.root("right_leg", -1.9f, 12, 0);
		m.rightLeg.box("leg", -2, 0, -2, 4, 12, 4, sample(z, 0, 16, 4, 12, 4));
		m.rightLeg.box("overgrowth", -2, 0, -2, 4, 12, 4, 0.3f, rise(4, 4, moss, 51, 4.5).with(spiral(4, 4, vineSkin(), 53, 1.0, 1.4)));
		m.leftLeg = m.root("left_leg", 1.9f, 12, 0);
		m.leftLeg.box("leg", -2, 0, -2, 4, 12, 4, sample(z, 0, 16, 4, 12, 4));
		m.leftLeg.box("overgrowth", -2, 0, -2, 4, 12, 4, 0.3f, rise(4, 4, moss, 57, 3.5));
		Bone held = m.rightArm.child("held_glyph", -1, 10, 0);
		held.box("glyph", -1.5f, 0.5f, -1.5f, 3, 3, 3, glyphStone(RUNESTONE, TEAL));

		// Animations. Zombie arms are posed out in front by the model class; these add to that.
		Anim idle = m.anim("idle", 4.0, true);
		idle.wave("body", ROT_X, 1.5, 2, 0).wave("body", ROT_Z, 1.5, 1, 0);
		idle.wave("head", ROT_Z, 4, 1, 0.1).wave("head", ROT_X, 3, 2, 0.3).base("head", ROT_X, 4);
		idle.wave("right_arm", ROT_X, 3, 1, 0).wave("left_arm", ROT_X, 3, 1, 0.5);
		idle.wave("grass", ROT_Z, 7, 2, 0).wave("grass_c", ROT_Z, 6, 2, 0.4);
		idle.wave("back_vines", ROT_X, 4, 1, 0.2).wave("arm_vine", ROT_Z, 5, 1, 0.6).wave("hanging_roots", ROT_X, 6, 1, 0.3);
		Anim walk = m.anim("walk", 1.0, true);
		// A shamble: rolling onto each foot, the head lolling against it, the arms bobbing out of step.
		walk.wave("body", ROT_Z, 4, 1, 0.25).wave("body", ROT_Y, 5, 1, 0).base("body", ROT_X, 4).wave("body", POS_Y, 0.5, 2, 0.25);
		walk.wave("head", ROT_Z, -5, 1, 0.3).wave("head", ROT_X, 4, 2, 0.1).wave("head", POS_Y, 0.5, 2, 0.25);
		walk.wave("right_arm", ROT_X, 7, 1, 0.5).wave("left_arm", ROT_X, 7, 1, 0).wave("right_arm", POS_Y, 0.5, 2, 0.25).wave("left_arm", POS_Y, 0.5, 2, 0.25);
		walk.wave("back_vines", ROT_X, 14, 2, 0.1).wave("arm_vine", ROT_Z, 12, 1, 0.2).wave("grass", ROT_Z, 10, 1, 0.3).wave("hanging_roots", ROT_X, 14, 1, 0.2);
		Anim attack = m.anim("attack", 0.5, false);
		for (String arm : new String[] {"right_arm", "left_arm"}) {
			attack.rot(arm, 0, 0, 0, 0).rot(arm, 0.15, -40, 0, 0).rot(arm, 0.3, 28, 0, 0).rot(arm, 0.5, 0, 0, 0);
		}
		attack.rot("body", 0, 0, 0, 0).rot("body", 0.15, -6, 0, 0).rot("body", 0.3, 14, 0, 0).rot("body", 0.5, 0, 0, 0);
		attack.rot("head", 0, 0, 0, 0).rot("head", 0.3, 12, 0, 0).rot("head", 0.5, 0, 0, 0);
		// The throw's tell (1 s at the default 20 ticks): it claws the glyph out of its own chest, rears back and aims.
		Anim tell = m.anim("throw_tell", 1.0, false);
		tell.rot("right_arm", 0, -85, 0, 0).rot("right_arm", 0.2, -78, -42, 0).rot("right_arm", 0.36, -55, -30, 0)
				.rot("right_arm", 0.5, -25, 10, 18).rot("right_arm", 0.75, -168, 10, 20).rot("right_arm", 0.88, -164, 8, 22).rot("right_arm", 1.0, -170, 10, 20);
		tell.pos("right_arm", 0.5, 0, 0, 0).pos("right_arm", 0.75, 0.7, 0, 2.4).pos("right_arm", 1.0, 0.7, 0, 2.6);
		tell.rot("left_arm", 0, -85, 0, 0).rot("left_arm", 0.5, -60, 12, 0).rot("left_arm", 0.75, -88, 28, -8).rot("left_arm", 1.0, -90, 28, -8);
		tell.pos("left_arm", 0.5, 0, 0, 0).pos("left_arm", 0.75, -0.7, 0, -2.4).pos("left_arm", 1.0, -0.7, 0, -2.6);
		tell.rot("body", 0, 0, 0, 0).rot("body", 0.3, 14, 0, 0).rot("body", 0.5, 8, -8, 0).rot("body", 0.75, -6, 28, 0).rot("body", 1.0, -8, 30, 0);
		tell.rot("head", 0, 0, 0, 0).rot("head", 0.3, 22, 0, 0).rot("head", 0.5, 6, 0, 0).rot("head", 0.75, -4, -24, 0).rot("head", 1.0, -6, -26, 0);
		tell.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 0.75, 20, 0, 4).rot("right_leg", 1.0, 22, 0, 4);
		tell.rot("left_leg", 0, 0, 0, 0).rot("left_leg", 0.75, -16, 0, -3).rot("left_leg", 1.0, -17, 0, -3);
		tell.rot("back_vines", 0, 0, 0, 0).rot("back_vines", 0.3, -12, 0, 0).rot("back_vines", 0.75, 18, 0, 0).rot("back_vines", 1.0, 14, 0, 0);
		// The throw and its follow-through (0.8 s: the recovery).
		Anim thr = m.anim("throw", 0.8, false);
		thr.rot("right_arm", 0, -170, 10, 20).rot("right_arm", 0.1, -70, -20, 0).rot("right_arm", 0.2, -10, -30, -6).rot("right_arm", 0.5, 5, -15, 0).rot("right_arm", 0.8, -20, 0, 0);
		thr.pos("right_arm", 0, 0.7, 0, 2.6).pos("right_arm", 0.15, -0.5, 0, -2.2).pos("right_arm", 0.5, -0.3, 0, -1.5).pos("right_arm", 0.8, 0, 0, 0);
		thr.rot("left_arm", 0, -90, 28, -8).rot("left_arm", 0.15, -20, 0, 6).rot("left_arm", 0.5, 10, 0, 4).rot("left_arm", 0.8, -30, 0, 0);
		thr.pos("left_arm", 0, -0.7, 0, -2.6).pos("left_arm", 0.15, 0.5, 0, 2.2).pos("left_arm", 0.8, 0, 0, 0);
		thr.rot("body", 0, -8, 30, 0).rot("body", 0.12, 16, -24, 0).rot("body", 0.4, 20, -16, 0).rot("body", 0.8, 4, 0, 0);
		thr.rot("head", 0, -6, -26, 0).rot("head", 0.12, 8, 20, 0).rot("head", 0.8, 0, 0, 0);
		thr.rot("right_leg", 0, 22, 0, 4).rot("right_leg", 0.15, -10, 0, 0).rot("right_leg", 0.8, 0, 0, 0);
		thr.rot("left_leg", 0, -17, 0, -3).rot("left_leg", 0.15, 14, 0, 0).rot("left_leg", 0.8, 0, 0, 0);
		thr.rot("back_vines", 0, 14, 0, 0).rot("back_vines", 0.15, -20, 0, 0).rot("back_vines", 0.45, 16, 0, 0).rot("back_vines", 0.8, 0, 0, 0);
		return m;
	}

	/**
	 * Reclaimed Skeleton. The vanilla skeleton taken back by a living tree: pale bark roots spiral round its bones and
	 * run through its ribs, a branch of blue living leaves grows from its skull (a twig on the other side), roots hang
	 * from its right arm, moss and a tuft of leaves sit on its shoulders, and the tree's teal light glows in its eyes.
	 */
	static Model reclaimedSkeleton() throws Exception {
		BufferedImage s = vanilla("entity/skeleton/skeleton");
		Model m = new Model("reclaimed_skeleton");
		Skin bark = roots(), leaves = cutout(LIVING_LEAVES, 0, 0), moss = tile(MOSS, 4, 9);
		m.head = m.root("head", 0, 0, 0);
		m.head.box("skull", -4, -8, -4, 8, 8, 8, sample(s, 0, 0, 8, 8, 8).with(skeletonEyes()).with(creep(8, 8, moss, 61, 0.45, 1.2, 0)));
		m.hat = m.root("hat", 0, 0, 0);
		m.hat.box("roots", -4, -8, -4, 8, 8, 8, 0.4f, spiral(8, 8, bark, 63, 0.5, 1.2).with((f, x, y, w, h) -> f == 0 && patch(x, y, 64) < 0.4 ? bark.colour(f, x, y, w, h) : KEEP).with((f, x, y, w, h) -> f == 3 && y >= 2 && y <= 5 ? CLEAR : KEEP));
		Bone branch = m.head.child("branch", 2, -7.5f, 1, -14, 0, -30);
		branch.box("limb", -0.5f, -4, -0.5f, 1, 4, 1, bark);
		Bone tip = branch.child("branch_tip", 0, -3.6f, 0, 8, 0, 40);
		tip.box("limb", -0.5f, -3, -0.5f, 1, 3, 1, bark);
		tip.box("leaves", -2.5f, -5.5f, -2, 5, 3, 4, leaves);
		Bone side = branch.child("branch_leaves", 0, -2, 0, 0, 0, -40);
		side.box("leaves", -1.5f, -3, -1.5f, 3, 2, 3, leaves);
		Bone twig = m.head.child("twig", -3, -7, -1.5f, 10, 0, -32);
		twig.box("limb", -0.5f, -3, -0.5f, 1, 3, 1, bark);
		twig.box("leaves", -1, -4.5f, -1, 2, 2, 2, leaves);

		m.body = m.root("body", 0, 0, 0);
		m.body.box("ribs", -4, 0, -2, 8, 12, 4, sample(s, 16, 16, 8, 12, 4));
		m.body.box("roots", -4, 0, -2, 8, 12, 4, 0.3f, rootWrap(8, 4, bark, 67));
		Bone through = m.body.child("rib_roots", 0, 5, 0, 0, 0, 22);
		through.box("root", -5.5f, -0.5f, -0.5f, 11, 1, 1, bark);
		Bone through2 = m.body.child("rib_roots_b", 0.5f, 8, 0.5f, 0, 25, -30);
		through2.box("root", -4.5f, -0.5f, -0.5f, 9, 1, 1, bark);

		m.rightArm = m.root("right_arm", -5, 2, 0);
		m.rightArm.box("arm", -1, -2, -1, 2, 12, 2, sample(s, 40, 16, 2, 12, 2));
		m.rightArm.box("roots", -1, -2, -1, 2, 12, 2, 0.35f, spiral(2, 2, bark, 71, 1.4, 1.2));
		Bone hanging = m.rightArm.child("hanging_roots", -1.4f, 5, 0);
		hanging.box("roots", 0, 0, -1.5f, 0, 7, 3, sideSprite(HANGING_ROOTS, 5, 0));
		Bone tuftR = m.rightArm.child("shoulder_leaves", 0, -2.3f, 0);
		tuftR.box("leaves", -1.5f, -2, -1.5f, 3, 2, 3, leaves);
		m.leftArm = m.root("left_arm", 5, 2, 0);
		m.leftArm.box("arm", -1, -2, -1, 2, 12, 2, sample(s, 40, 16, 2, 12, 2));
		m.leftArm.box("roots", -1, -2, -1, 2, 12, 2, 0.35f, spiral(2, 2, bark, 73, 1.1, 1.0));
		Bone mossL = m.leftArm.child("shoulder_moss", 0, -2.3f, 0);
		mossL.box("moss", -1.5f, -1, -1.5f, 3, 1, 3, moss);

		m.rightLeg = m.root("right_leg", -2, 12, 0);
		m.rightLeg.box("leg", -1, 0, -1, 2, 12, 2, sample(s, 0, 16, 2, 12, 2));
		m.rightLeg.box("roots", -1, 0, -1, 2, 12, 2, 0.35f, spiral(2, 2, bark, 77, 1.0, 1.0).with(rise(2, 2, moss, 79, 2.5)));
		m.leftLeg = m.root("left_leg", 2, 12, 0);
		m.leftLeg.box("leg", -1, 0, -1, 2, 12, 2, sample(s, 0, 16, 2, 12, 2));
		m.leftLeg.box("roots", -1, 0, -1, 2, 12, 2, 0.35f, rise(2, 2, bark, 81, 5.0));

		Anim idle = m.anim("idle", 3.2, true);
		// A skeleton's restlessness: the skull cocks and rattles, the leaves stir.
		idle.wave("head", ROT_Z, 5, 1, 0).wave("head", ROT_X, 2, 2, 0.2);
		idle.wave("body", ROT_Y, 2, 1, 0.1).wave("body", ROT_X, 1, 2, 0);
		idle.wave("branch", ROT_Z, 3, 1, 0.3).wave("branch_tip", ROT_Z, 6, 2, 0.5).wave("twig", ROT_Z, 5, 2, 0.1);
		idle.wave("hanging_roots", ROT_Z, 8, 1, 0.4);
		Anim walk = m.anim("walk", 1.0, true);
		// Stiff and clattering: a sharp bob, the skull jerking a beat behind.
		walk.wave("body", ROT_Z, 3, 1, 0.25).wave("body", POS_Y, 0.6, 2, 0.25).wave("body", ROT_Y, 4, 1, 0);
		walk.wave("head", ROT_Z, -4, 1, 0.4).wave("head", POS_Y, 0.6, 2, 0.25).wave("head", ROT_X, 3, 2, 0.1);
		walk.wave("right_arm", POS_Y, 0.6, 2, 0.25).wave("left_arm", POS_Y, 0.6, 2, 0.25);
		walk.wave("branch_tip", ROT_Z, 10, 2, 0.2).wave("twig", ROT_Z, 9, 2, 0).wave("hanging_roots", ROT_Z, 16, 1, 0.3);
		Anim attack = m.anim("attack", 0.5, false);
		attack.rot("right_arm", 0, 0, 0, 0).rot("right_arm", 0.15, -50, 0, 20).rot("right_arm", 0.3, 10, 0, -10).rot("right_arm", 0.5, 0, 0, 0);
		attack.rot("body", 0, 0, 0, 0).rot("body", 0.15, 0, 15, 0).rot("body", 0.3, 6, -15, 0).rot("body", 0.5, 0, 0, 0);
		return m;
	}

	/**
	 * Forestling: a frog of the forest floor, built on the vanilla frog's shape but bigger. A mossy back with a pink
	 * bud and a leaf growing from it, leaf-green mottled skin and a pale belly, glowing yellow eyes, a jaw that opens
	 * and a throat sac that swells before it spits.
	 */
	static Model forestling() {
		Model m = new Model("forestling");
		Skin skin = frogSkin(), belly = flesh(BELLY);
		Bone body = m.root("body", 0, 22, 4);
		body.box("torso", -4.5f, -5, -8, 9, 5, 9, skin.with((f, x, y, w, h) -> f == 1 ? belly.colour(f, x, y, w, h) : KEEP));
		Bone moss = body.child("moss", 0, -5, 0);
		moss.box("carpet", -4, -1, -7.5f, 8, 1, 8, tile(MOSS, 2, 5).with((f, x, y, w, h) -> f >= 2 && y == 0 && hash01(x, f, 7) < 0.3 ? CLEAR : KEEP));
		Bone bud = body.child("bud", 0, -6, -2.5f);
		bud.box("stalk", -0.5f, -2, -0.5f, 1, 2, 1, flesh(FROG));
		bud.box("bulb", -1.5f, -5, -1.5f, 3, 3, 3, flesh(PETAL).with((f, x, y, w, h) -> f == 0 ? PETAL[4] : y == h - 1 ? PETAL[1] : KEEP));
		Bone petals = bud.child("petals", 0, -2.2f, 0, 0, 45, 0);
		petals.box("ring", -2.5f, 0, -2.5f, 5, 0, 5, flesh(PETAL).on(f -> true, (f, x, y, w, h) -> (x == 0 || x == w - 1) && (y == 0 || y == h - 1) ? CLEAR
				: (x == w / 2 && y == h / 2) ? CLEAR : KEEP));
		Bone leaf = body.child("leaf", 2, -6, 1.5f, -20, -30, 25);
		leaf.box("blade", -1.5f, -5, 0, 3, 5, 0, bigLeaf(FROG));
		Bone head = body.child("head", 0, -3, -8);
		head.box("skull", -4, -2, -6, 8, 3, 6, skin.with((f, x, y, w, h) -> f == 3 && y == h - 1 ? FROG[0] : KEEP));
		for (int side = -1; side <= 1; side += 2) {
			String s = side < 0 ? "right" : "left";
			Bone eye = head.child(s + "_eye", side * 2.5f, -2, -3.5f);
			eye.box("eye", -1.5f, -2, -1.5f, 3, 2, 3, frogEye(side));
		}
		Bone jaw = head.child("jaw", 0, 1, 0);
		jaw.box("jaw", -3.5f, 0, -5.5f, 7, 2, 5, flesh(BELLY).with((f, x, y, w, h) -> f == 0 ? (x == 0 || x == w - 1 || y == h - 1 ? BELLY[1] : 0x4A2A26) : KEEP));
		Bone throat = jaw.child("throat", 0, 1.2f, -2.5f);
		throat.box("sac", -2.5f, -1, -2, 5, 2, 4, flesh(BELLY).with((f, x, y, w, h) -> (x + y) % 3 == 0 ? BELLY[3] : KEEP));
		for (int side = -1; side <= 1; side += 2) {
			String s = side < 0 ? "right" : "left";
			Bone arm = m.root(s + "_arm", side * 4, 19.5f, -5);
			arm.box("arm", -1, 0, -1, 2, 4, 2, skin);
			arm.box("hand", -2.5f, 3.98f, -3, 4, 0, 4, webbedFoot());
			Bone leg = m.root(s + "_leg", side * 4.5f, 19.5f, 2);
			leg.box("thigh", side < 0 ? -2 : -1, -1, -2.5f, 3, 4, 5, skin);
			leg.box("foot", side < 0 ? -3.5f : -1.5f, 4.48f, -3.5f, 5, 0, 6, webbedFoot());
		}

		Anim idle = m.anim("idle", 3.0, true);
		idle.wave("throat", SCALE_Y, 0.25, 2, 0).wave("throat", SCALE_X, 0.1, 2, 0).wave("body", POS_Y, 0.15, 2, 0);
		idle.wave("head", ROT_X, 2, 1, 0.2).wave("bud", ROT_Z, 6, 1, 0).wave("bud", ROT_X, 3, 1, 0.3).wave("petals", ROT_Y, 10, 1, 0);
		idle.wave("leaf", ROT_Z, 6, 1, 0.5);
		// A slow blink every loop.
		idle.scl("right_eye", 0, 1, 1, 1).scl("right_eye", 2.5, 1, 1, 1).scl("right_eye", 2.6, 1, 0.25, 1).scl("right_eye", 2.7, 1, 1, 1).scl("right_eye", 3.0, 1, 1, 1);
		idle.scl("left_eye", 0, 1, 1, 1).scl("left_eye", 2.5, 1, 1, 1).scl("left_eye", 2.6, 1, 0.25, 1).scl("left_eye", 2.7, 1, 1, 1).scl("left_eye", 3.0, 1, 1, 1);
		Anim walk = m.anim("walk", 0.8, true);
		// A crawl: diagonal pairs of legs pushing together, the body rocking and dipping between them.
		walk.wave("right_arm", ROT_X, 28, 1, 0).wave("left_leg", ROT_X, 22, 1, 0.5).wave("left_arm", ROT_X, 28, 1, 0.5).wave("right_leg", ROT_X, 22, 1, 0);
		walk.wave("body", ROT_Z, 4, 1, 0.25).wave("body", POS_Y, 0.6, 2, 0.25).wave("body", ROT_X, 3, 2, 0);
		walk.wave("bud", ROT_Z, 10, 1, 0.4).wave("leaf", ROT_Z, 10, 1, 0.1).wave("head", ROT_Y, 4, 1, 0.3);
		// The hop's tell (8 ticks): a squat, haunches coiled, bud pulled in, eyes narrowed.
		Anim hopTell = m.anim("hop_tell", 0.4, false);
		hopTell.pos("body", 0, 0, 0, 0).pos("body", 0.3, 0, -1.6, 0).pos("body", 0.4, 0, -1.7, 0);
		hopTell.rot("body", 0, 0, 0, 0).rot("body", 0.3, 12, 0, 0).rot("body", 0.4, 13, 0, 0);
		hopTell.scl("body", 0, 1, 1, 1).scl("body", 0.3, 1.1, 0.88, 1.06).scl("body", 0.4, 1.12, 0.86, 1.06);
		hopTell.rot("head", 0, 0, 0, 0).rot("head", 0.3, -14, 0, 0).rot("head", 0.4, -15, 0, 0);
		for (String leg : new String[] {"right_leg", "left_leg"}) {
			hopTell.rot(leg, 0, 0, 0, 0).rot(leg, 0.3, -30, 0, 0).rot(leg, 0.4, -32, 0, 0);
		}
		for (String arm : new String[] {"right_arm", "left_arm"}) {
			hopTell.rot(arm, 0, 0, 0, 0).rot(arm, 0.3, 30, 0, 0).rot(arm, 0.4, 32, 0, 0).pos(arm, 0.3, 0, -1.2, 0).pos(arm, 0.4, 0, -1.3, 0);
		}
		hopTell.scl("right_eye", 0.3, 1, 0.6, 1).scl("left_eye", 0.3, 1, 0.6, 1).rot("bud", 0.3, 20, 0, 0);
		// In the air: stretched long, hind legs kicked out behind, forelegs reaching.
		Anim hop = m.anim("hop", 0.5, false);
		hop.rot("body", 0, -22, 0, 0).rot("body", 0.25, -8, 0, 0).rot("body", 0.5, 4, 0, 0);
		hop.scl("body", 0, 0.94, 1.08, 1.08).scl("body", 0.5, 1, 1, 1);
		for (String leg : new String[] {"right_leg", "left_leg"}) {
			hop.rot(leg, 0, 75, 0, 0).rot(leg, 0.25, 60, 0, 0).rot(leg, 0.5, 20, 0, 0);
		}
		for (String arm : new String[] {"right_arm", "left_arm"}) {
			hop.rot(arm, 0, -70, 0, 0).rot(arm, 0.25, -55, 0, 0).rot(arm, 0.5, -20, 0, 0);
		}
		hop.rot("bud", 0, 25, 0, 0).rot("bud", 0.5, 5, 0, 0).rot("leaf", 0, 30, 0, 0);
		// The spit's tell (14 ticks): it rears back, the throat sac swelling up and the bud opening.
		Anim spitTell = m.anim("spit_tell", 0.7, false);
		spitTell.rot("body", 0, 0, 0, 0).rot("body", 0.5, -18, 0, 0).rot("body", 0.7, -20, 0, 0);
		spitTell.rot("head", 0, 0, 0, 0).rot("head", 0.5, -10, 0, 0).rot("head", 0.7, -12, 0, 0);
		spitTell.scl("throat", 0, 1, 1, 1).scl("throat", 0.5, 1.5, 2.0, 1.4).scl("throat", 0.7, 1.6, 2.3, 1.5);
		spitTell.rot("jaw", 0, 0, 0, 0).rot("jaw", 0.55, 4, 0, 0).rot("jaw", 0.7, 10, 0, 0);
		spitTell.scl("petals", 0, 1, 1, 1).scl("petals", 0.7, 1.5, 1, 1.5).scl("bud", 0, 1, 1, 1).scl("bud", 0.7, 1.15, 1.15, 1.15);
		for (String leg : new String[] {"right_leg", "left_leg"}) {
			spitTell.rot(leg, 0, 0, 0, 0).rot(leg, 0.5, -12, 0, 0);
		}
		// The spit: a snap forward, jaw flung open, the sac emptying.
		Anim spit = m.anim("spit", 0.4, false);
		spit.rot("body", 0, -20, 0, 0).rot("body", 0.08, 14, 0, 0).rot("body", 0.4, 0, 0, 0);
		spit.rot("head", 0, -12, 0, 0).rot("head", 0.08, 10, 0, 0).rot("head", 0.4, 0, 0, 0);
		spit.rot("jaw", 0, 10, 0, 0).rot("jaw", 0.06, 42, 0, 0).rot("jaw", 0.2, 30, 0, 0).rot("jaw", 0.4, 0, 0, 0);
		spit.scl("throat", 0, 1.6, 2.3, 1.5).scl("throat", 0.08, 0.8, 0.6, 0.9).scl("throat", 0.4, 1, 1, 1);
		spit.scl("petals", 0, 1.5, 1, 1.5).scl("petals", 0.4, 1, 1, 1);
		return m;
	}

	/**
	 * Cryptic Husk. The vanilla husk bound in burial linen (a head wrap leaving the face bare, bands round its limbs,
	 * loose ends trailing), glowing glyph script cut into its dried skin, a duplex crystal pendant on a cord.
	 */
	static Model crypticHusk() throws Exception {
		BufferedImage h = vanilla("entity/zombie/husk");
		Model m = new Model("cryptic_husk");
		Skin linen = cloth(LINEN);
		m.head = m.root("head", 0, 0, 0);
		m.head.box("skull", -4, -8, -4, 8, 8, 8, sample(h, 0, 0, 8, 8, 8).with(huskGlyphs(true)));
		m.hat = m.root("hat", 0, 0, 0);
		m.hat.box("wrap", -4, -8, -4, 8, 8, 8, 0.5f, headWrap(linen));
		m.body = m.root("body", 0, 0, 0);
		m.body.box("torso", -4, 0, -2, 8, 12, 4, sample(h, 16, 16, 8, 12, 4).with(huskGlyphs(false)));
		m.body.box("wraps", -4, 0, -2, 8, 12, 4, 0.3f, crossStraps(8, 4, linen));
		Bone pendant = m.body.child("pendant", 0, 0, 0);
		pendant.box("cord", -2, 0.5f, -2.45f, 4, 3, 0, cordV());
		pendant.box("crystal", -1, 3, -3.1f, 2, 3, 1, crystal(DUPLEX));
		Bone sash = m.body.child("sash", 2, 10, -2.4f);
		sash.box("tail", -1, 0, 0, 2, 7, 0, linen.with(raggedEnd()));
		Bone back = m.body.child("back_wrap", -1.5f, 9.5f, 2.4f);
		back.box("tail", -1, 0, 0, 2, 6, 0, linen.with(raggedEnd()));
		m.rightArm = m.root("right_arm", -5, 2, 0);
		m.rightArm.box("arm", -3, -2, -2, 4, 12, 4, sample(h, 40, 16, 4, 12, 4).with(huskGlyphs(false)));
		m.rightArm.box("wraps", -3, -2, -2, 4, 12, 4, 0.3f, bandage(4, 4, linen, 91));
		Bone looseR = m.rightArm.child("loose_wrap", -3.3f, 7, 0);
		looseR.box("end", 0, 0, -1, 0, 6, 2, linen.with(raggedEnd()));
		m.leftArm = m.root("left_arm", 5, 2, 0);
		m.leftArm.box("arm", -1, -2, -2, 4, 12, 4, sample(h, 40, 16, 4, 12, 4).with(huskGlyphs(false)));
		m.leftArm.box("wraps", -1, -2, -2, 4, 12, 4, 0.3f, bandage(4, 4, linen, 93));
		m.rightLeg = m.root("right_leg", -1.9f, 12, 0);
		m.rightLeg.box("leg", -2, 0, -2, 4, 12, 4, sample(h, 0, 16, 4, 12, 4));
		m.rightLeg.box("wraps", -2, 0, -2, 4, 12, 4, 0.3f, bandage(4, 4, linen, 95));
		m.leftLeg = m.root("left_leg", 1.9f, 12, 0);
		m.leftLeg.box("leg", -2, 0, -2, 4, 12, 4, sample(h, 0, 16, 4, 12, 4));
		m.leftLeg.box("wraps", -2, 0, -2, 4, 12, 4, 0.3f, bandage(4, 4, linen, 97));

		Anim idle = m.anim("idle", 3.6, true);
		// Twitchy: the head jerks to a new angle and holds (stepped), the body sways under it.
		idle.step("head", ROT_Z, new double[][] {{0, 0}, {0.6, 9}, {1.3, 3}, {2.0, -8}, {2.5, -2}, {3.1, 6}, {3.6, 0}});
		idle.wave("body", ROT_Z, 2, 1, 0).wave("body", ROT_X, 1.5, 2, 0.2);
		idle.wave("sash", ROT_X, 6, 1, 0.3).wave("back_wrap", ROT_X, 6, 1, 0.6).wave("loose_wrap", ROT_Z, 8, 1, 0.1).wave("pendant", ROT_X, 3, 1, 0.4);
		Anim walk = m.anim("walk", 1.0, true);
		// A dragging gait: the right leg stiff, the body lurching over it.
		walk.wave("body", ROT_Z, 6, 1, 0.25).wave("body", ROT_X, 5, 2, 0.1).base("body", ROT_X, 5).wave("body", POS_Y, 0.7, 2, 0.25);
		walk.wave("head", ROT_Z, -4, 1, 0.3).wave("head", ROT_X, 5, 2, 0.15).wave("head", POS_Y, 0.7, 2, 0.25);
		walk.wave("right_leg", ROT_X, -10, 1, 0).wave("right_leg", ROT_Z, 3, 1, 0.25);
		walk.wave("right_arm", POS_Y, 0.7, 2, 0.25).wave("left_arm", POS_Y, 0.7, 2, 0.25).wave("right_arm", ROT_X, 6, 1, 0.5).wave("left_arm", ROT_X, 6, 1, 0);
		walk.wave("sash", ROT_X, 16, 1, 0.2).wave("back_wrap", ROT_X, 14, 1, 0.5).wave("loose_wrap", ROT_Z, 14, 1, 0.3).wave("pendant", ROT_X, 10, 2, 0.1);
		Anim attack = m.anim("attack", 0.5, false);
		for (String arm : new String[] {"right_arm", "left_arm"}) {
			attack.rot(arm, 0, 0, 0, 0).rot(arm, 0.15, -30, 0, 0).rot(arm, 0.3, 24, 0, 0).rot(arm, 0.5, 0, 0, 0);
		}
		attack.rot("body", 0, 0, 0, 0).rot("body", 0.3, 12, 0, 0).rot("body", 0.5, 0, 0, 0);
		// The split's tell (24 ticks): arms flung out, convulsing, head thrown back, the glyphs flaring.
		Anim tell = m.anim("split_tell", 1.2, false);
		tell.rot("right_arm", 0, -85, 0, 0).rot("right_arm", 0.4, -30, 0, 70).rot("right_arm", 0.55, -36, 0, 64).rot("right_arm", 0.7, -28, 0, 74)
				.rot("right_arm", 0.85, -38, 0, 62).rot("right_arm", 1.0, -26, 0, 76).rot("right_arm", 1.2, -30, 0, 80);
		tell.rot("left_arm", 0, -85, 0, 0).rot("left_arm", 0.4, -30, 0, -70).rot("left_arm", 0.55, -24, 0, -76).rot("left_arm", 0.7, -34, 0, -64)
				.rot("left_arm", 0.85, -22, 0, -78).rot("left_arm", 1.0, -36, 0, -66).rot("left_arm", 1.2, -30, 0, -80);
		tell.rot("head", 0, 0, 0, 0).rot("head", 0.4, -30, 0, 0).rot("head", 0.55, -34, 10, 6).rot("head", 0.7, -28, -10, -6).rot("head", 0.85, -36, 8, 4)
				.rot("head", 1.0, -30, -8, -4).rot("head", 1.2, -40, 0, 0);
		tell.rot("body", 0, 0, 0, 0).rot("body", 0.4, -10, 0, 0).rot("body", 0.6, -12, 4, 0).rot("body", 0.8, -9, -4, 0).rot("body", 1.0, -13, 3, 0).rot("body", 1.2, -14, 0, 0);
		tell.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 0.4, 0, 0, 8).rot("left_leg", 0, 0, 0, 0).rot("left_leg", 0.4, 0, 0, -8);
		tell.rot("sash", 0.4, -25, 0, 0).rot("back_wrap", 0.4, 25, 0, 0).rot("loose_wrap", 0.4, 0, 0, 30);
		// The split itself: it bursts apart, arms flung wide, then gathers.
		Anim split = m.anim("split", 0.4, false);
		split.rot("right_arm", 0, -30, 0, 80).rot("right_arm", 0.1, -10, 0, 110).rot("right_arm", 0.4, -60, 0, 20);
		split.rot("left_arm", 0, -30, 0, -80).rot("left_arm", 0.1, -10, 0, -110).rot("left_arm", 0.4, -60, 0, -20);
		split.rot("head", 0, -40, 0, 0).rot("head", 0.1, 10, 0, 0).rot("head", 0.4, 0, 0, 0);
		split.rot("body", 0, -14, 0, 0).rot("body", 0.1, 8, 0, 0).rot("body", 0.4, 0, 0, 0);
		return m;
	}

	/**
	 * The cryptids. Archaic: a gaunt, long-armed stalker with a deer's skull (cranium, long snout, a jaw that drops)
	 * and weathered antlers hung with moss, slate-grey skin over showing ribs, lichen, faint mint runes down its arms, a
	 * mossy shroud round its shoulders and a tattered cloak. Exalted: its skull black and inlaid with gold, the antlers
	 * gilded and grown through a gold crown, an ermine-collared royal mantle and a long gold-hemmed cape, gold runes.
	 * Both hunch (the stance animation), so they stand about as tall as a zombie.
	 */
	static Model cryptid(String name, boolean exalted) {
		Model m = new Model(name);
		int[] skin = exalted ? OBSIDIAN : SLATE, bone = exalted ? BLACK_BONE : OLD_BONE, cloak = exalted ? ROYAL : SHROUD;
		int rune = exalted ? 0xFFD45A : MINT;
		Skin runed = runes(skin, rune, exalted), boneSkin = skull(bone, exalted);
		m.head = m.root("head", 0, 0, 0);
		m.head.box("cranium", -3, -7, -3, 6, 6, 6, boneSkin.with(skullFace(rune, exalted)));
		m.head.box("snout", -2, -5, -8.5f, 4, 3, 6, boneSkin.with(snoutFace(exalted)));
		m.hat = m.root("hat", 0, 0, 0);
		Bone jaw = m.head.child("jaw", 0, -2, -2.5f);
		jaw.box("jaw", -1.5f, 0, -5.5f, 3, 1, 5, boneSkin.with((f, x, y, w, h) -> f == 0 && x != 0 && x != w - 1 && y % 2 == 0 ? (exalted ? GOLD[3] : OLD_BONE[4]) : KEEP));
		Bone antlers = m.head.child("antlers", 0, -6.5f, 0);
		Skin antlerSkin = exalted ? metal(GOLD) : weathered(OLD_BONE);
		for (int side = -1; side <= 1; side += 2) {
			String s = side < 0 ? "right" : "left";
			Bone beam = antlers.child(s + "_antler", side * 2.2f, 0, 0.5f, -22, 0, side * 58);
			beam.box("beam", -0.5f, -5, -0.5f, 1, 5, 1, antlerSkin);
			Bone brow = beam.child(s + "_brow_tine", 0, -1.5f, 0, -60, 0, side * -30);
			brow.box("tine", -0.5f, -3, -0.5f, 1, 3, 1, antlerSkin);
			Bone upper = beam.child(s + "_upper", 0, -4.6f, 0, 6, 0, side * -48);
			upper.box("beam", -0.5f, -4, -0.5f, 1, 4, 1, antlerSkin);
			Bone fork = upper.child(s + "_fork", 0, -3.6f, 0, 0, 0, side * 40);
			fork.box("tine", -0.5f, -3, -0.5f, 1, 3, 1, antlerSkin);
			Bone crown = upper.child(s + "_crown", 0, -3.6f, 0, -25, 0, side * -22);
			crown.box("tine", -0.5f, -3, -0.5f, 1, 3, 1, antlerSkin);
			if (!exalted) {
				Bone hang = beam.child(s + "_moss", 0, -4, 0, 18, 0, side * -32);
				hang.box("strand", -1, 0, 0, 2, 5, 0, mossStrand());
			}
		}
		if (exalted) {
			Bone crownBone = m.head.child("crown", 0, -6, 0);
			crownBone.box("band", -3.5f, -1, -3.5f, 7, 1, 7, metal(GOLD).sides((f, x, y, w, h) -> x % 2 == 1 ? GOLD[4] : KEEP));
			for (int i = 0; i < 4; i++) {
				Bone point = crownBone.child("point_" + i, -2.5f + i * 1.67f, -1, -3.6f, 0, 0, 0);
				point.box("point", -0.5f, -2, -0.5f, 1, 2, 1, metal(GOLD).top((x, y, w, h) -> 0xFF5A3A | GLOW));
			}
		}

		m.body = m.root("body", 0, 0, 0);
		m.body.box("torso", -3.5f, 0, -1.5f, 7, 12, 3, ribs(skin, exalted));
		Bone mantle = m.body.child("mantle", 0, 0, 0);
		if (exalted) {
			mantle.box("mantle", -5, -1, -2.5f, 10, 4, 5, 0.25f, ermine());
		} else {
			mantle.box("shroud", -5, -1, -2.5f, 10, 4, 5, 0.25f, cloth(SHROUD).with(drape(10, 5, tile(MOSS, 1, 3), 101, 0.7, 1.5, 0.8))
					.with((f, x, y, w, h) -> f >= 2 && y == h - 1 && hash01(x, f, 103) < 0.4 ? CLEAR : KEEP));
		}
		Bone cloakBone = m.body.child("cloak", 0, 0.5f, 1.8f, 6, 0, 0);
		int length = exalted ? 21 : 17;
		cloakBone.box("drape", -4.5f, 0, 0.1f, 9, length, 0, exalted ? royalCape() : tatteredCloak());
		Bone collarBack = m.body.child("collar", 0, 0, 0);
		collarBack.box("collar", -3, -2, 1, 6, 2, 2, exalted ? ermine() : cloth(SHROUD));

		m.rightArm = m.root("right_arm", -5, 2, 0);
		m.rightArm.box("arm", -1.5f, -2, -1, 2, 14, 2, runed);
		m.leftArm = m.root("left_arm", 5, 2, 0);
		m.leftArm.box("arm", -0.5f, -2, -1, 2, 14, 2, runed);
		for (int side = -1; side <= 1; side += 2) {
			Bone arm = side < 0 ? m.rightArm : m.leftArm;
			String s = side < 0 ? "right" : "left";
			Bone claws = arm.child(s + "_claws", side * 0.5f, 11.5f, 0, -20, 0, 0);
			for (int c = 0; c < 3; c++) {
				Bone finger = claws.child(s + "_claw_" + c, (c - 1) * 0.7f, 0, (c == 1 ? -0.4f : 0.2f), -10 - c % 2 * 8, 0, (c - 1) * -16);
				finger.box("claw", -0.5f, 0, -0.5f, 1, c == 1 ? 5 : 4, 1, exalted ? metal(GOLD) : claw(HORN));
			}
			if (exalted) {
				arm.box("bracer", side < 0 ? -1.5f : -0.5f, 7, -1, 2, 3, 2, 0.3f, metal(GOLD));
			}
		}
		m.rightLeg = m.root("right_leg", -1.9f, 12, 0);
		m.rightLeg.box("leg", -1, 0, -1, 2, 12, 2, flesh(skin).with(lichen(exalted)));
		m.leftLeg = m.root("left_leg", 1.9f, 12, 0);
		m.leftLeg.box("leg", -1, 0, -1, 2, 12, 2, flesh(skin).with(lichen(exalted)));

		// Always on: the hunch. The neck juts forward, the shoulders come down and forward, the back bows.
		Anim stance = m.anim("stance", 1.0, true);
		stance.base("body", ROT_X, 22).base("body", POS_Z, -3.6).base("body", POS_Y, -1);
		stance.base("head", POS_Z, -5).base("head", POS_Y, -2.4);
		stance.base("right_arm", POS_Z, -3.4).base("right_arm", POS_Y, -1.6).base("left_arm", POS_Z, -3.4).base("left_arm", POS_Y, -1.6);
		stance.base("cloak", ROT_X, -14).base("right_arm", ROT_Z, 6).base("left_arm", ROT_Z, -6).base("right_arm", ROT_X, -10).base("left_arm", ROT_X, -10);
		Anim idle = m.anim("idle", 4.0, true);
		// Slow, deep breaths; the skull cocks to listen in sudden turns and holds; the claws flex.
		idle.wave("body", ROT_X, 2.5, 1, 0).wave("body", POS_Y, 0.3, 1, 0.25);
		idle.step("head", ROT_Z, new double[][] {{0, 0}, {0.8, 14}, {1.6, 10}, {2.2, -6}, {3.0, -12}, {3.5, 0}, {4.0, 0}});
		idle.step("head", ROT_Y, new double[][] {{0, 0}, {0.8, 10}, {2.2, -12}, {3.5, 0}, {4.0, 0}});
		idle.wave("jaw", ROT_X, 4, 1, 0.1).base("jaw", ROT_X, 4);
		idle.wave("right_claws", ROT_X, 10, 2, 0).wave("left_claws", ROT_X, 10, 2, 0.5);
		idle.wave("right_arm", ROT_X, 3, 1, 0.1).wave("left_arm", ROT_X, 3, 1, 0.6).wave("cloak", ROT_X, 3, 1, 0.4);
		if (!exalted) {
			idle.wave("right_moss", ROT_X, 8, 1, 0).wave("left_moss", ROT_X, 8, 1, 0.5);
		}
		Anim walk = m.anim("walk", 1.0, true);
		// A low prowl: long arms swinging low and loose, the body gliding, the skull held level on the target.
		walk.wave("right_arm", ROT_X, 18, 1, 0.5).wave("left_arm", ROT_X, 18, 1, 0).wave("right_arm", ROT_Z, 4, 1, 0.25).wave("left_arm", ROT_Z, -4, 1, 0.25);
		walk.wave("body", ROT_Y, 6, 1, 0).wave("body", ROT_Z, 3, 1, 0.25).wave("body", POS_Y, 0.4, 2, 0.25);
		walk.wave("head", ROT_Y, -5, 1, 0).wave("head", POS_Y, 0.4, 2, 0.25).wave("right_arm", POS_Y, 0.4, 2, 0.25).wave("left_arm", POS_Y, 0.4, 2, 0.25);
		walk.wave("cloak", ROT_X, 12, 2, 0.1).base("cloak", ROT_X, 10).wave("right_claws", ROT_X, 12, 1, 0.6).wave("left_claws", ROT_X, 12, 1, 0.1);
		Anim attack = m.anim("attack", 0.5, false);
		// A raking swipe, right claws across from high.
		attack.rot("right_arm", 0, 0, 0, 0).rot("right_arm", 0.15, -130, 20, 30).rot("right_arm", 0.3, -40, -40, -10).rot("right_arm", 0.5, 0, 0, 0);
		attack.rot("left_arm", 0, 0, 0, 0).rot("left_arm", 0.2, -50, 0, -20).rot("left_arm", 0.5, 0, 0, 0);
		attack.rot("body", 0, 0, 0, 0).rot("body", 0.15, -8, 18, 0).rot("body", 0.3, 10, -22, 0).rot("body", 0.5, 0, 0, 0);
		attack.rot("jaw", 0, 0, 0, 0).rot("jaw", 0.15, 30, 0, 0).rot("jaw", 0.5, 0, 0, 0);
		// The dash's tell: down into a crouch, skull low and antlers forward, arms swept back, jaw open, cloak flaring.
		Anim dashTell = m.anim("dash_tell", 0.8, false);
		dashTell.rot("body", 0, 22, 0, 0).rot("body", 0.5, 48, 0, 0).rot("body", 0.8, 50, 0, 0);
		dashTell.pos("body", 0, 0, -1, -3.6).pos("body", 0.5, 0, -4, -5.5).pos("body", 0.8, 0, -4.2, -5.6);
		dashTell.rot("head", 0, 0, 0, 0).rot("head", 0.5, 18, 0, 0).rot("head", 0.65, 14, 6, 4).rot("head", 0.8, 18, -4, -3);
		dashTell.pos("head", 0, 0, -2.4, -5).pos("head", 0.5, 0, -6.5, -8).pos("head", 0.8, 0, -6.7, -8.2);
		for (int side = -1; side <= 1; side += 2) {
			String arm = side < 0 ? "right_arm" : "left_arm";
			dashTell.rot(arm, 0, -10, 0, side * -6).rot(arm, 0.5, 55, side * -10, side * -32).rot(arm, 0.8, 58, side * -10, side * -34);
			dashTell.pos(arm, 0, 0, -1.6, -3.4).pos(arm, 0.5, 0, -5, -5).pos(arm, 0.8, 0, -5.2, -5.1);
		}
		dashTell.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 0.5, -40, 0, 0).rot("left_leg", 0, 0, 0, 0).rot("left_leg", 0.5, 24, 0, 0);
		dashTell.pos("right_leg", 0.5, 0, -1.5, -2).pos("left_leg", 0.5, 0, -1, 1);
		dashTell.rot("jaw", 0, 0, 0, 0).rot("jaw", 0.6, 34, 0, 0).rot("jaw", 0.8, 38, 0, 0);
		dashTell.rot("cloak", 0, -14, 0, 0).rot("cloak", 0.5, 40, 0, 0).rot("cloak", 0.65, 34, 0, 0).rot("cloak", 0.8, 44, 0, 0);
		// The dash: thrown forward flat out, claws first.
		Anim dash = m.anim("dash", 0.4, true);
		dash.base("body", ROT_X, 62).base("body", POS_Y, -4).base("body", POS_Z, -6);
		dash.base("head", ROT_X, -8).base("head", POS_Y, -8).base("head", POS_Z, -9.5);
		for (int side = -1; side <= 1; side += 2) {
			String arm = side < 0 ? "right_arm" : "left_arm";
			dash.base(arm, ROT_X, -110).base(arm, ROT_Y, side * 12).base(arm, POS_Y, -5).base(arm, POS_Z, -6);
		}
		dash.wave("right_leg", ROT_X, 45, 1, 0).wave("left_leg", ROT_X, 45, 1, 0.5).base("right_leg", POS_Y, -1).base("left_leg", POS_Y, -1);
		dash.base("jaw", ROT_X, 30).base("cloak", ROT_X, 80).wave("cloak", ROT_X, 8, 2, 0);
		// The recovery: skidding up out of it, stumbling a step, the skull shaking.
		Anim recover = m.anim("dash_recover", 0.8, false);
		recover.rot("body", 0, 62, 0, 0).rot("body", 0.3, 30, 0, -6).rot("body", 0.8, 22, 0, 0);
		recover.pos("body", 0, 0, -4, -6).pos("body", 0.3, 0, -2, -4.5).pos("body", 0.8, 0, -1, -3.6);
		recover.rot("head", 0, -8, 0, 0).rot("head", 0.3, 16, 12, 10).rot("head", 0.45, 14, -12, -10).rot("head", 0.6, 18, 8, 6).rot("head", 0.8, 0, 0, 0);
		recover.pos("head", 0, 0, -8, -9.5).pos("head", 0.3, 0, -4, -6.5).pos("head", 0.8, 0, -2.4, -5);
		for (int side = -1; side <= 1; side += 2) {
			String arm = side < 0 ? "right_arm" : "left_arm";
			recover.rot(arm, 0, -110, side * 12, 0).rot(arm, 0.3, 20, 0, side * -20).rot(arm, 0.8, -10, 0, side * -6);
			recover.pos(arm, 0, 0, -5, -6).pos(arm, 0.3, 0, -3, -4).pos(arm, 0.8, 0, -1.6, -3.4);
		}
		recover.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 0.3, -20, 0, 6).rot("right_leg", 0.8, 0, 0, 0);
		recover.rot("jaw", 0, 30, 0, 0).rot("jaw", 0.8, 4, 0, 0).rot("cloak", 0, 80, 0, 0).rot("cloak", 0.4, -20, 0, 0).rot("cloak", 0.8, -14, 0, 0);
		if (!exalted) {
			// The ambush's tell: crouched, the skull tipped back to the roof, arms raised to spring.
			Anim ambushTell = m.anim("ambush_tell", 0.8, false);
			ambushTell.rot("body", 0, 22, 0, 0).rot("body", 0.5, 30, 0, 0).pos("body", 0, 0, -1, -3.6).pos("body", 0.5, 0, -4, -3.6);
			ambushTell.rot("head", 0, 0, 0, 0).rot("head", 0.5, -50, 0, 0).rot("head", 0.65, -46, 0, 6).rot("head", 0.8, -52, 0, -4);
			ambushTell.pos("head", 0, 0, -2.4, -5).pos("head", 0.5, 0, -5.5, -5);
			for (int side = -1; side <= 1; side += 2) {
				String arm = side < 0 ? "right_arm" : "left_arm";
				ambushTell.rot(arm, 0, -10, 0, side * -6).rot(arm, 0.5, -150, 0, side * -18).rot(arm, 0.8, -160, 0, side * -14);
				ambushTell.pos(arm, 0, 0, -1.6, -3.4).pos(arm, 0.5, 0, -4.6, -3.4);
			}
			ambushTell.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 0.5, -45, 0, 6).rot("left_leg", 0, 0, 0, 0).rot("left_leg", 0.5, -45, 0, -6);
			ambushTell.pos("right_leg", 0.5, 0, -3.5, -1.5).pos("left_leg", 0.5, 0, -3.5, -1.5);
			ambushTell.rot("jaw", 0.5, 20, 0, 0).rot("cloak", 0, -14, 0, 0).rot("cloak", 0.8, 20, 0, 0);
			// Hanging over you: legs trailing, the skull down at you, cloak streaming up, a slow sway.
			Anim hang = m.anim("hang", 2.0, true);
			hang.base("body", ROT_X, 30).base("body", POS_Z, -3.6).base("head", ROT_X, 45).base("head", POS_Z, -4).base("head", POS_Y, -1);
			hang.base("right_leg", ROT_X, 30).base("left_leg", ROT_X, 18).wave("right_leg", ROT_X, 8, 1, 0).wave("left_leg", ROT_X, 8, 1, 0.5);
			hang.base("cloak", ROT_X, -40).wave("cloak", ROT_X, 10, 2, 0).wave("body", ROT_Z, 4, 1, 0).base("jaw", ROT_X, 22);
			hang.base("right_arm", POS_Z, -3.4).base("left_arm", POS_Z, -3.4);
			// Knocked out of the air: flailing as it falls.
			Anim fall = m.anim("fall", 0.6, true);
			fall.base("right_arm", ROT_X, -150).base("left_arm", ROT_X, -140).wave("right_arm", ROT_Z, 30, 2, 0).wave("left_arm", ROT_Z, -30, 2, 0.3);
			fall.wave("right_leg", ROT_X, 30, 2, 0).wave("left_leg", ROT_X, 30, 2, 0.5).base("cloak", ROT_X, -60).wave("head", ROT_Z, 15, 2, 0);
			fall.base("jaw", ROT_X, 35).base("head", ROT_X, -20);
		}
		return m;
	}

	/**
	 * Son of the Forest: a knight grown of oak, in its iron (then copper) armour. A carved oak face with amber eyes and
	 * a leaf beard, great antlers through its helm hung with moss and tipped with leaves, leaf pauldrons and a collar of
	 * leaves over the armour, a cape of leaves down its back, a tabard. The armour sits over the vanilla biped's shape.
	 */
	static Model sonOfTheForest() {
		Model m = new Model("son_of_the_forest");
		Skin bark = barkSkin(OAK), leaves = cutout(AZALEA, 3, 1), moss = tile(MOSS, 6, 2);
		m.head = m.root("head", 0, 0, 0);
		m.head.box("skull", -4, -8, -4, 8, 8, 8, bark.with(oakFace()));
		m.hat = m.root("hat", 0, 0, 0);
		Bone beard = m.head.child("beard", 0, -2.5f, -5);
		beard.box("leaves", -3.5f, 0, -0.6f, 7, 6, 1, leafy(DARK_LEAF).with((f, x, y, w, h) -> y >= h - 2 && Math.abs(x - w / 2) > (h - 1 - y) * 2 + 1 ? CLEAR : KEEP));
		Bone antlers = m.head.child("antlers", 0, -9, 0);
		for (int side = -1; side <= 1; side += 2) {
			String s = side < 0 ? "right" : "left";
			Bone beam = antlers.child(s + "_antler", side * 3, 0, 0.5f, -10, 0, side * 28);
			beam.box("beam", -0.5f, -7, -0.5f, 1, 7, 1, barkSkin(ANTLER));
			Bone tine = beam.child(s + "_tine", 0, -3, 0, -35, 0, side * -45);
			tine.box("tine", -0.5f, -4, -0.5f, 1, 4, 1, barkSkin(ANTLER));
			Bone fork = beam.child(s + "_fork", 0, -6.6f, 0, 0, 0, side * 22);
			fork.box("beam", -0.5f, -5, -0.5f, 1, 5, 1, barkSkin(ANTLER));
			fork.box("leaves", -1.5f, -7, -1.5f, 3, 3, 3, leaves);
			Bone forkB = beam.child(s + "_fork_b", 0, -6.6f, 0, 10, 0, side * -38);
			forkB.box("tine", -0.5f, -4, -0.5f, 1, 4, 1, barkSkin(ANTLER));
			forkB.box("leaves", -1, -5.5f, -1, 2, 2, 2, leaves);
			Bone hang = beam.child(s + "_moss", 0, -4.5f, 0, 0, 0, side * -28);
			hang.box("strand", -1, 0, 0, 2, 6, 0, mossStrand());
		}
		m.body = m.root("body", 0, 0, 0);
		m.body.box("torso", -4, 0, -2, 8, 12, 4, bark.with(creep(8, 4, moss, 111, 0.8, 3, 1)).with((f, x, y, w, h) -> f >= 2 && y == 9 ? shade(LEATHER, 2 + (f == 3 && x == w / 2 ? 2 : 0)) : KEEP));
		Bone collar = m.body.child("collar", 0, 0, 0);
		collar.box("leaves", -4.5f, -1.5f, -3, 9, 3, 6, 0.8f, leafy(DARK_LEAF).with((f, x, y, w, h) -> f == 1 ? CLEAR : f >= 2 && y == h - 1 && hash01(x, f, 113) < 0.5 ? CLEAR : KEEP));
		Bone cape = m.body.child("cape", 0, -0.5f, 3.6f, 4, 0, 0);
		cape.box("leaves", -4.5f, 0, 0, 9, 19, 0, leafCape());
		Bone tabard = m.body.child("tabard", 0, 9.5f, -3.4f);
		tabard.box("front", -3, 0, 0, 6, 8, 0, leafy(DARK_LEAF).with(vTrim()).with((f, x, y, w, h) -> y == h - 1 && x % 2 == 1 ? CLEAR : KEEP));
		m.rightArm = m.root("right_arm", -5, 2, 0);
		m.rightArm.box("arm", -3, -2, -2, 4, 12, 4, barkSkin(ANTLER).with(keep(spiral(4, 4, leafy(DARK_LEAF), 121, 1.2, 1.4))));
		Bone pauldR = m.rightArm.child("right_pauldron", -1, -2, 0);
		pauldR.box("leaves", -3.5f, -2.5f, -3, 6, 3, 6, 0.6f, pauldron(moss));
		m.leftArm = m.root("left_arm", 5, 2, 0);
		m.leftArm.box("arm", -1, -2, -2, 4, 12, 4, barkSkin(ANTLER).with(keep(spiral(4, 4, leafy(DARK_LEAF), 123, 1.2, 1.4))));
		Bone pauldL = m.leftArm.child("left_pauldron", 1, -2, 0);
		pauldL.box("leaves", -2.5f, -2.5f, -3, 6, 3, 6, 0.6f, pauldron(moss));
		m.rightLeg = m.root("right_leg", -1.9f, 12, 0);
		m.rightLeg.box("leg", -2, 0, -2, 4, 12, 4, bark.with(keep(rise(4, 4, moss, 117, 3))));
		m.leftLeg = m.root("left_leg", 1.9f, 12, 0);
		m.leftLeg.box("leg", -2, 0, -2, 4, 12, 4, bark.with(keep(rise(4, 4, moss, 119, 3))));

		Anim idle = m.anim("idle", 4.0, true);
		// Heavy breathing under the armour; the cape and the antlers' moss stir.
		idle.wave("body", ROT_X, 1.2, 1, 0).wave("body", POS_Y, 0.25, 1, 0.25).wave("head", ROT_X, 2, 1, 0.1);
		idle.wave("cape", ROT_X, 4, 1, 0.3).wave("right_moss", ROT_Z, 6, 1, 0).wave("left_moss", ROT_Z, -6, 1, 0.5);
		idle.wave("tabard", ROT_X, 3, 1, 0.6).wave("beard", ROT_X, 3, 1, 0.2);
		Anim walk = m.anim("walk", 1.0, true);
		// A heavy, rolling stride, shoulders working against the hips, the cape swinging out behind.
		walk.wave("body", ROT_Y, 7, 1, 0).wave("body", ROT_Z, 2.5, 1, 0.25).wave("body", POS_Y, 0.8, 2, 0.25);
		walk.wave("head", ROT_Y, -5, 1, 0).wave("head", POS_Y, 0.8, 2, 0.25).wave("right_arm", POS_Y, 0.8, 2, 0.25).wave("left_arm", POS_Y, 0.8, 2, 0.25);
		walk.base("cape", ROT_X, 14).wave("cape", ROT_X, 10, 2, 0.1).wave("cape", ROT_Z, 4, 1, 0.2).wave("tabard", ROT_X, 14, 1, 0.3);
		walk.wave("right_moss", ROT_Z, 14, 1, 0.2).wave("left_moss", ROT_Z, 14, 1, 0.7).wave("beard", ROT_X, 6, 2, 0);
		// The overhead chop (10 ticks): axe up behind the head, body coiled, then down through it.
		Anim swing = m.anim("swing", 0.5, false);
		swing.rot("right_arm", 0, -20, 0, 0).rot("right_arm", 0.22, -175, 15, 10).rot("right_arm", 0.32, -40, -10, 0).rot("right_arm", 0.5, -25, 0, 0);
		swing.pos("right_arm", 0.22, 0.5, 0, 1.5).pos("right_arm", 0.32, -0.6, 0, -2).pos("right_arm", 0.5, 0, 0, 0);
		swing.rot("body", 0, 0, 0, 0).rot("body", 0.22, -10, 20, 0).rot("body", 0.32, 16, -22, 0).rot("body", 0.5, 4, -6, 0);
		swing.rot("head", 0, 0, 0, 0).rot("head", 0.22, -6, -12, 0).rot("head", 0.32, 10, 14, 0).rot("head", 0.5, 0, 0, 0);
		swing.rot("left_leg", 0, 0, 0, 0).rot("left_leg", 0.3, -22, 0, 0).rot("left_leg", 0.5, -8, 0, 0);
		swing.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 0.3, 16, 0, 0).rot("right_leg", 0.5, 4, 0, 0);
		swing.rot("cape", 0, 0, 0, 0).rot("cape", 0.22, -6, 0, 0).rot("cape", 0.35, 28, 0, 0).rot("cape", 0.5, 10, 0, 0);
		// Switching weapons (10 ticks): reaching back to its belt and round.
		Anim swap = m.anim("swap", 0.5, false);
		swap.rot("right_arm", 0, 0, 0, 0).rot("right_arm", 0.25, 40, 35, 25).rot("right_arm", 0.5, 0, 0, 0);
		swap.rot("head", 0, 0, 0, 0).rot("head", 0.25, 25, 20, 0).rot("head", 0.5, 0, 0, 0);
		swap.rot("body", 0, 0, 0, 0).rot("body", 0.25, 8, 12, 0).rot("body", 0.5, 0, 0, 0);
		// Winding the crossbow (charge ticks): the string hauled back to the shoulder in two heaves.
		Anim charge = m.anim("charge", 1.2, false);
		charge.rot("right_arm", 0, -70, -20, 0).rot("right_arm", 1.2, -75, -20, 0);
		charge.rot("left_arm", 0, -75, 25, 0).rot("left_arm", 0.5, -70, 50, 0).rot("left_arm", 0.6, -75, 30, 0).rot("left_arm", 1.1, -68, 55, 0).rot("left_arm", 1.2, -70, 52, 0);
		charge.pos("left_arm", 0, 0, 0, 0).pos("left_arm", 0.5, 0, 0, 2.4).pos("left_arm", 0.6, 0, 0, 0.5).pos("left_arm", 1.1, 0, 0, 3).pos("left_arm", 1.2, 0, 0, 2.8);
		charge.rot("body", 0, 0, 0, 0).rot("body", 0.5, -4, 8, 0).rot("body", 0.6, 0, 0, 0).rot("body", 1.1, -5, 10, 0);
		// The shedding (shed tell + 16 ticks): it braces, shudders, and the bark armour bursts off it, arms flung out.
		Anim shed = m.anim("shed", 2.0, false);
		shed.rot("right_arm", 0, 0, 0, 0).rot("right_arm", 0.5, 20, 0, 20).rot("right_arm", 0.8, 24, 0, 26).rot("right_arm", 1.0, 16, 0, 18).rot("right_arm", 1.2, -60, 0, 85)
				.rot("right_arm", 1.5, -50, 0, 80).rot("right_arm", 2.0, 0, 0, 0);
		shed.rot("left_arm", 0, 0, 0, 0).rot("left_arm", 0.5, 20, 0, -20).rot("left_arm", 0.8, 16, 0, -26).rot("left_arm", 1.0, 24, 0, -18).rot("left_arm", 1.2, -60, 0, -85)
				.rot("left_arm", 1.5, -50, 0, -80).rot("left_arm", 2.0, 0, 0, 0);
		shed.rot("body", 0, 0, 0, 0).rot("body", 0.5, 18, 0, 0).rot("body", 0.7, 20, 3, 2).rot("body", 0.9, 17, -3, -2).rot("body", 1.0, 20, 0, 0).rot("body", 1.2, -14, 0, 0)
				.rot("body", 1.5, -10, 0, 0).rot("body", 2.0, 0, 0, 0);
		shed.pos("body", 0.5, 0, -1.2, 0).pos("body", 1.0, 0, -1.4, 0).pos("body", 1.2, 0, 0.3, 0).pos("body", 2.0, 0, 0, 0);
		shed.rot("head", 0, 0, 0, 0).rot("head", 0.5, 25, 0, 0).rot("head", 1.0, 28, 0, 0).rot("head", 1.2, -40, 0, 0).rot("head", 1.5, -35, 0, 0).rot("head", 2.0, 0, 0, 0);
		shed.pos("head", 0.5, 0, -1.2, -1).pos("head", 1.0, 0, -1.4, -1).pos("head", 1.2, 0, 0.3, 0.5).pos("head", 2.0, 0, 0, 0);
		shed.pos("right_arm", 0.5, 0, -1.2, -0.5).pos("right_arm", 1.2, 0, 0.3, 0).pos("right_arm", 2.0, 0, 0, 0);
		shed.pos("left_arm", 0.5, 0, -1.2, -0.5).pos("left_arm", 1.2, 0, 0.3, 0).pos("left_arm", 2.0, 0, 0, 0);
		shed.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 0.5, -20, 0, 8).rot("right_leg", 1.2, 0, 0, 10).rot("right_leg", 2.0, 0, 0, 0);
		shed.rot("left_leg", 0, 0, 0, 0).rot("left_leg", 0.5, 10, 0, -8).rot("left_leg", 1.2, 0, 0, -10).rot("left_leg", 2.0, 0, 0, 0);
		shed.rot("cape", 0, 0, 0, 0).rot("cape", 1.2, 50, 0, 0).rot("cape", 2.0, 0, 0, 0).rot("antlers", 0.6, 0, 0, 4).rot("antlers", 0.8, 0, 0, -4).rot("antlers", 1.0, 0, 0, 0);
		// The rush's tell: crouched behind the shield, coiled, a foot pawing back.
		Anim rushTell = m.anim("rush_tell", 1.2, false);
		rushTell.rot("left_arm", 0, 0, 0, 0).rot("left_arm", 0.4, -78, 32, 0).rot("left_arm", 1.2, -80, 34, 0);
		rushTell.rot("right_arm", 0, 0, 0, 0).rot("right_arm", 0.4, 35, 0, 10).rot("right_arm", 1.2, 38, 0, 12);
		rushTell.rot("body", 0, 0, 0, 0).rot("body", 0.4, 22, 0, 0).rot("body", 1.2, 24, 0, 0);
		rushTell.pos("body", 0.4, 0, -1.6, -1).pos("head", 0.4, 0, -1.8, -2.5).pos("right_arm", 0.4, 0, -1.6, -1.5).pos("left_arm", 0.4, 0, -1.6, -1.5);
		rushTell.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 0.4, 30, 0, 0).rot("right_leg", 0.6, 45, 0, 0).rot("right_leg", 0.8, 25, 0, 0).rot("right_leg", 1.0, 45, 0, 0)
				.rot("right_leg", 1.2, 30, 0, 0);
		rushTell.rot("left_leg", 0, 0, 0, 0).rot("left_leg", 0.4, -32, 0, 0).rot("left_leg", 1.2, -34, 0, 0).pos("left_leg", 0.4, 0, -1, 0);
		rushTell.rot("cape", 0, 0, 0, 0).rot("cape", 0.4, 25, 0, 0).rot("head", 0.4, -20, 0, 0).rot("head", 1.2, -22, 0, 0);
		// The rush: leaning into the shield, legs pounding.
		Anim rush = m.anim("rush", 0.4, true);
		rush.base("left_arm", ROT_X, -85).base("left_arm", ROT_Y, 36).base("right_arm", ROT_X, 30).base("right_arm", ROT_Z, 12);
		rush.base("body", ROT_X, 32).base("body", POS_Y, -2).base("body", POS_Z, -1.5).base("head", POS_Y, -2.4).base("head", POS_Z, -4).base("head", ROT_X, -24);
		rush.base("right_arm", POS_Y, -2).base("left_arm", POS_Y, -2).base("right_arm", POS_Z, -2.5).base("left_arm", POS_Z, -2.5);
		rush.wave("right_leg", ROT_X, 55, 1, 0).wave("left_leg", ROT_X, 55, 1, 0.5).base("cape", ROT_X, 60).wave("cape", ROT_X, 10, 2, 0);
		// Stunned after a miss: swaying on its feet, head hanging, arms slack.
		Anim stunned = m.anim("stunned", 2.0, true);
		stunned.base("head", ROT_X, 32).wave("head", ROT_Z, 10, 1, 0).base("body", ROT_X, 16).wave("body", ROT_Z, 4, 1, 0.1).base("body", POS_Y, -1.4);
		stunned.base("head", POS_Y, -1.4).base("head", POS_Z, -1.5).base("right_arm", POS_Y, -1.4).base("left_arm", POS_Y, -1.4);
		stunned.base("right_arm", ROT_X, 12).base("left_arm", ROT_X, 8).base("right_arm", ROT_Z, 10).base("left_arm", ROT_Z, -10).wave("right_arm", ROT_X, 4, 1, 0.3).wave("left_arm", ROT_X, 4, 1, 0.7);
		stunned.base("right_leg", ROT_Z, 6).base("left_leg", ROT_Z, -6).wave("right_moss", ROT_Z, 10, 1, 0).wave("left_moss", ROT_Z, 10, 1, 0.4);
		return m;
	}

	/**
	 * Ancient Disciple: the evoker's shape (tall illager head, long robe) in ancient ivory robes with gold trim and a
	 * teal stole, hooded, a porcelain mask over its face (the nose part of it) with glowing teal eyes and a glyph on the
	 * brow, prayer beads with a tablet, a gold halo.
	 */
	static Model ancientDisciple() {
		Model m = new Model("ancient_disciple");
		Skin robe = robe();
		m.head = m.root("head", 0, 0, 0);
		m.head.box("skull", -4, -10, -4, 8, 10, 8, flesh(PORCELAIN).with(mask()));
		Bone nose = m.head.child("nose", 0, -2, 0);
		nose.box("nose", -1, -1, -6, 2, 4, 2, flesh(PORCELAIN).with((f, x, y, w, h) -> f == 3 && y == h - 1 ? PORCELAIN[1] : KEEP));
		m.hat = m.root("hat", 0, 0, 0);
		m.hat.box("hood", -4, -10, -4, 8, 12, 8, 0.45f, hood());
		Bone halo = m.head.child("halo", 0, -7, 5.5f);
		double radius = 6.2;
		int n = 0;
		for (int y = -7; y <= 6; y++) {
			int runStart = Integer.MIN_VALUE;
			for (int x = -7; x <= 7; x++) {
				double d = Math.hypot(x + 0.5, y + 0.5);
				boolean on = x < 7 && Math.abs(d - radius) < 0.5;
				if (on && runStart == Integer.MIN_VALUE) {
					runStart = x;
				} else if (!on && runStart != Integer.MIN_VALUE) {
					halo.box("ring_" + n++, runStart, y, 0, x - runStart, 1, 1, glowMetal(GOLD));
					runStart = Integer.MIN_VALUE;
				}
			}
		}
		m.body = m.root("body", 0, 0, 0);
		m.body.box("torso", -4, 0, -3, 8, 12, 6, robe);
		Bone skirt = m.body.child("robe", 0, 0, 0);
		skirt.box("robe", -4, 0, -3, 8, 20, 6, 0.5f, robe.with(hem()));
		Bone beads = m.body.child("beads", 0, 0.5f, -3.65f);
		beads.box("string", -3.5f, 0, 0, 7, 8, 0, prayerBeads());
		Bone stole = m.body.child("stole", 0, 0, 0);
		stole.box("stole", -4, -0.5f, -3, 8, 2, 6, 0.75f, cloth(SASH).with((f, x, y, w, h) -> f == 1 ? CLEAR : y == h - 1 ? GOLD[3] : KEEP));
		m.rightArm = m.root("right_arm", -5, 2, 0);
		m.rightArm.box("arm", -3, -2, -2, 4, 12, 4, sleeve());
		m.leftArm = m.root("left_arm", 5, 2, 0);
		m.leftArm.box("arm", -1, -2, -2, 4, 12, 4, sleeve());
		m.rightLeg = m.root("right_leg", -2, 12, 0);
		m.rightLeg.box("leg", -2, 0, -2, 4, 12, 4, cloth(ROBE).with((f, x, y, w, h) -> y >= h - 2 ? (y == h - 1 ? LEATHER[2] : GOLD[2]) : KEEP));
		m.leftLeg = m.root("left_leg", 2, 12, 0);
		m.leftLeg.box("leg", -2, 0, -2, 4, 12, 4, cloth(ROBE).with((f, x, y, w, h) -> y >= h - 2 ? (y == h - 1 ? LEATHER[2] : GOLD[2]) : KEEP));

		Anim idle = m.anim("idle", 5.0, true);
		// Serene: a slow breath, the head bowed a little, the robe and beads barely moving.
		idle.base("head", ROT_X, 8).wave("head", ROT_X, 2, 1, 0).wave("body", POS_Y, 0.2, 1, 0.25).wave("robe", ROT_X, 1.5, 1, 0.3);
		idle.wave("beads", ROT_X, 3, 1, 0.5).wave("left_arm", ROT_Z, -3, 1, 0).base("left_arm", ROT_X, -8);
		Anim walk = m.anim("walk", 1.0, true);
		// A measured glide: the robe swaying, the steps hidden, the body barely bobbing.
		walk.wave("robe", ROT_X, 6, 1, 0).wave("robe", ROT_Z, 3, 1, 0.25).wave("body", POS_Y, 0.25, 2, 0.25).wave("body", ROT_Y, 3, 1, 0);
		walk.wave("beads", ROT_X, 8, 2, 0.1).wave("head", POS_Y, 0.25, 2, 0.25).wave("right_arm", POS_Y, 0.25, 2, 0.25).wave("left_arm", POS_Y, 0.25, 2, 0.25);
		// A parry (8 ticks): the blade swept across the body and back.
		Anim parry = m.anim("parry", 0.4, false);
		parry.rot("right_arm", 0, -20, 0, 0).rot("right_arm", 0.15, -80, -50, 0).rot("right_arm", 0.25, -78, -46, 0).rot("right_arm", 0.4, -20, 0, 0);
		parry.rot("body", 0, 0, 0, 0).rot("body", 0.15, 0, -16, 0).rot("body", 0.4, 0, 0, 0);
		parry.rot("left_arm", 0, 0, 0, 0).rot("left_arm", 0.15, -30, 0, -20).rot("left_arm", 0.4, 0, 0, 0);
		// Ascending (20 ticks): rising with the arms opening, feet together, head lifting.
		Anim ascend = m.anim("ascend", 1.0, false);
		ascend.rot("right_arm", 0, 0, 0, 0).rot("right_arm", 1.0, -8, 0, 62).rot("left_arm", 0, 0, 0, 0).rot("left_arm", 1.0, -8, 0, -62);
		ascend.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 1.0, 10, 0, 3).rot("left_leg", 0, 0, 0, 0).rot("left_leg", 1.0, 10, 0, -3);
		ascend.rot("head", 0, 0, 0, 0).rot("head", 1.0, -10, 0, 0).rot("robe", 0, 0, 0, 0).rot("robe", 1.0, 10, 0, 0);
		// The glyph's tell (30 ticks): both arms raised high, trembling, the head thrown back.
		Anim glyphTell = m.anim("glyph_tell", 1.5, false);
		glyphTell.rot("right_arm", 0, -8, 0, 62).rot("right_arm", 0.6, -168, 0, 16).rot("right_arm", 0.8, -164, 0, 20).rot("right_arm", 1.0, -170, 0, 14)
				.rot("right_arm", 1.2, -165, 0, 19).rot("right_arm", 1.5, -172, 0, 12);
		glyphTell.rot("left_arm", 0, -8, 0, -62).rot("left_arm", 0.6, -168, 0, -16).rot("left_arm", 0.8, -172, 0, -12).rot("left_arm", 1.0, -165, 0, -20)
				.rot("left_arm", 1.2, -170, 0, -14).rot("left_arm", 1.5, -172, 0, -12);
		glyphTell.rot("head", 0, -10, 0, 0).rot("head", 0.6, -30, 0, 0).rot("head", 1.5, -36, 0, 0);
		glyphTell.rot("body", 0, 0, 0, 0).rot("body", 0.6, -8, 0, 0).rot("body", 1.5, -10, 0, 0);
		glyphTell.rot("robe", 0, 10, 0, 0).rot("robe", 1.5, 16, 0, 0).rot("right_leg", 0, 10, 0, 3).rot("left_leg", 0, 10, 0, -3);
		// The strike (12 ticks): the arms brought down hard, the body folding over them.
		Anim strike = m.anim("strike", 0.6, false);
		strike.rot("right_arm", 0, -172, 0, 12).rot("right_arm", 0.12, -30, 0, 8).rot("right_arm", 0.6, -40, 0, 10);
		strike.rot("left_arm", 0, -172, 0, -12).rot("left_arm", 0.12, -30, 0, -8).rot("left_arm", 0.6, -40, 0, -10);
		strike.rot("body", 0, -10, 0, 0).rot("body", 0.12, 24, 0, 0).rot("body", 0.6, 18, 0, 0);
		strike.rot("head", 0, -36, 0, 0).rot("head", 0.12, 30, 0, 0).rot("head", 0.6, 25, 0, 0).rot("robe", 0, 16, 0, 0).rot("robe", 0.12, -10, 0, 0);
		// Drained: slumped on its knees, breathing hard.
		Anim drained = m.anim("drained", 2.0, true);
		drained.base("body", ROT_X, 26).base("body", POS_Y, -6).base("head", POS_Y, -6).base("head", POS_Z, -2).base("head", ROT_X, 38);
		drained.base("right_arm", POS_Y, -6).base("left_arm", POS_Y, -6).base("right_arm", POS_Z, -2).base("left_arm", POS_Z, -2);
		drained.base("right_arm", ROT_X, 14).base("left_arm", ROT_X, 10).base("right_arm", ROT_Z, 12).base("left_arm", ROT_Z, -12);
		drained.base("right_leg", ROT_X, -86).base("left_leg", ROT_X, -86).base("right_leg", POS_Y, -6).base("left_leg", POS_Y, -6).base("right_leg", POS_Z, -3).base("left_leg", POS_Z, -3);
		drained.base("robe", ROT_X, -18).wave("body", ROT_X, 4, 2, 0).wave("head", ROT_X, 4, 2, 0.1).wave("body", POS_Y, 0.3, 2, 0.25);
		// Gathering itself again: rising off its knees, arms opening.
		Anim recharge = m.anim("recharge", 1.0, false);
		recharge.rot("body", 0, 26, 0, 0).rot("body", 1.0, 0, 0, 0).pos("body", 0, 0, -6, 0).pos("body", 1.0, 0, 0, 0);
		recharge.rot("head", 0, 38, 0, 0).rot("head", 1.0, -15, 0, 0).pos("head", 0, 0, -6, -2).pos("head", 1.0, 0, 0, 0);
		recharge.rot("right_arm", 0, 14, 0, 12).rot("right_arm", 1.0, -10, 0, 55).pos("right_arm", 0, 0, -6, -2).pos("right_arm", 1.0, 0, 0, 0);
		recharge.rot("left_arm", 0, 10, 0, -12).rot("left_arm", 1.0, -10, 0, -55).pos("left_arm", 0, 0, -6, -2).pos("left_arm", 1.0, 0, 0, 0);
		recharge.rot("right_leg", 0, -86, 0, 0).rot("right_leg", 1.0, 10, 0, 3).pos("right_leg", 0, 0, -6, -3).pos("right_leg", 1.0, 0, 0, 0);
		recharge.rot("left_leg", 0, -86, 0, 0).rot("left_leg", 1.0, 10, 0, -3).pos("left_leg", 0, 0, -6, -3).pos("left_leg", 1.0, 0, 0, 0);
		recharge.rot("robe", 0, -18, 0, 0).rot("robe", 1.0, 10, 0, 0);
		return m;
	}

	/**
	 * Piglin Commander: the vanilla piglin brute made bigger and meaner. A horned blackstone war helm rimmed in gold,
	 * an underbite of big tusks and scars, a gold-trimmed blackstone breastplate, the slanted spiked pauldron on its
	 * left shoulder (its drop) and a fur-and-bone one on its right, heavy gold bracers, a leather war skirt. It's drawn
	 * a size up and stands hunched (the stance animation), its arms out wide.
	 */
	static Model piglinCommander() throws Exception {
		BufferedImage b = vanilla("entity/piglin/piglin_brute");
		Model m = new Model("piglin_commander");
		m.head = m.root("head", 0, 0, 0);
		m.head.box("skull", -5, -8, -4, 10, 8, 8, sample(b, 0, 0, 10, 8, 8).with(scars()));
		Bone snout = m.head.child("snout", 0, 0, 0);
		snout.box("nose", -2, -4, -5, 4, 4, 1, sample(b, 31, 1, 4, 4, 1));
		Bone jaw = m.head.child("jaw", 0, -1, -4);
		jaw.box("jaw", -3.5f, 0, -1.6f, 7, 2, 2, flesh(new int[] {0xA8645A, 0xBE786C, 0xD08A7C, 0xDC9A8A, 0xE8AC9A}).with((f, x, y, w, h) -> f == 0 ? 0x3A1A14 : KEEP));
		Bone tuskR = jaw.child("right_tusk", -3, 0.5f, -1, 0, 0, 14);
		tuskR.box("tusk", -0.5f, -2.5f, -0.5f, 1, 3, 1, tusk());
		Bone tuskL = jaw.child("left_tusk", 3, 0.5f, -1, 0, 0, -14);
		tuskL.box("tusk", -0.5f, -2.5f, -0.5f, 1, 3, 1, tusk());
		Bone earL = m.head.child("left_ear", 4.5f, -6, 0, 0, 0, -30);
		earL.box("ear", 0, 0, -2, 1, 5, 4, sample(b, 51, 6, 1, 5, 4));
		Bone earR = m.head.child("right_ear", -4.5f, -6, 0, 0, 0, 30);
		earR.box("ear", -1, 0, -2, 1, 5, 4, sample(b, 39, 6, 1, 5, 4));
		Bone helm = m.head.child("helm", 0, 0, 0);
		helm.box("cap", -5.5f, -9, -4.5f, 11, 3, 9, metal(BLACKSTONE).sides((f, x, y, w, h) -> y == h - 1 ? shade(GOLD, 2 + (x % 2)) : KEEP)
				.top((x, y, w, h) -> x == w / 2 ? shade(GOLD, 3) : KEEP));
		helm.box("nasal", -0.5f, -6, -4.9f, 1, 2, 1, metal(GOLD));
		for (int side = -1; side <= 1; side += 2) {
			String s = side < 0 ? "right" : "left";
			Bone horn = helm.child(s + "_horn", side * 5, -7.5f, 0, -10, 0, side * 70);
			horn.box("base", -1, -3, -1, 2, 3, 2, bone(IVORY));
			Bone tip = horn.child(s + "_horn_tip", 0, -2.8f, 0, 0, 0, side * -50);
			tip.box("tip", -0.5f, -3, -0.5f, 1, 3, 1, bone(IVORY));
		}
		m.hat = m.root("hat", 0, 0, 0);
		m.body = m.root("body", 0, 0, 0);
		m.body.box("torso", -4, 0, -2, 8, 12, 4, sample(b, 16, 16, 8, 12, 4));
		m.body.box("jacket", -4, 0, -2, 8, 12, 4, 0.5f, sample(b, 16, 32, 8, 12, 4));
		Bone plate = m.body.child("breastplate", 0, 0, 0);
		plate.box("plate", -4.5f, 0.5f, -3.2f, 9, 6, 1, metal(BLACKSTONE).with(rimGold()));
		plate.box("back", -4.5f, 0.5f, 2.2f, 9, 5, 1, metal(BLACKSTONE).with(rimGold()));
		Bone chain = m.body.child("chain", 0, 0, 0);
		chain.box("links", -4, 0, -3.35f, 8, 7, 0, goldChain());
		Bone skirt = m.body.child("war_skirt", 0, 10, 0);
		skirt.box("front", -3.5f, 0, -2.9f, 7, 6, 0, cloth(LEATHER).with(studs()).with(raggedEnd()));
		skirt.box("back", -3.5f, 0, 2.9f, 7, 5, 0, cloth(LEATHER).with(studs()).with(raggedEnd()));
		m.rightArm = m.root("right_arm", -5, 2, 0);
		m.rightArm.box("arm", -3, -2, -2, 4, 12, 4, sample(b, 40, 16, 4, 12, 4));
		m.rightArm.box("sleeve", -3, -2, -2, 4, 12, 4, 0.5f, sample(b, 40, 32, 4, 12, 4));
		m.rightArm.box("bracer", -3, 5, -2, 4, 4, 4, 0.75f, metal(GOLD).sides((f, x, y, w, h) -> y == 1 || y == 2 ? shade(BLACKSTONE, 2 + x % 2) : KEEP));
		Bone furR = m.rightArm.child("right_pauldron", -1, -2, 0);
		furR.box("fur", -3.5f, -2, -3, 6, 3, 6, 0.4f, fur());
		for (int i = 0; i < 2; i++) {
			Bone spike = furR.child("right_bone_" + i, -2 + i * 2.5f, -2.3f, -0.5f + i, 0, 0, 20 - i * 25);
			spike.box("bone", -0.5f, -3, -0.5f, 1, 3, 1, bone(IVORY));
		}
		m.leftArm = m.root("left_arm", 5, 2, 0);
		m.leftArm.box("arm", -1, -2, -2, 4, 12, 4, sample(b, 32, 48, 4, 12, 4));
		m.leftArm.box("sleeve", -1, -2, -2, 4, 12, 4, 0.5f, sample(b, 48, 48, 4, 12, 4));
		m.leftArm.box("bracer", -1, 5, -2, 4, 4, 4, 0.75f, metal(GOLD).sides((f, x, y, w, h) -> y == 1 || y == 2 ? shade(BLACKSTONE, 2 + x % 2) : KEEP));
		// The slanted shoulder plate: blackstone rimmed in gold, three spikes (its drop).
		Bone pauldron = m.leftArm.child("pauldron", 1, -2.5f, 0, 0, 0, 22.5f);
		pauldron.box("plate", -3, -2, -3.5f, 7, 2, 7, metal(BLACKSTONE).top((x, y, w, h) -> x == 0 || y == 0 || x == w - 1 || y == h - 1 ? shade(GOLD, 3) : KEEP)
				.sides((f, x, y, w, h) -> shade(GOLD, 2 + (y == 0 ? 1 : 0))));
		pauldron.box("lower", -2, 0, -3, 6, 2, 6, metal(BLACKSTONE).sides((f, x, y, w, h) -> y == h - 1 ? shade(GOLD, 2) : KEEP));
		for (int s = 0; s < 3; s++) {
			Bone spike = pauldron.child("spike_" + s, 1, -1.9f, -2.2f + s * 2.2f, 0, 0, 0);
			spike.box("point", -0.5f, -3 - (s == 1 ? 1 : 0), -0.5f, 1, 3 + (s == 1 ? 1 : 0), 1, metal(GOLD));
		}
		m.rightLeg = m.root("right_leg", -2, 12, 0);
		m.rightLeg.box("leg", -2, 0, -2, 4, 12, 4, sample(b, 0, 16, 4, 12, 4));
		m.rightLeg.box("pants", -2, 0, -2, 4, 12, 4, 0.25f, sample(b, 0, 32, 4, 12, 4));
		m.leftLeg = m.root("left_leg", 2, 12, 0);
		m.leftLeg.box("leg", -2, 0, -2, 4, 12, 4, sample(b, 16, 48, 4, 12, 4));
		m.leftLeg.box("pants", -2, 0, -2, 4, 12, 4, 0.25f, sample(b, 0, 48, 4, 12, 4));

		// Always on: hunched and heavy, head sunk forward between the shoulders, arms wide.
		Anim stance = m.anim("stance", 1.0, true);
		stance.base("body", ROT_X, 12).base("body", POS_Z, -2.2).base("body", POS_Y, -0.6);
		stance.base("head", POS_Z, -3.4).base("head", POS_Y, -1.6);
		stance.base("right_arm", POS_X, -1.2).base("left_arm", POS_X, 1.2).base("right_arm", POS_Z, -2.2).base("left_arm", POS_Z, -2.2);
		stance.base("right_arm", POS_Y, -1).base("left_arm", POS_Y, -1).base("right_arm", ROT_Z, 8).base("left_arm", ROT_Z, -8);
		Anim idle = m.anim("idle", 3.0, true);
		// Big slow breaths that lift the shoulders; ears twitching; a snort now and then.
		idle.wave("body", ROT_X, 2.5, 1, 0).wave("right_arm", POS_Y, 0.4, 1, 0.25).wave("left_arm", POS_Y, 0.4, 1, 0.25).wave("head", POS_Y, 0.3, 1, 0.25);
		idle.wave("right_arm", ROT_Z, 3, 1, 0).wave("left_arm", ROT_Z, -3, 1, 0);
		idle.step("left_ear", ROT_Z, new double[][] {{0, 0}, {1.1, -14}, {1.25, 0}, {2.3, -10}, {2.4, 0}, {3.0, 0}});
		idle.step("right_ear", ROT_Z, new double[][] {{0, 0}, {0.6, 12}, {0.75, 0}, {3.0, 0}});
		idle.rot("head", 0, 0, 0, 0).rot("head", 1.9, 0, 0, 0).rot("head", 2.0, -10, 0, 0).rot("head", 2.15, 4, 0, 0).rot("head", 2.4, 0, 0, 0).rot("head", 3.0, 0, 0, 0);
		Anim walk = m.anim("walk", 1.1, true);
		// A lumbering swagger: shoulders rolling against the hips, a heavy drop onto each foot.
		walk.wave("body", ROT_Y, 9, 1, 0).wave("body", ROT_Z, 4, 1, 0.25).wave("body", POS_Y, 1.0, 2, 0.25);
		walk.wave("head", ROT_Y, -6, 1, 0).wave("head", POS_Y, 1.0, 2, 0.25).wave("head", ROT_Z, -3, 1, 0.25);
		walk.wave("right_arm", POS_Z, 1.4, 1, 0.5).wave("left_arm", POS_Z, 1.4, 1, 0).wave("right_arm", POS_Y, 1.0, 2, 0.25).wave("left_arm", POS_Y, 1.0, 2, 0.25);
		walk.wave("left_ear", ROT_Z, -14, 2, 0).wave("right_ear", ROT_Z, 14, 2, 0).wave("war_skirt", ROT_X, 10, 1, 0.2);
		// The rally (its tell): a war cry, chest out and head back, fists up and out.
		Anim rally = m.anim("rally", 1.2, false);
		rally.rot("body", 0, 12, 0, 0).rot("body", 0.4, -10, 0, 0).rot("body", 1.2, -12, 0, 0);
		rally.pos("body", 0, 0, -0.6, -2.2).pos("body", 0.4, 0, 0, 0).pos("body", 1.2, 0, 0, 0);
		rally.rot("head", 0, 0, 0, 0).rot("head", 0.4, -42, 0, 0).rot("head", 0.6, -40, 4, 0).rot("head", 0.8, -44, -4, 0).rot("head", 1.0, -40, 3, 0).rot("head", 1.2, -42, 0, 0);
		rally.pos("head", 0, 0, -1.6, -3.4).pos("head", 0.4, 0, 0.5, 0).pos("head", 1.2, 0, 0.5, 0);
		rally.rot("jaw", 0, 0, 0, 0).rot("jaw", 0.4, 34, 0, 0).rot("jaw", 1.2, 30, 0, 0);
		for (int side = -1; side <= 1; side += 2) {
			String arm = side < 0 ? "right_arm" : "left_arm";
			rally.rot(arm, 0, 0, 0, side * -8).rot(arm, 0.4, -100, 0, side * -45).rot(arm, 0.6, -108, 0, side * -48).rot(arm, 0.8, -98, 0, side * -44).rot(arm, 1.2, -104, 0, side * -46);
			rally.pos(arm, 0, side * 1.2, -1, -2.2).pos(arm, 0.4, side * 1.2, 0, 0.5).pos(arm, 1.2, side * 1.2, 0, 0.5);
		}
		rally.rot("left_ear", 0.4, 0, 0, -30).rot("right_ear", 0.4, 0, 0, 30);
		// The overhead smash (10 ticks): axe high behind its head, then down with its whole weight.
		Anim swing = m.anim("swing", 0.5, false);
		swing.rot("right_arm", 0, -20, 0, 8).rot("right_arm", 0.22, -185, 10, 14).rot("right_arm", 0.32, -35, -12, 0).rot("right_arm", 0.5, -20, 0, 8);
		swing.pos("right_arm", 0, -1.2, -1, -2.2).pos("right_arm", 0.22, -1, 0.5, 0).pos("right_arm", 0.32, -1.2, -2.5, -4).pos("right_arm", 0.5, -1.2, -1, -2.2);
		swing.rot("left_arm", 0, 0, 0, -8).rot("left_arm", 0.22, -150, -10, -10).rot("left_arm", 0.32, -30, 12, 0).rot("left_arm", 0.5, 0, 0, -8);
		swing.pos("left_arm", 0, 1.2, -1, -2.2).pos("left_arm", 0.22, 1, 0.5, 0).pos("left_arm", 0.32, 1.2, -2.5, -4).pos("left_arm", 0.5, 1.2, -1, -2.2);
		swing.rot("body", 0, 12, 0, 0).rot("body", 0.22, -12, 0, 0).rot("body", 0.32, 32, 0, 0).rot("body", 0.5, 12, 0, 0);
		swing.pos("body", 0, 0, -0.6, -2.2).pos("body", 0.22, 0, 0.3, 0).pos("body", 0.32, 0, -2.5, -4).pos("body", 0.5, 0, -0.6, -2.2);
		swing.rot("head", 0, 0, 0, 0).rot("head", 0.22, -12, 0, 0).rot("head", 0.32, 14, 0, 0).rot("head", 0.5, 0, 0, 0);
		swing.pos("head", 0, 0, -1.6, -3.4).pos("head", 0.22, 0, 0, -1).pos("head", 0.32, 0, -3, -5.5).pos("head", 0.5, 0, -1.6, -3.4);
		swing.rot("right_leg", 0, 0, 0, 0).rot("right_leg", 0.32, 18, 0, 0).rot("right_leg", 0.5, 0, 0, 0);
		swing.rot("left_leg", 0, 0, 0, 0).rot("left_leg", 0.32, -24, 0, 0).rot("left_leg", 0.5, 0, 0, 0);
		Anim swap = m.anim("swap", 0.5, false);
		swap.rot("right_arm", 0, -20, 0, 8).rot("right_arm", 0.25, 40, 35, 25).rot("right_arm", 0.5, -20, 0, 8);
		swap.pos("right_arm", 0, -1.2, -1, -2.2).pos("right_arm", 0.5, -1.2, -1, -2.2);
		swap.rot("head", 0, 0, 0, 0).rot("head", 0.25, 25, 20, 0).rot("head", 0.5, 0, 0, 0);
		return m;
	}

	static Model wardShield(boolean marked) {
		Model m = new Model(marked ? "ward_shield_marked" : "ward_shield");
		Bone tablet = m.root("tablet", 0, 18, 0);
		int glyph = marked ? 0xFFD45A : TEAL;
		tablet.box("slab", -4, -6, -0.5f, 8, 12, 1, barkSkin(LIVING_BARK).front((x, y, w, h) -> wardGlyph(x, y, w, h, glyph, marked))
				.back((x, y, w, h) -> wardGlyph(x, y, w, h, glyph, marked)));
		tablet.box("cap", -3, -7, -1, 6, 1, 2, barkSkin(LIVING_BARK));
		tablet.box("foot", -3, 6, -1, 6, 1, 2, barkSkin(LIVING_BARK));
		Bone frame = tablet.child("frame", 0, 0, 0);
		frame.box("left", 4.2f, -5, -0.5f, 1, 10, 1, marked ? flesh(DARK_LEAF) : barkSkin(LIVING_BARK));
		frame.box("right", -5.2f, -5, -0.5f, 1, 10, 1, marked ? flesh(DARK_LEAF) : barkSkin(LIVING_BARK));
		return m;
	}

	static int wardGlyph(int x, int y, int w, int h, int glyph, boolean marked) {
		int cx = w / 2, cy = h / 2;
		double dx = x + 0.5 - cx, dy = y + 0.5 - cy;
		double r = Math.sqrt(dx * dx + dy * dy);
		if (Math.abs(r - 3.0) < 0.6 || (Math.abs(dx) < 0.6 && Math.abs(dy) < 4.5) || (Math.abs(dy) < 0.6 && Math.abs(dx) < 2.5)) {
			return glyph | GLOW;
		}
		if (marked && (x == 0 || x == w - 1 || y == 0 || y == h - 1)) {
			return shade(DARK_LEAF, 2 + (x + y) % 2);
		}
		return KEEP;
	}

	// =============================================================================================
	// Painting
	// =============================================================================================

	/** Paints one pixel of a face (0 top, 1 bottom, 2 right side, 3 front, 4 left side, 5 back), w × h. */
	interface Skin {
		int colour(int face, int x, int y, int w, int h);

		/** {@code over} where it paints (anything but KEEP), this underneath. */
		default Skin with(Skin over) {
			Skin under = this;
			return (f, x, y, w, h) -> {
				int c = over.colour(f, x, y, w, h);
				return c == KEEP ? under.colour(f, x, y, w, h) : c;
			};
		}

		default Skin on(java.util.function.IntPredicate faces, Skin over) {
			Skin under = this;
			return (f, x, y, w, h) -> {
				int c = faces.test(f) ? over.colour(f, x, y, w, h) : KEEP;
				return c == KEEP ? under.colour(f, x, y, w, h) : c;
			};
		}

		default Skin front(Flat over) {
			return on(f -> f == 3, (f, x, y, w, h) -> over.colour(x, y, w, h));
		}

		default Skin back(Flat over) {
			return on(f -> f == 5, (f, x, y, w, h) -> over.colour(x, y, w, h));
		}

		default Skin top(Flat over) {
			return on(f -> f == 0, (f, x, y, w, h) -> over.colour(x, y, w, h));
		}

		default Skin sides(Skin over) {
			return on(f -> f >= 2, over);
		}
	}

	interface Flat {
		int colour(int x, int y, int w, int h);
	}

	/** A deterministic -1, 0 or 1 for a pixel (mostly 0). */
	static int noise(int x, int y, int salt) {
		double r = hash01(x, y, salt);
		return r < 0.2 ? -1 : r > 0.8 ? 1 : 0;
	}

	static double hash01(int x, int y, int seed) {
		int h = x * 374761393 + y * 668265263 + seed * 1442695041;
		h = (h ^ (h >>> 13)) * 1274126177;
		h ^= h >>> 16;
		return (h & 0x7fffffff) / (double) 0x7fffffff;
	}

	/** Smooth value noise, 0 to 1. */
	static double vnoise(double x, double y, int seed) {
		int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
		double fx = x - xi, fy = y - yi;
		double sx = fx * fx * (3 - 2 * fx), sy = fy * fy * (3 - 2 * fy);
		double a = hash01(xi, yi, seed), b = hash01(xi + 1, yi, seed), c = hash01(xi, yi + 1, seed), d = hash01(xi + 1, yi + 1, seed);
		return (a + (b - a) * sx) * (1 - sy) + (c + (d - c) * sx) * sy;
	}

	/** Patchy noise a few pixels across: soft blobs with stepped edges. */
	static double patch(double x, double y, int seed) {
		return 0.65 * vnoise(x / 2.6, y / 2.6, seed) + 0.35 * vnoise(x / 1.3, y / 1.3, seed + 17);
	}

	static int shade(int[] pal, int level) {
		return pal[Math.max(0, Math.min(pal.length - 1, level))];
	}

	/** Where a side pixel sits round a box W wide and D deep (the four sides read as one strip, in box-UV order). */
	static int around(int f, int x, int W, int D) {
		return switch (f) {
			case 2 -> x;
			case 3 -> D + x;
			case 4 -> D + W + x;
			case 5 -> 2 * D + W + x;
			default -> x;
		};
	}

	/** Lit from the upper left: the top face brightest, the bottom darkest, a lit top row on the sides. */
	static int light(int face, int y) {
		return face == 0 ? 1 : face == 1 ? -1 : y == 0 ? 1 : 0;
	}

	static int code(int argb) {
		return (argb >>> 24) < 128 ? CLEAR : argb & 0xFFFFFF;
	}

	/** A box painted from a vanilla texture: the box (W × H × D) whose box UV starts at (u, v) there. */
	static Skin sample(BufferedImage img, int u, int v, int W, int H, int D) {
		return (f, x, y, w, h) -> {
			int[][] rects = {{u + D, v}, {u + D + W, v}, {u, v + D}, {u + D, v + D}, {u + D + W, v + D}, {u + D + W + D, v + D}};
			int px = rects[f][0] + x, py = rects[f][1] + y;
			if (px < 0 || py < 0 || px >= img.getWidth() || py >= img.getHeight()) {
				return CLEAR;
			}
			return code(img.getRGB(px, py));
		};
	}

	/** A block texture tiled over every face (each face starting somewhere else on it). Only its first 16 × 16 frame. */
	static Skin tile(BufferedImage img, int ox, int oy) {
		int size = Math.min(16, img.getWidth());
		return (f, x, y, w, h) -> {
			int c = img.getRGB(Math.floorMod(x + ox + f * 5, size), Math.floorMod(y + oy + f * 7, size));
			return (c >>> 24) < 128 ? img.getRGB(Math.floorMod(x + ox + f * 5 + 3, size), Math.floorMod(y + oy + f * 7 + 5, size)) & 0xFFFFFF : c & 0xFFFFFF;
		};
	}

	/** A cutout block texture tiled (leaves): its holes stay holes. */
	static Skin cutout(BufferedImage img, int ox, int oy) {
		int size = Math.min(16, img.getWidth());
		return (f, x, y, w, h) -> code(img.getRGB(Math.floorMod(x + ox + f * 5, size), Math.floorMod(y + oy + f * 7, size)));
	}

	/** A plane showing part of a plant sprite (from (sx, sy)), tinted (-1: as it is), mirrored on its back. */
	static Skin sprite(BufferedImage img, int sx, int sy, int tint) {
		return (f, x, y, w, h) -> {
			int px = f == 5 ? sx + (w - 1 - x) : sx + x;
			if (px < 0 || px >= 16 || sy + y >= 16) {
				return CLEAR;
			}
			int c = img.getRGB(px, sy + y);
			if ((c >>> 24) < 128) {
				return CLEAR;
			}
			return tint < 0 ? c & 0xFFFFFF : multiply(c & 0xFFFFFF, tint);
		};
	}

	/** As {@link #sprite}, on a plane standing sideways (its sides are the faces that show). */
	static Skin sideSprite(BufferedImage img, int sx, int sy) {
		return (f, x, y, w, h) -> {
			if (f != 2 && f != 4) {
				return CLEAR;
			}
			int px = f == 4 ? sx + (w - 1 - x) : sx + x;
			int c = img.getRGB(Math.floorMod(px, 16), Math.min(15, sy + y));
			return (c >>> 24) < 128 ? CLEAR : c & 0xFFFFFF;
		};
	}

	static int multiply(int c, int tint) {
		int r = ((c >> 16) & 255) * ((tint >> 16) & 255) / 255, g = ((c >> 8) & 255) * ((tint >> 8) & 255) / 255, b = (c & 255) * (tint & 255) / 255;
		return r << 16 | g << 8 | b;
	}

	static int darken(int c, double by) {
		int r = (int) (((c >> 16) & 255) * (1 - by)), g = (int) (((c >> 8) & 255) * (1 - by)), b = (int) ((c & 255) * (1 - by));
		return r << 16 | g << 8 | b;
	}

	/**
	 * Growth creeping over a box's own skin (KEEP elsewhere): most of its top ({@code top}, 0 to 1), the upper rows of
	 * its sides (about {@code depth} deep, more in places), the front only {@code frontDepth}.
	 */
	static Skin creep(int W, int D, Skin growth, int seed, double top, double depth, double frontDepth) {
		return (f, x, y, w, h) -> {
			if (f == 0) {
				return patch(x + 40, y + 40, seed) < top ? growth.colour(f, x, y, w, h) : KEEP;
			}
			if (f == 1) {
				return KEEP;
			}
			double reach = (f == 3 ? frontDepth : depth) * (0.35 + 1.1 * patch(around(f, x, W, D) * 1.3, 0, seed));
			return y < reach ? growth.colour(f, x, y, w, h) : KEEP;
		};
	}

	/** As {@link #creep}, for a layer over the box: see-through where nothing grows. */
	static Skin drape(int W, int D, Skin growth, int seed, double top, double depth, double frontDepth) {
		Skin c = creep(W, D, growth, seed, top, depth, frontDepth);
		return (f, x, y, w, h) -> {
			int col = c.colour(f, x, y, w, h);
			return col == KEEP ? CLEAR : col;
		};
	}

	/** A see-through layer's paint over a box's own skin: its see-through parts leave the skin as it is. */
	static Skin keep(Skin layer) {
		return (f, x, y, w, h) -> {
			int c = layer.colour(f, x, y, w, h);
			return c != KEEP && (c & CLEAR) != 0 ? KEEP : c;
		};
	}

	/** Growth rising from the bottom of a layer (moss up from the feet), about {@code height} high; see-through above. */
	static Skin rise(int W, int D, Skin growth, int seed, double height) {
		return (f, x, y, w, h) -> {
			if (f == 1) {
				return growth.colour(f, x, y, w, h);
			}
			if (f == 0) {
				return CLEAR;
			}
			double reach = height * (0.3 + 1.2 * patch(around(f, x, W, D) * 1.3, 3, seed));
			return h - 1 - y < reach ? growth.colour(f, x, y, w, h) : CLEAR;
		};
	}

	/** A band wound round a layer, {@code turns} times down its length, {@code width} wide; see-through elsewhere. */
	static Skin spiral(int W, int D, Skin band, int seed, double turns, double width) {
		int perimeter = 2 * (W + D);
		return (f, x, y, w, h) -> {
			if (f <= 1) {
				return CLEAR;
			}
			double s = around(f, x, W, D) + y * perimeter * turns / Math.max(1, h) + 2 * patch(y, 0, seed);
			double phase = Math.floorMod((int) Math.floor(s), perimeter) + (s - Math.floor(s));
			return phase < width + 0.8 * patch(x, y, seed + 1) ? band.colour(f, x, y, w, h) : CLEAR;
		};
	}

	/** Bandages: bands of cloth round a layer at a slant, a row or two of skin showing between; loose at the hem. */
	static Skin bandage(int W, int D, Skin cloth, int seed) {
		return (f, x, y, w, h) -> {
			if (f == 0) {
				return cloth.colour(f, x, y, w, h);
			}
			if (f == 1) {
				return CLEAR;
			}
			int s = around(f, x, W, D);
			int row = Math.floorMod(y * 2 + s / 2 + seed, 7);
			if (row == 0 || (row == 4 && hash01(s, y, seed) < 0.6)) {
				return CLEAR;
			}
			int c = cloth.colour(f, x, y, w, h);
			return row == 1 ? darken(c, 0.15) : c;
		};
	}

	/** Linen straps crossed over the chest and back, a band round the waist; see-through elsewhere. */
	static Skin crossStraps(int W, int D, Skin cloth) {
		return (f, x, y, w, h) -> {
			if (f <= 1) {
				return f == 0 && (x <= 1 || x >= w - 2) ? cloth.colour(f, x, y, w, h) : CLEAR;
			}
			if (y >= 8 && y <= 9) {
				return cloth.colour(f, x, y, w, h);
			}
			if (f == 3 || f == 5) {
				int a = x - y * w / 9, b = (w - 1 - x) - y * w / 9;
				if (y < 8 && (Math.abs(a) <= 0 || Math.abs(b) <= 0)) {
					return cloth.colour(f, x, y, w, h);
				}
			}
			return CLEAR;
		};
	}

	/** The husk's head wrap: over the crown and round the sides and back, the face left bare under a brow band. */
	static Skin headWrap(Skin cloth) {
		return (f, x, y, w, h) -> {
			if (f == 1) {
				return CLEAR;
			}
			if (f == 3) {
				if (y <= 1) {
					return y == 1 ? darken(cloth.colour(f, x, y, w, h), 0.12) : cloth.colour(f, x, y, w, h);
				}
				return (x == 0 || x == w - 1) && y < 6 ? cloth.colour(f, x, y, w, h) : CLEAR;
			}
			if (f != 0 && y > 5 && hash01(around(f, x, 8, 8), y, 5) < 0.6) {
				return CLEAR;
			}
			int c = cloth.colour(f, x, y, w, h);
			return f != 0 && (y + x / 3) % 3 == 0 ? darken(c, 0.12) : c;
		};
	}

	/** Glowing glyph script carved into the husk's skin: short strokes in a few places, not everywhere. */
	static Skin huskGlyphs(boolean head) {
		return (f, x, y, w, h) -> {
			if (head) {
				if (f == 3 && ((y == 1 && x >= 3 && x <= 4) || (y == 2 && (x == 2 || x == 5)))) {
					return TEAL | GLOW;
				}
				return KEEP;
			}
			if (f != 3 && f != 2 && f != 4) {
				return KEEP;
			}
			int cell = (y / 3) * 7 + x / 3 + f * 13;
			if (f != 3 || x < 1 || x > w - 2 || y % 3 == 2 && y > 0 || hash01(cell, 0, 81) > 0.3) {
				return KEEP;
			}
			int gx = x % 3, gy = y % 3, kind = (int) (hash01(cell, 1, 82) * 4);
			boolean on = switch (kind) {
				case 0 -> gx == 1 || gy == 0;
				case 1 -> gy == 1 && gx < 2 || gx == 0;
				case 2 -> gx == gy;
				default -> gx == 1 && gy < 2;
			};
			return on ? TEAL | GLOW : KEEP;
		};
	}

	/** The zombie's torn shirt front: a rip showing green ribs, moss growing at its edges. */
	static Skin tornChest(Skin moss) {
		return (f, x, y, w, h) -> {
			if (f != 3) {
				return KEEP;
			}
			boolean hole = y >= 2 && y <= 8 && x >= 1 && x <= 6 && !(y == 2 && (x == 1 || x == 6)) && !(y == 8 && (x <= 2 || x >= 5))
					&& !(y == 3 && x == 6);
			if (!hole) {
				boolean edge = y >= 1 && y <= 9 && x >= 0 && x <= 7 && hash01(x, y, 23) < 0.45;
				return edge && (y == 1 || y == 9 || x == 0 || x == 7) ? moss.colour(f, x, y, w, h) : KEEP;
			}
			if (hash01(x, y, 27) < 0.25) {
				return moss.colour(f, x, y, w, h);
			}
			return y % 2 == 0 ? shade(ROT, 3 + (x % 3 == 0 ? 1 : 0)) : shade(ROT, 1);
		};
	}

	/** A vine running down the front of a layer from one shoulder (see-through elsewhere is the caller's). */
	static Skin vineRun(int W, int D, int seed, int column) {
		Skin vine = vineSkin();
		return (f, x, y, w, h) -> {
			if (f == 3) {
				int c = column + (int) Math.round(1.5 * Math.sin(y * 0.7 + seed));
				return x == c || (x == c + 1 && y % 3 == 0) ? vine.colour(f, x, y, w, h) : KEEP;
			}
			return KEEP;
		};
	}

	/** Vine leaves: the vanilla vine texture, tinted the green of lush cave foliage. */
	static Skin vineSkin() {
		return (f, x, y, w, h) -> {
			int c = VINE.getRGB(Math.floorMod(x * 3 + f * 5 + 2, 16), Math.floorMod(y * 2 + f, 16));
			if ((c >>> 24) < 128) {
				c = VINE.getRGB(Math.floorMod(x * 3 + f * 5 + 6, 16), Math.floorMod(y * 2 + f + 3, 16));
			}
			return (c >>> 24) < 128 ? multiply(0xA8A8A8, 0x5E8C34) : multiply(c & 0xFFFFFF, 0x5E8C34);
		};
	}

	/** A hanging strand of vine, a plane: leaves down a winding stem, ragged at the end. */
	static Skin vineStrand(int seed) {
		Skin vine = vineSkin();
		return (f, x, y, w, h) -> {
			if (f == 0 || f == 1) {
				return CLEAR;
			}
			double centre = (w - 1) / 2.0 + Math.sin(y * 0.8 + seed) * (w - 1) / 2.5;
			boolean stem = Math.abs(x - centre) < 0.7;
			boolean leaf = Math.abs(x - centre) < 1.6 && hash01(x, y, seed) < 0.55;
			if (y >= h - 2 && hash01(x, y, seed + 1) < 0.5) {
				return CLEAR;
			}
			return stem || leaf ? vine.colour(f, x, y, w, h) : CLEAR;
		};
	}

	/** A strand of hanging moss (from antlers). */
	static Skin mossStrand() {
		Skin moss = tile(MOSS, 3, 8);
		return (f, x, y, w, h) -> {
			if (f <= 1) {
				return CLEAR;
			}
			boolean on = y < h - 1 - (int) (hash01(x, 0, 9) * 3) || hash01(x, y, 11) < 0.25;
			return on ? moss.colour(f, x, y, w, h) : CLEAR;
		};
	}

	/** Pale living-bark roots wound round a layer, with the tree's teal glinting in them; see-through elsewhere. */
	static Skin rootWrap(int W, int D, Skin bark, int seed) {
		Skin a = spiral(W, D, bark, seed, 0.9, 1.4), b = spiral(W, D, bark, seed + 9, -0.6, 1.0);
		return (f, x, y, w, h) -> {
			int c = a.colour(f, x, y, w, h);
			if ((c & CLEAR) != 0) {
				c = b.colour(f, x, y, w, h);
			}
			if (f == 0) {
				c = patch(x, y, seed) < 0.45 ? bark.colour(f, x, y, w, h) : CLEAR;
			}
			if ((c & CLEAR) == 0 && hash01(x, y + f * 31, seed + 5) < 0.05) {
				return TEAL | GLOW;
			}
			return c;
		};
	}

	/** The skeleton's eyes: the tree's teal light glowing deep in the sockets. */
	static Skin skeletonEyes() {
		return (f, x, y, w, h) -> {
			if (f == 3 && y == 4 && (x == 2 || x == 5)) {
				return 0x8CF2D8 | GLOW;
			}
			if (f == 3 && y == 4 && (x == 1 || x == 6)) {
				return 0x2E7F74 | GLOW;
			}
			return KEEP;
		};
	}

	static Skin flesh(int[] pal) {
		return (f, x, y, w, h) -> shade(pal, 2 + light(f, y) + noise(x, y, f * 7 + 1) - (f >= 2 && y == h - 1 ? 1 : 0));
	}

	static Skin cloth(int[] pal) {
		return (f, x, y, w, h) -> shade(pal, 2 + light(f, y) + (y % 3 == 2 ? -1 : 0) + (noise(x, y, f + 31) > 0 ? 1 : 0));
	}

	/** Leaves packed as a solid mass (a beard, a collar): soft clumps, darker gaps. */
	static Skin leafy(int[] pal) {
		return (f, x, y, w, h) -> {
			double p = patch(x * 1.4 + f * 9, y * 1.4, 131);
			return shade(pal, (int) Math.round(1 + p * 3.2) + (f == 0 ? 1 : 0));
		};
	}

	/** A broad leaf: a midrib down its length, darker edges. */
	static Skin bigLeaf(int[] pal) {
		return (f, x, y, w, h) -> {
			if (f <= 1) {
				return CLEAR;
			}
			boolean edge = x == 0 || x == w - 1;
			if ((edge && (y == 0 || y % 3 == 0)) || (y == 0 && x != w / 2)) {
				return CLEAR;
			}
			return x == w / 2 ? shade(pal, 4) : shade(pal, (edge ? 1 : 2) + (y % 2));
		};
	}

	static Skin barkSkin(int[] pal) {
		return (f, x, y, w, h) -> {
			if (f <= 1) {
				int r = Math.max(Math.abs(2 * x - w + 1), Math.abs(2 * y - h + 1));
				return shade(pal, 2 + (r % 4 == 0 ? 1 : 0) + light(f, 1));
			}
			double p = patch(x * 2.2, y * 0.45, 151);
			return shade(pal, 1 + (int) Math.round(p * 2.4) + (y == 0 ? 1 : 0));
		};
	}

	/** The living tree's roots: dark, knotted, flecked with moss and the tree's teal. */
	static Skin roots() {
		Skin bark = barkSkin(ROOTS), moss = tile(MOSS, 5, 1);
		return (f, x, y, w, h) -> {
			double r = hash01(x, y + f * 19, 281);
			if (r < 0.02) {
				return TEAL | GLOW;
			}
			return r > 0.86 ? moss.colour(f, x, y, w, h) : bark.colour(f, x, y, w, h);
		};
	}

	static Skin bone(int[] pal) {
		return (f, x, y, w, h) -> shade(pal, 2 + light(f, y) + (noise(x, y, f + 13) < 0 ? -1 : 0));
	}

	/** Old bone, cracked and spotted with lichen. */
	static Skin weathered(int[] pal) {
		return (f, x, y, w, h) -> {
			if (hash01(x, y + f * 17, 171) < 0.12) {
				return shade(LICHEN, 2 + noise(x, y, 3));
			}
			return shade(pal, 2 + light(f, y) + (noise(x, y, f + 13) < 0 ? -1 : 0) + (hash01(x, y, 173) < 0.1 ? -2 : 0));
		};
	}

	static Skin claw(int[] pal) {
		return (f, x, y, w, h) -> shade(pal, y == h - 1 ? 4 : 1 + y);
	}

	/** Metal or polished stone: a lit upper-left edge, a dark lower-right one, a glint. */
	static Skin metal(int[] pal) {
		return (f, x, y, w, h) -> {
			int level = 2 + light(f, y);
			if (x == 0 || y == 0) {
				level++;
			}
			if (x == w - 1 || y == h - 1) {
				level--;
			}
			if (x == 1 && y == 1 && w > 2 && h > 2) {
				level += 2;
			}
			return shade(pal, level);
		};
	}

	static Skin glowMetal(int[] pal) {
		Skin m = metal(pal);
		return (f, x, y, w, h) -> m.colour(f, x, y, w, h) | GLOW;
	}

	static Skin crystal(int[] pal) {
		return (f, x, y, w, h) -> (y == 0 || f == 0 ? shade(pal, 4) : shade(pal, 2 + (x == 0 ? 1 : 0) - (y == h - 1 ? 1 : 0))) | GLOW;
	}

	/** A stone chip with a glowing carved rune on every face. */
	static Skin glyphStone(int[] pal, int glow) {
		return (f, x, y, w, h) -> {
			boolean rune = (x == w / 2 && y > 0 && y < h - 1) || (y == h / 2 && x > 0 && x < w - 1 && f != 0);
			return rune ? glow | GLOW : shade(pal, 2 + light(f, y) + noise(x, y, f + 21));
		};
	}

	static Skin mushroomStem() {
		return (f, x, y, w, h) -> shade(new int[] {0xA89C86, 0xBDB29C, 0xD2C8B2, 0xE2DAC6, 0xEFE9D8}, 2 + light(f, y));
	}

	static Skin redCap() {
		Skin red = tile(RED_CAP, 2, 3);
		return (f, x, y, w, h) -> f == 1 ? 0xC7B49A : red.colour(f, x, y, w, h);
	}

	static Skin brownCap() {
		int[] pal = {0x6E4E38, 0x87604A, 0x9A7258, 0xAE8468, 0xC29878};
		return (f, x, y, w, h) -> f == 1 ? 0xC7B49A : shade(pal, 2 + light(f, y) + noise(x, y, 5));
	}

	static Skin frogSkin() {
		return (f, x, y, w, h) -> {
			double p = patch(x * 1.2 + f * 11, y * 1.2, 201);
			if (p > 0.72) {
				return shade(FROG, 0);
			}
			if (f >= 2 && y == h - 1) {
				return shade(FROG, 1);
			}
			return shade(FROG, 2 + light(f, y) + (p < 0.3 ? 1 : 0));
		};
	}

	static Skin frogEye(int side) {
		return (f, x, y, w, h) -> {
			if (f == 0) {
				return shade(FROG, 3);
			}
			if (f == 1) {
				return shade(FROG, 1);
			}
			if (y == 0) {
				return shade(FROG, 2);
			}
			boolean outer = (side < 0 && f == 2) || (side > 0 && f == 4);
			if (f == 3 || outer) {
				return x == w / 2 ? 0x2A2410 | GLOW : 0xF2E06A | GLOW;
			}
			return 0xC8B048;
		};
	}

	static Skin webbedFoot() {
		return (f, x, y, w, h) -> {
			boolean gap = y == 0 && x % 2 == 1;
			return gap ? CLEAR : shade(FROG, 1 + (x % 2 == 0 ? 1 : 0));
		};
	}

	/** Grey-black skin with glowing rune lines down the sides, ticks off them (the cryptids' arms). */
	static Skin runes(int[] pal, int rune, boolean exalted) {
		Skin base = flesh(pal).with(lichen(exalted));
		return (f, x, y, w, h) -> {
			if ((f == 2 || f == 4 || f == 3) && y > 1 && y < h - 2) {
				boolean line = x == w / 2 && Math.floorMod(y + f * 3, 6) != 0;
				boolean tick = Math.floorMod(y * 5 + f, 7) == 2;
				if (line && (f != 3 || exalted) || (tick && f == 3 && x == 0)) {
					return rune | GLOW;
				}
			}
			return base.colour(f, x, y, w, h);
		};
	}

	static Skin lichen(boolean exalted) {
		return (f, x, y, w, h) -> exalted ? KEEP : hash01(x, y + f * 13, 211) < 0.1 ? shade(LICHEN, 1 + noise(x, y, 2)) : KEEP;
	}

	/** The cryptid's torso: skin drawn tight over ribs (and for the exalted one, gold rune lines down the sternum). */
	static Skin ribs(int[] pal, boolean exalted) {
		Skin base = flesh(pal).with(lichen(exalted));
		return (f, x, y, w, h) -> {
			if (f == 3 && y >= 2 && y <= 7 && y % 2 == 0 && x != w / 2 && Math.abs(x - w / 2) <= 3 - (y - 2) / 3) {
				return shade(pal, 0);
			}
			if (f == 3 && y >= 3 && y <= 8 && y % 2 == 1 && x != w / 2 && Math.abs(x - w / 2) <= 3 - (y - 3) / 3) {
				return shade(pal, 4);
			}
			if ((f == 2 || f == 4) && y >= 2 && y <= 7 && y % 2 == 0 && hash01(x, y, 290) < 0.7) {
				return shade(pal, 0);
			}
			if (f == 3 && x == w / 2 && y < 9) {
				return exalted ? GOLD[3] | GLOW : shade(pal, 4);
			}
			if (f == 5 && x == w / 2) {
				return shade(pal, 4);
			}
			return base.colour(f, x, y, w, h);
		};
	}

	static Skin skull(int[] pal, boolean exalted) {
		return exalted ? (f, x, y, w, h) -> {
			if ((x + y * 2 + f) % 9 == 0) {
				return GOLD[3];
			}
			return shade(pal, 2 + light(f, y) + noise(x, y, f + 3));
		} : weathered(pal);
	}

	/** Deer-skull eye sockets on the cranium's front corners, glowing pinpricks deep in them; a seam up the brow. */
	static Skin skullFace(int rune, boolean exalted) {
		return (f, x, y, w, h) -> {
			if (f == 3) {
				if ((x == 0 || x == w - 1) && (y == 3 || y == 4)) {
					return y == 3 ? (exalted ? 0xFFF2B0 : 0xD8FFF0) | GLOW : 0x0E0C0A;
				}
				if ((x == 1 || x == w - 2) && y == 3) {
					return 0x14110E;
				}
				if (x == w / 2 && y <= 2) {
					return exalted ? GOLD[3] | GLOW : shade(OLD_BONE, 0);
				}
			}
			if ((f == 2 || f == 4) && (y == 3 || y == 4) && (x == w - 1 || x == w - 2)) {
				boolean front = f == 2 ? x == w - 1 : x == 0;
				return front ? 0x0E0C0A : KEEP;
			}
			return KEEP;
		};
	}

	/** The snout: nostrils at the end, teeth along its lower edge. */
	static Skin snoutFace(boolean exalted) {
		return (f, x, y, w, h) -> {
			if (f == 3 && y == 1 && (x == 1 || x == 2)) {
				return 0x0E0C0A;
			}
			if ((f == 2 || f == 4) && y == h - 1 && x % 2 == 0) {
				return exalted ? GOLD[4] : OLD_BONE[4];
			}
			return KEEP;
		};
	}

	static Skin tatteredCloak() {
		Skin cloth = cloth(SHROUD).with((f, x, y, w, h) -> y < 4 && patch(x * 1.5, y, 221) < 0.5 ? tile(MOSS, 1, 1).colour(f, x, y, w, h) : KEEP);
		return (f, x, y, w, h) -> {
			if (f <= 1) {
				return CLEAR;
			}
			int tatter = (int) (hash01(x, 0, 223) * 6);
			if (y >= h - 1 - tatter && (y > h - 4 || hash01(x, y, 225) < 0.35)) {
				return CLEAR;
			}
			if (hash01(x, y, 227) < 0.03 && y > 3) {
				return CLEAR;
			}
			return cloth.colour(f, x, y, w, h);
		};
	}

	static Skin royalCape() {
		Skin cloth = cloth(ROYAL);
		return (f, x, y, w, h) -> {
			if (f <= 1) {
				return CLEAR;
			}
			if (y >= h - 2) {
				return y == h - 1 && x % 3 == 2 ? CLEAR : shade(GOLD, 3 - (y == h - 1 ? 1 : 0));
			}
			if (x == 0 || x == w - 1) {
				return shade(GOLD, 2);
			}
			if (f == 5 && y % 5 == 2 && x % 4 == 2) {
				return GOLD[3];
			}
			return cloth.colour(f, x, y, w, h);
		};
	}

	/** Ermine: white fur with black tail-tips. */
	static Skin ermine() {
		return (f, x, y, w, h) -> {
			if ((x * 3 + y * 5 + f) % 11 == 0) {
				return 0x16141A;
			}
			return shade(ERMINE, 2 + light(f, y) + noise(x, y, f + 41));
		};
	}

	/** The oak face: deep-set glowing amber eyes under mossy brows, a carved nose ridge, a dark mouth line. */
	static Skin oakFace() {
		Skin moss = tile(MOSS, 1, 4);
		return (f, x, y, w, h) -> {
			if (f == 0) {
				return patch(x, y, 241) < 0.6 ? moss.colour(f, x, y, w, h) : KEEP;
			}
			if (f != 3) {
				return KEEP;
			}
			if (y == 3 && (x == 1 || x == 2 || x == 5 || x == 6)) {
				return x == 2 || x == 5 ? 0xFFD27A | GLOW : AMBER | GLOW;
			}
			if (y == 2 && x >= 1 && x <= 6 && x != 3 && x != 4) {
				return moss.colour(f, x, y, w, h);
			}
			if ((x == 3 || x == 4) && y >= 3 && y <= 5) {
				return shade(OAK, 4 - (y - 3));
			}
			return y == 6 && x >= 2 && x <= 5 ? OAK[0] : KEEP;
		};
	}

	/** The Son's leaf pauldrons: leaves layered over moss, ragged at the edge. */
	static Skin pauldron(Skin moss) {
		Skin leaves = leafy(DARK_LEAF);
		return (f, x, y, w, h) -> {
			if (f == 1) {
				return CLEAR;
			}
			if (f >= 2 && y == h - 1 && hash01(x, f, 251) < 0.5) {
				return CLEAR;
			}
			return patch(x + f * 7, y, 253) < 0.35 ? moss.colour(f, x, y, w, h) : leaves.colour(f, x, y, w, h);
		};
	}

	/** A cape of leaves: dense at the shoulders, ragged and thinning toward the hem, a few blue living leaves in it. */
	static Skin leafCape() {
		Skin leaves = leafy(DARK_LEAF), blue = cutout(LIVING_LEAVES, 4, 2);
		return (f, x, y, w, h) -> {
			if (f <= 1) {
				return CLEAR;
			}
			double thin = Math.max(0, (y - h * 0.55) / (h * 0.45));
			if (hash01(x, y, 261) < thin * 0.8 || (y == h - 1 && x % 2 == 0)) {
				return CLEAR;
			}
			if (patch(x * 1.3, y * 1.3, 263) > 0.78) {
				int c = blue.colour(f, x, y, w, h);
				if ((c & CLEAR) == 0) {
					return c;
				}
			}
			return leaves.colour(f, x, y, w, h);
		};
	}

	/** A pale V of trim down the tabard. */
	static Skin vTrim() {
		return (f, x, y, w, h) -> (f == 3 || f == 5) && Math.abs(x - (w - 1) / 2.0) < 0.6 + y * 0.0 && y < h - 1 ? ANTLER[3] : KEEP;
	}

	/** The disciple's mask: porcelain, glowing teal eye slits, a glyph on the brow, gold tear lines. */
	static Skin mask() {
		return (f, x, y, w, h) -> {
			if (f != 3) {
				return f == 0 ? ROBE[3] : KEEP;
			}
			if (y == 5 && (x == 1 || x == 2 || x == 5 || x == 6)) {
				return (x == 2 || x == 5 ? 0xB0FFF4 : TEAL) | GLOW;
			}
			if ((y == 2 && x >= 3 && x <= 4) || (y == 1 && (x == 3 || x == 4)) || (y == 3 && (x == 2 || x == 5))) {
				return y == 3 ? GOLD[3] : TEAL | GLOW;
			}
			if ((x == 2 || x == 5) && y >= 6 && y <= 7) {
				return GOLD[2];
			}
			return y == 9 ? PORCELAIN[1] : KEEP;
		};
	}

	/** The hood: ivory cloth with a gold edge round the face, long at the back. */
	static Skin hood() {
		Skin cloth = cloth(ROBE);
		return (f, x, y, w, h) -> {
			if (f == 1) {
				return CLEAR;
			}
			if (f == 3) {
				if (x >= 1 && x <= w - 2 && y >= 1 && y <= 10) {
					return CLEAR;
				}
				return y > 10 ? CLEAR : GOLD[3];
			}
			if ((f == 2 || f == 4) && y >= 10) {
				return CLEAR;
			}
			if ((f == 2 && x == w - 1) || (f == 4 && x == 0)) {
				return y < 10 ? GOLD[2] : CLEAR;
			}
			return cloth.colour(f, x, y, w, h);
		};
	}

	/** Ivory robe: gold trim down the front, a teal sash, faded teal embroidery near the hem. */
	static Skin robe() {
		Skin cloth = cloth(ROBE);
		return (f, x, y, w, h) -> {
			if (f >= 2 && y >= 9 && y <= 10) {
				return shade(SASH, 2 + (y == 9 ? 1 : 0));
			}
			if (f == 3 && (x == w / 2 - 1 || x == w / 2) && y < 20) {
				return shade(GOLD, 2 + (x == w / 2 - 1 ? 1 : 0));
			}
			return cloth.colour(f, x, y, w, h);
		};
	}

	static Skin hem() {
		return (f, x, y, w, h) -> {
			if (f < 2) {
				return KEEP;
			}
			if (y >= h - 2) {
				return shade(GOLD, 3 - (y == h - 1 ? 1 : 0));
			}
			if (y >= h - 5 && y <= h - 4 && (x + y) % 3 == 0) {
				return SASH[1];
			}
			return KEEP;
		};
	}

	static Skin sleeve() {
		Skin cloth = cloth(ROBE);
		return (f, x, y, w, h) -> {
			if (f >= 2 && y >= h - 2) {
				return shade(PORCELAIN, 2 + light(f, y));
			}
			if (f >= 2 && y == h - 3) {
				return GOLD[3];
			}
			return f == 1 ? shade(PORCELAIN, 2) : cloth.colour(f, x, y, w, h);
		};
	}

	/** Prayer beads: a V of gold and teal beads with a small glyph tablet at its point. */
	static Skin prayerBeads() {
		return (f, x, y, w, h) -> {
			if (f != 3 && f != 5) {
				return CLEAR;
			}
			double mid = (w - 1) / 2.0;
			boolean onV = Math.abs(Math.abs(x - mid) - (mid - y * mid / 5.0)) < 0.6 && y < 6;
			if (y >= 5 && Math.abs(x - mid) < 1.1) {
				return y == 6 ? TEAL | GLOW : RUNESTONE[3];
			}
			if (onV) {
				return (x + y) % 2 == 0 ? GOLD[3] : SASH[3];
			}
			return CLEAR;
		};
	}

	static Skin cordV() {
		return (f, x, y, w, h) -> {
			if (f != 3 && f != 5) {
				return CLEAR;
			}
			double mid = (w - 1) / 2.0;
			return Math.abs(Math.abs(x - mid) - (mid - y * mid / 2.5)) < 0.6 ? LEATHER[3] : CLEAR;
		};
	}

	/** Loose cloth ends: ragged at the bottom. */
	static Skin raggedEnd() {
		return (f, x, y, w, h) -> y == h - 1 && x % 2 == 1 ? CLEAR : KEEP;
	}

	static Skin scars() {
		return (f, x, y, w, h) -> {
			if (f == 3 && ((x == 7 && (y == 1 || y == 2)) || (x == 8 && y == 3) || (x == 2 && y == 5))) {
				return 0xE6B0A0;
			}
			return KEEP;
		};
	}

	static Skin tusk() {
		return (f, x, y, w, h) -> shade(IVORY, y == 0 ? 4 : 2 + light(f, y));
	}

	static Skin rimGold() {
		return (f, x, y, w, h) -> (f >= 2 && (y == 0 || y == h - 1)) || (f == 3 && (x == 0 || x == w - 1)) ? shade(GOLD, 2 + (x % 2)) : KEEP;
	}

	static Skin goldChain() {
		return (f, x, y, w, h) -> {
			if (f != 3 && f != 5) {
				return CLEAR;
			}
			// A chain across the chest from the left shoulder to the right hip.
			double line = (w - 1) - x * (h - 1.0) / (w - 1.0);
			return Math.abs(y - line) < 0.6 ? ((x + y) % 2 == 0 ? GOLD[3] : GOLD[1]) : CLEAR;
		};
	}

	static Skin studs() {
		return (f, x, y, w, h) -> (f == 3 || f == 5) && y % 3 == 1 && x % 3 == 1 ? GOLD[3] : KEEP;
	}

	static Skin fur() {
		int[] pal = {0x3A2A1E, 0x4C3828, 0x5E4632, 0x70553E, 0x82654A};
		return (f, x, y, w, h) -> {
			if (f == 1) {
				return CLEAR;
			}
			if (f >= 2 && y == h - 1 && x % 2 == 0) {
				return CLEAR;
			}
			return shade(pal, 2 + light(f, y) + ((x + y * 3) % 4 == 0 ? -1 : 0) + noise(x, y, f + 51));
		};
	}

	/** The echo's look: the same picture as pale spectral blue (drawn see-through in game). */
	static BufferedImage spectral(BufferedImage base) {
		BufferedImage out = new BufferedImage(base.getWidth(), base.getHeight(), BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < base.getHeight(); y++) {
			for (int x = 0; x < base.getWidth(); x++) {
				int c = base.getRGB(x, y);
				if ((c >>> 24) == 0) {
					continue;
				}
				int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
				double lum = (0.3 * r + 0.59 * g + 0.11 * b) / 255.0;
				double t = Math.min(1.0, 0.35 + lum * 1.6);
				int nr = (int) (90 + 140 * t), ng = (int) (140 + 100 * t), nb = (int) (200 + 55 * t);
				out.setRGB(x, y, 0xFF000000 | nr << 16 | ng << 8 | nb);
			}
		}
		return out;
	}

	// =============================================================================================
	// Geometry, animations and the project file
	// =============================================================================================

	/** A box in its bone's space (vanilla model space: y down, relative to the bone's pivot). */
	static final class Box {
		final String name;
		final float x, y, z;
		final int w, h, d;
		final float inflate;
		final Skin skin;
		final Bone bone;
		int u, v;

		Box(Bone bone, String name, float x, float y, float z, int w, int h, int d, float inflate, Skin skin) {
			this.bone = bone;
			this.name = name;
			this.x = x;
			this.y = y;
			this.z = z;
			this.w = w;
			this.h = h;
			this.d = d;
			this.inflate = inflate;
			this.skin = skin;
		}

		int footprintW() {
			return 2 * (w + d);
		}

		int footprintH() {
			return d + h;
		}
	}

	/** A bone: its pivot in model space (absolute), its rotation (model space, degrees), boxes and children. */
	static final class Bone {
		final Model model;
		final Bone parent;
		final String name;
		final float px, py, pz, rx, ry, rz;
		final List<Box> boxes = new ArrayList<>();
		final List<Bone> children = new ArrayList<>();

		Bone(Model model, Bone parent, String name, float px, float py, float pz, float rx, float ry, float rz) {
			this.model = model;
			this.parent = parent;
			this.name = name;
			this.px = px;
			this.py = py;
			this.pz = pz;
			this.rx = rx;
			this.ry = ry;
			this.rz = rz;
			if (model.bones.put(name, this) != null) {
				throw new IllegalArgumentException(model.name + ": two bones called " + name);
			}
		}

		Box box(String name, float x, float y, float z, int w, int h, int d, Skin skin) {
			return box(name, x, y, z, w, h, d, 0, skin);
		}

		Box box(String name, float x, float y, float z, int w, int h, int d, float inflate, Skin skin) {
			Box b = new Box(this, name, x, y, z, w, h, d, inflate, skin);
			boxes.add(b);
			model.boxes.add(b);
			return b;
		}

		Bone child(String name, float px, float py, float pz) {
			return child(name, px, py, pz, 0, 0, 0);
		}

		/** A child pivoted at (px, py, pz) from this bone's pivot, turned (degrees). Boxes in it are relative to its pivot. */
		Bone child(String name, float px, float py, float pz, float rx, float ry, float rz) {
			Bone b = new Bone(model, this, name, this.px + px, this.py + py, this.pz + pz, rx, ry, rz);
			children.add(b);
			return b;
		}
	}

	/** Animation channels: rotation (degrees), position (pixels, y up) and scale, on x, y and z. */
	static final int ROT_X = 0, ROT_Y = 1, ROT_Z = 2, POS_X = 3, POS_Y = 4, POS_Z = 5, SCALE_X = 6, SCALE_Y = 7, SCALE_Z = 8;
	static final String[] CHANNELS = {"rotation", "position", "scale"};

	/**
	 * One animation. A bone's channel is either keyframed ({@link #rot}, {@link #pos}, {@link #scl}: smooth through
	 * the keys; {@link #step}: held, then jumping) or, for loops, made of waves ({@link #wave}: {@code amp × sin(2π ×
	 * (cycles × t / length + phase))}) and a constant ({@link #base}), sampled into smooth keyframes when written.
	 */
	static final class Anim {
		final Model model;
		final String name;
		final double length;
		final boolean loop;
		/** bone → channel (0 rotation, 1 position, 2 scale) → keyframes {time, x, y, z, interpolation (0 smooth, 1 linear, 2 step)}. */
		final Map<String, Map<Integer, List<double[]>>> keys = new LinkedHashMap<>();
		/** bone → channel → per axis: base, then (amp, cycles, phase) triples. */
		final Map<String, Map<Integer, List<double[]>>> waves = new LinkedHashMap<>();

		Anim(Model model, String name, double length, boolean loop) {
			this.model = model;
			this.name = name;
			this.length = length;
			this.loop = loop;
		}

		private void check(String bone) {
			if (!model.bones.containsKey(bone)) {
				throw new IllegalArgumentException(model.name + "/" + name + ": no bone called " + bone);
			}
		}

		Anim key(String bone, int channel, double t, double x, double y, double z, int interp) {
			check(bone);
			keys.computeIfAbsent(bone, k -> new LinkedHashMap<>()).computeIfAbsent(channel, k -> new ArrayList<>()).add(new double[] {t, x, y, z, interp});
			return this;
		}

		Anim rot(String bone, double t, double x, double y, double z) {
			return key(bone, 0, t, x, y, z, 0);
		}

		Anim pos(String bone, double t, double x, double y, double z) {
			return key(bone, 1, t, x, y, z, 0);
		}

		Anim scl(String bone, double t, double x, double y, double z) {
			return key(bone, 2, t, x, y, z, 0);
		}

		/** Held values on one axis ({@code {time, value}} pairs), each jumping to the next: twitches. */
		Anim step(String bone, int axis, double[][] frames) {
			int channel = axis / 3;
			for (double[] fr : frames) {
				double[] v = channel == 2 ? new double[] {1, 1, 1} : new double[3];
				v[axis % 3] = fr[1];
				key(bone, channel, fr[0], v[0], v[1], v[2], 0);
			}
			// Steps: hold each value until a moment before the next.
			List<double[]> list = keys.get(bone).get(channel);
			List<double[]> out = new ArrayList<>();
			for (int i = 0; i < list.size(); i++) {
				double[] k = list.get(i);
				out.add(new double[] {k[0], k[1], k[2], k[3], 1});
				if (i + 1 < list.size()) {
					double next = list.get(i + 1)[0];
					out.add(new double[] {Math.max(k[0], next - Math.min(0.1, (next - k[0]) * 0.3)), k[1], k[2], k[3], 0});
				}
			}
			out.sort(Comparator.comparingDouble(k -> k[0]));
			keys.get(bone).put(channel, out);
			return this;
		}

		private double[] wavesOf(String bone, int axis) {
			check(bone);
			List<double[]> list = waves.computeIfAbsent(bone, k -> new LinkedHashMap<>()).computeIfAbsent(axis / 3, k -> new ArrayList<>(List.of(
					new double[] {0}, new double[] {0}, new double[] {0})));
			return list.get(axis % 3);
		}

		Anim wave(String bone, int axis, double amp, double cycles, double phase) {
			double[] old = wavesOf(bone, axis);
			double[] grown = java.util.Arrays.copyOf(old, old.length + 3);
			grown[old.length] = amp;
			grown[old.length + 1] = cycles;
			grown[old.length + 2] = phase;
			waves.get(bone).get(axis / 3).set(axis % 3, grown);
			return this;
		}

		Anim base(String bone, int axis, double value) {
			wavesOf(bone, axis)[0] += value;
			return this;
		}

		/** The waves of a bone's channel at time t: {x, y, z}. */
		double[] waveAt(String bone, int channel, double t) {
			List<double[]> axes = waves.get(bone).get(channel);
			double[] out = new double[3];
			for (int a = 0; a < 3; a++) {
				double[] w = axes.get(a);
				double v = w[0] + (channel == 2 ? 1 : 0);
				for (int i = 1; i + 2 < w.length; i += 3) {
					v += w[i] * Math.sin(2 * Math.PI * (w[i + 1] * t / length + w[i + 2]));
				}
				out[a] = v;
			}
			return out;
		}

		/** Every bone's keyframes, waves sampled: bone → channel → keyframes. */
		Map<String, Map<Integer, List<double[]>>> baked() {
			Map<String, Map<Integer, List<double[]>>> out = new LinkedHashMap<>();
			keys.forEach((bone, channels) -> channels.forEach((ch, list) -> {
				List<double[]> sorted = new ArrayList<>(list);
				sorted.sort(Comparator.comparingDouble(k -> k[0]));
				out.computeIfAbsent(bone, k -> new LinkedHashMap<>()).put(ch, sorted);
			}));
			waves.forEach((bone, channels) -> channels.forEach((ch, axes) -> {
				if (out.containsKey(bone) && out.get(bone).containsKey(ch)) {
					throw new IllegalArgumentException(model.name + "/" + name + ": " + bone + " has both keys and waves on " + CHANNELS[ch]);
				}
				double maxCycles = 1;
				boolean moves = false;
				for (double[] w : axes) {
					for (int i = 1; i + 2 < w.length; i += 3) {
						maxCycles = Math.max(maxCycles, Math.abs(w[i + 1]));
						moves = true;
					}
				}
				int samples = moves ? (int) Math.max(8, Math.ceil(maxCycles * 8)) : 1;
				List<double[]> list = new ArrayList<>();
				for (int i = 0; i <= samples; i++) {
					double t = moves ? length * i / samples : 0;
					double[] v = waveAt(bone, ch, t);
					list.add(new double[] {t, v[0], v[1], v[2], 0});
					if (!moves) {
						break;
					}
				}
				out.computeIfAbsent(bone, k -> new LinkedHashMap<>()).put(ch, list);
			}));
			return out;
		}

		/** The channel's value at time t (for previews): straight between keys. */
		static double[] at(List<double[]> keys, double t) {
			if (t <= keys.get(0)[0]) {
				return keys.get(0);
			}
			for (int i = 0; i + 1 < keys.size(); i++) {
				double[] a = keys.get(i), b = keys.get(i + 1);
				if (t <= b[0]) {
					double s = b[0] - a[0] <= 0 ? 1 : (t - a[0]) / (b[0] - a[0]);
					if (a[4] == 1 && b[0] - a[0] > 0) {
						s = 0;
					}
					double ss = s * s * (3 - 2 * s);
					return new double[] {t, a[1] + (b[1] - a[1]) * ss, a[2] + (b[2] - a[2]) * ss, a[3] + (b[3] - a[3]) * ss};
				}
			}
			return keys.get(keys.size() - 1);
		}
	}

	static final class Model {
		final String name;
		final List<Bone> roots = new ArrayList<>();
		final List<Box> boxes = new ArrayList<>();
		final Map<String, Bone> bones = new LinkedHashMap<>();
		final List<Anim> anims = new ArrayList<>();
		Bone head, hat, body, rightArm, leftArm, rightLeg, leftLeg;
		int width = 64, height = 64;
		BufferedImage base, glow;

		Model(String name) {
			this.name = name;
		}

		Bone root(String name, float px, float py, float pz) {
			Bone b = new Bone(this, null, name, px, py, pz, 0, 0, 0);
			roots.add(b);
			return b;
		}

		Anim anim(String name, double length, boolean loop) {
			Anim a = new Anim(this, name, length, loop);
			anims.add(a);
			return a;
		}

		Anim anim(String name) {
			return anims.stream().filter(a -> a.name.equals(name)).findFirst().orElse(null);
		}

		/** Packs every box's box-UV footprint into the texture (tallest first, in shelves), growing it if needed. */
		void pack() {
			List<Box> order = new ArrayList<>(boxes);
			order.sort(Comparator.comparingInt(Box::footprintH).reversed().thenComparing(Comparator.comparingInt(Box::footprintW).reversed()));
			while (!tryPack(order)) {
				if (height < width) {
					height *= 2;
				} else {
					width *= 2;
				}
			}
		}

		private boolean tryPack(List<Box> order) {
			int x = 0, y = 0, shelf = 0;
			for (Box b : order) {
				int fw = Math.max(1, b.footprintW()), fh = Math.max(1, b.footprintH());
				if (fw > width) {
					return false;
				}
				if (x + fw > width) {
					x = 0;
					y += shelf;
					shelf = 0;
				}
				if (y + fh > height) {
					return false;
				}
				b.u = x;
				b.v = y;
				x += fw;
				shelf = Math.max(shelf, fh);
			}
			return true;
		}

		void paint() {
			pack();
			base = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
			glow = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
			for (Box b : boxes) {
				int[][] rects = rects(b);
				for (int f = 0; f < 6; f++) {
					int[] r = rects[f];
					for (int y = 0; y < r[3]; y++) {
						for (int x = 0; x < r[2]; x++) {
							int c = b.skin.colour(f, x, y, r[2], r[3]);
							if (c == KEEP || (c & CLEAR) != 0) {
								base.setRGB(r[0] + x, r[1] + y, 0);
								continue;
							}
							base.setRGB(r[0] + x, r[1] + y, 0xFF000000 | (c & 0xFFFFFF));
							if ((c & GLOW) != 0) {
								glow.setRGB(r[0] + x, r[1] + y, 0xFF000000 | (c & 0xFFFFFF));
							}
						}
					}
				}
			}
		}

		static int[][] rects(Box b) {
			int w = b.w, h = b.h, d = b.d, u = b.u, v = b.v;
			return new int[][] {{u + d, v, w, d}, {u + d + w, v, w, d}, {u, v + d, d, h}, {u + d, v + d, w, h}, {u + d + w, v + d, d, h},
					{u + d + w + d, v + d, w, h}};
		}

		boolean glows() {
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					if ((glow.getRGB(x, y) >>> 24) != 0) {
						return true;
					}
				}
			}
			return false;
		}
	}

	static void write(Model m) throws Exception {
		m.paint();
		if (m.glows()) {
			ImageIO.write(m.glow, "png", TEXTURES.resolve(m.name + "_glow.png").toFile());
		}
		StringBuilder json = new StringBuilder();
		json.append("{\n\t\"meta\": {\"format_version\": \"4.10\", \"model_format\": \"modded_entity\", \"box_uv\": true},\n");
		json.append("\t\"name\": \"").append(m.name).append("\",\n\t\"modded_entity_version\": \"1.17_yarn\",\n\t\"modded_entity_flip_y\": true,\n");
		json.append("\t\"resolution\": {\"width\": ").append(m.width).append(", \"height\": ").append(m.height).append("},\n");
		json.append("\t\"elements\": [\n");
		for (int i = 0; i < m.boxes.size(); i++) {
			Box b = m.boxes.get(i);
			// Model space (y down, x mirrored) to Blockbench's: x → -x, y → 24 - y.
			float ax = b.bone.px + b.x, ay = b.bone.py + b.y, az = b.bone.pz + b.z;
			double[] from = {-(ax + b.w), 24 - (ay + b.h), az};
			double[] to = {-ax, 24 - ay, az + b.d};
			json.append("\t\t{\"name\": \"").append(b.name).append("\", \"type\": \"cube\", \"uuid\": \"").append(uuid(m, b))
					.append("\", \"box_uv\": true, \"from\": ").append(vec(from)).append(", \"to\": ").append(vec(to))
					.append(", \"uv_offset\": [").append(b.u).append(", ").append(b.v).append("], \"origin\": ")
					.append(vec(new double[] {-b.bone.px, 24 - b.bone.py, b.bone.pz}))
					.append(", \"rotation\": [0, 0, 0], \"mirror_uv\": false, \"inflate\": ").append(num(b.inflate))
					.append(", \"faces\": {}}").append(i + 1 < m.boxes.size() ? ",\n" : "\n");
		}
		json.append("\t],\n\t\"outliner\": [\n");
		for (int i = 0; i < m.roots.size(); i++) {
			json.append(outline(m, m.roots.get(i), "\t\t")).append(i + 1 < m.roots.size() ? ",\n" : "\n");
		}
		json.append("\t],\n");
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(m.base, "png", png);
		json.append("\t\"textures\": [{\"name\": \"").append(m.name).append(".png\", \"id\": \"0\", \"uuid\": \"")
				.append(UUID.nameUUIDFromBytes(("frostbound:" + m.name + ":texture").getBytes()))
				.append("\", \"folder\": \"\", \"namespace\": \"\", \"source\": \"data:image/png;base64,")
				.append(Base64.getEncoder().encodeToString(png.toByteArray())).append("\", \"width\": ").append(m.width)
				.append(", \"height\": ").append(m.height).append(", \"uv_width\": ").append(m.width).append(", \"uv_height\": ")
				.append(m.height).append("}],\n");
		json.append("\t\"animations\": [");
		for (int i = 0; i < m.anims.size(); i++) {
			json.append(i == 0 ? "\n" : ",\n").append(animation(m, m.anims.get(i)));
		}
		json.append(m.anims.isEmpty() ? "]\n}\n" : "\n\t]\n}\n");
		Files.writeString(PROJECTS.resolve(m.name + ".bbmodel"), json.toString());
	}

	static String animation(Model m, Anim a) {
		StringBuilder s = new StringBuilder();
		s.append("\t\t{\"uuid\": \"").append(UUID.nameUUIDFromBytes(("frostbound:" + m.name + ":anim:" + a.name).getBytes()))
				.append("\", \"name\": \"").append(a.name).append("\", \"loop\": \"").append(a.loop ? "loop" : "once")
				.append("\", \"override\": false, \"length\": ").append(num(a.length))
				.append(", \"snapping\": 20, \"selected\": false, \"anim_time_update\": \"\", \"blend_weight\": \"\", \"start_delay\": \"\", \"loop_delay\": \"\", \"animators\": {");
		Map<String, Map<Integer, List<double[]>>> baked = a.baked();
		int bi = 0;
		for (Map.Entry<String, Map<Integer, List<double[]>>> bone : baked.entrySet()) {
			s.append(bi++ == 0 ? "\n" : ",\n").append("\t\t\t\"").append(boneUuid(m, bone.getKey())).append("\": {\"name\": \"")
					.append(bone.getKey()).append("\", \"type\": \"bone\", \"keyframes\": [");
			int ki = 0;
			for (Map.Entry<Integer, List<double[]>> ch : bone.getValue().entrySet()) {
				for (double[] k : ch.getValue()) {
					String interp = k[4] == 1 ? "linear" : k[4] == 2 ? "step" : "catmullrom";
					s.append(ki == 0 ? "\n" : ",\n").append("\t\t\t\t{\"channel\": \"").append(CHANNELS[ch.getKey()])
							.append("\", \"data_points\": [{\"x\": \"").append(num(k[1])).append("\", \"y\": \"").append(num(k[2]))
							.append("\", \"z\": \"").append(num(k[3])).append("\"}], \"uuid\": \"")
							.append(UUID.nameUUIDFromBytes(("frostbound:" + m.name + ":" + a.name + ":" + bone.getKey() + ":" + ch.getKey() + ":" + ki).getBytes()))
							.append("\", \"time\": ").append(num(k[0])).append(", \"color\": -1, \"interpolation\": \"").append(interp).append("\"}");
					ki++;
				}
			}
			s.append("\n\t\t\t]}");
		}
		s.append("\n\t\t}}");
		return s.toString();
	}

	static String outline(Model m, Bone b, String indent) {
		StringBuilder s = new StringBuilder();
		// Model-space rotation to Blockbench's: x and y negated.
		s.append(indent).append("{\"name\": \"").append(b.name).append("\", \"uuid\": \"").append(boneUuid(m, b.name)).append("\", \"origin\": ")
				.append(vec(new double[] {-b.px, 24 - b.py, b.pz})).append(", \"rotation\": ")
				.append(vec(new double[] {-b.rx, -b.ry, b.rz})).append(", \"export\": true, \"children\": [\n");
		List<Object> children = new ArrayList<>(b.boxes);
		children.addAll(b.children);
		for (int i = 0; i < children.size(); i++) {
			Object child = children.get(i);
			if (child instanceof Box box) {
				s.append(indent).append("\t\"").append(uuid(m, box)).append("\"");
			} else {
				s.append(outline(m, (Bone) child, indent + "\t"));
			}
			s.append(i + 1 < children.size() ? ",\n" : "\n");
		}
		return s.append(indent).append("]}").toString();
	}

	static String boneUuid(Model m, String bone) {
		return UUID.nameUUIDFromBytes(("frostbound:" + m.name + ":bone:" + bone).getBytes()).toString();
	}

	static String uuid(Model m, Box b) {
		return UUID.nameUUIDFromBytes(("frostbound:" + m.name + ":" + b.bone.name + ":" + b.name).getBytes()).toString();
	}

	static String vec(double[] v) {
		return "[" + num(v[0]) + ", " + num(v[1]) + ", " + num(v[2]) + "]";
	}

	static String num(double d) {
		double r = Math.round(d * 1000) / 1000.0;
		return r == Math.rint(r) ? String.valueOf((long) r) : String.format(Locale.ROOT, "%s", r);
	}

	// =============================================================================================
	// Previews: the models drawn (box by box, texel by texel) the way the game draws them
	// =============================================================================================

	static final class Preview {
		static final int SCALE = 11;

		/** One quad (a texel), for sorting back to front. */
		record Quad(double depth, double[] xs, double[] ys, int colour) {}

		/** Rest pose (with the stance), from four sides, and walking. */
		static void sheet(Model m, File out) throws Exception {
			double[] yaws = {0, -35, 145, 90};
			List<BufferedImage> views = new ArrayList<>();
			for (double yaw : yaws) {
				views.add(render(m, pose(m, null, 0, true), yaw, 12));
			}
			views.add(render(m, pose(m, m.anim("walk"), 0.0, true), -60, 12));
			views.add(render(m, pose(m, m.anim("walk"), 0.25, true), -60, 12));
			ImageIO.write(strip(views), "png", out);
		}

		/** Every animation that isn't a loop at four moments (and the loops at two), from the front three-quarters. */
		static void animations(Model m, File out) throws Exception {
			List<BufferedImage> rows = new ArrayList<>();
			for (Anim a : m.anims) {
				if (a.name.equals("stance")) {
					continue;
				}
				List<BufferedImage> views = new ArrayList<>();
				double[] times = a.loop ? new double[] {0, 0.25, 0.5, 0.75} : new double[] {0, 0.33, 0.66, 1.0};
				for (double t : times) {
					views.add(render(m, pose(m, a, t * a.length, !a.name.equals("idle")), -35, 12));
				}
				BufferedImage row = strip(views);
				Graphics2D g = row.createGraphics();
				g.setColor(Color.WHITE);
				g.drawString(a.name, 6, 14);
				g.dispose();
				rows.add(row);
			}
			int w = rows.stream().mapToInt(BufferedImage::getWidth).max().orElse(1), h = rows.stream().mapToInt(BufferedImage::getHeight).sum();
			BufferedImage all = new BufferedImage(w, Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = all.createGraphics();
			int y = 0;
			for (BufferedImage r : rows) {
				g.drawImage(r, 0, y, null);
				y += r.getHeight();
			}
			g.dispose();
			ImageIO.write(all, "png", out);
		}

		static BufferedImage strip(List<BufferedImage> views) {
			int w = views.stream().mapToInt(BufferedImage::getWidth).sum(), h = views.stream().mapToInt(BufferedImage::getHeight).max().orElse(1);
			BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = out.createGraphics();
			int x = 0;
			for (BufferedImage v : views) {
				g.drawImage(v, x, 0, null);
				x += v.getWidth();
			}
			g.dispose();
			return out;
		}

		/** Per bone: {rx, ry, rz, px, py, pz, sx, sy, sz} added to its rest. The stance always; the walk with the biped's leg swing. */
		static Map<String, double[]> pose(Model m, Anim a, double t, boolean withStance) {
			Map<String, double[]> pose = new HashMap<>();
			if (withStance && m.anim("stance") != null) {
				add(pose, m.anim("stance"), 0);
			}
			if (a != null) {
				add(pose, a, t);
				if (a.name.equals("walk") && m.bones.containsKey("right_leg") && m.leftLeg != null) {
					double phase = 2 * Math.PI * t / a.length;
					get(pose, "right_leg")[0] += Math.toDegrees(Math.cos(phase) * 0.8);
					get(pose, "left_leg")[0] -= Math.toDegrees(Math.cos(phase) * 0.8);
					get(pose, "right_arm")[0] -= Math.toDegrees(Math.cos(phase) * 0.6);
					get(pose, "left_arm")[0] += Math.toDegrees(Math.cos(phase) * 0.6);
				}
			}
			return pose;
		}

		static double[] get(Map<String, double[]> pose, String bone) {
			return pose.computeIfAbsent(bone, k -> new double[] {0, 0, 0, 0, 0, 0, 1, 1, 1});
		}

		static void add(Map<String, double[]> pose, Anim a, double t) {
			a.baked().forEach((bone, channels) -> channels.forEach((ch, keys) -> {
				double[] v = Anim.at(keys, t);
				double[] p = get(pose, bone);
				if (ch == 0) {
					p[0] += v[1];
					p[1] += v[2];
					p[2] += v[3];
				} else if (ch == 1) {
					p[3] += v[1];
					p[4] -= v[2];
					p[5] += v[3];
				} else {
					p[6] *= v[1];
					p[7] *= v[2];
					p[8] *= v[3];
				}
			}));
		}

		static BufferedImage render(Model m, Map<String, double[]> pose, double yawDeg, double pitchDeg) {
			List<Quad> quads = new ArrayList<>();
			double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
			for (Bone root : m.roots) {
				collect(m, root, identity(), 0, 0, 0, pose, yaw, pitch, quads);
			}
			quads.sort(Comparator.comparingDouble(Quad::depth).reversed());
			int size = 44 * SCALE;
			BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			g.setColor(new Color(0x2A3A44));
			g.fillRect(0, 0, size, size);
			g.setColor(new Color(0x34464F));
			g.fillRect(0, (int) (size * 0.86), size, size);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
			for (Quad q : quads) {
				Path2D.Double p = new Path2D.Double();
				for (int i = 0; i < 4; i++) {
					double sx = size / 2.0 + q.xs[i] * SCALE, sy = size * 0.86 - (24 - q.ys[i]) * SCALE;
					if (i == 0) {
						p.moveTo(sx, sy);
					} else {
						p.lineTo(sx, sy);
					}
				}
				p.closePath();
				g.setColor(new Color(q.colour));
				g.fill(p);
				g.draw(p);
			}
			g.dispose();
			return img;
		}

		/** 4×4 matrices as double[16], row-major. */
		static double[] identity() {
			return new double[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
		}

		static double[] mul(double[] a, double[] b) {
			double[] o = new double[16];
			for (int r = 0; r < 4; r++) {
				for (int c = 0; c < 4; c++) {
					double s = 0;
					for (int k = 0; k < 4; k++) {
						s += a[r * 4 + k] * b[k * 4 + c];
					}
					o[r * 4 + c] = s;
				}
			}
			return o;
		}

		static double[] translate(double x, double y, double z) {
			return new double[] {1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z, 0, 0, 0, 1};
		}

		static double[] scale(double x, double y, double z) {
			return new double[] {x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1};
		}

		static double[] rotX(double a) {
			double c = Math.cos(a), s = Math.sin(a);
			return new double[] {1, 0, 0, 0, 0, c, -s, 0, 0, s, c, 0, 0, 0, 0, 1};
		}

		static double[] rotY(double a) {
			double c = Math.cos(a), s = Math.sin(a);
			return new double[] {c, 0, s, 0, 0, 1, 0, 0, -s, 0, c, 0, 0, 0, 0, 1};
		}

		static double[] rotZ(double a) {
			double c = Math.cos(a), s = Math.sin(a);
			return new double[] {c, -s, 0, 0, s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
		}

		static double[] apply(double[] m, double x, double y, double z) {
			return new double[] {m[0] * x + m[1] * y + m[2] * z + m[3], m[4] * x + m[5] * y + m[6] * z + m[7], m[8] * x + m[9] * y + m[10] * z + m[11]};
		}

		static void collect(Model m, Bone b, double[] parent, double ppx, double ppy, double ppz, Map<String, double[]> pose, double yaw, double pitch,
				List<Quad> quads) {
			double[] p = pose.getOrDefault(b.name, new double[] {0, 0, 0, 0, 0, 0, 1, 1, 1});
			double[] local = mul(translate(b.px - ppx + p[3], b.py - ppy + p[4], b.pz - ppz + p[5]),
					mul(rotZ(Math.toRadians(b.rz + p[2])), mul(rotY(Math.toRadians(b.ry + p[1])), mul(rotX(Math.toRadians(b.rx + p[0])), scale(p[6], p[7], p[8])))));
			double[] world = mul(parent, local);
			for (Box box : b.boxes) {
				faces(m, box, world, yaw, pitch, quads);
			}
			for (Bone child : b.children) {
				collect(m, child, world, b.px, b.py, b.pz, pose, yaw, pitch, quads);
			}
		}

		static void faces(Model m, Box b, double[] world, double yaw, double pitch, List<Quad> quads) {
			double i = b.inflate;
			double x0 = b.x - i, x1 = b.x + b.w + i, y0 = b.y - i, y1 = b.y + b.h + i, z0 = b.z - i, z1 = b.z + b.d + i;
			int[][] rects = Model.rects(b);
			double[][] normals = {{0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {0, 0, -1}, {1, 0, 0}, {0, 0, 1}};
			double[] view = mul(rotX(-pitch), rotY(yaw));
			double[] full = mul(view, world);
			for (int f = 0; f < 6; f++) {
				int fw = rects[f][2], fh = rects[f][3];
				if (fw == 0 || fh == 0) {
					continue;
				}
				double[] n = normals[f];
				double[] o = apply(full, 0, 0, 0), e = apply(full, n[0], n[1], n[2]);
				double nz = e[2] - o[2], ny = e[1] - o[1], nx = e[0] - o[0];
				boolean flat = (f == 2 || f == 4) ? b.w == 0 : (f == 3 || f == 5) ? b.d == 0 : b.h == 0;
				if (nz > 0.001 && !flat) {
					continue;
				}
				double light = 0.62 + 0.38 * Math.max(0, -ny * 0.8 - nz * 0.45 - nx * 0.2);
				for (int ty = 0; ty < fh; ty++) {
					for (int tx = 0; tx < fw; tx++) {
						int c = m.base.getRGB(rects[f][0] + tx, rects[f][1] + ty);
						if ((c >>> 24) == 0) {
							continue;
						}
						boolean glows = (m.glow.getRGB(rects[f][0] + tx, rects[f][1] + ty) >>> 24) != 0;
						double[][] corners = new double[4][];
						double[][] uv = {{tx, ty}, {tx + 1, ty}, {tx + 1, ty + 1}, {tx, ty + 1}};
						for (int k = 0; k < 4; k++) {
							double u = uv[k][0] / fw, v = uv[k][1] / fh;
							double[] pt = switch (f) {
								case 0 -> new double[] {x0 + u * (x1 - x0), y0, z1 - v * (z1 - z0)};
								case 1 -> new double[] {x0 + u * (x1 - x0), y1, z1 - v * (z1 - z0)};
								case 2 -> new double[] {x0, y0 + v * (y1 - y0), z1 - u * (z1 - z0)};
								case 3 -> new double[] {x0 + u * (x1 - x0), y0 + v * (y1 - y0), z0};
								case 4 -> new double[] {x1, y0 + v * (y1 - y0), z0 + u * (z1 - z0)};
								default -> new double[] {x1 - u * (x1 - x0), y0 + v * (y1 - y0), z1};
							};
							corners[k] = apply(full, pt[0], pt[1], pt[2]);
						}
						double depth = 0;
						double[] xs = new double[4], ys = new double[4];
						for (int k = 0; k < 4; k++) {
							xs[k] = corners[k][0];
							ys[k] = corners[k][1] + 24 * (1 - 1);
							depth += corners[k][2];
						}
						double lit = glows ? 1 : light;
						int r = (int) Math.min(255, ((c >> 16) & 255) * lit), gg = (int) Math.min(255, ((c >> 8) & 255) * lit), bb = (int) Math.min(255, (c & 255) * lit);
						quads.add(new Quad(depth / 4, xs, ys, r << 16 | gg << 8 | bb));
					}
				}
			}
		}
	}
}
