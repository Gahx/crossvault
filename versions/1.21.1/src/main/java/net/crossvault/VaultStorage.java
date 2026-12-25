package net.crossvault;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Loads, shares and saves the per-player vaults.
 *
 * Vaults live under the game directory, in a folder that sits ALONGSIDE
 * "saves" rather than inside any one save:
 *
 *   .minecraft/
 *     saves/WorldA/, saves/WorldB/, ...
 *     crossvault_data/
 *       &lt;player-uuid&gt;.dat       - the vault
 *       &lt;player-uuid&gt;.dat_old   - copy from before this world session's first change
 *
 * so every world opened from that install sees the same vault.
 *
 * Three rules keep items safe:
 *
 *  1. ONE live inventory per player. The key, every terminal and every open
 *     GUI use the same {@link VaultInventory} object. Never hand out copies:
 *     a stale copy that gets saved later duplicates or erases items.
 *  2. Items that can't be read (say, from a mod that was removed) are kept in
 *     the file as they were, and come back once they can be read again.
 *  3. A file that can't be trusted - damaged, or written by a newer Minecraft
 *     - locks the vault. It is never treated as empty and never overwritten.
 *
 * Everything here runs on the server thread.
 */
public final class VaultStorage {

	/** Why a vault can't be opened. */
	public enum Problem {
		DAMAGED("container.crossvault.vault.damaged"),
		NEWER_VERSION("container.crossvault.vault.newer_version"),
		CHEATS("container.crossvault.vault.cheats");

		private final String messageKey;

		Problem(String messageKey) {
			this.messageKey = messageKey;
		}

		public String messageKey() {
			return messageKey;
		}
	}

	private static final String ITEMS_KEY = "Items";
	private static final String UNREADABLE_KEY = "UnreadableItems";
	private static final String SLOT_KEY = "Slot";
	/** Names of the worlds an item came from. Sits beside the slot number, not in the item itself. */
	private static final String WORLDS_KEY = "CrossVaultWorlds";
	private static final String DATA_VERSION_KEY = "DataVersion";
	/** Data version of Minecraft 1.20.1, which the first release of this mod targeted. */
	private static final int LEGACY_DATA_VERSION = 3465;

	private static final Path DATA_DIR = FabricLoader.getInstance()
			.getGameDir()
			.resolve("crossvault_data");

	/** The one live inventory for each vault used since this world was opened. */
	private static final Map<UUID, VaultInventory> LIVE = new HashMap<>();
	/** Vaults that couldn't be opened, so the file isn't re-read every tick. */
	private static final Map<UUID, Problem> LOCKED = new HashMap<>();

	private VaultStorage() {
	}

	public static void initialize() {
		// Items hold on to the registries of the world they were loaded in, so
		// live vaults must not outlast it. By this point the players are gone
		// and the world is saved, so nothing is still using them.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> unloadAll());
	}

	/**
	 * The player's vault, or null if it can't be opened safely (see
	 * {@link #getProblem}). Always the same object while a world is open.
	 */
	@Nullable
	public static VaultInventory get(MinecraftServer server, UUID uuid) {
		if (CheatGuard.isExcluded(server)) {
			return null;
		}
		VaultInventory live = LIVE.get(uuid);
		if (live != null) {
			return live;
		}
		if (LOCKED.containsKey(uuid)) {
			return null;
		}
		try {
			VaultInventory vault = read(server, uuid);
			if (vault != null) {
				LIVE.put(uuid, vault);
			}
			return vault;
		} catch (Exception e) {
			// Broken NBT surfaces as several different exception types.
			LOCKED.put(uuid, Problem.DAMAGED);
			CrossVaultMod.LOGGER.error("[CrossVault] Can't read {}. The vault is locked and the file has been left alone. "
					+ "To go back to the last backup, close the game and replace it with {}", fileFor(uuid), backupFor(uuid), e);
			return null;
		}
	}

	/** Why {@link #get} returned null for this player, or null if their vault is fine. */
	@Nullable
	public static Problem getProblem(MinecraftServer server, UUID uuid) {
		return CheatGuard.isExcluded(server) ? Problem.CHEATS : LOCKED.get(uuid);
	}

	/** Forgets every loaded vault. Changes are saved as they happen; this only retries saves that failed. */
	public static void unloadAll() {
		for (VaultInventory vault : LIVE.values()) {
			if (vault.isUnsaved()) {
				vault.setChanged();
			}
		}
		LIVE.clear();
		LOCKED.clear();
	}

	private static Path fileFor(UUID uuid) {
		return DATA_DIR.resolve(uuid + ".dat");
	}

	private static Path backupFor(UUID uuid) {
		return DATA_DIR.resolve(uuid + ".dat_old");
	}

	private static int currentDataVersion() {
		return SharedConstants.getCurrentVersion().getDataVersion().getVersion();
	}

	// ---- Reading ----

	@Nullable
	private static VaultInventory read(MinecraftServer server, UUID uuid) throws IOException {
		VaultInventory vault = new VaultInventory(server, uuid, VaultKeyItem.VAULT_SIZE);
		Path file = fileFor(uuid);
		if (!Files.exists(file)) {
			return vault;
		}
		CompoundTag root = NbtIo.read(file);
		if (root == null) {
			throw new IOException("No data in " + file);
		}

		int fileVersion = root.contains(DATA_VERSION_KEY, Tag.TAG_ANY_NUMERIC) ? root.getInt(DATA_VERSION_KEY) : LEGACY_DATA_VERSION;
		int current = currentDataVersion();
		if (fileVersion > current) {
			// Minecraft can't convert items backwards, so opening it could only lose things.
			LOCKED.put(uuid, Problem.NEWER_VERSION);
			CrossVaultMod.LOGGER.warn("[CrossVault] Vault {} was last saved by a newer Minecraft (data version {}, this is {}), so it stays locked here",
					uuid, fileVersion, current);
			return null;
		}
		if (fileVersion < current) {
			CrossVaultMod.LOGGER.info("[CrossVault] Upgrading vault {} from data version {} to {}", uuid, fileVersion, current);
		}

		DynamicOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		List<CompoundTag> displaced = new ArrayList<>();
		readItems(root.getList(ITEMS_KEY, Tag.TAG_COMPOUND), fileVersion, ops, vault, displaced);
		// Try these again too: the mod they came from may be back.
		readItems(root.getList(UNREADABLE_KEY, Tag.TAG_COMPOUND), fileVersion, ops, vault, displaced);

		// Readable, but their slot was taken (or doesn't exist): use any free one.
		for (CompoundTag tag : displaced) {
			ItemStack stack = parse(ops, tag).orElse(ItemStack.EMPTY);
			int free = firstEmptySlot(vault);
			if (free >= 0) {
				vault.load(free, stack, readWorlds(tag));
			} else {
				vault.unreadable().add(tag);
			}
		}

		if (!vault.unreadable().isEmpty()) {
			CrossVaultMod.LOGGER.warn("[CrossVault] {} item(s) in vault {} can't be shown right now (is a mod missing?). They're kept in the file.",
					vault.unreadable().size(), uuid);
		}
		return vault;
	}

	private static void readItems(ListTag list, int fileVersion, DynamicOps<Tag> ops, VaultInventory vault, List<CompoundTag> displaced) {
		for (int i = 0; i < list.size(); i++) {
			CompoundTag tag = upgradeItem(list.getCompound(i), fileVersion);
			Optional<ItemStack> stack = parse(ops, tag);
			int slot = tag.getByte(SLOT_KEY) & 255;
			if (stack.isEmpty()) {
				vault.unreadable().add(tag);
			} else if (slot < vault.getContainerSize() && vault.getItem(slot).isEmpty()) {
				vault.load(slot, stack.get(), readWorlds(tag));
			} else {
				displaced.add(tag);
			}
		}
	}

	private static List<String> readWorlds(CompoundTag tag) {
		ListTag list = tag.getList(WORLDS_KEY, Tag.TAG_STRING);
		List<String> worlds = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			worlds.add(list.getString(i));
		}
		return worlds;
	}

	/** Only a complete success counts: a partly read item would lose whatever failed. */
	private static Optional<ItemStack> parse(DynamicOps<Tag> ops, CompoundTag tag) {
		return ItemStack.CODEC.parse(ops, tag).result().filter(stack -> !stack.isEmpty());
	}

	/** Runs an item saved by an older Minecraft through the game's own data fixer. */
	private static CompoundTag upgradeItem(CompoundTag item, int fileVersion) {
		int current = currentDataVersion();
		if (fileVersion >= current) {
			return item;
		}
		// Keep our own data out of the fixer's hands and put it back afterwards.
		Tag worlds = item.get(WORLDS_KEY);
		byte slot = item.getByte(SLOT_KEY);
		Tag fixed = DataFixers.getDataFixer()
				.update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, item), fileVersion, current)
				.getValue();
		if (!(fixed instanceof CompoundTag fixedItem)) {
			throw new IllegalStateException("Couldn't upgrade vault item " + item);
		}
		fixedItem.putByte(SLOT_KEY, slot);
		if (worlds != null) {
			fixedItem.put(WORLDS_KEY, worlds);
		}
		return fixedItem;
	}

	private static int firstEmptySlot(VaultInventory vault) {
		for (int i = 0; i < vault.getContainerSize(); i++) {
			if (vault.getItem(i).isEmpty()) {
				return i;
			}
		}
		return -1;
	}

	// ---- Writing ----

	/** Writes the vault to disk. Called by {@link VaultInventory} on every change. */
	static boolean save(MinecraftServer server, UUID uuid, VaultInventory vault) {
		try {
			DynamicOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			ListTag items = new ListTag();
			for (int i = 0; i < vault.getContainerSize(); i++) {
				ItemStack stack = vault.getItem(i);
				if (stack.isEmpty()) {
					continue;
				}
				Tag encoded = ItemStack.CODEC.encodeStart(ops, stack)
						.resultOrPartial(error -> CrossVaultMod.LOGGER.error("[CrossVault] Problem saving {}: {}", stack, error))
						.orElse(null);
				if (encoded instanceof CompoundTag tag) {
					tag.putByte(SLOT_KEY, (byte) i);
					if (!vault.getOrigins(i).isEmpty()) {
						ListTag worlds = new ListTag();
						vault.getOrigins(i).forEach(world -> worlds.add(StringTag.valueOf(world)));
						tag.put(WORLDS_KEY, worlds);
					}
					items.add(tag);
				}
			}

			CompoundTag root = new CompoundTag();
			root.put(ITEMS_KEY, items);
			if (!vault.unreadable().isEmpty()) {
				ListTag unreadable = new ListTag();
				vault.unreadable().forEach(tag -> unreadable.add(tag.copy()));
				root.put(UNREADABLE_KEY, unreadable);
			}
			root.putInt(DATA_VERSION_KEY, currentDataVersion());

			Files.createDirectories(DATA_DIR);
			Path file = fileFor(uuid);
			if (!vault.isBackedUp()) {
				if (Files.exists(file)) {
					Files.copy(file, backupFor(uuid), StandardCopyOption.REPLACE_EXISTING);
				}
				vault.setBackedUp();
			}
			// Write next to it and swap, so a crash mid-write can't leave half a file.
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			NbtIo.write(root, tmp);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			return true;
		} catch (IOException e) {
			CrossVaultMod.LOGGER.error("[CrossVault] Failed to save vault {}; will retry on the next change", uuid, e);
			return false;
		}
	}

	// ---- Used by the Vault Terminal ----

	/** True if the vault has nothing to show, or can't be opened. */
	public static boolean isEmpty(MinecraftServer server, UUID uuid) {
		VaultInventory vault = get(server, uuid);
		return vault == null || vault.isEmpty();
	}

	/**
	 * Merges the stack into the vault: existing partial stacks first, then
	 * empty slots from the bottom up, so farms leave the top rows free for
	 * keys (new ones open row 1). The stack passed in isn't modified.
	 *
	 * @return whatever couldn't fit (ItemStack.EMPTY if it all fit). That's
	 *         everything if the vault is locked.
	 */
	public static ItemStack insertStack(MinecraftServer server, UUID uuid, ItemStack stack) {
		if (stack.isEmpty()) {
			return ItemStack.EMPTY;
		}
		VaultInventory vault = get(server, uuid);
		if (vault == null) {
			return stack;
		}

		ItemStack remainder = stack.copy();
		for (int i = 0; i < vault.getContainerSize() && !remainder.isEmpty(); i++) {
			ItemStack slotStack = vault.getItem(i);
			if (!slotStack.isEmpty() && ItemStack.isSameItemSameComponents(slotStack, remainder)) {
				int move = Math.min(slotStack.getMaxStackSize() - slotStack.getCount(), remainder.getCount());
				if (move > 0) {
					slotStack.grow(move);
					remainder.shrink(move);
				}
			}
		}
		for (int i = vault.getContainerSize() - 1; i >= 0 && !remainder.isEmpty(); i--) {
			if (vault.getItem(i).isEmpty()) {
				vault.getItems().set(i, remainder.split(remainder.getMaxStackSize()));
			}
		}

		if (remainder.getCount() != stack.getCount()) {
			vault.setChanged(); // one save for the whole deposit
		}
		return remainder;
	}

	/**
	 * Takes the first stack matching the filter out of the vault, whole.
	 *
	 * @param filter the item to look for, or null for anything.
	 * @return the removed stack, or ItemStack.EMPTY if nothing matched.
	 */
	public static ItemStack extractFirstStack(MinecraftServer server, UUID uuid, @Nullable Item filter) {
		VaultInventory vault = get(server, uuid);
		if (vault == null) {
			return ItemStack.EMPTY;
		}
		for (int i = 0; i < vault.getContainerSize(); i++) {
			ItemStack stack = vault.getItem(i);
			if (!stack.isEmpty() && (filter == null || stack.is(filter))) {
				vault.setItem(i, ItemStack.EMPTY);
				return stack;
			}
		}
		return ItemStack.EMPTY;
	}
}
