package com.frostbound.altar;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What's been laid on an altar toward each player's next offering: per player, item → count. Saved with the block and
 * sent to clients (every player's, so each client draws its own player's).
 */
public class AncientAltarBlockEntity extends BlockEntity {
	private final Map<UUID, Object2IntLinkedOpenHashMap<Item>> offered = new HashMap<>();

	public AncientAltarBlockEntity(BlockPos pos, BlockState state) {
		super(AncientAltar.ANCIENT_ALTAR_ENTITY, pos, state);
	}

	/** How many of {@code item} {@code player} has laid here. */
	public int offered(UUID player, Item item) {
		Object2IntLinkedOpenHashMap<Item> mine = this.offered.get(player);
		return mine == null ? 0 : mine.getInt(item);
	}

	/** Everything {@code player} has laid here (a copy). */
	public Map<Item, Integer> offered(UUID player) {
		Object2IntLinkedOpenHashMap<Item> mine = this.offered.get(player);
		return mine == null ? Map.of() : new java.util.LinkedHashMap<>(mine);
	}

	void add(UUID player, Item item, int count) {
		this.offered.computeIfAbsent(player, p -> new Object2IntLinkedOpenHashMap<>()).addTo(item, count);
		this.changed();
	}

	/** Takes back all of {@code item} {@code player} laid here; how many that was. */
	int takeBack(UUID player, Item item) {
		Object2IntLinkedOpenHashMap<Item> mine = this.offered.get(player);
		if (mine == null) {
			return 0;
		}
		int count = mine.removeInt(item);
		if (mine.isEmpty()) {
			this.offered.remove(player);
		}
		this.changed();
		return count;
	}

	/** Everything everyone laid here, cleared (for when the altar goes). */
	Map<UUID, Map<Item, Integer>> clear() {
		Map<UUID, Map<Item, Integer>> all = new HashMap<>();
		this.offered.forEach((player, items) -> all.put(player, new java.util.LinkedHashMap<>(items)));
		this.offered.clear();
		this.changed();
		return all;
	}

	/** Uses up {@code player}'s offering (it's been made). */
	void consume(UUID player) {
		this.offered.remove(player);
		this.changed();
	}

	private void changed() {
		this.markDirty();
		if (this.world != null && !this.world.isClient) {
			this.world.updateListeners(this.pos, this.getCachedState(), this.getCachedState(), net.minecraft.block.Block.NOTIFY_LISTENERS);
		}
	}

	@Override
	protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
		super.writeNbt(nbt, registries);
		NbtList players = new NbtList();
		this.offered.forEach((player, items) -> {
			NbtCompound entry = new NbtCompound();
			entry.putUuid("player", player);
			NbtList list = new NbtList();
			for (Object2IntMap.Entry<Item> e : items.object2IntEntrySet()) {
				NbtCompound item = new NbtCompound();
				item.putString("id", Registries.ITEM.getId(e.getKey()).toString());
				item.putInt("count", e.getIntValue());
				list.add(item);
			}
			entry.put("items", list);
			players.add(entry);
		});
		nbt.put("offered", players);
	}

	@Override
	protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
		super.readNbt(nbt, registries);
		this.offered.clear();
		NbtList players = nbt.getList("offered", NbtElement.COMPOUND_TYPE);
		for (int i = 0; i < players.size(); i++) {
			NbtCompound entry = players.getCompound(i);
			if (!entry.containsUuid("player")) {
				continue;
			}
			Object2IntLinkedOpenHashMap<Item> items = new Object2IntLinkedOpenHashMap<>();
			NbtList list = entry.getList("items", NbtElement.COMPOUND_TYPE);
			for (int j = 0; j < list.size(); j++) {
				NbtCompound item = list.getCompound(j);
				Identifier id = Identifier.tryParse(item.getString("id"));
				if (id != null && Registries.ITEM.containsId(id) && item.getInt("count") > 0) {
					items.put(Registries.ITEM.get(id), item.getInt("count"));
				}
			}
			if (!items.isEmpty()) {
				this.offered.put(entry.getUuid("player"), items);
			}
		}
	}

	@Override
	public Packet<ClientPlayPacketListener> toUpdatePacket() {
		return BlockEntityUpdateS2CPacket.create(this);
	}

	@Override
	public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
		return this.createNbt(registries);
	}
}
