package net.crossvault;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ModItems {

	/** Which row of the vault a key opens, 1 to 6. Keys without it open row 1. */
	public static final DataComponentType<Integer> KEY_ROW = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			CrossVaultMod.id("key_row"), DataComponentType.<Integer>builder()
					.persistent(ExtraCodecs.intRange(1, VaultKeyItem.VAULT_ROWS))
					.networkSynchronized(ByteBufCodecs.VAR_INT)
					.build());

	public static final ResourceKey<Item> VAULT_KEY_ID = ResourceKey.create(Registries.ITEM, CrossVaultMod.id("vault_key"));

	public static final Item VAULT_KEY = Registry.register(BuiltInRegistries.ITEM, VAULT_KEY_ID,
			new VaultKeyItem(new Item.Properties()
					.setId(VAULT_KEY_ID)
					.stacksTo(1)
					// Always shimmer, like it's not quite fully anchored to this world.
					.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)));

	public static final ResourceKey<CreativeModeTab> VAULT_TAB = ResourceKey.create(
			Registries.CREATIVE_MODE_TAB, CrossVaultMod.id("vault_group"));

	private ModItems() {
	}

	public static void initialize() {
		// Items are registered above via static initializers; loading this
		// class does that. Register our own creative tab too.
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, VAULT_TAB, FabricCreativeModeTab.builder()
				.icon(() -> new ItemStack(VAULT_KEY))
				.title(Component.translatable("itemGroup.crossvault"))
				.displayItems((params, output) -> output.accept(VAULT_KEY))
				.build());

		// Also drop it into the vanilla "Tools & Utilities" tab for convenience.
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> output.accept(VAULT_KEY));
	}
}
