package net.crossvault;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.RemoteSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/**
 * The vault screen: a chest of one row (key) or six (terminal) whose
 * tooltips also say which world each item came from.
 *
 * The line is only added to the copies sent to the player's screen. The real
 * items never carry it, so they stack normally and leave the vault unchanged.
 */
public class VaultMenu extends ChestMenu {

	private final VaultView view;

	public VaultMenu(int containerId, Inventory inventory, VaultView view) {
		super(view.getContainerSize() == 9 ? MenuType.GENERIC_9x1 : MenuType.GENERIC_9x6,
				containerId, inventory, view, view.getContainerSize() / 9);
		this.view = view;
	}

	private ItemStack withOrigin(int slot, ItemStack stack) {
		if (slot < 0 || slot >= view.getContainerSize() || stack.isEmpty()) {
			return stack;
		}
		List<String> worlds = view.getOrigins(slot);
		ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
		if (worlds.isEmpty() || lore.lines().size() >= ItemLore.MAX_LINES) {
			return stack;
		}
		ItemStack shown = stack.copy();
		shown.set(DataComponents.LORE, lore.withLineAdded(
				Component.translatable("tooltip.crossvault.from_world", String.join(", ", worlds))
						.withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false))));
		return shown;
	}

	@Override
	public void setSynchronizer(ContainerSynchronizer target) {
		super.setSynchronizer(new ContainerSynchronizer() {
			@Override
			public void sendInitialData(AbstractContainerMenu menu, List<ItemStack> items, ItemStack carried, int[] data) {
				List<ItemStack> shown = new ArrayList<>(items);
				for (int i = 0; i < items.size(); i++) {
					shown.set(i, withOrigin(i, items.get(i)));
				}
				target.sendInitialData(menu, shown, carried, data);
			}

			@Override
			public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {
				target.sendSlotChange(menu, slot, withOrigin(slot, stack));
			}

			@Override
			public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {
				target.sendCarriedChange(menu, stack);
			}

			@Override
			public void sendDataChange(AbstractContainerMenu menu, int id, int value) {
				target.sendDataChange(menu, id, value);
			}

			@Override
			public RemoteSlot createSlot() {
				return target.createSlot();
			}
		});
	}
}
