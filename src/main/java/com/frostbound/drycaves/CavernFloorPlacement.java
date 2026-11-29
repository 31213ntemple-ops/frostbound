package com.frostbound.drycaves;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.placementmodifier.PlacementModifier;
import net.minecraft.world.gen.placementmodifier.PlacementModifierType;

import java.util.Locale;
import java.util.stream.Stream;

/**
 * Placement modifier {@code frostbound:cavern_floor}: moves a position (after {@code in_square}) to the air just
 * above the Dry Forested Caves' floor in that column, or drops it if the column has no cavern or the wrong kind
 * of floor. {@code "on"}: {@code floor} (the main floor), {@code ledge} (either ledge), {@code high_ledge}, or
 * {@code any}. Reads {@link CavernShape}, so it finds the floor the carving made.
 */
public class CavernFloorPlacement extends PlacementModifier {
	public enum Surface implements StringIdentifiable {
		FLOOR, LEDGE, HIGH_LEDGE, ANY;

		public static final Codec<Surface> CODEC = StringIdentifiable.createCodec(Surface::values);

		@Override
		public String asString() {
			return name().toLowerCase(Locale.ROOT);
		}

		boolean matches(CavernShape.Tier tier) {
			return switch (this) {
				case FLOOR -> tier == CavernShape.Tier.FLOOR;
				case LEDGE -> tier.isLedge();
				case HIGH_LEDGE -> tier == CavernShape.Tier.HIGH_LEDGE;
				case ANY -> tier != CavernShape.Tier.NONE;
			};
		}
	}

	public static final MapCodec<CavernFloorPlacement> CODEC = Surface.CODEC.fieldOf("on")
			.xmap(CavernFloorPlacement::new, placement -> placement.surface);

	private final Surface surface;

	public CavernFloorPlacement(Surface surface) {
		this.surface = surface;
	}

	@Override
	public Stream<BlockPos> getPositions(FeaturePlacementContext context, Random random, BlockPos pos) {
		if (!DryCaves.generates()) {
			return Stream.empty();
		}
		CavernShape.Column column = CavernShape.of(context.getWorld(), context.getChunkGenerator()).column(pos);
		if (!this.surface.matches(column.tier())) {
			return Stream.empty();
		}
		return Stream.of(new BlockPos(pos.getX(), column.floor() + 1, pos.getZ()));
	}

	@Override
	public PlacementModifierType<?> getType() {
		return DryCaves.CAVERN_FLOOR;
	}
}
