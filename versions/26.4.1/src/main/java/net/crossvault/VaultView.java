package net.crossvault;

import net.minecraft.world.Container;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * What a vault screen is opened on: the whole vault for a terminal, or one
 * row of it for a key. It passes everything straight through to the shared
 * vault and holds no items itself. A terminal is also told when its screen
 * opens and closes, so it can animate.
 */
public class VaultView implements Container {

	private final VaultInventory vault;
	private final int firstSlot;
	private final int size;
	@Nullable
	private final VaultTerminalBlockEntity terminal;

	private VaultView(VaultInventory vault, int firstSlot, int size, @Nullable VaultTerminalBlockEntity terminal) {
		this.vault = vault;
		this.firstSlot = firstSlot;
		this.size = size;
		this.terminal = terminal;
	}

	/** All 54 slots, as seen from a terminal. */
	public static VaultView whole(VaultInventory vault, VaultTerminalBlockEntity terminal) {
		return new VaultView(vault, 0, vault.getContainerSize(), terminal);
	}

	/** One row of nine, as seen through a key. Rows count from 1 at the top. */
	public static VaultView row(VaultInventory vault, int row) {
		return new VaultView(vault, (row - 1) * 9, 9, null);
	}

	/** The worlds the items in this slot came from. */
	public List<String> getOrigins(int slot) {
		return vault.getOrigins(firstSlot + slot);
	}

	@Override
	public void startOpen(ContainerUser user) {
		vault.startOpen(user);
		if (terminal != null) {
			terminal.onViewerOpened(user);
		}
	}

	@Override
	public void stopOpen(ContainerUser user) {
		vault.stopOpen(user);
		if (terminal != null) {
			terminal.onViewerClosed(user);
		}
	}

	@Override
	public int getContainerSize() {
		return size;
	}

	@Override
	public boolean isEmpty() {
		for (int i = 0; i < size; i++) {
			if (!getItem(i).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	@Override
	public ItemStack getItem(int slot) {
		return vault.getItem(firstSlot + slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		return vault.removeItem(firstSlot + slot, count);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return vault.removeItemNoUpdate(firstSlot + slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		vault.setItem(firstSlot + slot, stack);
	}

	@Override
	public void setChanged() {
		vault.setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return vault.stillValid(player);
	}

	@Override
	public void clearContent() {
		for (int i = 0; i < size; i++) {
			vault.setItem(firstSlot + i, ItemStack.EMPTY);
		}
	}
}
