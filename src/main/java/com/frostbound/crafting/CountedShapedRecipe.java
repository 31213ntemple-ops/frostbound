package com.frostbound.crafting;

import com.frostbound.Frostbound;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.RecipeInputInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.RecipeManager;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.RecipeUnlocker;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.dynamic.Codecs;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A shaped crafting recipe whose slots can take more than one item: "64 acacia logs here, a heart of the safari in the
 * middle". Like vanilla's shaped recipes it can sit anywhere in the grid (a two-row pattern can shift down one) and
 * matches mirrored too. Type {@code frostbound:crafting_counted}:
 *
 * <pre>
 * {"type": "frostbound:crafting_counted", "pattern": [" A ", "ALA", " A "],
 *  "key": {"A": {"ingredient": {"tag": "minecraft:acacia_logs"}, "count": 64}, "L": {"item": "frostbound:living_wood"}},
 *  "result": {"id": "frostbound:heart_of_the_safari"}}
 * </pre>
 * A key is a plain ingredient (one item) or {@code {"ingredient": ..., "count": n}}. When several counted recipes fit
 * the grid, the one that takes the most wins ({@link #matches}). The crafting table takes one of
 * each slot as usual, and {@code mixin/crafting/CraftingResultSlotMixin} takes the rest ({@link #extraUse}). Crafters
 * can't make these ({@code CrafterBlockMixin}), and they stay out of the recipe book (its auto-fill puts in one of each).
 */
public class CountedShapedRecipe implements CraftingRecipe {
	/** An ingredient and how many of it a slot needs. */
	public record Counted(Ingredient ingredient, int count) {
		private static final Codec<Counted> FULL = RecordCodecBuilder.create(instance -> instance.group(
				Ingredient.DISALLOW_EMPTY_CODEC.fieldOf("ingredient").forGetter(Counted::ingredient),
				Codecs.POSITIVE_INT.optionalFieldOf("count", 1).forGetter(Counted::count)).apply(instance, Counted::new));
		public static final Codec<Counted> CODEC = Codec.either(FULL, Ingredient.DISALLOW_EMPTY_CODEC).xmap(
				either -> either.map(c -> c, ingredient -> new Counted(ingredient, 1)),
				c -> c.count == 1 ? com.mojang.datafixers.util.Either.right(c.ingredient) : com.mojang.datafixers.util.Either.left(c));
		public static final PacketCodec<RegistryByteBuf, Counted> PACKET_CODEC = PacketCodec.tuple(
				Ingredient.PACKET_CODEC, Counted::ingredient, PacketCodecs.VAR_INT, Counted::count, Counted::new);

		public boolean test(ItemStack stack) {
			return this.ingredient.test(stack) && stack.getCount() >= this.count;
		}
	}

	public static final RecipeSerializer<CountedShapedRecipe> SERIALIZER = Registry.register(Registries.RECIPE_SERIALIZER,
			Frostbound.id("crafting_counted"), new Serializer());

	private final String group;
	private final CraftingRecipeCategory category;
	private final List<String> pattern;
	private final Map<String, Counted> key;
	private final ItemStack result;
	private final int width;
	private final int height;
	/** The grid, row by row; null where the pattern has a space. */
	private final List<Counted> slots;
	/** Items a craft takes, all slots together. */
	private final int total;

	private static final Map<RecipeManager, List<CountedShapedRecipe>> COUNTED = new WeakHashMap<>();

	public CountedShapedRecipe(String group, CraftingRecipeCategory category, List<String> pattern, Map<String, Counted> key, ItemStack result) {
		this.group = group;
		this.category = category;
		this.pattern = List.copyOf(pattern);
		this.key = Map.copyOf(key);
		this.result = result;
		this.height = pattern.size();
		this.width = pattern.isEmpty() ? 0 : pattern.get(0).length();
		this.slots = new ArrayList<>();
		for (String row : pattern) {
			for (char c : row.toCharArray()) {
				this.slots.add(c == ' ' ? null : key.get(String.valueOf(c)));
			}
		}
		this.total = this.slots.stream().mapToInt(slot -> slot == null ? 0 : slot.count).sum();
	}

	public static void init() {
		// The static field registers the serializer.
	}

	/** What slot ({@code x}, {@code y}) of the pattern needs, or null for nothing. */
	@Nullable
	public Counted slot(int x, int y) {
		return this.slots.get(x + y * this.width);
	}

	public int width() {
		return this.width;
	}

	public int height() {
		return this.height;
	}

	/**
	 * Whether {@code input} makes this. When several counted recipes fit (Fungal Harvest I wants 4 samples a slot, II
	 * wants 10), the one that takes the most items wins, so 10 a slot makes II and 9 still makes I.
	 */
	@Override
	public boolean matches(CraftingRecipeInput input, World world) {
		if (this.orientation(input) == 0) {
			return false;
		}
		for (CountedShapedRecipe other : counted(world.getRecipeManager())) {
			if (other != this && other.total > this.total && other.orientation(input) != 0) {
				return false;
			}
		}
		return true;
	}

	/** Every counted recipe {@code manager} has (worked out once per recipe reload). */
	private static synchronized List<CountedShapedRecipe> counted(RecipeManager manager) {
		return COUNTED.computeIfAbsent(manager, m -> m.listAllOfType(RecipeType.CRAFTING).stream()
				.map(RecipeEntry::value)
				.filter(recipe -> recipe instanceof CountedShapedRecipe)
				.map(recipe -> (CountedShapedRecipe) recipe)
				.toList());
	}

	/** 1 if {@code input} matches as written, -1 mirrored, 0 not at all. */
	private int orientation(CraftingRecipeInput input) {
		if (input.getWidth() != this.width || input.getHeight() != this.height) {
			return 0;
		}
		return this.matches(input, false) ? 1 : this.matches(input, true) ? -1 : 0;
	}

	private boolean matches(CraftingRecipeInput input, boolean mirrored) {
		for (int y = 0; y < this.height; y++) {
			for (int x = 0; x < this.width; x++) {
				Counted needed = this.slot(mirrored ? this.width - 1 - x : x, y);
				ItemStack stack = input.getStackInSlot(x, y);
				if (needed == null ? !stack.isEmpty() : !needed.test(stack)) {
					return false;
				}
			}
		}
		return true;
	}

	/**
	 * How many more than one each slot of {@code input} (row by row, as trimmed) a craft takes, or null if it doesn't
	 * match.
	 */
	@Nullable
	public int[] extraUse(CraftingRecipeInput input) {
		int orientation = this.orientation(input);
		if (orientation == 0) {
			return null;
		}
		int[] extra = new int[input.getSize()];
		for (int y = 0; y < this.height; y++) {
			for (int x = 0; x < this.width; x++) {
				Counted needed = this.slot(orientation < 0 ? this.width - 1 - x : x, y);
				extra[x + y * this.width] = needed == null ? 0 : needed.count - 1;
			}
		}
		return extra;
	}

	/**
	 * The extra items to take from each slot of {@code grid} (by its own index) when the crafting result in
	 * {@code resultInventory} is taken, or null when that result isn't a counted recipe's.
	 */
	@Nullable
	public static int[] extraUse(Inventory resultInventory, RecipeInputInventory grid) {
		if (!(resultInventory instanceof RecipeUnlocker unlocker)) {
			return null;
		}
		RecipeEntry<?> last = unlocker.getLastRecipe();
		if (last == null || !(last.value() instanceof CountedShapedRecipe recipe)) {
			return null;
		}
		CraftingRecipeInput.Positioned positioned = grid.createPositionedRecipeInput();
		CraftingRecipeInput input = positioned.input();
		int[] trimmed = recipe.extraUse(input);
		if (trimmed == null) {
			return null;
		}
		int[] extra = new int[grid.size()];
		for (int y = 0; y < input.getHeight(); y++) {
			for (int x = 0; x < input.getWidth(); x++) {
				extra[x + positioned.left() + (y + positioned.top()) * grid.getWidth()] = trimmed[x + y * input.getWidth()];
			}
		}
		return extra;
	}

	@Override
	public ItemStack craft(CraftingRecipeInput input, RegistryWrapper.WrapperLookup lookup) {
		return this.result.copy();
	}

	@Override
	public boolean fits(int width, int height) {
		return width >= this.width && height >= this.height;
	}

	@Override
	public ItemStack getResult(RegistryWrapper.WrapperLookup lookup) {
		return this.result;
	}

	@Override
	public DefaultedList<Ingredient> getIngredients() {
		DefaultedList<Ingredient> list = DefaultedList.ofSize(this.slots.size(), Ingredient.EMPTY);
		for (int i = 0; i < this.slots.size(); i++) {
			if (this.slots.get(i) != null) {
				list.set(i, this.slots.get(i).ingredient);
			}
		}
		return list;
	}

	@Override
	public boolean isIgnoredInRecipeBook() {
		return true;
	}

	@Override
	public String getGroup() {
		return this.group;
	}

	@Override
	public CraftingRecipeCategory getCategory() {
		return this.category;
	}

	@Override
	public RecipeSerializer<?> getSerializer() {
		return SERIALIZER;
	}

	private static DataResult<CountedShapedRecipe> validate(String group, CraftingRecipeCategory category, List<String> pattern,
			Map<String, Counted> key, ItemStack result) {
		if (pattern.isEmpty() || pattern.size() > 3) {
			return DataResult.error(() -> "a pattern has 1 to 3 rows");
		}
		int width = pattern.get(0).length();
		for (String row : pattern) {
			if (row.length() != width || width < 1 || width > 3) {
				return DataResult.error(() -> "pattern rows are 1 to 3 wide and all the same: " + pattern);
			}
			if (pattern.stream().allMatch(String::isBlank)) {
				return DataResult.error(() -> "an empty pattern");
			}
			for (char c : row.toCharArray()) {
				if (c != ' ' && !key.containsKey(String.valueOf(c))) {
					return DataResult.error(() -> "'" + c + "' isn't in the key");
				}
			}
		}
		for (String k : key.keySet()) {
			if (k.length() != 1 || k.equals(" ")) {
				return DataResult.error(() -> "keys are single characters (not a space): '" + k + "'");
			}
		}
		return DataResult.success(new CountedShapedRecipe(group, category, trim(pattern), key, result));
	}

	/** The pattern without its empty rows and columns round the edge (as vanilla's shaped recipes), so it fits anywhere. */
	static List<String> trim(List<String> pattern) {
		int width = pattern.get(0).length();
		int top = 0, bottom = pattern.size() - 1, left = 0, right = width - 1;
		while (top <= bottom && pattern.get(top).isBlank()) {
			top++;
		}
		while (bottom >= top && pattern.get(bottom).isBlank()) {
			bottom--;
		}
		List<String> rows = pattern.subList(top, bottom + 1);
		while (left <= right && column(rows, left).isBlank()) {
			left++;
		}
		while (right >= left && column(rows, right).isBlank()) {
			right--;
		}
		List<String> trimmed = new ArrayList<>();
		for (String row : rows) {
			trimmed.add(row.substring(left, right + 1));
		}
		return trimmed;
	}

	private static String column(List<String> rows, int x) {
		StringBuilder column = new StringBuilder();
		for (String row : rows) {
			column.append(row.charAt(x));
		}
		return column.toString();
	}

	public static class Serializer implements RecipeSerializer<CountedShapedRecipe> {
		private record Raw(String group, CraftingRecipeCategory category, List<String> pattern, Map<String, Counted> key, ItemStack result) {}

		private static final MapCodec<CountedShapedRecipe> CODEC = RecordCodecBuilder.<Raw>mapCodec(instance -> instance.group(
				Codec.STRING.optionalFieldOf("group", "").forGetter(Raw::group),
				CraftingRecipeCategory.CODEC.optionalFieldOf("category", CraftingRecipeCategory.MISC).forGetter(Raw::category),
				Codec.STRING.listOf().fieldOf("pattern").forGetter(Raw::pattern),
				Codec.unboundedMap(Codec.STRING, Counted.CODEC).fieldOf("key").forGetter(Raw::key),
				ItemStack.VALIDATED_CODEC.fieldOf("result").forGetter(Raw::result)).apply(instance, Raw::new))
				.flatXmap(raw -> validate(raw.group, raw.category, raw.pattern, raw.key, raw.result),
						recipe -> DataResult.success(new Raw(recipe.group, recipe.category, recipe.pattern, recipe.key, recipe.result)));

		private static final PacketCodec<RegistryByteBuf, CountedShapedRecipe> PACKET_CODEC = PacketCodec.tuple(
				PacketCodecs.STRING, r -> r.group,
				CraftingRecipeCategory.PACKET_CODEC, r -> r.category,
				PacketCodecs.STRING.collect(PacketCodecs.toList()), r -> r.pattern,
				PacketCodecs.map(HashMap::new, PacketCodecs.STRING, Counted.PACKET_CODEC), r -> new HashMap<>(r.key),
				ItemStack.PACKET_CODEC, r -> r.result,
				CountedShapedRecipe::new);

		@Override
		public MapCodec<CountedShapedRecipe> codec() {
			return CODEC;
		}

		@Override
		public PacketCodec<RegistryByteBuf, CountedShapedRecipe> packetCodec() {
			return PACKET_CODEC;
		}
	}
}
