import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Generates the living node's Blockbench project and its extra textures (run from the project root):
 *
 * <pre>
 *   java tools/LivingNodeModel.java
 * </pre>
 *
 *  - src/main/blockbench/entity/living_node.bbmodel: the model (a Modded Entity project, box UV, its texture embedded),
 *    standing on the ground facing up; the renderer turns it to face out of the bark. Bones: {@code grip} (a slab of
 *    bark with tendrils clutching the surface, four straight and four between them), {@code knot} (a ring of bark),
 *    {@code eye} (the glowing orb) with {@code pupil} on top, {@code shards} (three crystal spurs leaning out) and
 *    {@code motes} (three specks of light that circle it). Its texture: pale greige bark (the bark's palette), a muted
 *    blue orb lit from its middle, a white-blue pupil, pale blue crystal.
 *  - textures/entity/living_node_cracks_{1,2,3}.png: the same texture cracking: dark splits in the bark, then the orb,
 *    then bright fissures through it.
 *  - textures/entity/living_node_glow.png: what glows (the orb, the pupil, the shards' tips, the motes), drawn
 *    full-bright over the model.
 *
 * Edit the cubes ({@link #main}) or the painting and re-run, rather than editing the files; the build imports the
 * project as usual (gradlew importBlockbench).
 */
public class LivingNodeModel {
	static final Path PROJECT = Path.of("src/main/blockbench/entity/living_node.bbmodel");
	static final Path TEXTURES = Path.of("src/main/resources/assets/frostbound/textures/entity");
	static final int W = 64, H = 32;

	// Bark, groove to lit edge (as the bark blocks), and the orb's blues, dark rim to bright middle.
	static final int[] BARK = {0x7E766F, 0x8C847D, 0x9D958D, 0xABA49C, 0xB8B1A9, 0xC4BEB6};
	static final int[] ORB = {0x34508E, 0x4A6CB0, 0x5F86CC, 0x7FA2DE, 0xA9C4F0};
	static final int PUPIL = 0xF2F6FC, PUPIL_EDGE = 0xC8D8F2, CRYSTAL = 0x8FA9DA, CRYSTAL_TIP = 0xCFDDF5, MOTE = 0xE4ECF8;
	static final int CRACK = 0x3A332E, ORB_CRACK = 0x1E2A48, FISSURE = 0xF4F8FF;

	record Cube(String name, double[] from, double[] to, double[] origin, double[] rotation, int u, int v, double inflate, String uuid) {
		int w() { return (int) Math.round(to[0] - from[0]); }
		int h() { return (int) Math.round(to[1] - from[1]); }
		int d() { return (int) Math.round(to[2] - from[2]); }
	}

	record Bone(String name, double[] origin, List<Object> children, String uuid) {}

	public static void main(String[] args) throws Exception {
		// ---- Geometry (pixels, 16 = a block; standing on y = 0, facing up) ----
		List<Cube> grip = new ArrayList<>(), knot = new ArrayList<>(), eye = new ArrayList<>(), pupil = new ArrayList<>(),
				shards = new ArrayList<>(), motes = new ArrayList<>();
		grip.add(cube("slab", -4, 0, -4, 4, 2, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0));
		grip.add(cube("tendril_n", -1, 0, -8, 1, 1, -4, 0, 0, 0, 0, 0, 0, 32, 0, 0));
		grip.add(cube("tendril_s", -1, 0, 4, 1, 1, 8, 0, 0, 0, 0, 0, 0, 32, 0, 0));
		grip.add(cube("tendril_e", 4, 0, -1, 8, 1, 1, 0, 0, 0, 0, 0, 0, 44, 0, 0));
		grip.add(cube("tendril_w", -8, 0, -1, -4, 1, 1, 0, 0, 0, 0, 0, 0, 44, 0, 0));
		for (int i = 0; i < 4; i++) {
			// Between the straight ones, turned 45° about the middle.
			grip.add(cube("tendril_d" + i, -1, 0, 4, 1, 1, 7, 0, 0, 0, 0, 45 + 90 * i, 0, 32, 5, 0));
		}
		knot.add(cube("rim", -3, 2, -3, 3, 5, 3, 0, 2, 0, 0, 0, 0, 0, 10, 0));
		eye.add(cube("orb", -2, 4, -2, 2, 8, 2, 0, 6, 0, 0, 0, 0, 24, 10, 0.5));
		pupil.add(cube("iris", -1, 8.3, -1, 1, 9.3, 1, 0, 8, 0, 0, 0, 0, 40, 10, 0));
		shards.add(cube("shard_a", 3, 2, -0.5, 4, 6, 0.5, 3.5, 2, 0, 0, 0, -25, 48, 10, 0));
		shards.add(cube("shard_b", -4, 2, -0.5, -3, 5, 0.5, -3.5, 2, 0, 20, 0, 22, 48, 10, 0));
		shards.add(cube("shard_c", -0.5, 2, -4, 0.5, 6, -3, 0, 2, -3.5, -28, 0, 0, 48, 10, 0));
		motes.add(cube("mote_a", 4, 6.5, -0.5, 5, 7.5, 0.5, 0, 0, 0, 0, 0, 0, 52, 10, 0));
		motes.add(cube("mote_b", -2.75, 7.5, 3.4, -1.75, 8.5, 4.4, 0, 0, 0, 0, 0, 0, 52, 10, 0));
		motes.add(cube("mote_c", -2.75, 5.5, -4.4, -1.75, 6.5, -3.4, 0, 0, 0, 0, 0, 0, 52, 10, 0));

		Bone pupilBone = bone("pupil", 0, 8, 0, new ArrayList<>(pupil));
		List<Object> eyeChildren = new ArrayList<>(eye);
		eyeChildren.add(pupilBone);
		Bone root = bone("node", 0, 0, 0, List.of(
				bone("grip", 0, 0, 0, new ArrayList<>(grip)),
				bone("knot", 0, 2, 0, new ArrayList<>(knot)),
				bone("eye", 0, 6, 0, eyeChildren),
				bone("shards", 0, 2, 0, new ArrayList<>(shards)),
				bone("motes", 0, 7, 0, new ArrayList<>(motes))));

		// ---- Painting ----
		BufferedImage base = paint(grip, knot, eye, pupil, shards, motes);
		BufferedImage glow = glow(eye, pupil, shards, motes);
		Files.createDirectories(TEXTURES);
		ImageIO.write(glow, "png", TEXTURES.resolve("living_node_glow.png").toFile());
		for (int stage = 1; stage <= 3; stage++) {
			ImageIO.write(cracked(base, stage, grip, knot, eye), "png", TEXTURES.resolve("living_node_cracks_" + stage + ".png").toFile());
		}

		// ---- The project ----
		List<Cube> all = new ArrayList<>();
		all.addAll(grip);
		all.addAll(knot);
		all.addAll(eye);
		all.addAll(pupil);
		all.addAll(shards);
		all.addAll(motes);
		StringBuilder json = new StringBuilder();
		json.append("{\n\t\"meta\": {\"format_version\": \"4.10\", \"model_format\": \"modded_entity\", \"box_uv\": true},\n");
		json.append("\t\"name\": \"living_node\",\n\t\"modded_entity_version\": \"1.17_yarn\",\n\t\"modded_entity_flip_y\": true,\n");
		json.append("\t\"resolution\": {\"width\": ").append(W).append(", \"height\": ").append(H).append("},\n");
		json.append("\t\"elements\": [\n");
		for (int i = 0; i < all.size(); i++) {
			Cube c = all.get(i);
			json.append("\t\t{\"name\": \"").append(c.name).append("\", \"type\": \"cube\", \"uuid\": \"").append(c.uuid)
					.append("\", \"box_uv\": true, \"from\": ").append(vec(c.from)).append(", \"to\": ").append(vec(c.to))
					.append(", \"uv_offset\": [").append(c.u).append(", ").append(c.v).append("], \"origin\": ").append(vec(c.origin))
					.append(", \"rotation\": ").append(vec(c.rotation)).append(", \"mirror_uv\": false, \"inflate\": ")
					.append(num(c.inflate)).append(", \"faces\": {}}").append(i + 1 < all.size() ? ",\n" : "\n");
		}
		json.append("\t],\n\t\"outliner\": [\n").append(outline(root, "\t\t")).append("\n\t],\n");
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(base, "png", png);
		json.append("\t\"textures\": [{\"name\": \"living_node.png\", \"id\": \"0\", \"uuid\": \"").append(uuid("texture"))
				.append("\", \"folder\": \"\", \"namespace\": \"\", \"source\": \"data:image/png;base64,")
				.append(Base64.getEncoder().encodeToString(png.toByteArray())).append("\", \"width\": ").append(W)
				.append(", \"height\": ").append(H).append(", \"uv_width\": ").append(W).append(", \"uv_height\": ").append(H).append("}],\n");
		json.append("\t\"animations\": []\n}\n");
		Files.createDirectories(PROJECT.getParent());
		Files.writeString(PROJECT, json.toString());
		System.out.println("done");
	}

	// ---- Painting ----

	static BufferedImage paint(List<Cube> grip, List<Cube> knot, List<Cube> eye, List<Cube> pupil, List<Cube> shards, List<Cube> motes) {
		BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
		for (Cube c : grip) {
			faces(img, c, (face, x, y, w, h) -> bark(x, y, face == 0 ? 3 : 2));
		}
		for (Cube c : knot) {
			faces(img, c, (face, x, y, w, h) -> {
				if (face == 0) {
					// The top: a ring round the eye's socket.
					int ring = Math.min(Math.min(x, y), Math.min(w - 1 - x, h - 1 - y));
					return ring == 0 ? BARK[1] : ring == 1 ? BARK[4] : BARK[0];
				}
				return bark(x, y, y == 0 ? 4 : 2);
			});
		}
		for (Cube c : eye) {
			faces(img, c, (face, x, y, w, h) -> {
				// Dark at the rim, lit from the middle; the top (under the pupil) brightest, the upper-left pixel catching light.
				boolean rim = x == 0 || y == 0 || x == w - 1 || y == h - 1;
				boolean corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1);
				if (corner) {
					return ORB[0];
				}
				if (rim) {
					return x == 0 || y == 0 ? ORB[2] : ORB[1];
				}
				return face == 0 ? ORB[4] : (x == 1 && y == 1 ? ORB[4] : ORB[3]);
			});
		}
		for (Cube c : pupil) {
			faces(img, c, (face, x, y, w, h) -> face == 0 ? PUPIL : PUPIL_EDGE);
		}
		for (Cube c : shards) {
			faces(img, c, (face, x, y, w, h) -> face == 0 || y == 0 ? CRYSTAL_TIP : y < h / 2 ? CRYSTAL : ORB[2]);
		}
		for (Cube c : motes) {
			faces(img, c, (face, x, y, w, h) -> MOTE);
		}
		return img;
	}

	/** The parts that glow, the rest clear. */
	static BufferedImage glow(List<Cube> eye, List<Cube> pupil, List<Cube> shards, List<Cube> motes) {
		BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
		for (Cube c : eye) {
			faces(img, c, (face, x, y, w, h) -> {
				double dx = (x + 0.5) / w - 0.5, dy = (y + 0.5) / h - 0.5;
				return Math.sqrt(dx * dx + dy * dy) < 0.42 ? ORB[3] : ORB[1];
			});
		}
		for (Cube c : pupil) {
			faces(img, c, (face, x, y, w, h) -> PUPIL);
		}
		for (Cube c : shards) {
			faces(img, c, (face, x, y, w, h) -> face == 0 || y == 0 ? CRYSTAL_TIP : 0);
		}
		for (Cube c : motes) {
			faces(img, c, (face, x, y, w, h) -> MOTE);
		}
		return img;
	}

	/** The texture at crack stage 1-3: dark splits in the bark, then in the orb, then bright fissures through the orb. */
	static BufferedImage cracked(BufferedImage base, int stage, List<Cube> grip, List<Cube> knot, List<Cube> eye) {
		BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
		img.setData(base.getData());
		List<Cube> bark = new ArrayList<>(grip);
		bark.addAll(knot);
		for (Cube c : bark) {
			faces(img, c, (face, x, y, w, h) -> {
				if (w < 4 || h < 3) {
					return -1;
				}
				// A zigzag split down the face, a second from the third stage on; short ones only on the bigger faces.
				for (int k = 0; k < (stage >= 3 ? 2 : 1); k++) {
					int line = k == 0 ? w / 3 : (2 * w) / 3;
					if (x == line + (y / 2) % 2 && (stage >= 2 || y < h / 2 + 1)) {
						return CRACK;
					}
				}
				return -1;
			});
		}
		if (stage >= 2) {
			for (Cube c : eye) {
				faces(img, c, (face, x, y, w, h) -> {
					if (face != 0 && face != 3 && face != 5) {
						return -1;
					}
					boolean split = x == Math.min(w - 1, y + 1) && y > 0;
					return split ? (stage == 3 ? FISSURE : ORB_CRACK) : -1;
				});
			}
		}
		return img;
	}

	interface Painter {
		/** The colour for pixel x, y of a face (0 top, 1 bottom, 2 east, 3 north, 4 west, 5 south) of size w × h; 0 clear, -1 leave. */
		int colour(int face, int x, int y, int w, int h);
	}

	/** Paints each face of {@code c}'s box UV area (top and bottom w × d, then the four sides × h). */
	static void faces(BufferedImage img, Cube c, Painter painter) {
		int w = c.w(), h = c.h(), d = c.d(), u = c.u, v = c.v;
		int[][] rects = {{u + d, v, w, d}, {u + d + w, v, w, d}, {u, v + d, d, h}, {u + d, v + d, w, h}, {u + d + w, v + d, d, h},
				{u + d + w + d, v + d, w, h}};
		for (int f = 0; f < 6; f++) {
			int[] r = rects[f];
			for (int y = 0; y < r[3]; y++) {
				for (int x = 0; x < r[2]; x++) {
					int colour = painter.colour(f, x, y, r[2], r[3]);
					if (colour == -1) {
						continue;
					}
					img.setRGB(r[0] + x, r[1] + y, colour == 0 ? 0 : 0xFF000000 | colour);
				}
			}
		}
	}

	/** Bark: mellow streaks along its length, {@code shade} the plate's tone. */
	static int bark(int x, int y, int shade) {
		int s = shade;
		if (x % 3 == 0) {
			s--;
		}
		if ((x * 7 + y * 3) % 11 == 0) {
			s--;
		}
		return BARK[Math.max(0, Math.min(BARK.length - 1, s))];
	}

	// ---- Project helpers ----

	static Cube cube(String name, double x0, double y0, double z0, double x1, double y1, double z1, double ox, double oy, double oz,
			double rx, double ry, double rz, int u, int v, double inflate) {
		return new Cube(name, new double[] {x0, y0, z0}, new double[] {x1, y1, z1}, new double[] {ox, oy, oz}, new double[] {rx, ry, rz},
				u, v, inflate, uuid(name));
	}

	static Bone bone(String name, double ox, double oy, double oz, List<Object> children) {
		return new Bone(name, new double[] {ox, oy, oz}, children, uuid("bone:" + name));
	}

	static String outline(Bone b, String indent) {
		StringBuilder s = new StringBuilder();
		s.append(indent).append("{\"name\": \"").append(b.name).append("\", \"uuid\": \"").append(b.uuid).append("\", \"origin\": ")
				.append(vec(b.origin)).append(", \"rotation\": [0, 0, 0], \"export\": true, \"children\": [\n");
		for (int i = 0; i < b.children.size(); i++) {
			Object child = b.children.get(i);
			if (child instanceof Cube c) {
				s.append(indent).append("\t\"").append(c.uuid).append("\"");
			} else {
				s.append(outline((Bone) child, indent + "\t"));
			}
			s.append(i + 1 < b.children.size() ? ",\n" : "\n");
		}
		return s.append(indent).append("]}").toString();
	}

	/** A fixed uuid per name, so re-running gives the same file. */
	static String uuid(String name) {
		return UUID.nameUUIDFromBytes(("frostbound:living_node:" + name).getBytes()).toString();
	}

	static String vec(double[] v) {
		return "[" + num(v[0]) + ", " + num(v[1]) + ", " + num(v[2]) + "]";
	}

	static String num(double d) {
		return d == Math.rint(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%s", d);
	}
}
