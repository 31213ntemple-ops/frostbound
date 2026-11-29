import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Generates the Dry Forested Caves' item textures (run from the project root):
 *
 * <pre>
 *   java tools/DryCavesTextures.java
 * </pre>
 *
 *  (Compressed Coal is drawn in CaveItemArt.java.)
 *  - item/wither_staff: a dark wooden staff with gold bands and a wither skull on top, soul-blue eyes.
 *
 * Pixel grids share one palette ({@link #PALETTE}); deterministic, so running it again gives the same files.
 */
public class DryCavesTextures {
	static final Path OUT = Path.of("src/main/resources/assets/frostbound/textures");

	static final Map<Character, Integer> PALETTE = Map.ofEntries(
			// Coal: near-black outline, dark body, greys towards the light, a pale glint, embers.
			Map.entry('k', 0xFF121212),
			Map.entry('c', 0xFF242424),
			Map.entry('m', 0xFF363636),
			Map.entry('h', 0xFF555555),
			Map.entry('g', 0xFF8C877D),
			Map.entry('e', 0xFFB4461A),
			Map.entry('E', 0xFFE8862E),
			// Staff: dark wood, gold bands.
			Map.entry('d', 0xFF2A221E),
			Map.entry('D', 0xFF4A3C32),
			Map.entry('y', 0xFFE8C14A),
			Map.entry('Y', 0xFFA8822A),
			// The skull: black, greys, soul-blue eyes.
			Map.entry('s', 0xFF2C2C2C),
			Map.entry('S', 0xFF4C4C4C),
			Map.entry('b', 0xFF3FCFD6),
			Map.entry('B', 0xFFA4F6F2));

	static final String[] WITHER_STAFF = {
			"................",
			"..........kkkk..",
			".........kSSSsk.",
			"........ksBSBsk.",
			"........kSbSbsk.",
			"........kSSSSsk.",
			".........ksksk..",
			"........yYkk....",
			".......DyY......",
			"......Dd........",
			".....yY.........",
			"....Dd..........",
			"...Dd...........",
			"..yY............",
			".Dd.............",
			".d.............."};

	public static void main(String[] args) throws Exception {
		write(grid(WITHER_STAFF), "item/wither_staff.png");
	}

	static BufferedImage grid(String[] rows) {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			String row = rows[y];
			if (row.length() != 16) {
				throw new IllegalArgumentException("row " + y + " is " + row.length() + " wide: " + row);
			}
			for (int x = 0; x < 16; x++) {
				char c = row.charAt(x);
				if (c != '.') {
					Integer argb = PALETTE.get(c);
					if (argb == null) {
						throw new IllegalArgumentException("no colour for '" + c + "'");
					}
					image.setRGB(x, y, argb);
				}
			}
		}
		return image;
	}

	static void write(BufferedImage image, String path) throws Exception {
		Path file = OUT.resolve(path);
		Files.createDirectories(file.getParent());
		ImageIO.write(image, "png", file.toFile());
		System.out.println("wrote " + file);
	}
}
