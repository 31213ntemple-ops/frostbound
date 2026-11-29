package com.frostbound.client.alpha;

import com.frostbound.Frostbound;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Ash-grey copies of wolf coats, for the Siphon (phase 3): a drained wolf has its own coat faded into
 * this copy (PackWolfRenderer's drain layer), so the colour visibly leaves it. Made at runtime from
 * whatever coat the wolf wears, so every vanilla and modded wolf variant drains, not just the ones we
 * know of. Each copy keeps the coat's shading (its brightness) but none of its colour, lifted towards a
 * cold pale grey, like ash or frost-bitten fur.
 */
public final class DrainedTextures {
	private static final Map<Identifier, Identifier> ASH = new HashMap<>();

	private DrainedTextures() {}

	/** The ash copy of coat {@code source} (made the first time it's asked for); the coat itself if it can't be read. */
	public static Identifier ash(Identifier source) {
		return ASH.computeIfAbsent(source, DrainedTextures::make);
	}

	private static Identifier make(Identifier source) {
		Identifier out = Frostbound.id("drained/" + source.getNamespace() + "/" + source.getPath());
		MinecraftClient client = MinecraftClient.getInstance();
		try (InputStream in = client.getResourceManager().getResource(source).orElseThrow().getInputStream();
				NativeImage coat = NativeImage.read(in)) {
			NativeImage ash = new NativeImage(coat.getWidth(), coat.getHeight(), true);
			for (int y = 0; y < coat.getHeight(); y++) {
				for (int x = 0; x < coat.getWidth(); x++) {
					ash.setColor(x, y, ashen(coat.getColor(x, y)));
				}
			}
			client.getTextureManager().registerTexture(out, new NativeImageBackedTexture(ash));
			return out;
		} catch (Exception e) {
			Frostbound.LOGGER.warn("Couldn't make a drained copy of {}", source, e);
			return source;
		}
	}

	/** One pixel (NativeImage's ABGR): its brightness kept, its colour gone, lifted towards a cold pale grey. */
	static int ashen(int abgr) {
		int a = abgr >>> 24;
		int b = (abgr >> 16) & 255;
		int g = (abgr >> 8) & 255;
		int r = abgr & 255;
		double lum = 0.299 * r + 0.587 * g + 0.114 * b;
		int v = (int) Math.round(lum * 0.55 + 100);
		int rr = clamp(v - 6);
		int gg = clamp(v - 2);
		int bb = clamp(v + 8);
		return a << 24 | bb << 16 | gg << 8 | rr;
	}

	private static int clamp(int c) {
		return Math.max(0, Math.min(255, c));
	}
}
