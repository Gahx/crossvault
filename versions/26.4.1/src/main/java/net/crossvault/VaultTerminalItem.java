package net.crossvault;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

/** The Vault Terminal's item form; only here to add its tooltip line (blocks no longer have one). */
public class VaultTerminalItem extends BlockItem {

	public VaultTerminalItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public void appendHoverText(ItemStack itemStack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> builder, TooltipFlag tooltipFlag) {
		builder.accept(Component.translatable("block.crossvault.vault_terminal.desc")
				.withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
	}
}
