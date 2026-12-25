package net.crossvault;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CrossVaultMod implements ModInitializer {

	public static final String MOD_ID = "crossvault";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		LOGGER.info("[CrossVault] Initializing cross-world vault storage");
		VaultStorage.initialize();
		CheatGuard.initialize();
		ModSounds.initialize();
		ModItems.initialize();
		ModBlocks.initialize();
	}
}
