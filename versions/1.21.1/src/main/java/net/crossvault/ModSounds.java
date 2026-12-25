package net.crossvault;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** Sound events for the Vault Terminal. See assets/crossvault/sounds.json. */
public final class ModSounds {

	public static final SoundEvent TERMINAL_UNLOCK = register("block.vault_terminal.unlock");
	public static final SoundEvent TERMINAL_OPEN = register("block.vault_terminal.open");
	public static final SoundEvent TERMINAL_CLOSE = register("block.vault_terminal.close");
	public static final SoundEvent TERMINAL_SEND = register("block.vault_terminal.send");
	public static final SoundEvent TERMINAL_LOCKED = register("block.vault_terminal.locked");
	public static final SoundEvent TERMINAL_HUM = register("block.vault_terminal.hum");

	private ModSounds() {
	}

	private static SoundEvent register(String path) {
		ResourceLocation id = CrossVaultMod.id(path);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void initialize() {
		// Loading the class registers the sounds above.
	}
}
