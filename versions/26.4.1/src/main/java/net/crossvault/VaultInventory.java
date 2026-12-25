package net.crossvault;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A player's vault. It belongs to a player UUID, not a world, and saves
 * itself through {@link VaultStorage} whenever it changes. It also remembers
 * which world the items in each slot came from.
 *
 * There is exactly one of these per player while a world is open. Get it
 * from {@link VaultStorage#get}; never create another for the same player.
 */
public class VaultInventory extends SimpleContainer {

	/** Most worlds listed for one stack. The oldest drops off. */
	private static final int MAX_ORIGINS = 3;

	/** Items lifted out while the screen is open, so putting them back keeps their origin. */
	private static final class Taken {
		private final ItemStack item;
		private final List<String> origins;
		private int count;

		private Taken(ItemStack item, List<String> origins, int count) {
			this.item = item;
			this.origins = origins;
			this.count = count;
		}
	}

	private final MinecraftServer server;
	private final UUID ownerUuid;
	/** Items from the file that this game can't read. Written back untouched on every save. */
	private final List<CompoundTag> unreadable = new ArrayList<>();
	/** World names per slot. Empty means unknown. */
	private final List<List<String>> origins = new ArrayList<>();
	/** Contents as of the last change, to work out what was added or removed. */
	private final List<ItemStack> previous = new ArrayList<>();
	private final List<Taken> taken = new ArrayList<>();
	private int viewers = 0;
	private boolean backedUp = false;
	private boolean unsaved = false;

	VaultInventory(MinecraftServer server, UUID ownerUuid, int size) {
		super(size);
		this.server = server;
		this.ownerUuid = ownerUuid;
		for (int i = 0; i < size; i++) {
			origins.add(List.of());
			previous.add(ItemStack.EMPTY);
		}
	}

	/** Fills a slot from the vault file, without saving. */
	void load(int slot, ItemStack stack, List<String> worlds) {
		getItems().set(slot, stack);
		origins.set(slot, List.copyOf(worlds));
		previous.set(slot, stack.copy());
	}

	/** The worlds this slot's items were put in from, oldest first. Empty if unknown. */
	public List<String> getOrigins(int slot) {
		return origins.get(slot);
	}

	List<CompoundTag> unreadable() {
		return unreadable;
	}

	/** Whether the file from before this session's first change has been copied aside. */
	boolean isBackedUp() {
		return backedUp;
	}

	void setBackedUp() {
		backedUp = true;
	}

	/** True if the last save failed. */
	boolean isUnsaved() {
		return unsaved;
	}

	@Override
	public void startOpen(ContainerUser user) {
		super.startOpen(user);
		viewers++;
	}

	@Override
	public void stopOpen(ContainerUser user) {
		super.stopOpen(user);
		viewers = Math.max(0, viewers - 1);
		if (viewers == 0) {
			taken.clear();
		}
	}

	/** Closes the screen by itself if the player or world stops being allowed. */
	@Override
	public boolean stillValid(Player player) {
		return !CheatGuard.blocks(server, player);
	}

	@Override
	public void setChanged() {
		super.setChanged();
		updateOrigins();
		unsaved = !VaultStorage.save(server, ownerUuid, this);
	}

	private void updateOrigins() {
		// Removals first, so an item moved between slots is recognised.
		for (int i = 0; i < getContainerSize(); i++) {
			ItemStack before = previous.get(i);
			ItemStack now = getItem(i);
			boolean same = sameItem(before, now);
			int lost = before.getCount() - (same ? now.getCount() : 0);
			if (lost > 0 && viewers > 0) {
				taken.add(new Taken(before, origins.get(i), lost));
			}
			if (!same) {
				origins.set(i, List.of());
			}
		}
		for (int i = 0; i < getContainerSize(); i++) {
			ItemStack before = previous.get(i);
			ItemStack now = getItem(i);
			boolean same = sameItem(before, now);
			int gained = now.getCount() - (same ? before.getCount() : 0);
			if (gained > 0) {
				addOrigins(i, now, gained);
			}
			if (gained != 0 || !same) {
				previous.set(i, now.copy());
			}
		}
	}

	private void addOrigins(int slot, ItemStack stack, int count) {
		Set<String> worlds = new LinkedHashSet<>(origins.get(slot));
		for (Iterator<Taken> it = taken.iterator(); it.hasNext() && count > 0; ) {
			Taken entry = it.next();
			if (sameItem(entry.item, stack)) {
				int used = Math.min(count, entry.count);
				count -= used;
				entry.count -= used;
				worlds.addAll(entry.origins);
				if (entry.count == 0) {
					it.remove();
				}
			}
		}
		if (count > 0) {
			String world = server.getWorldData().getLevelName();
			worlds.remove(world); // re-add as the most recent
			worlds.add(world);
		}
		List<String> list = new ArrayList<>(worlds);
		origins.set(slot, List.copyOf(list.subList(Math.max(0, list.size() - MAX_ORIGINS), list.size())));
	}

	private static boolean sameItem(ItemStack a, ItemStack b) {
		return !a.isEmpty() && !b.isEmpty() && ItemStack.isSameItemSameComponents(a, b);
	}
}
