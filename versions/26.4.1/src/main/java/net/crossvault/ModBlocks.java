package net.crossvault;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.crossvault.compat.TerminalSounds;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.Set;

public final class ModBlocks {

	public static final ResourceKey<Block> VAULT_TERMINAL_ID = ResourceKey.create(Registries.BLOCK, CrossVaultMod.id("vault_terminal"));
	public static final ResourceKey<Item> VAULT_TERMINAL_ITEM_ID = ResourceKey.create(Registries.ITEM, CrossVaultMod.id("vault_terminal"));

	public static final VaultTerminalBlock VAULT_TERMINAL = Registry.register(BuiltInRegistries.BLOCK, VAULT_TERMINAL_ID,
			new VaultTerminalBlock(TerminalSounds.apply(BlockBehaviour.Properties.of())
					.setId(VAULT_TERMINAL_ID)
					.strength(50.0f, 1200.0f)
					.requiresCorrectToolForDrops()
					.lightLevel(state -> 7)
					// Critical for redstone behaviour: a lever attached to this
					// block strongly powers it, and a conductor block re-emits that
					// power to all its neighbours - including a hopper directly
					// below, which vanilla then disables (powered hoppers stop
					// working). Marking the terminal non-conductive stops it
					// passing power on, so the lever switches the terminal on
					// without locking the hopper underneath it.
					.isRedstoneConductor((state, level, pos) -> false)
					.noOcclusion()));

	public static final BlockEntityType<VaultTerminalBlockEntity> VAULT_TERMINAL_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, CrossVaultMod.id("vault_terminal"),
			new BlockEntityType<>(VaultTerminalBlockEntity::new, Set.of(VAULT_TERMINAL)));

	public static final Item VAULT_TERMINAL_ITEM = Registry.register(BuiltInRegistries.ITEM, VAULT_TERMINAL_ITEM_ID,
			new VaultTerminalItem(VAULT_TERMINAL, new Item.Properties()
					.setId(VAULT_TERMINAL_ITEM_ID)
					.useBlockDescriptionPrefix()));

	private ModBlocks() {
	}

	public static void initialize() {
		// Registration already happened via the static fields above; make sure
		// this class is loaded, and add the block to the creative tabs.
		CreativeModeTabEvents.modifyOutputEvent(ModItems.VAULT_TAB).register(output -> output.accept(VAULT_TERMINAL_ITEM));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> output.accept(VAULT_TERMINAL_ITEM));

		// Vanilla never passes a sneak + right-click to a block while the player
		// is holding something (it uses the item instead), so the terminal's
		// sneak actions - setting the extraction filter in particular - have to
		// be caught here, before that check.
		UseBlockCallback.EVENT.register(VaultTerminalBlock::onSneakUse);
	}
}
