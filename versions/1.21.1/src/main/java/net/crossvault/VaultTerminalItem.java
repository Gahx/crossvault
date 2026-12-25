package net.crossvault;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** The Vault Terminal's item form; only here to add its tooltip line. */
public class VaultTerminalItem extends BlockItem {

	public VaultTerminalItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext context, List<Component> tooltip,
			TooltipFlag tooltipFlag) {
		tooltip.add(Component.translatable("block.crossvault.vault_terminal.desc")
				.withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
	}
}
