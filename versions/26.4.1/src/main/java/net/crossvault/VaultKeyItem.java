package net.crossvault;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Right-click (use) this item to open one row of your cross-world vault from
 * anywhere. The full vault takes a Vault Terminal, which is also where a
 * key's row is changed: sneak + right-click the terminal with the key.
 */
public class VaultKeyItem extends Item {

	public static final int VAULT_ROWS = 6; // 54 slots, same as a double chest
	public static final int VAULT_SIZE = VAULT_ROWS * 9;

	public VaultKeyItem(Properties properties) {
		super(properties);
	}

	/** The row this key opens, counting from 1 at the top of the vault. */
	public static int getRow(ItemStack key) {
		return key.getOrDefault(ModItems.KEY_ROW, 1);
	}

	/** Moves the key on to the next row, wrapping round, and returns it. */
	static int nextRow(ItemStack key) {
		int row = getRow(key) % VAULT_ROWS + 1;
		key.set(ModItems.KEY_ROW, row);
		return row;
	}

	@Override
	public Component getName(ItemStack stack) {
		return Component.translatable("item.crossvault.vault_key.with_row", getRow(stack));
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> builder, TooltipFlag tooltipFlag) {
		builder.accept(Component.translatable("item.crossvault.vault_key.desc")
				.withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
		builder.accept(Component.translatable("item.crossvault.vault_key.hint")
				.withStyle(ChatFormatting.GRAY));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer) {
			MinecraftServer server = serverPlayer.level().getServer();
			VaultInventory vault = openFor(server, player, player.getUUID());
			if (vault != null) {
				int row = getRow(player.getItemInHand(hand));
				serverPlayer.openMenu(new SimpleMenuProvider(
						(containerId, inventory, p) -> new VaultMenu(containerId, inventory, VaultView.row(vault, row)),
						Component.translatable("container.crossvault.vault.row", row)));
			}
		}
		return InteractionResult.SUCCESS;
	}

	/** The owner's vault, or null after telling the player why it won't open. */
	@Nullable
	static VaultInventory openFor(MinecraftServer server, Player player, UUID owner) {
		VaultInventory vault = CheatGuard.blocks(server, player) ? null : VaultStorage.get(server, owner);
		if (vault == null) {
			VaultStorage.Problem problem = VaultStorage.getProblem(server, owner);
			if (problem == null) {
				problem = VaultStorage.Problem.CHEATS; // only this player is in creative
			}
			player.sendOverlayMessage(Component.translatable(problem.messageKey()).withStyle(ChatFormatting.RED));
		}
		return vault;
	}
}
