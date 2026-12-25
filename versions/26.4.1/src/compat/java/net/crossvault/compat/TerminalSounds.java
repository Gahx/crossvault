package net.crossvault.compat;

import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * The one piece of the 26.x code that differs between versions:
 * 26.4 made block sounds data-driven (BlockSoundSets); 26.3 still uses
 * SoundType. Each version folder has its own copy of this class.
 */
public final class TerminalSounds {
	private TerminalSounds() {
	}

	public static BlockBehaviour.Properties apply(BlockBehaviour.Properties properties) {
		return properties.sound(BlockSoundSets.AMETHYST_CLUSTER);
	}
}
